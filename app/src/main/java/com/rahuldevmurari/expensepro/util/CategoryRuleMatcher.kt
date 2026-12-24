package com.rahuldevmurari.expensepro.util

import com.rahuldevmurari.expensepro.data.model.CategoryRuleEntity
import java.util.Locale

/**
 * Pure helper for matching user-defined auto-category keyword rules against
 * transaction notes, bank statement descriptions, and Bill OCR merchant text.
 *
 * Longest matching keyword wins so specific rules (e.g. "swiggy instamart")
 * take priority over shorter ones (e.g. "swiggy").
 */
object CategoryRuleMatcher {
    fun findBestMatch(
        text: String,
        rules: List<CategoryRuleEntity>
    ): CategoryRuleEntity? {
        val haystack = text.trim().lowercase(Locale.US)
        if (haystack.isEmpty() || rules.isEmpty()) return null
        return rules
            .asSequence()
            .filter { it.isActive && it.keyword.isNotBlank() && it.category.isNotBlank() }
            .filter { rule -> haystack.contains(rule.keyword.trim().lowercase(Locale.US)) }
            .maxByOrNull { it.keyword.trim().length }
    }
}
