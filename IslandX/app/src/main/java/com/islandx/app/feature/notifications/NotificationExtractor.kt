package com.islandx.app.feature.notifications

import android.app.Notification
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import com.islandx.app.engine.NotificationActionChip
import com.islandx.app.engine.NotificationMessageItem
import com.islandx.app.engine.NotificationPayload
import com.islandx.app.feature.common.AppLaunchHelper
import com.islandx.app.feature.common.ImageUtils

private const val MAX_STORED_MESSAGES = 6

data class ExtractedText(
    val senderName: String,
    val messageBody: String,
    val conversationTitle: String = "",
    val messageCount: Int = 1,
    val messages: List<NotificationMessageItem> = emptyList(),
    val accountHandle: String = "",
    val otpSearchText: String = ""
)

object NotificationExtractor {

    private val NOISY_PACKAGES = setOf(
        "android",
        "com.android.systemui",
        "com.vivo.daemonService",
        "com.iqoo.powersaving",
        "com.samsung.android.lool",
        "com.miui.securitycenter",
        "com.miui.powerkeeper",
        "com.oplus.battery",
        "com.coloros.safecenter"
    )

    private val TRANSFER_PROGRESS_PHRASES = listOf(
        "sending message",
        "sending messages",
        "sending media",
        "sending photo",
        "sending photos",
        "sending image",
        "sending images",
        "sending video",
        "sending videos",
        "sending audio",
        "sending voice",
        "sending file",
        "sending files",
        "sending document",
        "sending documents",
        "sending sticker",
        "sending gif",
        "sending...",
        "receiving ",
        "downloading",
        "uploading",
        "backing up",
        "backup in progress",
        "preparing backup",
        "finishing backup",
        "looking for backups",
        "restoring media",
        "checking for new messages",
        "finished downloading",
        "finished uploading",
        "media download"
    )

    fun isTransferProgressText(
        title: String?,
        text: String?,
        subText: String? = null,
        bigText: String? = null,
        hasMessagingStyle: Boolean = false
    ): Boolean {
        if (hasMessagingStyle) return false
        val combined = "${title.orEmpty()} ${text.orEmpty()} ${subText.orEmpty()} ${bigText.orEmpty()}"
            .trim()
            .lowercase()
        if (combined.isEmpty()) return false
        return TRANSFER_PROGRESS_PHRASES.any { combined.contains(it) }
    }

    private fun isBackgroundTransferOrProgress(
        notification: Notification,
        extras: Bundle,
        rawTitle: String?,
        rawText: String?
    ): Boolean {
        if (notification.category == Notification.CATEGORY_PROGRESS) return true
        if (extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE, false)) return true
        if (extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0) > 0) return true
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
        val hasMessagingStyle = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(notification) != null
        return isTransferProgressText(
            title = rawTitle,
            text = rawText,
            subText = subText,
            bigText = bigText,
            hasMessagingStyle = hasMessagingStyle
        )
    }

    private val GROUP_COUNT_SUFFIX_REGEX = Regex(
        """\s*(?:\(\s*(\d+)\s*(?:new\s+|unread\s+)?messages?\s*\)|\(\s*(\d+)\s*\)|:\s*\d+\s*(?:new\s+)?messages?)$""",
        RegexOption.IGNORE_CASE
    )
    private val COUNT_ONLY_LABEL_REGEX = Regex(
        """^\d+\s*(?:new\s+|unread\s+)?messages?$""",
        RegexOption.IGNORE_CASE
    )

    fun stripGroupCountSuffix(raw: String?): String {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return ""
        val stripped = GROUP_COUNT_SUFFIX_REGEX.replace(trimmed, "").trim()
        return stripped.ifBlank { trimmed }
    }

    private fun extractTrailingMessageCount(raw: String?): Int? {
        val trimmed = raw?.trim().orEmpty()
        val match = GROUP_COUNT_SUFFIX_REGEX.find(trimmed) ?: return null
        val numStr = match.groupValues.drop(1).firstOrNull { it.isNotBlank() } ?: return null
        return numStr.toIntOrNull()
    }

    data class ResolvedGroupMetadata(
        val displayTitle: String,
        val conversationTitle: String,
        val latestSender: String,
        val messageCount: Int
    )

    /**
     * Resolves clean group vs 1-on-1 DM titles across WhatsApp, Instagram, and Telegram so
     * group chats always prioritize the group name in expanded views without leaking individual
     * member names or "(7 messages)" suffixes into the title.
     */
    private val LEADING_SENDER_SYMBOL_REGEX = Regex("""^[\u21B3\u21B2\u21A9\u21AA\u27A4\u2022~\-|>\s]+""")
    private val TRAILING_SENDER_SYMBOL_REGEX = Regex("""[\u21B3\u21B2\u21A9\u21AA\u27A4\u2022~\-|<\s]+$""")
    private val NON_NAME_ARROW_ONLY_REGEX = Regex("""^[\u21B3\u21B2\u21A9\u21AA\u27A4\u2022~\-|><=:;,.\s]+$""")

    fun sanitizeSenderLabel(raw: String?): String {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return ""
        val cleaned = TRAILING_SENDER_SYMBOL_REGEX.replace(
            LEADING_SENDER_SYMBOL_REGEX.replace(trimmed, ""),
            ""
        ).trim()
        if (cleaned.isEmpty() || cleaned.equals("null", ignoreCase = true)) return ""
        if (NON_NAME_ARROW_ONLY_REGEX.matches(cleaned)) return ""
        return cleaned
    }

    internal fun stripMultiAccountPrefix(
        rawName: String?,
        knownAccountName: String = "",
        isInstagram: Boolean = false
    ): Pair<String, String> {
        val cleaned = sanitizeSenderLabel(rawName)
        val knownClean = sanitizeSenderLabel(knownAccountName)
        if (cleaned.isEmpty()) return "" to knownClean
        if (knownClean.isNotEmpty() && cleaned.equals(knownClean, ignoreCase = true)) {
            return "" to knownClean
        }
        val colonIdx = cleaned.indexOf(':')
        if (colonIdx in 1..32 && colonIdx < cleaned.length - 1 && !cleaned.contains("http", ignoreCase = true)) {
            val prefix = sanitizeSenderLabel(cleaned.substring(0, colonIdx))
            val rest = sanitizeSenderLabel(cleaned.substring(colonIdx + 1))
            if (prefix.isNotBlank() && rest.isNotBlank()) {
                val matchesKnown = knownClean.isNotEmpty() && prefix.equals(knownClean, ignoreCase = true)
                val looksLikeIgHandle = isInstagram && !prefix.contains(' ') && prefix.length >= 3
                if (matchesKnown || looksLikeIgHandle) {
                    return rest to prefix
                }
            }
        }
        if (knownClean.isNotEmpty()) {
            val suffixDot = " · $knownClean"
            val suffixParen = " ($knownClean)"
            when {
                cleaned.endsWith(suffixDot, ignoreCase = true) ->
                    return cleaned.substring(0, cleaned.length - suffixDot.length).trim() to knownClean
                cleaned.endsWith(suffixParen, ignoreCase = true) ->
                    return cleaned.substring(0, cleaned.length - suffixParen.length).trim() to knownClean
            }
        }
        return cleaned to knownClean
    }

    internal fun splitEmbeddedSenderPrefix(
        rawText: String,
        preferredSender: String = "",
        appName: String = "",
        convTitle: String = ""
    ): Pair<String, String> {
        val trimmed = rawText.trim()
        val colonIdx = trimmed.indexOf(':')
        if (colonIdx !in 1..32 || colonIdx >= trimmed.length - 1) {
            return preferredSender to trimmed
        }
        val leftRaw = trimmed.substring(0, colonIdx)
        val rightBody = trimmed.substring(colonIdx + 1).trim()
        if (rightBody.isEmpty() || leftRaw.contains('\n') || leftRaw.contains("http", ignoreCase = true)) {
            return preferredSender to trimmed
        }
        val candSender = sanitizeSenderLabel(leftRaw)
        if (candSender.isBlank() || candSender.all { it.isDigit() }) {
            return preferredSender to trimmed
        }
        val prefClean = sanitizeSenderLabel(preferredSender)
        val shouldAdopt = prefClean.isBlank() ||
            prefClean.equals(candSender, ignoreCase = true) ||
            (appName.isNotBlank() && prefClean.equals(appName, ignoreCase = true)) ||
            (convTitle.isNotBlank() && prefClean.equals(convTitle, ignoreCase = true))
        return if (shouldAdopt) {
            candSender to rightBody
        } else {
            prefClean to trimmed
        }
    }

    fun resolveMessagingTitles(
        convTitle: String?,
        fallbackTitle: String?,
        latestSender: String,
        extractedCount: Int,
        distinctSendersCount: Int = 1,
        appName: String = ""
    ): ResolvedGroupMetadata {
        val rawConv = convTitle?.trim().orEmpty()
        val rawFallback = fallbackTitle?.trim().orEmpty()
        val cleanConv = sanitizeSenderLabel(stripGroupCountSuffix(rawConv))
        val cleanFallback = sanitizeSenderLabel(stripGroupCountSuffix(rawFallback))
        val cleanLatest = sanitizeSenderLabel(latestSender)

        val suffixCount = extractTrailingMessageCount(rawConv)
            ?: extractTrailingMessageCount(rawFallback)
            ?: 0
        val resolvedCount = maxOf(extractedCount, suffixCount, 1)

        val candidateGroup = when {
            cleanConv.isNotBlank() &&
                !cleanConv.equals(appName, ignoreCase = true) &&
                !COUNT_ONLY_LABEL_REGEX.matches(cleanConv) -> cleanConv
            cleanFallback.isNotBlank() &&
                !COUNT_ONLY_LABEL_REGEX.matches(cleanFallback) &&
                !cleanFallback.equals(appName, ignoreCase = true) &&
                (distinctSendersCount > 1 ||
                    (cleanLatest.isNotBlank() &&
                        !cleanLatest.equals(cleanFallback, ignoreCase = true) &&
                        !cleanFallback.contains(cleanLatest, ignoreCase = true))) -> cleanFallback
            rawFallback.contains(" · ") -> {
                val afterDot = sanitizeSenderLabel(stripGroupCountSuffix(rawFallback.substringAfter(" · ")))
                if (afterDot.isNotBlank() && !COUNT_ONLY_LABEL_REGEX.matches(afterDot)) afterDot else ""
            }
            rawFallback.contains(" in ", ignoreCase = true) -> {
                val afterIn = sanitizeSenderLabel(stripGroupCountSuffix(rawFallback.substringAfter(" in ")))
                if (afterIn.isNotBlank() && !COUNT_ONLY_LABEL_REGEX.matches(afterIn)) afterIn else ""
            }
            else -> ""
        }

        val isGroup = candidateGroup.isNotBlank() &&
            (cleanLatest.isBlank() || !candidateGroup.equals(cleanLatest, ignoreCase = true) || distinctSendersCount > 1)

        return if (isGroup) {
            ResolvedGroupMetadata(
                displayTitle = candidateGroup,
                conversationTitle = candidateGroup,
                latestSender = cleanLatest.ifBlank { candidateGroup },
                messageCount = resolvedCount
            )
        } else {
            val dmSender = cleanLatest.ifBlank { cleanFallback.ifBlank { appName } }
            ResolvedGroupMetadata(
                displayTitle = dmSender,
                conversationTitle = "",
                latestSender = dmSender,
                messageCount = resolvedCount
            )
        }
    }

    fun isMissedCallNotification(category: String?, title: String?, text: String?): Boolean {
        if (category == Notification.CATEGORY_MISSED_CALL) return true
        val combined = "${title.orEmpty()} ${text.orEmpty()}".trim().lowercase()
        return combined.contains("missed call") ||
            combined.contains("missed calls") ||
            combined.contains("missed voice") ||
            combined.contains("missed video")
    }

    fun shouldIgnore(sbn: StatusBarNotification, ownPackage: String): Boolean {
        val pkg = sbn.packageName ?: return true
        if (pkg == ownPackage) return true
        if (pkg in NOISY_PACKAGES) return true

        val notification = sbn.notification ?: return true
        val flags = notification.flags
        val category = notification.category
        val extras = notification.extras ?: return true
        val rawTitle = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val rawText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
        val isMissedCall = isMissedCallNotification(category, rawTitle, rawText)
        val hasContentText = !rawText.isNullOrBlank() || !rawTitle.isNullOrBlank()
        if ((flags and Notification.FLAG_GROUP_SUMMARY) != 0 && !(isMissedCall && hasContentText)) {
            return true
        }
        if ((flags and Notification.FLAG_ONGOING_EVENT) != 0) return true

        if ((category == Notification.CATEGORY_CALL && !isMissedCall) ||
            category == Notification.CATEGORY_TRANSPORT ||
            category == Notification.CATEGORY_PROGRESS ||
            category == Notification.CATEGORY_SERVICE ||
            category == Notification.CATEGORY_SYSTEM
        ) {
            return true
        }

        if (extras.containsKey(Notification.EXTRA_MEDIA_SESSION)) return true
        if (isBackgroundTransferOrProgress(notification, extras, rawTitle, rawText)) return true

        return false
    }

    /**
     * Checks if a status-bar notification represents a real unread alert or missed call for
     * subtle Idle Pill indicators (preserving group summaries cleanly for downstream deduplication).
     */
    fun isIdleAmbientCandidate(sbn: StatusBarNotification, ownPackage: String): Boolean {
        val pkg = sbn.packageName ?: return false
        if (pkg == ownPackage || pkg in NOISY_PACKAGES) return false
        val notification = sbn.notification ?: return false
        val flags = notification.flags
        if ((flags and Notification.FLAG_ONGOING_EVENT) != 0) return false
        val category = notification.category
        val extras = notification.extras ?: return false
        val rawTitle = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val rawText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
        val isMissed = isMissedCallNotification(category, rawTitle, rawText)
        if ((category == Notification.CATEGORY_CALL && !isMissed) ||
            category == Notification.CATEGORY_TRANSPORT ||
            category == Notification.CATEGORY_PROGRESS ||
            category == Notification.CATEGORY_SERVICE ||
            category == Notification.CATEGORY_SYSTEM
        ) {
            return false
        }
        if (extras.containsKey(Notification.EXTRA_MEDIA_SESSION)) return false
        if (isBackgroundTransferOrProgress(notification, extras, rawTitle, rawText)) return false
        return true
    }

    fun extractPreviewThread(sbn: StatusBarNotification, fallbackAppName: String): ExtractedText? {
        val notification = sbn.notification ?: return null
        val extras = notification.extras ?: return null
        return extractTextFromNotification(notification, extras, fallbackAppName, sbn.packageName ?: "")
    }

    fun extract(context: Context, sbn: StatusBarNotification): NotificationPayload? {
        val notification = sbn.notification ?: return null
        val extras = notification.extras ?: return null
        val pkg = sbn.packageName

        val appName = ImageUtils.getAppLabel(context, pkg, fallback = "Notification")

        val extractedText = extractTextFromNotification(notification, extras, appName, pkg)
            ?: return null

        val appIcon = ImageUtils.getAppIconBitmap(context, pkg, sizePx = 64)
        var avatar: Bitmap? = null

        // Try person icon from MessagingStyle first, then notification large icon
        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(notification)
        val personIcon = style?.messages?.lastOrNull()?.person?.icon
        if (personIcon != null) {
            try {
                val drawable = personIcon.toIcon(context).loadDrawable(context)
                avatar = ImageUtils.drawableToBitmap(drawable, sizePx = 96)
            } catch (_: Exception) {
            }
        }
        if (avatar == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                val largeIcon = notification.getLargeIcon()
                if (largeIcon != null) {
                    avatar = ImageUtils.drawableToBitmap(largeIcon.loadDrawable(context), sizePx = 96)
                }
            } catch (_: Exception) {
            }
        }

        var replyRemoteInput: RemoteInput? = null
        var replyActionIntent: android.app.PendingIntent? = null
        var replyLabel = "Reply"
        val quickActions = mutableListOf<NotificationActionChip>()

        notification.actions?.forEach { action ->
            val remoteInputs = action.remoteInputs
            val actionIntent = action.actionIntent
            if (remoteInputs != null && remoteInputs.isNotEmpty() && actionIntent != null) {
                if (replyRemoteInput == null) {
                    replyRemoteInput = remoteInputs.first()
                    replyActionIntent = actionIntent
                    val label = action.title?.toString()?.trim()
                    if (!label.isNullOrEmpty()) {
                        replyLabel = label
                    }
                }
            } else if (actionIntent != null && !action.title.isNullOrBlank()) {
                if (quickActions.size < 2) {
                    quickActions.add(
                        NotificationActionChip(
                            title = action.title.toString().trim(),
                            intent = actionIntent
                        )
                    )
                }
            }
        }

        val isMissed = isMissedCallNotification(
            notification.category,
            extractedText.senderName,
            extractedText.messageBody
        )
        val accentColor = if (isMissed) {
            0xFFFF453A.toInt()
        } else {
            if (appIcon != null) {
                ImageUtils.getAppAccentArgb(pkg, appIcon)
            } else {
                ImageUtils.extractVividAccentArgb(avatar)
            }
        }

        return NotificationPayload(
            sbnKey = sbn.key,
            packageName = pkg,
            appName = appName,
            conversationTitle = extractedText.conversationTitle,
            senderName = extractedText.senderName,
            latestMessage = extractedText.messageBody,
            messageCount = extractedText.messageCount,
            messages = extractedText.messages,
            avatar = avatar,
            appIcon = appIcon,
            accentColorArgb = accentColor,
            replyRemoteInput = replyRemoteInput,
            replyActionIntent = replyActionIntent,
            replyActionLabel = replyLabel,
            quickActions = quickActions,
            contentIntent = notification.contentIntent,
            postTimeMs = sbn.postTime,
            accountHandle = extractedText.accountHandle,
            otpSearchText = extractedText.otpSearchText
        )
    }

    /**
     * Parses Notification.EXTRA_TEXT_LINES (e.g. "Mom: Heading home?" or plain lines) into structured messages.
     */
    fun extractMessagesFromLines(
        lines: List<String>?,
        fallbackSender: String
    ): List<NotificationMessageItem> {
        if (lines.isNullOrEmpty()) return emptyList()
        val parsed = ArrayList<NotificationMessageItem>(MAX_STORED_MESSAGES)
        val cleanFallback = sanitizeSenderLabel(fallbackSender)
        lines.asSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toList()
            .takeLast(MAX_STORED_MESSAGES)
            .forEach { rawLine ->
                val (lineSender, lineBody) = splitEmbeddedSenderPrefix(
                    rawText = rawLine,
                    preferredSender = ""
                )
                parsed.add(
                    NotificationMessageItem(
                        sender = lineSender.ifBlank { cleanFallback },
                        text = lineBody
                    )
                )
            }
        return parsed
    }

    /**
     * Pure extraction logic separated cleanly for JVM unit testing.
     */
    fun extractTextFromExtras(
        rawTitle: String?,
        rawText: String?,
        bigText: String?,
        inboxLines: List<String>?,
        appName: String,
        pkg: String = "",
        subText: String? = null
    ): ExtractedText? {
        val isInstagram = pkg.contains("instagram", ignoreCase = true) ||
            appName.equals("Instagram", ignoreCase = true)
        val rawSub = subText?.trim().orEmpty()
        var detectedAccount = if (isInstagram &&
            rawSub.isNotBlank() &&
            !rawSub.contains(' ') &&
            !rawSub.contains("message", ignoreCase = true) &&
            !rawSub.contains("unread", ignoreCase = true)
        ) {
            rawSub
        } else {
            ""
        }
        val baseTitleStripped = stripGroupCountSuffix(rawTitle)
        val (titleNoAccount, accFromTitle) = stripMultiAccountPrefix(baseTitleStripped, detectedAccount, isInstagram)
        if (accFromTitle.isNotBlank()) detectedAccount = accFromTitle
        val cleanTitle = titleNoAccount.ifBlank { sanitizeSenderLabel(baseTitleStripped) }
        val fallbackSender = cleanTitle.ifBlank { appName }
        val nonBlankInbox = inboxLines?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()

        val cleanedInbox = nonBlankInbox.map { line ->
            val colonIdx = line.indexOf(':')
            if (colonIdx in 1..32 && colonIdx < line.length - 1) {
                val rawPrefix = line.substring(0, colonIdx)
                val rightPart = line.substring(colonIdx + 1).trim()
                val (strippedSender, acc) = stripMultiAccountPrefix(rawPrefix, detectedAccount, isInstagram)
                if (acc.isNotBlank()) detectedAccount = acc
                when {
                    strippedSender.isNotBlank() && !strippedSender.equals(rawPrefix.trim(), ignoreCase = true) ->
                        "$strippedSender: $rightPart"
                    strippedSender.isBlank() && acc.isNotBlank() ->
                        rightPart
                    else -> line
                }
            } else {
                line
            }
        }

        val parsedMessages = when {
            cleanedInbox.isNotEmpty() -> extractMessagesFromLines(cleanedInbox, fallbackSender)
            !bigText.isNullOrBlank() && bigText.contains('\n') -> {
                extractMessagesFromLines(bigText.lines(), fallbackSender)
            }
            else -> emptyList()
        }

        val rawBody = bigText?.takeIf { it.isNotBlank() }?.trim()
            ?: nonBlankInbox.lastOrNull()
            ?: rawText?.takeIf { it.isNotBlank() }?.trim()
            ?: ""

        if (cleanTitle.isBlank() && rawBody.isBlank()) return null

        val (singleSenderRaw, cleanSingleBody) = if (parsedMessages.isEmpty() && rawBody.isNotEmpty()) {
            splitEmbeddedSenderPrefix(
                rawText = rawBody,
                preferredSender = fallbackSender,
                appName = appName
            )
        } else {
            fallbackSender to rawBody
        }
        val singleSender = stripMultiAccountPrefix(singleSenderRaw, detectedAccount, isInstagram).first
            .ifBlank { fallbackSender }
        val body = if (parsedMessages.isEmpty()) cleanSingleBody else rawBody

        val finalMessages = if (parsedMessages.isNotEmpty()) {
            parsedMessages
        } else if (body.isNotBlank()) {
            listOf(NotificationMessageItem(sender = singleSender, text = body))
        } else {
            emptyList()
        }

        val cleanGroupConv = if (parsedMessages.isNotEmpty() &&
            cleanTitle.isNotBlank() &&
            !cleanTitle.equals(appName, ignoreCase = true) &&
            !cleanTitle.equals(detectedAccount, ignoreCase = true) &&
            !COUNT_ONLY_LABEL_REGEX.matches(stripGroupCountSuffix(cleanTitle))
        ) {
            val stripped = stripMultiAccountPrefix(stripGroupCountSuffix(cleanTitle), detectedAccount, isInstagram).first
            val distinctSenders = parsedMessages.map { it.sender.lowercase() }.distinct()
            val isGroup = stripped.isNotBlank() && (
                distinctSenders.size > 1 ||
                    distinctSenders.any { !it.equals(stripped, ignoreCase = true) }
                )
            if (isGroup) stripped else ""
        } else {
            ""
        }
        val inferredCount = maxOf(
            nonBlankInbox.size,
            finalMessages.size,
            extractTrailingMessageCount(rawTitle) ?: 1
        )

        val otpCorpus = buildOtpSearchCorpus(
            listOfNotNull(
                rawTitle,
                rawText,
                bigText,
                rawSub.takeIf { it.isNotBlank() }
            ) + nonBlankInbox
        )

        return ExtractedText(
            senderName = if (cleanGroupConv.isNotBlank()) {
                parsedMessages.last().sender
            } else {
                singleSender
            },
            messageBody = body,
            conversationTitle = cleanGroupConv,
            messageCount = inferredCount,
            messages = finalMessages,
            accountHandle = detectedAccount,
            otpSearchText = otpCorpus
        )
    }

    private fun buildOtpSearchCorpus(parts: List<String>): String {
        val seen = LinkedHashSet<String>()
        for (part in parts) {
            val trimmed = part.trim()
            if (trimmed.isNotEmpty()) seen.add(trimmed)
        }
        return seen.joinToString("\n")
    }

    private fun extractTextFromNotification(
        notification: Notification,
        extras: Bundle,
        appName: String,
        pkg: String = ""
    ): ExtractedText? {
        val isInstagram = pkg.contains("instagram", ignoreCase = true) ||
            appName.equals("Instagram", ignoreCase = true)
        val rawSub = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim().orEmpty()
        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(notification)
        if (style != null && style.messages.isNotEmpty()) {
            val rawConvTitle = style.conversationTitle?.toString()?.trim()
                ?: extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()?.trim()
                ?: ""
            val fallbackSenderRaw = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim() ?: appName
            val rawSelfName = style.user.name?.toString()?.trim().orEmpty()

            // Collect all own-account identifiers independently (displayName alone
            // must not short-circuit probing "<handle>: <sender>" like "user_handle: Alex").
            val selfNames = HashSet<String>(4)
            if (rawSelfName.isNotBlank() &&
                !rawSelfName.equals("You", ignoreCase = true) &&
                !rawSelfName.equals("Me", ignoreCase = true)
            ) {
                selfNames.add(rawSelfName.lowercase())
            }
            var detectedHandle = ""
            if (isInstagram &&
                rawSub.isNotBlank() &&
                !rawSub.contains(' ') &&
                !rawSub.contains("message", ignoreCase = true) &&
                !rawSub.contains("unread", ignoreCase = true)
            ) {
                detectedHandle = rawSub
                selfNames.add(rawSub.lowercase())
            }

            // Always probe fallback title & message person names for "<account_handle>: <sender>"
            val accFromTitle = stripMultiAccountPrefix(
                stripGroupCountSuffix(fallbackSenderRaw),
                detectedHandle,
                isInstagram = isInstagram
            ).second
            if (accFromTitle.isNotBlank()) {
                detectedHandle = accFromTitle
                selfNames.add(accFromTitle.lowercase())
            }
            for (msg in style.messages) {
                val accFromMsg = stripMultiAccountPrefix(
                    msg.person?.name?.toString(),
                    detectedHandle,
                    isInstagram = isInstagram
                ).second
                if (accFromMsg.isNotBlank()) {
                    if (detectedHandle.isBlank()) detectedHandle = accFromMsg
                    selfNames.add(accFromMsg.lowercase())
                }
            }

            val convWithoutSuffix = stripGroupCountSuffix(rawConvTitle)
            val cleanConvStripped = stripMultiAccountPrefix(convWithoutSuffix, detectedHandle, isInstagram).first
            val cleanFallbackStripped = stripMultiAccountPrefix(
                stripGroupCountSuffix(fallbackSenderRaw),
                detectedHandle,
                isInstagram
            ).first

            val recentMessages = style.messages
                .asSequence()
                .mapNotNull { msg ->
                    val rawMsgText = msg.text?.toString()?.trim().orEmpty()
                    if (rawMsgText.isEmpty()) return@mapNotNull null
                    val rawPersonRaw = msg.person?.name?.toString()?.trim().orEmpty()
                    val (personNoAccount, foundAcc) = stripMultiAccountPrefix(rawPersonRaw, detectedHandle, isInstagram)
                    if (foundAcc.isNotBlank()) {
                        if (detectedHandle.isBlank()) detectedHandle = foundAcc
                        selfNames.add(foundAcc.lowercase())
                    }

                    val isExplicitSelf = rawPersonRaw.equals("You", ignoreCase = true) ||
                        rawPersonRaw.equals("Me", ignoreCase = true) ||
                        (rawSelfName.isNotBlank() &&
                            rawPersonRaw.equals(rawSelfName, ignoreCase = true) &&
                            !rawPersonRaw.contains(":"))

                    val textNoAccount = if (detectedHandle.isNotBlank() &&
                        rawMsgText.startsWith("$detectedHandle:", ignoreCase = true)
                    ) {
                        rawMsgText.substring(detectedHandle.length + 1).trim()
                    } else {
                        rawMsgText
                    }

                    val preferred = when {
                        isExplicitSelf -> "You"
                        personNoAccount.isNotBlank() -> personNoAccount
                        else -> cleanFallbackStripped.ifBlank { cleanConvStripped.ifBlank { appName } }
                    }
                    val (splitSender, cleanBody) = splitEmbeddedSenderPrefix(
                        rawText = textNoAccount,
                        preferredSender = preferred,
                        appName = appName,
                        convTitle = cleanConvStripped
                    )
                    val finalSender = stripMultiAccountPrefix(splitSender, detectedHandle, isInstagram).first
                        .ifBlank { if (isExplicitSelf) "You" else cleanFallbackStripped.ifBlank { appName } }
                    NotificationMessageItem(
                        sender = finalSender,
                        text = cleanBody,
                        timestampMs = msg.timestamp
                    )
                }
                .toList()

            if (recentMessages.isNotEmpty()) {
                val capped = recentMessages.takeLast(MAX_STORED_MESSAGES)
                val last = capped.last()
                val preferredSender = capped.lastOrNull { m ->
                    val s = m.sender.trim()
                    s.isNotBlank() &&
                        !s.equals("You", ignoreCase = true) &&
                        !s.equals("Me", ignoreCase = true) &&
                        s.lowercase() !in selfNames
                }?.sender ?: last.sender
                val distinctOtherSendersCount = recentMessages.asSequence()
                    .map { it.sender.trim().lowercase() }
                    .filter { it.isNotEmpty() && it != "you" && it != "me" && it !in selfNames }
                    .distinct()
                    .count()

                // Critical: On Instagram multi-account 1-on-1 DMs, android.isGroupConversation is false
                // and conversationTitle holds the own handle (e.g. "user_handle"), NOT a group chat.
                val convLower = cleanConvStripped.trim().lowercase()
                val isConvOwnAccount = convLower.isNotBlank() && (
                    convLower in selfNames ||
                        (!style.isGroupConversation && distinctOtherSendersCount <= 1 && !convLower.equals(preferredSender, ignoreCase = true))
                    )
                if (isConvOwnAccount && detectedHandle.isBlank()) {
                    detectedHandle = cleanConvStripped.trim()
                }
                val safeConvForResolve = if (isConvOwnAccount) "" else cleanConvStripped
                val suffixCount = maxOf(
                    extractTrailingMessageCount(rawConvTitle) ?: 0,
                    extractTrailingMessageCount(fallbackSenderRaw) ?: 0
                )
                val resolved = resolveMessagingTitles(
                    convTitle = safeConvForResolve,
                    fallbackTitle = cleanFallbackStripped.ifBlank { preferredSender },
                    latestSender = preferredSender,
                    extractedCount = recentMessages.size,
                    distinctSendersCount = distinctOtherSendersCount.coerceAtLeast(1),
                    appName = appName
                )
                val rawTextFallback = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
                val bigTextFallback = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
                val summaryFallback = extras.getCharSequence(Notification.EXTRA_SUMMARY_TEXT)?.toString()
                val linesFallback = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
                    ?.mapNotNull { it?.toString() }
                    .orEmpty()
                val otpCorpus = buildOtpSearchCorpus(
                    listOfNotNull(fallbackSenderRaw, rawConvTitle, rawTextFallback, bigTextFallback, summaryFallback, rawSub) +
                        linesFallback +
                        recentMessages.map { "${it.sender}: ${it.text}" }
                )
                return ExtractedText(
                    senderName = resolved.latestSender,
                    messageBody = last.text,
                    conversationTitle = resolved.conversationTitle,
                    messageCount = maxOf(resolved.messageCount, suffixCount),
                    messages = capped,
                    accountHandle = detectedHandle,
                    otpSearchText = otpCorpus
                )
            }
        }

        val rawTitle = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val rawText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
        val lines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.mapNotNull { it?.toString() }

        return extractTextFromExtras(rawTitle, rawText, bigText, lines, appName, pkg, rawSub)
    }

    fun sendQuickReply(context: Context, payload: NotificationPayload, replyText: String): Boolean {
        val remoteInput = payload.replyRemoteInput ?: return false
        val intent = payload.replyActionIntent ?: return false
        val trimmed = replyText.trim()
        if (trimmed.isEmpty()) return false

        return try {
            val fillIn = Intent()
            val results = Bundle().apply {
                putCharSequence(remoteInput.resultKey, trimmed)
            }
            RemoteInput.addResultsToIntent(arrayOf(remoteInput), fillIn, results)
            RemoteInput.setResultsSource(fillIn, RemoteInput.SOURCE_FREE_FORM_INPUT)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val opts = android.app.ActivityOptions.makeBasic()
                    .setPendingIntentBackgroundActivityStartMode(
                        android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                    )
                    .toBundle()
                intent.send(context, 0, fillIn, null, null, null, opts)
            } else {
                intent.send(context, 0, fillIn)
            }
            true
        } catch (e: Exception) {
            android.util.Log.w("NotificationExtractor", "Quick reply send failed: ${e.message}", e)
            false
        }
    }

    fun invokeActionChip(chip: NotificationActionChip, context: Context? = null): Boolean {
        if (context != null) {
            return AppLaunchHelper.sendActionPendingIntent(context, chip.intent)
        }
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val opts = android.app.ActivityOptions.makeBasic()
                    .setPendingIntentBackgroundActivityStartMode(
                        android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                    )
                    .toBundle()
                chip.intent.send(null, 0, null, null, null, null, opts)
            } else {
                chip.intent.send()
            }
            true
        } catch (_: Exception) {
            false
        }
    }
}
