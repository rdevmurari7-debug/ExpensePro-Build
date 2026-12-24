package com.rahuldevmurari.expensepro.data.repository

import android.util.Log
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.Source
import com.rahuldevmurari.expensepro.data.model.BudgetEntity
import com.rahuldevmurari.expensepro.data.model.FuelLog
import com.rahuldevmurari.expensepro.data.model.LoanEntity
import com.rahuldevmurari.expensepro.data.model.QuickTemplate
import com.rahuldevmurari.expensepro.data.model.RecurringEntry
import com.rahuldevmurari.expensepro.data.model.SavingsGoal
import com.rahuldevmurari.expensepro.data.model.SubscriptionEntity
import com.rahuldevmurari.expensepro.data.model.TransactionEntity
import com.rahuldevmurari.expensepro.data.model.CreditCardBill
import com.rahuldevmurari.expensepro.data.model.InvestmentItem
import com.rahuldevmurari.expensepro.data.model.UdhaarEntry
import com.rahuldevmurari.expensepro.data.model.UpcomingEntity
import com.rahuldevmurari.expensepro.data.model.VehicleDocument
import com.rahuldevmurari.expensepro.data.model.VehicleMaintenanceLog
import com.rahuldevmurari.expensepro.data.model.WarrantyItem
import com.rahuldevmurari.expensepro.util.OperationType
import com.rahuldevmurari.expensepro.util.handleFirestoreError
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun FirestoreSyncManager.uploadTransaction(tx: TransactionEntity) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val isFamily = tx.canonicalScope == "family"
    val normalizedScope = tx.canonicalScope
    val docRef = firestore.collection("users").document(uid).collection("transactions").document(tx.id)
    val payload = hashMapOf<String, Any>(
        "id" to tx.id,
        "userId" to uid,
        "amount" to tx.amount.coerceAtLeast(0.0),
        "type" to tx.type,
        "category" to tx.category.ifBlank { "Misc" },
        "note" to tx.note,
        "account" to tx.account.ifBlank { "Cash" },
        "date" to tx.date.ifBlank { SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date()) },
        "scope" to normalizedScope,
        "isFamilyShared" to isFamily,
        "isInternalTransfer" to tx.isInternalTransfer,
        "tags" to tx.tags,
        "location" to tx.location,
        "remarks" to tx.remarks,
        "receiptLocalFileName" to tx.receiptLocalFileName,
        "receiptCloudUrl" to tx.receiptCloudUrl,
        "timestamp" to tx.timestamp,
        "isReconciled" to tx.isReconciled,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
    if (!tx.subcategory.isNullOrBlank()) {
        payload["subcategory"] = tx.subcategory.trim().take(100)
    }
    if (tx.deletedAt != null) {
        payload["deletedAt"] = tx.deletedAt
    }
    if (!tx.tripId.isNullOrBlank()) {
        payload["tripId"] = tx.tripId
    }
    if (tx.paidByMember.isNotBlank()) {
        payload["paidByMember"] = tx.paidByMember.trim().take(100)
    }
    if (!tx.splitBetweenMembers.isNullOrEmpty()) {
        payload["splitBetweenMembers"] = tx.splitBetweenMembers.map { it.trim().take(80) }.filter { it.isNotBlank() }.take(30)
        payload["splitMode"] = if (tx.splitMode.equals("EXACT", ignoreCase = true)) "EXACT" else "EQUAL"
    }
    if (!tx.exactMemberShares.isNullOrEmpty()) {
        payload["exactMemberShares"] = tx.exactMemberShares.filterValues { it >= 0.0 }
    }
    if (!tx.categorySplits.isNullOrEmpty()) {
        payload["categorySplits"] = tx.categorySplits.map { sp ->
            hashMapOf<String, Any>(
                "category" to sp.category.trim().take(100),
                "amount" to sp.amount.coerceAtLeast(0.0),
                "note" to sp.note.trim().take(160)
            )
        }
    }
    docRef.set(payload)
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e ->
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
        }

    val famCode = _familyCode.value
    if (famCode.isNotBlank()) {
        if (isFamily) {
            uploadTransactionToFamilyGroup(famCode, tx)
        } else {
            firestore.collection("family_groups").document(famCode).collection("transactions").document(tx.id).delete()
        }
    }
}

fun FirestoreSyncManager.deleteTransactionFromCloud(id: String) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val docRef = firestore.collection("users").document(uid).collection("transactions").document(id)
    docRef.delete()
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e ->
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
        }

    val famCode = _familyCode.value
    if (famCode.isNotBlank()) {
        firestore.collection("family_groups").document(famCode).collection("transactions").document(id).delete()
    }
}

fun FirestoreSyncManager.uploadBudget(budget: BudgetEntity) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val docRef = firestore.collection("users").document(uid).collection("budgets").document(budget.id)
    val payload = hashMapOf<String, Any>(
        "id" to budget.id,
        "userId" to uid,
        "category" to budget.category,
        "monthlyLimit" to budget.limit.coerceAtLeast(0.0),
        "month" to budget.budgetMonth,
        "rolloverEnabled" to budget.rolloverEnabled,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
    docRef.set(payload)
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e ->
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
        }
}

fun FirestoreSyncManager.deleteBudgetFromCloud(id: String) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val docRef = firestore.collection("users").document(uid).collection("budgets").document(id)
    docRef.delete()
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e ->
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
        }
}

fun FirestoreSyncManager.uploadSubscription(sub: SubscriptionEntity) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val docRef = firestore.collection("users").document(uid).collection("subscriptions").document(sub.id)
    val payload = hashMapOf<String, Any>(
        "id" to sub.id,
        "userId" to uid,
        "name" to sub.name,
        "amount" to sub.amount.coerceAtLeast(0.0),
        "billingCycleMonths" to sub.cycleMonths.coerceAtLeast(1),
        "cycleLabel" to sub.cycleLabel,
        "customDays" to sub.customDays.coerceAtLeast(0),
        "startDate" to sub.startDate,
        "endDate" to sub.endDate,
        "reminder" to sub.reminder,
        "scope" to sub.scope,
        "brandId" to sub.brandId,
        "brandDomain" to sub.brandDomain,
        "category" to sub.category,
        "planName" to sub.planName,
        "paymentAccount" to sub.paymentAccount,
        "notes" to sub.notes,
        "customLogoLocalPath" to sub.customLogoLocalPath,
        "customLogoCloudUrl" to sub.customLogoCloudUrl,
        "lastPaidDate" to sub.lastPaidDate,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
    if (sub.customLogoCloudUrl.isNotBlank()) {
        payload["cloudUrl"] = sub.customLogoCloudUrl
    }
    sub.deletedAt?.let { payload["deletedAt"] = it }
    docRef.set(payload)
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e ->
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
        }
}

fun FirestoreSyncManager.deleteSubscriptionFromCloud(id: String) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val docRef = firestore.collection("users").document(uid).collection("subscriptions").document(id)
    docRef.delete()
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e ->
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
        }
}

fun FirestoreSyncManager.uploadLoan(loan: LoanEntity) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val docRef = firestore.collection("users").document(uid).collection("loans").document(loan.id)
    val payload = hashMapOf<String, Any>(
        "id" to loan.id,
        "userId" to uid,
        "name" to loan.name.trim(),
        "type" to loan.type.trim(),
        "totalAmount" to loan.amount.coerceAtLeast(0.0),
        "remainingPrincipal" to loan.remainingPrincipal.coerceAtLeast(0.0),
        "monthlyEmi" to loan.emi.coerceAtLeast(0.0),
        "interestRatePercent" to loan.interestRatePercent.coerceAtLeast(0.0),
        "tenureMonths" to loan.tenureMonths.coerceAtLeast(1),
        "paidEmis" to loan.paidEmis.coerceAtLeast(0),
        "emiDueDay" to loan.emiDueDay.coerceIn(1, 31),
        "startDate" to loan.startDate.trim(),
        "nextDueDate" to loan.effectiveNextDueDate.trim(),
        "bankName" to loan.bankName.trim(),
        "loanAccountNumber" to loan.loanAccountNumber.trim(),
        "paymentAccount" to loan.paymentAccount.ifBlank { "Bank" },
        "reminderEnabled" to loan.reminderEnabled,
        "autoAdvanceMonthly" to loan.autoAdvanceMonthly,
        "notes" to loan.notes.trim(),
        "manualClosed" to loan.manualClosed,
        "nocLocalFileName" to loan.nocLocalFileName.take(180),
        "nocMimeType" to loan.nocMimeType.take(80),
        "nocCloudUrl" to loan.nocCloudUrl.take(800),
        "history" to loan.history.takeLast(400).map { h ->
            hashMapOf<String, Any>(
                "id" to h.id,
                "date" to h.date,
                "type" to h.type,
                "amount" to h.amount.coerceAtLeast(0.0),
                "principalPortion" to h.principalPortion.coerceAtLeast(0.0),
                "interestPortion" to h.interestPortion.coerceAtLeast(0.0),
                "mode" to h.mode,
                "note" to h.note.take(240),
                "account" to h.account,
                "txId" to h.txId
            )
        },
        "rateHistory" to loan.rateHistory.takeLast(100).map { r ->
            hashMapOf<String, Any>(
                "id" to r.id,
                "effectiveDate" to r.effectiveDate,
                "oldRate" to r.oldRate.coerceAtLeast(0.0),
                "newRate" to r.newRate.coerceAtLeast(0.0),
                "note" to r.note.take(240)
            )
        },
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
    loan.deletedAt?.let { payload["deletedAt"] = it }
    docRef.set(payload)
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e ->
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
        }
}

fun FirestoreSyncManager.deleteLoanFromCloud(id: String) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val docRef = firestore.collection("users").document(uid).collection("loans").document(id)
    docRef.delete()
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e ->
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
        }
}

fun FirestoreSyncManager.uploadUpcoming(item: UpcomingEntity) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val docRef = firestore.collection("users").document(uid).collection("upcoming_payments").document(item.id)
    val payload = hashMapOf<String, Any>(
        "id" to item.id,
        "userId" to uid,
        "description" to item.desc.trim(),
        "amount" to item.amount.coerceAtLeast(0.0),
        "dueDate" to item.dueDate.trim(),
        "status" to item.status.ifBlank { "Pending" },
        "category" to item.category.ifBlank { "Bill" },
        "account" to item.account.ifBlank { "Bank" },
        "frequency" to item.frequency.ifBlank { "One-Time" },
        "direction" to item.direction.ifBlank { "Payable" },
        "notes" to item.notes.trim(),
        "reminderEnabled" to item.reminderEnabled,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
    item.deletedAt?.let { payload["deletedAt"] = it }
    docRef.set(payload)
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e ->
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
        }
}

fun FirestoreSyncManager.deleteUpcomingFromCloud(id: String) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val docRef = firestore.collection("users").document(uid).collection("upcoming_payments").document(id)
    docRef.delete()
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e ->
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
        }
}

fun FirestoreSyncManager.uploadUdhaarEntry(entry: UdhaarEntry) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val docRef = firestore.collection("users").document(uid).collection("udhaar_entries").document(entry.id)
    val normalizedPaid = entry.paidAmount.coerceAtLeast(0.0)
    val normalizedRemaining = if (entry.isSettled) 0.0 else entry.remainingAmount.coerceAtLeast(0.0)
    val historyPayload = entry.paymentHistory.map { rec ->
        mapOf(
            "amount" to rec.amount.coerceAtLeast(0.0),
            "date" to rec.date.trim().take(20),
            "note" to rec.note.trim().take(200)
        )
    }
    val payload = hashMapOf<String, Any>(
        "id" to entry.id,
        "userId" to uid,
        "personName" to entry.personName.trim().take(100),
        "phone" to entry.phone.trim().take(30),
        "amount" to entry.amount.coerceAtLeast(0.0),
        "type" to if (entry.type == "GOT") "GOT" else "GAVE",
        "note" to entry.note.trim().take(500),
        "date" to entry.date.trim().take(20),
        "isSettled" to entry.isSettled,
        "paidAmount" to normalizedPaid,
        "remainingAmount" to normalizedRemaining,
        "paymentHistory" to historyPayload,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
    docRef.set(payload)
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e ->
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
        }
}

fun FirestoreSyncManager.deleteUdhaarFromCloud(id: String) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val docRef = firestore.collection("users").document(uid).collection("udhaar_entries").document(id)
    docRef.delete()
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e ->
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
        }
}

fun FirestoreSyncManager.uploadSavingsGoal(goal: SavingsGoal) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val docRef = firestore.collection("users").document(uid).collection("savings_goals").document(goal.id)
    val payload = hashMapOf<String, Any>(
        "id" to goal.id,
        "userId" to uid,
        "title" to goal.title.trim().take(100),
        "emoji" to goal.emoji.ifBlank { "🎯" }.take(20),
        "targetAmount" to goal.targetAmount.coerceAtLeast(1.0),
        "savedAmount" to goal.savedAmount.coerceAtLeast(0.0),
        "deadline" to goal.deadline.trim().take(30),
        "colorHex" to goal.colorHex,
        "planFrequency" to goal.planFrequency.trim().take(24),
        "planInstallmentAmount" to goal.planInstallmentAmount.coerceAtLeast(0.0),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
    docRef.set(payload)
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e ->
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
        }
}

fun FirestoreSyncManager.deleteSavingsGoalFromCloud(id: String) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val docRef = firestore.collection("users").document(uid).collection("savings_goals").document(id)
    docRef.delete()
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e ->
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
        }
}

fun FirestoreSyncManager.uploadQuickTemplate(template: QuickTemplate) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val docRef = firestore.collection("users").document(uid).collection("quick_templates").document(template.id)
    val payload = hashMapOf<String, Any>(
        "id" to template.id,
        "userId" to uid,
        "title" to template.title.trim().take(60),
        "amount" to template.amount.coerceAtLeast(0.0),
        "category" to template.category.ifBlank { "📌 Misc / Other" }.take(80),
        "accountType" to template.accountType.ifBlank { "Cash" }.take(40),
        "icon" to template.icon.ifBlank { "☕" }.take(20),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
    docRef.set(payload)
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e ->
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
        }
}

fun FirestoreSyncManager.deleteQuickTemplateFromCloud(id: String) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val docRef = firestore.collection("users").document(uid).collection("quick_templates").document(id)
    docRef.delete()
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e ->
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
        }
}

fun FirestoreSyncManager.uploadRecurringEntry(entry: RecurringEntry) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val docRef = firestore.collection("users").document(uid).collection("recurring_entries").document(entry.id)
    val payload = hashMapOf<String, Any>(
        "id" to entry.id,
        "userId" to uid,
        "title" to entry.title.trim().take(100),
        "amount" to entry.amount.coerceAtLeast(0.0),
        "type" to if (entry.type == "Income") "Income" else "Expense",
        "category" to entry.category.ifBlank { "🏡 Rent & Maint." }.take(80),
        "account" to entry.account.ifBlank { "Bank" }.take(40),
        "dayOfMonth" to entry.dayOfMonth.coerceIn(1, 28),
        "lastPostedMonth" to entry.lastPostedMonth.trim().take(10),
        "isActive" to entry.isActive,
        "isPaused" to entry.isPaused,
        "skippedMonths" to entry.skippedMonths.distinct().take(120),
        "endDate" to entry.endDate.trim().take(20),
        "maxOccurrences" to entry.maxOccurrences.coerceAtLeast(0),
        "occurrencesPosted" to entry.occurrencesPosted.coerceAtLeast(0),
        "isVariableAmount" to entry.isVariableAmount,
        "nextRunDate" to entry.nextRunDate.trim().take(20),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
    docRef.set(payload)
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e ->
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
        }
}

fun FirestoreSyncManager.deleteRecurringEntryFromCloud(id: String) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val docRef = firestore.collection("users").document(uid).collection("recurring_entries").document(id)
    docRef.delete()
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e ->
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
        }
}

fun FirestoreSyncManager.uploadFuelLog(log: FuelLog) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val docRef = firestore.collection("users").document(uid).collection("fuel_logs").document(log.id)
    val payload = hashMapOf<String, Any>(
        "id" to log.id,
        "userId" to uid,
        "vehicleName" to log.vehicleName.trim().ifBlank { "My Vehicle" }.take(80),
        "fuelType" to log.fuelType.trim().ifBlank { "Petrol" }.take(20),
        "previousOdometerKm" to log.previousOdometerKm.coerceAtLeast(0.0),
        "odometerKm" to log.odometerKm.coerceAtLeast(0.0),
        "fuelQuantity" to log.fuelQuantity.coerceAtLeast(0.01),
        "unit" to if (log.unit.equals("kg", ignoreCase = true)) "kg" else "L",
        "amount" to log.amount.coerceAtLeast(0.0),
        "date" to log.date.trim().take(20),
        "transactionId" to log.transactionId.trim().take(80),
        "isFullTank" to log.isFullTank,
        "notes" to log.notes.trim().take(500),
        "timestamp" to log.timestamp,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
    docRef.set(payload)
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e ->
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
        }
}

fun FirestoreSyncManager.deleteFuelLogFromCloud(id: String) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val docRef = firestore.collection("users").document(uid).collection("fuel_logs").document(id)
    docRef.delete()
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e ->
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
        }
}

fun FirestoreSyncManager.uploadWarrantyItem(item: WarrantyItem) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val docRef = firestore.collection("users").document(uid).collection("warranty_vault").document(item.id)
    val payload = hashMapOf<String, Any>(
        "id" to item.id,
        "userId" to uid,
        "productName" to item.productName.trim().ifBlank { "Item" }.take(120),
        "category" to item.category.trim().ifBlank { "Electronics" }.take(60),
        "brandOrStore" to item.brandOrStore.trim().take(120),
        "purchaseDate" to item.purchaseDate.trim().take(20),
        "purchasePrice" to item.purchasePrice.coerceAtLeast(0.0),
        "warrantyDuration" to item.warrantyDuration.trim().ifBlank { "1Y" }.take(30),
        "expiryDate" to item.expiryDate.trim().take(20),
        "serialNumber" to item.serialNumber.trim().take(120),
        "notes" to item.notes.trim().take(500),
        "localImageFileName" to item.localImageFileName.trim().take(160),
        "cloudUrl" to item.cloudUrl.trim().take(800),
        "timestamp" to item.timestamp,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
    item.deletedAt?.let { payload["deletedAt"] = it }
    docRef.set(payload)
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e ->
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
        }
}

fun FirestoreSyncManager.deleteWarrantyItemFromCloud(id: String) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val docRef = firestore.collection("users").document(uid).collection("warranty_vault").document(id)
    docRef.delete()
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e ->
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
        }
}

fun FirestoreSyncManager.uploadInvestment(item: InvestmentItem) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val docRef = firestore.collection("users").document(uid).collection("investments").document(item.id)
    val payload = hashMapOf<String, Any?>(
        "id" to item.id,
        "userId" to uid,
        "name" to item.name.trim().ifBlank { "Investment" }.take(120),
        "type" to item.type.trim().ifBlank { "SIP / Mutual Fund" }.take(60),
        "principalAmount" to item.principalAmount.coerceAtLeast(0.0),
        "frequency" to item.frequency.trim().ifBlank { "Monthly" }.take(40),
        "startDate" to item.startDate.trim().take(20),
        "nextDueDate" to item.nextDueDate.trim().take(20),
        "maturityDate" to item.maturityDate.trim().take(20),
        "expectedReturnPercent" to item.expectedReturnPercent.coerceIn(0.0, 100.0),
        "policyOrFolioNo" to item.policyOrFolioNo.trim().take(100),
        "manualCurrentValue" to item.manualCurrentValue?.coerceAtLeast(0.0),
        "status" to if (item.status == "Matured") "Matured" else "Active",
        "totalInvested" to item.totalInvested.coerceAtLeast(0.0),
        "maturityAutoCredit" to item.maturityAutoCredit,
        "targetAccount" to item.targetAccount.ifBlank { "Bank" }.take(60),
        "maturedDate" to item.maturedDate.trim().take(20),
        "maturityTxId" to item.maturityTxId.trim().take(128),
        "nomineeName" to item.nomineeName.trim().take(120),
        "nomineeRelation" to item.nomineeRelation.trim().take(60),
        "nomineePhone" to item.nomineePhone.trim().take(30),
        "localFileName" to item.localFileName.trim().take(180),
        "mimeType" to item.mimeType.ifBlank { "image/jpeg" }.take(80),
        "cloudUrl" to item.cloudUrl.trim().take(800),
        "notes" to item.notes.trim().take(500),
        "timestamp" to item.timestamp,
        "deletedAt" to item.deletedAt,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
    docRef.set(payload)
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e ->
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
        }
}

fun FirestoreSyncManager.deleteInvestmentFromCloud(id: String) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val docRef = firestore.collection("users").document(uid).collection("investments").document(id)
    docRef.delete()
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e ->
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
        }
}

fun FirestoreSyncManager.uploadCreditCardBill(bill: CreditCardBill) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val docRef = firestore.collection("users").document(uid).collection("credit_card_bills").document(bill.id)
    val payload = hashMapOf<String, Any>(
        "id" to bill.id,
        "userId" to uid,
        "cardName" to bill.cardName.trim().ifBlank { "Credit Card" }.take(120),
        "last4Digits" to bill.last4Digits.filter { it.isDigit() }.take(4),
        "statementDate" to bill.statementDate.trim().take(20),
        "dueDate" to bill.dueDate.trim().take(20),
        "billAmount" to bill.billAmount.coerceAtLeast(0.0),
        "minimumDue" to bill.minimumDue.coerceAtLeast(0.0),
        "notes" to bill.notes.trim().take(500),
        "lastPaidDate" to bill.lastPaidDate.trim().take(20),
        "annualFeeAmount" to bill.annualFeeAmount.coerceAtLeast(0.0),
        "feeWaiverTarget" to bill.feeWaiverTarget.coerceAtLeast(0.0),
        "waiverYearStart" to bill.waiverYearStart.trim().take(20),
        "manualYearSpendOffset" to bill.manualYearSpendOffset.coerceAtLeast(0.0),
        "rewardPointsBalance" to bill.rewardPointsBalance,
        "rewardPointsExpiryDate" to bill.rewardPointsExpiryDate.trim().take(20),
        "rewardLog" to bill.rewardLog.take(200).map { entry ->
            hashMapOf(
                "id" to entry.id,
                "date" to entry.date.take(20),
                "type" to if (entry.type == "REDEEMED") "REDEEMED" else "EARNED",
                "points" to entry.points,
                "note" to entry.note.take(200)
            )
        },
        "remainingBalance" to bill.remainingBalance.coerceAtLeast(0.0),
        "partialPaidAmount" to bill.partialPaidAmount.coerceAtLeast(0.0),
        "timestamp" to bill.timestamp,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
    bill.creditLimit?.takeIf { it >= 0.0 }?.let { payload["creditLimit"] = it }
    bill.unbilledSpend?.takeIf { it >= 0.0 }?.let { payload["unbilledSpend"] = it }
    bill.deletedAt?.let { payload["deletedAt"] = it }
    docRef.set(payload)
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e ->
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
        }
}

fun FirestoreSyncManager.deleteCreditCardBillFromCloud(id: String) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val docRef = firestore.collection("users").document(uid).collection("credit_card_bills").document(id)
    docRef.delete()
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e ->
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
        }
}

fun FirestoreSyncManager.uploadVehicleDoc(docItem: VehicleDocument) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val docRef = firestore.collection("users").document(uid).collection("vehicle_docs").document(docItem.id)
    val payload = hashMapOf<String, Any>(
        "id" to docItem.id,
        "userId" to uid,
        "title" to docItem.title.trim().ifBlank { "Vehicle Doc" }.take(120),
        "docType" to docItem.docType.trim().ifBlank { "Insurance" }.take(60),
        "vehicleOrDocNumber" to docItem.vehicleOrDocNumber.trim().take(80),
        "expiryDate" to docItem.expiryDate.trim().take(20),
        "providerOrGarage" to docItem.providerOrGarage.trim().take(120),
        "notes" to docItem.notes.trim().take(500),
        "localFileName" to docItem.localFileName.trim().take(160),
        "mimeType" to docItem.mimeType.trim().take(80),
        "cloudUrl" to docItem.cloudUrl.trim().take(800),
        "timestamp" to docItem.timestamp,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
    docItem.deletedAt?.let { payload["deletedAt"] = it }
    docRef.set(payload)
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e ->
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
        }
}

fun FirestoreSyncManager.deleteVehicleDocFromCloud(id: String) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val docRef = firestore.collection("users").document(uid).collection("vehicle_docs").document(id)
    docRef.delete()
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e ->
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
        }
}

fun FirestoreSyncManager.uploadVehicleMaintenanceLog(log: VehicleMaintenanceLog) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val docRef = firestore.collection("users").document(uid).collection("vehicle_maintenance").document(log.id)
    val payload = hashMapOf<String, Any>(
        "id" to log.id,
        "userId" to uid,
        "vehicleName" to log.vehicleName.trim().ifBlank { "My Vehicle" }.take(80),
        "date" to log.date.trim().take(20),
        "type" to log.type.trim().ifBlank { "Service" }.take(40),
        "cost" to log.cost.coerceAtLeast(0.0),
        "odometerKm" to log.odometerKm.coerceAtLeast(0.0),
        "garage" to log.garage.trim().take(120),
        "notes" to log.notes.trim().take(500),
        "localFileName" to log.localFileName.trim().take(180),
        "mimeType" to log.mimeType.ifBlank { "image/jpeg" }.take(80),
        "cloudUrl" to log.cloudUrl.trim().take(800),
        "linkedTxId" to log.linkedTxId.trim().take(128),
        "timestamp" to log.timestamp,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
    docRef.set(payload)
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e ->
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
        }
}

fun FirestoreSyncManager.deleteVehicleMaintenanceLogFromCloud(id: String) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val docRef = firestore.collection("users").document(uid).collection("vehicle_maintenance").document(id)
    docRef.delete()
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e ->
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
        }
}

/**
 * Non-blocking offline-first clear: deletes all known documents from local Firestore cache
 * immediately via WriteBatch (without awaiting server confirmation), and also sweeps local
 * Source.CACHE snapshots so cached docs are removed instantly and synced in the background.
 */
fun FirestoreSyncManager.clearAllUserData() {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    try {
        val userRef = firestore.collection("users").document(uid)
        val knownCollections: Map<String, List<String>> = mapOf(
            "transactions" to transactions.value.map { it.id },
            "budgets" to budgets.value.map { it.id },
            "subscriptions" to subscriptions.value.map { it.id },
            "loans" to loans.value.map { it.id },
            "upcoming_payments" to upcoming.value.map { it.id },
            "udhaar_entries" to udhaarList.value.map { it.id },
            "savings_goals" to savingsGoals.value.map { it.id },
            "quick_templates" to quickTemplates.value.map { it.id },
            "recurring_entries" to recurringEntries.value.map { it.id },
            "fuel_logs" to fuelLogs.value.map { it.id },
            "warranty_vault" to warrantyItems.value.map { it.id },
            "investments" to investments.value.map { it.id },
            "credit_card_bills" to creditCardBills.value.map { it.id },
            "vehicle_docs" to vehicleDocs.value.map { it.id },
            "bill_splits" to billSplits.value.map { it.id },
            "trip_wallets" to tripWallets.value.map { it.id },
            "shopping_lists" to shoppingLists.value.map { it.id },
            "utility_meters" to utilityMeters.value.map { it.id },
            "refund_watchlist" to refundWatchlist.value.map { it.id },
            "byaj_ledger" to byajEntries.value.map { it.id },
            "sinking_funds" to sinkingFunds.value.map { it.id },
            "medical_bills" to medicalBills.value.map { it.id },
            "vehicle_maintenance" to vehicleMaintenanceLogs.value.map { it.id },
            "custom_categories" to customCategories.value.map { it.id },
            "category_rules" to categoryRules.value.map { it.id },
            "cash_tallies" to cashTallies.value.map { it.id }
        )

        val knownRefs = knownCollections.flatMap { (colName, ids) ->
            ids.distinct().map { id -> userRef.collection(colName).document(id) }
        }
        knownRefs.chunked(450).forEach { chunk ->
            val batch = firestore.batch()
            chunk.forEach { batch.delete(it) }
            batch.commit()
                .addOnSuccessListener { markCloudSyncedNow() }
                .addOnFailureListener { e ->
                    Log.w(TAG, "Background batch delete warning: ${e.message}")
                }
        }

        // Sweep any additional cached-only documents from local disk cache without touching server
        knownCollections.keys.forEach { colName ->
            val knownIdSet = knownCollections[colName].orEmpty().toHashSet()
            userRef.collection(colName).get(Source.CACHE)
                .addOnSuccessListener { snap ->
                    val extraRefs = snap.documents
                        .filter { it.id !in knownIdSet }
                        .map { it.reference }
                    extraRefs.chunked(450).forEach { chunk ->
                        val batch = firestore.batch()
                        chunk.forEach { batch.delete(it) }
                        batch.commit()
                    }
                }
        }
    } catch (e: Exception) {
        Log.e(TAG, "Error queueing offline-first Firestore clear", e)
    }
}
