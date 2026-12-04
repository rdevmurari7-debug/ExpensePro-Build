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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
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


// ============================================================================
// 1. PDF MONTHLY PASSBOOK DIALOG (Download & 1-Click WhatsApp Share)
// ============================================================================
@Composable
fun PdfPassbookDialog(
    userName: String,
    allTransactions: List<TransactionEntity>,
    currentMonthCalendar: Calendar,
    metrics: MonthlyMetrics,
    customDateRangeLabel: String? = null,
    customRangeTransactions: List<TransactionEntity>? = null,
    customRangeStartDate: String? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val hasCustomRange = !customDateRangeLabel.isNullOrBlank() && customRangeTransactions != null
    var selectedScope by remember(hasCustomRange) {
        mutableStateOf(if (hasCustomRange) "custom" else "month")
    } // "custom", "month", or "all"

    val monthFormat = remember { SimpleDateFormat("MMMM yyyy", Locale.getDefault()) }
    val monthLabel = remember(currentMonthCalendar) { monthFormat.format(currentMonthCalendar.time) }

    val targetTxs = when (selectedScope) {
        "custom" -> customRangeTransactions ?: metrics.monthTransactions
        "month" -> metrics.monthTransactions
        else -> allTransactions
    }
    val periodTitle = when (selectedScope) {
        "custom" -> "Range: ${customDateRangeLabel ?: monthLabel}"
        "month" -> monthLabel
        else -> "All-Time Passbook"
    }

    val openingBalance = remember(allTransactions, selectedScope, currentMonthCalendar, customRangeStartDate) {
        val periodStartEpochDay = when (selectedScope) {
            "custom" -> com.rahuldevmurari.expensepro.util.MoneyAndDateUtils.parseDateParts(customRangeStartDate)?.epochDay
            "month" -> com.rahuldevmurari.expensepro.util.MoneyAndDateUtils.toEpochDay(
                currentMonthCalendar.get(Calendar.YEAR),
                currentMonthCalendar.get(Calendar.MONTH) + 1,
                1
            )
            else -> null
        }
        com.rahuldevmurari.expensepro.util.MoneyAndDateUtils.computeOpeningBalance(allTransactions, periodStartEpochDay)
    }

    val periodIncome = remember(targetTxs) { targetTxs.filter { it.type == "Income" }.sumOf { it.amount } }
    val periodExpense = remember(targetTxs) { targetTxs.filter { it.type == "Expense" }.sumOf { it.amount } }
    val periodNet = periodIncome - periodExpense
    var savedPdfResult by remember(selectedScope) { mutableStateOf<com.rahuldevmurari.expensepro.util.SavedExportResult?>(null) }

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
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF2563EB).copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.PictureAsPdf,
                                contentDescription = null,
                                tint = Color(0xFF2563EB),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "PDF Passbook Statement",
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "Income, Expense, Bank & Category Report",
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

                Spacer(modifier = Modifier.height(14.dp))

                // Period Toggle: Custom Range (if active) / Current Month / All-Time
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (hasCustomRange) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selectedScope == "custom") Color(0xFF2563EB) else Color.Transparent)
                                .clickable { selectedScope = "custom" }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Custom (${customRangeTransactions?.size ?: 0})",
                                color = if (selectedScope == "custom") Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selectedScope == "month") Color(0xFF2563EB) else Color.Transparent)
                            .clickable { selectedScope = "month" }
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (hasCustomRange) "Month" else monthLabel,
                            color = if (selectedScope == "month") Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selectedScope == "all") Color(0xFF2563EB) else Color.Transparent)
                            .clickable { selectedScope = "all" }
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "All (${allTransactions.size})",
                            color = if (selectedScope == "all") Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
                if (selectedScope == "custom" && !customDateRangeLabel.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Active Range: $customDateRangeLabel",
                        color = Color(0xFF2563EB),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Passbook Preview Summary Box
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Account Holder:", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                            Text(userName, color = MaterialTheme.colorScheme.onSurface, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Total Credit (Money In):", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                            Text("+ ${formatInr(periodIncome)}", color = Color(0xFF10B981), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Total Debit (Money Out):", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                            Text("- ${formatInr(periodExpense)}", color = Color(0xFFEF4444), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Net Passbook Balance:", color = MaterialTheme.colorScheme.onSurface, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text(
                                text = formatInr(periodNet),
                                color = if (periodNet >= 0) Color(0xFF10B981) else Color(0xFFEF4444),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        Text(
                            text = "Includes ${targetTxs.size} transactions, Bank & Cash balance summary, and Category breakdown.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 10.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Saved Folder Path Confirmation Banner
                val currentSavedPdf = savedPdfResult
                if (currentSavedPdf != null) {
                    Surface(
                        color = Color(0xFF10B981).copy(alpha = 0.12f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.FolderOpen,
                                    contentDescription = null,
                                    tint = Color(0xFF10B981),
                                    modifier = Modifier.size(18.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Saved to ${currentSavedPdf.folderPath}",
                                        color = Color(0xFF10B981),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = currentSavedPdf.fullDisplayPath,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 10.sp,
                                        lineHeight = 14.sp
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { PdfPassbookExporter.openPdfViewer(context, currentSavedPdf.shareableFile) },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, Color(0xFF10B981)),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Open PDF", color = Color(0xFF10B981), fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                }
                                OutlinedButton(
                                    onClick = {
                                        PdfPassbookExporter.shareOrSavePdf(
                                            context = context,
                                            file = currentSavedPdf.shareableFile,
                                            title = "Share PDF Passbook ($periodTitle)"
                                        )
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, Color(0xFF2563EB)),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Share PDF", color = Color(0xFF2563EB), fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }

                // 1-Click Save PDF Directly to Download/ExpensePro Folder
                Button(
                    onClick = {
                        val saved = PdfPassbookExporter.generateAndSavePassbookPdf(
                            context = context,
                            userName = userName,
                            periodLabel = periodTitle,
                            transactions = targetTxs,
                            balanceBank = metrics.balanceAccount,
                            balanceCash = metrics.balanceCash,
                            balanceCreditCard = metrics.balanceCreditCard,
                            totalNetWorth = metrics.totalNetWorth,
                            openingBalance = openingBalance
                        )
                        if (saved != null) {
                            savedPdfResult = saved
                            Toast.makeText(
                                context,
                                "PDF saved to ${saved.fullDisplayPath}",
                                Toast.LENGTH_LONG
                            ).show()
                        } else {
                            Toast.makeText(context, "Could not generate PDF Passbook", Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Save PDF to Download/ExpensePro", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 1-Click Save & Share PDF on WhatsApp
                OutlinedButton(
                    onClick = {
                        val saved = PdfPassbookExporter.generateAndSavePassbookPdf(
                            context = context,
                            userName = userName,
                            periodLabel = periodTitle,
                            transactions = targetTxs,
                            balanceBank = metrics.balanceAccount,
                            balanceCash = metrics.balanceCash,
                            balanceCreditCard = metrics.balanceCreditCard,
                            totalNetWorth = metrics.totalNetWorth,
                            openingBalance = openingBalance
                        )
                        if (saved != null) {
                            savedPdfResult = saved
                            Toast.makeText(
                                context,
                                "Saved to ${saved.folderPath} • Opening WhatsApp...",
                                Toast.LENGTH_LONG
                            ).show()
                            PdfPassbookExporter.sharePdfOnWhatsApp(
                                context = context,
                                file = saved.shareableFile,
                                periodLabel = periodTitle,
                                totalIncome = periodIncome,
                                totalExpense = periodExpense,
                                netBalance = periodNet
                            )
                        } else {
                            Toast.makeText(context, "Could not generate PDF Passbook", Toast.LENGTH_SHORT).show()
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.5.dp, Color(0xFF10B981)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, tint = Color(0xFF10B981), modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Save & Share PDF on WhatsApp", color = Color(0xFF10B981), fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

// ============================================================================
