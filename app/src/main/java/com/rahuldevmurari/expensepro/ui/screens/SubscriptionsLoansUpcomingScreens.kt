package com.rahuldevmurari.expensepro.ui.screens

import android.app.Activity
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
import android.widget.Toast
import androidx.fragment.app.FragmentActivity
import com.rahuldevmurari.expensepro.security.BiometricAuthManager
import com.rahuldevmurari.expensepro.security.BiometricStatus
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import com.rahuldevmurari.expensepro.BuildConfig
import com.rahuldevmurari.expensepro.auth.AuthManager
import androidx.compose.ui.res.stringResource
import com.rahuldevmurari.expensepro.R
import com.rahuldevmurari.expensepro.data.model.SubscriptionCatalog
import com.rahuldevmurari.expensepro.data.model.SubscriptionEntity
import com.rahuldevmurari.expensepro.ui.components.CHART_COLORS
import com.rahuldevmurari.expensepro.ui.components.SubscriptionLogoIcon
import com.rahuldevmurari.expensepro.ui.components.formatInr
import com.rahuldevmurari.expensepro.ui.viewmodel.ExpenseViewModel
import com.rahuldevmurari.expensepro.util.WarrantyVaultHelper
import java.text.SimpleDateFormat
import java.util.Locale


// 5. Subscriptions Screen
// --------------------------------------------------------------------------
@Composable
fun SubscriptionsScreen(viewModel: ExpenseViewModel) {
    val context = LocalContext.current
    val subscriptions by viewModel.subscriptions.collectAsState()
    var pendingDeleteSub by remember { mutableStateOf<SubscriptionEntity?>(null) }

    val sortedSubscriptions = remember(subscriptions) {
        subscriptions.sortedBy { WarrantyVaultHelper.daysUntilExpiry(it.endDate) }
    }
    val monthlyTotal = remember(subscriptions) {
        subscriptions.sumOf {
            SubscriptionCatalog.computeMonthlyEquivalent(it.amount, it.cycleMonths, it.customDays)
        }
    }
    val yearlyTotal = monthlyTotal * 12.0

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = 80.dp)
    ) {
        item(key = "sub_header") {
            SubScreenHeader(
                title = stringResource(R.string.sub_screen_title),
                subtitle = stringResource(R.string.sub_screen_subtitle),
                onBack = { viewModel.navigateTo("smart_folder") }
            )
        }

        // Monthly / Yearly Total Summary Card
        item(key = "sub_summary_card") {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.4f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.sub_summary_monthly),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = formatInr(monthlyTotal),
                                color = Color(0xFF10B981),
                                fontSize = 22.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        Surface(
                            color = Color(0xFF10B981).copy(alpha = 0.14f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.sub_summary_active_count, subscriptions.size),
                                color = Color(0xFF10B981),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.sub_summary_yearly),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp
                        )
                        Text(
                            text = formatInr(yearlyTotal),
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // "+ Add Subscription" Button opening searchable Brand Picker Sheet
        item(key = "sub_add_btn") {
            Button(
                onClick = { viewModel.openSubDialog(true) },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .heightIn(min = 48.dp)
                    .testTag("sub_add_button")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, tint = Color.White)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.sub_add_button),
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        if (sortedSubscriptions.isEmpty()) {
            item(key = "sub_empty") {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Subscriptions,
                            contentDescription = null,
                            tint = Color(0xFF10B981),
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = stringResource(R.string.sub_empty_title),
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.sub_empty_subtitle),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        } else {
            items(sortedSubscriptions, key = { it.id }) { s ->
                val daysLeft = WarrantyVaultHelper.daysUntilExpiry(s.endDate).toInt()
                val dueColor = when {
                    daysLeft < 0 -> Color(0xFFEF4444)
                    daysLeft <= 3 -> Color(0xFFF59E0B)
                    else -> Color(0xFF10B981)
                }
                val dueLabel = when {
                    daysLeft < 0 -> stringResource(R.string.sub_overdue_days, -daysLeft)
                    daysLeft == 0 -> stringResource(R.string.sub_due_today)
                    else -> stringResource(R.string.sub_days_left, daysLeft)
                }
                val cycleBadge = SubscriptionCatalog.formatCycleBadge(s.amount, s.cycleMonths, s.customDays)

                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(
                        1.dp,
                        if (daysLeft <= 3) dueColor.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outline
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .clickable { viewModel.openSubDialog(true, s) }
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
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
                                    size = 46.dp
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = s.name,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (s.reminder) {
                                            Icon(
                                                imageVector = Icons.Default.NotificationsActive,
                                                contentDescription = stringResource(R.string.sub_reminder_on),
                                                tint = Color(0xFF10B981),
                                                modifier = Modifier.size(13.dp)
                                            )
                                        }
                                    }
                                    val subMeta = buildString {
                                        if (s.planName.isNotBlank()) append("${s.planName} • ")
                                        append(s.cycleLabel)
                                        if (s.paymentAccount.isNotBlank()) append(" • ${s.paymentAccount}")
                                    }
                                    Text(
                                        text = subMeta,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = stringResource(R.string.sub_renews_on, WarrantyVaultHelper.formatDisplayDate(s.endDate)),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 11.sp,
                                        maxLines = 1
                                    )
                                }
                            }

                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "${formatInr(s.amount)}$cycleBadge",
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Surface(
                                    color = dueColor.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = dueLabel,
                                        color = dueColor,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                        // Action Row: Mark Paid / Renewed, Edit, Delete (48dp touch targets)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val nextDate = viewModel.markSubscriptionPaidRenewed(s)
                                    Toast.makeText(
                                        context,
                                        context.getString(
                                            R.string.sub_mark_paid_toast,
                                            s.name,
                                            WarrantyVaultHelper.formatDisplayDate(nextDate)
                                        ),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.6f)),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("sub_renew_${s.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = Color(0xFF10B981),
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.sub_mark_paid_btn),
                                    color = Color(0xFF10B981),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { viewModel.openSubDialog(true, s) },
                                    modifier = Modifier.testTag("sub_edit_${s.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = stringResource(R.string.sub_edit_cd),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { pendingDeleteSub = s },
                                    modifier = Modifier.testTag("sub_delete_${s.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = stringResource(R.string.sub_delete_cd),
                                        tint = Color(0xFFEF4444),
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

    pendingDeleteSub?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteSub = null },
            title = { Text(stringResource(R.string.sub_delete_confirm_title), fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.sub_delete_confirm_msg, target.name)) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteSubscription(target.id)
                        pendingDeleteSub = null
                        Toast.makeText(context, context.getString(R.string.sub_deleted_toast), Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                ) {
                    Text(stringResource(R.string.sub_delete_confirm_btn), color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteSub = null }) {
                    Text(stringResource(R.string.sub_cancel_btn))
                }
            }
        )
    }
}

// --------------------------------------------------------------------------
// 6. Loans & EMIs Screen
// --------------------------------------------------------------------------
@Composable
fun LoansScreen(viewModel: ExpenseViewModel) {
    val loans by viewModel.loans.collectAsState()
    var showPrepayDialog by remember { mutableStateOf(false) }
    var prepayLoanTarget by remember { mutableStateOf<com.rahuldevmurari.expensepro.data.model.LoanEntity?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = 80.dp)
    ) {
        item {
            SubScreenHeader(
                title = "Loans & EMIs",
                subtitle = "Manage loan liabilities & EMIs",
                onBack = { viewModel.navigateTo("home") },
                actionButton = {
                    Button(
                        onClick = { viewModel.openLoanDialog(true) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("+ Add", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            )
        }

        item {
            OutlinedButton(
                onClick = {
                    viewModel.requireFeatureOrShowUpgrade(com.rahuldevmurari.expensepro.data.model.FeatureKeys.LOAN_PREPAYMENT_CALC) {
                        prepayLoanTarget = loans.firstOrNull()
                        showPrepayDialog = true
                    }
                },
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, Color(0xFF059669)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .testTag("loans_prepayment_calc_btn")
            ) {
                Icon(Icons.Default.Calculate, contentDescription = null, tint = Color(0xFF059669), modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.loan_prepay_btn),
                    color = Color(0xFF059669),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        if (loans.isEmpty()) {
            item {
                Box(modifier = Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                    Text("No active loans found.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                }
            }
        } else {
            items(loans) { ln ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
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
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF2563EB).copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.AccountBalance, contentDescription = null, tint = Color(0xFF2563EB))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(ln.name, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                Text("${ln.type} • EMI: ${formatInr(ln.emi)}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(formatInr(ln.amount), color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            IconButton(
                                onClick = {
                                    viewModel.requireFeatureOrShowUpgrade(com.rahuldevmurari.expensepro.data.model.FeatureKeys.LOAN_PREPAYMENT_CALC) {
                                        prepayLoanTarget = ln
                                        showPrepayDialog = true
                                    }
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.Default.Calculate,
                                    contentDescription = stringResource(R.string.loan_prepay_btn),
                                    tint = Color(0xFF059669),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(onClick = { viewModel.deleteLoan(ln.id) }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color(0xFFEF4444), modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPrepayDialog) {
        LoanPrepaymentDialog(
            loan = prepayLoanTarget,
            onDismiss = { showPrepayDialog = false }
        )
    }
}

// --------------------------------------------------------------------------
// 7. Upcoming Payments Screen
// --------------------------------------------------------------------------
@Composable
fun UpcomingScreen(viewModel: ExpenseViewModel) {
    val upcoming by viewModel.upcoming.collectAsState()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = 80.dp)
    ) {
        item {
            SubScreenHeader(
                title = "Upcoming Payments",
                subtitle = "Scheduled dues & receivable amounts",
                onBack = { viewModel.navigateTo("home") },
                actionButton = {
                    Button(
                        onClick = { viewModel.openUpcomingDialog(true) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("+ Add", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            )
        }

        if (upcoming.isEmpty()) {
            item {
                Box(modifier = Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                    Text("No upcoming payments scheduled.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                }
            }
        } else {
            items(upcoming) { u ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(u.desc, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text("Due: ${u.dueDate} • ${u.status}", color = Color(0xFF2563EB), fontSize = 11.sp)
                        }

                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("+ ${formatInr(u.amount)}", color = Color(0xFF10B981), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Button(
                                onClick = { viewModel.markUpcomingReceived(u) },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text("Done", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            IconButton(onClick = { viewModel.deleteUpcoming(u.id) }, modifier = Modifier.size(24.dp)) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color(0xFFEF4444), modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

// --------------------------------------------------------------------------
