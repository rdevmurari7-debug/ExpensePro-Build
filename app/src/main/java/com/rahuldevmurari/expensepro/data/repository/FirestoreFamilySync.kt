package com.rahuldevmurari.expensepro.data.repository

import android.util.Log
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.SetOptions
import com.rahuldevmurari.expensepro.data.model.FamilyGroup
import com.rahuldevmurari.expensepro.data.model.FamilyGroupMember
import com.rahuldevmurari.expensepro.data.model.FamilyInvite
import com.rahuldevmurari.expensepro.data.model.TransactionEntity
import com.rahuldevmurari.expensepro.util.NotificationHelper
import com.rahuldevmurari.expensepro.util.OperationType
import com.rahuldevmurari.expensepro.util.StartupSafety
import com.rahuldevmurari.expensepro.util.handleFirestoreError
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val INVITE_CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".toCharArray()
private val SECURE_RNG = SecureRandom()

internal fun generateSixCharInviteCode(): String {
    return buildString(6) {
        repeat(6) {
            append(INVITE_CODE_CHARS[SECURE_RNG.nextInt(INVITE_CODE_CHARS.size)])
        }
    }
}

internal fun parseFamilyGroupDoc(doc: DocumentSnapshot): FamilyGroup? {
    if (!doc.exists()) return null
    return try {
        val groupId = doc.getString("groupId")?.takeIf { it.isNotBlank() } ?: doc.id
        val name = doc.getString("name")?.trim()?.ifBlank { "My Family" } ?: "My Family"
        val ownerUid = doc.getString("ownerUid").orEmpty()
        val ownerName = doc.getString("ownerName").orEmpty()
        val ownerEmail = doc.getString("ownerEmail").orEmpty()
        @Suppress("UNCHECKED_CAST")
        val memberUids = (doc.get("memberUids") as? List<*>)?.mapNotNull { it?.toString()?.takeIf { s -> s.isNotBlank() } } ?: emptyList()
        @Suppress("UNCHECKED_CAST")
        val rawMembers = doc.get("members") as? List<Map<String, Any?>> ?: emptyList()
        val members = rawMembers.mapNotNull { m ->
            val mUid = (m["uid"] as? String).orEmpty()
            val mName = (m["name"] as? String)?.trim().orEmpty()
            val mEmail = (m["email"] as? String)?.trim().orEmpty()
            if (mUid.isBlank() && mName.isBlank()) return@mapNotNull null
            FamilyGroupMember(
                uid = mUid,
                name = mName.ifBlank { mEmail.substringBefore("@").ifBlank { "Member" } },
                email = mEmail,
                role = (m["role"] as? String)?.trim()?.ifBlank { if (mUid == ownerUid) "Owner" else "Member" } ?: "Member",
                joinedAt = (m["joinedAt"] as? Number)?.toLong() ?: System.currentTimeMillis()
            )
        }
        val createdAt = (doc.get("createdAt") as? Number)?.toLong()
            ?: doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time
            ?: System.currentTimeMillis()
        FamilyGroup(
            groupId = groupId,
            name = name,
            ownerUid = ownerUid,
            ownerName = ownerName,
            ownerEmail = ownerEmail,
            memberUids = memberUids,
            members = members,
            createdAt = createdAt,
            editDeletePolicy = doc.getString("editDeletePolicy")?.takeIf { it == "CREATOR_ONLY" || it == "ALL_MEMBERS" } ?: "ALL_MEMBERS",
            lastSettledMonth = doc.getString("lastSettledMonth").orEmpty(),
            lastSettledNote = doc.getString("lastSettledNote").orEmpty()
        )
    } catch (t: Throwable) {
        Log.w("FirestoreFamilySync", "Error parsing FamilyGroup: ${t.message}")
        null
    }
}

internal fun parseFamilyInviteDoc(doc: DocumentSnapshot): FamilyInvite? {
    if (!doc.exists()) return null
    return try {
        val inviteId = doc.getString("inviteId")?.takeIf { it.isNotBlank() } ?: doc.id
        val groupId = doc.getString("groupId")?.takeIf { it.isNotBlank() }
            ?: doc.getString("familyCode").orEmpty()
        val groupName = doc.getString("groupName")?.takeIf { it.isNotBlank() } ?: "My Family"
        val fromUid = doc.getString("fromUid")?.takeIf { it.isNotBlank() }
            ?: doc.getString("senderUid").orEmpty()
        val fromName = doc.getString("fromName")?.takeIf { it.isNotBlank() }
            ?: doc.getString("senderName").orEmpty().ifBlank { "Family Member" }
        val fromEmail = doc.getString("fromEmail")?.takeIf { it.isNotBlank() }
            ?: doc.getString("senderEmail").orEmpty()
        val toEmail = (doc.getString("toEmail") ?: doc.getString("recipientEmail").orEmpty())
            .trim()
            .lowercase(Locale.US)
        val inviteCode = doc.getString("inviteCode").orEmpty().trim().uppercase(Locale.US)
        val status = doc.getString("status")?.uppercase(Locale.US)?.ifBlank { "PENDING" } ?: "PENDING"
        val relation = doc.getString("relation")?.ifBlank { "Partner" } ?: "Partner"
        val createdAt = (doc.get("createdAt") as? Number)?.toLong()
            ?: doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time
            ?: (doc.get("timestamp") as? Number)?.toLong()
            ?: System.currentTimeMillis()
        FamilyInvite(
            inviteId = inviteId,
            groupId = groupId,
            groupName = groupName,
            fromUid = fromUid,
            fromName = fromName,
            fromEmail = fromEmail,
            toEmail = toEmail,
            inviteCode = inviteCode,
            status = status,
            relation = relation,
            createdAt = createdAt
        )
    } catch (_: Throwable) {
        null
    }
}

fun FirestoreSyncManager.stopFamilyGroupListeners() {
    familyGroupDocListener?.remove()
    familyGroupDocListener = null
    familyTxListener?.remove()
    familyTxListener = null
    familyMembersListener?.remove()
    familyMembersListener = null
    activeFamilyListenerCode = ""
    familyTxInitialLoaded = false
    synchronized(this) {
        familyTransactionsCache = emptyList()
    }
    _activeFamilyGroup.value = null
    _familyMembers.value = emptyList()
    mergeAndPublishTransactions()
}

fun FirestoreSyncManager.startFamilyGroupListener(rawCode: String) {
    val firestore = db ?: return
    val currentUser = auth?.currentUser ?: return
    val code = rawCode.trim().uppercase(Locale.getDefault()).replace(Regex("[^A-Z0-9-]"), "")
    if (code.isBlank()) return

    stopFamilyGroupListeners()
    activeFamilyListenerCode = code
    familyTxInitialLoaded = false

    try {
        val groupDocRef = firestore.collection("family_groups").document(code)

        // 1. Canonical top-level family_groups/{groupId} listener
        familyGroupDocListener = groupDocRef.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
            if (error != null) {
                Log.w(TAG, "Family group doc listener warning: ${error.message}")
                return@addSnapshotListener
            }
            if (snapshot != null && snapshot.exists()) {
                val parsed = parseFamilyGroupDoc(snapshot)
                _activeFamilyGroup.value = parsed
                if (parsed != null && parsed.members.isNotEmpty()) {
                    _familyMembers.value = parsed.members.map { m ->
                        "${m.name}|${m.role}|${m.email}"
                    }
                }
            } else if (snapshot != null && !snapshot.metadata.isFromCache) {
                // Lazily initialize canonical family_groups/{code} doc for legacy room codes
                val uid = currentUser.uid
                val myName = _userDisplayName.value.ifBlank { currentUser.displayName ?: "Family Head" }
                val myEmail = currentUser.email.orEmpty().trim().lowercase(Locale.US)
                val now = System.currentTimeMillis()
                val initPayload = hashMapOf<String, Any>(
                    "groupId" to code,
                    "name" to "$myName's Family",
                    "ownerUid" to uid,
                    "ownerName" to myName,
                    "ownerEmail" to myEmail,
                    "memberUids" to listOf(uid),
                    "members" to listOf(
                        mapOf(
                            "uid" to uid,
                            "name" to myName,
                            "email" to myEmail,
                            "role" to "Owner",
                            "joinedAt" to now
                        )
                    ),
                    "createdAt" to now,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                groupDocRef.set(initPayload)
                    .addOnFailureListener { e -> Log.w(TAG, "Lazy family group init skipped: ${e.message}") }
            }
        }

        // 2. Legacy members subcollection listener (merged only if top-level doc has no members)
        val membersCol = groupDocRef.collection("members")
        familyMembersListener = membersCol.addSnapshotListener { snapshot, error ->
            if (error != null) {
                Log.w(TAG, "Family members listener warning: ${error.message}")
                return@addSnapshotListener
            }
            if (snapshot != null && _activeFamilyGroup.value?.members.isNullOrEmpty()) {
                val byName = LinkedHashMap<String, String>()
                snapshot.documents.forEach { doc ->
                    val rawName = doc.getString("name")?.trim() ?: return@forEach
                    if (rawName.isBlank()) return@forEach
                    val rawRole = doc.getString("role")?.trim()?.ifBlank { "Family Member" } ?: "Family Member"
                    val rawPhone = doc.getString("phone")?.trim() ?: ""
                    val entry = if (rawName.contains("|")) rawName else "$rawName|$rawRole|$rawPhone"
                    val key = entry.split("|").firstOrNull()?.trim()?.lowercase(Locale.getDefault()) ?: ""
                    if (key.isNotBlank()) byName[key] = entry
                }
                _familyMembers.value = byName.values.sorted()
            }
        }

        // 3. Shared family transactions listener
        val famTxCol = groupDocRef.collection("transactions")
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
                                NotificationHelper.notifyFamilyTransaction(appContext, addedBy, amt, cat, note, txId = d.id)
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

/**
 * Ensures the signed-in user has an active `family_groups/{groupId}` document, then creates
 * a canonical `family_invites/{inviteId}` document with a 6-char uppercase `inviteCode`
 * (works for both Email invites and direct WhatsApp deep-link invites).
 */
fun FirestoreSyncManager.createFamilyInviteInCloud(
    toEmail: String = "",
    customGroupName: String? = null,
    relation: String = "Partner",
    onResult: (FamilyInvite?, String?) -> Unit
) {
    val firestore = db
    val currentUser = auth?.currentUser
    if (firestore == null || currentUser == null) {
        onResult(null, "Please sign in first")
        return
    }
    val myUid = currentUser.uid
    val myName = _userDisplayName.value.ifBlank { currentUser.displayName ?: "Family Head" }.take(90)
    val myEmail = currentUser.email.orEmpty().trim().lowercase(Locale.US)
    val cleanedToEmail = toEmail.trim().lowercase(Locale.US)
    if (cleanedToEmail.isNotBlank() && cleanedToEmail == myEmail) {
        onResult(null, "You cannot invite your own email")
        return
    }

    val existingGroup = _activeFamilyGroup.value
    val groupId = existingGroup?.groupId?.takeIf { it.isNotBlank() }
        ?: _familyCode.value.takeIf { it.isNotBlank() }
        ?: "FAM-${generateSixCharInviteCode()}"
    val groupName = customGroupName?.trim()?.takeIf { it.isNotBlank() }
        ?: existingGroup?.name?.takeIf { it.isNotBlank() }
        ?: "$myName's Family"

    val now = System.currentTimeMillis()
    val inviteCode = generateSixCharInviteCode()
    val inviteId = "inv_${now}_${inviteCode.lowercase(Locale.US)}"

    val batch = firestore.batch()
    val groupRef = firestore.collection("family_groups").document(groupId)
    if (existingGroup == null) {
        val groupPayload = hashMapOf<String, Any>(
            "groupId" to groupId,
            "name" to groupName,
            "ownerUid" to myUid,
            "ownerName" to myName,
            "ownerEmail" to myEmail,
            "memberUids" to listOf(myUid),
            "members" to listOf(
                mapOf(
                    "uid" to myUid,
                    "name" to myName,
                    "email" to myEmail,
                    "role" to "Owner",
                    "joinedAt" to now
                )
            ),
            "createdAt" to now,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        batch.set(groupRef, groupPayload)
        val userRef = firestore.collection("users").document(myUid)
        batch.set(
            userRef,
            mapOf(
                "uid" to myUid,
                "familyCode" to groupId,
                "familyGroupId" to groupId,
                "updatedAt" to FieldValue.serverTimestamp()
            ),
            SetOptions.merge()
        )
    }

    val inviteRef = firestore.collection("family_invites").document(inviteId)
    val invitePayload = hashMapOf<String, Any>(
        "inviteId" to inviteId,
        "groupId" to groupId,
        "groupName" to groupName,
        "fromUid" to myUid,
        "fromName" to myName,
        "fromEmail" to myEmail,
        "toEmail" to cleanedToEmail,
        "inviteCode" to inviteCode,
        "status" to "PENDING",
        "relation" to relation.trim().ifBlank { "Partner" }.take(50),
        "createdAt" to now,
        "updatedAt" to FieldValue.serverTimestamp()
    )
    batch.set(inviteRef, invitePayload)

    val resultInvite = FamilyInvite(
        inviteId = inviteId,
        groupId = groupId,
        groupName = groupName,
        fromUid = myUid,
        fromName = myName,
        fromEmail = myEmail,
        toEmail = cleanedToEmail,
        inviteCode = inviteCode,
        status = "PENDING",
        relation = relation.trim().ifBlank { "Partner" }.take(50),
        createdAt = now
    )

    // Update local active group state right away if offline so WhatsApp share works immediately
    if (_familyCode.value.isBlank()) {
        _familyCode.value = groupId
        startFamilyGroupListener(groupId)
    }

    batch.commit()
        .addOnSuccessListener {
            markCloudSyncedNow()
            onResult(resultInvite, null)
        }
        .addOnFailureListener { e ->
            handleFirestoreError(e, OperationType.WRITE, inviteRef.path)
            onResult(null, e.message ?: "Failed to create invite")
        }

    // If offline, Firestore queues commit locally; return invite immediately so WhatsApp can open!
    if (!isNetworkAvailable.value) {
        onResult(resultInvite, null)
    }
}

fun FirestoreSyncManager.lookupPendingInviteByCode(
    rawCode: String,
    onResult: (FamilyInvite?, String?) -> Unit
) {
    val firestore = db
    if (firestore == null || auth?.currentUser == null) {
        onResult(null, "Please sign in first")
        return
    }
    val code = rawCode.trim().uppercase(Locale.US).replace(Regex("[^A-Z0-9]"), "")
    if (code.length != 6) {
        onResult(null, "Enter a valid 6-character invite code")
        return
    }
    firestore.collection("family_invites")
        .whereEqualTo("inviteCode", code)
        .whereEqualTo("status", "PENDING")
        .limit(1)
        .get()
        .addOnSuccessListener { snap ->
            val doc = snap.documents.firstOrNull()
            val inv = doc?.let { parseFamilyInviteDoc(it) }
            if (inv == null) {
                onResult(null, "Invite code not found or already used")
            } else {
                onResult(inv, null)
            }
        }
        .addOnFailureListener { e ->
            handleFirestoreError(e, OperationType.LIST, "family_invites")
            onResult(null, e.message ?: "Could not verify invite code")
        }
}

fun FirestoreSyncManager.lookupPendingInviteById(
    inviteId: String,
    onResult: (FamilyInvite?, String?) -> Unit
) {
    val firestore = db
    if (firestore == null || auth?.currentUser == null || inviteId.isBlank()) {
        onResult(null, "Invalid invite")
        return
    }
    firestore.collection("family_invites").document(inviteId).get()
        .addOnSuccessListener { doc ->
            val inv = parseFamilyInviteDoc(doc)
            if (inv == null || !inv.status.equals("PENDING", ignoreCase = true)) {
                onResult(null, "Invite is no longer pending")
            } else {
                onResult(inv, null)
            }
        }
        .addOnFailureListener { e ->
            handleFirestoreError(e, OperationType.GET, "family_invites/$inviteId")
            onResult(null, e.message ?: "Could not load invite")
        }
}

/**
 * Atomically accepts a Family Invite using a Firestore transaction:
 * 1. Adds current user to `family_groups/{groupId}` (`memberUids` + `members`)
 * 2. Marks `family_invites/{inviteId}` as `ACCEPTED`
 * 3. Updates `users/{uid}` with `familyGroupId` & `familyCode`
 */
fun FirestoreSyncManager.acceptFamilyInviteAtomic(
    invite: FamilyInvite,
    onResult: (Boolean, String) -> Unit
) {
    val firestore = db
    val currentUser = auth?.currentUser
    if (firestore == null || currentUser == null) {
        onResult(false, "Please sign in first")
        return
    }
    val myUid = currentUser.uid
    val myName = _userDisplayName.value.ifBlank { currentUser.displayName ?: "Member" }.take(90)
    val myEmail = currentUser.email.orEmpty().trim().lowercase(Locale.US)
    val now = System.currentTimeMillis()

    val inviteRef = firestore.collection("family_invites").document(invite.inviteId)
    val groupRef = firestore.collection("family_groups").document(invite.groupId)
    val userRef = firestore.collection("users").document(myUid)

    firestore.runTransaction { tx ->
        val invSnap = tx.get(inviteRef)
        if (!invSnap.exists()) throw IllegalStateException("Invite not found")
        val status = invSnap.getString("status").orEmpty()
        if (!status.equals("PENDING", ignoreCase = true)) {
            throw IllegalStateException("Invite already $status")
        }
        val toEmail = invSnap.getString("toEmail").orEmpty().trim().lowercase(Locale.US)
        if (toEmail.isNotBlank() && myEmail.isNotBlank() && toEmail != myEmail) {
            throw IllegalStateException("This invite was sent to $toEmail")
        }

        val groupSnap = tx.get(groupRef)
        if (!groupSnap.exists()) {
            // Create fallback group doc owned by invite sender so join never fails
            val createdGroup = hashMapOf<String, Any>(
                "groupId" to invite.groupId,
                "name" to invite.groupName.ifBlank { "${invite.fromName}'s Family" },
                "ownerUid" to invite.fromUid,
                "ownerName" to invite.fromName,
                "ownerEmail" to invite.fromEmail,
                "memberUids" to listOf(invite.fromUid, myUid).distinct(),
                "members" to listOf(
                    mapOf("uid" to invite.fromUid, "name" to invite.fromName, "email" to invite.fromEmail, "role" to "Owner", "joinedAt" to invite.createdAt),
                    mapOf("uid" to myUid, "name" to myName, "email" to myEmail, "role" to invite.relation.ifBlank { "Partner" }, "joinedAt" to now)
                ).distinctBy { it["uid"] },
                "createdAt" to invite.createdAt,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            tx.set(groupRef, createdGroup)
        } else {
            @Suppress("UNCHECKED_CAST")
            val existingUids = (groupSnap.get("memberUids") as? List<*>)?.mapNotNull { it?.toString() }.orEmpty().toMutableList()
            @Suppress("UNCHECKED_CAST")
            val existingMembers = (groupSnap.get("members") as? List<Map<String, Any?>>).orEmpty().toMutableList()
            if (!existingUids.contains(myUid)) {
                existingUids.add(myUid)
            }
            if (existingMembers.none { (it["uid"] as? String) == myUid }) {
                existingMembers.add(
                    mapOf(
                        "uid" to myUid,
                        "name" to myName,
                        "email" to myEmail,
                        "role" to invite.relation.ifBlank { "Partner" },
                        "joinedAt" to now
                    )
                )
            }
            val updatedGroup = hashMapOf<String, Any>(
                "groupId" to (groupSnap.getString("groupId") ?: invite.groupId),
                "name" to (groupSnap.getString("name") ?: invite.groupName),
                "ownerUid" to (groupSnap.getString("ownerUid") ?: invite.fromUid),
                "ownerName" to (groupSnap.getString("ownerName") ?: invite.fromName),
                "ownerEmail" to (groupSnap.getString("ownerEmail") ?: invite.fromEmail),
                "memberUids" to existingUids,
                "members" to existingMembers,
                "editDeletePolicy" to (groupSnap.getString("editDeletePolicy") ?: "ALL_MEMBERS"),
                "lastSettledMonth" to (groupSnap.getString("lastSettledMonth").orEmpty()),
                "lastSettledNote" to (groupSnap.getString("lastSettledNote").orEmpty()),
                "createdAt" to ((groupSnap.get("createdAt") as? Number)?.toLong() ?: invite.createdAt),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            tx.set(groupRef, updatedGroup)
        }

        val updatedInvite = hashMapOf<String, Any>(
            "inviteId" to invite.inviteId,
            "groupId" to invite.groupId,
            "groupName" to invite.groupName,
            "fromUid" to invite.fromUid,
            "fromName" to invite.fromName,
            "fromEmail" to invite.fromEmail,
            "toEmail" to toEmail,
            "inviteCode" to invite.inviteCode,
            "status" to "ACCEPTED",
            "relation" to invite.relation,
            "acceptedByUid" to myUid,
            "createdAt" to invite.createdAt,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        tx.set(inviteRef, updatedInvite)

        tx.set(
            userRef,
            mapOf(
                "uid" to myUid,
                "familyCode" to invite.groupId,
                "familyGroupId" to invite.groupId,
                "updatedAt" to FieldValue.serverTimestamp()
            ),
            SetOptions.merge()
        )
        null
    }.addOnSuccessListener {
        _familyCode.value = invite.groupId
        startFamilyGroupListener(invite.groupId)
        markCloudSyncedNow()
        onResult(true, "Joined ${invite.groupName}!")
    }.addOnFailureListener { e ->
        handleFirestoreError(e, OperationType.WRITE, inviteRef.path)
        onResult(false, e.message ?: "Failed to accept invite")
    }
}

fun FirestoreSyncManager.declineFamilyInviteInCloud(
    invite: FamilyInvite,
    onResult: (Boolean, String) -> Unit = { _, _ -> }
) {
    val firestore = db ?: return
    val inviteRef = firestore.collection("family_invites").document(invite.inviteId)
    val payload = hashMapOf<String, Any>(
        "inviteId" to invite.inviteId,
        "groupId" to invite.groupId,
        "groupName" to invite.groupName,
        "fromUid" to invite.fromUid,
        "fromName" to invite.fromName,
        "fromEmail" to invite.fromEmail,
        "toEmail" to invite.toEmail.lowercase(Locale.US),
        "inviteCode" to invite.inviteCode,
        "status" to "DECLINED",
        "relation" to invite.relation,
        "createdAt" to invite.createdAt,
        "updatedAt" to FieldValue.serverTimestamp()
    )
    inviteRef.set(payload, SetOptions.merge())
        .addOnSuccessListener {
            markCloudSyncedNow()
            onResult(true, "Invite declined")
        }
        .addOnFailureListener { e ->
            handleFirestoreError(e, OperationType.WRITE, inviteRef.path)
            onResult(false, e.message ?: "Failed to decline invite")
        }
}

fun FirestoreSyncManager.cancelFamilyInviteInCloud(
    inviteId: String,
    onResult: (Boolean, String) -> Unit = { _, _ -> }
) {
    val firestore = db ?: return
    val inviteRef = firestore.collection("family_invites").document(inviteId)
    inviteRef.delete()
        .addOnSuccessListener {
            markCloudSyncedNow()
            onResult(true, "Invite cancelled")
        }
        .addOnFailureListener { e ->
            handleFirestoreError(e, OperationType.DELETE, inviteRef.path)
            onResult(false, e.message ?: "Failed to cancel invite")
        }
}

fun FirestoreSyncManager.leaveCurrentFamilyGroup(onResult: (Boolean, String) -> Unit) {
    val firestore = db
    val currentUser = auth?.currentUser
    if (firestore == null || currentUser == null) {
        onResult(false, "Please sign in first")
        return
    }
    val myUid = currentUser.uid
    val groupId = _activeFamilyGroup.value?.groupId?.takeIf { it.isNotBlank() } ?: _familyCode.value
    if (groupId.isBlank()) {
        onResult(false, "Not in a family group")
        return
    }

    val groupRef = firestore.collection("family_groups").document(groupId)
    val userRef = firestore.collection("users").document(myUid)

    firestore.runTransaction { tx ->
        val snap = tx.get(groupRef)
        if (snap.exists()) {
            val ownerUid = snap.getString("ownerUid").orEmpty()
            @Suppress("UNCHECKED_CAST")
            val uids = (snap.get("memberUids") as? List<*>)?.mapNotNull { it?.toString() }.orEmpty().filter { it != myUid }
            @Suppress("UNCHECKED_CAST")
            val members = (snap.get("members") as? List<Map<String, Any?>>).orEmpty().filter { (it["uid"] as? String) != myUid }
            if (ownerUid == myUid && uids.isEmpty()) {
                tx.delete(groupRef)
            } else if (ownerUid != myUid) {
                tx.set(
                    groupRef,
                    hashMapOf<String, Any>(
                        "groupId" to groupId,
                        "name" to (snap.getString("name") ?: "My Family"),
                        "ownerUid" to ownerUid,
                        "ownerName" to (snap.getString("ownerName").orEmpty()),
                        "ownerEmail" to (snap.getString("ownerEmail").orEmpty()),
                        "memberUids" to uids,
                        "members" to members,
                        "editDeletePolicy" to (snap.getString("editDeletePolicy") ?: "ALL_MEMBERS"),
                        "lastSettledMonth" to (snap.getString("lastSettledMonth").orEmpty()),
                        "lastSettledNote" to (snap.getString("lastSettledNote").orEmpty()),
                        "createdAt" to ((snap.get("createdAt") as? Number)?.toLong() ?: System.currentTimeMillis()),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                // Owner leaving while others remain: just detach owner from members list cleanly
                tx.set(
                    groupRef,
                    hashMapOf<String, Any>(
                        "groupId" to groupId,
                        "name" to (snap.getString("name") ?: "My Family"),
                        "ownerUid" to ownerUid,
                        "ownerName" to (snap.getString("ownerName").orEmpty()),
                        "ownerEmail" to (snap.getString("ownerEmail").orEmpty()),
                        "memberUids" to uids,
                        "members" to members,
                        "editDeletePolicy" to (snap.getString("editDeletePolicy") ?: "ALL_MEMBERS"),
                        "lastSettledMonth" to (snap.getString("lastSettledMonth").orEmpty()),
                        "lastSettledNote" to (snap.getString("lastSettledNote").orEmpty()),
                        "createdAt" to ((snap.get("createdAt") as? Number)?.toLong() ?: System.currentTimeMillis()),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
        }
        tx.set(
            userRef,
            mapOf(
                "uid" to myUid,
                "familyCode" to "",
                "familyGroupId" to "",
                "updatedAt" to FieldValue.serverTimestamp()
            ),
            SetOptions.merge()
        )
        null
    }.addOnSuccessListener {
        _familyCode.value = ""
        stopFamilyGroupListeners()
        markCloudSyncedNow()
        onResult(true, "Left family group")
    }.addOnFailureListener { e ->
        handleFirestoreError(e, OperationType.WRITE, groupRef.path)
        onResult(false, e.message ?: "Failed to leave group")
    }
}

fun FirestoreSyncManager.removeMemberFromFamilyGroupByUid(
    targetUid: String,
    onResult: (Boolean, String) -> Unit
) {
    val firestore = db
    val currentUser = auth?.currentUser
    if (firestore == null || currentUser == null) {
        onResult(false, "Please sign in first")
        return
    }
    val group = _activeFamilyGroup.value
    if (group == null || group.ownerUid != currentUser.uid) {
        onResult(false, "Only the group owner can remove members")
        return
    }
    if (targetUid == currentUser.uid) {
        onResult(false, "Use Leave Group to exit")
        return
    }
    val groupRef = firestore.collection("family_groups").document(group.groupId)
    val updatedUids = group.memberUids.filter { it != targetUid }
    val updatedMembers = group.members.filter { it.uid != targetUid }.map { m ->
        mapOf(
            "uid" to m.uid,
            "name" to m.name,
            "email" to m.email,
            "role" to m.role,
            "joinedAt" to m.joinedAt
        )
    }
    val payload = hashMapOf<String, Any>(
        "groupId" to group.groupId,
        "name" to group.name,
        "ownerUid" to group.ownerUid,
        "ownerName" to group.ownerName,
        "ownerEmail" to group.ownerEmail,
        "memberUids" to updatedUids,
        "members" to updatedMembers,
        "editDeletePolicy" to group.editDeletePolicy,
        "lastSettledMonth" to group.lastSettledMonth,
        "lastSettledNote" to group.lastSettledNote,
        "createdAt" to group.createdAt,
        "updatedAt" to FieldValue.serverTimestamp()
    )
    groupRef.set(payload)
        .addOnSuccessListener {
            markCloudSyncedNow()
            onResult(true, "Member removed")
        }
        .addOnFailureListener { e ->
            handleFirestoreError(e, OperationType.WRITE, groupRef.path)
            onResult(false, e.message ?: "Failed to remove member")
        }
}

fun FirestoreSyncManager.renameFamilyGroupInCloud(
    newName: String,
    onResult: (Boolean, String) -> Unit = { _, _ -> }
) {
    val firestore = db ?: return
    val currentUser = auth?.currentUser ?: return
    val group = _activeFamilyGroup.value ?: return
    val cleanName = newName.trim().take(80)
    if (cleanName.isBlank() || group.ownerUid != currentUser.uid) return
    val groupRef = firestore.collection("family_groups").document(group.groupId)
    val payload = hashMapOf<String, Any>(
        "groupId" to group.groupId,
        "name" to cleanName,
        "ownerUid" to group.ownerUid,
        "ownerName" to group.ownerName,
        "ownerEmail" to group.ownerEmail,
        "memberUids" to group.memberUids,
        "members" to group.members.map { m ->
            mapOf("uid" to m.uid, "name" to m.name, "email" to m.email, "role" to m.role, "joinedAt" to m.joinedAt)
        },
        "editDeletePolicy" to group.editDeletePolicy,
        "lastSettledMonth" to group.lastSettledMonth,
        "lastSettledNote" to group.lastSettledNote,
        "createdAt" to group.createdAt,
        "updatedAt" to FieldValue.serverTimestamp()
    )
    groupRef.set(payload)
        .addOnSuccessListener {
            markCloudSyncedNow()
            onResult(true, "Group renamed")
        }
        .addOnFailureListener { e ->
            handleFirestoreError(e, OperationType.WRITE, groupRef.path)
            onResult(false, e.message ?: "Rename failed")
        }
}

fun FirestoreSyncManager.updateFamilyGroupPolicyInCloud(
    policy: String,
    onResult: (Boolean, String) -> Unit = { _, _ -> }
) {
    val firestore = db ?: return
    val currentUser = auth?.currentUser ?: return
    val group = _activeFamilyGroup.value ?: return
    if (group.ownerUid != currentUser.uid) {
        onResult(false, "Only group owner can change permission policy")
        return
    }
    val safePolicy = if (policy == "CREATOR_ONLY") "CREATOR_ONLY" else "ALL_MEMBERS"
    val groupRef = firestore.collection("family_groups").document(group.groupId)
    val payload = hashMapOf<String, Any>(
        "groupId" to group.groupId,
        "name" to group.name,
        "ownerUid" to group.ownerUid,
        "ownerName" to group.ownerName,
        "ownerEmail" to group.ownerEmail,
        "memberUids" to group.memberUids,
        "members" to group.members.map { m ->
            mapOf("uid" to m.uid, "name" to m.name, "email" to m.email, "role" to m.role, "joinedAt" to m.joinedAt)
        },
        "editDeletePolicy" to safePolicy,
        "lastSettledMonth" to group.lastSettledMonth,
        "lastSettledNote" to group.lastSettledNote,
        "createdAt" to group.createdAt,
        "updatedAt" to FieldValue.serverTimestamp()
    )
    groupRef.set(payload)
        .addOnSuccessListener {
            markCloudSyncedNow()
            onResult(true, "Permission policy updated")
        }
        .addOnFailureListener { e ->
            handleFirestoreError(e, OperationType.WRITE, groupRef.path)
            onResult(false, e.message ?: "Update failed")
        }
}

fun FirestoreSyncManager.recordFamilyMonthSettlementInCloud(
    yearMonth: String,
    note: String,
    onResult: (Boolean, String) -> Unit = { _, _ -> }
) {
    val firestore = db ?: return
    if (auth?.currentUser == null) return
    val group = _activeFamilyGroup.value ?: return
    val groupRef = firestore.collection("family_groups").document(group.groupId)
    val payload = hashMapOf<String, Any>(
        "groupId" to group.groupId,
        "name" to group.name,
        "ownerUid" to group.ownerUid,
        "ownerName" to group.ownerName,
        "ownerEmail" to group.ownerEmail,
        "memberUids" to group.memberUids,
        "members" to group.members.map { m ->
            mapOf("uid" to m.uid, "name" to m.name, "email" to m.email, "role" to m.role, "joinedAt" to m.joinedAt)
        },
        "editDeletePolicy" to group.editDeletePolicy,
        "lastSettledMonth" to yearMonth.take(20),
        "lastSettledNote" to note.take(280),
        "createdAt" to group.createdAt,
        "updatedAt" to FieldValue.serverTimestamp()
    )
    groupRef.set(payload)
        .addOnSuccessListener {
            markCloudSyncedNow()
            onResult(true, "Month settled")
        }
        .addOnFailureListener { e ->
            handleFirestoreError(e, OperationType.WRITE, groupRef.path)
            onResult(false, e.message ?: "Settlement failed")
        }
}

// Legacy compatibility helpers preserved for existing callers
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
        .addOnFailureListener { e -> handleFirestoreError(e, OperationType.WRITE, docRef.path) }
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
            .addOnFailureListener { e -> handleFirestoreError(e, OperationType.DELETE, docRef.path) }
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
        .addOnFailureListener { e -> handleFirestoreError(e, OperationType.WRITE, famDocRef.path) }
}
