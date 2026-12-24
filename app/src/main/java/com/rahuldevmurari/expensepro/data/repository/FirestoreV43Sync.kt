package com.rahuldevmurari.expensepro.data.repository

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.SetOptions
import com.rahuldevmurari.expensepro.data.model.ByajEntry
import com.rahuldevmurari.expensepro.data.model.ByajPayment
import com.rahuldevmurari.expensepro.data.model.MedicalBillItem
import com.rahuldevmurari.expensepro.data.model.RefundWatchlistItem
import com.rahuldevmurari.expensepro.data.model.ShoppingListEntity
import com.rahuldevmurari.expensepro.data.model.ShoppingListItem
import com.rahuldevmurari.expensepro.data.model.SinkingFundItem
import com.rahuldevmurari.expensepro.data.model.TariffSlab
import com.rahuldevmurari.expensepro.data.model.TrashEntryItem
import com.rahuldevmurari.expensepro.data.model.TripWalletEntity
import com.rahuldevmurari.expensepro.data.model.UtilityMeterReading
import com.rahuldevmurari.expensepro.data.model.VehicleMaintenanceLog
import com.rahuldevmurari.expensepro.util.OperationType
import com.rahuldevmurari.expensepro.util.handleFirestoreError

fun FirestoreSyncManager.startV43Listeners(uid: String) {
    val firestore = db ?: return

    // Trip / Event Wallets Listener
    val tripsCol = firestore.collection("users").document(uid).collection("trip_wallets")
    tripWalletsListener = tripsCol.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
        if (error != null) {
            handleFirestoreError(error, OperationType.LIST, tripsCol.path)
            return@addSnapshotListener
        }
        if (snapshot != null) {
            val allTrips = snapshot.documents.mapNotNull { doc ->
                try {
                    @Suppress("UNCHECKED_CAST")
                    val parsedMembers = (doc.get("members") as? List<*>)
                        ?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotBlank() } }
                        ?: emptyList()
                    TripWalletEntity(
                        id = doc.getString("id") ?: doc.id,
                        title = doc.getString("title") ?: "",
                        startDate = doc.getString("startDate") ?: "",
                        endDate = doc.getString("endDate") ?: "",
                        budget = (doc.get("budget") as? Number)?.toDouble() ?: 0.0,
                        peopleCount = (doc.get("peopleCount") as? Number)?.toInt() ?: 1,
                        notes = doc.getString("notes") ?: "",
                        status = doc.getString("status") ?: "Active",
                        timestamp = (doc.get("timestamp") as? Number)?.toLong() ?: System.currentTimeMillis(),
                        members = parsedMembers,
                        deletedAt = (doc.get("deletedAt") as? Number)?.toLong()
                    )
                } catch (_: Exception) {
                    null
                }
            }.sortedByDescending { it.timestamp }
            val (active, trashed) = allTrips.partition { it.deletedAt == null }
            _tripWallets.value = active
            updateTrashForModule("trip", trashed.map {
                TrashEntryItem(it.id, "trip", "Trip Wallet", it.title, "${it.startDate} • ${it.status}", it.budget, it.deletedAt ?: 0L)
            })
            updatePendingWrites("trip_wallets", countPendingWrites(snapshot), snapshot.metadata.isFromCache)
        }
    }

    // Monthly Kirana / Shopping Checklists Listener
    val shopCol = firestore.collection("users").document(uid).collection("shopping_lists")
    shoppingListsListener = shopCol.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
        if (error != null) {
            handleFirestoreError(error, OperationType.LIST, shopCol.path)
            return@addSnapshotListener
        }
        if (snapshot != null) {
            val allLists = snapshot.documents.mapNotNull { doc ->
                try {
                    @Suppress("UNCHECKED_CAST")
                    val rawItems = doc.get("items") as? List<Map<String, Any?>> ?: emptyList()
                    val parsedItems = rawItems.mapIndexed { idx, m ->
                        ShoppingListItem(
                            id = (m["id"] as? String)?.ifBlank { "item_$idx" } ?: "item_$idx",
                            name = (m["name"] as? String) ?: "",
                            qty = (m["qty"] as? Number)?.toDouble() ?: 1.0,
                            unit = (m["unit"] as? String) ?: "pcs",
                            estimatedRate = (m["estimatedRate"] as? Number)?.toDouble() ?: 0.0,
                            isChecked = (m["isChecked"] as? Boolean) ?: false
                        )
                    }
                    ShoppingListEntity(
                        id = doc.getString("id") ?: doc.id,
                        title = doc.getString("title") ?: "",
                        monthTag = doc.getString("monthTag") ?: "",
                        items = parsedItems,
                        status = doc.getString("status") ?: "Active",
                        finalBillAmount = (doc.get("finalBillAmount") as? Number)?.toDouble() ?: 0.0,
                        expenseTransactionId = doc.getString("expenseTransactionId") ?: "",
                        receiptLocalFileName = doc.getString("receiptLocalFileName") ?: "",
                        timestamp = (doc.get("timestamp") as? Number)?.toLong() ?: System.currentTimeMillis(),
                        deletedAt = (doc.get("deletedAt") as? Number)?.toLong()
                    )
                } catch (_: Exception) {
                    null
                }
            }.sortedByDescending { it.timestamp }
            val (active, trashed) = allLists.partition { it.deletedAt == null }
            _shoppingLists.value = active
            updateTrashForModule("shopping", trashed.map {
                TrashEntryItem(it.id, "shopping", "Shopping List", it.title, "${it.items.size} items • ${it.status}", it.finalBillAmount.takeIf { v -> v > 0 }, it.deletedAt ?: 0L)
            })
            updatePendingWrites("shopping_lists", countPendingWrites(snapshot), snapshot.metadata.isFromCache)
        }
    }

    // Utility & Solar Meters Listener
    val metersCol = firestore.collection("users").document(uid).collection("utility_meters")
    utilityMetersListener = metersCol.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
        if (error != null) {
            handleFirestoreError(error, OperationType.LIST, metersCol.path)
            return@addSnapshotListener
        }
        if (snapshot != null) {
            val allMeters = snapshot.documents.mapNotNull { doc ->
                try {
                    val prev = (doc.get("previousReading") as? Number)?.toDouble() ?: 0.0
                    val curr = (doc.get("currentReading") as? Number)?.toDouble() ?: 0.0
                    UtilityMeterReading(
                        id = doc.getString("id") ?: doc.id,
                        meterName = doc.getString("meterName") ?: "",
                        meterType = doc.getString("meterType") ?: "Electricity",
                        readingDate = doc.getString("readingDate") ?: "",
                        previousReading = prev,
                        currentReading = curr,
                        unitRate = (doc.get("unitRate") as? Number)?.toDouble() ?: 0.0,
                        fixedCharge = (doc.get("fixedCharge") as? Number)?.toDouble() ?: 0.0,
                        actualBillAmount = (doc.get("actualBillAmount") as? Number)?.toDouble() ?: 0.0,
                        unitsConsumed = (doc.get("unitsConsumed") as? Number)?.toDouble() ?: (curr - prev).coerceAtLeast(0.0),
                        solarPrevImportReading = (doc.get("solarPrevImportReading") as? Number)?.toDouble() ?: 0.0,
                        solarImportReading = (doc.get("solarImportReading") as? Number)?.toDouble() ?: 0.0,
                        solarPrevExportReading = (doc.get("solarPrevExportReading") as? Number)?.toDouble() ?: 0.0,
                        solarExportReading = (doc.get("solarExportReading") as? Number)?.toDouble() ?: 0.0,
                        solarTotalGeneration = (doc.get("solarTotalGeneration") as? Number)?.toDouble() ?: 0.0,
                        solarExportCreditRate = (doc.get("solarExportCreditRate") as? Number)?.toDouble() ?: 0.0,
                        carryForwardCreditUnits = (doc.get("carryForwardCreditUnits") as? Number)?.toDouble() ?: 0.0,
                        useSlabTariff = doc.getBoolean("useSlabTariff") ?: false,
                        tariffSlabs = (doc.get("tariffSlabs") as? List<*>)?.mapNotNull { raw ->
                            val m = raw as? Map<*, *> ?: return@mapNotNull null
                            TariffSlab(
                                uptoUnits = (m["uptoUnits"] as? Number)?.toDouble(),
                                ratePerUnit = (m["ratePerUnit"] as? Number)?.toDouble() ?: 0.0
                            )
                        }.orEmpty(),
                        dutyTaxPercent = (doc.get("dutyTaxPercent") as? Number)?.toDouble() ?: 0.0,
                        reminderEnabled = doc.getBoolean("reminderEnabled") ?: false,
                        reminderDayOfMonth = (doc.get("reminderDayOfMonth") as? Number)?.toInt() ?: 1,
                        notes = doc.getString("notes") ?: "",
                        localImageFileName = doc.getString("localImageFileName") ?: "",
                        cloudUrl = doc.getString("cloudUrl") ?: "",
                        timestamp = (doc.get("timestamp") as? Number)?.toLong() ?: System.currentTimeMillis(),
                        deletedAt = (doc.get("deletedAt") as? Number)?.toLong()
                    )
                } catch (_: Exception) {
                    null
                }
            }.sortedWith(compareByDescending<UtilityMeterReading> { it.readingDate }.thenByDescending { it.timestamp })
            val (active, trashed) = allMeters.partition { it.deletedAt == null }
            _utilityMeters.value = active
            updateTrashForModule("utility", trashed.map {
                TrashEntryItem(it.id, "utility", "Utility Meter", it.meterName, "${it.meterType} • ${it.readingDate}", it.actualBillAmount.takeIf { v -> v > 0 }, it.deletedAt ?: 0L, it.localImageFileName, "utility_meters")
            })
            updatePendingWrites("utility_meters", countPendingWrites(snapshot), snapshot.metadata.isFromCache)
        }
    }

    // Return, Refund & Deposit Watchlist Listener
    val refundCol = firestore.collection("users").document(uid).collection("refund_watchlist")
    refundWatchlistListener = refundCol.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
        if (error != null) {
            handleFirestoreError(error, OperationType.LIST, refundCol.path)
            return@addSnapshotListener
        }
        if (snapshot != null) {
            val allRefunds = snapshot.documents.mapNotNull { doc ->
                try {
                    RefundWatchlistItem(
                        id = doc.getString("id") ?: doc.id,
                        title = doc.getString("title") ?: "",
                        platformOrMerchant = doc.getString("platformOrMerchant") ?: "",
                        refundType = doc.getString("refundType") ?: "Order Return",
                        amount = (doc.get("amount") as? Number)?.toDouble() ?: 0.0,
                        initiatedDate = doc.getString("initiatedDate") ?: "",
                        expectedRefundDate = doc.getString("expectedRefundDate") ?: "",
                        orderOrRefNo = doc.getString("orderOrRefNo") ?: "",
                        targetAccount = doc.getString("targetAccount") ?: "Bank",
                        status = doc.getString("status") ?: "Pending",
                        receivedAmount = (doc.get("receivedAmount") as? Number)?.toDouble() ?: 0.0,
                        receivedDate = doc.getString("receivedDate") ?: "",
                        linkedTransactionId = doc.getString("linkedTransactionId") ?: "",
                        notes = doc.getString("notes") ?: "",
                        localImageFileName = doc.getString("localImageFileName") ?: "",
                        cloudUrl = doc.getString("cloudUrl") ?: "",
                        reminderEnabled = doc.getBoolean("reminderEnabled") ?: true,
                        timestamp = (doc.get("timestamp") as? Number)?.toLong() ?: System.currentTimeMillis(),
                        deletedAt = (doc.get("deletedAt") as? Number)?.toLong()
                    )
                } catch (_: Exception) {
                    null
                }
            }.sortedWith(compareBy<RefundWatchlistItem> { it.status == "Received" }.thenBy { it.expectedRefundDate }.thenByDescending { it.timestamp })
            val (active, trashed) = allRefunds.partition { it.deletedAt == null }
            _refundWatchlist.value = active
            updateTrashForModule("refund", trashed.map {
                TrashEntryItem(it.id, "refund", "Refund", it.title, "${it.refundType} • ${it.status}", it.amount, it.deletedAt ?: 0L, it.localImageFileName, "refund_watchlist")
            })
            updatePendingWrites("refund_watchlist", countPendingWrites(snapshot), snapshot.metadata.isFromCache)
        }
    }

    // Byaj / Interest Ledger Listener
    val byajCol = firestore.collection("users").document(uid).collection("byaj_ledger")
    byajLedgerListener = byajCol.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
        if (error != null) {
            handleFirestoreError(error, OperationType.LIST, byajCol.path)
            return@addSnapshotListener
        }
        if (snapshot != null) {
            val allByaj = snapshot.documents.mapNotNull { doc ->
                try {
                    @Suppress("UNCHECKED_CAST")
                    val rawPayments = doc.get("payments") as? List<Map<String, Any?>> ?: emptyList()
                    val parsedPayments = rawPayments.mapIndexed { idx, m ->
                        ByajPayment(
                            paymentId = (m["paymentId"] as? String)?.ifBlank { "bp_$idx" } ?: "bp_$idx",
                            date = (m["date"] as? String) ?: "",
                            totalAmount = (m["totalAmount"] as? Number)?.toDouble() ?: 0.0,
                            interestPortion = (m["interestPortion"] as? Number)?.toDouble() ?: 0.0,
                            principalPortion = (m["principalPortion"] as? Number)?.toDouble() ?: 0.0,
                            allocationMode = (m["allocationMode"] as? String) ?: "Interest First",
                            note = (m["note"] as? String) ?: "",
                            accountId = (m["accountId"] as? String) ?: "Cash"
                        )
                    }.sortedBy { it.date }
                    ByajEntry(
                        id = doc.getString("id") ?: doc.id,
                        personName = doc.getString("personName") ?: "",
                        phone = doc.getString("phone") ?: "",
                        direction = doc.getString("direction") ?: "GIVEN",
                        principalAmount = (doc.get("principalAmount") as? Number)?.toDouble() ?: 0.0,
                        interestType = doc.getString("interestType") ?: "Simple",
                        compoundingFrequency = doc.getString("compoundingFrequency") ?: "Yearly",
                        rate = (doc.get("rate") as? Number)?.toDouble() ?: 0.0,
                        rateBasis = doc.getString("rateBasis") ?: "Per Month",
                        startDate = doc.getString("startDate") ?: "",
                        dueDate = doc.getString("dueDate") ?: "",
                        notes = doc.getString("notes") ?: "",
                        payments = parsedPayments,
                        reminderEnabled = doc.getBoolean("reminderEnabled") ?: false,
                        timestamp = (doc.get("timestamp") as? Number)?.toLong() ?: System.currentTimeMillis(),
                        deletedAt = (doc.get("deletedAt") as? Number)?.toLong()
                    )
                } catch (_: Exception) {
                    null
                }
            }.sortedByDescending { it.timestamp }
            val (active, trashed) = allByaj.partition { it.deletedAt == null }
            _byajEntries.value = active
            updateTrashForModule("byaj", trashed.map {
                TrashEntryItem(it.id, "byaj", "Byaj Ledger", it.personName, "${it.direction} • ${it.interestType}", it.principalAmount, it.deletedAt ?: 0L)
            })
            updatePendingWrites("byaj_ledger", countPendingWrites(snapshot), snapshot.metadata.isFromCache)
        }
    }

    // Sinking Fund Planner Listener
    val sinkingCol = firestore.collection("users").document(uid).collection("sinking_funds")
    sinkingFundsListener = sinkingCol.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
        if (error != null) {
            handleFirestoreError(error, OperationType.LIST, sinkingCol.path)
            return@addSnapshotListener
        }
        if (snapshot != null) {
            val allFunds = snapshot.documents.mapNotNull { doc ->
                try {
                    SinkingFundItem(
                        id = doc.getString("id") ?: doc.id,
                        title = doc.getString("title") ?: "",
                        category = doc.getString("category") ?: "Other",
                        targetAmount = (doc.get("targetAmount") as? Number)?.toDouble() ?: 0.0,
                        frequency = doc.getString("frequency") ?: "Yearly",
                        nextDueDate = doc.getString("nextDueDate") ?: "",
                        alreadySaved = (doc.get("alreadySaved") as? Number)?.toDouble() ?: 0.0,
                        linkedGoalId = doc.getString("linkedGoalId") ?: "",
                        notes = doc.getString("notes") ?: "",
                        sourceKey = doc.getString("sourceKey") ?: "",
                        timestamp = (doc.get("timestamp") as? Number)?.toLong() ?: System.currentTimeMillis(),
                        deletedAt = (doc.get("deletedAt") as? Number)?.toLong()
                    )
                } catch (_: Exception) {
                    null
                }
            }.sortedWith(compareBy<SinkingFundItem> { it.nextDueDate.ifBlank { "9999-12-31" } }.thenByDescending { it.timestamp })
            val (active, trashed) = allFunds.partition { it.deletedAt == null }
            _sinkingFunds.value = active
            updateTrashForModule("sinking", trashed.map {
                TrashEntryItem(it.id, "sinking", "Sinking Fund", it.title, "${it.frequency} • Due ${it.nextDueDate}", it.targetAmount, it.deletedAt ?: 0L)
            })
            updatePendingWrites("sinking_funds", countPendingWrites(snapshot), snapshot.metadata.isFromCache)
        }
    }

    // Family Medical Bills & Health Claims Listener
    val medicalCol = firestore.collection("users").document(uid).collection("medical_bills")
    medicalBillsListener = medicalCol.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
        if (error != null) {
            handleFirestoreError(error, OperationType.LIST, medicalCol.path)
            return@addSnapshotListener
        }
        if (snapshot != null) {
            val allMedical = snapshot.documents.mapNotNull { doc ->
                try {
                    MedicalBillItem(
                        id = doc.getString("id") ?: doc.id,
                        memberName = doc.getString("memberName") ?: "",
                        billType = doc.getString("billType") ?: "Doctor / OPD",
                        clinicOrHospital = doc.getString("clinicOrHospital") ?: "",
                        visitDate = doc.getString("visitDate") ?: "",
                        totalAmount = (doc.get("totalAmount") as? Number)?.toDouble() ?: 0.0,
                        paymentAccount = doc.getString("paymentAccount") ?: "Bank",
                        notes = doc.getString("notes") ?: "",
                        localFileName = doc.getString("localFileName") ?: "",
                        mimeType = doc.getString("mimeType") ?: "image/jpeg",
                        cloudUrl = doc.getString("cloudUrl") ?: "",
                        hasInsuranceClaim = doc.getBoolean("hasInsuranceClaim") ?: false,
                        insurerName = doc.getString("insurerName") ?: "",
                        policyRefNo = doc.getString("policyRefNo") ?: "",
                        claimId = doc.getString("claimId") ?: "",
                        claimStatus = doc.getString("claimStatus") ?: "Draft",
                        claimedAmount = (doc.get("claimedAmount") as? Number)?.toDouble() ?: 0.0,
                        settledAmount = (doc.get("settledAmount") as? Number)?.toDouble() ?: 0.0,
                        settlementDate = doc.getString("settlementDate") ?: "",
                        followUpDate = doc.getString("followUpDate") ?: "",
                        reminderEnabled = doc.getBoolean("reminderEnabled") ?: false,
                        linkedTransactionId = doc.getString("linkedTransactionId") ?: "",
                        timestamp = (doc.get("timestamp") as? Number)?.toLong() ?: System.currentTimeMillis(),
                        deletedAt = (doc.get("deletedAt") as? Number)?.toLong()
                    )
                } catch (_: Exception) {
                    null
                }
            }.sortedWith(compareByDescending<MedicalBillItem> { it.visitDate }.thenByDescending { it.timestamp })
            val (active, trashed) = allMedical.partition { it.deletedAt == null }
            _medicalBills.value = active
            updateTrashForModule("medical", trashed.map {
                TrashEntryItem(it.id, "medical", "Medical Bill", it.memberName.ifBlank { it.billType }, "${it.billType} • ${it.visitDate}", it.totalAmount, it.deletedAt ?: 0L, it.localFileName, "medical_bills")
            })
            updatePendingWrites("medical_bills", countPendingWrites(snapshot), snapshot.metadata.isFromCache)
        }
    }

    // Vehicle Maintenance Logs Listener
    val maintCol = firestore.collection("users").document(uid).collection("vehicle_maintenance")
    vehicleMaintenanceListener = maintCol.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
        if (error != null) {
            handleFirestoreError(error, OperationType.LIST, maintCol.path)
            return@addSnapshotListener
        }
        if (snapshot != null) {
            _vehicleMaintenanceLogs.value = snapshot.documents.mapNotNull { doc ->
                try {
                    VehicleMaintenanceLog(
                        id = doc.getString("id") ?: doc.id,
                        vehicleName = doc.getString("vehicleName") ?: "My Vehicle",
                        date = doc.getString("date") ?: "",
                        type = doc.getString("type") ?: "Service",
                        cost = (doc.get("cost") as? Number)?.toDouble() ?: 0.0,
                        odometerKm = (doc.get("odometerKm") as? Number)?.toDouble() ?: 0.0,
                        garage = doc.getString("garage") ?: "",
                        notes = doc.getString("notes") ?: "",
                        localFileName = doc.getString("localFileName") ?: "",
                        mimeType = doc.getString("mimeType") ?: "image/jpeg",
                        cloudUrl = doc.getString("cloudUrl") ?: "",
                        linkedTxId = doc.getString("linkedTxId") ?: "",
                        timestamp = (doc.get("timestamp") as? Number)?.toLong() ?: System.currentTimeMillis()
                    )
                } catch (_: Exception) {
                    null
                }
            }.sortedWith(compareByDescending<VehicleMaintenanceLog> { it.date }.thenByDescending { it.timestamp })
            updatePendingWrites("vehicle_maintenance", countPendingWrites(snapshot), snapshot.metadata.isFromCache)
        }
    }
}

fun FirestoreSyncManager.stopV43Listeners() {
    tripWalletsListener?.remove()
    tripWalletsListener = null
    shoppingListsListener?.remove()
    shoppingListsListener = null
    utilityMetersListener?.remove()
    utilityMetersListener = null
    refundWatchlistListener?.remove()
    refundWatchlistListener = null
    byajLedgerListener?.remove()
    byajLedgerListener = null
    sinkingFundsListener?.remove()
    sinkingFundsListener = null
    medicalBillsListener?.remove()
    medicalBillsListener = null
    vehicleMaintenanceListener?.remove()
    vehicleMaintenanceListener = null
}

fun FirestoreSyncManager.uploadTripWallet(trip: TripWalletEntity) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val docRef = firestore.collection("users").document(uid).collection("trip_wallets").document(trip.id)
    val payload = hashMapOf<String, Any>(
        "id" to trip.id,
        "userId" to uid,
        "title" to trip.title.trim().take(120),
        "startDate" to trip.startDate,
        "endDate" to trip.endDate,
        "budget" to trip.budget.coerceAtLeast(0.0),
        "peopleCount" to trip.peopleCount.coerceAtLeast(1),
        "notes" to trip.notes.take(600),
        "status" to if (trip.status.equals("Completed", ignoreCase = true)) "Completed" else "Active",
        "members" to trip.members.map { it.trim().take(60) }.filter { it.isNotBlank() }.distinct().take(40),
        "timestamp" to trip.timestamp,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
    trip.deletedAt?.let { payload["deletedAt"] = it }
    docRef.set(payload)
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e -> handleFirestoreError(e, OperationType.WRITE, docRef.path) }
}

/**
 * Deletes a Trip Wallet and safely clears `tripId` tags on any tagged transactions
 * without deleting the underlying transactions.
 */
fun FirestoreSyncManager.deleteTripWalletFromCloud(tripId: String) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val docRef = firestore.collection("users").document(uid).collection("trip_wallets").document(tripId)
    docRef.delete()
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e -> handleFirestoreError(e, OperationType.DELETE, docRef.path) }

    val taggedTxs = transactions.value.filter { it.tripId == tripId }
    taggedTxs.forEach { tx ->
        firestore.collection("users").document(uid)
            .collection("transactions").document(tx.id)
            .set(mapOf("tripId" to null, "updatedAt" to FieldValue.serverTimestamp()), SetOptions.merge())
    }
}

fun FirestoreSyncManager.uploadShoppingList(list: ShoppingListEntity) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val docRef = firestore.collection("users").document(uid).collection("shopping_lists").document(list.id)
    val itemMaps = list.items.map { item ->
        hashMapOf<String, Any>(
            "id" to item.id,
            "name" to item.name.trim(),
            "qty" to item.qty.coerceAtLeast(0.0),
            "unit" to item.unit.ifBlank { "pcs" },
            "estimatedRate" to item.estimatedRate.coerceAtLeast(0.0),
            "isChecked" to item.isChecked
        )
    }
    val payload = hashMapOf<String, Any>(
        "id" to list.id,
        "userId" to uid,
        "title" to list.title.trim().take(120),
        "monthTag" to list.monthTag,
        "items" to itemMaps,
        "status" to if (list.status.equals("Completed", ignoreCase = true)) "Completed" else "Active",
        "finalBillAmount" to list.finalBillAmount.coerceAtLeast(0.0),
        "expenseTransactionId" to list.expenseTransactionId,
        "receiptLocalFileName" to list.receiptLocalFileName,
        "timestamp" to list.timestamp,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
    list.deletedAt?.let { payload["deletedAt"] = it }
    docRef.set(payload)
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e -> handleFirestoreError(e, OperationType.WRITE, docRef.path) }
}

fun FirestoreSyncManager.deleteShoppingListFromCloud(id: String) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val docRef = firestore.collection("users").document(uid).collection("shopping_lists").document(id)
    docRef.delete()
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e -> handleFirestoreError(e, OperationType.DELETE, docRef.path) }
}

fun FirestoreSyncManager.uploadUtilityMeter(reading: UtilityMeterReading) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val docRef = firestore.collection("users").document(uid).collection("utility_meters").document(reading.id)
    val safeType = when (reading.meterType) {
        "Water", "Gas", "Solar" -> reading.meterType
        else -> "Electricity"
    }
    val payload = hashMapOf<String, Any>(
        "id" to reading.id,
        "userId" to uid,
        "meterName" to reading.meterName.trim().take(100),
        "meterType" to safeType,
        "readingDate" to reading.readingDate,
        "previousReading" to reading.previousReading.coerceAtLeast(0.0),
        "currentReading" to reading.currentReading.coerceAtLeast(0.0),
        "unitRate" to reading.unitRate.coerceAtLeast(0.0),
        "fixedCharge" to reading.fixedCharge.coerceAtLeast(0.0),
        "actualBillAmount" to reading.actualBillAmount.coerceAtLeast(0.0),
        "unitsConsumed" to (reading.currentReading - reading.previousReading).coerceAtLeast(0.0),
        "solarPrevImportReading" to reading.solarPrevImportReading.coerceAtLeast(0.0),
        "solarImportReading" to reading.solarImportReading.coerceAtLeast(0.0),
        "solarPrevExportReading" to reading.solarPrevExportReading.coerceAtLeast(0.0),
        "solarExportReading" to reading.solarExportReading.coerceAtLeast(0.0),
        "solarTotalGeneration" to reading.solarTotalGeneration.coerceAtLeast(0.0),
        "solarExportCreditRate" to reading.solarExportCreditRate.coerceAtLeast(0.0),
        "carryForwardCreditUnits" to reading.carryForwardCreditUnits.coerceAtLeast(0.0),
        "useSlabTariff" to reading.useSlabTariff,
        "tariffSlabs" to reading.tariffSlabs.take(20).map { s ->
            hashMapOf<String, Any?>(
                "uptoUnits" to s.uptoUnits,
                "ratePerUnit" to s.ratePerUnit.coerceAtLeast(0.0)
            )
        },
        "dutyTaxPercent" to reading.dutyTaxPercent.coerceIn(0.0, 100.0),
        "reminderEnabled" to reading.reminderEnabled,
        "reminderDayOfMonth" to reading.reminderDayOfMonth.coerceIn(1, 28),
        "notes" to reading.notes.take(600),
        "localImageFileName" to reading.localImageFileName,
        "cloudUrl" to reading.cloudUrl,
        "timestamp" to reading.timestamp,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
    reading.deletedAt?.let { payload["deletedAt"] = it }
    docRef.set(payload)
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e -> handleFirestoreError(e, OperationType.WRITE, docRef.path) }
}

fun FirestoreSyncManager.deleteUtilityMeterFromCloud(id: String) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val docRef = firestore.collection("users").document(uid).collection("utility_meters").document(id)
    docRef.delete()
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e -> handleFirestoreError(e, OperationType.DELETE, docRef.path) }
}

fun FirestoreSyncManager.uploadRefundWatchlistItem(item: RefundWatchlistItem) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val docRef = firestore.collection("users").document(uid).collection("refund_watchlist").document(item.id)
    val safeType = when (item.refundType) {
        "Ticket Cancel", "Security Deposit", "Other Refund" -> item.refundType
        else -> "Order Return"
    }
    val safeStatus = when (item.status) {
        "Received", "Disputed / Rejected" -> item.status
        else -> "Pending"
    }
    val payload = hashMapOf<String, Any>(
        "id" to item.id,
        "userId" to uid,
        "title" to item.title.trim().take(140),
        "platformOrMerchant" to item.platformOrMerchant.trim().take(120),
        "refundType" to safeType,
        "amount" to item.amount.coerceAtLeast(0.0),
        "initiatedDate" to item.initiatedDate.take(20),
        "expectedRefundDate" to item.expectedRefundDate.take(20),
        "orderOrRefNo" to item.orderOrRefNo.trim().take(100),
        "targetAccount" to item.targetAccount.ifBlank { "Bank" }.take(60),
        "status" to safeStatus,
        "receivedAmount" to item.receivedAmount.coerceAtLeast(0.0),
        "receivedDate" to item.receivedDate.take(20),
        "linkedTransactionId" to item.linkedTransactionId.take(128),
        "notes" to item.notes.take(600),
        "localImageFileName" to item.localImageFileName.take(160),
        "cloudUrl" to item.cloudUrl.take(800),
        "reminderEnabled" to item.reminderEnabled,
        "timestamp" to item.timestamp,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
    item.deletedAt?.let { payload["deletedAt"] = it }
    docRef.set(payload)
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e -> handleFirestoreError(e, OperationType.WRITE, docRef.path) }
}

fun FirestoreSyncManager.deleteRefundWatchlistItemFromCloud(id: String) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val docRef = firestore.collection("users").document(uid).collection("refund_watchlist").document(id)
    docRef.delete()
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e -> handleFirestoreError(e, OperationType.DELETE, docRef.path) }
}

fun FirestoreSyncManager.uploadByajEntry(entry: ByajEntry) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val docRef = firestore.collection("users").document(uid).collection("byaj_ledger").document(entry.id)
    val paymentMaps = entry.payments.map { p ->
        hashMapOf<String, Any>(
            "paymentId" to p.paymentId,
            "date" to p.date,
            "totalAmount" to p.totalAmount.coerceAtLeast(0.0),
            "interestPortion" to p.interestPortion.coerceAtLeast(0.0),
            "principalPortion" to p.principalPortion.coerceAtLeast(0.0),
            "allocationMode" to p.allocationMode.ifBlank { "Interest First" },
            "note" to p.note.take(200),
            "accountId" to p.accountId.ifBlank { "Cash" }
        )
    }
    val payload = hashMapOf<String, Any>(
        "id" to entry.id,
        "userId" to uid,
        "personName" to entry.personName.trim().take(120),
        "phone" to entry.phone.trim().take(30),
        "direction" to if (entry.direction.equals("TAKEN", ignoreCase = true)) "TAKEN" else "GIVEN",
        "principalAmount" to entry.principalAmount.coerceAtLeast(0.0),
        "interestType" to if (entry.interestType.equals("Compound", ignoreCase = true)) "Compound" else "Simple",
        "compoundingFrequency" to entry.compoundingFrequency.ifBlank { "Yearly" },
        "rate" to entry.rate.coerceIn(0.0, 500.0),
        "rateBasis" to if (entry.rateBasis.equals("Per Annum", ignoreCase = true)) "Per Annum" else "Per Month",
        "startDate" to entry.startDate.take(20),
        "dueDate" to entry.dueDate.take(20),
        "notes" to entry.notes.take(600),
        "payments" to paymentMaps,
        "reminderEnabled" to entry.reminderEnabled,
        "timestamp" to entry.timestamp,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
    entry.deletedAt?.let { payload["deletedAt"] = it }
    docRef.set(payload)
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e -> handleFirestoreError(e, OperationType.WRITE, docRef.path) }
}

fun FirestoreSyncManager.deleteByajEntryFromCloud(id: String) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val docRef = firestore.collection("users").document(uid).collection("byaj_ledger").document(id)
    docRef.delete()
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e -> handleFirestoreError(e, OperationType.DELETE, docRef.path) }
}

fun FirestoreSyncManager.uploadSinkingFund(item: SinkingFundItem) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val docRef = firestore.collection("users").document(uid).collection("sinking_funds").document(item.id)
    val safeFreq = when (item.frequency) {
        "Half-Yearly", "Quarterly" -> item.frequency
        else -> "Yearly"
    }
    val payload = hashMapOf<String, Any>(
        "id" to item.id,
        "userId" to uid,
        "title" to item.title.trim().take(140),
        "category" to item.category.trim().ifBlank { "Other" }.take(60),
        "targetAmount" to item.targetAmount.coerceAtLeast(0.0),
        "frequency" to safeFreq,
        "nextDueDate" to item.nextDueDate.take(20),
        "alreadySaved" to item.alreadySaved.coerceAtLeast(0.0),
        "linkedGoalId" to item.linkedGoalId.take(128),
        "notes" to item.notes.take(600),
        "sourceKey" to item.sourceKey.take(160),
        "timestamp" to item.timestamp,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
    item.deletedAt?.let { payload["deletedAt"] = it }
    docRef.set(payload)
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e -> handleFirestoreError(e, OperationType.WRITE, docRef.path) }
}

fun FirestoreSyncManager.deleteSinkingFundFromCloud(id: String) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val docRef = firestore.collection("users").document(uid).collection("sinking_funds").document(id)
    docRef.delete()
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e -> handleFirestoreError(e, OperationType.DELETE, docRef.path) }
}

fun FirestoreSyncManager.uploadMedicalBill(item: MedicalBillItem) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val docRef = firestore.collection("users").document(uid).collection("medical_bills").document(item.id)
    val safeType = when (item.billType) {
        "Pharmacy / Medicine", "Lab / Scan", "Hospitalization", "Dental / Eye" -> item.billType
        else -> "Doctor / OPD"
    }
    val safeStatus = when (item.claimStatus) {
        "Submitted", "In Review", "Query Raised", "Settled", "Rejected" -> item.claimStatus
        else -> "Draft"
    }
    val payload = hashMapOf<String, Any>(
        "id" to item.id,
        "userId" to uid,
        "memberName" to item.memberName.trim().take(100),
        "billType" to safeType,
        "clinicOrHospital" to item.clinicOrHospital.trim().take(140),
        "visitDate" to item.visitDate.take(20),
        "totalAmount" to item.totalAmount.coerceAtLeast(0.0),
        "paymentAccount" to item.paymentAccount.ifBlank { "Bank" }.take(60),
        "notes" to item.notes.take(600),
        "localFileName" to item.localFileName.take(180),
        "mimeType" to item.mimeType.ifBlank { "image/jpeg" }.take(80),
        "cloudUrl" to item.cloudUrl.take(800),
        "hasInsuranceClaim" to item.hasInsuranceClaim,
        "insurerName" to item.insurerName.trim().take(120),
        "policyRefNo" to item.policyRefNo.trim().take(80),
        "claimId" to item.claimId.trim().take(100),
        "claimStatus" to safeStatus,
        "claimedAmount" to item.claimedAmount.coerceAtLeast(0.0),
        "settledAmount" to item.settledAmount.coerceAtLeast(0.0),
        "settlementDate" to item.settlementDate.take(20),
        "followUpDate" to item.followUpDate.take(20),
        "reminderEnabled" to item.reminderEnabled,
        "linkedTransactionId" to item.linkedTransactionId.take(128),
        "timestamp" to item.timestamp,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
    item.deletedAt?.let { payload["deletedAt"] = it }
    docRef.set(payload)
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e -> handleFirestoreError(e, OperationType.WRITE, docRef.path) }
}

fun FirestoreSyncManager.deleteMedicalBillFromCloud(id: String) {
    val firestore = db ?: return
    val uid = auth?.currentUser?.uid ?: return
    val docRef = firestore.collection("users").document(uid).collection("medical_bills").document(id)
    docRef.delete()
        .addOnSuccessListener { markCloudSyncedNow() }
        .addOnFailureListener { e -> handleFirestoreError(e, OperationType.DELETE, docRef.path) }
}


