package com.rahuldevmurari.expensepro.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import com.rahuldevmurari.expensepro.data.model.MedicalBillItem
import com.rahuldevmurari.expensepro.data.model.TransactionEntity
import com.rahuldevmurari.expensepro.ui.components.formatInr
import com.rahuldevmurari.expensepro.ui.viewmodel.ExpenseViewModel
import com.rahuldevmurari.expensepro.util.ExpenseWorkScheduler
import com.rahuldevmurari.expensepro.util.ImageCompressorUtil
import com.rahuldevmurari.expensepro.util.MoneyAndDateUtils
import com.rahuldevmurari.expensepro.util.OfflineMediaSyncWorker
import com.rahuldevmurari.expensepro.util.WarrantyVaultHelper
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.UUID

const val MEDICAL_ALARM_MODULE = "medical_bills"

private val MEDICAL_TYPES = listOf(
    "Doctor / OPD",
    "Pharmacy / Medicine",
    "Lab / Scan",
    "Hospitalization",
    "Dental / Eye"
)

private val MEDICAL_ACCOUNTS = listOf("Bank", "Cash", "UPI / Wallet", "Credit Card")

private val MEDICAL_CLAIM_STATUSES = listOf(
    "Draft",
    "Submitted",
    "In Review",
    "Query Raised",
    "Settled",
    "Rejected"
)

private fun currentFinancialYearStart(): Int {
    val cal = Calendar.getInstance()
    val year = cal.get(Calendar.YEAR)
    val month = cal.get(Calendar.MONTH) // 0=Jan..3=Apr
    return if (month >= Calendar.APRIL) year else year - 1
}

private fun fyRangeIso(fyStartYear: Int): Pair<String, String> {
    return "$fyStartYear-04-01" to "${fyStartYear + 1}-03-31"
}

private fun fyLabel(fyStartYear: Int): String {
    val endShort = (fyStartYear + 1) % 100
    return "$fyStartYear-${String.format(Locale.US, "%02d", endShort)}"
}

private fun parseIsoTo9AmMillis(isoDate: String): Long {
    if (isoDate.isBlank()) return 0L
    return runCatching {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val parsed = sdf.parse(isoDate) ?: return 0L
        Calendar.getInstance().apply {
            time = parsed
            set(Calendar.HOUR_OF_DAY, 9)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }.getOrDefault(0L)
}

internal fun scheduleMedicalClaimReminder(context: Context, item: MedicalBillItem) {
    ExpenseWorkScheduler.cancelExactAlarm(context, MEDICAL_ALARM_MODULE, item.id, 0)
    if (!item.hasInsuranceClaim || !item.reminderEnabled || item.followUpDate.isBlank()) return
    if (item.claimStatus == "Settled" || item.claimStatus == "Rejected") return
    val triggerMs = parseIsoTo9AmMillis(item.followUpDate)
    if (triggerMs <= System.currentTimeMillis()) return
    val title = context.getString(R.string.medical_claim_reminder_title, item.memberName)
    val sub = context.getString(
        R.string.medical_claim_reminder_body,
        item.insurerName.ifBlank { item.clinicOrHospital.ifBlank { item.billType } },
        formatInr(if (item.claimedAmount > 0.0) item.claimedAmount else item.totalAmount),
        item.claimId.ifBlank { "-" },
        item.claimStatus
    )
    ExpenseWorkScheduler.scheduleExactAlarm(
        context = context,
        triggerAtMs = triggerMs,
        module = MEDICAL_ALARM_MODULE,
        itemId = item.id,
        offsetDay = 0,
        title = title,
        subText = sub,
        targetDate = item.followUpDate,
        amount = item.claimedAmount.takeIf { it > 0.0 } ?: item.totalAmount
    )
}

@Composable
private fun medicalTypeLabel(type: String): String = when (type) {
    "Pharmacy / Medicine" -> stringResource(R.string.medical_type_pharmacy)
    "Lab / Scan" -> stringResource(R.string.medical_type_lab)
    "Hospitalization" -> stringResource(R.string.medical_type_hospital)
    "Dental / Eye" -> stringResource(R.string.medical_type_dental_eye)
    else -> stringResource(R.string.medical_type_opd)
}

@Composable
private fun medicalStatusLabel(status: String): String = when (status) {
    "Submitted" -> stringResource(R.string.medical_status_submitted)
    "In Review" -> stringResource(R.string.medical_status_in_review)
    "Query Raised" -> stringResource(R.string.medical_status_query)
    "Settled" -> stringResource(R.string.medical_status_settled)
    "Rejected" -> stringResource(R.string.medical_status_rejected)
    else -> stringResource(R.string.medical_status_draft)
}

@Composable
fun MedicalBillsScreen(viewModel: ExpenseViewModel) {
    val context = LocalContext.current
    val items by viewModel.medicalBills.collectAsState()

    val defaultFy = remember { currentFinancialYearStart() }
    var selectedFyStart by remember { mutableIntStateOf(defaultFy) }
    var selectedMember by remember { mutableStateOf("ALL") }
    var showAddEdit by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<MedicalBillItem?>(null) }
    var deletingItem by remember { mutableStateOf<MedicalBillItem?>(null) }

    BackHandler { viewModel.navigateTo("smart_folder") }

    val availableFyYears = remember(items, defaultFy) {
        val years = mutableSetOf(defaultFy, defaultFy - 1, defaultFy - 2)
        items.forEach { b ->
            if (b.visitDate.length >= 7) {
                val yr = b.visitDate.substring(0, 4).toIntOrNull()
                val mo = b.visitDate.substring(5, 7).toIntOrNull()
                if (yr != null && mo != null) {
                    years.add(if (mo >= 4) yr else yr - 1)
                }
            }
        }
        years.sortedDescending()
    }

    val knownMembers = remember(items) {
        items.map { it.memberName.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase(Locale.ROOT) }
            .sorted()
    }

    val (fyStartIso, fyEndIso) = remember(selectedFyStart) { fyRangeIso(selectedFyStart) }
    val filteredItems = remember(items, fyStartIso, fyEndIso, selectedMember) {
        items.filter { b ->
            val inFy = b.visitDate.isBlank() || (b.visitDate >= fyStartIso && b.visitDate <= fyEndIso)
            val matchMember = selectedMember == "ALL" || b.memberName.equals(selectedMember, ignoreCase = true)
            inFy && matchMember
        }
    }

    val totalSpend = remember(filteredItems) { filteredItems.sumOf { it.totalAmount } }
    val totalSettled = remember(filteredItems) {
        filteredItems.filter { it.hasInsuranceClaim }.sumOf { it.settledAmount.coerceAtLeast(0.0) }
    }
    val totalPending = remember(filteredItems) {
        filteredItems.filter {
            it.hasInsuranceClaim && it.claimStatus in setOf("Draft", "Submitted", "In Review", "Query Raised")
        }.sumOf {
            val base = if (it.claimedAmount > 0.0) it.claimedAmount else it.totalAmount
            (base - it.settledAmount).coerceAtLeast(0.0)
        }
    }
    val netOutOfPocket = (totalSpend - totalSettled).coerceAtLeast(0.0)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("medical_bills_screen"),
        contentPadding = PaddingValues(bottom = 28.dp)
    ) {
        item(key = "mb_header") {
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
                            .testTag("medical_back_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.medical_title),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.medical_subtitle),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(
                    onClick = { editingItem = null; showAddEdit = true },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .testTag("medical_add_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = stringResource(R.string.medical_add_btn),
                        tint = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }
        }

        item(key = "mb_fy_chips") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                availableFyYears.forEach { yr ->
                    FilterChip(
                        selected = selectedFyStart == yr,
                        onClick = { selectedFyStart = yr },
                        label = { Text(stringResource(R.string.medical_fy_label, fyLabel(yr)), fontSize = 11.sp) }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        if (knownMembers.isNotEmpty()) {
            item(key = "mb_member_chips") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedMember == "ALL",
                        onClick = { selectedMember = "ALL" },
                        label = { Text(stringResource(R.string.medical_all_members), fontSize = 11.sp) }
                    )
                    knownMembers.forEach { m ->
                        FilterChip(
                            selected = selectedMember.equals(m, ignoreCase = true),
                            onClick = { selectedMember = m },
                            label = { Text(m, fontSize = 11.sp) }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }

        item(key = "mb_summary") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFF9F1239), Color(0xFFE11D48))
                        )
                    )
                    .padding(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.medical_summary_spend), color = Color.White.copy(alpha = 0.85f), fontSize = 10.sp)
                            Text(formatInr(totalSpend), color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.medical_summary_oop), color = Color.White.copy(alpha = 0.85f), fontSize = 10.sp)
                            Text(formatInr(netOutOfPocket), color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.medical_summary_pending), color = Color.White.copy(alpha = 0.85f), fontSize = 10.sp)
                            Text(formatInr(totalPending), color = Color(0xFFFDE68A), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.medical_summary_settled), color = Color.White.copy(alpha = 0.85f), fontSize = 10.sp)
                            Text(formatInr(totalSettled), color = Color(0xFFBBF7D0), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        if (filteredItems.isEmpty()) {
            item(key = "mb_empty") {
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
                            imageVector = Icons.Default.MedicalServices,
                            contentDescription = null,
                            tint = Color(0xFFBE123C),
                            modifier = Modifier.size(44.dp)
                        )
                        Text(stringResource(R.string.medical_empty_title), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(
                            text = stringResource(R.string.medical_empty_sub),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(onClick = { editingItem = null; showAddEdit = true }) {
                            Text(stringResource(R.string.medical_add_btn))
                        }
                    }
                }
            }
        } else {
            items(filteredItems, key = { it.id }) { bill ->
                MedicalBillCard(
                    bill = bill,
                    onOpenAttachment = {
                        val file = ImageCompressorUtil.getAttachmentFile(
                            context,
                            OfflineMediaSyncWorker.MODULE_MEDICAL,
                            bill.localFileName
                        )
                        if (file != null) {
                            runCatching {
                                val uri = WarrantyVaultHelper.getFileProviderUri(context, file)
                                val intent = Intent(Intent.ACTION_VIEW).apply {
                                    setDataAndType(uri, bill.mimeType.ifBlank { if (file.name.endsWith(".pdf", true)) "application/pdf" else "image/*" })
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(intent)
                            }.onFailure {
                                Toast.makeText(context, context.getString(R.string.medical_attachment_missing), Toast.LENGTH_SHORT).show()
                            }
                        } else {
                            Toast.makeText(context, context.getString(R.string.medical_attachment_missing), Toast.LENGTH_SHORT).show()
                        }
                    },
                    onLogExpense = {
                        if (bill.linkedTransactionId.isBlank() && bill.totalAmount > 0.0) {
                            val txId = "med_tx_${UUID.randomUUID().toString().take(8)}"
                            val noteText = buildString {
                                append("Medical (${bill.memberName})")
                                if (bill.clinicOrHospital.isNotBlank()) append(" - ${bill.clinicOrHospital}")
                                append(" [${bill.billType}]")
                            }
                            viewModel.addTransaction(
                                TransactionEntity(
                                    id = txId,
                                    amount = bill.totalAmount,
                                    type = "Expense",
                                    category = "Health & Medical",
                                    note = noteText,
                                    account = bill.paymentAccount.ifBlank { "Bank" },
                                    date = MoneyAndDateUtils.clampToTodayIso(bill.visitDate.ifBlank { WarrantyVaultHelper.todayIsoDate() })
                                )
                            )
                            viewModel.saveMedicalBill(bill.copy(linkedTransactionId = txId, timestamp = System.currentTimeMillis()))
                            Toast.makeText(context, context.getString(R.string.medical_expense_logged_toast), Toast.LENGTH_SHORT).show()
                        }
                    },
                    onEdit = { editingItem = bill; showAddEdit = true },
                    onDelete = { deletingItem = bill }
                )
            }
        }
    }

    if (showAddEdit) {
        AddEditMedicalBillDialog(
            initial = editingItem,
            knownMembers = knownMembers,
            onDismiss = { showAddEdit = false; editingItem = null },
            onSave = { saved, pendingUri ->
                val finalItem = if (pendingUri != null) {
                    val result = ImageCompressorUtil.saveImageOrPdfUri(
                        context = context,
                        sourceUri = pendingUri,
                        module = OfflineMediaSyncWorker.MODULE_MEDICAL,
                        targetBaseName = "med_${saved.id}"
                    )
                    if (result != null) {
                        OfflineMediaSyncWorker.enqueueMediaUpload(
                            context = context,
                            module = OfflineMediaSyncWorker.MODULE_MEDICAL,
                            itemId = saved.id,
                            localFile = result.file,
                            mimeType = result.mimeType
                        )
                        saved.copy(localFileName = result.fileName, mimeType = result.mimeType)
                    } else saved
                } else saved

                viewModel.saveMedicalBill(finalItem)
                scheduleMedicalClaimReminder(context, finalItem)
                showAddEdit = false
                editingItem = null
            }
        )
    }

    deletingItem?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingItem = null },
            title = { Text(stringResource(R.string.medical_delete_title), fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.medical_delete_msg, target.memberName)) },
            confirmButton = {
                Button(
                    onClick = {
                        ExpenseWorkScheduler.cancelExactAlarm(context, MEDICAL_ALARM_MODULE, target.id, 0)
                        if (target.localFileName.isNotBlank()) {
                            ImageCompressorUtil.deleteAttachmentFile(
                                context,
                                OfflineMediaSyncWorker.MODULE_MEDICAL,
                                target.localFileName
                            )
                        }
                        viewModel.deleteMedicalBill(target.id)
                        deletingItem = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("medical_delete_confirm")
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
}

@Composable
private fun MedicalBillCard(
    bill: MedicalBillItem,
    onOpenAttachment: () -> Unit,
    onLogExpense: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val statusBg = when (bill.claimStatus) {
        "Settled" -> Color(0xFFDCFCE7)
        "Rejected" -> Color(0xFFFEE2E2)
        "Query Raised" -> Color(0xFFFEF3C7)
        else -> Color(0xFFDBEAFE)
    }
    val statusFg = when (bill.claimStatus) {
        "Settled" -> Color(0xFF15803D)
        "Rejected" -> Color(0xFFB91C1C)
        "Query Raised" -> Color(0xFF92400E)
        else -> Color(0xFF1D4ED8)
    }
    val outOfPocket = (bill.totalAmount - bill.settledAmount).coerceAtLeast(0.0)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .testTag("medical_card_${bill.id}"),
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
                        text = bill.memberName,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${medicalTypeLabel(bill.billType)} • ${bill.visitDate}",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (bill.clinicOrHospital.isNotBlank()) {
                        Text(
                            text = bill.clinicOrHospital,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = formatInr(bill.totalAmount),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFFBE123C)
                    )
                    Text(
                        text = bill.paymentAccount,
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (bill.hasInsuranceClaim) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = bill.insurerName.ifBlank { "Insurance Claim" } +
                                    if (bill.claimId.isNotBlank()) " • ${bill.claimId}" else "",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Surface(color = statusBg, shape = RoundedCornerShape(6.dp)) {
                                Text(
                                    text = medicalStatusLabel(bill.claimStatus),
                                    color = statusFg,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                        }
                        if (bill.policyRefNo.isNotBlank()) {
                            Text(
                                text = "Ref: ${bill.policyRefNo}",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Claimed: ${formatInr(if (bill.claimedAmount > 0.0) bill.claimedAmount else bill.totalAmount)}",
                                fontSize = 11.sp
                            )
                            Text(
                                text = "Settled: ${formatInr(bill.settledAmount)}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF15803D)
                            )
                        }
                        Text(
                            text = stringResource(R.string.medical_claim_oop_preview, formatInr(outOfPocket)),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (bill.followUpDate.isNotBlank() && bill.reminderEnabled) {
                            Text(
                                text = "🔔 Follow-up: ${bill.followUpDate}",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            if (bill.notes.isNotBlank()) {
                Text(
                    text = bill.notes,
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
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState())
                ) {
                    if (bill.localFileName.isNotBlank()) {
                        OutlinedButton(
                            onClick = onOpenAttachment,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Default.AttachFile, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.medical_open_attachment), fontSize = 11.sp)
                        }
                    }
                    if (bill.linkedTransactionId.isBlank()) {
                        FilledTonalButton(
                            onClick = onLogExpense,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Text(stringResource(R.string.medical_log_expense_btn), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Surface(
                            color = Color(0xFFDCFCE7),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.align(Alignment.CenterVertically)
                        ) {
                            Text(
                                text = stringResource(R.string.medical_expense_logged_badge),
                                color = Color(0xFF15803D),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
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
private fun AddEditMedicalBillDialog(
    initial: MedicalBillItem?,
    knownMembers: List<String>,
    onDismiss: () -> Unit,
    onSave: (MedicalBillItem, Uri?) -> Unit
) {
    val context = LocalContext.current
    val today = remember { WarrantyVaultHelper.todayIsoDate() }

    var memberName by remember { mutableStateOf(initial?.memberName ?: "") }
    var billType by remember { mutableStateOf(initial?.billType ?: MEDICAL_TYPES.first()) }
    var clinic by remember { mutableStateOf(initial?.clinicOrHospital ?: "") }
    var visitDate by remember { mutableStateOf(initial?.visitDate?.ifBlank { today } ?: today) }
    var totalText by remember {
        mutableStateOf(if (initial != null && initial.totalAmount > 0.0) MoneyAndDateUtils.formatEditableDecimal(initial.totalAmount) else "")
    }
    var account by remember { mutableStateOf(initial?.paymentAccount ?: "Bank") }
    var notes by remember { mutableStateOf(initial?.notes ?: "") }

    var hasClaim by remember { mutableStateOf(initial?.hasInsuranceClaim ?: false) }
    var insurerName by remember { mutableStateOf(initial?.insurerName ?: "") }
    var policyRefNo by remember { mutableStateOf(initial?.policyRefNo ?: "") }
    var claimId by remember { mutableStateOf(initial?.claimId ?: "") }
    var claimStatus by remember { mutableStateOf(initial?.claimStatus ?: "Draft") }
    var claimedText by remember {
        mutableStateOf(if (initial != null && initial.claimedAmount > 0.0) MoneyAndDateUtils.formatEditableDecimal(initial.claimedAmount) else "")
    }
    var settledText by remember {
        mutableStateOf(if (initial != null && initial.settledAmount > 0.0) MoneyAndDateUtils.formatEditableDecimal(initial.settledAmount) else "")
    }
    var settlementDate by remember { mutableStateOf(initial?.settlementDate ?: "") }
    var followUpDate by remember { mutableStateOf(initial?.followUpDate ?: "") }
    var reminderEnabled by remember { mutableStateOf(initial?.reminderEnabled ?: false) }

    var pendingAttachmentUri by remember { mutableStateOf<Uri?>(null) }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) pendingAttachmentUri = uri
    }
    val pdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) pendingAttachmentUri = uri
    }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        val file = pendingCameraFile
        if (success && file != null && file.exists()) {
            pendingAttachmentUri = Uri.fromFile(file)
        }
    }

    val totalAmtPreview = totalText.toDoubleOrNull() ?: 0.0
    val settledAmtPreview = settledText.toDoubleOrNull() ?: 0.0
    val oopPreview = (totalAmtPreview - settledAmtPreview).coerceAtLeast(0.0)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(if (initial == null) R.string.medical_add_btn else R.string.medical_edit_title),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = memberName,
                    onValueChange = { memberName = it },
                    label = { Text(stringResource(R.string.medical_field_member)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("medical_member_input")
                )
                if (knownMembers.isNotEmpty()) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        knownMembers.forEach { m ->
                            AssistChip(onClick = { memberName = m }, label = { Text(m, fontSize = 11.sp) })
                        }
                    }
                }
                Text(stringResource(R.string.medical_field_type), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MEDICAL_TYPES.forEach { t ->
                        FilterChip(
                            selected = billType == t,
                            onClick = { billType = t },
                            label = { Text(medicalTypeLabel(t), fontSize = 11.sp) }
                        )
                    }
                }
                OutlinedTextField(
                    value = clinic,
                    onValueChange = { clinic = it },
                    label = { Text(stringResource(R.string.medical_field_clinic)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                IsoDatePickerRow(
                    label = stringResource(R.string.medical_field_date),
                    isoDate = visitDate,
                    onClick = { showIsoDatePicker(context, visitDate) { visitDate = it } }
                )
                OutlinedTextField(
                    value = totalText,
                    onValueChange = { totalText = MoneyAndDateUtils.sanitizeDecimalInput(it) },
                    label = { Text(stringResource(R.string.medical_field_amount)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("medical_amount_input")
                )
                Text(stringResource(R.string.medical_field_account), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MEDICAL_ACCOUNTS.forEach { acc ->
                        FilterChip(selected = account == acc, onClick = { account = acc }, label = { Text(acc, fontSize = 11.sp) })
                    }
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(stringResource(R.string.medical_field_notes)) },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 2
                )

                // Attachment Picker Row (JPG / PNG / PDF / Camera)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.medical_attach_photo), fontSize = 11.sp)
                    }
                    OutlinedButton(
                        onClick = { pdfPicker.launch(arrayOf("application/pdf")) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.medical_attach_pdf), fontSize = 11.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            try {
                                val tmp = WarrantyVaultHelper.createTempCameraCaptureFile(context)
                                val uri = WarrantyVaultHelper.getFileProviderUri(context, tmp)
                                pendingCameraFile = tmp
                                cameraLauncher.launch(uri)
                            } catch (_: Throwable) {
                                Toast.makeText(context, context.getString(R.string.warranty_camera_unavailable), Toast.LENGTH_SHORT).show()
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.medical_attach_camera), fontSize = 11.sp)
                    }
                }
                if (pendingAttachmentUri != null || !initial?.localFileName.isNullOrBlank()) {
                    Text(
                        text = "📎 " + stringResource(R.string.medical_attached_badge),
                        fontSize = 11.sp,
                        color = Color(0xFF15803D),
                        fontWeight = FontWeight.SemiBold
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.medical_claim_toggle),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(checked = hasClaim, onCheckedChange = { hasClaim = it })
                }

                if (hasClaim) {
                    Text(
                        text = stringResource(R.string.medical_no_sensitive_hint),
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = insurerName,
                        onValueChange = { insurerName = it },
                        label = { Text(stringResource(R.string.medical_claim_insurer)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = policyRefNo,
                        onValueChange = { policyRefNo = it },
                        label = { Text(stringResource(R.string.medical_claim_policy_ref)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = claimId,
                        onValueChange = { claimId = it },
                        label = { Text(stringResource(R.string.medical_claim_id)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(stringResource(R.string.medical_claim_status), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        MEDICAL_CLAIM_STATUSES.forEach { st ->
                            FilterChip(
                                selected = claimStatus == st,
                                onClick = { claimStatus = st },
                                label = { Text(medicalStatusLabel(st), fontSize = 11.sp) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = claimedText,
                        onValueChange = { claimedText = MoneyAndDateUtils.sanitizeDecimalInput(it) },
                        label = { Text(stringResource(R.string.medical_claim_claimed)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = settledText,
                        onValueChange = { settledText = MoneyAndDateUtils.sanitizeDecimalInput(it) },
                        label = { Text(stringResource(R.string.medical_claim_settled)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = stringResource(R.string.medical_claim_oop_preview, formatInr(oopPreview)),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    IsoDatePickerRow(
                        label = stringResource(R.string.medical_claim_settlement_date),
                        isoDate = settlementDate.ifBlank { "—" },
                        onClick = { showIsoDatePicker(context, settlementDate.ifBlank { today }) { settlementDate = it } }
                    )
                    IsoDatePickerRow(
                        label = stringResource(R.string.medical_claim_followup_date),
                        isoDate = followUpDate.ifBlank { "—" },
                        onClick = { showIsoDatePicker(context, followUpDate.ifBlank { today }) { followUpDate = it } }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(stringResource(R.string.medical_claim_reminder), fontSize = 11.sp, modifier = Modifier.weight(1f))
                        Switch(checked = reminderEnabled, onCheckedChange = { reminderEnabled = it })
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanMember = memberName.trim()
                    val total = totalText.toDoubleOrNull() ?: 0.0
                    if (cleanMember.isBlank() || total <= 0.0) {
                        Toast.makeText(context, context.getString(R.string.medical_validation_error), Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    val item = MedicalBillItem(
                        id = initial?.id ?: "med_${UUID.randomUUID().toString().take(8)}",
                        memberName = cleanMember,
                        billType = billType,
                        clinicOrHospital = clinic.trim(),
                        visitDate = visitDate,
                        totalAmount = total,
                        paymentAccount = account,
                        notes = notes.trim(),
                        localFileName = initial?.localFileName ?: "",
                        mimeType = initial?.mimeType ?: "image/jpeg",
                        cloudUrl = initial?.cloudUrl ?: "",
                        hasInsuranceClaim = hasClaim,
                        insurerName = insurerName.trim(),
                        policyRefNo = policyRefNo.trim(),
                        claimId = claimId.trim(),
                        claimStatus = claimStatus,
                        claimedAmount = (claimedText.toDoubleOrNull() ?: if (hasClaim) total else 0.0).coerceAtLeast(0.0),
                        settledAmount = (settledText.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0),
                        settlementDate = settlementDate,
                        followUpDate = followUpDate,
                        reminderEnabled = hasClaim && reminderEnabled,
                        linkedTransactionId = initial?.linkedTransactionId ?: "",
                        timestamp = System.currentTimeMillis()
                    )
                    onSave(item, pendingAttachmentUri)
                },
                modifier = Modifier.testTag("medical_save_btn")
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
