package com.rahuldevmurari.expensepro.data.repository

import android.util.Log
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.MetadataChanges
import com.rahuldevmurari.expensepro.data.model.TransactionEntity
import com.rahuldevmurari.expensepro.util.NotificationHelper
import com.rahuldevmurari.expensepro.util.OperationType
import com.rahuldevmurari.expensepro.util.StartupSafety
import com.rahuldevmurari.expensepro.util.handleFirestoreError
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun FirestoreSyncManager.stopFamilyGroupListeners() {
    familyTxListener?.remove()
    familyTxListener = null
    familyMembersListener?.remove()
    familyMembersListener = null
    activeFamilyListenerCode = ""
    familyTxInitialLoaded = false
    synchronized(this) {
        familyTransactionsCache = emptyList()
    }
    _familyMembers.value = emptyList()
    mergeAndPublishTransactions()
}

fun FirestoreSyncManager.startFamilyGroupListener(rawCode: String) {
    val firestore = db ?: return
    val code = rawCode.trim().uppercase(Locale.getDefault()).replace(Regex("[^A-Z0-9-]"), "")
    if (code.isBlank() || auth?.currentUser == null) return

    stopFamilyGroupListeners()
    activeFamilyListenerCode = code
    familyTxInitialLoaded = false

    // Register current user in the shared family room
    uploadFamilyMemberToGroup(code, _userDisplayName.value, "Family Head / Partner")

    try {
        val membersCol = firestore.collection("family_groups").document(code).collection("members")
    familyMembersListener = membersCol.addSnapshotListener { snapshot, error ->
        if (error != null) {
            Log.w(TAG, "Family members listener warning: ${error.message}")
            return@addSnapshotListener
        }
        if (snapshot != null) {
            val byName = LinkedHashMap<String, String>()
            snapshot.documents.forEach { doc ->
                val rawName = doc.getString("name")?.trim() ?: return@forEach
                if (rawName.isBlank()) return@forEach
                val rawRole = doc.getString("role")?.trim()?.ifBlank { "Family Member" } ?: "Family Member"
                val rawPhone = doc.getString("phone")?.trim() ?: ""
                val entry = if (rawName.contains("|")) rawName else "$rawName|$rawRole|$rawPhone"
                val key = entry.split("|").firstOrNull()?.trim()?.lowercase(Locale.getDefault()) ?: ""
                if (key.isNotBlank()) {
                    byName[key] = entry
                }
            }
            _familyMembers.value = byName.values.sorted()
        }
    }

    val famTxCol = firestore.collection("family_groups").document(code).collection("transactions")
    familyTxListener = famTxCol.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
        if (error != null) {
            Log.w(TAG, "Family transactions listener warning: ${error.message}")
            return@addSnapshotListener
        }
        if (snapshot != null) {
            val sharedList = snapshot.documents.mapNotNull { doc ->
                try {
                    val docId = doc.getString("id") ?: doc.id
                    val cloudTs = (doc.get("timestamp") as? Number)?.toLong()
                        ?: doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time
                        ?: System.currentTimeMillis()
                    val remarksVal = doc.getString("remarks")?.takeIf { it.isNotBlank() }
                        ?: doc.getString("addedBy")?.takeIf { it.isNotBlank() }
                        ?: ""

                    TransactionEntity(
                        id = docId,
                        amount = (doc.get("amount") as? Number)?.toDouble() ?: 0.0,
                        type = doc.getString("type") ?: "Expense",
                        category = doc.getString("category") ?: "Misc",
                        note = doc.getString("note") ?: "",
                        account = doc.getString("account") ?: "Cash",
                        date = doc.getString("date") ?: "",
                        scope = "family",
                        tags = doc.getString("tags") ?: "",
                        location = doc.getString("location") ?: "",
                        remarks = remarksVal,
                        timestamp = cloudTs
                    )
                } catch (_: Exception) {
                    null
                }
            }
            if (familyTxInitialLoaded) {
                val myUid = auth?.currentUser?.uid
                snapshot.documentChanges.forEach { change ->
                    if (change.type == DocumentChange.Type.ADDED) {
                        val d = change.document
                        val docUid = d.getString("userId")
                        if (docUid != null && docUid != myUid) {
                            val addedBy = d.getString("addedBy") ?: d.getString("remarks") ?: "Family Member"
                            val amt = (d.get("amount") as? Number)?.toDouble() ?: 0.0
                            val cat = d.getString("category") ?: "Expense"
                            val note = d.getString("note") ?: ""
                            NotificationHelper.notifyFamilyTransaction(appContext, addedBy, amt, cat, note)
                        }
                    }
                }
            }
            familyTxInitialLoaded = true
            synchronized(this) {
                familyTransactionsCache = sharedList
            }
            mergeAndPublishTransactions()
            val pending = snapshot.documents.count { it.metadata.hasPendingWrites() }
            updatePendingWrites("family_transactions", pending, snapshot.metadata.isFromCache)
        }
    }
    } catch (t: Throwable) {
        StartupSafety.recordException(TAG, "Failed to attach family group listeners", t)
    }
}

fun FirestoreSyncManager.uploadFamilyMemberToGroup(
    rawCode: String,
    memberEntryOrName: String,
    defaultRole: String = "Family Member"
) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val code = rawCode.trim().uppercase(Locale.getDefault()).replace(Regex("[^A-Z0-9-]"), "")
    val parts = memberEntryOrName.split("|")
    val cleanName = (parts.getOrNull(0) ?: memberEntryOrName).trim().take(90)
    val role = (parts.getOrNull(1)?.takeIf { it.isNotBlank() } ?: defaultRole).trim().take(45)
    val phone = (parts.getOrNull(2)?.trim() ?: "").take(25)
    if (code.isBlank() || cleanName.isBlank()) return

    val memberId = cleanName.lowercase(Locale.getDefault()).replace(Regex("[^a-z0-9]"), "_").take(40)
        .ifBlank { "member_${uid.take(6)}" }
    val docRef = firestore.collection("family_groups").document(code).collection("members").document(memberId)
    val payload = hashMapOf<String, Any>(
        "id" to memberId,
        "userId" to uid,
        "name" to cleanName,
        "role" to role,
        "phone" to phone,
        "joinedAt" to FieldValue.serverTimestamp()
    )
    docRef.set(payload)
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e ->
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
        }
}

fun FirestoreSyncManager.removeFamilyMemberFromGroup(rawCode: String, memberEntryOrName: String) {
    val firestore = db ?: return
    if (auth?.currentUser == null) return
    val code = rawCode.trim().uppercase(Locale.getDefault()).replace(Regex("[^A-Z0-9-]"), "")
    val cleanName = memberEntryOrName.split("|").firstOrNull()?.trim() ?: ""
    if (code.isBlank() || cleanName.isBlank()) return
    val memberId = cleanName.lowercase(Locale.getDefault()).replace(Regex("[^a-z0-9]"), "_").take(40)
    if (memberId.isNotBlank()) {
        val docRef = firestore.collection("family_groups").document(code).collection("members").document(memberId)
        docRef.delete()
            .addOnSuccessListener { markCloudSyncedNow() }
            .addOnFailureListener { e ->
                handleFirestoreError(e, OperationType.DELETE, docRef.path)
            }
    }
}

internal fun FirestoreSyncManager.uploadTransactionToFamilyGroup(rawCode: String, tx: TransactionEntity) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val code = rawCode.trim().uppercase(Locale.getDefault()).replace(Regex("[^A-Z0-9-]"), "")
    if (code.isBlank()) return

    val addedBy = tx.remarks.ifBlank { _userDisplayName.value }
    val famDocRef = firestore.collection("family_groups").document(code).collection("transactions").document(tx.id)
    val payload = hashMapOf<String, Any>(
        "id" to tx.id,
        "userId" to uid,
        "addedBy" to addedBy,
        "amount" to tx.amount.coerceAtLeast(0.0),
        "type" to tx.type,
        "category" to tx.category.ifBlank { "Misc" },
        "note" to tx.note,
        "account" to tx.account.ifBlank { "Cash" },
        "date" to tx.date.ifBlank { SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date()) },
        "scope" to "family",
        "tags" to tx.tags,
        "location" to tx.location,
        "remarks" to addedBy,
        "timestamp" to tx.timestamp,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
    famDocRef.set(payload)
        .addOnFailureListener { e ->
            handleFirestoreError(e, OperationType.WRITE, famDocRef.path)
        }
}
