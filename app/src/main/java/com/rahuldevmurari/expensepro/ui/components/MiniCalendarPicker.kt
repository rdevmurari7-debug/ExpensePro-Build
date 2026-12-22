package com.rahuldevmurari.expensepro.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Reusable DatePickerField that looks like an OutlinedTextField with a calendar icon.
 * Clicking anywhere on the field opens the sleek MiniCalendarDatePickerDialog.
 */
@Composable
fun DatePickerField(
    date: String,
    onDateChange: (String) -> Unit,
    label: String = "Date",
    modifier: Modifier = Modifier,
    maxDateMillis: Long? = null
) {
    var showDatePicker by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        OutlinedTextField(
            value = date,
            onValueChange = {},
            readOnly = true,
            label = { Text(label, color = Color(0xFF9CA3AF), fontSize = 11.sp) },
            trailingIcon = {
                IconButton(onClick = { showDatePicker = true }) {
                    Icon(
                        imageVector = Icons.Default.CalendarMonth,
                        contentDescription = "Open Date Picker",
                        tint = Color(0xFF60A5FA),
                        modifier = Modifier.size(20.dp)
                    )
                }
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Color(0xFF3B82F6),
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                unfocusedTextColor = MaterialTheme.colorScheme.onSurface
            ),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )

        // Overlay transparent clickable layer so clicking anywhere opens the picker
        Box(
            modifier = Modifier
                .matchParentSize()
                .clip(RoundedCornerShape(14.dp))
                .clickable { showDatePicker = true }
        )
    }

    if (showDatePicker) {
        MiniCalendarDatePickerDialog(
            initialDateStr = date,
            onDateSelected = { selected ->
                onDateChange(selected)
                showDatePicker = false
            },
            onDismiss = { showDatePicker = false },
            maxDateMillis = maxDateMillis
        )
    }
}

/**
 * Compact, beautiful dark-themed Mini Calendar Dialog (Chhota Calendar)
 * Allows browsing months with < > arrows, highlights the currently selected date,
 * and clicking on ANY day cell instantly selects that date.
 */
@Composable
fun MiniCalendarDatePickerDialog(
    initialDateStr: String,
    onDateSelected: (String) -> Unit,
    onDismiss: () -> Unit,
    maxDateMillis: Long? = null
) {
    val todayCal = remember { Calendar.getInstance() }
    val todayYear = todayCal.get(Calendar.YEAR)
    val todayMonth = todayCal.get(Calendar.MONTH)
    val todayDay = todayCal.get(Calendar.DAY_OF_MONTH)

    // Parse initial date
    val (parsedYear, parsedMonth, parsedDay) = remember(initialDateStr) {
        val parts = initialDateStr.split("-")
        if (parts.size == 3) {
            val y = parts[0].toIntOrNull() ?: todayYear
            val m = (parts[1].toIntOrNull() ?: (todayMonth + 1)) - 1
            val d = parts[2].toIntOrNull() ?: todayDay
            Triple(y, m, d)
        } else {
            Triple(todayYear, todayMonth, todayDay)
        }
    }

    var selectedYear by remember { mutableIntStateOf(parsedYear) }
    var selectedMonth by remember { mutableIntStateOf(parsedMonth) }
    var selectedDay by remember { mutableIntStateOf(parsedDay) }

    // Navigation month calendar state
    var displayCal by remember {
        mutableStateOf(
            Calendar.getInstance().apply {
                set(Calendar.YEAR, parsedYear)
                set(Calendar.MONTH, parsedMonth)
                set(Calendar.DAY_OF_MONTH, 1)
            }
        )
    }

    val maxDateParts = remember(maxDateMillis) {
        maxDateMillis?.let { ms ->
            val cal = Calendar.getInstance().apply { timeInMillis = ms }
            Triple(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH))
        }
    }

    fun isAfterMaxDate(year: Int, month0: Int, day: Int): Boolean {
        val max = maxDateParts ?: return false
        return when {
            year != max.first -> year > max.first
            month0 != max.second -> month0 > max.second
            else -> day > max.third
        }
    }

    val currentDisplayYear = displayCal.get(Calendar.YEAR)
    val currentDisplayMonth = displayCal.get(Calendar.MONTH)
    val canGoNextMonth = remember(currentDisplayYear, currentDisplayMonth, maxDateParts) {
        val max = maxDateParts ?: return@remember true
        currentDisplayYear < max.first || (currentDisplayYear == max.first && currentDisplayMonth < max.second)
    }

    val monthHeaderFormat = remember { SimpleDateFormat("MMMM yyyy", Locale.getDefault()) }
    val headerText = remember(displayCal) { monthHeaderFormat.format(displayCal.time) }

    // Compute calendar grid parameters
    val tempCal = Calendar.getInstance().apply {
        set(Calendar.YEAR, currentDisplayYear)
        set(Calendar.MONTH, currentDisplayMonth)
        set(Calendar.DAY_OF_MONTH, 1)
    }
    val firstDayOfWeek = tempCal.get(Calendar.DAY_OF_WEEK) - 1 // 0 for Sunday
    val daysInMonth = tempCal.getActualMaximum(Calendar.DAY_OF_MONTH)

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                // Top Header: Title & Close Button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF2563EB).copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.CalendarMonth,
                                contentDescription = null,
                                tint = Color(0xFF2563EB),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "Select Date",
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            val formattedSelection = String.format(
                                Locale.US,
                                "%04d-%02d-%02d",
                                selectedYear,
                                selectedMonth + 1,
                                selectedDay
                            )
                            Text(
                                text = "Picked: $formattedSelection",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Month Navigation Row (< October 2026 > and "Today" button)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            val newCal = Calendar.getInstance().apply {
                                time = displayCal.time
                                add(Calendar.MONTH, -1)
                            }
                            displayCal = newCal
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ChevronLeft,
                            contentDescription = "Previous Month",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Text(
                        text = headerText,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )

                    IconButton(
                        onClick = {
                            if (canGoNextMonth) {
                                val newCal = Calendar.getInstance().apply {
                                    time = displayCal.time
                                    add(Calendar.MONTH, 1)
                                }
                                displayCal = newCal
                            }
                        },
                        enabled = canGoNextMonth,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = "Next Month",
                            tint = if (canGoNextMonth) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f)
                            },
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Days of Week Header: S, M, T, W, T, F, S
                val daysOfWeek = listOf("S", "M", "T", "W", "T", "F", "S")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceAround
                ) {
                    daysOfWeek.forEach { d ->
                        Text(
                            text = d,
                            color = Color(0xFF9CA3AF),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.width(36.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Calendar Day Grid
                val totalCells = firstDayOfWeek + daysInMonth
                val totalWeeks = (totalCells + 6) / 7
                var dayCounter = 1

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    for (week in 0 until totalWeeks) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceAround,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            for (dayOfWeek in 0..6) {
                                val cellIndex = week * 7 + dayOfWeek
                                if (cellIndex < firstDayOfWeek || dayCounter > daysInMonth) {
                                    Box(modifier = Modifier.size(36.dp))
                                } else {
                                    val currentDayNum = dayCounter
                                    val isSelected = (currentDisplayYear == selectedYear &&
                                            currentDisplayMonth == selectedMonth &&
                                            currentDayNum == selectedDay)
                                    val isToday = (currentDisplayYear == todayYear &&
                                            currentDisplayMonth == todayMonth &&
                                            currentDayNum == todayDay)
                                    val isDisabled = isAfterMaxDate(
                                        currentDisplayYear,
                                        currentDisplayMonth,
                                        currentDayNum
                                    )

                                    val bgModifier = when {
                                        isSelected && !isDisabled -> Modifier.background(Color(0xFF2563EB))
                                        isToday -> Modifier
                                            .background(Color(0xFF2563EB).copy(alpha = 0.15f))
                                            .border(1.dp, Color(0xFF3B82F6), CircleShape)
                                        else -> Modifier.background(Color.Transparent)
                                    }

                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .then(bgModifier)
                                            .clickable(enabled = !isDisabled) {
                                                selectedYear = currentDisplayYear
                                                selectedMonth = currentDisplayMonth
                                                selectedDay = currentDayNum

                                                val formatted = String.format(
                                                    Locale.US,
                                                    "%04d-%02d-%02d",
                                                    currentDisplayYear,
                                                    currentDisplayMonth + 1,
                                                    currentDayNum
                                                )
                                                // Instant selection and callback!
                                                onDateSelected(formatted)
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = currentDayNum.toString(),
                                            color = when {
                                                isDisabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f)
                                                isSelected -> Color.White
                                                isToday -> Color(0xFF2563EB)
                                                else -> MaterialTheme.colorScheme.onSurface
                                            },
                                            fontSize = 13.sp,
                                            fontWeight = if ((isSelected && !isDisabled) || isToday) FontWeight.Bold else FontWeight.Normal
                                        )
                                    }
                                    dayCounter++
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Bottom Buttons: "Today" shortcut and "Cancel"
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                    }

                    val isTodayAllowed = !isAfterMaxDate(todayYear, todayMonth, todayDay)
                    Button(
                        onClick = {
                            val max = maxDateParts
                            val targetY = if (isTodayAllowed || max == null) todayYear else max.first
                            val targetM = if (isTodayAllowed || max == null) todayMonth else max.second
                            val targetD = if (isTodayAllowed || max == null) todayDay else max.third
                            val targetStr = String.format(
                                Locale.US,
                                "%04d-%02d-%02d",
                                targetY,
                                targetM + 1,
                                targetD
                            )
                            onDateSelected(targetStr)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Select Today", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
