package com.islandx.app.feature.live

import android.app.Notification
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import com.islandx.app.engine.LiveActivityPayload
import com.islandx.app.engine.NotificationActionChip
import com.islandx.app.feature.common.ImageUtils

object LiveActivityExtractor {

    const val MAPS_PACKAGE = "com.google.android.apps.maps"

    private val CLOCK_PACKAGES = setOf(
        "com.google.android.deskclock",
        "com.android.deskclock",
        "com.sec.android.app.clockpackage",
        "com.oneplus.deskclock",
        "com.coloros.alarmclock",
        "com.oplus.alarmclock",
        "com.vivo.timer",
        "com.bbk.timer",
        "com.motorola.timeweatherwidget",
        "com.nothing.clock"
    )

    private val DELIVERY_RIDE_PACKAGES = setOf(
        "in.swiggy.android",
        "com.application.zomato",
        "com.ubercab",
        "com.ubercab.eats",
        "com.olacabs.customer",
        "com.rapido.passenger",
        "com.dd.doordash",
        "com.deliveroo.orderapp",
        "me.lyft.android",
        "ee.mtakso.client",
        "com.grabtaxi.passenger",
        "com.gojek.app",
        "com.global.foodpanda.android",
        "com.glovo",
        "com.instacart.client",
        "com.grofers.customerapp",
        "in.zepto.app",
        "com.bigbasket.mobileapp",
        "in.dmart",
        "com.dunzo.user",
        "com.phonepe.pincode",
        "in.amazon.mShop.android.shopping",
        "com.flipkart.android",
        "com.myntra.android",
        "com.meesho.supply",
        "com.fsn.nykaa",
        "com.ril.ajio",
        "com.dominos",
        "com.porter.android",
        "com.delhivery.courier",
        "com.bluedart.android",
        "in.inDrive",
        "in.juspay.nammayatri",
        "com.blusmart.user",
        "cris.org.in.prs.ima",
        "com.ixigo",
        "com.makemytrip",
        "in.redbus.android"
    )

    private val EXCLUDED_PACKAGE_KEYWORDS = listOf(
        "whatsapp", "telegram", "instagram", "snapchat", "discord", "slack", "teams",
        "messaging", "mms", "dialer", "telecom", "android.systemui", "providers.downloads",
        "vending", "chrome", "browser", "spotify", "youtube", "music", "camera", "gallery",
        "vpn", "wireguard", "openvpn"
    )

    private val LIVE_TRACKING_KEYWORDS = listOf(
        "order", "deliver", "delivery", "arriving", "arrived", "out for", "picked up",
        "preparing", "packing", "packed", "confirmed", "courier", "shipment", "dispatched",
        "dispatch", "tracking", "track", "on the way", "en route", "driver", "captain",
        "rider", "valet", "partner", "pickup", "pick-up", "drop", "trip", "ride",
        "cab", "auto", "eta", "away", "doorstep", "reached", "gate", "boarding",
        "platform", "pnr", "flight", "train", "station", "otp to share", "pin:",
        // Bangla
        "ডেলিভারি", "অর্ডার", "রাইডার", "ড্রাইভার", "পিকআপ", "পিক আপ", "পৌঁছ", "রওনা",
        "রাস্তায়", "আসছে", "ট্র্যাক", "ট্রিপ", "রাইড"
    )

    private val DOWNLOAD_NOISE_KEYWORDS = listOf(
        "downloading", "uploading", "backing up", "backup in progress", "finishing backup",
        "sending ", "receiving ", "checking for new messages", "restoring media",
        "syncing", "exporting", "installing",
        "updating", "vpn connected", "usb charging", "screenshot", "screen recording"
    )

    enum class TransferDirection { NONE, UPLOAD, DOWNLOAD }

    enum class DeliveryStage(val stepIndex: Int, val totalSteps: Int, val shortLabel: String, val defaultProgress: Float) {
        CONFIRMED(0, 4, "Confirmed", 0.18f),
        PREPARING(1, 4, "Preparing", 0.42f),
        PICKED_UP(2, 4, "On the way", 0.72f),
        ARRIVING(3, 4, "Arriving", 0.94f)
    }

    private val TRANSFER_NOISE_PHRASES = listOf(
        "checking for new messages",
        "backing up",
        "backup in progress",
        "preparing backup",
        "finishing backup",
        "looking for backups",
        "looking for ",
        "restoring media",
        "finished downloading",
        "finished uploading",
        "download complete",
        "download completed",
        "upload complete",
        "upload completed",
        "transfer complete",
        "sent successfully",
        "usb charging",
        "charging this device",
        "vpn connected",
        "screenshot",
        "screen recording",
        "syncing"
    )

    private val UPLOAD_TRANSFER_PHRASES = listOf(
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
        "uploading",
        "media upload"
    )

    private val DOWNLOAD_TRANSFER_PHRASES = listOf(
        "downloading",
        "receiving ",
        "media download"
    )

    private val SYSTEM_NOISY_TRANSFER_PACKAGES = setOf(
        "android",
        "com.android.systemui",
        "com.vivo.daemonservice",
        "com.iqoo.powersaving",
        "com.samsung.android.lool",
        "com.miui.powerkeeper",
        "com.oplus.battery",
        "com.android.shell"
    )

    private val PERCENT_REGEX = Regex("""\b(\d{1,3})\s*%""")
    private val PAREN_PERCENT_CLEAN_REGEX = Regex("""\s*\(\s*\d{1,3}\s*%\s*\)""")
    private val ARRIVING_SOON_MIN_REGEX = Regex("""\b[12]\s*(?:min|মিনিট|मिनट|मिनिट)""")

    private val ETA_REGEX = Regex("""\b(\d+(?:[.,]\d+)?\s*(?:hr|hrs|h|min|mins|m|sec|s|km|kms))\b""", RegexOption.IGNORE_CASE)

    // Bangla / Hindi duration and distance units (no \b: word boundaries are unreliable around Indic combining marks)
    private val ETA_LOCAL_REGEX = Regex(
        "(\\d+(?:[.,]\\d+)?)\\s*(মিনিট|ঘণ্টা|ঘন্টা|সেকেন্ড|কিলোমিটার|কিমি|मिनट|मिनिट|घंटे|घंटा|सेकंड|सेकण्ड|किलोमीटर|किमी)"
    )
    private val TIME_ARRIVAL_LOCAL_REGEX = Regex(
        "(?:পৌঁছাবেন|পৌঁছাবে|পৌঁছানোর|পৌঁছাতে|पहुंचेंगे|पहुँचेंगे|पहुंचने)\\s*(\\d{1,2}:\\d{2}\\s*(?:am|pm)?)",
        RegexOption.IGNORE_CASE
    )
    private val TIME_ARRIVAL_REGEX = Regex("""\b(?:by|at|around|eta)\s+(\d{1,2}:\d{2}\s*(?:am|pm)?)\b""", RegexOption.IGNORE_CASE)
    private val LOCATION_REGEX = Regex(
        """\b(?:at|near|to|towards|from|via|onto|drop at|pickup at)\s+([A-Z0-9][A-Za-z0-9\s,'-]{2,26})"""
    )

    /** Converts Bengali (০-৯) and Devanagari (०-९) digits to ASCII so the numeric regexes work in any locale. */
    private fun normalizeLocaleDigits(text: String): String {
        if (text.isEmpty()) return text
        var needs = false
        for (ch in text) {
            if (ch in '\u09E6'..'\u09EF' || ch in '\u0966'..'\u096F') { needs = true; break }
        }
        if (!needs) return text
        val sb = StringBuilder(text.length)
        for (ch in text) {
            sb.append(
                when (ch) {
                    in '\u09E6'..'\u09EF' -> '0' + (ch - '\u09E6')
                    in '\u0966'..'\u096F' -> '0' + (ch - '\u0966')
                    else -> ch
                }
            )
        }
        return sb.toString()
    }

    /** First duration/distance token in [src] (English, Bangla or Hindi units), e.g. "14 min", "5.2 km", "12m". */
    private fun findEtaToken(src: String): String? {
        if (src.isBlank()) return null
        val normalized = normalizeLocaleDigits(src)
        ETA_REGEX.find(normalized)?.let { return it.groupValues[1] }
        val local = ETA_LOCAL_REGEX.find(normalized) ?: return null
        val unit = when (local.groupValues[2]) {
            "মিনিট", "मिनट", "मिनिट" -> "m"
            "ঘণ্টা", "ঘন্টা", "घंटे", "घंटा" -> "h"
            "সেকেন্ড", "सेकंड", "सेकण्ड" -> "s"
            else -> "km"
        }
        return local.groupValues[1].replace(',', '.') + unit
    }

    /** Arrival clock time such as "ETA 8:51 PM" (digits in any supported script). */
    private fun findArrivalTime(src: String): String? {
        if (src.isBlank()) return null
        val normalized = normalizeLocaleDigits(src)
        TIME_ARRIVAL_REGEX.find(normalized)?.let { return it.groupValues[1] }
        return TIME_ARRIVAL_LOCAL_REGEX.find(normalized)?.groupValues?.getOrNull(1)
    }

    /**
     * Pure JVM-testable classifier distinguishing genuine active media/file transfers
     * (sending video/photos/docs or active downloads) from backup/sync/completion noise.
     */
    fun classifyActiveTransfer(
        pkg: String,
        category: String,
        flags: Int,
        maxProgress: Int,
        curProgress: Int,
        isIndeterminate: Boolean,
        hasMessagingStyle: Boolean,
        title: String,
        text: String,
        subText: String = "",
        bigText: String = ""
    ): TransferDirection {
        if ((flags and Notification.FLAG_GROUP_SUMMARY) != 0) return TransferDirection.NONE
        if (hasMessagingStyle) return TransferDirection.NONE
        val lowerPkg = pkg.lowercase()
        if (lowerPkg in SYSTEM_NOISY_TRANSFER_PACKAGES || lowerPkg == MAPS_PACKAGE || lowerPkg in CLOCK_PACKAGES || lowerPkg in DELIVERY_RIDE_PACKAGES) {
            return TransferDirection.NONE
        }
        if (category == Notification.CATEGORY_CALL || category == Notification.CATEGORY_ALARM) {
            return TransferDirection.NONE
        }
        val combined = "$title $text $subText $bigText".trim()
        if (combined.isBlank()) return TransferDirection.NONE

        val isOngoing = (flags and Notification.FLAG_ONGOING_EVENT) != 0
        val hasProgressBar = maxProgress > 0 || isIndeterminate
        if (category == Notification.CATEGORY_MESSAGE && !hasProgressBar && !isOngoing) {
            return TransferDirection.NONE
        }
        if (maxProgress > 0 && curProgress >= maxProgress && !isOngoing) {
            return TransferDirection.NONE
        }

        val lower = combined.lowercase()
        if (TRANSFER_NOISE_PHRASES.any { lower.contains(it) }) return TransferDirection.NONE

        if (UPLOAD_TRANSFER_PHRASES.any { lower.contains(it) }) return TransferDirection.UPLOAD
        if (lower.contains("sending message") && (hasProgressBar || isOngoing)) return TransferDirection.UPLOAD
        if (DOWNLOAD_TRANSFER_PHRASES.any { lower.contains(it) }) return TransferDirection.DOWNLOAD

        val isProgressCategory = category == Notification.CATEGORY_PROGRESS
        if (hasProgressBar && (isProgressCategory || isOngoing)) {
            if (LIVE_TRACKING_KEYWORDS.any { lower.contains(it) }) return TransferDirection.NONE
            if (lower.contains("upload") || lower.contains("sending")) return TransferDirection.UPLOAD
            if (isProgressCategory || lower.contains("download") || lower.contains("%") ||
                lower.contains("mb/s") || lower.contains("kb/s") || lower.contains("remaining")
            ) {
                return TransferDirection.DOWNLOAD
            }
        }
        return TransferDirection.NONE
    }

    fun isSupportedOngoing(sbn: StatusBarNotification): Boolean {
        val notification = sbn.notification ?: return false
        val pkg = sbn.packageName ?: return false
        val extras = notification.extras ?: return false
        val flags = notification.flags
        val cat = notification.category ?: ""

        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim() ?: ""
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim() ?: ""
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim() ?: ""
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim() ?: ""
        val maxProgress = extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0)
        val curProgress = extras.getInt(Notification.EXTRA_PROGRESS, 0)
        val isIndeterminate = extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE, false)
        val hasMessagingStyle = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(notification) != null

        if (classifyActiveTransfer(
                pkg = pkg,
                category = cat,
                flags = flags,
                maxProgress = maxProgress,
                curProgress = curProgress,
                isIndeterminate = isIndeterminate,
                hasMessagingStyle = hasMessagingStyle,
                title = title,
                text = text,
                subText = subText,
                bigText = bigText
            ) != TransferDirection.NONE
        ) {
            return true
        }

        val isOngoing = (flags and Notification.FLAG_ONGOING_EVENT) != 0
        if (!isOngoing) return false
        if (pkg == MAPS_PACKAGE || pkg in CLOCK_PACKAGES || pkg in DELIVERY_RIDE_PACKAGES) return true

        if (cat == Notification.CATEGORY_MESSAGE || cat == Notification.CATEGORY_CALL ||
            cat == Notification.CATEGORY_ALARM || cat == Notification.CATEGORY_SOCIAL
        ) {
            return false
        }
        return isPredictiveLiveTrackingCandidate(
            pkg = pkg,
            category = cat,
            hasProgressBar = maxProgress > 0,
            title = title,
            text = text,
            subText = subText,
            bigText = bigText
        )
    }

    /**
     * Pure JVM-testable heuristic predicting live order, food, grocery, cab, courier, or transit tracking
     * across both current and future unknown apps without hardcoded package dependencies.
     */
    fun isPredictiveLiveTrackingCandidate(
        pkg: String,
        category: String,
        hasProgressBar: Boolean,
        title: String,
        text: String,
        subText: String = "",
        bigText: String = ""
    ): Boolean {
        val lowerPkg = pkg.lowercase()
        if (lowerPkg in DELIVERY_RIDE_PACKAGES || lowerPkg == MAPS_PACKAGE || lowerPkg in CLOCK_PACKAGES) return true
        if (EXCLUDED_PACKAGE_KEYWORDS.any { lowerPkg.contains(it) }) return false

        val combined = "$title $text $subText $bigText".trim()
        if (combined.isBlank()) return false
        val lower = combined.lowercase()
        if (DOWNLOAD_NOISE_KEYWORDS.any { lower.contains(it) }) return false

        val hasKeyword = LIVE_TRACKING_KEYWORDS.any { lower.contains(it) }
        val hasEtaOrLoc = findEtaToken(combined) != null ||
            findArrivalTime(combined) != null ||
            LOCATION_REGEX.containsMatchIn(combined)
        val isTransportOrProgressCategory = category == Notification.CATEGORY_TRANSPORT ||
            category == Notification.CATEGORY_PROGRESS ||
            category == Notification.CATEGORY_NAVIGATION

        return when {
            hasKeyword && (hasEtaOrLoc || hasProgressBar || isTransportOrProgressCategory) -> true
            hasKeyword -> true
            isTransportOrProgressCategory && hasEtaOrLoc -> true
            hasProgressBar && hasEtaOrLoc -> true
            else -> false
        }
    }

    fun extract(context: Context, sbn: StatusBarNotification): LiveActivityPayload? {
        val notification = sbn.notification ?: return null
        val extras = notification.extras ?: return null
        val pkg = sbn.packageName ?: return null

        val rawTitle = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim() ?: ""
        val rawText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim() ?: ""
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim() ?: ""
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim() ?: ""

        if (rawTitle.isBlank() && rawText.isBlank() && bigText.isBlank()) return null

        val appName = ImageUtils.getAppLabel(context, pkg, fallback = "Live")

        val appIcon = ImageUtils.getAppIconBitmap(context, pkg, sizePx = 64)
        var iconBitmap: Bitmap? = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                iconBitmap = notification.getLargeIcon()?.loadDrawable(context)?.let {
                    ImageUtils.drawableToBitmap(it, sizePx = 128)
                }
            } catch (_: Exception) {
            }
        }
        if (iconBitmap == null) {
            @Suppress("DEPRECATION")
            val rawExtra = extras.getParcelable(Notification.EXTRA_LARGE_ICON) as? Bitmap
            iconBitmap = ImageUtils.scaleDownBitmap(rawExtra, maxSizePx = 128)
        }

        val maxProgress = extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0)
        val curProgress = extras.getInt(Notification.EXTRA_PROGRESS, 0)
        val isIndeterminate = extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE, false)
        val hasMessagingStyle = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(notification) != null
        val progress = if (maxProgress > 0) {
            (curProgress.toFloat() / maxProgress.toFloat()).coerceIn(0f, 1f)
        } else {
            null
        }

        val actions = mutableListOf<NotificationActionChip>()
        notification.actions?.forEach { action ->
            if (action.actionIntent != null && !action.title.isNullOrBlank() && actions.size < 2) {
                actions.add(
                    NotificationActionChip(
                        title = action.title.toString().trim(),
                        intent = action.actionIntent
                    )
                )
            }
        }

        val transferDir = classifyActiveTransfer(
            pkg = pkg,
            category = notification.category ?: "",
            flags = notification.flags,
            maxProgress = maxProgress,
            curProgress = curProgress,
            isIndeterminate = isIndeterminate,
            hasMessagingStyle = hasMessagingStyle,
            title = rawTitle,
            text = rawText,
            subText = subText,
            bigText = bigText
        )
        if (transferDir != TransferDirection.NONE) {
            val isUpload = transferDir == TransferDirection.UPLOAD
            val regexPct = listOf(subText, rawText, bigText, rawTitle)
                .firstNotNullOfOrNull { PERCENT_REGEX.find(it)?.groupValues?.getOrNull(1)?.toIntOrNull() }
                ?.coerceIn(0, 100)
            val pct = when {
                maxProgress > 0 -> ((curProgress * 100f) / maxProgress).toInt().coerceIn(0, 100)
                regexPct != null -> regexPct
                else -> null
            }
            val effectiveTransferProgress = progress ?: pct?.let { it / 100f }
            val cleanText = PAREN_PERCENT_CLEAN_REGEX.replace(rawText.ifBlank { bigText }, "").trim()
            val cleanTitle = PAREN_PERCENT_CLEAN_REGEX.replace(rawTitle, "").trim()
            val titleIsGenericApp = cleanTitle.isBlank() || cleanTitle.equals(appName, ignoreCase = true)
            val primary = when {
                titleIsGenericApp -> cleanText.ifBlank { if (isUpload) "Sending media" else "Downloading" }
                else -> cleanTitle
            }
            val secondary = when {
                titleIsGenericApp -> subText.ifBlank { appName }
                else -> cleanText.ifBlank { subText.ifBlank { if (isUpload) "Sending via $appName" else "Downloading via $appName" } }
            }
            val transferAccent = when {
                isUpload && pkg.lowercase().contains("whatsapp") -> 0xFF25D366.toInt()
                isUpload -> 0xFF34D399.toInt()
                else -> 0xFF38BDF8.toInt()
            }
            return LiveActivityPayload(
                sbnKey = sbn.key,
                packageName = pkg,
                appName = appName,
                badgeLabel = if (isUpload) "SENDING" else "DOWNLOAD",
                etaChip = pct?.let { "$it%" } ?: if (isUpload) "UP" else "DL",
                primaryInstruction = primary,
                secondaryMeta = secondary,
                iconBitmap = iconBitmap,
                appIcon = appIcon,
                accentColorArgb = transferAccent,
                progress = effectiveTransferProgress,
                isMapsNavigation = false,
                isRideOrDelivery = false,
                isTransfer = true,
                isUpload = isUpload,
                actions = actions,
                contentIntent = notification.contentIntent
            )
        }

        val parsed = parseDisplayStrings(
            pkg = pkg,
            appName = appName,
            title = rawTitle,
            text = rawText,
            subText = subText,
            bigText = bigText
        )
        val isRideOrDelivery = pkg != MAPS_PACKAGE && pkg !in CLOCK_PACKAGES
        val stage = if (isRideOrDelivery) inferDeliveryStage(pkg, rawTitle, rawText, "$subText $bigText") else null
        val effectiveProgress = progress ?: stage?.defaultProgress

        val defaultAccent = when {
            pkg == MAPS_PACKAGE -> 0xFF0A84FF.toInt()
            pkg in CLOCK_PACKAGES -> 0xFFFF9F0A.toInt()
            appIcon != null -> ImageUtils.getAppAccentArgb(pkg, appIcon) ?: 0xFF30D158.toInt()
            else -> ImageUtils.extractVividAccentArgb(iconBitmap) ?: 0xFF30D158.toInt()
        }

        return LiveActivityPayload(
            sbnKey = sbn.key,
            packageName = pkg,
            appName = appName,
            badgeLabel = parsed.badgeLabel,
            etaChip = parsed.etaChip,
            primaryInstruction = parsed.primaryInstruction,
            secondaryMeta = parsed.secondaryMeta,
            iconBitmap = iconBitmap,
            appIcon = appIcon,
            accentColorArgb = defaultAccent,
            progress = effectiveProgress,
            isMapsNavigation = pkg == MAPS_PACKAGE,
            isRideOrDelivery = isRideOrDelivery,
            stageIndex = stage?.stepIndex,
            totalStages = stage?.totalSteps ?: 4,
            stageLabel = stage?.shortLabel ?: "",
            actions = actions,
            contentIntent = notification.contentIntent
        )
    }

    fun inferDeliveryStage(pkg: String, title: String, text: String, subText: String): DeliveryStage? {
        val lowerPkg = pkg.lowercase()
        if (lowerPkg == MAPS_PACKAGE || lowerPkg in CLOCK_PACKAGES || EXCLUDED_PACKAGE_KEYWORDS.any { lowerPkg.contains(it) }) {
            return null
        }
        val combined = normalizeLocaleDigits("$title $text $subText").lowercase()
        return when {
            combined.contains("পৌঁছে গেছে") ||
                combined.contains("পৌঁছেছে") ||
                combined.contains("পৌঁছাচ্ছে") ||
                combined.contains("দরজায়") ||
                combined.contains("reached") ||
                combined.contains("outside") ||
                combined.contains("doorstep") ||
                combined.contains("at pickup") ||
                combined.contains("arriving now") ||
                combined.contains("arriving soon") ||
                ARRIVING_SOON_MIN_REGEX.containsMatchIn(combined) -> DeliveryStage.ARRIVING

            combined.contains("রওনা") ||
                combined.contains("পথে") ||
                combined.contains("রাস্তায়") ||
                combined.contains("আসছে") ||
                combined.contains("পিকআপ করেছে") ||
                combined.contains("পিক আপ করেছে") ||
                combined.contains("on the way") ||
                combined.contains("out for delivery") ||
                combined.contains("out for") ||
                combined.contains("picked up") ||
                combined.contains("en route") ||
                combined.contains("riding") ||
                combined.contains("in transit") ||
                combined.contains("heading to") -> DeliveryStage.PICKED_UP

            combined.contains("arriving") -> DeliveryStage.ARRIVING

            combined.contains("নিশ্চিত") ||
                combined.contains("খুঁজছি") ||
                combined.contains("খুঁজছে") ||
                combined.contains("confirmed") ||
                combined.contains("placed") ||
                combined.contains("looking") ||
                combined.contains("finding") ||
                combined.contains("searching") -> DeliveryStage.CONFIRMED

            combined.contains("প্রস্তুত") ||
                combined.contains("প্যাক") ||
                combined.contains("রান্না") ||
                combined.contains("preparing") ||
                combined.contains("packing") ||
                combined.contains("packed") ||
                combined.contains("cooking") ||
                combined.contains("assigned") ||
                combined.contains("dispatched") -> DeliveryStage.PREPARING

            else -> DeliveryStage.PREPARING
        }
    }

    data class ParsedLiveText(
        val badgeLabel: String,
        val etaChip: String,
        val primaryInstruction: String,
        val secondaryMeta: String
    )

    fun parseDisplayStrings(
        pkg: String,
        appName: String,
        title: String,
        text: String,
        subText: String,
        bigText: String = ""
    ): ParsedLiveText {
        val badge = when {
            pkg == MAPS_PACKAGE -> "MAPS"
            pkg in CLOCK_PACKAGES -> "TIMER"
            else -> appName.uppercase().take(8)
        }

        val etaSource = listOf(subText, text, bigText, title).firstOrNull { it.isNotBlank() } ?: ""
        val compactEta = extractCompactEta(text, title, "$subText $bigText")
        val extractedLoc = extractLocationHint(title, text, subText, bigText)

        return if (pkg == MAPS_PACKAGE) {
            val instruction = title.ifBlank { text }.ifBlank { "Navigating" }
            val meta = listOf(text, subText)
                .filter { it.isNotBlank() && it != instruction }
                .joinToString(" · ")
                .ifBlank { etaSource }
            ParsedLiveText(
                badgeLabel = badge,
                etaChip = compactEta.ifBlank { "NAV" },
                primaryInstruction = instruction,
                secondaryMeta = meta
            )
        } else {
            val instruction = title.ifBlank { bigText.lineSequence().firstOrNull() ?: appName }
            val baseMeta = text.ifBlank { bigText }.ifBlank { subText }
            val enrichedMeta = if (extractedLoc != null && !baseMeta.contains(extractedLoc, ignoreCase = true) && !instruction.contains(extractedLoc, ignoreCase = true)) {
                listOf(extractedLoc, baseMeta).filter { it.isNotBlank() }.joinToString(" · ")
            } else {
                baseMeta
            }
            ParsedLiveText(
                badgeLabel = badge,
                etaChip = compactEta.ifBlank { badge },
                primaryInstruction = instruction,
                secondaryMeta = enrichedMeta
            )
        }
    }

    fun extractLocationHint(vararg sources: String): String? {
        for (src in sources) {
            if (src.isBlank()) continue
            val m = LOCATION_REGEX.find(src)
            val loc = m?.groupValues?.getOrNull(1)?.trim()?.trimEnd('.', ',', ';')
            if (!loc.isNullOrBlank() && loc.length >= 3) return loc
        }
        return null
    }

    fun extractCompactEta(text: String, title: String, subText: String): String {
        val sources = listOf(text, subText, title)
        for (src in sources) {
            val token = findEtaToken(src) ?: continue
            return token
                .replace("mins", "m", ignoreCase = true)
                .replace("min", "m", ignoreCase = true)
                .replace("hrs", "h", ignoreCase = true)
                .replace("hr", "h", ignoreCase = true)
                .replace("kms", "km", ignoreCase = true)
                .replace("sec", "s", ignoreCase = true)
                .replace(" ", "")
        }
        for (src in sources) {
            val time = findArrivalTime(src) ?: continue
            return time.trim().replace(" ", "")
        }
        return ""
    }
}
