package com.rahuldevmurari.expensepro.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rahuldevmurari.expensepro.R
import com.rahuldevmurari.expensepro.data.model.SavingsGoal
import com.rahuldevmurari.expensepro.data.model.SinkingFundItem
import com.rahuldevmurari.expensepro.ui.components.formatInr
import com.rahuldevmurari.expensepro.ui.viewmodel.ExpenseViewModel
import com.rahuldevmurari.expensepro.util.MoneyAndDateUtils
import com.rahuldevmurari.expensepro.util.WarrantyVaultHelper
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.UUID
import kotlin.math.ceil

private val SINKING_CATEGORIES = listOf(
    "School Fees",
    "Insurance",
    "Festival",
    "Property Tax",
    "Vehicle",
    "Maintenance",
    "Travel",
    "Subscription",
    "Other"
)

private val SINKING_FREQUENCIES = listOf("Yearly", "Half-Yearly", "Quarterly")

private data class SinkingImportCandidate(
    val sourceKey: String,
    val sourceType: String, // "SUB", "INV", "VEH"
    val title: String,
    val category: String,
    val targetAmount: Double,
    val frequency: String,
    val nextDueDate: String,
    val notes: String
)

private fun cyclesPerYear(frequency: String): Double = when (frequency) {
    "Quarterly" -> 4.0
    "Half-Yearly" -> 2.0
    else -> 1.0
}

private fun annualBurden(item: SinkingFundItem): Double {
    return item.targetAmount.coerceAtLeast(0.0) * cyclesPerYear(item.frequency)
}

private fun annualReserveMonthly(item: SinkingFundItem): Double {
    return annualBurden(item) / 12.0
}

private fun monthsUntilIso(targetIso: String): Int {
    if (targetIso.isBlank()) return 12
    val days = WarrantyVaultHelper.daysUntilExpiry(targetIso)
    if (days <= 0L) return 1
    return ceil(days / 30.4375).toInt().coerceAtLeast(1)
}

private fun catchUpMonthly(item: SinkingFundItem): Double {
    val remaining = (item.targetAmount - item.alreadySaved).coerceAtLeast(0.0)
    if (remaining <= 0.0) return 0.0
    val months = monthsUntilIso(item.nextDueDate)
    return remaining / months.toDouble()
}

private fun advanceDateByFrequency(isoDate: String, frequency: String): String {
    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val cal = Calendar.getInstance()
    val parsed = runCatching { sdf.parse(isoDate) }.getOrNull()
    if (parsed != null) cal.time = parsed
    val monthsToAdd = when (frequency) {
        "Quarterly" -> 3
        "Half-Yearly" -> 6
        else -> 12
    }
    cal.add(Calendar.MONTH, monthsToAdd)
    return sdf.format(cal.time)
}

@Composable
fun SinkingFundScreen(viewModel: ExpenseViewModel) {
    val context = LocalContext.current
    val items by viewModel.sinkingFunds.collectAsState()
    val goals by viewModel.savingsGoals.collectAsState()
    val subscriptions by viewModel.subscriptions.collectAsState()
    val investments by viewModel.investments.collectAsState()
    val vehicleDocs by viewModel.vehicleDocs.collectAsState()

    var showAddEdit by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<SinkingFundItem?>(null) }
    var addSavedTarget by remember { mutableStateOf<SinkingFundItem?>(null) }
    var resetTarget by remember { mutableStateOf<SinkingFundItem?>(null) }
    var deletingItem by remember { mutableStateOf<SinkingFundItem?>(null) }
    var showImportDialog by remember { mutableStateOf(false) }

    BackHandler { viewModel.navigateTo("smart_folder") }

    val existingSourceKeys = remember(items) {
        items.map { it.sourceKey }.filter { it.isNotBlank() }.toSet()
    }

    val importCandidates = remember(subscriptions, investments, vehicleDocs, existingSourceKeys) {
        val list = mutableListOf<SinkingImportCandidate>()
        subscriptions.filter { it.cycleMonths >= 12 }.forEach { sub ->
            val key = "sub:${sub.id}"
            if (key !in existingSourceKeys) {
                list.add(
                    SinkingImportCandidate(
                        sourceKey = key,
                        sourceType = "SUB",
                        title = sub.name,
                        category = "Subscription",
                        targetAmount = sub.amount,
                        frequency = "Yearly",
                        nextDueDate = sub.endDate.ifBlank { WarrantyVaultHelper.todayIsoDate() },
                        notes = sub.notes.ifBlank { sub.planName }
                    )
                )
            }
        }
        investments.filter {
            it.frequency.equals("Yearly", ignoreCase = true) ||
                it.frequency.equals("Half-Yearly", ignoreCase = true) ||
                it.frequency.equals("Quarterly", ignoreCase = true)
        }.forEach { inv ->
            val key = "inv:${inv.id}"
            if (key !in existingSourceKeys) {
                val freq = when {
                    inv.frequency.equals("Quarterly", ignoreCase = true) -> "Quarterly"
                    inv.frequency.equals("Half-Yearly", ignoreCase = true) -> "Half-Yearly"
                    else -> "Yearly"
                }
                list.add(
                    SinkingImportCandidate(
                        sourceKey = key,
                        sourceType = "INV",
                        title = inv.name,
                        category = if (inv.type.contains("LIC", true) || inv.type.contains("Insurance", true)) "Insurance" else "Other",
                        targetAmount = inv.principalAmount,
                        frequency = freq,
                        nextDueDate = inv.nextDueDate.ifBlank { inv.maturityDate.ifBlank { WarrantyVaultHelper.todayIsoDate() } },
                        notes = inv.notes.ifBlank { inv.policyOrFolioNo }
                    )
                )
            }
        }
        vehicleDocs.filter { it.expiryDate.isNotBlank() }.forEach { doc ->
            val key = "veh:${doc.id}"
            if (key !in existingSourceKeys) {
                list.add(
                    SinkingImportCandidate(
                        sourceKey = key,
                        sourceType = "VEH",
                        title = "${doc.title} (${doc.docType})",
                        category = "Vehicle",
                        targetAmount = 0.0,
                        frequency = "Yearly",
                        nextDueDate = doc.expiryDate,
                        notes = doc.notes.ifBlank { doc.providerOrGarage }
                    )
                )
            }
        }
        list
    }

    val totalAnnual = remember(items) { items.sumOf { annualBurden(it) } }
    val monthlySetAside = remember(items) { totalAnnual / 12.0 }
    val totalTargetCycle = remember(items) { items.sumOf { it.targetAmount.coerceAtLeast(0.0) } }
    val totalAlreadySaved = remember(items) { items.sumOf { it.alreadySaved.coerceAtLeast(0.0) } }
    val overallProgress = if (totalTargetCycle > 0.0) (totalAlreadySaved / totalTargetCycle).toFloat().coerceIn(0f, 1f) else 0f

    val goalById = remember(goals) { goals.associateBy { it.id } }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("sinking_fund_screen"),
        contentPadding = PaddingValues(bottom = 28.dp)
    ) {
        item(key = "sf_header") {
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
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .testTag("sinking_back_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.sinking_title),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.sinking_subtitle),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(
                    onClick = {
                        editingItem = null
                        showAddEdit = true
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .testTag("sinking_add_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = stringResource(R.string.sinking_add_btn),
                        tint = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }
        }

        item(key = "sf_summary") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFF0F766E), Color(0xFF14B8A6))
                        )
                    )
                    .padding(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.sinking_summary_title),
                            color = Color.White.copy(alpha = 0.9f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        FilledTonalButton(
                            onClick = { showImportDialog = true },
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = Color.White.copy(alpha = 0.2f),
                                contentColor = Color.White
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("sinking_import_btn")
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.sinking_import_btn),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.sinking_total_annual),
                                color = Color.White.copy(alpha = 0.8f),
                                fontSize = 10.sp
                            )
                            Text(
                                text = formatInr(totalAnnual),
                                color = Color.White,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.sinking_monthly_setaside),
                                color = Color.White.copy(alpha = 0.8f),
                                fontSize = 10.sp
                            )
                            Text(
                                text = formatInr(monthlySetAside),
                                color = Color.White,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.sinking_already_funded),
                                color = Color.White.copy(alpha = 0.8f),
                                fontSize = 10.sp
                            )
                            Text(
                                text = formatInr(totalAlreadySaved),
                                color = Color.White,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        LinearProgressIndicator(
                            progress = { overallProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = Color.White,
                            trackColor = Color.White.copy(alpha = 0.25f)
                        )
                        Text(
                            text = "${(overallProgress * 100).toInt()}% • " +
                                stringResource(R.string.sinking_saved_of, formatInr(totalAlreadySaved), formatInr(totalTargetCycle)),
                            color = Color.White.copy(alpha = 0.9f),
                            fontSize = 11.sp
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        if (items.isEmpty()) {
            item(key = "sf_empty") {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 20.dp),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Savings,
                            contentDescription = null,
                            tint = Color(0xFF0F766E),
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = stringResource(R.string.sinking_empty_title),
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        Text(
                            text = stringResource(R.string.sinking_empty_sub),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(onClick = { showImportDialog = true }) {
                                Text(stringResource(R.string.sinking_import_btn))
                            }
                            Button(onClick = { editingItem = null; showAddEdit = true }) {
                                Text(stringResource(R.string.sinking_add_btn))
                            }
                        }
                    }
                }
            }
        } else {
            items(items, key = { it.id }) { item ->
                SinkingFundCard(
                    item = item,
                    linkedGoal = goalById[item.linkedGoalId],
                    onAddSaved = { addSavedTarget = item },
                    onResetCycle = { resetTarget = item },
                    onEdit = {
                        editingItem = item
                        showAddEdit = true
                    },
                    onDelete = { deletingItem = item }
                )
            }
        }
    }

    if (showAddEdit) {
        AddEditSinkingFundDialog(
            initial = editingItem,
            goals = goals,
            onDismiss = { showAddEdit = false; editingItem = null },
            onSave = { saved ->
                viewModel.saveSinkingFund(saved)
                showAddEdit = false
                editingItem = null
            }
        )
    }

    addSavedTarget?.let { target ->
        var addText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { addSavedTarget = null },
            title = { Text(stringResource(R.string.sinking_add_saved_title), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(target.title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    OutlinedTextField(
                        value = addText,
                        onValueChange = { addText = MoneyAndDateUtils.sanitizeDecimalInput(it) },
                        label = { Text(stringResource(R.string.sinking_add_saved_hint)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("sinking_add_saved_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val delta = addText.toDoubleOrNull() ?: 0.0
                        if (delta > 0.0) {
                            viewModel.saveSinkingFund(
                                target.copy(
                                    alreadySaved = (target.alreadySaved + delta).coerceAtLeast(0.0),
                                    timestamp = System.currentTimeMillis()
                                )
                            )
                        }
                        addSavedTarget = null
                    },
                    modifier = Modifier.testTag("sinking_add_saved_confirm")
                ) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { addSavedTarget = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    resetTarget?.let { target ->
        val nextDate = remember(target) {
            advanceDateByFrequency(
                target.nextDueDate.ifBlank { WarrantyVaultHelper.todayIsoDate() },
                target.frequency
            )
        }
        AlertDialog(
            onDismissRequest = { resetTarget = null },
            title = { Text(stringResource(R.string.sinking_reset_confirm_title), fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.sinking_reset_confirm_msg, target.title, nextDate)) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveSinkingFund(
                            target.copy(
                                alreadySaved = 0.0,
                                nextDueDate = nextDate,
                                timestamp = System.currentTimeMillis()
                            )
                        )
                        resetTarget = null
                    },
                    modifier = Modifier.testTag("sinking_reset_confirm")
                ) {
                    Text(stringResource(R.string.sinking_reset_cycle_btn))
                }
            },
            dismissButton = {
                TextButton(onClick = { resetTarget = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    deletingItem?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingItem = null },
            title = { Text(stringResource(R.string.sinking_delete_title), fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.sinking_delete_msg, target.title)) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteSinkingFund(target.id)
                        deletingItem = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("sinking_delete_confirm")
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingItem = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (showImportDialog) {
        val selectedKeys = remember(importCandidates) {
            mutableStateListOf<String>().apply { addAll(importCandidates.map { it.sourceKey }) }
        }
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text(stringResource(R.string.sinking_import_dialog_title), fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.sinking_import_dialog_sub),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (importCandidates.isEmpty()) {
                        Text(
                            text = stringResource(R.string.sinking_import_none),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    } else {
                        importCandidates.forEach { cand ->
                            val isChecked = cand.sourceKey in selectedKeys
                            val sourceBadge = when (cand.sourceType) {
                                "SUB" -> stringResource(R.string.sinking_source_sub)
                                "INV" -> stringResource(R.string.sinking_source_inv)
                                else -> stringResource(R.string.sinking_source_veh)
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isChecked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                onClick = {
                                    if (isChecked) selectedKeys.remove(cand.sourceKey) else selectedKeys.add(cand.sourceKey)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Checkbox(
                                        checked = isChecked,
                                        onCheckedChange = { checked ->
                                            if (checked && cand.sourceKey !in selectedKeys) selectedKeys.add(cand.sourceKey)
                                            else if (!checked) selectedKeys.remove(cand.sourceKey)
                                        }
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(cand.title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            text = "$sourceBadge • ${cand.frequency} • ${cand.nextDueDate}",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = if (cand.targetAmount > 0.0) formatInr(cand.targetAmount) else "₹—",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                if (importCandidates.isNotEmpty()) {
                    Button(
                        enabled = selectedKeys.isNotEmpty(),
                        onClick = {
                            val chosen = importCandidates.filter { it.sourceKey in selectedKeys }
                            chosen.forEach { cand ->
                                viewModel.saveSinkingFund(
                                    SinkingFundItem(
                                        id = "sf_${UUID.randomUUID().toString().take(8)}",
                                        title = cand.title,
                                        category = cand.category,
                                        targetAmount = cand.targetAmount,
                                        frequency = cand.frequency,
                                        nextDueDate = cand.nextDueDate,
                                        alreadySaved = 0.0,
                                        linkedGoalId = "",
                                        notes = cand.notes,
                                        sourceKey = cand.sourceKey,
                                        timestamp = System.currentTimeMillis()
                                    )
                                )
                            }
                            Toast.makeText(
                                context,
                                context.getString(R.string.sinking_import_done, chosen.size),
                                Toast.LENGTH_SHORT
                            ).show()
                            showImportDialog = false
                        },
                        modifier = Modifier.testTag("sinking_import_confirm")
                    ) {
                        Text(stringResource(R.string.sinking_import_confirm, selectedKeys.size))
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun SinkingFundCard(
    item: SinkingFundItem,
    linkedGoal: SavingsGoal?,
    onAddSaved: () -> Unit,
    onResetCycle: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val progress = if (item.targetAmount > 0.0) {
        (item.alreadySaved / item.targetAmount).toFloat().coerceIn(0f, 1f)
    } else 0f
    val isFunded = item.targetAmount > 0.0 && item.alreadySaved >= item.targetAmount
    val annualReserve = annualReserveMonthly(item)
    val catchUp = catchUpMonthly(item)
    val monthsLeft = monthsUntilIso(item.nextDueDate)
    val freqLabel = when (item.frequency) {
        "Half-Yearly" -> stringResource(R.string.sinking_freq_half_yearly)
        "Quarterly" -> stringResource(R.string.sinking_freq_quarterly)
        else -> stringResource(R.string.sinking_freq_yearly)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .testTag("sinking_card_${item.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${item.category} • $freqLabel",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (item.nextDueDate.isNotBlank()) {
                        val dueText = if (monthsLeft <= 1) {
                            stringResource(R.string.sinking_due_soon, item.nextDueDate)
                        } else {
                            stringResource(R.string.sinking_due_in, item.nextDueDate, monthsLeft)
                        }
                        Text(
                            text = dueText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (monthsLeft <= 2 && !isFunded) Color(0xFFB45309) else Color(0xFF0F766E)
                        )
                    }
                    if (linkedGoal != null) {
                        Text(
                            text = stringResource(R.string.sinking_linked_gullak_tag, "${linkedGoal.emoji} ${linkedGoal.title}"),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                if (isFunded) {
                    Surface(
                        color = Color(0xFFDCFCE7),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.sinking_funded_badge),
                            color = Color(0xFF15803D),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = if (isFunded) Color(0xFF16A34A) else Color(0xFF0F766E),
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.sinking_saved_of, formatInr(item.alreadySaved), formatInr(item.targetAmount)),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${(progress * 100).toInt()}%",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isFunded) Color(0xFF16A34A) else Color(0xFF0F766E)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        Text(
                            text = stringResource(R.string.sinking_reserve_monthly),
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = stringResource(R.string.sinking_per_month, formatInr(annualReserve)),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (catchUp > annualReserve + 1.0) Color(0xFFFEF3C7) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        Text(
                            text = stringResource(R.string.sinking_catchup_monthly),
                            fontSize = 10.sp,
                            color = if (catchUp > annualReserve + 1.0) Color(0xFF92400E) else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = stringResource(R.string.sinking_per_month, formatInr(catchUp)),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (catchUp > annualReserve + 1.0) Color(0xFF92400E) else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            if (item.notes.isNotBlank()) {
                Text(
                    text = item.notes,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilledTonalButton(
                        onClick = onAddSaved,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Text(stringResource(R.string.sinking_add_saved_btn), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onResetCycle,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Text(stringResource(R.string.sinking_reset_cycle_btn), fontSize = 11.sp)
                    }
                }
                Row {
                    IconButton(onClick = onEdit, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.action_edit), modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = stringResource(R.string.action_delete),
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AddEditSinkingFundDialog(
    initial: SinkingFundItem?,
    goals: List<SavingsGoal>,
    onDismiss: () -> Unit,
    onSave: (SinkingFundItem) -> Unit
) {
    val context = LocalContext.current
    val defaultDue = remember { advanceDateByFrequency(WarrantyVaultHelper.todayIsoDate(), "Yearly") }

    var title by remember { mutableStateOf(initial?.title ?: "") }
    var category by remember { mutableStateOf(initial?.category ?: SINKING_CATEGORIES.first()) }
    var targetText by remember {
        mutableStateOf(if (initial != null && initial.targetAmount > 0.0) MoneyAndDateUtils.formatEditableDecimal(initial.targetAmount) else "")
    }
    var frequency by remember { mutableStateOf(initial?.frequency ?: "Yearly") }
    var dueDate by remember { mutableStateOf(initial?.nextDueDate?.ifBlank { defaultDue } ?: defaultDue) }
    var savedText by remember {
        mutableStateOf(if (initial != null && initial.alreadySaved > 0.0) MoneyAndDateUtils.formatEditableDecimal(initial.alreadySaved) else "")
    }
    var linkedGoalId by remember { mutableStateOf(initial?.linkedGoalId ?: "") }
    var notes by remember { mutableStateOf(initial?.notes ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(if (initial == null) R.string.sinking_add_btn else R.string.sinking_edit_title),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.sinking_field_title)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("sinking_title_input")
                )
                Text(stringResource(R.string.sinking_field_category), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SINKING_CATEGORIES.forEach { cat ->
                        FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(cat, fontSize = 11.sp) })
                    }
                }
                OutlinedTextField(
                    value = targetText,
                    onValueChange = { targetText = MoneyAndDateUtils.sanitizeDecimalInput(it) },
                    label = { Text(stringResource(R.string.sinking_field_target)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("sinking_target_input")
                )
                Text(stringResource(R.string.sinking_field_frequency), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SINKING_FREQUENCIES.forEach { f ->
                        val label = when (f) {
                            "Half-Yearly" -> stringResource(R.string.sinking_freq_half_yearly)
                            "Quarterly" -> stringResource(R.string.sinking_freq_quarterly)
                            else -> stringResource(R.string.sinking_freq_yearly)
                        }
                        FilterChip(selected = frequency == f, onClick = { frequency = f }, label = { Text(label, fontSize = 11.sp) })
                    }
                }
                IsoDatePickerRow(
                    label = stringResource(R.string.sinking_field_due_date),
                    isoDate = dueDate,
                    onClick = { showIsoDatePicker(context, dueDate) { dueDate = it } }
                )
                OutlinedTextField(
                    value = savedText,
                    onValueChange = { savedText = MoneyAndDateUtils.sanitizeDecimalInput(it) },
                    label = { Text(stringResource(R.string.sinking_field_saved)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (goals.isNotEmpty()) {
                    Text(stringResource(R.string.sinking_field_linked_gullak), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = linkedGoalId.isBlank(),
                            onClick = { linkedGoalId = "" },
                            label = { Text(stringResource(R.string.sinking_field_no_gullak), fontSize = 11.sp) }
                        )
                        goals.forEach { g ->
                            FilterChip(
                                selected = linkedGoalId == g.id,
                                onClick = { linkedGoalId = g.id },
                                label = { Text("${g.emoji} ${g.title}", fontSize = 11.sp) }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(stringResource(R.string.sinking_field_notes)) },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 3
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanTitle = title.trim()
                    val targetAmt = targetText.toDoubleOrNull() ?: 0.0
                    if (cleanTitle.isBlank()) return@Button
                    val item = SinkingFundItem(
                        id = initial?.id ?: "sf_${UUID.randomUUID().toString().take(8)}",
                        title = cleanTitle,
                        category = category,
                        targetAmount = targetAmt.coerceAtLeast(0.0),
                        frequency = frequency,
                        nextDueDate = dueDate,
                        alreadySaved = (savedText.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0),
                        linkedGoalId = linkedGoalId,
                        notes = notes.trim(),
                        sourceKey = initial?.sourceKey ?: "",
                        timestamp = System.currentTimeMillis()
                    )
                    onSave(item)
                },
                modifier = Modifier.testTag("sinking_save_btn")
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}
