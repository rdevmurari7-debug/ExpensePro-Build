package com.rahuldevmurari.expensepro.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rahuldevmurari.expensepro.R
import com.rahuldevmurari.expensepro.data.model.FeatureKeys
import com.rahuldevmurari.expensepro.data.model.LoanCatalog
import com.rahuldevmurari.expensepro.data.model.LoanEntity
import com.rahuldevmurari.expensepro.ui.components.DatePickerField
import com.rahuldevmurari.expensepro.ui.components.LoanFormDialog
import com.rahuldevmurari.expensepro.ui.components.formatInr
import com.rahuldevmurari.expensepro.ui.viewmodel.ExpenseViewModel
import com.rahuldevmurari.expensepro.util.FormatUtils
import com.rahuldevmurari.expensepro.util.MoneyAndDateUtils

@Composable
fun LoansScreen(viewModel: ExpenseViewModel) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val loans by viewModel.loans.collectAsState()

    var editingLoan by remember { mutableStateOf<LoanEntity?>(null) }
    var showEditDialog by remember { mutableStateOf(false) }
    var showPrepayDialog by remember { mutableStateOf(false) }
    var prepayLoanTarget by remember { mutableStateOf<LoanEntity?>(null) }
    var payEmiTarget by remember { mutableStateOf<LoanEntity?>(null) }
    var deleteTarget by remember { mutableStateOf<LoanEntity?>(null) }
    var revealedIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    val activeLoans = remember(loans) { loans.filter { !it.isClosed } }
    val totalRemaining = remember(activeLoans) { activeLoans.sumOf { it.effectiveRemainingPrincipal } }
    val totalMonthlyEmi = remember(activeLoans) { activeLoans.sumOf { it.emi } }
    val todayEpoch = remember { FormatUtils.cachedEpochDay(MoneyAndDateUtils.todayIsoString()) }
    val sortedLoans = remember(loans) {
        loans.sortedWith(
            compareBy<LoanEntity> { it.isClosed }
                .thenBy {
                    val d = it.effectiveNextDueDate
                    if (d.isBlank()) Long.MAX_VALUE else FormatUtils.cachedEpochDay(d)
                }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = 84.dp)
    ) {
        item {
            SubScreenHeader(
                title = stringResource(R.string.loans_screen_title),
                subtitle = stringResource(R.string.loans_screen_subtitle),
                onBack = { viewModel.navigateTo("home") },
                actionButton = {
                    Button(
                        onClick = { viewModel.openLoanDialog(true) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("loans_add_btn")
                    ) {
                        Text(stringResource(R.string.loan_add_short), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            )
        }

        // Summary Header Card
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.loans_total_remaining),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp
                            )
                            Text(
                                text = formatInr(totalRemaining),
                                color = Color(0xFFDC2626),
                                fontSize = 20.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = stringResource(R.string.loans_monthly_emi_total),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp
                            )
                            Text(
                                text = formatInr(totalMonthlyEmi),
                                color = Color(0xFF2563EB),
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = stringResource(R.string.loans_active_count, activeLoans.size),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 10.sp
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            viewModel.requireFeatureOrShowUpgrade(FeatureKeys.LOAN_PREPAYMENT_CALC) {
                                prepayLoanTarget = activeLoans.firstOrNull() ?: loans.firstOrNull()
                                showPrepayDialog = true
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Color(0xFF059669)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("loans_prepayment_calc_btn")
                    ) {
                        Icon(Icons.Default.Calculate, contentDescription = null, tint = Color(0xFF059669), modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.loan_prepay_btn),
                            color = Color(0xFF059669),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        if (loans.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 56.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(
                            Icons.Default.AccountBalance,
                            contentDescription = null,
                            tint = Color(0xFF2563EB).copy(alpha = 0.5f),
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = stringResource(R.string.loans_empty_title),
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        Text(
                            text = stringResource(R.string.loans_empty_sub),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        } else {
            items(sortedLoans, key = { it.id }, contentType = { "loan_card" }) { loan ->
                val isRevealed = loan.id in revealedIds
                val dueEpoch = loan.effectiveNextDueDate.takeIf { it.isNotBlank() }?.let { FormatUtils.cachedEpochDay(it) }
                val daysDiff = dueEpoch?.let { (it - todayEpoch).toInt() }
                val progress = if (loan.tenureMonths > 0) {
                    (loan.paidEmis.toFloat() / loan.tenureMonths.toFloat()).coerceIn(0f, 1f)
                } else {
                    if (loan.amount > 0.0) {
                        ((loan.amount - loan.effectiveRemainingPrincipal) / loan.amount).toFloat().coerceIn(0f, 1f)
                    } else 0f
                }

                LoanRichCard(
                    loan = loan,
                    isAccountRevealed = isRevealed,
                    daysDiff = daysDiff,
                    progress = progress,
                    onToggleReveal = {
                        revealedIds = if (isRevealed) revealedIds - loan.id else revealedIds + loan.id
                    },
                    onCopyAccount = {
                        clipboard.setText(AnnotatedString(loan.loanAccountNumber))
                        Toast.makeText(context, context.getString(R.string.loan_account_copied), Toast.LENGTH_SHORT).show()
                    },
                    onMarkPaid = { payEmiTarget = loan },
                    onPrepay = {
                        viewModel.requireFeatureOrShowUpgrade(FeatureKeys.LOAN_PREPAYMENT_CALC) {
                            prepayLoanTarget = loan
                            showPrepayDialog = true
                        }
                    },
                    onEdit = {
                        editingLoan = loan
                        showEditDialog = true
                    },
                    onDelete = { deleteTarget = loan }
                )
            }
        }
    }

    if (showEditDialog && editingLoan != null) {
        LoanFormDialog(
            initialLoan = editingLoan,
            onDismiss = {
                showEditDialog = false
                editingLoan = null
            },
            onSave = { updated, prevDue ->
                viewModel.saveLoanEntity(updated, prevDue)
                showEditDialog = false
                editingLoan = null
                Toast.makeText(context, context.getString(R.string.loan_saved_toast), Toast.LENGTH_SHORT).show()
            }
        )
    }

    if (showPrepayDialog) {
        LoanPrepaymentDialog(
            loan = prepayLoanTarget,
            onDismiss = { showPrepayDialog = false }
        )
    }

    payEmiTarget?.let { target ->
        MarkEmiPaidDialog(
            loan = target,
            onDismiss = { payEmiTarget = null },
            onConfirm = { amount, dateIso, account ->
                viewModel.markLoanEmiPaid(target, amount, dateIso, account)
                payEmiTarget = null
                Toast.makeText(context, context.getString(R.string.loan_emi_paid_toast), Toast.LENGTH_SHORT).show()
            }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(stringResource(R.string.loan_delete_title), fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.loan_delete_msg, target.name)) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteLoan(target.id)
                        deleteTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                ) {
                    Text(stringResource(R.string.sub_delete_confirm_btn), color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text(stringResource(R.string.sub_cancel_btn))
                }
            }
        )
    }
}

@Composable
private fun LoanRichCard(
    loan: LoanEntity,
    isAccountRevealed: Boolean,
    daysDiff: Int?,
    progress: Float,
    onToggleReveal: () -> Unit,
    onCopyAccount: () -> Unit,
    onMarkPaid: () -> Unit,
    onPrepay: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val badgeColor = when {
        loan.isClosed -> Color(0xFF059669)
        daysDiff != null && daysDiff < 0 -> Color(0xFFDC2626)
        daysDiff == 0 -> Color(0xFFEA580C)
        daysDiff != null && daysDiff <= 3 -> Color(0xFFD97706)
        else -> Color(0xFF2563EB)
    }
    val countdownText = when {
        loan.isClosed -> stringResource(R.string.loan_closed_badge)
        daysDiff == null -> loan.effectiveNextDueDate
        daysDiff < 0 -> stringResource(R.string.upc_badge_overdue_days, -daysDiff)
        daysDiff == 0 -> stringResource(R.string.upc_badge_today)
        else -> stringResource(R.string.upc_badge_in_days, daysDiff)
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (!loan.isClosed && daysDiff != null && daysDiff <= 0) badgeColor.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outline
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .testTag("loan_card_${loan.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // Top Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Row(
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(badgeColor.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.AccountBalance, contentDescription = null, tint = badgeColor, modifier = Modifier.size(22.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = loan.name,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(top = 2.dp)
                        ) {
                            Surface(
                                color = Color(0xFF2563EB).copy(alpha = 0.1f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = loan.type,
                                    color = Color(0xFF2563EB),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            if (loan.bankName.isNotBlank()) {
                                Text(
                                    text = loan.bankName,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Due Countdown Pill
                Surface(
                    color = badgeColor.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = countdownText,
                        color = badgeColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // Masked Loan Account Row (optional)
            if (loan.loanAccountNumber.isNotBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.loan_ref_label),
                                fontSize = 9.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = if (isAccountRevealed) loan.loanAccountNumber else LoanCatalog.maskLoanAccountNumber(loan.loanAccountNumber),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row {
                            IconButton(
                                onClick = onToggleReveal,
                                modifier = Modifier.testTag("loan_reveal_acct_${loan.id}")
                            ) {
                                Icon(
                                    imageVector = if (isAccountRevealed) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = stringResource(R.string.loan_toggle_account_cd),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = onCopyAccount,
                                modifier = Modifier.testTag("loan_copy_acct_${loan.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = stringResource(R.string.loan_copy_account_cd),
                                    tint = Color(0xFF2563EB),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // EMI & Remaining Principal Block
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.loan_emi_due_label, formatInr(loan.emi), loan.effectiveNextDueDate),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (loan.interestRatePercent > 0.0) {
                        Text(
                            text = stringResource(R.string.loan_rate_and_account, MoneyAndDateUtils.formatEditableDecimal(loan.interestRatePercent), loan.paymentAccount),
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            text = loan.paymentAccount,
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = stringResource(R.string.loan_remaining_label),
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = formatInr(loan.effectiveRemainingPrincipal),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (loan.isClosed) Color(0xFF059669) else MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            // Progress Bar
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                LinearProgressIndicator(
                    progress = { progress },
                    color = if (loan.isClosed) Color(0xFF059669) else Color(0xFF2563EB),
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.loan_paid_progress, loan.paidEmis, loan.tenureMonths),
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = stringResource(R.string.loan_total_amount_label, formatInr(loan.amount)),
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (loan.notes.isNotBlank()) {
                Text(
                    text = loan.notes,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

            // Actions Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!loan.isClosed) {
                    Button(
                        onClick = onMarkPaid,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("loan_mark_paid_${loan.id}")
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.loan_mark_emi_paid_btn),
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else {
                    Text(
                        text = stringResource(R.string.loan_closed_badge),
                        color = Color(0xFF059669),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onPrepay, modifier = Modifier.testTag("loan_prepay_${loan.id}")) {
                        Icon(
                            Icons.Default.Calculate,
                            contentDescription = stringResource(R.string.loan_prepay_btn),
                            tint = Color(0xFF059669),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(onClick = onEdit, modifier = Modifier.testTag("loan_edit_${loan.id}")) {
                        Icon(
                            Icons.Default.Edit,
                            contentDescription = stringResource(R.string.loan_edit_cd),
                            tint = Color(0xFF2563EB),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.testTag("loan_delete_${loan.id}")) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = stringResource(R.string.loan_delete_cd),
                            tint = Color(0xFFDC2626),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MarkEmiPaidDialog(
    loan: LoanEntity,
    onDismiss: () -> Unit,
    onConfirm: (paidAmount: Double, paidDateIso: String, paymentAccount: String) -> Unit
) {
    var amountStr by remember(loan) { mutableStateOf(MoneyAndDateUtils.formatEditableDecimal(loan.emi)) }
    var paidDate by remember(loan) { mutableStateOf(MoneyAndDateUtils.todayIsoString()) }
    var account by remember(loan) { mutableStateOf(loan.paymentAccount.ifBlank { "Bank" }) }
    var showAccountMenu by remember { mutableStateOf(false) }

    val parsedAmount = amountStr.toDoubleOrNull() ?: 0.0
    val (interestPart, principalPart) = remember(loan, parsedAmount) {
        LoanCatalog.computeReducingBalanceSplit(loan.effectiveRemainingPrincipal, loan.interestRatePercent, parsedAmount)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(stringResource(R.string.loan_mark_emi_paid_title), fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                Text(loan.name, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = amountStr,
                    onValueChange = { amountStr = MoneyAndDateUtils.sanitizeDecimalInput(it, 2) },
                    label = { Text(stringResource(R.string.loan_field_emi)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                DatePickerField(
                    date = paidDate,
                    onDateChange = { paidDate = it },
                    label = stringResource(R.string.loan_paid_date_label),
                    maxDateMillis = MoneyAndDateUtils.todayEndMillis(),
                    modifier = Modifier.fillMaxWidth()
                )
                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = account,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(stringResource(R.string.loan_field_payment_account)) },
                        trailingIcon = { Icon(Icons.Default.ArrowDropDown, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Box(modifier = Modifier.matchParentSize().clickable { showAccountMenu = true })
                    DropdownMenu(expanded = showAccountMenu, onDismissRequest = { showAccountMenu = false }) {
                        LoanCatalog.PAYMENT_ACCOUNTS.forEach { acc ->
                            DropdownMenuItem(text = { Text(acc) }, onClick = { account = acc; showAccountMenu = false })
                        }
                    }
                }

                if (parsedAmount > 0.0) {
                    Surface(
                        color = Color(0xFF059669).copy(alpha = 0.08f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stringResource(R.string.loan_split_preview_title),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF059669)
                            )
                            Text(
                                text = stringResource(R.string.loan_split_preview_body, formatInr(principalPart), formatInr(interestPart)),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (loan.autoAdvanceMonthly) {
                                Text(
                                    text = stringResource(
                                        R.string.loan_next_due_preview,
                                        LoanCatalog.advanceLoanDateByOneMonth(loan.effectiveNextDueDate, loan.emiDueDay)
                                    ),
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (parsedAmount > 0.0) {
                        onConfirm(parsedAmount, paidDate, account)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.loan_confirm_paid_btn), color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.sub_cancel_btn))
            }
        }
    )
}
