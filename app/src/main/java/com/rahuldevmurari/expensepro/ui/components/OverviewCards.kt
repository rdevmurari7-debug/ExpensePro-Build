package com.rahuldevmurari.expensepro.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rahuldevmurari.expensepro.BuildConfig
import com.rahuldevmurari.expensepro.R
import com.rahuldevmurari.expensepro.ui.theme.AppColors
import com.rahuldevmurari.expensepro.ui.viewmodel.TrueNetWorthBreakdown
import com.rahuldevmurari.expensepro.util.MoneyAndDateUtils
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

fun formatInr(amount: Double): String = MoneyAndDateUtils.formatInrSmart(amount)

@Composable
fun getDynamicGreeting(): String {
    val hour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    return when (hour) {
        in 5..11 -> stringResource(R.string.greeting_morning)
        in 12..16 -> stringResource(R.string.greeting_afternoon)
        in 17..20 -> stringResource(R.string.greeting_evening)
        else -> stringResource(R.string.greeting_night)
    }
}

@Composable
fun ExpenseProBrandLogo(size: Dp = 44.dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.3f))
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFF0F172A), Color(0xFF1E1B4B), Color(0xFF064E3B))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            val cx = w / 2f
            val cy = h / 2f
            val r = w * 0.42f

            // Outer Hexagonal Wealth Shield
            val hexPath = Path().apply {
                moveTo(cx, cy - r)
                lineTo(cx + r * 0.866f, cy - r * 0.5f)
                lineTo(cx + r * 0.866f, cy + r * 0.5f)
                lineTo(cx, cy + r)
                lineTo(cx - r * 0.866f, cy + r * 0.5f)
                lineTo(cx - r * 0.866f, cy - r * 0.5f)
                close()
            }
            drawPath(
                path = hexPath,
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFF10B981), Color(0xFF2563EB)),
                    start = Offset(0f, 0f),
                    end = Offset(w, h)
                )
            )

            // Inner Dark Core
            val innerR = r * 0.82f
            val innerHex = Path().apply {
                moveTo(cx, cy - innerR)
                lineTo(cx + innerR * 0.866f, cy - innerR * 0.5f)
                lineTo(cx + innerR * 0.866f, cy + innerR * 0.5f)
                lineTo(cx, cy + innerR)
                lineTo(cx - innerR * 0.866f, cy + innerR * 0.5f)
                lineTo(cx - innerR * 0.866f, cy - innerR * 0.5f)
                close()
            }
            drawPath(path = innerHex, color = Color(0xFF0F172A))
        }
        Text(
            text = "₹",
            color = Color(0xFFFBBF24),
            fontWeight = FontWeight.ExtraBold,
            fontSize = (size.value * 0.44f).sp
        )
    }
}

@Composable
fun ExpenseTopBar(
    userName: String = "User",
    notificationCount: Int = 0,
    onEditUserName: ((String) -> Unit)? = null,
    onSearchClick: (() -> Unit)? = null,
    onInstallClick: (() -> Unit)? = null,
    onHelpClick: (() -> Unit)? = null,
    onNotificationClick: () -> Unit
) {
    var showEditNameDialog by remember { mutableStateOf(false) }
    var draftName by remember(userName) { mutableStateOf(userName) }
    val greeting = getDynamicGreeting()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .weight(1f)
                .clickable(enabled = onEditUserName != null) {
                    draftName = userName
                    showEditNameDialog = true
                }
        ) {
            ExpenseProBrandLogo(size = 42.dp)

            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = greeting,
                        color = Color(0xFF10B981),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.8.sp
                    )
                    Surface(
                        color = Color(0xFF2563EB).copy(alpha = 0.18f),
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = "v${BuildConfig.VERSION_NAME}",
                            color = Color(0xFF3B82F6),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = userName,
                        color = MaterialTheme.colorScheme.onBackground,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        maxLines = 1
                    )
                    if (onEditUserName != null) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Edit Name",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            if (onSearchClick != null) {
                IconButton(
                    onClick = onSearchClick,
                    modifier = Modifier.testTag("home_search_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = stringResource(R.string.gs_search_cd),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            if (onHelpClick != null) {
                IconButton(onClick = onHelpClick) {
                    Icon(
                        imageVector = Icons.Default.HelpOutline,
                        contentDescription = "Help & Support",
                        tint = Color(0xFF10B981)
                    )
                }
            }
            if (onInstallClick != null) {
                IconButton(onClick = onInstallClick) {
                    Icon(
                        imageVector = Icons.Default.PhoneAndroid,
                        contentDescription = "Install on Mobile",
                        tint = Color(0xFF2563EB)
                    )
                }
            }
            IconButton(onClick = onNotificationClick) {
                BadgedBox(
                    badge = {
                        if (notificationCount > 0) {
                            Badge(
                                containerColor = Color(0xFFEF4444),
                                contentColor = Color.White
                            ) {
                                Text(
                                    text = if (notificationCount > 9) "9+" else notificationCount.toString(),
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                ) {
                    Icon(
                        imageVector = Icons.Default.Notifications,
                        contentDescription = "Notifications",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }

    if (showEditNameDialog && onEditUserName != null) {
        AlertDialog(
            onDismissRequest = { showEditNameDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            title = { Text(stringResource(R.string.dialog_update_name_title), fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(R.string.dialog_update_name_desc),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                    OutlinedTextField(
                        value = draftName,
                        onValueChange = { draftName = it },
                        singleLine = true,
                        label = { Text(stringResource(R.string.dialog_your_name_label)) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (draftName.isNotBlank()) {
                            onEditUserName(draftName.trim())
                        }
                        showEditNameDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB))
                ) {
                    Text(stringResource(R.string.action_save_name), color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditNameDialog = false }) {
                    Text(stringResource(R.string.action_cancel), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        )
    }
}

@Composable
fun OfflineSyncStatusBanner(
    isNetworkAvailable: Boolean,
    pendingSyncCount: Int,
    isSyncingNow: Boolean,
    lastSyncTime: String,
    onSyncNowClick: () -> Unit
) {
    val isSyncingPending = isNetworkAvailable && (isSyncingNow || pendingSyncCount > 0)
    val accentColor = when {
        !isNetworkAvailable -> Color(0xFFF59E0B)
        isSyncingPending -> Color(0xFF2563EB)
        else -> Color(0xFF10B981)
    }
    val bgColor = accentColor.copy(alpha = 0.12f)
    val titleText = when {
        !isNetworkAvailable -> stringResource(R.string.sync_offline_title)
        isSyncingPending -> stringResource(R.string.sync_syncing_title)
        else -> stringResource(R.string.sync_synced_title)
    }
    val subtitleText = when {
        !isNetworkAvailable -> if (pendingSyncCount > 0) {
            stringResource(R.string.sync_offline_queued_sub, pendingSyncCount)
        } else {
            stringResource(R.string.sync_offline_active_sub)
        }
        isSyncingPending -> if (pendingSyncCount > 0) {
            stringResource(R.string.sync_uploading_sub, pendingSyncCount)
        } else {
            stringResource(R.string.sync_latest_sub)
        }
        else -> stringResource(R.string.sync_last_synced_sub, lastSyncTime)
    }
    val icon = when {
        !isNetworkAvailable -> Icons.Default.CloudOff
        isSyncingPending -> Icons.Default.Sync
        else -> Icons.Default.CloudDone
    }

    Surface(
        color = bgColor,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clickable { onSyncNowClick() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = titleText,
                    tint = accentColor,
                    modifier = Modifier.size(16.dp)
                )
                Column {
                    Text(
                        text = titleText,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = subtitleText,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 10.sp
                    )
                }
            }
            if (isNetworkAvailable && !isSyncingPending) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = stringResource(R.string.sync_synced_title),
                    tint = accentColor,
                    modifier = Modifier.size(16.dp)
                )
            } else if (pendingSyncCount > 0) {
                Surface(
                    color = accentColor.copy(alpha = 0.18f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.sync_queued_badge, pendingSyncCount),
                        color = accentColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun NetWorthCard(
    netWorth: Double,
    balanceAccount: Double,
    balanceCash: Double,
    isBalanceHidden: Boolean,
    onToggleVisibility: () -> Unit,
    trueNetWorth: Double = netWorth,
    breakdown: TrueNetWorthBreakdown = TrueNetWorthBreakdown(liquidAccountsAndCash = netWorth, totalAssets = netWorth, trueNetWorth = trueNetWorth),
    netWorthMode: String = "LIQUID",
    onModeChange: (String) -> Unit = {}
) {
    var showBreakdownDialog by remember { mutableStateOf(false) }
    val isTrueMode = netWorthMode.equals("TRUE", ignoreCase = true)
    val displayedAmount = if (isTrueMode) trueNetWorth else netWorth

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = if (isTrueMode) stringResource(R.string.nw_true_label) else stringResource(R.string.overview_total_net_worth),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                    maxLines = 1
                )
                IconButton(
                    onClick = { showBreakdownDialog = true },
                    modifier = Modifier.testTag("net_worth_info_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = stringResource(R.string.nw_breakdown_title),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            IconButton(
                onClick = onToggleVisibility,
                modifier = Modifier.testTag("net_worth_eye_toggle")
            ) {
                Icon(
                    imageVector = if (isBalanceHidden) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                    contentDescription = stringResource(R.string.privacy_toggle_desc),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Sleek compact toggle pill: Liquid | True Net Worth
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(bottom = 4.dp)
        ) {
            Surface(
                color = if (!isTrueMode) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, if (!isTrueMode) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f) else Color.Transparent),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clickable { onModeChange("LIQUID") }
                    .testTag("nw_mode_liquid")
            ) {
                Text(
                    text = stringResource(R.string.nw_mode_liquid),
                    color = if (!isTrueMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
            Surface(
                color = if (isTrueMode) Color(0xFF10B981).copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, if (isTrueMode) Color(0xFF10B981).copy(alpha = 0.45f) else Color.Transparent),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clickable { onModeChange("TRUE") }
                    .testTag("nw_mode_true")
            ) {
                Text(
                    text = stringResource(R.string.nw_mode_true),
                    color = if (isTrueMode) Color(0xFF059669) else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
        }

        Text(
            text = if (isBalanceHidden) "••••••••" else MoneyAndDateUtils.formatInrBankCrDr(displayedAmount),
            color = MaterialTheme.colorScheme.onBackground,
            fontSize = 32.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(vertical = 4.dp)
        )

        Spacer(modifier = Modifier.height(8.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), thickness = 1.dp)
        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.overview_balance_account),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp
                )
                Text(
                    text = if (isBalanceHidden) "••••••" else MoneyAndDateUtils.formatInrBankCrDr(balanceAccount),
                    color = Color(0xFF2563EB),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.overview_balance_cash),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp
                )
                Text(
                    text = if (isBalanceHidden) "••••••" else MoneyAndDateUtils.formatInrBankCrDr(balanceCash),
                    color = Color(0xFF10B981),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }

    if (showBreakdownDialog) {
        val masked = "••••••"
        fun fmtVal(v: Double): String = if (isBalanceHidden) masked else MoneyAndDateUtils.formatInrBankCrDr(v)
        AlertDialog(
            onDismissRequest = { showBreakdownDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(stringResource(R.string.nw_breakdown_title), fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.nw_assets_header), color = Color(0xFF059669), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                    NwRow(stringResource(R.string.nw_liquid_row), fmtVal(breakdown.liquidAccountsAndCash), Color(0xFF2563EB))
                    NwRow(stringResource(R.string.nw_investments_row), fmtVal(breakdown.investmentsValue), Color(0xFF059669))
                    NwRow(stringResource(R.string.nw_gullak_row), fmtVal(breakdown.gullakSaved), Color(0xFF059669))
                    NwRow(stringResource(R.string.nw_receivables_row), fmtVal(breakdown.receivableUdhaarByaj), Color(0xFF059669))
                    NwRow(stringResource(R.string.nw_refunds_row), fmtVal(breakdown.pendingRefunds), Color(0xFF059669))
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Text(stringResource(R.string.nw_liabilities_header), color = Color(0xFFDC2626), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                    NwRow(stringResource(R.string.nw_loans_row), if (isBalanceHidden) masked else "- ${MoneyAndDateUtils.formatInrSmart(breakdown.loansRemainingPrincipal)}", Color(0xFFDC2626))
                    NwRow(stringResource(R.string.nw_cc_dues_row), if (isBalanceHidden) masked else "- ${MoneyAndDateUtils.formatInrSmart(breakdown.creditCardDues)}", Color(0xFFDC2626))
                    NwRow(stringResource(R.string.nw_payables_row), if (isBalanceHidden) masked else "- ${MoneyAndDateUtils.formatInrSmart(breakdown.payableUdhaarByaj)}", Color(0xFFDC2626))
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    NwRow(stringResource(R.string.nw_true_label), fmtVal(breakdown.trueNetWorth), MaterialTheme.colorScheme.onSurface, bold = true)
                }
            },
            confirmButton = {
                TextButton(onClick = { showBreakdownDialog = false }) {
                    Text(stringResource(R.string.action_close), fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

@Composable
private fun NwRow(label: String, value: String, color: Color, bold: Boolean = false) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, fontSize = if (bold) 12.sp else 11.sp, fontWeight = if (bold) FontWeight.ExtraBold else FontWeight.Normal, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontSize = if (bold) 13.sp else 11.sp, fontWeight = FontWeight.Bold, color = color)
    }
}

@Composable
fun NetWorthCardDeferred(
    netWorth: Double,
    balanceAccount: Double,
    balanceCash: Double,
    isBalanceHiddenFlow: kotlinx.coroutines.flow.StateFlow<Boolean>,
    onToggleVisibility: () -> Unit,
    trueNetWorth: Double = netWorth,
    breakdown: TrueNetWorthBreakdown = TrueNetWorthBreakdown(liquidAccountsAndCash = netWorth, totalAssets = netWorth, trueNetWorth = trueNetWorth),
    netWorthMode: String = "LIQUID",
    onModeChange: (String) -> Unit = {}
) {
    val isHidden by isBalanceHiddenFlow.collectAsState()
    NetWorthCard(
        netWorth = netWorth,
        balanceAccount = balanceAccount,
        balanceCash = balanceCash,
        isBalanceHidden = isHidden,
        onToggleVisibility = onToggleVisibility,
        trueNetWorth = trueNetWorth,
        breakdown = breakdown,
        netWorthMode = netWorthMode,
        onModeChange = onModeChange
    )
}

@Composable
fun MonthlyFlowCardDeferred(
    calendar: Calendar,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    moneyInAcc: Double,
    moneyInCash: Double,
    moneyOutAcc: Double,
    moneyOutCash: Double,
    netSaved: Double,
    isBalanceHiddenFlow: kotlinx.coroutines.flow.StateFlow<Boolean>,
    onToggleVisibility: (() -> Unit)? = null
) {
    val isHidden by isBalanceHiddenFlow.collectAsState()
    MonthlyFlowCard(
        calendar = calendar,
        onPrevMonth = onPrevMonth,
        onNextMonth = onNextMonth,
        moneyInAcc = moneyInAcc,
        moneyInCash = moneyInCash,
        moneyOutAcc = moneyOutAcc,
        moneyOutCash = moneyOutCash,
        netSaved = netSaved,
        isBalanceHidden = isHidden,
        onToggleVisibility = onToggleVisibility
    )
}

@Composable
fun MonthlyFlowCard(
    calendar: Calendar,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    moneyInAcc: Double,
    moneyInCash: Double,
    moneyOutAcc: Double,
    moneyOutCash: Double,
    netSaved: Double,
    isBalanceHidden: Boolean = true,
    onToggleVisibility: (() -> Unit)? = null
) {
    val monthText = remember(calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH), Locale.getDefault()) {
        com.rahuldevmurari.expensepro.util.FormatUtils.formatMonthYear(calendar)
    }
    val maskedDots = "••••••"
    val inColor = Color(0xFF10B981)
    val outColor = Color(0xFFEF4444)
    val maskedInColor = inColor.copy(alpha = 0.55f)
    val maskedOutColor = outColor.copy(alpha = 0.55f)
    val maskedNeutralColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        // Month Cycler bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onPrevMonth,
                modifier = Modifier.testTag("monthly_flow_prev_month")
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.ChevronLeft,
                        contentDescription = stringResource(R.string.cal_prev_month),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
            ) {
                Text(
                    text = monthText.uppercase(),
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }

            IconButton(
                onClick = onNextMonth,
                modifier = Modifier.testTag("monthly_flow_next_month")
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = stringResource(R.string.cal_next_month),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Summary Card
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = if (onToggleVisibility != null) 4.dp else 16.dp, bottom = 16.dp)) {
                if (onToggleVisibility != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.overview_monthly_summary_title),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp
                        )
                        IconButton(
                            onClick = onToggleVisibility,
                            modifier = Modifier.testTag("monthly_summary_eye_toggle")
                        ) {
                            Icon(
                                imageVector = if (isBalanceHidden) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = stringResource(R.string.privacy_toggle_desc),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), thickness = 1.dp)
                    Spacer(modifier = Modifier.height(10.dp))
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(stringResource(R.string.overview_money_in_account), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text(
                        text = if (isBalanceHidden) maskedDots else "+ ${formatInr(moneyInAcc)}",
                        color = if (isBalanceHidden) maskedInColor else inColor,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(stringResource(R.string.overview_money_in_cash), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text(
                        text = if (isBalanceHidden) maskedDots else "+ ${formatInr(moneyInCash)}",
                        color = if (isBalanceHidden) maskedInColor else inColor,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), thickness = 1.dp)
                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(stringResource(R.string.overview_money_out_account), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text(
                        text = if (isBalanceHidden) maskedDots else "- ${formatInr(moneyOutAcc)}",
                        color = if (isBalanceHidden) maskedOutColor else outColor,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(stringResource(R.string.overview_money_out_cash), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text(
                        text = if (isBalanceHidden) maskedDots else "- ${formatInr(moneyOutCash)}",
                        color = if (isBalanceHidden) maskedOutColor else outColor,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), thickness = 1.dp)
                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.overview_net_saved_month), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text(
                        text = if (isBalanceHidden) maskedDots else "= ${formatInr(netSaved)}",
                        color = if (isBalanceHidden) {
                            maskedNeutralColor
                        } else if (netSaved >= 0) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            outColor
                        },
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }
    }
}
