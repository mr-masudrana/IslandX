package com.islandx.app.feature.calls

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.telephony.TelephonyManager
import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import com.islandx.app.feature.common.AppLaunchHelper
import com.islandx.app.feature.common.ImageUtils
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

enum class QuickCallMode(val label: String) {
    PHONE("Phone Call"),
    VOICE("WhatsApp Voice"),
    VIDEO("WhatsApp Video")
}

@Immutable
data class QuickCallContact(
    val contactId: Long,
    val lookupKey: String,
    val displayName: String,
    val photoUri: String? = null,
    val phoneNumber: String? = null,
    val voiceDataId: Long? = null,
    val videoDataId: Long? = null,
    val profileDataId: Long? = null,
    val preferredMode: QuickCallMode = QuickCallMode.VOICE,
    val whatsappPackage: String = WhatsAppQuickCallHelper.WHATSAPP_PACKAGE
) {
    val hasWhatsAppVoipRow: Boolean
        get() = voiceDataId != null || videoDataId != null

    fun hasPhoneNumber(): Boolean =
        !phoneNumber.isNullOrBlank() && phoneNumber.filter(Char::isDigit).length >= 3

    val shortName: String
        get() {
            val cleaned = displayName.trim()
            return cleaned.substringBefore(" ").ifBlank { cleaned }
        }

    val initials: String
        get() {
            val parts = displayName.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            return when {
                parts.isEmpty() -> "?"
                parts.size == 1 -> parts[0].take(1).uppercase()
                else -> (parts[0].take(1) + parts[1].take(1)).uppercase()
            }
        }
}

object WhatsAppQuickCallHelper {
    private const val TAG = "WhatsAppQuickCall"

    const val WHATSAPP_PACKAGE = "com.whatsapp"
    const val WHATSAPP_BUSINESS_PACKAGE = "com.whatsapp.w4b"
    const val MAX_QUICK_CALL_CONTACTS = 5

    private const val MIME_WA_VOICE = "vnd.android.cursor.item/vnd.com.whatsapp.voip.call"
    private const val MIME_WA_VIDEO = "vnd.android.cursor.item/vnd.com.whatsapp.video.call"
    private const val MIME_WA_PROFILE = "vnd.android.cursor.item/vnd.com.whatsapp.profile"

    private const val MIME_W4B_VOICE = "vnd.android.cursor.item/vnd.com.whatsapp.w4b.voip.call"
    private const val MIME_W4B_VIDEO = "vnd.android.cursor.item/vnd.com.whatsapp.w4b.video.call"
    private const val MIME_W4B_PROFILE = "vnd.android.cursor.item/vnd.com.whatsapp.w4b.profile"

    fun hasContactsPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasCallPhonePermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Width of the expanded Quick Dial dock sized concentrically around visible slot count
     * (contacts + Cancel option).
     */
    fun computeQuickDialWidthDp(slotCount: Int): Float {
        return when (slotCount.coerceAtLeast(1)) {
            1 -> 206f
            2 -> 252f
            3 -> 298f
            4 -> 344f
            else -> 356f
        }
    }

    /**
     * Pure hit-test mapping pointer delta (relative to press origin centered on cutout)
     * into hovered contact index during Flick Right & Slide gestures.
     *
     * Requires intentional downward pull (>= 26dp) into the face dock so horizontal/diagonal
     * travel flicks pin cleanly without misfiring an accidental call.
     */
    fun computeQuickDialHoverIndex(
        dxDp: Float,
        dyDp: Float,
        cardWidthDp: Float,
        contactCount: Int
    ): Int? {
        if (contactCount <= 0) return null
        if (dyDp < 26f || dyDp > 148f) return null
        if (abs(dxDp) > cardWidthDp / 2f + 24f) return null

        val innerW = (cardWidthDp - 28f).coerceAtLeast(48f)
        val slotW = innerW / contactCount.toFloat()
        val rawIdx = ((dxDp + innerW / 2f) / slotW).toInt()
        return rawIdx.coerceIn(0, contactCount - 1)
    }

    /**
     * Loads contacts synced with WhatsApp VoIP/profile rows first, then enriches and supplements
     * with regular phonebook contacts so single merged or unsynced entries (e.g. recently edited
     * contacts before WhatsApp contacts sync runs) remain searchable & callable.
     */
    fun loadWhatsAppContacts(context: Context): List<QuickCallContact> {
        if (!hasContactsPermission(context)) return emptyList()

        val targetMimes = arrayOf(
            MIME_WA_VOICE, MIME_WA_VIDEO, MIME_WA_PROFILE,
            MIME_W4B_VOICE, MIME_W4B_VIDEO, MIME_W4B_PROFILE
        )
        val projection = arrayOf(
            ContactsContract.Data._ID,
            ContactsContract.Data.CONTACT_ID,
            ContactsContract.Data.LOOKUP_KEY,
            ContactsContract.Data.DISPLAY_NAME,
            ContactsContract.Data.PHOTO_URI,
            ContactsContract.Data.PHOTO_THUMBNAIL_URI,
            ContactsContract.Data.MIMETYPE
        )
        val selection = "${ContactsContract.Data.MIMETYPE} IN (${targetMimes.joinToString(",") { "?" }})"

        val byContactId = LinkedHashMap<Long, MutableContactBuilder>()
        try {
            context.contentResolver.query(
                ContactsContract.Data.CONTENT_URI,
                projection,
                selection,
                targetMimes,
                "${ContactsContract.Data.DISPLAY_NAME} COLLATE NOCASE ASC, ${ContactsContract.Data._ID} ASC"
            )?.use { cursor ->
                val colId = cursor.getColumnIndexOrThrow(ContactsContract.Data._ID)
                val colContactId = cursor.getColumnIndexOrThrow(ContactsContract.Data.CONTACT_ID)
                val colLookup = cursor.getColumnIndexOrThrow(ContactsContract.Data.LOOKUP_KEY)
                val colName = cursor.getColumnIndexOrThrow(ContactsContract.Data.DISPLAY_NAME)
                val colPhoto = cursor.getColumnIndexOrThrow(ContactsContract.Data.PHOTO_URI)
                val colThumb = cursor.getColumnIndexOrThrow(ContactsContract.Data.PHOTO_THUMBNAIL_URI)
                val colMime = cursor.getColumnIndexOrThrow(ContactsContract.Data.MIMETYPE)

                while (cursor.moveToNext()) {
                    val dataId = cursor.getLong(colId)
                    val contactId = cursor.getLong(colContactId)
                    val lookupKey = cursor.getString(colLookup) ?: ""
                    val name = cursor.getString(colName)?.trim().orEmpty()
                    if (name.isBlank()) continue
                    val photo = cursor.getString(colPhoto) ?: cursor.getString(colThumb)
                    val mime = cursor.getString(colMime) ?: continue

                    val builder = byContactId.getOrPut(contactId) {
                        MutableContactBuilder(
                            contactId = contactId,
                            lookupKey = lookupKey,
                            displayName = name,
                            photoUri = photo
                        )
                    }
                    if (builder.photoUri == null && photo != null) {
                        builder.photoUri = photo
                    }

                    when (mime) {
                        MIME_WA_VOICE -> {
                            builder.voiceDataId = dataId
                            builder.voicePackage = WHATSAPP_PACKAGE
                        }
                        MIME_WA_VIDEO -> {
                            builder.videoDataId = dataId
                            builder.videoPackage = WHATSAPP_PACKAGE
                        }
                        MIME_WA_PROFILE -> {
                            if (builder.profileDataId == null) {
                                builder.profileDataId = dataId
                                builder.profilePackage = WHATSAPP_PACKAGE
                            }
                        }
                        MIME_W4B_VOICE -> {
                            if (builder.voiceDataId == null) {
                                builder.voiceDataId = dataId
                                builder.voicePackage = WHATSAPP_BUSINESS_PACKAGE
                            }
                        }
                        MIME_W4B_VIDEO -> {
                            if (builder.videoDataId == null) {
                                builder.videoDataId = dataId
                                builder.videoPackage = WHATSAPP_BUSINESS_PACKAGE
                            }
                        }
                        MIME_W4B_PROFILE -> {
                            if (builder.profileDataId == null) {
                                builder.profileDataId = dataId
                                builder.profilePackage = WHATSAPP_BUSINESS_PACKAGE
                            }
                        }
                    }
                }
            }
        } catch (se: SecurityException) {
            Log.w(TAG, "READ_CONTACTS missing when loading WhatsApp contacts", se)
        } catch (e: Exception) {
            Log.e(TAG, "Failed querying WhatsApp contacts", e)
        }

        // Enrich phone numbers AND include phonebook contacts missing WhatsApp sync rows
        val phoneFallbackByContactId = LinkedHashMap<Long, MutableContactBuilder>()
        val tailToBuilder = HashMap<String, MutableContactBuilder>()
        try {
            val phoneProj = arrayOf(
                ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                ContactsContract.CommonDataKinds.Phone.LOOKUP_KEY,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.PHOTO_URI,
                ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            )
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                phoneProj,
                null,
                null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} COLLATE NOCASE ASC"
            )?.use { c ->
                val colCid = c.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val colLk = c.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.LOOKUP_KEY)
                val colNm = c.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val colPh = c.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.PHOTO_URI)
                val colTh = c.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI)
                val colNum = c.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)

                while (c.moveToNext()) {
                    val cid = c.getLong(colCid)
                    val rawNum = c.getString(colNum)?.trim().orEmpty()
                    if (rawNum.isBlank()) continue
                    val digits = rawNum.filter(Char::isDigit)
                    if (digits.length < 7) continue
                    val tail = digits.takeLast(10)

                    val synced = byContactId[cid]
                    if (synced != null) {
                        if (synced.phoneNumber == null) synced.phoneNumber = rawNum
                        tailToBuilder.putIfAbsent(tail, synced)
                        continue
                    }

                    val name = c.getString(colNm)?.trim().orEmpty()
                    if (name.isBlank()) continue
                    val lk = c.getString(colLk) ?: ""
                    val photo = c.getString(colPh) ?: c.getString(colTh)
                    val fallback = phoneFallbackByContactId.getOrPut(cid) {
                        MutableContactBuilder(
                            contactId = cid,
                            lookupKey = lk,
                            displayName = name,
                            photoUri = photo
                        ).apply { phoneNumber = rawNum }
                    }
                    if (fallback.photoUri == null && photo != null) {
                        fallback.photoUri = photo
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed querying phone numbers for WhatsApp fallback: ${e.message}")
        }

        // Cross-link unsynced phonebook contacts to any synced WhatsApp row sharing their 10-digit tail
        val mergedResult = ArrayList<QuickCallContact>(byContactId.size + phoneFallbackByContactId.size)
        val seenSyncedSignatures = HashSet<String>()
        for (b in byContactId.values) {
            if (b.voiceDataId != null || b.videoDataId != null || b.profileDataId != null) {
                val built = b.build()
                mergedResult.add(built)
                val tail = built.phoneNumber?.filter(Char::isDigit)?.takeLast(10).orEmpty()
                if (tail.length >= 7) {
                    seenSyncedSignatures.add("${built.displayName.lowercase()}|$tail")
                }
            }
        }
        for (fb in phoneFallbackByContactId.values) {
            val tail = fb.phoneNumber?.filter(Char::isDigit)?.takeLast(10).orEmpty()
            val syncedSibling = if (tail.length >= 7) tailToBuilder[tail] else null
            if (syncedSibling != null) {
                if (fb.voiceDataId == null) {
                    fb.voiceDataId = syncedSibling.voiceDataId
                    fb.voicePackage = syncedSibling.voicePackage
                }
                if (fb.videoDataId == null) {
                    fb.videoDataId = syncedSibling.videoDataId
                    fb.videoPackage = syncedSibling.videoPackage
                }
                if (fb.profileDataId == null) {
                    fb.profileDataId = syncedSibling.profileDataId
                    fb.profilePackage = syncedSibling.profilePackage
                }
            }
            val sig = "${fb.displayName.lowercase()}|$tail"
            if (syncedSibling != null && sig in seenSyncedSignatures) continue
            mergedResult.add(fb.build())
        }

        return mergedResult.sortedWith(
            compareByDescending<QuickCallContact> { it.hasWhatsAppVoipRow }
                .thenByDescending { it.profileDataId != null }
                .thenBy { it.displayName.lowercase() }
        )
    }

    fun loadContactAvatarBitmap(context: Context, photoUri: String?, sizePx: Int = 128): Bitmap? {
        if (photoUri.isNullOrBlank() || !hasContactsPermission(context)) return null
        return ImageUtils.decodeBoundedUriBitmap(context, Uri.parse(photoUri), maxSizePx = sizePx)
    }

    /**
     * Re-queries ContactsContract cleanly at call time so stale cached Data._IDs after
     * WhatsApp contact re-syncs OR split raw contacts sharing a phone number always resolve.
     */
    fun refreshContactForCall(context: Context, contact: QuickCallContact): QuickCallContact {
        if (!hasContactsPermission(context)) return contact
        val freshContacts = loadWhatsAppContacts(context)
        if (freshContacts.isEmpty()) return contact

        val byId = freshContacts.firstOrNull { it.contactId == contact.contactId }
        if (byId != null && byId.hasWhatsAppVoipRow) {
            return byId.copy(preferredMode = contact.preferredMode)
        }
        if (contact.lookupKey.isNotBlank()) {
            val byLookup = freshContacts.firstOrNull { it.lookupKey == contact.lookupKey && it.hasWhatsAppVoipRow }
                ?: freshContacts.firstOrNull { it.lookupKey == contact.lookupKey }
            if (byLookup != null && byLookup.hasWhatsAppVoipRow) {
                return byLookup.copy(preferredMode = contact.preferredMode)
            }
        }

        // Cross-raw-contact fallback: inspect ALL phone numbers on contact + stored phoneNumber
        val tails = LinkedHashSet<String>()
        contact.phoneNumber?.filter(Char::isDigit)?.takeIf { it.length >= 7 }?.let { tails.add(it.takeLast(10)) }
        tails.addAll(findAllPhoneTailDigits(context, contact.contactId))
        for (tail in tails) {
            findContactMatchingPhoneTail(context, tail, freshContacts)?.let { fresh ->
                if (fresh.hasWhatsAppVoipRow || byId == null) {
                    return fresh.copy(preferredMode = contact.preferredMode)
                }
            }
        }

        freshContacts.firstOrNull {
            it.hasWhatsAppVoipRow && (
                it.displayName.equals(contact.displayName.trim(), ignoreCase = true) ||
                    it.shortName.equals(contact.shortName.trim(), ignoreCase = true)
                )
        }?.let { fresh ->
            return fresh.copy(preferredMode = contact.preferredMode)
        }

        if (byId != null) return byId.copy(preferredMode = contact.preferredMode)
        freshContacts.firstOrNull {
            it.displayName.equals(contact.displayName.trim(), ignoreCase = true) ||
                it.shortName.equals(contact.shortName.trim(), ignoreCase = true)
        }?.let { fresh ->
            return fresh.copy(preferredMode = contact.preferredMode)
        }

        return contact
    }

    fun refreshContactsList(context: Context, contacts: List<QuickCallContact>): List<QuickCallContact> {
        if (contacts.isEmpty() || !hasContactsPermission(context)) return contacts
        return contacts.map { refreshContactForCall(context, it) }
    }

    private fun findAllPhoneTailDigits(context: Context, contactId: Long): List<String> {
        val result = ArrayList<String>(2)
        return try {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
                "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?",
                arrayOf(contactId.toString()),
                null
            )?.use { c ->
                while (c.moveToNext()) {
                    val digits = c.getString(0)?.filter(Char::isDigit).orEmpty()
                    if (digits.length >= 7) {
                        val tail = digits.takeLast(10)
                        if (tail !in result) result.add(tail)
                    }
                }
                result
            } ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun findContactMatchingPhoneTail(
        context: Context,
        phoneTail: String,
        waContacts: List<QuickCallContact>
    ): QuickCallContact? {
        val waById = waContacts.associateBy { it.contactId }
        return try {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                ),
                null,
                null,
                null
            )?.use { c ->
                val colId = c.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val colNum = c.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                if (colId < 0 || colNum < 0) return@use null
                while (c.moveToNext()) {
                    val digits = c.getString(colNum)?.filter(Char::isDigit).orEmpty()
                    if (digits.length >= 7 && digits.takeLast(10) == phoneTail) {
                        val match = waById[c.getLong(colId)]
                        if (match != null) return@use match
                    }
                }
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun isWhatsAppInstalled(context: Context): Boolean {
        return isPackageInstalled(context, WHATSAPP_PACKAGE) ||
            isPackageInstalled(context, WHATSAPP_BUSINESS_PACKAGE)
    }

    private fun isPackageInstalled(context: Context, pkg: String): Boolean {
        return try {
            val pm = context.packageManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(pkg, 0)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun resolveDeviceCountryDialCode(context: Context): String {
        val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
        val iso = tm?.networkCountryIso?.takeIf { it.isNotBlank() }
            ?: tm?.simCountryIso?.takeIf { it.isNotBlank() }
            ?: Locale.getDefault().country
        return when (iso.uppercase(Locale.US)) {
            "IN" -> "91"
            "US", "CA" -> "1"
            "GB" -> "44"
            "AE" -> "971"
            "SA" -> "966"
            "AU" -> "61"
            "DE" -> "49"
            "FR" -> "33"
            "ES" -> "34"
            "IT" -> "39"
            "ID" -> "62"
            "MY" -> "60"
            "SG" -> "65"
            "PH" -> "63"
            "BR" -> "55"
            "MX" -> "52"
            "PK" -> "92"
            "BD" -> "880"
            "NP" -> "977"
            "LK" -> "94"
            "JP" -> "81"
            "KR" -> "82"
            else -> ""
        }
    }

    /**
     * Pure helper building a WhatsApp Click-to-Chat URL from a raw phone number when no synced
     * MIME data row is available yet (e.g. freshly deduplicated or unsynced phonebook contact).
     */
    internal fun buildFallbackSendUrl(
        phoneNumber: String?,
        defaultCountryDialCode: String = "91"
    ): String? {
        val rawDigits = phoneNumber?.filter(Char::isDigit).orEmpty()
        val normalized = if (rawDigits.length == 11 && rawDigits.startsWith("0")) {
            rawDigits.drop(1)
        } else {
            rawDigits
        }
        if (normalized.length < 7) return null
        val dialCode = defaultCountryDialCode.filter(Char::isDigit)
        val waNumber = if (normalized.length == 10 && dialCode.isNotEmpty()) {
            "$dialCode$normalized"
        } else {
            normalized
        }
        return "https://api.whatsapp.com/send?phone=$waNumber"
    }

    internal fun sanitizePhoneDialString(phoneNumber: String?): String? {
        val raw = phoneNumber?.trim().orEmpty()
        if (raw.isBlank()) return null
        val sanitized = buildString {
            raw.forEach { ch ->
                if (ch.isDigit() || ch == '+' || ch == '*' || ch == '#') append(ch)
            }
        }
        return if (sanitized.filter(Char::isDigit).length >= 3) sanitized else null
    }

    fun resolvePhoneCallIntent(
        phoneNumber: String?,
        directCall: Boolean
    ): Intent? {
        val sanitized = sanitizePhoneDialString(phoneNumber) ?: return null
        val action = if (directCall) Intent.ACTION_CALL else Intent.ACTION_DIAL
        return Intent(action, Uri.fromParts("tel", sanitized, null)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    /**
     * Resolves the Android Intent that invokes a standard Phone call/dial or WhatsApp's
     * exported CallContactLandingActivity for the contact's voice or video MIME data row.
     */
    fun resolveCallIntent(
        contact: QuickCallContact,
        mode: QuickCallMode,
        defaultCountryDialCode: String = "91",
        directCall: Boolean = true
    ): Intent? {
        if (mode == QuickCallMode.PHONE) {
            return resolvePhoneCallIntent(contact.phoneNumber, directCall = directCall)
        }

        val isBusiness = contact.whatsappPackage == WHATSAPP_BUSINESS_PACKAGE
        val voiceMime = if (isBusiness) MIME_W4B_VOICE else MIME_WA_VOICE
        val videoMime = if (isBusiness) MIME_W4B_VIDEO else MIME_WA_VIDEO
        val profileMime = if (isBusiness) MIME_W4B_PROFILE else MIME_WA_PROFILE

        val (dataId, mimeType) = when {
            mode == QuickCallMode.VIDEO && contact.videoDataId != null -> contact.videoDataId to videoMime
            mode == QuickCallMode.VOICE && contact.voiceDataId != null -> contact.voiceDataId to voiceMime
            contact.voiceDataId != null -> contact.voiceDataId to voiceMime
            contact.videoDataId != null -> contact.videoDataId to videoMime
            contact.profileDataId != null -> contact.profileDataId to profileMime
            else -> {
                val fallbackUrl = buildFallbackSendUrl(
                    contact.phoneNumber,
                    defaultCountryDialCode = defaultCountryDialCode
                ) ?: return resolvePhoneCallIntent(contact.phoneNumber, directCall = directCall)
                return Intent(Intent.ACTION_VIEW, Uri.parse(fallbackUrl)).apply {
                    setPackage(contact.whatsappPackage)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
        }

        val uri = ContentUris.withAppendedId(ContactsContract.Data.CONTENT_URI, dataId)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            setPackage(contact.whatsappPackage)
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
    }

    fun placeWhatsAppCall(
        context: Context,
        contact: QuickCallContact,
        modeOverride: QuickCallMode? = null
    ): Boolean {
        val resolved = refreshContactForCall(context, contact)
        val requestedMode = modeOverride ?: resolved.preferredMode
        val whatsappAvailable = isWhatsAppInstalled(context)
        val effectiveMode = if (requestedMode != QuickCallMode.PHONE && !whatsappAvailable) {
            QuickCallMode.PHONE
        } else {
            requestedMode
        }

        if (effectiveMode == QuickCallMode.PHONE) {
            val canDirect = hasCallPhonePermission(context)
            val phoneIntent = resolvePhoneCallIntent(resolved.phoneNumber, directCall = canDirect)
            if (phoneIntent != null && AppLaunchHelper.launchIntent(context, phoneIntent)) {
                Log.d(TAG, "Placed regular phone call (direct=$canDirect)")
                return true
            }
            val dialFallback = resolvePhoneCallIntent(resolved.phoneNumber, directCall = false)
            return dialFallback != null && AppLaunchHelper.launchIntent(context, dialFallback)
        }

        val dialCode = resolveDeviceCountryDialCode(context)
        val canDirect = hasCallPhonePermission(context)
        val intent = if (canDirect) {
            resolveCallIntent(resolved, effectiveMode, defaultCountryDialCode = dialCode, directCall = true)
        } else {
            // Without CALL_PHONE, prefer WhatsApp click-to-chat / fallback or regular dialer
            val fallbackUrl = buildFallbackSendUrl(resolved.phoneNumber, defaultCountryDialCode = dialCode)
            if (fallbackUrl != null) {
                Intent(Intent.ACTION_VIEW, Uri.parse(fallbackUrl)).apply {
                    setPackage(resolved.whatsappPackage)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            } else {
                resolveCallIntent(resolved, effectiveMode, defaultCountryDialCode = dialCode, directCall = false)
            }
        }

        if (intent != null) {
            val resolvedActivity = intent.resolveActivity(context.packageManager)
            Log.d(TAG, "Placing $effectiveMode call (resolved=${resolvedActivity != null})")
            if (resolvedActivity != null && AppLaunchHelper.launchIntent(context, intent)) {
                return true
            }
        }
        val dialFallback = resolvePhoneCallIntent(resolved.phoneNumber, directCall = false)
        if (dialFallback != null && AppLaunchHelper.launchIntent(context, dialFallback)) {
            return true
        }
        Log.w(TAG, "Call intent unavailable, opening WhatsApp")
        return AppLaunchHelper.launchApp(context, packageName = resolved.whatsappPackage)
    }

    fun serializeContacts(contacts: List<QuickCallContact>): String {
        val array = JSONArray()
        contacts.take(MAX_QUICK_CALL_CONTACTS).forEach { c ->
            val obj = JSONObject().apply {
                put("contactId", c.contactId)
                put("lookupKey", c.lookupKey)
                put("displayName", c.displayName)
                if (c.photoUri != null) put("photoUri", c.photoUri)
                if (c.phoneNumber != null) put("phoneNumber", c.phoneNumber)
                if (c.voiceDataId != null) put("voiceDataId", c.voiceDataId)
                if (c.videoDataId != null) put("videoDataId", c.videoDataId)
                if (c.profileDataId != null) put("profileDataId", c.profileDataId)
                put("preferredMode", c.preferredMode.name)
                put("whatsappPackage", c.whatsappPackage)
            }
            array.put(obj)
        }
        return array.toString()
    }

    fun deserializeContacts(rawJson: String?): List<QuickCallContact> {
        if (rawJson.isNullOrBlank()) return emptyList()
        return try {
            val array = JSONArray(rawJson)
            val result = ArrayList<QuickCallContact>(array.length())
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val contactId = obj.optLong("contactId", -1L)
                val name = obj.optString("displayName", "")
                if (contactId < 0L || name.isBlank()) continue
                val modeName = obj.optString("preferredMode", QuickCallMode.VOICE.name)
                val mode = QuickCallMode.entries.firstOrNull { it.name == modeName } ?: QuickCallMode.VOICE
                result.add(
                    QuickCallContact(
                        contactId = contactId,
                        lookupKey = obj.optString("lookupKey", ""),
                        displayName = name,
                        photoUri = obj.optString("photoUri").takeIf { it.isNotBlank() },
                        phoneNumber = obj.optString("phoneNumber").takeIf { it.isNotBlank() },
                        voiceDataId = if (obj.has("voiceDataId") && !obj.isNull("voiceDataId")) obj.optLong("voiceDataId") else null,
                        videoDataId = if (obj.has("videoDataId") && !obj.isNull("videoDataId")) obj.optLong("videoDataId") else null,
                        profileDataId = if (obj.has("profileDataId") && !obj.isNull("profileDataId")) obj.optLong("profileDataId") else null,
                        preferredMode = mode,
                        whatsappPackage = obj.optString("whatsappPackage", WHATSAPP_PACKAGE)
                    )
                )
            }
            result.take(MAX_QUICK_CALL_CONTACTS)
        } catch (e: Exception) {
            Log.w(TAG, "Failed parsing quick call contacts JSON", e)
            emptyList()
        }
    }

    private class MutableContactBuilder(
        val contactId: Long,
        val lookupKey: String,
        val displayName: String,
        var photoUri: String?
    ) {
        var phoneNumber: String? = null
        var voiceDataId: Long? = null
        var videoDataId: Long? = null
        var profileDataId: Long? = null
        var voicePackage: String? = null
        var videoPackage: String? = null
        var profilePackage: String? = null

        fun build(): QuickCallContact {
            val resolvedPkg = voicePackage ?: videoPackage ?: profilePackage ?: WHATSAPP_PACKAGE
            return QuickCallContact(
                contactId = contactId,
                lookupKey = lookupKey,
                displayName = displayName,
                photoUri = photoUri,
                phoneNumber = phoneNumber,
                voiceDataId = voiceDataId,
                videoDataId = videoDataId,
                profileDataId = profileDataId,
                preferredMode = QuickCallMode.VOICE,
                whatsappPackage = resolvedPkg
            )
        }
    }
}
