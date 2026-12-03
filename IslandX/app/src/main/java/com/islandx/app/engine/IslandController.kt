package com.islandx.app.engine

import androidx.compose.runtime.Immutable
import com.islandx.app.feature.calls.QuickCallMode
import com.islandx.app.feature.switcher.SwitchAppInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Immutable
data class QuickDialState(
    val isOpen: Boolean = false,
    val isDragging: Boolean = false,
    val isPinned: Boolean = false,
    val pointerDxDp: Float = 0f,
    val pointerDyDp: Float = 0f,
    val hoveredIndex: Int? = null,
    val modeOverride: QuickCallMode? = null
)

@Immutable
data class ArcSwitcherState(
    val isOpen: Boolean = false,
    val isDragging: Boolean = false,
    val isPinned: Boolean = false,
    val pointerDxDp: Float = 0f,
    val pointerDyDp: Float = 0f,
    val hoveredIndex: Int? = null,
    val apps: List<SwitchAppInfo> = emptyList()
)

@Immutable
data class DropShelfState(
    val isOpen: Boolean = false
)

enum class EdgeScrubberSide {
    NONE,
    BRIGHTNESS,
    VOLUME
}

@Immutable
data class EdgeScrubberState(
    val isOpen: Boolean = false,
    val isDragging: Boolean = false,
    val activeSide: EdgeScrubberSide = EdgeScrubberSide.NONE,
    val brightnessFraction: Float = 0.5f,
    val volumeFraction: Float = 0.5f,
    val canWriteSettings: Boolean = false
)

@Immutable
data class IdlePeekState(
    val isOpen: Boolean = false,
    val expandedKey: String? = null
)

@Immutable
data class TorchControlState(
    val isOpen: Boolean = false
)

class IslandController(
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
) {
    private val mutex = Mutex()
    private val activityQueue = mutableListOf<IslandActivity>()
    private val expiryJobs = mutableMapOf<String, Job>()
    private var quickDialAutoHideJob: Job? = null
    private var arcAutoHideJob: Job? = null
    private var shelfAutoHideJob: Job? = null
    private var scrubberAutoHideJob: Job? = null
    private var idlePeekAutoHideJob: Job? = null
    private var torchControlAutoHideJob: Job? = null
    private val recentEventHistory = mutableMapOf<String, Pair<Long, Int>>() // id -> (timestamp, contentHash)
    private var activeCycleOffset: Int = 0
    @Volatile
    private var hasActiveRealCallFlag: Boolean = false

    fun hasActiveRealCall(): Boolean = hasActiveRealCallFlag

    private val _visibleActivities = MutableStateFlow<List<IslandActivity>>(emptyList())
    val visibleActivities: StateFlow<List<IslandActivity>> = _visibleActivities.asStateFlow()

    private val _queueSize = MutableStateFlow(0)
    val queueSize: StateFlow<Int> = _queueSize.asStateFlow()

    private val _activeQueueIndex = MutableStateFlow(0)
    val activeQueueIndex: StateFlow<Int> = _activeQueueIndex.asStateFlow()

    private val _uiMode = MutableStateFlow(UiMode.COLLAPSED)
    val uiMode: StateFlow<UiMode> = _uiMode.asStateFlow()

    private val _isInputFocused = MutableStateFlow(false)
    val isInputFocused: StateFlow<Boolean> = _isInputFocused.asStateFlow()

    private val _quickDialState = MutableStateFlow(QuickDialState())
    val quickDialState: StateFlow<QuickDialState> = _quickDialState.asStateFlow()

    private val _arcSwitcherState = MutableStateFlow(ArcSwitcherState())
    val arcSwitcherState: StateFlow<ArcSwitcherState> = _arcSwitcherState.asStateFlow()

    private val _dropShelfState = MutableStateFlow(DropShelfState())
    val dropShelfState: StateFlow<DropShelfState> = _dropShelfState.asStateFlow()

    private val _edgeScrubberState = MutableStateFlow(EdgeScrubberState())
    val edgeScrubberState: StateFlow<EdgeScrubberState> = _edgeScrubberState.asStateFlow()

    private val _idlePeekState = MutableStateFlow(IdlePeekState())
    val idlePeekState: StateFlow<IdlePeekState> = _idlePeekState.asStateFlow()

    private val _torchControlState = MutableStateFlow(TorchControlState())
    val torchControlState: StateFlow<TorchControlState> = _torchControlState.asStateFlow()

    val primaryActivity: IslandActivity?
        get() = _visibleActivities.value.firstOrNull()

    val secondaryActivity: IslandActivity?
        get() = _visibleActivities.value.getOrNull(1)

    internal var clockMs: () -> Long = System::currentTimeMillis

    fun postActivity(activity: IslandActivity) {
        scope.launch {
            mutex.withLock {
                val now = clockMs()
                val contentHash = activity.content.hashCode()

                // Dedupe: Ignore identical events within 2000ms
                val lastEntry = recentEventHistory[activity.id]
                if (lastEntry != null) {
                    val (lastTime, lastHash) = lastEntry
                    if (now - lastTime < 2000L && lastHash == contentHash) {
                        return@withLock
                    }
                }
                recentEventHistory[activity.id] = Pair(now, contentHash)
                if (recentEventHistory.size > 24) {
                    val iter = recentEventHistory.entries.iterator()
                    while (iter.hasNext()) {
                        if (now - iter.next().value.first >= 2000L) {
                            iter.remove()
                        }
                    }
                    // Hard cap in case > 48 unique IDs arrive inside a single 2s burst
                    while (recentEventHistory.size > 48) {
                        val iterOldest = recentEventHistory.entries.iterator()
                        if (!iterOldest.hasNext()) break
                        iterOldest.next()
                        iterOldest.remove()
                    }
                }

                // Cancel any previous expiry timer for this ID
                expiryJobs[activity.id]?.cancel()
                expiryJobs.remove(activity.id)

                // Replace in place or insert
                val existingIndex = activityQueue.indexOfFirst { it.id == activity.id }
                val previousActivity = if (existingIndex != -1) activityQueue[existingIndex] else null
                if (existingIndex != -1) {
                    // Update content in place without touching UI mode unless transitioning call state
                    activityQueue[existingIndex] = activity
                } else {
                    activityQueue.add(activity)
                }

                // Focus new transient arrivals (e.g. notification over idle BT/charging) or newly added
                // foreground activities, and collapse non-notification expanded cards so banners don't hang.
                val hasActiveCall = activityQueue.any { it.kind == ActivityKind.CALL && it.id != CALL_ENDED_ACTIVITY_ID }
                val isForegroundArrival = !activity.persistent ||
                    (existingIndex == -1 && activity.kind != ActivityKind.SYSTEM_EVENT && activity.kind != ActivityKind.CHARGING)
                if (isForegroundArrival && (!hasActiveCall || activity.kind == ActivityKind.CALL)) {
                    activeCycleOffset = 0
                }
                if (activity.kind == ActivityKind.NOTIFICATION &&
                    !activity.persistent &&
                    existingIndex == -1 &&
                    !hasActiveCall &&
                    !_isInputFocused.value &&
                    _uiMode.value == UiMode.EXPANDED &&
                    _visibleActivities.value.firstOrNull()?.kind != ActivityKind.NOTIFICATION
                ) {
                    _uiMode.value = UiMode.COLLAPSED
                    syncTimersWithUiStateLocked()
                }

                // Call state machine auto-transitions:
                // - New INCOMING call automatically opens the Apple-style incoming banner pill
                // - INCOMING -> ONGOING smoothly collapses into the compact green timer + waveform pill
                if (activity.kind == ActivityKind.CALL) {
                    val prevCallState = previousActivity?.content?.callPayload?.callState
                    val nextCallState = activity.content.callPayload?.callState
                    if (nextCallState != CallState.ENDED && activity.id != CALL_ENDED_ACTIVITY_ID) {
                        expiryJobs[CALL_ENDED_ACTIVITY_ID]?.cancel()
                        expiryJobs.remove(CALL_ENDED_ACTIVITY_ID)
                        activityQueue.removeAll { it.id == CALL_ENDED_ACTIVITY_ID }
                    }
                    if (nextCallState == CallState.INCOMING && prevCallState != CallState.INCOMING) {
                        activeCycleOffset = 0
                        if (!_quickDialState.value.isDragging && !_arcSwitcherState.value.isDragging && !_isInputFocused.value) {
                            closeAllPanels()
                            _uiMode.value = UiMode.EXPANDED
                            syncTimersWithUiStateLocked()
                        }
                    } else if (prevCallState == CallState.INCOMING && nextCallState == CallState.ONGOING) {
                        if (_uiMode.value != UiMode.COLLAPSED) {
                            _uiMode.value = UiMode.COLLAPSED
                            syncTimersWithUiStateLocked()
                        }
                    }
                }

                // Only start auto-dismiss timer when collapsed & not typing
                if (!activity.persistent && activity.durationMs > 0) {
                    if (_uiMode.value == UiMode.COLLAPSED && !_isInputFocused.value) {
                        scheduleExpiryLocked(activity)
                    }
                }

                updateVisibleActivitiesLocked()
            }
        }
    }

    private fun scheduleExpiryLocked(activity: IslandActivity) {
        expiryJobs[activity.id]?.cancel()
        expiryJobs[activity.id] = scope.launch {
            delay(activity.durationMs)
            mutex.withLock {
                // Re-check before dismissing in case user expanded right as delay ended
                if (_uiMode.value == UiMode.COLLAPSED && !_isInputFocused.value && !anyPanelOpen()) {
                    dismissActivityInternalLocked(activity.id)
                }
            }
        }
    }

    fun dismissActivity(id: String) {
        scope.launch {
            mutex.withLock {
                dismissActivityInternalLocked(id)
            }
        }
    }

    /**
     * Reconciles active system/VoIP calls against live StatusBarNotifications so ended calls
     * never remain stuck if an OEM drops an onNotificationRemoved callback.
     */
    fun retainOnlyActiveCalls(validCallIds: Set<String>) {
        scope.launch {
            mutex.withLock {
                val staleIds = activityQueue
                    .filter {
                        it.kind == ActivityKind.CALL &&
                            !it.id.startsWith("call_debug") &&
                            it.id != CALL_ENDED_ACTIVITY_ID &&
                            it.content.callPayload?.callState != CallState.ENDED &&
                            it.id !in validCallIds
                    }
                    .map { it.id }
                if (staleIds.isNotEmpty()) {
                    staleIds.forEach { dismissActivityInternalLocked(it) }
                }
            }
        }
    }

    private fun dismissActivityInternalLocked(id: String) {
        val removedCall = activityQueue.firstOrNull { it.id == id && it.kind == ActivityKind.CALL }
        val removedWasCall = removedCall != null
        val prevPayload = removedCall?.content?.callPayload
        val shouldShowEndedBanner = removedWasCall &&
            removedCall?.id != CALL_ENDED_ACTIVITY_ID &&
            prevPayload?.callState != CallState.ENDED

        expiryJobs[id]?.cancel()
        expiryJobs.remove(id)
        activityQueue.removeAll { it.id == id }

        if (shouldShowEndedBanner && removedCall != null) {
            val wasOngoing = prevPayload?.callState == CallState.ONGOING
            val elapsedMs = if (wasOngoing && prevPayload != null) {
                (System.currentTimeMillis() - prevPayload.startedAtMs).coerceAtLeast(0L)
            } else {
                0L
            }
            val durationLabel = if (wasOngoing) {
                com.islandx.app.feature.calls.CallActivityExtractor.formatCallDurationMs(elapsedMs)
            } else {
                "Ended"
            }
            val endedActivity = IslandActivity(
                id = CALL_ENDED_ACTIVITY_ID,
                kind = ActivityKind.CALL,
                persistent = false,
                durationMs = CALL_ENDED_DURATION_MS,
                content = ActivityContent(
                    packageName = removedCall.content.packageName,
                    appName = removedCall.content.appName,
                    title = prevPayload?.callerName ?: removedCall.content.title,
                    subtitle = durationLabel,
                    accentColorArgb = CALL_ENDED_RED_ARGB,
                    callPayload = prevPayload?.copy(
                        callState = CallState.ENDED,
                        statusLabel = durationLabel,
                        accentColorArgb = CALL_ENDED_RED_ARGB
                    ) ?: CallPayload(
                        sbnKey = id,
                        packageName = removedCall.content.packageName,
                        appName = removedCall.content.appName,
                        callerName = removedCall.content.title.ifBlank { "Call" },
                        callLabel = "Call Ended",
                        statusLabel = durationLabel,
                        accentColorArgb = CALL_ENDED_RED_ARGB,
                        callState = CallState.ENDED
                    )
                )
            )
            expiryJobs[CALL_ENDED_ACTIVITY_ID]?.cancel()
            activityQueue.removeAll { it.id == CALL_ENDED_ACTIVITY_ID }
            activityQueue.add(endedActivity)
            if (_uiMode.value == UiMode.EXPANDED && !_isInputFocused.value) {
                _uiMode.value = UiMode.COLLAPSED
            }
            if (!_isInputFocused.value && !anyPanelOpen()) {
                scheduleExpiryLocked(endedActivity)
            }
            updateVisibleActivitiesLocked()
            return
        }

        updateVisibleActivitiesLocked()

        if (activityQueue.isEmpty()) {
            _isInputFocused.value = false
            _uiMode.value = UiMode.COLLAPSED
        } else if (removedWasCall && _uiMode.value == UiMode.EXPANDED && !_isInputFocused.value) {
            _uiMode.value = UiMode.COLLAPSED
            syncTimersWithUiStateLocked()
        }
    }

    fun cycleActiveActivity(delta: Int) {
        if (delta == 0) return
        scope.launch {
            mutex.withLock {
                if (activityQueue.size > 1) {
                    activeCycleOffset += delta
                    updateVisibleActivitiesLocked()
                }
            }
        }
    }

    fun selectQueueIndex(index: Int) {
        scope.launch {
            mutex.withLock {
                if (activityQueue.isNotEmpty()) {
                    activeCycleOffset = index.coerceIn(0, activityQueue.lastIndex)
                    updateVisibleActivitiesLocked()
                }
            }
        }
    }

    private val uiModeLock = Any()

    fun setUiMode(mode: UiMode) {
        synchronized(uiModeLock) {
            if (_uiMode.value == mode) return
            _uiMode.value = mode
            if (mode == UiMode.COLLAPSED) {
                _isInputFocused.value = false
            }
        }
        scope.launch {
            mutex.withLock {
                syncTimersWithUiStateLocked()
            }
        }
    }

    fun toggleUiMode() {
        synchronized(uiModeLock) {
            val next = if (_uiMode.value == UiMode.COLLAPSED) UiMode.EXPANDED else UiMode.COLLAPSED
            _uiMode.value = next
            if (next == UiMode.COLLAPSED) {
                _isInputFocused.value = false
            }
        }
        scope.launch {
            mutex.withLock {
                syncTimersWithUiStateLocked()
            }
        }
    }

    fun setInputFocused(focused: Boolean) {
        synchronized(uiModeLock) {
            if (_isInputFocused.value == focused) return
            _isInputFocused.value = focused
        }
        scope.launch {
            mutex.withLock {
                syncTimersWithUiStateLocked()
            }
        }
    }

    private val panelLock = Any()

    fun anyPanelOpen(): Boolean {
        return synchronized(panelLock) {
            _quickDialState.value.isOpen ||
                _arcSwitcherState.value.isOpen ||
                _dropShelfState.value.isOpen ||
                _edgeScrubberState.value.isOpen ||
                _idlePeekState.value.isOpen ||
                _torchControlState.value.isOpen
        }
    }

    private enum class PanelKind { NONE, QUICK_DIAL, ARC, SHELF, SCRUBBER, IDLE_PEEK, TORCH }

    private fun closePanelsExcept(keep: PanelKind): Boolean = synchronized(panelLock) {
        val hadOpen = anyPanelOpen()
        if (keep != PanelKind.QUICK_DIAL) {
            quickDialAutoHideJob?.cancel(); quickDialAutoHideJob = null
            if (_quickDialState.value.isOpen) _quickDialState.value = QuickDialState()
        }
        if (keep != PanelKind.ARC) {
            arcAutoHideJob?.cancel(); arcAutoHideJob = null
            if (_arcSwitcherState.value.isOpen) _arcSwitcherState.value = ArcSwitcherState()
        }
        if (keep != PanelKind.SHELF) {
            shelfAutoHideJob?.cancel(); shelfAutoHideJob = null
            if (_dropShelfState.value.isOpen) _dropShelfState.value = DropShelfState()
        }
        if (keep != PanelKind.SCRUBBER) {
            scrubberAutoHideJob?.cancel(); scrubberAutoHideJob = null
            if (_edgeScrubberState.value.isOpen) _edgeScrubberState.value = EdgeScrubberState()
        }
        if (keep != PanelKind.IDLE_PEEK) {
            idlePeekAutoHideJob?.cancel(); idlePeekAutoHideJob = null
            if (_idlePeekState.value.isOpen) _idlePeekState.value = IdlePeekState()
        }
        if (keep != PanelKind.TORCH) {
            torchControlAutoHideJob?.cancel(); torchControlAutoHideJob = null
            if (_torchControlState.value.isOpen) _torchControlState.value = TorchControlState()
        }
        hadOpen
    }

    fun closeAllPanels() {
        val hadOpen = closePanelsExcept(PanelKind.NONE)
        if (hadOpen) {
            scope.launch { mutex.withLock { syncTimersWithUiStateLocked() } }
        }
    }

    fun openTorchControl(autoHideMs: Long = 7500L) {
        closePanelsExcept(PanelKind.TORCH)
        torchControlAutoHideJob?.cancel(); torchControlAutoHideJob = null
        _torchControlState.value = TorchControlState(isOpen = true)
        if (autoHideMs > 0L) {
            torchControlAutoHideJob = scope.launch {
                delay(autoHideMs)
                if (_torchControlState.value.isOpen) closeTorchControl()
            }
        }
        scope.launch { mutex.withLock { syncTimersWithUiStateLocked() } }
    }

    fun closeTorchControl() {
        torchControlAutoHideJob?.cancel()
        torchControlAutoHideJob = null
        if (!_torchControlState.value.isOpen) return
        _torchControlState.value = TorchControlState(isOpen = false)
        scope.launch { mutex.withLock { syncTimersWithUiStateLocked() } }
    }

    fun openIdlePeek(autoHideMs: Long = 7500L) {
        closePanelsExcept(PanelKind.IDLE_PEEK)
        idlePeekAutoHideJob?.cancel(); idlePeekAutoHideJob = null
        _idlePeekState.value = IdlePeekState(isOpen = true, expandedKey = null)
        if (autoHideMs > 0L) {
            idlePeekAutoHideJob = scope.launch {
                delay(autoHideMs)
                if (_idlePeekState.value.isOpen) closeIdlePeek()
            }
        }
        scope.launch { mutex.withLock { syncTimersWithUiStateLocked() } }
    }

    fun toggleIdlePeekExpanded(key: String) {
        val current = _idlePeekState.value
        if (!current.isOpen) return
        val nextKey = if (current.expandedKey == key) null else key
        _idlePeekState.value = current.copy(expandedKey = nextKey)
        // Refresh auto-hide timer so reading a dropped-down thread doesn't vanish mid-read
        idlePeekAutoHideJob?.cancel()
        idlePeekAutoHideJob = scope.launch {
            delay(if (nextKey != null) 12000L else 7500L)
            if (_idlePeekState.value.isOpen) closeIdlePeek()
        }
    }

    fun closeIdlePeek() {
        idlePeekAutoHideJob?.cancel()
        idlePeekAutoHideJob = null
        if (!_idlePeekState.value.isOpen) return
        _idlePeekState.value = IdlePeekState(isOpen = false, expandedKey = null)
        scope.launch { mutex.withLock { syncTimersWithUiStateLocked() } }
    }

    fun openQuickDialDrag(dxDp: Float = 0f, dyDp: Float = 0f, hoveredIndex: Int? = null) {
        closePanelsExcept(PanelKind.QUICK_DIAL)
        quickDialAutoHideJob?.cancel(); quickDialAutoHideJob = null
        _quickDialState.value = QuickDialState(
            isOpen = true,
            isDragging = true,
            isPinned = false,
            pointerDxDp = dxDp,
            pointerDyDp = dyDp,
            hoveredIndex = hoveredIndex,
            modeOverride = _quickDialState.value.modeOverride
        )
        scope.launch {
            mutex.withLock {
                syncTimersWithUiStateLocked()
            }
        }
    }

    fun openArcSwitcherDrag(apps: List<SwitchAppInfo>, dxDp: Float = 0f, dyDp: Float = 0f, hoveredIndex: Int? = null) {
        closePanelsExcept(PanelKind.ARC)
        arcAutoHideJob?.cancel(); arcAutoHideJob = null
        _arcSwitcherState.value = ArcSwitcherState(
            isOpen = true,
            isDragging = true,
            isPinned = false,
            pointerDxDp = dxDp,
            pointerDyDp = dyDp,
            hoveredIndex = hoveredIndex,
            apps = apps
        )
        scope.launch { mutex.withLock { syncTimersWithUiStateLocked() } }
    }

    fun updateArcSwitcherPointer(dxDp: Float, dyDp: Float, hoveredIndex: Int?) {
        val current = _arcSwitcherState.value
        if (!current.isOpen) return
        _arcSwitcherState.value = current.copy(
            isDragging = true,
            pointerDxDp = dxDp,
            pointerDyDp = dyDp,
            hoveredIndex = hoveredIndex
        )
    }

    fun pinArcSwitcher() {
        val current = _arcSwitcherState.value
        if (!current.isOpen) return
        _arcSwitcherState.value = current.copy(
            isDragging = false,
            isPinned = true,
            hoveredIndex = null
        )
        arcAutoHideJob?.cancel()
        arcAutoHideJob = scope.launch {
            delay(5500L)
            if (_arcSwitcherState.value.isPinned) closeArcSwitcher()
        }
    }

    fun closeArcSwitcher() {
        arcAutoHideJob?.cancel()
        arcAutoHideJob = null
        if (!_arcSwitcherState.value.isOpen) return
        _arcSwitcherState.value = ArcSwitcherState()
        scope.launch { mutex.withLock { syncTimersWithUiStateLocked() } }
    }

    fun openDropShelf() {
        closePanelsExcept(PanelKind.SHELF)
        shelfAutoHideJob?.cancel(); shelfAutoHideJob = null
        _dropShelfState.value = DropShelfState(isOpen = true)
        shelfAutoHideJob = scope.launch {
            delay(8500L)
            if (_dropShelfState.value.isOpen) closeDropShelf()
        }
        scope.launch { mutex.withLock { syncTimersWithUiStateLocked() } }
    }

    fun closeDropShelf() {
        shelfAutoHideJob?.cancel()
        shelfAutoHideJob = null
        if (!_dropShelfState.value.isOpen) return
        _dropShelfState.value = DropShelfState(isOpen = false)
        scope.launch { mutex.withLock { syncTimersWithUiStateLocked() } }
    }

    fun openEdgeScrubber(
        brightnessFraction: Float,
        volumeFraction: Float,
        canWriteSettings: Boolean,
        activeSide: EdgeScrubberSide = EdgeScrubberSide.NONE,
        isDragging: Boolean = true
    ) {
        closePanelsExcept(PanelKind.SCRUBBER)
        scrubberAutoHideJob?.cancel(); scrubberAutoHideJob = null
        _edgeScrubberState.value = EdgeScrubberState(
            isOpen = true,
            isDragging = isDragging,
            activeSide = activeSide,
            brightnessFraction = brightnessFraction.coerceIn(0f, 1f),
            volumeFraction = volumeFraction.coerceIn(0f, 1f),
            canWriteSettings = canWriteSettings
        )
        if (!isDragging) scheduleScrubberAutoHide(3200L)
        scope.launch { mutex.withLock { syncTimersWithUiStateLocked() } }
    }

    fun updateEdgeScrubber(
        activeSide: EdgeScrubberSide,
        brightnessFraction: Float,
        volumeFraction: Float,
        canWriteSettings: Boolean,
        isDragging: Boolean
    ) {
        val current = _edgeScrubberState.value
        if (!current.isOpen) return
        scrubberAutoHideJob?.cancel()
        _edgeScrubberState.value = current.copy(
            activeSide = activeSide,
            brightnessFraction = brightnessFraction.coerceIn(0f, 1f),
            volumeFraction = volumeFraction.coerceIn(0f, 1f),
            canWriteSettings = canWriteSettings,
            isDragging = isDragging
        )
        if (!isDragging) scheduleScrubberAutoHide(1800L)
    }

    fun closeEdgeScrubber() {
        scrubberAutoHideJob?.cancel()
        scrubberAutoHideJob = null
        if (!_edgeScrubberState.value.isOpen) return
        _edgeScrubberState.value = EdgeScrubberState()
        scope.launch { mutex.withLock { syncTimersWithUiStateLocked() } }
    }

    private fun scheduleScrubberAutoHide(delayMs: Long) {
        scrubberAutoHideJob?.cancel()
        scrubberAutoHideJob = scope.launch {
            delay(delayMs)
            if (_edgeScrubberState.value.isOpen && !_edgeScrubberState.value.isDragging) {
                closeEdgeScrubber()
            }
        }
    }

    fun updateQuickDialPointer(dxDp: Float, dyDp: Float, hoveredIndex: Int?) {
        val current = _quickDialState.value
        if (!current.isOpen) return
        _quickDialState.value = current.copy(
            isDragging = true,
            pointerDxDp = dxDp,
            pointerDyDp = dyDp,
            hoveredIndex = hoveredIndex
        )
    }

    fun pinQuickDial() {
        val current = _quickDialState.value
        if (!current.isOpen) return
        _quickDialState.value = current.copy(
            isDragging = false,
            isPinned = true,
            hoveredIndex = null
        )
        scheduleQuickDialAutoHide()
    }

    fun toggleQuickDialModeOverride() {
        val current = _quickDialState.value
        if (!current.isOpen) return
        val next = when (current.modeOverride) {
            null -> QuickCallMode.PHONE
            QuickCallMode.PHONE -> QuickCallMode.VOICE
            QuickCallMode.VOICE -> QuickCallMode.VIDEO
            QuickCallMode.VIDEO -> null
        }
        _quickDialState.value = current.copy(modeOverride = next)
        if (current.isPinned) {
            scheduleQuickDialAutoHide()
        }
    }

    fun closeQuickDial() {
        quickDialAutoHideJob?.cancel()
        quickDialAutoHideJob = null
        if (!_quickDialState.value.isOpen) return
        _quickDialState.value = QuickDialState()
        scope.launch {
            mutex.withLock {
                syncTimersWithUiStateLocked()
            }
        }
    }

    private fun scheduleQuickDialAutoHide() {
        quickDialAutoHideJob?.cancel()
        quickDialAutoHideJob = scope.launch {
            delay(6500L)
            if (_quickDialState.value.isPinned) {
                closeQuickDial()
            }
        }
    }

    private fun syncTimersWithUiStateLocked() {
        val paused = _uiMode.value == UiMode.EXPANDED || _isInputFocused.value || anyPanelOpen()
        if (paused) {
            // Pause all transient expiry timers while user is reading/replying or quick dialing
            expiryJobs.values.forEach { it.cancel() }
            expiryJobs.clear()
        } else {
            // Resume expiry timers for transient activities when returning to collapsed
            activityQueue.forEach { act ->
                if (!act.persistent && act.durationMs > 0 && !expiryJobs.containsKey(act.id)) {
                    scheduleExpiryLocked(act)
                }
            }
        }
    }

    fun clearAll() {
        scope.launch {
            mutex.withLock {
                closePanelsExcept(PanelKind.NONE)
                expiryJobs.values.forEach { it.cancel() }
                expiryJobs.clear()
                activityQueue.clear()
                recentEventHistory.clear()
                activeCycleOffset = 0
                hasActiveRealCallFlag = false
                _isInputFocused.value = false
                _queueSize.value = 0
                _activeQueueIndex.value = 0
                _visibleActivities.value = emptyList()
                _uiMode.value = UiMode.COLLAPSED
            }
        }
    }

    private fun updateVisibleActivitiesLocked() {
        hasActiveRealCallFlag = activityQueue.any {
            it.kind == ActivityKind.CALL &&
                !it.id.startsWith("call_debug") &&
                it.id != CALL_ENDED_ACTIVITY_ID &&
                it.content.callPayload?.callState != CallState.ENDED
        }
        // 1. Incoming/ongoing calls strictly hold top slot (even over transient banners)
        // 2. Transient activities preempt persistent ones during their active lifetime
        // 3. Otherwise sorted by ActivityKind.priority descending, then newer timestamp
        val sorted = activityQueue.sortedWith { a, b ->
            val aIsCall = a.kind == ActivityKind.CALL
            val bIsCall = b.kind == ActivityKind.CALL
            if (aIsCall != bIsCall) {
                return@sortedWith if (aIsCall) -1 else 1
            } else if (aIsCall) {
                val aIncoming = a.content.callPayload?.callState == CallState.INCOMING
                val bIncoming = b.content.callPayload?.callState == CallState.INCOMING
                if (aIncoming != bIncoming) {
                    return@sortedWith if (aIncoming) -1 else 1
                }
            }
            if (!a.persistent && b.persistent) {
                -1
            } else if (a.persistent && !b.persistent) {
                1
            } else {
                val priorityDiff = b.kind.priority.compareTo(a.kind.priority)
                if (priorityDiff != 0) priorityDiff else b.timestamp.compareTo(a.timestamp)
            }
        }

        if (sorted.isEmpty()) {
            activeCycleOffset = 0
            _queueSize.value = 0
            _activeQueueIndex.value = 0
            _visibleActivities.value = emptyList()
            return
        }

        val size = sorted.size
        val safeIndex = if (size <= 1) {
            activeCycleOffset = 0
            0
        } else {
            val wrapped = ((activeCycleOffset % size) + size) % size
            activeCycleOffset = wrapped
            wrapped
        }

        val rotated = if (size == 1) {
            listOf(sorted[0])
        } else {
            listOf(sorted[safeIndex], sorted[(safeIndex + 1) % size])
        }
        _queueSize.value = size
        _activeQueueIndex.value = safeIndex
        _visibleActivities.value = rotated
    }

    companion object {
        const val CALL_ENDED_ACTIVITY_ID = "call_ended"
        const val CALL_ENDED_DURATION_MS = 1750L
        const val CALL_ENDED_RED_ARGB = 0xFFFF3B30.toInt()

        @Volatile
        private var defaultInstance: IslandController? = null

        fun getDefault(): IslandController {
            return defaultInstance ?: synchronized(this) {
                defaultInstance ?: IslandController().also { defaultInstance = it }
            }
        }

        fun initDefault(controller: IslandController) {
            defaultInstance = controller
        }
    }
}
