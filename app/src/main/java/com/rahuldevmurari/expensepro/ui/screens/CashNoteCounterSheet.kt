package com.rahuldevmurari.expensepro.ui.screens

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.rahuldevmurari.expensepro.data.model.CashTallySnapshot
import com.rahuldevmurari.expensepro.util.FormatUtils
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

private val INR_DENOMINATIONS = listOf(500, 200, 100, 50, 20, 10, 5, 2, 1)

@Composable
fun CashNoteCounterDialog(
    appCashBalance: Double,
    onDismiss: () -> Unit,
    onLogAdjustment: (difference: Double, note: String) -> Unit,
    onSaveSnapshot: (CashTallySnapshot) -> Unit
) {
    val context = LocalContext.current
    val counts = remember { mutableStateMapOf<Int, String>() }
    var looseCoinsStr by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    val totalCounted = INR_DENOMINATIONS.sumOf { d ->
        (counts[d]?.toIntOrNull() ?: 0).coerceAtLeast(0) * d.toDouble()
    } + (looseCoinsStr.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0)

    val diff = totalCounted - appCashBalance
    val isBalanced = abs(diff) < 0.01

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Cash Counter / Galla Tally", fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Counted Cash", style = MaterialTheme.typography.labelMedium)
                            Text(
                                FormatUtils.formatInr(totalCounted),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("App Cash Balance", style = MaterialTheme.typography.bodySmall)
                            Text(FormatUtils.formatInr(appCashBalance), style = MaterialTheme.typography.bodySmall)
                        }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                        val diffColor = when {
                            isBalanced -> Color(0xFF059669)
                            diff > 0 -> Color(0xFF059669)
                            else -> MaterialTheme.colorScheme.error
                        }
                        val diffLabel = when {
                            isBalanced -> "Matched ✓"
                            diff > 0 -> "Excess +${FormatUtils.formatInr(diff)}"
                            else -> "Short ${FormatUtils.formatInr(abs(diff))}"
                        }
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Difference", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                diffLabel,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = diffColor
                            )
                        }
                    }
                }

                INR_DENOMINATIONS.forEach { denom ->
                    val qtyText = counts[denom].orEmpty()
                    val qty = qtyText.toIntOrNull()?.coerceAtLeast(0) ?: 0
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "₹$denom",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.width(52.dp)
                        )
                        OutlinedTextField(
                            value = qtyText,
                            onValueChange = { v -> counts[denom] = v.filter { it.isDigit() }.take(6) },
                            placeholder = { Text("0") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("cash_denom_$denom")
                        )
                        Text(
                            text = FormatUtils.formatInr(qty * denom.toDouble()),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(78.dp)
                        )
                    }
                }

                OutlinedTextField(
                    value = looseCoinsStr,
                    onValueChange = { looseCoinsStr = it },
                    label = { Text("Loose Coins / Paise (₹)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cash_loose_coins_input")
                )

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Note (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            val today = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
                            val summary = buildString {
                                appendLine("Cash Tally — $today")
                                INR_DENOMINATIONS.forEach { d ->
                                    val c = counts[d]?.toIntOrNull() ?: 0
                                    if (c > 0) appendLine("₹$d x $c = ${FormatUtils.formatInr(c * d.toDouble())}")
                                }
                                val lc = looseCoinsStr.toDoubleOrNull() ?: 0.0
                                if (lc > 0) appendLine("Loose coins: ${FormatUtils.formatInr(lc)}")
                                appendLine("Counted Total: ${FormatUtils.formatInr(totalCounted)}")
                                appendLine("App Balance: ${FormatUtils.formatInr(appCashBalance)}")
                                appendLine("Difference: ${if (diff >= 0) "+" else "-"}${FormatUtils.formatInr(abs(diff))}")
                            }
                            val share = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, summary)
                            }
                            context.startActivity(Intent.createChooser(share, "Share Cash Tally"))
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("cash_tally_share_button")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Share", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                            val countsMap = INR_DENOMINATIONS.associate { d ->
                                d.toString() to (counts[d]?.toIntOrNull()?.coerceAtLeast(0) ?: 0)
                            }.filterValues { it > 0 }
                            onSaveSnapshot(
                                CashTallySnapshot(
                                    id = "tally_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(4)}",
                                    date = today,
                                    counts = countsMap,
                                    looseCoins = looseCoinsStr.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
                                    countedTotal = totalCounted,
                                    appCashBalance = appCashBalance,
                                    difference = diff,
                                    notes = notes.trim()
                                )
                            )
                            onDismiss()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("cash_tally_save_snapshot_button")
                    ) { Text("Save", maxLines = 1) }
                }
            }
        },
        confirmButton = {
            if (!isBalanced) {
                Button(
                    onClick = {
                        onLogAdjustment(
                            diff,
                            notes.trim().ifBlank {
                                if (diff > 0) "Cash Tally Adjustment (Excess)" else "Cash Tally Adjustment (Short)"
                            }
                        )
                        onDismiss()
                    },
                    modifier = Modifier.testTag("cash_tally_adjust_button")
                ) { Text("Log Adjustment") }
            } else {
                Button(onClick = onDismiss) { Text("Done") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
