package com.rahuldevmurari.expensepro.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rahuldevmurari.expensepro.R
import com.rahuldevmurari.expensepro.data.model.SubscriptionEntity
import com.rahuldevmurari.expensepro.ui.viewmodel.ExpenseViewModel
import com.rahuldevmurari.expensepro.util.MoneyAndDateUtils
import kotlinx.coroutines.delay

private enum class SearchModule(val labelRes: Int, val color: Color) {
    ALL(R.string.gs_filter_all, Color(0xFF2563EB)),
    TRANSACTIONS(R.string.gs_filter_transactions, Color(0xFFEF4444)),
    UDHAAR(R.string.gs_filter_udhaar, Color(0xFF10B981)),
    SUBSCRIPTIONS(R.string.gs_filter_subscriptions, Color(0xFF8B5CF6)),
    INVESTMENTS(R.string.gs_filter_investments, Color(0xFF0EA5E9)),
    WARRANTY(R.string.gs_filter_warranty, Color(0xFFF59E0B)),
    CARDS(R.string.gs_filter_cards, Color(0xFFEC4899)),
    VEHICLE(R.string.gs_filter_vehicle, Color(0xFF14B8A6)),
    FUEL(R.string.gs_filter_fuel, Color(0xFFF97316)),
    GULLAK(R.string.gs_filter_gullak, Color(0xFFD97706)),
    TRIPS(R.string.gs_filter_trips, Color(0xFF0EA5E9)),
    SHOPPING(R.string.gs_filter_shopping, Color(0xFF10B981)),
    METERS(R.string.gs_filter_meters, Color(0xFF6366F1)),
    REFUNDS(R.string.gs_filter_refunds, Color(0xFFF59E0B)),
    BYAJ(R.string.gs_filter_byaj, Color(0xFF7C3AED)),
    SINKING(R.string.gs_filter_sinking, Color(0xFF0F766E)),
    MEDICAL(R.string.gs_filter_medical, Color(0xFFBE123C)),
    LOANS(R.string.gs_filter_loans, Color(0xFF2563EB)),
    UPCOMING(R.string.gs_filter_upcoming, Color(0xFF10B981))
}

private data class GlobalSearchResult(
    val key: String,
    val module: SearchModule,
    val title: String,
    val subtitle: String,
    val trailingText: String = "",
    val trailingColor: Color? = null,
    val icon: ImageVector,
    val subscription: SubscriptionEntity? = null,
    val onClick: () -> Unit
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlobalSearchSheet(
    viewModel: ExpenseViewModel,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    var query by remember { mutableStateOf("") }
    var selectedModule by remember { mutableStateOf(SearchModule.ALL) }

    val transactions by viewModel.transactions.collectAsState()
    val udhaarList by viewModel.udhaarList.collectAsState()
    val subscriptions by viewModel.subscriptions.collectAsState()
    val investments by viewModel.investments.collectAsState()
    val warrantyItems by viewModel.warrantyItems.collectAsState()
    val creditCardBills by viewModel.creditCardBills.collectAsState()
    val vehicleDocs by viewModel.vehicleDocs.collectAsState()
    val fuelLogs by viewModel.fuelLogs.collectAsState()
    val savingsGoals by viewModel.savingsGoals.collectAsState()
    val tripWallets by viewModel.tripWallets.collectAsState()
    val shoppingLists by viewModel.shoppingLists.collectAsState()
    val utilityMeters by viewModel.utilityMeters.collectAsState()
    val refundWatchlist by viewModel.refundWatchlist.collectAsState()
    val byajEntries by viewModel.byajEntries.collectAsState()
    val sinkingFunds by viewModel.sinkingFunds.collectAsState()
    val medicalBills by viewModel.medicalBills.collectAsState()
    val loans by viewModel.loans.collectAsState()
    val upcoming by viewModel.upcoming.collectAsState()

    LaunchedEffect(Unit) {
        delay(120L)
        runCatching { focusRequester.requestFocus() }
    }

    var debouncedQuery by remember { mutableStateOf("") }
    LaunchedEffect(query) {
        val trimmed = query.trim().lowercase()
        if (trimmed.isEmpty()) {
            debouncedQuery = ""
        } else {
            delay(200L)
            debouncedQuery = trimmed
        }
    }
    val normalizedQuery = debouncedQuery

    val allResults by produceState(
        initialValue = emptyList<GlobalSearchResult>(),
        normalizedQuery,
        transactions,
        udhaarList,
        subscriptions,
        investments,
        warrantyItems,
        creditCardBills,
        vehicleDocs,
        fuelLogs,
        savingsGoals,
        tripWallets,
        shoppingLists,
        utilityMeters,
        refundWatchlist,
        byajEntries,
        sinkingFunds,
        medicalBills,
        loans,
        upcoming
    ) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
        if (normalizedQuery.isEmpty()) {
            emptyList()
        } else {
            val out = mutableListOf<GlobalSearchResult>()

            fun matches(vararg parts: String?): Boolean =
                parts.any { !it.isNullOrBlank() && it.lowercase().contains(normalizedQuery) }

            // 1. Transactions (sorted newest date first)
            MoneyAndDateUtils.sortTransactionsDescending(transactions).forEach { tx ->
                val amountStr = MoneyAndDateUtils.formatEditableDecimal(tx.amount)
                if (matches(tx.note, tx.category, tx.subcategory.orEmpty(), tx.account, tx.tags, tx.location, tx.remarks, tx.date, tx.type, amountStr)) {
                    val isIncome = tx.type.equals("Income", ignoreCase = true)
                    val isTransfer = tx.type.equals("Transfer", ignoreCase = true)
                    out.add(
                        GlobalSearchResult(
                            key = "tx_${tx.id}",
                            module = SearchModule.TRANSACTIONS,
                            title = tx.note.ifBlank { tx.category },
                            subtitle = "${tx.category} • ${tx.account} • ${tx.date}",
                            trailingText = "${if (isIncome) "+" else if (isTransfer) "" else "-"}${formatInr(tx.amount)}",
                            trailingColor = when {
                                isIncome -> Color(0xFF10B981)
                                isTransfer -> Color(0xFF3B82F6)
                                else -> Color(0xFFEF4444)
                            },
                            icon = if (isIncome) Icons.Default.ArrowDownward else if (isTransfer) Icons.Default.SwapHoriz else Icons.Default.ReceiptLong,
                            onClick = {
                                onDismiss()
                                viewModel.openAddTransactionSheet(tx)
                            }
                        )
                    )
                }
            }

            // 2. Udhaar
            udhaarList.forEach { entry ->
                val amountStr = MoneyAndDateUtils.formatEditableDecimal(entry.amount)
                if (matches(entry.personName, entry.phone, entry.note, entry.date, entry.type, amountStr)) {
                    val isGave = entry.type.equals("GAVE", ignoreCase = true)
                    val statusTag = if (entry.isSettled) "Settled" else if (isGave) "To Get" else "To Pay"
                    out.add(
                        GlobalSearchResult(
                            key = "udhaar_${entry.id}",
                            module = SearchModule.UDHAAR,
                            title = entry.personName,
                            subtitle = "$statusTag • ${entry.date}${if (entry.note.isNotBlank()) " • ${entry.note}" else ""}",
                            trailingText = formatInr(if (entry.isSettled) entry.amount else entry.remainingAmount),
                            trailingColor = if (entry.isSettled) Color(0xFF64748B) else if (isGave) Color(0xFF10B981) else Color(0xFFEF4444),
                            icon = Icons.Default.Handshake,
                            onClick = {
                                onDismiss()
                                viewModel.navigateTo("udhaar")
                            }
                        )
                    )
                }
            }

            // 3. Subscriptions
            subscriptions.forEach { sub ->
                val amountStr = MoneyAndDateUtils.formatEditableDecimal(sub.amount)
                if (matches(sub.name, sub.planName, sub.category, sub.notes, sub.paymentAccount, sub.endDate, sub.cycleLabel, amountStr)) {
                    out.add(
                        GlobalSearchResult(
                            key = "sub_${sub.id}",
                            module = SearchModule.SUBSCRIPTIONS,
                            title = sub.name,
                            subtitle = "${sub.cycleLabel}${if (sub.planName.isNotBlank()) " • ${sub.planName}" else ""} • Due ${sub.endDate}",
                            trailingText = formatInr(sub.amount),
                            trailingColor = Color(0xFF8B5CF6),
                            icon = Icons.Default.Subscriptions,
                            subscription = sub,
                            onClick = {
                                onDismiss()
                                viewModel.navigateTo("subscriptions")
                                viewModel.openSubDialog(true, sub)
                            }
                        )
                    )
                }
            }

            // 4. Investments
            investments.forEach { inv ->
                val amountStr = MoneyAndDateUtils.formatEditableDecimal(inv.principalAmount)
                if (matches(inv.name, inv.type, inv.policyOrFolioNo, inv.notes, inv.frequency, inv.maturityDate, amountStr)) {
                    out.add(
                        GlobalSearchResult(
                            key = "inv_${inv.id}",
                            module = SearchModule.INVESTMENTS,
                            title = inv.name,
                            subtitle = "${inv.type} • ${inv.frequency} • Matures ${inv.maturityDate}",
                            trailingText = formatInr(inv.manualCurrentValue ?: inv.principalAmount),
                            trailingColor = Color(0xFF0EA5E9),
                            icon = Icons.Default.TrendingUp,
                            onClick = {
                                onDismiss()
                                viewModel.navigateTo("investments")
                            }
                        )
                    )
                }
            }

            // 5. Warranty Vault
            warrantyItems.forEach { item ->
                val priceStr = MoneyAndDateUtils.formatEditableDecimal(item.purchasePrice)
                if (matches(item.productName, item.category, item.brandOrStore, item.serialNumber, item.notes, item.expiryDate, priceStr)) {
                    out.add(
                        GlobalSearchResult(
                            key = "war_${item.id}",
                            module = SearchModule.WARRANTY,
                            title = item.productName,
                            subtitle = "${item.category}${if (item.brandOrStore.isNotBlank()) " • ${item.brandOrStore}" else ""} • Exp ${item.expiryDate}",
                            trailingText = if (item.purchasePrice > 0) formatInr(item.purchasePrice) else "",
                            trailingColor = Color(0xFFF59E0B),
                            icon = Icons.Default.VerifiedUser,
                            onClick = {
                                onDismiss()
                                viewModel.openWarrantyFromNotification(item.id)
                            }
                        )
                    )
                }
            }

            // 6. Credit Card Bills
            creditCardBills.forEach { bill ->
                val amountStr = MoneyAndDateUtils.formatEditableDecimal(bill.billAmount)
                if (matches(bill.cardName, bill.last4Digits, bill.notes, bill.dueDate, amountStr)) {
                    out.add(
                        GlobalSearchResult(
                            key = "cc_${bill.id}",
                            module = SearchModule.CARDS,
                            title = bill.cardName + if (bill.last4Digits.isNotBlank()) " ••${bill.last4Digits}" else "",
                            subtitle = "Due ${bill.dueDate}${if (bill.notes.isNotBlank()) " • ${bill.notes}" else ""}",
                            trailingText = formatInr(bill.billAmount),
                            trailingColor = Color(0xFFEC4899),
                            icon = Icons.Default.CreditCard,
                            onClick = {
                                onDismiss()
                                viewModel.navigateTo("credit_card_bills")
                            }
                        )
                    )
                }
            }

            // 7. Vehicle Docs
            vehicleDocs.forEach { doc ->
                if (matches(doc.title, doc.docType, doc.vehicleOrDocNumber, doc.providerOrGarage, doc.notes, doc.expiryDate)) {
                    out.add(
                        GlobalSearchResult(
                            key = "vdoc_${doc.id}",
                            module = SearchModule.VEHICLE,
                            title = doc.title,
                            subtitle = "${doc.docType}${if (doc.vehicleOrDocNumber.isNotBlank()) " • ${doc.vehicleOrDocNumber}" else ""} • Exp ${doc.expiryDate}",
                            icon = Icons.Default.DirectionsCar,
                            onClick = {
                                onDismiss()
                                viewModel.navigateTo("vehicle_docs")
                            }
                        )
                    )
                }
            }

            // 8. Fuel & Mileage Logs
            fuelLogs.forEach { log ->
                val amountStr = MoneyAndDateUtils.formatEditableDecimal(log.amount)
                if (matches(log.vehicleName, log.fuelType, log.date, amountStr, log.odometerKm.toString())) {
                    out.add(
                        GlobalSearchResult(
                            key = "fuel_${log.id}",
                            module = SearchModule.FUEL,
                            title = "${log.vehicleName} (${log.fuelType})",
                            subtitle = "${log.date} • ${log.fuelQuantity} ${log.unit} • ${log.odometerKm.toInt()} km",
                            trailingText = formatInr(log.amount),
                            trailingColor = Color(0xFFF97316),
                            icon = Icons.Default.LocalGasStation,
                            onClick = {
                                onDismiss()
                                viewModel.navigateTo("fuel_mileage")
                            }
                        )
                    )
                }
            }

            // 9. Savings Gullak Goals
            savingsGoals.forEach { goal ->
                val targetStr = MoneyAndDateUtils.formatEditableDecimal(goal.targetAmount)
                if (matches(goal.title, goal.deadline, goal.planFrequency, targetStr)) {
                    out.add(
                        GlobalSearchResult(
                            key = "goal_${goal.id}",
                            module = SearchModule.GULLAK,
                            title = "${goal.emoji} ${goal.title}",
                            subtitle = "Saved ${formatInr(goal.savedAmount)} / ${formatInr(goal.targetAmount)}",
                            trailingText = "${((goal.savedAmount / goal.targetAmount.coerceAtLeast(1.0)) * 100).toInt().coerceIn(0, 100)}%",
                            trailingColor = Color(0xFFD97706),
                            icon = Icons.Default.Savings,
                            onClick = {
                                onDismiss()
                                viewModel.navigateTo("goals")
                            }
                        )
                    )
                }
            }

            // 10. Trip / Event Wallets
            tripWallets.forEach { trip ->
                val budgetStr = MoneyAndDateUtils.formatEditableDecimal(trip.budget)
                if (matches(trip.title, trip.notes, trip.status, trip.startDate, trip.endDate, budgetStr)) {
                    out.add(
                        GlobalSearchResult(
                            key = "trip_${trip.id}",
                            module = SearchModule.TRIPS,
                            title = trip.title,
                            subtitle = "${trip.status} • ${trip.startDate}${if (trip.endDate.isNotBlank()) " → ${trip.endDate}" else ""}",
                            trailingText = if (trip.budget > 0.0) formatInr(trip.budget) else "",
                            trailingColor = Color(0xFF0EA5E9),
                            icon = Icons.Default.Luggage,
                            onClick = {
                                onDismiss()
                                viewModel.navigateTo("trip_wallet")
                            }
                        )
                    )
                }
            }

            // 11. Kirana & Shopping Lists
            shoppingLists.forEach { list ->
                val itemNames = list.items.joinToString(" ") { it.name }
                if (matches(list.title, list.monthTag, list.status, itemNames)) {
                    out.add(
                        GlobalSearchResult(
                            key = "shop_${list.id}",
                            module = SearchModule.SHOPPING,
                            title = list.title,
                            subtitle = "${list.checkedCount}/${list.items.size} items • ${list.status}",
                            trailingText = formatInr(if (list.finalBillAmount > 0.0) list.finalBillAmount else list.estimatedTotal),
                            trailingColor = Color(0xFF10B981),
                            icon = Icons.Default.ShoppingCart,
                            onClick = {
                                onDismiss()
                                viewModel.navigateTo("shopping_lists")
                            }
                        )
                    )
                }
            }

            // 12. Utility & Solar Meters
            utilityMeters.forEach { meter ->
                if (matches(meter.meterName, meter.meterType, meter.readingDate, meter.notes)) {
                    out.add(
                        GlobalSearchResult(
                            key = "meter_${meter.id}",
                            module = SearchModule.METERS,
                            title = "${meter.meterName} (${meter.meterType})",
                            subtitle = "${meter.readingDate} • ${if (meter.isSolar) "Net ${meter.solarNetUnits}" else "${meter.unitsConsumed} units"}",
                            trailingText = formatInr(if (meter.actualBillAmount > 0.0) meter.actualBillAmount else meter.estimatedBillAmount),
                            trailingColor = Color(0xFF6366F1),
                            icon = Icons.Default.ElectricMeter,
                            onClick = {
                                onDismiss()
                                viewModel.navigateTo("utility_meters")
                            }
                        )
                    )
                }
            }

            // 13. Refund & Deposit Watchlist
            refundWatchlist.forEach { item ->
                val amtStr = MoneyAndDateUtils.formatEditableDecimal(item.amount)
                if (matches(item.title, item.platformOrMerchant, item.refundType, item.orderOrRefNo, item.status, item.notes, amtStr)) {
                    out.add(
                        GlobalSearchResult(
                            key = "ref_${item.id}",
                            module = SearchModule.REFUNDS,
                            title = item.title,
                            subtitle = "${item.status} • ${item.platformOrMerchant.ifBlank { item.refundType }}",
                            trailingText = formatInr(item.amount),
                            trailingColor = Color(0xFFF59E0B),
                            icon = Icons.Default.AssignmentReturn,
                            onClick = {
                                onDismiss()
                                viewModel.navigateTo("refund_watchlist")
                            }
                        )
                    )
                }
            }

            // 14. Byaj / Interest Ledger
            byajEntries.forEach { entry ->
                val principalStr = MoneyAndDateUtils.formatEditableDecimal(entry.principalAmount)
                if (matches(entry.personName, entry.phone, entry.direction, entry.interestType, entry.notes, principalStr)) {
                    out.add(
                        GlobalSearchResult(
                            key = "byaj_${entry.id}",
                            module = SearchModule.BYAJ,
                            title = entry.personName,
                            subtitle = "${entry.direction} • ${entry.interestType} ${entry.rate}% (${entry.rateBasis})",
                            trailingText = formatInr(entry.principalAmount),
                            trailingColor = Color(0xFF7C3AED),
                            icon = Icons.Default.Percent,
                            onClick = {
                                onDismiss()
                                viewModel.navigateTo("byaj_ledger")
                            }
                        )
                    )
                }
            }

            // 15. Sinking Fund Planner
            sinkingFunds.forEach { sf ->
                val amtStr = MoneyAndDateUtils.formatEditableDecimal(sf.targetAmount)
                if (matches(sf.title, sf.category, sf.frequency, sf.notes, sf.nextDueDate, amtStr)) {
                    out.add(
                        GlobalSearchResult(
                            key = "sf_${sf.id}",
                            module = SearchModule.SINKING,
                            title = sf.title,
                            subtitle = "${sf.category} • ${sf.frequency} • ${sf.nextDueDate}",
                            trailingText = formatInr(sf.targetAmount),
                            trailingColor = Color(0xFF0F766E),
                            icon = Icons.Default.Savings,
                            onClick = {
                                onDismiss()
                                viewModel.navigateTo("sinking_funds")
                            }
                        )
                    )
                }
            }

            // 16. Family Medical Bills & Health Claims
            medicalBills.forEach { bill ->
                val amtStr = MoneyAndDateUtils.formatEditableDecimal(bill.totalAmount)
                if (matches(bill.memberName, bill.billType, bill.clinicOrHospital, bill.insurerName, bill.policyRefNo, bill.claimId, bill.claimStatus, bill.notes, amtStr)) {
                    out.add(
                        GlobalSearchResult(
                            key = "med_${bill.id}",
                            module = SearchModule.MEDICAL,
                            title = "${bill.memberName} • ${bill.billType}",
                            subtitle = listOfNotNull(
                                bill.clinicOrHospital.takeIf { it.isNotBlank() },
                                bill.visitDate.takeIf { it.isNotBlank() },
                                if (bill.hasInsuranceClaim) bill.claimStatus else null
                            ).joinToString(" • "),
                            trailingText = formatInr(bill.totalAmount),
                            trailingColor = Color(0xFFBE123C),
                            icon = Icons.Default.MedicalServices,
                            onClick = {
                                onDismiss()
                                viewModel.navigateTo("medical_bills")
                            }
                        )
                    )
                }
            }

            // 17. Loans & EMIs (all v4.4 fields)
            loans.forEach { loan ->
                val amtStr = MoneyAndDateUtils.formatEditableDecimal(loan.effectiveRemainingPrincipal)
                val emiStr = MoneyAndDateUtils.formatEditableDecimal(loan.emi)
                if (matches(
                        loan.name,
                        loan.type,
                        loan.bankName,
                        loan.loanAccountNumber,
                        loan.nextDueDate,
                        loan.paymentAccount,
                        loan.notes,
                        amtStr,
                        emiStr
                    )
                ) {
                    val sub = listOfNotNull(
                        loan.type.takeIf { it.isNotBlank() },
                        loan.bankName.takeIf { it.isNotBlank() },
                        "EMI ${formatInr(loan.emi)}"
                    ).joinToString(" • ")
                    out.add(
                        GlobalSearchResult(
                            key = "loan_${loan.id}",
                            module = SearchModule.LOANS,
                            title = loan.name,
                            subtitle = sub,
                            trailingText = formatInr(loan.effectiveRemainingPrincipal),
                            trailingColor = Color(0xFF2563EB),
                            icon = Icons.Default.AccountBalance,
                            onClick = {
                                onDismiss()
                                viewModel.navigateTo("loans")
                            }
                        )
                    )
                }
            }

            // 18. Custom Upcoming Payments (all v4.4 fields)
            upcoming.forEach { u ->
                val amtStr = MoneyAndDateUtils.formatEditableDecimal(u.amount)
                if (matches(u.desc, u.category, u.account, u.frequency, u.direction, u.status, u.dueDate, u.notes, amtStr)) {
                    val isIncoming = u.direction.equals("Incoming", ignoreCase = true) || u.status.equals("Expected", ignoreCase = true)
                    out.add(
                        GlobalSearchResult(
                            key = "upc_${u.id}",
                            module = SearchModule.UPCOMING,
                            title = u.desc,
                            subtitle = "${u.category} • Due ${u.dueDate} • ${u.frequency}",
                            trailingText = (if (isIncoming) "+" else "") + formatInr(u.amount),
                            trailingColor = if (isIncoming) Color(0xFF059669) else Color(0xFF10B981),
                            icon = Icons.Default.Event,
                            onClick = {
                                onDismiss()
                                viewModel.navigateTo("upcoming")
                            }
                        )
                    )
                }
            }

            out
        }
        }
    }

    val moduleCounts = remember(allResults) {
        allResults.groupingBy { it.module }.eachCount()
    }

    val visibleResults = remember(allResults, selectedModule) {
        if (selectedModule == SearchModule.ALL) allResults
        else allResults.filter { it.module == selectedModule }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 6.dp)
                    .width(40.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.outlineVariant)
            )
        },
        modifier = Modifier.testTag("global_search_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .imePadding()
                .padding(horizontal = 16.dp)
        ) {
            // Header row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.gs_title),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("global_search_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.action_cancel),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Search input
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = {
                    Text(
                        text = stringResource(R.string.gs_hint),
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = stringResource(R.string.gs_search_cd),
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(
                            onClick = { query = "" },
                            modifier = Modifier.testTag("global_search_clear_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Clear,
                                contentDescription = stringResource(R.string.gs_clear_cd),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboardController?.hide() }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color(0xFF2563EB),
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .testTag("global_search_input")
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Horizontal filter chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SearchModule.entries.forEach { module ->
                    val count = if (module == SearchModule.ALL) allResults.size else (moduleCounts[module] ?: 0)
                    val isSelected = selectedModule == module
                    val chipLabel = if (normalizedQuery.isNotEmpty() && count > 0) {
                        "${stringResource(module.labelRes)} ($count)"
                    } else {
                        stringResource(module.labelRes)
                    }
                    FilterChip(
                        selected = isSelected,
                        onClick = { selectedModule = module },
                        label = {
                            Text(
                                text = chipLabel,
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = module.color.copy(alpha = 0.16f),
                            selectedLabelColor = module.color
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = isSelected,
                            selectedBorderColor = module.color.copy(alpha = 0.55f),
                            borderColor = MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier.testTag("gs_chip_${module.name.lowercase()}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (normalizedQuery.isEmpty()) {
                // Friendly empty state before typing
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF2563EB).copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.ManageSearch,
                            contentDescription = null,
                            tint = Color(0xFF2563EB),
                            modifier = Modifier.size(34.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = stringResource(R.string.gs_empty_title),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.gs_empty_sub),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                        lineHeight = 18.sp
                    )
                }
            } else if (visibleResults.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.SearchOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.size(44.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.gs_no_results, query.trim()),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    TextButton(
                        onClick = {
                            onDismiss()
                            viewModel.navigateTo("trash")
                        },
                        modifier = Modifier.testTag("gs_check_trash_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.RestoreFromTrash,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.gs_check_trash_cta),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            } else {
                Text(
                    text = stringResource(R.string.gs_result_count, visibleResults.size),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                )

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(
                        items = visibleResults,
                        key = { it.key },
                        contentType = { it.module.name }
                    ) { item ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { item.onClick() }
                                .testTag("gs_result_${item.key}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                if (item.subscription != null) {
                                    val sub = item.subscription
                                    SubscriptionLogoIcon(
                                        name = sub.name,
                                        brandId = sub.brandId,
                                        brandDomain = sub.brandDomain,
                                        customLogoLocalPath = sub.customLogoLocalPath,
                                        customLogoCloudUrl = sub.customLogoCloudUrl,
                                        size = 38.dp
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(item.module.color.copy(alpha = 0.14f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = item.icon,
                                            contentDescription = null,
                                            tint = item.module.color,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = item.title,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        Surface(
                                            color = item.module.color.copy(alpha = 0.12f),
                                            shape = RoundedCornerShape(4.dp)
                                        ) {
                                            Text(
                                                text = stringResource(item.module.labelRes),
                                                color = item.module.color,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = item.subtitle,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                if (item.trailingText.isNotBlank()) {
                                    Text(
                                        text = item.trailingText,
                                        color = item.trailingColor ?: MaterialTheme.colorScheme.onSurface,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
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
                }
            }
        }
    }
}
