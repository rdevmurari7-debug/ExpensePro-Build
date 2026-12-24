package com.rahuldevmurari.expensepro.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rahuldevmurari.expensepro.R
import com.rahuldevmurari.expensepro.data.model.TripMemberSummary
import com.rahuldevmurari.expensepro.data.model.TripSettlementTransfer
import com.rahuldevmurari.expensepro.data.model.TripSplitCalculator
import com.rahuldevmurari.expensepro.data.model.TripWalletEntity
import com.rahuldevmurari.expensepro.ui.components.TransactionItemCard
import com.rahuldevmurari.expensepro.ui.components.formatInr
import com.rahuldevmurari.expensepro.ui.viewmodel.ExpenseViewModel
import com.rahuldevmurari.expensepro.util.MoneyAndDateUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

@Composable
fun TripWalletScreen(viewModel: ExpenseViewModel) {
    val trips by viewModel.tripWallets.collectAsState()
    val transactions by viewModel.transactions.collectAsState()
    val context = LocalContext.current

    var selectedTripId by remember { mutableStateOf<String?>(null) }
    var showTripFormDialog by remember { mutableStateOf(false) }
    var editingTrip by remember { mutableStateOf<TripWalletEntity?>(null) }
    var deleteConfirmTrip by remember { mutableStateOf<TripWalletEntity?>(null) }

    val selectedTrip = remember(trips, selectedTripId) {
        trips.firstOrNull { it.id == selectedTripId }
    }

    BackHandler {
        if (selectedTrip != null) {
            selectedTripId = null
        } else {
            viewModel.navigateTo("smart_folder")
        }
    }

    if (selectedTrip != null) {
        val tripTxs = remember(transactions, selectedTrip.id) {
            MoneyAndDateUtils.sortTransactionsDescending(
                transactions.filter { it.tripId == selectedTrip.id }
            )
        }
        val spent = remember(tripTxs) {
            tripTxs.filter { it.type == "Expense" }.sumOf { it.amount }
        }
        val remaining = selectedTrip.budget - spent
        val progress = if (selectedTrip.budget > 0.0) (spent / selectedTrip.budget).toFloat().coerceIn(0f, 1f) else 0f
        val people = selectedTrip.peopleCount.coerceAtLeast(1)
        val perPerson = spent / people
        val categoryBreakdown = remember(tripTxs) {
            tripTxs.filter { it.type == "Expense" }
                .groupBy { it.category.ifBlank { "Misc" } }
                .mapValues { (_, list) -> list.sumOf { it.amount } }
                .toList()
                .sortedByDescending { it.second }
        }
        val settlementResult by produceState(
            initialValue = emptyList<TripMemberSummary>() to emptyList<TripSettlementTransfer>(),
            selectedTrip.members,
            tripTxs
        ) {
            value = withContext(Dispatchers.Default) {
                TripSplitCalculator.computeSettlement(selectedTrip.members, tripTxs)
            }
        }
        val memberSummaries = settlementResult.first
        val settlementTransfers = settlementResult.second

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("trip_wallet_detail_screen"),
            contentPadding = PaddingValues(bottom = 88.dp)
        ) {
            item(key = "header") {
                SubScreenHeader(
                    title = selectedTrip.title,
                    subtitle = "${selectedTrip.startDate} → ${selectedTrip.endDate}".trim(' ', '→'),
                    onBack = { selectedTripId = null },
                    actionButton = {
                        Row {
                            IconButton(
                                onClick = {
                                    editingTrip = selectedTrip
                                    showTripFormDialog = true
                                },
                                modifier = Modifier.testTag("trip_detail_edit")
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.trip_edit))
                            }
                            IconButton(
                                onClick = { deleteConfirmTrip = selectedTrip },
                                modifier = Modifier.testTag("trip_detail_delete")
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.trip_delete_title), tint = Color(0xFFEF4444))
                            }
                        }
                    }
                )
            }

            item(key = "summary_card") {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.trip_spent_of, formatInr(spent), formatInr(selectedTrip.budget)),
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Surface(
                                color = if (selectedTrip.status == "Completed") Color(0xFF10B981).copy(alpha = 0.14f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    text = if (selectedTrip.status == "Completed") stringResource(R.string.trip_status_completed) else stringResource(R.string.trip_status_active),
                                    color = if (selectedTrip.status == "Completed") Color(0xFF10B981) else MaterialTheme.colorScheme.primary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        LinearProgressIndicator(
                            progress = { progress },
                            color = if (remaining < 0.0) Color(0xFFEF4444) else MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (remaining >= 0.0) {
                                    stringResource(R.string.trip_remaining, formatInr(remaining))
                                } else {
                                    stringResource(R.string.trip_over_budget, formatInr(-remaining))
                                },
                                color = if (remaining >= 0.0) Color(0xFF10B981) else Color(0xFFEF4444),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = stringResource(R.string.trip_per_person, formatInr(perPerson)) + " (÷$people)",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        if (selectedTrip.notes.isNotBlank()) {
                            Text(
                                text = selectedTrip.notes,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp
                            )
                        }

                        Button(
                            onClick = {
                                viewModel.openAddTransactionSheet(
                                    prefilledType = "Expense",
                                    prefilledNote = selectedTrip.title,
                                    prefilledTripId = selectedTrip.id
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("trip_add_expense_btn")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.trip_add_expense), fontWeight = FontWeight.Bold)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val sb = StringBuilder()
                                    sb.append("🧳 *${selectedTrip.title}* Summary\n")
                                    if (selectedTrip.startDate.isNotBlank()) sb.append("Dates: ${selectedTrip.startDate} to ${selectedTrip.endDate}\n")
                                    sb.append("Budget: ${formatInr(selectedTrip.budget)}\n")
                                    sb.append("Total Spent: ${formatInr(spent)}\n")
                                    sb.append("Remaining: ${formatInr(remaining)}\n")
                                    sb.append("Per Person (÷$people): ${formatInr(perPerson)}\n")
                                    if (categoryBreakdown.isNotEmpty()) {
                                        sb.append("\nBreakdown:\n")
                                        categoryBreakdown.forEach { (cat, amt) ->
                                            sb.append("• $cat: ${formatInr(amt)}\n")
                                        }
                                    }
                                    val share = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, sb.toString())
                                    }
                                    runCatching { context.startActivity(Intent.createChooser(share, selectedTrip.title)) }
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("trip_share_btn")
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.trip_share_whatsapp), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = { viewModel.navigateTo("bill_split") },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("trip_bill_split_btn")
                            ) {
                                Icon(Icons.Default.GroupAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.trip_send_bill_split), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }

            if (categoryBreakdown.isNotEmpty()) {
                item(key = "cat_breakdown") {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.trip_category_breakdown),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            categoryBreakdown.forEach { (cat, amt) ->
                                val ratio = if (spent > 0.0) (amt / spent).toFloat().coerceIn(0f, 1f) else 0f
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(cat, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                                        Text(formatInr(amt), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFEF4444))
                                    }
                                    LinearProgressIndicator(
                                        progress = { ratio },
                                        color = Color(0xFF0EA5E9),
                                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(5.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (selectedTrip.members.isNotEmpty() && memberSummaries.isNotEmpty()) {
                item(key = "trip_group_settlement_card") {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, Color(0xFF0D9488).copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .testTag("trip_settlement_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.trip_group_summary_title),
                                color = Color(0xFF0D9488),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            memberSummaries.forEach { ms ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(ms.name, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                        Text(
                                            text = stringResource(R.string.trip_member_paid_share, formatInr(ms.paid), formatInr(ms.share)),
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = (if (ms.net >= 0.0) "+" else "") + formatInr(ms.net),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (ms.net > 0.01) Color(0xFF10B981) else if (ms.net < -0.01) Color(0xFFEF4444) else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

                            Text(
                                text = stringResource(R.string.trip_settlement_plan_title),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            if (settlementTransfers.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.trip_settlement_settled),
                                    fontSize = 12.sp,
                                    color = Color(0xFF10B981),
                                    fontWeight = FontWeight.SemiBold
                                )
                            } else {
                                settlementTransfers.forEach { t ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${stringResource(R.string.trip_settlement_line, t.from, t.to)} • ${formatInr(t.amount)}",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.weight(1f)
                                        )
                                        TextButton(
                                            onClick = {
                                                viewModel.pushTripSettlementToUdhaar(t.from, t.to, t.amount, selectedTrip.title)
                                                Toast.makeText(
                                                    context,
                                                    context.getString(R.string.trip_pushed_udhaar_toast, t.from, t.to),
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            },
                                            modifier = Modifier.heightIn(min = 48.dp).testTag("trip_push_udhaar_${t.from}_${t.to}")
                                        ) {
                                            Text(stringResource(R.string.trip_push_udhaar_btn), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }

                                OutlinedButton(
                                    onClick = {
                                        val sb = StringBuilder()
                                        sb.append("🧳 *${selectedTrip.title}* Settlement Plan\n\n")
                                        settlementTransfers.forEach { t ->
                                            sb.append("• ${t.from} pays ${t.to}: ${formatInr(t.amount)}\n")
                                        }
                                        val share = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, sb.toString())
                                        }
                                        runCatching { context.startActivity(Intent.createChooser(share, selectedTrip.title)) }
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("trip_share_settlement_btn")
                                ) {
                                    Icon(Icons.Default.Share, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.trip_share_settlement_btn), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            item(key = "tx_header") {
                Text(
                    text = stringResource(R.string.trip_expenses_title, tripTxs.size),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                )
            }

            if (tripTxs.isEmpty()) {
                item(key = "empty_tx") {
                    Text(
                        text = stringResource(R.string.trip_no_expenses),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(24.dp)
                    )
                }
            } else {
                items(items = tripTxs, key = { it.id }) { tx ->
                    TransactionItemCard(
                        transaction = tx,
                        onEdit = { viewModel.openAddTransactionSheet(tx) },
                        onDelete = { viewModel.deleteTransaction(tx.id) }
                    )
                }
            }
        }
    } else {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("trip_wallet_screen"),
            contentPadding = PaddingValues(bottom = 88.dp)
        ) {
            item(key = "header") {
                SubScreenHeader(
                    title = stringResource(R.string.trip_title),
                    subtitle = stringResource(R.string.trip_subtitle),
                    onBack = { viewModel.navigateTo("smart_folder") },
                    actionButton = {
                        Button(
                            onClick = {
                                editingTrip = null
                                showTripFormDialog = true
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("trip_add_btn")
                        ) {
                            Text(stringResource(R.string.trip_add_new), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                )
            }

            if (trips.isEmpty()) {
                item(key = "empty") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.trip_empty),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp
                        )
                    }
                }
            } else {
                items(items = trips, key = { it.id }) { trip ->
                    val spent = remember(transactions, trip.id) {
                        transactions.filter { it.tripId == trip.id && it.type == "Expense" }.sumOf { it.amount }
                    }
                    val remaining = trip.budget - spent
                    val progress = if (trip.budget > 0.0) (spent / trip.budget).toFloat().coerceIn(0f, 1f) else 0f

                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { selectedTripId = trip.id }
                            .testTag("trip_card_${trip.id}")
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
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = trip.title,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${trip.startDate} → ${trip.endDate}".trim(' ', '→'),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 11.sp
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = {
                                            editingTrip = trip
                                            showTripFormDialog = true
                                        }
                                    ) {
                                        Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.trip_edit), modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(onClick = { deleteConfirmTrip = trip }) {
                                        Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.trip_delete_title), tint = Color(0xFFEF4444), modifier = Modifier.size(18.dp))
                                    }
                                }
                            }

                            LinearProgressIndicator(
                                progress = { progress },
                                color = if (remaining < 0.0) Color(0xFFEF4444) else MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = stringResource(R.string.trip_spent_of, formatInr(spent), formatInr(trip.budget)),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (remaining >= 0.0) {
                                        stringResource(R.string.trip_remaining, formatInr(remaining))
                                    } else {
                                        stringResource(R.string.trip_over_budget, formatInr(-remaining))
                                    },
                                    color = if (remaining >= 0.0) Color(0xFF10B981) else Color(0xFFEF4444),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showTripFormDialog) {
        TripWalletFormDialog(
            editing = editingTrip,
            onDismiss = { showTripFormDialog = false },
            onSave = { trip ->
                viewModel.saveTripWallet(trip)
                showTripFormDialog = false
            }
        )
    }

    deleteConfirmTrip?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteConfirmTrip = null },
            title = { Text(stringResource(R.string.trip_delete_title)) },
            text = { Text(stringResource(R.string.trip_delete_msg)) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteTripWallet(target.id)
                        if (selectedTripId == target.id) selectedTripId = null
                        deleteConfirmTrip = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirmTrip = null }) {
                    Text(stringResource(R.string.cal_cancel))
                }
            }
        )
    }
}

@Composable
private fun TripWalletFormDialog(
    editing: TripWalletEntity?,
    onDismiss: () -> Unit,
    onSave: (TripWalletEntity) -> Unit
) {
    val today = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    var title by remember { mutableStateOf(editing?.title ?: "") }
    var startDate by remember { mutableStateOf(editing?.startDate?.ifBlank { today } ?: today) }
    var endDate by remember { mutableStateOf(editing?.endDate?.ifBlank { today } ?: today) }
    var budgetStr by remember { mutableStateOf(editing?.let { MoneyAndDateUtils.formatEditableDecimal(it.budget, true) } ?: "") }
    var peopleStr by remember { mutableStateOf((editing?.peopleCount ?: 1).toString()) }
    var notes by remember { mutableStateOf(editing?.notes ?: "") }
    var status by remember { mutableStateOf(editing?.status ?: "Active") }
    var members by remember { mutableStateOf(editing?.members ?: emptyList()) }
    var newMemberText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (editing == null) stringResource(R.string.trip_add_new) else stringResource(R.string.trip_edit)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.trip_field_title)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = startDate,
                        onValueChange = { startDate = it },
                        label = { Text(stringResource(R.string.trip_field_start)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = endDate,
                        onValueChange = { endDate = it },
                        label = { Text(stringResource(R.string.trip_field_end)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = budgetStr,
                        onValueChange = { budgetStr = MoneyAndDateUtils.sanitizeDecimalInput(it, 2) },
                        label = { Text(stringResource(R.string.trip_field_budget)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = peopleStr,
                        onValueChange = { peopleStr = it.filter(Char::isDigit).take(3) },
                        label = { Text(stringResource(R.string.trip_field_people)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                // Optional Participants list for group split & settlement
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = newMemberText,
                        onValueChange = { newMemberText = it },
                        label = { Text(stringResource(R.string.trip_participants_label), fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("trip_member_input")
                    )
                    FilledTonalButton(
                        onClick = {
                            val clean = newMemberText.trim()
                            if (clean.isNotBlank() && members.none { it.equals(clean, ignoreCase = true) }) {
                                members = members + clean
                                peopleStr = maxOf(peopleStr.toIntOrNull() ?: 1, members.size).toString()
                                newMemberText = ""
                            }
                        },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("trip_member_add_btn")
                    ) {
                        Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp))
                    }
                }
                if (members.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        members.forEach { m ->
                            InputChip(
                                selected = true,
                                onClick = { members = members - m },
                                label = { Text(m, fontSize = 11.sp) },
                                trailingIcon = { Icon(Icons.Default.Close, null, modifier = Modifier.size(14.dp)) }
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = status == "Active",
                        onClick = { status = "Active" },
                        label = { Text(stringResource(R.string.trip_status_active)) }
                    )
                    FilterChip(
                        selected = status == "Completed",
                        onClick = { status = "Completed" },
                        label = { Text(stringResource(R.string.trip_status_completed)) }
                    )
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(stringResource(R.string.trip_field_notes)) },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanTitle = title.trim()
                    if (cleanTitle.isEmpty()) return@Button
                    val parsedPeople = (peopleStr.toIntOrNull() ?: 1).coerceAtLeast(1)
                    onSave(
                        TripWalletEntity(
                            id = editing?.id ?: "trip_${UUID.randomUUID().toString().take(8)}",
                            title = cleanTitle,
                            startDate = startDate.trim(),
                            endDate = endDate.trim(),
                            budget = budgetStr.toDoubleOrNull() ?: 0.0,
                            peopleCount = maxOf(parsedPeople, members.size),
                            notes = notes.trim(),
                            status = status,
                            timestamp = editing?.timestamp ?: System.currentTimeMillis(),
                            members = members
                        )
                    )
                },
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.cal_cancel))
            }
        }
    )
}
