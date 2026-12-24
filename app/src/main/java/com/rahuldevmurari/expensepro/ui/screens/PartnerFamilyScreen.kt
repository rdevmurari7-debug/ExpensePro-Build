package com.rahuldevmurari.expensepro.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rahuldevmurari.expensepro.R
import com.rahuldevmurari.expensepro.data.model.FamilyInvite
import com.rahuldevmurari.expensepro.data.model.TripSplitCalculator
import com.rahuldevmurari.expensepro.ui.components.formatInr
import com.rahuldevmurari.expensepro.ui.viewmodel.ExpenseViewModel
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@Composable
fun PartnerScreen(viewModel: ExpenseViewModel) {
    val context = LocalContext.current
    val transactions by viewModel.transactions.collectAsState()
    val familyCode by viewModel.familyCode.collectAsState()
    val activeGroup by viewModel.activeFamilyGroup.collectAsState()
    val profile by viewModel.currentUserProfile.collectAsState()
    val userName by viewModel.userName.collectAsState()
    val pendingFamilyInvites by viewModel.pendingFamilyInvites.collectAsState()
    val sentFamilyInvites by viewModel.sentFamilyInvites.collectAsState()
    val pendingDeepLinkInvite by viewModel.pendingDeepLinkInvite.collectAsState()
    val deepLinkInviteMessage by viewModel.deepLinkInviteMessage.collectAsState()
    val isLoading by viewModel.isFamilyActionLoading.collectAsState()

    BackHandler { viewModel.navigateTo("home") }

    var inviteEmail by remember { mutableStateOf("") }
    var selectedRelation by remember { mutableStateOf("Partner") }
    var joinCodeInput by remember { mutableStateOf("") }
    var createdEmailInviteForWhatsApp by remember { mutableStateOf<FamilyInvite?>(null) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameInput by remember { mutableStateOf("") }
    var showLeaveConfirm by remember { mutableStateOf(false) }
    var removingMemberUid by remember { mutableStateOf<Pair<String, String>?>(null) }

    LaunchedEffect(deepLinkInviteMessage) {
        val msg = deepLinkInviteMessage
        if (!msg.isNullOrBlank()) {
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            viewModel.dismissDeepLinkInviteDialog()
        }
    }

    val currentUid = profile.uid
    val isOwner = activeGroup != null && activeGroup?.ownerUid == currentUid
    val activePolicy = activeGroup?.editDeletePolicy?.ifBlank { "ALL_MEMBERS" } ?: "ALL_MEMBERS"

    var selectedMonthOffset by remember { mutableStateOf(0) }
    val selectedCal = remember(selectedMonthOffset) {
        Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, selectedMonthOffset)
        }
    }
    val selectedYm = remember(selectedCal) {
        SimpleDateFormat("yyyy-MM", Locale.US).format(selectedCal.time)
    }
    val selectedMonthLabel = remember(selectedCal) {
        SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(selectedCal.time)
    }

    val sharedTransactions = remember(transactions) {
        com.rahuldevmurari.expensepro.util.MoneyAndDateUtils.sortTransactionsDescending(
            transactions.filter { it.isFamilyScope }
        )
    }
    val monthSharedTransactions = remember(sharedTransactions, selectedYm) {
        sharedTransactions.filter { it.date.startsWith(selectedYm) }
    }
    val sharedIncome = remember(monthSharedTransactions) {
        monthSharedTransactions.filter { it.type == "Income" && !it.isTransferEntry }.sumOf { it.amount }
    }
    val sharedExpense = remember(monthSharedTransactions) {
        monthSharedTransactions.filter { it.type == "Expense" && !it.isTransferEntry }.sumOf { it.amount }
    }
    val familyNetBalance = remember(sharedIncome, sharedExpense) { sharedIncome - sharedExpense }

    val defaultHeadLabel = stringResource(R.string.family_role_owner)
    val memberContributions = remember(monthSharedTransactions, activeGroup, userName, defaultHeadLabel) {
        val map = linkedMapOf<String, Pair<Double, Double>>()
        val headName = userName.ifBlank { defaultHeadLabel }
        val groupMembers = activeGroup?.members.orEmpty()
        if (groupMembers.isNotEmpty()) {
            groupMembers.forEach { m ->
                val label = m.name.ifBlank { m.email.ifBlank { defaultHeadLabel } }
                map[label] = 0.0 to 0.0
            }
        } else {
            map[headName] = 0.0 to 0.0
        }
        monthSharedTransactions.filter { !it.isTransferEntry }.forEach { tx ->
            val who = tx.remarks.trim().ifBlank { headName }
            val cur = map[who] ?: (0.0 to 0.0)
            if (tx.type == "Income") map[who] = cur.first to (cur.second + tx.amount)
            else if (tx.type == "Expense") map[who] = (cur.first + tx.amount) to cur.second
        }
        map.entries.toList()
    }
    val familySettlementTransfers = remember(memberContributions) {
        TripSplitCalculator.computeFamilySettlement(
            memberContributions.associate { it.key to it.value.first }
        )
    }

    val relationOptions = listOf(
        "Partner" to stringResource(R.string.family_rel_partner),
        "Spouse" to stringResource(R.string.family_rel_spouse),
        "Parent" to stringResource(R.string.family_rel_parent),
        "Sibling" to stringResource(R.string.family_rel_sibling),
        "Family" to stringResource(R.string.family_rel_family)
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("partner_family_screen"),
        contentPadding = PaddingValues(bottom = 90.dp)
    ) {
        item(key = "partner_header") {
            SubScreenHeader(
                title = stringResource(R.string.family_hub_title),
                subtitle = stringResource(R.string.family_hub_subtitle),
                onBack = { viewModel.navigateTo("home") },
                actionButton = {
                    Button(
                        onClick = { viewModel.openAddTransactionSheet(prefilledScope = "family") },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("family_add_entry_btn")
                    ) {
                        Text(
                            text = stringResource(R.string.family_btn_add_entry),
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            )
        }

        // Unmissable Pending Incoming Family Invites Banner
        if (pendingFamilyInvites.isNotEmpty()) {
            item(key = "pending_invites_banner") {
                PendingFamilyInvitesBanner(
                    invites = pendingFamilyInvites,
                    isLoading = isLoading,
                    onAccept = { inv ->
                        viewModel.acceptFamilyInvite(inv) { ok, msg ->
                            Toast.makeText(
                                context,
                                if (ok) context.getString(R.string.family_toast_joined, inv.groupName) else msg,
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    onDecline = { inv ->
                        viewModel.declineFamilyInvite(inv) { _, _ ->
                            Toast.makeText(context, context.getString(R.string.family_toast_declined), Toast.LENGTH_SHORT).show()
                        }
                    }
                )
            }
        }

        // Active Family Group + KPI Summary Card
        item(key = "active_group_card") {
            val groupTitle = activeGroup?.name?.ifBlank { stringResource(R.string.family_default_group_name) }
                ?: stringResource(R.string.family_no_group_yet)
            val displayCode = activeGroup?.groupId?.ifBlank { familyCode } ?: familyCode

            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, Color(0xFF2563EB).copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF2563EB).copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Groups, contentDescription = null, tint = Color(0xFF2563EB))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = groupTitle,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (displayCode.isNotBlank()) {
                                        stringResource(R.string.family_group_code_status, displayCode, activeGroup?.members?.size ?: 1)
                                    } else {
                                        stringResource(R.string.family_group_auto_create_hint)
                                    },
                                    color = if (displayCode.isNotBlank()) Color(0xFF2563EB) else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        if (activeGroup != null) {
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                if (isOwner) {
                                    IconButton(
                                        onClick = {
                                            renameInput = activeGroup?.name.orEmpty()
                                            showRenameDialog = true
                                        },
                                        modifier = Modifier.testTag("family_rename_group_btn")
                                    ) {
                                        Icon(
                                            Icons.Default.Edit,
                                            contentDescription = stringResource(R.string.family_rename_group_title),
                                            tint = Color(0xFF2563EB)
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { showLeaveConfirm = true },
                                    modifier = Modifier.testTag("family_leave_group_btn")
                                ) {
                                    Icon(
                                        Icons.Default.ExitToApp,
                                        contentDescription = stringResource(R.string.family_leave_group_btn),
                                        tint = Color(0xFFEF4444)
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { selectedMonthOffset -= 1 },
                            modifier = Modifier.testTag("family_month_prev_btn")
                        ) {
                            Icon(Icons.Default.ChevronLeft, contentDescription = "Prev")
                        }
                        Text(
                            text = selectedMonthLabel,
                            color = Color(0xFF2563EB),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        IconButton(
                            onClick = { selectedMonthOffset += 1 },
                            modifier = Modifier.testTag("family_month_next_btn")
                        ) {
                            Icon(Icons.Default.ChevronRight, contentDescription = "Next")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FamilyKpiTile(
                            label = stringResource(R.string.family_kpi_expense),
                            value = formatInr(sharedExpense),
                            accent = Color(0xFFEF4444),
                            modifier = Modifier.weight(1f)
                        )
                        FamilyKpiTile(
                            label = stringResource(R.string.family_kpi_income),
                            value = formatInr(sharedIncome),
                            accent = Color(0xFF10B981),
                            modifier = Modifier.weight(1f)
                        )
                        FamilyKpiTile(
                            label = stringResource(R.string.family_kpi_net),
                            value = formatInr(familyNetBalance),
                            accent = Color(0xFF2563EB),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (activeGroup != null) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.family_policy_title),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(
                                        if (activePolicy == "CREATOR_ONLY") R.string.family_policy_creator_only
                                        else R.string.family_policy_all_members
                                    ),
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isOwner) {
                                Switch(
                                    checked = activePolicy == "CREATOR_ONLY",
                                    onCheckedChange = { creatorOnly ->
                                        val nextPolicy = if (creatorOnly) "CREATOR_ONLY" else "ALL_MEMBERS"
                                        viewModel.updateFamilyEditDeletePolicy(nextPolicy) { ok, msg ->
                                            Toast.makeText(
                                                context,
                                                if (ok) context.getString(R.string.family_policy_updated_toast) else msg,
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    },
                                    modifier = Modifier.testTag("family_policy_switch")
                                )
                            }
                        }
                    }
                }
            }
        }

        // Easy Invite & Join Card (Email Invite + Direct WhatsApp Deep Link + 6-Char Code Fallback)
        item(key = "invite_and_join_card") {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = stringResource(R.string.family_invite_section_title),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold
                    )

                    // Direct WhatsApp Invite CTA (generates 6-char code + deep link expensepro://join?code=XXXXXX)
                    Button(
                        onClick = {
                            viewModel.createWhatsAppFamilyInvite(relation = selectedRelation) { invite, err ->
                                if (invite != null) {
                                    shareFamilyInviteOnWhatsApp(context, invite)
                                } else {
                                    Toast.makeText(
                                        context,
                                        err ?: context.getString(R.string.family_invite_error_generic),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        },
                        enabled = !isLoading,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("family_invite_whatsapp_btn")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.family_btn_invite_whatsapp),
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

                    // Email Invite Flow
                    OutlinedTextField(
                        value = inviteEmail,
                        onValueChange = { inviteEmail = it },
                        label = { Text(stringResource(R.string.family_invite_email_label)) },
                        placeholder = { Text(stringResource(R.string.family_invite_email_placeholder)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("family_invite_email_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        relationOptions.take(3).forEach { (key, label) ->
                            FilterChip(
                                selected = selectedRelation == key,
                                onClick = { selectedRelation = key },
                                label = { Text(label, fontSize = 11.sp, maxLines = 1) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Button(
                        onClick = {
                            val cleanEmail = inviteEmail.trim().lowercase(Locale.US)
                            if (!cleanEmail.contains("@") || !cleanEmail.contains(".")) {
                                Toast.makeText(context, context.getString(R.string.family_invalid_email_toast), Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            viewModel.createEmailFamilyInvite(
                                recipientEmail = cleanEmail,
                                relation = selectedRelation
                            ) { invite, err ->
                                if (invite != null) {
                                    inviteEmail = ""
                                    createdEmailInviteForWhatsApp = invite
                                    Toast.makeText(
                                        context,
                                        context.getString(R.string.family_invite_sent_toast, cleanEmail),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                } else {
                                    Toast.makeText(
                                        context,
                                        err ?: context.getString(R.string.family_invite_error_generic),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        },
                        enabled = !isLoading,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("family_send_email_invite_btn")
                    ) {
                        Icon(Icons.Default.Send, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.family_btn_send_invite),
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

                    // 6-Digit Invite Code Fallback Box
                    Text(
                        text = stringResource(R.string.family_join_code_title),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = joinCodeInput,
                            onValueChange = { joinCodeInput = it.uppercase(Locale.US).filter { ch -> ch.isLetterOrDigit() }.take(8) },
                            label = { Text(stringResource(R.string.family_join_code_hint)) },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("family_join_code_input")
                        )
                        Button(
                            onClick = {
                                val cleaned = joinCodeInput.trim()
                                if (cleaned.length < 4) {
                                    Toast.makeText(context, context.getString(R.string.family_join_code_invalid), Toast.LENGTH_SHORT).show()
                                    return@Button
                                }
                                viewModel.lookupFamilyInviteByCode(cleaned) { inv, _ ->
                                    if (inv != null) joinCodeInput = ""
                                }
                            },
                            enabled = !isLoading,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .heightIn(min = 52.dp)
                                .testTag("family_verify_code_btn")
                        ) {
                            Text(
                                text = stringResource(R.string.family_btn_verify_join),
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        // Sent Invites Status List
        if (sentFamilyInvites.isNotEmpty()) {
            item(key = "sent_invites_title") {
                Text(
                    text = stringResource(R.string.family_sent_invites_header, sentFamilyInvites.size),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.8.sp,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                )
            }
            items(sentFamilyInvites, key = { "sent_${it.inviteId}" }) { inv ->
                val statusColor = when (inv.status.uppercase(Locale.US)) {
                    "ACCEPTED" -> Color(0xFF10B981)
                    "DECLINED", "CANCELLED" -> Color(0xFFEF4444)
                    else -> Color(0xFFF59E0B)
                }
                val targetLabel = inv.toEmail.ifBlank { stringResource(R.string.family_whatsapp_link_invite_label) }
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                            Text(
                                text = targetLabel,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stringResource(R.string.family_sent_invite_meta, inv.inviteCode, inv.status),
                                color = statusColor,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (inv.status.equals("PENDING", ignoreCase = true)) {
                                IconButton(
                                    onClick = { shareFamilyInviteOnWhatsApp(context, inv) },
                                    modifier = Modifier.testTag("share_sent_invite_${inv.inviteId}")
                                ) {
                                    Icon(
                                        Icons.Default.Share,
                                        contentDescription = stringResource(R.string.family_btn_share_whatsapp),
                                        tint = Color(0xFF10B981)
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.cancelSentFamilyInvite(inv.inviteId) },
                                    modifier = Modifier.testTag("cancel_sent_invite_${inv.inviteId}")
                                ) {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = stringResource(R.string.action_cancel),
                                        tint = Color(0xFFEF4444)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Members & Contribution Breakdown
        val groupMembers = activeGroup?.members.orEmpty()
        if (groupMembers.isNotEmpty()) {
            item(key = "members_header") {
                Text(
                    text = stringResource(R.string.family_members_header, groupMembers.size),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.8.sp,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                )
            }
            items(groupMembers, key = { "grp_mem_${it.uid}" }) { member ->
                val isMemberOwner = member.uid == activeGroup?.ownerUid || member.role.equals("Owner", ignoreCase = true)
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF2563EB).copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = member.name.ifBlank { member.email }.firstOrNull()?.uppercase() ?: "M",
                                    color = Color(0xFF2563EB),
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 15.sp
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = member.name.ifBlank { member.email },
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (isMemberOwner) {
                                        Surface(
                                            color = Color(0xFFD97706).copy(alpha = 0.16f),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = stringResource(R.string.family_role_owner),
                                                color = Color(0xFFD97706),
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                if (member.email.isNotBlank()) {
                                    Text(
                                        text = member.email,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        if (isOwner && member.uid != currentUid) {
                            IconButton(
                                onClick = { removingMemberUid = member.uid to member.name.ifBlank { member.email } },
                                modifier = Modifier.testTag("remove_member_${member.uid}")
                            ) {
                                Icon(
                                    Icons.Default.PersonRemove,
                                    contentDescription = stringResource(R.string.family_remove_member_title),
                                    tint = Color(0xFFEF4444)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Member-Wise Spending Contribution Card
        item(key = "member_contributions_card") {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.family_member_breakdown_title),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = formatInr(sharedExpense),
                            color = Color(0xFFEF4444),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    memberContributions.forEach { (mName, pair) ->
                        val (spent, credited) = pair
                        val pct = if (sharedExpense > 0) ((spent / sharedExpense) * 100).toInt().coerceIn(0, 100) else 0
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = mName,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (credited > 0) {
                                        Text("+${formatInr(credited)}", color = Color(0xFF10B981), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                    Text("-${formatInr(spent)} ($pct%)", color = Color(0xFFEF4444), fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                                }
                            }
                            LinearProgressIndicator(
                                progress = { (pct / 100f).coerceIn(0f, 1f) },
                                color = Color(0xFF2563EB),
                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp))
                            )
                        }
                    }
                }
            }
        }

        // Monthly Settlement Card
        item(key = "family_monthly_settlement_card") {
            val isSettledThisMonth = activeGroup?.lastSettledMonth == selectedYm
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, if (isSettledThisMonth) Color(0xFF10B981).copy(alpha = 0.5f) else MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .testTag("family_settlement_card")
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.family_settlement_title, selectedMonthLabel),
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        if (isSettledThisMonth) {
                            Surface(
                                color = Color(0xFF10B981).copy(alpha = 0.14f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.family_settled_badge),
                                    color = Color(0xFF10B981),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    if (familySettlementTransfers.isEmpty()) {
                        Text(
                            text = stringResource(R.string.family_settlement_all_even),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp
                        )
                    } else {
                        familySettlementTransfers.forEach { t ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.trip_settlement_line, t.from, t.to),
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = formatInr(t.amount),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFF2563EB)
                                )
                            }
                        }
                    }

                    if (activeGroup != null) {
                        Button(
                            onClick = {
                                val note = if (familySettlementTransfers.isEmpty()) {
                                    "All settled for $selectedMonthLabel"
                                } else {
                                    familySettlementTransfers.joinToString("; ") { "${it.from}→${it.to} ${formatInr(it.amount)}" }
                                }
                                viewModel.settleFamilyMonth(selectedYm, note) { ok, msg ->
                                    Toast.makeText(
                                        context,
                                        if (ok) context.getString(R.string.family_settled_toast, selectedMonthLabel) else msg,
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            enabled = !isSettledThisMonth,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("family_settle_month_btn")
                        ) {
                            Icon(Icons.Default.CheckCircle, null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(
                                    if (isSettledThisMonth) R.string.family_settled_badge
                                    else R.string.family_settle_month_btn
                                ),
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }
        }

        // Shared Family Transactions Header + List
        item(key = "shared_tx_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.family_shared_tx_header, monthSharedTransactions.size),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = stringResource(R.string.family_btn_add_entry),
                    color = Color(0xFF10B981),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { viewModel.openAddTransactionSheet(prefilledScope = "family") }
                )
            }
        }

        if (monthSharedTransactions.isEmpty()) {
            item(key = "empty_shared_tx") {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.family_empty_shared_title),
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.family_empty_shared_desc),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        } else {
            items(monthSharedTransactions, key = { "shared_${it.id}" }) { tx ->
                val addedBy = tx.remarks.ifBlank { userName.ifBlank { defaultHeadLabel } }
                val isCreator = tx.remarks.isBlank() ||
                    tx.remarks.equals(userName, ignoreCase = true) ||
                    tx.remarks.equals(profile.displayName, ignoreCase = true)
                val canModify = activePolicy != "CREATOR_ONLY" || isOwner || isCreator

                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(tx.category, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text(
                                text = "$addedBy • ${tx.date} • ${tx.account}" + if (tx.note.isNotBlank()) " • ${tx.note}" else "",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = (if (tx.type == "Income") "+ " else "- ") + formatInr(tx.amount),
                                color = if (tx.type == "Income") Color(0xFF10B981) else Color(0xFFEF4444),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            if (canModify) {
                                OutlinedButton(
                                    onClick = { viewModel.toggleTransactionScope(tx) },
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.heightIn(min = 36.dp)
                                ) {
                                    Text(stringResource(R.string.family_make_private_btn), fontSize = 10.sp)
                                }
                            } else {
                                Text(
                                    text = stringResource(R.string.family_creator_locked_badge),
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        // Quick Share Recent Personal Transactions
        val personalTxs = com.rahuldevmurari.expensepro.util.MoneyAndDateUtils.sortTransactionsDescending(
            transactions.filter {
                !it.scope.equals("family", ignoreCase = true) && !it.scope.equals("shared", ignoreCase = true)
            }
        ).take(6)
        if (personalTxs.isNotEmpty()) {
            item(key = "personal_share_title") {
                Text(
                    text = stringResource(R.string.family_recent_personal_header),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                )
            }
            items(personalTxs, key = { "pers_${it.id}" }) { tx ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(tx.category, color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text("${tx.date} • ${formatInr(tx.amount)}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                        }
                        Button(
                            onClick = { viewModel.toggleTransactionScope(tx) },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Text(stringResource(R.string.family_share_tx_btn), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    // Deep Link / Notification / Code Lookup Invite Accept Dialog
    pendingDeepLinkInvite?.let { inv ->
        DeepLinkFamilyInviteDialog(
            invite = inv,
            isLoading = isLoading,
            onAccept = { accepted ->
                viewModel.acceptFamilyInvite(accepted) { ok, msg ->
                    Toast.makeText(
                        context,
                        if (ok) context.getString(R.string.family_toast_joined, accepted.groupName) else msg,
                        Toast.LENGTH_SHORT
                    ).show()
                }
            },
            onDecline = { declined ->
                viewModel.declineFamilyInvite(declined) { _, _ ->
                    Toast.makeText(context, context.getString(R.string.family_toast_declined), Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = { viewModel.dismissDeepLinkInviteDialog() }
        )
    }

    // Optional "Also Share on WhatsApp" prompt right after sending Email Invite
    createdEmailInviteForWhatsApp?.let { inv ->
        AlertDialog(
            onDismissRequest = { createdEmailInviteForWhatsApp = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(stringResource(R.string.family_email_invite_created_title), fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = stringResource(R.string.family_email_invite_created_body, inv.toEmail, inv.inviteCode),
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        shareFamilyInviteOnWhatsApp(context, inv)
                        createdEmailInviteForWhatsApp = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))
                ) {
                    Text(stringResource(R.string.family_btn_also_share_whatsapp), color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { createdEmailInviteForWhatsApp = null }) {
                    Text(stringResource(R.string.action_close))
                }
            }
        )
    }

    // Rename Group Dialog (Owner Only)
    if (showRenameDialog) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(stringResource(R.string.family_rename_group_title), fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = renameInput,
                    onValueChange = { renameInput = it },
                    label = { Text(stringResource(R.string.family_group_name_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (renameInput.trim().isNotEmpty()) {
                            viewModel.renameFamilyGroup(renameInput.trim()) { ok, msg ->
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                if (ok) showRenameDialog = false
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB))
                ) {
                    Text(stringResource(R.string.action_save), color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }

    // Leave Group Confirmation
    if (showLeaveConfirm) {
        AlertDialog(
            onDismissRequest = { showLeaveConfirm = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(stringResource(R.string.family_leave_group_title), fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.family_leave_group_body), fontSize = 13.sp) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.leaveFamilyGroup { _, msg ->
                            showLeaveConfirm = false
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                ) {
                    Text(stringResource(R.string.family_leave_group_btn), color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLeaveConfirm = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }

    // Owner-Only Remove Member Confirmation
    removingMemberUid?.let { (uid, memberName) ->
        AlertDialog(
            onDismissRequest = { removingMemberUid = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(stringResource(R.string.family_remove_member_title), fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.family_remove_member_body, memberName), fontSize = 13.sp) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.removeFamilyMemberByUid(uid) { _, msg ->
                            removingMemberUid = null
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                ) {
                    Text(stringResource(R.string.action_delete), color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { removingMemberUid = null }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }
}

@Composable
private fun FamilyKpiTile(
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
            Text(label, color = accent, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            Text(
                text = value,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
