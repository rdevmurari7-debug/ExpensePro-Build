package com.rahuldevmurari.expensepro.ui.screens

import android.content.Context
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
import com.rahuldevmurari.expensepro.data.model.RefundWatchlistItem
import com.rahuldevmurari.expensepro.data.model.TransactionEntity
import com.rahuldevmurari.expensepro.ui.components.formatInr
import com.rahuldevmurari.expensepro.ui.viewmodel.ExpenseViewModel
import com.rahuldevmurari.expensepro.util.ExpenseWorkScheduler
import com.rahuldevmurari.expensepro.util.ImageCompressorUtil
import com.rahuldevmurari.expensepro.util.MoneyAndDateUtils
import com.rahuldevmurari.expensepro.util.OfflineMediaSyncWorker
import com.rahuldevmurari.expensepro.util.WarrantyVaultHelper
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

private const val REFUND_ALARM_MODULE = "refund_watchlist"
private val REFUND_TYPES = listOf("Order Return", "Ticket Cancel", "Security Deposit", "Other Refund")
private val REFUND_ACCOUNTS = listOf("Bank", "Cash", "UPI / Wallet", "Credit Card")

@Composable
fun RefundWatchlistScreen(viewModel: ExpenseViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val items by viewModel.refundWatchlist.collectAsState()

    var filterStatus by remember { mutableStateOf("ALL") }
    var showAddEdit by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<RefundWatchlistItem?>(null) }
    var receivingItem by remember { mutableStateOf<RefundWatchlistItem?>(null) }
    var deletingItem by remember { mutableStateOf<RefundWatchlistItem?>(null) }

    BackHandler { viewModel.navigateTo("smart_folder") }

    val pendingTotal = remember(items) {
        items.filter { it.status == "Pending" || it.status == "Disputed / Rejected" }.sumOf { it.amount }
    }
    val overdueCount = remember(items) {
        items.count {
            it.status == "Pending" && it.expectedRefundDate.isNotBlank() &&
                WarrantyVaultHelper.daysUntilExpiry(it.expectedRefundDate) < 0L
        }
    }
    val receivedTotal = remember(items) {
        items.filter { it.status == "Received" }.sumOf { if (it.receivedAmount > 0.0) it.receivedAmount else it.amount }
    }

    val filteredItems = remember(items, filterStatus) {
        when (filterStatus) {
            "Pending" -> items.filter { it.status == "Pending" }
            "Received" -> items.filter { it.status == "Received" }
            "Disputed" -> items.filter { it.status == "Disputed / Rejected" }
            else -> items
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("refund_watchlist_screen"),
        contentPadding = PaddingValues(bottom = 28.dp)
    ) {
        item(key = "rf_header") {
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
                            .background(MaterialTheme.colorScheme.surface)
                            .testTag("refund_back_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.refund_title),
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.refund_subtitle),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Button(
                    onClick = {
                        editingItem = null
                        showAddEdit = true
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                    modifier = Modifier.testTag("refund_add_btn")
                ) {
                    Text(stringResource(R.string.refund_add_new), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }

        // Top Summary Card
        item(key = "rf_summary") {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                shape = RoundedCornerShape(20.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.linearGradient(listOf(Color(0xFF0369A1), Color(0xFF0EA5E9))))
                        .padding(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(stringResource(R.string.refund_summary_pending), color = Color.White.copy(alpha = 0.85f), fontSize = 11.sp)
                            Text(formatInr(pendingTotal), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(stringResource(R.string.refund_summary_overdue), color = Color.White.copy(alpha = 0.85f), fontSize = 11.sp)
                            Text(
                                text = overdueCount.toString(),
                                color = if (overdueCount > 0) Color(0xFFFDE047) else Color.White,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(stringResource(R.string.refund_summary_received), color = Color.White.copy(alpha = 0.85f), fontSize = 11.sp)
                            Text(formatInr(receivedTotal), color = Color(0xFFBBF7D0), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Filter Chips
        item(key = "rf_filters") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    "ALL" to R.string.refund_filter_all,
                    "Pending" to R.string.refund_filter_pending,
                    "Received" to R.string.refund_filter_received,
                    "Disputed" to R.string.refund_filter_disputed
                ).forEach { (key, labelRes) ->
                    FilterChip(
                        selected = filterStatus == key,
                        onClick = { filterStatus = key },
                        label = { Text(stringResource(labelRes), fontSize = 12.sp) },
                        modifier = Modifier.testTag("refund_filter_$key")
                    )
                }
            }
        }

        if (filteredItems.isEmpty()) {
            item(key = "rf_empty") {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(40.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.refund_empty),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp
                    )
                }
            }
        } else {
            items(filteredItems, key = { it.id }) { item ->
                RefundWatchlistCard(
                    item = item,
                    onMarkReceived = { receivingItem = item },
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
        AddEditRefundDialog(
            initial = editingItem,
            onDismiss = { showAddEdit = false },
            onSave = { draft, proofUri ->
                scope.launch {
                    var localFileName = draft.localImageFileName
                    var localFile: File? = null
                    if (proofUri != null) {
                        val compressed = ImageCompressorUtil.compressAndSaveImageUri(
                            context = context,
                            sourceUri = proofUri,
                            module = OfflineMediaSyncWorker.MODULE_REFUNDS,
                            targetBaseName = "ref_${draft.id}"
                        )
                        compressed?.let { res ->
                            localFileName = res.fileName
                            localFile = res.file
                        }
                    }
                    val finalItem = draft.copy(localImageFileName = localFileName)
                    viewModel.saveRefundWatchlistItem(finalItem)
                    localFile?.let { f ->
                        OfflineMediaSyncWorker.enqueueMediaUpload(
                            context = context,
                            module = OfflineMediaSyncWorker.MODULE_REFUNDS,
                            itemId = finalItem.id,
                            localFile = f,
                            mimeType = "image/jpeg"
                        )
                    }
                    scheduleOrCancelRefundReminder(context, finalItem)
                    showAddEdit = false
                    Toast.makeText(context, context.getString(R.string.sf_action_save), Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    receivingItem?.let { target ->
        MarkRefundReceivedDialog(
            item = target,
            onDismiss = { receivingItem = null },
            onConfirm = { actualAmt, receivedDate, account ->
                val txId = "tx_ref_${UUID.randomUUID().toString().take(8)}"
                val safeReceivedDate = MoneyAndDateUtils.clampToTodayIso(receivedDate)
                val creditTx = TransactionEntity(
                    id = txId,
                    amount = actualAmt,
                    type = "Income",
                    category = "↩️ Refund",
                    note = "${target.title}${if (target.platformOrMerchant.isNotBlank()) " (${target.platformOrMerchant})" else ""}",
                    account = account,
                    date = safeReceivedDate,
                    remarks = listOfNotNull(
                        target.refundType,
                        target.orderOrRefNo.takeIf { it.isNotBlank() }?.let { "Ref: $it" }
                    ).joinToString(" • "),
                    timestamp = System.currentTimeMillis()
                )
                viewModel.addTransaction(creditTx)
                val updated = target.copy(
                    status = "Received",
                    receivedAmount = actualAmt,
                    receivedDate = safeReceivedDate,
                    targetAccount = account,
                    linkedTransactionId = txId
                )
                viewModel.saveRefundWatchlistItem(updated)
                cancelRefundReminders(context, target.id)
                receivingItem = null
                Toast.makeText(context, context.getString(R.string.refund_received_toast), Toast.LENGTH_SHORT).show()
            }
        )
    }

    deletingItem?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingItem = null },
            title = { Text(stringResource(R.string.refund_delete_title), fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.refund_delete_body, target.title)) },
            confirmButton = {
                Button(
                    onClick = {
                        cancelRefundReminders(context, target.id)
                        viewModel.deleteRefundWatchlistItem(target.id)
                        deletingItem = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                ) { Text(stringResource(R.string.sf_action_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { deletingItem = null }) { Text(stringResource(R.string.sf_action_cancel)) }
            }
        )
    }
}

@Composable
private fun RefundWatchlistCard(
    item: RefundWatchlistItem,
    onMarkReceived: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val isReceived = item.status == "Received"
    val isDisputed = item.status == "Disputed / Rejected"
    val daysLeft = if (item.expectedRefundDate.isNotBlank()) WarrantyVaultHelper.daysUntilExpiry(item.expectedRefundDate) else 999L
    val isOverdue = !isReceived && item.expectedRefundDate.isNotBlank() && daysLeft < 0L

    val statusColor = when {
        isReceived -> Color(0xFF059669)
        isDisputed -> Color(0xFFDC2626)
        isOverdue -> Color(0xFFEA580C)
        else -> Color(0xFF0284C7)
    }
    val statusBadge = when {
        isReceived -> stringResource(R.string.refund_filter_received)
        isDisputed -> item.status
        item.expectedRefundDate.isBlank() -> item.status
        daysLeft < 0L -> stringResource(R.string.refund_overdue_badge, abs(daysLeft).toInt())
        daysLeft == 0L -> stringResource(R.string.refund_due_today_badge)
        else -> stringResource(R.string.refund_due_in_badge, daysLeft.toInt())
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .testTag("refund_item_${item.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.35f))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = item.title,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = listOfNotNull(
                            item.platformOrMerchant.takeIf { it.isNotBlank() },
                            item.refundType,
                            item.targetAccount
                        ).joinToString(" • "),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = formatInr(if (isReceived && item.receivedAmount > 0.0) item.receivedAmount else item.amount),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = statusColor
                    )
                    Surface(
                        color = statusColor.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = statusBadge,
                            color = statusColor,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            if (item.expectedRefundDate.isNotBlank() || item.orderOrRefNo.isNotBlank() || item.localImageFileName.isNotBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (item.expectedRefundDate.isNotBlank()) {
                        Text(
                            text = "Exp: ${WarrantyVaultHelper.formatDisplayDate(item.expectedRefundDate)}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (item.orderOrRefNo.isNotBlank()) {
                        Text(
                            text = "#${item.orderOrRefNo}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                    if (item.localImageFileName.isNotBlank() || item.cloudUrl.isNotBlank()) {
                        Icon(Icons.Default.AttachFile, contentDescription = "Proof", tint = Color(0xFF0284C7), modifier = Modifier.size(14.dp))
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!isReceived) {
                    Button(
                        onClick = onMarkReceived,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("refund_mark_received_${item.id}")
                    ) {
                        Icon(Icons.Default.CheckCircle, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(stringResource(R.string.refund_mark_received), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                } else {
                    Text(
                        text = if (item.receivedDate.isNotBlank()) "Credited ${WarrantyVaultHelper.formatDisplayDate(item.receivedDate)}" else "Credited",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF059669)
                    )
                }

                Row {
                    IconButton(onClick = onEdit, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.sf_action_edit), modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = stringResource(R.string.sf_action_delete), tint = Color(0xFFDC2626), modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun AddEditRefundDialog(
    initial: RefundWatchlistItem?,
    onDismiss: () -> Unit,
    onSave: (RefundWatchlistItem, Uri?) -> Unit
) {
    val context = LocalContext.current
    val today = remember { WarrantyVaultHelper.todayIsoDate() }

    var title by remember { mutableStateOf(initial?.title ?: "") }
    var platform by remember { mutableStateOf(initial?.platformOrMerchant ?: "") }
    var refundType by remember { mutableStateOf(initial?.refundType ?: REFUND_TYPES.first()) }
    var amountText by remember {
        mutableStateOf(if (initial != null && initial.amount > 0.0) MoneyAndDateUtils.formatEditableDecimal(initial.amount) else "")
    }
    var initiatedDate by remember { mutableStateOf(initial?.initiatedDate?.ifBlank { today } ?: today) }
    var expectedDate by remember { mutableStateOf(initial?.expectedRefundDate?.ifBlank { addDaysIso(today, 7) } ?: addDaysIso(today, 7)) }
    var orderRef by remember { mutableStateOf(initial?.orderOrRefNo ?: "") }
    var targetAccount by remember { mutableStateOf(initial?.targetAccount ?: "Bank") }
    var status by remember { mutableStateOf(initial?.status ?: "Pending") }
    var notes by remember { mutableStateOf(initial?.notes ?: "") }
    var reminderEnabled by remember { mutableStateOf(initial?.reminderEnabled ?: true) }
    var selectedProofUri by remember { mutableStateOf<Uri?>(null) }

    val proofPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) selectedProofUri = uri
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(if (initial == null) R.string.refund_title else R.string.refund_edit_title),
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
                    label = { Text(stringResource(R.string.refund_field_title)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = platform,
                    onValueChange = { platform = it },
                    label = { Text(stringResource(R.string.refund_field_platform)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(stringResource(R.string.refund_field_type), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    REFUND_TYPES.forEach { t ->
                        FilterChip(selected = refundType == t, onClick = { refundType = t }, label = { Text(t, fontSize = 11.sp) })
                    }
                }
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = MoneyAndDateUtils.sanitizeDecimalInput(it) },
                    label = { Text(stringResource(R.string.refund_field_amount)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                IsoDatePickerRow(
                    label = stringResource(R.string.refund_field_initiated),
                    isoDate = initiatedDate,
                    onClick = { showIsoDatePicker(context, initiatedDate) { initiatedDate = it } }
                )
                IsoDatePickerRow(
                    label = stringResource(R.string.refund_field_expected),
                    isoDate = expectedDate,
                    onClick = { showIsoDatePicker(context, expectedDate) { expectedDate = it } }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssistChip(
                        onClick = { expectedDate = addDaysIso(initiatedDate, 7) },
                        label = { Text(stringResource(R.string.refund_preset_7d), fontSize = 11.sp) }
                    )
                    AssistChip(
                        onClick = { expectedDate = addDaysIso(initiatedDate, 14) },
                        label = { Text(stringResource(R.string.refund_preset_14d), fontSize = 11.sp) }
                    )
                }
                OutlinedTextField(
                    value = orderRef,
                    onValueChange = { orderRef = it },
                    label = { Text(stringResource(R.string.refund_field_order_ref)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(stringResource(R.string.refund_field_account), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    REFUND_ACCOUNTS.forEach { acc ->
                        FilterChip(selected = targetAccount == acc, onClick = { targetAccount = acc }, label = { Text(acc, fontSize = 11.sp) })
                    }
                }
                Text(stringResource(R.string.refund_field_status), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("Pending", "Received", "Disputed / Rejected").forEach { st ->
                        FilterChip(selected = status == st, onClick = { status = st }, label = { Text(st, fontSize = 11.sp) })
                    }
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(stringResource(R.string.refund_field_notes)) },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.refund_field_reminder), fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Switch(checked = reminderEnabled, onCheckedChange = { reminderEnabled = it })
                }
                OutlinedButton(
                    onClick = { proofPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.AttachFile, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (selectedProofUri != null || !initial?.localImageFileName.isNullOrBlank()) {
                            stringResource(R.string.refund_proof_attached)
                        } else stringResource(R.string.refund_attach_proof),
                        fontSize = 12.sp
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = title.isNotBlank() && (amountText.toDoubleOrNull() ?: 0.0) > 0.0,
                onClick = {
                    val item = RefundWatchlistItem(
                        id = initial?.id ?: "ref_${System.currentTimeMillis()}",
                        title = title.trim(),
                        platformOrMerchant = platform.trim(),
                        refundType = refundType,
                        amount = amountText.toDoubleOrNull() ?: 0.0,
                        initiatedDate = initiatedDate,
                        expectedRefundDate = expectedDate,
                        orderOrRefNo = orderRef.trim(),
                        targetAccount = targetAccount,
                        status = status,
                        receivedAmount = initial?.receivedAmount ?: 0.0,
                        receivedDate = initial?.receivedDate ?: "",
                        linkedTransactionId = initial?.linkedTransactionId ?: "",
                        notes = notes.trim(),
                        localImageFileName = initial?.localImageFileName ?: "",
                        cloudUrl = initial?.cloudUrl ?: "",
                        reminderEnabled = reminderEnabled,
                        timestamp = initial?.timestamp ?: System.currentTimeMillis()
                    )
                    onSave(item, selectedProofUri)
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
            ) { Text(stringResource(R.string.sf_action_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.sf_action_cancel)) }
        }
    )
}

@Composable
private fun MarkRefundReceivedDialog(
    item: RefundWatchlistItem,
    onDismiss: () -> Unit,
    onConfirm: (actualAmount: Double, receivedDate: String, account: String) -> Unit
) {
    val context = LocalContext.current
    var amountText by remember { mutableStateOf(MoneyAndDateUtils.formatEditableDecimal(item.amount)) }
    var receivedDate by remember { mutableStateOf(WarrantyVaultHelper.todayIsoDate()) }
    var account by remember { mutableStateOf(item.targetAccount.ifBlank { "Bank" }) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.refund_mark_received_title), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(item.title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = MoneyAndDateUtils.sanitizeDecimalInput(it) },
                    label = { Text(stringResource(R.string.refund_actual_received)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                IsoDatePickerRow(
                    label = stringResource(R.string.refund_received_date),
                    isoDate = receivedDate,
                    onClick = { showIsoDatePicker(context, receivedDate) { receivedDate = it } }
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    REFUND_ACCOUNTS.forEach { acc ->
                        FilterChip(selected = account == acc, onClick = { account = acc }, label = { Text(acc, fontSize = 11.sp) })
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = (amountText.toDoubleOrNull() ?: 0.0) > 0.0,
                onClick = { onConfirm(amountText.toDoubleOrNull() ?: item.amount, receivedDate, account) },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669))
            ) { Text(stringResource(R.string.refund_mark_received)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.sf_action_cancel)) }
        }
    )
}

private fun addDaysIso(iso: String, days: Int): String {
    return try {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val cal = Calendar.getInstance()
        cal.time = sdf.parse(iso) ?: return iso
        cal.add(Calendar.DAY_OF_MONTH, days)
        sdf.format(cal.time)
    } catch (_: Exception) {
        iso
    }
}

private fun scheduleOrCancelRefundReminder(context: Context, item: RefundWatchlistItem) {
    cancelRefundReminders(context, item.id)
    if (!item.reminderEnabled || item.status != "Pending" || item.expectedRefundDate.isBlank()) return
    try {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val dueDate = sdf.parse(item.expectedRefundDate) ?: return
        val cal = Calendar.getInstance().apply {
            time = dueDate
            set(Calendar.HOUR_OF_DAY, 10)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
        }
        ExpenseWorkScheduler.scheduleExactAlarm(
            context = context,
            triggerAtMs = cal.timeInMillis,
            module = REFUND_ALARM_MODULE,
            itemId = item.id,
            offsetDay = 0,
            title = "Refund Due: ${item.title}",
            subText = "Expected ${formatInr(item.amount)} from ${item.platformOrMerchant.ifBlank { item.refundType }}",
            targetDate = item.expectedRefundDate,
            amount = item.amount
        )
    } catch (_: Exception) {
    }
}

private fun cancelRefundReminders(context: Context, itemId: String) {
    ExpenseWorkScheduler.cancelExactAlarm(context, REFUND_ALARM_MODULE, itemId, 0)
}
