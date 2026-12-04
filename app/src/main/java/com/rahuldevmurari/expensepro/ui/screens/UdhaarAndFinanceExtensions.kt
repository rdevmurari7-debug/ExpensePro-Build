package com.rahuldevmurari.expensepro.ui.screens

import android.Manifest
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.rahuldevmurari.expensepro.R
import com.rahuldevmurari.expensepro.data.model.UdhaarEntry
import com.rahuldevmurari.expensepro.ui.components.DatePickerField
import com.rahuldevmurari.expensepro.ui.components.formatInr
import com.rahuldevmurari.expensepro.ui.viewmodel.MonthlyMetrics
import com.rahuldevmurari.expensepro.util.AppLanguageManager
import com.rahuldevmurari.expensepro.util.DeviceHelpers
import com.rahuldevmurari.expensepro.util.PhoneContactItem
import com.rahuldevmurari.expensepro.util.QrAndUpiHelper
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

// ============================================================================
// FEATURE #1: UDHAAR PARTIAL PAYMENT (KISHT / PART-PAYMENT) DIALOG
// ============================================================================
@Composable
fun PartPayUdhaarDialog(
    entry: UdhaarEntry,
    onDismiss: () -> Unit,
    onConfirmPartPay: (paidNow: Double, note: String, recordInLedger: Boolean) -> Unit
) {
    val context = LocalContext.current
    val remaining = if (entry.remainingAmount > 0.0 || entry.paidAmount > 0.0) {
        entry.remainingAmount
    } else {
        entry.amount
    }
    var amountStr by remember(entry.id) { mutableStateOf("") }
    var noteStr by remember(entry.id) { mutableStateOf("") }
    var recordInLedger by remember { mutableStateOf(true) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "Part Payment (Kisht)",
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${entry.personName} • Remaining: ${formatInr(remaining)}",
                            color = Color(0xFF2563EB),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close", modifier = Modifier.size(18.dp))
                    }
                }

                // Quick percentage chips
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(0.25 to "25%", 0.5 to "50%", 1.0 to "Full").forEach { (frac, label) ->
                        val v = ((remaining * frac) * 100.0).roundToInt() / 100.0
                        OutlinedButton(
                            onClick = {
                                amountStr = if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()
                            },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 40.dp)
                        ) {
                            Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                    }
                }

                OutlinedTextField(
                    value = amountStr,
                    onValueChange = { amountStr = com.rahuldevmurari.expensepro.util.MoneyAndDateUtils.sanitizeDecimalInput(it) },
                    label = { Text("Amount Paid Now (₹)") },
                    keyboardOptions = KeyboardOptions(
                        capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        keyboardType = KeyboardType.Decimal,
                        imeAction = androidx.compose.ui.text.input.ImeAction.Next
                    ),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("part_pay_amount_input")
                )

                OutlinedTextField(
                    value = noteStr,
                    onValueChange = { noteStr = it },
                    label = { Text("Note (e.g. UPI Kisht 1, Cash)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Also log in Expense/Income Ledger",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(checked = recordInLedger, onCheckedChange = { recordInLedger = it })
                }

                if (entry.paymentHistory.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                    Text(
                        text = "PAYMENT HISTORY (${entry.paymentHistory.size})",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        entry.paymentHistory.reversed().forEach { rec ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${rec.date} • ${rec.note.ifBlank { "Part Pay" }}",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                                )
                                Text(
                                    text = formatInr(rec.amount),
                                    color = Color(0xFF10B981),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 46.dp)
                    ) {
                        Text("Cancel", fontSize = 13.sp, maxLines = 1, softWrap = false)
                    }
                    Button(
                        onClick = {
                            val amt = amountStr.toDoubleOrNull() ?: 0.0
                            if (amt <= 0.0) {
                                Toast.makeText(context, "Enter a valid amount", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            onConfirmPartPay(amt, noteStr, recordInLedger)
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 46.dp)
                            .testTag("confirm_part_pay_button")
                    ) {
                        Text("Record Pay", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

// ============================================================================
// FEATURE #2: DIRECT PAY VIA UPI + POST-PAYMENT CONFIRMATION DIALOG
// ============================================================================
@Composable
fun LaunchUpiPayDialog(
    entry: UdhaarEntry,
    onDismiss: () -> Unit,
    onUpiLaunched: (amountPaid: Double) -> Unit
) {
    val context = LocalContext.current
    val remaining = if (entry.remainingAmount > 0.0 || entry.paidAmount > 0.0) entry.remainingAmount else entry.amount
    var upiIdInput by remember(entry.id) {
        mutableStateOf(
            if (entry.phone.contains("@")) entry.phone
            else if (entry.phone.filter { it.isDigit() }.length >= 10) "${entry.phone.filter { it.isDigit() }.takeLast(10)}@upi"
            else ""
        )
    }
    var amountInput by remember(entry.id) {
        mutableStateOf(if (remaining % 1.0 == 0.0) remaining.toLong().toString() else remaining.toString())
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "Pay ${entry.personName} via UPI",
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Opens GPay, PhonePe, Paytm or BHIM",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close", modifier = Modifier.size(18.dp))
                    }
                }

                OutlinedTextField(
                    value = upiIdInput,
                    onValueChange = { upiIdInput = it.trim() },
                    label = { Text("Recipient UPI ID (e.g. name@okicici)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("upi_recipient_input")
                )

                OutlinedTextField(
                    value = amountInput,
                    onValueChange = { amountInput = com.rahuldevmurari.expensepro.util.MoneyAndDateUtils.sanitizeDecimalInput(it) },
                    label = { Text("Amount to Pay (₹)") },
                    keyboardOptions = KeyboardOptions(
                        capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        keyboardType = KeyboardType.Decimal,
                        imeAction = androidx.compose.ui.text.input.ImeAction.Done
                    ),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 46.dp)
                    ) {
                        Text("Cancel", fontSize = 13.sp, maxLines = 1, softWrap = false)
                    }
                    Button(
                        onClick = {
                            val amt = amountInput.toDoubleOrNull() ?: 0.0
                            if (upiIdInput.isBlank() || amt <= 0.0) {
                                Toast.makeText(context, "Enter valid UPI ID and amount", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            val launched = QrAndUpiHelper.launchUpiPayment(
                                context = context,
                                upiIdOrPhone = upiIdInput,
                                payeeName = entry.personName,
                                amount = amt,
                                note = entry.note.ifBlank { "Udhaar Payment" }
                            )
                            if (launched) {
                                onUpiLaunched(amt)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 46.dp)
                            .testTag("launch_upi_app_button")
                    ) {
                        Icon(Icons.Default.Payment, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Pay Now", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

@Composable
fun UpiPaymentConfirmDialog(
    entry: UdhaarEntry,
    attemptedAmount: Double,
    onDismiss: () -> Unit,
    onMarkFullyPaid: () -> Unit,
    onRecordPartial: () -> Unit
) {
    val remaining = if (entry.remainingAmount > 0.0 || entry.paidAmount > 0.0) entry.remainingAmount else entry.amount
    val isFullAmount = attemptedAmount >= remaining - 0.01

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = "Did the UPI payment succeed?",
                fontWeight = FontWeight.ExtraBold,
                fontSize = 17.sp
            )
        },
        text = {
            Text(
                text = "You initiated ${formatInr(attemptedAmount)} UPI payment to ${entry.personName}. Would you like to record it in Udhaar & Expense Ledger?",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    if (isFullAmount) onMarkFullyPaid() else onRecordPartial()
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                modifier = Modifier.testTag("upi_confirm_yes_button")
            ) {
                Text(
                    text = if (isFullAmount) "Yes, Mark Paid" else "Yes, Record Part Pay",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Not Yet", fontSize = 12.sp, maxLines = 1, softWrap = false)
            }
        }
    )
}

// ============================================================================
// FEATURE #3: DYNAMIC UPI QR CODE DIALOG (UDHAAR LENA HAI) + 3-LANGUAGE SHARE
// ============================================================================
@Composable
fun DynamicUpiQrDialog(
    entry: UdhaarEntry,
    myUpiId: String,
    userName: String,
    onSaveMyUpiId: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val pendingAmount = if (!entry.isSettled && (entry.remainingAmount > 0.0 || entry.paidAmount > 0.0)) {
        entry.remainingAmount
    } else {
        entry.amount
    }

    var localUpiId by remember(myUpiId) { mutableStateOf(myUpiId) }
    var selectedLang by remember { mutableStateOf("EN") } // EN, HI, GU

    val upiUri = remember(localUpiId, userName, pendingAmount, entry.note) {
        if (localUpiId.isNotBlank()) {
            QrAndUpiHelper.buildUpiUri(
                pa = localUpiId,
                pn = userName,
                amount = pendingAmount,
                note = entry.note.ifBlank { "Udhaar ${entry.personName}" }
            )
        } else ""
    }

    val qrBitmap = remember(upiUri) {
        if (upiUri.isNotBlank()) QrAndUpiHelper.generateQrBitmap(upiUri, 640) else null
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "Collect via UPI QR",
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${entry.personName} • ${formatInr(pendingAmount)}",
                            color = Color(0xFF10B981),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close", modifier = Modifier.size(18.dp))
                    }
                }

                if (myUpiId.isBlank()) {
                    Surface(
                        color = Color(0xFFF59E0B).copy(alpha = 0.12f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Set your UPI ID once to generate Dynamic QR Codes:",
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            OutlinedTextField(
                                value = localUpiId,
                                onValueChange = { localUpiId = it.trim() },
                                label = { Text("Your UPI ID (e.g. name@okaxis)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                onClick = {
                                    if (localUpiId.contains("@")) {
                                        onSaveMyUpiId(localUpiId)
                                        Toast.makeText(context, "UPI ID saved to Cloud!", Toast.LENGTH_SHORT).show()
                                    } else {
                                        Toast.makeText(context, "Enter a valid UPI ID with '@'", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)
                            ) {
                                Text("Save My UPI ID", color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }

                if (qrBitmap != null) {
                    Surface(
                        color = Color.White,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.padding(4.dp)
                    ) {
                        Image(
                            bitmap = qrBitmap.asImageBitmap(),
                            contentDescription = "Dynamic UPI Payment QR Code",
                            modifier = Modifier
                                .size(220.dp)
                                .padding(10.dp)
                        )
                    }

                    Text(
                        text = "UPI ID: $localUpiId",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    // 3-Language Reminder Selector
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("EN" to "English", "HI" to "हिंदी", "GU" to "ગુજરાતી").forEach { (code, label) ->
                            val sel = selectedLang == code
                            FilterChip(
                                selected = sel,
                                onClick = { selectedLang = code },
                                label = { Text(label, fontSize = 11.sp, maxLines = 1, softWrap = false) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Button(
                        onClick = {
                            val file = QrAndUpiHelper.saveQrBitmapToCache(
                                context,
                                qrBitmap,
                                "upi_qr_${entry.id}.png"
                            )
                            if (file != null) {
                                val msg = QrAndUpiHelper.buildUdhaarReminderMessage(
                                    language = selectedLang,
                                    entry = entry,
                                    userName = userName,
                                    myUpiId = localUpiId
                                )
                                QrAndUpiHelper.shareQrOnWhatsApp(context, file, entry.phone, msg)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("share_qr_whatsapp_button")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Share QR on WhatsApp",
                            color = Color.White,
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
}

@Composable
fun WhatsAppLanguagePickerDialog(
    entry: UdhaarEntry,
    userName: String,
    myUpiId: String,
    onSaveMyUpiId: (String) -> Unit = {},
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val activeAppLang by AppLanguageManager.currentLanguage.collectAsState()
    var selectedLang by remember(activeAppLang) {
        mutableStateOf(
            when (activeAppLang.lowercase(Locale.US)) {
                "hi" -> "HI"
                "gu" -> "GU"
                else -> "EN"
            }
        )
    }
    var pendingUpiMode by remember { mutableStateOf<String?>(null) } // "UPI" or "QR" when UPI ID is missing
    var draftUpiId by remember(myUpiId) { mutableStateOf(myUpiId) }

    val pendingAmt = if (!entry.isSettled && (entry.remainingAmount > 0.0 || entry.paidAmount > 0.0)) {
        entry.remainingAmount
    } else {
        entry.amount
    }

    fun sendWithUpi(upi: String) {
        val cleanUpi = upi.trim()
        val msg = QrAndUpiHelper.buildUdhaarReminderMessage(selectedLang, entry, userName, cleanUpi)
        val finalMsg = if (entry.type != "GAVE" && cleanUpi.isNotBlank() && !msg.contains(cleanUpi)) {
            "$msg\nUPI ID: $cleanUpi"
        } else {
            msg
        }
        QrAndUpiHelper.openWhatsAppTextMessage(context, entry.phone, finalMsg)
        onDismiss()
    }

    fun sendWithQrAndUpi(upi: String) {
        val cleanUpi = upi.trim()
        val upiUri = QrAndUpiHelper.buildUpiUri(
            pa = cleanUpi,
            pn = userName,
            amount = pendingAmt,
            note = entry.note.ifBlank { "Udhaar Settlement" }
        )
        val bitmap = QrAndUpiHelper.generateQrBitmap(upiUri, 640)
        val file = bitmap?.let {
            QrAndUpiHelper.saveQrBitmapToCache(context, it, "udhaar_qr_${entry.id}.png")
        }
        if (file == null) {
            Toast.makeText(context, context.getString(R.string.udhaar_wa_qr_failed), Toast.LENGTH_SHORT).show()
            return
        }
        val msg = QrAndUpiHelper.buildUdhaarReminderMessage(selectedLang, entry, userName, cleanUpi)
        val finalMsg = if (entry.type != "GAVE" && cleanUpi.isNotBlank() && !msg.contains(cleanUpi)) {
            "$msg\nUPI ID: $cleanUpi"
        } else {
            msg
        }
        QrAndUpiHelper.shareQrOnWhatsApp(context, file, entry.phone, finalMsg)
        onDismiss()
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.dp, Color(0xFF25D366).copy(alpha = 0.45f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("udhaar_whatsapp_choice_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_whatsapp),
                        contentDescription = stringResource(R.string.udhaar_whatsapp_btn),
                        tint = Color.Unspecified,
                        modifier = Modifier.size(28.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.udhaar_wa_dialog_title),
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = stringResource(
                                R.string.udhaar_wa_dialog_sub,
                                entry.personName,
                                formatInr(pendingAmt)
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Compact 3-Language Selector Chips
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "EN" to "English",
                        "HI" to "हिंदी",
                        "GU" to "ગુજરાતી"
                    ).forEach { (code, label) ->
                        val isSelected = selectedLang == code
                        Surface(
                            color = if (isSelected) Color(0xFF25D366).copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) Color(0xFF25D366) else MaterialTheme.colorScheme.outline
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { selectedLang = code }
                                .testTag("udhaar_wa_lang_${code.lowercase(Locale.US)}")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(vertical = 7.dp)
                            ) {
                                Text(
                                    text = label,
                                    color = if (isSelected) Color(0xFF16A34A) else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                if (pendingUpiMode != null) {
                    // Inline UPI ID setup if user chose UPI/QR option before saving a UPI ID
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, Color(0xFF2563EB).copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.udhaar_wa_enter_upi_prompt),
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            OutlinedTextField(
                                value = draftUpiId,
                                onValueChange = { draftUpiId = it },
                                label = { Text(stringResource(R.string.settings_upi_label)) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { pendingUpiMode = null },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(stringResource(R.string.action_cancel), fontSize = 12.sp)
                                }
                                Button(
                                    onClick = {
                                        val clean = draftUpiId.trim()
                                        if (clean.contains("@") && clean.length >= 5) {
                                            onSaveMyUpiId(clean)
                                            if (pendingUpiMode == "QR") {
                                                sendWithQrAndUpi(clean)
                                            } else {
                                                sendWithUpi(clean)
                                            }
                                        } else {
                                            Toast.makeText(
                                                context,
                                                context.getString(R.string.udhaar_wa_invalid_upi),
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF25D366)),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1.3f)
                                ) {
                                    Text(
                                        text = stringResource(R.string.udhaar_wa_save_and_send),
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                } else {
                    // Option 1: Send Reminder Only (Text — NO UPI ID, NO QR)
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, Color(0xFF25D366).copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val msg = QrAndUpiHelper.buildUdhaarReminderMessage(
                                    language = selectedLang,
                                    entry = entry,
                                    userName = userName,
                                    myUpiId = ""
                                )
                                QrAndUpiHelper.openWhatsAppTextMessage(context, entry.phone, msg)
                                onDismiss()
                            }
                            .testTag("udhaar_wa_option_text_only")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF25D366).copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Message,
                                    contentDescription = null,
                                    tint = Color(0xFF25D366),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.udhaar_wa_opt_text_only_title),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = stringResource(R.string.udhaar_wa_opt_text_only_sub),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp
                                )
                            }
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = null,
                                tint = Color(0xFF25D366)
                            )
                        }
                    }

                    // Option 2: Send with UPI ID
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, Color(0xFF2563EB).copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (myUpiId.isBlank()) {
                                    pendingUpiMode = "UPI"
                                } else {
                                    sendWithUpi(myUpiId)
                                }
                            }
                            .testTag("udhaar_wa_option_with_upi")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF2563EB).copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AlternateEmail,
                                    contentDescription = null,
                                    tint = Color(0xFF2563EB),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.udhaar_wa_opt_upi_title),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (myUpiId.isNotBlank()) {
                                        stringResource(R.string.udhaar_wa_opt_upi_sub_saved, myUpiId)
                                    } else {
                                        stringResource(R.string.udhaar_wa_opt_upi_sub_unset)
                                    },
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = null,
                                tint = Color(0xFF2563EB)
                            )
                        }
                    }

                    // Option 3: Send with QR Code & UPI ID
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, Color(0xFF7C3AED).copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (myUpiId.isBlank()) {
                                    pendingUpiMode = "QR"
                                } else {
                                    sendWithQrAndUpi(myUpiId)
                                }
                            }
                            .testTag("udhaar_wa_option_with_qr")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF7C3AED).copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.QrCode2,
                                    contentDescription = null,
                                    tint = Color(0xFF7C3AED),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.udhaar_wa_opt_qr_title),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = stringResource(R.string.udhaar_wa_opt_qr_sub),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp
                                )
                            }
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = null,
                                tint = Color(0xFF7C3AED)
                            )
                        }
                    }
                }

                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        }
    }
}

// ============================================================================
// FEATURE #4: GROUP BILL SPLIT (CONTACT PICKER + EQUAL / CUSTOM AMOUNTS)
// ============================================================================
private data class SplitPersonItem(
    val id: String,
    val name: String,
    val phone: String,
    val customAmountStr: String = ""
)

@Composable
fun EnhancedSplitBillDialog(
    onDismiss: () -> Unit,
    onCreateSplits: (totalAmount: Double, note: String, splits: List<Triple<String, String, Double>>) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var totalBillStr by remember { mutableStateOf("") }
    var billNote by remember { mutableStateOf("Dinner / Trip Split") }
    var includeMeInEqual by remember { mutableStateOf(true) }
    var isEqualSplit by remember { mutableStateOf(true) }
    var manualName by remember { mutableStateOf("") }
    var manualPhone by remember { mutableStateOf("") }
    var people by remember { mutableStateOf<List<SplitPersonItem>>(emptyList()) }

    var showContactPicker by remember { mutableStateOf(false) }
    var isLoadingContacts by remember { mutableStateOf(false) }
    var phoneContacts by remember { mutableStateOf<List<PhoneContactItem>>(emptyList()) }
    var contactSearch by remember { mutableStateOf("") }

    fun loadContactsAndOpen() {
        scope.launch {
            isLoadingContacts = true
            showContactPicker = true
            phoneContacts = DeviceHelpers.loadPhoneContacts(context)
            isLoadingContacts = false
        }
    }

    val contactsPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted || DeviceHelpers.hasReadContactsPermission(context)) {
            loadContactsAndOpen()
        } else {
            Toast.makeText(context, "Contacts permission denied. Add friends manually below.", Toast.LENGTH_SHORT).show()
        }
    }

    val totalBill = totalBillStr.toDoubleOrNull() ?: 0.0
    val equalDivisor = (people.size + if (includeMeInEqual) 1 else 0).coerceAtLeast(1)
    val equalShare = if (totalBill > 0.0 && people.isNotEmpty()) {
        ((totalBill / equalDivisor) * 100.0).roundToInt() / 100.0
    } else 0.0

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 620.dp)
                .imePadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "Group Bill Split",
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Direct to Udhaar (Lena Hai)",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close", modifier = Modifier.size(18.dp))
                    }
                }

                OutlinedTextField(
                    value = totalBillStr,
                    onValueChange = { totalBillStr = com.rahuldevmurari.expensepro.util.MoneyAndDateUtils.sanitizeDecimalInput(it) },
                    label = { Text("Total Bill Amount (₹)") },
                    keyboardOptions = KeyboardOptions(
                        capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        keyboardType = KeyboardType.Decimal,
                        imeAction = androidx.compose.ui.text.input.ImeAction.Next
                    ),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("split_total_bill_input")
                )

                OutlinedTextField(
                    value = billNote,
                    onValueChange = { billNote = it },
                    label = { Text("Bill Note (e.g. Goa Trip, Dinner)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Equal Split vs Custom Amounts toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = isEqualSplit,
                        onClick = { isEqualSplit = true },
                        label = { Text("Equal Split", fontSize = 12.sp, maxLines = 1, softWrap = false) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = !isEqualSplit,
                        onClick = { isEqualSplit = false },
                        label = { Text("Custom Amounts", fontSize = 12.sp, maxLines = 1, softWrap = false) },
                        modifier = Modifier.weight(1f)
                    )
                }

                if (isEqualSplit) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Include my own share in split",
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 12.sp,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(checked = includeMeInEqual, onCheckedChange = { includeMeInEqual = it })
                    }
                }

                // Pick from Contacts button
                OutlinedButton(
                    onClick = {
                        if (DeviceHelpers.hasReadContactsPermission(context)) {
                            loadContactsAndOpen()
                        } else {
                            contactsPermLauncher.launch(Manifest.permission.READ_CONTACTS)
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, Color(0xFF2563EB)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .testTag("split_pick_contacts_button")
                ) {
                    Icon(Icons.Default.Contacts, contentDescription = null, tint = Color(0xFF2563EB), modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add Friends from Contacts", color = Color(0xFF2563EB), fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }

                // Quick manual friend entry row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = manualName,
                        onValueChange = { manualName = it },
                        placeholder = { Text("Friend Name", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            val cleaned = manualName.trim()
                            if (cleaned.isNotEmpty()) {
                                people = people + SplitPersonItem(
                                    id = "p_${System.currentTimeMillis()}_${people.size}",
                                    name = cleaned,
                                    phone = manualPhone.trim()
                                )
                                manualName = ""
                                manualPhone = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("+ Add", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                }

                // Selected People List
                if (people.isNotEmpty()) {
                    Text(
                        text = "SELECTED FRIENDS (${people.size})",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                    people.forEachIndexed { idx, person ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = person.name,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (person.phone.isNotBlank()) {
                                        Text(
                                            text = person.phone,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontSize = 10.sp,
                                            maxLines = 1
                                        )
                                    }
                                }
                                if (isEqualSplit) {
                                    Text(
                                        text = formatInr(equalShare),
                                        color = Color(0xFF10B981),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                } else {
                                    OutlinedTextField(
                                        value = person.customAmountStr,
                                        onValueChange = { next ->
                                            val clean = com.rahuldevmurari.expensepro.util.MoneyAndDateUtils.sanitizeDecimalInput(next)
                                            people = people.toMutableList().also {
                                                it[idx] = person.copy(customAmountStr = clean)
                                            }
                                        },
                                        placeholder = { Text("₹0", fontSize = 11.sp) },
                                        keyboardOptions = KeyboardOptions(
                                            capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                                            autoCorrectEnabled = false,
                                            keyboardType = KeyboardType.Decimal,
                                            imeAction = androidx.compose.ui.text.input.ImeAction.Done
                                        ),
                                        singleLine = true,
                                        modifier = Modifier.width(96.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { people = people.filterNot { it.id == person.id } },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Remove", tint = Color(0xFFEF4444), modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 46.dp)
                    ) {
                        Text("Cancel", fontSize = 13.sp, maxLines = 1, softWrap = false)
                    }
                    Button(
                        onClick = {
                            if (people.isEmpty()) {
                                Toast.makeText(context, "Add at least one friend", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            val splits = people.mapNotNull { p ->
                                val share = if (isEqualSplit) equalShare else (p.customAmountStr.toDoubleOrNull() ?: 0.0)
                                if (share > 0.0) Triple(p.name, p.phone, share) else null
                            }
                            if (splits.isEmpty()) {
                                Toast.makeText(context, "Enter valid bill or custom amounts", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            val effectiveTotal = if (totalBill > 0.0) totalBill else splits.sumOf { it.third }
                            onCreateSplits(effectiveTotal, billNote, splits)
                            Toast.makeText(context, "Added ${splits.size} Udhaar entries!", Toast.LENGTH_SHORT).show()
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 46.dp)
                            .testTag("confirm_group_split_button")
                    ) {
                        Text("Save to Udhaar", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }

    // Multi-select Contacts Picker
    if (showContactPicker) {
        val filtered = remember(phoneContacts, contactSearch) {
            val q = contactSearch.trim()
            if (q.isEmpty()) phoneContacts
            else phoneContacts.filter { it.name.contains(q, true) || it.phone.contains(q, true) }
        }
        Dialog(onDismissRequest = { showContactPicker = false }) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 320.dp, max = 520.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Tap Contacts to Add", fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        TextButton(onClick = { showContactPicker = false }) {
                            Text("Done", fontWeight = FontWeight.Bold)
                        }
                    }
                    OutlinedTextField(
                        value = contactSearch,
                        onValueChange = { contactSearch = it },
                        placeholder = { Text("Search contacts...", fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    if (isLoadingContacts) {
                        Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = Color(0xFF2563EB))
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(filtered, key = { "${it.name}|${it.phone}" }) { contact ->
                                val alreadyAdded = people.any { it.name.equals(contact.name, true) && it.phone == contact.phone }
                                Surface(
                                    color = if (alreadyAdded) Color(0xFF10B981).copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            if (alreadyAdded) {
                                                people = people.filterNot { it.name.equals(contact.name, true) && it.phone == contact.phone }
                                            } else {
                                                people = people + SplitPersonItem(
                                                    id = "c_${System.currentTimeMillis()}_${contact.phone}",
                                                    name = contact.name,
                                                    phone = contact.phone
                                                )
                                            }
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                            Text(contact.name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(contact.phone, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Icon(
                                            imageVector = if (alreadyAdded) Icons.Default.CheckCircle else Icons.Default.AddCircleOutline,
                                            contentDescription = null,
                                            tint = if (alreadyAdded) Color(0xFF10B981) else Color(0xFF2563EB)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ============================================================================
// FEATURE #5: CUSTOM DATE-RANGE FILTER DIALOG (FINANCE TAB)
// ============================================================================
@Composable
fun FinanceDateRangeDialog(
    initialStartDate: String?,
    initialEndDate: String?,
    onDismiss: () -> Unit,
    onApplyRange: (startDate: String, endDate: String) -> Unit,
    onClearRange: () -> Unit
) {
    val sdf = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
    val today = remember { sdf.format(Date()) }
    val firstOfMonth = remember {
        Calendar.getInstance().apply { set(Calendar.DAY_OF_MONTH, 1) }.let { sdf.format(it.time) }
    }
    var startDate by remember { mutableStateOf(initialStartDate ?: firstOfMonth) }
    var endDate by remember { mutableStateOf(initialEndDate ?: today) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Custom Date Range",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close", modifier = Modifier.size(18.dp))
                    }
                }

                // Quick Presets
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(7 to "Last 7d", 30 to "Last 30d", 90 to "Last 90d").forEach { (days, lbl) ->
                        OutlinedButton(
                            onClick = {
                                val cal = Calendar.getInstance()
                                endDate = sdf.format(cal.time)
                                cal.add(Calendar.DAY_OF_YEAR, -days)
                                startDate = sdf.format(cal.time)
                            },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 40.dp)
                        ) {
                            Text(lbl, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                    }
                }

                DatePickerField(
                    date = startDate,
                    onDateChange = { startDate = it },
                    label = "Start Date",
                    modifier = Modifier.fillMaxWidth()
                )

                DatePickerField(
                    date = endDate,
                    onDateChange = { endDate = it },
                    label = "End Date",
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "PDF Passbook & Excel export will use ONLY this range while active.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            onClearRange()
                            onDismiss()
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 46.dp)
                    ) {
                        Text("Clear", fontSize = 13.sp, maxLines = 1, softWrap = false)
                    }
                    Button(
                        onClick = {
                            onApplyRange(startDate, endDate)
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 46.dp)
                            .testTag("apply_date_range_button")
                    ) {
                        Text("Apply Filter", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

// ============================================================================
// FEATURE #6: MONTH-VS-MONTH SMART CATEGORY COMPARISON CARD (FINANCE TAB)
// ============================================================================
@Composable
fun MonthVsMonthCategoryCard(
    metrics: MonthlyMetrics,
    modifier: Modifier = Modifier
) {
    val comparisons = metrics.categoryComparisons.take(4)
    val thisTotal = metrics.moneyOutAccount + metrics.moneyOutCash
    val prevTotal = metrics.prevMonthExpense
    val totalDiff = thisTotal - prevTotal

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = "Month vs Month",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Category-wise change vs last month",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                val isLess = totalDiff <= 0.0
                val pillColor = if (isLess) Color(0xFF10B981) else Color(0xFFEF4444)
                Surface(
                    color = pillColor.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = if (prevTotal <= 0.0) "Live"
                        else if (isLess) "↓ ${formatInr(abs(totalDiff))} less"
                        else "↑ ${formatInr(abs(totalDiff))} more",
                        color = pillColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            if (comparisons.isEmpty()) {
                Text(
                    text = "Add expenses across months to see automatic category comparisons.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
            } else {
                comparisons.forEach { diff ->
                    val saved = diff.diffAmount < 0.0
                    val rowColor = if (saved) Color(0xFF10B981) else Color(0xFFEF4444)
                    val labelText = if (saved) {
                        "${diff.category}: ${formatInr(abs(diff.diffAmount))} less than last month"
                    } else {
                        "${diff.category}: ${formatInr(abs(diff.diffAmount))} more than last month"
                    }
                    Surface(
                        color = rowColor.copy(alpha = 0.09f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (saved) Icons.Default.TrendingDown else Icons.Default.TrendingUp,
                                contentDescription = null,
                                tint = rowColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = labelText,
                                color = rowColor,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}
