package com.rahuldevmurari.expensepro.data.repository

import android.util.Log
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.SetOptions
import com.rahuldevmurari.expensepro.BuildConfig
import com.rahuldevmurari.expensepro.data.model.AdminPushTestRequest
import com.rahuldevmurari.expensepro.data.model.CashTallySnapshot
import com.rahuldevmurari.expensepro.data.model.CategoryRuleEntity
import com.rahuldevmurari.expensepro.data.model.CustomCategoryEntity
import com.rahuldevmurari.expensepro.data.model.TrashEntryItem
import com.rahuldevmurari.expensepro.util.OperationType
import com.rahuldevmurari.expensepro.util.handleFirestoreError
import java.util.Locale
import java.util.UUID

/**
 * v4.4 Part C Firestore extensions:
 * - Custom Categories & Subcategories (`users/{uid}/custom_categories/{id}`)
 * - Auto-Category Keyword Rules (`users/{uid}/category_rules/{id}`)
 * - Cash Note Tally Snapshots (`users/{uid}/cash_tallies/{id}`)
 * - Soft-delete / Restore / Permanent delete helpers for Recycle Bin (`Trash`)
 * - App Health metadata ping (`appVersion`, `appVersionCode`, `lastActiveAt`, `platform`)
 * - Admin Test Push Queue (`admin_push_tests/{id}`)
 */

val SOFT_DELETE_COLLECTION_MAP = mapOf(
    "tx" to "transactions",
    "sub" to "subscriptions",
    "loan" to "loans",
    "upcoming" to "upcoming_payments",
    "warranty" to "warranty_vault",
    "investment" to "investments",
    "credit_card" to "credit_card_bills",
    "vehicle_doc" to "vehicle_docs",
    "trip" to "trip_wallets",
    "shopping" to "shopping_lists",
    "utility" to "utility_meters",
    "refund" to "refund_watchlist",
    "byaj" to "byaj_ledger",
    "sinking" to "sinking_funds",
    "medical" to "medical_bills"
)

fun FirestoreSyncManager.startPartCListeners(uid: String) {
    val firestore = db ?: return

    // 1. Custom Categories Listener
    val catCol = firestore.collection("users").document(uid).collection("custom_categories")
    customCategoriesListener = catCol.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
        if (error != null) {
            handleFirestoreError(error, OperationType.LIST, catCol.path)
            return@addSnapshotListener
        }
        if (snapshot != null) {
            _customCategories.value = snapshot.documents.mapNotNull { doc ->
                try {
                    @Suppress("UNCHECKED_CAST")
                    val subs = (doc.get("subcategories") as? List<*>)
                        ?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotBlank() } }
                        ?: emptyList()
                    CustomCategoryEntity(
                        id = doc.getString("id") ?: doc.id,
                        name = doc.getString("name") ?: "",
                        type = if ((doc.getString("type") ?: "Expense").equals("Income", ignoreCase = true)) "Income" else "Expense",
                        emoji = doc.getString("emoji") ?: "🏷️",
                        colorHex = (doc.get("colorHex") as? Number)?.toLong() ?: 0xFF2563EB,
                        orderIndex = (doc.get("sortOrder") as? Number)?.toInt()
                            ?: (doc.get("orderIndex") as? Number)?.toInt() ?: 0,
                        subcategories = subs,
                        timestamp = (doc.get("timestamp") as? Number)?.toLong() ?: System.currentTimeMillis()
                    )
                } catch (_: Exception) {
                    null
                }
            }.sortedWith(compareBy<CustomCategoryEntity> { it.orderIndex }.thenBy { it.name.lowercase(Locale.US) })
            updatePendingWrites("custom_categories", countPendingWrites(snapshot), snapshot.metadata.isFromCache)
        }
    }

    // 2. Auto-Category Keyword Rules Listener
    val rulesCol = firestore.collection("users").document(uid).collection("category_rules")
    categoryRulesListener = rulesCol.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
        if (error != null) {
            handleFirestoreError(error, OperationType.LIST, rulesCol.path)
            return@addSnapshotListener
        }
        if (snapshot != null) {
            _categoryRules.value = snapshot.documents.mapNotNull { doc ->
                try {
                    CategoryRuleEntity(
                        id = doc.getString("id") ?: doc.id,
                        keyword = doc.getString("keyword") ?: "",
                        category = doc.getString("category") ?: "",
                        subcategory = doc.getString("subcategory").orEmpty(),
                        scope = doc.getString("scope").orEmpty(),
                        account = doc.getString("account").orEmpty(),
                        isActive = doc.getBoolean("isActive") ?: true,
                        timestamp = (doc.get("timestamp") as? Number)?.toLong() ?: System.currentTimeMillis()
                    )
                } catch (_: Exception) {
                    null
                }
            }.sortedByDescending { it.timestamp }
            updatePendingWrites("category_rules", countPendingWrites(snapshot), snapshot.metadata.isFromCache)
        }
    }

    // 3. Cash Tally Snapshots Listener
    val tallyCol = firestore.collection("users").document(uid).collection("cash_tallies")
    cashTalliesListener = tallyCol.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
        if (error != null) {
            handleFirestoreError(error, OperationType.LIST, tallyCol.path)
            return@addSnapshotListener
        }
        if (snapshot != null) {
            _cashTallies.value = snapshot.documents.mapNotNull { doc ->
                try {
                    @Suppress("UNCHECKED_CAST")
                    val rawMap = (doc.get("denominations") as? Map<*, *>)
                        ?: (doc.get("counts") as? Map<*, *>)
                        ?: emptyMap<Any?, Any?>()
                    val parsedCounts = LinkedHashMap<String, Int>()
                    rawMap.forEach { (k, v) ->
                        val key = k?.toString()?.trim().orEmpty()
                        val cnt = (v as? Number)?.toInt() ?: 0
                        if (key.isNotBlank() && cnt >= 0) parsedCounts[key] = cnt
                    }
                    CashTallySnapshot(
                        id = doc.getString("id") ?: doc.id,
                        date = doc.getString("date").orEmpty(),
                        counts = parsedCounts,
                        looseCoins = (doc.get("looseCoins") as? Number)?.toDouble() ?: 0.0,
                        countedTotal = (doc.get("totalCounted") as? Number)?.toDouble()
                            ?: (doc.get("countedTotal") as? Number)?.toDouble() ?: 0.0,
                        appCashBalance = (doc.get("appBalance") as? Number)?.toDouble()
                            ?: (doc.get("appCashBalance") as? Number)?.toDouble() ?: 0.0,
                        difference = (doc.get("difference") as? Number)?.toDouble() ?: 0.0,
                        notes = doc.getString("note") ?: doc.getString("notes").orEmpty(),
                        timestamp = (doc.get("timestamp") as? Number)?.toLong() ?: System.currentTimeMillis()
                    )
                } catch (_: Exception) {
                    null
                }
            }.sortedByDescending { it.timestamp }
            updatePendingWrites("cash_tallies", countPendingWrites(snapshot), snapshot.metadata.isFromCache)
        }
    }

    // 4. Write non-blocking app health metadata for Admin Desk User Health Overview
    reportUserAppHealth()
}

fun FirestoreSyncManager.stopPartCListeners() {
    customCategoriesListener?.remove()
    customCategoriesListener = null
    categoryRulesListener?.remove()
    categoryRulesListener = null
    cashTalliesListener?.remove()
    cashTalliesListener = null
}

fun FirestoreSyncManager.reportUserAppHealth() {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val payload = hashMapOf<String, Any>(
        "appVersion" to BuildConfig.VERSION_NAME,
        "appVersionCode" to BuildConfig.VERSION_CODE,
        "lastActiveAt" to System.currentTimeMillis(),
        "platform" to "android",
        "updatedAt" to FieldValue.serverTimestamp()
    )
    auth?.currentUser?.email?.trim()?.lowercase(Locale.US)?.takeIf { it.isNotBlank() }?.let {
        payload["email"] = it
    }
    firestore.collection("users").document(uid)
        .set(payload, SetOptions.merge())
        .addOnFailureListener { e ->
            Log.w(TAG, "Non-fatal: failed updating app health metadata: ${e.message}")
        }
}

fun FirestoreSyncManager.uploadCustomCategory(cat: CustomCategoryEntity) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val docRef = firestore.collection("users").document(uid).collection("custom_categories").document(cat.id)
    val payload = hashMapOf<String, Any>(
        "id" to cat.id,
        "userId" to uid,
        "name" to cat.name.trim().take(80),
        "type" to if (cat.type.equals("Income", ignoreCase = true)) "Income" else "Expense",
        "emoji" to cat.emoji.ifBlank { "🏷️" }.take(16),
        "colorHex" to cat.colorHex,
        "sortOrder" to cat.orderIndex,
        "subcategories" to cat.subcategories.map { it.trim().take(60) }.filter { it.isNotBlank() }.distinct().take(50),
        "isBuiltIn" to false,
        "timestamp" to cat.timestamp,
        "updatedAt" to FieldValue.serverTimestamp()
    )
    docRef.set(payload)
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e -> handleFirestoreError(e, OperationType.WRITE, docRef.path) }
}

fun FirestoreSyncManager.deleteCustomCategoryFromCloud(id: String) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val docRef = firestore.collection("users").document(uid).collection("custom_categories").document(id)
    docRef.delete()
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e -> handleFirestoreError(e, OperationType.DELETE, docRef.path) }
}

fun FirestoreSyncManager.uploadCategoryRule(rule: CategoryRuleEntity) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val docRef = firestore.collection("users").document(uid).collection("category_rules").document(rule.id)
    val payload = hashMapOf<String, Any?>(
        "id" to rule.id,
        "userId" to uid,
        "keyword" to rule.keyword.trim().take(100),
        "category" to rule.category.trim().take(80),
        "subcategory" to rule.subcategory.trim().take(80).ifBlank { null },
        "scope" to rule.scope.trim().take(30).ifBlank { null },
        "account" to rule.account.trim().take(60).ifBlank { null },
        "isActive" to rule.isActive,
        "timestamp" to rule.timestamp,
        "updatedAt" to FieldValue.serverTimestamp()
    )
    docRef.set(payload)
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e -> handleFirestoreError(e, OperationType.WRITE, docRef.path) }
}

fun FirestoreSyncManager.deleteCategoryRuleFromCloud(id: String) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val docRef = firestore.collection("users").document(uid).collection("category_rules").document(id)
    docRef.delete()
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e -> handleFirestoreError(e, OperationType.DELETE, docRef.path) }
}

fun FirestoreSyncManager.uploadCashTally(snapshot: CashTallySnapshot) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val docRef = firestore.collection("users").document(uid).collection("cash_tallies").document(snapshot.id)
    val payload = hashMapOf<String, Any>(
        "id" to snapshot.id,
        "userId" to uid,
        "accountName" to "Cash",
        "date" to snapshot.date,
        "denominations" to snapshot.counts.filterValues { it >= 0 },
        "looseCoins" to snapshot.looseCoins.coerceAtLeast(0.0),
        "totalCounted" to snapshot.countedTotal.coerceAtLeast(0.0),
        "appBalance" to snapshot.appCashBalance,
        "difference" to snapshot.difference,
        "note" to snapshot.notes.trim().take(300),
        "timestamp" to snapshot.timestamp
    )
    docRef.set(payload)
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e -> handleFirestoreError(e, OperationType.WRITE, docRef.path) }
}

fun FirestoreSyncManager.deleteCashTallyFromCloud(id: String) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val docRef = firestore.collection("users").document(uid).collection("cash_tallies").document(id)
    docRef.delete()
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e -> handleFirestoreError(e, OperationType.DELETE, docRef.path) }
}

/**
 * Sets or clears `deletedAt` on any soft-deletable entity document without wiping its data.
 */
fun FirestoreSyncManager.setEntityDeletedAt(moduleKey: String, id: String, deletedAtMs: Long?) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val colName = SOFT_DELETE_COLLECTION_MAP[moduleKey] ?: return
    val docRef = firestore.collection("users").document(uid).collection(colName).document(id)
    docRef.set(
        mapOf(
            "deletedAt" to deletedAtMs,
            "updatedAt" to FieldValue.serverTimestamp()
        ),
        SetOptions.merge()
    )
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e -> handleFirestoreError(e, OperationType.WRITE, docRef.path) }

    // Keep family group shared copy in sync when soft-deleting/restoring a transaction
    if (moduleKey == "tx") {
        val famCode = _familyCode.value
        if (famCode.isNotBlank()) {
            if (deletedAtMs != null) {
                firestore.collection("family_groups").document(famCode)
                    .collection("transactions").document(id).delete()
            } else {
                val restored = _trashedTransactions.value.firstOrNull { it.id == id }
                    ?.copy(deletedAt = null)
                if (restored != null && restored.canonicalScope == "family") {
                    uploadTransactionToFamilyGroup(famCode, restored)
                }
            }
        }
    }
}

fun FirestoreSyncManager.deleteEntityPermanentlyFromTrash(item: TrashEntryItem) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val colName = SOFT_DELETE_COLLECTION_MAP[item.moduleKey] ?: return
    val docRef = firestore.collection("users").document(uid).collection(colName).document(item.id)
    docRef.delete()
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e -> handleFirestoreError(e, OperationType.DELETE, docRef.path) }

    if (item.moduleKey == "tx") {
        val famCode = _familyCode.value
        if (famCode.isNotBlank()) {
            firestore.collection("family_groups").document(famCode)
                .collection("transactions").document(item.id).delete()
        }
    }
}

fun FirestoreSyncManager.toggleTransactionReconciled(txId: String, reconciled: Boolean) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val docRef = firestore.collection("users").document(uid).collection("transactions").document(txId)
    docRef.set(
        mapOf(
            "isReconciled" to reconciled,
            "updatedAt" to FieldValue.serverTimestamp()
        ),
        SetOptions.merge()
    )
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e -> handleFirestoreError(e, OperationType.WRITE, docRef.path) }
}

/**
 * Admin-only: writes a document to `admin_push_tests/{id}` which triggers
 * the `onAdminTestPushCreated` Cloud Function to send a diagnostic FCM push.
 */
fun FirestoreSyncManager.sendAdminTestPush(
    targetUid: String,
    targetEmail: String,
    onResult: (AdminPushTestRequest?, String?) -> Unit
): ListenerRegistration? {
    val firestore = db ?: run {
        onResult(null, "Firestore unavailable")
        return null
    }
    val adminEmail = auth?.currentUser?.email.orEmpty().trim().lowercase(Locale.US)
    val testId = "pt_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
    val docRef = firestore.collection("admin_push_tests").document(testId)
    val payload = hashMapOf<String, Any>(
        "targetUid" to targetUid,
        "targetEmail" to targetEmail,
        "requestedBy" to adminEmail,
        "title" to "ExpensePro Test Notification",
        "body" to "Your push notifications are active (Admin Desk check).",
        "status" to "PENDING",
        "createdAt" to FieldValue.serverTimestamp()
    )
    docRef.set(payload)
        .addOnFailureListener { e ->
            onResult(null, e.message ?: "Failed to queue test push")
        }

    return docRef.addSnapshotListener { snap, err ->
        if (err != null) {
            onResult(null, err.message)
            return@addSnapshotListener
        }
        if (snap != null && snap.exists()) {
            val req = AdminPushTestRequest(
                id = snap.id,
                targetUid = snap.getString("targetUid") ?: targetUid,
                targetEmail = snap.getString("targetEmail") ?: targetEmail,
                status = snap.getString("status") ?: "PENDING",
                requestedBy = snap.getString("requestedBy") ?: adminEmail,
                errorMessage = snap.getString("errorMessage").orEmpty(),
                timestamp = (snap.get("sentAt") as? Number)?.toLong() ?: System.currentTimeMillis()
            )
            onResult(req, null)
        }
    }
}
