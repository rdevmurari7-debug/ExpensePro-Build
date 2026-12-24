package com.rahuldevmurari.expensepro.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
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
import com.rahuldevmurari.expensepro.data.model.LoanEntity
import com.rahuldevmurari.expensepro.util.MoneyAndDateUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoanFormDialog(
    initialLoan: LoanEntity? = null,
    onDismiss: () -> Unit,
    onSave: (loan: LoanEntity, previousDueDate: String) -> Unit
) {
    val isEditing = initialLoan != null
    val initialType = initialLoan?.type?.takeIf { it.isNotBlank() } ?: LoanCatalog.INDIAN_LOAN_TYPES.first()
    val isInitialCustomType = initialType !in LoanCatalog.INDIAN_LOAN_TYPES

    var name by remember(initialLoan) { mutableStateOf(initialLoan?.name.orEmpty()) }
    var selectedType by remember(initialLoan) {
        mutableStateOf(if (isInitialCustomType) LoanCatalog.CUSTOM_LOAN_TYPE else initialType)
    }
    var customTypeText by remember(initialLoan) {
        mutableStateOf(if (isInitialCustomType) initialType else "")
    }
    var bankName by remember(initialLoan) { mutableStateOf(initialLoan?.bankName.orEmpty()) }
    var loanAccountNo by remember(initialLoan) { mutableStateOf(initialLoan?.loanAccountNumber.orEmpty()) }
    var totalAmountStr by remember(initialLoan) {
        mutableStateOf(initialLoan?.amount?.let { MoneyAndDateUtils.formatEditableDecimal(it, blankIfZero = true) }.orEmpty())
    }
    var remainingPrincipalStr by remember(initialLoan) {
        mutableStateOf(initialLoan?.effectiveRemainingPrincipal?.let { MoneyAndDateUtils.formatEditableDecimal(it, blankIfZero = true) }.orEmpty())
    }
    var emiStr by remember(initialLoan) {
        mutableStateOf(initialLoan?.emi?.let { MoneyAndDateUtils.formatEditableDecimal(it, blankIfZero = true) }.orEmpty())
    }
    var rateStr by remember(initialLoan) {
        mutableStateOf(initialLoan?.interestRatePercent?.let { MoneyAndDateUtils.formatEditableDecimal(it, blankIfZero = true) }.orEmpty())
    }
    var tenureStr by remember(initialLoan) {
        mutableStateOf(initialLoan?.tenureMonths?.takeIf { it > 0 }?.toString() ?: "60")
    }
    var paidEmisStr by remember(initialLoan) {
        mutableStateOf((initialLoan?.paidEmis ?: 0).toString())
    }
    var nextDueDate by remember(initialLoan) {
        mutableStateOf(initialLoan?.effectiveNextDueDate?.ifBlank { MoneyAndDateUtils.todayIsoString() } ?: MoneyAndDateUtils.todayIsoString())
    }
    var emiDueDay by remember(initialLoan) {
        val parsed = initialLoan?.emiDueDay?.takeIf { it in 1..31 }
            ?: MoneyAndDateUtils.parseDateParts(nextDueDate)?.day?.coerceIn(1, 31)
            ?: 5
        mutableStateOf(parsed)
    }
    var paymentAccount by remember(initialLoan) {
        mutableStateOf(initialLoan?.paymentAccount?.ifBlank { "Bank" } ?: "Bank")
    }
    var reminderEnabled by remember(initialLoan) { mutableStateOf(initialLoan?.reminderEnabled ?: true) }
    var autoAdvanceMonthly by remember(initialLoan) { mutableStateOf(initialLoan?.autoAdvanceMonthly ?: true) }
    var notes by remember(initialLoan) { mutableStateOf(initialLoan?.notes.orEmpty()) }

    var showTypeSheet by remember { mutableStateOf(false) }
    var showBankSheet by remember { mutableStateOf(false) }
    var showAccountMenu by remember { mutableStateOf(false) }
    var showDaySheet by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val displayLoanType = if (selectedType == LoanCatalog.CUSTOM_LOAN_TYPE && customTypeText.isNotBlank()) {
        customTypeText
    } else {
        selectedType
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 760.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(if (isEditing) R.string.loan_edit_title else R.string.loan_add_title),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.loan_form_subtitle),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.sub_cancel_btn))
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))

                // Body
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it; validationError = null },
                        label = { Text(stringResource(R.string.loan_field_name)) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("loan_name_input")
                    )

                    // Loan Type Picker (Read-Only dropdown -> Searchable Bottom Sheet)
                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = selectedType,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text(stringResource(R.string.loan_field_type)) },
                            trailingIcon = {
                                Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .clickable { showTypeSheet = true }
                                .testTag("loan_type_picker_btn")
                        )
                    }

                    if (selectedType == LoanCatalog.CUSTOM_LOAN_TYPE) {
                        OutlinedTextField(
                            value = customTypeText,
                            onValueChange = { customTypeText = it },
                            label = { Text(stringResource(R.string.loan_field_custom_type)) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("loan_custom_type_input")
                        )
                    }

                    // Bank / NBFC / Lender Picker (Searchable sheet + free text)
                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = bankName,
                            onValueChange = {},
                            readOnly = true,
                            placeholder = { Text(stringResource(R.string.loan_bank_placeholder), fontSize = 13.sp) },
                            label = { Text(stringResource(R.string.loan_field_bank)) },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.AccountBalance,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = Color(0xFF2563EB)
                                )
                            },
                            trailingIcon = {
                                Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .clickable { showBankSheet = true }
                                .testTag("loan_bank_picker_btn")
                        )
                    }

                    // Optional Loan Account / Reference Number (Non-sensitive)
                    OutlinedTextField(
                        value = loanAccountNo,
                        onValueChange = { raw ->
                            loanAccountNo = raw.filter { it.isLetterOrDigit() || it == '-' || it == '/' || it == ' ' }.take(32)
                        },
                        label = { Text(stringResource(R.string.loan_field_account_no)) },
                        supportingText = {
                            Text(stringResource(R.string.loan_account_no_hint), fontSize = 10.sp)
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("loan_account_no_input")
                    )

                    // Amounts Row
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = totalAmountStr,
                            onValueChange = {
                                totalAmountStr = MoneyAndDateUtils.sanitizeDecimalInput(it, 2)
                                validationError = null
                            },
                            label = { Text(stringResource(R.string.loan_field_total_amount), fontSize = 11.sp) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("loan_total_amount_input")
                        )
                        OutlinedTextField(
                            value = remainingPrincipalStr,
                            onValueChange = {
                                remainingPrincipalStr = MoneyAndDateUtils.sanitizeDecimalInput(it, 2)
                            },
                            label = { Text(stringResource(R.string.loan_field_remaining_principal), fontSize = 11.sp) },
                            placeholder = { Text(totalAmountStr.ifBlank { "Same as total" }, fontSize = 11.sp) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("loan_remaining_input")
                        )
                    }

                    // EMI + Rate Row
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = emiStr,
                            onValueChange = {
                                emiStr = MoneyAndDateUtils.sanitizeDecimalInput(it, 2)
                                validationError = null
                            },
                            label = { Text(stringResource(R.string.loan_field_emi), fontSize = 11.sp) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("loan_emi_input")
                        )
                        OutlinedTextField(
                            value = rateStr,
                            onValueChange = {
                                rateStr = MoneyAndDateUtils.sanitizeDecimalInput(it, 2)
                            },
                            label = { Text(stringResource(R.string.loan_field_rate), fontSize = 11.sp) },
                            placeholder = { Text("9.5", fontSize = 11.sp) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("loan_rate_input")
                        )
                    }

                    // Tenure + EMIs Paid Row
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = tenureStr,
                            onValueChange = { tenureStr = it.filter(Char::isDigit).take(3) },
                            label = { Text(stringResource(R.string.loan_field_tenure), fontSize = 11.sp) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("loan_tenure_input")
                        )
                        OutlinedTextField(
                            value = paidEmisStr,
                            onValueChange = { paidEmisStr = it.filter(Char::isDigit).take(3) },
                            label = { Text(stringResource(R.string.loan_field_emis_paid), fontSize = 11.sp) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("loan_paid_emis_input")
                        )
                    }

                    // Next EMI Date (future dates allowed!) + EMI Due Day (1..31)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DatePickerField(
                            date = nextDueDate,
                            onDateChange = { picked ->
                                nextDueDate = picked
                                MoneyAndDateUtils.parseDateParts(picked)?.day?.let { d ->
                                    emiDueDay = d.coerceIn(1, 31)
                                }
                            },
                            label = stringResource(R.string.loan_field_next_emi_date),
                            modifier = Modifier.weight(1.4f)
                        )
                        Box(modifier = Modifier.weight(0.9f)) {
                            OutlinedTextField(
                                value = stringResource(R.string.loan_due_day_value, emiDueDay),
                                onValueChange = {},
                                readOnly = true,
                                label = { Text(stringResource(R.string.loan_field_due_day), fontSize = 11.sp) },
                                trailingIcon = { Icon(Icons.Default.ArrowDropDown, contentDescription = null) },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .clickable { showDaySheet = true }
                                    .testTag("loan_due_day_btn")
                            )
                        }
                    }

                    // Payment Account dropdown
                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = paymentAccount,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text(stringResource(R.string.loan_field_payment_account)) },
                            trailingIcon = { Icon(Icons.Default.ArrowDropDown, contentDescription = null) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .clickable { showAccountMenu = true }
                        )
                        DropdownMenu(
                            expanded = showAccountMenu,
                            onDismissRequest = { showAccountMenu = false }
                        ) {
                            LoanCatalog.PAYMENT_ACCOUNTS.forEach { acc ->
                                DropdownMenuItem(
                                    text = { Text(acc) },
                                    onClick = {
                                        paymentAccount = acc
                                        showAccountMenu = false
                                    }
                                )
                            }
                        }
                    }

                    // Switches
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(
                                        text = stringResource(R.string.loan_field_reminder_toggle),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = stringResource(R.string.loan_reminder_hint),
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = reminderEnabled,
                                    onCheckedChange = { reminderEnabled = it },
                                    modifier = Modifier.testTag("loan_reminder_switch")
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(
                                        text = stringResource(R.string.loan_field_auto_advance),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = stringResource(R.string.loan_auto_advance_hint),
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = autoAdvanceMonthly,
                                    onCheckedChange = { autoAdvanceMonthly = it },
                                    modifier = Modifier.testTag("loan_auto_advance_switch")
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text(stringResource(R.string.loan_field_notes)) },
                        maxLines = 3,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (!validationError.isNullOrBlank()) {
                        Text(
                            text = validationError.orEmpty(),
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                // Footer Buttons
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
                            val totalAmt = totalAmountStr.toDoubleOrNull() ?: 0.0
                            val emiAmt = emiStr.toDoubleOrNull() ?: 0.0
                            val finalType = if (selectedType == LoanCatalog.CUSTOM_LOAN_TYPE) {
                                customTypeText.trim().ifBlank { "Custom Loan" }
                            } else {
                                selectedType
                            }
                            if (name.isBlank() || totalAmt <= 0.0 || emiAmt <= 0.0) {
                                validationError = "Please enter Loan Name, Total Loan Amount, and Monthly EMI."
                                return@Button
                            }
                            val remPrincipal = remainingPrincipalStr.toDoubleOrNull()?.coerceAtLeast(0.0) ?: totalAmt
                            val rateVal = rateStr.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                            val tenureVal = tenureStr.toIntOrNull()?.coerceAtLeast(1) ?: 12
                            val paidVal = paidEmisStr.toIntOrNull()?.coerceAtLeast(0) ?: 0
                            val prevDue = initialLoan?.effectiveNextDueDate.orEmpty()
                            val loan = LoanEntity(
                                id = initialLoan?.id ?: "ln_${System.currentTimeMillis()}",
                                name = name.trim(),
                                type = finalType,
                                amount = totalAmt,
                                emi = emiAmt,
                                tenureMonths = tenureVal,
                                startDate = initialLoan?.startDate?.ifBlank { nextDueDate } ?: nextDueDate,
                                bankName = bankName.trim(),
                                loanAccountNumber = loanAccountNo.trim(),
                                remainingPrincipal = remPrincipal,
                                interestRatePercent = rateVal,
                                paidEmis = paidVal,
                                emiDueDay = emiDueDay.coerceIn(1, 31),
                                nextDueDate = nextDueDate,
                                paymentAccount = paymentAccount,
                                reminderEnabled = reminderEnabled,
                                autoAdvanceMonthly = autoAdvanceMonthly,
                                notes = notes.trim()
                            )
                            onSave(loan, prevDue)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1.3f)
                            .heightIn(min = 48.dp)
                            .testTag("loan_save_btn")
                    ) {
                        Text(
                            text = stringResource(if (isEditing) R.string.loan_update_btn else R.string.loan_save_btn),
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }

    // Searchable Loan Type Bottom Sheet (23 Indian Loan Types + Custom)
    if (showTypeSheet) {
        SearchablePickerBottomSheet(
            title = stringResource(R.string.loan_select_type_title),
            options = LoanCatalog.INDIAN_LOAN_TYPES,
            selected = selectedType,
            allowCustomText = false,
            onDismiss = { showTypeSheet = false },
            onSelect = { picked ->
                selectedType = picked
                showTypeSheet = false
            }
        )
    }

    // Searchable Indian Banks / NBFCs Bottom Sheet (+ Free text)
    if (showBankSheet) {
        SearchablePickerBottomSheet(
            title = stringResource(R.string.loan_select_bank_title),
            options = LoanCatalog.INDIAN_LENDERS,
            selected = bankName,
            allowCustomText = true,
            onDismiss = { showBankSheet = false },
            onSelect = { picked ->
                bankName = picked
                showBankSheet = false
            }
        )
    }

    // EMI Due Day Picker Sheet (1..31)
    if (showDaySheet) {
        ModalBottomSheet(onDismissRequest = { showDaySheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.loan_field_due_day),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                val rows = (1..31).toList().chunked(7)
                rows.forEach { rowDays ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        rowDays.forEach { day ->
                            val isSel = day == emiDueDay
                            Surface(
                                color = if (isSel) Color(0xFF2563EB) else MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clickable {
                                        emiDueDay = day
                                        showDaySheet = false
                                    }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "$day",
                                        color = if (isSel) Color.White else MaterialTheme.colorScheme.onSurface,
                                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                        fontSize = 13.sp
                                    )
                                }
                            }
                        }
                        repeat(7 - rowDays.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchablePickerBottomSheet(
    title: String,
    options: List<String>,
    selected: String,
    allowCustomText: Boolean,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var debouncedQuery by remember { mutableStateOf("") }
    LaunchedEffect(query) {
        if (query.isBlank()) {
            debouncedQuery = ""
        } else {
            kotlinx.coroutines.delay(200L)
            debouncedQuery = query.trim()
        }
    }
    val filtered = remember(debouncedQuery, options) {
        if (debouncedQuery.isBlank()) options
        else options.filter { it.contains(debouncedQuery, ignoreCase = true) }
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(title, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(stringResource(R.string.loan_search_placeholder)) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            if (allowCustomText && query.trim().isNotBlank() && options.none { it.equals(query.trim(), ignoreCase = true) }) {
                Surface(
                    color = Color(0xFF2563EB).copy(alpha = 0.1f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, Color(0xFF2563EB).copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable { onSelect(query.trim()) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.loan_use_custom_value, query.trim()),
                            color = Color(0xFF2563EB),
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(filtered, key = { it }, contentType = { "picker_row" }) { item ->
                    val isSel = item.equals(selected, ignoreCase = true)
                    Surface(
                        color = if (isSel) Color(0xFF2563EB).copy(alpha = 0.12f) else Color.Transparent,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { onSelect(item) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = item,
                                fontSize = 14.sp,
                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSel) Color(0xFF2563EB) else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            if (isSel) {
                                Icon(Icons.Default.Check, contentDescription = null, tint = Color(0xFF2563EB), modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
