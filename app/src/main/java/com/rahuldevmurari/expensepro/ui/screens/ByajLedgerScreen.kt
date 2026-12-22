package com.rahuldevmurari.expensepro.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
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
import com.rahuldevmurari.expensepro.data.model.ByajEntry
import com.rahuldevmurari.expensepro.data.model.ByajPayment
import com.rahuldevmurari.expensepro.ui.components.formatInr
import com.rahuldevmurari.expensepro.ui.viewmodel.ExpenseViewModel
import com.rahuldevmurari.expensepro.util.ByajCalculator
import com.rahuldevmurari.expensepro.util.ExpenseWorkScheduler
import com.rahuldevmurari.expensepro.util.MoneyAndDateUtils
import com.rahuldevmurari.expensepro.util.WarrantyVaultHelper
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.UUID

private const val BYAJ_ALARM_MODULE = "byaj_ledger"

@Composable
fun ByajLedgerScreen(viewModel: ExpenseViewModel) {
    BackHandler { viewModel.navigateTo("smart_folder") }
    Column(modifier = Modifier.fillMaxSize().testTag("byaj_ledger_screen")) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            IconButton(
                onClick = { viewModel.navigateTo("smart_folder") },
                modifier = Modifier.size(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surface)
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
            }
            Column {
                Text(stringResource(R.string.byaj_title), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.byaj_subtitle), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        ByajLedgerContent(viewModel = viewModel, modifier = Modifier.weight(1f))
    }
}

@Composable
fun ByajLedgerContent(viewModel: ExpenseViewModel, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val entries by viewModel.byajEntries.collectAsState()
    val today = remember { WarrantyVaultHelper.todayIsoDate() }

    var showAddEdit by remember { mutableStateOf(false) }
    var editingEntry by remember { mutableStateOf<ByajEntry?>(null) }
    var payingEntry by remember { mutableStateOf<ByajEntry?>(null) }
    var deletingEntry by remember { mutableStateOf<ByajEntry?>(null) }

    val givenTotal = remember(entries, today) {
        entries.filter { it.direction == "GIVEN" }.sumOf { ByajCalculator.calculate(it, today).totalDueToday }
    }
    val takenTotal = remember(entries, today) {
        entries.filter { it.direction == "TAKEN" }.sumOf { ByajCalculator.calculate(it, today).totalDueToday }
    }

    Box(modifier = modifier.fillMaxWidth()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 84.dp)
        ) {
            item(key = "byaj_summary") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        color = Color(0xFF059669).copy(alpha = 0.12f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(stringResource(R.string.byaj_dir_given), fontSize = 11.sp, color = Color(0xFF047857), fontWeight = FontWeight.SemiBold)
                            Text(formatInr(givenTotal), fontSize = 16.sp, color = Color(0xFF059669), fontWeight = FontWeight.ExtraBold)
                        }
                    }
                    Surface(
                        color = Color(0xFFDC2626).copy(alpha = 0.12f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(stringResource(R.string.byaj_dir_taken), fontSize = 11.sp, color = Color(0xFFB91C1C), fontWeight = FontWeight.SemiBold)
                            Text(formatInr(takenTotal), fontSize = 16.sp, color = Color(0xFFDC2626), fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
            }

            if (entries.isEmpty()) {
                item(key = "byaj_empty") {
                    Box(modifier = Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                        Text(stringResource(R.string.byaj_empty), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                    }
                }
            } else {
                items(entries, key = { it.id }) { entry ->
                    val calc = remember(entry, today) { ByajCalculator.calculate(entry, today) }
                    ByajEntryCard(
                        entry = entry,
                        calc = calc,
                        onAddPayment = { payingEntry = entry },
                        onDeletePayment = { payId ->
                            val updated = entry.copy(payments = entry.payments.filterNot { it.paymentId == payId })
                            viewModel.saveByajEntry(updated)
                        },
                        onShareWhatsApp = {
                            val msg = ByajCalculator.buildWhatsAppStatement(entry, calc, today)
                            val phoneDigits = entry.phone.filter { it.isDigit() }
                            val waUri = if (phoneDigits.length >= 10) {
                                val normalized = if (phoneDigits.length == 10) "91$phoneDigits" else phoneDigits
                                Uri.parse("https://wa.me/$normalized?text=${Uri.encode(msg)}")
                            } else {
                                Uri.parse("https://wa.me/?text=${Uri.encode(msg)}")
                            }
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, waUri))
                            }.onFailure {
                                val share = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, msg)
                                }
                                context.startActivity(Intent.createChooser(share, "Share Statement"))
                            }
                        },
                        onExportPdf = {
                            val res = ByajCalculator.exportStatementPdf(context, entry, calc, today)
                            if (res.isSuccess) {
                                Toast.makeText(context, context.getString(R.string.byaj_pdf_saved), Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, context.getString(R.string.byaj_pdf_failed), Toast.LENGTH_SHORT).show()
                            }
                        },
                        onEdit = {
                            editingEntry = entry
                            showAddEdit = true
                        },
                        onDelete = { deletingEntry = entry }
                    )
                }
            }
        }

        ExtendedFloatingActionButton(
            onClick = {
                editingEntry = null
                showAddEdit = true
            },
            containerColor = Color(0xFF7C3AED),
            contentColor = Color.White,
            icon = { Icon(Icons.Default.Add, null) },
            text = { Text(stringResource(R.string.byaj_add_new), fontWeight = FontWeight.Bold) },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("byaj_add_fab")
        )
    }

    if (showAddEdit) {
        AddEditByajDialog(
            initial = editingEntry,
            onDismiss = { showAddEdit = false },
            onSave = { saved ->
                viewModel.saveByajEntry(saved)
                scheduleOrCancelByajReminder(context, saved)
                showAddEdit = false
            }
        )
    }

    payingEntry?.let { target ->
        val calc = remember(target, today) { ByajCalculator.calculate(target, today) }
        AddByajPaymentDialog(
            entry = target,
            pendingInterest = calc.pendingInterest,
            remainingPrincipal = calc.remainingPrincipal,
            onDismiss = { payingEntry = null },
            onSavePayment = { payment ->
                val updated = target.copy(payments = (target.payments + payment).sortedBy { it.date })
                viewModel.saveByajEntry(updated)
                payingEntry = null
            }
        )
    }

    deletingEntry?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingEntry = null },
            title = { Text(stringResource(R.string.byaj_delete_title), fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.byaj_delete_body, target.personName, target.payments.size)) },
            confirmButton = {
                Button(
                    onClick = {
                        ExpenseWorkScheduler.cancelExactAlarm(context, BYAJ_ALARM_MODULE, target.id, 0)
                        viewModel.deleteByajEntry(target.id)
                        deletingEntry = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                ) { Text(stringResource(R.string.sf_action_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { deletingEntry = null }) { Text(stringResource(R.string.sf_action_cancel)) }
            }
        )
    }
}

@Composable
private fun ByajEntryCard(
    entry: ByajEntry,
    calc: com.rahuldevmurari.expensepro.util.ByajCalculationResult,
    onAddPayment: () -> Unit,
    onDeletePayment: (String) -> Unit,
    onShareWhatsApp: () -> Unit,
    onExportPdf: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val isGiven = entry.direction == "GIVEN"
    val accent = if (isGiven) Color(0xFF059669) else Color(0xFFDC2626)
    var showPayments by remember(entry.id) { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .testTag("byaj_card_${entry.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.3f))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(entry.personName, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(calc.basisFormula, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("Start: ${WarrantyVaultHelper.formatDisplayDate(entry.startDate)} • ${calc.totalDaysElapsed}d", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(stringResource(R.string.byaj_lbl_total_due), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(formatInr(calc.totalDueToday), fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = accent)
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        ByajMetric(stringResource(R.string.byaj_lbl_orig_principal), formatInr(calc.originalPrincipal))
                        ByajMetric(stringResource(R.string.byaj_lbl_rem_principal), formatInr(calc.remainingPrincipal))
                        ByajMetric(stringResource(R.string.byaj_lbl_accrued), formatInr(calc.totalAccruedInterest))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        ByajMetric(stringResource(R.string.byaj_lbl_int_paid), formatInr(calc.totalInterestPaid))
                        ByajMetric(stringResource(R.string.byaj_lbl_pending_int), formatInr(calc.pendingInterest))
                        Spacer(Modifier.width(72.dp))
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onAddPayment,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C3AED)),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("byaj_pay_${entry.id}")
                ) {
                    Text(stringResource(R.string.byaj_add_payment), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(onClick = onShareWhatsApp, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
                    Icon(Icons.Default.Share, null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.byaj_share_wa), fontSize = 11.sp)
                }
                OutlinedButton(onClick = onExportPdf, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
                    Icon(Icons.Default.PictureAsPdf, null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.byaj_export_pdf), fontSize = 11.sp)
                }
                IconButton(onClick = onEdit, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.sf_action_edit), modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = stringResource(R.string.sf_action_delete), tint = Color(0xFFDC2626), modifier = Modifier.size(18.dp))
                }
            }

            if (calc.normalizedPayments.isNotEmpty()) {
                TextButton(
                    onClick = { showPayments = !showPayments },
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = stringResource(R.string.byaj_payment_history, calc.normalizedPayments.size),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Icon(if (showPayments) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null, modifier = Modifier.size(16.dp))
                }
                if (showPayments) {
                    calc.normalizedPayments.forEach { p ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${p.date} • ${formatInr(p.totalAmount)} (${p.allocationMode})", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                Text("Int: ${formatInr(p.interestPortion)} • Prin: ${formatInr(p.principalPortion)}${if (p.note.isNotBlank()) " • ${p.note}" else ""}", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { onDeletePayment(p.paymentId) }, modifier = Modifier.size(48.dp)) {
                                Icon(Icons.Default.Close, contentDescription = "Delete payment", tint = Color(0xFFEF4444), modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ByajMetric(label: String, value: String) {
    Column {
        Text(label, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun AddEditByajDialog(
    initial: ByajEntry?,
    onDismiss: () -> Unit,
    onSave: (ByajEntry) -> Unit
) {
    val context = LocalContext.current
    val today = remember { WarrantyVaultHelper.todayIsoDate() }

    var name by remember { mutableStateOf(initial?.personName ?: "") }
    var phone by remember { mutableStateOf(initial?.phone ?: "") }
    var direction by remember { mutableStateOf(initial?.direction ?: "GIVEN") }
    var principalText by remember {
        mutableStateOf(if (initial != null && initial.principalAmount > 0.0) MoneyAndDateUtils.formatEditableDecimal(initial.principalAmount) else "")
    }
    var interestType by remember { mutableStateOf(initial?.interestType ?: "Simple") }
    var compFreq by remember { mutableStateOf(initial?.compoundingFrequency ?: "Yearly") }
    var rateText by remember {
        mutableStateOf(if (initial != null && initial.rate > 0.0) MoneyAndDateUtils.formatEditableDecimal(initial.rate) else "")
    }
    var rateBasis by remember { mutableStateOf(initial?.rateBasis ?: "Per Month") }
    var startDate by remember { mutableStateOf(initial?.startDate?.ifBlank { today } ?: today) }
    var dueDate by remember { mutableStateOf(initial?.dueDate ?: "") }
    var reminderEnabled by remember { mutableStateOf(initial?.reminderEnabled ?: false) }
    var notes by remember { mutableStateOf(initial?.notes ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (initial == null) R.string.byaj_title else R.string.byaj_edit_title), fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(stringResource(R.string.byaj_field_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text(stringResource(R.string.byaj_field_phone)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = direction == "GIVEN", onClick = { direction = "GIVEN" }, label = { Text(stringResource(R.string.byaj_dir_given), fontSize = 11.sp) })
                    FilterChip(selected = direction == "TAKEN", onClick = { direction = "TAKEN" }, label = { Text(stringResource(R.string.byaj_dir_taken), fontSize = 11.sp) })
                }
                OutlinedTextField(
                    value = principalText,
                    onValueChange = { principalText = MoneyAndDateUtils.sanitizeDecimalInput(it) },
                    label = { Text(stringResource(R.string.byaj_field_principal)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = interestType == "Simple", onClick = { interestType = "Simple" }, label = { Text(stringResource(R.string.byaj_type_simple), fontSize = 11.sp) })
                    FilterChip(selected = interestType == "Compound", onClick = { interestType = "Compound" }, label = { Text(stringResource(R.string.byaj_type_compound), fontSize = 11.sp) })
                }
                if (interestType == "Compound") {
                    Text(stringResource(R.string.byaj_field_comp_freq), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Monthly", "Quarterly", "Half-Yearly", "Yearly").forEach { fq ->
                            FilterChip(selected = compFreq == fq, onClick = { compFreq = fq }, label = { Text(fq, fontSize = 11.sp) })
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = rateText,
                        onValueChange = { rateText = MoneyAndDateUtils.sanitizeDecimalInput(it) },
                        label = { Text(stringResource(R.string.byaj_field_rate)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = rateBasis == "Per Month", onClick = { rateBasis = "Per Month" }, label = { Text(stringResource(R.string.byaj_basis_month), fontSize = 11.sp) })
                    FilterChip(selected = rateBasis == "Per Annum", onClick = { rateBasis = "Per Annum" }, label = { Text(stringResource(R.string.byaj_basis_annum), fontSize = 11.sp) })
                }
                IsoDatePickerRow(label = stringResource(R.string.byaj_field_start_date), isoDate = startDate, onClick = { showIsoDatePicker(context, startDate) { startDate = it } })
                IsoDatePickerRow(label = stringResource(R.string.byaj_field_due_date), isoDate = dueDate, onClick = { showIsoDatePicker(context, dueDate.ifBlank { today }) { dueDate = it } })
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.byaj_field_reminder), fontSize = 12.sp)
                    Switch(checked = reminderEnabled, onCheckedChange = { reminderEnabled = it })
                }
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text(stringResource(R.string.byaj_field_notes)) }, maxLines = 2, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank() && (principalText.toDoubleOrNull() ?: 0.0) > 0.0 && (rateText.toDoubleOrNull() ?: 0.0) >= 0.0,
                onClick = {
                    onSave(
                        ByajEntry(
                            id = initial?.id ?: "byaj_${System.currentTimeMillis()}",
                            personName = name.trim(),
                            phone = phone.trim(),
                            direction = direction,
                            principalAmount = principalText.toDoubleOrNull() ?: 0.0,
                            interestType = interestType,
                            compoundingFrequency = compFreq,
                            rate = rateText.toDoubleOrNull() ?: 0.0,
                            rateBasis = rateBasis,
                            startDate = startDate,
                            dueDate = dueDate,
                            notes = notes.trim(),
                            payments = initial?.payments ?: emptyList(),
                            reminderEnabled = reminderEnabled,
                            timestamp = initial?.timestamp ?: System.currentTimeMillis()
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C3AED))
            ) { Text(stringResource(R.string.sf_action_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.sf_action_cancel)) }
        }
    )
}

@Composable
private fun AddByajPaymentDialog(
    entry: ByajEntry,
    pendingInterest: Double,
    remainingPrincipal: Double,
    onDismiss: () -> Unit,
    onSavePayment: (ByajPayment) -> Unit
) {
    val context = LocalContext.current
    var date by remember { mutableStateOf(WarrantyVaultHelper.todayIsoDate()) }
    var allocMode by remember { mutableStateOf("Interest First") }
    var totalText by remember { mutableStateOf("") }
    var customPrinText by remember { mutableStateOf("") }
    var customIntText by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var account by remember { mutableStateOf("Cash") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.byaj_payment_title), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text("${entry.personName} • Due Int: ${formatInr(pendingInterest)} | Prin: ${formatInr(remainingPrincipal)}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                IsoDatePickerRow(label = "Date", isoDate = date, onClick = { showIsoDatePicker(context, date) { date = it } })
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        "Interest First" to R.string.byaj_alloc_interest_first,
                        "Principal Only" to R.string.byaj_alloc_principal_only,
                        "Custom Split" to R.string.byaj_alloc_custom
                    ).forEach { (k, res) ->
                        FilterChip(selected = allocMode == k, onClick = { allocMode = k }, label = { Text(stringResource(res), fontSize = 11.sp) })
                    }
                }
                if (allocMode == "Custom Split") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = customPrinText,
                            onValueChange = { customPrinText = MoneyAndDateUtils.sanitizeDecimalInput(it) },
                            label = { Text(stringResource(R.string.byaj_pay_principal_part)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = customIntText,
                            onValueChange = { customIntText = MoneyAndDateUtils.sanitizeDecimalInput(it) },
                            label = { Text(stringResource(R.string.byaj_pay_interest_part)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    OutlinedTextField(
                        value = totalText,
                        onValueChange = { totalText = MoneyAndDateUtils.sanitizeDecimalInput(it) },
                        label = { Text(stringResource(R.string.byaj_pay_total)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text(stringResource(R.string.tx_split_row_note)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Cash", "Bank").forEach { acc ->
                        FilterChip(selected = account == acc, onClick = { account = acc }, label = { Text(acc, fontSize = 11.sp) })
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val payment = if (allocMode == "Custom Split") {
                        val pr = customPrinText.toDoubleOrNull() ?: 0.0
                        val intr = customIntText.toDoubleOrNull() ?: 0.0
                        if (pr + intr <= 0.0) return@Button
                        ByajPayment(
                            paymentId = "bp_${UUID.randomUUID().toString().take(8)}",
                            date = date,
                            totalAmount = pr + intr,
                            interestPortion = intr,
                            principalPortion = pr,
                            allocationMode = allocMode,
                            note = note.trim(),
                            accountId = account
                        )
                    } else {
                        val tot = totalText.toDoubleOrNull() ?: 0.0
                        if (tot <= 0.0) return@Button
                        ByajPayment(
                            paymentId = "bp_${UUID.randomUUID().toString().take(8)}",
                            date = date,
                            totalAmount = tot,
                            allocationMode = allocMode,
                            note = note.trim(),
                            accountId = account
                        )
                    }
                    onSavePayment(payment)
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C3AED))
            ) { Text(stringResource(R.string.sf_action_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.sf_action_cancel)) }
        }
    )
}

private fun scheduleOrCancelByajReminder(context: Context, entry: ByajEntry) {
    ExpenseWorkScheduler.cancelExactAlarm(context, BYAJ_ALARM_MODULE, entry.id, 0)
    if (!entry.reminderEnabled || entry.dueDate.isBlank()) return
    try {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val dt = sdf.parse(entry.dueDate) ?: return
        val cal = Calendar.getInstance().apply {
            time = dt
            set(Calendar.HOUR_OF_DAY, 10)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
        }
        ExpenseWorkScheduler.scheduleExactAlarm(
            context = context,
            triggerAtMs = cal.timeInMillis,
            module = BYAJ_ALARM_MODULE,
            itemId = entry.id,
            offsetDay = 0,
            title = "Byaj Review Due: ${entry.personName}",
            subText = "Check interest & principal settlement",
            targetDate = entry.dueDate,
            amount = entry.principalAmount
        )
    } catch (_: Exception) {
    }
}
