package com.example.data.security

import com.example.data.firebase.PeerDirectoryState
import com.example.data.model.normalizeUsername
import kotlin.math.max
import kotlin.math.min

data class LinkSafetyReport(
    val url: String,
    val isSuspicious: Boolean,
    val reasons: List<String>
)

data class FileSafetyReport(
    val fileName: String,
    val isDangerous: Boolean,
    val reason: String?
)

data class ImpersonationWarning(
    val matchesDisplayName: String,
    val officialUsername: String,
    val similarity: Double,
    val messageAr: String,
    val messageEn: String
)

data class SpamCheckResult(
    val isSpam: Boolean,
    val reason: String = ""
)

/**
 * Pure-Kotlin security helpers for RYSAL Phase 2:
 *  - Anti-impersonation similarity detection (cautious alerts, never automatic accusations)
 *  - Suspicious URL & dangerous attachment scanner
 *  - Group anti-spam / flooding detector
 */
object SecurityGuard {

    private val urlRegex = Regex(
        """(?i)\b((?:https?://|www\.)[^\s<>"{}|\\^`\[\]]+|(?:bit\.ly|tinyurl\.com|t\.co|rb\.gy|is\.gd|shorturl\.at|cutt\.ly|ow\.ly)/[^\s<>"{}|\\^`\[\]]+)"""
    )

    private val dangerousExtensions = setOf(
        "apk", "xapk", "apks", "exe", "msi", "bat", "cmd", "scr", "vbs", "vbe",
        "js", "jse", "wsf", "ps1", "sh", "jar", "dex", "so", "dll", "pif", "com", "hta"
    )

    private val suspiciousTlds = setOf(
        "zip", "mov", "xyz", "top", "click", "gq", "tk", "ml", "cf", "ga", "loan", "buzz", "work", "rest"
    )

    private val shortenerHosts = setOf(
        "bit.ly", "tinyurl.com", "t.co", "rb.gy", "is.gd", "shorturl.at", "cutt.ly", "ow.ly"
    )

    private val phishingKeywords = listOf(
        "login-verify", "verify-account", "free-gift", "claim-prize", "reset-password",
        "rysal-verify", "rysal-support", "whatsapp-gold", "bank-update", "airdrop", "seed-phrase"
    )

    private val ipHostRegex = Regex("""^\d{1,3}(\.\d{1,3}){3}(:\d+)?$""")

    fun extractUrls(text: String): List<String> =
        urlRegex.findAll(text).map { it.value.trimEnd('.', ',', ';', ')', ']', '،', '؟') }.distinct().toList()

    fun analyzeUrl(rawUrl: String): LinkSafetyReport {
        val normalized = if (rawUrl.startsWith("http://", true) || rawUrl.startsWith("https://", true)) {
            rawUrl
        } else {
            "https://$rawUrl"
        }
        val reasons = mutableListOf<String>()
        val lower = normalized.lowercase()
        val host = runCatching {
            val afterScheme = lower.substringAfter("://")
            afterScheme.substringBefore('/').substringBefore('?').substringBefore('#').substringAfter('@')
        }.getOrDefault("")
        val cleanHost = host.substringBefore(':')

        if (lower.startsWith("http://")) {
            reasons.add("رابط غير مشفر (HTTP)")
        }
        if (lower.contains("://") && lower.substringAfter("://").substringBefore('/').contains('@')) {
            reasons.add("الرابط يخفي النطاق الحقيقي باستخدام @")
        }
        if (ipHostRegex.matches(cleanHost)) {
            reasons.add("الرابط يستخدم عنوان IP مباشر بدل موقع موثوق")
        }
        if (cleanHost.contains("xn--")) {
            reasons.add("الرابط يستخدم أحرفًا مموّهة (Punycode)")
        }
        if (cleanHost in shortenerHosts) {
            reasons.add("رابط مختصر يخفي الوجهة النهائية")
        }
        val tld = cleanHost.substringAfterLast('.', "")
        if (tld in suspiciousTlds) {
            reasons.add("امتداد النطاق (.$tld) كثير الاستخدام في الروابط المشبوهة")
        }
        if (phishingKeywords.any { lower.contains(it) }) {
            reasons.add("يحتوي على كلمات شائعة في روابط التصيّد")
        }
        if (cleanHost.count { it == '.' } >= 4) {
            reasons.add("عدد نطاقات فرعية مرتفع وغير معتاد")
        }

        return LinkSafetyReport(
            url = rawUrl,
            isSuspicious = reasons.isNotEmpty(),
            reasons = reasons
        )
    }

    fun analyzeLinksInText(text: String): List<LinkSafetyReport> =
        extractUrls(text).map { analyzeUrl(it) }.filter { it.isSuspicious }

    private val bidiControlChars = setOf(
        '\u202A', '\u202B', '\u202C', '\u202D', '\u202E',
        '\u2066', '\u2067', '\u2068', '\u2069', '\u200E', '\u200F'
    )

    fun analyzeFileName(fileName: String?): FileSafetyReport {
        val raw = fileName?.trim().orEmpty()
        if (raw.isBlank()) return FileSafetyReport("", false, null)
        val hasBidiSpoof = raw.any { it in bidiControlChars }
        val clean = raw.filterNot { it in bidiControlChars || it.code < 0x20 || it.code == 0x7F }
        if (hasBidiSpoof) {
            return FileSafetyReport(
                clean,
                true,
                "تنبيه خطير: اسم الملف يحتوي على رموز إخفاء/عكس اتجاه قد تخفي الامتداد الحقيقي"
            )
        }
        val lower = clean.lowercase()
        val parts = lower.split('.').filter { it.isNotBlank() }
        if (parts.size < 2) return FileSafetyReport(clean, false, null)
        val ext = parts.last()
        val prevExt = if (parts.size >= 3) parts[parts.size - 2] else null

        if (ext in dangerousExtensions) {
            val doubleNote = if (prevExt != null && prevExt in setOf("pdf", "jpg", "jpeg", "png", "mp4", "doc", "docx", "txt")) {
                "تنبيه خطير: امتداد مزدوج مموّه (.$prevExt.$ext)"
            } else {
                "ملف تنفيذي قد يضر الجهاز (.$ext) — لا تفتحه إلا من مصدر موثوق"
            }
            return FileSafetyReport(clean, true, doubleNote)
        }
        return FileSafetyReport(clean, false, null)
    }

    /**
     * Checks whether a non-verified account strongly resembles the official OWNER
     * or another verified account name/username. Never labels anyone a scammer automatically;
     * prompts the user to verify the exact @username carefully.
     */
    fun checkImpersonation(
        candidateUid: String,
        candidateUsername: String,
        candidateDisplayName: String,
        peerDir: PeerDirectoryState
    ): ImpersonationWarning? {
        if (candidateUid.isBlank() && candidateUsername.isBlank()) return null
        // Official verified accounts and the sole OWNER never trigger impersonation warnings
        if (peerDir.isOriginalOwner(candidateUid, candidateUsername)) return null
        if (peerDir.isVerified(candidateUid, candidateUsername)) return null

        val rawCandUser = normalizeUsername(candidateUsername)
        val cleanCandUser = foldConfusables(rawCandUser)
        val cleanCandName = foldConfusables(candidateDisplayName)

        // Compare against official sole OWNER first (highest priority)
        val ownerCard = peerDir.ownerCard
        if (ownerCard != null) {
            val rawOwnerUser = normalizeUsername(ownerCard.username)
            val ownerUser = foldConfusables(rawOwnerUser)
            val ownerName = foldConfusables(ownerCard.displayName)
            val userSim = similarity(cleanCandUser, ownerUser)
            val nameSim = similarity(cleanCandName, ownerName)
            val best = max(userSim, nameSim)
            if (best >= 0.78 && rawCandUser != rawOwnerUser) {
                return ImpersonationWarning(
                    matchesDisplayName = ownerCard.displayName,
                    officialUsername = ownerCard.username,
                    similarity = best,
                    messageAr = "تنبيه تحقّق: يوجد تشابه ملحوظ مع الحساب الرسمي للمالك (@${ownerCard.username}). تأكّد من اسم المستخدم وعلامة التوثيق الزرقاء قبل المشاركة.",
                    messageEn = "Verification notice: this profile closely resembles the official owner account (@${ownerCard.username}). Confirm the exact @username and blue badge first."
                )
            }
        }

        // Also warn if someone tries to use misleading official-brand terms without verification
        val reservedHints = listOf("rysal", "ريسال", "المالك", "official", "support", "ادارة")
        val suspiciousOfficialHint = reservedHints.any { hint ->
            val h = foldConfusables(hint)
            cleanCandName.contains(h) || cleanCandUser.contains(h)
        }
        if (suspiciousOfficialHint) {
            return ImpersonationWarning(
                matchesDisplayName = "RYSAL",
                officialUsername = peerDir.ownerUsername.ifBlank { "owner" },
                similarity = 0.80,
                messageAr = "تنبيه تحقّق: هذا الحساب يحمل اسمًا رسميًا أو مشابهًا لإدارة RYSAL دون علامة توثيق زرقاء. تحقّق من الهوية قبل إرسال أي بيانات.",
                messageEn = "Verification notice: this account uses an official-sounding RYSAL name without a verified blue badge. Double-check identity before sharing details."
            )
        }

        // Compare against verified usernames registry
        for (vUser in peerDir.verifiedUsernames) {
            val rawVerified = normalizeUsername(vUser)
            val folded = foldConfusables(rawVerified)
            if (folded.length < 3 || rawCandUser == rawVerified) continue
            val sim = similarity(cleanCandUser, folded)
            if (sim >= 0.82) {
                return ImpersonationWarning(
                    matchesDisplayName = "@$vUser",
                    officialUsername = vUser,
                    similarity = sim,
                    messageAr = "تنبيه تحقّق: اسم المستخدم قريب جدًا من الحساب الموثّق (@$vUser). تأكّد من صحة الحساب.",
                    messageEn = "Verification notice: this username closely resembles verified account (@$vUser)."
                )
            }
        }

        return null
    }

    internal fun foldConfusables(input: String): String {
        val lower = input.trim().lowercase()
        val sb = StringBuilder(lower.length)
        for (ch in lower) {
            val mapped = when (ch) {
                'أ', 'إ', 'آ', 'ٱ' -> 'ا'
                'ة' -> 'ه'
                'ى' -> 'ي'
                'ؤ' -> 'و'
                'ئ' -> 'ي'
                '0' -> 'o'
                '1', '|' -> 'l'
                '3' -> 'e'
                '4' -> 'a'
                '5' -> 's'
                '7' -> 't'
                '_', '-', '.', ' ' -> continue
                else -> ch
            }
            // Skip Arabic diacritics
            if (mapped.code in 0x064B..0x065F || mapped == '\u0640') continue
            sb.append(mapped)
        }
        return sb.toString()
    }

    internal fun similarity(a: String, b: String): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        if (a == b) return 1.0
        val dist = levenshtein(a, b)
        val maxLen = max(a.length, b.length)
        return (1.0 - dist.toDouble() / maxLen.toDouble()).coerceIn(0.0, 1.0)
    }

    private fun levenshtein(a: String, b: String): Int {
        val dp = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = dp[0]
            dp[0] = i
            for (j in 1..b.length) {
                val temp = dp[j]
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                dp[j] = min(min(dp[j] + 1, dp[j - 1] + 1), prev + cost)
                prev = temp
            }
        }
        return dp[b.length]
    }
}

/**
 * Stateful anti-spam detector for group conversations.
 * Blocks rapid duplicate messages, excessive bursts, and suspicious link floods.
 */
object GroupAntiSpamEngine {
    private const val WINDOW_MS = 12_000L
    private const val MAX_MESSAGES_IN_WINDOW = 6
    private const val MAX_IDENTICAL_IN_WINDOW = 3

    private val recentByGroup = mutableMapOf<String, MutableList<Pair<Long, String>>>()

    @Synchronized
    fun check(conversationId: String, text: String, nowMs: Long = System.currentTimeMillis()): SpamCheckResult {
        val clean = text.trim()
        if (clean.isEmpty()) return SpamCheckResult(false)

        val suspiciousLinks = SecurityGuard.analyzeLinksInText(clean)
        if (suspiciousLinks.size >= 2) {
            return SpamCheckResult(true, "روابط مشبوهة متكررة (${suspiciousLinks.size})")
        }

        // Prune expired buckets and bound total tracked groups to avoid unbounded growth
        if (recentByGroup.size >= 64) {
            val iter = recentByGroup.entries.iterator()
            while (iter.hasNext()) {
                val entry = iter.next()
                entry.value.removeAll { nowMs - it.first > WINDOW_MS }
                if (entry.value.isEmpty()) iter.remove()
            }
            if (recentByGroup.size >= 64) {
                recentByGroup.keys.firstOrNull()?.let { recentByGroup.remove(it) }
            }
        }

        val list = recentByGroup.getOrPut(conversationId) { mutableListOf() }
        list.removeAll { nowMs - it.first > WINDOW_MS }

        val identicalCount = list.count { it.second.equals(clean, ignoreCase = true) }
        if (identicalCount >= MAX_IDENTICAL_IN_WINDOW) {
            return SpamCheckResult(true, "تكرار الرسالة نفسها بسرعة (Spam)")
        }

        if (list.size >= MAX_MESSAGES_IN_WINDOW) {
            return SpamCheckResult(true, "إرسال رسائل متلاحقة بسرعة زائدة")
        }

        list.add(nowMs to clean)
        return SpamCheckResult(false)
    }

    @Synchronized
    fun reset(conversationId: String) {
        recentByGroup.remove(conversationId)
    }
}
