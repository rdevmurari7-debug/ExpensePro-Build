package com.rahuldevmurari.expensepro.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Share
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.rahuldevmurari.expensepro.R
import com.rahuldevmurari.expensepro.data.model.LoanEntity
import com.rahuldevmurari.expensepro.ui.components.formatInr
import com.rahuldevmurari.expensepro.util.FinanceCalculatorsV43
import com.rahuldevmurari.expensepro.util.MoneyAndDateUtils

@Composable
fun LoanPrepaymentDialog(
    loan: LoanEntity? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current

    var principalStr by remember(loan) {
        val initialPrincipal = loan?.effectiveRemainingPrincipal?.takeIf { it > 0.0 } ?: loan?.amount ?: 500000.0
        mutableStateOf(MoneyAndDateUtils.formatEditableDecimal(initialPrincipal))
    }
    var rateStr by remember(loan) {
        val initialRate = loan?.interestRatePercent?.takeIf { it > 0.0 }?.let {
            MoneyAndDateUtils.formatEditableDecimal(it)
        } ?: "9.5"
        mutableStateOf(initialRate)
    }
    var tenureStr by remember(loan) {
        val initialTenure = loan?.remainingTenureMonths?.takeIf { it > 0 } ?: loan?.tenureMonths ?: 60
        mutableStateOf(initialTenure.toString())
    }
    var emiStr by remember(loan) {
        mutableStateOf(MoneyAndDateUtils.formatEditableDecimal(loan?.emi ?: 10500.0))
    }
    var extraMonthlyStr by remember { mutableStateOf("2000") }
    var extraEmisPerYear by remember { mutableStateOf(1) }
    var lumpSumStr by remember { mutableStateOf("0") }

    val principal = principalStr.toDoubleOrNull() ?: 0.0
    val rate = rateStr.toDoubleOrNull() ?: 0.0
    val emi = emiStr.toDoubleOrNull() ?: 0.0
    val extraMonthly = extraMonthlyStr.toDoubleOrNull() ?: 0.0
    val lumpSum = lumpSumStr.toDoubleOrNull() ?: 0.0

    val result = remember(principal, rate, emi, extraMonthly, extraEmisPerYear, lumpSum) {
        FinanceCalculatorsV43.calculateLoanPrepayment(
            principal = principal,
            annualRatePercent = rate,
            currentEmi = emi,
            extraMonthlyPayment = extraMonthly,
            extraEmisPerYear = extraEmisPerYear,
            lumpSumPrepayment = lumpSum
        )
    }

    val yrsSaved = result.monthsSaved / 12
    val mosSaved = result.monthsSaved % 12
    val savedLabel = if (yrsSaved > 0) {
        stringResource(R.string.loan_prepay_years_months, yrsSaved, mosSaved)
    } else {
        stringResource(R.string.loan_prepay_months_only, mosSaved)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 720.dp)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.loan_prepay_title),
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = loan?.name ?: stringResource(R.string.loan_prepay_subtitle),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.cal_cancel))
                    }
                }

                // Core Inputs
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = principalStr,
                        onValueChange = { principalStr = MoneyAndDateUtils.sanitizeDecimalInput(it, 2) },
                        label = { Text(stringResource(R.string.loan_prepay_principal), fontSize = 10.sp) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = rateStr,
                        onValueChange = { rateStr = MoneyAndDateUtils.sanitizeDecimalInput(it, 2) },
                        label = { Text(stringResource(R.string.loan_prepay_rate), fontSize = 10.sp) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = tenureStr,
                        onValueChange = { tenureStr = it.filter(Char::isDigit).take(3) },
                        label = { Text(stringResource(R.string.loan_prepay_tenure), fontSize = 10.sp) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = emiStr,
                        onValueChange = { emiStr = MoneyAndDateUtils.sanitizeDecimalInput(it, 2) },
                        label = { Text(stringResource(R.string.loan_prepay_emi), fontSize = 10.sp) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Extra Monthly Slider + exact box
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(stringResource(R.string.loan_prepay_extra_monthly), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        OutlinedTextField(
                            value = extraMonthlyStr,
                            onValueChange = { extraMonthlyStr = MoneyAndDateUtils.sanitizeDecimalInput(it, 2) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.width(120.dp)
                        )
                    }
                    Slider(
                        value = extraMonthly.toFloat().coerceIn(0f, 25000f),
                        onValueChange = { stepped ->
                            val rounded = ((stepped / 500f).toInt() * 500)
                            extraMonthlyStr = rounded.toString()
                        },
                        valueRange = 0f..25000f,
                        steps = 49
                    )
                }

                // Extra EMIs per year quick chips
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.loan_prepay_extra_emis), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(0, 1, 2, 3).forEach { count ->
                            FilterChip(
                                selected = extraEmisPerYear == count,
                                onClick = { extraEmisPerYear = count },
                                label = { Text("$count") }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = lumpSumStr,
                    onValueChange = { lumpSumStr = MoneyAndDateUtils.sanitizeDecimalInput(it, 2) },
                    label = { Text(stringResource(R.string.loan_prepay_lump_sum)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Results Box
                if (result.isPaymentInsufficient) {
                    Surface(
                        color = Color(0xFFEF4444).copy(alpha = 0.14f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.loan_prepay_insufficient),
                            color = Color(0xFFEF4444),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                } else {
                    Surface(
                        color = Color(0xFF10B981).copy(alpha = 0.1f),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.35f)),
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
                                Column {
                                    Text(stringResource(R.string.loan_prepay_interest_saved), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
                                    Text(formatInr(result.interestSaved), fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF10B981))
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(stringResource(R.string.loan_prepay_tenure_reduced), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
                                    Text(savedLabel, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                            Text(
                                text = "${stringResource(R.string.loan_prepay_new_payoff)}: ${result.newPayoffMonthLabel}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            // Comparison Bars: Original vs New Total Interest
                            val maxInt = result.originalTotalInterest.coerceAtLeast(1.0)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(stringResource(R.string.loan_prepay_orig_interest), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(formatInr(result.originalTotalInterest), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFFEF4444))
                                }
                                LinearProgressIndicator(
                                    progress = { 1f },
                                    color = Color(0xFFEF4444),
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
                                )
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(stringResource(R.string.loan_prepay_new_interest), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(formatInr(result.newTotalInterest), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF10B981))
                                }
                                LinearProgressIndicator(
                                    progress = { (result.newTotalInterest / maxInt).toFloat().coerceIn(0f, 1f) },
                                    color = Color(0xFF10B981),
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
                                )
                            }
                        }
                    }

                    Button(
                        onClick = {
                            val titleText = loan?.name ?: "Loan Prepayment Plan"
                            val shareText = """
                                📊 *$titleText*
                                Principal: ${formatInr(principal)} @ $rate%
                                Extra Monthly: ${formatInr(extraMonthly)} | Extra EMIs/yr: $extraEmisPerYear | Lump Sum: ${formatInr(lumpSum)}
                                ✅ Interest Saved: ${formatInr(result.interestSaved)}
                                ⏳ Tenure Reduced: $savedLabel
                                🎯 New Payoff: ${result.newPayoffMonthLabel}
                            """.trimIndent()
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, shareText)
                            }
                            runCatching { context.startActivity(Intent.createChooser(intent, titleText)) }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("loan_prepay_share_btn")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.loan_prepay_share), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
