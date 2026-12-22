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
import kotlinx.coroutines.delay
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

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var showManageTemplates by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    // Reset balance visibility back to hidden whenever app moves to background or leaves Home
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                viewModel.hideBalance()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.hideBalance()
        }
    }

    // Auto-hide revealed balances after 10 seconds; cancels cleanly if toggled hidden early
    LaunchedEffect(isBalanceHidden) {
        if (!isBalanceHidden) {
            delay(10_000L)
            viewModel.hideBalance()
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
                onSearchClick = { viewModel.openGlobalSearch(true) },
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

        // Compact 2x2 Quick Hub Grid
        item(key = "quick_hub_grid") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.hub_quick_section_label),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickHubTile(
                        title = stringResource(R.string.hub_udhaar_split),
                        subtitle = if (pendingUdhaarCount > 0) {
                            stringResource(R.string.hub_udhaar_split_sub, pendingUdhaarCount)
                        } else {
                            stringResource(R.string.hub_udhaar_split_clear)
                        },
                        icon = Icons.Default.Handshake,
                        accent = Color(0xFF10B981),
                        badgeCount = pendingUdhaarCount,
                        onClick = { viewModel.navigateTo("udhaar") },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("home_hub_udhaar")
                    )
                    QuickHubTile(
                        title = stringResource(R.string.home_savings_gullak),
                        subtitle = stringResource(R.string.hub_gullak_sub, savingsGoals.size),
                        icon = Icons.Default.Savings,
                        accent = Color(0xFFF59E0B),
                        badgeCount = savingsGoals.size,
                        onClick = { viewModel.navigateTo("goals") },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("home_hub_gullak")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickHubTile(
                        title = stringResource(R.string.home_smart_folder),
                        subtitle = stringResource(R.string.hub_smart_folder_sub),
                        icon = Icons.Default.FolderSpecial,
                        accent = Color(0xFF0EA5E9),
                        badgeCount = 5,
                        onClick = { viewModel.navigateTo("smart_folder") },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("home_hub_smart_folder")
                    )
                    QuickHubTile(
                        title = stringResource(R.string.home_partner_family),
                        subtitle = stringResource(R.string.hub_family_sub, familyMembers.size),
                        icon = Icons.Default.People,
                        accent = Color(0xFF8B5CF6),
                        badgeCount = familyMembers.size,
                        onClick = { viewModel.navigateTo("partner") },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("home_hub_family")
                    )
                }
            }
        }

        // Recent Activity Title
        item(key = "recent_title") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(top = 12.dp, bottom = 6.dp),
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

@Composable
private fun QuickHubTile(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    badgeCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.28f)),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 60.dp)
                .padding(horizontal = 11.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (badgeCount > 0) {
                Surface(
                    color = accent.copy(alpha = 0.15f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = if (badgeCount > 99) "99+" else "$badgeCount",
                        color = accent,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}
