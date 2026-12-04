package com.rahuldevmurari.expensepro.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.rahuldevmurari.expensepro.R
import com.rahuldevmurari.expensepro.data.model.BillSplitEntity
import com.rahuldevmurari.expensepro.data.model.BillSplitParticipant
import com.rahuldevmurari.expensepro.ui.components.formatInr
import com.rahuldevmurari.expensepro.ui.viewmodel.ExpenseViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

private data class DraftParticipantRow(
    val id: Long,
    val name: String,
    val phone: String,
    val customAmountStr: String
)

@Composable
fun BillSplitScreen(viewModel: ExpenseViewModel) {
    val context = LocalContext.current
    val billSplits by viewModel.billSplits.collectAsState()
    val userName by viewModel.userName.collectAsState()

    var showEditorDialog by remember { mutableStateOf(false) }
    var editingSplit by remember { mutableStateOf<BillSplitEntity?>(null) }
    var deleteTarget by remember { mutableStateOf<BillSplitEntity?>(null) }

    BackHandler { viewModel.navigateTo("smart_folder") }

    val totalSplitVolume = remember(billSplits) { billSplits.sumOf { it.totalAmount } }
    val syncedToUdhaarCount = remember(billSplits) { billSplits.count { it.addedToUdhaar } }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("bill_split_screen"),
            contentPadding = PaddingValues(bottom = 92.dp)
        ) {
            item(key = "bs_header") {
                SubScreenHeader(
                    title = stringResource(R.string.bill_split_title),
                    subtitle = stringResource(R.string.bill_split_subtitle),
                    onBack = { viewModel.navigateTo("smart_folder") }
                )
            }

            item(key = "bs_summary") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, Color(0xFF2563EB).copy(alpha = 0.35f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = stringResource(R.string.bill_split_total_volume),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = formatInr(totalSplitVolume),
                                color = Color(0xFF2563EB),
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stringResource(R.string.bill_split_count_label, billSplits.size),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp
                            )
                        }
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.35f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = stringResource(R.string.bill_split_udhaar_synced),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "$syncedToUdhaarCount / ${billSplits.size}",
                                color = Color(0xFF10B981),
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = stringResource(R.string.bill_split_one_tap_note),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (billSplits.isEmpty()) {
                item(key = "bs_empty") {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF2563EB).copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.GroupAdd,
                                    contentDescription = stringResource(R.string.bill_split_title),
                                    tint = Color(0xFF2563EB),
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            Text(
                                text = stringResource(R.string.bill_split_empty_title),
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = stringResource(R.string.bill_split_empty_desc),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp
                            )
                            Button(
                                onClick = {
                                    editingSplit = null
                                    showEditorDialog = true
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("bill_split_empty_add_btn")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.bill_split_new_btn), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            } else {
                items(billSplits, key = { it.id }) { split ->
                    BillSplitItemCard(
                        split = split,
                        onEdit = {
                            editingSplit = split
                            showEditorDialog = true
                        },
                        onDelete = { deleteTarget = split },
                        onAddAllToUdhaar = {
                            val count = viewModel.addBillSplitToUdhaar(split)
                            val msg = if (count > 0) {
                                context.getString(R.string.bill_split_added_udhaar_toast, count)
                            } else {
                                context.getString(R.string.bill_split_no_other_participants)
                            }
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                    )
                }
            }
        }

        FloatingActionButton(
            onClick = {
                editingSplit = null
                showEditorDialog = true
            },
            containerColor = Color(0xFF2563EB),
            contentColor = Color.White,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
                .testTag("bill_split_fab")
        ) {
            Icon(Icons.Default.Add, contentDescription = stringResource(R.string.bill_split_new_btn))
        }
    }

    if (showEditorDialog) {
        BillSplitEditorDialog(
            existing = editingSplit,
            defaultPayer = userName.ifBlank { "Me" },
            onDismiss = {
                showEditorDialog = false
                editingSplit = null
            },
            onSave = { saved ->
                viewModel.saveBillSplit(saved)
                showEditorDialog = false
                editingSplit = null
                Toast.makeText(context, context.getString(R.string.bill_split_saved_toast), Toast.LENGTH_SHORT).show()
            }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(stringResource(R.string.bill_split_delete_title), fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.bill_split_delete_msg, target.title)) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteBillSplit(target.id)
                        deleteTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                ) {
                    Text(stringResource(R.string.action_delete), color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun BillSplitItemCard(
    split: BillSplitEntity,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onAddAllToUdhaar: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(
            1.dp,
            if (split.addedToUdhaar) Color(0xFF10B981).copy(alpha = 0.45f) else MaterialTheme.colorScheme.outline
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .testTag("bill_split_card_${split.id}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = split.title,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${split.date.ifBlank { "Today" }} • Paid by ${split.paidBy} • ${split.splitMode}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = formatInr(split.totalAmount),
                        color = Color(0xFF2563EB),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    if (split.addedToUdhaar) {
                        Surface(
                            color = Color(0xFF10B981).copy(alpha = 0.16f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.bill_split_added_badge),
                                color = Color(0xFF10B981),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                split.participants.forEach { p ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = if (p.phone.isNotBlank()) "${p.name} (${p.phone})" else p.name,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = formatInr(p.shareAmount),
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onAddAllToUdhaar,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (split.addedToUdhaar) Color(0xFF0F766E) else Color(0xFF10B981)
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("bill_split_add_udhaar_${split.id}")
                ) {
                    Icon(Icons.Default.Handshake, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (split.addedToUdhaar) {
                            stringResource(R.string.bill_split_add_udhaar_again)
                        } else {
                            stringResource(R.string.bill_split_add_all_udhaar)
                        },
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = onEdit,
                    modifier = Modifier.testTag("bill_split_edit_${split.id}")
                ) {
                    Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.action_edit), tint = Color(0xFF2563EB))
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("bill_split_delete_${split.id}")
                ) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = stringResource(R.string.action_delete), tint = Color(0xFFEF4444))
                }
            }
        }
    }
}

@Composable
private fun BillSplitEditorDialog(
    existing: BillSplitEntity?,
    defaultPayer: String,
    onDismiss: () -> Unit,
    onSave: (BillSplitEntity) -> Unit
) {
    val context = LocalContext.current
    val today = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    var title by remember { mutableStateOf(existing?.title ?: "") }
    var totalStr by remember { mutableStateOf(existing?.totalAmount?.let { if (it > 0) it.toString() else "" } ?: "") }
    var paidBy by remember { mutableStateOf(existing?.paidBy?.ifBlank { defaultPayer } ?: defaultPayer) }
    var dateStr by remember { mutableStateOf(existing?.date?.ifBlank { today } ?: today) }
    var splitMode by remember { mutableStateOf(existing?.splitMode?.ifBlank { "EQUAL" } ?: "EQUAL") }

    var nextRowId by remember { mutableLongStateOf(100L) }
    var rows by remember {
        mutableStateOf(
            if (existing != null && existing.participants.isNotEmpty()) {
                existing.participants.mapIndexed { idx, p ->
                    DraftParticipantRow(
                        id = idx.toLong() + 1L,
                        name = p.name,
                        phone = p.phone,
                        customAmountStr = if (p.shareAmount > 0.0) String.format(Locale.US, "%.2f", p.shareAmount) else ""
                    )
                }
            } else {
                listOf(
                    DraftParticipantRow(1L, defaultPayer, "", ""),
                    DraftParticipantRow(2L, "", "", "")
                )
            }
        )
    }

    val totalAmount = totalStr.toDoubleOrNull() ?: 0.0
    val validRowsCount = rows.count { it.name.isNotBlank() }.coerceAtLeast(1)
    val equalShare = if (totalAmount > 0.0) totalAmount / validRowsCount else 0.0
    val customSum = rows.sumOf { it.customAmountStr.toDoubleOrNull() ?: 0.0 }
    val customDiff = totalAmount - customSum

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 680.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (existing == null) stringResource(R.string.bill_split_new_btn) else stringResource(R.string.bill_split_edit_title),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_cancel))
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.bill_split_field_title)) },
                    placeholder = { Text("Goa Trip Dinner, Office Lunch...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = totalStr,
                        onValueChange = { totalStr = com.rahuldevmurari.expensepro.util.MoneyAndDateUtils.sanitizeDecimalInput(it) },
                        label = { Text(stringResource(R.string.bill_split_field_total)) },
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
                        value = dateStr,
                        onValueChange = { dateStr = it },
                        label = { Text(stringResource(R.string.bill_split_field_date)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = paidBy,
                    onValueChange = { paidBy = it },
                    label = { Text(stringResource(R.string.bill_split_field_paid_by)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = splitMode == "EQUAL",
                        onClick = { splitMode = "EQUAL" },
                        label = { Text(stringResource(R.string.bill_split_mode_equal), fontWeight = FontWeight.Bold) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = splitMode == "CUSTOM",
                        onClick = { splitMode = "CUSTOM" },
                        label = { Text(stringResource(R.string.bill_split_mode_custom), fontWeight = FontWeight.Bold) },
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.bill_split_participants_label, rows.size),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    TextButton(
                        onClick = {
                            nextRowId += 1
                            rows = rows + DraftParticipantRow(nextRowId, "", "", "")
                        },
                        modifier = Modifier.testTag("bill_split_add_person_btn")
                    ) {
                        Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.bill_split_add_person), fontWeight = FontWeight.Bold)
                    }
                }

                rows.forEachIndexed { index, row ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OutlinedTextField(
                                    value = row.name,
                                    onValueChange = { v ->
                                        rows = rows.map { if (it.id == row.id) it.copy(name = v) else it }
                                    },
                                    label = { Text("Person ${index + 1}") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                if (rows.size > 2) {
                                    IconButton(onClick = { rows = rows.filterNot { it.id == row.id } }) {
                                        Icon(Icons.Default.RemoveCircleOutline, contentDescription = "Remove", tint = Color(0xFFEF4444))
                                    }
                                }
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = row.phone,
                                    onValueChange = { v ->
                                        rows = rows.map { if (it.id == row.id) it.copy(phone = v.filter { ch -> ch.isDigit() || ch == '+' }.take(15)) else it }
                                    },
                                    label = { Text("Phone (Optional)") },
                                    keyboardOptions = KeyboardOptions(
                                        capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                                        autoCorrectEnabled = false,
                                        keyboardType = KeyboardType.Phone,
                                        imeAction = androidx.compose.ui.text.input.ImeAction.Next
                                    ),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                if (splitMode == "CUSTOM") {
                                    OutlinedTextField(
                                        value = row.customAmountStr,
                                        onValueChange = { v ->
                                            val clean = com.rahuldevmurari.expensepro.util.MoneyAndDateUtils.sanitizeDecimalInput(v)
                                            rows = rows.map { if (it.id == row.id) it.copy(customAmountStr = clean) else it }
                                        },
                                        label = { Text("Share (₹)") },
                                        keyboardOptions = KeyboardOptions(
                                            capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                                            autoCorrectEnabled = false,
                                            keyboardType = KeyboardType.Decimal,
                                            imeAction = androidx.compose.ui.text.input.ImeAction.Done
                                        ),
                                        singleLine = true,
                                        modifier = Modifier.weight(0.9f)
                                    )
                                } else {
                                    Surface(
                                        color = Color(0xFF2563EB).copy(alpha = 0.12f),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text(
                                            text = if (row.name.isNotBlank()) formatInr(equalShare) else "₹0",
                                            color = Color(0xFF2563EB),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (splitMode == "CUSTOM" && totalAmount > 0.0 && abs(customDiff) > 0.5) {
                    Surface(
                        color = Color(0xFFF59E0B).copy(alpha = 0.14f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (customDiff > 0) {
                                "Remaining to allocate: ${formatInr(customDiff)}"
                            } else {
                                "Exceeded total by: ${formatInr(abs(customDiff))}"
                            },
                            color = Color(0xFFD97706),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                Button(
                    onClick = {
                        if (title.isBlank() || totalAmount <= 0.0) {
                            Toast.makeText(context, context.getString(R.string.bill_split_validation_err), Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        val cleaned = rows.filter { it.name.isNotBlank() }
                        if (cleaned.isEmpty()) {
                            Toast.makeText(context, context.getString(R.string.bill_split_validation_err), Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        val perPerson = totalAmount / cleaned.size
                        val participants = cleaned.map { r ->
                            val share = if (splitMode == "CUSTOM") {
                                (r.customAmountStr.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
                            } else {
                                perPerson
                            }
                            BillSplitParticipant(
                                name = r.name.trim(),
                                phone = r.phone.trim(),
                                shareAmount = share
                            )
                        }
                        val entity = BillSplitEntity(
                            id = existing?.id ?: "bs_${System.currentTimeMillis()}",
                            title = title.trim(),
                            totalAmount = totalAmount,
                            paidBy = paidBy.trim().ifBlank { defaultPayer },
                            splitMode = splitMode,
                            participants = participants,
                            date = dateStr.trim().ifBlank { today },
                            addedToUdhaar = existing?.addedToUdhaar ?: false,
                            timestamp = existing?.timestamp ?: System.currentTimeMillis()
                        )
                        onSave(entity)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("bill_split_save_btn")
                ) {
                    Text(stringResource(R.string.action_save), color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
