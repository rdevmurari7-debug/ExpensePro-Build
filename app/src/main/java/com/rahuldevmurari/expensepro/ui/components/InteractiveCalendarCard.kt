package com.rahuldevmurari.expensepro.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rahuldevmurari.expensepro.R
import com.rahuldevmurari.expensepro.data.model.TransactionEntity
import com.rahuldevmurari.expensepro.util.MoneyAndDateUtils
import java.text.DateFormatSymbols
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private data class DayAggregate(
    val inSum: Double = 0.0,
    val outSum: Double = 0.0,
    val hasIncome: Boolean = false,
    val hasExpense: Boolean = false,
    val hasTransfer: Boolean = false
)

/**
 * Formats an INR amount compactly for calendar date cells:
 * - < 1,000 -> "₹510"
 * - 1,000..99,999 -> "₹1.2k" or "₹12k"
 * - >= 1,00,000 -> "₹1.5L" or "₹12L"
 */
fun formatCompactInr(amount: Double): String {
    val value = abs(amount)
    if (value < 0.5) return ""
    return when {
        value < 1000.0 -> {
            val rounded = value.roundToInt()
            if (rounded <= 0) "" else "₹$rounded"
        }
        value < 100_000.0 -> {
            val k = value / 1000.0
            if (k >= 10.0) {
                "₹${k.roundToInt()}k"
            } else {
                val formatted = String.format(Locale.US, "%.1f", k).removeSuffix(".0")
                "₹${formatted}k"
            }
        }
        else -> {
            val l = value / 100_000.0
            if (l >= 10.0) {
                "₹${l.roundToInt()}L"
            } else {
                val formatted = String.format(Locale.US, "%.1f", l).removeSuffix(".0")
                "₹${formatted}L"
            }
        }
    }
}

@Composable
fun InteractiveCalendarCard(
    calendar: Calendar,
    transactions: List<TransactionEntity>,
    selectedDay: Int?,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectMonthYear: (year: Int, monthZeroIndexed: Int) -> Unit,
    onTodayClick: () -> Unit,
    onDayClick: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var showDotsMode by remember { mutableStateOf(false) }
    var showMonthYearPicker by remember { mutableStateOf(false) }

    val currentOnPrev by rememberUpdatedState(onPrevMonth)
    val currentOnNext by rememberUpdatedState(onNextMonth)

    val year = calendar.get(Calendar.YEAR)
    val month = calendar.get(Calendar.MONTH)

    val monthLabel = remember(year, month, Locale.getDefault()) {
        val fmt = SimpleDateFormat("MMMM yyyy", Locale.getDefault())
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        fmt.format(cal.time)
    }

    val todayCal = remember { Calendar.getInstance() }
    val isCurrentMonth = todayCal.get(Calendar.YEAR) == year && todayCal.get(Calendar.MONTH) == month
    val todayDay = todayCal.get(Calendar.DAY_OF_MONTH)

    val daysInMonth = remember(year, month) {
        Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, 1)
        }.getActualMaximum(Calendar.DAY_OF_MONTH)
    }

    val firstDayOffset = remember(year, month) {
        Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, 1)
        }.get(Calendar.DAY_OF_WEEK) - 1 // Sunday = 0
    }

    val weekdayHeaders = remember(Locale.getDefault()) {
        val symbols = DateFormatSymbols.getInstance(Locale.getDefault()).shortWeekdays
        listOf(
            symbols[Calendar.SUNDAY],
            symbols[Calendar.MONDAY],
            symbols[Calendar.TUESDAY],
            symbols[Calendar.WEDNESDAY],
            symbols[Calendar.THURSDAY],
            symbols[Calendar.FRIDAY],
            symbols[Calendar.SATURDAY]
        ).map { it.take(3) }
    }

    val dayStats = remember(transactions, year, month) {
        val map = mutableMapOf<Int, DayAggregate>()
        for (tx in transactions) {
            if (!MoneyAndDateUtils.matchesYearMonth(tx.date, year, month + 1, tx.timestamp)) {
                continue
            }
            val day = MoneyAndDateUtils.extractDayOfMonth(tx.date, tx.timestamp) ?: continue
            val prev = map[day] ?: DayAggregate()
            map[day] = when (tx.type) {
                "Income" -> prev.copy(
                    inSum = prev.inSum + tx.amount,
                    hasIncome = true
                )
                "Expense" -> prev.copy(
                    outSum = prev.outSum + tx.amount,
                    hasExpense = true
                )
                "Transfer" -> prev.copy(hasTransfer = true)
                else -> prev
            }
        }
        map
    }

    val totalCells = firstDayOffset + daysInMonth
    val weeks = (totalCells + 6) / 7

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .pointerInput(year, month) {
                var totalDragX = 0f
                detectHorizontalDragGestures(
                    onDragStart = { totalDragX = 0f },
                    onHorizontalDrag = { _, dragAmount -> totalDragX += dragAmount },
                    onDragEnd = {
                        if (totalDragX < -70f) {
                            currentOnNext()
                        } else if (totalDragX > 70f) {
                            currentOnPrev()
                        }
                        totalDragX = 0f
                    },
                    onDragCancel = { totalDragX = 0f }
                )
            }
            .testTag("interactive_calendar_card")
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)) {
            // Header Row: <  Month Year  >
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onPrevMonth,
                    modifier = Modifier.testTag("calendar_prev_month")
                ) {
                    Icon(
                        imageVector = Icons.Default.ChevronLeft,
                        contentDescription = stringResource(R.string.cal_prev_month),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }

                Surface(
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .clickable { showMonthYearPicker = true }
                        .testTag("calendar_month_year_picker")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CalendarMonth,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = monthLabel,
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                IconButton(
                    onClick = onNextMonth,
                    modifier = Modifier.testTag("calendar_next_month")
                ) {
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = stringResource(R.string.cal_next_month),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            // Sub-header Controls: Today pill + Amount / Dots toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = if (isCurrentMonth) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(
                        1.dp,
                        if (isCurrentMonth) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                        } else {
                            MaterialTheme.colorScheme.outline
                        }
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onTodayClick() }
                        .testTag("calendar_today_button")
                ) {
                    Text(
                        text = stringResource(R.string.cal_today),
                        color = if (isCurrentMonth) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }

                // Segmented Amount / Dots toggle pill
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(2.dp)
                    ) {
                        CalendarModeChip(
                            label = stringResource(R.string.cal_mode_amount),
                            selected = !showDotsMode,
                            onClick = { showDotsMode = false },
                            modifier = Modifier.testTag("calendar_mode_amount")
                        )
                        CalendarModeChip(
                            label = stringResource(R.string.cal_mode_dots),
                            selected = showDotsMode,
                            onClick = { showDotsMode = true },
                            modifier = Modifier.testTag("calendar_mode_dots")
                        )
                    }
                }
            }

            // Weekday Header Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 4.dp)
            ) {
                weekdayHeaders.forEachIndexed { idx, dayName ->
                    val headerColor = if (idx == 0) Color(0xFFEF4444) else MaterialTheme.colorScheme.onSurfaceVariant
                    Text(
                        text = dayName,
                        color = headerColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Calendar Grid Rows
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                for (w in 0 until weeks) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        for (d in 0 until 7) {
                            val cellIndex = w * 7 + d
                            val dayNum = cellIndex - firstDayOffset + 1
                            if (dayNum in 1..daysInMonth) {
                                val agg = dayStats[dayNum]
                                val isToday = isCurrentMonth && dayNum == todayDay
                                val isSelected = selectedDay == dayNum
                                val hasAnyActivity = agg != null && (agg.hasIncome || agg.hasExpense || agg.hasTransfer)

                                val bgColor = when {
                                    isSelected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                                    isToday -> Color(0xFF2563EB).copy(alpha = 0.12f)
                                    hasAnyActivity -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                    else -> Color.Transparent
                                }
                                val borderColor = when {
                                    isSelected -> MaterialTheme.colorScheme.primary
                                    isToday -> Color(0xFF2563EB)
                                    else -> Color.Transparent
                                }
                                val borderWidth = if (isSelected) 1.5.dp else 1.dp

                                val dayTextColor = when {
                                    isSelected -> MaterialTheme.colorScheme.primary
                                    isToday -> Color(0xFF2563EB)
                                    d == 0 -> Color(0xFFEF4444)
                                    else -> MaterialTheme.colorScheme.onSurface
                                }

                                val cellHeight = if (showDotsMode) 44.dp else 56.dp

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(cellHeight)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(bgColor)
                                        .border(borderWidth, borderColor, RoundedCornerShape(10.dp))
                                        .clickable { onDayClick(dayNum) }
                                        .padding(horizontal = 2.dp, vertical = 4.dp)
                                        .testTag("calendar_day_$dayNum"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)
                                    ) {
                                        Text(
                                            text = "$dayNum",
                                            color = dayTextColor,
                                            fontSize = 12.sp,
                                            fontWeight = if (isToday || isSelected || hasAnyActivity) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1,
                                            softWrap = false,
                                            style = LocalTextStyle.current.copy(
                                                platformStyle = PlatformTextStyle(includeFontPadding = false),
                                                lineHeight = 14.sp
                                            )
                                        )

                                        if (agg != null && hasAnyActivity) {
                                            if (showDotsMode) {
                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    if (agg.hasExpense) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(5.dp)
                                                                .clip(CircleShape)
                                                                .background(Color(0xFFEF4444))
                                                        )
                                                    }
                                                    if (agg.hasIncome) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(5.dp)
                                                                .clip(CircleShape)
                                                                .background(Color(0xFF10B981))
                                                        )
                                                    }
                                                    if (agg.hasTransfer && !agg.hasExpense && !agg.hasIncome) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(5.dp)
                                                                .clip(CircleShape)
                                                                .background(Color(0xFF3B82F6))
                                                        )
                                                    }
                                                }
                                            } else {
                                                val displayText: String
                                                val tintColor: Color
                                                val secondaryDotColor: Color?
                                                when {
                                                    agg.hasExpense && !agg.hasIncome -> {
                                                        displayText = formatCompactInr(agg.outSum)
                                                        tintColor = Color(0xFFEF4444)
                                                        secondaryDotColor = null
                                                    }
                                                    agg.hasIncome && !agg.hasExpense -> {
                                                        displayText = formatCompactInr(agg.inSum)
                                                        tintColor = Color(0xFF10B981)
                                                        secondaryDotColor = null
                                                    }
                                                    agg.hasIncome && agg.hasExpense -> {
                                                        if (agg.outSum >= agg.inSum) {
                                                            displayText = formatCompactInr(agg.outSum)
                                                            tintColor = Color(0xFFEF4444)
                                                            secondaryDotColor = if (agg.inSum >= 0.5) Color(0xFF10B981) else null
                                                        } else {
                                                            displayText = formatCompactInr(agg.inSum)
                                                            tintColor = Color(0xFF10B981)
                                                            secondaryDotColor = if (agg.outSum >= 0.5) Color(0xFFEF4444) else null
                                                        }
                                                    }
                                                    else -> {
                                                        displayText = "Trf"
                                                        tintColor = Color(0xFF3B82F6)
                                                        secondaryDotColor = null
                                                    }
                                                }

                                                if (displayText.isNotEmpty()) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterHorizontally)
                                                    ) {
                                                        Text(
                                                            text = displayText,
                                                            color = tintColor,
                                                            fontSize = if (displayText.length >= 6) 8.sp else 9.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            letterSpacing = (-0.2).sp,
                                                            maxLines = 1,
                                                            softWrap = false,
                                                            overflow = TextOverflow.Clip,
                                                            style = LocalTextStyle.current.copy(
                                                                platformStyle = PlatformTextStyle(includeFontPadding = false),
                                                                lineHeight = 10.sp
                                                            )
                                                        )
                                                        if (secondaryDotColor != null) {
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(4.dp)
                                                                    .clip(CircleShape)
                                                                    .background(secondaryDotColor)
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                Spacer(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(if (showDotsMode) 44.dp else 56.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Subtle swipe hint
            Text(
                text = stringResource(R.string.cal_swipe_hint),
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                fontSize = 9.5.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
            )
        }
    }

    if (showMonthYearPicker) {
        MonthYearPickerDialog(
            initialYear = year,
            initialMonthZeroIndexed = month,
            onDismiss = { showMonthYearPicker = false },
            onApply = { pickedYear, pickedMonth ->
                showMonthYearPicker = false
                onSelectMonthYear(pickedYear, pickedMonth)
            }
        )
    }
}

@Composable
private fun CalendarModeChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun MonthYearPickerDialog(
    initialYear: Int,
    initialMonthZeroIndexed: Int,
    onDismiss: () -> Unit,
    onApply: (year: Int, monthZeroIndexed: Int) -> Unit
) {
    val minYear = 2015
    val maxYear = remember { Calendar.getInstance().get(Calendar.YEAR) + 25 }
    val years = remember(maxYear) { (minYear..maxYear).toList() }

    var selectedYear by remember { mutableStateOf(initialYear.coerceIn(minYear, maxYear)) }
    var selectedMonth by remember { mutableStateOf(initialMonthZeroIndexed.coerceIn(0, 11)) }

    val yearListState = rememberLazyListState(
        initialFirstVisibleItemIndex = (selectedYear - minYear - 1).coerceIn(0, years.lastIndex)
    )
    LaunchedEffect(selectedYear) {
        val targetIndex = (selectedYear - minYear - 1).coerceIn(0, years.lastIndex)
        yearListState.animateScrollToItem(targetIndex)
    }

    val shortMonths = remember(Locale.getDefault()) {
        DateFormatSymbols.getInstance(Locale.getDefault()).shortMonths.take(12)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.cal_pick_month_year),
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.cal_year_label),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = { if (selectedYear > minYear) selectedYear -= 1 },
                        enabled = selectedYear > minYear,
                        modifier = Modifier.testTag("calendar_year_prev")
                    ) {
                        Icon(
                            imageVector = Icons.Default.ChevronLeft,
                            contentDescription = stringResource(R.string.cal_prev_month),
                            tint = if (selectedYear > minYear) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f)
                            }
                        )
                    }

                    LazyRow(
                        state = yearListState,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        items(years, key = { it }) { yr ->
                            val isSel = yr == selectedYear
                            Surface(
                                color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { selectedYear = yr }
                                    .testTag("calendar_year_$yr")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                ) {
                                    Text(
                                        text = "$yr",
                                        color = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    IconButton(
                        onClick = { if (selectedYear < maxYear) selectedYear += 1 },
                        enabled = selectedYear < maxYear,
                        modifier = Modifier.testTag("calendar_year_next")
                    ) {
                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = stringResource(R.string.cal_next_month),
                            tint = if (selectedYear < maxYear) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f)
                            }
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.cal_month_label),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (row in 0 until 4) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            for (col in 0 until 3) {
                                val mIdx = row * 3 + col
                                val isSel = mIdx == selectedMonth
                                Surface(
                                    color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { selectedMonth = mIdx }
                                        .testTag("calendar_month_$mIdx")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = shortMonths[mIdx],
                                            color = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onApply(selectedYear, selectedMonth) },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("calendar_picker_apply")
            ) {
                Text(stringResource(R.string.cal_apply))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("calendar_picker_cancel")
            ) {
                Text(stringResource(R.string.cal_cancel))
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayTransactionsBottomSheet(
    dayNumber: Int,
    monthYearLabel: String,
    formattedDateStr: String,
    transactions: List<TransactionEntity>,
    onAddEntryOnDate: (String) -> Unit,
    onEditTx: (TransactionEntity) -> Unit,
    onDeleteTx: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sorted = remember(transactions) {
        MoneyAndDateUtils.sortTransactionsDescending(transactions)
    }

    val totalIn = remember(sorted) {
        sorted.filter { it.type == "Income" }.sumOf { it.amount }
    }
    val totalOut = remember(sorted) {
        sorted.filter { it.type == "Expense" }.sumOf { it.amount }
    }
    val net = totalIn - totalOut

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            // Sheet Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "$dayNumber $monthYearLabel",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = stringResource(R.string.cal_day_sheet_entries, sorted.size),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("calendar_day_sheet_close")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.cal_cancel)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Summary Pills: In / Out / Net
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DaySummaryPill(
                    label = stringResource(R.string.cal_total_in),
                    value = formatInr(totalIn),
                    color = Color(0xFF10B981),
                    modifier = Modifier.weight(1f)
                )
                DaySummaryPill(
                    label = stringResource(R.string.cal_total_out),
                    value = formatInr(totalOut),
                    color = Color(0xFFEF4444),
                    modifier = Modifier.weight(1f)
                )
                DaySummaryPill(
                    label = stringResource(R.string.cal_net),
                    value = formatInr(net),
                    color = if (net >= 0.0) Color(0xFF2563EB) else Color(0xFFEF4444),
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Transactions List or Empty State
            if (sorted.isEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.cal_no_entries_day),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 28.dp, horizontal = 16.dp)
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(items = sorted, key = { it.id }) { tx ->
                        TransactionItemCard(
                            transaction = tx,
                            onEdit = {
                                onDismiss()
                                onEditTx(tx)
                            },
                            onDelete = { onDeleteTx(tx.id) }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Quick Add Entry on this Date (blocked for future dates)
            val isFutureDate = remember(formattedDateStr) {
                MoneyAndDateUtils.isFutureIsoDate(formattedDateStr)
            }
            if (isFutureDate) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("calendar_day_future_hint")
                ) {
                    Text(
                        text = stringResource(R.string.cal_future_date_no_tx),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                    )
                }
            } else {
                Button(
                    onClick = { onAddEntryOnDate(formattedDateStr) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("calendar_day_add_entry_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.cal_add_entry_on_date),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun DaySummaryPill(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = color.copy(alpha = 0.1f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.25f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                color = color,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
