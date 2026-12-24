package com.rahuldevmurari.expensepro.ui.viewmodel

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.rahuldevmurari.expensepro.BuildConfig
import com.rahuldevmurari.expensepro.R
import com.rahuldevmurari.expensepro.data.model.AdminConfig
import com.rahuldevmurari.expensepro.data.model.AppSubscriptionConfig
import com.rahuldevmurari.expensepro.data.model.BillSplitEntity
import com.rahuldevmurari.expensepro.data.model.BudgetEntity
import com.rahuldevmurari.expensepro.data.model.ByajEntry
import com.rahuldevmurari.expensepro.data.model.CategoryComparisonDiff
import com.rahuldevmurari.expensepro.data.model.CategorySplit
import com.rahuldevmurari.expensepro.data.model.CreditCardBill
import com.rahuldevmurari.expensepro.data.model.FamilyGroup
import com.rahuldevmurari.expensepro.data.model.FamilyInvite
import com.rahuldevmurari.expensepro.data.model.FeatureKeys
import com.rahuldevmurari.expensepro.data.model.FuelLog
import com.rahuldevmurari.expensepro.data.model.InvestmentItem
import com.rahuldevmurari.expensepro.data.model.LoanEntity
import com.rahuldevmurari.expensepro.data.model.MedicalBillItem
import com.rahuldevmurari.expensepro.data.model.MonthComparisonPoint
import com.rahuldevmurari.expensepro.data.model.PaymentRecord
import com.rahuldevmurari.expensepro.data.model.PaymentRequest
import com.rahuldevmurari.expensepro.data.model.QuickTemplate
import com.rahuldevmurari.expensepro.data.model.RecurringEntry
import com.rahuldevmurari.expensepro.data.model.RefundWatchlistItem
import com.rahuldevmurari.expensepro.data.model.SavingsGoal
import com.rahuldevmurari.expensepro.data.model.ShoppingListEntity
import com.rahuldevmurari.expensepro.data.model.SinkingFundItem
import com.rahuldevmurari.expensepro.data.model.SubscriptionEntity
import com.rahuldevmurari.expensepro.data.model.TransactionEntity
import com.rahuldevmurari.expensepro.data.model.TripWalletEntity
import com.rahuldevmurari.expensepro.data.model.UdhaarEntry
import com.rahuldevmurari.expensepro.data.model.UdhaarPaymentRecord
import com.rahuldevmurari.expensepro.data.model.UpcomingEntity
import com.rahuldevmurari.expensepro.data.model.UserSubscriptionProfile
import com.rahuldevmurari.expensepro.data.model.UtilityMeterReading
import com.rahuldevmurari.expensepro.data.model.VehicleDocument
import com.rahuldevmurari.expensepro.data.model.WarrantyItem
import com.rahuldevmurari.expensepro.data.repository.ExpenseRepository
import com.rahuldevmurari.expensepro.data.repository.FirestoreSyncManager
import com.rahuldevmurari.expensepro.util.StartupSafety
import com.rahuldevmurari.expensepro.util.ApkInstallerUtil
import com.rahuldevmurari.expensepro.util.BackupDataBundle
import com.rahuldevmurari.expensepro.util.ExpenseWorkScheduler
import com.rahuldevmurari.expensepro.util.GithubReleaseInfo
import com.rahuldevmurari.expensepro.util.ImageCompressorUtil
import com.rahuldevmurari.expensepro.util.MoneyAndDateUtils
import com.rahuldevmurari.expensepro.util.NotificationHelper
import com.rahuldevmurari.expensepro.util.OfflineMediaSyncWorker
import com.rahuldevmurari.expensepro.util.SharedPaymentTextParser
import com.rahuldevmurari.expensepro.util.SmartFoldersHelper
import com.rahuldevmurari.expensepro.util.WarrantyVaultHelper
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

import androidx.compose.runtime.Immutable
import com.rahuldevmurari.expensepro.util.FormatUtils

@Immutable
data class MonthlyMetrics(
    val totalNetWorth: Double = 0.0,
    val balanceAccount: Double = 0.0,
    val balanceCash: Double = 0.0,
    val balanceCreditCard: Double = 0.0,
    val moneyInAccount: Double = 0.0,
    val moneyInCash: Double = 0.0,
    val moneyOutAccount: Double = 0.0,
    val moneyOutCash: Double = 0.0,
    val netSavedMonth: Double = 0.0,
    val categoryTotals: Map<String, Double> = emptyMap(),
    val merchantTotals: Map<String, Double> = emptyMap(),
    val topExpenseCategory: String = "",
    val topExpenseAmount: Double = 0.0,
    val monthTransactions: List<TransactionEntity> = emptyList(),
    val prevMonthIncome: Double = 0.0,
    val prevMonthExpense: Double = 0.0,
    val todaySpend: Double = 0.0,
    val safeDailySpendLimit: Double = 0.0,
    val remainingDaysInMonth: Int = 1,
    val monthlySpendLimit: Double = 30000.0,
    val last6MonthsTrend: List<MonthComparisonPoint> = emptyList(),
    val currentYearExpense: Double = 0.0,
    val prevYearExpense: Double = 0.0,
    val prevMonthCategoryTotals: Map<String, Double> = emptyMap(),
    val categoryComparisons: List<CategoryComparisonDiff> = emptyList(),
    val recentFiveTransactions: List<TransactionEntity> = emptyList()
)

class ExpenseViewModel(private val repository: ExpenseRepository) : ViewModel() {

    init {
        try {
            repository.startCloudSync()
            repository.appContext?.let { ctx ->
                ExpenseWorkScheduler.enqueueRescheduleAllRemindersIfNeeded(ctx)
            }
        } catch (t: Throwable) {
            StartupSafety.recordException("ExpenseViewModel", "Failed to start centralized Firestore sync", t)
        }
    }

    override fun onCleared() {
        try {
            repository.stopCloudSync()
        } catch (t: Throwable) {
            StartupSafety.recordException("ExpenseViewModel", "Failed to stop centralized Firestore sync", t)
        }
        super.onCleared()
    }

    // 100% Real-time Offline-First Firebase Firestore Streams (served immediately from local cache)
    val transactions: StateFlow<List<TransactionEntity>> = repository.allTransactions
    val budgets: StateFlow<List<BudgetEntity>> = repository.allBudgets
    val subscriptions: StateFlow<List<SubscriptionEntity>> = repository.allSubscriptions
    val loans: StateFlow<List<LoanEntity>> = repository.allLoans
    val upcoming: StateFlow<List<UpcomingEntity>> = repository.allUpcoming
    val udhaarList: StateFlow<List<UdhaarEntry>> = repository.udhaarList
    val savingsGoals: StateFlow<List<SavingsGoal>> = repository.savingsGoals
    val quickTemplates: StateFlow<List<QuickTemplate>> = repository.quickTemplates
    val recurringEntries: StateFlow<List<RecurringEntry>> = repository.recurringEntries
    val fuelLogs: StateFlow<List<FuelLog>> = repository.fuelLogs
    val warrantyItems: StateFlow<List<WarrantyItem>> = repository.warrantyItems
    val investments: StateFlow<List<InvestmentItem>> = repository.investments
    val creditCardBills: StateFlow<List<CreditCardBill>> = repository.creditCardBills
    val vehicleDocs: StateFlow<List<VehicleDocument>> = repository.vehicleDocs
    val billSplits: StateFlow<List<BillSplitEntity>> = repository.billSplits
    val subscriptionConfig: StateFlow<AppSubscriptionConfig> = repository.subscriptionConfig
    val currentUserProfile: StateFlow<UserSubscriptionProfile> = repository.currentUserProfile
    val allUsersForAdmin: StateFlow<List<UserSubscriptionProfile>> = repository.allUsersForAdmin
    val pendingFamilyInvites: StateFlow<List<FamilyInvite>> = repository.pendingFamilyInvites
    val sentFamilyInvites: StateFlow<List<FamilyInvite>> = repository.sentFamilyInvites
    val myPaymentRequests: StateFlow<List<PaymentRequest>> = repository.myPaymentRequests
    val allPaymentRequestsForAdmin: StateFlow<List<PaymentRequest>> = repository.allPaymentRequestsForAdmin
    val myPaymentRecords: StateFlow<List<PaymentRecord>> = repository.myPaymentRecords
    val allPaymentRecordsForAdmin: StateFlow<List<PaymentRecord>> = repository.allPaymentRecordsForAdmin
    val activeFamilyGroup: StateFlow<FamilyGroup?> = repository.activeFamilyGroup
    val familyMembers: StateFlow<List<String>> = repository.familyMembers

    private val _pendingDeepLinkInvite = MutableStateFlow<FamilyInvite?>(null)
    val pendingDeepLinkInvite: StateFlow<FamilyInvite?> = _pendingDeepLinkInvite.asStateFlow()

    private val _deepLinkInviteMessage = MutableStateFlow<String?>(null)
    val deepLinkInviteMessage: StateFlow<String?> = _deepLinkInviteMessage.asStateFlow()

    private val _isFamilyActionLoading = MutableStateFlow(false)
    val isFamilyActionLoading: StateFlow<Boolean> = _isFamilyActionLoading.asStateFlow()

    private val _highlightedWarrantyId = MutableStateFlow<String?>(null)
    val highlightedWarrantyId: StateFlow<String?> = _highlightedWarrantyId.asStateFlow()

    private val _lockedFeaturePrompt = MutableStateFlow<String?>(null)
    val lockedFeaturePrompt: StateFlow<String?> = _lockedFeaturePrompt.asStateFlow()

    private val _editingSubscription = MutableStateFlow<SubscriptionEntity?>(null)
    val editingSubscription: StateFlow<SubscriptionEntity?> = _editingSubscription.asStateFlow()

    // User Profile & Cloud Status State
    val userName: StateFlow<String> = repository.userDisplayName
    val myUpiId: StateFlow<String> = repository.myUpiId
    val familyCode: StateFlow<String> = repository.familyCode
    val monthlySpendLimit: StateFlow<Double> = repository.monthlySpendLimit

    val isNetworkAvailable: StateFlow<Boolean> = repository.isNetworkAvailable
    val isCloudConnected: StateFlow<Boolean> = repository.isCloudConnected
    val pendingSyncCount: StateFlow<Int> = repository.pendingSyncCount
    val lastSyncTime: StateFlow<String> = repository.lastSyncTime
    val isSyncingNow: StateFlow<Boolean> = repository.isSyncingNow

    private val _isPdfDialogOpen = MutableStateFlow(false)
    val isPdfDialogOpen: StateFlow<Boolean> = _isPdfDialogOpen.asStateFlow()

    // UI state (in-memory except Dark/Light theme preference)
    private val _currentScreen = MutableStateFlow("home")
    val currentScreen: StateFlow<String> = _currentScreen.asStateFlow()

    private val _isDarkTheme = MutableStateFlow(repository.isDarkTheme())
    val isDarkTheme: StateFlow<Boolean> = _isDarkTheme.asStateFlow()

    // Always start hidden on fresh app launch (never persisted to disk for privacy)
    private val _isBalanceHidden = MutableStateFlow(true)
    val isBalanceHidden: StateFlow<Boolean> = _isBalanceHidden.asStateFlow()

    private val _filterCalendar = MutableStateFlow(Calendar.getInstance())
    val filterCalendar: StateFlow<Calendar> = _filterCalendar.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _txTypeFilter = MutableStateFlow("All") // All, Debit, Credit, Transfer
    val txTypeFilter: StateFlow<String> = _txTypeFilter.asStateFlow()

    private val _txAccountFilter = MutableStateFlow("All") // All, Bank, Cash, Credit Card
    val txAccountFilter: StateFlow<String> = _txAccountFilter.asStateFlow()

    // Custom Date Range Filter for Finance Tab & Exports ("yyyy-MM-dd")
    private val _financeStartDate = MutableStateFlow<String?>(null)
    val financeStartDate: StateFlow<String?> = _financeStartDate.asStateFlow()

    private val _financeEndDate = MutableStateFlow<String?>(null)
    val financeEndDate: StateFlow<String?> = _financeEndDate.asStateFlow()

    // Analytics sub-view filter
    private val _analyticsTimeFilter = MutableStateFlow("Month") // Month, Year, FYear, Lifetime
    val analyticsTimeFilter: StateFlow<String> = _analyticsTimeFilter.asStateFlow()

    private val _analyticsAccountFilter = MutableStateFlow("All") // All, Cash
    val analyticsAccountFilter: StateFlow<String> = _analyticsAccountFilter.asStateFlow()

    // Modals & BottomSheet State
    private val _isTxSheetOpen = MutableStateFlow(false)
    val isTxSheetOpen: StateFlow<Boolean> = _isTxSheetOpen.asStateFlow()

    private val _editingTransaction = MutableStateFlow<TransactionEntity?>(null)
    val editingTransaction: StateFlow<TransactionEntity?> = _editingTransaction.asStateFlow()

    private val _prefilledDateForTx = MutableStateFlow<String?>(null)
    val prefilledDateForTx: StateFlow<String?> = _prefilledDateForTx.asStateFlow()

    private val _prefilledScopeForTx = MutableStateFlow("personal")
    val prefilledScopeForTx: StateFlow<String> = _prefilledScopeForTx.asStateFlow()

    private val _prefilledAmountForTx = MutableStateFlow<Double?>(null)
    val prefilledAmountForTx: StateFlow<Double?> = _prefilledAmountForTx.asStateFlow()

    private val _prefilledNoteForTx = MutableStateFlow<String?>(null)
    val prefilledNoteForTx: StateFlow<String?> = _prefilledNoteForTx.asStateFlow()

    private val _prefilledTypeForTx = MutableStateFlow<String?>(null)
    val prefilledTypeForTx: StateFlow<String?> = _prefilledTypeForTx.asStateFlow()

    private val _prefilledTripIdForTx = MutableStateFlow<String?>(null)
    val prefilledTripIdForTx: StateFlow<String?> = _prefilledTripIdForTx.asStateFlow()

    val tripWallets: StateFlow<List<TripWalletEntity>> = repository.tripWallets
    val shoppingLists: StateFlow<List<ShoppingListEntity>> = repository.shoppingLists
    val utilityMeters: StateFlow<List<UtilityMeterReading>> = repository.utilityMeters
    val refundWatchlist: StateFlow<List<RefundWatchlistItem>> = repository.refundWatchlist
    val byajEntries: StateFlow<List<ByajEntry>> = repository.byajEntries
    val sinkingFunds: StateFlow<List<SinkingFundItem>> = repository.sinkingFunds
    val medicalBills: StateFlow<List<MedicalBillItem>> = repository.medicalBills
    val lowBalanceThreshold: StateFlow<Double> = repository.lowBalanceThreshold

    private val _isGlobalSearchOpen = MutableStateFlow(false)
    val isGlobalSearchOpen: StateFlow<Boolean> = _isGlobalSearchOpen.asStateFlow()

    private val _isBankStatementSheetOpen = MutableStateFlow(false)
    val isBankStatementSheetOpen: StateFlow<Boolean> = _isBankStatementSheetOpen.asStateFlow()

    private val _isBudgetDialogOpen = MutableStateFlow(false)
    val isBudgetDialogOpen: StateFlow<Boolean> = _isBudgetDialogOpen.asStateFlow()

    private val _isSubDialogOpen = MutableStateFlow(false)
    val isSubDialogOpen: StateFlow<Boolean> = _isSubDialogOpen.asStateFlow()

    private val _isLoanDialogOpen = MutableStateFlow(false)
    val isLoanDialogOpen: StateFlow<Boolean> = _isLoanDialogOpen.asStateFlow()

    private val _isUpcomingDialogOpen = MutableStateFlow(false)
    val isUpcomingDialogOpen: StateFlow<Boolean> = _isUpcomingDialogOpen.asStateFlow()

    private val _isExportDialogOpen = MutableStateFlow(false)
    val isExportDialogOpen: StateFlow<Boolean> = _isExportDialogOpen.asStateFlow()

    private val _isInstallApkDialogOpen = MutableStateFlow(false)
    val isInstallApkDialogOpen: StateFlow<Boolean> = _isInstallApkDialogOpen.asStateFlow()

    private val _latestReleaseInfo = MutableStateFlow<GithubReleaseInfo?>(null)
    val latestReleaseInfo: StateFlow<GithubReleaseInfo?> = _latestReleaseInfo.asStateFlow()

    private val _isCheckingUpdate = MutableStateFlow(false)
    val isCheckingUpdate: StateFlow<Boolean> = _isCheckingUpdate.asStateFlow()

    private val _updateCheckStatusMessage = MutableStateFlow<String?>(null)
    val updateCheckStatusMessage: StateFlow<String?> = _updateCheckStatusMessage.asStateFlow()

    private var hasAutoCheckedUpdateThisSession = false

    private val _selectedDayForTx = MutableStateFlow<Int?>(null)
    val selectedDayForTx: StateFlow<Int?> = _selectedDayForTx.asStateFlow()

    // Computed Monthly Metrics + Comparison + Safe-to-Spend
    val metrics: StateFlow<MonthlyMetrics> = combine(
        transactions,
        filterCalendar,
        budgets,
        monthlySpendLimit
    ) { txList, cal, budgetList, customSpendLimit ->
        val targetMonth = cal.get(Calendar.MONTH) // 0-indexed
        val targetYear = cal.get(Calendar.YEAR)

        val prevCal = Calendar.getInstance().apply {
            time = cal.time
            add(Calendar.MONTH, -1)
        }
        val prevMonth = prevCal.get(Calendar.MONTH)
        val prevYear = prevCal.get(Calendar.YEAR)

        val todayStr = FormatUtils.formatIso(Date())

        var totalCash = 0.0
        var totalBank = 0.0
        var totalCC = 0.0

        var mInAcc = 0.0
        var mInCash = 0.0
        var mOutAcc = 0.0
        var mOutCash = 0.0

        var prevMonthIn = 0.0
        var prevMonthOut = 0.0
        var todayOut = 0.0
        var curYearOut = 0.0
        var prevYearOut = 0.0

        val monthTxs = mutableListOf<TransactionEntity>()
        val catMap = mutableMapOf<String, Double>()
        val prevCatMap = mutableMapOf<String, Double>()
        val merchantMap = mutableMapOf<String, Double>()

        val sixMonthsList = mutableListOf<Pair<String, String>>()
        for (i in 5 downTo 0) {
            val c = Calendar.getInstance().apply {
                time = cal.time
                add(Calendar.MONTH, -i)
            }
            val ym = String.format(Locale.US, "%04d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1)
            val lbl = FormatUtils.formatShortMonth(c)
            sixMonthsList.add(ym to lbl)
        }
        val monthIncomeMap = mutableMapOf<String, Double>()
        val monthExpenseMap = mutableMapOf<String, Double>()

        txList.forEach { tx ->
            val amt = tx.amount
            when (tx.type) {
                "Income" -> {
                    when (tx.account) {
                        "Cash" -> totalCash += amt
                        "Credit Card" -> totalCC += amt
                        else -> totalBank += amt
                    }
                }
                "Expense" -> {
                    when (tx.account) {
                        "Cash" -> totalCash -= amt
                        "Credit Card" -> totalCC -= amt
                        else -> totalBank -= amt
                    }
                }
                "Transfer" -> {
                    val parts = tx.account.split("->", "→").map { it.trim() }
                    val fromAcc = parts.getOrNull(0)?.ifBlank { "Bank" } ?: "Bank"
                    val toAcc = parts.getOrNull(1)?.takeIf { it.isNotBlank() } ?: run {
                        when {
                            tx.category.contains("Cash", ignoreCase = true) && fromAcc != "Cash" -> "Cash"
                            tx.category.contains("Credit Card", ignoreCase = true) && fromAcc != "Credit Card" -> "Credit Card"
                            fromAcc == "Bank" -> "Cash"
                            else -> "Bank"
                        }
                    }

                    when (fromAcc) {
                        "Cash" -> totalCash -= amt
                        "Credit Card" -> totalCC -= amt
                        else -> totalBank -= amt
                    }
                    when (toAcc) {
                        "Cash" -> totalCash += amt
                        "Credit Card" -> totalCC += amt
                        else -> totalBank += amt
                    }
                }
            }

            val parsedDate = com.rahuldevmurari.expensepro.util.MoneyAndDateUtils.parseDateParts(tx.date)
            val txYear = parsedDate?.year
            val txMonth1 = parsedDate?.month

            if (tx.type == "Expense" && (parsedDate?.toIsoString() == todayStr || tx.date == todayStr)) {
                todayOut += amt
            }

            if (txYear != null && txMonth1 != null) {
                val ymKey = String.format(Locale.US, "%04d-%02d", txYear, txMonth1)
                if (tx.type == "Income") {
                    monthIncomeMap[ymKey] = (monthIncomeMap[ymKey] ?: 0.0) + amt
                } else if (tx.type == "Expense") {
                    monthExpenseMap[ymKey] = (monthExpenseMap[ymKey] ?: 0.0) + amt
                }
                if (tx.type == "Expense") {
                    if (txYear == targetYear) curYearOut += amt
                    if (txYear == targetYear - 1) prevYearOut += amt
                }
            }

            val matchesMonth = com.rahuldevmurari.expensepro.util.MoneyAndDateUtils.matchesYearMonth(
                tx.date, targetYear, targetMonth + 1, tx.timestamp
            )

            val matchesPrevMonth = com.rahuldevmurari.expensepro.util.MoneyAndDateUtils.matchesYearMonth(
                tx.date, prevYear, prevMonth + 1, 0L
            )

            if (matchesPrevMonth) {
                if (tx.type == "Income") prevMonthIn += amt
                else if (tx.type == "Expense") {
                    prevMonthOut += amt
                    val splits = tx.categorySplits
                    if (!splits.isNullOrEmpty()) {
                        splits.forEach { sp ->
                            if (sp.amount > 0.0) {
                                prevCatMap[sp.category] = (prevCatMap[sp.category] ?: 0.0) + sp.amount
                            }
                        }
                    } else {
                        prevCatMap[tx.category] = (prevCatMap[tx.category] ?: 0.0) + amt
                    }
                }
            }

            if (matchesMonth) {
                monthTxs.add(tx)
                if (tx.type == "Income") {
                    if (tx.account == "Cash") mInCash += amt else mInAcc += amt
                } else if (tx.type == "Expense") {
                    if (tx.account == "Cash") mOutCash += amt else mOutAcc += amt
                    val splits = tx.categorySplits
                    if (!splits.isNullOrEmpty()) {
                        splits.forEach { sp ->
                            if (sp.amount > 0.0) {
                                catMap[sp.category] = (catMap[sp.category] ?: 0.0) + sp.amount
                            }
                        }
                    } else {
                        catMap[tx.category] = (catMap[tx.category] ?: 0.0) + amt
                    }
                    if (tx.note.isNotBlank()) {
                        merchantMap[tx.note] = (merchantMap[tx.note] ?: 0.0) + amt
                    }
                }
            }
        }

        var topCat = ""
        var topAmt = 0.0
        catMap.forEach { (cat, amt) ->
            if (amt > topAmt) {
                topAmt = amt
                topCat = cat
            }
        }

        val totalMonthExpense = mOutAcc + mOutCash
        val netSaved = (mInAcc + mInCash) - totalMonthExpense
        val netWorth = totalBank + totalCash + totalCC

        val targetYm = String.format(Locale.US, "%04d-%02d", targetYear, targetMonth + 1)
        val sumOfMonthBudgets = budgetList.filter { it.budgetMonth == targetYm }.sumOf { it.limit }
        val effectiveMonthlyLimit = if (sumOfMonthBudgets > 0.0) sumOfMonthBudgets else customSpendLimit

        val nowCal = Calendar.getInstance()
        val maxDaysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val currentDayOfMonth = if (nowCal.get(Calendar.YEAR) == targetYear && nowCal.get(Calendar.MONTH) == targetMonth) {
            nowCal.get(Calendar.DAY_OF_MONTH)
        } else {
            1
        }
        val remainingDays = (maxDaysInMonth - currentDayOfMonth + 1).coerceAtLeast(1)
        val spentBeforeToday = (totalMonthExpense - todayOut).coerceAtLeast(0.0)
        val remainingPoolForTodayOnwards = (effectiveMonthlyLimit - spentBeforeToday).coerceAtLeast(0.0)
        val safeDaily = remainingPoolForTodayOnwards / remainingDays

        val trendPoints = sixMonthsList.map { (ym, lbl) ->
            MonthComparisonPoint(
                monthLabel = lbl,
                yearMonth = ym,
                income = monthIncomeMap[ym] ?: 0.0,
                expense = monthExpenseMap[ym] ?: 0.0
            )
        }

        val allComparisonCats = (catMap.keys + prevCatMap.keys).distinct()
        val catComparisons = allComparisonCats.map { cat ->
            val cur = catMap[cat] ?: 0.0
            val prev = prevCatMap[cat] ?: 0.0
            CategoryComparisonDiff(
                category = cat,
                currentMonthAmount = cur,
                previousMonthAmount = prev,
                diffAmount = cur - prev
            )
        }.filter { kotlin.math.abs(it.diffAmount) >= 1.0 }
            .sortedByDescending { kotlin.math.abs(it.diffAmount) }

        val sortedMonthTxs = com.rahuldevmurari.expensepro.util.MoneyAndDateUtils.sortTransactionsDescending(monthTxs)
        MonthlyMetrics(
            totalNetWorth = netWorth,
            balanceAccount = totalBank + totalCC,
            balanceCash = totalCash,
            balanceCreditCard = totalCC,
            moneyInAccount = mInAcc,
            moneyInCash = mInCash,
            moneyOutAccount = mOutAcc,
            moneyOutCash = mOutCash,
            netSavedMonth = netSaved,
            categoryTotals = catMap,
            merchantTotals = merchantMap,
            topExpenseCategory = topCat,
            topExpenseAmount = topAmt,
            monthTransactions = sortedMonthTxs,
            prevMonthIncome = prevMonthIn,
            prevMonthExpense = prevMonthOut,
            todaySpend = todayOut,
            safeDailySpendLimit = safeDaily,
            remainingDaysInMonth = remainingDays,
            monthlySpendLimit = effectiveMonthlyLimit,
            last6MonthsTrend = trendPoints,
            currentYearExpense = curYearOut,
            prevYearExpense = prevYearOut,
            prevMonthCategoryTotals = prevCatMap,
            categoryComparisons = catComparisons,
            recentFiveTransactions = sortedMonthTxs.take(5)
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, MonthlyMetrics())

    // Actions
    fun navigateTo(screen: String) {
        _currentScreen.value = screen
    }

    fun updateUserName(newName: String) {
        val cleaned = newName.trim()
        if (cleaned.isNotEmpty()) {
            repository.setUserName(cleaned)
        }
    }

    fun refreshUserName() {
        repository.triggerManualCloudSync()
    }

    fun syncNow() {
        repository.triggerManualCloudSync()
    }

    fun saveFcmToken(token: String) {
        repository.saveFcmToken(token)
    }

    fun deleteFcmToken(token: String) {
        repository.deleteFcmToken(token)
    }

    fun stopSyncOnSignOut() {
        val ctx = repository.appContext
        if (ctx != null) {
            val savedToken = ctx.getSharedPreferences("expensepro_fcm_prefs", android.content.Context.MODE_PRIVATE)
                .getString("last_token", null)
            if (!savedToken.isNullOrBlank()) {
                repository.deleteFcmToken(savedToken)
            }
            ctx.getSharedPreferences("expensepro_fcm_prefs", android.content.Context.MODE_PRIVATE)
                .edit()
                .remove("last_token")
                .apply()
        }
        repository.stopCloudSync()
    }

    fun updateFamilyCode(newCode: String) {
        val cleaned = newCode.trim().uppercase()
        if (cleaned.isNotEmpty()) {
            repository.setFamilyCode(cleaned)
        }
    }

    fun addFamilyMember(name: String, relation: String, phone: String) {
        val cleanedName = name.trim()
        if (cleanedName.isEmpty()) return
        val entry = "$cleanedName|${relation.trim().ifEmpty { "Family" }}|${phone.trim()}"
        repository.syncFamilyMemberAdded(entry)
    }

    fun removeFamilyMember(entry: String) {
        repository.syncFamilyMemberRemoved(entry)
    }

    fun toggleTransactionScope(tx: TransactionEntity) {
        val isCurrentlyShared = tx.scope.equals("shared", ignoreCase = true) || tx.scope.equals("family", ignoreCase = true)
        val nextScope = if (isCurrentlyShared) "personal" else "family"
        val updatedRemarks = if (!isCurrentlyShared && tx.remarks.isBlank()) userName.value else tx.remarks
        repository.updateTransaction(tx.copy(scope = nextScope, remarks = updatedRemarks))
    }

    fun toggleTheme() {
        val next = !_isDarkTheme.value
        _isDarkTheme.value = next
        repository.setDarkTheme(next)
    }

    fun toggleBalanceVisibility() {
        _isBalanceHidden.value = !_isBalanceHidden.value
    }

    fun hideBalance() {
        _isBalanceHidden.value = true
    }

    fun changeMonth(offset: Int) {
        val newCal = Calendar.getInstance().apply {
            time = _filterCalendar.value.time
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, offset)
        }
        _filterCalendar.value = newCal
    }

    fun setMonthAndYear(year: Int, monthZeroIndexed: Int) {
        val maxYear = Calendar.getInstance().get(Calendar.YEAR) + 25
        val newCal = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.YEAR, year.coerceIn(2015, maxYear))
            set(Calendar.MONTH, monthZeroIndexed.coerceIn(0, 11))
        }
        _filterCalendar.value = newCal
    }

    fun jumpToTodayMonth() {
        _filterCalendar.value = Calendar.getInstance()
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setTxTypeFilter(filter: String) {
        _txTypeFilter.value = filter
    }

    fun setTxAccountFilter(filter: String) {
        _txAccountFilter.value = filter
    }

    fun clearAllTxFilters() {
        _searchQuery.value = ""
        _txTypeFilter.value = "All"
        _txAccountFilter.value = "All"
        _financeStartDate.value = null
        _financeEndDate.value = null
    }

    fun setFinanceDateRange(startDate: String, endDate: String) {
        val (s, e) = if (startDate <= endDate) startDate to endDate else endDate to startDate
        _financeStartDate.value = s
        _financeEndDate.value = e
    }

    fun clearFinanceDateRange() {
        _financeStartDate.value = null
        _financeEndDate.value = null
    }

    fun updateMyUpiId(upiId: String) {
        repository.setMyUpiId(upiId)
    }

    fun setAnalyticsTimeFilter(filter: String) {
        _analyticsTimeFilter.value = filter
    }

    fun setAnalyticsAccountFilter(filter: String) {
        _analyticsAccountFilter.value = filter
    }

    fun openAddTransactionSheet(
        tx: TransactionEntity? = null,
        prefilledDate: String? = null,
        prefilledScope: String = "personal",
        prefilledAmount: Double? = null,
        prefilledNote: String? = null,
        prefilledType: String? = null,
        prefilledTripId: String? = null
    ) {
        _editingTransaction.value = tx
        _prefilledDateForTx.value = prefilledDate
        val normalizedScope = if (prefilledScope.equals("shared", ignoreCase = true)) "family" else prefilledScope
        _prefilledScopeForTx.value = tx?.scope ?: normalizedScope
        _prefilledAmountForTx.value = if (tx == null) prefilledAmount else null
        _prefilledNoteForTx.value = if (tx == null) prefilledNote else null
        _prefilledTypeForTx.value = if (tx == null) prefilledType else null
        _prefilledTripIdForTx.value = if (tx == null) prefilledTripId else tx.tripId
        _isTxSheetOpen.value = true
    }

    fun closeTransactionSheet() {
        _isTxSheetOpen.value = false
        _editingTransaction.value = null
        _prefilledDateForTx.value = null
        _prefilledScopeForTx.value = "personal"
        _prefilledAmountForTx.value = null
        _prefilledNoteForTx.value = null
        _prefilledTypeForTx.value = null
        _prefilledTripIdForTx.value = null
    }

    fun openGlobalSearch(isOpen: Boolean) {
        if (isOpen) {
            requireFeatureOrShowUpgrade(FeatureKeys.GLOBAL_SEARCH) {
                _isGlobalSearchOpen.value = true
            }
        } else {
            _isGlobalSearchOpen.value = false
        }
    }

    fun openBankStatementSheet(isOpen: Boolean) {
        if (isOpen) {
            requireFeatureOrShowUpgrade(FeatureKeys.BANK_STATEMENT_IMPORT) {
                _isBankStatementSheetOpen.value = true
            }
        } else {
            _isBankStatementSheetOpen.value = false
        }
    }

    /**
     * Parses bank debit SMS or UPI payment text shared to ExpensePro via ACTION_SEND
     * and opens AddTransactionBottomSheet pre-filled with amount and note/payee.
     * Never auto-saves without explicit user confirmation.
     */
    fun openAddTransactionFromSharedText(sharedText: String) {
        val parsed = SharedPaymentTextParser.parse(sharedText)
        navigateTo("home")
        openAddTransactionSheet(
            tx = null,
            prefilledDate = null,
            prefilledScope = "personal",
            prefilledAmount = parsed.amount,
            prefilledNote = parsed.note.ifBlank { null }
        )
    }

    fun openBudgetDialog(isOpen: Boolean) {
        _isBudgetDialogOpen.value = isOpen
    }

    fun openSubDialog(isOpen: Boolean, existing: SubscriptionEntity? = null) {
        _editingSubscription.value = if (isOpen) existing else null
        _isSubDialogOpen.value = isOpen
    }

    fun isCurrentUserAdmin(): Boolean {
        val authEmail = runCatching {
            com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.email
        }.getOrNull()
        return AdminConfig.isAdminEmail(authEmail) || currentUserProfile.value.isAdmin()
    }

    fun canAccessFeature(featureKey: String): Boolean {
        if (isCurrentUserAdmin()) return true
        return currentUserProfile.value.isFeatureAllowed(featureKey, subscriptionConfig.value)
    }

    fun requireFeatureOrShowUpgrade(featureKey: String, onAllowed: () -> Unit) {
        if (canAccessFeature(featureKey)) {
            onAllowed()
        } else {
            _lockedFeaturePrompt.value = featureKey
        }
    }

    fun openUpgradePlanSheet(featureKey: String = "upgrade") {
        _lockedFeaturePrompt.value = featureKey
    }

    fun dismissUpgradeSheet() {
        _lockedFeaturePrompt.value = null
    }

    fun openLoanDialog(isOpen: Boolean) {
        _isLoanDialogOpen.value = isOpen
    }

    fun openUpcomingDialog(isOpen: Boolean) {
        _isUpcomingDialogOpen.value = isOpen
    }

    fun openExportDialog() {
        _isExportDialogOpen.value = true
    }

    fun closeExportDialog() {
        _isExportDialogOpen.value = false
    }

    fun openInstallApkDialog() {
        _isInstallApkDialogOpen.value = true
    }

    fun closeInstallApkDialog() {
        val currentInfo = _latestReleaseInfo.value
        val ctx = repository.appContext
        if (ctx != null && currentInfo != null && currentInfo.isUpdateAvailable) {
            ApkInstallerUtil.markUpdateDismissedOrHandled(ctx, currentInfo.cleanVersion)
        }
        _isInstallApkDialogOpen.value = false
    }

    fun checkForAppUpdate(
        isManual: Boolean,
        onResultMessage: ((String) -> Unit)? = null
    ) {
        if (!isManual && hasAutoCheckedUpdateThisSession) return
        if (_isCheckingUpdate.value) return
        hasAutoCheckedUpdateThisSession = true
        _isCheckingUpdate.value = true

        viewModelScope.launch {
            val ctx = repository.appContext
            val installedVersionName = ApkInstallerUtil.getInstalledVersionName(ctx)
            val result = ApkInstallerUtil.checkLatestRelease(installedVersionName)
            _isCheckingUpdate.value = false
            result.onSuccess { info ->
                _latestReleaseInfo.value = info
                if (ctx != null) {
                    ApkInstallerUtil.recordCheckedRelease(ctx, info)
                }
                if (info.isUpdateAvailable) {
                    val statusMsg = "Update available: v$installedVersionName → v${info.cleanVersion}"
                    _updateCheckStatusMessage.value = statusMsg
                    if (isManual) {
                        _isInstallApkDialogOpen.value = true
                    } else if (ctx == null || ApkInstallerUtil.shouldShowStartupUpdatePopup(ctx, info)) {
                        _isInstallApkDialogOpen.value = true
                    }
                } else {
                    val statusMsg = "Your app is already updated (v$installedVersionName)"
                    _updateCheckStatusMessage.value = statusMsg
                    if (isManual) {
                        onResultMessage?.invoke(statusMsg)
                    }
                }
            }.onFailure { err ->
                val errorMsg = "Unable to check updates: ${err.message ?: "No internet connection"}"
                if (isManual) {
                    _updateCheckStatusMessage.value = errorMsg
                    onResultMessage?.invoke(errorMsg)
                }
            }
        }
    }

    fun setSelectedDayForTx(day: Int?) {
        _selectedDayForTx.value = day
    }

    private fun notifyIfSavedOffline(itemLabel: String) {
        if (!isNetworkAvailable.value) {
            val ctx = repository.appContext ?: return
            Handler(Looper.getMainLooper()).post {
                Toast.makeText(
                    ctx,
                    "$itemLabel saved offline • Will sync automatically when connected",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    // --- Direct Firestore CRUD Dispatches (works online & offline via persistent cache) ---

    fun addTransaction(tx: TransactionEntity) {
        if (MoneyAndDateUtils.isFutureIsoDate(tx.date)) {
            val ctx = repository.appContext
            if (ctx != null) {
                Handler(Looper.getMainLooper()).post {
                    Toast.makeText(
                        ctx,
                        ctx.getString(R.string.tx_future_date_error),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
            return
        }
        repository.insertTransaction(tx)
    }

    fun saveTransaction(
        id: String?,
        amount: Double,
        type: String,
        category: String,
        note: String,
        account: String,
        date: String,
        scope: String,
        tags: String = "",
        location: String = "",
        remarks: String = "",
        fuelVehicleName: String? = null,
        fuelOdometerKm: Double? = null,
        fuelQuantity: Double? = null,
        fuelUnit: String = "L",
        receiptLocalFileName: String = "",
        receiptCloudUrl: String = "",
        tripId: String? = null,
        categorySplits: List<CategorySplit>? = null
    ) {
        if (MoneyAndDateUtils.isFutureIsoDate(date)) {
            val ctx = repository.appContext
            if (ctx != null) {
                Handler(Looper.getMainLooper()).post {
                    Toast.makeText(
                        ctx,
                        ctx.getString(R.string.tx_future_date_error),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
            return
        }
        val nowMs = System.currentTimeMillis()
        val finalId = id ?: ("tx_" + nowMs)
        val existingTx = _editingTransaction.value?.takeIf { it.id == id }
        val preservedTimestamp = existingTx?.timestamp ?: nowMs
        val isFamilyScope = scope.equals("family", ignoreCase = true) || scope.equals("shared", ignoreCase = true)
        val normalizedScope = if (isFamilyScope) "family" else "personal"
        val finalRemarks = if (isFamilyScope && remarks.isBlank()) userName.value else remarks
        val finalReceiptLocal = receiptLocalFileName.ifBlank { existingTx?.receiptLocalFileName.orEmpty() }
        val finalReceiptCloud = receiptCloudUrl.ifBlank { existingTx?.receiptCloudUrl.orEmpty() }
        val cleanSplits = categorySplits?.filter { it.category.isNotBlank() && it.amount > 0.0 }?.takeIf { it.size >= 2 }
        val tx = TransactionEntity(
            id = finalId,
            amount = amount,
            type = type,
            category = category,
            note = note,
            account = account,
            date = date,
            scope = normalizedScope,
            tags = tags,
            location = location,
            remarks = finalRemarks,
            timestamp = preservedTimestamp,
            receiptLocalFileName = finalReceiptLocal,
            receiptCloudUrl = finalReceiptCloud,
            tripId = tripId?.takeIf { it.isNotBlank() },
            categorySplits = if (type == "Expense") cleanSplits else null
        )
        repository.insertTransaction(tx)
        if (finalReceiptLocal.isNotBlank()) {
            val ctx = repository.appContext
            if (ctx != null) {
                val file = com.rahuldevmurari.expensepro.util.ImageCompressorUtil.getAttachmentFile(
                    ctx,
                    com.rahuldevmurari.expensepro.util.OfflineMediaSyncWorker.MODULE_RECEIPTS,
                    finalReceiptLocal
                )
                if (file != null && file.exists()) {
                    com.rahuldevmurari.expensepro.util.OfflineMediaSyncWorker.enqueueMediaUpload(
                        context = ctx,
                        module = com.rahuldevmurari.expensepro.util.OfflineMediaSyncWorker.MODULE_RECEIPTS,
                        itemId = finalId,
                        localFile = file,
                        mimeType = "image/jpeg"
                    )
                }
            }
        }
        if (id == null && type == "Expense") {
            triggerInstantExpenseAlerts(tx)
        }
        val hasFuel = !fuelVehicleName.isNullOrBlank() && fuelOdometerKm != null && fuelOdometerKm > 0.0 && fuelQuantity != null && fuelQuantity > 0.0
        if (hasFuel) {
            saveFuelLog(
                vehicleName = fuelVehicleName!!,
                odometerKm = fuelOdometerKm!!,
                fuelQuantity = fuelQuantity!!,
                unit = fuelUnit,
                amount = amount,
                date = date,
                transactionId = finalId,
                suppressOfflineToast = true
            )
        }
        repository.refreshHomeWidget()
        notifyIfSavedOffline(if (hasFuel) "Transaction & Fuel Log" else "Transaction")
        closeTransactionSheet()
    }

    fun batchImportStatementRows(
        rows: List<com.rahuldevmurari.expensepro.util.ParsedStatementRow>,
        targetAccount: String
    ): Int {
        val selected = rows.filter { it.selected && it.amount > 0.0 && it.date.isNotBlank() }
        if (selected.isEmpty()) return 0
        val baseTs = System.currentTimeMillis()
        selected.forEachIndexed { idx, row ->
            val tx = TransactionEntity(
                id = "tx_imp_${baseTs}_$idx",
                amount = MoneyAndDateUtils.roundTo2(row.amount),
                type = if (row.type.equals("Income", ignoreCase = true)) "Income" else "Expense",
                category = row.category.ifBlank {
                    if (row.type.equals("Income", ignoreCase = true)) "💰 Money In / Credit" else "📌 Misc / Other"
                },
                note = row.note.trim().take(180),
                account = targetAccount.ifBlank { "Bank" },
                date = row.date,
                scope = "personal",
                tags = "#imported",
                location = "",
                remarks = "Bank statement import",
                timestamp = baseTs + idx
            )
            repository.insertTransaction(tx)
        }
        repository.refreshHomeWidget()
        notifyIfSavedOffline("${selected.size} imported transactions")
        return selected.size
    }

    private fun triggerInstantExpenseAlerts(tx: TransactionEntity) {
        val ctx = repository.appContext ?: return
        if (tx.type != "Expense") return

        // 1. High Expense Alert
        NotificationHelper.notifyHighExpense(ctx, tx.amount, tx.category, tx.note, txId = tx.id)

        // 2. Budget 80% / 100% Instant Alert
        val txYm = tx.date.take(7)
        val matchingBudget = budgets.value.firstOrNull {
            it.category.equals(tx.category, ignoreCase = true) && it.budgetMonth == txYm
        }
        if (matchingBudget != null && matchingBudget.limit > 0.0) {
            val prevSpent = transactions.value
                .filter { it.id != tx.id && it.type == "Expense" && it.category.equals(tx.category, ignoreCase = true) && it.date.startsWith(txYm) }
                .sumOf { it.amount }
            val newSpent = prevSpent + tx.amount
            val prevPct = ((prevSpent / matchingBudget.limit) * 100).toInt()
            val newPct = ((newSpent / matchingBudget.limit) * 100).toInt()
            if (newPct >= 100 && prevPct < 100) {
                NotificationHelper.notifyBudgetAlert(ctx, tx.category, newSpent, matchingBudget.limit, newPct)
            } else if (newPct >= 80 && prevPct < 80) {
                NotificationHelper.notifyBudgetAlert(ctx, tx.category, newSpent, matchingBudget.limit, newPct)
            }
        }

        // 3. Low Balance Alert (Cash < threshold or Bank < threshold)
        val currentMetrics = metrics.value
        if (tx.account.equals("Cash", ignoreCase = true)) {
            val projectedCash = currentMetrics.balanceCash - tx.amount
            NotificationHelper.notifyLowBalance(ctx, "Cash", projectedCash)
        } else if (tx.account.equals("Bank", ignoreCase = true)) {
            val projectedBank = currentMetrics.balanceAccount - tx.amount
            NotificationHelper.notifyLowBalance(ctx, "Bank", projectedBank)
        }
    }

    fun deleteTransaction(id: String) {
        repository.deleteTransaction(id)
        repository.refreshHomeWidget()
    }

    fun saveBudget(category: String, limit: Double) {
        val monthFormat = SimpleDateFormat("yyyy-MM", Locale.getDefault())
        val month = monthFormat.format(_filterCalendar.value.time)
        val budget = BudgetEntity(
            id = "bg_" + System.currentTimeMillis(),
            category = category,
            limit = limit,
            budgetMonth = month
        )
        repository.insertBudget(budget)
        _isBudgetDialogOpen.value = false
    }

    fun deleteBudget(id: String) {
        repository.deleteBudget(id)
    }

    fun getAvailableAccountNames(): List<String> {
        val result = LinkedHashSet<String>()
        result.add("Bank")
        result.add("Cash")
        result.add("Credit Card")
        creditCardBills.value.forEach { card ->
            if (card.cardName.isNotBlank()) {
                val label = if (card.last4Digits.isNotBlank()) "${card.cardName} (••${card.last4Digits})" else card.cardName
                result.add(label)
            }
        }
        transactions.value.forEach { tx ->
            if (tx.account.isNotBlank()) result.add(tx.account.trim())
        }
        return result.toList()
    }

    fun saveSubscription(
        name: String,
        amount: Double,
        cycleMonths: Int,
        startDate: String,
        endDate: String,
        existingId: String? = null,
        brandId: String = "",
        brandDomain: String = "",
        category: String = "",
        planName: String = "",
        customDays: Int = 0,
        paymentAccount: String = "Bank",
        reminder: Boolean = true,
        notes: String = "",
        customLogoLocalPath: String = "",
        customLogoCloudUrl: String = ""
    ) {
        val previous = existingId?.let { id -> subscriptions.value.firstOrNull { it.id == id } }
        val resolvedId = existingId ?: ("sub_" + System.currentTimeMillis())
        val cycleLabel = com.rahuldevmurari.expensepro.data.model.SubscriptionCatalog.cycleLabelFor(cycleMonths, customDays)
        val sub = SubscriptionEntity(
            id = resolvedId,
            name = name.trim(),
            amount = amount,
            cycleMonths = cycleMonths.coerceAtLeast(1),
            cycleLabel = cycleLabel,
            startDate = startDate,
            endDate = endDate,
            reminder = reminder,
            scope = previous?.scope ?: "personal",
            brandId = brandId.trim(),
            brandDomain = com.rahuldevmurari.expensepro.data.model.SubscriptionCatalog.normalizeDomain(brandDomain),
            category = category.trim(),
            planName = planName.trim(),
            customDays = customDays.coerceAtLeast(0),
            paymentAccount = paymentAccount.trim().ifBlank { "Bank" },
            notes = notes.trim(),
            customLogoLocalPath = customLogoLocalPath.trim(),
            customLogoCloudUrl = customLogoCloudUrl.trim(),
            lastPaidDate = previous?.lastPaidDate.orEmpty()
        )
        repository.insertSubscription(sub)
        repository.appContext?.let { ctx ->
            if (sub.reminder) {
                ExpenseWorkScheduler.scheduleSubscriptionReminders(ctx, sub)
            } else {
                ExpenseWorkScheduler.cancelSubscriptionReminders(ctx, sub.id)
            }
            if (sub.customLogoLocalPath.isNotBlank() && sub.customLogoCloudUrl.isBlank()) {
                val localFile = java.io.File(sub.customLogoLocalPath)
                if (localFile.exists() && localFile.length() > 0L) {
                    OfflineMediaSyncWorker.enqueueMediaUpload(
                        ctx,
                        OfflineMediaSyncWorker.MODULE_SUBSCRIPTION_LOGOS,
                        sub.id,
                        localFile,
                        "image/jpeg"
                    )
                }
            }
        }
        _editingSubscription.value = null
        _isSubDialogOpen.value = false
    }

    fun markSubscriptionPaidRenewed(sub: SubscriptionEntity): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val today = sdf.format(Date())
        val baseStart = if (sub.endDate.isNotBlank()) sub.endDate else today
        val nextDue = com.rahuldevmurari.expensepro.data.model.SubscriptionCatalog.computeNextRenewalDate(
            startDateIso = baseStart,
            cycleMonths = sub.cycleMonths,
            customDays = sub.customDays
        )
        if (sub.amount > 0.0) {
            val planSuffix = if (sub.planName.isNotBlank()) " (${sub.planName})" else ""
            val tx = TransactionEntity(
                id = "tx_sub_${System.currentTimeMillis()}",
                amount = sub.amount,
                type = "Expense",
                category = "📱 Subscriptions",
                note = "${sub.name}$planSuffix Renewal",
                account = sub.paymentAccount.ifBlank { "Bank" },
                date = today,
                scope = sub.scope,
                tags = "subscription",
                timestamp = System.currentTimeMillis()
            )
            repository.insertTransaction(tx)
            triggerInstantExpenseAlerts(tx)
        }
        val renewed = sub.copy(
            startDate = baseStart,
            endDate = nextDue,
            lastPaidDate = today
        )
        repository.insertSubscription(renewed)
        repository.appContext?.let { ctx ->
            if (renewed.reminder) {
                ExpenseWorkScheduler.scheduleSubscriptionReminders(ctx, renewed)
            } else {
                ExpenseWorkScheduler.cancelSubscriptionReminders(ctx, renewed.id)
            }
        }
        return nextDue
    }

    fun deleteSubscription(id: String) {
        val existing = subscriptions.value.firstOrNull { it.id == id }
        if (existing != null && existing.customLogoLocalPath.isNotBlank()) {
            runCatching { java.io.File(existing.customLogoLocalPath).delete() }
        }
        repository.deleteSubscription(id)
        repository.appContext?.let { ctx ->
            ExpenseWorkScheduler.cancelSubscriptionReminders(ctx, id)
        }
    }

    fun saveLoan(name: String, type: String, amount: Double, emi: Double, tenure: Int, startDate: String) {
        val safeDueDay = MoneyAndDateUtils.parseDateParts(startDate)?.day?.coerceIn(1, 31) ?: 1
        val loan = LoanEntity(
            id = "ln_" + System.currentTimeMillis(),
            name = name.trim(),
            type = type.trim(),
            amount = amount,
            emi = emi,
            tenureMonths = tenure.coerceAtLeast(1),
            startDate = startDate.trim(),
            remainingPrincipal = amount,
            emiDueDay = safeDueDay,
            nextDueDate = startDate.trim(),
            reminderEnabled = true,
            autoAdvanceMonthly = true
        )
        saveLoanEntity(loan)
    }

    fun saveLoanEntity(loan: LoanEntity, previousDueDate: String = "") {
        val existing = loans.value.firstOrNull { it.id == loan.id }
        val oldDue = previousDueDate.ifBlank { existing?.effectiveNextDueDate.orEmpty() }
        val normalizedDue = loan.effectiveNextDueDate.ifBlank { MoneyAndDateUtils.todayIsoString() }
        val parsedDay = MoneyAndDateUtils.parseDateParts(normalizedDue)?.day?.coerceIn(1, 31)
        val normalized = loan.copy(
            id = loan.id.ifBlank { "ln_${System.currentTimeMillis()}" },
            name = loan.name.trim(),
            type = loan.type.trim().ifBlank { "Personal Loan" },
            bankName = loan.bankName.trim(),
            loanAccountNumber = loan.loanAccountNumber.trim(),
            amount = loan.amount.coerceAtLeast(0.0),
            remainingPrincipal = loan.remainingPrincipal.coerceAtLeast(0.0),
            emi = loan.emi.coerceAtLeast(0.0),
            interestRatePercent = loan.interestRatePercent.coerceAtLeast(0.0),
            tenureMonths = loan.tenureMonths.coerceAtLeast(1),
            paidEmis = loan.paidEmis.coerceAtLeast(0),
            emiDueDay = if (loan.emiDueDay in 1..31) loan.emiDueDay else (parsedDay ?: 1),
            startDate = loan.startDate.ifBlank { normalizedDue },
            nextDueDate = normalizedDue,
            paymentAccount = loan.paymentAccount.ifBlank { "Bank" },
            notes = loan.notes.trim()
        )
        repository.insertLoan(normalized)
        repository.appContext?.let { ctx ->
            if (oldDue.isNotBlank() && oldDue != normalized.effectiveNextDueDate) {
                ExpenseWorkScheduler.cancelLoanEmiReminders(ctx, normalized.id, oldDue)
            }
            if (!normalized.reminderEnabled || normalized.isClosed) {
                ExpenseWorkScheduler.cancelLoanEmiReminders(ctx, normalized.id, normalized.effectiveNextDueDate)
            } else {
                ExpenseWorkScheduler.scheduleLoanEmiReminders(ctx, normalized, oldDue)
            }
        }
        _isLoanDialogOpen.value = false
        notifyIfSavedOffline("Loan")
    }

    fun markLoanEmiPaid(
        loan: LoanEntity,
        paidAmount: Double = loan.emi,
        paidDateIso: String = MoneyAndDateUtils.todayIsoString(),
        paymentAccount: String = loan.paymentAccount
    ) {
        if (paidAmount <= 0.0) return
        val safeDate = MoneyAndDateUtils.clampToTodayIso(paidDateIso)
        val oldDue = loan.effectiveNextDueDate
        val (interestPart, principalPart) = com.rahuldevmurari.expensepro.data.model.LoanCatalog.computeReducingBalanceSplit(
            remainingPrincipal = loan.effectiveRemainingPrincipal,
            annualRatePercent = loan.interestRatePercent,
            emiAmount = paidAmount
        )
        val bankSuffix = if (loan.bankName.isNotBlank()) " (${loan.bankName})" else ""
        val splitRemark = if (loan.interestRatePercent > 0.0) {
            "Principal: ₹${MoneyAndDateUtils.formatEditableDecimal(principalPart)} | Interest: ₹${MoneyAndDateUtils.formatEditableDecimal(interestPart)}"
        } else {
            "Flat principal reduction: ₹${MoneyAndDateUtils.formatEditableDecimal(principalPart)}"
        }
        val tx = TransactionEntity(
            id = "tx_emi_${System.currentTimeMillis()}",
            amount = MoneyAndDateUtils.roundTo2(paidAmount),
            type = "Expense",
            category = "🏦 Loan / EMI",
            note = "${loan.name} EMI$bankSuffix",
            account = paymentAccount.ifBlank { "Bank" },
            date = safeDate,
            remarks = splitRemark,
            timestamp = System.currentTimeMillis()
        )
        repository.insertTransaction(tx)

        val nextRemaining = MoneyAndDateUtils.roundTo2((loan.effectiveRemainingPrincipal - principalPart).coerceAtLeast(0.0))
        val nextPaidCount = loan.paidEmis + 1
        val nextDue = if (loan.autoAdvanceMonthly) {
            com.rahuldevmurari.expensepro.data.model.LoanCatalog.advanceLoanDateByOneMonth(oldDue, loan.emiDueDay)
        } else {
            oldDue
        }
        val updatedLoan = loan.copy(
            paidEmis = nextPaidCount,
            remainingPrincipal = nextRemaining,
            nextDueDate = nextDue
        )
        repository.insertLoan(updatedLoan)
        repository.appContext?.let { ctx ->
            ExpenseWorkScheduler.cancelLoanEmiReminders(ctx, loan.id, oldDue)
            if (updatedLoan.reminderEnabled && !updatedLoan.isClosed) {
                ExpenseWorkScheduler.scheduleLoanEmiReminders(ctx, updatedLoan, oldDue)
            }
        }
        notifyIfSavedOffline("EMI Payment")
    }

    fun deleteLoan(id: String) {
        val oldDue = loans.value.firstOrNull { it.id == id }?.effectiveNextDueDate.orEmpty()
        repository.deleteLoan(id)
        repository.appContext?.let { ctx ->
            ExpenseWorkScheduler.cancelLoanEmiReminders(ctx, id, oldDue)
        }
    }

    fun saveUpcoming(desc: String, amount: Double, dueDate: String, status: String) {
        val isIncoming = status.equals("Expected", ignoreCase = true)
        val item = UpcomingEntity(
            id = "up_" + System.currentTimeMillis(),
            desc = desc.trim(),
            amount = amount,
            dueDate = dueDate.trim(),
            status = status,
            direction = if (isIncoming) "Incoming" else "Payable",
            frequency = "One-Time",
            category = "Bill",
            account = "Bank",
            reminderEnabled = true
        )
        saveUpcomingEntity(item)
    }

    fun saveUpcomingEntity(item: UpcomingEntity, previousDueDate: String = "") {
        val existing = upcoming.value.firstOrNull { it.id == item.id }
        val oldDue = previousDueDate.ifBlank { existing?.dueDate.orEmpty() }
        val normalizedDir = if (item.direction.equals("Incoming", ignoreCase = true) || item.status.equals("Expected", ignoreCase = true)) {
            "Incoming"
        } else {
            "Payable"
        }
        val normalizedStatus = if (item.status.equals("Paid", ignoreCase = true)) {
            "Paid"
        } else if (normalizedDir == "Incoming") {
            "Expected"
        } else {
            item.status.ifBlank { "Pending" }
        }
        val normalized = item.copy(
            id = item.id.ifBlank { "up_${System.currentTimeMillis()}" },
            desc = item.desc.trim(),
            amount = item.amount.coerceAtLeast(0.0),
            dueDate = item.dueDate.trim(),
            status = normalizedStatus,
            category = item.category.ifBlank { "Bill" },
            account = item.account.ifBlank { "Bank" },
            frequency = item.frequency.ifBlank { "One-Time" },
            direction = normalizedDir,
            notes = item.notes.trim()
        )
        repository.insertUpcoming(normalized)
        repository.appContext?.let { ctx ->
            if (oldDue.isNotBlank() && oldDue != normalized.dueDate) {
                ExpenseWorkScheduler.cancelUpcomingReminders(ctx, normalized.id, oldDue)
            }
            if (!normalized.reminderEnabled || normalized.status.equals("Paid", ignoreCase = true)) {
                ExpenseWorkScheduler.cancelUpcomingReminders(ctx, normalized.id, normalized.dueDate)
            } else {
                ExpenseWorkScheduler.scheduleUpcomingReminders(ctx, normalized, oldDue)
            }
        }
        _isUpcomingDialogOpen.value = false
        notifyIfSavedOffline("Upcoming payment")
    }

    fun deleteUpcoming(id: String) {
        val oldDue = upcoming.value.firstOrNull { it.id == id }?.dueDate.orEmpty()
        repository.deleteUpcoming(id)
        repository.appContext?.let { ctx ->
            ExpenseWorkScheduler.cancelUpcomingReminders(ctx, id, oldDue)
        }
    }

    fun markUpcomingReceived(item: UpcomingEntity) {
        markUpcomingItemPaidOrReceived(
            item = item,
            paidDateIso = MoneyAndDateUtils.todayIsoString(),
            paymentAccount = item.account.ifBlank { "Bank" },
            logTransaction = true
        )
    }

    fun markUpcomingItemPaidOrReceived(
        item: UpcomingEntity,
        paidDateIso: String = MoneyAndDateUtils.todayIsoString(),
        paymentAccount: String = item.account,
        logTransaction: Boolean = true
    ) {
        val safeDate = MoneyAndDateUtils.clampToTodayIso(paidDateIso)
        val isIncoming = item.direction.equals("Incoming", ignoreCase = true) ||
            item.status.equals("Expected", ignoreCase = true)
        if (logTransaction && item.amount > 0.0) {
            val tx = TransactionEntity(
                id = "tx_up_${System.currentTimeMillis()}",
                amount = MoneyAndDateUtils.roundTo2(item.amount),
                type = if (isIncoming) "Income" else "Expense",
                category = if (isIncoming) "💰 Money In / Credit" else "🧾 Bills & Utilities",
                note = if (isIncoming) "${item.desc} (Received)" else "${item.desc} (Paid)",
                account = paymentAccount.ifBlank { "Bank" },
                date = safeDate,
                remarks = item.category.takeIf { it.isNotBlank() }.orEmpty(),
                timestamp = System.currentTimeMillis()
            )
            repository.insertTransaction(tx)
        }
        val oldDue = item.dueDate
        repository.appContext?.let { ctx ->
            ExpenseWorkScheduler.cancelUpcomingReminders(ctx, item.id, oldDue)
        }
        if (item.frequency.equals("Monthly", ignoreCase = true) || item.frequency.equals("Yearly", ignoreCase = true)) {
            val nextDue = com.rahuldevmurari.expensepro.data.model.LoanCatalog.advanceDateByFrequency(oldDue, item.frequency)
            val nextItem = item.copy(
                dueDate = nextDue,
                status = if (isIncoming) "Expected" else "Pending"
            )
            repository.insertUpcoming(nextItem)
            repository.appContext?.let { ctx ->
                if (nextItem.reminderEnabled) {
                    ExpenseWorkScheduler.scheduleUpcomingReminders(ctx, nextItem, oldDue)
                }
            }
        } else {
            repository.deleteUpcoming(item.id)
        }
        notifyIfSavedOffline(if (isIncoming) "Payment received" else "Bill paid")
    }

    fun postSingleRecurringEntry(entry: RecurringEntry) {
        val today = MoneyAndDateUtils.todayIsoString()
        val currentMonth = today.take(7)
        val tx = TransactionEntity(
            id = "tx_rec_${System.currentTimeMillis()}",
            amount = MoneyAndDateUtils.roundTo2(entry.amount),
            type = if (entry.type == "Income") "Income" else "Expense",
            category = entry.category.ifBlank { if (entry.type == "Income") "💰 Money In / Credit" else "🏡 Rent & Maint." },
            note = "${entry.title} (Recurring)",
            account = entry.account.ifBlank { "Bank" },
            date = today,
            timestamp = System.currentTimeMillis()
        )
        repository.insertTransaction(tx)
        val updated = entry.copy(lastPostedMonth = currentMonth)
        repository.saveRecurringEntry(updated)
        repository.appContext?.let { ctx ->
            ExpenseWorkScheduler.scheduleRecurringReminder(ctx, updated)
        }
        notifyIfSavedOffline("Recurring entry")
    }

    fun openPdfDialog() {
        _isPdfDialogOpen.value = true
    }

    fun closePdfDialog() {
        _isPdfDialogOpen.value = false
    }

    fun updateMonthlySpendLimit(newLimit: Double) {
        if (newLimit > 0) {
            repository.setMonthlySpendLimit(newLimit)
        }
    }

    // Udhaar / Hisab-Kitab CRUD (Direct Firestore)
    fun addUdhaarEntry(
        personName: String,
        phone: String,
        amount: Double,
        type: String,
        note: String,
        date: String
    ) {
        if (personName.isBlank() || amount <= 0) return
        val newEntry = UdhaarEntry(
            id = "ud_${System.currentTimeMillis()}",
            personName = personName.trim(),
            phone = phone.trim(),
            amount = amount,
            type = type,
            note = note.trim(),
            date = date,
            isSettled = false
        )
        repository.saveUdhaarEntry(newEntry)
        repository.appContext?.let { ctx ->
            ExpenseWorkScheduler.scheduleUdhaarReminders(ctx, newEntry)
        }
        notifyIfSavedOffline("Udhaar entry")
    }

    fun toggleUdhaarSettled(entry: UdhaarEntry, recordInLedger: Boolean = false) {
        val nextSettled = !entry.isSettled
        val amountToSettle = if (entry.remainingAmount > 0.0) entry.remainingAmount else entry.amount
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val updatedHistory = if (nextSettled && amountToSettle > 0.0) {
            entry.paymentHistory + UdhaarPaymentRecord(amountToSettle, today, "Full Settlement")
        } else {
            entry.paymentHistory
        }
        val updatedEntry = entry.copy(
            isSettled = nextSettled,
            paidAmount = if (nextSettled) entry.amount else 0.0,
            remainingAmount = if (nextSettled) 0.0 else entry.amount,
            paymentHistory = updatedHistory
        )
        repository.saveUdhaarEntry(updatedEntry)

        if (nextSettled && recordInLedger) {
            val txType = if (entry.type == "GAVE") "Income" else "Expense"
            val txCat = if (entry.type == "GAVE") "🤝 Udhaar Recovered" else "🤝 Udhaar Paid Back"
            val tx = TransactionEntity(
                id = "tx_${System.currentTimeMillis()}",
                amount = amountToSettle,
                type = txType,
                category = txCat,
                note = "${entry.personName} - ${entry.note.ifEmpty { "Hisab Settled" }}",
                account = "Bank",
                date = today,
                timestamp = System.currentTimeMillis()
            )
            repository.insertTransaction(tx)
        }
        repository.appContext?.let { ctx ->
            if (nextSettled) {
                ExpenseWorkScheduler.cancelUdhaarReminders(ctx, updatedEntry.id)
                NotificationHelper.notifyUdhaarPartialPayment(ctx, entry.personName, amountToSettle, 0.0, true)
            } else {
                ExpenseWorkScheduler.scheduleUdhaarReminders(ctx, updatedEntry)
            }
        }
    }

    fun recordUdhaarPartialPayment(
        entry: UdhaarEntry,
        paidNow: Double,
        note: String = "",
        recordInLedger: Boolean = true
    ) {
        if (paidNow <= 0.0) return
        val currentRemaining = if (entry.remainingAmount > 0.0 || entry.paidAmount > 0.0) {
            entry.remainingAmount
        } else {
            entry.amount
        }
        val effectivePaid = paidNow.coerceAtMost(currentRemaining)
        val newPaidTotal = (entry.paidAmount + effectivePaid).coerceAtMost(entry.amount)
        val newRemaining = (entry.amount - newPaidTotal).coerceAtLeast(0.0)
        val isNowSettled = newRemaining <= 0.01
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val record = UdhaarPaymentRecord(
            amount = effectivePaid,
            date = today,
            note = note.trim().ifBlank { if (isNowSettled) "Final Kisht / Settled" else "Part Payment" }
        )
        val updatedEntry = entry.copy(
            paidAmount = if (isNowSettled) entry.amount else newPaidTotal,
            remainingAmount = if (isNowSettled) 0.0 else newRemaining,
            isSettled = isNowSettled,
            paymentHistory = entry.paymentHistory + record
        )
        repository.saveUdhaarEntry(updatedEntry)

        if (recordInLedger) {
            val txType = if (entry.type == "GAVE") "Income" else "Expense"
            val txCat = if (entry.type == "GAVE") "🤝 Udhaar Recovered" else "🤝 Udhaar Paid Back"
            val tx = TransactionEntity(
                id = "tx_${System.currentTimeMillis()}",
                amount = effectivePaid,
                type = txType,
                category = txCat,
                note = "${entry.personName} (${record.note})",
                account = "Bank",
                date = today,
                timestamp = System.currentTimeMillis()
            )
            repository.insertTransaction(tx)
        }

        repository.appContext?.let { ctx ->
            if (isNowSettled) {
                ExpenseWorkScheduler.cancelUdhaarReminders(ctx, updatedEntry.id)
            } else {
                ExpenseWorkScheduler.scheduleUdhaarReminders(ctx, updatedEntry)
            }
            NotificationHelper.notifyUdhaarPartialPayment(
                ctx,
                entry.personName,
                effectivePaid,
                if (isNowSettled) 0.0 else newRemaining,
                isNowSettled
            )
        }
        notifyIfSavedOffline("Udhaar payment")
    }

    fun addGroupSplitUdhaar(
        totalAmount: Double,
        note: String,
        personSplits: List<Triple<String, String, Double>>, // (name, phone, amount)
        date: String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    ) {
        val validSplits = personSplits.filter { it.first.isNotBlank() && it.third > 0.0 }
        if (validSplits.isEmpty()) return
        val baseTs = System.currentTimeMillis()
        validSplits.forEachIndexed { idx, (name, phone, shareAmt) ->
            val entry = UdhaarEntry(
                id = "ud_split_${baseTs}_$idx",
                personName = name.trim(),
                phone = phone.trim(),
                amount = shareAmt,
                type = "GAVE",
                note = note.trim().ifBlank { "Group Bill Split" },
                date = date,
                isSettled = false,
                paidAmount = 0.0,
                remainingAmount = shareAmt,
                paymentHistory = emptyList()
            )
            repository.saveUdhaarEntry(entry)
            repository.appContext?.let { ctx ->
                ExpenseWorkScheduler.scheduleUdhaarReminders(ctx, entry)
            }
        }
        repository.appContext?.let { ctx ->
            NotificationHelper.notifyGroupSplitAdded(ctx, totalAmount, validSplits.size, note)
        }
        notifyIfSavedOffline("Group Split Udhaar")
    }

    fun deleteUdhaarEntry(id: String) {
        repository.deleteUdhaarEntry(id)
        repository.appContext?.let { ctx ->
            ExpenseWorkScheduler.cancelUdhaarReminders(ctx, id)
        }
    }

    // 1-Tap Quick Templates (Roz ke Kharche)
    fun saveQuickTemplate(
        title: String,
        amount: Double,
        category: String,
        accountType: String,
        icon: String,
        existingId: String? = null
    ) {
        if (title.isBlank() || amount <= 0.0) return
        val template = QuickTemplate(
            id = existingId ?: "qt_${System.currentTimeMillis()}",
            title = title.trim(),
            amount = amount,
            category = category.ifBlank { "📌 Misc / Other" },
            accountType = accountType.ifBlank { "Cash" },
            icon = icon.ifBlank { "☕" }
        )
        repository.saveQuickTemplate(template)
        repository.refreshHomeWidget()
        notifyIfSavedOffline("Quick Template")
    }

    fun deleteQuickTemplate(id: String) {
        repository.deleteQuickTemplate(id)
        repository.refreshHomeWidget()
    }

    fun applyQuickTemplate(template: QuickTemplate): TransactionEntity {
        val nowMs = System.currentTimeMillis()
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowMs))
        val tx = TransactionEntity(
            id = "tx_qt_$nowMs",
            amount = template.amount,
            type = "Expense",
            category = template.category,
            note = template.title,
            account = template.accountType,
            date = today,
            scope = "personal",
            tags = "quick-template",
            timestamp = nowMs
        )
        repository.insertTransaction(tx)
        triggerInstantExpenseAlerts(tx)
        return tx
    }

    // Auto-Recurring Entries
    fun saveRecurringEntry(
        title: String,
        amount: Double,
        type: String,
        category: String,
        account: String,
        dayOfMonth: Int,
        existingId: String? = null,
        isActive: Boolean = true,
        lastPostedMonth: String = ""
    ) {
        if (title.isBlank() || amount <= 0.0) return
        val entry = RecurringEntry(
            id = existingId ?: "rec_${System.currentTimeMillis()}",
            title = title.trim(),
            amount = amount,
            type = if (type == "Income") "Income" else "Expense",
            category = category.ifBlank { "🏡 Rent & Maint." },
            account = account.ifBlank { "Bank" },
            dayOfMonth = dayOfMonth.coerceIn(1, 28),
            lastPostedMonth = lastPostedMonth,
            isActive = isActive
        )
        repository.saveRecurringEntry(entry)
        repository.appContext?.let { ctx ->
            ExpenseWorkScheduler.scheduleRecurringReminder(ctx, entry)
        }
        notifyIfSavedOffline("Recurring entry")
    }

    fun toggleRecurringActive(entry: RecurringEntry) {
        val updated = entry.copy(isActive = !entry.isActive)
        repository.saveRecurringEntry(updated)
        repository.appContext?.let { ctx ->
            if (updated.isActive) {
                ExpenseWorkScheduler.scheduleRecurringReminder(ctx, updated)
            } else {
                ExpenseWorkScheduler.cancelRecurringReminder(ctx, updated.id, updated.dayOfMonth)
            }
        }
    }

    fun deleteRecurringEntry(id: String) {
        repository.deleteRecurringEntry(id)
        repository.appContext?.let { ctx ->
            ExpenseWorkScheduler.cancelRecurringReminder(ctx, id)
        }
    }

    fun runDueRecurringNow(): Int {
        return repository.processDueRecurringNow()
    }

    // Vehicle Fuel & Mileage Tracker
    fun saveFuelLog(
        vehicleName: String,
        odometerKm: Double,
        fuelQuantity: Double,
        unit: String,
        amount: Double,
        date: String,
        transactionId: String = "",
        suppressOfflineToast: Boolean = false,
        existingId: String? = null,
        fuelType: String = "Petrol",
        previousOdometerKm: Double = 0.0
    ) {
        if (vehicleName.isBlank() || odometerKm <= 0.0 || fuelQuantity <= 0.0) return
        val normalizedVehicle = vehicleName.trim()
        val normalizedFuelType = fuelType.trim().ifBlank { if (unit.equals("kg", ignoreCase = true)) "CNG" else "Petrol" }
        val normalizedUnit = if (normalizedFuelType.equals("CNG", ignoreCase = true) || unit.equals("kg", ignoreCase = true)) "kg" else "L"

        val existingLogsForVehicle = fuelLogs.value
            .filter { it.id != existingId && it.vehicleName.equals(normalizedVehicle, ignoreCase = true) }
            .sortedByDescending { it.odometerKm }
        val inferredPrevOdo = if (previousOdometerKm > 0.0) {
            previousOdometerKm
        } else {
            existingLogsForVehicle.firstOrNull { it.odometerKm < odometerKm }?.odometerKm ?: 0.0
        }
        val preservedTs = if (existingId != null) {
            fuelLogs.value.firstOrNull { it.id == existingId }?.timestamp ?: System.currentTimeMillis()
        } else {
            System.currentTimeMillis()
        }

        val log = FuelLog(
            id = existingId ?: "fuel_${System.currentTimeMillis()}",
            vehicleName = normalizedVehicle,
            odometerKm = odometerKm,
            fuelQuantity = fuelQuantity,
            unit = normalizedUnit,
            amount = amount.coerceAtLeast(0.0),
            date = date.ifBlank { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) },
            transactionId = transactionId,
            timestamp = preservedTs,
            fuelType = normalizedFuelType,
            previousOdometerKm = inferredPrevOdo
        )
        repository.saveFuelLog(log)
        if (!suppressOfflineToast) {
            notifyIfSavedOffline("Fuel log")
        }

        val mileage = if (inferredPrevOdo > 0.0 && odometerKm > inferredPrevOdo) {
            (odometerKm - inferredPrevOdo) / fuelQuantity
        } else null

        val currentYm = log.date.take(7)
        val monthlyFuelSpend = fuelLogs.value
            .filter { it.id != log.id && it.vehicleName.equals(normalizedVehicle, ignoreCase = true) && it.date.startsWith(currentYm) }
            .sumOf { it.amount } + log.amount

        if (existingId == null) {
            repository.appContext?.let { ctx ->
                NotificationHelper.notifyMileageUpdate(ctx, normalizedVehicle, mileage, normalizedUnit, monthlyFuelSpend)
            }
        }
    }

    fun deleteFuelLog(id: String) {
        repository.deleteFuelLog(id)
    }

    // Gullak / Savings Goals CRUD (Direct Firestore)
    fun addSavingsGoal(
        title: String,
        emoji: String,
        targetAmount: Double,
        initialSaved: Double,
        deadline: String,
        colorHex: Long,
        planFrequency: String = "",
        planInstallmentAmount: Double = 0.0
    ) {
        if (title.isBlank() || targetAmount <= 0) return
        val goal = SavingsGoal(
            id = "goal_${System.currentTimeMillis()}",
            title = title.trim(),
            emoji = emoji.ifBlank { "🎯" },
            targetAmount = targetAmount,
            savedAmount = initialSaved.coerceAtLeast(0.0),
            deadline = deadline.trim(),
            colorHex = colorHex,
            planFrequency = planFrequency.trim(),
            planInstallmentAmount = planInstallmentAmount.coerceAtLeast(0.0)
        )
        repository.saveSavingsGoal(goal)
    }

    fun updateSavingsGoal(goal: SavingsGoal) {
        if (goal.title.isBlank() || goal.targetAmount <= 0) return
        repository.saveSavingsGoal(
            goal.copy(
                title = goal.title.trim(),
                emoji = goal.emoji.ifBlank { "🎯" },
                savedAmount = goal.savedAmount.coerceAtLeast(0.0),
                deadline = goal.deadline.trim(),
                planFrequency = goal.planFrequency.trim(),
                planInstallmentAmount = goal.planInstallmentAmount.coerceAtLeast(0.0)
            )
        )
    }

    fun addMoneyToGoal(goalId: String, amountDelta: Double) {
        val existing = savingsGoals.value.firstOrNull { it.id == goalId } ?: return
        val prevPct = if (existing.targetAmount > 0) ((existing.savedAmount / existing.targetAmount) * 100).toInt() else 0
        val newSaved = (existing.savedAmount + amountDelta).coerceAtLeast(0.0)
        val newPct = if (existing.targetAmount > 0) ((newSaved / existing.targetAmount) * 100).toInt() else 0
        val updatedGoal = existing.copy(savedAmount = newSaved)
        repository.saveSavingsGoal(updatedGoal)

        if (amountDelta > 0) {
            val ctx = repository.appContext
            if (ctx != null) {
                when {
                    newPct >= 100 && prevPct < 100 -> NotificationHelper.notifyGullakMilestone(ctx, existing.title, 100, newSaved, existing.targetAmount)
                    newPct >= 75 && prevPct < 75 -> NotificationHelper.notifyGullakMilestone(ctx, existing.title, 75, newSaved, existing.targetAmount)
                    newPct >= 50 && prevPct < 50 -> NotificationHelper.notifyGullakMilestone(ctx, existing.title, 50, newSaved, existing.targetAmount)
                }
            }
        }
    }

    fun deleteSavingsGoal(id: String) {
        repository.deleteSavingsGoal(id)
    }

    // Bill & Warranty Vault CRUD + 15d/7d/1d/Expiry WorkManager Reminders
    fun openWarrantyFromNotification(warrantyId: String) {
        if (warrantyId.isNotBlank()) {
            _highlightedWarrantyId.value = warrantyId
            navigateTo("warranty_vault")
        }
    }

    fun clearHighlightedWarrantyId() {
        _highlightedWarrantyId.value = null
    }

    fun saveWarrantyItem(item: WarrantyItem) {
        if (item.productName.isBlank() || item.expiryDate.isBlank()) return
        val normalized = item.copy(
            productName = item.productName.trim(),
            category = item.category.trim().ifBlank { WarrantyVaultHelper.CATEGORY_ELECTRONICS },
            brandOrStore = item.brandOrStore.trim(),
            purchaseDate = item.purchaseDate.trim().ifBlank { WarrantyVaultHelper.todayIsoDate() },
            purchasePrice = item.purchasePrice.coerceAtLeast(0.0),
            warrantyDuration = item.warrantyDuration.trim().ifBlank { WarrantyVaultHelper.DURATION_1Y },
            expiryDate = item.expiryDate.trim(),
            serialNumber = item.serialNumber.trim(),
            notes = item.notes.trim(),
            localImageFileName = item.localImageFileName.trim()
        )
        repository.saveWarrantyItem(normalized)
        repository.appContext?.let { ctx ->
            ExpenseWorkScheduler.scheduleWarrantyReminders(ctx, normalized)
            if (normalized.localImageFileName.isNotBlank()) {
                val localFile = ImageCompressorUtil.getAttachmentFile(
                    ctx,
                    OfflineMediaSyncWorker.MODULE_WARRANTY,
                    normalized.localImageFileName
                ) ?: WarrantyVaultHelper.getBillImageFile(ctx, normalized.localImageFileName)
                if (localFile != null && localFile.exists()) {
                    OfflineMediaSyncWorker.enqueueMediaUpload(
                        ctx,
                        OfflineMediaSyncWorker.MODULE_WARRANTY,
                        normalized.id,
                        localFile,
                        "image/jpeg"
                    )
                }
            }
        }
        notifyIfSavedOffline("Warranty item")
    }

    fun extendWarrantyItem(
        item: WarrantyItem,
        newExpiryDate: String,
        newDurationKey: String = WarrantyVaultHelper.DURATION_CUSTOM
    ) {
        if (newExpiryDate.isBlank()) return
        val updated = item.copy(
            expiryDate = newExpiryDate.trim(),
            warrantyDuration = newDurationKey
        )
        repository.saveWarrantyItem(updated)
        repository.appContext?.let { ctx ->
            ExpenseWorkScheduler.scheduleWarrantyReminders(ctx, updated)
        }
        notifyIfSavedOffline("Extended warranty")
    }

    fun deleteWarrantyItem(item: WarrantyItem) {
        repository.deleteWarrantyItem(item.id)
        repository.appContext?.let { ctx ->
            ExpenseWorkScheduler.cancelWarrantyReminders(ctx, item.id)
            WarrantyVaultHelper.deleteBillImage(ctx, item.localImageFileName)
        }
    }

    // Investments (SIP / FD / RD / LIC / PPF) CRUD + 15/7/3/1/0d WorkManager Reminders
    fun saveInvestment(item: InvestmentItem) {
        if (item.name.isBlank() || item.principalAmount <= 0.0 || item.maturityDate.isBlank()) return
        val normalized = item.copy(
            name = item.name.trim(),
            type = item.type.trim().ifBlank { SmartFoldersHelper.INV_TYPE_SIP },
            principalAmount = item.principalAmount.coerceAtLeast(0.0),
            frequency = item.frequency.trim().ifBlank { SmartFoldersHelper.FREQ_MONTHLY },
            startDate = item.startDate.trim().ifBlank { WarrantyVaultHelper.todayIsoDate() },
            nextDueDate = item.nextDueDate.trim(),
            maturityDate = item.maturityDate.trim(),
            expectedReturnPercent = item.expectedReturnPercent.coerceIn(0.0, 100.0),
            policyOrFolioNo = item.policyOrFolioNo.trim(),
            manualCurrentValue = item.manualCurrentValue?.takeIf { it > 0.0 },
            notes = item.notes.trim()
        )
        repository.saveInvestment(normalized)
        repository.appContext?.let { ctx ->
            ExpenseWorkScheduler.scheduleInvestmentReminders(ctx, normalized)
        }
        notifyIfSavedOffline("Investment")
    }

    fun updateInvestmentCurrentValue(item: InvestmentItem, manualValue: Double?) {
        val updated = item.copy(manualCurrentValue = manualValue?.takeIf { it > 0.0 })
        repository.saveInvestment(updated)
        notifyIfSavedOffline("Investment value")
    }

    fun markInvestmentPaidOrRenewed(
        item: InvestmentItem,
        newNextDueDate: String,
        newMaturityDate: String,
        logInLedger: Boolean,
        ledgerAmount: Double = item.principalAmount
    ) {
        val updated = item.copy(
            nextDueDate = newNextDueDate.trim(),
            maturityDate = newMaturityDate.trim().ifBlank { item.maturityDate }
        )
        repository.saveInvestment(updated)
        repository.appContext?.let { ctx ->
            ExpenseWorkScheduler.scheduleInvestmentReminders(ctx, updated)
        }
        if (logInLedger && ledgerAmount > 0.0) {
            val today = WarrantyVaultHelper.todayIsoDate()
            val tx = TransactionEntity(
                id = "tx_inv_${System.currentTimeMillis()}",
                amount = ledgerAmount,
                type = "Expense",
                category = "📈 Investment / SIP",
                note = "${item.name} (${item.type})",
                account = "Bank",
                date = today,
                timestamp = System.currentTimeMillis()
            )
            repository.insertTransaction(tx)
        }
        notifyIfSavedOffline("Investment")
    }

    fun deleteInvestment(id: String) {
        repository.deleteInvestment(id)
        repository.appContext?.let { ctx ->
            ExpenseWorkScheduler.cancelInvestmentReminders(ctx, id)
        }
    }

    // Credit Card Bills CRUD + 7/3/1/0d WorkManager Reminders
    fun saveCreditCardBill(bill: CreditCardBill) {
        if (bill.cardName.isBlank() || bill.dueDate.isBlank()) return
        val normalized = bill.copy(
            cardName = bill.cardName.trim(),
            last4Digits = bill.last4Digits.filter { it.isDigit() }.takeLast(4),
            statementDate = bill.statementDate.trim(),
            dueDate = bill.dueDate.trim(),
            billAmount = bill.billAmount.coerceAtLeast(0.0),
            minimumDue = bill.minimumDue.coerceAtLeast(0.0),
            notes = bill.notes.trim(),
            lastPaidDate = bill.lastPaidDate.trim()
        )
        repository.saveCreditCardBill(normalized)
        repository.appContext?.let { ctx ->
            ExpenseWorkScheduler.scheduleCreditCardReminders(ctx, normalized)
        }
        notifyIfSavedOffline("Credit card bill")
    }

    fun markCreditCardBillPaid(
        bill: CreditCardBill,
        paidAmount: Double,
        logInLedger: Boolean
    ) {
        val today = WarrantyVaultHelper.todayIsoDate()
        val nextDue = SmartFoldersHelper.advanceDateToFutureByMonths(bill.dueDate, 1)
        val nextStmt = if (bill.statementDate.isNotBlank()) {
            SmartFoldersHelper.advanceDateToFutureByMonths(bill.statementDate, 1)
        } else ""
        val updated = bill.copy(
            dueDate = nextDue,
            statementDate = nextStmt,
            billAmount = 0.0,
            minimumDue = 0.0,
            lastPaidDate = today
        )
        repository.saveCreditCardBill(updated)
        repository.appContext?.let { ctx ->
            ExpenseWorkScheduler.scheduleCreditCardReminders(ctx, updated)
        }
        if (logInLedger && paidAmount > 0.0) {
            val suffix = if (bill.last4Digits.isNotBlank()) " (••${bill.last4Digits})" else ""
            val tx = TransactionEntity(
                id = "tx_cc_${System.currentTimeMillis()}",
                amount = paidAmount,
                type = "Expense",
                category = "💳 Credit Card Bill",
                note = "${bill.cardName}$suffix Bill Paid",
                account = "Bank",
                date = today,
                timestamp = System.currentTimeMillis()
            )
            repository.insertTransaction(tx)
        }
        notifyIfSavedOffline("Credit card payment")
    }

    fun deleteCreditCardBill(id: String) {
        repository.deleteCreditCardBill(id)
        repository.appContext?.let { ctx ->
            ExpenseWorkScheduler.cancelCreditCardReminders(ctx, id)
        }
    }

    // Vehicle & Document Expiry CRUD + 15/7/3/1/0d WorkManager Reminders
    fun saveVehicleDoc(doc: VehicleDocument) {
        if (doc.title.isBlank() || doc.expiryDate.isBlank()) return
        val normalized = doc.copy(
            title = doc.title.trim(),
            docType = doc.docType.trim().ifBlank { SmartFoldersHelper.DOC_TYPE_INSURANCE },
            vehicleOrDocNumber = doc.vehicleOrDocNumber.trim().uppercase(Locale.US),
            expiryDate = doc.expiryDate.trim(),
            providerOrGarage = doc.providerOrGarage.trim(),
            notes = doc.notes.trim()
        )
        repository.saveVehicleDoc(normalized)
        repository.appContext?.let { ctx ->
            ExpenseWorkScheduler.scheduleVehicleDocReminders(ctx, normalized)
            if (normalized.localFileName.isNotBlank()) {
                val localFile = ImageCompressorUtil.getAttachmentFile(
                    ctx,
                    OfflineMediaSyncWorker.MODULE_VEHICLE_DOCS,
                    normalized.localFileName
                )
                if (localFile != null && localFile.exists()) {
                    OfflineMediaSyncWorker.enqueueMediaUpload(
                        ctx,
                        OfflineMediaSyncWorker.MODULE_VEHICLE_DOCS,
                        normalized.id,
                        localFile,
                        normalized.mimeType.ifBlank { "image/jpeg" }
                    )
                }
            }
        }
        notifyIfSavedOffline("Vehicle document")
    }

    fun markVehicleDocRenewed(doc: VehicleDocument, newExpiryDate: String) {
        if (newExpiryDate.isBlank()) return
        val updated = doc.copy(expiryDate = newExpiryDate.trim())
        repository.saveVehicleDoc(updated)
        repository.appContext?.let { ctx ->
            ExpenseWorkScheduler.scheduleVehicleDocReminders(ctx, updated)
        }
        notifyIfSavedOffline("Renewed document")
    }

    fun deleteVehicleDoc(id: String) {
        val existing = vehicleDocs.value.firstOrNull { it.id == id }
        repository.deleteVehicleDoc(id)
        repository.appContext?.let { ctx ->
            ExpenseWorkScheduler.cancelVehicleDocReminders(ctx, id)
            if (existing != null && existing.localFileName.isNotBlank()) {
                ImageCompressorUtil.deleteAttachmentFile(
                    ctx,
                    OfflineMediaSyncWorker.MODULE_VEHICLE_DOCS,
                    existing.localFileName
                )
            }
        }
    }

    // Bill Split Calculator CRUD + 1-Tap Add All to Udhaar
    fun saveBillSplit(split: BillSplitEntity) {
        if (split.title.isBlank() || split.totalAmount <= 0.0 || split.participants.isEmpty()) return
        repository.saveBillSplit(split)
        notifyIfSavedOffline("Bill split")
    }

    fun deleteBillSplit(id: String) {
        repository.deleteBillSplit(id)
    }

    fun addBillSplitToUdhaar(split: BillSplitEntity): Int {
        val payerLower = split.paidBy.trim().lowercase(Locale.US)
        val targets = split.participants.filter { p ->
            p.name.isNotBlank() &&
                p.shareAmount > 0.0 &&
                !p.name.trim().equals("me", ignoreCase = true) &&
                !p.name.trim().lowercase(Locale.US).equals(payerLower)
        }
        if (targets.isEmpty()) return 0
        val triples = targets.map { Triple(it.name.trim(), it.phone.trim(), it.shareAmount) }
        addGroupSplitUdhaar(
            totalAmount = split.totalAmount,
            note = "${split.title} (Paid by ${split.paidBy})",
            personSplits = triples,
            date = split.date.ifBlank { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
        )
        repository.saveBillSplit(split.copy(addedToUdhaar = true))
        return targets.size
    }

    // Family / Partner Invites (Email + 6-Char WhatsApp Deep Link + Clickable Notifications)
    fun createEmailFamilyInvite(
        recipientEmail: String,
        relation: String = "Partner",
        customGroupName: String? = null,
        onResult: (FamilyInvite?, String?) -> Unit
    ) {
        _isFamilyActionLoading.value = true
        repository.createFamilyInvite(
            toEmail = recipientEmail,
            customGroupName = customGroupName,
            relation = relation
        ) { invite, error ->
            _isFamilyActionLoading.value = false
            if (invite != null) {
                notifyIfSavedOffline("Family invite")
            }
            onResult(invite, error)
        }
    }

    fun createWhatsAppFamilyInvite(
        customGroupName: String? = null,
        relation: String = "Partner",
        onResult: (FamilyInvite?, String?) -> Unit
    ) {
        _isFamilyActionLoading.value = true
        repository.createFamilyInvite(
            toEmail = "",
            customGroupName = customGroupName,
            relation = relation
        ) { invite, error ->
            _isFamilyActionLoading.value = false
            if (invite != null) {
                notifyIfSavedOffline("WhatsApp family invite")
            }
            onResult(invite, error)
        }
    }

    fun lookupFamilyInviteByCode(code: String, onResult: (FamilyInvite?, String?) -> Unit = { _, _ -> }) {
        _isFamilyActionLoading.value = true
        _deepLinkInviteMessage.value = null
        repository.lookupPendingInviteByCode(code) { invite, error ->
            _isFamilyActionLoading.value = false
            if (invite != null) {
                _pendingDeepLinkInvite.value = invite
            } else if (!error.isNullOrBlank()) {
                _deepLinkInviteMessage.value = error
            }
            onResult(invite, error)
        }
    }

    fun openFamilyInviteFromDeepLinkOrNotification(inviteId: String? = null, inviteCode: String? = null) {
        _currentScreen.value = "partner"
        _deepLinkInviteMessage.value = null

        val matchingLocal = pendingFamilyInvites.value.firstOrNull { inv ->
            (!inviteId.isNullOrBlank() && inv.inviteId == inviteId) ||
                (!inviteCode.isNullOrBlank() && inv.inviteCode.equals(inviteCode.trim(), ignoreCase = true))
        }
        if (matchingLocal != null) {
            _pendingDeepLinkInvite.value = matchingLocal
            return
        }

        if (!inviteId.isNullOrBlank()) {
            _isFamilyActionLoading.value = true
            repository.lookupPendingInviteById(inviteId) { invite, error ->
                _isFamilyActionLoading.value = false
                if (invite != null) {
                    _pendingDeepLinkInvite.value = invite
                } else if (!inviteCode.isNullOrBlank()) {
                    lookupFamilyInviteByCode(inviteCode)
                } else if (!error.isNullOrBlank()) {
                    _deepLinkInviteMessage.value = error
                }
            }
        } else if (!inviteCode.isNullOrBlank()) {
            lookupFamilyInviteByCode(inviteCode)
        }
    }

    fun dismissDeepLinkInviteDialog() {
        _pendingDeepLinkInvite.value = null
        _deepLinkInviteMessage.value = null
    }

    fun acceptFamilyInvite(invite: FamilyInvite, onResult: (Boolean, String) -> Unit = { _, _ -> }) {
        _isFamilyActionLoading.value = true
        repository.acceptFamilyInviteAtomic(invite) { ok, msg ->
            _isFamilyActionLoading.value = false
            if (ok) {
                _pendingDeepLinkInvite.value = null
                _deepLinkInviteMessage.value = null
            }
            onResult(ok, msg)
        }
    }

    fun declineFamilyInvite(invite: FamilyInvite, onResult: (Boolean, String) -> Unit = { _, _ -> }) {
        _isFamilyActionLoading.value = true
        repository.declineFamilyInvite(invite) { ok, msg ->
            _isFamilyActionLoading.value = false
            if (_pendingDeepLinkInvite.value?.inviteId == invite.inviteId) {
                _pendingDeepLinkInvite.value = null
            }
            onResult(ok, msg)
        }
    }

    fun cancelSentFamilyInvite(inviteId: String, onResult: (Boolean, String) -> Unit = { _, _ -> }) {
        repository.cancelFamilyInvite(inviteId, onResult)
    }

    fun leaveFamilyGroup(onResult: (Boolean, String) -> Unit = { _, _ -> }) {
        _isFamilyActionLoading.value = true
        repository.leaveFamilyGroup { ok, msg ->
            _isFamilyActionLoading.value = false
            onResult(ok, msg)
        }
    }

    fun removeFamilyMemberByUid(targetUid: String, onResult: (Boolean, String) -> Unit = { _, _ -> }) {
        _isFamilyActionLoading.value = true
        repository.removeFamilyMemberByUid(targetUid) { ok, msg ->
            _isFamilyActionLoading.value = false
            onResult(ok, msg)
        }
    }

    fun renameFamilyGroup(newName: String, onResult: (Boolean, String) -> Unit = { _, _ -> }) {
        repository.renameFamilyGroup(newName, onResult)
    }

    // User Upgrade Payment Submission & Admin Desk Controls (Dynamic Plans + Payment Ledger)
    fun submitUserPaymentRecord(
        planId: String,
        planName: String,
        billingCycle: String,
        validityDays: Int,
        amount: Double,
        utrOrRef: String,
        paymentMode: String = "UPI",
        notes: String = "",
        onResult: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        repository.submitPaymentRecord(
            planId = planId,
            planName = planName,
            billingCycle = billingCycle,
            validityDays = validityDays,
            amount = amount,
            utrOrRef = utrOrRef,
            paymentMode = paymentMode,
            notes = notes,
            onResult = onResult
        )
        notifyIfSavedOffline("Payment submission")
    }

    fun approvePaymentRecordByAdmin(
        record: PaymentRecord,
        notes: String = "",
        onResult: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        if (!isCurrentUserAdmin()) return
        repository.approvePaymentRecordAtomicByAdmin(record, notes, onResult)
    }

    fun saveOrUpdatePaymentRecordByAdmin(
        record: PaymentRecord,
        activateUserPlan: Boolean = false,
        onResult: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        if (!isCurrentUserAdmin()) return
        repository.saveOrUpdatePaymentRecordByAdmin(record, activateUserPlan, onResult)
        notifyIfSavedOffline("Payment record")
    }

    fun rejectPaymentRecordByAdmin(
        record: PaymentRecord,
        notes: String = "Payment could not be verified",
        onResult: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        if (!isCurrentUserAdmin()) return
        repository.rejectPaymentRecordByAdmin(record, notes, onResult)
    }

    fun submitUpgradePaymentRequest(
        requestedPlan: String,
        billingCycle: String,
        amount: Double,
        utrOrRef: String
    ) {
        repository.submitPaymentRequest(requestedPlan, billingCycle, amount, utrOrRef)
        notifyIfSavedOffline("Payment request")
    }

    fun approvePaymentRequestByAdmin(request: PaymentRequest, adminNote: String = "Approved via Admin Desk") {
        if (!isCurrentUserAdmin()) return
        val nowMs = System.currentTimeMillis()
        val durationMs = if (request.billingCycle.equals("MONTHLY", ignoreCase = true)) {
            30L * 24L * 60L * 60L * 1000L
        } else {
            365L * 24L * 60L * 60L * 1000L
        }
        val existingUser = allUsersForAdmin.value.firstOrNull { it.uid == request.userId }
        val baseMs = existingUser?.expiryTimestamp?.takeIf { it > nowMs } ?: nowMs
        val newExpiry = baseMs + durationMs
        val planName = subscriptionConfig.value.findPlan(request.requestedPlan)?.name ?: request.requestedPlan

        repository.updateUserSubscriptionByAdmin(
            targetUid = request.userId,
            planId = request.requestedPlan,
            planName = planName,
            expiryTimestamp = newExpiry,
            featureOverrides = existingUser?.featureOverrides.orEmpty()
        )
        repository.updatePaymentRequestByAdmin(request, "APPROVED", adminNote)
    }

    fun rejectPaymentRequestByAdmin(request: PaymentRequest, adminNote: String = "Payment could not be verified") {
        if (!isCurrentUserAdmin()) return
        repository.updatePaymentRequestByAdmin(request, "REJECTED", adminNote)
    }

    fun saveAdminPlanConfig(config: AppSubscriptionConfig) {
        if (!isCurrentUserAdmin()) return
        repository.saveAppSubscriptionConfigByAdmin(config)
        notifyIfSavedOffline("Plan settings")
    }

    fun updateUserSubscriptionByAdmin(
        targetUid: String,
        planId: String,
        planName: String,
        expiryTimestamp: Long?,
        featureOverrides: Map<String, Boolean>
    ) {
        if (!isCurrentUserAdmin()) return
        repository.updateUserSubscriptionByAdmin(targetUid, planId, planName, expiryTimestamp, featureOverrides)
        notifyIfSavedOffline("User subscription")
    }

    fun uploadAdminQrImage(localFile: File, onComplete: (Boolean, String) -> Unit) {
        if (!isCurrentUserAdmin()) {
            onComplete(false, "Admin access required")
            return
        }
        val ctx = repository.appContext ?: run {
            onComplete(false, "Context unavailable")
            return
        }
        viewModelScope.launch {
            val res = OfflineMediaSyncWorker.uploadAdminQrImmediate(ctx, localFile)
            res.onSuccess { url ->
                val updated = subscriptionConfig.value.copy(adminQrCloudUrl = url)
                repository.saveAppSubscriptionConfigByAdmin(updated)
                onComplete(true, url)
            }.onFailure { err ->
                onComplete(false, err.message ?: "Queued for upload when online")
            }
        }
    }

    fun buildBackupBundle(): BackupDataBundle {
        return BackupDataBundle(
            transactions = transactions.value,
            udhaarEntries = udhaarList.value,
            quickTemplates = quickTemplates.value,
            savingsGoals = savingsGoals.value,
            fuelLogs = fuelLogs.value,
            budgets = budgets.value,
            subscriptions = subscriptions.value,
            loans = loans.value,
            upcomingPayments = upcoming.value,
            recurringEntries = recurringEntries.value,
            warrantyItems = warrantyItems.value,
            investments = investments.value,
            creditCardBills = creditCardBills.value,
            vehicleDocs = vehicleDocs.value,
            billSplits = billSplits.value,
            tripWallets = tripWallets.value,
            shoppingLists = shoppingLists.value,
            utilityMeters = utilityMeters.value,
            refundWatchlist = refundWatchlist.value,
            byajEntries = byajEntries.value,
            sinkingFunds = sinkingFunds.value,
            medicalBills = medicalBills.value
        )
    }

    // --- v4.3 Part 2 CRUD Helpers ---
    fun saveTripWallet(trip: TripWalletEntity) {
        repository.saveTripWallet(trip)
    }

    fun deleteTripWallet(tripId: String) {
        repository.deleteTripWallet(tripId)
    }

    fun saveShoppingList(list: ShoppingListEntity) {
        repository.saveShoppingList(list)
    }

    fun deleteShoppingList(id: String) {
        repository.deleteShoppingList(id)
    }

    fun saveUtilityMeter(reading: UtilityMeterReading) {
        repository.saveUtilityMeter(reading)
    }

    fun deleteUtilityMeter(id: String) {
        repository.deleteUtilityMeter(id)
    }

    fun saveRefundWatchlistItem(item: RefundWatchlistItem) {
        val oldDue = refundWatchlist.value.firstOrNull { it.id == item.id }?.expectedRefundDate.orEmpty()
        repository.saveRefundWatchlistItem(item)
        repository.appContext?.let { ctx ->
            if (oldDue.isNotBlank() && oldDue != item.expectedRefundDate) {
                ExpenseWorkScheduler.cancelUnifiedUpcomingReminder(ctx, "refund_watchlist", item.id, oldDue)
            }
            if (item.reminderEnabled && item.status.equals("Pending", ignoreCase = true) && item.expectedRefundDate.isNotBlank()) {
                ExpenseWorkScheduler.scheduleUnifiedUpcomingReminder(
                    context = ctx,
                    sourceModule = "refund_watchlist",
                    itemId = item.id,
                    title = item.title,
                    subText = item.platformOrMerchant.ifBlank { item.refundType },
                    dueDateIso = item.expectedRefundDate,
                    amount = item.amount,
                    openScreen = "refund_watchlist",
                    isIncoming = true,
                    previousDueDate = oldDue
                )
            } else {
                ExpenseWorkScheduler.cancelUnifiedUpcomingReminder(ctx, "refund_watchlist", item.id, item.expectedRefundDate)
            }
        }
    }

    fun deleteRefundWatchlistItem(id: String) {
        val oldDue = refundWatchlist.value.firstOrNull { it.id == id }?.expectedRefundDate.orEmpty()
        repository.deleteRefundWatchlistItem(id)
        repository.appContext?.let { ctx ->
            ExpenseWorkScheduler.cancelUnifiedUpcomingReminder(ctx, "refund_watchlist", id, oldDue)
        }
    }

    fun saveByajEntry(entry: ByajEntry) {
        val oldDue = byajEntries.value.firstOrNull { it.id == entry.id }?.dueDate.orEmpty()
        repository.saveByajEntry(entry)
        repository.appContext?.let { ctx ->
            if (oldDue.isNotBlank() && oldDue != entry.dueDate) {
                ExpenseWorkScheduler.cancelUnifiedUpcomingReminder(ctx, "byaj_ledger", entry.id, oldDue)
            }
            if (entry.reminderEnabled && entry.dueDate.isNotBlank()) {
                ExpenseWorkScheduler.scheduleUnifiedUpcomingReminder(
                    context = ctx,
                    sourceModule = "byaj_ledger",
                    itemId = entry.id,
                    title = entry.personName,
                    subText = if (entry.direction == "GIVEN") "Byaj Receivable" else "Byaj Payable",
                    dueDateIso = entry.dueDate,
                    amount = entry.principalAmount,
                    openScreen = "byaj_ledger",
                    isIncoming = entry.direction == "GIVEN",
                    previousDueDate = oldDue
                )
            } else {
                ExpenseWorkScheduler.cancelUnifiedUpcomingReminder(ctx, "byaj_ledger", entry.id, entry.dueDate)
            }
        }
    }

    fun deleteByajEntry(id: String) {
        val oldDue = byajEntries.value.firstOrNull { it.id == id }?.dueDate.orEmpty()
        repository.deleteByajEntry(id)
        repository.appContext?.let { ctx ->
            ExpenseWorkScheduler.cancelUnifiedUpcomingReminder(ctx, "byaj_ledger", id, oldDue)
        }
    }

    fun saveSinkingFund(item: SinkingFundItem) {
        val oldDue = sinkingFunds.value.firstOrNull { it.id == item.id }?.nextDueDate.orEmpty()
        repository.saveSinkingFund(item)
        repository.appContext?.let { ctx ->
            if (oldDue.isNotBlank() && oldDue != item.nextDueDate) {
                ExpenseWorkScheduler.cancelUnifiedUpcomingReminder(ctx, "sinking_fund", item.id, oldDue)
            }
            val remaining = (item.targetAmount - item.alreadySaved).coerceAtLeast(0.0)
            if (item.nextDueDate.isNotBlank() && remaining > 0.0) {
                ExpenseWorkScheduler.scheduleUnifiedUpcomingReminder(
                    context = ctx,
                    sourceModule = "sinking_fund",
                    itemId = item.id,
                    title = item.title,
                    subText = item.category,
                    dueDateIso = item.nextDueDate,
                    amount = remaining,
                    openScreen = "sinking_funds",
                    isIncoming = false,
                    previousDueDate = oldDue
                )
            } else {
                ExpenseWorkScheduler.cancelUnifiedUpcomingReminder(ctx, "sinking_fund", item.id, item.nextDueDate)
            }
        }
    }

    fun deleteSinkingFund(id: String) {
        val oldDue = sinkingFunds.value.firstOrNull { it.id == id }?.nextDueDate.orEmpty()
        repository.deleteSinkingFund(id)
        repository.appContext?.let { ctx ->
            ExpenseWorkScheduler.cancelUnifiedUpcomingReminder(ctx, "sinking_fund", id, oldDue)
        }
    }

    fun saveMedicalBill(item: MedicalBillItem) {
        repository.saveMedicalBill(item)
    }

    fun deleteMedicalBill(id: String) {
        repository.deleteMedicalBill(id)
    }

    fun updateLowBalanceThreshold(threshold: Double) {
        repository.updateLowBalanceThreshold(threshold)
    }

    fun restoreFromBackup(
        bundle: BackupDataBundle,
        replaceExisting: Boolean,
        onComplete: (Boolean, String) -> Unit
    ) {
        viewModelScope.launch {
            try {
                repository.restoreBackupBundle(bundle, replaceExisting)
                val modeText = if (replaceExisting) "Replaced & synced" else "Merged & synced"
                onComplete(true, "$modeText ${bundle.totalItemCount} records to Cloud")
            } catch (e: Exception) {
                onComplete(false, "Restore failed: ${e.message ?: "Unknown error"}")
            }
        }
    }

    fun clearAllDataToZero() {
        viewModelScope.launch {
            repository.clearAllDataToZero()
        }
    }

    fun reloadSampleData() {
        viewModelScope.launch {
            repository.reloadSampleData()
        }
    }

    fun resetAllData() {
        reloadSampleData()
    }
}

class ExpenseViewModelFactory(
    private val appContext: Context? = null,
    private val repository: ExpenseRepository? = null
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(ExpenseViewModel::class.java)) {
            val resolvedRepo = repository ?: run {
                val nonNullAppContext = requireNotNull(appContext) {
                    "ExpenseViewModelFactory requires either appContext or repository"
                }
                val ctx = nonNullAppContext.applicationContext ?: nonNullAppContext
                val syncManager = FirestoreSyncManager(ctx)
                ExpenseRepository(syncManager, ctx)
            }
            @Suppress("UNCHECKED_CAST")
            return ExpenseViewModel(resolvedRepo) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
