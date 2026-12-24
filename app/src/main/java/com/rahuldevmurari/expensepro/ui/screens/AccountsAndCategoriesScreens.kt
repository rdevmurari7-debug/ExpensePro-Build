package com.rahuldevmurari.expensepro.ui.screens

import android.app.Activity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import android.widget.Toast
import androidx.fragment.app.FragmentActivity
import com.rahuldevmurari.expensepro.security.BiometricAuthManager
import com.rahuldevmurari.expensepro.security.BiometricStatus
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import com.rahuldevmurari.expensepro.BuildConfig
import com.rahuldevmurari.expensepro.R
import com.rahuldevmurari.expensepro.auth.AuthManager
import com.rahuldevmurari.expensepro.ui.components.CHART_COLORS
import com.rahuldevmurari.expensepro.ui.components.formatInr
import com.rahuldevmurari.expensepro.ui.viewmodel.ExpenseViewModel
import java.text.SimpleDateFormat
import java.util.Locale


@Composable
fun SubScreenHeader(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    actionButton: @Composable (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f).padding(end = 8.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onSurface)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = MaterialTheme.colorScheme.onBackground,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (actionButton != null) {
            Box(modifier = Modifier.wrapContentWidth()) {
                actionButton()
            }
        }
    }
}

// --------------------------------------------------------------------------
// 1. Accounts & Wallets Screen
// --------------------------------------------------------------------------
@Composable
fun AccountsScreen(viewModel: ExpenseViewModel) {
    val context = LocalContext.current
    val metrics by viewModel.metrics.collectAsState()
    val allTransactions by viewModel.transactions.collectAsState()
    var showCashCounter by remember { mutableStateOf(false) }
    var showReconcileSection by remember { mutableStateOf(false) }
    var reconcileFilter by remember { mutableStateOf("ALL") } // ALL, MATCHED, PENDING

    val bankTransactions = remember(allTransactions) {
        allTransactions
            .filter {
                it.account.equals("Bank", ignoreCase = true) ||
                    it.account.equals("Account", ignoreCase = true)
            }
            .sortedWith(compareByDescending<com.rahuldevmurari.expensepro.data.model.TransactionEntity> { it.date }.thenByDescending { it.timestamp })
    }
    val reconciledBalance = remember(bankTransactions) {
        bankTransactions.filter { it.isReconciled }.sumOf { tx ->
            if (tx.type.equals("Income", ignoreCase = true)) tx.amount else -tx.amount
        }
    }
    val unreconciledDiff = remember(metrics.balanceAccount, reconciledBalance) {
        metrics.balanceAccount - reconciledBalance
    }
    val visibleBankTx = remember(bankTransactions, reconcileFilter) {
        when (reconcileFilter) {
            "MATCHED" -> bankTransactions.filter { it.isReconciled }
            "PENDING" -> bankTransactions.filter { !it.isReconciled }
            else -> bankTransactions
        }.take(60)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 32.dp)
    ) {
        item {
            SubScreenHeader(
                title = stringResource(R.string.accounts_title),
                subtitle = stringResource(R.string.accounts_subtitle),
                onBack = { viewModel.navigateTo("home") }
            )
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AccountBalanceCard(
                    title = stringResource(R.string.account_cash_title),
                    subtitle = stringResource(R.string.account_cash_sub),
                    amount = metrics.balanceCash,
                    icon = Icons.Default.AccountBalanceWallet,
                    iconColor = Color(0xFF10B981)
                )

                // Cash Note Counter / Galla Tally shortcut
                OutlinedButton(
                    onClick = { showCashCounter = true },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("accounts_cash_counter_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Calculate,
                        contentDescription = stringResource(R.string.cash_counter_title),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.cash_counter_btn_label),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                AccountBalanceCard(
                    title = stringResource(R.string.account_bank_title),
                    subtitle = stringResource(R.string.account_bank_sub),
                    amount = metrics.balanceAccount,
                    icon = Icons.Default.AccountBalance,
                    iconColor = Color(0xFF2563EB)
                )
                AccountBalanceCard(
                    title = stringResource(R.string.account_credit_title),
                    subtitle = stringResource(R.string.account_credit_sub),
                    amount = metrics.balanceCreditCard,
                    icon = Icons.Default.CreditCard,
                    iconColor = Color(0xFFA855F7)
                )

                Surface(
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.openBankStatementSheet(true) }
                        .testTag("accounts_import_statement_btn")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.UploadFile,
                                contentDescription = stringResource(R.string.stmt_import_title),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.stmt_import_title),
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = stringResource(R.string.stmt_import_sub),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp
                            )
                        }
                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Bank Reconciliation Toggle Card
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showReconcileSection = !showReconcileSection }
                        .testTag("accounts_bank_reconcile_toggle")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF10B981).copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.FactCheck,
                                contentDescription = stringResource(R.string.bank_reconcile_title),
                                tint = Color(0xFF10B981),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.bank_reconcile_title),
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${bankTransactions.count { it.isReconciled }}/${bankTransactions.size} matched",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp
                            )
                        }
                        Icon(
                            imageVector = if (showReconcileSection) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (showReconcileSection) {
            item(key = "reconcile_summary_strip") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("App Bal", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(formatInr(metrics.balanceAccount), fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Matched", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(formatInr(reconciledBalance), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF10B981), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                                Text("Pending Diff", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(formatInr(unreconciledDiff), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (kotlin.math.abs(unreconciledDiff) < 0.01) Color(0xFF10B981) else Color(0xFFF59E0B), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("ALL" to "All", "MATCHED" to "Matched", "PENDING" to "Pending").forEach { (key, label) ->
                            FilterChip(
                                selected = reconcileFilter == key,
                                onClick = { reconcileFilter = key },
                                label = { Text(label, maxLines = 1) },
                                modifier = Modifier.testTag("reconcile_filter_$key")
                            )
                        }
                    }
                }
            }

            if (visibleBankTx.isEmpty()) {
                item(key = "reconcile_empty") {
                    Text(
                        text = stringResource(R.string.bank_reconcile_empty),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                    )
                }
            } else {
                items(visibleBankTx, key = { "rec_${it.id}" }) { tx ->
                    val isIncome = tx.type.equals("Income", ignoreCase = true)
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(
                            1.dp,
                            if (tx.isReconciled) Color(0xFF10B981).copy(alpha = 0.45f) else MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            IconButton(
                                onClick = { viewModel.toggleTransactionReconciled(tx.id, !tx.isReconciled) },
                                modifier = Modifier.testTag("reconcile_toggle_${tx.id}")
                            ) {
                                Icon(
                                    imageVector = if (tx.isReconciled) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                    contentDescription = if (tx.isReconciled) "Mark unreconciled" else "Mark reconciled",
                                    tint = if (tx.isReconciled) Color(0xFF10B981) else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tx.note.ifBlank { tx.category },
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${tx.date} • ${tx.category}",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = (if (isIncome) "+" else "-") + formatInr(tx.amount),
                                color = if (isIncome) Color(0xFF10B981) else Color(0xFFEF4444),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCashCounter) {
        CashNoteCounterDialog(
            appCashBalance = metrics.balanceCash,
            onDismiss = { showCashCounter = false },
            onLogAdjustment = { diff, note ->
                viewModel.logCashAdjustment(diff, note)
                Toast.makeText(context, context.getString(R.string.cash_counter_adjustment_logged), Toast.LENGTH_SHORT).show()
                showCashCounter = false
            },
            onSaveSnapshot = { snapshot ->
                viewModel.saveCashTally(snapshot)
                Toast.makeText(context, context.getString(R.string.cash_counter_saved_toast), Toast.LENGTH_SHORT).show()
            }
        )
    }
}

@Composable
fun AccountBalanceCard(
    title: String,
    subtitle: String,
    amount: Double,
    icon: ImageVector,
    iconColor: Color
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.weight(1f).padding(end = 8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(iconColor.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(imageVector = icon, contentDescription = null, tint = iconColor, modifier = Modifier.size(22.dp))
                }
                Column {
                    Text(title, color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                }
            }

            Text(
                text = formatInr(amount),
                color = if (amount >= 0) iconColor else Color(0xFFEF4444),
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

// --------------------------------------------------------------------------
// 2. Categories Breakdown Screen
// --------------------------------------------------------------------------
@Composable
fun CategoriesScreen(viewModel: ExpenseViewModel) {
    val metrics by viewModel.metrics.collectAsState()
    val totalSpent = metrics.moneyOutAccount + metrics.moneyOutCash
    val sortedCategories = remember(metrics.categoryTotals) {
        metrics.categoryTotals.entries.sortedByDescending { it.value }.toList()
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = 80.dp)
    ) {
        item {
            SubScreenHeader(
                title = stringResource(R.string.categories_title),
                subtitle = stringResource(R.string.categories_subtitle),
                onBack = { viewModel.navigateTo("home") }
            )
        }

        item {
            val filterCalendar by viewModel.filterCalendar.collectAsState()
            val monthFormat = SimpleDateFormat("MMMM yyyy", Locale.getDefault())
            val monthText = monthFormat.format(filterCalendar.time)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { viewModel.changeMonth(-1) }) {
                    Icon(Icons.Default.ChevronLeft, contentDescription = "Prev", tint = MaterialTheme.colorScheme.onSurface)
                }
                Text(monthText, color = Color(0xFF2563EB), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                IconButton(onClick = { viewModel.changeMonth(1) }) {
                    Icon(Icons.Default.ChevronRight, contentDescription = "Next", tint = MaterialTheme.colorScheme.onSurface)
                }
            }
        }

        if (metrics.categoryTotals.isEmpty()) {
            item {
                Box(modifier = Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.categories_empty_month), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                }
            }
        } else {
            items(sortedCategories, key = { it.key }, contentType = { "category_row" }) { (cat, amt) ->
                val percent = if (totalSpent > 0) (amt / totalSpent) * 100 else 0.0
                val progressFraction = if (totalSpent > 0) (amt / totalSpent).toFloat().coerceIn(0f, 1f) else 0f

                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(cat, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text(formatInr(amt), color = Color(0xFFEF4444), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { progressFraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = Color(0xFF2563EB),
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(
                                R.string.categories_pct_of_monthly,
                                String.format(Locale.US, "%.1f", percent)
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 10.sp,
                            modifier = Modifier.align(Alignment.End)
                        )
                    }
                }
            }
        }
    }
}

// --------------------------------------------------------------------------
