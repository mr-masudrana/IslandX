package com.islandx.app.feature.shelf

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PersistableBundle
import androidx.compose.runtime.Immutable
import com.islandx.app.feature.common.AppLaunchHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

enum class ShelfItemKind {
    OTP,
    URL,
    TEXT
}

@Immutable
data class ShelfItem(
    val id: String,
    val text: String,
    val previewLabel: String,
    val kind: ShelfItemKind,
    val pinned: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis()
)

/**
 * Magnetic Notch Drop Shelf manager holding up to 5 recent clips, URLs, and OTPs.
 * Stores non-sensitive text/URLs across restarts while keeping OTP codes in ephemeral RAM only,
 * and strictly ignores password/sensitive clips marked with EXTRA_IS_SENSITIVE.
 */
object DropShelfManager {

    const val MAX_SHELF_ITEMS = 5
    private const val PREF_KEY = "drop_shelf_items_json"
    private const val EXTRA_IS_SENSITIVE_COMPAT = "android.content.extra.IS_SENSITIVE"
    private val URL_REGEX = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)

    private val _itemsFlow = MutableStateFlow<List<ShelfItem>>(emptyList())
    val itemsFlow = _itemsFlow.asStateFlow()

    private var appContext: Context? = null
    private var clipboardListenerRegistered = false
    @Volatile
    private var autoCaptureEnabled = false

    private val clipListener = ClipboardManager.OnPrimaryClipChangedListener {
        if (!autoCaptureEnabled) return@OnPrimaryClipChangedListener
        val ctx = appContext ?: return@OnPrimaryClipChangedListener
        tryGrabSystemClipboard(ctx)
    }

    fun init(context: Context, autoCaptureClipboard: Boolean = false) {
        val ctx = context.applicationContext
        appContext = ctx
        if (_itemsFlow.value.isEmpty()) {
            loadPersistedItems(ctx)
        }
        setAutoCaptureEnabled(ctx, autoCaptureClipboard)
    }

    fun setAutoCaptureEnabled(context: Context, enabled: Boolean) {
        val ctx = context.applicationContext
        appContext = ctx
        autoCaptureEnabled = enabled
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        if (enabled && !clipboardListenerRegistered) {
            try {
                cm.addPrimaryClipChangedListener(clipListener)
                clipboardListenerRegistered = true
            } catch (_: Throwable) {
            }
        } else if (!enabled && clipboardListenerRegistered) {
            try {
                cm.removePrimaryClipChangedListener(clipListener)
            } catch (_: Throwable) {
            }
            clipboardListenerRegistered = false
        }
    }

    fun shutdown() {
        val ctx = appContext
        if (ctx != null && clipboardListenerRegistered) {
            try {
                val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.removePrimaryClipChangedListener(clipListener)
            } catch (_: Throwable) {
            }
        }
        clipboardListenerRegistered = false
    }

    fun isSensitiveClipDescription(description: ClipDescription?): Boolean {
        val extras = description?.extras ?: return false
        val apiKey = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ClipDescription.EXTRA_IS_SENSITIVE
        } else {
            EXTRA_IS_SENSITIVE_COMPAT
        }
        return extras.getBoolean(apiKey, false) || extras.getBoolean(EXTRA_IS_SENSITIVE_COMPAT, false)
    }

    fun tryGrabSystemClipboard(context: Context): ShelfItem? {
        return try {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
            if (isSensitiveClipDescription(cm.primaryClipDescription)) return null
            val clip = cm.primaryClip ?: return null
            if (isSensitiveClipDescription(clip.description)) return null
            if (clip.itemCount <= 0) return null
            val rawText = clip.getItemAt(0)?.coerceToText(context)?.toString()?.trim() ?: return null
            if (rawText.isBlank()) return null
            addCapturedText(text = rawText)
        } catch (_: Throwable) {
            null
        }
    }

    fun addOtpItem(code: String, provider: String) {
        val trimmedCode = code.trim()
        if (trimmedCode.isBlank()) return
        val label = if (provider.isNotBlank()) "$provider OTP" else "OTP Code"
        val item = ShelfItem(
            id = "otp_${trimmedCode}_${System.currentTimeMillis()}",
            text = trimmedCode,
            previewLabel = label,
            kind = ShelfItemKind.OTP,
            pinned = false
        )
        _itemsFlow.value = mergeShelfItem(_itemsFlow.value, item, MAX_SHELF_ITEMS)
        persistNonSensitive()
    }

    fun addCapturedText(text: String, sourceLabel: String = ""): ShelfItem? {
        val clean = text.trim()
        if (clean.isBlank()) return null
        val url = extractFirstUrl(clean)
        val effectiveText = url ?: clean
        val kind = classifyTextKind(effectiveText)
        val preview = buildPreviewLabel(effectiveText, kind, sourceLabel)
        val item = ShelfItem(
            id = "clip_${effectiveText.hashCode()}_${System.currentTimeMillis()}",
            text = effectiveText,
            previewLabel = preview,
            kind = kind
        )
        _itemsFlow.value = mergeShelfItem(_itemsFlow.value, item, MAX_SHELF_ITEMS)
        persistNonSensitive()
        return item
    }

    fun togglePin(id: String) {
        _itemsFlow.value = sortShelfItems(
            _itemsFlow.value.map { if (it.id == id) it.copy(pinned = !it.pinned) else it }
        )
        persistNonSensitive()
    }

    fun removeItem(id: String) {
        _itemsFlow.value = _itemsFlow.value.filterNot { it.id == id }
        persistNonSensitive()
    }

    fun clearUnpinned() {
        _itemsFlow.value = _itemsFlow.value.filter { it.pinned }
        persistNonSensitive()
    }

    fun copyToClipboard(context: Context, item: ShelfItem): Boolean {
        return try {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return false
            val clip = ClipData.newPlainText(item.previewLabel, item.text).apply {
                if (item.kind == ShelfItemKind.OTP && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    description.extras = PersistableBundle().apply {
                        putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
                    }
                }
            }
            cm.setPrimaryClip(clip)
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun openUrl(context: Context, url: String): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            AppLaunchHelper.launchIntent(context, intent)
        } catch (_: Throwable) {
            false
        }
    }

    fun extractFirstUrl(text: String): String? {
        return URL_REGEX.find(text)?.value?.trimEnd('.', ',', ')', ']')
    }

    fun classifyTextKind(text: String): ShelfItemKind {
        val t = text.trim()
        return when {
            URL_REGEX.containsMatchIn(t) -> ShelfItemKind.URL
            t.length in 4..8 && t.all { it.isDigit() } -> ShelfItemKind.OTP
            else -> ShelfItemKind.TEXT
        }
    }

    fun buildPreviewLabel(text: String, kind: ShelfItemKind, sourceLabel: String): String {
        return when (kind) {
            ShelfItemKind.URL -> try {
                java.net.URI(text).host?.removePrefix("www.")?.ifBlank { "Link" } ?: "Link"
            } catch (_: Throwable) {
                "Link"
            }
            ShelfItemKind.OTP -> if (sourceLabel.isNotBlank()) "$sourceLabel OTP" else "OTP Code"
            ShelfItemKind.TEXT -> if (sourceLabel.isNotBlank()) sourceLabel else "Clip"
        }
    }

    fun mergeShelfItem(
        existing: List<ShelfItem>,
        newItem: ShelfItem,
        maxItems: Int = MAX_SHELF_ITEMS
    ): List<ShelfItem> {
        val previousPin = existing.firstOrNull { it.text == newItem.text }?.pinned ?: false
        val deduped = existing.filterNot { it.text == newItem.text }
        val merged = listOf(newItem.copy(pinned = newItem.pinned || previousPin)) + deduped
        return sortShelfItems(merged).take(maxItems.coerceAtLeast(1))
    }

    private fun sortShelfItems(list: List<ShelfItem>): List<ShelfItem> {
        return list.sortedWith(
            compareByDescending<ShelfItem> { it.pinned }
                .thenByDescending { it.createdAtMs }
        )
    }

    private fun loadPersistedItems(context: Context) {
        try {
            val prefs = context.getSharedPreferences("dynamic_island_prefs", Context.MODE_PRIVATE)
            val raw = prefs.getString(PREF_KEY, null) ?: return
            val arr = JSONArray(raw)
            val loaded = ArrayList<ShelfItem>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val text = obj.optString("text", "")
                if (text.isBlank()) continue
                val kindName = obj.optString("kind", ShelfItemKind.TEXT.name)
                val kind = ShelfItemKind.entries.firstOrNull { it.name == kindName } ?: ShelfItemKind.TEXT
                if (kind == ShelfItemKind.OTP) continue
                loaded.add(
                    ShelfItem(
                        id = obj.optString("id", "clip_$i"),
                        text = text,
                        previewLabel = obj.optString("previewLabel", "Clip"),
                        kind = kind,
                        pinned = obj.optBoolean("pinned", false),
                        createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis())
                    )
                )
            }
            _itemsFlow.value = sortShelfItems(loaded).take(MAX_SHELF_ITEMS)
        } catch (_: Throwable) {
        }
    }

    private fun persistNonSensitive() {
        val ctx = appContext ?: return
        try {
            val arr = JSONArray()
            _itemsFlow.value.filter { it.kind != ShelfItemKind.OTP }.forEach { item ->
                arr.put(
                    JSONObject().apply {
                        put("id", item.id)
                        put("text", item.text)
                        put("previewLabel", item.previewLabel)
                        put("kind", item.kind.name)
                        put("pinned", item.pinned)
                        put("createdAtMs", item.createdAtMs)
                    }
                )
            }
            ctx.getSharedPreferences("dynamic_island_prefs", Context.MODE_PRIVATE)
                .edit()
                .putString(PREF_KEY, arr.toString())
                .apply()
        } catch (_: Throwable) {
        }
    }
}
