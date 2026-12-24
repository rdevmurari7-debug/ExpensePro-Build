package com.rahuldevmurari.expensepro.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.rahuldevmurari.expensepro.R
import com.rahuldevmurari.expensepro.data.model.LoanCatalog
import com.rahuldevmurari.expensepro.data.model.UpcomingEntity
import com.rahuldevmurari.expensepro.util.MoneyAndDateUtils

@Composable
fun CustomUpcomingBillDialog(
    initialItem: UpcomingEntity? = null,
    onDismiss: () -> Unit,
    onSave: (item: UpcomingEntity, previousDueDate: String) -> Unit
) {
    val isEditing = initialItem != null
    val initialIsIncoming = initialItem?.let {
        it.direction.equals("Incoming", ignoreCase = true) || it.status.equals("Expected", ignoreCase = true)
    } ?: false

    var title by remember(initialItem) { mutableStateOf(initialItem?.desc.orEmpty()) }
    var direction by remember(initialItem) { mutableStateOf(if (initialIsIncoming) "Incoming" else "Payable") }
    var category by remember(initialItem) { mutableStateOf(initialItem?.category?.ifBlank { "Bill" } ?: "Bill") }
    var amountStr by remember(initialItem) {
        mutableStateOf(initialItem?.amount?.let { MoneyAndDateUtils.formatEditableDecimal(it, blankIfZero = true) }.orEmpty())
    }
    var dueDate by remember(initialItem) {
        mutableStateOf(initialItem?.dueDate?.ifBlank { MoneyAndDateUtils.todayIsoString() } ?: MoneyAndDateUtils.todayIsoString())
    }
    var account by remember(initialItem) { mutableStateOf(initialItem?.account?.ifBlank { "Bank" } ?: "Bank") }
    var frequency by remember(initialItem) { mutableStateOf(initialItem?.frequency?.ifBlank { "One-Time" } ?: "One-Time") }
    var reminderEnabled by remember(initialItem) { mutableStateOf(initialItem?.reminderEnabled ?: true) }
    var notes by remember(initialItem) { mutableStateOf(initialItem?.notes.orEmpty()) }

    var showCategoryMenu by remember { mutableStateOf(false) }
    var showAccountMenu by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 720.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(if (isEditing) R.string.upc_edit_bill_title else R.string.upc_add_bill_title),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = stringResource(R.string.upc_bill_form_subtitle),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.sub_cancel_btn))
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Direction Toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("Payable" to R.string.upc_dir_payable, "Incoming" to R.string.upc_dir_incoming).forEach { (key, resId) ->
                            val isSel = direction == key
                            val tint = if (key == "Incoming") Color(0xFF059669) else Color(0xFFDC2626)
                            FilterChip(
                                selected = isSel,
                                onClick = { direction = key },
                                label = {
                                    Text(
                                        text = stringResource(resId),
                                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = tint.copy(alpha = 0.14f),
                                    selectedLabelColor = tint
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("upc_dir_${key.lowercase()}")
                            )
                        }
                    }

                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it; validationError = null },
                        label = { Text(stringResource(R.string.upc_field_title)) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("upc_title_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = amountStr,
                            onValueChange = {
                                amountStr = MoneyAndDateUtils.sanitizeDecimalInput(it, 2)
                                validationError = null
                            },
                            label = { Text(stringResource(R.string.upc_field_amount), fontSize = 11.sp) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("upc_amount_input")
                        )
                        DatePickerField(
                            date = dueDate,
                            onDateChange = { dueDate = it },
                            label = stringResource(R.string.upc_field_due_date),
                            modifier = Modifier.weight(1.2f)
                        )
                    }

                    // Category & Account dropdowns
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(modifier = Modifier.weight(1f)) {
                            OutlinedTextField(
                                value = category,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text(stringResource(R.string.upc_field_category), fontSize = 11.sp) },
                                trailingIcon = { Icon(Icons.Default.ArrowDropDown, contentDescription = null) },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Box(modifier = Modifier.matchParentSize().clickable { showCategoryMenu = true })
                            DropdownMenu(
                                expanded = showCategoryMenu,
                                onDismissRequest = { showCategoryMenu = false }
                            ) {
                                LoanCatalog.UPCOMING_CATEGORIES.forEach { cat ->
                                    DropdownMenuItem(
                                        text = { Text(cat) },
                                        onClick = { category = cat; showCategoryMenu = false }
                                    )
                                }
                            }
                        }

                        Box(modifier = Modifier.weight(1f)) {
                            OutlinedTextField(
                                value = account,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text(stringResource(R.string.upc_field_account), fontSize = 11.sp) },
                                trailingIcon = { Icon(Icons.Default.ArrowDropDown, contentDescription = null) },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Box(modifier = Modifier.matchParentSize().clickable { showAccountMenu = true })
                            DropdownMenu(
                                expanded = showAccountMenu,
                                onDismissRequest = { showAccountMenu = false }
                            ) {
                                LoanCatalog.PAYMENT_ACCOUNTS.forEach { acc ->
                                    DropdownMenuItem(
                                        text = { Text(acc) },
                                        onClick = { account = acc; showAccountMenu = false }
                                    )
                                }
                            }
                        }
                    }

                    // Frequency Chips
                    Text(
                        text = stringResource(R.string.upc_field_frequency),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(LoanCatalog.UPCOMING_FREQUENCIES) { freq ->
                            FilterChip(
                                selected = frequency == freq,
                                onClick = { frequency = freq },
                                label = { Text(freq) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }

                    // Reminder Switch
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = stringResource(R.string.upc_field_reminder),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = stringResource(R.string.upc_reminder_hint),
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = reminderEnabled,
                                onCheckedChange = { reminderEnabled = it }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text(stringResource(R.string.loan_field_notes)) },
                        maxLines = 2,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (!validationError.isNullOrBlank()) {
                        Text(validationError.orEmpty(), color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Text(stringResource(R.string.sub_cancel_btn))
                    }
                    Button(
                        onClick = {
                            val amt = amountStr.toDoubleOrNull() ?: 0.0
                            if (title.isBlank() || amt <= 0.0 || dueDate.isBlank()) {
                                validationError = "Please enter title, amount, and due date."
                                return@Button
                            }
                            val prevDue = initialItem?.dueDate.orEmpty()
                            val entity = UpcomingEntity(
                                id = initialItem?.id ?: "up_${System.currentTimeMillis()}",
                                desc = title.trim(),
                                amount = amt,
                                dueDate = dueDate.trim(),
                                status = if (direction == "Incoming") "Expected" else "Pending",
                                category = category,
                                account = account,
                                frequency = frequency,
                                direction = direction,
                                notes = notes.trim(),
                                reminderEnabled = reminderEnabled
                            )
                            onSave(entity, prevDue)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1.3f)
                            .heightIn(min = 48.dp)
                            .testTag("upc_save_btn")
                    ) {
                        Text(
                            text = stringResource(if (isEditing) R.string.loan_update_btn else R.string.upc_save_btn),
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
