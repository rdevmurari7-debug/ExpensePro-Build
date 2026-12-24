package com.rahuldevmurari.expensepro.data.repository

import android.content.Context
import com.rahuldevmurari.expensepro.data.model.AppSubscriptionConfig
import com.rahuldevmurari.expensepro.data.model.BillSplitEntity
import com.rahuldevmurari.expensepro.data.model.BudgetEntity
import com.rahuldevmurari.expensepro.data.model.ByajEntry
import com.rahuldevmurari.expensepro.data.model.AdminPushTestRequest
import com.rahuldevmurari.expensepro.data.model.CashTallySnapshot
import com.rahuldevmurari.expensepro.data.model.CategoryRuleEntity
import com.rahuldevmurari.expensepro.data.model.CustomCategoryEntity
import com.rahuldevmurari.expensepro.data.model.FamilyGroup
import com.rahuldevmurari.expensepro.data.model.TrashEntryItem
import com.rahuldevmurari.expensepro.data.model.FamilyInvite
import com.rahuldevmurari.expensepro.data.model.FuelLog
import com.rahuldevmurari.expensepro.data.model.LoanEntity
import com.rahuldevmurari.expensepro.data.model.MedicalBillItem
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
import com.rahuldevmurari.expensepro.data.model.CreditCardBill
import com.rahuldevmurari.expensepro.data.model.InvestmentItem
import com.rahuldevmurari.expensepro.data.model.TripWalletEntity
import com.rahuldevmurari.expensepro.data.model.UdhaarEntry
import com.rahuldevmurari.expensepro.data.model.UpcomingEntity
import com.rahuldevmurari.expensepro.data.model.UserSubscriptionProfile
import com.rahuldevmurari.expensepro.data.model.UtilityMeterReading
import com.rahuldevmurari.expensepro.data.model.VehicleDocument
import com.rahuldevmurari.expensepro.data.model.VehicleMaintenanceLog
import com.rahuldevmurari.expensepro.data.model.WarrantyItem
import com.rahuldevmurari.expensepro.util.StartupSafety
import kotlinx.coroutines.flow.StateFlow
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Single source of truth repository backed 100% by Firebase Firestore.
 * Only lightweight UI preference (Dark/Light theme) is stored in SharedPreferences.
 */
class ExpenseRepository(
    private val firestoreSyncManager: FirestoreSyncManager,
    context: Context? = null
) {
    val appContext: Context? = context?.applicationContext ?: context
    // Lightweight UI settings only (Dark/Light theme)
    private val uiPrefs = try {
        appContext?.getSharedPreferences("expensepro_ui_prefs", Context.MODE_PRIVATE)
    } catch (t: Throwable) {
        StartupSafety.recordException("ExpenseRepository", "Failed to open UI SharedPreferences", t)
        null
    }

    val allTransactions: StateFlow<List<TransactionEntity>> = firestoreSyncManager.transactions
    val allBudgets: StateFlow<List<BudgetEntity>> = firestoreSyncManager.budgets
    val allSubscriptions: StateFlow<List<SubscriptionEntity>> = firestoreSyncManager.subscriptions
    val allLoans: StateFlow<List<LoanEntity>> = firestoreSyncManager.loans
    val allUpcoming: StateFlow<List<UpcomingEntity>> = firestoreSyncManager.upcoming
    val udhaarList: StateFlow<List<UdhaarEntry>> = firestoreSyncManager.udhaarList
    val savingsGoals: StateFlow<List<SavingsGoal>> = firestoreSyncManager.savingsGoals
    val quickTemplates: StateFlow<List<QuickTemplate>> = firestoreSyncManager.quickTemplates
    val recurringEntries: StateFlow<List<RecurringEntry>> = firestoreSyncManager.recurringEntries
    val fuelLogs: StateFlow<List<FuelLog>> = firestoreSyncManager.fuelLogs
    val warrantyItems: StateFlow<List<WarrantyItem>> = firestoreSyncManager.warrantyItems
    val investments: StateFlow<List<InvestmentItem>> = firestoreSyncManager.investments
    val creditCardBills: StateFlow<List<CreditCardBill>> = firestoreSyncManager.creditCardBills
    val vehicleDocs: StateFlow<List<VehicleDocument>> = firestoreSyncManager.vehicleDocs
    val billSplits: StateFlow<List<BillSplitEntity>> = firestoreSyncManager.billSplits
    val tripWallets: StateFlow<List<TripWalletEntity>> = firestoreSyncManager.tripWallets
    val shoppingLists: StateFlow<List<ShoppingListEntity>> = firestoreSyncManager.shoppingLists
    val utilityMeters: StateFlow<List<UtilityMeterReading>> = firestoreSyncManager.utilityMeters
    val refundWatchlist: StateFlow<List<RefundWatchlistItem>> = firestoreSyncManager.refundWatchlist
    val byajEntries: StateFlow<List<ByajEntry>> = firestoreSyncManager.byajEntries
    val sinkingFunds: StateFlow<List<SinkingFundItem>> = firestoreSyncManager.sinkingFunds
    val medicalBills: StateFlow<List<MedicalBillItem>> = firestoreSyncManager.medicalBills
    val vehicleMaintenanceLogs: StateFlow<List<VehicleMaintenanceLog>> = firestoreSyncManager.vehicleMaintenanceLogs
    val customCategories: StateFlow<List<CustomCategoryEntity>> = firestoreSyncManager.customCategories
    val categoryRules: StateFlow<List<CategoryRuleEntity>> = firestoreSyncManager.categoryRules
    val cashTallies: StateFlow<List<CashTallySnapshot>> = firestoreSyncManager.cashTallies
    val trashItems: StateFlow<List<TrashEntryItem>> = firestoreSyncManager.trashItems
    val trashedTransactions: StateFlow<List<TransactionEntity>> = firestoreSyncManager.trashedTransactions
    val lowBalanceThreshold: StateFlow<Double> = firestoreSyncManager.lowBalanceThreshold
    val subscriptionConfig: StateFlow<AppSubscriptionConfig> = firestoreSyncManager.subscriptionConfig
    val currentUserProfile: StateFlow<UserSubscriptionProfile> = firestoreSyncManager.currentUserProfile
    val allUsersForAdmin: StateFlow<List<UserSubscriptionProfile>> = firestoreSyncManager.allUsersForAdmin
    val pendingFamilyInvites: StateFlow<List<FamilyInvite>> = firestoreSyncManager.pendingFamilyInvites
    val sentFamilyInvites: StateFlow<List<FamilyInvite>> = firestoreSyncManager.sentFamilyInvites
    val myPaymentRequests: StateFlow<List<PaymentRequest>> = firestoreSyncManager.myPaymentRequests
    val allPaymentRequestsForAdmin: StateFlow<List<PaymentRequest>> = firestoreSyncManager.allPaymentRequestsForAdmin
    val myPaymentRecords: StateFlow<List<PaymentRecord>> = firestoreSyncManager.myPaymentRecords
    val allPaymentRecordsForAdmin: StateFlow<List<PaymentRecord>> = firestoreSyncManager.allPaymentRecordsForAdmin
    val activeFamilyGroup: StateFlow<FamilyGroup?> = firestoreSyncManager.activeFamilyGroup
    val familyMembers: StateFlow<List<String>> = firestoreSyncManager.familyMembers

    val userDisplayName: StateFlow<String> = firestoreSyncManager.userDisplayName
    val myUpiId: StateFlow<String> = firestoreSyncManager.myUpiId
    val familyCode: StateFlow<String> = firestoreSyncManager.familyCode
    val monthlySpendLimit: StateFlow<Double> = firestoreSyncManager.monthlySpendLimit

    val isNetworkAvailable: StateFlow<Boolean> = firestoreSyncManager.isNetworkAvailable
    val isCloudConnected: StateFlow<Boolean> = firestoreSyncManager.isCloudConnected
    val pendingSyncCount: StateFlow<Int> = firestoreSyncManager.pendingSyncCount
    val lastSyncTime: StateFlow<String> = firestoreSyncManager.lastSyncTime
    val isSyncingNow: StateFlow<Boolean> = firestoreSyncManager.isSyncingNow

    fun startCloudSync() {
        firestoreSyncManager.startSyncing()
    }

    fun stopCloudSync() {
        firestoreSyncManager.stopSyncing()
    }

    fun triggerManualCloudSync() {
        firestoreSyncManager.refreshCloudConnection()
    }

    // --- UI Preference Only (Dark/Light Theme) ---

    fun isDarkTheme(): Boolean {
        return try {
            uiPrefs?.getBoolean("is_dark_theme", true) ?: true
        } catch (t: Throwable) {
            StartupSafety.recordException("ExpenseRepository", "Failed to read dark theme preference; defaulting to dark", t)
            true
        }
    }

    fun setDarkTheme(isDark: Boolean) {
        try {
            uiPrefs?.edit()?.putBoolean("is_dark_theme", isDark)?.apply()
        } catch (t: Throwable) {
            StartupSafety.recordException("ExpenseRepository", "Failed to save dark theme preference", t)
        }
    }

    fun isRecentsPrivacyBlurEnabled(): Boolean {
        return try {
            uiPrefs?.getBoolean("recents_privacy_blur", false) ?: false
        } catch (_: Throwable) {
            false
        }
    }

    fun setRecentsPrivacyBlurEnabled(enabled: Boolean) {
        try {
            uiPrefs?.edit()?.putBoolean("recents_privacy_blur", enabled)?.apply()
        } catch (_: Throwable) { }
    }

    fun getBiometricLockTimeoutMs(): Long {
        return try {
            uiPrefs?.getLong("biometric_lock_timeout_ms", 0L) ?: 0L
        } catch (_: Throwable) {
            0L
        }
    }

    fun setBiometricLockTimeoutMs(timeoutMs: Long) {
        try {
            uiPrefs?.edit()?.putLong("biometric_lock_timeout_ms", timeoutMs.coerceAtLeast(0L))?.apply()
        } catch (_: Throwable) { }
    }

    fun getLastBackgroundedAtMs(): Long {
        return try {
            uiPrefs?.getLong("last_backgrounded_at_ms", 0L) ?: 0L
        } catch (_: Throwable) {
            0L
        }
    }

    fun setLastBackgroundedAtMs(timestampMs: Long) {
        try {
            uiPrefs?.edit()?.putLong("last_backgrounded_at_ms", timestampMs)?.apply()
        } catch (_: Throwable) { }
    }

    // --- User Profile & Family (Direct Firestore) ---

    fun setUserName(name: String) {
        val cleaned = name.trim()
        if (cleaned.isEmpty()) return
        firestoreSyncManager.saveUserProfile(displayName = cleaned)
        val code = familyCode.value
        if (code.isNotBlank()) {
            firestoreSyncManager.uploadFamilyMemberToGroup(code, cleaned, "Family Head / Partner")
        }
    }

    fun setFamilyCode(code: String) {
        val clean = code.trim().uppercase(Locale.getDefault()).replace(Regex("[^A-Z0-9-]"), "")
        firestoreSyncManager.saveUserProfile(familyCode = clean)
    }

    fun syncFamilyMemberAdded(memberEntry: String) {
        val code = familyCode.value
        if (code.isNotBlank()) {
            firestoreSyncManager.uploadFamilyMemberToGroup(code, memberEntry)
        }
    }

    fun syncFamilyMemberRemoved(memberEntry: String) {
        val code = familyCode.value
        if (code.isNotBlank()) {
            firestoreSyncManager.removeFamilyMemberFromGroup(code, memberEntry)
        }
    }

    fun setMonthlySpendLimit(limit: Double) {
        if (limit > 0.0) {
            firestoreSyncManager.saveUserProfile(monthlySpendLimit = limit)
        }
    }

    fun setMyUpiId(upiId: String) {
        firestoreSyncManager.saveUserProfile(myUpiId = upiId.trim())
    }

    // --- Direct Firestore CRUD ---

    fun insertTransaction(transaction: TransactionEntity) {
        firestoreSyncManager.uploadTransaction(transaction)
    }

    fun updateTransaction(transaction: TransactionEntity) {
        firestoreSyncManager.uploadTransaction(transaction)
    }

    fun deleteTransaction(id: String) {
        firestoreSyncManager.setEntityDeletedAt("tx", id, System.currentTimeMillis())
    }

    fun toggleTransactionReconciled(id: String, reconciled: Boolean) {
        firestoreSyncManager.toggleTransactionReconciled(id, reconciled)
    }

    fun insertBudget(budget: BudgetEntity) {
        firestoreSyncManager.uploadBudget(budget)
    }

    fun deleteBudget(id: String) {
        firestoreSyncManager.deleteBudgetFromCloud(id)
    }

    fun insertSubscription(subscription: SubscriptionEntity) {
        firestoreSyncManager.uploadSubscription(subscription)
    }

    fun deleteSubscription(id: String) {
        firestoreSyncManager.setEntityDeletedAt("sub", id, System.currentTimeMillis())
    }

    fun insertLoan(loan: LoanEntity) {
        firestoreSyncManager.uploadLoan(loan)
    }

    fun deleteLoan(id: String) {
        firestoreSyncManager.setEntityDeletedAt("loan", id, System.currentTimeMillis())
    }

    fun insertUpcoming(upcoming: UpcomingEntity) {
        firestoreSyncManager.uploadUpcoming(upcoming)
    }

    fun deleteUpcoming(id: String) {
        firestoreSyncManager.setEntityDeletedAt("upcoming", id, System.currentTimeMillis())
    }

    fun saveUdhaarEntry(entry: UdhaarEntry) {
        firestoreSyncManager.uploadUdhaarEntry(entry)
    }

    fun deleteUdhaarEntry(id: String) {
        firestoreSyncManager.deleteUdhaarFromCloud(id)
    }

    fun saveSavingsGoal(goal: SavingsGoal) {
        firestoreSyncManager.uploadSavingsGoal(goal)
    }

    fun deleteSavingsGoal(id: String) {
        firestoreSyncManager.deleteSavingsGoalFromCloud(id)
    }

    fun saveQuickTemplate(template: QuickTemplate) {
        firestoreSyncManager.uploadQuickTemplate(template)
    }

    fun deleteQuickTemplate(id: String) {
        firestoreSyncManager.deleteQuickTemplateFromCloud(id)
    }

    fun refreshHomeWidget() {
        firestoreSyncManager.updateHomeWidgetFromTransactions()
    }

    fun saveFcmToken(token: String) {
        firestoreSyncManager.saveFcmTokenToCloud(token)
    }

    fun deleteFcmToken(token: String) {
        firestoreSyncManager.deleteFcmTokenFromCloud(token)
    }

    fun saveRecurringEntry(entry: RecurringEntry) {
        firestoreSyncManager.uploadRecurringEntry(entry)
    }

    fun deleteRecurringEntry(id: String) {
        firestoreSyncManager.deleteRecurringEntryFromCloud(id)
    }

    fun processDueRecurringNow(): Int {
        return firestoreSyncManager.processDueRecurringEntriesNow()
    }

    fun saveFuelLog(log: FuelLog) {
        firestoreSyncManager.uploadFuelLog(log)
    }

    fun deleteFuelLog(id: String) {
        firestoreSyncManager.deleteFuelLogFromCloud(id)
    }

    fun saveVehicleMaintenanceLog(log: VehicleMaintenanceLog) {
        firestoreSyncManager.uploadVehicleMaintenanceLog(log)
    }

    fun deleteVehicleMaintenanceLog(id: String) {
        firestoreSyncManager.deleteVehicleMaintenanceLogFromCloud(id)
    }

    fun saveWarrantyItem(item: WarrantyItem) {
        firestoreSyncManager.uploadWarrantyItem(item)
    }

    fun deleteWarrantyItem(id: String) {
        firestoreSyncManager.setEntityDeletedAt("warranty", id, System.currentTimeMillis())
    }

    fun saveInvestment(item: InvestmentItem) {
        firestoreSyncManager.uploadInvestment(item)
    }

    fun deleteInvestment(id: String) {
        firestoreSyncManager.setEntityDeletedAt("investment", id, System.currentTimeMillis())
    }

    fun saveCreditCardBill(bill: CreditCardBill) {
        firestoreSyncManager.uploadCreditCardBill(bill)
    }

    fun deleteCreditCardBill(id: String) {
        firestoreSyncManager.setEntityDeletedAt("credit_card", id, System.currentTimeMillis())
    }

    fun saveVehicleDoc(doc: VehicleDocument) {
        firestoreSyncManager.uploadVehicleDoc(doc)
    }

    fun deleteVehicleDoc(id: String) {
        firestoreSyncManager.setEntityDeletedAt("vehicle_doc", id, System.currentTimeMillis())
    }

    fun saveBillSplit(split: BillSplitEntity) {
        firestoreSyncManager.uploadBillSplit(split)
    }

    fun deleteBillSplit(id: String) {
        firestoreSyncManager.deleteBillSplitFromCloud(id)
    }

    fun createFamilyInvite(
        toEmail: String = "",
        customGroupName: String? = null,
        relation: String = "Partner",
        onResult: (FamilyInvite?, String?) -> Unit
    ) {
        firestoreSyncManager.createFamilyInviteInCloud(toEmail, customGroupName, relation, onResult)
    }

    fun lookupPendingInviteByCode(code: String, onResult: (FamilyInvite?, String?) -> Unit) {
        firestoreSyncManager.lookupPendingInviteByCode(code, onResult)
    }

    fun lookupPendingInviteById(inviteId: String, onResult: (FamilyInvite?, String?) -> Unit) {
        firestoreSyncManager.lookupPendingInviteById(inviteId, onResult)
    }

    fun acceptFamilyInviteAtomic(invite: FamilyInvite, onResult: (Boolean, String) -> Unit) {
        firestoreSyncManager.acceptFamilyInviteAtomic(invite, onResult)
    }

    fun declineFamilyInvite(invite: FamilyInvite, onResult: (Boolean, String) -> Unit = { _, _ -> }) {
        firestoreSyncManager.declineFamilyInviteInCloud(invite, onResult)
    }

    fun cancelFamilyInvite(inviteId: String, onResult: (Boolean, String) -> Unit = { _, _ -> }) {
        firestoreSyncManager.cancelFamilyInviteInCloud(inviteId, onResult)
    }

    fun leaveFamilyGroup(onResult: (Boolean, String) -> Unit) {
        firestoreSyncManager.leaveCurrentFamilyGroup(onResult)
    }

    fun removeFamilyMemberByUid(targetUid: String, onResult: (Boolean, String) -> Unit) {
        firestoreSyncManager.removeMemberFromFamilyGroupByUid(targetUid, onResult)
    }

    fun renameFamilyGroup(newName: String, onResult: (Boolean, String) -> Unit = { _, _ -> }) {
        firestoreSyncManager.renameFamilyGroupInCloud(newName, onResult)
    }

    fun updateFamilyGroupPolicy(policy: String, onResult: (Boolean, String) -> Unit = { _, _ -> }) {
        firestoreSyncManager.updateFamilyGroupPolicyInCloud(policy, onResult)
    }

    fun recordFamilyMonthSettlement(yearMonth: String, note: String, onResult: (Boolean, String) -> Unit = { _, _ -> }) {
        firestoreSyncManager.recordFamilyMonthSettlementInCloud(yearMonth, note, onResult)
    }

    fun submitPaymentRequest(requestedPlan: String, billingCycle: String, amount: Double, utrOrRef: String) {
        firestoreSyncManager.submitPaymentRequestToCloud(requestedPlan, billingCycle, amount, utrOrRef)
    }

    fun submitPaymentRecord(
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
        firestoreSyncManager.submitPaymentRecordToCloud(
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
    }

    fun approvePaymentRecordAtomicByAdmin(
        record: PaymentRecord,
        notes: String = "",
        onResult: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        firestoreSyncManager.approvePaymentRecordAtomicByAdmin(record, notes, onResult)
    }

    fun saveOrUpdatePaymentRecordByAdmin(
        record: PaymentRecord,
        activateUserPlan: Boolean = false,
        onResult: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        firestoreSyncManager.saveOrUpdatePaymentRecordByAdmin(record, activateUserPlan, onResult)
    }

    fun rejectPaymentRecordByAdmin(
        record: PaymentRecord,
        notes: String,
        onResult: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        firestoreSyncManager.rejectPaymentRecordByAdmin(record, notes, onResult)
    }

    fun updatePaymentRequestByAdmin(request: PaymentRequest, newStatus: String, adminNote: String) {
        firestoreSyncManager.updatePaymentRequestByAdmin(request, newStatus, adminNote)
    }

    fun saveAppSubscriptionConfigByAdmin(config: AppSubscriptionConfig) {
        firestoreSyncManager.saveAppSubscriptionConfigByAdmin(config)
    }

    fun updateUserSubscriptionByAdmin(
        targetUid: String,
        planId: String,
        planName: String,
        expiryTimestamp: Long?,
        featureOverrides: Map<String, Boolean>
    ) {
        firestoreSyncManager.updateUserSubscriptionByAdmin(targetUid, planId, planName, expiryTimestamp, featureOverrides)
    }

    fun clearAllDataToZero() {
        firestoreSyncManager.clearAllUserData()
    }

    fun restoreBackupBundle(
        bundle: com.rahuldevmurari.expensepro.util.BackupDataBundle,
        replaceExisting: Boolean
    ) {
        if (replaceExisting) {
            firestoreSyncManager.clearAllUserData()
        }
        bundle.transactions.forEach { firestoreSyncManager.uploadTransaction(it) }
        bundle.udhaarEntries.forEach { firestoreSyncManager.uploadUdhaarEntry(it) }
        bundle.quickTemplates.forEach { firestoreSyncManager.uploadQuickTemplate(it) }
        bundle.savingsGoals.forEach { firestoreSyncManager.uploadSavingsGoal(it) }
        bundle.fuelLogs.forEach { firestoreSyncManager.uploadFuelLog(it) }
        bundle.budgets.forEach { firestoreSyncManager.uploadBudget(it) }
        bundle.subscriptions.forEach { firestoreSyncManager.uploadSubscription(it) }
        bundle.loans.forEach { firestoreSyncManager.uploadLoan(it) }
        bundle.upcomingPayments.forEach { firestoreSyncManager.uploadUpcoming(it) }
        bundle.recurringEntries.forEach { firestoreSyncManager.uploadRecurringEntry(it) }
        bundle.warrantyItems.forEach { firestoreSyncManager.uploadWarrantyItem(it) }
        bundle.investments.forEach { firestoreSyncManager.uploadInvestment(it) }
        bundle.creditCardBills.forEach { firestoreSyncManager.uploadCreditCardBill(it) }
        bundle.vehicleDocs.forEach { firestoreSyncManager.uploadVehicleDoc(it) }
        bundle.billSplits.forEach { firestoreSyncManager.uploadBillSplit(it) }
        bundle.tripWallets.forEach { firestoreSyncManager.uploadTripWallet(it) }
        bundle.shoppingLists.forEach { firestoreSyncManager.uploadShoppingList(it) }
        bundle.utilityMeters.forEach { firestoreSyncManager.uploadUtilityMeter(it) }
        bundle.refundWatchlist.forEach { firestoreSyncManager.uploadRefundWatchlistItem(it) }
        bundle.byajEntries.forEach { firestoreSyncManager.uploadByajEntry(it) }
        bundle.sinkingFunds.forEach { firestoreSyncManager.uploadSinkingFund(it) }
        bundle.medicalBills.forEach { firestoreSyncManager.uploadMedicalBill(it) }
        bundle.customCategories.forEach { firestoreSyncManager.uploadCustomCategory(it) }
        bundle.categoryRules.forEach { firestoreSyncManager.uploadCategoryRule(it) }
        bundle.cashTallies.forEach { firestoreSyncManager.uploadCashTally(it) }
    }

    fun saveTripWallet(trip: TripWalletEntity) {
        firestoreSyncManager.uploadTripWallet(trip)
    }

    fun deleteTripWallet(tripId: String) {
        firestoreSyncManager.setEntityDeletedAt("trip", tripId, System.currentTimeMillis())
    }

    fun saveShoppingList(list: ShoppingListEntity) {
        firestoreSyncManager.uploadShoppingList(list)
    }

    fun deleteShoppingList(id: String) {
        firestoreSyncManager.setEntityDeletedAt("shopping", id, System.currentTimeMillis())
    }

    fun saveRefundWatchlistItem(item: RefundWatchlistItem) {
        firestoreSyncManager.uploadRefundWatchlistItem(item)
    }

    fun deleteRefundWatchlistItem(id: String) {
        firestoreSyncManager.setEntityDeletedAt("refund", id, System.currentTimeMillis())
    }

    fun saveByajEntry(entry: ByajEntry) {
        firestoreSyncManager.uploadByajEntry(entry)
    }

    fun deleteByajEntry(id: String) {
        firestoreSyncManager.setEntityDeletedAt("byaj", id, System.currentTimeMillis())
    }

    fun saveSinkingFund(item: SinkingFundItem) {
        firestoreSyncManager.uploadSinkingFund(item)
    }

    fun deleteSinkingFund(id: String) {
        firestoreSyncManager.setEntityDeletedAt("sinking", id, System.currentTimeMillis())
    }

    fun saveMedicalBill(item: MedicalBillItem) {
        firestoreSyncManager.uploadMedicalBill(item)
    }

    fun deleteMedicalBill(id: String) {
        firestoreSyncManager.setEntityDeletedAt("medical", id, System.currentTimeMillis())
    }

    fun saveUtilityMeter(reading: UtilityMeterReading) {
        firestoreSyncManager.uploadUtilityMeter(reading)
    }

    fun deleteUtilityMeter(id: String) {
        firestoreSyncManager.setEntityDeletedAt("utility", id, System.currentTimeMillis())
    }

    fun restoreFromTrash(moduleKey: String, id: String) {
        firestoreSyncManager.setEntityDeletedAt(moduleKey, id, null)
    }

    fun deletePermanentlyFromTrash(item: TrashEntryItem) {
        firestoreSyncManager.deleteEntityPermanentlyFromTrash(item)
    }

    fun saveCustomCategory(cat: CustomCategoryEntity) {
        firestoreSyncManager.uploadCustomCategory(cat)
    }

    fun deleteCustomCategory(id: String) {
        firestoreSyncManager.deleteCustomCategoryFromCloud(id)
    }

    fun saveCategoryRule(rule: CategoryRuleEntity) {
        firestoreSyncManager.uploadCategoryRule(rule)
    }

    fun deleteCategoryRule(id: String) {
        firestoreSyncManager.deleteCategoryRuleFromCloud(id)
    }

    fun saveCashTally(snapshot: CashTallySnapshot) {
        firestoreSyncManager.uploadCashTally(snapshot)
    }

    fun deleteCashTally(id: String) {
        firestoreSyncManager.deleteCashTallyFromCloud(id)
    }

    fun sendAdminTestPush(
        targetUid: String,
        targetEmail: String,
        onResult: (AdminPushTestRequest?, String?) -> Unit
    ) = firestoreSyncManager.sendAdminTestPush(targetUid, targetEmail, onResult)

    fun updateLowBalanceThreshold(threshold: Double) {
        firestoreSyncManager.updateLowBalanceThresholdCloud(threshold)
    }

    fun reloadSampleData() {
        firestoreSyncManager.clearAllUserData()

        val cal = Calendar.getInstance()
        val curYear = cal.get(Calendar.YEAR)
        val curMonth = cal.get(Calendar.MONTH)
        val monthStr = String.format(Locale.US, "%04d-%02d", curYear, curMonth + 1)

        val prevCal = Calendar.getInstance().apply {
            time = cal.time
            add(Calendar.MONTH, -1)
        }
        val prevMonthStr = String.format(Locale.US, "%04d-%02d", prevCal.get(Calendar.YEAR), prevCal.get(Calendar.MONTH) + 1)

        fun dateForDay(monthPrefix: String, day: Int): String {
            return String.format(Locale.US, "%s-%02d", monthPrefix, day)
        }

        val sampleTxs = listOf(
            TransactionEntity("seed_1", 65000.0, "Income", "💰 Salary Credit", "Monthly Tech Company Salary", "Bank", dateForDay(monthStr, 1)),
            TransactionEntity("seed_2", 18000.0, "Expense", "🏡 Rent & Maint.", "Apartment Rent Payment", "Bank", dateForDay(monthStr, 1)),
            TransactionEntity("seed_3", 3450.0, "Expense", "🛒 Groceries", "DMart Supermarket Essentials", "Bank", dateForDay(monthStr, 2)),
            TransactionEntity("seed_4", 680.0, "Expense", "🍔 Dining & Fast Food", "Zomato Burger & Fries", "Credit Card", dateForDay(monthStr, 3)),
            TransactionEntity("seed_5", 3000.0, "Transfer", "💸 Cash Withdrawal", "ATM Cash Withdrawal", "Bank -> Cash", dateForDay(monthStr, 3)),
            TransactionEntity("seed_6", 2100.0, "Expense", "⛽ Petrol / Fuel", "BPCL Petrol Pump Refill", "Cash", dateForDay(monthStr, 5)),
            TransactionEntity("seed_7", 450.0, "Expense", "🥦 Vegetables", "Local Vegetable Market", "Cash", dateForDay(monthStr, 5)),
            TransactionEntity("seed_8", 15000.0, "Income", "💸 Business Profit", "Freelance UI Project Payout", "Bank", dateForDay(monthStr, 7)),
            TransactionEntity("seed_9", 899.0, "Expense", "🍿 Entertainment", "PVR Cinema Tickets", "Credit Card", dateForDay(monthStr, 7)),
            TransactionEntity("seed_10", 2450.0, "Expense", "💡 Utility Bills", "Electricity & Jio Fiber Bill", "Bank", dateForDay(monthStr, 8)),
            TransactionEntity("seed_11", 2899.0, "Expense", "🛍️ Clothes & Personal", "Myntra Festive Sale", "Credit Card", dateForDay(monthStr, 10)),
            TransactionEntity("seed_12", 1250.0, "Expense", "🍔 Dining & Fast Food", "Swiggy Dinner Order", "Credit Card", dateForDay(monthStr, 10)),
            TransactionEntity("seed_13", 1500.0, "Expense", "🛠️ Vehicle Care", "Bike Servicing & Oil Change", "Cash", dateForDay(monthStr, 12)),
            TransactionEntity("seed_14", 620.0, "Expense", "💊 Medicine", "Apollo Pharmacy Medicines", "Cash", dateForDay(monthStr, 12)),
            TransactionEntity("seed_15", 5000.0, "Income", "💵 Cash Added", "Bonus Cash Received", "Cash", dateForDay(monthStr, 14)),
            TransactionEntity("seed_16", 1400.0, "Expense", "⛽ Petrol / Fuel", "HP Petrol Station", "Bank", dateForDay(monthStr, 14)),
            TransactionEntity("seed_17", 4120.0, "Expense", "🛒 Groceries", "Reliance Fresh Weekly Stock", "Bank", dateForDay(monthStr, 15)),
            TransactionEntity("seed_18", 5000.0, "Expense", "🗓️ All EMI", "Credit Card Gadget EMI", "Bank", dateForDay(monthStr, 15)),
            TransactionEntity("prev_1", 65000.0, "Income", "💰 Salary Credit", "Tech Company Monthly Salary", "Bank", dateForDay(prevMonthStr, 1)),
            TransactionEntity("prev_2", 18000.0, "Expense", "🏡 Rent & Maint.", "House Rent", "Bank", dateForDay(prevMonthStr, 1)),
            TransactionEntity("prev_3", 5200.0, "Expense", "🛒 Groceries", "DMart Supermarket Shopping", "Bank", dateForDay(prevMonthStr, 5)),
            TransactionEntity("prev_4", 2300.0, "Expense", "⛽ Petrol / Fuel", "Shell Fuel Station", "Bank", dateForDay(prevMonthStr, 10)),
            TransactionEntity("prev_5", 3400.0, "Expense", "🍔 Dining & Fast Food", "Weekend Restaurant Dining", "Credit Card", dateForDay(prevMonthStr, 15)),
            TransactionEntity("prev_6", 12000.0, "Income", "💸 Business Profit", "Consulting Project Payout", "Bank", dateForDay(prevMonthStr, 20))
        )
        sampleTxs.forEach { firestoreSyncManager.uploadTransaction(it) }

        listOf(monthStr, prevMonthStr).forEach { mStr ->
            firestoreSyncManager.uploadBudget(BudgetEntity("bg_groc_$mStr", "🛒 Groceries", 12000.0, mStr))
            firestoreSyncManager.uploadBudget(BudgetEntity("bg_din_$mStr", "🍔 Dining & Fast Food", 6000.0, mStr))
            firestoreSyncManager.uploadBudget(BudgetEntity("bg_fuel_$mStr", "⛽ Petrol / Fuel", 5000.0, mStr))
            firestoreSyncManager.uploadBudget(BudgetEntity("bg_util_$mStr", "💡 Utility Bills", 4000.0, mStr))
            firestoreSyncManager.uploadBudget(BudgetEntity("bg_ent_$mStr", "🍿 Entertainment", 3000.0, mStr))
        }

        firestoreSyncManager.uploadSubscription(SubscriptionEntity("sub_1", "Netflix Premium", 649.0, 1, "Monthly", dateForDay(monthStr, 1), dateForDay(monthStr, 28)))
        firestoreSyncManager.uploadSubscription(SubscriptionEntity("sub_2", "Spotify Premium", 119.0, 1, "Monthly", dateForDay(monthStr, 5), dateForDay(monthStr, 25)))
        firestoreSyncManager.uploadSubscription(SubscriptionEntity("sub_3", "ChatGPT Plus", 1999.0, 1, "Monthly", dateForDay(monthStr, 10), dateForDay(monthStr, 30)))
        firestoreSyncManager.uploadSubscription(SubscriptionEntity("sub_4", "Amazon Prime", 1499.0, 12, "1 Year", dateForDay(prevMonthStr, 1), dateForDay(monthStr, 25)))

        firestoreSyncManager.uploadLoan(LoanEntity("ln_1", "HDFC Car Loan", "Car/Bike Loan", 350000.0, 11500.0, 36, dateForDay(prevMonthStr, 10)))
        firestoreSyncManager.uploadLoan(LoanEntity("ln_2", "Credit Card iPhone EMI", "Credit Card EMI", 45000.0, 5000.0, 9, dateForDay(monthStr, 5)))

        firestoreSyncManager.uploadUpcoming(UpcomingEntity("up_1", "Freelance Consulting Payout", 22000.0, dateForDay(monthStr, 20), "Pending"))
        firestoreSyncManager.uploadUpcoming(UpcomingEntity("up_2", "Society Maintenance Bill", 2500.0, dateForDay(monthStr, 25), "Expected"))
        firestoreSyncManager.uploadUpcoming(UpcomingEntity("up_3", "Annual Insurance Premium", 7500.0, dateForDay(monthStr, 28), "In Progress"))

        val today = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        firestoreSyncManager.uploadUdhaarEntry(UdhaarEntry("ud_1", "Rahul Sharma", "9876543210", 1500.0, "GAVE", "Dinner & Fuel Split", today, false))
        firestoreSyncManager.uploadUdhaarEntry(UdhaarEntry("ud_2", "Amit Patel", "9123456780", 3200.0, "GAVE", "Shop Udhaar Pending", today, false))
        firestoreSyncManager.uploadUdhaarEntry(UdhaarEntry("ud_3", "Vikas Bhai", "9988776655", 800.0, "GOT", "Movie Tickets", today, false))

        firestoreSyncManager.uploadSavingsGoal(SavingsGoal("gl_1", "New iPhone", "📱", 75000.0, 28000.0, "Dec 2026", 0xFF2563EB))
        firestoreSyncManager.uploadSavingsGoal(SavingsGoal("gl_2", "Emergency Fund", "🛡️", 100000.0, 45000.0, "Mar 2027", 0xFF10B981))
        firestoreSyncManager.uploadSavingsGoal(SavingsGoal("gl_3", "Diwali Family Trip", "✈️", 50000.0, 18500.0, "Nov 2026", 0xFFF59E0B))
    }
}
