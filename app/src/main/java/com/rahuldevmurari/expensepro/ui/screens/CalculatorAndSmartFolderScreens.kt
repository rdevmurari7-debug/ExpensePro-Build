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


// 5. BUILT-IN EMI, SIP & GST SMART FINANCIAL CALCULATOR SCREEN
// ============================================================================
@Composable
fun CalculatorScreen(viewModel: ExpenseViewModel) {
    val context = LocalContext.current
    var activeTab by remember { mutableStateOf("EMI") } // "EMI", "SIP", "GST"

    // EMI State
    var loanAmountStr by remember { mutableStateOf("500000") }
    var emiRateStr by remember { mutableStateOf("9.5") }
    var emiTenureMonthsStr by remember { mutableStateOf("60") }

    // SIP State
    var sipMonthlyStr by remember { mutableStateOf("5000") }
    var sipReturnRateStr by remember { mutableStateOf("12") }
    var sipYearsStr by remember { mutableStateOf("10") }

    // GST State
    var gstAmountStr by remember { mutableStateOf("10000") }
    var gstRate by remember { mutableStateOf(18.0) }
    var gstInclusive by remember { mutableStateOf(false) } // false = Add GST (Exclusive), true = Remove GST (Inclusive)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            SubScreenHeader(
                title = "EMI, SIP & GST Calculator",
                subtitle = "Instant financial calculations & WhatsApp share",
                onBack = { viewModel.navigateTo("home") }
            )
        }

        // Calculator Mode Switcher
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    "EMI" to "🏦 Loan EMI",
                    "SIP" to "📈 SIP Return",
                    "GST" to "🧾 GST Tax"
                ).forEach { (tabId, tabTitle) ->
                    val isSelected = activeTab == tabId
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSelected) Color(0xFF2563EB) else Color.Transparent)
                            .clickable { activeTab = tabId }
                            .padding(vertical = 10.dp, horizontal = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tabTitle,
                            color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        if (activeTab == "EMI") {
            val principal = loanAmountStr.toDoubleOrNull() ?: 0.0
            val annualRate = emiRateStr.toDoubleOrNull() ?: 0.0
            val months = (emiTenureMonthsStr.toIntOrNull() ?: 1).coerceAtLeast(1)
            val monthlyRate = annualRate / 12.0 / 100.0

            val emi = if (principal > 0 && monthlyRate > 0) {
                val factor = (1.0 + monthlyRate).pow(months.toDouble())
                (principal * monthlyRate * factor) / (factor - 1.0)
            } else if (principal > 0) {
                principal / months
            } else 0.0

            val totalPayable = emi * months
            val totalInterest = (totalPayable - principal).coerceAtLeast(0.0)
            val principalFraction = if (totalPayable > 0) (principal / totalPayable).toFloat().coerceIn(0f, 1f) else 1f

            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Loan EMI Details", color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)

                        OutlinedTextField(
                            value = loanAmountStr,
                            onValueChange = { loanAmountStr = com.rahuldevmurari.expensepro.util.MoneyAndDateUtils.sanitizeDecimalInput(it) },
                            label = { Text("Loan Principal Amount (₹)") },
                            keyboardOptions = KeyboardOptions(
                                capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                                autoCorrectEnabled = false,
                                keyboardType = KeyboardType.Decimal,
                                imeAction = androidx.compose.ui.text.input.ImeAction.Next
                            ),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = emiRateStr,
                                onValueChange = { emiRateStr = com.rahuldevmurari.expensepro.util.MoneyAndDateUtils.sanitizeDecimalInput(it) },
                                label = { Text("Interest Rate (% p.a.)") },
                                keyboardOptions = KeyboardOptions(
                                    capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                                    autoCorrectEnabled = false,
                                    keyboardType = KeyboardType.Decimal,
                                    imeAction = androidx.compose.ui.text.input.ImeAction.Next
                                ),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = emiTenureMonthsStr,
                                onValueChange = { emiTenureMonthsStr = it.filter { ch -> ch.isDigit() } },
                                label = { Text("Tenure (Months)") },
                                keyboardOptions = KeyboardOptions(
                                    capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                                    autoCorrectEnabled = false,
                                    keyboardType = KeyboardType.Number,
                                    imeAction = androidx.compose.ui.text.input.ImeAction.Done
                                ),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        // Quick Tenure Chips
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(12 to "1 Yr", 24 to "2 Yrs", 36 to "3 Yrs", 60 to "5 Yrs", 120 to "10 Yrs").forEach { (m, lbl) ->
                                Surface(
                                    color = if (months == m) Color(0xFF2563EB).copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, if (months == m) Color(0xFF2563EB) else Color.Transparent),
                                    modifier = Modifier.clickable { emiTenureMonthsStr = m.toString() }
                                ) {
                                    Text(
                                        text = lbl,
                                        color = if (months == m) Color(0xFF2563EB) else MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                        // Result Card
                        Surface(
                            color = Color(0xFF2563EB).copy(alpha = 0.1f),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, Color(0xFF2563EB).copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("MONTHLY LOAN EMI", color = Color(0xFF2563EB), fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                                Text(formatInr(emi), color = MaterialTheme.colorScheme.onSurface, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)

                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Principal Amount:", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                                    Text(formatInr(principal), color = MaterialTheme.colorScheme.onSurface, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Total Interest Payable:", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                                    Text(formatInr(totalInterest), color = Color(0xFFEF4444), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Total Amount Payable:", color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    Text(formatInr(totalPayable), color = Color(0xFF2563EB), fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                                }

                                LinearProgressIndicator(
                                    progress = { principalFraction },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp)),
                                    color = Color(0xFF2563EB),
                                    trackColor = Color(0xFFEF4444)
                                )
                            }
                        }

                        Button(
                            onClick = {
                                val text = "🏦 *Loan EMI Calculation (ExpensePro)*\n• Loan Amount: ${formatInr(principal)}\n• Interest: $annualRate% p.a. ($months months)\n• *Monthly EMI: ${formatInr(emi)}*\n• Total Interest: ${formatInr(totalInterest)}\n• Total Payable: ${formatInr(totalPayable)}"
                                val uri = Uri.parse("https://api.whatsapp.com/send?text=${Uri.encode(text)}")
                                try { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) } catch (_: Exception) {}
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Share EMI Calculation on WhatsApp", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        } else if (activeTab == "SIP") {
            val monthlyInvest = sipMonthlyStr.toDoubleOrNull() ?: 0.0
            val annualReturn = sipReturnRateStr.toDoubleOrNull() ?: 0.0
            val years = (sipYearsStr.toIntOrNull() ?: 1).coerceAtLeast(1)
            val totalMonths = years * 12
            val i = annualReturn / 12.0 / 100.0

            val maturityValue = if (monthlyInvest > 0 && i > 0) {
                monthlyInvest * (((1.0 + i).pow(totalMonths.toDouble()) - 1.0) / i) * (1.0 + i)
            } else {
                monthlyInvest * totalMonths
            }
            val totalInvested = monthlyInvest * totalMonths
            val wealthGained = (maturityValue - totalInvested).coerceAtLeast(0.0)
            val investedRatio = if (maturityValue > 0) (totalInvested / maturityValue).toFloat().coerceIn(0f, 1f) else 1f

            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Mutual Fund SIP Return Calculator", color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)

                        OutlinedTextField(
                            value = sipMonthlyStr,
                            onValueChange = { sipMonthlyStr = com.rahuldevmurari.expensepro.util.MoneyAndDateUtils.sanitizeDecimalInput(it) },
                            label = { Text("Monthly SIP Investment (₹)") },
                            keyboardOptions = KeyboardOptions(
                                capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                                autoCorrectEnabled = false,
                                keyboardType = KeyboardType.Decimal,
                                imeAction = androidx.compose.ui.text.input.ImeAction.Next
                            ),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = sipReturnRateStr,
                                onValueChange = { sipReturnRateStr = com.rahuldevmurari.expensepro.util.MoneyAndDateUtils.sanitizeDecimalInput(it) },
                                label = { Text("Expected Return (% p.a.)") },
                                keyboardOptions = KeyboardOptions(
                                    capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                                    autoCorrectEnabled = false,
                                    keyboardType = KeyboardType.Decimal,
                                    imeAction = androidx.compose.ui.text.input.ImeAction.Next
                                ),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = sipYearsStr,
                                onValueChange = { sipYearsStr = it.filter { ch -> ch.isDigit() } },
                                label = { Text("Time Period (Years)") },
                                keyboardOptions = KeyboardOptions(
                                    capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                                    autoCorrectEnabled = false,
                                    keyboardType = KeyboardType.Number,
                                    imeAction = androidx.compose.ui.text.input.ImeAction.Done
                                ),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        // Result Box
                        Surface(
                            color = Color(0xFF10B981).copy(alpha = 0.1f),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("ESTIMATED MATURITY VALUE", color = Color(0xFF10B981), fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                                Text(formatInr(maturityValue), color = MaterialTheme.colorScheme.onSurface, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)

                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Total Invested Amount:", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                                    Text(formatInr(totalInvested), color = MaterialTheme.colorScheme.onSurface, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Est. Wealth Gained (Profit):", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                                    Text("+ ${formatInr(wealthGained)}", color = Color(0xFF10B981), fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                                }

                                LinearProgressIndicator(
                                    progress = { 1f - investedRatio },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp)),
                                    color = Color(0xFF10B981),
                                    trackColor = Color(0xFF2563EB)
                                )
                            }
                        }

                        Button(
                            onClick = {
                                val text = "📈 *Mutual Fund SIP Plan (ExpensePro)*\n• Monthly SIP: ${formatInr(monthlyInvest)}\n• Return Rate: $annualReturn% p.a. for $years Years\n• Total Invested: ${formatInr(totalInvested)}\n• Est. Profit: +${formatInr(wealthGained)}\n• *Maturity Value: ${formatInr(maturityValue)}*"
                                val uri = Uri.parse("https://api.whatsapp.com/send?text=${Uri.encode(text)}")
                                try { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) } catch (_: Exception) {}
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Share SIP Plan on WhatsApp", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        } else {
            // GST Calculator
            val rawAmt = gstAmountStr.toDoubleOrNull() ?: 0.0
            val gstTaxAmount = if (!gstInclusive) {
                rawAmt * (gstRate / 100.0)
            } else {
                rawAmt - (rawAmt * (100.0 / (100.0 + gstRate)))
            }
            val netPrice = if (!gstInclusive) rawAmt else (rawAmt - gstTaxAmount)
            val grossTotal = if (!gstInclusive) (rawAmt + gstTaxAmount) else rawAmt
            val halfGst = gstTaxAmount / 2.0

            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("GST Tax Calculator (CGST + SGST)", color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = !gstInclusive,
                                onClick = { gstInclusive = false },
                                label = { Text("Add GST (Excl.)", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier.weight(1f)
                            )
                            FilterChip(
                                selected = gstInclusive,
                                onClick = { gstInclusive = true },
                                label = { Text("Remove GST (Incl.)", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        OutlinedTextField(
                            value = gstAmountStr,
                            onValueChange = { gstAmountStr = com.rahuldevmurari.expensepro.util.MoneyAndDateUtils.sanitizeDecimalInput(it) },
                            label = { Text("Amount (₹)") },
                            keyboardOptions = KeyboardOptions(
                                capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                                autoCorrectEnabled = false,
                                keyboardType = KeyboardType.Decimal,
                                imeAction = androidx.compose.ui.text.input.ImeAction.Done
                            ),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Text("SELECT GST SLAB", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(3.0, 5.0, 12.0, 18.0, 28.0).forEach { slab ->
                                val isSel = gstRate == slab
                                Surface(
                                    color = if (isSel) Color(0xFF2563EB) else MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { gstRate = slab }
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 10.dp)) {
                                        Text(
                                            text = "${slab.roundToInt()}%",
                                            color = if (isSel) Color.White else MaterialTheme.colorScheme.onSurface,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }

                        Surface(
                            color = Color(0xFFF59E0B).copy(alpha = 0.1f),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("FINAL INVOICE AMOUNT (WITH GST)", color = Color(0xFFD97706), fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                                Text(formatInr(grossTotal), color = MaterialTheme.colorScheme.onSurface, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)

                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Net Price (Before GST):", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                                    Text(formatInr(netPrice), color = MaterialTheme.colorScheme.onSurface, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("CGST (${gstRate / 2}%):", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                                    Text(formatInr(halfGst), color = MaterialTheme.colorScheme.onSurface, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("SGST (${gstRate / 2}%):", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                                    Text(formatInr(halfGst), color = MaterialTheme.colorScheme.onSurface, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Total GST (${gstRate.roundToInt()}%):", color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    Text(formatInr(gstTaxAmount), color = Color(0xFFD97706), fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                                }
                            }
                        }

                        Button(
                            onClick = {
                                val text = "🧾 *GST Tax Invoice Breakdown (ExpensePro)*\n• Net Amount: ${formatInr(netPrice)}\n• CGST (${gstRate / 2}%): ${formatInr(halfGst)}\n• SGST (${gstRate / 2}%): ${formatInr(halfGst)}\n• Total GST (${gstRate.roundToInt()}%): ${formatInr(gstTaxAmount)}\n• *Grand Total: ${formatInr(grossTotal)}*"
                                val uri = Uri.parse("https://api.whatsapp.com/send?text=${Uri.encode(text)}")
                                try { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) } catch (_: Exception) {}
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Share GST Invoice on WhatsApp", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

// ============================================================================
// 6. SMART FOLDER SCREEN (Next to Gullak: Daily Safe Spend, Tools & Year Trend)
// ============================================================================
@Composable
fun SmartFolderScreen(viewModel: ExpenseViewModel) {
    val metrics by viewModel.metrics.collectAsState()
    val udhaarList by viewModel.udhaarList.collectAsState()
    val savingsGoals by viewModel.savingsGoals.collectAsState()
    val recurringList by viewModel.recurringEntries.collectAsState()
    val fuelLogs by viewModel.fuelLogs.collectAsState()
    val subscriptions by viewModel.subscriptions.collectAsState()
    val investments by viewModel.investments.collectAsState()
    val warrantyItems by viewModel.warrantyItems.collectAsState()
    val creditCardBills by viewModel.creditCardBills.collectAsState()
    val vehicleDocs by viewModel.vehicleDocs.collectAsState()
    val billSplits by viewModel.billSplits.collectAsState()
    val tripWallets by viewModel.tripWallets.collectAsState()
    val shoppingLists by viewModel.shoppingLists.collectAsState()
    val utilityMeters by viewModel.utilityMeters.collectAsState()
    val refundWatchlist by viewModel.refundWatchlist.collectAsState()
    val byajEntries by viewModel.byajEntries.collectAsState()
    val sinkingFunds by viewModel.sinkingFunds.collectAsState()
    val medicalBills by viewModel.medicalBills.collectAsState()
    val pendingUdhaarCount = udhaarList.count { !it.isSettled }
    val pendingRefundCount = remember(refundWatchlist) { refundWatchlist.count { it.status == "Pending" } }
    val pendingMedicalCount = remember(medicalBills) {
        medicalBills.count {
            it.hasInsuranceClaim && it.claimStatus in setOf("Draft", "Submitted", "In Review", "Query Raised")
        }
    }
    var showSplitBillModal by remember { mutableStateOf(false) }

    val warrantyAlertCount = remember(warrantyItems) {
        warrantyItems.count {
            val st = com.rahuldevmurari.expensepro.util.WarrantyVaultHelper.getStatus(it.expiryDate)
            st == com.rahuldevmurari.expensepro.util.WarrantyStatus.EXPIRING_SOON ||
                st == com.rahuldevmurari.expensepro.util.WarrantyStatus.EXPIRED
        }
    }
    val ccAlertCount = remember(creditCardBills) {
        creditCardBills.count {
            val st = com.rahuldevmurari.expensepro.util.SmartFoldersHelper.getExpiryBadgeStatus(it.dueDate, 7L)
            st != com.rahuldevmurari.expensepro.util.ExpiryBadgeStatus.SAFE
        }
    }
    val vdocAlertCount = remember(vehicleDocs) {
        vehicleDocs.count {
            val st = com.rahuldevmurari.expensepro.util.SmartFoldersHelper.getExpiryBadgeStatus(it.expiryDate, 30L)
            st != com.rahuldevmurari.expensepro.util.ExpiryBadgeStatus.SAFE
        }
    }
    val totalInvValue = remember(investments) {
        investments.sumOf {
            com.rahuldevmurari.expensepro.util.SmartFoldersHelper.calculateInvestmentProjection(it).currentValue
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("smart_folder_screen"),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item(key = "folder_header") {
            SubScreenHeader(
                title = androidx.compose.ui.res.stringResource(com.rahuldevmurari.expensepro.R.string.home_smart_folder),
                subtitle = androidx.compose.ui.res.stringResource(com.rahuldevmurari.expensepro.R.string.sf_dedicated_folders_subtitle),
                onBack = { viewModel.navigateTo("home") }
            )
        }

        // 0. TWELVE DEDICATED SMART FOLDERS (Cleanly Grouped into 3 Sections)
        item(key = "twelve_dedicated_folders") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // SECTION 1: Bills & Money
                Text(
                    text = androidx.compose.ui.res.stringResource(com.rahuldevmurari.expensepro.R.string.sf_section_bills_money),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.8.sp,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                )

                SmartDedicatedFolderRowCard(
                    title = androidx.compose.ui.res.stringResource(com.rahuldevmurari.expensepro.R.string.sf_folder_subscriptions),
                    subtitle = androidx.compose.ui.res.stringResource(com.rahuldevmurari.expensepro.R.string.sf_folder_subscriptions_sub),
                    badgeText = androidx.compose.ui.res.stringResource(com.rahuldevmurari.expensepro.R.string.sf_items_count, subscriptions.size),
                    alertBadgeText = null,
                    icon = Icons.Default.Sync,
                    accent = Color(0xFF10B981),
                    tag = "sf_folder_subscriptions",
                    onClick = { viewModel.navigateTo("subscriptions") }
                )

                SmartDedicatedFolderRowCard(
                    title = androidx.compose.ui.res.stringResource(com.rahuldevmurari.expensepro.R.string.sf_folder_credit_cards),
                    subtitle = androidx.compose.ui.res.stringResource(com.rahuldevmurari.expensepro.R.string.sf_folder_credit_cards_sub),
                    badgeText = androidx.compose.ui.res.stringResource(com.rahuldevmurari.expensepro.R.string.sf_items_count, creditCardBills.size),
                    alertBadgeText = if (ccAlertCount > 0) {
                        androidx.compose.ui.res.stringResource(com.rahuldevmurari.expensepro.R.string.sf_due_soon_count, ccAlertCount)
                    } else null,
                    icon = Icons.Default.CreditCard,
                    accent = Color(0xFF4F46E5),
                    tag = "sf_folder_credit_cards",
                    onClick = {
                        viewModel.requireFeatureOrShowUpgrade(com.rahuldevmurari.expensepro.data.model.FeatureKeys.CREDIT_CARD_BILLS) {
                            viewModel.navigateTo("credit_card_bills")
                        }
                    }
                )

                SmartDedicatedFolderRowCard(
                    title = androidx.compose.ui.res.stringResource(com.rahuldevmurari.expensepro.R.string.sf_folder_refunds),
                    subtitle = androidx.compose.ui.res.stringResource(com.rahuldevmurari.expensepro.R.string.sf_folder_refunds_sub),
                    badgeText = androidx.compose.ui.res.stringResource(com.rahuldevmurari.expensepro.R.string.sf_items_count, refundWatchlist.size),
                    alertBadgeText = if (pendingRefundCount > 0) {
                        androidx.compose.ui.res.stringResource(com.rahuldevmurari.expensepro.R.string.sf_due_soon_count, pendingRefundCount)
                    } else null,
                    icon = Icons.Default.AssignmentReturn,
                    accent = Color(0xFFF59E0B),
                    tag = "sf_folder_refunds",
                    onClick = {
                        viewModel.requireFeatureOrShowUpgrade(com.rahuldevmurari.expensepro.data.model.FeatureKeys.REFUND_WATCHLIST) {
                            viewModel.navigateTo("refund_watchlist")
                        }
                    }
                )

                SmartDedicatedFolderRowCard(
                    title = androidx.compose.ui.res.stringResource(com.rahuldevmurari.expensepro.R.string.sf_folder_utility_meters),
                    subtitle = androidx.compose.ui.res.stringResource(com.rahuldevmurari.expensepro.R.string.sf_folder_utility_meters_sub),
                    badgeText = androidx.compose.ui.res.stringResource(com.rahuldevmurari.expensepro.R.string.sf_items_count, utilityMeters.size),
                    alertBadgeText = null,
                    icon = Icons.Default.ElectricMeter,
                    accent = Color(0xFF6366F1),
                    tag = "sf_folder_utility_meters",
                    onClick = {
                        viewModel.requireFeatureOrShowUpgrade(com.rahuldevmurari.expensepro.data.model.FeatureKeys.UTILITY_METER_TRACKER) {
                            viewModel.navigateTo("utility_meters")
                        }
                    }
                )

                Spacer(modifier = Modifier.height(6.dp))

                // SECTION 2: Assets & Vaults
                Text(
                    text = androidx.compose.ui.res.stringResource(com.rahuldevmurari.expensepro.R.string.sf_section_assets_vaults),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.8.sp,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                )

                SmartDedicatedFolderRowCard(
                    title = androidx.compose.ui.res.stringResource(com.rahuldevmurari.expensepro.R.string.sf_folder_investments),
                    subtitle = if (investments.isNotEmpty()) {
                        "${androidx.compose.ui.res.stringResource(com.rahuldevmurari.expensepro.R.string.sf_folder_investments_sub)} • ${formatInr(totalInvValue)}"
                    } else {
                        androidx.compose.ui.res.stringResource(com.rahuldevmurari.expensepro.R.string.sf_folder_investments_sub)
                    },
                    badgeText = androidx.compose.ui.res.stringResource(com.rahuldevmurari.expensepro.R.string.sf_items_count, investments.size),
                    alertBadgeText = null,
                    icon = Icons.Default.TrendingUp,
                    accent = Color(0xFF0F766E),
                    tag = "sf_folder_investments",
                    onClick = {
                        viewModel.requireFeatureOrShowUpgrade(com.rahuldevmurari.expensepro.data.model.FeatureKeys.INVESTMENTS) {
                            viewModel.navigateTo("investments")
                        }
                    }
                )

                SmartDedicatedFolderRowCard(
                    title = androidx.compose.ui.res.stringResource(com.rahuldevmurari.expensepro.R.string.sf_folder_warranty),
                    subtitle = androidx.compose.ui.res.stringResource(com.rahuldevmurari.expensepro.R.string.sf_folder_warranty_sub),
                    badgeText = androidx.compose.ui.res.stringResource(com.rahuldevmurari.expensepro.R.string.sf_items_count, warrantyItems.size),
                    alertBadgeText = if (warrantyAlertCount > 0) {
                        androidx.compose.ui.res.stringResource(com.rahuldevmurari.expensepro.R.string.sf_due_soon_count, warrantyAlertCount)
                    } else null,
                    icon = Icons.Default.VerifiedUser,
                    accent = Color(0xFF0EA5E9),
                    tag = "sf_folder_warranty",
                    onClick = {
                        viewModel.requireFeatureOrShowUpgrade(com.rahuldevmurari.expensepro.data.model.FeatureKeys.WARRANTY_VAULT) {
                            viewModel.navigateTo("warranty_vault")
                        }
                    }
                )

                SmartDedicatedFolderRowCard(
                    title = androidx.compose.ui.res.stringResource(com.rahuldevmurari.expensepro.R.string.sf_folder_vehicle_docs),
                    subtitle = androidx.compose.ui.res.stringResource(com.rahuldevmurari.expensepro.R.string.sf_folder_vehicle_docs_sub),
                    badgeText = androidx.compose.ui.res.stringResource(com.rahuldevmurari.expensepro.R.string.sf_items_count, vehicleDocs.size),
                    alertBadgeText = if (vdocAlertCount > 0) {
                        androidx.compose.ui.res.stringResource(com.rahuldevmurari.expensepro.R.string.sf_due_soon_count, vdocAlertCount)
                    } else null,
                    icon = Icons.Default.DirectionsCar,
                    accent = Color(0xFFD97706),
                    tag = "sf_folder_vehicle_docs",
                    onClick = {
                        viewModel.requireFeatureOrShowUpgrade(com.rahuldevmurari.expensepro.data.model.FeatureKeys.VEHICLE_DOCS) {
                            viewModel.navigateTo("vehicle_docs")
                        }
                    }
                )

                SmartDedicatedFolderRowCard(
                    title = androidx.compose.ui.res.stringResource(com.rahuldevmurari.expensepro.R.string.sf_folder_sinking),
                    subtitle = androidx.compose.ui.res.stringResource(com.rahuldevmurari.expensepro.R.string.sf_folder_sinking_sub),
                    badgeText = androidx.compose.ui.res.stringResource(com.rahuldevmurari.expensepro.R.string.sf_items_count, sinkingFunds.size),
                    alertBadgeText = null,
                    icon = Icons.Default.Savings,
                    accent = Color(0xFF0F766E),
                    tag = "sf_folder_sinking",
                    onClick = {
                        viewModel.requireFeatureOrShowUpgrade(com.rahuldevmurari.expensepro.data.model.FeatureKeys.SINKING_FUND_PLANNER) {
                            viewModel.navigateTo("sinking_funds")
                        }
                    }
                )

                Spacer(modifier = Modifier.height(6.dp))

                // SECTION 3: Daily & Family
                Text(
                    text = androidx.compose.ui.res.stringResource(com.rahuldevmurari.expensepro.R.string.sf_section_daily_family),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.8.sp,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                )

                SmartDedicatedFolderRowCard(
                    title = androidx.compose.ui.res.stringResource(com.rahuldevmurari.expensepro.R.string.sf_folder_trip_wallet),
                    subtitle = androidx.compose.ui.res.stringResource(com.rahuldevmurari.expensepro.R.string.sf_folder_trip_wallet_sub),
                    badgeText = androidx.compose.ui.res.stringResource(com.rahuldevmurari.expensepro.R.string.sf_items_count, tripWallets.size),
                    alertBadgeText = null,
                    icon = Icons.Default.Luggage,
                    accent = Color(0xFF0EA5E9),
                    tag = "sf_folder_trip_wallet",
                    onClick = {
                        viewModel.requireFeatureOrShowUpgrade(com.rahuldevmurari.expensepro.data.model.FeatureKeys.TRIP_WALLET) {
                            viewModel.navigateTo("trip_wallet")
                        }
                    }
                )

                SmartDedicatedFolderRowCard(
                    title = androidx.compose.ui.res.stringResource(com.rahuldevmurari.expensepro.R.string.sf_folder_shopping),
                    subtitle = androidx.compose.ui.res.stringResource(com.rahuldevmurari.expensepro.R.string.sf_folder_shopping_sub),
                    badgeText = androidx.compose.ui.res.stringResource(com.rahuldevmurari.expensepro.R.string.sf_items_count, shoppingLists.size),
                    alertBadgeText = null,
                    icon = Icons.Default.ShoppingCart,
                    accent = Color(0xFF10B981),
                    tag = "sf_folder_shopping",
                    onClick = {
                        viewModel.requireFeatureOrShowUpgrade(com.rahuldevmurari.expensepro.data.model.FeatureKeys.SHOPPING_CHECKLIST) {
                            viewModel.navigateTo("shopping_lists")
                        }
                    }
                )

                SmartDedicatedFolderRowCard(
                    title = androidx.compose.ui.res.stringResource(com.rahuldevmurari.expensepro.R.string.sf_folder_medical),
                    subtitle = androidx.compose.ui.res.stringResource(com.rahuldevmurari.expensepro.R.string.sf_folder_medical_sub),
                    badgeText = androidx.compose.ui.res.stringResource(com.rahuldevmurari.expensepro.R.string.sf_items_count, medicalBills.size),
                    alertBadgeText = if (pendingMedicalCount > 0) {
                        androidx.compose.ui.res.stringResource(com.rahuldevmurari.expensepro.R.string.sf_due_soon_count, pendingMedicalCount)
                    } else null,
                    icon = Icons.Default.MedicalServices,
                    accent = Color(0xFFBE123C),
                    tag = "sf_folder_medical",
                    onClick = {
                        viewModel.requireFeatureOrShowUpgrade(com.rahuldevmurari.expensepro.data.model.FeatureKeys.MEDICAL_BILLS_CLAIMS) {
                            viewModel.navigateTo("medical_bills")
                        }
                    }
                )

                SmartDedicatedFolderRowCard(
                    title = androidx.compose.ui.res.stringResource(com.rahuldevmurari.expensepro.R.string.sf_folder_byaj),
                    subtitle = androidx.compose.ui.res.stringResource(com.rahuldevmurari.expensepro.R.string.sf_folder_byaj_sub),
                    badgeText = androidx.compose.ui.res.stringResource(com.rahuldevmurari.expensepro.R.string.sf_items_count, byajEntries.size),
                    alertBadgeText = null,
                    icon = Icons.Default.Percent,
                    accent = Color(0xFF7C3AED),
                    tag = "sf_folder_byaj",
                    onClick = {
                        viewModel.requireFeatureOrShowUpgrade(com.rahuldevmurari.expensepro.data.model.FeatureKeys.BYAJ_LEDGER) {
                            viewModel.navigateTo("byaj_ledger")
                        }
                    }
                )
            }
        }

        // 1. Daily Safe-to-Spend Meter
        item(key = "folder_safe_to_spend") {
            SafeToSpendMeterCard(
                metrics = metrics,
                onUpdateMonthlyLimit = { newLimit -> viewModel.updateMonthlySpendLimit(newLimit) },
                onOpenAnalyticsClick = { viewModel.navigateTo("finance") }
            )
        }

        // 2. Smart Tools Grid (PDF Passbook, Udhaar/Hisab, Savings Gullak, Calculators, Recurring, Mileage & Fuel, Split Bill)
        item(key = "folder_power_features_hub") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    com.rahuldevmurari.expensepro.ui.components.DashboardStatCard(
                        title = "PDF Passbook",
                        icon = Icons.Default.PictureAsPdf,
                        count = metrics.monthTransactions.size,
                        subtitle = "Download & WhatsApp Share",
                        onClick = {
                            viewModel.requireFeatureOrShowUpgrade(com.rahuldevmurari.expensepro.data.model.FeatureKeys.EXPORT_REPORTS) {
                                viewModel.openPdfDialog()
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    com.rahuldevmurari.expensepro.ui.components.DashboardStatCard(
                        title = "Udhaar / Hisab",
                        icon = Icons.Default.Handshake,
                        count = pendingUdhaarCount,
                        subtitle = "Lena-Dena & UPI QR",
                        onClick = {
                            viewModel.requireFeatureOrShowUpgrade(com.rahuldevmurari.expensepro.data.model.FeatureKeys.UDHAAR) {
                                viewModel.navigateTo("udhaar")
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    com.rahuldevmurari.expensepro.ui.components.DashboardStatCard(
                        title = "Auto-Recurring",
                        icon = Icons.Default.Autorenew,
                        count = recurringList.count { it.isActive },
                        subtitle = "Salary, Rent, SIP & EMI",
                        onClick = { viewModel.navigateTo("recurring") },
                        modifier = Modifier.weight(1f)
                    )
                    com.rahuldevmurari.expensepro.ui.components.DashboardStatCard(
                        title = "Mileage & Fuel",
                        icon = Icons.Default.LocalGasStation,
                        count = fuelLogs.size,
                        subtitle = "km/L, CNG & Vehicle Docs",
                        onClick = {
                            viewModel.requireFeatureOrShowUpgrade(com.rahuldevmurari.expensepro.data.model.FeatureKeys.VEHICLE_DOCS) {
                                viewModel.navigateTo("fuel_mileage")
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    com.rahuldevmurari.expensepro.ui.components.DashboardStatCard(
                        title = androidx.compose.ui.res.stringResource(com.rahuldevmurari.expensepro.R.string.bill_split_title),
                        icon = Icons.Default.GroupAdd,
                        count = billSplits.size,
                        subtitle = "Equal/Custom & 1-Tap Udhaar",
                        onClick = {
                            viewModel.requireFeatureOrShowUpgrade(com.rahuldevmurari.expensepro.data.model.FeatureKeys.BILL_SPLIT) {
                                viewModel.navigateTo("bill_split")
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    com.rahuldevmurari.expensepro.ui.components.DashboardStatCard(
                        title = androidx.compose.ui.res.stringResource(com.rahuldevmurari.expensepro.R.string.ca_report_short_title),
                        icon = Icons.Default.Assessment,
                        count = investments.size,
                        subtitle = "FY PDF & Excel for CA",
                        onClick = {
                            viewModel.requireFeatureOrShowUpgrade(com.rahuldevmurari.expensepro.data.model.FeatureKeys.CA_TAX_REPORT) {
                                viewModel.navigateTo("ca_tax_report")
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    com.rahuldevmurari.expensepro.ui.components.DashboardStatCard(
                        title = "Calculators",
                        icon = Icons.Default.Calculate,
                        count = 3,
                        subtitle = "Loan EMI, SIP & GST",
                        onClick = { viewModel.navigateTo("calculator") },
                        modifier = Modifier.weight(1f)
                    )
                    com.rahuldevmurari.expensepro.ui.components.DashboardStatCard(
                        title = "Savings Gullak",
                        icon = Icons.Default.Savings,
                        count = savingsGoals.size,
                        subtitle = "iPhone, Bike, Trip goals",
                        onClick = {
                            viewModel.requireFeatureOrShowUpgrade(com.rahuldevmurari.expensepro.data.model.FeatureKeys.GULLAK) {
                                viewModel.navigateTo("goals")
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    com.rahuldevmurari.expensepro.ui.components.DashboardStatCard(
                        title = "Alerts & Rules",
                        icon = Icons.Default.NotificationsActive,
                        count = 11,
                        subtitle = "Smart Alerts & Limits",
                        onClick = { viewModel.navigateTo("notif_settings") },
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }

        // 3. Last Month vs This Month & Year Trend
        item(key = "folder_monthly_yearly_comparison") {
            MonthlyAndYearlyComparisonCard(metrics = metrics)
        }
    }

    if (showSplitBillModal) {
        EnhancedSplitBillDialog(
            onDismiss = { showSplitBillModal = false },
            onCreateSplits = { totalAmt, note, splits ->
                viewModel.addGroupSplitUdhaar(totalAmt, note, splits)
            }
        )
    }
}

@Composable
private fun SmartDedicatedFolderRowCard(
    title: String,
    subtitle: String,
    badgeText: String,
    alertBadgeText: String?,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.42f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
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
                        .clip(RoundedCornerShape(12.dp))
                        .background(accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accent,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = title,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!alertBadgeText.isNullOrBlank()) {
                            Surface(
                                color = Color(0xFFF59E0B).copy(alpha = 0.18f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = alertBadgeText,
                                    color = Color(0xFFD97706),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = subtitle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    color = accent.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = badgeText,
                        color = accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}


