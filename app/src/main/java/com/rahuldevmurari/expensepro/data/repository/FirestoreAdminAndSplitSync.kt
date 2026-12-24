package com.rahuldevmurari.expensepro.data.repository

import android.util.Log
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.SetOptions
import com.rahuldevmurari.expensepro.data.model.AdminConfig
import com.rahuldevmurari.expensepro.data.model.AppSubscriptionConfig
import com.rahuldevmurari.expensepro.data.model.BillSplitEntity
import com.rahuldevmurari.expensepro.data.model.BillSplitParticipant
import com.rahuldevmurari.expensepro.data.model.CustomPlan
import com.rahuldevmurari.expensepro.data.model.FeatureKeys
import com.rahuldevmurari.expensepro.data.model.PaymentRecord
import com.rahuldevmurari.expensepro.data.model.PaymentRequest
import com.rahuldevmurari.expensepro.data.model.PlanTierConfig
import com.rahuldevmurari.expensepro.data.model.UserSubscriptionProfile
import com.rahuldevmurari.expensepro.util.NotificationHelper
import com.rahuldevmurari.expensepro.util.OperationType
import com.rahuldevmurari.expensepro.util.StartupSafety
import com.rahuldevmurari.expensepro.util.handleFirestoreError
import java.util.Locale

internal fun FirestoreSyncManager.startEnterpriseAndFeatureListeners(uid: String) {
    val firestore = db ?: return
    val currentUser = auth?.currentUser ?: return
    val userEmailLower = currentUser.email?.trim()?.lowercase(Locale.US).orEmpty()
    val isAdmin = AdminConfig.isAdminEmail(userEmailLower)

    try {
        // 1. Bill Splits Subcollection (/users/{uid}/bill_splits)
        val splitCol = firestore.collection("users").document(uid).collection("bill_splits")
        billSplitsListener = splitCol.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
            if (error != null) {
                handleFirestoreError(error, OperationType.LIST, splitCol.path)
                return@addSnapshotListener
            }
            if (snapshot != null) {
                _billSplits.value = snapshot.documents.mapNotNull { doc ->
                    parseBillSplitDoc(doc)
                }.sortedByDescending { it.timestamp }
                val pending = snapshot.documents.count { it.metadata.hasPendingWrites() }
                updatePendingWrites("bill_splits", pending, snapshot.metadata.isFromCache)
            }
        }

        // 2a. Subscription Settings (/app_config/subscription — Admin UPI, WhatsApp, QR + legacy fallback)
        val configRef = firestore.collection("app_config").document("subscription")
        subscriptionConfigListener = configRef.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
            if (error != null) {
                Log.w(TAG, "Subscription config listener warning: ${error.message}")
                return@addSnapshotListener
            }
            if (snapshot != null && snapshot.exists()) {
                val parsed = parseSubscriptionConfig(snapshot, _subscriptionConfig.value)
                _subscriptionConfig.value = parsed
            }
        }

        // 2b. Dynamic Custom Plans (/app_config/plans — Unlimited custom plans list)
        val plansRef = firestore.collection("app_config").document("plans")
        customPlansListener = plansRef.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
            if (error != null) {
                Log.w(TAG, "Custom plans listener warning: ${error.message}")
                return@addSnapshotListener
            }
            if (snapshot != null && snapshot.exists()) {
                val parsedPlans = parseCustomPlansList(snapshot)
                if (parsedPlans.isNotEmpty()) {
                    val cur = _subscriptionConfig.value
                    _subscriptionConfig.value = mergePlansIntoConfig(cur, parsedPlans)
                }
            }
        }

        // 3. Incoming Family Invites (toEmail == myEmail && status == PENDING)
        if (userEmailLower.isNotBlank()) {
            val incomingQuery = firestore.collection("family_invites")
                .whereEqualTo("toEmail", userEmailLower)
                .whereEqualTo("status", "PENDING")
            incomingInvitesInitialLoaded = false
            incomingFamilyInvitesListener = incomingQuery.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                if (error != null) {
                    Log.w(TAG, "Incoming family invites listener warning: ${error.message}")
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    val invites = snapshot.documents.mapNotNull { parseFamilyInviteDoc(it) }
                        .filter { it.status.equals("PENDING", ignoreCase = true) }
                        .sortedByDescending { it.createdAt }
                    invites.forEach { inv ->
                        NotificationHelper.notifyFamilyInvite(
                            context = appContext,
                            fromName = inv.fromName,
                            groupName = inv.groupName,
                            inviteCode = inv.inviteCode,
                            inviteId = inv.inviteId
                        )
                    }
                    incomingInvitesInitialLoaded = true
                    _pendingFamilyInvites.value = invites
                }
            }
        }

        // 4. Sent Family Invites (fromUid == uid)
        val sentQuery = firestore.collection("family_invites")
            .whereEqualTo("fromUid", uid)
        sentFamilyInvitesListener = sentQuery.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
            if (error != null) {
                Log.w(TAG, "Sent family invites listener warning: ${error.message}")
                return@addSnapshotListener
            }
            if (snapshot != null) {
                _sentFamilyInvites.value = snapshot.documents
                    .mapNotNull { parseFamilyInviteDoc(it) }
                    .sortedByDescending { it.createdAt }
            }
        }

        val recentCutoffMs = System.currentTimeMillis() - java.util.concurrent.TimeUnit.DAYS.toMillis(14)

        // 5a. Canonical Payment Records for Current User (/payment_records)
        val myRecordsQuery = firestore.collection("payment_records")
            .whereEqualTo("userId", uid)
        myPaymentRecordsListener = myRecordsQuery.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
            if (error != null) {
                Log.w(TAG, "My payment records listener warning: ${error.message}")
                return@addSnapshotListener
            }
            if (snapshot != null) {
                val records = snapshot.documents
                    .mapNotNull { parsePaymentRecordDoc(it) }
                    .sortedByDescending { it.paymentDate }
                records.forEach { rec ->
                    val ts = maxOf(rec.createdAt, rec.paymentDate)
                    if (ts >= recentCutoffMs && rec.status.isNotBlank()) {
                        NotificationHelper.notifyPaymentStatusUpdate(
                            context = appContext,
                            paymentId = rec.paymentId,
                            planName = rec.planName,
                            amount = rec.amount,
                            status = rec.status,
                            adminNote = rec.notes
                        )
                    }
                }
                _myPaymentRecords.value = records
            }
        }

        // 5b. Legacy Payment Requests for Current User (kept for backward compat)
        val myPayQuery = firestore.collection("payment_requests")
            .whereEqualTo("userId", uid)
        myPaymentRequestsListener = myPayQuery.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
            if (error != null) {
                Log.w(TAG, "My payment requests listener warning: ${error.message}")
                return@addSnapshotListener
            }
            if (snapshot != null) {
                val reqs = snapshot.documents
                    .mapNotNull { parsePaymentRequestDoc(it) }
                    .sortedByDescending { it.timestamp }
                reqs.forEach { req ->
                    if (req.timestamp >= recentCutoffMs && req.status.isNotBlank()) {
                        NotificationHelper.notifyPaymentStatusUpdate(
                            context = appContext,
                            paymentId = req.id,
                            planName = req.requestedPlan,
                            amount = req.amount,
                            status = req.status,
                            adminNote = req.adminNote
                        )
                    }
                }
                _myPaymentRequests.value = reqs
            }
        }

        // 6. Admin-Only Live Listeners (All Users + All Payment Records + Legacy Requests)
        if (isAdmin) {
            val usersCol = firestore.collection("users")
            adminUsersListener = usersCol.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                if (error != null) {
                    Log.w(TAG, "Admin users listener warning: ${error.message}")
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    _allUsersForAdmin.value = snapshot.documents
                        .mapNotNull { parseUserSubscriptionProfile(it) }
                        .sortedBy { it.displayName.lowercase(Locale.US) }
                }
            }

            val allRecordsCol = firestore.collection("payment_records")
            adminPaymentRecordsListener = allRecordsCol.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                if (error != null) {
                    Log.w(TAG, "Admin payment records listener warning: ${error.message}")
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    val allRecs = snapshot.documents
                        .mapNotNull { parsePaymentRecordDoc(it) }
                        .sortedByDescending { it.paymentDate }
                    allRecs.forEach { rec ->
                        val ts = maxOf(rec.createdAt, rec.paymentDate)
                        if (rec.status.equals("PENDING", ignoreCase = true) && ts >= recentCutoffMs) {
                            NotificationHelper.notifyAdminNewPayment(
                                context = appContext,
                                paymentId = rec.paymentId,
                                userName = rec.userName,
                                planName = rec.planName,
                                amount = rec.amount,
                                isLegacyRequest = false
                            )
                        }
                    }
                    _allPaymentRecordsForAdmin.value = allRecs
                }
            }

            val allPayCol = firestore.collection("payment_requests")
            adminPaymentRequestsListener = allPayCol.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                if (error != null) {
                    Log.w(TAG, "Admin payment requests listener warning: ${error.message}")
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    val allReqs = snapshot.documents
                        .mapNotNull { parsePaymentRequestDoc(it) }
                        .sortedByDescending { it.timestamp }
                    allReqs.forEach { req ->
                        if (req.status.equals("PENDING", ignoreCase = true) && req.timestamp >= recentCutoffMs) {
                            NotificationHelper.notifyAdminNewPayment(
                                context = appContext,
                                paymentId = req.id,
                                userName = req.userName,
                                planName = req.requestedPlan,
                                amount = req.amount,
                                isLegacyRequest = true
                            )
                        }
                    }
                    _allPaymentRequestsForAdmin.value = allReqs
                }
            }
        }
    } catch (t: Throwable) {
        StartupSafety.recordException(TAG, "Failed attaching enterprise/feature listeners", t)
    }
}

internal fun FirestoreSyncManager.stopEnterpriseAndFeatureListeners() {
    billSplitsListener?.remove(); billSplitsListener = null
    subscriptionConfigListener?.remove(); subscriptionConfigListener = null
    customPlansListener?.remove(); customPlansListener = null
    incomingFamilyInvitesListener?.remove(); incomingFamilyInvitesListener = null
    sentFamilyInvitesListener?.remove(); sentFamilyInvitesListener = null
    myPaymentRequestsListener?.remove(); myPaymentRequestsListener = null
    myPaymentRecordsListener?.remove(); myPaymentRecordsListener = null
    adminUsersListener?.remove(); adminUsersListener = null
    adminPaymentRequestsListener?.remove(); adminPaymentRequestsListener = null
    adminPaymentRecordsListener?.remove(); adminPaymentRecordsListener = null
    incomingInvitesInitialLoaded = false
}

internal fun parseUserSubscriptionProfile(doc: DocumentSnapshot): UserSubscriptionProfile? {
    return try {
        val uid = doc.getString("uid")?.takeIf { it.isNotBlank() } ?: doc.id
        val email = doc.getString("email").orEmpty().trim()
        val displayName = doc.getString("displayName").orEmpty().trim()
        val planId = (doc.getString("planId")?.takeIf { it.isNotBlank() }
            ?: doc.getString("plan")?.takeIf { it.isNotBlank() }
            ?: AdminConfig.PLAN_FREE).trim()
        val planName = doc.getString("planName")?.trim()?.takeIf { it.isNotBlank() }
            ?: when (planId.uppercase(Locale.US)) {
                AdminConfig.PLAN_FREE -> "Free"
                AdminConfig.PLAN_SILVER -> "Silver"
                AdminConfig.PLAN_GOLD -> "Gold"
                else -> planId
            }
        val expiry = (doc.get("expiryTimestamp") as? Number)?.toLong()
        @Suppress("UNCHECKED_CAST")
        val rawOverrides = doc.get("featureOverrides") as? Map<String, Any?> ?: emptyMap()
        val overrides = LinkedHashMap<String, Boolean>()
        rawOverrides.forEach { (k, v) ->
            if (v is Boolean) overrides[k] = v
        }
        val lastPaymentDate = (doc.get("lastPaymentDate") as? Number)?.toLong()
        val lastPaymentAmount = (doc.get("lastPaymentAmount") as? Number)?.toDouble() ?: 0.0
        val updatedMs = doc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time ?: 0L
        val appVersion = doc.getString("appVersion").orEmpty().trim()
        val appVersionCode = (doc.get("appVersionCode") as? Number)?.toInt() ?: 0
        val lastActiveAt = (doc.get("lastActiveAt") as? Number)?.toLong() ?: updatedMs
        val platform = doc.getString("platform").orEmpty().ifBlank { "android" }
        UserSubscriptionProfile(
            uid = uid,
            email = email,
            displayName = displayName.ifBlank { email.substringBefore("@").ifBlank { "User" } },
            planId = planId,
            planName = planName,
            expiryTimestamp = expiry,
            featureOverrides = overrides,
            lastPaymentDate = lastPaymentDate,
            lastPaymentAmount = lastPaymentAmount,
            updatedAtMs = updatedMs,
            appVersion = appVersion,
            appVersionCode = appVersionCode,
            lastActiveAt = lastActiveAt,
            platform = platform
        )
    } catch (_: Throwable) {
        null
    }
}

private fun parseCustomPlansList(doc: DocumentSnapshot): List<CustomPlan> {
    return try {
        @Suppress("UNCHECKED_CAST")
        val rawPlans = doc.get("plans") as? List<Map<String, Any?>> ?: return emptyList()
        rawPlans.mapIndexedNotNull { idx, m ->
            val pid = (m["planId"] as? String)?.trim().orEmpty()
            val name = (m["name"] as? String)?.trim().orEmpty()
            if (pid.isBlank() || name.isBlank()) return@mapIndexedNotNull null
            @Suppress("UNCHECKED_CAST")
            val rawFeatures = m["features"] as? Map<String, Any?> ?: emptyMap()
            val featureMap = LinkedHashMap<String, Boolean>()
            FeatureKeys.ALL_ORDERED.forEach { fk ->
                featureMap[fk] = (rawFeatures[fk] as? Boolean) == true
            }
            rawFeatures.forEach { (k, v) ->
                if (v is Boolean && !featureMap.containsKey(k)) featureMap[k] = v
            }
            CustomPlan(
                planId = pid,
                name = name,
                tagline = (m["tagline"] as? String)?.trim().orEmpty(),
                monthlyPrice = (m["monthlyPrice"] as? Number)?.toDouble()?.coerceAtLeast(0.0) ?: 0.0,
                yearlyPrice = (m["yearlyPrice"] as? Number)?.toDouble()?.coerceAtLeast(0.0) ?: 0.0,
                maxAccounts = (m["maxAccounts"] as? Number)?.toInt() ?: -1,
                isDefaultFree = (m["isDefaultFree"] as? Boolean) ?: pid.equals(AdminConfig.PLAN_FREE, ignoreCase = true),
                isActive = (m["isActive"] as? Boolean) ?: true,
                orderIndex = (m["orderIndex"] as? Number)?.toInt() ?: idx,
                features = featureMap
            )
        }.sortedBy { it.orderIndex }
    } catch (_: Throwable) {
        emptyList()
    }
}

private fun mergePlansIntoConfig(base: AppSubscriptionConfig, plans: List<CustomPlan>): AppSubscriptionConfig {
    if (plans.isEmpty()) return base
    val ordered = plans.sortedBy { it.orderIndex }
    val freePlan = ordered.firstOrNull { it.isDefaultFree } ?: ordered.firstOrNull { it.planId.equals(AdminConfig.PLAN_FREE, ignoreCase = true) }
    val silverPlan = ordered.firstOrNull { it.planId.equals(AdminConfig.PLAN_SILVER, ignoreCase = true) }
    val goldPlan = ordered.firstOrNull { it.planId.equals(AdminConfig.PLAN_GOLD, ignoreCase = true) }
    return base.copy(
        plans = ordered,
        free = freePlan?.let { PlanTierConfig(it.name, it.monthlyPrice, it.yearlyPrice, it.tagline) } ?: base.free,
        silver = silverPlan?.let { PlanTierConfig(it.name, it.monthlyPrice, it.yearlyPrice, it.tagline) } ?: base.silver,
        gold = goldPlan?.let { PlanTierConfig(it.name, it.monthlyPrice, it.yearlyPrice, it.tagline) } ?: base.gold,
        freeMaxAccounts = freePlan?.maxAccounts?.takeIf { it > 0 } ?: base.freeMaxAccounts,
        featureMatrix = AppSubscriptionConfig.deriveMatrixFromPlans(ordered)
    )
}

private fun parseSubscriptionConfig(doc: DocumentSnapshot, current: AppSubscriptionConfig): AppSubscriptionConfig {
    val defaults = AppSubscriptionConfig()
    fun readTier(field: String, fallback: PlanTierConfig): PlanTierConfig {
        @Suppress("UNCHECKED_CAST")
        val m = doc.get(field) as? Map<String, Any?> ?: return fallback
        return PlanTierConfig(
            name = (m["name"] as? String)?.trim()?.ifBlank { fallback.name } ?: fallback.name,
            monthlyPrice = (m["monthlyPrice"] as? Number)?.toDouble()?.coerceAtLeast(0.0) ?: fallback.monthlyPrice,
            yearlyPrice = (m["yearlyPrice"] as? Number)?.toDouble()?.coerceAtLeast(0.0) ?: fallback.yearlyPrice,
            tagline = (m["tagline"] as? String)?.trim() ?: fallback.tagline
        )
    }

    val embeddedPlans = parseCustomPlansList(doc)
    val matrix = LinkedHashMap(defaults.featureMatrix)
    @Suppress("UNCHECKED_CAST")
    val rawMatrix = doc.get("featureMatrix") as? Map<String, Any?>
    rawMatrix?.forEach { (k, v) ->
        val list = (v as? List<*>)?.mapNotNull { it?.toString()?.uppercase(Locale.US) }
        if (list != null) {
            matrix[k] = list
        }
    }

    val resolvedFree = readTier("free", defaults.free)
    val resolvedSilver = readTier("silver", defaults.silver)
    val resolvedGold = readTier("gold", defaults.gold)
    val resolvedFreeMax = (doc.get("freeMaxAccounts") as? Number)?.toInt()?.coerceIn(1, 50) ?: defaults.freeMaxAccounts

    val base = current.copy(
        free = resolvedFree,
        silver = resolvedSilver,
        gold = resolvedGold,
        freeMaxAccounts = resolvedFreeMax,
        featureMatrix = matrix,
        adminUpiId = doc.getString("adminUpiId")?.trim() ?: current.adminUpiId,
        adminWhatsAppNumber = doc.getString("adminWhatsAppNumber")?.trim() ?: current.adminWhatsAppNumber,
        adminQrCloudUrl = doc.getString("adminQrCloudUrl")?.trim() ?: current.adminQrCloudUrl
    )
    return if (embeddedPlans.isNotEmpty()) {
        mergePlansIntoConfig(base, embeddedPlans)
    } else {
        base
    }
}

private fun parseBillSplitDoc(doc: DocumentSnapshot): BillSplitEntity? {
    return try {
        @Suppress("UNCHECKED_CAST")
        val rawParts = doc.get("participants") as? List<Map<String, Any?>> ?: emptyList()
        val participants = rawParts.mapNotNull { item ->
            val name = (item["name"] as? String)?.trim().orEmpty()
            if (name.isBlank()) return@mapNotNull null
            BillSplitParticipant(
                name = name,
                phone = (item["phone"] as? String)?.trim().orEmpty(),
                shareAmount = (item["shareAmount"] as? Number)?.toDouble()?.coerceAtLeast(0.0) ?: 0.0
            )
        }
        BillSplitEntity(
            id = doc.getString("id") ?: doc.id,
            title = doc.getString("title") ?: "Bill Split",
            totalAmount = (doc.get("totalAmount") as? Number)?.toDouble() ?: 0.0,
            paidBy = doc.getString("paidBy") ?: "Me",
            splitMode = doc.getString("splitMode") ?: "EQUAL",
            participants = participants,
            date = doc.getString("date") ?: "",
            addedToUdhaar = doc.getBoolean("addedToUdhaar") ?: false,
            timestamp = (doc.get("timestamp") as? Number)?.toLong() ?: System.currentTimeMillis()
        )
    } catch (_: Throwable) {
        null
    }
}

private fun parsePaymentRequestDoc(doc: DocumentSnapshot): PaymentRequest? {
    return try {
        PaymentRequest(
            id = doc.getString("id") ?: doc.id,
            userId = doc.getString("userId") ?: "",
            userEmail = doc.getString("userEmail") ?: "",
            userName = doc.getString("userName") ?: "",
            requestedPlan = doc.getString("requestedPlan") ?: AdminConfig.PLAN_GOLD,
            billingCycle = doc.getString("billingCycle") ?: "YEARLY",
            amount = (doc.get("amount") as? Number)?.toDouble() ?: 0.0,
            utrOrRef = doc.getString("utrOrRef") ?: "",
            status = doc.getString("status") ?: "PENDING",
            adminNote = doc.getString("adminNote") ?: "",
            timestamp = (doc.get("timestamp") as? Number)?.toLong()
                ?: doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time
                ?: System.currentTimeMillis()
        )
    } catch (_: Throwable) {
        null
    }
}

private fun parsePaymentRecordDoc(doc: DocumentSnapshot): PaymentRecord? {
    return try {
        val createdAt = (doc.get("createdAt") as? Number)?.toLong()
            ?: doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time
            ?: System.currentTimeMillis()
        val payDate = (doc.get("paymentDate") as? Number)?.toLong()
            ?: doc.getTimestamp("paymentDate", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time
            ?: createdAt
        val planId = doc.getString("planId")?.takeIf { it.isNotBlank() } ?: AdminConfig.PLAN_GOLD
        PaymentRecord(
            paymentId = doc.getString("paymentId")?.takeIf { it.isNotBlank() } ?: doc.id,
            userId = doc.getString("userId").orEmpty(),
            userEmail = doc.getString("userEmail").orEmpty(),
            userName = doc.getString("userName").orEmpty(),
            planId = planId,
            planName = doc.getString("planName")?.takeIf { it.isNotBlank() } ?: planId,
            billingCycle = doc.getString("billingCycle")?.takeIf { it.isNotBlank() } ?: "YEARLY",
            validityDays = (doc.get("validityDays") as? Number)?.toInt() ?: 365,
            amount = (doc.get("amount") as? Number)?.toDouble()?.coerceAtLeast(0.0) ?: 0.0,
            paymentDate = payDate,
            paymentMode = doc.getString("paymentMode")?.takeIf { it.isNotBlank() } ?: "UPI",
            utrOrRef = doc.getString("utrOrRef").orEmpty(),
            status = doc.getString("status")?.uppercase(Locale.US)?.takeIf { it.isNotBlank() } ?: "PENDING",
            notes = doc.getString("notes").orEmpty(),
            createdAt = createdAt
        )
    } catch (_: Throwable) {
        null
    }
}

// --- Writers ---

fun FirestoreSyncManager.uploadBillSplit(split: BillSplitEntity) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val docRef = firestore.collection("users").document(uid).collection("bill_splits").document(split.id)
    val partsPayload = split.participants.map { p ->
        mapOf(
            "name" to p.name.trim().take(80),
            "phone" to p.phone.trim().take(30),
            "shareAmount" to p.shareAmount.coerceAtLeast(0.0)
        )
    }
    val payload = hashMapOf<String, Any>(
        "id" to split.id,
        "userId" to uid,
        "title" to split.title.trim().ifBlank { "Group Split" }.take(120),
        "totalAmount" to split.totalAmount.coerceAtLeast(0.01),
        "paidBy" to split.paidBy.trim().ifBlank { "Me" }.take(100),
        "splitMode" to if (split.splitMode.equals("CUSTOM", ignoreCase = true)) "CUSTOM" else "EQUAL",
        "participants" to partsPayload,
        "date" to split.date.trim().take(20),
        "addedToUdhaar" to split.addedToUdhaar,
        "timestamp" to split.timestamp,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
    docRef.set(payload)
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e -> handleFirestoreError(e, OperationType.WRITE, docRef.path) }
}

fun FirestoreSyncManager.deleteBillSplitFromCloud(id: String) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val docRef = firestore.collection("users").document(uid).collection("bill_splits").document(id)
    docRef.delete()
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e -> handleFirestoreError(e, OperationType.DELETE, docRef.path) }
}

fun FirestoreSyncManager.submitPaymentRecordToCloud(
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
    val firestore = db ?: run {
        onResult(false, "Cloud not ready")
        return
    }
    val currentUser = auth?.currentUser ?: run {
        onResult(false, "Please sign in first")
        return
    }
    val now = System.currentTimeMillis()
    val paymentId = "pay_${now}_${currentUser.uid.take(6)}"
    val docRef = firestore.collection("payment_records").document(paymentId)
    val safeMode = when (paymentMode) {
        "Cash", "Bank" -> paymentMode
        else -> "UPI"
    }
    val payload = hashMapOf<String, Any>(
        "paymentId" to paymentId,
        "userId" to currentUser.uid,
        "userEmail" to currentUser.email.orEmpty().trim().lowercase(Locale.US),
        "userName" to _userDisplayName.value.ifBlank { currentUser.displayName ?: "User" }.take(120),
        "planId" to planId.trim().take(60),
        "planName" to planName.trim().ifBlank { planId }.take(100),
        "billingCycle" to billingCycle.trim().uppercase(Locale.US).take(30),
        "validityDays" to validityDays,
        "amount" to amount.coerceAtLeast(0.0),
        "paymentDate" to now,
        "paymentMode" to safeMode,
        "utrOrRef" to utrOrRef.trim().take(120),
        "status" to "PENDING",
        "notes" to notes.trim().take(500),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
    docRef.set(payload)
        .addOnSuccessListener {
            markCloudSyncedNow()
            onResult(true, paymentId)
        }
        .addOnFailureListener { e ->
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            onResult(false, e.message ?: "Submission failed")
        }
}

fun FirestoreSyncManager.approvePaymentRecordAtomicByAdmin(
    record: PaymentRecord,
    notes: String = "",
    onResult: (Boolean, String) -> Unit = { _, _ -> }
) {
    val firestore = db ?: return
    if (!AdminConfig.isAdminEmail(auth?.currentUser?.email)) return
    if (record.userId.isBlank()) return

    val now = System.currentTimeMillis()
    val dayMs = 24L * 60L * 60L * 1000L
    val existingUser = _allUsersForAdmin.value.firstOrNull { it.uid == record.userId }
    val newExpiry: Long? = if (record.validityDays < 0) {
        null // Lifetime
    } else {
        val days = record.validityDays.coerceAtLeast(1)
        val baseMs = existingUser?.expiryTimestamp?.takeIf { it > now } ?: now
        baseMs + days.toLong() * dayMs
    }

    val batch = firestore.batch()
    val payRef = firestore.collection("payment_records").document(record.paymentId)
    val safeMode = when (record.paymentMode) {
        "Cash", "Bank" -> record.paymentMode
        else -> "UPI"
    }
    val payPayload = hashMapOf<String, Any>(
        "paymentId" to record.paymentId,
        "userId" to record.userId,
        "userEmail" to record.userEmail,
        "userName" to record.userName,
        "planId" to record.planId,
        "planName" to record.planName.ifBlank { record.planId },
        "billingCycle" to record.billingCycle,
        "validityDays" to record.validityDays,
        "amount" to record.amount.coerceAtLeast(0.0),
        "paymentDate" to record.paymentDate,
        "paymentMode" to safeMode,
        "utrOrRef" to record.utrOrRef.take(120),
        "status" to "VERIFIED",
        "notes" to (notes.trim().ifBlank { record.notes }).take(500),
        "updatedAt" to FieldValue.serverTimestamp()
    )
    batch.set(payRef, payPayload, SetOptions.merge())

    val userRef = firestore.collection("users").document(record.userId)
    val userPayload = hashMapOf<String, Any?>(
        "uid" to record.userId,
        "plan" to record.planId,
        "planId" to record.planId,
        "planName" to record.planName.ifBlank { record.planId },
        "expiryTimestamp" to newExpiry,
        "lastPaymentDate" to record.paymentDate,
        "lastPaymentAmount" to record.amount.coerceAtLeast(0.0),
        "updatedAt" to FieldValue.serverTimestamp()
    )
    batch.set(userRef, userPayload, SetOptions.merge())

    batch.commit()
        .addOnSuccessListener {
            markCloudSyncedNow()
            onResult(true, "Verified & activated")
        }
        .addOnFailureListener { e ->
            handleFirestoreError(e, OperationType.WRITE, payRef.path)
            onResult(false, e.message ?: "Failed to approve payment")
        }
}

fun FirestoreSyncManager.saveOrUpdatePaymentRecordByAdmin(
    record: PaymentRecord,
    activateUserPlan: Boolean = false,
    onResult: (Boolean, String) -> Unit = { _, _ -> }
) {
    val firestore = db ?: return
    if (!AdminConfig.isAdminEmail(auth?.currentUser?.email)) return
    if (record.userId.isBlank()) {
        onResult(false, "Select a user first")
        return
    }

    val safeId = record.paymentId.ifBlank { "pay_${System.currentTimeMillis()}_${record.userId.take(6)}" }
    val safeMode = when (record.paymentMode) {
        "Cash", "Bank" -> record.paymentMode
        else -> "UPI"
    }
    val safeStatus = when (record.status.uppercase(Locale.US)) {
        "VERIFIED", "REJECTED" -> record.status.uppercase(Locale.US)
        else -> "PENDING"
    }

    val batch = firestore.batch()
    val payRef = firestore.collection("payment_records").document(safeId)
    val payPayload = hashMapOf<String, Any>(
        "paymentId" to safeId,
        "userId" to record.userId,
        "userEmail" to record.userEmail.trim().lowercase(Locale.US).take(150),
        "userName" to record.userName.trim().take(120),
        "planId" to record.planId.trim().take(60),
        "planName" to record.planName.trim().ifBlank { record.planId }.take(100),
        "billingCycle" to record.billingCycle.trim().uppercase(Locale.US).take(30),
        "validityDays" to record.validityDays,
        "amount" to record.amount.coerceAtLeast(0.0),
        "paymentDate" to record.paymentDate,
        "paymentMode" to safeMode,
        "utrOrRef" to record.utrOrRef.trim().take(120),
        "status" to safeStatus,
        "notes" to record.notes.trim().take(500),
        "createdAt" to record.createdAt,
        "updatedAt" to FieldValue.serverTimestamp()
    )
    batch.set(payRef, payPayload, SetOptions.merge())

    if (activateUserPlan && safeStatus == "VERIFIED") {
        val now = System.currentTimeMillis()
        val dayMs = 24L * 60L * 60L * 1000L
        val existingUser = _allUsersForAdmin.value.firstOrNull { it.uid == record.userId }
        val newExpiry: Long? = if (record.validityDays < 0) {
            null
        } else {
            val days = record.validityDays.coerceAtLeast(1)
            val baseMs = existingUser?.expiryTimestamp?.takeIf { it > now } ?: now
            baseMs + days.toLong() * dayMs
        }
        val userRef = firestore.collection("users").document(record.userId)
        val userPayload = hashMapOf<String, Any?>(
            "uid" to record.userId,
            "plan" to record.planId.trim(),
            "planId" to record.planId.trim(),
            "planName" to record.planName.trim().ifBlank { record.planId },
            "expiryTimestamp" to newExpiry,
            "lastPaymentDate" to record.paymentDate,
            "lastPaymentAmount" to record.amount.coerceAtLeast(0.0),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        batch.set(userRef, userPayload, SetOptions.merge())
    }

    batch.commit()
        .addOnSuccessListener {
            markCloudSyncedNow()
            onResult(true, "Payment saved")
        }
        .addOnFailureListener { e ->
            handleFirestoreError(e, OperationType.WRITE, payRef.path)
            onResult(false, e.message ?: "Save failed")
        }
}

fun FirestoreSyncManager.rejectPaymentRecordByAdmin(
    record: PaymentRecord,
    notes: String,
    onResult: (Boolean, String) -> Unit = { _, _ -> }
) {
    saveOrUpdatePaymentRecordByAdmin(
        record = record.copy(status = "REJECTED", notes = notes.trim()),
        activateUserPlan = false,
        onResult = onResult
    )
}

fun FirestoreSyncManager.submitPaymentRequestToCloud(
    requestedPlan: String,
    billingCycle: String,
    amount: Double,
    utrOrRef: String
) {
    val matchedPlan = _subscriptionConfig.value.findPlan(requestedPlan)
    val validity = if (billingCycle.equals("MONTHLY", ignoreCase = true)) 30 else 365
    submitPaymentRecordToCloud(
        planId = matchedPlan?.planId ?: requestedPlan,
        planName = matchedPlan?.name ?: requestedPlan,
        billingCycle = billingCycle,
        validityDays = validity,
        amount = amount,
        utrOrRef = utrOrRef
    )
}

fun FirestoreSyncManager.updatePaymentRequestByAdmin(
    request: PaymentRequest,
    newStatus: String,
    adminNote: String
) {
    val firestore = db ?: return
    if (!AdminConfig.isAdminEmail(auth?.currentUser?.email)) return
    val docRef = firestore.collection("payment_requests").document(request.id)
    val payload = hashMapOf<String, Any>(
        "id" to request.id,
        "userId" to request.userId,
        "userEmail" to request.userEmail,
        "userName" to request.userName,
        "requestedPlan" to request.requestedPlan,
        "billingCycle" to request.billingCycle,
        "amount" to request.amount,
        "utrOrRef" to request.utrOrRef,
        "status" to newStatus,
        "adminNote" to adminNote.trim().take(300),
        "timestamp" to request.timestamp,
        "updatedAt" to FieldValue.serverTimestamp()
    )
    docRef.set(payload, SetOptions.merge())
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e -> handleFirestoreError(e, OperationType.WRITE, docRef.path) }
}

fun FirestoreSyncManager.saveAppSubscriptionConfigByAdmin(config: AppSubscriptionConfig) {
    val firestore = db ?: return
    if (!AdminConfig.isAdminEmail(auth?.currentUser?.email)) return

    val normalizedPlans = config.orderedPlans().mapIndexed { idx, p ->
        val fullFeatures = LinkedHashMap<String, Boolean>()
        FeatureKeys.ALL_ORDERED.forEach { fk -> fullFeatures[fk] = p.hasFeature(fk) }
        p.copy(orderIndex = idx, features = fullFeatures)
    }
    val syncedConfig = mergePlansIntoConfig(config, normalizedPlans)

    val plansPayloadList = normalizedPlans.map { p ->
        hashMapOf<String, Any>(
            "planId" to p.planId.trim(),
            "name" to p.name.trim(),
            "tagline" to p.tagline.trim(),
            "monthlyPrice" to p.monthlyPrice.coerceAtLeast(0.0),
            "yearlyPrice" to p.yearlyPrice.coerceAtLeast(0.0),
            "maxAccounts" to p.maxAccounts,
            "isDefaultFree" to p.isDefaultFree,
            "isActive" to p.isActive,
            "orderIndex" to p.orderIndex,
            "features" to p.features
        )
    }

    fun tierMap(t: PlanTierConfig) = mapOf(
        "name" to t.name.trim(),
        "monthlyPrice" to t.monthlyPrice.coerceAtLeast(0.0),
        "yearlyPrice" to t.yearlyPrice.coerceAtLeast(0.0),
        "tagline" to t.tagline.trim()
    )

    val cleanedMatrix = AppSubscriptionConfig.deriveMatrixFromPlans(normalizedPlans)

    val subPayload = hashMapOf<String, Any>(
        "plans" to plansPayloadList,
        "free" to tierMap(syncedConfig.free),
        "silver" to tierMap(syncedConfig.silver),
        "gold" to tierMap(syncedConfig.gold),
        "freeMaxAccounts" to syncedConfig.freeMaxAccounts.coerceIn(1, 50),
        "featureMatrix" to cleanedMatrix,
        "adminUpiId" to syncedConfig.adminUpiId.trim(),
        "adminWhatsAppNumber" to syncedConfig.adminWhatsAppNumber.trim(),
        "adminQrCloudUrl" to syncedConfig.adminQrCloudUrl.trim(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    val plansDocPayload = hashMapOf<String, Any>(
        "plans" to plansPayloadList,
        "updatedAt" to FieldValue.serverTimestamp()
    )

    _subscriptionConfig.value = syncedConfig
    val batch = firestore.batch()
    val subRef = firestore.collection("app_config").document("subscription")
    val plansRef = firestore.collection("app_config").document("plans")
    batch.set(subRef, subPayload, SetOptions.merge())
    batch.set(plansRef, plansDocPayload, SetOptions.merge())
    batch.commit()
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e -> handleFirestoreError(e, OperationType.WRITE, plansRef.path) }
}

fun FirestoreSyncManager.updateUserSubscriptionByAdmin(
    targetUid: String,
    planId: String,
    planName: String,
    expiryTimestamp: Long?,
    featureOverrides: Map<String, Boolean>
) {
    val firestore = db ?: return
    if (!AdminConfig.isAdminEmail(auth?.currentUser?.email)) return
    if (targetUid.isBlank()) return

    val resolvedPlanId = planId.trim().ifBlank { AdminConfig.PLAN_FREE }
    val resolvedPlanName = planName.trim().ifBlank {
        _subscriptionConfig.value.findPlan(resolvedPlanId)?.name ?: resolvedPlanId
    }
    val payload = hashMapOf<String, Any?>(
        "uid" to targetUid,
        "plan" to resolvedPlanId,
        "planId" to resolvedPlanId,
        "planName" to resolvedPlanName,
        "expiryTimestamp" to expiryTimestamp,
        "featureOverrides" to featureOverrides,
        "updatedAt" to FieldValue.serverTimestamp()
    )
    val docRef = firestore.collection("users").document(targetUid)
    docRef.set(payload, SetOptions.merge())
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e -> handleFirestoreError(e, OperationType.WRITE, docRef.path) }
}
