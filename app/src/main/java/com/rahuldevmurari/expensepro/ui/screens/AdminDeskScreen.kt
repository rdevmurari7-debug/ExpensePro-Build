package com.rahuldevmurari.expensepro.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.rahuldevmurari.expensepro.R
import com.rahuldevmurari.expensepro.data.model.AppSubscriptionConfig
import com.rahuldevmurari.expensepro.data.model.CustomPlan
import com.rahuldevmurari.expensepro.data.model.PaymentRecord
import com.rahuldevmurari.expensepro.data.model.UserSubscriptionProfile
import com.rahuldevmurari.expensepro.ui.components.formatInr
import com.rahuldevmurari.expensepro.ui.viewmodel.ExpenseViewModel
import com.rahuldevmurari.expensepro.util.ImageCompressorUtil
import com.rahuldevmurari.expensepro.util.OfflineMediaSyncWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun AdminDeskScreen(viewModel: ExpenseViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isAdmin = viewModel.isCurrentUserAdmin()

    BackHandler { viewModel.navigateTo("more") }

    if (!isAdmin) {
        LaunchedEffect(Unit) { viewModel.navigateTo("more") }
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = stringResource(R.string.admin_access_denied),
                color = MaterialTheme.colorScheme.error,
                fontWeight = FontWeight.Bold
            )
        }
        return
    }

    val config by viewModel.subscriptionConfig.collectAsState()
    val allUsers by viewModel.allUsersForAdmin.collectAsState()
    val allPaymentRecords by viewModel.allPaymentRecordsForAdmin.collectAsState()

    // 0 = Users & Subscriptions, 1 = Payments & Billing, 2 = Custom Plans & UPI, 3 = User Health
    var activeTab by remember { mutableIntStateOf(0) }
    var userSearch by remember { mutableStateOf("") }
    var userFilter by remember { mutableStateOf("ALL") } // ALL, PAID, FREE, EXPIRING, EXPIRED
    var paymentFilter by remember { mutableStateOf("PENDING") } // PENDING, VERIFIED, REJECTED, ALL

    // Dialog states
    var managingUser by remember { mutableStateOf<UserSubscriptionProfile?>(null) }
    var paymentEditorRecord by remember { mutableStateOf<PaymentRecord?>(null) }
    var paymentEditorPreselectedUser by remember { mutableStateOf<UserSubscriptionProfile?>(null) }
    var showPaymentEditor by remember { mutableStateOf(false) }
    var rejectingRecord by remember { mutableStateOf<PaymentRecord?>(null) }
    var editingPlan by remember { mutableStateOf<CustomPlan?>(null) }
    var showPlanEditor by remember { mutableStateOf(false) }
    var deletingPlan by remember { mutableStateOf<CustomPlan?>(null) }

    // Admin UPI / WhatsApp / QR State
    var adminUpiId by remember(config) { mutableStateOf(config.adminUpiId) }
    var adminWhatsApp by remember(config) { mutableStateOf(config.adminWhatsAppNumber) }
    var adminQrUrl by remember(config) { mutableStateOf(config.adminQrCloudUrl) }
    var isUploadingQr by remember { mutableStateOf(false) }

    val qrPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            isUploadingQr = true
            scope.launch {
                val compressed = withContext(Dispatchers.IO) {
                    ImageCompressorUtil.compressAndSaveImageUri(
                        context = context,
                        sourceUri = uri,
                        module = OfflineMediaSyncWorker.MODULE_ADMIN_QR,
                        targetBaseName = "admin_qr"
                    )
                }
                if (compressed == null) {
                    isUploadingQr = false
                    Toast.makeText(context, context.getString(R.string.admin_qr_process_failed), Toast.LENGTH_SHORT).show()
                } else {
                    viewModel.uploadAdminQrImage(compressed.file) { ok, msg ->
                        isUploadingQr = false
                        if (ok) {
                            adminQrUrl = msg
                            Toast.makeText(context, context.getString(R.string.admin_qr_uploaded_toast), Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }
        }
    }

    val pendingPayCount = remember(allPaymentRecords) {
        allPaymentRecords.count { it.status.equals("PENDING", ignoreCase = true) }
    }
    val totalCollected = remember(allPaymentRecords) {
        allPaymentRecords.filter { it.status.equals("VERIFIED", ignoreCase = true) }.sumOf { it.amount }
    }
    val thisMonthCollected = remember(allPaymentRecords) {
        val nowCal = Calendar.getInstance()
        val y = nowCal.get(Calendar.YEAR)
        val m = nowCal.get(Calendar.MONTH)
        val tmp = Calendar.getInstance()
        allPaymentRecords.filter { rec ->
            if (!rec.status.equals("VERIFIED", ignoreCase = true)) return@filter false
            tmp.timeInMillis = rec.paymentDate
            tmp.get(Calendar.YEAR) == y && tmp.get(Calendar.MONTH) == m
        }.sumOf { it.amount }
    }

    val dateFmt = remember { SimpleDateFormat("dd MMM yy", Locale.US) }
    val orderedPlans = remember(config) { config.orderedPlans() }

    fun publishPlansList(updatedPlans: List<CustomPlan>) {
        val normalized = updatedPlans.mapIndexed { i, p -> p.copy(orderIndex = i) }
        val updatedConfig = config.copy(
            plans = normalized,
            featureMatrix = AppSubscriptionConfig.deriveMatrixFromPlans(normalized)
        )
        viewModel.saveAdminPlanConfig(updatedConfig)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("admin_desk_screen"),
        contentPadding = PaddingValues(bottom = 36.dp)
    ) {
        item(key = "admin_header") {
            SubScreenHeader(
                title = stringResource(R.string.admin_desk_title),
                subtitle = stringResource(R.string.admin_desk_subtitle),
                onBack = { viewModel.navigateTo("more") }
            )
        }

        // 4-Tab Switcher: 0 = Users, 1 = Payments, 2 = Custom Plans & UPI, 3 = Health
        item(key = "admin_tabs") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(4.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    0 to "${stringResource(R.string.admin_tab_users)} (${allUsers.size})",
                    1 to "${stringResource(R.string.admin_tab_payments)} ($pendingPayCount)",
                    2 to stringResource(R.string.admin_tab_plans),
                    3 to stringResource(R.string.admin_tab_health)
                ).forEach { (idx, label) ->
                    val sel = activeTab == idx
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minWidth = 84.dp, minHeight = 40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (sel) MaterialTheme.colorScheme.primary else Color.Transparent)
                            .clickable { activeTab = idx }
                            .padding(vertical = 10.dp, horizontal = 12.dp)
                            .testTag("admin_tab_$idx"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        when (activeTab) {
            0 -> {
                // TAB 0: USERS & SUBSCRIPTIONS
                item(key = "admin_user_search_filters") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = userSearch,
                            onValueChange = { userSearch = it },
                            label = { Text(stringResource(R.string.admin_search_users_hint)) },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_user_search_input")
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                "ALL" to stringResource(R.string.admin_filter_all),
                                "PAID" to stringResource(R.string.admin_filter_active_paid),
                                "FREE" to stringResource(R.string.admin_filter_free),
                                "EXPIRING" to stringResource(R.string.admin_filter_expiring_soon),
                                "EXPIRED" to stringResource(R.string.admin_filter_expired)
                            ).forEach { (key, label) ->
                                FilterChip(
                                    selected = userFilter == key,
                                    onClick = { userFilter = key },
                                    label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                                )
                            }
                        }
                    }
                }

                val nowMs = System.currentTimeMillis()
                val filteredUsers = allUsers.filter { u ->
                    val q = userSearch.trim()
                    val matchesSearch = q.isBlank() ||
                        u.displayName.contains(q, ignoreCase = true) ||
                        u.email.contains(q, ignoreCase = true) ||
                        u.uid.contains(q, ignoreCase = true) ||
                        u.planName.contains(q, ignoreCase = true)
                    val matchesChip = when (userFilter) {
                        "PAID" -> !u.isDefaultFreePlan(config) && !u.isExpired(nowMs, config)
                        "FREE" -> u.isDefaultFreePlan(config) && !u.isAdmin()
                        "EXPIRING" -> u.isExpiringSoon(nowMs, withinDays = 7, config = config)
                        "EXPIRED" -> u.isExpired(nowMs, config)
                        else -> true
                    }
                    matchesSearch && matchesChip
                }

                items(filteredUsers, key = { "usr_${it.uid}" }) { u ->
                    val effName = u.effectivePlanName(nowMs, config)
                    val isExp = u.isExpired(nowMs, config)
                    val isSoon = u.isExpiringSoon(nowMs, withinDays = 7, config = config)
                    val badgeColor = when {
                        u.isAdmin() -> Color(0xFF8B5CF6)
                        isExp -> Color(0xFFEF4444)
                        isSoon -> Color(0xFFF59E0B)
                        !u.isDefaultFreePlan(config) -> Color(0xFF2563EB)
                        else -> Color(0xFF64748B)
                    }
                    val expText = when {
                        u.isAdmin() -> stringResource(R.string.plan_status_admin_unlimited)
                        isExp -> stringResource(R.string.plan_status_expired)
                        u.isDefaultFreePlan(config) -> stringResource(R.string.plan_status_free_tier)
                        u.expiryTimestamp == null -> stringResource(R.string.plan_status_lifetime)
                        else -> stringResource(R.string.plan_status_valid_till, dateFmt.format(Date(u.expiryTimestamp)))
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 5.dp)
                            .clickable { managingUser = u }
                            .testTag("admin_user_card_${u.uid}")
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(
                                        text = u.displayName.ifBlank { u.email },
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = u.email,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Surface(color = badgeColor.copy(alpha = 0.16f), shape = RoundedCornerShape(8.dp)) {
                                        Text(
                                            text = effName,
                                            color = badgeColor,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                    Text(text = expText, color = badgeColor, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "UID: ${u.uid.take(12)}…",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 10.sp
                                    )
                                    IconButton(
                                        onClick = {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                            cm?.setPrimaryClip(ClipData.newPlainText("User UID", u.uid))
                                            Toast.makeText(context, context.getString(R.string.admin_uid_copied_toast), Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(Icons.Default.ContentCopy, contentDescription = stringResource(R.string.action_copy), modifier = Modifier.size(13.dp))
                                    }
                                }
                                if (u.lastPaymentAmount > 0.0) {
                                    val lpDate = u.lastPaymentDate?.let { dateFmt.format(Date(it)) } ?: ""
                                    Text(
                                        text = stringResource(R.string.admin_last_payment_fmt, u.lastPaymentAmount.toInt(), lpDate),
                                        color = Color(0xFF10B981),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                // TAB 1: PAYMENTS & BILLING
                item(key = "admin_revenue_summary") {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AdminRevenueTile(
                                    label = stringResource(R.string.admin_rev_total_collected),
                                    value = formatInr(totalCollected),
                                    accent = Color(0xFF10B981),
                                    modifier = Modifier.weight(1f)
                                )
                                AdminRevenueTile(
                                    label = stringResource(R.string.admin_rev_this_month),
                                    value = formatInr(thisMonthCollected),
                                    accent = Color(0xFF2563EB),
                                    modifier = Modifier.weight(1f)
                                )
                                AdminRevenueTile(
                                    label = stringResource(R.string.admin_rev_pending_count),
                                    value = pendingPayCount.toString(),
                                    accent = Color(0xFFF59E0B),
                                    modifier = Modifier.weight(0.85f)
                                )
                            }

                            Button(
                                onClick = {
                                    paymentEditorRecord = null
                                    paymentEditorPreselectedUser = null
                                    showPaymentEditor = true
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 46.dp)
                                    .testTag("admin_add_manual_payment_btn")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.admin_add_manual_payment_btn), color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                item(key = "admin_pay_filters") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "PENDING" to "${stringResource(R.string.payment_status_pending)} ($pendingPayCount)",
                            "VERIFIED" to stringResource(R.string.payment_status_verified),
                            "REJECTED" to stringResource(R.string.payment_status_rejected),
                            "ALL" to "${stringResource(R.string.admin_filter_all)} (${allPaymentRecords.size})"
                        ).forEach { (key, label) ->
                            FilterChip(
                                selected = paymentFilter == key,
                                onClick = { paymentFilter = key },
                                label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                            )
                        }
                    }
                }

                val shownRecords = allPaymentRecords.filter { rec ->
                    paymentFilter == "ALL" || rec.status.equals(paymentFilter, ignoreCase = true)
                }

                if (shownRecords.isEmpty()) {
                    item(key = "admin_pay_empty") {
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.admin_no_payments),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(20.dp)
                            )
                        }
                    }
                } else {
                    items(shownRecords, key = { "pay_${it.paymentId}" }) { rec ->
                        val statusColor = when (rec.status.uppercase(Locale.US)) {
                            "VERIFIED" -> Color(0xFF10B981)
                            "REJECTED" -> Color(0xFFEF4444)
                            else -> Color(0xFFF59E0B)
                        }
                        val validityText = if (rec.validityDays < 0) {
                            stringResource(R.string.admin_validity_lifetime)
                        } else {
                            "${rec.validityDays}d"
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 5.dp)
                                .testTag("admin_payment_card_${rec.paymentId}")
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = rec.userName.ifBlank { rec.userEmail },
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = rec.userEmail,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontSize = 11.sp
                                        )
                                    }
                                    Surface(color = statusColor.copy(alpha = 0.16f), shape = RoundedCornerShape(8.dp)) {
                                        Text(
                                            text = rec.status,
                                            color = statusColor,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }

                                Text(
                                    text = "${rec.planName.ifBlank { rec.planId }} ($validityText) • ${formatInr(rec.amount)} • ${rec.paymentMode}",
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = dateFmt.format(Date(rec.paymentDate)) +
                                        if (rec.utrOrRef.isNotBlank()) " • UTR: ${rec.utrOrRef}" else "",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp
                                )
                                if (rec.notes.isNotBlank()) {
                                    Text(text = rec.notes, color = statusColor, fontSize = 11.sp)
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (rec.status.equals("PENDING", ignoreCase = true)) {
                                        Button(
                                            onClick = {
                                                viewModel.approvePaymentRecordByAdmin(rec) { ok, msg ->
                                                    Toast.makeText(
                                                        context,
                                                        if (ok) context.getString(R.string.admin_payment_approved_toast, rec.planName) else msg,
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                            modifier = Modifier
                                                .weight(1.3f)
                                                .testTag("admin_approve_pay_${rec.paymentId}")
                                        ) {
                                            Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(stringResource(R.string.admin_approve_activate_btn), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                        }
                                        OutlinedButton(
                                            onClick = { rejectingRecord = rec },
                                            border = BorderStroke(1.dp, Color(0xFFEF4444)),
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                            modifier = Modifier.weight(0.8f)
                                        ) {
                                            Text(stringResource(R.string.admin_reject_btn), color = Color(0xFFEF4444), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            paymentEditorRecord = rec
                                            paymentEditorPreselectedUser = null
                                            showPaymentEditor = true
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.action_edit), modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(stringResource(R.string.action_edit), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            3 -> {
                item(key = "admin_user_health_content") {
                    AdminUserHealthContent(
                        users = allUsers,
                        onSendTestPush = { user, onResult ->
                            viewModel.sendAdminTestPush(user, onResult)
                        }
                    )
                }
            }

            else -> {
                // TAB 2: CUSTOM PLANS & UPI
                item(key = "admin_create_plan_cta") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.admin_custom_plans_header, orderedPlans.size),
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Button(
                            onClick = {
                                editingPlan = null
                                showPlanEditor = true
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("admin_create_plan_btn")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.admin_create_new_plan_btn), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                itemsIndexed(orderedPlans, key = { _, p -> "plan_${p.planId}" }) { idx, plan ->
                    val accent = planAccentForIndex(idx, plan)
                    val enabledCount = plan.features.values.count { it }
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 5.dp)
                            .testTag("admin_plan_card_${plan.planId}")
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                                    Text(plan.name, color = accent, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                                    Surface(
                                        color = if (plan.isActive) Color(0xFF10B981).copy(alpha = 0.16f) else Color(0xFF64748B).copy(alpha = 0.2f),
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = if (plan.isActive) stringResource(R.string.plan_badge_active) else stringResource(R.string.admin_plan_inactive_badge),
                                            color = if (plan.isActive) Color(0xFF10B981) else Color(0xFF64748B),
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = if (plan.isDefaultFree) {
                                        stringResource(R.string.plan_price_free)
                                    } else {
                                        "${com.rahuldevmurari.expensepro.util.MoneyAndDateUtils.formatInrSmart(plan.monthlyPrice)}/m • ${com.rahuldevmurari.expensepro.util.MoneyAndDateUtils.formatInrSmart(plan.yearlyPrice)}/y"
                                    },
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (plan.tagline.isNotBlank()) {
                                Text(plan.tagline, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.admin_plan_features_count, enabledCount),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = {
                                            if (idx > 0) {
                                                val mutable = orderedPlans.toMutableList()
                                                val item = mutable.removeAt(idx)
                                                mutable.add(idx - 1, item)
                                                publishPlansList(mutable)
                                            }
                                        },
                                        enabled = idx > 0
                                    ) {
                                        Icon(Icons.Default.ArrowUpward, contentDescription = stringResource(R.string.admin_plan_move_up), modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(
                                        onClick = {
                                            if (idx < orderedPlans.lastIndex) {
                                                val mutable = orderedPlans.toMutableList()
                                                val item = mutable.removeAt(idx)
                                                mutable.add(idx + 1, item)
                                                publishPlansList(mutable)
                                            }
                                        },
                                        enabled = idx < orderedPlans.lastIndex
                                    ) {
                                        Icon(Icons.Default.ArrowDownward, contentDescription = stringResource(R.string.admin_plan_move_down), modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(
                                        onClick = {
                                            editingPlan = plan
                                            showPlanEditor = true
                                        }
                                    ) {
                                        Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.action_edit), tint = Color(0xFF2563EB), modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(
                                        onClick = { deletingPlan = plan },
                                        enabled = !plan.isDefaultFree
                                    ) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = stringResource(R.string.action_delete),
                                            tint = if (plan.isDefaultFree) MaterialTheme.colorScheme.outline else Color(0xFFEF4444),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Admin UPI, WhatsApp & QR Settings Card
                item(key = "admin_upi_card") {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, Color(0xFF2563EB).copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = stringResource(R.string.admin_payment_settings_title),
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            OutlinedTextField(
                                value = adminUpiId,
                                onValueChange = { adminUpiId = it },
                                label = { Text(stringResource(R.string.admin_upi_id_label)) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = adminWhatsApp,
                                onValueChange = { adminWhatsApp = it.filter { ch -> ch.isDigit() || ch == '+' }.take(15) },
                                label = { Text(stringResource(R.string.admin_whatsapp_label)) },
                                keyboardOptions = KeyboardOptions(
                                    capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                                    autoCorrectEnabled = false,
                                    keyboardType = KeyboardType.Phone,
                                    imeAction = androidx.compose.ui.text.input.ImeAction.Done
                                ),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                if (adminQrUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = adminQrUrl,
                                        contentDescription = stringResource(R.string.upgrade_admin_qr_desc),
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .size(72.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color.White)
                                            .padding(4.dp)
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        qrPhotoPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    enabled = !isUploadingQr,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("admin_upload_qr_btn")
                                ) {
                                    if (isUploadingQr) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(stringResource(R.string.admin_uploading_qr))
                                    } else {
                                        Icon(Icons.Default.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(stringResource(R.string.admin_upload_qr_btn), fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            Button(
                                onClick = {
                                    viewModel.saveAdminPlanConfig(
                                        config.copy(
                                            adminUpiId = adminUpiId.trim(),
                                            adminWhatsAppNumber = adminWhatsApp.trim(),
                                            adminQrCloudUrl = adminQrUrl.trim()
                                        )
                                    )
                                    Toast.makeText(context, context.getString(R.string.admin_config_saved_toast), Toast.LENGTH_SHORT).show()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("admin_save_config_btn")
                            ) {
                                Icon(Icons.Default.Save, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.admin_save_config_btn), color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }

    // Dialogs
    managingUser?.let { target ->
        AdminManageUserDialog(
            user = target,
            config = config,
            onDismiss = { managingUser = null },
            onRecordPaymentForUser = { u ->
                managingUser = null
                paymentEditorRecord = null
                paymentEditorPreselectedUser = u
                showPaymentEditor = true
            },
            onSave = { planId, planName, expiryMs, overrides ->
                viewModel.updateUserSubscriptionByAdmin(target.uid, planId, planName, expiryMs, overrides)
                managingUser = null
                Toast.makeText(context, context.getString(R.string.admin_user_updated_toast, planName), Toast.LENGTH_SHORT).show()
            }
        )
    }

    if (showPaymentEditor) {
        AdminPaymentEditorDialog(
            existingRecord = paymentEditorRecord,
            preselectedUser = paymentEditorPreselectedUser,
            allUsers = allUsers,
            config = config,
            onDismiss = { showPaymentEditor = false },
            onSave = { record, activate ->
                viewModel.saveOrUpdatePaymentRecordByAdmin(record, activateUserPlan = activate) { ok, msg ->
                    Toast.makeText(
                        context,
                        if (ok) context.getString(R.string.admin_payment_saved_toast) else msg,
                        Toast.LENGTH_SHORT
                    ).show()
                }
                showPaymentEditor = false
            }
        )
    }

    rejectingRecord?.let { rec ->
        var reason by remember(rec.paymentId) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { rejectingRecord = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(stringResource(R.string.admin_reject_payment_title), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${rec.userEmail} • ${formatInr(rec.amount)}", fontSize = 12.sp)
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text(stringResource(R.string.admin_reject_reason_label)) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.rejectPaymentRecordByAdmin(rec, reason.trim()) { _, _ ->
                            Toast.makeText(context, context.getString(R.string.admin_payment_rejected_toast), Toast.LENGTH_SHORT).show()
                        }
                        rejectingRecord = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                ) {
                    Text(stringResource(R.string.admin_reject_btn), color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { rejectingRecord = null }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }

    if (showPlanEditor) {
        AdminPlanEditorDialog(
            existingPlan = editingPlan,
            nextOrderIndex = orderedPlans.size,
            onDismiss = { showPlanEditor = false },
            onSave = { savedPlan ->
                val updated = if (orderedPlans.any { it.planId.equals(savedPlan.planId, ignoreCase = true) }) {
                    orderedPlans.map { if (it.planId.equals(savedPlan.planId, ignoreCase = true)) savedPlan else it }
                } else {
                    orderedPlans + savedPlan
                }
                publishPlansList(updated)
                showPlanEditor = false
                Toast.makeText(context, context.getString(R.string.admin_config_saved_toast), Toast.LENGTH_SHORT).show()
            }
        )
    }

    deletingPlan?.let { targetPlan ->
        AlertDialog(
            onDismissRequest = { deletingPlan = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(stringResource(R.string.admin_delete_plan_title), fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.admin_delete_plan_body, targetPlan.name), fontSize = 13.sp) },
            confirmButton = {
                Button(
                    onClick = {
                        val remaining = orderedPlans.filterNot { it.planId.equals(targetPlan.planId, ignoreCase = true) }
                        publishPlansList(remaining)
                        deletingPlan = null
                        Toast.makeText(context, context.getString(R.string.admin_config_saved_toast), Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                ) {
                    Text(stringResource(R.string.action_delete), color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingPlan = null }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }
}

@Composable
private fun AdminRevenueTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = accent.copy(alpha = 0.12f),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, color = accent, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(value, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
