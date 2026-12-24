package com.rahuldevmurari.expensepro.data.repository

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.util.Log
import com.rahuldevmurari.expensepro.auth.AuthManager
import com.rahuldevmurari.expensepro.data.model.*
import com.rahuldevmurari.expensepro.util.NotificationHelper
import com.rahuldevmurari.expensepro.util.OperationType
import com.rahuldevmurari.expensepro.util.StartupSafety
import com.rahuldevmurari.expensepro.util.handleFirestoreError
import com.rahuldevmurari.expensepro.widget.ExpenseWidgetProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Firebase Firestore real-time data source with local disk persistence (PersistentCacheSettings).
 * Writes made offline are queued in Firestore's local disk cache and automatically synced once online.
 */
class FirestoreSyncManager(
    context: Context
) {
    internal val TAG = "FirestoreSyncManager"
    internal val appContext = context.applicationContext ?: context

    // Named Firestore database initialized defensively from firebase_applet_config.xml
    // Configured with PersistentCacheSettings so offline reads & queued writes work seamlessly
    internal val db: FirebaseFirestore? = initFirestoreSafely()

    internal val auth: FirebaseAuth? = AuthManager.getAuthOrNull(appContext)
    private val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var widgetRefreshJob: Job? = null

    private fun initFirestoreSafely(): FirebaseFirestore? {
        return StartupSafety.getConfiguredFirestore(appContext)
    }

    @Volatile
    private var activeSyncUid: String? = null

    private var userDocListener: ListenerRegistration? = null
    private var txListener: ListenerRegistration? = null
    internal var familyGroupDocListener: ListenerRegistration? = null
    internal var familyTxListener: ListenerRegistration? = null
    internal var familyMembersListener: ListenerRegistration? = null
    private var budgetListener: ListenerRegistration? = null
    private var subListener: ListenerRegistration? = null
    private var loanListener: ListenerRegistration? = null
    private var upcomingListener: ListenerRegistration? = null
    private var udhaarListener: ListenerRegistration? = null
    private var goalsListener: ListenerRegistration? = null
    private var quickTemplatesListener: ListenerRegistration? = null
    private var recurringListener: ListenerRegistration? = null
    private var fuelLogsListener: ListenerRegistration? = null
    private var warrantyListener: ListenerRegistration? = null
    private var investmentsListener: ListenerRegistration? = null
    private var creditCardBillsListener: ListenerRegistration? = null
    private var vehicleDocsListener: ListenerRegistration? = null
    internal var tripWalletsListener: ListenerRegistration? = null
    internal var shoppingListsListener: ListenerRegistration? = null
    internal var utilityMetersListener: ListenerRegistration? = null
    internal var refundWatchlistListener: ListenerRegistration? = null
    internal var byajLedgerListener: ListenerRegistration? = null
    internal var sinkingFundsListener: ListenerRegistration? = null
    internal var medicalBillsListener: ListenerRegistration? = null
    internal var vehicleMaintenanceListener: ListenerRegistration? = null
    internal var customCategoriesListener: ListenerRegistration? = null
    internal var categoryRulesListener: ListenerRegistration? = null
    internal var cashTalliesListener: ListenerRegistration? = null
    internal var billSplitsListener: ListenerRegistration? = null
    internal var subscriptionConfigListener: ListenerRegistration? = null
    internal var customPlansListener: ListenerRegistration? = null
    internal var incomingFamilyInvitesListener: ListenerRegistration? = null
    internal var sentFamilyInvitesListener: ListenerRegistration? = null
    internal var myPaymentRequestsListener: ListenerRegistration? = null
    internal var myPaymentRecordsListener: ListenerRegistration? = null
    internal var adminUsersListener: ListenerRegistration? = null
    internal var adminPaymentRequestsListener: ListenerRegistration? = null
    internal var adminPaymentRecordsListener: ListenerRegistration? = null

    internal var activeFamilyListenerCode: String = ""
    internal var familyTxInitialLoaded: Boolean = false
    internal var incomingInvitesInitialLoaded: Boolean = false
    private val autoPostedRecurringKeys = mutableSetOf<String>()
    private var networkCallbackRegistered = false

    // Backing lists for personal vs. shared family transactions
    private var personalTransactionsCache: List<TransactionEntity> = emptyList()
    internal var familyTransactionsCache: List<TransactionEntity> = emptyList()

    private val _transactions = MutableStateFlow<List<TransactionEntity>>(emptyList())
    val transactions: StateFlow<List<TransactionEntity>> = _transactions.asStateFlow()

    private val _budgets = MutableStateFlow<List<BudgetEntity>>(emptyList())
    val budgets: StateFlow<List<BudgetEntity>> = _budgets.asStateFlow()

    private val _subscriptions = MutableStateFlow<List<SubscriptionEntity>>(emptyList())
    val subscriptions: StateFlow<List<SubscriptionEntity>> = _subscriptions.asStateFlow()

    private val _loans = MutableStateFlow<List<LoanEntity>>(emptyList())
    val loans: StateFlow<List<LoanEntity>> = _loans.asStateFlow()

    private val _upcoming = MutableStateFlow<List<UpcomingEntity>>(emptyList())
    val upcoming: StateFlow<List<UpcomingEntity>> = _upcoming.asStateFlow()

    private val _udhaarList = MutableStateFlow<List<UdhaarEntry>>(emptyList())
    val udhaarList: StateFlow<List<UdhaarEntry>> = _udhaarList.asStateFlow()

    private val _savingsGoals = MutableStateFlow<List<SavingsGoal>>(emptyList())
    val savingsGoals: StateFlow<List<SavingsGoal>> = _savingsGoals.asStateFlow()

    private val _quickTemplates = MutableStateFlow<List<QuickTemplate>>(emptyList())
    val quickTemplates: StateFlow<List<QuickTemplate>> = _quickTemplates.asStateFlow()

    private val _recurringEntries = MutableStateFlow<List<RecurringEntry>>(emptyList())
    val recurringEntries: StateFlow<List<RecurringEntry>> = _recurringEntries.asStateFlow()

    private val _fuelLogs = MutableStateFlow<List<FuelLog>>(emptyList())
    val fuelLogs: StateFlow<List<FuelLog>> = _fuelLogs.asStateFlow()

    private val _warrantyItems = MutableStateFlow<List<WarrantyItem>>(emptyList())
    val warrantyItems: StateFlow<List<WarrantyItem>> = _warrantyItems.asStateFlow()

    private val _investments = MutableStateFlow<List<InvestmentItem>>(emptyList())
    val investments: StateFlow<List<InvestmentItem>> = _investments.asStateFlow()

    private val _creditCardBills = MutableStateFlow<List<CreditCardBill>>(emptyList())
    val creditCardBills: StateFlow<List<CreditCardBill>> = _creditCardBills.asStateFlow()

    private val _vehicleDocs = MutableStateFlow<List<VehicleDocument>>(emptyList())
    val vehicleDocs: StateFlow<List<VehicleDocument>> = _vehicleDocs.asStateFlow()

    internal val _billSplits = MutableStateFlow<List<BillSplitEntity>>(emptyList())
    val billSplits: StateFlow<List<BillSplitEntity>> = _billSplits.asStateFlow()

    internal val _tripWallets = MutableStateFlow<List<TripWalletEntity>>(emptyList())
    val tripWallets: StateFlow<List<TripWalletEntity>> = _tripWallets.asStateFlow()

    internal val _shoppingLists = MutableStateFlow<List<ShoppingListEntity>>(emptyList())
    val shoppingLists: StateFlow<List<ShoppingListEntity>> = _shoppingLists.asStateFlow()

    internal val _utilityMeters = MutableStateFlow<List<UtilityMeterReading>>(emptyList())
    val utilityMeters: StateFlow<List<UtilityMeterReading>> = _utilityMeters.asStateFlow()

    internal val _refundWatchlist = MutableStateFlow<List<RefundWatchlistItem>>(emptyList())
    val refundWatchlist: StateFlow<List<RefundWatchlistItem>> = _refundWatchlist.asStateFlow()

    internal val _byajEntries = MutableStateFlow<List<ByajEntry>>(emptyList())
    val byajEntries: StateFlow<List<ByajEntry>> = _byajEntries.asStateFlow()

    internal val _sinkingFunds = MutableStateFlow<List<SinkingFundItem>>(emptyList())
    val sinkingFunds: StateFlow<List<SinkingFundItem>> = _sinkingFunds.asStateFlow()

    internal val _medicalBills = MutableStateFlow<List<MedicalBillItem>>(emptyList())
    val medicalBills: StateFlow<List<MedicalBillItem>> = _medicalBills.asStateFlow()

    internal val _vehicleMaintenanceLogs = MutableStateFlow<List<VehicleMaintenanceLog>>(emptyList())
    val vehicleMaintenanceLogs: StateFlow<List<VehicleMaintenanceLog>> = _vehicleMaintenanceLogs.asStateFlow()

    internal val _customCategories = MutableStateFlow<List<CustomCategoryEntity>>(emptyList())
    val customCategories: StateFlow<List<CustomCategoryEntity>> = _customCategories.asStateFlow()

    internal val _categoryRules = MutableStateFlow<List<CategoryRuleEntity>>(emptyList())
    val categoryRules: StateFlow<List<CategoryRuleEntity>> = _categoryRules.asStateFlow()

    internal val _cashTallies = MutableStateFlow<List<CashTallySnapshot>>(emptyList())
    val cashTallies: StateFlow<List<CashTallySnapshot>> = _cashTallies.asStateFlow()

    internal val _trashedTransactions = MutableStateFlow<List<TransactionEntity>>(emptyList())
    val trashedTransactions: StateFlow<List<TransactionEntity>> = _trashedTransactions.asStateFlow()

    private val trashByModule = ConcurrentHashMap<String, List<TrashEntryItem>>()
    private val _trashItems = MutableStateFlow<List<TrashEntryItem>>(emptyList())
    val trashItems: StateFlow<List<TrashEntryItem>> = _trashItems.asStateFlow()

    internal fun updateTrashForModule(moduleKey: String, items: List<TrashEntryItem>) {
        if (items.isEmpty()) {
            trashByModule.remove(moduleKey)
        } else {
            trashByModule[moduleKey] = items
        }
        _trashItems.value = trashByModule.values.flatten().sortedByDescending { it.deletedAt }
    }

    private val _lowBalanceThreshold = MutableStateFlow(5000.0)
    val lowBalanceThreshold: StateFlow<Double> = _lowBalanceThreshold.asStateFlow()

    internal val _subscriptionConfig = MutableStateFlow(AppSubscriptionConfig())
    val subscriptionConfig: StateFlow<AppSubscriptionConfig> = _subscriptionConfig.asStateFlow()

    internal val _currentUserProfile = MutableStateFlow(UserSubscriptionProfile())
    val currentUserProfile: StateFlow<UserSubscriptionProfile> = _currentUserProfile.asStateFlow()

    internal val _allUsersForAdmin = MutableStateFlow<List<UserSubscriptionProfile>>(emptyList())
    val allUsersForAdmin: StateFlow<List<UserSubscriptionProfile>> = _allUsersForAdmin.asStateFlow()

    internal val _pendingFamilyInvites = MutableStateFlow<List<FamilyInvite>>(emptyList())
    val pendingFamilyInvites: StateFlow<List<FamilyInvite>> = _pendingFamilyInvites.asStateFlow()

    internal val _sentFamilyInvites = MutableStateFlow<List<FamilyInvite>>(emptyList())
    val sentFamilyInvites: StateFlow<List<FamilyInvite>> = _sentFamilyInvites.asStateFlow()

    internal val _myPaymentRequests = MutableStateFlow<List<PaymentRequest>>(emptyList())
    val myPaymentRequests: StateFlow<List<PaymentRequest>> = _myPaymentRequests.asStateFlow()

    internal val _allPaymentRequestsForAdmin = MutableStateFlow<List<PaymentRequest>>(emptyList())
    val allPaymentRequestsForAdmin: StateFlow<List<PaymentRequest>> = _allPaymentRequestsForAdmin.asStateFlow()

    internal val _myPaymentRecords = MutableStateFlow<List<PaymentRecord>>(emptyList())
    val myPaymentRecords: StateFlow<List<PaymentRecord>> = _myPaymentRecords.asStateFlow()

    internal val _allPaymentRecordsForAdmin = MutableStateFlow<List<PaymentRecord>>(emptyList())
    val allPaymentRecordsForAdmin: StateFlow<List<PaymentRecord>> = _allPaymentRecordsForAdmin.asStateFlow()

    internal val _activeFamilyGroup = MutableStateFlow<FamilyGroup?>(null)
    val activeFamilyGroup: StateFlow<FamilyGroup?> = _activeFamilyGroup.asStateFlow()

    internal val _familyMembers = MutableStateFlow<List<String>>(emptyList())
    val familyMembers: StateFlow<List<String>> = _familyMembers.asStateFlow()

    internal val _userDisplayName = MutableStateFlow(defaultDisplayName())
    val userDisplayName: StateFlow<String> = _userDisplayName.asStateFlow()

    private val _myUpiId = MutableStateFlow("")
    val myUpiId: StateFlow<String> = _myUpiId.asStateFlow()

    internal val _familyCode = MutableStateFlow("")
    val familyCode: StateFlow<String> = _familyCode.asStateFlow()

    private val _monthlySpendLimit = MutableStateFlow(30000.0)
    val monthlySpendLimit: StateFlow<Double> = _monthlySpendLimit.asStateFlow()

    private val _isNetworkAvailable = MutableStateFlow(checkCurrentNetwork())
    val isNetworkAvailable: StateFlow<Boolean> = _isNetworkAvailable.asStateFlow()

    private val _isCloudConnected = MutableStateFlow(checkCurrentNetwork() && db != null && auth?.currentUser != null)
    val isCloudConnected: StateFlow<Boolean> = _isCloudConnected.asStateFlow()

    private val _pendingSyncCount = MutableStateFlow(0)
    val pendingSyncCount: StateFlow<Int> = _pendingSyncCount.asStateFlow()

    private val _lastSyncTime = MutableStateFlow("Live")
    val lastSyncTime: StateFlow<String> = _lastSyncTime.asStateFlow()

    internal val _isSyncingNow = MutableStateFlow(false)
    val isSyncingNow: StateFlow<Boolean> = _isSyncingNow.asStateFlow()

    // Tracks pending local offline writes per Firestore collection via snapshot metadata
    private val pendingByCollection = ConcurrentHashMap<String, Int>()

    internal fun updatePendingWrites(collectionKey: String, pendingCount: Int, isFromCache: Boolean) {
        pendingByCollection[collectionKey] = pendingCount.coerceAtLeast(0)
        val totalPending = pendingByCollection.values.sum()
        _pendingSyncCount.value = totalPending
        if (totalPending == 0 && !isFromCache && _isNetworkAvailable.value) {
            _isSyncingNow.value = false
            markCloudSyncedNow()
        } else if (totalPending > 0 && _isNetworkAvailable.value) {
            _isSyncingNow.value = true
        }
    }

    internal fun countPendingWrites(snapshot: com.google.firebase.firestore.QuerySnapshot): Int {
        val docPending = snapshot.documents.count { it.metadata.hasPendingWrites() }
        return if (docPending > 0) docPending else if (snapshot.metadata.hasPendingWrites()) 1 else 0
    }

    private fun flushPendingWritesToCloud() {
        val firestore = db ?: return
        if (!checkCurrentNetwork() || auth?.currentUser == null) return
        if (_pendingSyncCount.value > 0) {
            _isSyncingNow.value = true
        }
        try {
            firestore.enableNetwork()
            firestore.waitForPendingWrites()
                .addOnCompleteListener { task ->
                    _isSyncingNow.value = false
                    if (task.isSuccessful && checkCurrentNetwork()) {
                        pendingByCollection.clear()
                        _pendingSyncCount.value = 0
                        markCloudSyncedNow()
                    }
                }
        } catch (t: Throwable) {
            _isSyncingNow.value = false
            StartupSafety.recordException(TAG, "Failed to flush pending Firestore writes", t)
        }
    }

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            _isNetworkAvailable.value = true
            _isCloudConnected.value = db != null && auth?.currentUser != null
            flushPendingWritesToCloud()
        }

        override fun onLost(network: Network) {
            val online = checkCurrentNetwork()
            _isNetworkAvailable.value = online
            _isCloudConnected.value = online && db != null && auth?.currentUser != null
            if (!online) {
                _isSyncingNow.value = false
            }
        }
    }

    private fun defaultDisplayName(): String {
        val user = try { auth?.currentUser } catch (_: Throwable) { null }
        val fromAuth = user?.displayName?.trim()
        if (!fromAuth.isNullOrBlank()) return fromAuth
        val emailName = user?.email?.substringBefore("@")?.replaceFirstChar { it.uppercase() }
        if (!emailName.isNullOrBlank()) return emailName
        return "ExpensePro User"
    }

    private fun checkCurrentNetwork(): Boolean {
        return try {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val net = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(net) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Exception) {
            false
        }
    }

    private fun registerNetworkMonitor() {
        if (networkCallbackRegistered) return
        try {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            val req = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(req, networkCallback)
            networkCallbackRegistered = true
        } catch (e: Exception) {
            Log.w(TAG, "Could not register network callback: ${e.message}")
        }
    }

    private fun unregisterNetworkMonitor() {
        if (!networkCallbackRegistered) return
        try {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            cm.unregisterNetworkCallback(networkCallback)
        } catch (e: Exception) {
            Log.w(TAG, "Could not unregister network callback: ${e.message}")
        } finally {
            networkCallbackRegistered = false
        }
    }

    internal fun markCloudSyncedNow() {
        val nowStr = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date())
        _lastSyncTime.value = nowStr
    }

    internal fun mergeAndPublishTransactions() {
        val activeSorted: List<TransactionEntity>
        synchronized(this) {
            val merged = LinkedHashMap<String, TransactionEntity>()
            personalTransactionsCache.forEach { merged[it.id] = it }
            if (activeFamilyListenerCode.isNotBlank()) {
                familyTransactionsCache.forEach { merged[it.id] = it }
            }
            val allList = merged.values.toList()
            val (activeRaw, trashedRaw) = allList.partition { it.deletedAt == null }
            activeSorted = com.rahuldevmurari.expensepro.util.MoneyAndDateUtils.sortTransactionsDescending(activeRaw)
            _transactions.value = activeSorted
            _trashedTransactions.value = trashedRaw.sortedByDescending { it.deletedAt ?: 0L }
            updateTrashForModule(
                "tx",
                trashedRaw.map { tx ->
                    TrashEntryItem(
                        id = tx.id,
                        moduleKey = "tx",
                        moduleLabel = "Transaction",
                        title = tx.note.ifBlank { tx.category },
                        subtitle = "${tx.type} • ${tx.category} • ${tx.account} • ${tx.date}",
                        amount = tx.amount,
                        deletedAt = tx.deletedAt ?: 0L,
                        storageFileName = tx.receiptLocalFileName,
                        storageModule = "receipts"
                    )
                }
            )
        }
        updateHomeWidgetFromTransactions(activeSorted)
    }

    fun updateHomeWidgetFromTransactions(txList: List<TransactionEntity> = _transactions.value) {
        widgetRefreshJob?.cancel()
        widgetRefreshJob = syncScope.launch(Dispatchers.Default) {
            delay(1_200L)
            val nowCal = Calendar.getInstance()
            val nowYear = nowCal.get(Calendar.YEAR)
            val nowMonth = nowCal.get(Calendar.MONTH) + 1
            val todayEpochDay = com.rahuldevmurari.expensepro.util.MoneyAndDateUtils.todayEpochDay()
            var monthSpend = 0.0
            var todaySpend = 0.0
            txList.forEach { tx ->
                if (!tx.type.equals("Expense", ignoreCase = true)) return@forEach
                val txDay = com.rahuldevmurari.expensepro.util.FormatUtils.cachedEpochDay(tx.date, tx.timestamp)
                if (txDay <= 0L) return@forEach
                val parts = com.rahuldevmurari.expensepro.util.MoneyAndDateUtils.parseDateParts(tx.date)
                val txYear: Int
                val txMonth: Int
                if (parts != null) {
                    txYear = parts.year
                    txMonth = parts.month
                } else {
                    val txCal = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
                        timeInMillis = txDay * 86_400_000L
                    }
                    txYear = txCal.get(Calendar.YEAR)
                    txMonth = txCal.get(Calendar.MONTH) + 1
                }
                if (txYear == nowYear && txMonth == nowMonth) {
                    monthSpend += tx.amount
                }
                if (txDay == todayEpochDay) {
                    todaySpend += tx.amount
                }
            }
            try {
                ExpenseWidgetProvider.updateWidgetSpending(
                    context = appContext,
                    monthSpend = monthSpend,
                    todaySpend = todaySpend,
                    templates = _quickTemplates.value
                )
            } catch (t: Throwable) {
                StartupSafety.recordException(TAG, "Failed to refresh privacy-safe home screen widget", t)
            }
        }
    }

    fun startSyncing() {
        registerNetworkMonitor()
        val firestore = db
        val uid = try { auth?.currentUser?.uid } catch (t: Throwable) {
            StartupSafety.recordException(TAG, "Failed to read uid in startSyncing", t)
            null
        }
        if (firestore == null || uid == null) {
            _isCloudConnected.value = false
            return
        }

        // Centralized idempotent guard: never tear down or re-fetch listeners
        // if they are already active for this user (e.g. tab switch or recreate).
        if (activeSyncUid == uid && txListener != null) {
            _isNetworkAvailable.value = checkCurrentNetwork()
            _isCloudConnected.value = _isNetworkAvailable.value
            return
        }

        _isNetworkAvailable.value = checkCurrentNetwork()
        _isCloudConnected.value = _isNetworkAvailable.value
        Log.i(TAG, "Starting offline-first Firestore real-time listeners for user: $uid")

        stopListenersOnly()
        activeSyncUid = uid

        try {
            // 0. User Profile Document Listener (/users/{uid})
            val userDoc = firestore.collection("users").document(uid)
        userDocListener = userDoc.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
            if (error != null) {
                handleFirestoreError(error, OperationType.GET, userDoc.path)
                return@addSnapshotListener
            }
            if (snapshot != null && snapshot.exists()) {
                val cloudName = snapshot.getString("displayName")?.trim()
                _userDisplayName.value = if (!cloudName.isNullOrBlank()) cloudName else defaultDisplayName()

                parseUserSubscriptionProfile(snapshot)?.let { parsedProfile ->
                    val resolvedEmail = parsedProfile.email.ifBlank { auth?.currentUser?.email.orEmpty() }
                    _currentUserProfile.value = parsedProfile.copy(
                        uid = uid,
                        email = resolvedEmail,
                        displayName = parsedProfile.displayName.ifBlank { _userDisplayName.value }
                    )
                }

                val cloudLowBal = (snapshot.get("lowBalanceThreshold") as? Number)?.toDouble()
                if (cloudLowBal != null && cloudLowBal >= 0.0) {
                    _lowBalanceThreshold.value = cloudLowBal
                }

                val cloudLimit = (snapshot.get("monthlySpendLimit") as? Number)?.toDouble()
                if (cloudLimit != null && cloudLimit > 0.0) {
                    _monthlySpendLimit.value = cloudLimit
                }

                _myUpiId.value = snapshot.getString("my_upi_id")?.trim() ?: ""

                val rawFamilyGroup = snapshot.getString("familyGroupId")?.takeIf { it.isNotBlank() }
                    ?: snapshot.getString("familyCode")
                    ?: ""
                val cloudFamilyCode = rawFamilyGroup
                    .trim()
                    .uppercase(Locale.getDefault())
                    .replace(Regex("[^A-Z0-9-]"), "")
                _familyCode.value = cloudFamilyCode
                if (cloudFamilyCode.isNotBlank()) {
                    if (activeFamilyListenerCode != cloudFamilyCode) {
                        startFamilyGroupListener(cloudFamilyCode)
                    }
                } else {
                    stopFamilyGroupListeners()
                }
                updatePendingWrites("user_profile", if (snapshot.metadata.hasPendingWrites()) 1 else 0, snapshot.metadata.isFromCache)
            } else if (snapshot != null && !snapshot.metadata.isFromCache) {
                // Initialize user document with Google profile details only when confirmed absent on server
                val initialName = defaultDisplayName()
                val email = auth?.currentUser?.email.orEmpty().trim()
                _userDisplayName.value = initialName
                _currentUserProfile.value = UserSubscriptionProfile(
                    uid = uid,
                    email = email,
                    displayName = initialName,
                    planId = AdminConfig.PLAN_FREE,
                    planName = "Free"
                )
                saveUserProfile(displayName = initialName, isInitialCreate = true)
                updatePendingWrites("user_profile", 0, false)
            }
        }

        // 1. Personal Transactions Real-time Listener
        val txCollection = firestore.collection("users").document(uid).collection("transactions")
        txListener = txCollection.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
            if (error != null) {
                handleFirestoreError(error, OperationType.LIST, txCollection.path)
                return@addSnapshotListener
            }
            if (snapshot != null) {
                val list = snapshot.documents.mapNotNull { doc ->
                    try {
                        val docId = doc.getString("id") ?: doc.id
                        val cloudTs = (doc.get("timestamp") as? Number)?.toLong()
                            ?: doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time
                            ?: System.currentTimeMillis()
                        val rawScope = doc.getString("scope") ?: "personal"
                        val isFamFlag = doc.getBoolean("isFamilyShared") ?: false
                        val normalizedScope = when {
                            rawScope.equals("business", ignoreCase = true) -> "business"
                            rawScope.equals("family", ignoreCase = true) ||
                                rawScope.equals("shared", ignoreCase = true) ||
                                isFamFlag -> "family"
                            else -> "personal"
                        }
                        val remarksVal = doc.getString("remarks")?.takeIf { it.isNotBlank() }
                            ?: doc.getString("addedBy")?.takeIf { it.isNotBlank() }
                            ?: ""

                        @Suppress("UNCHECKED_CAST")
                        val rawSplits = doc.get("categorySplits") as? List<Map<String, Any?>>
                        val parsedSplits = rawSplits?.mapNotNull { sm ->
                            val sc = (sm["category"] as? String)?.trim().orEmpty()
                            val sa = (sm["amount"] as? Number)?.toDouble() ?: 0.0
                            if (sc.isBlank() || sa <= 0.0) null
                            else CategorySplit(category = sc, amount = sa, note = (sm["note"] as? String).orEmpty())
                        }?.takeIf { it.isNotEmpty() }

                        @Suppress("UNCHECKED_CAST")
                        val splitMembers = (doc.get("splitBetweenMembers") as? List<*>)
                            ?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotBlank() } }
                            ?.takeIf { it.isNotEmpty() }
                        @Suppress("UNCHECKED_CAST")
                        val rawExact = doc.get("exactMemberShares") as? Map<String, Any?>
                        val exactShares = rawExact?.entries?.mapNotNull { (k, v) ->
                            val d = (v as? Number)?.toDouble() ?: return@mapNotNull null
                            if (k.isBlank() || d < 0.0) null else k to d
                        }?.toMap()?.takeIf { it.isNotEmpty() }

                        TransactionEntity(
                            id = docId,
                            amount = (doc.get("amount") as? Number)?.toDouble() ?: 0.0,
                            type = doc.getString("type") ?: "Expense",
                            category = doc.getString("category") ?: "Misc",
                            note = doc.getString("note") ?: "",
                            account = doc.getString("account") ?: "Cash",
                            date = doc.getString("date") ?: "",
                            scope = normalizedScope,
                            tags = doc.getString("tags") ?: "",
                            location = doc.getString("location") ?: "",
                            remarks = remarksVal,
                            timestamp = cloudTs,
                            receiptLocalFileName = doc.getString("receiptLocalFileName") ?: "",
                            receiptCloudUrl = doc.getString("receiptCloudUrl") ?: (doc.getString("cloudUrl") ?: ""),
                            tripId = doc.getString("tripId")?.takeIf { it.isNotBlank() },
                            categorySplits = parsedSplits,
                            isInternalTransfer = doc.getBoolean("isInternalTransfer") ?: false,
                            isFamilyShared = normalizedScope == "family",
                            paidByMember = doc.getString("paidByMember") ?: "",
                            splitBetweenMembers = splitMembers,
                            splitMode = doc.getString("splitMode") ?: "EQUAL",
                            exactMemberShares = exactShares,
                            subcategory = doc.getString("subcategory")?.takeIf { it.isNotBlank() },
                            isReconciled = doc.getBoolean("isReconciled") ?: false,
                            deletedAt = (doc.get("deletedAt") as? Number)?.toLong()
                        )
                    } catch (e: Exception) {
                        Log.e(TAG, "Error mapping transaction from Firestore", e)
                        null
                    }
                }
                synchronized(this@FirestoreSyncManager) {
                    personalTransactionsCache = list
                }
                mergeAndPublishTransactions()
                val pending = countPendingWrites(snapshot)
                updatePendingWrites("transactions", pending, snapshot.metadata.isFromCache)
            }
        }

        // 2. Budgets Real-time Listener
        val budgetCol = firestore.collection("users").document(uid).collection("budgets")
        budgetListener = budgetCol.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
            if (error != null) {
                handleFirestoreError(error, OperationType.LIST, budgetCol.path)
                return@addSnapshotListener
            }
            if (snapshot != null) {
                _budgets.value = snapshot.documents.mapNotNull { doc ->
                    try {
                        BudgetEntity(
                            id = doc.getString("id") ?: doc.id,
                            category = doc.getString("category") ?: "",
                            limit = (doc.get("monthlyLimit") as? Number)?.toDouble() ?: 0.0,
                            budgetMonth = doc.getString("month") ?: "",
                            rolloverEnabled = doc.getBoolean("rolloverEnabled") ?: false
                        )
                    } catch (_: Exception) {
                        null
                    }
                }
                val pending = countPendingWrites(snapshot)
                updatePendingWrites("budgets", pending, snapshot.metadata.isFromCache)
            }
        }

        // 3. Subscriptions Real-time Listener
        val subCol = firestore.collection("users").document(uid).collection("subscriptions")
        subListener = subCol.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
            if (error != null) {
                handleFirestoreError(error, OperationType.LIST, subCol.path)
                return@addSnapshotListener
            }
            if (snapshot != null) {
                val labels = mapOf(1 to "Monthly", 3 to "3 Months", 6 to "6 Months", 9 to "9 Months", 12 to "1 Year")
                val allSubs = snapshot.documents.mapNotNull { doc ->
                    try {
                        val cyc = (doc.get("billingCycleMonths") as? Number)?.toInt() ?: 1
                        val customDays = (doc.get("customDays") as? Number)?.toInt() ?: 0
                        val storedLabel = doc.getString("cycleLabel").orEmpty()
                        val resolvedLabel = storedLabel.ifBlank {
                            if (customDays > 0) "$customDays Days" else (labels[cyc] ?: "Monthly")
                        }
                        val cloudLogo = doc.getString("customLogoCloudUrl")?.takeIf { it.isNotBlank() }
                            ?: doc.getString("cloudUrl").orEmpty()
                        SubscriptionEntity(
                            id = doc.getString("id") ?: doc.id,
                            name = doc.getString("name") ?: "",
                            amount = (doc.get("amount") as? Number)?.toDouble() ?: 0.0,
                            cycleMonths = cyc,
                            cycleLabel = resolvedLabel,
                            startDate = doc.getString("startDate") ?: "",
                            endDate = doc.getString("endDate") ?: "",
                            reminder = doc.getBoolean("reminder") ?: true,
                            scope = doc.getString("scope") ?: "personal",
                            brandId = doc.getString("brandId").orEmpty(),
                            brandDomain = doc.getString("brandDomain").orEmpty(),
                            category = doc.getString("category").orEmpty(),
                            planName = doc.getString("planName").orEmpty(),
                            customDays = customDays,
                            paymentAccount = doc.getString("paymentAccount")?.takeIf { it.isNotBlank() } ?: "Bank",
                            notes = doc.getString("notes").orEmpty(),
                            customLogoLocalPath = doc.getString("customLogoLocalPath").orEmpty(),
                            customLogoCloudUrl = cloudLogo,
                            lastPaidDate = doc.getString("lastPaidDate").orEmpty(),
                            deletedAt = (doc.get("deletedAt") as? Number)?.toLong()
                        )
                    } catch (_: Exception) {
                        null
                    }
                }
                val (activeSubs, trashedSubs) = allSubs.partition { it.deletedAt == null }
                _subscriptions.value = activeSubs
                updateTrashForModule("sub", trashedSubs.map {
                    TrashEntryItem(
                        id = it.id, moduleKey = "sub", moduleLabel = "Subscription",
                        title = it.name, subtitle = "${it.cycleLabel} • ${it.paymentAccount}",
                        amount = it.amount, deletedAt = it.deletedAt ?: 0L
                    )
                })
                val pending = countPendingWrites(snapshot)
                updatePendingWrites("subscriptions", pending, snapshot.metadata.isFromCache)
            }
        }

        // 4. Loans Real-time Listener
        val loanCol = firestore.collection("users").document(uid).collection("loans")
        loanListener = loanCol.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
            if (error != null) {
                handleFirestoreError(error, OperationType.LIST, loanCol.path)
                return@addSnapshotListener
            }
            if (snapshot != null) {
                val allLoans = snapshot.documents.mapNotNull { doc ->
                    try {
                        val totalAmt = (doc.get("totalAmount") as? Number)?.toDouble() ?: 0.0
                        val remPrincipal = (doc.get("remainingPrincipal") as? Number)?.toDouble() ?: totalAmt
                        val startStr = doc.getString("startDate") ?: ""
                        val nextDueStr = doc.getString("nextDueDate").orEmpty().ifBlank { startStr }
                        val dueDayFromDate = com.rahuldevmurari.expensepro.util.MoneyAndDateUtils.extractDayOfMonth(nextDueStr) ?: 1
                        @Suppress("UNCHECKED_CAST")
                        val rawHistory = doc.get("history") as? List<Map<String, Any?>> ?: emptyList()
                        val parsedHistory = rawHistory.mapIndexed { idx, hm ->
                            com.rahuldevmurari.expensepro.data.model.LoanHistoryEntry(
                                id = (hm["id"] as? String)?.ifBlank { "lh_$idx" } ?: "lh_$idx",
                                date = (hm["date"] as? String).orEmpty(),
                                type = (hm["type"] as? String)?.ifBlank { "EMI" } ?: "EMI",
                                amount = (hm["amount"] as? Number)?.toDouble() ?: 0.0,
                                principalPortion = (hm["principalPortion"] as? Number)?.toDouble() ?: 0.0,
                                interestPortion = (hm["interestPortion"] as? Number)?.toDouble() ?: 0.0,
                                mode = (hm["mode"] as? String).orEmpty(),
                                note = (hm["note"] as? String).orEmpty(),
                                account = (hm["account"] as? String)?.ifBlank { "Bank" } ?: "Bank",
                                txId = (hm["txId"] as? String).orEmpty()
                            )
                        }
                        @Suppress("UNCHECKED_CAST")
                        val rawRates = doc.get("rateHistory") as? List<Map<String, Any?>> ?: emptyList()
                        val parsedRates = rawRates.mapIndexed { idx, rm ->
                            com.rahuldevmurari.expensepro.data.model.LoanRateChangeEntry(
                                id = (rm["id"] as? String)?.ifBlank { "lr_$idx" } ?: "lr_$idx",
                                effectiveDate = (rm["effectiveDate"] as? String).orEmpty(),
                                oldRate = (rm["oldRate"] as? Number)?.toDouble() ?: 0.0,
                                newRate = (rm["newRate"] as? Number)?.toDouble() ?: 0.0,
                                note = (rm["note"] as? String).orEmpty()
                            )
                        }
                        LoanEntity(
                            id = doc.getString("id") ?: doc.id,
                            name = doc.getString("name") ?: "",
                            type = doc.getString("type") ?: "",
                            amount = totalAmt,
                            emi = (doc.get("monthlyEmi") as? Number)?.toDouble() ?: 0.0,
                            tenureMonths = (doc.get("tenureMonths") as? Number)?.toInt() ?: 12,
                            startDate = startStr,
                            bankName = doc.getString("bankName").orEmpty(),
                            loanAccountNumber = doc.getString("loanAccountNumber").orEmpty(),
                            remainingPrincipal = remPrincipal.coerceAtLeast(0.0),
                            interestRatePercent = (doc.get("interestRatePercent") as? Number)?.toDouble() ?: 0.0,
                            paidEmis = (doc.get("paidEmis") as? Number)?.toInt() ?: 0,
                            emiDueDay = ((doc.get("emiDueDay") as? Number)?.toInt() ?: dueDayFromDate).coerceIn(1, 31),
                            nextDueDate = nextDueStr,
                            paymentAccount = doc.getString("paymentAccount").orEmpty().ifBlank { "Bank" },
                            reminderEnabled = doc.getBoolean("reminderEnabled") ?: true,
                            autoAdvanceMonthly = doc.getBoolean("autoAdvanceMonthly") ?: true,
                            notes = doc.getString("notes").orEmpty(),
                            history = parsedHistory,
                            rateHistory = parsedRates,
                            manualClosed = doc.getBoolean("manualClosed") ?: false,
                            nocLocalFileName = doc.getString("nocLocalFileName").orEmpty(),
                            nocMimeType = doc.getString("nocMimeType").orEmpty(),
                            nocCloudUrl = doc.getString("nocCloudUrl") ?: doc.getString("cloudUrl").orEmpty(),
                            deletedAt = (doc.get("deletedAt") as? Number)?.toLong()
                        )
                    } catch (_: Exception) {
                        null
                    }
                }
                val (activeLoans, trashedLoans) = allLoans.partition { it.deletedAt == null }
                _loans.value = activeLoans
                updateTrashForModule("loan", trashedLoans.map {
                    TrashEntryItem(
                        id = it.id, moduleKey = "loan", moduleLabel = "Loan",
                        title = it.name, subtitle = "${it.type} • ${it.bankName.ifBlank { "Loan" }}",
                        amount = it.remainingPrincipal, deletedAt = it.deletedAt ?: 0L,
                        storageFileName = it.nocLocalFileName, storageModule = "loans"
                    )
                })
                val pending = countPendingWrites(snapshot)
                updatePendingWrites("loans", pending, snapshot.metadata.isFromCache)
            }
        }

        // 5. Upcoming Payments Real-time Listener
        val upcomingCol = firestore.collection("users").document(uid).collection("upcoming_payments")
        upcomingListener = upcomingCol.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
            if (error != null) {
                handleFirestoreError(error, OperationType.LIST, upcomingCol.path)
                return@addSnapshotListener
            }
            if (snapshot != null) {
                val allUpcoming = snapshot.documents.mapNotNull { doc ->
                    try {
                        val rawStatus = doc.getString("status") ?: "Pending"
                        val rawDirection = doc.getString("direction").orEmpty().ifBlank {
                            if (rawStatus.equals("Expected", ignoreCase = true)) "Incoming" else "Payable"
                        }
                        UpcomingEntity(
                            id = doc.getString("id") ?: doc.id,
                            desc = doc.getString("description") ?: doc.getString("desc") ?: "",
                            amount = (doc.get("amount") as? Number)?.toDouble() ?: 0.0,
                            dueDate = doc.getString("dueDate") ?: "",
                            status = rawStatus,
                            category = doc.getString("category").orEmpty().ifBlank { "Bill" },
                            account = doc.getString("account").orEmpty().ifBlank { "Bank" },
                            frequency = doc.getString("frequency").orEmpty().ifBlank { "One-Time" },
                            direction = rawDirection,
                            notes = doc.getString("notes").orEmpty(),
                            reminderEnabled = doc.getBoolean("reminderEnabled") ?: true,
                            deletedAt = (doc.get("deletedAt") as? Number)?.toLong()
                        )
                    } catch (_: Exception) {
                        null
                    }
                }
                val (activeUp, trashedUp) = allUpcoming.partition { it.deletedAt == null }
                _upcoming.value = activeUp
                updateTrashForModule("upcoming", trashedUp.map {
                    TrashEntryItem(
                        id = it.id, moduleKey = "upcoming", moduleLabel = "Upcoming Bill",
                        title = it.desc, subtitle = "${it.direction} • Due ${it.dueDate}",
                        amount = it.amount, deletedAt = it.deletedAt ?: 0L
                    )
                })
                val pending = countPendingWrites(snapshot)
                updatePendingWrites("upcoming_payments", pending, snapshot.metadata.isFromCache)
            }
        }

        // 6. Udhaar (Hisab-Kitab) Real-time Listener
        val udhaarCol = firestore.collection("users").document(uid).collection("udhaar_entries")
        udhaarListener = udhaarCol.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
            if (error != null) {
                handleFirestoreError(error, OperationType.LIST, udhaarCol.path)
                return@addSnapshotListener
            }
            if (snapshot != null) {
                _udhaarList.value = snapshot.documents.mapNotNull { doc ->
                    try {
                        val totalAmt = (doc.get("amount") as? Number)?.toDouble() ?: 0.0
                        val isSettled = doc.getBoolean("isSettled") ?: false
                        val paidAmt = (doc.get("paidAmount") as? Number)?.toDouble()
                            ?: if (isSettled) totalAmt else 0.0
                        val remAmt = (doc.get("remainingAmount") as? Number)?.toDouble()
                            ?: if (isSettled) 0.0 else (totalAmt - paidAmt).coerceAtLeast(0.0)
                        @Suppress("UNCHECKED_CAST")
                        val rawHistory = doc.get("paymentHistory") as? List<Map<String, Any?>> ?: emptyList()
                        val history = rawHistory.mapNotNull { item ->
                            val pAmt = (item["amount"] as? Number)?.toDouble() ?: return@mapNotNull null
                            UdhaarPaymentRecord(
                                amount = pAmt,
                                date = item["date"] as? String ?: "",
                                note = item["note"] as? String ?: ""
                            )
                        }
                        UdhaarEntry(
                            id = doc.getString("id") ?: doc.id,
                            personName = doc.getString("personName") ?: "",
                            phone = doc.getString("phone") ?: "",
                            amount = totalAmt,
                            type = doc.getString("type") ?: "GAVE",
                            note = doc.getString("note") ?: "",
                            date = doc.getString("date") ?: "",
                            isSettled = isSettled,
                            paidAmount = paidAmt,
                            remainingAmount = remAmt,
                            paymentHistory = history
                        )
                    } catch (_: Exception) {
                        null
                    }
                }.sortedByDescending { it.date }
                val pending = countPendingWrites(snapshot)
                updatePendingWrites("udhaar_entries", pending, snapshot.metadata.isFromCache)
            }
        }

        // 7. Savings Goals (Gullak) Real-time Listener
        val goalsCol = firestore.collection("users").document(uid).collection("savings_goals")
        goalsListener = goalsCol.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
            if (error != null) {
                handleFirestoreError(error, OperationType.LIST, goalsCol.path)
                return@addSnapshotListener
            }
            if (snapshot != null) {
                _savingsGoals.value = snapshot.documents.mapNotNull { doc ->
                    try {
                        SavingsGoal(
                            id = doc.getString("id") ?: doc.id,
                            title = doc.getString("title") ?: "Goal",
                            emoji = doc.getString("emoji") ?: "🎯",
                            targetAmount = (doc.get("targetAmount") as? Number)?.toDouble() ?: 50000.0,
                            savedAmount = (doc.get("savedAmount") as? Number)?.toDouble() ?: 0.0,
                            deadline = doc.getString("deadline") ?: "",
                            colorHex = (doc.get("colorHex") as? Number)?.toLong() ?: 0xFF2563EB,
                            planFrequency = doc.getString("planFrequency") ?: "",
                            planInstallmentAmount = (doc.get("planInstallmentAmount") as? Number)?.toDouble() ?: 0.0
                        )
                    } catch (_: Exception) {
                        null
                    }
                }
                val pending = countPendingWrites(snapshot)
                updatePendingWrites("savings_goals", pending, snapshot.metadata.isFromCache)
            }
        }

        // 8. Quick Templates Real-time Listener
        val qtCol = firestore.collection("users").document(uid).collection("quick_templates")
        quickTemplatesListener = qtCol.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
            if (error != null) {
                handleFirestoreError(error, OperationType.LIST, qtCol.path)
                return@addSnapshotListener
            }
            if (snapshot != null) {
                _quickTemplates.value = snapshot.documents.mapNotNull { doc ->
                    try {
                        QuickTemplate(
                            id = doc.getString("id") ?: doc.id,
                            title = doc.getString("title") ?: "Quick Expense",
                            amount = (doc.get("amount") as? Number)?.toDouble() ?: 0.0,
                            category = doc.getString("category") ?: "📌 Misc / Other",
                            accountType = doc.getString("accountType") ?: "Cash",
                            icon = doc.getString("icon") ?: "☕"
                        )
                    } catch (_: Exception) {
                        null
                    }
                }
                val pending = countPendingWrites(snapshot)
                updatePendingWrites("quick_templates", pending, snapshot.metadata.isFromCache)
                updateHomeWidgetFromTransactions(_transactions.value)
            }
        }

        // 9. Auto-Recurring Entries Real-time Listener
        val recCol = firestore.collection("users").document(uid).collection("recurring_entries")
        recurringListener = recCol.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
            if (error != null) {
                handleFirestoreError(error, OperationType.LIST, recCol.path)
                return@addSnapshotListener
            }
            if (snapshot != null) {
                val list = snapshot.documents.mapNotNull { doc ->
                    try {
                        RecurringEntry(
                            id = doc.getString("id") ?: doc.id,
                            title = doc.getString("title") ?: "Recurring",
                            amount = (doc.get("amount") as? Number)?.toDouble() ?: 0.0,
                            type = doc.getString("type") ?: "Expense",
                            category = doc.getString("category") ?: "🏡 Rent & Maint.",
                            account = doc.getString("account") ?: "Bank",
                            dayOfMonth = ((doc.get("dayOfMonth") as? Number)?.toInt() ?: 1).coerceIn(1, 28),
                            lastPostedMonth = doc.getString("lastPostedMonth") ?: "",
                            isActive = doc.getBoolean("isActive") ?: true,
                            isPaused = doc.getBoolean("isPaused") ?: false,
                            skippedMonths = (doc.get("skippedMonths") as? List<*>)?.mapNotNull { it as? String }.orEmpty(),
                            endDate = doc.getString("endDate") ?: "",
                            maxOccurrences = ((doc.get("maxOccurrences") as? Number)?.toInt() ?: 0).coerceAtLeast(0),
                            occurrencesPosted = ((doc.get("occurrencesPosted") as? Number)?.toInt() ?: 0).coerceAtLeast(0),
                            isVariableAmount = doc.getBoolean("isVariableAmount") ?: false,
                            nextRunDate = doc.getString("nextRunDate") ?: ""
                        )
                    } catch (_: Exception) {
                        null
                    }
                }.sortedBy { it.dayOfMonth }
                _recurringEntries.value = list
                val pending = countPendingWrites(snapshot)
                updatePendingWrites("recurring_entries", pending, snapshot.metadata.isFromCache)
                checkAndAutoPostDueRecurring(list)
            }
        }

        // 10. Vehicle Fuel & Mileage Logs Real-time Listener
        val fuelCol = firestore.collection("users").document(uid).collection("fuel_logs")
        fuelLogsListener = fuelCol.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
            if (error != null) {
                handleFirestoreError(error, OperationType.LIST, fuelCol.path)
                return@addSnapshotListener
            }
            if (snapshot != null) {
                _fuelLogs.value = snapshot.documents.mapNotNull { doc ->
                    try {
                        FuelLog(
                            id = doc.getString("id") ?: doc.id,
                            vehicleName = doc.getString("vehicleName") ?: "My Vehicle",
                            odometerKm = (doc.get("odometerKm") as? Number)?.toDouble() ?: 0.0,
                            fuelQuantity = (doc.get("fuelQuantity") as? Number)?.toDouble() ?: 0.0,
                            unit = doc.getString("unit") ?: "L",
                            amount = (doc.get("amount") as? Number)?.toDouble() ?: 0.0,
                            date = doc.getString("date") ?: "",
                            transactionId = doc.getString("transactionId") ?: "",
                            timestamp = (doc.get("timestamp") as? Number)?.toLong() ?: System.currentTimeMillis(),
                            fuelType = doc.getString("fuelType") ?: if ((doc.getString("unit") ?: "L").equals("kg", ignoreCase = true)) "CNG" else "Petrol",
                            previousOdometerKm = (doc.get("previousOdometerKm") as? Number)?.toDouble() ?: 0.0,
                            isFullTank = doc.getBoolean("isFullTank") ?: true,
                            notes = doc.getString("notes") ?: ""
                        )
                    } catch (_: Exception) {
                        null
                    }
                }.sortedByDescending { it.timestamp }
                val pending = countPendingWrites(snapshot)
                updatePendingWrites("fuel_logs", pending, snapshot.metadata.isFromCache)
            }
        }

        // 11. Bill & Warranty Vault Real-time Listener (users/{uid}/warranty_vault — metadata only)
        val warrantyCol = firestore.collection("users").document(uid).collection("warranty_vault")
        warrantyListener = warrantyCol.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
            if (error != null) {
                handleFirestoreError(error, OperationType.LIST, warrantyCol.path)
                return@addSnapshotListener
            }
            if (snapshot != null) {
                val allWarranty = snapshot.documents.mapNotNull { doc ->
                    try {
                        WarrantyItem(
                            id = doc.getString("id") ?: doc.id,
                            productName = doc.getString("productName") ?: "",
                            category = doc.getString("category") ?: "Electronics",
                            brandOrStore = doc.getString("brandOrStore") ?: "",
                            purchaseDate = doc.getString("purchaseDate") ?: "",
                            purchasePrice = (doc.get("purchasePrice") as? Number)?.toDouble() ?: 0.0,
                            warrantyDuration = doc.getString("warrantyDuration") ?: "1Y",
                            expiryDate = doc.getString("expiryDate") ?: "",
                            serialNumber = doc.getString("serialNumber") ?: "",
                            notes = doc.getString("notes") ?: "",
                            localImageFileName = doc.getString("localImageFileName") ?: "",
                            timestamp = (doc.get("timestamp") as? Number)?.toLong() ?: System.currentTimeMillis(),
                            cloudUrl = doc.getString("cloudUrl") ?: "",
                            deletedAt = (doc.get("deletedAt") as? Number)?.toLong()
                        )
                    } catch (_: Exception) {
                        null
                    }
                }.sortedBy { it.expiryDate }
                val (activeW, trashedW) = allWarranty.partition { it.deletedAt == null }
                _warrantyItems.value = activeW
                updateTrashForModule("warranty", trashedW.map {
                    TrashEntryItem(
                        id = it.id, moduleKey = "warranty", moduleLabel = "Warranty",
                        title = it.productName, subtitle = "${it.category} • Exp ${it.expiryDate}",
                        amount = it.purchasePrice, deletedAt = it.deletedAt ?: 0L,
                        storageFileName = it.localImageFileName, storageModule = "warranty"
                    )
                })
                val pending = countPendingWrites(snapshot)
                updatePendingWrites("warranty_vault", pending, snapshot.metadata.isFromCache)
            }
        }

        // 12. Investments (SIP / FD / RD / LIC / PPF) Real-time Listener
        val invCol = firestore.collection("users").document(uid).collection("investments")
        investmentsListener = invCol.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
            if (error != null) {
                handleFirestoreError(error, OperationType.LIST, invCol.path)
                return@addSnapshotListener
            }
            if (snapshot != null) {
                val allInv = snapshot.documents.mapNotNull { doc ->
                    try {
                        InvestmentItem(
                            id = doc.getString("id") ?: doc.id,
                            name = doc.getString("name") ?: "",
                            type = doc.getString("type") ?: "SIP / Mutual Fund",
                            principalAmount = (doc.get("principalAmount") as? Number)?.toDouble() ?: 0.0,
                            frequency = doc.getString("frequency") ?: "Monthly",
                            startDate = doc.getString("startDate") ?: "",
                            nextDueDate = doc.getString("nextDueDate") ?: "",
                            maturityDate = doc.getString("maturityDate") ?: "",
                            expectedReturnPercent = (doc.get("expectedReturnPercent") as? Number)?.toDouble() ?: 10.0,
                            policyOrFolioNo = doc.getString("policyOrFolioNo") ?: "",
                            manualCurrentValue = (doc.get("manualCurrentValue") as? Number)?.toDouble(),
                            notes = doc.getString("notes") ?: "",
                            timestamp = (doc.get("timestamp") as? Number)?.toLong() ?: System.currentTimeMillis(),
                            status = doc.getString("status") ?: "Active",
                            totalInvested = (doc.get("totalInvested") as? Number)?.toDouble() ?: 0.0,
                            maturityAutoCredit = doc.getBoolean("maturityAutoCredit") ?: false,
                            targetAccount = doc.getString("targetAccount") ?: "Bank",
                            maturedDate = doc.getString("maturedDate") ?: "",
                            maturityTxId = doc.getString("maturityTxId") ?: "",
                            nomineeName = doc.getString("nomineeName") ?: "",
                            nomineeRelation = doc.getString("nomineeRelation") ?: "",
                            nomineePhone = doc.getString("nomineePhone") ?: "",
                            localFileName = doc.getString("localFileName") ?: "",
                            mimeType = doc.getString("mimeType") ?: "image/jpeg",
                            cloudUrl = doc.getString("cloudUrl") ?: "",
                            deletedAt = (doc.get("deletedAt") as? Number)?.toLong()
                        )
                    } catch (_: Exception) {
                        null
                    }
                }.sortedBy { it.nextDueDate.ifBlank { it.maturityDate } }
                val (activeInv, trashedInv) = allInv.partition { it.deletedAt == null }
                _investments.value = activeInv
                updateTrashForModule("investment", trashedInv.map {
                    TrashEntryItem(
                        id = it.id, moduleKey = "investment", moduleLabel = "Investment",
                        title = it.name, subtitle = "${it.type} • ${it.status}",
                        amount = it.manualCurrentValue ?: it.totalInvested.takeIf { v -> v > 0 } ?: it.principalAmount,
                        deletedAt = it.deletedAt ?: 0L,
                        storageFileName = it.localFileName, storageModule = "investments"
                    )
                })
                val pending = countPendingWrites(snapshot)
                updatePendingWrites("investments", pending, snapshot.metadata.isFromCache)
            }
        }

        // 13. Credit Card Bills Real-time Listener
        val ccCol = firestore.collection("users").document(uid).collection("credit_card_bills")
        creditCardBillsListener = ccCol.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
            if (error != null) {
                handleFirestoreError(error, OperationType.LIST, ccCol.path)
                return@addSnapshotListener
            }
            if (snapshot != null) {
                val allCc = snapshot.documents.mapNotNull { doc ->
                    try {
                        CreditCardBill(
                            id = doc.getString("id") ?: doc.id,
                            cardName = doc.getString("cardName") ?: "",
                            last4Digits = doc.getString("last4Digits") ?: "",
                            statementDate = doc.getString("statementDate") ?: "",
                            dueDate = doc.getString("dueDate") ?: "",
                            billAmount = (doc.get("billAmount") as? Number)?.toDouble() ?: 0.0,
                            minimumDue = (doc.get("minimumDue") as? Number)?.toDouble() ?: 0.0,
                            notes = doc.getString("notes") ?: "",
                            lastPaidDate = doc.getString("lastPaidDate") ?: "",
                            timestamp = (doc.get("timestamp") as? Number)?.toLong() ?: System.currentTimeMillis(),
                            creditLimit = (doc.get("creditLimit") as? Number)?.toDouble(),
                            unbilledSpend = (doc.get("unbilledSpend") as? Number)?.toDouble(),
                            annualFeeAmount = (doc.get("annualFeeAmount") as? Number)?.toDouble() ?: 0.0,
                            feeWaiverTarget = (doc.get("feeWaiverTarget") as? Number)?.toDouble() ?: 0.0,
                            waiverYearStart = doc.getString("waiverYearStart") ?: "",
                            manualYearSpendOffset = (doc.get("manualYearSpendOffset") as? Number)?.toDouble() ?: 0.0,
                            rewardPointsBalance = (doc.get("rewardPointsBalance") as? Number)?.toDouble() ?: 0.0,
                            rewardPointsExpiryDate = doc.getString("rewardPointsExpiryDate") ?: "",
                            rewardLog = (doc.get("rewardLog") as? List<*>)?.mapNotNull { raw ->
                                val m = raw as? Map<*, *> ?: return@mapNotNull null
                                RewardPointEntry(
                                    id = (m["id"] as? String).orEmpty(),
                                    date = (m["date"] as? String).orEmpty(),
                                    type = (m["type"] as? String) ?: "EARNED",
                                    points = (m["points"] as? Number)?.toDouble() ?: 0.0,
                                    note = (m["note"] as? String).orEmpty()
                                )
                            }.orEmpty(),
                            remainingBalance = (doc.get("remainingBalance") as? Number)?.toDouble() ?: 0.0,
                            partialPaidAmount = (doc.get("partialPaidAmount") as? Number)?.toDouble() ?: 0.0,
                            deletedAt = (doc.get("deletedAt") as? Number)?.toLong()
                        )
                    } catch (_: Exception) {
                        null
                    }
                }.sortedBy { it.dueDate }
                val (activeCc, trashedCc) = allCc.partition { it.deletedAt == null }
                _creditCardBills.value = activeCc
                updateTrashForModule("credit_card", trashedCc.map {
                    TrashEntryItem(
                        id = it.id, moduleKey = "credit_card", moduleLabel = "Credit Card",
                        title = it.cardName, subtitle = "Due ${it.dueDate}",
                        amount = it.billAmount, deletedAt = it.deletedAt ?: 0L
                    )
                })
                val pending = countPendingWrites(snapshot)
                updatePendingWrites("credit_card_bills", pending, snapshot.metadata.isFromCache)
            }
        }

        // 14. Vehicle & Document Expiry Real-time Listener
        val vDocCol = firestore.collection("users").document(uid).collection("vehicle_docs")
        vehicleDocsListener = vDocCol.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
            if (error != null) {
                handleFirestoreError(error, OperationType.LIST, vDocCol.path)
                return@addSnapshotListener
            }
            if (snapshot != null) {
                val allVDocs = snapshot.documents.mapNotNull { doc ->
                    try {
                        VehicleDocument(
                            id = doc.getString("id") ?: doc.id,
                            title = doc.getString("title") ?: "",
                            docType = doc.getString("docType") ?: "Insurance",
                            vehicleOrDocNumber = doc.getString("vehicleOrDocNumber") ?: "",
                            expiryDate = doc.getString("expiryDate") ?: "",
                            providerOrGarage = doc.getString("providerOrGarage") ?: "",
                            notes = doc.getString("notes") ?: "",
                            timestamp = (doc.get("timestamp") as? Number)?.toLong() ?: System.currentTimeMillis(),
                            localFileName = doc.getString("localFileName") ?: "",
                            mimeType = doc.getString("mimeType") ?: "",
                            cloudUrl = doc.getString("cloudUrl") ?: "",
                            deletedAt = (doc.get("deletedAt") as? Number)?.toLong()
                        )
                    } catch (_: Exception) {
                        null
                    }
                }.sortedBy { it.expiryDate }
                val (activeVd, trashedVd) = allVDocs.partition { it.deletedAt == null }
                _vehicleDocs.value = activeVd
                updateTrashForModule("vehicle_doc", trashedVd.map {
                    TrashEntryItem(
                        id = it.id, moduleKey = "vehicle_doc", moduleLabel = "Vehicle Doc",
                        title = it.title, subtitle = "${it.docType} • Exp ${it.expiryDate}",
                        amount = null, deletedAt = it.deletedAt ?: 0L,
                        storageFileName = it.localFileName, storageModule = "vehicle_docs"
                    )
                })
                val pending = countPendingWrites(snapshot)
                updatePendingWrites("vehicle_docs", pending, snapshot.metadata.isFromCache)
            }
        }

        // 15. Bill Splits, Dynamic Plans Config, Family Invites, Payment Requests & Admin Desk Listeners
        startEnterpriseAndFeatureListeners(uid)
        // 16. v4.3 Part 2 Listeners (Trip Wallets, Shopping Checklists, Utility & Solar Meters)
        startV43Listeners(uid)
        // 17. v4.4 Part C Listeners (Custom Categories, Auto-Category Rules, Cash Tallies & App Health)
        startPartCListeners(uid)
        } catch (t: Throwable) {
            StartupSafety.recordException(TAG, "Failed while attaching Firestore snapshot listeners", t)
            _isCloudConnected.value = false
        }
    }

    private fun computeNextRunDate(dayOfMonth: Int, fromCal: Calendar = Calendar.getInstance()): String {
        val nextCal = (fromCal.clone() as Calendar).apply {
            add(Calendar.MONTH, 1)
            set(Calendar.DAY_OF_MONTH, dayOfMonth.coerceIn(1, 28))
        }
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(nextCal.time)
    }

    private fun checkAndAutoPostDueRecurring(entries: List<RecurringEntry>) {
        val uid = auth?.currentUser?.uid ?: return
        val cal = Calendar.getInstance()
        val currentYm = String.format(Locale.US, "%04d-%02d", cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1)
        val todayDay = cal.get(Calendar.DAY_OF_MONTH)
        val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)

        val dueEntries = entries.filter { entry ->
            val pastEndDate = entry.endDate.isNotBlank() && todayStr > entry.endDate
            val reachedMax = entry.maxOccurrences > 0 && entry.occurrencesPosted >= entry.maxOccurrences
            val skippedThisMonth = currentYm in entry.skippedMonths
            entry.isActive && !entry.isPaused && !pastEndDate && !reachedMax && !skippedThisMonth &&
                entry.amount > 0.0 && entry.dayOfMonth <= todayDay && entry.lastPostedMonth != currentYm
        }
        if (dueEntries.isEmpty()) return

        syncScope.launch {
            for (entry in dueEntries) {
                val guardKey = "${uid}_${entry.id}_${currentYm}_${if (entry.isVariableAmount) "var" else "fix"}"
                synchronized(autoPostedRecurringKeys) {
                    if (autoPostedRecurringKeys.contains(guardKey)) return@launch
                    autoPostedRecurringKeys.add(guardKey)
                }
                if (entry.isVariableAmount) {
                    NotificationHelper.notifyVariableRecurringPrompt(
                        appContext,
                        recId = entry.id,
                        title = entry.title,
                        estimatedAmount = entry.amount,
                        type = entry.type,
                        account = entry.account,
                        ym = currentYm
                    )
                    continue
                }
                val tx = TransactionEntity(
                    id = "rec_${entry.id}_$currentYm",
                    amount = entry.amount,
                    type = entry.type,
                    category = entry.category,
                    note = "${entry.title} (Auto-Recurring)",
                    account = entry.account,
                    date = todayStr,
                    scope = "personal",
                    tags = "auto-recurring",
                    location = "",
                    remarks = "Auto-posted on day ${entry.dayOfMonth}",
                    timestamp = System.currentTimeMillis()
                )
                uploadTransaction(tx)
                val nextPosted = entry.occurrencesPosted + 1
                val shouldDeactivate = entry.maxOccurrences > 0 && nextPosted >= entry.maxOccurrences
                uploadRecurringEntry(
                    entry.copy(
                        lastPostedMonth = currentYm,
                        occurrencesPosted = nextPosted,
                        isActive = if (shouldDeactivate) false else entry.isActive,
                        nextRunDate = computeNextRunDate(entry.dayOfMonth, cal)
                    )
                )
                NotificationHelper.notifyRecurringPosted(appContext, entry.title, entry.amount, entry.type, recId = entry.id, ym = currentYm)
            }
        }
    }

    fun processDueRecurringEntriesNow(): Int {
        val cal = Calendar.getInstance()
        val currentYm = String.format(Locale.US, "%04d-%02d", cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1)
        val todayDay = cal.get(Calendar.DAY_OF_MONTH)
        val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
        val due = _recurringEntries.value.filter { entry ->
            val pastEndDate = entry.endDate.isNotBlank() && todayStr > entry.endDate
            val reachedMax = entry.maxOccurrences > 0 && entry.occurrencesPosted >= entry.maxOccurrences
            val skippedThisMonth = currentYm in entry.skippedMonths
            entry.isActive && !entry.isPaused && !pastEndDate && !reachedMax && !skippedThisMonth &&
                entry.amount > 0.0 && entry.dayOfMonth <= todayDay && entry.lastPostedMonth != currentYm
        }
        if (due.isNotEmpty()) {
            checkAndAutoPostDueRecurring(due)
        }
        return due.size
    }

    fun refreshCloudConnection() {
        val firestore = db
        val online = checkCurrentNetwork()
        _isNetworkAvailable.value = online
        _isCloudConnected.value = online && firestore != null && auth?.currentUser != null
        if (_isCloudConnected.value && firestore != null) {
            if (txListener == null) {
                startSyncing()
            }
            _isSyncingNow.value = true
            try {
                firestore.enableNetwork()
                firestore.waitForPendingWrites()
                    .addOnCompleteListener { task ->
                        _isSyncingNow.value = false
                        if (task.isSuccessful && checkCurrentNetwork()) {
                            pendingByCollection.clear()
                            _pendingSyncCount.value = 0
                            markCloudSyncedNow()
                        }
                    }
            } catch (t: Throwable) {
                _isSyncingNow.value = false
                StartupSafety.recordException(TAG, "Failed to refresh cloud connection", t)
            }
        } else {
            _isSyncingNow.value = false
        }
    }

    private fun stopListenersOnly() {
        activeSyncUid = null
        userDocListener?.remove()
        userDocListener = null
        txListener?.remove()
        txListener = null
        stopFamilyGroupListeners()
        budgetListener?.remove()
        budgetListener = null
        subListener?.remove()
        subListener = null
        loanListener?.remove()
        loanListener = null
        upcomingListener?.remove()
        upcomingListener = null
        udhaarListener?.remove()
        udhaarListener = null
        goalsListener?.remove()
        goalsListener = null
        quickTemplatesListener?.remove()
        quickTemplatesListener = null
        recurringListener?.remove()
        recurringListener = null
        fuelLogsListener?.remove()
        fuelLogsListener = null
        warrantyListener?.remove()
        warrantyListener = null
        investmentsListener?.remove()
        investmentsListener = null
        creditCardBillsListener?.remove()
        creditCardBillsListener = null
        vehicleDocsListener?.remove()
        vehicleDocsListener = null
        stopV43Listeners()
        stopPartCListeners()
        stopEnterpriseAndFeatureListeners()
    }

    fun stopSyncing() {
        stopListenersOnly()
        unregisterNetworkMonitor()
        pendingByCollection.clear()
        _pendingSyncCount.value = 0
        _isSyncingNow.value = false
        synchronized(this) {
            personalTransactionsCache = emptyList()
            familyTransactionsCache = emptyList()
        }
        _transactions.value = emptyList()
        _budgets.value = emptyList()
        _subscriptions.value = emptyList()
        _loans.value = emptyList()
        _upcoming.value = emptyList()
        _udhaarList.value = emptyList()
        _savingsGoals.value = emptyList()
        _quickTemplates.value = emptyList()
        _recurringEntries.value = emptyList()
        _fuelLogs.value = emptyList()
        _warrantyItems.value = emptyList()
        _investments.value = emptyList()
        _creditCardBills.value = emptyList()
        _vehicleDocs.value = emptyList()
        _billSplits.value = emptyList()
        _tripWallets.value = emptyList()
        _shoppingLists.value = emptyList()
        _utilityMeters.value = emptyList()
        _refundWatchlist.value = emptyList()
        _byajEntries.value = emptyList()
        _sinkingFunds.value = emptyList()
        _medicalBills.value = emptyList()
        _vehicleMaintenanceLogs.value = emptyList()
        _customCategories.value = emptyList()
        _categoryRules.value = emptyList()
        _cashTallies.value = emptyList()
        _trashedTransactions.value = emptyList()
        trashByModule.clear()
        _trashItems.value = emptyList()
        _currentUserProfile.value = UserSubscriptionProfile()
        _allUsersForAdmin.value = emptyList()
        _pendingFamilyInvites.value = emptyList()
        _sentFamilyInvites.value = emptyList()
        _myPaymentRequests.value = emptyList()
        _allPaymentRequestsForAdmin.value = emptyList()
        _myPaymentRecords.value = emptyList()
        _allPaymentRecordsForAdmin.value = emptyList()
        _myUpiId.value = ""
        _familyCode.value = ""
        _activeFamilyGroup.value = null
        _familyMembers.value = emptyList()
        _isCloudConnected.value = false
        try {
            ExpenseWidgetProvider.clearWidgetDisplayOnSignOut(appContext)
        } catch (t: Throwable) {
            StartupSafety.recordException(TAG, "Failed to clear home widget on sign-out", t)
        }
    }

    /**
     * Saves the device FCM token at `users/{uid}/fcmTokens/{tokenId}` for instant
     * closed-app push notifications via Firebase Cloud Functions v2.
     */
    fun saveFcmTokenToCloud(token: String) {
        val clean = token.trim()
        if (clean.isBlank()) return
        val firestore = db ?: return
        val uid = auth?.currentUser?.uid ?: return
        val safeDocId = clean.take(180).replace('/', '_')
        val payload = hashMapOf<String, Any>(
            "token" to clean,
            "platform" to "android",
            "updatedAt" to FieldValue.serverTimestamp(),
            "userEmail" to (auth?.currentUser?.email?.trim()?.lowercase(Locale.US).orEmpty())
        )
        firestore.collection("users").document(uid)
            .collection("fcmTokens").document(safeDocId)
            .set(payload, SetOptions.merge())
            .addOnFailureListener { e ->
                Log.w(TAG, "Failed saving FCM token: ${e.message}")
            }
    }

    fun deleteFcmTokenFromCloud(token: String) {
        val clean = token.trim()
        if (clean.isBlank()) return
        val firestore = db ?: return
        val uid = auth?.currentUser?.uid ?: return
        val safeDocId = clean.take(180).replace('/', '_')
        firestore.collection("users").document(uid)
            .collection("fcmTokens").document(safeDocId)
            .delete()
            .addOnFailureListener { e ->
                Log.w(TAG, "Failed deleting FCM token: ${e.message}")
            }
    }

    // --- User Profile Document CRUD (/users/{uid}) ---

    fun saveUserProfile(
        displayName: String? = null,
        familyCode: String? = null,
        monthlySpendLimit: Double? = null,
        myUpiId: String? = null,
        isInitialCreate: Boolean = false
    ) {
        val firestore = db ?: return
        val currentUser = auth?.currentUser ?: return
        val uid = currentUser.uid
        val payload = hashMapOf<String, Any>(
            "uid" to uid,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (isInitialCreate) {
            payload["plan"] = AdminConfig.PLAN_FREE
            payload["planId"] = AdminConfig.PLAN_FREE
            payload["planName"] = "Free"
        }
        currentUser.email?.let { payload["email"] = it.trim().lowercase(Locale.US) }
        if (displayName != null) {
            val cleaned = displayName.trim().take(100)
            if (cleaned.isNotEmpty()) {
                payload["displayName"] = cleaned
                _userDisplayName.value = cleaned
            }
        }
        if (familyCode != null) {
            val cleanCode = familyCode.trim().uppercase(Locale.getDefault()).replace(Regex("[^A-Z0-9-]"), "")
            payload["familyCode"] = cleanCode
            payload["familyGroupId"] = cleanCode
            _familyCode.value = cleanCode
            if (cleanCode.isNotBlank()) {
                startFamilyGroupListener(cleanCode)
            } else {
                stopFamilyGroupListeners()
            }
        }
        if (monthlySpendLimit != null && monthlySpendLimit > 0.0) {
            payload["monthlySpendLimit"] = monthlySpendLimit
            _monthlySpendLimit.value = monthlySpendLimit
        }
        if (myUpiId != null) {
            val cleanUpi = myUpiId.trim().take(100)
            payload["my_upi_id"] = cleanUpi
            _myUpiId.value = cleanUpi
        }

        try {
            val docRef = firestore.collection("users").document(uid)
            docRef.set(payload, SetOptions.merge())
                .addOnSuccessListener { markCloudSyncedNow() }
                .addOnFailureListener { e ->
                    handleFirestoreError(e, OperationType.WRITE, docRef.path)
                }
        } catch (t: Throwable) {
            StartupSafety.recordException(TAG, "Failed to save user profile to Firestore", t)
        }
    }

    fun updateLowBalanceThresholdCloud(threshold: Double) {
        val safe = threshold.coerceAtLeast(0.0)
        _lowBalanceThreshold.value = safe
        val firestore = db ?: return
        val uid = auth?.currentUser?.uid ?: return
        firestore.collection("users").document(uid)
            .set(mapOf("lowBalanceThreshold" to safe, "updatedAt" to FieldValue.serverTimestamp()), SetOptions.merge())
    }
}

