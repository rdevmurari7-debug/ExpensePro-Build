package com.rahuldevmurari.expensepro.ui.screens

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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.rahuldevmurari.expensepro.R
import com.rahuldevmurari.expensepro.ui.components.*
import com.rahuldevmurari.expensepro.ui.viewmodel.ExpenseViewModel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(
    viewModel: ExpenseViewModel
) {
    val metrics by viewModel.metrics.collectAsState()
    val isBalanceHidden by viewModel.isBalanceHidden.collectAsState()
    val filterCalendar by viewModel.filterCalendar.collectAsState()
    val budgets by viewModel.budgets.collectAsState()
    val subscriptions by viewModel.subscriptions.collectAsState()
    val loans by viewModel.loans.collectAsState()
    val upcoming by viewModel.upcoming.collectAsState()
    val userName by viewModel.userName.collectAsState()
    val familyMembers by viewModel.familyMembers.collectAsState()
    val isNetworkAvailable by viewModel.isNetworkAvailable.collectAsState()
    val pendingSyncCount by viewModel.pendingSyncCount.collectAsState()
    val isSyncingNow by viewModel.isSyncingNow.collectAsState()
    val lastSyncTime by viewModel.lastSyncTime.collectAsState()
    val udhaarList by viewModel.udhaarList.collectAsState()
    val savingsGoals by viewModel.savingsGoals.collectAsState()
    val quickTemplates by viewModel.quickTemplates.collectAsState()
    val pendingUpiReminders by viewModel.pendingUpiReminders.collectAsState()

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var showManageTemplates by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        viewModel.refreshPendingUpiReminders()
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPendingUpiReminders()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val pendingUdhaarCount = udhaarList.count { !it.isSettled }
    val totalAlertsCount = upcoming.size + pendingSyncCount + subscriptions.size + pendingUdhaarCount

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 88.dp)
        ) {
        item(key = "top_bar") {
            ExpenseTopBar(
                userName = userName,
                notificationCount = totalAlertsCount,
                onEditUserName = { newName -> viewModel.updateUserName(newName) },
                onInstallClick = { viewModel.openInstallApkDialog() },
                onHelpClick = { viewModel.navigateTo("help") },
                onNotificationClick = { viewModel.navigateTo("notifications") }
            )
        }

        item(key = "sync_banner") {
            OfflineSyncStatusBanner(
                isNetworkAvailable = isNetworkAvailable,
                pendingSyncCount = pendingSyncCount,
                isSyncingNow = isSyncingNow,
                lastSyncTime = lastSyncTime,
                onSyncNowClick = { viewModel.syncNow() }
            )
        }

        if (pendingUpiReminders.isNotEmpty()) {
            item(key = "pending_upi_entry_card") {
                val latest = pendingUpiReminders.first()
                val timeLabel = remember(latest.timestamp) {
                    SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(latest.timestamp))
                }
                val payeeTitle = latest.payee.ifBlank { latest.sourceApp.ifBlank { "UPI" } }

                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .testTag("home_pending_upi_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFF59E0B).copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.NotificationsActive,
                                        contentDescription = stringResource(R.string.home_pending_upi_title),
                                        tint = Color(0xFFF59E0B),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.home_pending_upi_title),
                                            color = Color(0xFFF59E0B),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                        if (pendingUpiReminders.size > 1) {
                                            Surface(
                                                color = Color(0xFFF59E0B).copy(alpha = 0.16f),
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Text(
                                                    text = stringResource(
                                                        R.string.home_pending_upi_more_count,
                                                        pendingUpiReminders.size - 1
                                                    ),
                                                    color = Color(0xFFF59E0B),
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = payeeTitle,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = stringResource(
                                            R.string.home_pending_upi_meta,
                                            latest.sourceApp.ifBlank { "UPI" },
                                            timeLabel
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Text(
                                text = formatInr(latest.amount),
                                color = Color(0xFFEF4444),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { viewModel.dismissPendingUpiReminder(latest.id) },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 40.dp)
                                    .testTag("pending_upi_dismiss_btn")
                            ) {
                                Text(
                                    text = stringResource(R.string.home_pending_upi_dismiss_btn),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                            Button(
                                onClick = { viewModel.openAddTransactionFromPendingUpi(latest.id) },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .weight(1.3f)
                                    .heightIn(min = 40.dp)
                                    .testTag("pending_upi_save_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AddCircleOutline,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.home_pending_upi_save_btn),
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        item(key = "net_worth") {
            NetWorthCard(
                netWorth = metrics.totalNetWorth,
                balanceAccount = metrics.balanceAccount,
                balanceCash = metrics.balanceCash,
                isBalanceHidden = isBalanceHidden,
                onToggleVisibility = { viewModel.toggleBalanceVisibility() }
            )
        }

        item(key = "monthly_flow") {
            MonthlyFlowCard(
                calendar = filterCalendar,
                onPrevMonth = { viewModel.changeMonth(-1) },
                onNextMonth = { viewModel.changeMonth(1) },
                moneyInAcc = metrics.moneyInAccount,
                moneyInCash = metrics.moneyInCash,
                moneyOutAcc = metrics.moneyOutAccount,
                moneyOutCash = metrics.moneyOutCash,
                netSaved = metrics.netSavedMonth
            )
        }

        // 1-Tap Quick Templates (Roz ke Kharche)
        item(key = "quick_templates_row") {
            QuickTemplatesHomeRow(
                templates = quickTemplates,
                onApplyTemplate = { tpl ->
                    val addedTx = viewModel.applyQuickTemplate(tpl)
                    coroutineScope.launch {
                        snackbarHostState.currentSnackbarData?.dismiss()
                        val msg = if (isNetworkAvailable) {
                            context.getString(R.string.home_quick_added_msg, tpl.title, formatInr(tpl.amount))
                        } else {
                            context.getString(R.string.home_quick_saved_offline_msg, tpl.title, formatInr(tpl.amount))
                        }
                        val result = snackbarHostState.showSnackbar(
                            message = msg,
                            actionLabel = context.getString(R.string.action_undo),
                            duration = SnackbarDuration.Short
                        )
                        if (result == SnackbarResult.ActionPerformed) {
                            viewModel.deleteTransaction(addedTx.id)
                        }
                    }
                },
                onOpenManage = { showManageTemplates = true }
            )
        }

        // Dashboard 2x2 Grid
        item(key = "dashboard_grid") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DashboardStatCard(
                        title = stringResource(R.string.home_savings_gullak),
                        icon = Icons.Default.Savings,
                        count = savingsGoals.size,
                        subtitle = stringResource(R.string.home_savings_gullak_sub),
                        onClick = { viewModel.navigateTo("goals") },
                        modifier = Modifier.weight(1f)
                    )
                    DashboardStatCard(
                        title = stringResource(R.string.home_smart_folder),
                        icon = Icons.Default.FolderSpecial,
                        count = 9,
                        subtitle = stringResource(R.string.home_smart_folder_sub),
                        onClick = { viewModel.navigateTo("smart_folder") },
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DashboardStatCard(
                        title = stringResource(R.string.home_categories),
                        icon = Icons.Default.Category,
                        count = metrics.categoryTotals.size,
                        subtitle = if (metrics.categoryTotals.isNotEmpty()) stringResource(R.string.home_categories_tracked) else stringResource(R.string.home_categories_empty),
                        onClick = { viewModel.navigateTo("categories") },
                        modifier = Modifier.weight(1f)
                    )
                    DashboardStatCard(
                        title = stringResource(R.string.home_budgets),
                        icon = Icons.Default.PieChart,
                        count = budgets.size,
                        subtitle = stringResource(R.string.home_budgets_sub),
                        onClick = { viewModel.navigateTo("budgets") },
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DashboardStatCard(
                        title = stringResource(R.string.home_merchants),
                        icon = Icons.Default.Storefront,
                        count = metrics.merchantTotals.size,
                        subtitle = stringResource(R.string.home_merchants_sub),
                        onClick = { viewModel.navigateTo("merchants") },
                        modifier = Modifier.weight(1f)
                    )
                    DashboardStatCard(
                        title = stringResource(R.string.home_subscriptions),
                        icon = Icons.Default.Sync,
                        count = subscriptions.size,
                        subtitle = stringResource(R.string.home_subscriptions_sub),
                        onClick = { viewModel.navigateTo("subscriptions") },
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DashboardStatCard(
                        title = stringResource(R.string.home_accounts),
                        icon = Icons.Default.AccountBalanceWallet,
                        count = 3,
                        subtitle = stringResource(R.string.home_accounts_sub),
                        onClick = { viewModel.navigateTo("accounts") },
                        modifier = Modifier.weight(1f)
                    )
                    TopExpenseCard(
                        category = metrics.topExpenseCategory,
                        amount = metrics.topExpenseAmount,
                        onClick = { viewModel.navigateTo("categories") },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Calendar View
        item(key = "calendar_view") {
            CalendarGridCard(
                calendar = filterCalendar,
                transactions = metrics.monthTransactions,
                onDayClick = { day ->
                    viewModel.setSelectedDayForTx(day)
                }
            )
        }

        // Upcoming and Partner Row
        item(key = "upcoming_partner_row") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DashboardStatCard(
                    title = stringResource(R.string.home_upcoming),
                    icon = Icons.Default.Schedule,
                    count = upcoming.size,
                    subtitle = stringResource(R.string.home_upcoming_sub),
                    onClick = { viewModel.navigateTo("upcoming") },
                    modifier = Modifier.weight(1f)
                )
                DashboardStatCard(
                    title = stringResource(R.string.home_partner_family),
                    icon = Icons.Default.People,
                    count = familyMembers.size,
                    subtitle = stringResource(R.string.home_partner_family_sub),
                    onClick = { viewModel.navigateTo("partner") },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Loans & EMIs Row
        item(key = "loans_and_help_row") {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(16.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp)
                    .clickable { viewModel.navigateTo("loans") }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AccountBalance,
                            contentDescription = null,
                            tint = Color(0xFF2563EB),
                            modifier = Modifier.size(24.dp)
                        )
                        Column {
                            Text(stringResource(R.string.home_loans_emis), color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text(stringResource(R.string.home_loans_active_sub, loans.size), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                        }
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = "${loans.size}",
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        // Recent Activity Title
        item(key = "recent_title") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(top = 16.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.home_recent_activity),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Text(
                    text = stringResource(R.string.action_view_all),
                    color = Color(0xFF3B82F6),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable { viewModel.navigateTo("finance") }
                )
            }
        }

        // Recent Activity List (limit 6)
        if (metrics.monthTransactions.isEmpty()) {
            item(key = "empty_recent") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(stringResource(R.string.home_no_transactions), color = Color(0xFF6B7280), fontSize = 13.sp)
                }
            }
        } else {
            items(
                items = metrics.monthTransactions.take(6),
                key = { it.id }
            ) { tx ->
                TransactionItemCard(
                    transaction = tx,
                    onEdit = { viewModel.openAddTransactionSheet(tx) },
                    onDelete = { viewModel.deleteTransaction(tx.id) }
                )
            }
        }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = 84.dp)
        )
    }

    if (showManageTemplates) {
        ManageQuickTemplatesDialog(
            templates = quickTemplates,
            onSave = { title, amount, category, account, icon ->
                viewModel.saveQuickTemplate(
                    title = title,
                    amount = amount,
                    category = category,
                    accountType = account,
                    icon = icon
                )
            },
            onDelete = { id -> viewModel.deleteQuickTemplate(id) },
            onDismiss = { showManageTemplates = false }
        )
    }
}
