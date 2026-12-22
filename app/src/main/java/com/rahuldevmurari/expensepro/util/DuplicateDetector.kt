package com.rahuldevmurari.expensepro.util

import com.rahuldevmurari.expensepro.data.model.TransactionEntity
import java.util.Locale
import kotlin.math.abs

/**
 * Shared duplicate-entry detector reused across Manual Entry, Bill OCR,
 * and Bank Statement Import preview.
 */
object DuplicateDetector {

    private val NON_ALNUM = Regex("[^a-z0-9 ]+")
    private val MULTI_SPACE = Regex("\\s+")

    /**
     * Finds the strongest probable duplicate in [existingTransactions].
     *
     * Match rule:
     * - Same amount (within ±₹0.01)
     * - Same date (or within ±1 day)
     * - AND (same type + same account OR similar normalized note/merchant)
     */
    fun findDuplicate(
        existingTransactions: List<TransactionEntity>,
        amount: Double,
        date: String,
        type: String,
        account: String,
        note: String,
        excludeId: String? = null
    ): TransactionEntity? {
        if (amount <= 0.0) return null
        val targetDay = MoneyAndDateUtils.parseToEpochDay(date)
        if (targetDay <= 0L) return null

        val normTargetType = type.trim().lowercase(Locale.US)
        val normTargetAcc = account.trim().lowercase(Locale.US)
        val normTargetNote = normalizeNote(note)

        var bestMatch: TransactionEntity? = null
        var bestScore = 0

        for (tx in existingTransactions) {
            if (excludeId != null && tx.id == excludeId) continue
            if (abs(tx.amount - amount) > 0.011) continue

            val txDay = MoneyAndDateUtils.parseToEpochDay(tx.date, tx.timestamp)
            if (txDay <= 0L) continue
            val dayDiff = abs(txDay - targetDay)
            if (dayDiff > 1L) continue

            val sameType = tx.type.trim().lowercase(Locale.US) == normTargetType
            val sameAccount = tx.account.trim().lowercase(Locale.US) == normTargetAcc
            val similarNote = isSimilarNote(normTargetNote, normalizeNote(tx.note))

            if ((sameType && sameAccount) || similarNote) {
                var score = if (dayDiff == 0L) 10 else 5
                if (sameType) score += 4
                if (sameAccount) score += 4
                if (similarNote) score += 6
                if (score > bestScore) {
                    bestScore = score
                    bestMatch = tx
                }
            }
        }
        return bestMatch
    }

    private fun normalizeNote(raw: String): String {
        return raw.lowercase(Locale.US)
            .replace(NON_ALNUM, " ")
            .replace(MULTI_SPACE, " ")
            .trim()
    }

    private fun isSimilarNote(a: String, b: String): Boolean {
        if (a.length < 3 || b.length < 3) return false
        if (a == b || a.contains(b) || b.contains(a)) return true
        val tokensA = a.split(" ").filter { it.length >= 3 }.toSet()
        val tokensB = b.split(" ").filter { it.length >= 3 }.toSet()
        if (tokensA.isEmpty() || tokensB.isEmpty()) return false
        val overlap = tokensA.intersect(tokensB).size
        return overlap >= 1 && overlap.toDouble() / minOf(tokensA.size, tokensB.size).toDouble() >= 0.5
    }
}
