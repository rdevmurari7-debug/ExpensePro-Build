package com.rahuldevmurari.expensepro.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rahuldevmurari.expensepro.R
import com.rahuldevmurari.expensepro.data.model.TariffSlab
import com.rahuldevmurari.expensepro.data.model.UtilityMeterReading
import com.rahuldevmurari.expensepro.ui.components.formatInr
import com.rahuldevmurari.expensepro.ui.viewmodel.ExpenseViewModel
import com.rahuldevmurari.expensepro.util.ExpenseWorkScheduler
import com.rahuldevmurari.expensepro.util.ImageCompressorUtil
import com.rahuldevmurari.expensepro.util.MeterOcrHelper
import com.rahuldevmurari.expensepro.util.MoneyAndDateUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.rahuldevmurari.expensepro.util.OfflineMediaSyncWorker
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

private val METER_TYPES = listOf("Electricity", "Water", "Gas", "Solar")

@Composable
fun UtilityMeterScreen(viewModel: ExpenseViewModel) {
    val readings by viewModel.utilityMeters.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedFilterType by remember { mutableStateOf("All") }
    var showFormDialog by remember { mutableStateOf(false) }
    var editingReading by remember { mutableStateOf<UtilityMeterReading?>(null) }
    var deleteConfirm by remember { mutableStateOf<UtilityMeterReading?>(null) }

    BackHandler { viewModel.navigateTo("smart_folder") }

    val filteredReadings = remember(readings, selectedFilterType) {
        if (selectedFilterType == "All") readings else readings.filter { it.meterType.equals(selectedFilterType, ignoreCase = true) }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("utility_meter_screen"),
        contentPadding = PaddingValues(bottom = 88.dp)
    ) {
        item(key = "header") {
            SubScreenHeader(
                title = stringResource(R.string.meter_title),
                subtitle = stringResource(R.string.meter_subtitle),
                onBack = { viewModel.navigateTo("smart_folder") },
                actionButton = {
                    Button(
                        onClick = {
                            editingReading = null
                            showFormDialog = true
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("meter_add_btn")
                    ) {
                        Text(stringResource(R.string.meter_add_reading), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            )
        }

        item(key = "filter_chips") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("All" to "All")
                    .plus(
                        listOf(
                            "Electricity" to stringResource(R.string.meter_type_electricity),
                            "Water" to stringResource(R.string.meter_type_water),
                            "Gas" to stringResource(R.string.meter_type_gas),
                            "Solar" to stringResource(R.string.meter_type_solar)
                        )
                    )
                    .forEach { (key, label) ->
                        FilterChip(
                            selected = selectedFilterType == key,
                            onClick = { selectedFilterType = key },
                            label = { Text(label, fontSize = 11.sp) }
                        )
                    }
            }
        }

        // Cycle-to-cycle trend bar preview when at least 2 readings exist
        val trendReadings = filteredReadings.take(6).reversed()
        if (trendReadings.size >= 2) {
            item(key = "trend_card") {
                val maxUnits = trendReadings.maxOf { if (it.isSolar) it.solarImportUnits else it.unitsConsumed }.coerceAtLeast(1.0)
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
                        Text(
                            text = stringResource(R.string.meter_trend_title),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(86.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            trendReadings.forEach { r ->
                                val u = if (r.isSolar) r.solarImportUnits else r.unitsConsumed
                                val hFraction = (u / maxUnits).toFloat().coerceIn(0.08f, 1f)
                                Column(
                                    modifier = Modifier.weight(1f),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Bottom
                                ) {
                                    Text(
                                        text = MoneyAndDateUtils.formatEditableDecimal(u),
                                        fontSize = 9.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(0.7f)
                                            .fillMaxHeight(hFraction * 0.72f)
                                            .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                            .background(if (r.isSolar) Color(0xFFF59E0B) else MaterialTheme.colorScheme.primary)
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = r.readingDate.takeLast(5),
                                        fontSize = 9.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (filteredReadings.isEmpty()) {
            item(key = "empty") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(stringResource(R.string.meter_empty), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                }
            }
        } else {
            items(items = filteredReadings, key = { it.id }) { reading ->
                // Find previous reading for same meterName & type to compute % increase alert
                val sameMeterOlder = readings.filter {
                    it.id != reading.id &&
                        it.meterType.equals(reading.meterType, ignoreCase = true) &&
                        it.meterName.equals(reading.meterName, ignoreCase = true) &&
                        (it.readingDate < reading.readingDate || (it.readingDate == reading.readingDate && it.timestamp < reading.timestamp))
                }.maxWithOrNull(compareBy<UtilityMeterReading> { it.readingDate }.thenBy { it.timestamp })

                val currUsage = if (reading.isSolar) reading.solarImportUnits else reading.unitsConsumed
                val prevUsage = sameMeterOlder?.let { if (it.isSolar) it.solarImportUnits else it.unitsConsumed } ?: 0.0
                val increasePct = if (prevUsage > 0.0 && currUsage > prevUsage) {
                    ((currUsage - prevUsage) / prevUsage) * 100.0
                } else 0.0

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
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${reading.meterName} (${reading.meterType})",
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = reading.readingDate,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp
                                )
                            }
                            Row {
                                IconButton(
                                    onClick = {
                                        editingReading = reading
                                        showFormDialog = true
                                    }
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.meter_edit_reading), modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { deleteConfirm = reading }) {
                                    Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.meter_delete_title), tint = Color(0xFFEF4444), modifier = Modifier.size(18.dp))
                                }
                            }
                        }

                        if (reading.isSolar) {
                            Text(
                                text = stringResource(
                                    R.string.meter_solar_summary,
                                    MoneyAndDateUtils.formatEditableDecimal(reading.solarImportUnits),
                                    MoneyAndDateUtils.formatEditableDecimal(reading.solarExportUnits),
                                    MoneyAndDateUtils.formatEditableDecimal(reading.solarNetUnits)
                                ),
                                color = MaterialTheme.colorScheme.primary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            if (reading.solarCarryForwardCredit > 0.0) {
                                Text(
                                    text = stringResource(R.string.meter_solar_credit, formatInr(reading.solarCarryForwardCredit)),
                                    color = Color(0xFF10B981),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${MoneyAndDateUtils.formatEditableDecimal(reading.previousReading)} → ${MoneyAndDateUtils.formatEditableDecimal(reading.currentReading)}",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 12.sp
                                )
                                Text(
                                    text = stringResource(R.string.meter_units_consumed, MoneyAndDateUtils.formatEditableDecimal(reading.unitsConsumed)),
                                    color = MaterialTheme.colorScheme.primary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }

                        if (increasePct >= 1.0) {
                            Surface(
                                color = Color(0xFFEF4444).copy(alpha = 0.14f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.35f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFEF4444), modifier = Modifier.size(14.dp))
                                    Text(
                                        text = stringResource(R.string.meter_higher_usage_alert, String.format(Locale.US, "%.0f", increasePct)),
                                        color = Color(0xFFEF4444),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                val billAmt = if (reading.actualBillAmount > 0.0) reading.actualBillAmount else reading.estimatedBillAmount
                                if (billAmt > 0.0) {
                                    Text(
                                        text = stringResource(R.string.meter_est_bill, formatInr(billAmt)),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                if (reading.effectiveCostPerUnit > 0.0) {
                                    Text(
                                        text = stringResource(R.string.meter_cost_per_unit, MoneyAndDateUtils.formatEditableDecimal(reading.effectiveCostPerUnit)),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 11.sp
                                    )
                                }
                                if (reading.isSolar && reading.carryForwardCreditUnits > 0.0) {
                                    Text(
                                        text = stringResource(R.string.meter_solar_carry_badge, MoneyAndDateUtils.formatEditableDecimal(reading.carryForwardCreditUnits)),
                                        color = Color(0xFF059669),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                if (reading.useSlabTariff && reading.tariffSlabs.isNotEmpty()) {
                                    Text(
                                        text = stringResource(R.string.meter_slab_active_badge, MoneyAndDateUtils.formatEditableDecimal(reading.dutyTaxPercent)),
                                        color = Color(0xFF4F46E5),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }

                            OutlinedButton(
                                onClick = {
                                    val billAmt = if (reading.actualBillAmount > 0.0) reading.actualBillAmount else reading.estimatedBillAmount
                                    viewModel.openAddTransactionSheet(
                                        prefilledAmount = billAmt.takeIf { it > 0.0 },
                                        prefilledNote = "${reading.meterName} ${reading.meterType} Bill",
                                        prefilledType = "Expense",
                                        prefilledDate = MoneyAndDateUtils.clampToTodayIso(reading.readingDate)
                                    )
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(stringResource(R.string.meter_log_expense), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showFormDialog) {
        UtilityMeterFormDialog(
            editing = editingReading,
            existingReadings = readings,
            onDismiss = { showFormDialog = false },
            onSave = { entity, photoUri ->
                scope.launch {
                    var fileName = entity.localImageFileName
                    var localFile: File? = null
                    if (photoUri != null) {
                        val compressed = ImageCompressorUtil.compressAndSaveImageUri(
                            context = context,
                            sourceUri = photoUri,
                            module = "utility_meters",
                            targetBaseName = "meter_${entity.id}"
                        )
                        compressed?.let { res ->
                            fileName = res.fileName
                            localFile = res.file
                        }
                    }
                    val finalEntity = entity.copy(localImageFileName = fileName)
                    viewModel.saveUtilityMeter(finalEntity)
                    localFile?.let { file ->
                        OfflineMediaSyncWorker.enqueueMediaUpload(
                            context = context,
                            module = OfflineMediaSyncWorker.MODULE_UTILITY_METERS,
                            itemId = finalEntity.id,
                            localFile = file,
                            mimeType = "image/jpeg"
                        )
                    }
                    if (finalEntity.reminderEnabled) {
                        val rawCal = Calendar.getInstance().apply {
                            set(Calendar.DAY_OF_MONTH, finalEntity.reminderDayOfMonth.coerceIn(1, 28))
                        }
                        val cal = ExpenseWorkScheduler.applyPreferredTimeAndQuietHours(context, rawCal).apply {
                            if (timeInMillis <= System.currentTimeMillis()) add(Calendar.MONTH, 1)
                        }
                        ExpenseWorkScheduler.scheduleExactAlarm(
                            context = context,
                            triggerAtMs = cal.timeInMillis,
                            module = "utility_meters",
                            itemId = finalEntity.id,
                            offsetDay = 0,
                            title = "${finalEntity.meterName} Meter Reading",
                            subText = "Log your monthly ${finalEntity.meterType} meter reading."
                        )
                    } else {
                        ExpenseWorkScheduler.cancelExactAlarm(context, "utility_meters", finalEntity.id, 0)
                    }
                    showFormDialog = false
                }
            }
        )
    }

    deleteConfirm?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteConfirm = null },
            title = { Text(stringResource(R.string.meter_delete_title)) },
            text = { Text(stringResource(R.string.meter_delete_msg)) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteUtilityMeter(target.id)
                        ExpenseWorkScheduler.cancelExactAlarm(context, "utility_meters", target.id, 0)
                        deleteConfirm = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirm = null }) {
                    Text(stringResource(R.string.cal_cancel))
                }
            }
        )
    }
}

@Composable
private fun UtilityMeterFormDialog(
    editing: UtilityMeterReading?,
    existingReadings: List<UtilityMeterReading>,
    onDismiss: () -> Unit,
    onSave: (UtilityMeterReading, Uri?) -> Unit
) {
    val today = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    var meterType by remember { mutableStateOf(editing?.meterType ?: "Electricity") }
    var meterName by remember { mutableStateOf(editing?.meterName ?: "Home Main") }
    var readingDate by remember { mutableStateOf(editing?.readingDate ?: today) }

    val latestSame = remember(existingReadings, meterType, meterName, editing) {
        if (editing != null) null else existingReadings.firstOrNull {
            it.meterType.equals(meterType, ignoreCase = true) &&
                it.meterName.equals(meterName.trim(), ignoreCase = true)
        }
    }

    var prevStr by remember(editing, latestSame) {
        mutableStateOf(
            MoneyAndDateUtils.formatEditableDecimal(
                editing?.previousReading ?: latestSame?.currentReading ?: 0.0,
                blankIfZero = (editing == null && latestSame == null)
            )
        )
    }
    var currStr by remember { mutableStateOf(editing?.let { MoneyAndDateUtils.formatEditableDecimal(it.currentReading, true) } ?: "") }
    var rateStr by remember { mutableStateOf(editing?.let { MoneyAndDateUtils.formatEditableDecimal(it.unitRate, true) } ?: "") }
    var fixedStr by remember { mutableStateOf(editing?.let { MoneyAndDateUtils.formatEditableDecimal(it.fixedCharge, true) } ?: "") }
    var actualBillStr by remember { mutableStateOf(editing?.let { MoneyAndDateUtils.formatEditableDecimal(it.actualBillAmount, true) } ?: "") }

    var prevImportStr by remember(editing, latestSame) {
        mutableStateOf(MoneyAndDateUtils.formatEditableDecimal(editing?.solarPrevImportReading ?: latestSame?.solarImportReading ?: 0.0, true))
    }
    var importStr by remember { mutableStateOf(editing?.let { MoneyAndDateUtils.formatEditableDecimal(it.solarImportReading, true) } ?: "") }
    var prevExportStr by remember(editing, latestSame) {
        mutableStateOf(MoneyAndDateUtils.formatEditableDecimal(editing?.solarPrevExportReading ?: latestSame?.solarExportReading ?: 0.0, true))
    }
    var exportStr by remember { mutableStateOf(editing?.let { MoneyAndDateUtils.formatEditableDecimal(it.solarExportReading, true) } ?: "") }
    var solarGenStr by remember { mutableStateOf(editing?.let { MoneyAndDateUtils.formatEditableDecimal(it.solarTotalGeneration, true) } ?: "") }
    var exportRateStr by remember { mutableStateOf(editing?.let { MoneyAndDateUtils.formatEditableDecimal(it.solarExportCreditRate, true) } ?: "") }
    val inferredCarryCredit = remember(latestSame, editing) {
        if (editing != null) editing.carryForwardCreditUnits
        else if (latestSame != null && latestSame.isSolar) {
            (latestSame.carryForwardCreditUnits - latestSame.solarNetUnits).coerceAtLeast(0.0)
        } else 0.0
    }
    var carryForwardUnitsStr by remember(editing, latestSame) {
        mutableStateOf(MoneyAndDateUtils.formatEditableDecimal(inferredCarryCredit, blankIfZero = inferredCarryCredit <= 0.0))
    }
    var useSlabTariff by remember { mutableStateOf(editing?.useSlabTariff ?: false) }
    var dutyTaxStr by remember { mutableStateOf(editing?.let { MoneyAndDateUtils.formatEditableDecimal(it.dutyTaxPercent, true) } ?: "") }
    val initialSlabs = remember(editing) {
        if (editing != null && editing.tariffSlabs.isNotEmpty()) editing.tariffSlabs
        else listOf(
            TariffSlab(uptoUnits = 100.0, ratePerUnit = 3.5),
            TariffSlab(uptoUnits = 250.0, ratePerUnit = 5.5),
            TariffSlab(uptoUnits = null, ratePerUnit = 7.5)
        )
    }
    var slab1UptoStr by remember { mutableStateOf(initialSlabs.getOrNull(0)?.uptoUnits?.let { MoneyAndDateUtils.formatEditableDecimal(it) } ?: "100") }
    var slab1RateStr by remember { mutableStateOf(initialSlabs.getOrNull(0)?.ratePerUnit?.let { MoneyAndDateUtils.formatEditableDecimal(it) } ?: "3.5") }
    var slab2UptoStr by remember { mutableStateOf(initialSlabs.getOrNull(1)?.uptoUnits?.let { MoneyAndDateUtils.formatEditableDecimal(it) } ?: "250") }
    var slab2RateStr by remember { mutableStateOf(initialSlabs.getOrNull(1)?.ratePerUnit?.let { MoneyAndDateUtils.formatEditableDecimal(it) } ?: "5.5") }
    var slab3RateStr by remember { mutableStateOf(initialSlabs.getOrNull(2)?.ratePerUnit?.let { MoneyAndDateUtils.formatEditableDecimal(it) } ?: "7.5") }

    var reminderEnabled by remember { mutableStateOf(editing?.reminderEnabled ?: false) }
    var reminderDayStr by remember { mutableStateOf((editing?.reminderDayOfMonth ?: 1).toString()) }
    var notes by remember { mutableStateOf(editing?.notes ?: "") }
    var photoUri by remember { mutableStateOf<Uri?>(null) }
    var ocrCandidates by remember { mutableStateOf<List<Double>>(emptyList()) }
    var isScanningOcr by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) photoUri = uri
    }
    val ocrPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            photoUri = uri
            scope.launch {
                isScanningOcr = true
                val found = withContext(Dispatchers.IO) {
                    val temp = ImageCompressorUtil.compressAndSaveImageUri(
                        context = context,
                        sourceUri = uri,
                        module = "utility_meters",
                        targetBaseName = "meter_ocr_tmp"
                    )
                    if (temp != null) {
                        val res = MeterOcrHelper.extractReadingCandidates(temp.file)
                        ImageCompressorUtil.deleteAttachmentFile(context, "utility_meters", temp.fileName)
                        res.candidates
                    } else emptyList()
                }
                ocrCandidates = found
                isScanningOcr = false
            }
        }
    }

    val validationErrText = stringResource(R.string.meter_validation_curr_lt_prev)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (editing == null) stringResource(R.string.meter_add_reading) else stringResource(R.string.meter_edit_reading)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    METER_TYPES.forEach { t ->
                        FilterChip(
                            selected = meterType == t,
                            onClick = { meterType = t },
                            label = { Text(t) }
                        )
                    }
                }
                OutlinedTextField(
                    value = meterName,
                    onValueChange = { meterName = it },
                    label = { Text(stringResource(R.string.meter_field_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = readingDate,
                    onValueChange = { readingDate = it },
                    label = { Text(stringResource(R.string.meter_field_date)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (meterType == "Solar") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = prevImportStr,
                            onValueChange = { prevImportStr = MoneyAndDateUtils.sanitizeDecimalInput(it, 2) },
                            label = { Text(stringResource(R.string.meter_solar_prev_import)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = importStr,
                            onValueChange = { importStr = MoneyAndDateUtils.sanitizeDecimalInput(it, 2) },
                            label = { Text(stringResource(R.string.meter_solar_import)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = prevExportStr,
                            onValueChange = { prevExportStr = MoneyAndDateUtils.sanitizeDecimalInput(it, 2) },
                            label = { Text(stringResource(R.string.meter_solar_prev_export)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = exportStr,
                            onValueChange = { exportStr = MoneyAndDateUtils.sanitizeDecimalInput(it, 2) },
                            label = { Text(stringResource(R.string.meter_solar_export)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = solarGenStr,
                        onValueChange = { solarGenStr = MoneyAndDateUtils.sanitizeDecimalInput(it, 2) },
                        label = { Text(stringResource(R.string.meter_solar_generation)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = exportRateStr,
                        onValueChange = { exportRateStr = MoneyAndDateUtils.sanitizeDecimalInput(it, 2) },
                        label = { Text(stringResource(R.string.meter_solar_credit_rate)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = carryForwardUnitsStr,
                        onValueChange = { carryForwardUnitsStr = MoneyAndDateUtils.sanitizeDecimalInput(it, 2) },
                        label = { Text(stringResource(R.string.meter_solar_carry_input)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = prevStr,
                            onValueChange = { prevStr = MoneyAndDateUtils.sanitizeDecimalInput(it, 2) },
                            label = { Text(stringResource(R.string.meter_field_prev)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = currStr,
                            onValueChange = { currStr = MoneyAndDateUtils.sanitizeDecimalInput(it, 2) },
                            label = { Text(stringResource(R.string.meter_field_curr)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = rateStr,
                        onValueChange = { rateStr = MoneyAndDateUtils.sanitizeDecimalInput(it, 2) },
                        label = { Text(stringResource(R.string.meter_field_rate)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = fixedStr,
                        onValueChange = { fixedStr = MoneyAndDateUtils.sanitizeDecimalInput(it, 2) },
                        label = { Text(stringResource(R.string.meter_field_fixed)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = actualBillStr,
                    onValueChange = { actualBillStr = MoneyAndDateUtils.sanitizeDecimalInput(it, 2) },
                    label = { Text(stringResource(R.string.meter_field_actual_bill)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(stringResource(R.string.meter_field_notes)) },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.meter_monthly_reminder), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Switch(checked = reminderEnabled, onCheckedChange = { reminderEnabled = it })
                }
                if (reminderEnabled) {
                    OutlinedTextField(
                        value = reminderDayStr,
                        onValueChange = { reminderDayStr = it.filter(Char::isDigit).take(2) },
                        label = { Text(stringResource(R.string.meter_reminder_day)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.meter_slab_toggle), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Switch(
                        checked = useSlabTariff,
                        onCheckedChange = { useSlabTariff = it },
                        modifier = Modifier.testTag("meter_slab_switch")
                    )
                }
                if (useSlabTariff) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = slab1UptoStr,
                            onValueChange = { slab1UptoStr = MoneyAndDateUtils.sanitizeDecimalInput(it, 1) },
                            label = { Text(stringResource(R.string.meter_slab1_upto)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = slab1RateStr,
                            onValueChange = { slab1RateStr = MoneyAndDateUtils.sanitizeDecimalInput(it, 2) },
                            label = { Text(stringResource(R.string.meter_slab_rate)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = slab2UptoStr,
                            onValueChange = { slab2UptoStr = MoneyAndDateUtils.sanitizeDecimalInput(it, 1) },
                            label = { Text(stringResource(R.string.meter_slab2_upto)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = slab2RateStr,
                            onValueChange = { slab2RateStr = MoneyAndDateUtils.sanitizeDecimalInput(it, 2) },
                            label = { Text(stringResource(R.string.meter_slab_rate)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = slab3RateStr,
                            onValueChange = { slab3RateStr = MoneyAndDateUtils.sanitizeDecimalInput(it, 2) },
                            label = { Text(stringResource(R.string.meter_slab3_rate)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = dutyTaxStr,
                            onValueChange = { dutyTaxStr = MoneyAndDateUtils.sanitizeDecimalInput(it, 2) },
                            label = { Text(stringResource(R.string.meter_duty_pct)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { ocrPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        enabled = !isScanningOcr,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("meter_scan_ocr_btn")
                    ) {
                        if (isScanningOcr) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.DocumentScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.meter_scan_btn), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (photoUri != null || !editing?.localImageFileName.isNullOrBlank()) stringResource(R.string.meter_photo_attached) else stringResource(R.string.meter_attach_photo), fontSize = 11.sp, maxLines = 1)
                    }
                }
                if (ocrCandidates.isNotEmpty()) {
                    Text(stringResource(R.string.meter_ocr_pick_hint), fontSize = 10.sp, color = Color(0xFF059669), fontWeight = FontWeight.SemiBold)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ocrCandidates.forEach { cand ->
                            val label = MoneyAndDateUtils.formatEditableDecimal(cand)
                            AssistChip(
                                onClick = {
                                    if (meterType == "Solar") importStr = label else currStr = label
                                },
                                label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                            )
                        }
                    }
                }

                errorMsg?.let {
                    Text(it, color = Color(0xFFEF4444), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val prev = prevStr.toDoubleOrNull() ?: 0.0
                    val curr = currStr.toDoubleOrNull() ?: 0.0
                    val pImp = prevImportStr.toDoubleOrNull() ?: 0.0
                    val imp = importStr.toDoubleOrNull() ?: 0.0
                    val pExp = prevExportStr.toDoubleOrNull() ?: 0.0
                    val exp = exportStr.toDoubleOrNull() ?: 0.0

                    if (meterType == "Solar") {
                        if (imp < pImp || exp < pExp) {
                            errorMsg = validationErrText
                            return@Button
                        }
                    } else {
                        if (curr < prev) {
                            errorMsg = validationErrText
                            return@Button
                        }
                    }

                    onSave(
                        UtilityMeterReading(
                            id = editing?.id ?: "meter_${UUID.randomUUID().toString().take(8)}",
                            meterName = meterName.trim().ifBlank { "Home Main" },
                            meterType = meterType,
                            readingDate = readingDate.trim().ifBlank { today },
                            previousReading = prev,
                            currentReading = curr,
                            unitRate = rateStr.toDoubleOrNull() ?: 0.0,
                            fixedCharge = fixedStr.toDoubleOrNull() ?: 0.0,
                            actualBillAmount = actualBillStr.toDoubleOrNull() ?: 0.0,
                            unitsConsumed = (curr - prev).coerceAtLeast(0.0),
                            solarPrevImportReading = pImp,
                            solarImportReading = imp,
                            solarPrevExportReading = pExp,
                            solarExportReading = exp,
                            solarTotalGeneration = solarGenStr.toDoubleOrNull() ?: 0.0,
                            solarExportCreditRate = exportRateStr.toDoubleOrNull() ?: 0.0,
                            carryForwardCreditUnits = carryForwardUnitsStr.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
                            useSlabTariff = useSlabTariff,
                            tariffSlabs = if (useSlabTariff) {
                                listOfNotNull(
                                    slab1RateStr.toDoubleOrNull()?.let { TariffSlab(slab1UptoStr.toDoubleOrNull() ?: 100.0, it) },
                                    slab2RateStr.toDoubleOrNull()?.let { TariffSlab(slab2UptoStr.toDoubleOrNull() ?: 250.0, it) },
                                    slab3RateStr.toDoubleOrNull()?.let { TariffSlab(null, it) }
                                )
                            } else emptyList(),
                            dutyTaxPercent = dutyTaxStr.toDoubleOrNull()?.coerceIn(0.0, 100.0) ?: 0.0,
                            reminderEnabled = reminderEnabled,
                            reminderDayOfMonth = (reminderDayStr.toIntOrNull() ?: 1).coerceIn(1, 28),
                            notes = notes.trim(),
                            localImageFileName = editing?.localImageFileName ?: "",
                            cloudUrl = editing?.cloudUrl ?: "",
                            timestamp = editing?.timestamp ?: System.currentTimeMillis()
                        ),
                        photoUri
                    )
                },
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.cal_cancel))
            }
        }
    )
}
