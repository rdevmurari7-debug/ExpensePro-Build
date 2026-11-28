package com.rahuldevmurari.expensepro.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rahuldevmurari.expensepro.R
import com.rahuldevmurari.expensepro.ui.components.*
import com.rahuldevmurari.expensepro.ui.viewmodel.ExpenseViewModel
import kotlinx.coroutines.launch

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
    val allTransactions by viewModel.transactions.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val txTypeFilter by viewModel.txTypeFilter.collectAsState()
    val txAccountFilter by viewModel.txAccountFilter.collectAsState()
    val financeStartDate by viewModel.financeStartDate.collectAsState()
    val financeEndDate by viewModel.financeEndDate.collectAsState()

    var showManageTemplates by remember { mutableStateOf(false) }
    var showDateRangeDialog by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    val hasActiveSearchFilter = searchQuery.isNotBlank() ||
            txTypeFilter != "All" ||
            txAccountFilter != "All" ||
            (!financeStartDate.isNullOrBlank() && !financeEndDate.isNullOrBlank())

    val homeFilteredTransactions = remember(
        allTransactions,
        searchQuery,
        txTypeFilter,
        txAccountFilter,
        financeStartDate,
        financeEndDate
    ) {
        if (!hasActiveSearchFilter) emptyList()
        else allTransactions.filter { tx ->
            matchesTransactionFilters(
                tx = tx,
                query = searchQuery,
                typeFilter = txTypeFilter,
                accountFilter = txAccountFilter,
                startDate = financeStartDate,
                endDate = financeEndDate
            )
        }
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

        // Global Instant Search & Filter Bar
        item(key = "home_global_search") {
            TransactionSearchFilterBar(
                searchQuery = searchQuery,
                onSearchQueryChange = { viewModel.setSearchQuery(it) },
                typeFilter = txTypeFilter,
                onTypeFilterChange = { viewModel.setTxTypeFilter(it) },
                accountFilter = txAccountFilter,
                onAccountFilterChange = { viewModel.setTxAccountFilter(it) },
                startDate = financeStartDate,
                endDate = financeEndDate,
                onDateRangeClick = { showDateRangeDialog = true },
                onClearDateRange = { viewModel.clearFinanceDateRange() },
                onClearAllFilters = { viewModel.clearAllTxFilters() },
                resultCount = homeFilteredTransactions.size
            )
        }

        if (hasActiveSearchFilter) {
            item(key = "home_search_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${stringResource(R.string.home_search_results)} (${homeFilteredTransactions.size})",
                        color = Color(0xFF2563EB),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp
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
            if (homeFilteredTransactions.isEmpty()) {
                item(key = "home_search_empty") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.filter_no_matches),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp
                        )
                    }
                }
            } else {
                items(
                    items = homeFilteredTransactions.take(12),
                    key = { "search_${it.id}" }
                ) { tx ->
                    TransactionItemCard(
                        transaction = tx,
                        onEdit = { viewModel.openAddTransactionSheet(tx) },
                        onDelete = { viewModel.deleteTransaction(tx.id) }
                    )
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
                            "Added ${tpl.title} (${formatInr(tpl.amount)})"
                        } else {
                            "Saved offline: ${tpl.title} (${formatInr(tpl.amount)}) • Queued for sync"
                        }
                        val result = snackbarHostState.showSnackbar(
                            message = msg,
                            actionLabel = "Undo",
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
                            Text("${loans.size} Active loan commitments", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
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

    if (showDateRangeDialog) {
        FinanceDateRangeDialog(
            initialStartDate = financeStartDate,
            initialEndDate = financeEndDate,
            onDismiss = { showDateRangeDialog = false },
            onApplyRange = { start, end -> viewModel.setFinanceDateRange(start, end) },
            onClearRange = { viewModel.clearFinanceDateRange() }
        )
    }
}
