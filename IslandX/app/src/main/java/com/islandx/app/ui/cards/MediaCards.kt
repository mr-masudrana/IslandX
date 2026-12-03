package com.islandx.app.ui.cards

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.Build
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import androidx.core.content.ContextCompat
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.islandx.app.engine.CutoutBounds
import com.islandx.app.engine.IslandActivity
import com.islandx.app.engine.MediaActionBridge
import com.islandx.app.feature.media.MediaSessionTracker
import com.islandx.app.ui.CutoutSplitRow
import com.islandx.app.ui.PixelEqualizer
import com.islandx.app.ui.components.AudioWaveformBars
import com.islandx.app.ui.components.MediaProgressScrubber
import com.islandx.app.ui.components.performIslandHaptic
import com.islandx.app.ui.components.rememberSafeImageBitmap
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MediaDualWingContent(
    activity: IslandActivity,
    cutoutBounds: CutoutBounds,
    pillShiftXDp: Float,
    accentColor: Color,
    isScreenOn: Boolean
) {
    val art = activity.content.mediaPayload?.albumArt ?: activity.content.mediaPayload?.appIcon
    val artImage = rememberSafeImageBitmap(art)
    CutoutSplitRow(
        cutoutBounds = cutoutBounds,
        pillShiftXDp = pillShiftXDp,
        modifier = Modifier.fillMaxSize(),
        horizontalPadding = 7.dp,
        leftContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (artImage != null) {
                    Image(
                        bitmap = artImage,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(20.dp)
                            .clip(RoundedCornerShape(5.5.dp))
                            .border(0.5.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(5.5.dp))
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(RoundedCornerShape(5.5.dp))
                            .background(Color(0xFF1C1C20)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.MusicNote,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
                if (activity.content.subtitle.isNotBlank()) {
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = activity.content.subtitle,
                        color = Color.White.copy(alpha = 0.68f),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .basicMarquee(iterations = if (isScreenOn) Int.MAX_VALUE else 0)
                    )
                }
            }
        },
        rightContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = activity.content.title,
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .basicMarquee(iterations = if (isScreenOn) Int.MAX_VALUE else 0)
                )
                Spacer(Modifier.width(4.dp))
                PixelEqualizer(
                    isPlaying = activity.content.isPlaying,
                    animate = isScreenOn,
                    accentColor = accentColor
                )
            }
        }
    )
}

/**
 * Apple Row 7 expanded player + integrated media stream volume bar (preserves YouTube 16:9 backdrop support).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MediaDropdownContent(
    activity: IslandActivity,
    headerHeight: Dp,
    cutoutBounds: CutoutBounds,
    accentColor: Color,
    isScreenOn: Boolean,
    hapticsEnabled: Boolean,
    onCollapse: () -> Unit,
    onOpenApp: () -> Unit,
    onDismiss: () -> Unit = {}
) {
    val context = LocalContext.current
    val view = LocalView.current
    val media = activity.content.mediaPayload
    val art = media?.albumArt ?: media?.appIcon
    val durationMs = media?.durationMs ?: 0L

    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }
    val maxVol = remember(audioManager) {
        audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)?.coerceAtLeast(1) ?: 15
    }
    val minVol = remember(audioManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            audioManager?.getStreamMinVolume(AudioManager.STREAM_MUSIC) ?: 0
        } else {
            0
        }
    }
    val volSpan = (maxVol - minVol).coerceAtLeast(1)
    var volFrac by remember {
        val initV = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: (maxVol / 2)
        mutableFloatStateOf(((initV - minVol).toFloat() / volSpan.toFloat()).coerceIn(0f, 1f))
    }
    var lastNonZeroVol by remember { mutableIntStateOf((maxVol / 2).coerceAtLeast(minVol + 1)) }
    var isAdjustingVol by remember { mutableStateOf(false) }

    DisposableEffect(context, audioManager, isScreenOn) {
        fun syncVolume() {
            if (!isAdjustingVol && audioManager != null) {
                val cur = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                if (cur > minVol) lastNonZeroVol = cur
                volFrac = ((cur - minVol).toFloat() / volSpan.toFloat()).coerceIn(0f, 1f)
            }
        }
        syncVolume()
        if (!isScreenOn || audioManager == null) {
            return@DisposableEffect onDispose {}
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action == "android.media.VOLUME_CHANGED_ACTION") {
                    syncVolume()
                }
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter("android.media.VOLUME_CHANGED_ACTION"),
            ContextCompat.RECEIVER_EXPORTED
        )
        onDispose {
            try {
                context.unregisterReceiver(receiver)
            } catch (_: Exception) {
            }
        }
    }

    var displayPosMs by remember(media?.positionMs, media?.lastUpdateElapsedMs, media?.isPlaying) {
        mutableLongStateOf(media?.positionMs ?: 0L)
    }
    var isUserSeeking by remember { mutableStateOf(false) }

    LaunchedEffect(media?.isPlaying, media?.positionMs, media?.lastUpdateElapsedMs, isScreenOn) {
        if (media == null || durationMs <= 0L) return@LaunchedEffect
        if (media.isPlaying && isScreenOn) {
            while (true) {
                if (!isUserSeeking) {
                    displayPosMs = MediaSessionTracker.interpolatePlaybackPosition(
                        basePositionMs = media.positionMs,
                        speed = media.playbackSpeed,
                        lastUpdateElapsedMs = media.lastUpdateElapsedMs,
                        nowElapsedMs = SystemClock.elapsedRealtime(),
                        durationMs = durationMs,
                        isPlaying = true
                    )
                }
                delay(450L)
            }
        } else if (!isUserSeeking) {
            displayPosMs = media.positionMs.coerceIn(0L, durationMs)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 4.dp)
    ) {
        // Minimal cutout header row: tap to collapse
        CutoutSplitRow(
            cutoutBounds = cutoutBounds,
            pillShiftXDp = 0f,
            modifier = Modifier
                .fillMaxWidth()
                .height(headerHeight)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onCollapse() },
            horizontalPadding = 0.dp,
            leftContent = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.MusicNote,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = (media?.appName?.takeIf { it.isNotBlank() } ?: "MEDIA").uppercase(),
                        color = Color(0xFFA1A1AA),
                        fontSize = 9.5.sp,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 0.7.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            },
            rightContent = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF1F1F26))
                            .clickable {
                                performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.CONFIRM)
                                val trackKey = media?.let { "${it.packageName}|${it.title}|${it.artist}|${it.album}" }
                                MediaActionBridge.stopAndClose(activity.id, trackKey)
                                onDismiss()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close Playback",
                            tint = Color(0xFFD4D4DC),
                            modifier = Modifier.size(12.dp)
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowUp,
                        contentDescription = "Collapse",
                        tint = Color(0xFF71717A),
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        )

        Spacer(modifier = Modifier.height(3.dp))

        // Album Cover + Track Title/Artist + Apple live animated waveform right
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onOpenApp() },
            verticalAlignment = Alignment.CenterVertically
        ) {
            val cachedArt = rememberSafeImageBitmap(art)
            if (cachedArt != null) {
                Image(
                    bitmap = cachedArt,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .border(0.75.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(11.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(Color(0xFF1A1A1F))
                        .border(0.75.dp, accentColor.copy(alpha = 0.35f), RoundedCornerShape(11.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.MusicNote,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(11.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = activity.content.title,
                    color = Color.White,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier.basicMarquee(iterations = if (isScreenOn) Int.MAX_VALUE else 0)
                )
                Spacer(modifier = Modifier.height(1.dp))
                Text(
                    text = activity.content.subtitle,
                    color = Color(0xFFB4B4BC),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            AudioWaveformBars(
                isActive = activity.content.isPlaying,
                animate = isScreenOn,
                primaryColor = accentColor,
                barCount = 6,
                modifier = Modifier.size(width = 22.dp, height = 16.dp)
            )
        }

        // Elapsed & -Remaining interactive seekbar (Apple Row 7 style)
        if (durationMs > 0L) {
            Spacer(modifier = Modifier.height(5.dp))
            val remainingMs = (durationMs - displayPosMs).coerceAtLeast(0L)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = MediaSessionTracker.formatDurationMs(displayPosMs),
                    color = Color(0xFFA1A1AA),
                    fontSize = 9.5.sp,
                    fontFamily = FontFamily.Monospace,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
                MediaProgressScrubber(
                    progress = (displayPosMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f),
                    canSeek = media?.canSeek == true,
                    accentColor = Color.White,
                    onSeekChange = { frac ->
                        isUserSeeking = true
                        displayPosMs = (frac * durationMs).toLong()
                    },
                    onSeekFinished = {
                        MediaActionBridge.seekTo(displayPosMs)
                        isUserSeeking = false
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(22.dp)
                        .padding(horizontal = 8.dp),
                    hapticsEnabled = hapticsEnabled
                )
                Text(
                    text = "-${MediaSessionTracker.formatDurationMs(remainingMs)}",
                    color = Color(0xFF8E8E93),
                    fontSize = 9.5.sp,
                    fontFamily = FontFamily.Monospace,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
            }
        } else {
            Spacer(modifier = Modifier.height(6.dp))
        }

        Spacer(modifier = Modifier.height(2.dp))

        // Playback Controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val canPrev = media?.canSkipPrevious != false
            val canNext = media?.canSkipNext != false

            IconButton(
                onClick = {
                    if (canPrev) {
                        performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.KEYBOARD_TAP)
                        MediaActionBridge.skipToPrevious()
                    }
                },
                enabled = canPrev,
                modifier = Modifier.size(38.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.SkipPrevious,
                    contentDescription = "Previous",
                    tint = if (canPrev) Color.White else Color.White.copy(alpha = 0.25f),
                    modifier = Modifier.size(24.dp)
                )
            }

            IconButton(
                onClick = {
                    performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.KEYBOARD_TAP)
                    MediaActionBridge.togglePlayPause()
                },
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.14f))
                    .border(0.75.dp, Color.White.copy(alpha = 0.20f), CircleShape)
            ) {
                Icon(
                    imageVector = if (activity.content.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = "Play/Pause",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }

            IconButton(
                onClick = {
                    if (canNext) {
                        performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.KEYBOARD_TAP)
                        MediaActionBridge.skipToNext()
                    }
                },
                enabled = canNext,
                modifier = Modifier.size(38.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.SkipNext,
                    contentDescription = "Next",
                    tint = if (canNext) Color.White else Color.White.copy(alpha = 0.25f),
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(3.dp))

        // Integrated Live Media Stream Volume Bar (with 1-tap mute toggle)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val isMuted = volFrac <= 0.01f
            val volIcon = when {
                isMuted -> Icons.AutoMirrored.Rounded.VolumeOff
                volFrac < 0.45f -> Icons.AutoMirrored.Rounded.VolumeDown
                else -> Icons.AutoMirrored.Rounded.VolumeUp
            }
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .clickable {
                        if (audioManager != null) {
                            performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.KEYBOARD_TAP)
                            val cur = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                            val target = if (cur > minVol) {
                                lastNonZeroVol = cur
                                minVol
                            } else {
                                lastNonZeroVol.coerceIn(minVol + 1, maxVol)
                            }
                            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
                            volFrac = ((target - minVol).toFloat() / volSpan.toFloat()).coerceIn(0f, 1f)
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = volIcon,
                    contentDescription = "Volume",
                    tint = if (isMuted) Color(0xFF71717A) else Color(0xFFE4E4E7),
                    modifier = Modifier.size(15.dp)
                )
            }

            MediaProgressScrubber(
                progress = volFrac,
                canSeek = true,
                accentColor = Color(0xFFE4E4E7),
                onSeekChange = { frac ->
                    isAdjustingVol = true
                    volFrac = frac.coerceIn(0f, 1f)
                    if (audioManager != null) {
                        val targetIdx = (minVol + volFrac * volSpan).roundToInt().coerceIn(minVol, maxVol)
                        if (targetIdx > minVol) lastNonZeroVol = targetIdx
                        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetIdx, 0)
                    }
                },
                onSeekFinished = { isAdjustingVol = false },
                modifier = Modifier
                    .weight(1f)
                    .height(22.dp)
                    .padding(horizontal = 8.dp),
                hapticsEnabled = hapticsEnabled
            )

            Text(
                text = "${(volFrac * 100).roundToInt()}%",
                color = Color(0xFFA1A1AA),
                fontSize = 9.5.sp,
                fontFamily = FontFamily.Monospace,
                style = TextStyle(fontFeatureSettings = "tnum"),
                modifier = Modifier.width(30.dp)
            )
        }
    }
}
