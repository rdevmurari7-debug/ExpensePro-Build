package com.rahuldevmurari.expensepro.ui.components

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableChart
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
import androidx.compose.ui.window.Dialog
import com.rahuldevmurari.expensepro.data.model.TransactionEntity
import com.rahuldevmurari.expensepro.util.ExcelExporter
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@Composable
fun ExportExcelDialog(
    allTransactions: List<TransactionEntity>,
    currentMonthCalendar: Calendar,
    customDateRangeLabel: String? = null,
    customRangeTransactions: List<TransactionEntity>? = null,
    customRangeStartDate: String? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val hasCustomRange = !customDateRangeLabel.isNullOrBlank() && customRangeTransactions != null
    var exportScope by remember(hasCustomRange) {
        mutableStateOf(if (hasCustomRange) "custom" else "current")
    } // "custom", "current", or "all"

    val monthFormat = remember { SimpleDateFormat("MMMM yyyy", Locale.getDefault()) }
    val monthLabel = remember(currentMonthCalendar) { monthFormat.format(currentMonthCalendar.time) }

    val targetMonth = currentMonthCalendar.get(Calendar.MONTH)
    val targetYear = currentMonthCalendar.get(Calendar.YEAR)

    val currentMonthTxs = remember(allTransactions, currentMonthCalendar) {
        allTransactions.filter { tx ->
            com.rahuldevmurari.expensepro.util.MoneyAndDateUtils.matchesYearMonth(
                tx.date, targetYear, targetMonth + 1, tx.timestamp
            )
        }
    }

    val selectedTransactions = when (exportScope) {
        "custom" -> customRangeTransactions ?: currentMonthTxs
        "current" -> currentMonthTxs
        else -> allTransactions
    }

    val openingBalance = remember(allTransactions, exportScope, currentMonthCalendar, customRangeStartDate) {
        val periodStartEpochDay = when (exportScope) {
            "custom" -> com.rahuldevmurari.expensepro.util.MoneyAndDateUtils.parseDateParts(customRangeStartDate)?.epochDay
            "current" -> com.rahuldevmurari.expensepro.util.MoneyAndDateUtils.toEpochDay(targetYear, targetMonth + 1, 1)
            else -> null
        }
        com.rahuldevmurari.expensepro.util.MoneyAndDateUtils.computeOpeningBalance(allTransactions, periodStartEpochDay)
    }

    var savedExcelResult by remember(exportScope) { mutableStateOf<com.rahuldevmurari.expensepro.util.SavedExportResult?>(null) }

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
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF10B981).copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.TableChart,
                                contentDescription = null,
                                tint = Color(0xFF059669),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "Export to Excel",
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Download as .CSV spreadsheet",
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

                // Scope Options: Current Month vs All Time
                Text(
                    text = "SELECT DATA RANGE",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Option 0: Custom Date Range (when active in Finance tab)
                if (hasCustomRange) {
                    val customSelected = exportScope == "custom"
                    Surface(
                        color = if (customSelected) Color(0xFF2563EB).copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(
                            if (customSelected) 1.5.dp else 1.dp,
                            if (customSelected) Color(0xFF2563EB) else MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { exportScope = "custom" }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = "Custom Range: $customDateRangeLabel",
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${customRangeTransactions?.size ?: 0} filtered transactions",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 12.sp
                                )
                            }
                            if (customSelected) {
                                Icon(imageVector = Icons.Default.Check, contentDescription = null, tint = Color(0xFF2563EB))
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }

                // Option 1: Current Month
                val currentSelected = exportScope == "current"
                Surface(
                    color = if (currentSelected) Color(0xFF059669).copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(
                        if (currentSelected) 1.5.dp else 1.dp,
                        if (currentSelected) Color(0xFF059669) else MaterialTheme.colorScheme.outline
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { exportScope = "current" }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "$monthLabel Only",
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${currentMonthTxs.size} transactions in current view",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp
                            )
                        }
                        if (currentSelected) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = Color(0xFF059669)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Option 2: All Time
                val allSelected = exportScope == "all"
                Surface(
                    color = if (allSelected) Color(0xFF059669).copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(
                        if (allSelected) 1.5.dp else 1.dp,
                        if (allSelected) Color(0xFF059669) else MaterialTheme.colorScheme.outline
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { exportScope = "all" }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "All Transactions",
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${allTransactions.size} total entries in database",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp
                            )
                        }
                        if (allSelected) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = Color(0xFF059669)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Info card explaining format
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Description,
                            contentDescription = null,
                            tint = Color(0xFF2563EB),
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Saves directly to Download/ExpensePro folder and opens cleanly in MS Excel, Google Sheets, or Numbers.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp,
                            lineHeight = 15.sp
                        )
                    }
                }

                val currentSavedExcel = savedExcelResult
                if (currentSavedExcel != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        color = Color(0xFF059669).copy(alpha = 0.12f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Color(0xFF059669).copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.FolderOpen,
                                contentDescription = null,
                                tint = Color(0xFF059669),
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Saved to ${currentSavedExcel.folderPath}",
                                    color = Color(0xFF059669),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = currentSavedExcel.fullDisplayPath,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 10.sp,
                                    lineHeight = 14.sp
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Save Directly to Download/ExpensePro Button
                Button(
                    onClick = {
                        if (selectedTransactions.isEmpty()) {
                            Toast.makeText(context, "No transactions to export", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        val prefix = when (exportScope) {
                            "custom" -> "ExpensePro_Range_${(customDateRangeLabel ?: "Custom").replace(Regex("[^A-Za-z0-9_-]"), "_")}"
                            "current" -> "ExpensePro_${monthLabel.replace(" ", "_")}"
                            else -> "ExpensePro_All"
                        }
                        val rangeHeader = when (exportScope) {
                            "custom" -> customDateRangeLabel
                            "current" -> monthLabel
                            else -> "All Time"
                        }
                        val saved = ExcelExporter.exportAndSaveToDedicatedFolder(context, selectedTransactions, prefix, rangeHeader, openingBalance)
                        if (saved != null) {
                            savedExcelResult = saved
                            Toast.makeText(
                                context,
                                "Excel saved to ${saved.fullDisplayPath}",
                                Toast.LENGTH_LONG
                            ).show()
                        } else {
                            Toast.makeText(context, "Failed to create export file", Toast.LENGTH_LONG).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Download,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Save to Download/ExpensePro (${selectedTransactions.size})",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Save & Share / Open in Excel Button
                OutlinedButton(
                    onClick = {
                        if (selectedTransactions.isEmpty()) {
                            Toast.makeText(context, "No transactions to export", Toast.LENGTH_SHORT).show()
                            return@OutlinedButton
                        }
                        val prefix = when (exportScope) {
                            "custom" -> "ExpensePro_Range_${(customDateRangeLabel ?: "Custom").replace(Regex("[^A-Za-z0-9_-]"), "_")}"
                            "current" -> "ExpensePro_${monthLabel.replace(" ", "_")}"
                            else -> "ExpensePro_All"
                        }
                        val rangeHeader = when (exportScope) {
                            "custom" -> customDateRangeLabel
                            "current" -> monthLabel
                            else -> "All Time"
                        }
                        val saved = savedExcelResult
                            ?: ExcelExporter.exportAndSaveToDedicatedFolder(context, selectedTransactions, prefix, rangeHeader, openingBalance)
                        if (saved != null) {
                            savedExcelResult = saved
                            Toast.makeText(
                                context,
                                "Saved to ${saved.folderPath} • Opening share sheet...",
                                Toast.LENGTH_LONG
                            ).show()
                            ExcelExporter.shareFile(context, saved.shareableFile, "ExpensePro $prefix Report")
                        } else {
                            Toast.makeText(context, "Failed to create export file", Toast.LENGTH_LONG).show()
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.5.dp, Color(0xFF059669)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = null,
                        tint = Color(0xFF059669),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Share / Open in Excel",
                        color = Color(0xFF059669),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}
