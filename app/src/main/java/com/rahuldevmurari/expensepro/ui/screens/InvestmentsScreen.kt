package com.rahuldevmurari.expensepro.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rahuldevmurari.expensepro.R
import com.rahuldevmurari.expensepro.data.model.InvestmentItem
import com.rahuldevmurari.expensepro.ui.components.formatInr
import com.rahuldevmurari.expensepro.ui.viewmodel.ExpenseViewModel
import com.rahuldevmurari.expensepro.util.SmartFoldersHelper
import com.rahuldevmurari.expensepro.util.WarrantyVaultHelper
import java.util.Locale

@Composable
fun InvestmentsScreen(viewModel: ExpenseViewModel) {
    val context = LocalContext.current
    val investments by viewModel.investments.collectAsState()

    var selectedTypeFilter by remember { mutableStateOf("ALL") }
    var showAddEditDialog by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<InvestmentItem?>(null) }
    var updatingValueItem by remember { mutableStateOf<InvestmentItem?>(null) }
    var markingPaidItem by remember { mutableStateOf<InvestmentItem?>(null) }
    var creditingMaturityItem by remember { mutableStateOf<InvestmentItem?>(null) }
    var deletingItem by remember { mutableStateOf<InvestmentItem?>(null) }

    val projectionsById = remember(investments) {
        investments.associate { it.id to SmartFoldersHelper.calculateInvestmentProjection(it) }
    }

    val totalInvested = remember(projectionsById) { projectionsById.values.sumOf { it.totalInvested } }
    val totalCurrent = remember(projectionsById) { projectionsById.values.sumOf { it.currentValue } }
    val totalProfit = totalCurrent - totalInvested
    val totalProfitPct = if (totalInvested > 0.0) (totalProfit / totalInvested) * 100.0 else 0.0

    val filteredList = remember(investments, selectedTypeFilter) {
        val base = if (selectedTypeFilter == "ALL") investments
        else investments.filter { it.type == selectedTypeFilter }
        base.sortedBy { item ->
            val refDate = item.nextDueDate.ifBlank { item.maturityDate }
            WarrantyVaultHelper.daysUntilExpiry(refDate)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("investments_screen"),
        contentPadding = PaddingValues(bottom = 28.dp)
    ) {
        // Header
        item(key = "inv_header") {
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
                            .testTag("investments_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.inv_title),
                            color = MaterialTheme.colorScheme.onBackground,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.inv_subtitle),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Button(
                    onClick = {
                        editingItem = null
                        showAddEditDialog = true
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F766E)),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier.testTag("investments_add_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.inv_add_btn), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Portfolio Summary Card
        item(key = "inv_summary") {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                shape = RoundedCornerShape(22.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF0F766E), Color(0xFF0D9488), Color(0xFF1E3A8A))
                            )
                        )
                        .padding(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = stringResource(R.string.inv_summary_current),
                                    color = Color.White.copy(alpha = 0.8f),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = formatInr(totalCurrent),
                                    color = Color.White,
                                    fontSize = 26.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color.White.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = stringResource(R.string.inv_summary_active_count, investments.size),
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                        HorizontalDivider(color = Color.White.copy(alpha = 0.2f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = stringResource(R.string.inv_summary_invested),
                                    color = Color.White.copy(alpha = 0.78f),
                                    fontSize = 11.sp
                                )
                                Text(
                                    text = formatInr(totalInvested),
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = stringResource(R.string.inv_summary_gain),
                                    color = Color.White.copy(alpha = 0.78f),
                                    fontSize = 11.sp
                                )
                                val sign = if (totalProfit >= 0) "+" else ""
                                Text(
                                    text = "$sign${formatInr(totalProfit)} (${String.format(Locale.US, "%.1f", totalProfitPct)}%)",
                                    color = if (totalProfit >= 0) Color(0xFFBBF7D0) else Color(0xFFFECACA),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }

        // Type Filter Chips
        item(key = "inv_filters") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedTypeFilter == "ALL",
                    onClick = { selectedTypeFilter = "ALL" },
                    label = { Text(stringResource(R.string.inv_filter_all), fontSize = 12.sp) }
                )
                SmartFoldersHelper.allInvestmentTypes.forEach { typeKey ->
                    FilterChip(
                        selected = selectedTypeFilter == typeKey,
                        onClick = { selectedTypeFilter = typeKey },
                        label = { Text(localizedInvestmentType(typeKey), fontSize = 12.sp) }
                    )
                }
            }
        }

        if (filteredList.isEmpty()) {
            item(key = "inv_empty") {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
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
                            imageVector = Icons.Default.TrendingUp,
                            contentDescription = null,
                            tint = Color(0xFF0F766E),
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = stringResource(R.string.inv_empty_title),
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = stringResource(R.string.inv_empty_subtitle),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            items(filteredList, key = { it.id }) { item ->
                val proj = projectionsById[item.id] ?: SmartFoldersHelper.calculateInvestmentProjection(item)
                InvestmentCard(
                    item = item,
                    projection = proj,
                    onUpdateValue = { updatingValueItem = item },
                    onMarkPaid = { markingPaidItem = item },
                    onCreditMaturity = { creditingMaturityItem = item },
                    onEdit = {
                        editingItem = item
                        showAddEditDialog = true
                    },
                    onDelete = { deletingItem = item }
                )
            }
        }
    }

    if (showAddEditDialog) {
        AddEditInvestmentDialog(
            initialItem = editingItem,
            onDismiss = { showAddEditDialog = false },
            onSave = { saved ->
                viewModel.saveInvestment(saved)
                showAddEditDialog = false
                Toast.makeText(context, context.getString(R.string.inv_toast_saved), Toast.LENGTH_SHORT).show()
            }
        )
    }

    updatingValueItem?.let { target ->
        UpdateInvestmentValueDialog(
            item = target,
            onDismiss = { updatingValueItem = null },
            onSave = { newVal ->
                viewModel.updateInvestmentCurrentValue(target, newVal)
                updatingValueItem = null
                Toast.makeText(context, context.getString(R.string.inv_toast_value_updated), Toast.LENGTH_SHORT).show()
            }
        )
    }

    markingPaidItem?.let { target ->
        MarkInvestmentPaidDialog(
            item = target,
            onDismiss = { markingPaidItem = null },
            onConfirm = { nextDue, nextMat, logLedger, amt ->
                viewModel.markInvestmentPaidOrRenewed(target, nextDue, nextMat, logLedger, amt)
                markingPaidItem = null
                Toast.makeText(context, context.getString(R.string.inv_toast_marked_paid), Toast.LENGTH_SHORT).show()
            }
        )
    }

    creditingMaturityItem?.let { target ->
        val proj = projectionsById[target.id] ?: SmartFoldersHelper.calculateInvestmentProjection(target)
        CreditInvestmentMaturityDialog(
            item = target,
            suggestedAmount = proj.currentValue.coerceAtLeast(proj.maturityProjectedValue),
            onDismiss = { creditingMaturityItem = null },
            onConfirm = { amount, dateIso, account ->
                viewModel.creditInvestmentMaturity(target, amount, dateIso, account)
                creditingMaturityItem = null
                Toast.makeText(context, context.getString(R.string.inv_toast_maturity_credited), Toast.LENGTH_SHORT).show()
            }
        )
    }

    deletingItem?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingItem = null },
            title = { Text(stringResource(R.string.inv_delete_title), fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.inv_delete_body, target.name)) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteInvestment(target.id)
                        deletingItem = null
                        Toast.makeText(context, context.getString(R.string.inv_toast_deleted), Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                ) {
                    Text(stringResource(R.string.sf_action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingItem = null }) {
                    Text(stringResource(R.string.sf_action_cancel))
                }
            }
        )
    }
}

@Composable
private fun InvestmentCard(
    item: InvestmentItem,
    projection: com.rahuldevmurari.expensepro.util.InvestmentProjection,
    onUpdateValue: () -> Unit,
    onMarkPaid: () -> Unit,
    onCreditMaturity: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val profitColor = if (projection.currentProfit >= 0.0) Color(0xFF059669) else Color(0xFFDC2626)
    val profitPct = if (projection.totalInvested > 0.0) (projection.currentProfit / projection.totalInvested) * 100.0 else 0.0
    val isMatured = item.status == "Matured"
    val typeAccent = when (item.type) {
        SmartFoldersHelper.INV_TYPE_SIP -> Color(0xFF2563EB)
        SmartFoldersHelper.INV_TYPE_FD -> Color(0xFF0F766E)
        SmartFoldersHelper.INV_TYPE_RD -> Color(0xFF7C3AED)
        SmartFoldersHelper.INV_TYPE_LIC -> Color(0xFFD97706)
        else -> Color(0xFF0284C7)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .testTag("investment_card_${item.id}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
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
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = typeAccent.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = localizedInvestmentType(item.type),
                                color = typeAccent,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (projection.isManualValueUsed) Color(0xFF10B981).copy(alpha = 0.14f)
                            else MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = stringResource(
                                    if (projection.isManualValueUsed) R.string.inv_badge_manual else R.string.inv_badge_assumed
                                ),
                                color = if (projection.isManualValueUsed) Color(0xFF059669)
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                        if (isMatured) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFF059669).copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = stringResource(R.string.inv_badge_matured),
                                    color = Color(0xFF059669),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = item.name,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${formatInr(item.principalAmount)} • ${localizedFrequency(item.frequency)} • ${String.format(Locale.US, "%.1f", item.expectedReturnPercent)}%",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (item.policyOrFolioNo.isNotBlank()) {
                        Text(
                            text = "${stringResource(R.string.inv_label_folio)}: ${item.policyOrFolioNo}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row {
                    IconButton(onClick = onEdit, modifier = Modifier.testTag("inv_edit_${item.id}")) {
                        Icon(
                            Icons.Default.Edit,
                            contentDescription = stringResource(R.string.sf_action_edit),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.testTag("inv_delete_${item.id}")) {
                        Icon(
                            Icons.Default.DeleteOutline,
                            contentDescription = stringResource(R.string.sf_action_delete),
                            tint = Color(0xFFDC2626),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Metrics grid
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
                        Text(stringResource(R.string.inv_label_invested), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(formatInr(projection.totalInvested), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(R.string.inv_label_current), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(formatInr(projection.currentValue), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(stringResource(R.string.inv_label_profit), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        val sign = if (projection.currentProfit >= 0.0) "+" else ""
                        Text(
                            text = "$sign${formatInr(projection.currentProfit)}",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = profitColor
                        )
                        Text(
                            text = "$sign${String.format(Locale.US, "%.1f", profitPct)}%",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = profitColor
                        )
                    }
                }
            }

            // Dates & Maturity Projection
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (item.nextDueDate.isNotBlank()) {
                    Text(
                        text = "${stringResource(R.string.inv_label_next_due)}: ${WarrantyVaultHelper.formatDisplayDate(item.nextDueDate)}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFFD97706)
                    )
                }
                Text(
                    text = "${stringResource(R.string.inv_label_maturity)}: ${WarrantyVaultHelper.formatDisplayDate(item.maturityDate)}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = "${stringResource(R.string.inv_label_maturity_est)}: ${formatInr(projection.maturityProjectedValue)}",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF0F766E)
            )
            if (item.nomineeName.isNotBlank() || item.localFileName.isNotBlank() || item.cloudUrl.isNotBlank() || item.maturityAutoCredit) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (item.nomineeName.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = "${stringResource(R.string.inv_nominee_chip)}: ${item.nomineeName}${if (item.nomineeRelation.isNotBlank()) " (${item.nomineeRelation})" else ""}",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    if (item.localFileName.isNotBlank() || item.cloudUrl.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFF0284C7).copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = stringResource(R.string.inv_cert_attached),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF0284C7),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    if (item.maturityAutoCredit && !isMatured) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFF7C3AED).copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = stringResource(R.string.inv_auto_credit_badge, item.targetAccount.ifBlank { "Bank" }),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF7C3AED),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }

            // Action Buttons
            if (!isMatured) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onUpdateValue,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).testTag("inv_update_val_${item.id}"),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.inv_btn_update_value),
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Button(
                        onClick = onMarkPaid,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F766E)),
                        modifier = Modifier.weight(1f).testTag("inv_mark_paid_${item.id}"),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.inv_btn_mark_paid),
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                OutlinedButton(
                    onClick = onCreditMaturity,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("inv_credit_maturity_${item.id}"),
                    border = BorderStroke(1.dp, Color(0xFF059669)),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Default.AccountBalanceWallet, contentDescription = null, tint = Color(0xFF059669), modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.inv_btn_credit_maturity),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF059669)
                    )
                }
            }
        }
    }
}

@Composable
internal fun localizedInvestmentType(typeKey: String): String = when (typeKey) {
    SmartFoldersHelper.INV_TYPE_SIP -> stringResource(R.string.inv_type_sip)
    SmartFoldersHelper.INV_TYPE_FD -> stringResource(R.string.inv_type_fd)
    SmartFoldersHelper.INV_TYPE_RD -> stringResource(R.string.inv_type_rd)
    SmartFoldersHelper.INV_TYPE_LIC -> stringResource(R.string.inv_type_lic)
    SmartFoldersHelper.INV_TYPE_PPF -> stringResource(R.string.inv_type_ppf)
    else -> typeKey
}

@Composable
internal fun localizedFrequency(freqKey: String): String = when (freqKey) {
    SmartFoldersHelper.FREQ_ONE_TIME -> stringResource(R.string.inv_freq_onetime)
    SmartFoldersHelper.FREQ_MONTHLY -> stringResource(R.string.inv_freq_monthly)
    SmartFoldersHelper.FREQ_QUARTERLY -> stringResource(R.string.inv_freq_quarterly)
    SmartFoldersHelper.FREQ_HALF_YEARLY -> stringResource(R.string.inv_freq_halfyearly)
    SmartFoldersHelper.FREQ_YEARLY -> stringResource(R.string.inv_freq_yearly)
    else -> freqKey
}
