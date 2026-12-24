package com.rahuldevmurari.expensepro.ui.screens

import android.app.DatePickerDialog
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.rahuldevmurari.expensepro.data.model.VehicleMaintenanceLog
import com.rahuldevmurari.expensepro.ui.components.formatInr
import com.rahuldevmurari.expensepro.util.ImageCompressorUtil
import com.rahuldevmurari.expensepro.util.MoneyAndDateUtils
import com.rahuldevmurari.expensepro.util.OfflineMediaSyncWorker
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val MAINTENANCE_TYPES = listOf("Service", "Repair", "Tyre", "Battery", "Wash/Accessories")
private val MAINTENANCE_ACCOUNTS = listOf("Bank", "Cash", "Credit Card")

fun LazyListScope.vehicleMaintenanceListSection(
    maintenanceLogs: List<VehicleMaintenanceLog>,
    onAddClick: () -> Unit,
    onEditClick: (VehicleMaintenanceLog) -> Unit,
    onDeleteClick: (VehicleMaintenanceLog) -> Unit
) {
    item(key = "vmaint_header") {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "SERVICE & MAINTENANCE LOG",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
            OutlinedButton(
                onClick = onAddClick,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("vmaint_add_btn")
            ) {
                Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("+ Service", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            }
        }
    }

    if (maintenanceLogs.isEmpty()) {
        item(key = "vmaint_empty") {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "Track servicing, repairs, tyres, battery & wash costs here to include them in Total Running Cost (₹/km).",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(14.dp)
                )
            }
        }
    } else {
        items(maintenanceLogs, key = { "vmaint_${it.id}" }) { mLog ->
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
                        .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "${mLog.vehicleName} • ${mLog.type}",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (mLog.localFileName.isNotBlank() || mLog.cloudUrl.isNotBlank()) {
                                Surface(
                                    color = Color(0xFF10B981).copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.AttachFile,
                                            contentDescription = "Bill Attached",
                                            tint = Color(0xFF10B981),
                                            modifier = Modifier.size(10.dp)
                                        )
                                        Text(
                                            text = "Bill",
                                            color = Color(0xFF10B981),
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                        Text(
                            text = buildString {
                                append(mLog.date)
                                if (mLog.odometerKm > 0.0) append(" • ${mLog.odometerKm.toLong()} km")
                                if (mLog.garage.isNotBlank()) append(" • ${mLog.garage}")
                            },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (mLog.notes.isNotBlank()) {
                            Text(
                                text = mLog.notes,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = formatInr(mLog.cost),
                            color = Color(0xFFEF4444),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp,
                            maxLines = 1
                        )
                        IconButton(
                            onClick = { onEditClick(mLog) },
                            modifier = Modifier.testTag("vmaint_edit_${mLog.id}")
                        ) {
                            Icon(
                                Icons.Default.Edit,
                                contentDescription = "Edit Maintenance Log",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = { onDeleteClick(mLog) },
                            modifier = Modifier.testTag("vmaint_delete_${mLog.id}")
                        ) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "Delete Maintenance Log",
                                tint = Color(0xFFEF4444),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun VehicleMaintenanceDialog(
    editing: VehicleMaintenanceLog?,
    defaultVehicleName: String,
    onDismiss: () -> Unit,
    onSave: (VehicleMaintenanceLog, Boolean, String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var vehicleName by remember(editing) {
        mutableStateOf(editing?.vehicleName?.ifBlank { null } ?: defaultVehicleName)
    }
    var dateStr by remember(editing) {
        mutableStateOf(editing?.date?.ifBlank { null } ?: SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()))
    }
    var type by remember(editing) {
        mutableStateOf(editing?.type?.ifBlank { null } ?: "Service")
    }
    var costStr by remember(editing) {
        mutableStateOf(editing?.cost?.takeIf { it > 0.0 }?.toString().orEmpty())
    }
    var odoStr by remember(editing) {
        mutableStateOf(editing?.odometerKm?.takeIf { it > 0.0 }?.toLong()?.toString().orEmpty())
    }
    var garage by remember(editing) { mutableStateOf(editing?.garage.orEmpty()) }
    var notes by remember(editing) { mutableStateOf(editing?.notes.orEmpty()) }
    var logAsExpense by remember(editing) { mutableStateOf(editing == null) }
    var paymentAccount by remember(editing) { mutableStateOf("Bank") }

    var localFileName by remember(editing) { mutableStateOf(editing?.localFileName.orEmpty()) }
    var mimeType by remember(editing) { mutableStateOf(editing?.mimeType.orEmpty()) }
    var cloudUrl by remember(editing) { mutableStateOf(editing?.cloudUrl.orEmpty()) }
    var isProcessingPhoto by remember { mutableStateOf(false) }

    val recordId = remember(editing) { editing?.id ?: "vmaint_${System.currentTimeMillis()}" }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            isProcessingPhoto = true
            scope.launch {
                val saved = ImageCompressorUtil.saveImageOrPdfUri(
                    context = context,
                    sourceUri = uri,
                    module = OfflineMediaSyncWorker.MODULE_VEHICLE_MAINTENANCE,
                    targetBaseName = recordId
                )
                isProcessingPhoto = false
                if (saved == null) {
                    Toast.makeText(context, "Could not attach bill photo.", Toast.LENGTH_SHORT).show()
                } else if (saved.sizeBytes > 950_000L) {
                    ImageCompressorUtil.deleteAttachmentFile(
                        context,
                        OfflineMediaSyncWorker.MODULE_VEHICLE_MAINTENANCE,
                        saved.fileName
                    )
                    Toast.makeText(context, "Bill image exceeds 950 KB limit.", Toast.LENGTH_LONG).show()
                } else {
                    localFileName = saved.fileName
                    mimeType = saved.mimeType
                    cloudUrl = ""
                    Toast.makeText(context, "Bill photo attached!", Toast.LENGTH_SHORT).show()
                }
            }
        }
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
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (editing == null) "Add Service / Maintenance" else "Edit Service / Maintenance",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold
                )

                OutlinedTextField(
                    value = vehicleName,
                    onValueChange = { vehicleName = it },
                    label = { Text("Vehicle Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("vmaint_vehicle_input")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MAINTENANCE_TYPES.forEach { t ->
                        FilterChip(
                            selected = type == t,
                            onClick = { type = t },
                            label = { Text(t, fontSize = 11.sp, maxLines = 1, softWrap = false) },
                            modifier = Modifier.testTag("vmaint_type_$t")
                        )
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = costStr,
                        onValueChange = { costStr = MoneyAndDateUtils.sanitizeDecimalInput(it) },
                        label = { Text("Cost (₹)") },
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.None,
                            autoCorrectEnabled = false,
                            keyboardType = KeyboardType.Decimal,
                            imeAction = ImeAction.Next
                        ),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("vmaint_cost_input")
                    )
                    OutlinedTextField(
                        value = odoStr,
                        onValueChange = { odoStr = MoneyAndDateUtils.sanitizeDecimalInput(it) },
                        label = { Text("Odo (km)") },
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.None,
                            autoCorrectEnabled = false,
                            keyboardType = KeyboardType.Decimal,
                            imeAction = ImeAction.Next
                        ),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("vmaint_odo_input")
                    )
                }

                OutlinedTextField(
                    value = dateStr,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Service Date") },
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                val cal = Calendar.getInstance()
                                runCatching {
                                    SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(dateStr)?.let { cal.time = it }
                                }
                                DatePickerDialog(
                                    context,
                                    { _, y, m, d ->
                                        dateStr = String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d)
                                    },
                                    cal.get(Calendar.YEAR),
                                    cal.get(Calendar.MONTH),
                                    cal.get(Calendar.DAY_OF_MONTH)
                                ).show()
                            }
                        ) {
                            Icon(Icons.Default.DateRange, contentDescription = "Pick Date")
                        }
                    },
                    modifier = Modifier.fillMaxWidth().clickable {
                        val cal = Calendar.getInstance()
                        runCatching {
                            SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(dateStr)?.let { cal.time = it }
                        }
                        DatePickerDialog(
                            context,
                            { _, y, m, d ->
                                dateStr = String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d)
                            },
                            cal.get(Calendar.YEAR),
                            cal.get(Calendar.MONTH),
                            cal.get(Calendar.DAY_OF_MONTH)
                        ).show()
                    }
                )

                OutlinedTextField(
                    value = garage,
                    onValueChange = { garage = it },
                    label = { Text("Garage / Service Center (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes / Parts replaced (optional)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )

                // Bill Photo (Zero-permission Photo Picker, compressed <= 950 KB)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = !isProcessingPhoto,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("vmaint_attach_bill_btn")
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = when {
                                isProcessingPhoto -> "Compressing..."
                                localFileName.isNotBlank() || cloudUrl.isNotBlank() -> "Bill Attached"
                                else -> "Attach Bill Photo"
                            },
                            fontSize = 12.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    if (localFileName.isNotBlank() || cloudUrl.isNotBlank()) {
                        IconButton(
                            onClick = {
                                if (localFileName.isNotBlank()) {
                                    ImageCompressorUtil.deleteAttachmentFile(
                                        context,
                                        OfflineMediaSyncWorker.MODULE_VEHICLE_MAINTENANCE,
                                        localFileName
                                    )
                                }
                                localFileName = ""
                                mimeType = ""
                                cloudUrl = ""
                            }
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Remove Bill Photo", tint = Color(0xFFEF4444))
                        }
                    }
                }

                // Log as Expense toggle (only when creating or not already linked)
                if (editing == null || editing.linkedTxId.isBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { logAsExpense = !logAsExpense }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = logAsExpense,
                            onCheckedChange = { logAsExpense = it },
                            modifier = Modifier.testTag("vmaint_log_expense_chk")
                        )
                        Text("Log as Expense automatically", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                    if (logAsExpense) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            MAINTENANCE_ACCOUNTS.forEach { acc ->
                                FilterChip(
                                    selected = paymentAccount == acc,
                                    onClick = { paymentAccount = acc },
                                    label = { Text(acc, fontSize = 11.sp, maxLines = 1, softWrap = false) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Text("Cancel", maxLines = 1, softWrap = false)
                    }
                    Button(
                        onClick = {
                            val cost = costStr.toDoubleOrNull() ?: 0.0
                            val odo = odoStr.toDoubleOrNull() ?: 0.0
                            if (vehicleName.isBlank() || cost < 0.0) {
                                Toast.makeText(context, "Enter valid vehicle name and cost", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            val entity = VehicleMaintenanceLog(
                                id = recordId,
                                vehicleName = vehicleName.trim(),
                                date = dateStr,
                                type = type,
                                cost = cost,
                                odometerKm = odo,
                                garage = garage.trim(),
                                notes = notes.trim(),
                                localFileName = localFileName,
                                mimeType = mimeType,
                                cloudUrl = cloudUrl,
                                linkedTxId = editing?.linkedTxId.orEmpty(),
                                timestamp = editing?.timestamp ?: System.currentTimeMillis()
                            )
                            onSave(entity, logAsExpense && (editing == null || editing.linkedTxId.isBlank()), paymentAccount)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("vmaint_save_btn")
                    ) {
                        Text("Save", color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}
