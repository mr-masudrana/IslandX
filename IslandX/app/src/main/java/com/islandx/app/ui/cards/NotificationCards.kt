package com.islandx.app.ui.cards

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.islandx.app.R
import com.islandx.app.engine.CutoutBounds
import com.islandx.app.engine.IslandActivity
import com.islandx.app.engine.NotificationMessageItem
import com.islandx.app.feature.notifications.NotificationExtractor
import com.islandx.app.ui.CutoutSplitRow
import com.islandx.app.ui.components.ChipButton
import com.islandx.app.ui.components.performIslandHaptic
import com.islandx.app.ui.components.rememberSafeImageBitmap
import kotlinx.coroutines.delay

private val GROUP_SENDER_PALETTE = listOf(
    Color(0xFF7DD3FC), // Arctic Sky
    Color(0xFF6EE7B7), // Sage Emerald
    Color(0xFFFDA4AF), // Warm Coral Rose
    Color(0xFFFCD34D), // Champagne Gold
    Color(0xFFC4B5FD), // Velvet Lavender
    Color(0xFF67E8F9)  // Cool Frost Cyan
)

internal fun senderHighlightColor(sender: String): Color {
    val clean = sender.trim().lowercase()
    if (clean == "you" || clean == "me") return Color(0xFF94A3B8)
    val h = clean.hashCode()
    val idx = ((h % GROUP_SENDER_PALETTE.size) + GROUP_SENDER_PALETTE.size) % GROUP_SENDER_PALETTE.size
    return GROUP_SENDER_PALETTE[idx]
}

internal data class GroupedSenderRun(
    val sender: String,
    val lines: List<String>,
    val includesLatest: Boolean
)

internal fun groupConsecutiveSenderRuns(
    messages: List<NotificationMessageItem>,
    showSender: Boolean
): List<GroupedSenderRun> {
    if (messages.isEmpty()) return emptyList()
    val runs = ArrayList<GroupedSenderRun>(messages.size)
    var currentSender = ""
    var currentLines = mutableListOf<String>()
    var currentHasLatest = false

    for (idx in messages.indices) {
        val msg = messages[idx]
        val cleanSender = if (showSender) formatCleanSender(msg.sender) else ""
        val body = msg.text
            .removePrefix("${msg.sender}: ")
            .removePrefix("$cleanSender: ")
            .trim()
            .ifEmpty { msg.text.trim() }
        if (body.isEmpty()) continue
        val isLatest = idx == messages.lastIndex

        if (currentLines.isNotEmpty() && cleanSender.equals(currentSender, ignoreCase = true)) {
            currentLines.add(body)
            if (isLatest) currentHasLatest = true
        } else {
            if (currentLines.isNotEmpty()) {
                runs.add(GroupedSenderRun(currentSender, currentLines, currentHasLatest))
            }
            currentSender = cleanSender
            currentLines = mutableListOf(body)
            currentHasLatest = isLatest
        }
    }
    if (currentLines.isNotEmpty()) {
        runs.add(GroupedSenderRun(currentSender, currentLines, currentHasLatest))
    }
    return runs
}

internal fun formatCompactNotificationPreview(
    rawText: String,
    rawSender: String,
    compactSender: String,
    fallbackTitle: String = ""
): String {
    var msg = rawText.trim()
    if (msg.isEmpty()) return ""
    val senderCandidates = listOf(rawSender.trim(), compactSender.trim(), fallbackTitle.trim())
        .filter { it.isNotEmpty() }
    for (prefixName in senderCandidates) {
        if (msg.startsWith("$prefixName:", ignoreCase = true)) {
            msg = msg.substring(prefixName.length + 1).trim()
            break
        }
    }
    return msg
}

internal fun formatCompactNotificationSender(raw: String): String {
    var cleaned = NotificationExtractor.sanitizeSenderLabel(raw)
    if (cleaned.isEmpty()) return ""
    val dotIdx = cleaned.indexOf(" · ")
    if (dotIdx > 0) {
        val left = cleaned.substring(0, dotIdx).trim()
        val right = cleaned.substring(dotIdx + 3).trim()
        if (left.isNotEmpty() && (right.startsWith("(") || right.contains(left, ignoreCase = true))) {
            cleaned = left
        }
    }
    val base = cleaned.substringBefore(" ·").substringBefore(" (").trim()
    return if (base.length > 10) base.substringBefore(" ").ifBlank { base } else base
}

private fun formatCleanSender(raw: String, compact: Boolean = false): String {
    var cleaned = NotificationExtractor.sanitizeSenderLabel(raw)
    val dotIdx = cleaned.indexOf(" · ")
    if (dotIdx > 0) {
        val left = cleaned.substring(0, dotIdx).trim()
        val right = cleaned.substring(dotIdx + 3).trim()
        if (left.isNotEmpty() && (right.startsWith("(") || right.contains(left, ignoreCase = true))) {
            cleaned = left
        }
    }
    if (!compact) return cleaned
    return formatCompactNotificationSender(cleaned)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NotificationDualWingContent(
    activity: IslandActivity,
    cutoutBounds: CutoutBounds,
    pillShiftXDp: Float,
    accentColor: Color,
    isRedacted: Boolean = false,
    maskOtpInCompact: Boolean = false
) {
    val payload = activity.content.notificationPayload
    val otpCode = if (isRedacted) null else payload?.otpCode
    // For OTP alerts (e.g. GitHub email in Gmail or bank SMS in Truecaller), always show the host app icon.
    val preferHostAppIcon = isRedacted || otpCode != null
    val badgeBitmap = if (preferHostAppIcon) (payload?.appIcon ?: payload?.avatar) else (payload?.avatar ?: payload?.appIcon)
    val badgeImage = rememberSafeImageBitmap(badgeBitmap)
    val count = payload?.messageCount ?: 1
    val isWhatsApp = payload?.packageName?.contains("whatsapp", ignoreCase = true) == true
    val badgeAccent = when {
        otpCode != null -> Color(0xFF30D158)
        isWhatsApp -> Color(0xFF25D366)
        else -> accentColor
    }
    val compactRawSender = payload?.senderName?.let { NotificationExtractor.sanitizeSenderLabel(it) }?.takeIf { it.isNotBlank() }
        ?: NotificationExtractor.sanitizeSenderLabel(activity.content.title).ifBlank { activity.content.appName }
    val senderTitle = if (isRedacted) {
        if (payload?.otpCode != null) "OTP" else activity.content.appName.ifBlank { "Notification" }
    } else if (otpCode != null) {
        "${payload?.otpProvider?.ifBlank { activity.content.appName } ?: "OTP"}"
    } else {
        formatCleanSender(compactRawSender, compact = true).ifBlank { activity.content.appName }
    }
    val latestText = if (isRedacted) {
        if (payload?.otpCode != null) "OTP hidden"
        else if (count > 1) "$count new messages" else "New message"
    } else if (otpCode != null && maskOtpInCompact) {
        "••••"
    } else {
        otpCode ?: formatCompactNotificationPreview(
            rawText = activity.content.subtitle,
            rawSender = compactRawSender,
            compactSender = senderTitle,
            fallbackTitle = activity.content.title
        ).ifBlank { activity.content.appName }
    }

    CutoutSplitRow(
        cutoutBounds = cutoutBounds,
        pillShiftXDp = pillShiftXDp,
        modifier = Modifier.fillMaxSize(),
        horizontalPadding = 7.dp,
        extraClearPaddingDp = 2f,
        leftContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (badgeImage != null) {
                    val badgeShape = if (!preferHostAppIcon && payload?.avatar != null) CircleShape else RoundedCornerShape(5.dp)
                    Image(
                        bitmap = badgeImage,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(18.dp)
                            .clip(badgeShape)
                            .border(0.75.dp, Color.White.copy(alpha = 0.24f), badgeShape)
                    )
                } else if (isRedacted) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = badgeAccent,
                        modifier = Modifier.size(15.dp)
                    )
                } else {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_ios_notification),
                        contentDescription = null,
                        tint = Color.Unspecified,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Spacer(Modifier.width(4.dp))
                Text(
                    text = senderTitle,
                    color = Color.White,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.2).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }
        },
        rightContent = {
            if (isRedacted) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = Color(0xFF9898A0),
                        modifier = Modifier.size(11.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = latestText,
                        color = Color(0xFFD4D4D8),
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                // Fixed-size SizeTransform prevents 120Hz layout bounce while consecutive messages slide cleanly
                AnimatedContent(
                    targetState = Pair(latestText, count),
                    transitionSpec = {
                        (slideInVertically(tween(200, easing = FastOutSlowInEasing)) { h -> (h * 0.85f).toInt() } +
                            fadeIn(tween(180, easing = FastOutSlowInEasing))) togetherWith
                            (slideOutVertically(tween(150, easing = FastOutLinearInEasing)) { h -> -(h * 0.75f).toInt() } +
                                fadeOut(tween(130, easing = FastOutLinearInEasing))) using
                            SizeTransform(clip = true) { _, _ -> snap() }
                    },
                    label = "compactMessageSlide"
                ) { (msgText, _) ->
                    Text(
                        text = msgText,
                        color = if (otpCode != null) Color(0xFF30D158) else Color(0xFFF4F4F6),
                        fontSize = if (otpCode != null) 12.sp else 11.5.sp,
                        fontFamily = if (otpCode != null) FontFamily.Monospace else FontFamily.Default,
                        fontWeight = if (otpCode != null) FontWeight.Bold else FontWeight.SemiBold,
                        style = if (otpCode != null) TextStyle(fontFeatureSettings = "tnum", letterSpacing = 0.8.sp) else TextStyle(letterSpacing = (-0.1).sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    )
}

@Composable
fun NotificationDropdownContent(
    activity: IslandActivity,
    headerHeight: Dp,
    cutoutBounds: CutoutBounds,
    accentColor: Color,
    showInlineReplyBox: Boolean,
    hapticsEnabled: Boolean,
    enableQuickReply: Boolean = true,
    isRedacted: Boolean = false,
    hasCarouselDots: Boolean = false,
    onToggleInlineReply: (Boolean) -> Unit,
    onCollapse: () -> Unit,
    onDismiss: () -> Unit,
    onOpenApp: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val payload = activity.content.notificationPayload
    val appIconBitmap = payload?.appIcon

    val isWhatsApp = payload?.packageName?.contains("whatsapp", ignoreCase = true) == true
    val effectiveAccent = if (isWhatsApp) Color(0xFF25D366) else accentColor

    var sentStatusText by remember(activity.id) { mutableStateOf<String?>(null) }
    var typedReply by remember(activity.id) { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(sentStatusText) {
        if (sentStatusText != null) {
            delay(750)
            sentStatusText = null
            onDismiss()
        }
    }

    LaunchedEffect(showInlineReplyBox) {
        if (showInlineReplyBox) {
            // Wait slightly across WindowManager focusability update + layout pass, then attach IME cleanly
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager
            for (waitMs in longArrayOf(60L, 120L, 180L)) {
                delay(waitMs)
                try {
                    focusRequester.requestFocus()
                    keyboardController?.show()
                    if (view.hasWindowFocus()) {
                        imm?.showSoftInput(view.findFocus() ?: view, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT)
                        break
                    }
                } catch (_: Exception) {
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                start = 16.dp,
                end = 16.dp,
                top = 5.dp,
                bottom = if (hasCarouselDots) 18.dp else 10.dp
            )
    ) {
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
                val cachedAppIcon = rememberSafeImageBitmap(appIconBitmap)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (cachedAppIcon != null) {
                        Image(
                            bitmap = cachedAppIcon,
                            contentDescription = null,
                            modifier = Modifier
                                .size(14.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                    } else {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_ios_notification),
                            contentDescription = null,
                            tint = Color.Unspecified,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    val appHeaderText = if (!isRedacted && payload?.accountHandle?.isNotBlank() == true) {
                        "${activity.content.appName.ifBlank { "Notification" }} · @${payload.accountHandle}"
                    } else {
                        activity.content.appName.ifBlank { "Notification" }
                    }
                    Text(
                        text = appHeaderText,
                        color = Color(0xFF9898A2),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            },
            rightContent = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (sentStatusText != null) "Sent ✓" else "now",
                        color = if (sentStatusText != null) Color(0xFF30D158) else Color(0xFF6E6E76),
                        fontSize = 10.5.sp,
                        fontWeight = if (sentStatusText != null) FontWeight.SemiBold else FontWeight.Normal
                    )
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowUp,
                        contentDescription = "Collapse",
                        tint = Color(0xFF6E6E76),
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        )

        Spacer(modifier = Modifier.height(4.dp))

        val otpCode = if (isRedacted) null else payload?.otpCode
        val threadMessages = remember(payload?.messages, isRedacted) {
            if (isRedacted) emptyList() else payload?.messages.orEmpty()
        }
        val showMultiThread = threadMessages.size > 1 && !showInlineReplyBox

        if (showMultiThread) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.KEYBOARD_TAP)
                        onOpenApp()
                    },
                verticalAlignment = Alignment.CenterVertically
            ) {
                val isContact = otpCode == null && payload?.avatar != null
                val displayIcon = rememberSafeImageBitmap(
                    if (otpCode != null) (payload?.appIcon ?: payload?.avatar) else (payload?.avatar ?: payload?.appIcon)
                )
                if (displayIcon != null) {
                    Image(
                        bitmap = displayIcon,
                        contentDescription = null,
                        contentScale = if (isContact) ContentScale.Crop else ContentScale.Fit,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(if (isContact) CircleShape else RoundedCornerShape(9.dp))
                            .border(0.6.dp, Color.White.copy(alpha = 0.14f), if (isContact) CircleShape else RoundedCornerShape(9.dp))
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(effectiveAccent.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_ios_notification),
                            contentDescription = null,
                            tint = Color.Unspecified,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                val cleanGroupTitle = payload?.conversationTitle?.takeIf { it.isNotBlank() }
                val headerDisplayTitle = cleanGroupTitle ?: formatCleanSender(activity.content.title)
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = headerDisplayTitle,
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.2).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    val totalCount = payload?.messageCount ?: threadMessages.size
                    val otpSourceApp = payload?.appName.orEmpty()
                    if (otpCode != null && otpSourceApp.isNotBlank() &&
                        !headerDisplayTitle.contains(otpSourceApp, ignoreCase = true)
                    ) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "via $otpSourceApp",
                            color = Color(0xFF94A3B8),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else if (otpCode == null && totalCount > 1) {
                        Spacer(Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(effectiveAccent.copy(alpha = 0.16f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "$totalCount",
                                color = effectiveAccent,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            val threadScroll = rememberScrollState()
            LaunchedEffect(threadMessages.size, activity.content.subtitle) {
                if (threadScroll.maxValue > 0) {
                    threadScroll.animateScrollTo(threadScroll.maxValue)
                }
            }

            val groupTitle = payload?.conversationTitle?.trim().orEmpty()
            val showItemSender = groupTitle.isNotBlank() ||
                threadMessages.asSequence()
                    .map { it.sender.trim().lowercase() }
                    .filter { it.isNotEmpty() && it != "you" && it != "me" }
                    .distinct()
                    .count() > 1
            val visibleMessages = remember(threadMessages) { threadMessages.takeLast(6) }
            val senderRuns = remember(visibleMessages, showItemSender) {
                groupConsecutiveSenderRuns(visibleMessages, showItemSender)
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 180.dp)
                    .verticalScroll(threadScroll)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.KEYBOARD_TAP)
                        onOpenApp()
                    },
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                senderRuns.forEach { run ->
                    val bodyColor = if (run.includesLatest) Color(0xFFF8FAFC) else Color(0xFFD6DCE6)
                    if (showItemSender && run.sender.isNotBlank()) {
                        val memberColor = senderHighlightColor(run.sender)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(2.5.dp)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(1.5.dp))
                                    .background(memberColor.copy(alpha = if (run.includesLatest) 0.90f else 0.55f))
                            )
                            Spacer(Modifier.width(9.dp))
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = run.sender,
                                    color = memberColor,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.1.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                run.lines.forEach { lineText ->
                                    Text(
                                        text = lineText,
                                        color = bodyColor,
                                        fontSize = 13.sp,
                                        lineHeight = 17.sp,
                                        maxLines = 4,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            run.lines.forEach { lineText ->
                                Text(
                                    text = lineText,
                                    color = bodyColor,
                                    fontSize = 13.sp,
                                    lineHeight = 17.sp,
                                    fontWeight = FontWeight.Normal,
                                    maxLines = 4,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        if (!isRedacted) {
                            performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.KEYBOARD_TAP)
                            onOpenApp()
                        } else {
                            performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.REJECT)
                        }
                    },
                verticalAlignment = Alignment.CenterVertically
            ) {
                val isContact = !isRedacted && otpCode == null && payload?.avatar != null
                val displayIcon = rememberSafeImageBitmap(
                    if (isRedacted || otpCode != null) (payload?.appIcon ?: payload?.avatar) else (payload?.avatar ?: payload?.appIcon)
                )

                if (displayIcon != null) {
                    if (isContact) {
                        Image(
                            bitmap = displayIcon,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .border(0.6.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                        )
                    } else {
                        Image(
                            bitmap = displayIcon,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF101116))
                                .border(0.6.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(10.dp))
                                .padding(2.dp)
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(effectiveAccent.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isRedacted) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = effectiveAccent,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_ios_notification),
                                contentDescription = null,
                                tint = Color.Unspecified,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val singleTitle = if (isRedacted) activity.content.appName.ifBlank { "Notification" } else formatCleanSender(activity.content.title)
                        Text(
                            text = singleTitle,
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = (-0.2).sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        val otpSourceApp = payload?.appName.orEmpty()
                        if (otpCode != null && otpSourceApp.isNotBlank() &&
                            !singleTitle.contains(otpSourceApp, ignoreCase = true)
                        ) {
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "via $otpSourceApp",
                                color = Color(0xFF94A3B8),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (isRedacted) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Notification hidden · Unlock to read",
                            color = Color(0xFF9898A2),
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else if (activity.content.subtitle.isNotBlank()) {
                        Spacer(modifier = Modifier.height(3.dp))
                        val singleBodyScroll = rememberScrollState()
                        val displayBody = formatCompactNotificationPreview(
                            rawText = activity.content.subtitle,
                            rawSender = payload?.senderName.orEmpty(),
                            compactSender = formatCleanSender(activity.content.title, compact = true),
                            fallbackTitle = activity.content.title
                        ).ifBlank { activity.content.subtitle }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (showInlineReplyBox) {
                                        Modifier
                                    } else {
                                        Modifier
                                            .heightIn(max = 172.dp)
                                            .verticalScroll(singleBodyScroll)
                                    }
                                )
                        ) {
                            Text(
                                text = displayBody,
                                color = Color(0xFFE8ECF2),
                                fontSize = 13.sp,
                                lineHeight = 17.5.sp,
                                fontWeight = FontWeight.Normal,
                                maxLines = if (showInlineReplyBox) 1 else 24,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        var otpCopied by remember(activity.id, otpCode) { mutableStateOf(false) }

        if (otpCode != null) {
            Spacer(modifier = Modifier.height(7.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(36.dp)
                    .clip(RoundedCornerShape(19.dp))
                    .background(if (otpCopied) Color(0xFF152E1E) else Color(0xFF121C17))
                    .border(0.85.dp, Color(0xFF30D158).copy(alpha = if (otpCopied) 0.85f else 0.45f), RoundedCornerShape(19.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        val clip = ClipData.newPlainText("OTP Code", otpCode).apply {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                description.extras = PersistableBundle().apply {
                                    putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
                                }
                            }
                        }
                        cm?.setPrimaryClip(clip)
                        performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.CONFIRM)
                        otpCopied = true
                    }
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = null,
                            tint = Color(0xFF30D158),
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (otpCopied) "Copied to clipboard ✓" else "Copy OTP",
                            color = if (otpCopied) Color(0xFF4ADE80) else Color(0xFFE4E4E7),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = otpCode,
                        color = Color(0xFF30D158),
                        fontSize = 13.5.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        style = TextStyle(fontFeatureSettings = "tnum", letterSpacing = 1.2.sp)
                    )
                }
            }
        }

        val hasReplyCapability = enableQuickReply &&
            !isRedacted &&
            payload?.replyRemoteInput != null &&
            payload.replyActionIntent != null
        val quickActions = remember(payload?.quickActions, isRedacted) {
            if (isRedacted) emptyList()
            else payload?.quickActions.orEmpty().filter { it.title.isNotBlank() }
        }
        val usesReplyCapsule = hasReplyCapability

        val actionBarKey = when {
            showInlineReplyBox && hasReplyCapability -> 2
            usesReplyCapsule -> 1
            quickActions.isNotEmpty() -> 0
            else -> -1
        }
        AnimatedContent(
            targetState = actionBarKey,
            transitionSpec = {
                (fadeIn(tween(185, easing = FastOutSlowInEasing)) +
                    slideInVertically(tween(195, easing = FastOutSlowInEasing)) { h ->
                        if (targetState > initialState) (h * 0.25f).toInt() else -(h * 0.25f).toInt()
                    }) togetherWith
                    (fadeOut(tween(115, easing = FastOutLinearInEasing)) +
                        slideOutVertically(tween(120, easing = FastOutLinearInEasing)) { h ->
                            if (targetState > initialState) -(h * 0.22f).toInt() else (h * 0.22f).toInt()
                        }) using SizeTransform(clip = false)
            },
            label = "notifActionSlotMorph"
        ) { modeKey ->
            if (modeKey == 2 && hasReplyCapability) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(modifier = Modifier.height(7.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(34.dp)
                            .clip(RoundedCornerShape(17.dp))
                            .background(Color(0xFF0E0F14))
                            .border(0.85.dp, effectiveAccent.copy(alpha = 0.55f), RoundedCornerShape(17.dp))
                            .padding(start = 14.dp, end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BasicTextField(
                            value = typedReply,
                            onValueChange = { typedReply = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = Color.White,
                                fontSize = 13.sp
                            ),
                            cursorBrush = SolidColor(effectiveAccent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(
                                onSend = {
                                    if (typedReply.isNotBlank() && payload != null && NotificationExtractor.sendQuickReply(context, payload, typedReply)) {
                                        performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.CONFIRM)
                                        keyboardController?.hide()
                                        onToggleInlineReply(false)
                                        sentStatusText = "SENT"
                                    }
                                }
                            ),
                            decorationBox = { inner ->
                                Box(contentAlignment = Alignment.CenterStart) {
                                    if (typedReply.isEmpty()) {
                                        Text(
                                            text = stringResource(R.string.reply_hint),
                                            color = Color(0xFF71717A),
                                            fontSize = 12.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    inner()
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(focusRequester)
                        )

                        if (typedReply.isEmpty()) {
                            listOf("👍", "OK", "Busy").forEach { preset ->
                                Box(
                                    modifier = Modifier
                                        .padding(end = 4.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(Color(0xFF1A1C24))
                                        .border(0.6.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(9.dp))
                                        .clickable {
                                            if (payload != null && NotificationExtractor.sendQuickReply(context, payload, preset)) {
                                                performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.CONFIRM)
                                                keyboardController?.hide()
                                                onToggleInlineReply(false)
                                                sentStatusText = "SENT"
                                            }
                                        }
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = preset,
                                        color = Color(0xFFD4D4DC),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }

                        IconButton(
                            onClick = {
                                keyboardController?.hide()
                                onToggleInlineReply(false)
                            },
                            modifier = Modifier.size(26.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Cancel",
                                tint = Color(0xFF8E8E93),
                                modifier = Modifier.size(15.dp)
                            )
                        }

                        Spacer(Modifier.width(4.dp))

                        val sendIconTint = when {
                            typedReply.isBlank() -> Color(0xFF6E6E76)
                            effectiveAccent.luminance() > 0.45f -> Color.Black
                            else -> Color.White
                        }
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(if (typedReply.isNotBlank()) effectiveAccent else Color(0xFF27272D))
                                .clickable(enabled = typedReply.isNotBlank()) {
                                    if (payload != null && NotificationExtractor.sendQuickReply(context, payload, typedReply)) {
                                        performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.CONFIRM)
                                        keyboardController?.hide()
                                        onToggleInlineReply(false)
                                        sentStatusText = "SENT"
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Send",
                                tint = sendIconTint,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }
            } else if (modeKey == 1) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(modifier = Modifier.height(7.dp))
                    val groupTarget = payload?.conversationTitle?.takeIf { it.isNotBlank() }
                    val replyLabel = formatCleanSender(groupTarget ?: activity.content.title, compact = true)
                    val replyPrompt = if (groupTarget != null) "Reply in $replyLabel" else "Reply to $replyLabel"
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(34.dp)
                            .clip(RoundedCornerShape(17.dp))
                            .background(Color(0xFF0E0F14))
                            .border(0.7.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(17.dp))
                            .clickable {
                                performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.KEYBOARD_TAP)
                                onToggleInlineReply(true)
                            }
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Reply,
                            contentDescription = null,
                            tint = Color(0xFFB4B4C2),
                            modifier = Modifier.size(14.5.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = replyPrompt,
                            color = Color(0xFFDDDDE5),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            } else if (modeKey == 0) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(modifier = Modifier.height(7.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        quickActions.forEach { action ->
                            ChipButton(
                                label = action.title,
                                accent = effectiveAccent,
                                highlighted = false,
                                onClick = {
                                    performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.CONFIRM)
                                    NotificationExtractor.invokeActionChip(action, context)
                                    onDismiss()
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
