package com.rahuldevmurari.expensepro.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rahuldevmurari.expensepro.R
import com.rahuldevmurari.expensepro.ui.components.CHART_COLORS
import com.rahuldevmurari.expensepro.ui.components.DayTransactionsBottomSheet
import com.rahuldevmurari.expensepro.ui.components.DonutChart
import com.rahuldevmurari.expensepro.ui.components.InteractiveCalendarCard
import com.rahuldevmurari.expensepro.ui.components.TopExpenseCard
import com.rahuldevmurari.expensepro.ui.components.TransactionItemCard
import com.rahuldevmurari.expensepro.ui.components.TransactionSearchFilterBar
import com.rahuldevmurari.expensepro.ui.components.formatInr
import com.rahuldevmurari.expensepro.ui.components.matchesTransactionFilters
import com.rahuldevmurari.expensepro.ui.viewmodel.ExpenseViewModel
import com.rahuldevmurari.expensepro.util.MoneyAndDateUtils
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@Composable
fun FinanceScreen(
    viewModel: ExpenseViewModel
) {
    var selectedTab by remember { mutableStateOf("tx") } // "tx" or "an"
    val searchQuery by viewModel.searchQuery.collectAsState()
    val txTypeFilter by viewModel.txTypeFilter.collectAsState()
    val txAccountFilter by viewModel.txAccountFilter.collectAsState()
    val transactions by viewModel.transactions.collectAsState()
    val metrics by viewModel.metrics.collectAsState()
    val timeFilter by viewModel.analyticsTimeFilter.collectAsState()
    val accFilter by viewModel.analyticsAccountFilter.collectAsState()
    val financeStartDate by viewModel.financeStartDate.collectAsState()
    val financeEndDate by viewModel.financeEndDate.collectAsState()
    val upcoming by viewModel.upcoming.collectAsState()
    val loans by viewModel.loans.collectAsState()
    val budgets by viewModel.budgets.collectAsState()
    val filterCalendar by viewModel.filterCalendar.collectAsState()
    var showDateRangeDialog by remember { mutableStateOf(false) }
    var showCalendarPreview by remember { mutableStateOf(false) }
    val calYear = filterCalendar.get(Calendar.YEAR)
    val calMonth = filterCalendar.get(Calendar.MONTH)
    var selectedCalendarDay by remember(calYear, calMonth) { mutableStateOf<Int?>(null) }
    var activeDaySheetDay by remember(calYear, calMonth) { mutableStateOf<Int?>(null) }

    var debouncedSearchQuery by remember { mutableStateOf(searchQuery) }
    LaunchedEffect(searchQuery) {
        if (searchQuery.isBlank()) {
            debouncedSearchQuery = ""
        } else {
            kotlinx.coroutines.delay(200L)
            debouncedSearchQuery = searchQuery
        }
    }

    val filteredTxs by produceState(
        initialValue = emptyList<com.rahuldevmurari.expensepro.data.model.TransactionEntity>(),
        transactions,
        debouncedSearchQuery,
        txTypeFilter,
        txAccountFilter,
        financeStartDate,
        financeEndDate,
        showCalendarPreview,
        calYear,
        calMonth
    ) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            MoneyAndDateUtils.sortTransactionsDescending(
                transactions.filter { tx ->
                    val matchesBase = matchesTransactionFilters(
                        tx = tx,
                        query = debouncedSearchQuery,
                        typeFilter = txTypeFilter,
                        accountFilter = txAccountFilter,
                        startDate = financeStartDate,
                        endDate = financeEndDate
                    )
                    if (!matchesBase) return@filter false
                    if (showCalendarPreview && financeStartDate.isNullOrBlank() && financeEndDate.isNullOrBlank()) {
                        MoneyAndDateUtils.matchesYearMonth(tx.date, calYear, calMonth + 1, tx.timestamp)
                    } else {
                        true
                    }
                }
            )
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.finance_title),
                        color = MaterialTheme.colorScheme.onBackground,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.finance_subtitle),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    modifier = Modifier.wrapContentWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = Color(0xFF2563EB).copy(alpha = 0.12f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Color(0xFF2563EB).copy(alpha = 0.4f)),
                        modifier = Modifier
                            .wrapContentWidth()
                            .clickable { viewModel.openPdfDialog() }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.PictureAsPdf,
                                contentDescription = "PDF Passbook",
                                tint = Color(0xFF2563EB),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(R.string.finance_pdf_short),
                                color = Color(0xFF2563EB),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    Surface(
                        color = Color(0xFF10B981).copy(alpha = 0.12f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.4f)),
                        modifier = Modifier
                            .wrapContentWidth()
                            .clickable { viewModel.openExportDialog() }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.TableChart,
                                contentDescription = stringResource(R.string.settings_export_excel),
                                tint = Color(0xFF10B981),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(R.string.finance_excel_short),
                                color = Color(0xFF10B981),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }

        // Global Search Bar + Type/Account/Date Range Filter Chips
        item {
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
                resultCount = filteredTxs.size
            )
        }

        // Toggle Tabs: Transactions vs Analytics
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selectedTab == "tx") MaterialTheme.colorScheme.primary else Color.Transparent)
                        .clickable { selectedTab = "tx" }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.finance_tab_transactions),
                        color = if (selectedTab == "tx") Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selectedTab == "an") MaterialTheme.colorScheme.primary else Color.Transparent)
                        .clickable { selectedTab = "an" }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.finance_tab_analytics),
                        color = if (selectedTab == "an") Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (selectedTab == "tx") {
            // Compact Upcoming & Loans Preview Cards (moved cleanly from HomeScreen)
            item(key = "finance_upcoming_loans_row") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.35f)),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { viewModel.navigateTo("upcoming") }
                                .testTag("finance_upcoming_preview_card")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFFF59E0B).copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Schedule,
                                        contentDescription = stringResource(R.string.home_upcoming),
                                        tint = Color(0xFFF59E0B),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.home_upcoming),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = stringResource(R.string.finance_upcoming_preview_sub, upcoming.size),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 10.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Default.ChevronRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, Color(0xFF2563EB).copy(alpha = 0.35f)),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { viewModel.navigateTo("loans") }
                                .testTag("finance_loans_preview_card")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFF2563EB).copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AccountBalance,
                                        contentDescription = stringResource(R.string.home_loans_emis),
                                        tint = Color(0xFF2563EB),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.home_loans_emis),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = stringResource(R.string.finance_loans_preview_sub, loans.size),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 10.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Default.ChevronRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    // Compact scrollable Ledger Tools strip (keeps Categories, Budgets, Accounts, Merchants, Calendar 1-tap away)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AssistChip(
                            onClick = { viewModel.navigateTo("categories") },
                            label = { Text("${stringResource(R.string.finance_view_categories)} (${metrics.categoryTotals.size})", fontSize = 11.sp) },
                            leadingIcon = { Icon(Icons.Default.Category, null, modifier = Modifier.size(15.dp)) },
                            modifier = Modifier.testTag("finance_chip_categories")
                        )
                        AssistChip(
                            onClick = { viewModel.navigateTo("budgets") },
                            label = { Text("${stringResource(R.string.finance_view_budgets)} (${budgets.size})", fontSize = 11.sp) },
                            leadingIcon = { Icon(Icons.Default.PieChart, null, modifier = Modifier.size(15.dp)) },
                            modifier = Modifier.testTag("finance_chip_budgets")
                        )
                        AssistChip(
                            onClick = { viewModel.navigateTo("accounts") },
                            label = { Text(stringResource(R.string.finance_view_accounts), fontSize = 11.sp) },
                            leadingIcon = { Icon(Icons.Default.AccountBalanceWallet, null, modifier = Modifier.size(15.dp)) },
                            modifier = Modifier.testTag("finance_chip_accounts")
                        )
                        AssistChip(
                            onClick = { viewModel.navigateTo("merchants") },
                            label = { Text("${stringResource(R.string.finance_view_merchants)} (${metrics.merchantTotals.size})", fontSize = 11.sp) },
                            leadingIcon = { Icon(Icons.Default.Storefront, null, modifier = Modifier.size(15.dp)) },
                            modifier = Modifier.testTag("finance_chip_merchants")
                        )
                        FilterChip(
                            selected = showCalendarPreview,
                            onClick = { showCalendarPreview = !showCalendarPreview },
                            label = { Text(stringResource(R.string.finance_view_calendar), fontSize = 11.sp) },
                            leadingIcon = { Icon(Icons.Default.CalendarMonth, null, modifier = Modifier.size(15.dp)) },
                            modifier = Modifier.testTag("finance_chip_calendar")
                        )
                        AssistChip(
                            onClick = {
                                viewModel.requireFeatureOrShowUpgrade(com.rahuldevmurari.expensepro.data.model.FeatureKeys.CASHFLOW_FORECAST) {
                                    viewModel.navigateTo("cashflow_forecast")
                                }
                            },
                            label = { Text(stringResource(R.string.cashflow_chip), fontSize = 11.sp) },
                            leadingIcon = { Icon(Icons.Default.TrendingUp, null, modifier = Modifier.size(15.dp)) },
                            modifier = Modifier.testTag("finance_chip_cashflow")
                        )
                    }
                }
            }

            if (showCalendarPreview) {
                item(key = "finance_calendar_view") {
                    InteractiveCalendarCard(
                        calendar = filterCalendar,
                        transactions = transactions,
                        selectedDay = selectedCalendarDay,
                        onPrevMonth = { viewModel.changeMonth(-1) },
                        onNextMonth = { viewModel.changeMonth(1) },
                        onSelectMonthYear = { yr, m -> viewModel.setMonthAndYear(yr, m) },
                        onTodayClick = {
                            val today = Calendar.getInstance()
                            viewModel.jumpToTodayMonth()
                            selectedCalendarDay = today.get(Calendar.DAY_OF_MONTH)
                        },
                        onDayClick = { day ->
                            selectedCalendarDay = day
                            activeDaySheetDay = day
                        }
                    )
                }
            }

            item(key = "tx_month_vs_month") {
                MonthVsMonthCategoryCard(metrics = metrics)
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(stringResource(R.string.finance_ledger_list), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text("${filteredTxs.size}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                }
            }

            if (filteredTxs.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(stringResource(R.string.filter_no_matches), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                    }
                }
            } else {
                items(
                    items = filteredTxs,
                    key = { it.id },
                    contentType = { "tx_row" }
                ) { tx ->
                    TransactionItemCard(
                        transaction = tx,
                        onEdit = { viewModel.openAddTransactionSheet(tx) },
                        onDelete = { viewModel.deleteTransaction(tx.id) }
                    )
                }
            }
        } else {
            // Analytics View
            item {
                Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                    // Time Horizon Filter
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            "Month" to stringResource(R.string.finance_horizon_month),
                            "Year" to stringResource(R.string.finance_horizon_year),
                            "FYear" to stringResource(R.string.finance_horizon_fyear),
                            "Lifetime" to stringResource(R.string.finance_horizon_lifetime)
                        ).forEach { (filterKey, label) ->
                            val isSel = timeFilter == filterKey
                            Surface(
                                color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(20.dp),
                                border = BorderStroke(1.dp, if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                                modifier = Modifier.clickable { viewModel.setAnalyticsTimeFilter(filterKey) }
                            ) {
                                Text(
                                    text = label,
                                    color = if (isSel) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Summary 2-column cards
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(stringResource(R.string.finance_money_in), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                Text(formatInr(metrics.moneyInAccount + metrics.moneyInCash), color = Color(0xFF10B981), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(stringResource(R.string.finance_money_out), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                Text(formatInr(metrics.moneyOutAccount + metrics.moneyOutCash), color = Color(0xFFEF4444), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Net Flow Card
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(stringResource(R.string.finance_net_flow), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Text(
                                formatInr(metrics.netSavedMonth),
                                color = if (metrics.netSavedMonth >= 0) MaterialTheme.colorScheme.onSurface else Color(0xFFEF4444),
                                fontSize = 20.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // 3-Way Scope Breakdown Card (Personal / Family / Business)
                    val personalAmt = metrics.scopeExpenseTotals["personal"] ?: 0.0
                    val familyAmt = metrics.scopeExpenseTotals["family"] ?: 0.0
                    val businessAmt = metrics.scopeExpenseTotals["business"] ?: 0.0
                    val scopeTotal = (personalAmt + familyAmt + businessAmt).coerceAtLeast(0.0)
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("finance_scope_breakdown_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.finance_scope_breakdown_title),
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            listOf(
                                Triple(stringResource(R.string.filter_personal), personalAmt, Color(0xFF2563EB)),
                                Triple(stringResource(R.string.filter_family), familyAmt, Color(0xFF10B981)),
                                Triple(stringResource(R.string.filter_business), businessAmt, Color(0xFFF59E0B))
                            ).forEach { (label, amt, col) ->
                                val frac = if (scopeTotal > 0.0) (amt / scopeTotal).toFloat().coerceIn(0f, 1f) else 0f
                                val pct = if (scopeTotal > 0.0) (amt / scopeTotal) * 100.0 else 0.0
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "$label (${String.format(Locale.US, "%.0f", pct)}%)",
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            text = formatInr(amt),
                                            color = col,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { frac },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(5.dp)
                                            .clip(RoundedCornerShape(3.dp)),
                                        color = col,
                                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                }

                SafeToSpendMeterCard(
                    metrics = metrics,
                    onUpdateMonthlyLimit = { viewModel.updateMonthlySpendLimit(it) },
                    onOpenAnalyticsClick = {}
                )

                MonthVsMonthCategoryCard(metrics = metrics)

                MonthlyAndYearlyComparisonCard(metrics = metrics)

                Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                    Spacer(modifier = Modifier.height(12.dp))

                    // Donut Chart Card
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(stringResource(R.string.finance_spending_trend), color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(12.dp))
                            DonutChart(data = metrics.categoryTotals)
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Category Breakdown Bars
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(stringResource(R.string.finance_breakdown), color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(14.dp))

                            val totalSpent = metrics.moneyOutAccount + metrics.moneyOutCash
                            if (metrics.categoryTotals.isEmpty()) {
                                Text(stringResource(R.string.finance_no_spending), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                            } else {
                                metrics.categoryTotals.entries.sortedByDescending { it.value }.forEachIndexed { idx, (cat, amt) ->
                                    val percent = if (totalSpent > 0) (amt / totalSpent) * 100 else 0.0
                                    val progressFraction = if (totalSpent > 0) (amt / totalSpent).toFloat().coerceIn(0f, 1f) else 0f
                                    val barColor = CHART_COLORS[idx % CHART_COLORS.size]

                                    Column(modifier = Modifier.padding(vertical = 6.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(cat, color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                            Text(formatInr(amt), color = Color(0xFFEF4444), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        LinearProgressIndicator(
                                            progress = { progressFraction },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(6.dp)
                                                .clip(RoundedCornerShape(3.dp)),
                                            color = barColor,
                                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = stringResource(
                                                R.string.finance_pct_of_total,
                                                String.format(java.util.Locale.US, "%.1f", percent)
                                            ),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontSize = 9.sp,
                                            modifier = Modifier.align(Alignment.End)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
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

    activeDaySheetDay?.let { dayNum ->
        val monthYearLabel = remember(calYear, calMonth, Locale.getDefault()) {
            val fmt = SimpleDateFormat("MMMM yyyy", Locale.getDefault())
            val c = Calendar.getInstance().apply {
                set(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.YEAR, calYear)
                set(Calendar.MONTH, calMonth)
            }
            fmt.format(c.time)
        }
        val isoDate = remember(calYear, calMonth, dayNum) {
            String.format(Locale.US, "%04d-%02d-%02d", calYear, calMonth + 1, dayNum)
        }
        val dayTxs = remember(transactions, calYear, calMonth, dayNum) {
            transactions.filter { tx ->
                MoneyAndDateUtils.matchesYearMonth(tx.date, calYear, calMonth + 1, tx.timestamp) &&
                    MoneyAndDateUtils.extractDayOfMonth(tx.date, tx.timestamp) == dayNum
            }
        }
        DayTransactionsBottomSheet(
            dayNumber = dayNum,
            monthYearLabel = monthYearLabel,
            formattedDateStr = isoDate,
            transactions = dayTxs,
            onAddEntryOnDate = { dateStr ->
                activeDaySheetDay = null
                viewModel.openAddTransactionSheet(prefilledDate = dateStr)
            },
            onEditTx = { tx -> viewModel.openAddTransactionSheet(tx) },
            onDeleteTx = { id -> viewModel.deleteTransaction(id) },
            onDismiss = { activeDaySheetDay = null }
        )
    }
}
