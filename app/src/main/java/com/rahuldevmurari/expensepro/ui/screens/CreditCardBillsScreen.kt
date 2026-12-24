package com.rahuldevmurari.expensepro.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rahuldevmurari.expensepro.R
import com.rahuldevmurari.expensepro.data.model.CreditCardBill
import com.rahuldevmurari.expensepro.data.model.RewardPointEntry
import com.rahuldevmurari.expensepro.ui.components.formatInr
import com.rahuldevmurari.expensepro.ui.viewmodel.ExpenseViewModel
import com.rahuldevmurari.expensepro.util.ExpiryBadgeStatus
import com.rahuldevmurari.expensepro.util.MoneyAndDateUtils
import com.rahuldevmurari.expensepro.util.SmartFoldersHelper
import com.rahuldevmurari.expensepro.util.WarrantyVaultHelper
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.roundToInt

private fun utilizationColor(pct: Double): Color = when {
    pct <= 30.0 -> Color(0xFF059669)
    pct <= 50.0 -> Color(0xFFD97706)
    else -> Color(0xFFDC2626)
}

private fun extractDayOfMonth(isoDate: String): Int? {
    val parts = isoDate.trim().split("-")
    if (parts.size != 3) return null
    val day = parts[2].toIntOrNull() ?: return null
    return day.takeIf { it in 1..31 }
}

private fun estimateInterestFreeDays(bill: CreditCardBill): Int {
    val stmtDay = extractDayOfMonth(bill.statementDate) ?: 1
    val dueDay = extractDayOfMonth(bill.dueDate)
    val graceDays = if (dueDay != null) {
        val raw = if (dueDay > stmtDay) dueDay - stmtDay else (30 - stmtDay) + dueDay
        if (raw in 10..25) raw else 20
    } else 20

    val today = Calendar.getInstance()
    val todayDay = today.get(Calendar.DAY_OF_MONTH)
    val daysInMonth = today.getActualMaximum(Calendar.DAY_OF_MONTH)
    val effectiveStmtDay = stmtDay.coerceAtMost(daysInMonth)
    val daysUntilStmt = if (effectiveStmtDay > todayDay) {
        effectiveStmtDay - todayDay
    } else {
        val nextMonth = (today.clone() as Calendar).apply { add(Calendar.MONTH, 1) }
        val nextMax = nextMonth.getActualMaximum(Calendar.DAY_OF_MONTH)
        (daysInMonth - todayDay) + stmtDay.coerceAtMost(nextMax)
    }
    return (daysUntilStmt + graceDays).coerceIn(1, 55)
}

private data class CardAdvisorEntry(
    val bill: CreditCardBill,
    val freeDays: Int,
    val usedAmount: Double,
    val limitAmount: Double,
    val utilPct: Double
)

@Composable
fun CreditCardBillsScreen(viewModel: ExpenseViewModel) {
    val context = LocalContext.current
    val bills by viewModel.creditCardBills.collectAsState()
    val allTransactions by viewModel.transactions.collectAsState()

    var showAddEditDialog by remember { mutableStateOf(false) }
    var editingBill by remember { mutableStateOf<CreditCardBill?>(null) }
    var payingBill by remember { mutableStateOf<CreditCardBill?>(null) }
    var rewardPointsBill by remember { mutableStateOf<CreditCardBill?>(null) }
    var deletingBill by remember { mutableStateOf<CreditCardBill?>(null) }

    val defaultYearStart = remember { "${Calendar.getInstance().get(Calendar.YEAR)}-01-01" }
    val yearlyCardSpendById = remember(bills, allTransactions, defaultYearStart) {
        bills.associate { bill ->
            val startIso = bill.waiverYearStart.ifBlank { defaultYearStart }
            val matched = allTransactions.filter { tx ->
                tx.type.equals("Expense", ignoreCase = true) &&
                    tx.date >= startIso &&
                    tx.account.contains("Credit", ignoreCase = true) &&
                    (tx.note.contains(bill.cardName, ignoreCase = true) ||
                        (bill.last4Digits.isNotBlank() && tx.note.contains(bill.last4Digits)) ||
                        bills.size == 1)
            }.sumOf { it.amount }
            bill.id to (matched + bill.manualYearSpendOffset).coerceAtLeast(0.0)
        }
    }

    val sortedBills = remember(bills) {
        bills.sortedBy { WarrantyVaultHelper.daysUntilExpiry(it.dueDate) }
    }
    val totalBillDue = remember(bills) { bills.sumOf { it.billAmount } }
    val dueSoonOrOverdueCount = remember(bills) {
        bills.count {
            val st = SmartFoldersHelper.getExpiryBadgeStatus(it.dueDate, soonWindowDays = 7L)
            st == ExpiryBadgeStatus.EXPIRING_SOON || st == ExpiryBadgeStatus.EXPIRED
        }
    }
    val advisorEntries = remember(bills) {
        bills.map { bill ->
            val used = (bill.billAmount + (bill.unbilledSpend ?: 0.0)).coerceAtLeast(0.0)
            val limit = (bill.creditLimit ?: 0.0).coerceAtLeast(0.0)
            val pct = if (limit > 0.0) (used / limit) * 100.0 else 0.0
            CardAdvisorEntry(
                bill = bill,
                freeDays = estimateInterestFreeDays(bill),
                usedAmount = used,
                limitAmount = limit,
                utilPct = pct
            )
        }.sortedWith(
            compareByDescending<CardAdvisorEntry> { it.freeDays }
                .thenBy { if (it.limitAmount > 0.0) it.utilPct else 999.0 }
        )
    }
    val totalLimit = remember(advisorEntries) { advisorEntries.sumOf { it.limitAmount } }
    val totalUsedOnLimited = remember(advisorEntries) {
        advisorEntries.filter { it.limitAmount > 0.0 }.sumOf { it.usedAmount }
    }
    val combinedUtilPct = remember(totalLimit, totalUsedOnLimited) {
        if (totalLimit > 0.0) (totalUsedOnLimited / totalLimit) * 100.0 else 0.0
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("credit_card_bills_screen"),
        contentPadding = PaddingValues(bottom = 28.dp)
    ) {
        // Header
        item(key = "cc_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                ) {
                    IconButton(
                        onClick = { viewModel.navigateTo("smart_folder") },
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surface)
                            .testTag("credit_cards_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.cc_title),
                            color = MaterialTheme.colorScheme.onBackground,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.cc_subtitle),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Button(
                    onClick = {
                        editingBill = null
                        showAddEditDialog = true
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4F46E5)),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier.testTag("credit_cards_add_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.cc_add_btn), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Summary Strip
        item(key = "cc_summary") {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                shape = RoundedCornerShape(20.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF312E81), Color(0xFF4F46E5), Color(0xFF7C3AED))
                            )
                        )
                        .padding(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = stringResource(R.string.cc_summary_total_due),
                                color = Color.White.copy(alpha = 0.8f),
                                fontSize = 11.sp
                            )
                            Text(
                                text = formatInr(totalBillDue),
                                color = Color.White,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color.White.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = stringResource(R.string.cc_summary_cards, bills.size),
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            if (dueSoonOrOverdueCount > 0) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color(0xFFF59E0B).copy(alpha = 0.9f)
                                ) {
                                    Text(
                                        text = stringResource(R.string.cc_summary_due_soon, dueSoonOrOverdueCount),
                                        color = Color(0xFF1F2937),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Combined Limit Utilization Bar
        if (totalLimit > 0.0) {
            item(key = "cc_combined_util") {
                val uColor = utilizationColor(combinedUtilPct)
                val progress = (combinedUtilPct / 100.0).toFloat().coerceIn(0f, 1f)
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .testTag("cc_combined_util_card"),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, uColor.copy(alpha = 0.4f))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.cc_util_title),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (combinedUtilPct > 30.0) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = uColor.copy(alpha = 0.14f)
                                ) {
                                    Text(
                                        text = stringResource(R.string.cc_util_high_badge),
                                        color = uColor,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            } else {
                                Text(
                                    text = "${combinedUtilPct.roundToInt()}%",
                                    color = uColor,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                        LinearProgressIndicator(
                            progress = { progress },
                            color = uColor,
                            trackColor = uColor.copy(alpha = 0.16f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(6.dp))
                        )
                        Text(
                            text = stringResource(
                                R.string.cc_util_used_of,
                                formatInr(totalUsedOnLimited),
                                formatInr(totalLimit),
                                combinedUtilPct.roundToInt()
                            ),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }

        // Best Card to Use Today Advisor
        if (advisorEntries.isNotEmpty()) {
            item(key = "cc_best_card_advisor") {
                val best = advisorEntries.first()
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .testTag("cc_best_card_advisor"),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, Color(0xFF059669).copy(alpha = 0.38f))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF059669).copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = Color(0xFF059669),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.cc_best_card_title),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF059669)
                                )
                                Text(
                                    text = best.bill.cardName + if (best.bill.last4Digits.isNotBlank()) " ••${best.bill.last4Digits}" else "",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFF059669).copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = stringResource(R.string.cc_best_card_days, best.freeDays),
                                    color = Color(0xFF059669),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        if (advisorEntries.size > 1) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            Text(
                                text = stringResource(R.string.cc_best_card_compare),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            advisorEntries.take(4).forEach { entry ->
                                val uCol = if (entry.limitAmount > 0.0) utilizationColor(entry.utilPct) else MaterialTheme.colorScheme.onSurfaceVariant
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = entry.bill.cardName + if (entry.bill.last4Digits.isNotBlank()) " ••${entry.bill.last4Digits}" else "",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        if (entry.limitAmount > 0.0) {
                                            Text(
                                                text = "${entry.utilPct.roundToInt()}%",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = uCol
                                            )
                                        }
                                        Text(
                                            text = "~${entry.freeDays}d",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF059669)
                                        )
                                    }
                                }
                            }
                        }

                        Text(
                            text = stringResource(R.string.cc_best_card_note),
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 13.sp
                        )
                    }
                }
            }
        }

        if (sortedBills.isEmpty()) {
            item(key = "cc_empty") {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CreditCard,
                            contentDescription = null,
                            tint = Color(0xFF4F46E5),
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = stringResource(R.string.cc_empty_title),
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = stringResource(R.string.cc_empty_subtitle),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            items(sortedBills, key = { it.id }) { bill ->
                CreditCardBillItemCard(
                    bill = bill,
                    annualSpend = yearlyCardSpendById[bill.id] ?: bill.manualYearSpendOffset,
                    onMarkPaid = { payingBill = bill },
                    onLogPoints = { rewardPointsBill = bill },
                    onEdit = {
                        editingBill = bill
                        showAddEditDialog = true
                    },
                    onDelete = { deletingBill = bill }
                )
            }
        }
    }

    if (showAddEditDialog) {
        AddEditCreditCardDialog(
            initialBill = editingBill,
            onDismiss = { showAddEditDialog = false },
            onSave = { saved ->
                viewModel.saveCreditCardBill(saved)
                showAddEditDialog = false
                Toast.makeText(context, context.getString(R.string.cc_toast_saved), Toast.LENGTH_SHORT).show()
            }
        )
    }

    payingBill?.let { target ->
        MarkCreditCardPaidDialog(
            bill = target,
            onDismiss = { payingBill = null },
            onConfirm = { paidAmt, logLedger ->
                viewModel.markCreditCardBillPaid(target, paidAmt, logLedger)
                payingBill = null
                Toast.makeText(context, context.getString(R.string.cc_toast_paid), Toast.LENGTH_SHORT).show()
            }
        )
    }

    rewardPointsBill?.let { target ->
        LogRewardPointsDialog(
            bill = target,
            onDismiss = { rewardPointsBill = null },
            onAdd = { entry ->
                viewModel.addCreditCardRewardEntry(target, entry)
                rewardPointsBill = null
                Toast.makeText(context, context.getString(R.string.cc_points_toast_saved), Toast.LENGTH_SHORT).show()
            }
        )
    }

    deletingBill?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingBill = null },
            title = { Text(stringResource(R.string.cc_delete_title), fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.cc_delete_body, target.cardName)) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteCreditCardBill(target.id)
                        deletingBill = null
                        Toast.makeText(context, context.getString(R.string.cc_toast_deleted), Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                ) {
                    Text(stringResource(R.string.sf_action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingBill = null }) {
                    Text(stringResource(R.string.sf_action_cancel))
                }
            }
        )
    }
}

@Composable
private fun CreditCardBillItemCard(
    bill: CreditCardBill,
    annualSpend: Double,
    onMarkPaid: () -> Unit,
    onLogPoints: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val daysLeft = WarrantyVaultHelper.daysUntilExpiry(bill.dueDate)
    val badgeStatus = SmartFoldersHelper.getExpiryBadgeStatus(bill.dueDate, soonWindowDays = 7L)
    val badgeColor = when (badgeStatus) {
        ExpiryBadgeStatus.EXPIRED -> Color(0xFFDC2626)
        ExpiryBadgeStatus.EXPIRING_SOON -> Color(0xFFD97706)
        ExpiryBadgeStatus.SAFE -> Color(0xFF059669)
    }
    val statusText = when {
        daysLeft < 0L -> stringResource(R.string.cc_overdue_days, abs(daysLeft).toInt())
        daysLeft == 0L -> stringResource(R.string.cc_due_today)
        else -> stringResource(R.string.cc_due_in_days, daysLeft.toInt())
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .testTag("credit_card_item_${bill.id}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = bill.cardName,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (bill.last4Digits.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(
                                    text = "•••• ${bill.last4Digits}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = badgeColor.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = statusText,
                            color = badgeColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                Row {
                    IconButton(onClick = onEdit, modifier = Modifier.size(36.dp)) {
                        Icon(
                            Icons.Default.Edit,
                            contentDescription = stringResource(R.string.sf_action_edit),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                        Icon(
                            Icons.Default.DeleteOutline,
                            contentDescription = stringResource(R.string.sf_action_delete),
                            tint = Color(0xFFDC2626),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(stringResource(R.string.cc_label_due_date), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = WarrantyVaultHelper.formatDisplayDate(bill.dueDate),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = badgeColor
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(R.string.cc_label_bill_amt), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = if (bill.billAmount > 0.0) formatInr(bill.billAmount) else stringResource(R.string.cc_not_set),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(stringResource(R.string.cc_label_min_due), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = if (bill.minimumDue > 0.0) formatInr(bill.minimumDue) else "—",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            if (bill.creditLimit != null && bill.creditLimit > 0.0) {
                val used = (bill.billAmount + (bill.unbilledSpend ?: 0.0)).coerceAtLeast(0.0)
                val pct = (used / bill.creditLimit) * 100.0
                val uColor = utilizationColor(pct)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${stringResource(R.string.cc_util_label)}: ${formatInr(used)} / ${formatInr(bill.creditLimit)}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Medium
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = uColor.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "${pct.roundToInt()}%",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = uColor,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    LinearProgressIndicator(
                        progress = { (pct / 100.0).toFloat().coerceIn(0f, 1f) },
                        color = uColor,
                        trackColor = uColor.copy(alpha = 0.15f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (bill.statementDate.isNotBlank()) {
                    Text(
                        text = "${stringResource(R.string.cc_label_stmt_date)}: ${WarrantyVaultHelper.formatDisplayDate(bill.statementDate)}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (bill.lastPaidDate.isNotBlank()) {
                    Text(
                        text = "${stringResource(R.string.cc_label_last_paid)}: ${WarrantyVaultHelper.formatDisplayDate(bill.lastPaidDate)}",
                        fontSize = 11.sp,
                        color = Color(0xFF059669),
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            if (bill.remainingBalance > 0.0) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFF59E0B).copy(alpha = 0.14f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.cc_partial_balance_badge, formatInr(bill.remainingBalance), formatInr(bill.partialPaidAmount)),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFB45309),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            if (bill.feeWaiverTarget > 0.0) {
                val waiverPct = (annualSpend / bill.feeWaiverTarget).coerceIn(0.0, 1.0)
                val remaining = (bill.feeWaiverTarget - annualSpend).coerceAtLeast(0.0)
                val waived = remaining <= 0.0
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = if (waived) {
                            stringResource(R.string.cc_fee_waived_msg, formatInr(bill.annualFeeAmount))
                        } else {
                            stringResource(R.string.cc_fee_waiver_progress, formatInr(remaining), formatInr(bill.annualFeeAmount))
                        },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (waived) Color(0xFF059669) else Color(0xFF4F46E5)
                    )
                    LinearProgressIndicator(
                        progress = { waiverPct.toFloat() },
                        color = if (waived) Color(0xFF059669) else Color(0xFF4F46E5),
                        trackColor = (if (waived) Color(0xFF059669) else Color(0xFF4F46E5)).copy(alpha = 0.15f),
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp))
                    )
                }
            }

            // Reward points strip
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.cc_points_balance, bill.rewardPointsBalance.roundToInt()),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (bill.rewardPointsExpiryDate.isNotBlank()) {
                            Text(
                                text = stringResource(R.string.cc_points_expiry_label, WarrantyVaultHelper.formatDisplayDate(bill.rewardPointsExpiryDate)),
                                fontSize = 10.sp,
                                color = Color(0xFFD97706)
                            )
                        }
                    }
                    TextButton(
                        onClick = onLogPoints,
                        modifier = Modifier.testTag("cc_log_points_${bill.id}")
                    ) {
                        Icon(Icons.Default.Stars, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.cc_points_log_btn), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Button(
                onClick = onMarkPaid,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4F46E5)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cc_mark_paid_${bill.id}")
            ) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.cc_btn_mark_paid), fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun AddEditCreditCardDialog(
    initialBill: CreditCardBill?,
    onDismiss: () -> Unit,
    onSave: (CreditCardBill) -> Unit
) {
    val context = LocalContext.current
    val today = remember { WarrantyVaultHelper.todayIsoDate() }

    var cardName by remember { mutableStateOf(initialBill?.cardName ?: "") }
    var last4 by remember { mutableStateOf(initialBill?.last4Digits ?: "") }
    var statementDate by remember { mutableStateOf(initialBill?.statementDate ?: "") }
    var dueDate by remember { mutableStateOf(initialBill?.dueDate ?: SmartFoldersHelper.addMonthsToIso(today, 1)) }
    var billAmtText by remember {
        mutableStateOf(
            if (initialBill != null && initialBill.billAmount > 0.0) {
                initialBill.billAmount.toBigDecimal().stripTrailingZeros().toPlainString()
            } else ""
        )
    }
    var minDueText by remember {
        mutableStateOf(
            if (initialBill != null && initialBill.minimumDue > 0.0) {
                initialBill.minimumDue.toBigDecimal().stripTrailingZeros().toPlainString()
            } else ""
        )
    }
    var creditLimitText by remember {
        mutableStateOf(
            if (initialBill?.creditLimit != null && initialBill.creditLimit > 0.0) {
                MoneyAndDateUtils.formatEditableDecimal(initialBill.creditLimit)
            } else ""
        )
    }
    var unbilledSpendText by remember {
        mutableStateOf(
            if (initialBill?.unbilledSpend != null && initialBill.unbilledSpend > 0.0) {
                MoneyAndDateUtils.formatEditableDecimal(initialBill.unbilledSpend)
            } else ""
        )
    }
    var notes by remember { mutableStateOf(initialBill?.notes ?: "") }
    var annualFeeText by remember {
        mutableStateOf(
            if ((initialBill?.annualFeeAmount ?: 0.0) > 0.0) MoneyAndDateUtils.formatEditableDecimal(initialBill!!.annualFeeAmount) else ""
        )
    }
    var waiverTargetText by remember {
        mutableStateOf(
            if ((initialBill?.feeWaiverTarget ?: 0.0) > 0.0) MoneyAndDateUtils.formatEditableDecimal(initialBill!!.feeWaiverTarget) else ""
        )
    }
    var waiverYearStart by remember { mutableStateOf(initialBill?.waiverYearStart ?: "") }
    var manualOffsetText by remember {
        mutableStateOf(
            if ((initialBill?.manualYearSpendOffset ?: 0.0) > 0.0) MoneyAndDateUtils.formatEditableDecimal(initialBill!!.manualYearSpendOffset) else ""
        )
    }
    var rewardBalanceText by remember {
        mutableStateOf(
            if ((initialBill?.rewardPointsBalance ?: 0.0) > 0.0) MoneyAndDateUtils.formatEditableDecimal(initialBill!!.rewardPointsBalance) else ""
        )
    }
    var rewardExpiryDate by remember { mutableStateOf(initialBill?.rewardPointsExpiryDate ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(if (initialBill == null) R.string.cc_dialog_add_title else R.string.cc_dialog_edit_title),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = cardName,
                    onValueChange = { cardName = it },
                    label = { Text(stringResource(R.string.cc_field_card_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = last4,
                    onValueChange = { last4 = it.filter { c -> c.isDigit() }.take(4) },
                    label = { Text(stringResource(R.string.cc_field_last4)) },
                    keyboardOptions = KeyboardOptions(
                        capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        keyboardType = KeyboardType.Number,
                        imeAction = androidx.compose.ui.text.input.ImeAction.Next
                    ),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                IsoDatePickerRow(
                    label = stringResource(R.string.cc_field_stmt_date),
                    isoDate = statementDate,
                    onClick = { showIsoDatePicker(context, statementDate.ifBlank { today }) { statementDate = it } }
                )
                IsoDatePickerRow(
                    label = stringResource(R.string.cc_field_due_date),
                    isoDate = dueDate,
                    onClick = { showIsoDatePicker(context, dueDate) { dueDate = it } }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = billAmtText,
                        onValueChange = { billAmtText = com.rahuldevmurari.expensepro.util.MoneyAndDateUtils.sanitizeDecimalInput(it) },
                        label = { Text(stringResource(R.string.cc_field_bill_amt)) },
                        keyboardOptions = KeyboardOptions(
                            capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                            autoCorrectEnabled = false,
                            keyboardType = KeyboardType.Decimal,
                            imeAction = androidx.compose.ui.text.input.ImeAction.Next
                        ),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = minDueText,
                        onValueChange = { minDueText = com.rahuldevmurari.expensepro.util.MoneyAndDateUtils.sanitizeDecimalInput(it) },
                        label = { Text(stringResource(R.string.cc_field_min_due)) },
                        keyboardOptions = KeyboardOptions(
                            capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                            autoCorrectEnabled = false,
                            keyboardType = KeyboardType.Decimal,
                            imeAction = androidx.compose.ui.text.input.ImeAction.Next
                        ),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = creditLimitText,
                        onValueChange = { creditLimitText = MoneyAndDateUtils.sanitizeDecimalInput(it) },
                        label = { Text(stringResource(R.string.cc_field_limit)) },
                        keyboardOptions = KeyboardOptions(
                            capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                            autoCorrectEnabled = false,
                            keyboardType = KeyboardType.Decimal,
                            imeAction = androidx.compose.ui.text.input.ImeAction.Next
                        ),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = unbilledSpendText,
                        onValueChange = { unbilledSpendText = MoneyAndDateUtils.sanitizeDecimalInput(it) },
                        label = { Text(stringResource(R.string.cc_field_unbilled)) },
                        keyboardOptions = KeyboardOptions(
                            capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                            autoCorrectEnabled = false,
                            keyboardType = KeyboardType.Decimal,
                            imeAction = androidx.compose.ui.text.input.ImeAction.Next
                        ),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(
                    text = stringResource(R.string.cc_card_limit_unbilled_hint),
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 13.sp
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(stringResource(R.string.cc_field_notes)) },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text(stringResource(R.string.cc_fee_waiver_section), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = annualFeeText,
                        onValueChange = { annualFeeText = MoneyAndDateUtils.sanitizeDecimalInput(it) },
                        label = { Text(stringResource(R.string.cc_field_annual_fee)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = waiverTargetText,
                        onValueChange = { waiverTargetText = MoneyAndDateUtils.sanitizeDecimalInput(it) },
                        label = { Text(stringResource(R.string.cc_field_waiver_target)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                IsoDatePickerRow(
                    label = stringResource(R.string.cc_field_waiver_start),
                    isoDate = waiverYearStart,
                    onClick = { showIsoDatePicker(context, waiverYearStart.ifBlank { today }) { waiverYearStart = it } }
                )
                OutlinedTextField(
                    value = manualOffsetText,
                    onValueChange = { manualOffsetText = MoneyAndDateUtils.sanitizeDecimalInput(it) },
                    label = { Text(stringResource(R.string.cc_field_manual_offset)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text(stringResource(R.string.cc_points_section), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = rewardBalanceText,
                    onValueChange = { rewardBalanceText = MoneyAndDateUtils.sanitizeDecimalInput(it) },
                    label = { Text(stringResource(R.string.cc_field_points_balance)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                IsoDatePickerRow(
                    label = stringResource(R.string.cc_field_points_expiry),
                    isoDate = rewardExpiryDate,
                    onClick = { showIsoDatePicker(context, rewardExpiryDate.ifBlank { today }) { rewardExpiryDate = it } }
                )
            }
        },
        confirmButton = {
            Button(
                enabled = cardName.isNotBlank() && dueDate.isNotBlank(),
                onClick = {
                    val saved = CreditCardBill(
                        id = initialBill?.id ?: "cc_${System.currentTimeMillis()}",
                        cardName = cardName.trim(),
                        last4Digits = last4.trim(),
                        statementDate = statementDate.trim(),
                        dueDate = dueDate.trim(),
                        billAmount = billAmtText.toDoubleOrNull() ?: 0.0,
                        minimumDue = minDueText.toDoubleOrNull() ?: 0.0,
                        notes = notes.trim(),
                        lastPaidDate = initialBill?.lastPaidDate ?: "",
                        timestamp = initialBill?.timestamp ?: System.currentTimeMillis(),
                        creditLimit = creditLimitText.toDoubleOrNull()?.takeIf { it > 0.0 },
                        unbilledSpend = unbilledSpendText.toDoubleOrNull()?.takeIf { it >= 0.0 },
                        annualFeeAmount = annualFeeText.toDoubleOrNull() ?: 0.0,
                        feeWaiverTarget = waiverTargetText.toDoubleOrNull() ?: 0.0,
                        waiverYearStart = waiverYearStart.trim(),
                        manualYearSpendOffset = manualOffsetText.toDoubleOrNull() ?: 0.0,
                        rewardPointsBalance = rewardBalanceText.toDoubleOrNull() ?: 0.0,
                        rewardPointsExpiryDate = rewardExpiryDate.trim(),
                        rewardLog = initialBill?.rewardLog.orEmpty(),
                        remainingBalance = initialBill?.remainingBalance ?: 0.0,
                        partialPaidAmount = initialBill?.partialPaidAmount ?: 0.0
                    )
                    onSave(saved)
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4F46E5))
            ) {
                Text(stringResource(R.string.sf_action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.sf_action_cancel))
            }
        }
    )
}

@Composable
private fun MarkCreditCardPaidDialog(
    bill: CreditCardBill,
    onDismiss: () -> Unit,
    onConfirm: (paidAmount: Double, logInLedger: Boolean) -> Unit
) {
    val effectiveTotalDue = if (bill.remainingBalance > 0.0) bill.remainingBalance else bill.billAmount
    var paidAmountText by remember {
        mutableStateOf(
            if (effectiveTotalDue > 0.0) effectiveTotalDue.toBigDecimal().stripTrailingZeros().toPlainString()
            else ""
        )
    }
    var logInLedger by remember { mutableStateOf(true) }
    val enteredAmt = paidAmountText.toDoubleOrNull() ?: 0.0
    val showInterestWarning = enteredAmt > 0.0 && effectiveTotalDue > 0.0 && (enteredAmt + 0.5 < effectiveTotalDue)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.cc_pay_dialog_title), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.cc_pay_dialog_desc, bill.cardName),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = paidAmountText,
                    onValueChange = { paidAmountText = MoneyAndDateUtils.sanitizeDecimalInput(it) },
                    label = { Text(stringResource(R.string.cc_pay_amount_label)) },
                    keyboardOptions = KeyboardOptions(
                        capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        keyboardType = KeyboardType.Decimal,
                        imeAction = androidx.compose.ui.text.input.ImeAction.Done
                    ),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (showInterestWarning) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFDC2626).copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, Color(0xFFDC2626).copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFDC2626), modifier = Modifier.size(18.dp))
                            Text(
                                text = stringResource(R.string.cc_partial_interest_warning, formatInr((effectiveTotalDue - enteredAmt).coerceAtLeast(0.0))),
                                fontSize = 11.sp,
                                color = Color(0xFF991B1B),
                                lineHeight = 15.sp
                            )
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Checkbox(checked = logInLedger, onCheckedChange = { logInLedger = it })
                    Text(
                        text = stringResource(R.string.cc_pay_log_ledger_toggle),
                        fontSize = 13.sp
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = paidAmountText.toDoubleOrNull() ?: 0.0
                    onConfirm(amt, logInLedger && amt > 0.0)
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4F46E5))
            ) {
                Text(stringResource(R.string.cc_pay_confirm_btn))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.sf_action_cancel))
            }
        }
    )
}

@Composable
private fun LogRewardPointsDialog(
    bill: CreditCardBill,
    onDismiss: () -> Unit,
    onAdd: (RewardPointEntry) -> Unit
) {
    val context = LocalContext.current
    var entryType by remember { mutableStateOf("EARNED") }
    var pointsText by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var dateIso by remember { mutableStateOf(WarrantyVaultHelper.todayIsoDate()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.cc_points_dialog_title), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(bill.cardName, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = entryType == "EARNED",
                        onClick = { entryType = "EARNED" },
                        label = { Text(stringResource(R.string.cc_points_earned), fontSize = 12.sp) }
                    )
                    FilterChip(
                        selected = entryType == "REDEEMED",
                        onClick = { entryType = "REDEEMED" },
                        label = { Text(stringResource(R.string.cc_points_redeemed), fontSize = 12.sp) }
                    )
                }
                OutlinedTextField(
                    value = pointsText,
                    onValueChange = { pointsText = MoneyAndDateUtils.sanitizeDecimalInput(it) },
                    label = { Text(stringResource(R.string.cc_points_value_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text(stringResource(R.string.cc_points_note_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                IsoDatePickerRow(
                    label = stringResource(R.string.cc_points_date_label),
                    isoDate = dateIso,
                    onClick = { showIsoDatePicker(context, dateIso) { dateIso = it } }
                )
                if (bill.rewardLog.isNotEmpty()) {
                    HorizontalDivider()
                    Text(stringResource(R.string.cc_points_recent_log), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    bill.rewardLog.take(5).forEach { log ->
                        val sign = if (log.type == "REDEEMED") "-" else "+"
                        Text(
                            text = "$sign${log.points.roundToInt()} pts • ${log.date}${if (log.note.isNotBlank()) " — ${log.note}" else ""}",
                            fontSize = 11.sp,
                            color = if (log.type == "REDEEMED") Color(0xFFDC2626) else Color(0xFF059669)
                        )
                    }
                }
            }
        },
        confirmButton = {
            val pts = pointsText.toDoubleOrNull() ?: 0.0
            Button(
                enabled = pts > 0.0,
                onClick = {
                    onAdd(
                        RewardPointEntry(
                            id = "rp_${System.currentTimeMillis()}",
                            date = dateIso,
                            type = entryType,
                            points = pts,
                            note = note.trim()
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4F46E5))
            ) {
                Text(stringResource(R.string.sf_action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.sf_action_cancel))
            }
        }
    )
}
