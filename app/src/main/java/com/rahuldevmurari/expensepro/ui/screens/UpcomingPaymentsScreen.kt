package com.rahuldevmurari.expensepro.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rahuldevmurari.expensepro.R
import com.rahuldevmurari.expensepro.data.model.*
import com.rahuldevmurari.expensepro.ui.components.CustomUpcomingBillDialog
import com.rahuldevmurari.expensepro.ui.components.DatePickerField
import com.rahuldevmurari.expensepro.ui.components.SubscriptionLogoIcon
import com.rahuldevmurari.expensepro.ui.components.formatInr
import com.rahuldevmurari.expensepro.ui.viewmodel.ExpenseViewModel
import com.rahuldevmurari.expensepro.util.FormatUtils
import com.rahuldevmurari.expensepro.util.MoneyAndDateUtils
import com.rahuldevmurari.expensepro.util.SmartFoldersHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private enum class DueSourceKind {
    LOAN,
    RECURRING,
    SUBSCRIPTION,
    CREDIT_CARD,
    INVESTMENT,
    VEHICLE_DOC,
    SINKING_FUND,
    REFUND,
    UDHAAR,
    BYAJ,
    CUSTOM
}

@Immutable
private data class UnifiedDueItem(
    val uid: String,
    val sourceKind: DueSourceKind,
    val title: String,
    val subtitle: String,
    val dueDateIso: String,
    val amount: Double,
    val isIncoming: Boolean,
    val openScreen: String,
    val daysDiff: Int,
    val icon: ImageVector,
    val tintColor: Color,
    val subscriptionRef: SubscriptionEntity? = null,
    val loanRef: LoanEntity? = null,
    val recurringRef: RecurringEntry? = null,
    val cardRef: CreditCardBill? = null,
    val investmentRef: InvestmentItem? = null,
    val vehicleRef: VehicleDocument? = null,
    val sinkingRef: SinkingFundItem? = null,
    val refundRef: RefundWatchlistItem? = null,
    val udhaarRef: UdhaarEntry? = null,
    val byajRef: ByajEntry? = null,
    val customRef: UpcomingEntity? = null
)

private enum class DueBucket {
    OVERDUE,
    TODAY,
    NEXT_7_DAYS,
    THIS_MONTH,
    LATER
}

private enum class DueFilter(val labelRes: Int) {
    ALL(R.string.upc_filter_all),
    LOANS(R.string.upc_filter_loans),
    BILLS_CUSTOM(R.string.upc_filter_bills),
    SUBSCRIPTIONS(R.string.upc_filter_subs),
    CARDS(R.string.upc_filter_cards),
    INVESTMENTS(R.string.upc_filter_investments),
    VEHICLE(R.string.upc_filter_vehicle),
    UDHAAR_BYAJ(R.string.upc_filter_udhaar_byaj),
    INCOMING(R.string.upc_filter_incoming)
}

@Composable
fun UpcomingScreen(viewModel: ExpenseViewModel) {
    val context = LocalContext.current

    val loans by viewModel.loans.collectAsState()
    val recurringEntries by viewModel.recurringEntries.collectAsState()
    val subscriptions by viewModel.subscriptions.collectAsState()
    val creditCardBills by viewModel.creditCardBills.collectAsState()
    val investments by viewModel.investments.collectAsState()
    val vehicleDocs by viewModel.vehicleDocs.collectAsState()
    val sinkingFunds by viewModel.sinkingFunds.collectAsState()
    val refundWatchlist by viewModel.refundWatchlist.collectAsState()
    val udhaarList by viewModel.udhaarList.collectAsState()
    val byajEntries by viewModel.byajEntries.collectAsState()
    val customUpcoming by viewModel.upcoming.collectAsState()

    var selectedFilter by remember { mutableStateOf(DueFilter.ALL) }
    var editingCustom by remember { mutableStateOf<UpcomingEntity?>(null) }
    var showEditCustomDialog by remember { mutableStateOf(false) }
    var deleteCustomTarget by remember { mutableStateOf<UpcomingEntity?>(null) }
    var markCustomTarget by remember { mutableStateOf<UpcomingEntity?>(null) }
    var markLoanTarget by remember { mutableStateOf<LoanEntity?>(null) }

    val todayIso = remember { MoneyAndDateUtils.todayIsoString() }
    val currentYm = remember(todayIso) { todayIso.take(7) }
    val todayEpoch = remember(todayIso) { FormatUtils.cachedEpochDay(todayIso) }

    // Aggregate all 10 sources chronologically on Dispatchers.Default
    val allItems by produceState(
        initialValue = emptyList(),
        loans, recurringEntries, subscriptions, creditCardBills, investments,
        vehicleDocs, sinkingFunds, refundWatchlist, udhaarList, byajEntries, customUpcoming, todayEpoch, currentYm
    ) {
        value = withContext(Dispatchers.Default) {
            val list = mutableListOf<UnifiedDueItem>()

            fun diffFor(iso: String): Int {
                if (iso.isBlank()) return 9999
                val epoch = FormatUtils.cachedEpochDay(iso)
                if (epoch == 0L && MoneyAndDateUtils.parseDateParts(iso) == null) return 9999
                return (epoch - todayEpoch).toInt()
            }

        // 1. Loans & EMIs (deduplicated alarms: LOAN_ only)
        loans.filter { !it.isClosed && it.effectiveNextDueDate.isNotBlank() }.forEach { ln ->
            val sub = buildString {
                append(ln.type)
                if (ln.bankName.isNotBlank()) append(" • ").append(ln.bankName)
            }
            list += UnifiedDueItem(
                uid = "loan_${ln.id}",
                sourceKind = DueSourceKind.LOAN,
                title = ln.name,
                subtitle = sub,
                dueDateIso = ln.effectiveNextDueDate,
                amount = ln.emi,
                isIncoming = false,
                openScreen = "loans",
                daysDiff = diffFor(ln.effectiveNextDueDate),
                icon = Icons.Default.AccountBalance,
                tintColor = Color(0xFF2563EB),
                loanRef = ln
            )
        }

        // 2. Auto-Recurring Entries
        recurringEntries.filter { it.isActive }.forEach { rec ->
            val alreadyPosted = rec.lastPostedMonth == currentYm
            val dueIso = LoanCatalog.nextRecurringDueDateIso(rec.dayOfMonth, alreadyPosted)
            val isIncoming = rec.type.equals("Income", ignoreCase = true)
            list += UnifiedDueItem(
                uid = "rec_${rec.id}",
                sourceKind = DueSourceKind.RECURRING,
                title = rec.title,
                subtitle = if (isIncoming) "Recurring Income • Day ${rec.dayOfMonth}" else "Auto-Recurring • Day ${rec.dayOfMonth}",
                dueDateIso = dueIso,
                amount = rec.amount,
                isIncoming = isIncoming,
                openScreen = "recurring",
                daysDiff = diffFor(dueIso),
                icon = Icons.Default.Autorenew,
                tintColor = if (isIncoming) Color(0xFF059669) else Color(0xFF7C3AED),
                recurringRef = rec
            )
        }

        // 3. Subscriptions (exact SubscriptionLogoIcon)
        subscriptions.filter { it.endDate.isNotBlank() }.forEach { sub ->
            list += UnifiedDueItem(
                uid = "sub_${sub.id}",
                sourceKind = DueSourceKind.SUBSCRIPTION,
                title = sub.name,
                subtitle = "${sub.cycleLabel} Subscription${if (sub.planName.isNotBlank()) " • ${sub.planName}" else ""}",
                dueDateIso = sub.endDate,
                amount = sub.amount,
                isIncoming = false,
                openScreen = "subscriptions",
                daysDiff = diffFor(sub.endDate),
                icon = Icons.Default.Subscriptions,
                tintColor = Color(0xFF0891B2),
                subscriptionRef = sub
            )
        }

        // 4. Credit Card Bills
        creditCardBills.filter { it.dueDate.isNotBlank() && it.billAmount > 0.0 }.forEach { cc ->
            val suffix = if (cc.last4Digits.isNotBlank()) " ••${cc.last4Digits}" else ""
            list += UnifiedDueItem(
                uid = "cc_${cc.id}",
                sourceKind = DueSourceKind.CREDIT_CARD,
                title = "${cc.cardName}$suffix",
                subtitle = if (cc.minimumDue > 0.0) "Credit Card Bill • Min ${formatInr(cc.minimumDue)}" else "Credit Card Bill",
                dueDateIso = cc.dueDate,
                amount = cc.billAmount,
                isIncoming = false,
                openScreen = "credit_card_bills",
                daysDiff = diffFor(cc.dueDate),
                icon = Icons.Default.CreditCard,
                tintColor = Color(0xFFEA580C),
                cardRef = cc
            )
        }

        // 5. Investments Due
        investments.filter { it.nextDueDate.isNotBlank() }.forEach { inv ->
            list += UnifiedDueItem(
                uid = "inv_${inv.id}",
                sourceKind = DueSourceKind.INVESTMENT,
                title = inv.name,
                subtitle = "${inv.type} • ${inv.frequency}",
                dueDateIso = inv.nextDueDate,
                amount = inv.principalAmount,
                isIncoming = false,
                openScreen = "investments",
                daysDiff = diffFor(inv.nextDueDate),
                icon = Icons.Default.TrendingUp,
                tintColor = Color(0xFF0D9488),
                investmentRef = inv
            )
        }

        // 6. Vehicle & Document Renewals
        vehicleDocs.filter { it.expiryDate.isNotBlank() }.forEach { doc ->
            list += UnifiedDueItem(
                uid = "veh_${doc.id}",
                sourceKind = DueSourceKind.VEHICLE_DOC,
                title = doc.title,
                subtitle = "${doc.docType}${if (doc.vehicleOrDocNumber.isNotBlank()) " • ${doc.vehicleOrDocNumber}" else ""}",
                dueDateIso = doc.expiryDate,
                amount = 0.0,
                isIncoming = false,
                openScreen = "vehicle_docs",
                daysDiff = diffFor(doc.expiryDate),
                icon = Icons.Default.DirectionsCar,
                tintColor = Color(0xFFD97706),
                vehicleRef = doc
            )
        }

        // 7. Sinking Funds
        sinkingFunds.filter { it.nextDueDate.isNotBlank() && (it.targetAmount - it.alreadySaved) > 0.01 }.forEach { sf ->
            val rem = (sf.targetAmount - sf.alreadySaved).coerceAtLeast(0.0)
            list += UnifiedDueItem(
                uid = "sf_${sf.id}",
                sourceKind = DueSourceKind.SINKING_FUND,
                title = sf.title,
                subtitle = "Sinking Fund • ${sf.category}",
                dueDateIso = sf.nextDueDate,
                amount = rem,
                isIncoming = false,
                openScreen = "sinking_funds",
                daysDiff = diffFor(sf.nextDueDate),
                icon = Icons.Default.Savings,
                tintColor = Color(0xFF4F46E5),
                sinkingRef = sf
            )
        }

        // 8. Refund Watchlist (Incoming)
        refundWatchlist.filter { it.status.equals("Pending", ignoreCase = true) && it.expectedRefundDate.isNotBlank() }.forEach { rf ->
            list += UnifiedDueItem(
                uid = "rf_${rf.id}",
                sourceKind = DueSourceKind.REFUND,
                title = rf.title,
                subtitle = "Expected Refund${if (rf.platformOrMerchant.isNotBlank()) " • ${rf.platformOrMerchant}" else ""}",
                dueDateIso = rf.expectedRefundDate,
                amount = rf.amount,
                isIncoming = true,
                openScreen = "refund_watchlist",
                daysDiff = diffFor(rf.expectedRefundDate),
                icon = Icons.Default.AssignmentReturn,
                tintColor = Color(0xFF059669),
                refundRef = rf
            )
        }

        // 9. Udhaar & Byaj Due Dates
        udhaarList.filter { !it.isSettled && it.remainingAmount > 0.01 }.forEach { ud ->
            val isReceive = ud.type.equals("GAVE", ignoreCase = true)
            list += UnifiedDueItem(
                uid = "ud_${ud.id}",
                sourceKind = DueSourceKind.UDHAAR,
                title = ud.personName,
                subtitle = if (isReceive) "Udhaar Receivable • Since ${ud.date}" else "Udhaar Payable • Since ${ud.date}",
                dueDateIso = ud.date,
                amount = ud.remainingAmount,
                isIncoming = isReceive,
                openScreen = "udhaar",
                daysDiff = diffFor(ud.date),
                icon = Icons.Default.Handshake,
                tintColor = if (isReceive) Color(0xFF059669) else Color(0xFFDC2626),
                udhaarRef = ud
            )
        }

        byajEntries.filter { it.dueDate.isNotBlank() }.forEach { by ->
            val isReceive = by.direction.equals("GIVEN", ignoreCase = true)
            list += UnifiedDueItem(
                uid = "by_${by.id}",
                sourceKind = DueSourceKind.BYAJ,
                title = by.personName,
                subtitle = if (isReceive) "Byaj Receive • ${by.rate}% ${by.rateBasis}" else "Byaj Payable • ${by.rate}% ${by.rateBasis}",
                dueDateIso = by.dueDate,
                amount = by.principalAmount,
                isIncoming = isReceive,
                openScreen = "byaj_ledger",
                daysDiff = diffFor(by.dueDate),
                icon = Icons.Default.Percent,
                tintColor = if (isReceive) Color(0xFF059669) else Color(0xFFDC2626),
                byajRef = by
            )
        }

        // 10. Custom Upcoming Payments
        customUpcoming.filter { !it.status.equals("Paid", ignoreCase = true) && it.dueDate.isNotBlank() }.forEach { u ->
            val isIncoming = u.direction.equals("Incoming", ignoreCase = true) || u.status.equals("Expected", ignoreCase = true)
            list += UnifiedDueItem(
                uid = "up_${u.id}",
                sourceKind = DueSourceKind.CUSTOM,
                title = u.desc,
                subtitle = buildString {
                    append(u.category.ifBlank { "Bill" })
                    if (!u.frequency.equals("One-Time", ignoreCase = true)) append(" • ").append(u.frequency)
                    if (u.account.isNotBlank()) append(" • ").append(u.account)
                },
                dueDateIso = u.dueDate,
                amount = u.amount,
                isIncoming = isIncoming,
                openScreen = "upcoming",
                daysDiff = diffFor(u.dueDate),
                icon = if (isIncoming) Icons.Default.ArrowDownward else Icons.Default.ReceiptLong,
                tintColor = if (isIncoming) Color(0xFF059669) else Color(0xFF10B981),
                customRef = u
            )
        }

            list.sortedWith(compareBy<UnifiedDueItem> { it.daysDiff }.thenBy { it.dueDateIso })
        }
    }

    // Summary metrics (from all active items)
    val overdueItems = remember(allItems) { allItems.filter { it.daysDiff < 0 && !it.isIncoming } }
    val overdueTotal = remember(overdueItems) { overdueItems.sumOf { it.amount } }
    val next7DaysPayable = remember(allItems) {
        allItems.filter { !it.isIncoming && it.daysDiff in 0..7 }.sumOf { it.amount }
    }
    val thisMonthPayable = remember(allItems, currentYm) {
        allItems.filter { !it.isIncoming && it.dueDateIso.startsWith(currentYm) }.sumOf { it.amount }
    }
    val expectedIncomingTotal = remember(allItems) {
        allItems.filter { it.isIncoming }.sumOf { it.amount }
    }

    // Filtered items
    val filteredItems = remember(allItems, selectedFilter) {
        when (selectedFilter) {
            DueFilter.ALL -> allItems
            DueFilter.LOANS -> allItems.filter { it.sourceKind == DueSourceKind.LOAN }
            DueFilter.BILLS_CUSTOM -> allItems.filter { it.sourceKind == DueSourceKind.CUSTOM || it.sourceKind == DueSourceKind.RECURRING || it.sourceKind == DueSourceKind.SINKING_FUND }
            DueFilter.SUBSCRIPTIONS -> allItems.filter { it.sourceKind == DueSourceKind.SUBSCRIPTION }
            DueFilter.CARDS -> allItems.filter { it.sourceKind == DueSourceKind.CREDIT_CARD }
            DueFilter.INVESTMENTS -> allItems.filter { it.sourceKind == DueSourceKind.INVESTMENT }
            DueFilter.VEHICLE -> allItems.filter { it.sourceKind == DueSourceKind.VEHICLE_DOC }
            DueFilter.UDHAAR_BYAJ -> allItems.filter { it.sourceKind == DueSourceKind.UDHAAR || it.sourceKind == DueSourceKind.BYAJ }
            DueFilter.INCOMING -> allItems.filter { it.isIncoming }
        }
    }

    val grouped = remember(filteredItems, currentYm) {
        filteredItems.groupBy { item ->
            when {
                item.daysDiff < 0 -> DueBucket.OVERDUE
                item.daysDiff == 0 -> DueBucket.TODAY
                item.daysDiff in 1..7 -> DueBucket.NEXT_7_DAYS
                item.dueDateIso.startsWith(currentYm) -> DueBucket.THIS_MONTH
                else -> DueBucket.LATER
            }
        }
    }

    val bucketOrder = listOf(
        DueBucket.OVERDUE to R.string.upc_section_overdue,
        DueBucket.TODAY to R.string.upc_section_today,
        DueBucket.NEXT_7_DAYS to R.string.upc_section_next_7,
        DueBucket.THIS_MONTH to R.string.upc_section_this_month,
        DueBucket.LATER to R.string.upc_section_later
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = 84.dp)
    ) {
        item {
            SubScreenHeader(
                title = stringResource(R.string.upc_screen_title),
                subtitle = stringResource(R.string.upc_screen_subtitle),
                onBack = { viewModel.navigateTo("home") },
                actionButton = {
                    Button(
                        onClick = { viewModel.openUpcomingDialog(true) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("upcoming_add_btn")
                    ) {
                        Text(stringResource(R.string.loan_add_short), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            )
        }

        // 2x2 Summary Header
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DueSummaryCard(
                        label = stringResource(R.string.upc_summary_overdue, overdueItems.size),
                        value = formatInr(overdueTotal),
                        accent = Color(0xFFDC2626),
                        modifier = Modifier.weight(1f)
                    )
                    DueSummaryCard(
                        label = stringResource(R.string.upc_summary_next_7),
                        value = formatInr(next7DaysPayable),
                        accent = Color(0xFFEA580C),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DueSummaryCard(
                        label = stringResource(R.string.upc_summary_this_month),
                        value = formatInr(thisMonthPayable),
                        accent = Color(0xFF2563EB),
                        modifier = Modifier.weight(1f)
                    )
                    DueSummaryCard(
                        label = stringResource(R.string.upc_summary_incoming),
                        value = formatInr(expectedIncomingTotal),
                        accent = Color(0xFF059669),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Filter Chips
        item {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(DueFilter.entries, key = { it.name }, contentType = { "due_filter_chip" }) { filter ->
                    val isSel = selectedFilter == filter
                    FilterChip(
                        selected = isSel,
                        onClick = { selectedFilter = filter },
                        label = { Text(stringResource(filter.labelRes), fontSize = 12.sp) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("upc_filter_${filter.name.lowercase()}")
                    )
                }
            }
        }

        if (filteredItems.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 56.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(
                            Icons.Default.EventAvailable,
                            contentDescription = null,
                            tint = Color(0xFF10B981).copy(alpha = 0.6f),
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = stringResource(R.string.upc_empty_title),
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.upc_empty_sub),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            bucketOrder.forEach { (bucket, headerRes) ->
                val sectionItems = grouped[bucket].orEmpty()
                if (sectionItems.isNotEmpty()) {
                    item(key = "hdr_${bucket.name}", contentType = "due_section_header") {
                        val hdrColor = when (bucket) {
                            DueBucket.OVERDUE -> Color(0xFFDC2626)
                            DueBucket.TODAY -> Color(0xFFEA580C)
                            DueBucket.NEXT_7_DAYS -> Color(0xFFD97706)
                            DueBucket.THIS_MONTH -> Color(0xFF2563EB)
                            DueBucket.LATER -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(headerRes),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = hdrColor
                            )
                            Text(
                                text = "${sectionItems.size}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = hdrColor
                            )
                        }
                    }

                    items(sectionItems, key = { it.uid }, contentType = { it.sourceKind.name }) { item ->
                        UnifiedDueCard(
                            item = item,
                            onOpenSource = { viewModel.navigateTo(item.openScreen) },
                            onMarkAction = {
                                when (item.sourceKind) {
                                    DueSourceKind.LOAN -> item.loanRef?.let { markLoanTarget = it }
                                    DueSourceKind.CUSTOM -> item.customRef?.let { markCustomTarget = it }
                                    DueSourceKind.SUBSCRIPTION -> item.subscriptionRef?.let { sub ->
                                        val next = viewModel.markSubscriptionPaidRenewed(sub)
                                        Toast.makeText(context, "Renewed until $next", Toast.LENGTH_SHORT).show()
                                    }
                                    DueSourceKind.RECURRING -> item.recurringRef?.let { rec ->
                                        viewModel.postSingleRecurringEntry(rec)
                                        Toast.makeText(context, "Posted ${rec.title}", Toast.LENGTH_SHORT).show()
                                    }
                                    DueSourceKind.CREDIT_CARD -> item.cardRef?.let { cc ->
                                        viewModel.markCreditCardBillPaid(cc, cc.billAmount, true)
                                        Toast.makeText(context, "${cc.cardName} marked paid", Toast.LENGTH_SHORT).show()
                                    }
                                    DueSourceKind.INVESTMENT -> item.investmentRef?.let { inv ->
                                        val stepMonths = when {
                                            inv.frequency.equals("Quarterly", true) -> 3
                                            inv.frequency.equals("Half-Yearly", true) -> 6
                                            inv.frequency.equals("Yearly", true) -> 12
                                            else -> 1
                                        }
                                        val nextIso = SmartFoldersHelper.advanceDateToFutureByMonths(inv.nextDueDate, stepMonths)
                                        viewModel.markInvestmentPaidOrRenewed(inv, nextIso, inv.maturityDate, true)
                                        Toast.makeText(context, "Updated next due: $nextIso", Toast.LENGTH_SHORT).show()
                                    }
                                    DueSourceKind.VEHICLE_DOC -> item.vehicleRef?.let { doc ->
                                        viewModel.navigateTo("vehicle_docs")
                                    }
                                    DueSourceKind.SINKING_FUND -> viewModel.navigateTo("sinking_funds")
                                    DueSourceKind.REFUND -> viewModel.navigateTo("refund_watchlist")
                                    DueSourceKind.UDHAAR -> viewModel.navigateTo("udhaar")
                                    DueSourceKind.BYAJ -> viewModel.navigateTo("byaj_ledger")
                                }
                            },
                            onEditCustom = item.customRef?.let { u ->
                                {
                                    editingCustom = u
                                    showEditCustomDialog = true
                                }
                            },
                            onDeleteCustom = item.customRef?.let { u ->
                                { deleteCustomTarget = u }
                            }
                        )
                    }
                }
            }
        }
    }

    if (showEditCustomDialog && editingCustom != null) {
        CustomUpcomingBillDialog(
            initialItem = editingCustom,
            onDismiss = {
                showEditCustomDialog = false
                editingCustom = null
            },
            onSave = { updated, prevDue ->
                viewModel.saveUpcomingEntity(updated, prevDue)
                showEditCustomDialog = false
                editingCustom = null
                Toast.makeText(context, context.getString(R.string.upc_saved_toast), Toast.LENGTH_SHORT).show()
            }
        )
    }

    markLoanTarget?.let { target ->
        MarkEmiPaidDialog(
            loan = target,
            onDismiss = { markLoanTarget = null },
            onConfirm = { amount, dateIso, account ->
                viewModel.markLoanEmiPaid(target, amount, dateIso, account)
                markLoanTarget = null
                Toast.makeText(context, context.getString(R.string.loan_emi_paid_toast), Toast.LENGTH_SHORT).show()
            }
        )
    }

    markCustomTarget?.let { target ->
        MarkCustomUpcomingDoneDialog(
            item = target,
            onDismiss = { markCustomTarget = null },
            onConfirm = { paidDate, logTx ->
                viewModel.markUpcomingItemPaidOrReceived(
                    item = target,
                    paidDateIso = paidDate,
                    paymentAccount = target.account.ifBlank { "Bank" },
                    logTransaction = logTx
                )
                markCustomTarget = null
                Toast.makeText(context, context.getString(R.string.upc_marked_done_toast), Toast.LENGTH_SHORT).show()
            }
        )
    }

    deleteCustomTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteCustomTarget = null },
            title = { Text(stringResource(R.string.upc_delete_title), fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.upc_delete_msg, target.desc)) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteUpcoming(target.id)
                        deleteCustomTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                ) {
                    Text(stringResource(R.string.sub_delete_confirm_btn), color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteCustomTarget = null }) {
                    Text(stringResource(R.string.sub_cancel_btn))
                }
            }
        )
    }
}

@Composable
private fun DueSummaryCard(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = accent.copy(alpha = 0.08f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.25f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = label,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun UnifiedDueCard(
    item: UnifiedDueItem,
    onOpenSource: () -> Unit,
    onMarkAction: () -> Unit,
    onEditCustom: (() -> Unit)?,
    onDeleteCustom: (() -> Unit)?
) {
    val countdownColor = when {
        item.daysDiff < 0 -> Color(0xFFDC2626)
        item.daysDiff == 0 -> Color(0xFFEA580C)
        item.daysDiff <= 3 -> Color(0xFFD97706)
        else -> item.tintColor
    }
    val countdownText = when {
        item.daysDiff < 0 -> stringResource(R.string.upc_badge_overdue_days, -item.daysDiff)
        item.daysDiff == 0 -> stringResource(R.string.upc_badge_today)
        item.daysDiff > 9000 -> item.dueDateIso
        else -> stringResource(R.string.upc_badge_in_days, item.daysDiff)
    }
    val actionLabelRes = when {
        item.sourceKind == DueSourceKind.VEHICLE_DOC ||
            item.sourceKind == DueSourceKind.SINKING_FUND ||
            item.sourceKind == DueSourceKind.REFUND ||
            item.sourceKind == DueSourceKind.UDHAAR ||
            item.sourceKind == DueSourceKind.BYAJ -> R.string.upc_action_open
        item.isIncoming -> R.string.upc_action_received
        else -> R.string.upc_action_mark_paid
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (item.daysDiff < 0) Color(0xFFDC2626).copy(alpha = 0.4f) else MaterialTheme.colorScheme.outline
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .clickable { onOpenSource() }
            .testTag("upc_card_${item.uid}")
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (item.subscriptionRef != null) {
                        val sub = item.subscriptionRef
                        SubscriptionLogoIcon(
                            name = sub.name,
                            brandId = sub.brandId,
                            brandDomain = sub.brandDomain,
                            customLogoLocalPath = sub.customLogoLocalPath,
                            customLogoCloudUrl = sub.customLogoCloudUrl,
                            size = 42.dp
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(item.tintColor.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(item.icon, contentDescription = null, tint = item.tintColor, modifier = Modifier.size(20.dp))
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.title,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = item.subtitle,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(top = 3.dp)
                        ) {
                            Text(
                                text = item.dueDateIso,
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Surface(
                                color = countdownColor.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = countdownText,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = countdownColor,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    if (item.amount > 0.0) {
                        Text(
                            text = (if (item.isIncoming) "+ " else "") + formatInr(item.amount),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (item.isIncoming) Color(0xFF059669) else MaterialTheme.colorScheme.onSurface
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.upc_renewal_tag),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = item.tintColor
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onMarkAction,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (item.isIncoming) Color(0xFF059669) else item.tintColor
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(
                        text = stringResource(actionLabelRes),
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (onEditCustom != null && onDeleteCustom != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onEditCustom) {
                            Icon(
                                Icons.Default.Edit,
                                contentDescription = stringResource(R.string.loan_edit_cd),
                                tint = Color(0xFF2563EB),
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(onClick = onDeleteCustom) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = stringResource(R.string.loan_delete_cd),
                                tint = Color(0xFFDC2626),
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                } else {
                    TextButton(
                        onClick = onOpenSource,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(stringResource(R.string.upc_view_source), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun MarkCustomUpcomingDoneDialog(
    item: UpcomingEntity,
    onDismiss: () -> Unit,
    onConfirm: (paidDateIso: String, logTransaction: Boolean) -> Unit
) {
    val isIncoming = item.direction.equals("Incoming", ignoreCase = true) || item.status.equals("Expected", ignoreCase = true)
    var paidDate by remember(item) { mutableStateOf(MoneyAndDateUtils.todayIsoString()) }
    var logTx by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(if (isIncoming) R.string.upc_confirm_received_title else R.string.upc_confirm_paid_title),
                fontWeight = FontWeight.ExtraBold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("${item.desc} • ${formatInr(item.amount)}", fontWeight = FontWeight.SemiBold)
                DatePickerField(
                    date = paidDate,
                    onDateChange = { paidDate = it },
                    label = stringResource(R.string.loan_paid_date_label),
                    maxDateMillis = MoneyAndDateUtils.todayEndMillis(),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { logTx = !logTx },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = logTx, onCheckedChange = { logTx = it })
                    Text(
                        text = stringResource(if (isIncoming) R.string.upc_log_income_chk else R.string.upc_log_expense_chk),
                        fontSize = 12.sp
                    )
                }
                if (item.frequency.equals("Monthly", true) || item.frequency.equals("Yearly", true)) {
                    Text(
                        text = stringResource(
                            R.string.upc_auto_advance_note,
                            LoanCatalog.advanceDateByFrequency(item.dueDate, item.frequency)
                        ),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(paidDate, logTx) },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.loan_confirm_paid_btn), color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.sub_cancel_btn))
            }
        }
    )
}
