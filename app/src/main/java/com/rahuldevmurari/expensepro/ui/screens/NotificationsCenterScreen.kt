package com.rahuldevmurari.expensepro.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rahuldevmurari.expensepro.R
import com.rahuldevmurari.expensepro.ui.components.NotificationHealthFixCard
import com.rahuldevmurari.expensepro.ui.components.SubscriptionLogoIcon
import com.rahuldevmurari.expensepro.ui.components.formatInr
import com.rahuldevmurari.expensepro.ui.viewmodel.ExpenseViewModel
import java.net.URLEncoder


// --------------------------------------------------------------------------
// 1. Workable Notifications Center Screen
// --------------------------------------------------------------------------
@Composable
fun NotificationsScreen(viewModel: ExpenseViewModel) {
    val context = LocalContext.current
    val upcoming by viewModel.upcoming.collectAsState()
    val subscriptions by viewModel.subscriptions.collectAsState()
    val budgets by viewModel.budgets.collectAsState()
    val loans by viewModel.loans.collectAsState()
    val metrics by viewModel.metrics.collectAsState()
    val isNetworkAvailable by viewModel.isNetworkAvailable.collectAsState()
    val pendingSyncCount by viewModel.pendingSyncCount.collectAsState()
    val lastSyncTime by viewModel.lastSyncTime.collectAsState()
    val isSyncingNow by viewModel.isSyncingNow.collectAsState()
    val pendingFamilyInvites by viewModel.pendingFamilyInvites.collectAsState()
    val isFamilyActionLoading by viewModel.isFamilyActionLoading.collectAsState()

    BackHandler { viewModel.navigateTo("home") }

    // Calculate budget alerts (>= 80% used)
    val budgetAlerts = remember(budgets, metrics.categoryTotals) {
        budgets.mapNotNull { b ->
            val spent = metrics.categoryTotals[b.category] ?: 0.0
            if (b.limit > 0 && spent >= b.limit * 0.8) {
                Triple(b.category, spent, b.limit)
            } else null
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = 80.dp)
    ) {
        item(key = "notif_header") {
            SubScreenHeader(
                title = "Notifications & Alerts",
                subtitle = "Reminders, budget alerts & offline sync",
                onBack = { viewModel.navigateTo("home") },
                actionButton = {
                    Button(
                        onClick = {
                            viewModel.syncNow()
                            Toast.makeText(context, "Checking & syncing data...", Toast.LENGTH_SHORT).show()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.Sync, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Sync Now", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            )
        }

        // Firebase Cloud Status Card
        item(key = "notif_sync_card") {
            val statusColor = if (isNetworkAvailable) Color(0xFF10B981) else Color(0xFFEF4444)
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, statusColor.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(statusColor.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isNetworkAvailable) Icons.Default.CloudDone else Icons.Default.CloudOff,
                                contentDescription = null,
                                tint = statusColor
                            )
                        }
                        Column {
                            Text(
                                text = if (!isNetworkAvailable) "Offline - Will sync automatically when connected"
                                else if (isSyncingNow || pendingSyncCount > 0) "Syncing to Cloud..."
                                else "Synced to Cloud",
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (!isNetworkAvailable) {
                                    if (pendingSyncCount > 0) "$pendingSyncCount change(s) queued locally • Auto-syncs when online."
                                    else "Entries are saved locally and automatically sync once internet reconnects."
                                } else if (isSyncingNow || pendingSyncCount > 0) {
                                    "Uploading $pendingSyncCount pending change(s) to Firebase Cloud..."
                                } else {
                                    "Firestore offline cache active • $lastSyncTime"
                                },
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }
        }

        // Notification Health & Fix Card (Live permission, exact alarm, battery, instant & 10s tests)
        item(key = "notif_health_fix_card") {
            NotificationHealthFixCard()
        }

        // Pending Incoming Family Invites Banner (Unmissable, 1-Tap Accept / Decline in place)
        if (pendingFamilyInvites.isNotEmpty()) {
            item(key = "notif_family_invites_banner") {
                PendingFamilyInvitesBanner(
                    invites = pendingFamilyInvites,
                    isLoading = isFamilyActionLoading,
                    onAccept = { invite ->
                        viewModel.acceptFamilyInvite(invite) { ok, msg ->
                            Toast.makeText(
                                context,
                                if (ok) context.getString(R.string.family_toast_joined, invite.groupName) else msg,
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    onDecline = { invite ->
                        viewModel.declineFamilyInvite(invite) { _, _ ->
                            Toast.makeText(context, context.getString(R.string.family_toast_declined), Toast.LENGTH_SHORT).show()
                        }
                    },
                    onOpenPartner = { viewModel.navigateTo("partner") }
                )
            }
        }

        // 1. Budget Alerts Section
        if (budgetAlerts.isNotEmpty()) {
            item(key = "budget_alerts_title") {
                Text(
                    text = "BUDGET ALERTS (${budgetAlerts.size})",
                    color = Color(0xFFEF4444),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.sp,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                )
            }
            items(budgetAlerts, key = { "ba_${it.first}" }) { (cat, spent, limit) ->
                val pct = ((spent / limit) * 100).toInt()
                val isOver = spent >= limit
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 5.dp)
                        .clickable { viewModel.navigateTo("budgets") }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFEF4444).copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFEF4444))
                            }
                            Column {
                                Text(
                                    text = if (isOver) "Budget Exceeded: $cat" else "Near Budget Limit: $cat",
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Spent ${formatInr(spent)} of ${formatInr(limit)} ($pct%)",
                                    color = Color(0xFFEF4444),
                                    fontSize = 11.sp
                                )
                            }
                        }
                        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        // 2. Upcoming Payments & Reminders
        item(key = "upcoming_alerts_title") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "UPCOMING PAYMENTS & REMINDERS (${upcoming.size})",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.sp
                )
                Text(
                    text = "+ Add Reminder",
                    color = Color(0xFF2563EB),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { viewModel.openUpcomingDialog(true) }
                )
            }
        }

        if (upcoming.isEmpty()) {
            item(key = "no_upcoming_notif") {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF10B981))
                        Text(
                            "No pending payment reminders! Tap '+ Add Reminder' to schedule one.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        } else {
            items(upcoming, key = { "up_notif_${it.id}" }) { u ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 5.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF2563EB).copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = Color(0xFF2563EB))
                            }
                            Column {
                                Text(u.desc, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                Text("Due: ${u.dueDate} • ${formatInr(u.amount)}", color = Color(0xFF2563EB), fontSize = 11.sp)
                            }
                        }
                        Button(
                            onClick = {
                                viewModel.markUpcomingReceived(u)
                                Toast.makeText(context, "Marked Done & Added to Transactions!", Toast.LENGTH_SHORT).show()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text("Done", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // 3. Subscriptions & EMI Renewals
        if (subscriptions.isNotEmpty() || loans.isNotEmpty()) {
            item(key = "sub_emi_title") {
                Text(
                    text = "RECURRING SUBSCRIPTIONS & EMIS (${subscriptions.size + loans.size})",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.sp,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                )
            }
            items(subscriptions, key = { "sub_notif_${it.id}" }) { s ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 5.dp)
                        .clickable { viewModel.navigateTo("subscriptions") }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        ) {
                            SubscriptionLogoIcon(
                                name = s.name,
                                brandId = s.brandId,
                                brandDomain = s.brandDomain,
                                customLogoLocalPath = s.customLogoLocalPath,
                                customLogoCloudUrl = s.customLogoCloudUrl,
                                size = 38.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(s.name, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                Text("Renews ${s.endDate} (${s.cycleLabel})", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                            }
                        }
                        Text(formatInr(s.amount), color = Color(0xFF10B981), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            items(loans, key = { "loan_notif_${it.id}" }) { ln ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 5.dp)
                        .clickable { viewModel.navigateTo("loans") }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text("Loan EMI: ${ln.name}", color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text("${ln.type} • Tenure: ${ln.tenureMonths}m", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                        }
                        Text("${formatInr(ln.emi)}/mo", color = Color(0xFF2563EB), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

// --------------------------------------------------------------------------
