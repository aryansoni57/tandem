// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.protocol.otp

import kotlin.math.abs

/** A one-time code found in a message. [code] has no spaces or dashes. */
data class OtpMatch(val code: String)

/**
 * Finds a login or verification code in the text of an SMS or a notification.
 *
 * A message needs a keyword such as "code" or "OTP" before anything counts as a code. The code is
 * 4 to 8 digits (also written as `123 456` or `123-456`), or 6 to 8 capital letters and digits that
 * come right after a keyword. Amounts, dates, times, phone numbers and promo messages are rejected.
 */
object OtpExtractor {
    private val keywords =
        Regex(
            "\\b(otp|one[- ]?time|passcode|pass code|verification|verify|security code|authenticat\\w*|" +
                "authoris\\w*|authoriz\\w*|2fa|two[- ]factor|log[- ]?in|sign[- ]?in|code|pin|" +
                "c[oó]digo|clave|kod|kode|codice|bestätigung\\w*|confirmation)\\b|验证码|校验码|인증",
            RegexOption.IGNORE_CASE,
        )

    private val promo =
        Regex(
            "promo|coupon|discount|voucher|cashback|referral|% ?off|tracking (number|id)",
            RegexOption.IGNORE_CASE,
        )

    private val currencyBefore = Regex("(rs\\.?|inr|usd|eur|gbp|\\$|€|£|₹)\\s*$", RegexOption.IGNORE_CASE)

    private val unitAfter =
        Regex(
            "^\\s?(%|rs\\b|inr|usd|eur|gbp|min|mins|minutes?|sec|secs|seconds?|hrs?|hours?|days?|am|pm|km|kg|mb|gb)",
            RegexOption.IGNORE_CASE,
        )

    // Digit groups that are not part of a longer number, a decimal, a date, a time or a phone number.
    private val candidate =
        Regex(
            "(?<![\\w+.,/:$€£₹])(?<!\\d[ -])" +
                "(\\d{3}[- ]\\d{3}(?![- ]?\\d)|\\d{4,8}|(?=[A-Z0-9]*\\d)(?=[A-Z0-9]*[A-Z])[A-Z0-9]{6,8})" +
                "(?![\\w])(?![-/.:,]\\d)",
        )

    private const val NEAR_KEYWORD = 16

    /** Returns the most likely code in [text], or null when it holds none. */
    fun extract(text: String): OtpMatch? {
        if (text.length > MAX_LENGTH || promo.containsMatchIn(text)) return null
        val keywordRanges = keywords.findAll(text).map { it.range }.toList()
        if (keywordRanges.isEmpty()) return null

        var best: Pair<Int, String>? = null
        for (match in candidate.findAll(text)) {
            val value = match.groupValues[1]
            val start = match.range.first
            if (!acceptable(text, value, start, match.range.last + 1)) continue
            val distance = keywordRanges.minOf { distance(it, start) }
            val needsKeywordBefore = isYearLike(value) || value.any { it.isLetter() }
            if (needsKeywordBefore && !keywordJustBefore(text, start)) continue
            if (best == null || distance < best.first) best = distance to value.filter { it.isLetterOrDigit() }
        }
        return best?.let { OtpMatch(it.second) }
    }

    private fun acceptable(
        text: String,
        value: String,
        start: Int,
        end: Int,
    ): Boolean {
        val before = text.substring(maxOf(0, start - 5), start)
        if (currencyBefore.containsMatchIn(before)) return false
        if (unitAfter.containsMatchIn(text.substring(end, minOf(text.length, end + 10)))) return false
        // A run of one repeated digit is a filler, not a code.
        return value.filter { it.isDigit() }.toSet().size > 1 || value.any { it.isLetter() }
    }

    private fun isYearLike(value: String): Boolean = value.length == 4 && value.toIntOrNull() in 1900..2099

    private fun keywordJustBefore(
        text: String,
        start: Int,
    ): Boolean = keywords.containsMatchIn(text.substring(maxOf(0, start - NEAR_KEYWORD), start))

    private fun distance(
        keyword: IntRange,
        position: Int,
    ): Int = if (position > keyword.last) position - keyword.last else abs(keyword.first - position)

    private const val MAX_LENGTH = 600
}
