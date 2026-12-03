package com.rahuldevmurari.expensepro.util

import java.util.Locale

data class ParsedSharedPayment(
    val amount: Double?,
    val note: String
)

/**
 * Pure, zero-permission parser for bank debit SMS or UPI payment text shared
 * by the user via Android's standard ACTION_SEND ("Share to ExpensePro") flow.
 */
object SharedPaymentTextParser {

    private val CURRENCY_AMOUNT_REGEX = Regex(
        """(?i)(?:₹|rs\.?|inr)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)"""
    )

    private val FALLBACK_AMOUNT_REGEX = Regex(
        """(?i)(?:debited(?:\s+by)?|paid|sent|spent|transferred|amt|amount|for)\s*[:\-]?\s*(?:₹|rs\.?|inr)?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)"""
    )

    private val PAYEE_PATTERNS = listOf(
        Regex("""(?i)\b(?:paid|sent|transferred)\s+(?:₹|rs\.?|inr)?\s*[0-9,]+(?:\.[0-9]{1,2})?\s+to\s+([A-Za-z0-9@._&'\-\s]{2,50})"""),
        Regex("""(?i)\b(?:paid|sent)\s+to\s+([A-Za-z0-9@._&'\-\s]{2,50})"""),
        Regex("""(?i)\btrf\s+to\s+([A-Za-z0-9@._&'\-\s]{2,50})"""),
        Regex("""(?i)\bto\s+(?:vpa\s+)?([A-Za-z0-9@._&'\-\s]{2,50})"""),
        Regex("""(?i)\btowards\s+([A-Za-z0-9@._&'\-\s]{2,50})"""),
        Regex("""(?i)\bat\s+([A-Za-z0-9@._&'\-\s]{2,50})"""),
        Regex("""(?i)\binfo[:\-\s]+upi/[a-z0-9]+/([A-Za-z0-9@._&'\-\s]{2,50})""")
    )

    fun parse(rawText: String?): ParsedSharedPayment {
        val cleaned = rawText
            ?.replace("\r\n", " ")
            ?.replace("\n", " ")
            ?.replace(Regex("\\s+"), " ")
            ?.trim()
            .orEmpty()

        if (cleaned.isBlank()) {
            return ParsedSharedPayment(amount = null, note = "")
        }

        val amount = extractAmount(cleaned)
        val payee = extractPayee(cleaned)
        val finalNote = if (payee.isNotBlank()) {
            payee
        } else {
            cleaned.take(80)
        }

        return ParsedSharedPayment(
            amount = amount,
            note = finalNote
        )
    }

    private fun extractAmount(text: String): Double? {
        val primary = CURRENCY_AMOUNT_REGEX.find(text)
            ?.groupValues?.getOrNull(1)
            ?.replace(",", "")
            ?.toDoubleOrNull()
        if (primary != null && primary > 0.0 && primary <= 10_000_000.0) {
            return primary
        }

        val fallback = FALLBACK_AMOUNT_REGEX.find(text)
            ?.groupValues?.getOrNull(1)
            ?.replace(",", "")
            ?.toDoubleOrNull()
        if (fallback != null && fallback > 0.0 && fallback <= 10_000_000.0) {
            return fallback
        }

        return null
    }

    private fun extractPayee(text: String): String {
        for (pattern in PAYEE_PATTERNS) {
            val match = pattern.find(text) ?: continue
            val rawCandidate = match.groupValues.getOrNull(1)?.trim().orEmpty()
            val cleaned = cleanPayeeCandidate(rawCandidate)
            if (cleaned.isNotBlank()) return cleaned
        }
        return ""
    }

    private fun cleanPayeeCandidate(raw: String): String {
        if (raw.isBlank()) return ""
        val stopTokens = listOf(
            " on ", " via ", " from ", " using ", " ref ", " utr ", " avbl ",
            " bal ", " balance ", " if not ", " call ", " sms ", " successfully",
            " completed", " for ", " with ", ".", ",", "|", "(", ";", "\n"
        )
        var result = raw.trim()
        for (stop in stopTokens) {
            val idx = result.indexOf(stop, ignoreCase = true)
            if (idx > 0) {
                result = result.substring(0, idx)
            }
        }
        result = result.trim().trimEnd('-', ':', '.', ',')
        if (result.length < 2) return ""
        val lower = result.lowercase(Locale.US)
        if (lower in setOf("your", "account", "a/c", "acct", "upi", "bank")) {
            return ""
        }
        return result.take(50)
    }
}
