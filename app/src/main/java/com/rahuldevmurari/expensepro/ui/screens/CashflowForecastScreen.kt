package com.rahuldevmurari.expensepro.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rahuldevmurari.expensepro.R
import com.rahuldevmurari.expensepro.ui.components.formatInr
import com.rahuldevmurari.expensepro.ui.viewmodel.ExpenseViewModel
import com.rahuldevmurari.expensepro.util.ExpenseWorkScheduler
import com.rahuldevmurari.expensepro.util.FinanceCalculatorsV43
import com.rahuldevmurari.expensepro.util.MoneyAndDateUtils
import java.util.Calendar

@Composable
fun CashflowForecastScreen(viewModel: ExpenseViewModel) {
    val metrics by viewModel.metrics.collectAsState()
    val recurringEntries by viewModel.recurringEntries.collectAsState()
    val loans by viewModel.loans.collectAsState()
    val subscriptions by viewModel.subscriptions.collectAsState()
    val investments by viewModel.investments.collectAsState()
    val creditCardBills by viewModel.creditCardBills.collectAsState()
    val upcoming by viewModel.upcoming.collectAsState()
    val savedThreshold by viewModel.lowBalanceThreshold.collectAsState()
    val context = LocalContext.current

    var windowDays by remember { mutableStateOf(30) }
    var includeCash by remember { mutableStateOf(false) }
    var thresholdStr by remember(savedThreshold) {
        mutableStateOf(MoneyAndDateUtils.formatEditableDecimal(savedThreshold))
    }
    var alertEnabled by remember { mutableStateOf(false) }

    BackHandler { viewModel.navigateTo("finance") }

    val thresholdValue = thresholdStr.toDoubleOrNull() ?: savedThreshold
    val startingBalance = if (includeCash) {
        metrics.balanceAccount + metrics.balanceCash
    } else {
        metrics.balanceAccount
    }

    val forecast = remember(
        windowDays,
        startingBalance,
        thresholdValue,
        recurringEntries,
        loans,
        subscriptions,
        investments,
        creditCardBills,
        upcoming
    ) {
        FinanceCalculatorsV43.calculateCashflowForecast(
            windowDays = windowDays,
            startingBalance = startingBalance,
            threshold = thresholdValue,
            recurringEntries = recurringEntries,
            loans = loans,
            subscriptions = subscriptions,
            investments = investments,
            creditCardBills = creditCardBills,
            upcoming = upcoming
        )
    }

    val hasWarning = forecast.negativeBalanceDates.isNotEmpty() || forecast.belowThresholdDates.isNotEmpty()

    LaunchedEffect(alertEnabled, forecast.lowestDateIso, forecast.lowestBalance, hasWarning) {
        if (alertEnabled && hasWarning) {
            val warnDateIso = forecast.negativeBalanceDates.firstOrNull()?.first
                ?: forecast.belowThresholdDates.firstOrNull()?.first
            val parts = MoneyAndDateUtils.parseDateParts(warnDateIso)
            if (parts != null) {
                val cal = Calendar.getInstance().apply {
                    set(Calendar.YEAR, parts.year)
                    set(Calendar.MONTH, parts.month - 1)
                    set(Calendar.DAY_OF_MONTH, parts.day)
                    set(Calendar.HOUR_OF_DAY, 9)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    add(Calendar.DAY_OF_YEAR, -3)
                }
                if (cal.timeInMillis > System.currentTimeMillis()) {
                    ExpenseWorkScheduler.scheduleExactAlarm(
                        context = context,
                        triggerAtMs = cal.timeInMillis,
                        module = "cashflow_alert",
                        itemId = "low_bal_3d",
                        offsetDay = 3,
                        title = "Low-Balance Alert",
                        subText = "Balance projected at ${formatInr(forecast.lowestBalance)} on $warnDateIso"
                    )
                }
            }
        } else {
            ExpenseWorkScheduler.cancelExactAlarm(context, "cashflow_alert", "low_bal_3d", 3)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("cashflow_forecast_screen"),
        contentPadding = PaddingValues(bottom = 88.dp)
    ) {
        item(key = "header") {
            SubScreenHeader(
                title = stringResource(R.string.cashflow_title),
                subtitle = stringResource(R.string.cashflow_subtitle),
                onBack = { viewModel.navigateTo("finance") }
            )
        }

        item(key = "controls") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = windowDays == 30,
                            onClick = { windowDays = 30 },
                            label = { Text(stringResource(R.string.cashflow_30_days)) },
                            modifier = Modifier.testTag("cashflow_window_30")
                        )
                        FilterChip(
                            selected = windowDays == 60,
                            onClick = { windowDays = 60 },
                            label = { Text(stringResource(R.string.cashflow_60_days)) },
                            modifier = Modifier.testTag("cashflow_window_60")
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(stringResource(R.string.cashflow_include_cash), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        Switch(checked = includeCash, onCheckedChange = { includeCash = it })
                    }
                }
            }
        }

        // KPI Summary Cards
        item(key = "kpi_row") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CashflowKpiCard(
                    label = stringResource(R.string.cashflow_starting_balance),
                    value = formatInr(forecast.startingBalance),
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                CashflowKpiCard(
                    label = stringResource(R.string.cashflow_closing_balance),
                    value = formatInr(forecast.closingBalance),
                    accent = if (forecast.closingBalance >= 0.0) Color(0xFF10B981) else Color(0xFFEF4444),
                    modifier = Modifier.weight(1f)
                )
                CashflowKpiCard(
                    label = stringResource(R.string.cashflow_lowest_balance),
                    value = formatInr(forecast.lowestBalance),
                    sub = stringResource(R.string.cashflow_lowest_date, forecast.lowestDateIso.takeLast(5)),
                    accent = if (forecast.lowestBalance < thresholdValue) Color(0xFFEF4444) else Color(0xFF0EA5E9),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Warning / Healthy Banner
        item(key = "warning_banner") {
            val bannerColor = if (hasWarning) Color(0xFFEF4444) else Color(0xFF10B981)
            Surface(
                color = bannerColor.copy(alpha = 0.12f),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, bannerColor.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (hasWarning) Icons.Default.Warning else Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = bannerColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (hasWarning) stringResource(R.string.cashflow_warning_title) else stringResource(R.string.cashflow_healthy),
                            color = bannerColor,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    forecast.negativeBalanceDates.take(3).forEach { (dateIso, bal) ->
                        Text(
                            text = stringResource(R.string.cashflow_warning_negative, dateIso, formatInr(bal)),
                            color = bannerColor,
                            fontSize = 11.sp
                        )
                    }
                    if (forecast.belowThresholdDates.isNotEmpty()) {
                        Text(
                            text = stringResource(
                                R.string.cashflow_warning_below,
                                formatInr(thresholdValue),
                                forecast.belowThresholdDates.size
                            ),
                            color = bannerColor,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }

        // Balance Curve Chart (Compose Canvas)
        item(key = "balance_chart") {
            val lineColor = if (hasWarning) Color(0xFFEF4444) else Color(0xFF2563EB)
            val thresholdColor = Color(0xFFF59E0B)
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = stringResource(R.string.cashflow_chart_title),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                    ) {
                        val pts = forecast.dailyPoints
                        if (pts.size < 2) return@Canvas
                        val allVals = pts.map { it.balance } + thresholdValue
                        val minVal = (allVals.minOrNull() ?: 0.0)
                        val maxVal = (allVals.maxOrNull() ?: 1.0)
                        val span = (maxVal - minVal).coerceAtLeast(1.0)

                        fun yFor(v: Double): Float {
                            val ratio = ((v - minVal) / span).toFloat().coerceIn(0f, 1f)
                            return size.height - (ratio * (size.height - 16f)) - 8f
                        }

                        // Threshold dashed/thin line
                        val thY = yFor(thresholdValue)
                        drawLine(
                            color = thresholdColor.copy(alpha = 0.7f),
                            start = Offset(0f, thY),
                            end = Offset(size.width, thY),
                            strokeWidth = 2f
                        )

                        // Balance curve
                        val path = Path()
                        pts.forEachIndexed { idx, p ->
                            val x = (idx.toFloat() / (pts.size - 1).coerceAtLeast(1)) * size.width
                            val y = yFor(p.balance)
                            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        drawPath(
                            path = path,
                            color = lineColor,
                            style = Stroke(width = 5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = forecast.dailyPoints.firstOrNull()?.shortLabel.orEmpty(),
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = forecast.dailyPoints.getOrNull(forecast.dailyPoints.size / 2)?.shortLabel.orEmpty(),
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = forecast.dailyPoints.lastOrNull()?.shortLabel.orEmpty(),
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Editable Threshold & 3-day Alert toggle
        item(key = "threshold_settings") {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = thresholdStr,
                            onValueChange = { thresholdStr = MoneyAndDateUtils.sanitizeDecimalInput(it, 2) },
                            label = { Text(stringResource(R.string.cashflow_threshold_label)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                val parsed = thresholdStr.toDoubleOrNull() ?: 5000.0
                                viewModel.updateLowBalanceThreshold(parsed)
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(stringResource(R.string.action_save))
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(stringResource(R.string.cashflow_alert_toggle), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Switch(checked = alertEnabled, onCheckedChange = { alertEnabled = it })
                    }
                }
            }
        }

        item(key = "events_header") {
            Text(
                text = stringResource(R.string.cashflow_events_title),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
            )
        }

        if (forecast.events.isEmpty()) {
            item(key = "no_events") {
                Text(
                    text = stringResource(R.string.cashflow_no_events),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                )
            }
        } else {
            items(
                items = forecast.events,
                key = { "${it.dateIso}_${it.source}_${it.title}_${it.balanceAfter}" }
            ) { ev ->
                val isIn = ev.amount >= 0.0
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
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = ev.title,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${ev.dateIso} • ${ev.source}",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = (if (isIn) "+" else "-") + formatInr(kotlin.math.abs(ev.amount)),
                                color = if (isIn) Color(0xFF10B981) else Color(0xFFEF4444),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = stringResource(R.string.cashflow_balance_after, formatInr(ev.balanceAfter)),
                                color = if (ev.balanceAfter < thresholdValue) Color(0xFFEF4444) else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CashflowKpiCard(
    label: String,
    value: String,
    accent: Color,
    sub: String = "",
    modifier: Modifier = Modifier
) {
    Surface(
        color = accent.copy(alpha = 0.08f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.25f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(label, fontSize = 9.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(value, fontSize = 13.sp, color = accent, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub.isNotBlank()) {
                Text(sub, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
