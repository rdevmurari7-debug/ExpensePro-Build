package com.rahuldevmurari.expensepro.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rahuldevmurari.expensepro.R
import com.rahuldevmurari.expensepro.data.model.TransactionEntity
import java.util.Locale

fun matchesTransactionFilters(
    tx: TransactionEntity,
    query: String,
    typeFilter: String,
    accountFilter: String,
    startDate: String?,
    endDate: String?
): Boolean {
    val matchesRange = if (!startDate.isNullOrBlank() || !endDate.isNullOrBlank()) {
        com.rahuldevmurari.expensepro.util.MoneyAndDateUtils.isDateInRange(tx.date, startDate, endDate, tx.timestamp)
    } else true
    if (!matchesRange) return false

    val matchesType = when (typeFilter) {
        "Debit" -> tx.type.equals("Expense", ignoreCase = true)
        "Credit" -> tx.type.equals("Income", ignoreCase = true)
        "Transfer" -> tx.isTransferEntry
        "Personal" -> tx.canonicalScope == "personal"
        "Family" -> tx.isFamilyScope
        "Business" -> tx.canonicalScope == "business"
        "Split" -> !tx.categorySplits.isNullOrEmpty()
        "Trip" -> !tx.tripId.isNullOrBlank()
        else -> true
    }
    if (!matchesType) return false

    val matchesAccount = when (accountFilter) {
        "Bank" -> tx.account.contains("Bank", ignoreCase = true)
        "Cash" -> tx.account.contains("Cash", ignoreCase = true)
        "Credit Card" -> tx.account.contains("Credit Card", ignoreCase = true)
        else -> true
    }
    if (!matchesAccount) return false

    val q = query.trim()
    if (q.isEmpty()) return true

    val amountIntStr = tx.amount.toLong().toString()
    val amountDecStr = String.format(Locale.US, "%.2f", tx.amount)
    return tx.note.contains(q, ignoreCase = true) ||
            tx.category.contains(q, ignoreCase = true) ||
            tx.account.contains(q, ignoreCase = true) ||
            tx.tags.contains(q, ignoreCase = true) ||
            tx.remarks.contains(q, ignoreCase = true) ||
            tx.location.contains(q, ignoreCase = true) ||
            amountIntStr.contains(q, ignoreCase = true) ||
            amountDecStr.contains(q, ignoreCase = true)
}

@Composable
fun TransactionSearchFilterBar(
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    typeFilter: String,
    onTypeFilterChange: (String) -> Unit,
    accountFilter: String,
    onAccountFilterChange: (String) -> Unit,
    startDate: String?,
    endDate: String?,
    onDateRangeClick: () -> Unit,
    onClearDateRange: () -> Unit,
    onClearAllFilters: () -> Unit,
    resultCount: Int,
    modifier: Modifier = Modifier
) {
    val hasDateRange = !startDate.isNullOrBlank() && !endDate.isNullOrBlank()
    val hasActiveFilters = searchQuery.isNotBlank() || typeFilter != "All" || accountFilter != "All" || hasDateRange

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Search Input + Date Range Button
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = stringResource(R.string.search_placeholder_tx),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    TextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        placeholder = {
                            Text(
                                text = stringResource(R.string.search_placeholder_tx),
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        singleLine = true,
                        trailingIcon = if (searchQuery.isNotEmpty()) {
                            {
                                IconButton(
                                    onClick = { onSearchQueryChange("") },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = stringResource(R.string.action_clear),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        } else null,
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("global_search_input")
                    )
                }
            }

            Surface(
                color = if (hasDateRange) Color(0xFF2563EB) else MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(
                    1.dp,
                    if (hasDateRange) Color(0xFF2563EB) else MaterialTheme.colorScheme.outline
                ),
                modifier = Modifier
                    .wrapContentWidth()
                    .heightIn(min = 52.dp)
                    .clickable(onClick = onDateRangeClick)
                    .testTag("filter_date_range_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.DateRange,
                        contentDescription = stringResource(R.string.filter_date_range),
                        tint = if (hasDateRange) Color.White else Color(0xFF2563EB),
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.filter_date_range),
                        color = if (hasDateRange) Color.White else Color(0xFF2563EB),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        // Fast Filter Chips Row: Type, Account, Scope, Split, Trip (LazyRow with stable keys)
        val typeChips = listOf(
            "All" to stringResource(R.string.filter_all),
            "Debit" to stringResource(R.string.filter_debit),
            "Credit" to stringResource(R.string.filter_credit),
            "Transfer" to stringResource(R.string.filter_transfer)
        )
        val accountChips = listOf(
            "Bank" to stringResource(R.string.filter_bank),
            "Cash" to stringResource(R.string.filter_cash),
            "Credit Card" to stringResource(R.string.filter_card)
        )
        val scopeTagChips = listOf(
            "Personal" to stringResource(R.string.filter_personal),
            "Family" to stringResource(R.string.filter_family),
            "Business" to stringResource(R.string.filter_business),
            "Split" to stringResource(R.string.filter_split),
            "Trip" to stringResource(R.string.filter_trip)
        )
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("finance_filter_chip_row"),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items(typeChips, key = { "type_${it.first}" }) { (key, label) ->
                val selected = typeFilter == key
                val chipColor = when (key) {
                    "Debit" -> Color(0xFFEF4444)
                    "Credit" -> Color(0xFF10B981)
                    "Transfer" -> Color(0xFF6366F1)
                    else -> Color(0xFF2563EB)
                }
                FilterChipPill(
                    label = label,
                    selected = selected,
                    accentColor = chipColor,
                    testTag = "filter_chip_${key.lowercase(Locale.US)}",
                    onClick = { onTypeFilterChange(if (selected && key != "All") "All" else key) }
                )
            }

            item(key = "divider_account") {
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(18.dp)
                        .padding(horizontal = 2.dp)
                )
            }

            items(accountChips, key = { "acc_${it.first}" }) { (key, label) ->
                val selected = accountFilter == key
                FilterChipPill(
                    label = label,
                    selected = selected,
                    accentColor = Color(0xFF0EA5E9),
                    testTag = "filter_chip_acc_${key.lowercase(Locale.US).replace(" ", "_")}",
                    onClick = { onAccountFilterChange(if (selected) "All" else key) }
                )
            }

            item(key = "divider_scope") {
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(18.dp)
                        .padding(horizontal = 2.dp)
                )
            }

            items(scopeTagChips, key = { "scope_${it.first}" }) { (key, label) ->
                val selected = typeFilter == key
                val chipColor = when (key) {
                    "Personal" -> Color(0xFF2563EB)
                    "Family" -> Color(0xFF10B981)
                    "Business" -> Color(0xFFF59E0B)
                    "Split" -> Color(0xFF8B5CF6)
                    else -> Color(0xFF0D9488)
                }
                FilterChipPill(
                    label = label,
                    selected = selected,
                    accentColor = chipColor,
                    testTag = "filter_chip_${key.lowercase(Locale.US)}",
                    onClick = { onTypeFilterChange(if (selected) "All" else key) }
                )
            }

            if (hasActiveFilters) {
                item(key = "clear_all") {
                    Surface(
                        color = Color(0xFFEF4444).copy(alpha = 0.12f),
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.5f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable(onClick = onClearAllFilters)
                            .testTag("filter_clear_all_chip")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = null,
                                tint = Color(0xFFEF4444),
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = stringResource(R.string.filter_clear_all),
                                color = Color(0xFFEF4444),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }

        if (hasDateRange) {
            Surface(
                color = Color(0xFF2563EB).copy(alpha = 0.12f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, Color(0xFF2563EB).copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "$startDate → $endDate ($resultCount)",
                        color = Color(0xFF2563EB),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onClearDateRange,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = stringResource(R.string.action_clear),
                            tint = Color(0xFF2563EB),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun FilterChipPill(
    label: String,
    selected: Boolean,
    accentColor: Color,
    testTag: String? = null,
    onClick: () -> Unit
) {
    Surface(
        color = if (selected) accentColor else MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) accentColor else MaterialTheme.colorScheme.outline
        ),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 34.dp)
            .clickable(onClick = onClick)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
