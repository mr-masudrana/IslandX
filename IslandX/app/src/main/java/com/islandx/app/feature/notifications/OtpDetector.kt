package com.islandx.app.feature.notifications

data class OtpMatch(
    val code: String,
    val provider: String
)

/**
 * Pure JVM-safe detector for one-time verification, confirmation, and 2FA codes across
 * SMS, Truecaller, email apps (Gmail/Outlook/etc.), GitHub, messaging, and banking alerts.
 */
object OtpDetector {

    private val OTP_CONTEXT_REGEX = Regex(
        """\b(?:otp|one[\s-]?time[\s-]?(?:password|passcode|pin|code)|(?:confirmation|confirm|verification|verify|security|login|sign[\s-]?in|device|launch|sudo|single[\s-]?use|auth(?:entication|orization)?|access|reset|recovery|activation|validation|secret|temporary|temp)[\s-]+(?:code|pin|passcode)|passcode|2fa|mfa|t[\s-]?pin|mpin|verif(?:y|ication)|confirm(?:\s+your|\s+account|\s+email)?|following\s+code|enter\s+(?:the\s+|this\s+)?code|use\s+(?:the\s+|this\s+)?code|(?:code|pin)\s+is)\b""",
        RegexOption.IGNORE_CASE
    )

    // Bangla OTP wording. No \\b here: Java word boundaries are unreliable around Bengali combining marks.
    private val BANGLA_CONTEXT_REGEX = Regex(
        "(?:ওটিপি|ও\\s?টি\\s?পি|ভেরিফিকেশন|ভেরিফাই|যাচাইকরণ|যাচাই|পাসকোড|এককালীন|ওয়ান[\\s-]*টাইম|" +
            "(?:নিরাপত্তা|লগইন|লগ\\s?ইন|সিকিউরিটি|কনফার্মেশন|নিশ্চিতকরণ)\\s*(?:কোড|পিন)|" +
            "(?:আপনার|এই|নিচের|নিম্নলিখিত)\\s*(?:কোড|পিন)|" +
            "কোড\\s*(?:হলো|হল|হচ্ছে|:)|পিন\\s*(?:হলো|হল|হচ্ছে|:))",
        RegexOption.IGNORE_CASE
    )

    // Currency markers (English + Bangla) so amounts such as "৳1500" or "1500 টাকা" are not read as codes.
    private val AMOUNT_SUFFIX_REGEX = Regex(
        """^\s*(?:টাকা|taka|tk\b|bdt\b|৳)""",
        RegexOption.IGNORE_CASE
    )

    private fun normalizeDigits(text: String): String {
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
                    in '\u09E6'..'\u09EF' -> '0' + (ch - '\u09E6') // Bengali digits
                    in '\u0966'..'\u096F' -> '0' + (ch - '\u0966') // Devanagari digits
                    else -> ch
                }
            )
        }
        return sb.toString()
    }

    private fun findContextRanges(corpus: String): List<IntRange> {
        val ranges = ArrayList<IntRange>()
        OTP_CONTEXT_REGEX.findAll(corpus).forEach { ranges.add(it.range) }
        BANGLA_CONTEXT_REGEX.findAll(corpus).forEach { ranges.add(it.range) }
        return ranges
    }

    private fun hasOtpContext(corpus: String): Boolean =
        OTP_CONTEXT_REGEX.containsMatchIn(corpus) || BANGLA_CONTEXT_REGEX.containsMatchIn(corpus)

    private val LABEL_PREFIX_REGEX = Regex(
        """(?:otp|code|pin|passcode)\s*(?:is|:|#)?\s*$""",
        RegexOption.IGNORE_CASE
    )

    // Numeric 4-8 digit codes, optionally grouped as 123 456 / 123-456 / 1234 5678 / 1234-5678
    private val CODE_CANDIDATE_REGEX = Regex(
        """(?<![A-Za-z0-9./=@?&])(\d{3}[\s-]\d{3}|\d{4}[\s-]\d{4}|\d{4,8})(?![A-Za-z0-9])"""
    )

    // Uppercase alphanumeric codes (e.g. Discord/GitHub/AWS "K7M2-9P4Q" or "A7K9M2") only when directly labeled
    private val LABELED_ALPHANUMERIC_REGEX = Regex(
        """(?i:confirmation\s+code|verification\s+code|security\s+code|passcode|otp|code)\s*(?:is|:|#)?\s{1,3}([A-Z0-9]{2,4}-?[A-Z0-9]{3,5})(?![A-Za-z0-9])"""
    )

    // Reject monetary amounts / order / PNR / reference / postal address numbers directly preceding a token
    private val FALSE_PREFIX_REGEX = Regex(
        """(?:rs\.?|inr|₹|৳|tk\.?|bdt|\$|€|£|order\s*#?|ref(?:erence)?\s*(?:no\.?|id)?|txn\s*(?:id)?|pnr|utr|a/c\s*x*|©|copyright|zip\s*code|postal\s*code|port\s*#?|,\s*(?:CA|NY|TX|WA))\s*:?\s*$""",
        RegexOption.IGNORE_CASE
    )

    private val EMAIL_FOOTER_REGEX = Regex(
        """(?:san\s+francisco|california|colin\s+p\s+kelly|inc\.|llc|street|avenue|copyright|©)""",
        RegexOption.IGNORE_CASE
    )

    private val ISO_DATE_PREFIX_OR_SUFFIX_REGEX = Regex("""^\d{4}[-/]\d{1,2}[-/]\d{1,2}""")

    private val KNOWN_BRANDS: List<Pair<Regex, String>> = listOf(
        Regex("""\bgithub\b""", RegexOption.IGNORE_CASE) to "GitHub",
        Regex("""\bgitlab\b""", RegexOption.IGNORE_CASE) to "GitLab",
        Regex("""\bgoogle\b|accounts\.google""", RegexOption.IGNORE_CASE) to "Google",
        Regex("""\bmicrosoft\b|\boutlook\b|account\.live""", RegexOption.IGNORE_CASE) to "Microsoft",
        Regex("""\bapple\b|\bicloud\b""", RegexOption.IGNORE_CASE) to "Apple",
        Regex("""\bamazon\b""", RegexOption.IGNORE_CASE) to "Amazon",
        Regex("""\bdiscord\b""", RegexOption.IGNORE_CASE) to "Discord",
        Regex("""\bopenai\b|\bchatgpt\b""", RegexOption.IGNORE_CASE) to "OpenAI",
        Regex("""\bpaytm\b""", RegexOption.IGNORE_CASE) to "Paytm",
        Regex("""\bphonepe\b""", RegexOption.IGNORE_CASE) to "PhonePe",
        Regex("""\brazorpay\b""", RegexOption.IGNORE_CASE) to "Razorpay",
        Regex("""\bflipkart\b""", RegexOption.IGNORE_CASE) to "Flipkart",
        Regex("""\bswiggy\b""", RegexOption.IGNORE_CASE) to "Swiggy",
        Regex("""\bzomato\b""", RegexOption.IGNORE_CASE) to "Zomato",
        Regex("""\binstagram\b""", RegexOption.IGNORE_CASE) to "Instagram",
        Regex("""\bwhatsapp\b""", RegexOption.IGNORE_CASE) to "WhatsApp",
        Regex("""\blinkedin\b""", RegexOption.IGNORE_CASE) to "LinkedIn",
        Regex("""\bcloudflare\b""", RegexOption.IGNORE_CASE) to "Cloudflare",
        Regex("""\bvercel\b""", RegexOption.IGNORE_CASE) to "Vercel",
        Regex("""\bsteam\b""", RegexOption.IGNORE_CASE) to "Steam",
        Regex("""\bstripe\b""", RegexOption.IGNORE_CASE) to "Stripe",
        Regex("""\bhdfc\b""", RegexOption.IGNORE_CASE) to "HDFC",
        Regex("""\bicici\b""", RegexOption.IGNORE_CASE) to "ICICI",
        Regex("""\bsbi\b""", RegexOption.IGNORE_CASE) to "SBI",
        Regex("""\baxis\b""", RegexOption.IGNORE_CASE) to "Axis",
        Regex("""\bkotak\b""", RegexOption.IGNORE_CASE) to "Kotak",
        Regex("""\bairtel\b""", RegexOption.IGNORE_CASE) to "Airtel",
        Regex("""\bjio\b""", RegexOption.IGNORE_CASE) to "Jio",
        Regex("""bkash""", RegexOption.IGNORE_CASE) to "bKash",
        Regex("""\bnagad\b""", RegexOption.IGNORE_CASE) to "Nagad",
        Regex("""\brocket\b|\bdbbl\b""", RegexOption.IGNORE_CASE) to "Rocket",
        Regex("""\bupay\b""", RegexOption.IGNORE_CASE) to "Upay",
        Regex("""grameenphone|গ্রামীণফোন""", RegexOption.IGNORE_CASE) to "Grameenphone",
        Regex("""\brobi\b""", RegexOption.IGNORE_CASE) to "Robi",
        Regex("""banglalink|বাংলালিংক""", RegexOption.IGNORE_CASE) to "Banglalink",
        Regex("""teletalk|টেলিটক""", RegexOption.IGNORE_CASE) to "Teletalk",
        Regex("""\bpathao\b|পাঠাও""", RegexOption.IGNORE_CASE) to "Pathao",
        Regex("""foodpanda""", RegexOption.IGNORE_CASE) to "foodpanda",
        Regex("""\bdaraz\b""", RegexOption.IGNORE_CASE) to "Daraz",
        Regex("""\bfacebook\b|\bmessenger\b""", RegexOption.IGNORE_CASE) to "Facebook",
        Regex("""\btelegram\b""", RegexOption.IGNORE_CASE) to "Telegram"
    )

    private val GENERIC_MAIL_OR_SMS_APPS = setOf(
        "gmail", "mail", "email", "outlook", "yahoo mail", "proton mail", "protonmail",
        "spark", "thunderbird", "messages", "sms", "truecaller"
    )

    private data class ScoredCandidate(
        val code: String,
        val score: Int,
        val position: Int
    )

    fun extractOtp(
        sender: String,
        body: String,
        appName: String,
        extraSearchText: String = ""
    ): OtpMatch? {
        val searchCorpus = normalizeDigits(buildSearchCorpus(sender, body, extraSearchText))
        if (searchCorpus.isBlank() || !hasOtpContext(searchCorpus)) {
            return null
        }

        val contextRanges = findContextRanges(searchCorpus)
        val candidates = ArrayList<ScoredCandidate>()

        for (match in CODE_CANDIDATE_REGEX.findAll(searchCorpus)) {
            val raw = match.groupValues[1]
            val digitsOnly = raw.filter { it.isDigit() }
            if (digitsOnly.length !in 4..8) continue

            val start = match.range.first
            val end = match.range.last + 1
            if (shouldRejectMatch(searchCorpus, start, end, digitsOnly)) continue

            val score = scoreCandidate(searchCorpus, start, end, digitsOnly.length, contextRanges)
            candidates.add(ScoredCandidate(code = digitsOnly, score = score, position = start))
        }

        for (match in LABELED_ALPHANUMERIC_REGEX.findAll(searchCorpus)) {
            val raw = match.groupValues[1].trim()
            val normalized = raw.replace("-", "")
            // Must contain at least one digit and at least one uppercase letter (pure numeric already handled)
            if (normalized.length !in 5..8) continue
            if (!normalized.any { it.isDigit() } || !normalized.any { it.isLetter() }) continue

            val tokenStart = match.groups[1]?.range?.first ?: match.range.first
            val tokenEnd = (match.groups[1]?.range?.last ?: match.range.last) + 1
            val prefixSlice = searchCorpus.substring((tokenStart - 28).coerceAtLeast(0), tokenStart)
            if (FALSE_PREFIX_REGEX.containsMatchIn(prefixSlice)) continue

            val score = scoreCandidate(searchCorpus, tokenStart, tokenEnd, normalized.length, contextRanges) + 15
            candidates.add(ScoredCandidate(code = raw, score = score, position = tokenStart))
        }

        val best = candidates.maxWithOrNull(compareBy<ScoredCandidate> { it.score }.thenByDescending { -it.position })
            ?: return null
        if (best.score < 0) return null

        val provider = deriveProvider(sender = sender, appName = appName, searchCorpus = searchCorpus)
        return OtpMatch(code = best.code, provider = provider)
    }

    /**
     * Returns true if [text] contains [code] (ignoring dashes/spaces).
     */
    fun containsOtpCode(text: String, code: String): Boolean {
        if (text.isBlank() || code.isBlank()) return false
        val normalizedText = normalizeDigits(text)
        val normalizedCode = normalizeDigits(code)
        if (normalizedText.contains(normalizedCode, ignoreCase = true)) return true
        val strippedTarget = normalizedCode.filter { it.isLetterOrDigit() }
        if (strippedTarget.isEmpty()) return false
        val strippedText = normalizedText.filter { it.isLetterOrDigit() }
        return strippedText.contains(strippedTarget, ignoreCase = true)
    }

    /**
     * Finds the first line/sentence from [searchCorpus] that directly shows the OTP code,
     * useful when an email bundle puts the OTP on an InboxStyle line or subject rather than latestMessage.
     */
    fun findMatchingSnippet(searchCorpus: String, code: String): String {
        if (searchCorpus.isBlank() || code.isBlank()) return ""
        return searchCorpus.lineSequence()
            .map { it.trim() }
            .firstOrNull { it.isNotBlank() && containsOtpCode(it, code) }
            .orEmpty()
    }

    private fun buildSearchCorpus(sender: String, body: String, extraSearchText: String): String {
        val parts = LinkedHashSet<String>(6)
        if (body.isNotBlank()) parts.add(body.trim())
        if (sender.isNotBlank()) parts.add(sender.trim())
        if (extraSearchText.isNotBlank()) {
            for (line in extraSearchText.lineSequence()) {
                val trimmed = line.trim()
                if (trimmed.isNotEmpty()) parts.add(trimmed)
            }
        }
        return parts.joinToString("\n")
    }

    private fun shouldRejectMatch(text: String, start: Int, end: Int, digitsOnly: String): Boolean {
        val prefixStart = (start - 28).coerceAtLeast(0)
        val prefixSlice = text.substring(prefixStart, start)
        if (FALSE_PREFIX_REGEX.containsMatchIn(prefixSlice)) return true

        // Reject currency amounts such as "1500 টাকা" / "1500 Tk"
        if (AMOUNT_SUFFIX_REGEX.containsMatchIn(text.substring(end, (end + 12).coerceAtMost(text.length)))) return true

        // Reject ISO dates like 2026-12-02 or time like 10:30:45
        val localSlice = text.substring(start, (start + 12).coerceAtMost(text.length))
        if (ISO_DATE_PREFIX_OR_SUFFIX_REGEX.containsMatchIn(localSlice)) return true
        if (start > 0 && text[start - 1] == ':') return true
        if (end < text.length && text[end] == ':') return true

        // Reject US/email postal address numbers in footers unless tight OTP label precedes them
        val contextWindow = text.substring((start - 36).coerceAtLeast(0), (end + 24).coerceAtMost(text.length))
        if (EMAIL_FOOTER_REGEX.containsMatchIn(contextWindow) && !LABEL_PREFIX_REGEX.containsMatchIn(prefixSlice)) {
            return true
        }

        // Reject 4-digit calendar years (1990..2039) unless immediately adjacent to an OTP/code/is phrase
        val numericVal = digitsOnly.toIntOrNull()
        if (digitsOnly.length == 4 && numericVal != null && numericVal in 1990..2039) {
            val tightPrefix = text.substring((start - 18).coerceAtLeast(0), start)
            val tightSuffix = text.substring(end, (end + 16).coerceAtMost(text.length))
            val adjacentContext = hasOtpContext(tightPrefix) ||
                LABEL_PREFIX_REGEX.containsMatchIn(tightPrefix) ||
                tightPrefix.trimEnd().endsWith("is", ignoreCase = true) ||
                tightSuffix.trimStart().startsWith("is your", ignoreCase = true)
            if (!adjacentContext) return true
        }
        return false
    }

    private fun scoreCandidate(
        text: String,
        start: Int,
        end: Int,
        tokenLength: Int,
        contextRanges: List<IntRange>
    ): Int {
        val tightPrefix = text.substring((start - 24).coerceAtLeast(0), start)
        val tightSuffix = text.substring(end, (end + 24).coerceAtMost(text.length))

        var minDist = Int.MAX_VALUE
        for (range in contextRanges) {
            val d = when {
                range.last < start -> start - range.last
                range.first > end -> range.first - end
                else -> 0
            }
            if (d < minDist) minDist = d
        }

        var score = when {
            minDist <= 24 -> 90
            minDist <= 65 -> 60
            minDist <= 140 -> 30
            else -> 5
        }

        if (LABEL_PREFIX_REGEX.containsMatchIn(tightPrefix)) score += 60
        if (tightSuffix.trimStart().startsWith("is your", ignoreCase = true) ||
            tightSuffix.trimStart().startsWith("is the", ignoreCase = true)
        ) {
            score += 55
        }
        if (tokenLength in 6..8) score += 15 else if (tokenLength == 4) score += 5
        return score
    }

    private fun deriveProvider(sender: String, appName: String, searchCorpus: String): String {
        val cleanedSender = sender
            .replace(Regex("""<[^>]+@[^>]+>"""), "") // Strip " <noreply@github.com>"
            .replace(Regex("""^[A-Z]{2}-"""), "") // Strip Indian DLT SMS header prefixes like AD-, VM-, JD-
            .trim()

        val isGenericSender = cleanedSender.isBlank() ||
            cleanedSender.contains('@') ||
            cleanedSender.all { it.isDigit() || it == '+' || it == '-' || it == ' ' } ||
            cleanedSender.lowercase() in GENERIC_MAIL_OR_SMS_APPS

        if (!isGenericSender) {
            for ((regex, brand) in KNOWN_BRANDS) {
                if (regex.containsMatchIn(cleanedSender) && cleanedSender.length > brand.length + 4) {
                    return brand
                }
            }
            return cleanedSender.take(18)
        }

        // For mail / SMS / Truecaller notifications, detect known brand from sender email or body
        val brandProbe = "$sender\n$searchCorpus"
        for ((regex, brand) in KNOWN_BRANDS) {
            if (regex.containsMatchIn(brandProbe)) return brand
        }

        // Email domain fallback e.g. "no-reply@mail.notion.so" -> "Notion"
        val emailMatch = Regex("""@([A-Za-z0-9-]+(?:\.[A-Za-z0-9-]+)+)""").find(sender)
        if (emailMatch != null) {
            val hostParts = emailMatch.groupValues[1].split('.').filter {
                it.lowercase() !in setOf("mail", "email", "notify", "notifications", "accounts", "auth", "com", "org", "net", "io", "in", "co", "so", "app")
            }
            val domainBrand = hostParts.firstOrNull()?.replaceFirstChar { it.uppercaseChar() }
            if (!domainBrand.isNullOrBlank()) return domainBrand.take(18)
        }

        return when {
            cleanedSender.isNotBlank() && !cleanedSender.all { it.isDigit() || it == '+' } -> cleanedSender.take(18)
            appName.isNotBlank() -> appName.take(18)
            else -> "OTP"
        }
    }
}

