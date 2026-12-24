package com.rahuldevmurari.expensepro.ui.screens

import android.app.DatePickerDialog
import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rahuldevmurari.expensepro.R
import com.rahuldevmurari.expensepro.data.model.InvestmentItem
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Image
import androidx.compose.ui.platform.testTag
import com.rahuldevmurari.expensepro.util.ImageCompressorUtil
import com.rahuldevmurari.expensepro.util.MoneyAndDateUtils
import com.rahuldevmurari.expensepro.util.OfflineMediaSyncWorker
import com.rahuldevmurari.expensepro.util.SmartFoldersHelper
import com.rahuldevmurari.expensepro.util.WarrantyVaultHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.Locale

internal fun showIsoDatePicker(
    context: Context,
    currentIso: String,
    onDateSelected: (String) -> Unit
) {
    val cal = WarrantyVaultHelper.parseIsoToCalendar(currentIso) ?: Calendar.getInstance()
    DatePickerDialog(
        context,
        { _, year, month, day ->
            onDateSelected(String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, day))
        },
        cal.get(Calendar.YEAR),
        cal.get(Calendar.MONTH),
        cal.get(Calendar.DAY_OF_MONTH)
    ).show()
}

@Composable
internal fun AddEditInvestmentDialog(
    initialItem: InvestmentItem?,
    onDismiss: () -> Unit,
    onSave: (InvestmentItem) -> Unit
) {
    val context = LocalContext.current
    val today = remember { WarrantyVaultHelper.todayIsoDate() }

    var name by remember { mutableStateOf(initialItem?.name ?: "") }
    var type by remember { mutableStateOf(initialItem?.type ?: SmartFoldersHelper.INV_TYPE_SIP) }
    var amountText by remember {
        mutableStateOf(
            if (initialItem != null && initialItem.principalAmount > 0.0) {
                initialItem.principalAmount.toBigDecimal().stripTrailingZeros().toPlainString()
            } else ""
        )
    }
    var frequency by remember { mutableStateOf(initialItem?.frequency ?: SmartFoldersHelper.defaultFrequencyForType(type)) }
    var startDate by remember { mutableStateOf(initialItem?.startDate ?: today) }
    var nextDueDate by remember {
        mutableStateOf(
            initialItem?.nextDueDate ?: SmartFoldersHelper.addMonthsToIso(today, 1)
        )
    }
    var maturityDate by remember {
        mutableStateOf(
            initialItem?.maturityDate ?: SmartFoldersHelper.addMonthsToIso(today, 36)
        )
    }
    var expectedReturnText by remember {
        mutableStateOf(
            (initialItem?.expectedReturnPercent ?: SmartFoldersHelper.defaultExpectedReturn(type)).toString()
        )
    }
    var policyOrFolio by remember { mutableStateOf(initialItem?.policyOrFolioNo ?: "") }
    var notes by remember { mutableStateOf(initialItem?.notes ?: "") }
    var maturityAutoCredit by remember { mutableStateOf(initialItem?.maturityAutoCredit ?: false) }
    var targetAccount by remember { mutableStateOf(initialItem?.targetAccount?.ifBlank { "Bank" } ?: "Bank") }
    var nomineeName by remember { mutableStateOf(initialItem?.nomineeName ?: "") }
    var nomineeRelation by remember { mutableStateOf(initialItem?.nomineeRelation ?: "") }
    var nomineePhone by remember { mutableStateOf(initialItem?.nomineePhone ?: "") }
    var localFileName by remember { mutableStateOf(initialItem?.localFileName ?: "") }
    var mimeType by remember { mutableStateOf(initialItem?.mimeType ?: "image/jpeg") }
    var isSavingAttachment by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val itemId = remember(initialItem) { initialItem?.id ?: "inv_${System.currentTimeMillis()}" }

    fun handleCertUri(uri: Uri?) {
        if (uri == null) return
        scope.launch {
            isSavingAttachment = true
            val res = withContext(Dispatchers.IO) {
                val saved = ImageCompressorUtil.saveImageOrPdfUri(
                    context = context,
                    sourceUri = uri,
                    module = OfflineMediaSyncWorker.MODULE_INVESTMENTS,
                    targetBaseName = "inv_cert_${itemId}_${System.currentTimeMillis()}"
                )
                if (saved != null && saved.sizeBytes > 950_000L) {
                    ImageCompressorUtil.deleteAttachmentFile(context, OfflineMediaSyncWorker.MODULE_INVESTMENTS, saved.fileName)
                    null to true
                } else {
                    saved to false
                }
            }
            isSavingAttachment = false
            val saved = res.first
            if (res.second) {
                Toast.makeText(context, context.getString(R.string.inv_cert_too_large), Toast.LENGTH_SHORT).show()
            } else if (saved != null) {
                localFileName = saved.fileName
                mimeType = saved.mimeType
            } else {
                Toast.makeText(context, context.getString(R.string.inv_cert_failed), Toast.LENGTH_SHORT).show()
            }
        }
    }
    val certPhotoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { handleCertUri(it) }
    val certPdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { handleCertUri(it) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(if (initialItem == null) R.string.inv_dialog_add_title else R.string.inv_dialog_edit_title),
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
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.inv_field_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = stringResource(R.string.inv_field_type),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SmartFoldersHelper.allInvestmentTypes.forEach { t ->
                        FilterChip(
                            selected = type == t,
                            onClick = {
                                type = t
                                if (initialItem == null) {
                                    frequency = SmartFoldersHelper.defaultFrequencyForType(t)
                                    expectedReturnText = SmartFoldersHelper.defaultExpectedReturn(t).toString()
                                    if (frequency == SmartFoldersHelper.FREQ_ONE_TIME) {
                                        nextDueDate = ""
                                    } else if (nextDueDate.isBlank()) {
                                        nextDueDate = SmartFoldersHelper.addMonthsToIso(
                                            startDate,
                                            SmartFoldersHelper.monthsPerPeriod(frequency).coerceAtLeast(1)
                                        )
                                    }
                                }
                            },
                            label = { Text(localizedInvestmentType(t), fontSize = 11.sp) }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = com.rahuldevmurari.expensepro.util.MoneyAndDateUtils.sanitizeDecimalInput(it) },
                        label = { Text(stringResource(R.string.inv_field_amount)) },
                        keyboardOptions = KeyboardOptions(
                            capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                            autoCorrectEnabled = false,
                            keyboardType = KeyboardType.Decimal,
                            imeAction = androidx.compose.ui.text.input.ImeAction.Next
                        ),
                        singleLine = true,
                        modifier = Modifier.weight(1.3f)
                    )
                    OutlinedTextField(
                        value = expectedReturnText,
                        onValueChange = { expectedReturnText = com.rahuldevmurari.expensepro.util.MoneyAndDateUtils.sanitizeDecimalInput(it) },
                        label = { Text(stringResource(R.string.inv_field_expected_return)) },
                        keyboardOptions = KeyboardOptions(
                            capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                            autoCorrectEnabled = false,
                            keyboardType = KeyboardType.Decimal,
                            imeAction = androidx.compose.ui.text.input.ImeAction.Done
                        ),
                        singleLine = true,
                        modifier = Modifier.weight(0.9f)
                    )
                }

                Text(
                    text = stringResource(R.string.inv_field_frequency),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SmartFoldersHelper.allFrequencies.forEach { f ->
                        FilterChip(
                            selected = frequency == f,
                            onClick = {
                                frequency = f
                                if (f == SmartFoldersHelper.FREQ_ONE_TIME) {
                                    nextDueDate = ""
                                } else if (nextDueDate.isBlank()) {
                                    nextDueDate = SmartFoldersHelper.addMonthsToIso(
                                        startDate,
                                        SmartFoldersHelper.monthsPerPeriod(f).coerceAtLeast(1)
                                    )
                                }
                            },
                            label = { Text(localizedFrequency(f), fontSize = 11.sp) }
                        )
                    }
                }

                IsoDatePickerRow(
                    label = stringResource(R.string.inv_field_start_date),
                    isoDate = startDate,
                    onClick = { showIsoDatePicker(context, startDate) { startDate = it } }
                )

                if (frequency != SmartFoldersHelper.FREQ_ONE_TIME) {
                    IsoDatePickerRow(
                        label = stringResource(R.string.inv_field_next_due),
                        isoDate = nextDueDate,
                        onClick = { showIsoDatePicker(context, nextDueDate.ifBlank { today }) { nextDueDate = it } }
                    )
                }

                IsoDatePickerRow(
                    label = stringResource(R.string.inv_field_maturity_date),
                    isoDate = maturityDate,
                    onClick = { showIsoDatePicker(context, maturityDate) { maturityDate = it } }
                )

                OutlinedTextField(
                    value = policyOrFolio,
                    onValueChange = { policyOrFolio = it },
                    label = { Text(stringResource(R.string.inv_field_folio)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(stringResource(R.string.inv_field_notes)) },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.inv_auto_credit_toggle), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text(stringResource(R.string.inv_auto_credit_hint), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = maturityAutoCredit,
                        onCheckedChange = { maturityAutoCredit = it },
                        modifier = Modifier.testTag("inv_auto_credit_switch")
                    )
                }
                if (maturityAutoCredit) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Bank", "Cash", "UPI").forEach { acct ->
                            FilterChip(
                                selected = targetAccount == acct,
                                onClick = { targetAccount = acct },
                                label = { Text(acct, fontSize = 11.sp) }
                            )
                        }
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text(stringResource(R.string.inv_nominee_header), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.inv_nominee_privacy_note), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(
                    value = nomineeName,
                    onValueChange = { nomineeName = it },
                    label = { Text(stringResource(R.string.inv_nominee_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = nomineeRelation,
                        onValueChange = { nomineeRelation = it },
                        label = { Text(stringResource(R.string.inv_nominee_relation)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = nomineePhone,
                        onValueChange = { nomineePhone = it.filter { c -> c.isDigit() || c == '+' }.take(15) },
                        label = { Text(stringResource(R.string.inv_nominee_phone)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text(stringResource(R.string.inv_cert_section), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { certPhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        enabled = !isSavingAttachment,
                        modifier = Modifier.weight(1f).testTag("inv_attach_photo_btn"),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.inv_cert_photo), fontSize = 11.sp)
                    }
                    OutlinedButton(
                        onClick = { certPdfPicker.launch(arrayOf("application/pdf")) },
                        enabled = !isSavingAttachment,
                        modifier = Modifier.weight(1f).testTag("inv_attach_pdf_btn"),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Default.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.inv_cert_pdf), fontSize = 11.sp)
                    }
                }
                if (localFileName.isNotBlank()) {
                    Text(
                        text = "✓ ${stringResource(R.string.inv_cert_attached)} ($localFileName)",
                        fontSize = 11.sp,
                        color = Color(0xFF059669)
                    )
                }
            }
        },
        confirmButton = {
            val amountVal = amountText.toDoubleOrNull() ?: 0.0
            val canSave = name.isNotBlank() && amountVal > 0.0 && maturityDate.isNotBlank() && !isSavingAttachment
            Button(
                enabled = canSave,
                onClick = {
                    val saved = InvestmentItem(
                        id = itemId,
                        name = name.trim(),
                        type = type,
                        principalAmount = amountVal,
                        frequency = frequency,
                        startDate = startDate,
                        nextDueDate = if (frequency == SmartFoldersHelper.FREQ_ONE_TIME) "" else nextDueDate,
                        maturityDate = maturityDate,
                        expectedReturnPercent = (expectedReturnText.toDoubleOrNull()
                            ?: SmartFoldersHelper.defaultExpectedReturn(type)).coerceIn(0.0, 100.0),
                        policyOrFolioNo = policyOrFolio.trim(),
                        manualCurrentValue = initialItem?.manualCurrentValue,
                        notes = notes.trim(),
                        timestamp = initialItem?.timestamp ?: System.currentTimeMillis(),
                        status = initialItem?.status ?: "Active",
                        totalInvested = initialItem?.totalInvested ?: 0.0,
                        maturityAutoCredit = maturityAutoCredit,
                        targetAccount = targetAccount,
                        maturedDate = initialItem?.maturedDate ?: "",
                        maturityTxId = initialItem?.maturityTxId ?: "",
                        nomineeName = nomineeName.trim(),
                        nomineeRelation = nomineeRelation.trim(),
                        nomineePhone = nomineePhone.trim(),
                        localFileName = localFileName,
                        mimeType = mimeType,
                        cloudUrl = if (localFileName == initialItem?.localFileName) initialItem?.cloudUrl ?: "" else ""
                    )
                    onSave(saved)
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F766E))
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
internal fun CreditInvestmentMaturityDialog(
    item: InvestmentItem,
    suggestedAmount: Double,
    onDismiss: () -> Unit,
    onConfirm: (amount: Double, dateIso: String, account: String) -> Unit
) {
    val context = LocalContext.current
    var amountText by remember(item) { mutableStateOf(MoneyAndDateUtils.formatEditableDecimal(suggestedAmount)) }
    var dateIso by remember { mutableStateOf(WarrantyVaultHelper.todayIsoDate()) }
    var account by remember(item) { mutableStateOf(item.targetAccount.ifBlank { "Bank" }) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.inv_maturity_dialog_title), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.inv_maturity_dialog_desc, item.name), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = MoneyAndDateUtils.sanitizeDecimalInput(it) },
                    label = { Text(stringResource(R.string.inv_maturity_amount_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                IsoDatePickerRow(
                    label = stringResource(R.string.inv_maturity_date_label),
                    isoDate = dateIso,
                    onClick = { showIsoDatePicker(context, dateIso) { dateIso = it } }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Bank", "Cash", "UPI").forEach { acct ->
                        FilterChip(
                            selected = account == acct,
                            onClick = { account = acct },
                            label = { Text(acct, fontSize = 11.sp) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            val amt = amountText.toDoubleOrNull() ?: 0.0
            Button(
                enabled = amt > 0.0,
                onClick = { onConfirm(amt, dateIso, account) },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                modifier = Modifier.testTag("inv_confirm_maturity_btn")
            ) {
                Text(stringResource(R.string.inv_btn_credit_maturity))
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
internal fun UpdateInvestmentValueDialog(
    item: InvestmentItem,
    onDismiss: () -> Unit,
    onSave: (Double?) -> Unit
) {
    var valueText by remember {
        mutableStateOf(
            item.manualCurrentValue?.toBigDecimal()?.stripTrailingZeros()?.toPlainString() ?: ""
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.inv_update_val_title), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(item.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                OutlinedTextField(
                    value = valueText,
                    onValueChange = { valueText = com.rahuldevmurari.expensepro.util.MoneyAndDateUtils.sanitizeDecimalInput(it) },
                    label = { Text(stringResource(R.string.inv_update_val_hint)) },
                    keyboardOptions = KeyboardOptions(
                        capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        keyboardType = KeyboardType.Decimal,
                        imeAction = androidx.compose.ui.text.input.ImeAction.Done
                    ),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = stringResource(R.string.inv_update_val_reset_hint),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (item.manualCurrentValue != null) {
                    TextButton(
                        onClick = { onSave(null) },
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Text(stringResource(R.string.inv_btn_clear_manual), color = Color(0xFFDC2626), fontSize = 12.sp)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val parsed = valueText.toDoubleOrNull()?.takeIf { it > 0.0 }
                    onSave(parsed)
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F766E))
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
internal fun MarkInvestmentPaidDialog(
    item: InvestmentItem,
    onDismiss: () -> Unit,
    onConfirm: (nextDueDate: String, nextMaturityDate: String, logInLedger: Boolean, amount: Double) -> Unit
) {
    val context = LocalContext.current
    val stepMonths = SmartFoldersHelper.monthsPerPeriod(item.frequency)
    val suggestedNextDue = remember(item) {
        if (stepMonths > 0) {
            SmartFoldersHelper.advanceDateToFutureByMonths(
                item.nextDueDate.ifBlank { WarrantyVaultHelper.todayIsoDate() },
                stepMonths
            )
        } else ""
    }
    val suggestedNextMat = remember(item) {
        if (stepMonths == 0) {
            SmartFoldersHelper.advanceDateToFutureByMonths(item.maturityDate, 12)
        } else item.maturityDate
    }

    var nextDue by remember { mutableStateOf(suggestedNextDue) }
    var nextMaturity by remember { mutableStateOf(suggestedNextMat) }
    var logInLedger by remember { mutableStateOf(true) }
    var amountText by remember {
        mutableStateOf(item.principalAmount.toBigDecimal().stripTrailingZeros().toPlainString())
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.inv_mark_paid_title), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.inv_mark_paid_desc, item.name),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (stepMonths > 0) {
                    IsoDatePickerRow(
                        label = stringResource(R.string.inv_mark_paid_next_due),
                        isoDate = nextDue,
                        onClick = { showIsoDatePicker(context, nextDue.ifBlank { WarrantyVaultHelper.todayIsoDate() }) { nextDue = it } }
                    )
                } else {
                    IsoDatePickerRow(
                        label = stringResource(R.string.inv_mark_paid_maturity),
                        isoDate = nextMaturity,
                        onClick = { showIsoDatePicker(context, nextMaturity) { nextMaturity = it } }
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Checkbox(checked = logInLedger, onCheckedChange = { logInLedger = it })
                    Text(
                        text = stringResource(R.string.inv_mark_paid_log_ledger),
                        fontSize = 13.sp
                    )
                }
                if (logInLedger) {
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = com.rahuldevmurari.expensepro.util.MoneyAndDateUtils.sanitizeDecimalInput(it) },
                        label = { Text(stringResource(R.string.inv_field_amount)) },
                        keyboardOptions = KeyboardOptions(
                            capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                            autoCorrectEnabled = false,
                            keyboardType = KeyboardType.Decimal,
                            imeAction = androidx.compose.ui.text.input.ImeAction.Done
                        ),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amountText.toDoubleOrNull() ?: item.principalAmount
                    onConfirm(nextDue, nextMaturity, logInLedger, amt)
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F766E))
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
internal fun IsoDatePickerRow(
    label: String,
    isoDate: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = if (isoDate.isNotBlank()) WarrantyVaultHelper.formatDisplayDate(isoDate)
                    else stringResource(R.string.cc_not_set),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Icon(
                imageVector = Icons.Default.CalendarMonth,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}
