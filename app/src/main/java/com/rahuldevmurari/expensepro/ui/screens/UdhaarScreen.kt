package com.rahuldevmurari.expensepro.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.rahuldevmurari.expensepro.R
import com.rahuldevmurari.expensepro.data.model.MonthComparisonPoint
import com.rahuldevmurari.expensepro.data.model.SavingsGoal
import com.rahuldevmurari.expensepro.data.model.TransactionEntity
import com.rahuldevmurari.expensepro.data.model.UdhaarEntry
import com.rahuldevmurari.expensepro.ui.components.formatInr
import com.rahuldevmurari.expensepro.ui.viewmodel.ExpenseViewModel
import com.rahuldevmurari.expensepro.ui.viewmodel.MonthlyMetrics
import com.rahuldevmurari.expensepro.util.DeviceHelpers
import com.rahuldevmurari.expensepro.util.LocationDetectResult
import com.rahuldevmurari.expensepro.util.PdfPassbookExporter
import com.rahuldevmurari.expensepro.util.PhoneContactItem
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.pow
import kotlin.math.roundToInt

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.util.concurrent.TimeUnit


// 3. UDHAAR / HISAB-KITAB SCREEN (Split & Lend/Borrow Tracker + WhatsApp Reminder)
// ============================================================================
@Composable
fun UdhaarScreen(viewModel: ExpenseViewModel) {
    val context = LocalContext.current
    val udhaarList by viewModel.udhaarList.collectAsState()
    val userName by viewModel.userName.collectAsState()
    val myUpiId by viewModel.myUpiId.collectAsState()

    var filterTab by remember { mutableStateOf("ALL") } // ALL, GAVE, GOT, SETTLED
    var udhaarSearchQuery by remember { mutableStateOf("") }
    var udhaarStartDate by remember { mutableStateOf<String?>(null) }
    var udhaarEndDate by remember { mutableStateOf<String?>(null) }
    var showUdhaarDateRangeDialog by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }
    var defaultDialogType by remember { mutableStateOf("GAVE") }
    var activeUdhaarTab by remember { mutableStateOf(0) } // 0 = Regular 0%, 1 = Byaj Ledger
    var showSplitBillDialog by remember { mutableStateOf(false) }

    // New Power Feature Dialog States
    var partPayTarget by remember { mutableStateOf<UdhaarEntry?>(null) }
    var whatsappTarget by remember { mutableStateOf<UdhaarEntry?>(null) }
    var payUpiDialogTarget by remember { mutableStateOf<UdhaarEntry?>(null) }
    var pendingUpiReturn by remember { mutableStateOf<Pair<UdhaarEntry, Double>?>(null) }
    var showUpiConfirmAfterReturn by remember { mutableStateOf(false) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && pendingUpiReturn != null) {
                showUpiConfirmAfterReturn = true
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun effectivePending(e: UdhaarEntry): Double {
        return if (e.isSettled) 0.0
        else if (e.remainingAmount > 0.0 || e.paidAmount > 0.0) e.remainingAmount
        else e.amount
    }

    val totalYouWillGet = remember(udhaarList) {
        udhaarList.filter { !it.isSettled && it.type == "GAVE" }.sumOf { effectivePending(it) }
    }
    val totalYouWillGive = remember(udhaarList) {
        udhaarList.filter { !it.isSettled && it.type == "GOT" }.sumOf { effectivePending(it) }
    }

    val hasUdhaarDateRange = !udhaarStartDate.isNullOrBlank() && !udhaarEndDate.isNullOrBlank()

    val filteredEntries = remember(udhaarList, filterTab, udhaarSearchQuery, udhaarStartDate, udhaarEndDate) {
        val q = udhaarSearchQuery.trim()
        udhaarList.filter { entry ->
            val matchesTab = when (filterTab) {
                "GAVE" -> !entry.isSettled && entry.type == "GAVE"
                "GOT" -> !entry.isSettled && entry.type == "GOT"
                "SETTLED" -> entry.isSettled
                else -> true
            }
            val matchesRange = if (!udhaarStartDate.isNullOrBlank() && !udhaarEndDate.isNullOrBlank()) {
                entry.date >= udhaarStartDate!! && entry.date <= udhaarEndDate!!
            } else true
            val matchesQuery = if (q.isEmpty()) true else {
                entry.personName.contains(q, ignoreCase = true) ||
                        entry.phone.contains(q, ignoreCase = true) ||
                        entry.note.contains(q, ignoreCase = true) ||
                        entry.amount.toLong().toString().contains(q)
            }
            matchesTab && matchesRange && matchesQuery
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        SubScreenHeader(
            title = stringResource(R.string.udhaar_title),
            subtitle = stringResource(R.string.udhaar_subtitle),
            onBack = { viewModel.navigateTo("home") },
            actionButton = {
                OutlinedButton(
                    onClick = { showSplitBillDialog = true },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, Color(0xFF2563EB)),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier
                        .wrapContentWidth()
                        .testTag("udhaar_split_bill_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.GroupAdd,
                        contentDescription = "Split Bill",
                        tint = Color(0xFF2563EB),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "Split Bill",
                        color = Color(0xFF2563EB),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        )

        // Top tab switcher: Regular 0% | Byaj Ledger + Refunds shortcut
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = activeUdhaarTab == 0,
                onClick = { activeUdhaarTab = 0 },
                label = {
                    Text(
                        text = stringResource(R.string.udhaar_tab_regular),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = Color(0xFF2563EB).copy(alpha = 0.16f),
                    selectedLabelColor = Color(0xFF2563EB)
                ),
                modifier = Modifier.testTag("udhaar_tab_regular")
            )
            FilterChip(
                selected = activeUdhaarTab == 1,
                onClick = {
                    viewModel.requireFeatureOrShowUpgrade(com.rahuldevmurari.expensepro.data.model.FeatureKeys.BYAJ_LEDGER) {
                        activeUdhaarTab = 1
                    }
                },
                label = {
                    Text(
                        text = stringResource(R.string.udhaar_tab_byaj),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = Color(0xFF7C3AED).copy(alpha = 0.16f),
                    selectedLabelColor = Color(0xFF7C3AED)
                ),
                modifier = Modifier.testTag("udhaar_tab_byaj")
            )
            Spacer(modifier = Modifier.weight(1f))
            AssistChip(
                onClick = {
                    viewModel.requireFeatureOrShowUpgrade(com.rahuldevmurari.expensepro.data.model.FeatureKeys.REFUND_WATCHLIST) {
                        viewModel.navigateTo("refund_watchlist")
                    }
                },
                label = {
                    Text(
                        text = stringResource(R.string.refund_shortcut_udhaar),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.AssignmentReturn,
                        contentDescription = null,
                        tint = Color(0xFFF59E0B),
                        modifier = Modifier.size(15.dp)
                    )
                },
                modifier = Modifier.testTag("udhaar_refunds_shortcut")
            )
        }

        if (activeUdhaarTab == 1) {
            ByajLedgerContent(
                viewModel = viewModel,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {

        // Top Summary Cards: Lena Hai (You Gave) vs Dena Hai (You Got)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = Color(0xFF10B981).copy(alpha = 0.12f),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.45f)),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            "PAISA LENA HAI",
                            color = Color(0xFF10B981),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            formatInr(totalYouWillGet),
                            color = Color(0xFF10B981),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "Aana baki (You Gave)",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Surface(
                    color = Color(0xFFEF4444).copy(alpha = 0.12f),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.45f)),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            "PAISA DENA HAI",
                            color = Color(0xFFEF4444),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            formatInr(totalYouWillGive),
                            color = Color(0xFFEF4444),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "Dena baki (You Got)",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Fast Search Bar + Date Range Filter for Udhaar
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = stringResource(R.string.search_placeholder_udhaar),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            TextField(
                                value = udhaarSearchQuery,
                                onValueChange = { udhaarSearchQuery = it },
                                placeholder = {
                                    Text(
                                        text = stringResource(R.string.search_placeholder_udhaar),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                singleLine = true,
                                trailingIcon = if (udhaarSearchQuery.isNotEmpty()) {
                                    {
                                        IconButton(
                                            onClick = { udhaarSearchQuery = "" },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = stringResource(R.string.action_clear),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                } else null,
                                colors = TextFieldDefaults.colors(
                                    focusedContainerColor = Color.Transparent,
                                    unfocusedContainerColor = Color.Transparent,
                                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                                    focusedIndicatorColor = Color.Transparent,
                                    unfocusedIndicatorColor = Color.Transparent
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("udhaar_search_input")
                            )
                        }
                    }

                    Surface(
                        color = if (hasUdhaarDateRange) Color(0xFF2563EB) else MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, if (hasUdhaarDateRange) Color(0xFF2563EB) else MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .wrapContentWidth()
                            .heightIn(min = 52.dp)
                            .clickable { showUdhaarDateRangeDialog = true }
                            .testTag("udhaar_date_range_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.DateRange,
                                contentDescription = stringResource(R.string.filter_date_range),
                                tint = if (hasUdhaarDateRange) Color.White else Color(0xFF2563EB),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(R.string.filter_date_range),
                                color = if (hasUdhaarDateRange) Color.White else Color(0xFF2563EB),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                if (hasUdhaarDateRange) {
                    Surface(
                        color = Color(0xFF2563EB).copy(alpha = 0.12f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, Color(0xFF2563EB).copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "$udhaarStartDate → $udhaarEndDate (${filteredEntries.size})",
                                color = Color(0xFF2563EB),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    udhaarStartDate = null
                                    udhaarEndDate = null
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_clear), tint = Color(0xFF2563EB), modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }

        // Quick Action Buttons: + Maine Diye (Lena Hai) & + Maine Liye (Dena Hai)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        defaultDialogType = "GAVE"
                        showAddDialog = true
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 56.dp)
                        .testTag("udhaar_add_gave_button")
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ArrowOutward,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "+ Maine Diye",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "(Paisa Lena Hai)",
                            color = Color.White.copy(alpha = 0.88f),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                Button(
                    onClick = {
                        defaultDialogType = "GOT"
                        showAddDialog = true
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444)),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 56.dp)
                        .testTag("udhaar_add_got_button")
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CallReceived,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "+ Maine Liye",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "(Paisa Dena Hai)",
                            color = Color.White.copy(alpha = 0.88f),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        // Filter Chips
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    "ALL" to "All Hisab (${udhaarList.size})",
                    "GAVE" to "Lena Hai (${udhaarList.count { !it.isSettled && it.type == "GAVE" }})",
                    "GOT" to "Dena Hai (${udhaarList.count { !it.isSettled && it.type == "GOT" }})",
                    "SETTLED" to "Settled (${udhaarList.count { it.isSettled }})"
                ).forEach { (key, label) ->
                    val selected = filterTab == key
                    Surface(
                        color = if (selected) Color(0xFF2563EB) else MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, if (selected) Color(0xFF2563EB) else MaterialTheme.colorScheme.outline),
                        modifier = Modifier.clickable { filterTab = key }
                    ) {
                        Text(
                            text = label,
                            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                        )
                    }
                }
            }
        }

        if (filteredEntries.isEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.Handshake,
                            contentDescription = null,
                            tint = Color(0xFF2563EB),
                            modifier = Modifier.size(42.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text("Koi Udhaar / Hisab entry nahi hai", color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "Upar '+ Maine Diye' ya '+ Maine Liye' button dabayein, ya dosto ke sath 'Split Bill' karein.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        } else {
            items(filteredEntries, key = { it.id }) { item ->
                val isGave = item.type == "GAVE"
                val accentColor = if (item.isSettled) Color(0xFF64748B) else if (isGave) Color(0xFF10B981) else Color(0xFFEF4444)
                val pendingAmt = effectivePending(item)
                val daysOld = remember(item.date) {
                    try {
                        val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(item.date)
                        if (parsed != null) TimeUnit.MILLISECONDS.toDays(System.currentTimeMillis() - parsed.time) else 0L
                    } catch (_: Exception) { 0L }
                }

                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f).padding(end = 8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(CircleShape)
                                        .background(accentColor.copy(alpha = 0.15f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = item.personName.take(1).uppercase(),
                                        color = accentColor,
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Text(
                                            text = item.personName,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        Surface(
                                            color = accentColor.copy(alpha = 0.15f),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = if (item.isSettled) "SETTLED" else if (isGave) "LENA HAI" else "DENA HAI",
                                                color = accentColor,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                maxLines = 1,
                                                softWrap = false,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                            )
                                        }
                                    }

                                    // 7d+ Pending / 15d+ Overdue Badge
                                    if (!item.isSettled && daysOld >= 7L) {
                                        val is15Plus = daysOld >= 15L
                                        val badgeColor = if (is15Plus) Color(0xFFEF4444) else Color(0xFFF59E0B)
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Surface(
                                            color = badgeColor.copy(alpha = 0.15f),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = if (is15Plus) "15d+ Overdue (${daysOld}d)" else "7d+ Pending (${daysOld}d)",
                                                color = badgeColor,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                maxLines = 1,
                                                softWrap = false,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }

                                    Text(
                                        text = buildString {
                                            if (item.note.isNotBlank()) append("${item.note} • ")
                                            append(item.date)
                                            if (item.phone.isNotBlank()) append(" • 📞 ${item.phone}")
                                        },
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = formatInr(if (item.isSettled) item.amount else pendingAmt),
                                    color = accentColor,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1
                                )
                                if (item.paidAmount > 0.0 && !item.isSettled) {
                                    Text(
                                        text = "Paid ${formatInr(item.paidAmount)} / ${formatInr(item.amount)}",
                                        color = Color(0xFF10B981),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        if (!item.isSettled) {
                            // Row 1: Smart WhatsApp Reminder (+ Pay UPI for Dena Hai / GOT)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = { whatsappTarget = item },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF25D366)),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 44.dp)
                                        .testTag("udhaar_whatsapp_btn_${item.id}")
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(Color.White),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            painter = painterResource(id = R.drawable.ic_whatsapp),
                                            contentDescription = stringResource(R.string.udhaar_whatsapp_btn),
                                            tint = Color.Unspecified,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(R.string.udhaar_whatsapp_btn),
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }

                                if (!isGave) {
                                    Button(
                                        onClick = { payUpiDialogTarget = item },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 44.dp)
                                            .testTag("udhaar_pay_upi_${item.id}")
                                    ) {
                                        Icon(Icons.Default.Payment, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "Pay UPI",
                                            color = Color.White,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            // Row 2: Part Pay + Mark Paid + Call & Delete
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = { partPayTarget = item },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, Color(0xFFF59E0B)),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 44.dp)
                                        .testTag("udhaar_part_pay_${item.id}")
                                ) {
                                    Text(
                                        text = "Part Pay",
                                        color = Color(0xFFD97706),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }

                                OutlinedButton(
                                    onClick = {
                                        viewModel.toggleUdhaarSettled(item, recordInLedger = true)
                                        Toast.makeText(context, "Hisab Settled & added to Ledger!", Toast.LENGTH_SHORT).show()
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, Color(0xFF2563EB)),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 44.dp)
                                ) {
                                    Text(
                                        text = "Mark Paid",
                                        color = Color(0xFF2563EB),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }

                                if (item.phone.isNotBlank()) {
                                    IconButton(
                                        onClick = {
                                            try {
                                                context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${item.phone}")))
                                            } catch (_: Exception) {}
                                        },
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF2563EB).copy(alpha = 0.12f))
                                    ) {
                                        Icon(Icons.Default.Call, contentDescription = "Call", tint = Color(0xFF2563EB), modifier = Modifier.size(16.dp))
                                    }
                                }

                                IconButton(
                                    onClick = { viewModel.deleteUdhaarEntry(item.id) },
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFEF4444).copy(alpha = 0.12f))
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color(0xFFEF4444), modifier = Modifier.size(16.dp))
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = { viewModel.toggleUdhaarSettled(item, recordInLedger = false) },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                                ) {
                                    Text("Reopen Hisab", fontSize = 12.sp, maxLines = 1, softWrap = false)
                                }
                                IconButton(
                                    onClick = { viewModel.deleteUdhaarEntry(item.id) },
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFEF4444).copy(alpha = 0.12f))
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color(0xFFEF4444), modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
        }
        }
    }

    if (showAddDialog) {
        val dialogScope = rememberCoroutineScope()
        var name by remember { mutableStateOf("") }
        var phone by remember { mutableStateOf("") }
        var amountStr by remember { mutableStateOf("") }
        var note by remember { mutableStateOf("") }
        var locationTag by remember { mutableStateOf("") }
        var type by remember { mutableStateOf(defaultDialogType) }

        var showContactPicker by remember { mutableStateOf(false) }
        var isLoadingContacts by remember { mutableStateOf(false) }
        var contactsList by remember { mutableStateOf<List<PhoneContactItem>>(emptyList()) }
        var contactSearchQuery by remember { mutableStateOf("") }
        var isDetectingUdhaarLocation by remember { mutableStateOf(false) }

        fun openContactsPicker() {
            dialogScope.launch {
                isLoadingContacts = true
                showContactPicker = true
                contactsList = DeviceHelpers.loadPhoneContacts(context)
                isLoadingContacts = false
            }
        }

        val contactsPermissionLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission()
        ) { granted ->
            if (granted || DeviceHelpers.hasReadContactsPermission(context)) {
                openContactsPicker()
            } else {
                Toast.makeText(
                    context,
                    "Contacts permission denied. You can enter Name & Mobile manually.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

        fun detectUdhaarLocation() {
            if (isDetectingUdhaarLocation) return
            dialogScope.launch {
                isDetectingUdhaarLocation = true
                when (val res = DeviceHelpers.detectCurrentAreaOrCity(context)) {
                    is LocationDetectResult.Success -> {
                        locationTag = res.locationText
                        Toast.makeText(context, "Location detected: ${res.locationText}", Toast.LENGTH_SHORT).show()
                    }
                    is LocationDetectResult.Error -> {
                        Toast.makeText(context, res.message, Toast.LENGTH_SHORT).show()
                    }
                }
                isDetectingUdhaarLocation = false
            }
        }

        val udhaarLocationPermLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestMultiplePermissions()
        ) { grants ->
            val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                    grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
                    DeviceHelpers.hasLocationPermission(context)
            if (granted) {
                detectUdhaarLocation()
            } else {
                Toast.makeText(
                    context,
                    "Location permission denied. You can type location manually.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    if (type == "GAVE") "Add Udhaar (Paisa Lena Hai)" else "Add Udhaar (Paisa Dena Hai)",
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = type == "GAVE",
                            onClick = { type = "GAVE" },
                            label = { Text("Lena Hai (Gave)", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = type == "GOT",
                            onClick = { type = "GOT" },
                            label = { Text("Dena Hai (Got)", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Pick from Contacts button (auto-fills Name & 10-digit Mobile)
                    OutlinedButton(
                        onClick = {
                            if (DeviceHelpers.hasReadContactsPermission(context)) {
                                openContactsPicker()
                            } else {
                                contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Color(0xFF2563EB)),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("udhaar_pick_contacts_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Contacts,
                            contentDescription = "Pick from Contacts",
                            tint = Color(0xFF2563EB),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Pick from Contacts",
                            color = Color(0xFF2563EB),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Dost / Customer ka Naam") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = amountStr,
                        onValueChange = { amountStr = com.rahuldevmurari.expensepro.util.MoneyAndDateUtils.sanitizeDecimalInput(it) },
                        label = { Text("Amount (₹)") },
                        keyboardOptions = KeyboardOptions(
                            capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                            autoCorrectEnabled = false,
                            keyboardType = KeyboardType.Decimal,
                            imeAction = androidx.compose.ui.text.input.ImeAction.Next
                        ),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it.filter { ch -> ch.isDigit() || ch == '+' || ch == '-' || ch == ' ' }.take(18) },
                        label = { Text("WhatsApp / Mobile Number (Optional)") },
                        keyboardOptions = KeyboardOptions(
                            capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                            autoCorrectEnabled = false,
                            keyboardType = KeyboardType.Phone,
                            imeAction = androidx.compose.ui.text.input.ImeAction.Next
                        ),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("Kis liye? (e.g. Dinner Split, Cash Udhaar)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = locationTag,
                            onValueChange = { locationTag = it },
                            label = { Text("Location (Optional)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalIconButton(
                            onClick = {
                                if (DeviceHelpers.hasLocationPermission(context)) {
                                    detectUdhaarLocation()
                                } else {
                                    udhaarLocationPermLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.ACCESS_FINE_LOCATION,
                                            Manifest.permission.ACCESS_COARSE_LOCATION
                                        )
                                    )
                                }
                            },
                            enabled = !isDetectingUdhaarLocation,
                            shape = RoundedCornerShape(12.dp),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = Color(0xFF2563EB).copy(alpha = 0.14f),
                                contentColor = Color(0xFF2563EB)
                            ),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("udhaar_detect_location_button")
                        ) {
                            if (isDetectingUdhaarLocation) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = Color(0xFF2563EB)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.MyLocation,
                                    contentDescription = "Detect GPS Location",
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val amt = amountStr.toDoubleOrNull() ?: 0.0
                        if (name.isNotBlank() && amt > 0) {
                            val today = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
                            val finalNote = when {
                                note.isNotBlank() && locationTag.isNotBlank() -> "$note ($locationTag)"
                                locationTag.isNotBlank() -> locationTag
                                else -> note
                            }
                            viewModel.addUdhaarEntry(name.trim(), phone.trim(), amt, type, finalNote, today)
                            showAddDialog = false
                        } else {
                            Toast.makeText(context, "Naam aur valid amount enter karein", Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (type == "GAVE") Color(0xFF10B981) else Color(0xFFEF4444)
                    )
                ) {
                    Text("Save Hisab", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text("Cancel")
                }
            }
        )

        // Searchable Phone Contacts Picker Dialog
        if (showContactPicker) {
            val filteredContacts = remember(contactsList, contactSearchQuery) {
                val q = contactSearchQuery.trim()
                if (q.isEmpty()) contactsList
                else contactsList.filter {
                    it.name.contains(q, ignoreCase = true) ||
                            it.phone.contains(q, ignoreCase = true) ||
                            it.rawPhone.contains(q, ignoreCase = true)
                }
            }

            Dialog(onDismissRequest = { showContactPicker = false }) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 300.dp, max = 520.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Contacts,
                                    contentDescription = null,
                                    tint = Color(0xFF2563EB),
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Select Contact",
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            IconButton(
                                onClick = { showContactPicker = false },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Close", modifier = Modifier.size(18.dp))
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        OutlinedTextField(
                            value = contactSearchQuery,
                            onValueChange = { contactSearchQuery = it },
                            placeholder = { Text("Search name or phone...", fontSize = 13.sp) },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("contact_picker_search")
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        if (isLoadingContacts) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = Color(0xFF2563EB))
                            }
                        } else if (filteredContacts.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (contactsList.isEmpty()) "No contacts found on device." else "No matching contact found.",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 13.sp
                                )
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                items(filteredContacts, key = { "${it.name}|${it.phone}" }) { contact ->
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                name = contact.name
                                                phone = contact.phone
                                                showContactPicker = false
                                                contactSearchQuery = ""
                                                Toast.makeText(
                                                    context,
                                                    "Selected ${contact.name} (${contact.phone})",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(36.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(0xFF2563EB).copy(alpha = 0.15f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = contact.name.take(1).uppercase(),
                                                    color = Color(0xFF2563EB),
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = contact.name,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = contact.phone,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    fontSize = 12.sp,
                                                    maxLines = 1
                                                )
                                            }
                                            Icon(
                                                imageVector = Icons.Default.ChevronRight,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSplitBillDialog) {
        EnhancedSplitBillDialog(
            onDismiss = { showSplitBillDialog = false },
            onCreateSplits = { totalAmt, note, splits ->
                viewModel.addGroupSplitUdhaar(totalAmt, note, splits)
            }
        )
    }

    partPayTarget?.let { target ->
        PartPayUdhaarDialog(
            entry = target,
            onDismiss = { partPayTarget = null },
            onConfirmPartPay = { paidNow, note, recordInLedger ->
                viewModel.recordUdhaarPartialPayment(target, paidNow, note, recordInLedger)
                Toast.makeText(context, "Part payment of ${formatInr(paidNow)} recorded!", Toast.LENGTH_SHORT).show()
            }
        )
    }

    whatsappTarget?.let { target ->
        WhatsAppLanguagePickerDialog(
            entry = target,
            userName = userName,
            myUpiId = myUpiId,
            onSaveMyUpiId = { viewModel.updateMyUpiId(it) },
            onDismiss = { whatsappTarget = null }
        )
    }

    payUpiDialogTarget?.let { target ->
        LaunchUpiPayDialog(
            entry = target,
            onDismiss = { payUpiDialogTarget = null },
            onUpiLaunched = { attemptedAmt ->
                payUpiDialogTarget = null
                pendingUpiReturn = target to attemptedAmt
            }
        )
    }

    if (showUpiConfirmAfterReturn && pendingUpiReturn != null) {
        val (target, attemptedAmt) = pendingUpiReturn!!
        UpiPaymentConfirmDialog(
            entry = target,
            attemptedAmount = attemptedAmt,
            onDismiss = {
                showUpiConfirmAfterReturn = false
                pendingUpiReturn = null
            },
            onMarkFullyPaid = {
                viewModel.toggleUdhaarSettled(target, recordInLedger = true)
                Toast.makeText(context, "UPI Payment marked Paid & logged!", Toast.LENGTH_SHORT).show()
                showUpiConfirmAfterReturn = false
                pendingUpiReturn = null
            },
            onRecordPartial = {
                viewModel.recordUdhaarPartialPayment(target, attemptedAmt, "UPI Payment", true)
                Toast.makeText(context, "UPI Part Payment recorded!", Toast.LENGTH_SHORT).show()
                showUpiConfirmAfterReturn = false
                pendingUpiReturn = null
            }
        )
    }

    if (showUdhaarDateRangeDialog) {
        FinanceDateRangeDialog(
            initialStartDate = udhaarStartDate,
            initialEndDate = udhaarEndDate,
            onDismiss = { showUdhaarDateRangeDialog = false },
            onApplyRange = { start, end ->
                udhaarStartDate = start
                udhaarEndDate = end
                showUdhaarDateRangeDialog = false
            },
            onClearRange = {
                udhaarStartDate = null
                udhaarEndDate = null
                showUdhaarDateRangeDialog = false
            }
        )
    }
}

// ============================================================================
