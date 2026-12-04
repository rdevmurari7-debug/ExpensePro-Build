package com.rahuldevmurari.expensepro.ui.screens

import android.app.DatePickerDialog
import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.rahuldevmurari.expensepro.R
import com.rahuldevmurari.expensepro.data.model.WarrantyItem
import com.rahuldevmurari.expensepro.ui.components.formatInr
import com.rahuldevmurari.expensepro.util.WarrantyVaultHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Calendar
import java.util.Locale

@Composable
internal fun AddEditWarrantyDialog(
    editingItem: WarrantyItem?,
    onDismiss: () -> Unit,
    onSave: (WarrantyItem) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val itemId = remember(editingItem?.id) {
        editingItem?.id ?: "war_${System.currentTimeMillis()}"
    }

    var productName by remember(editingItem) { mutableStateOf(editingItem?.productName ?: "") }
    var category by remember(editingItem) { mutableStateOf(editingItem?.category ?: WarrantyVaultHelper.CATEGORY_ELECTRONICS) }
    var brandOrStore by remember(editingItem) { mutableStateOf(editingItem?.brandOrStore ?: "") }
    var purchaseDate by remember(editingItem) { mutableStateOf(editingItem?.purchaseDate?.ifBlank { null } ?: WarrantyVaultHelper.todayIsoDate()) }
    var purchasePriceText by remember(editingItem) {
        mutableStateOf(
            if (editingItem != null && editingItem.purchasePrice > 0.0) {
                if (editingItem.purchasePrice % 1.0 == 0.0) editingItem.purchasePrice.toLong().toString()
                else editingItem.purchasePrice.toString()
            } else ""
        )
    }
    var durationKey by remember(editingItem) { mutableStateOf(editingItem?.warrantyDuration ?: WarrantyVaultHelper.DURATION_1Y) }
    var expiryDate by remember(editingItem) {
        mutableStateOf(
            editingItem?.expiryDate?.ifBlank { null }
                ?: WarrantyVaultHelper.calculateExpiryDate(WarrantyVaultHelper.todayIsoDate(), WarrantyVaultHelper.DURATION_1Y)
        )
    }
    var serialNumber by remember(editingItem) { mutableStateOf(editingItem?.serialNumber ?: "") }
    var notes by remember(editingItem) { mutableStateOf(editingItem?.notes ?: "") }
    var attachedFileName by remember(editingItem) { mutableStateOf(editingItem?.localImageFileName ?: "") }
    var previewVersion by remember { mutableIntStateOf(0) }
    var isProcessingPhoto by remember { mutableStateOf(false) }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }

    // Zero-permission Android Photo Picker for Gallery
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            isProcessingPhoto = true
            scope.launch {
                val targetName = "${itemId}_${System.currentTimeMillis()}.jpg"
                val saved = withContext(Dispatchers.IO) {
                    WarrantyVaultHelper.saveCompressedBillFromUri(context, uri, targetName)
                }
                isProcessingPhoto = false
                if (saved != null) {
                    if (attachedFileName.isNotBlank() && attachedFileName != editingItem?.localImageFileName) {
                        WarrantyVaultHelper.deleteBillImage(context, attachedFileName)
                    }
                    attachedFileName = saved
                    previewVersion++
                } else {
                    Toast.makeText(context, context.getString(R.string.warranty_photo_save_failed), Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    // Zero-permission System Camera Capture via FileProvider
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val tempFile = pendingCameraFile
        pendingCameraFile = null
        if (success && tempFile != null) {
            isProcessingPhoto = true
            scope.launch {
                val targetName = "${itemId}_${System.currentTimeMillis()}.jpg"
                val saved = withContext(Dispatchers.IO) {
                    WarrantyVaultHelper.saveCompressedBillFromFile(context, tempFile, targetName)
                }
                isProcessingPhoto = false
                if (saved != null) {
                    if (attachedFileName.isNotBlank() && attachedFileName != editingItem?.localImageFileName) {
                        WarrantyVaultHelper.deleteBillImage(context, attachedFileName)
                    }
                    attachedFileName = saved
                    previewVersion++
                } else {
                    Toast.makeText(context, context.getString(R.string.warranty_photo_save_failed), Toast.LENGTH_SHORT).show()
                }
            }
        } else {
            try { tempFile?.delete() } catch (_: Exception) {}
        }
    }

    fun showIsoDatePicker(currentIso: String, onPicked: (String) -> Unit) {
        val cal = WarrantyVaultHelper.parseIsoToCalendar(currentIso) ?: Calendar.getInstance()
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                val formatted = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, dayOfMonth)
                onPicked(formatted)
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    Dialog(
        onDismissRequest = { if (!isProcessingPhoto) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 760.dp)
                .padding(vertical = 12.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (editingItem == null) {
                            stringResource(R.string.warranty_add_dialog_title)
                        } else {
                            stringResource(R.string.warranty_edit_dialog_title)
                        },
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = { if (!isProcessingPhoto) onDismiss() }) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.action_close),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Product Name
                    OutlinedTextField(
                        value = productName,
                        onValueChange = { productName = it },
                        label = { Text(stringResource(R.string.warranty_field_product)) },
                        placeholder = { Text(stringResource(R.string.warranty_field_product_hint)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("warranty_input_product_name")
                    )

                    // Category Selector Chips
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = stringResource(R.string.warranty_field_category),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            WarrantyVaultHelper.allCategories.forEach { cat ->
                                val selected = category == cat
                                FilterChip(
                                    selected = selected,
                                    onClick = { category = cat },
                                    label = { Text(localizedWarrantyCategory(cat), fontSize = 12.sp) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = warrantyCategoryIcon(cat),
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                )
                            }
                        }
                    }

                    // Brand / Store Name
                    OutlinedTextField(
                        value = brandOrStore,
                        onValueChange = { brandOrStore = it },
                        label = { Text(stringResource(R.string.warranty_field_brand)) },
                        placeholder = { Text(stringResource(R.string.warranty_field_brand_hint)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("warranty_input_brand")
                    )

                    // Purchase Date & Price Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                showIsoDatePicker(purchaseDate) { picked ->
                                    purchaseDate = picked
                                    if (durationKey != WarrantyVaultHelper.DURATION_CUSTOM) {
                                        expiryDate = WarrantyVaultHelper.calculateExpiryDate(picked, durationKey)
                                    }
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 56.dp)
                                .testTag("warranty_pick_purchase_date")
                        ) {
                            Column(horizontalAlignment = Alignment.Start, modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = stringResource(R.string.warranty_field_purchase_date),
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = WarrantyVaultHelper.formatDisplayDate(purchaseDate),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                            }
                        }

                        OutlinedTextField(
                            value = purchasePriceText,
                            onValueChange = { raw ->
                                purchasePriceText = com.rahuldevmurari.expensepro.util.MoneyAndDateUtils.sanitizeDecimalInput(raw)
                            },
                            label = { Text(stringResource(R.string.warranty_field_price), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            keyboardOptions = KeyboardOptions(
                                capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                                autoCorrectEnabled = false,
                                keyboardType = KeyboardType.Decimal,
                                imeAction = androidx.compose.ui.text.input.ImeAction.Done
                            ),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("warranty_input_price")
                        )
                    }

                    // Warranty Duration Selector
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = stringResource(R.string.warranty_field_duration),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            WarrantyVaultHelper.allDurations.forEach { dur ->
                                val selected = durationKey == dur
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        durationKey = dur
                                        if (dur != WarrantyVaultHelper.DURATION_CUSTOM) {
                                            expiryDate = WarrantyVaultHelper.calculateExpiryDate(purchaseDate, dur)
                                        }
                                    },
                                    label = { Text(localizedWarrantyDuration(dur), fontSize = 12.sp) },
                                    modifier = Modifier.testTag("warranty_dur_chip_$dur")
                                )
                            }
                        }
                    }

                    // Calculated / Custom Expiry Date Selector
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Color(0xFF2563EB).copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                showIsoDatePicker(expiryDate) { picked ->
                                    durationKey = WarrantyVaultHelper.DURATION_CUSTOM
                                    expiryDate = picked
                                }
                            }
                            .testTag("warranty_pick_expiry_date")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = stringResource(R.string.warranty_field_expiry_date),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp
                                )
                                Text(
                                    text = WarrantyVaultHelper.formatDisplayDate(expiryDate),
                                    color = Color(0xFF2563EB),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Icon(
                                imageVector = Icons.Default.CalendarMonth,
                                contentDescription = stringResource(R.string.warranty_field_expiry_date),
                                tint = Color(0xFF2563EB)
                            )
                        }
                    }

                    // Bill Photo Attachment (Gallery Photo Picker + Camera via FileProvider)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.warranty_field_bill_photo),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                enabled = !isProcessingPhoto,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("warranty_btn_gallery")
                            ) {
                                Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.warranty_pick_gallery), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                            OutlinedButton(
                                onClick = {
                                    try {
                                        val tmp = WarrantyVaultHelper.createTempCameraCaptureFile(context)
                                        val uri = WarrantyVaultHelper.getFileProviderUri(context, tmp)
                                        pendingCameraFile = tmp
                                        cameraLauncher.launch(uri)
                                    } catch (_: Throwable) {
                                        pendingCameraFile = null
                                        Toast.makeText(
                                            context,
                                            context.getString(R.string.warranty_camera_unavailable),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                },
                                enabled = !isProcessingPhoto,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("warranty_btn_camera")
                            ) {
                                Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.warranty_capture_camera), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }

                        if (isProcessingPhoto) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }

                        val previewFile = remember(attachedFileName, previewVersion) {
                            WarrantyVaultHelper.getBillImageFile(context, attachedFileName)
                        }
                        if (previewFile != null) {
                            Surface(
                                color = Color(0xFF10B981).copy(alpha = 0.1f),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.4f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    WarrantyBillThumbnail(
                                        billFile = previewFile,
                                        category = category,
                                        accentColor = Color(0xFF10B981),
                                        imageVersion = previewVersion,
                                        modifier = Modifier
                                            .size(52.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                    )
                                    Text(
                                        text = stringResource(R.string.warranty_photo_attached),
                                        color = Color(0xFF10B981),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(
                                        onClick = {
                                            if (attachedFileName != editingItem?.localImageFileName) {
                                                WarrantyVaultHelper.deleteBillImage(context, attachedFileName)
                                            }
                                            attachedFileName = ""
                                            previewVersion++
                                        }
                                    ) {
                                        Text(
                                            text = stringResource(R.string.warranty_remove_photo),
                                            color = Color(0xFFEF4444),
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Serial / Invoice Number (Optional)
                    OutlinedTextField(
                        value = serialNumber,
                        onValueChange = { serialNumber = it },
                        label = { Text(stringResource(R.string.warranty_field_serial)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("warranty_input_serial")
                    )

                    // Notes (Optional)
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text(stringResource(R.string.warranty_field_notes)) },
                        minLines = 2,
                        maxLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("warranty_input_notes")
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { if (!isProcessingPhoto) onDismiss() },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text(stringResource(R.string.action_cancel))
                    }
                    Button(
                        onClick = {
                            if (productName.isBlank()) return@Button
                            // If editing and replaced/removed an older local file, clean it up now
                            val oldFileName = editingItem?.localImageFileName.orEmpty()
                            if (oldFileName.isNotBlank() && oldFileName != attachedFileName) {
                                WarrantyVaultHelper.deleteBillImage(context, oldFileName)
                            }
                            val preservedCloudUrl = if (attachedFileName == editingItem?.localImageFileName) {
                                editingItem?.cloudUrl.orEmpty()
                            } else ""
                            val savedItem = WarrantyItem(
                                id = itemId,
                                productName = productName.trim(),
                                category = category,
                                brandOrStore = brandOrStore.trim(),
                                purchaseDate = purchaseDate,
                                purchasePrice = purchasePriceText.toDoubleOrNull() ?: 0.0,
                                warrantyDuration = durationKey,
                                expiryDate = expiryDate,
                                serialNumber = serialNumber.trim(),
                                notes = notes.trim(),
                                localImageFileName = attachedFileName,
                                timestamp = editingItem?.timestamp ?: System.currentTimeMillis(),
                                cloudUrl = preservedCloudUrl
                            )
                            onSave(savedItem)
                        },
                        enabled = productName.isNotBlank() && !isProcessingPhoto,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("warranty_save_button")
                    ) {
                        Text(
                            text = stringResource(R.string.action_save),
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun WarrantyDetailDialog(
    item: WarrantyItem,
    imageVersion: Int,
    onDismiss: () -> Unit,
    onViewPhotoFullScreen: () -> Unit,
    onShareBill: () -> Unit,
    onExtendClick: () -> Unit,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val context = LocalContext.current
    val status = remember(item.expiryDate) { WarrantyVaultHelper.getStatus(item.expiryDate) }
    val days = remember(item.expiryDate) { WarrantyVaultHelper.daysUntilExpiry(item.expiryDate) }
    val statusColor = warrantyStatusColor(status)
    val billFile = remember(item.localImageFileName, imageVersion) {
        WarrantyVaultHelper.getBillImageFile(context, item.localImageFileName)
    }

    var previewBitmap by remember(billFile?.absolutePath, imageVersion) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(billFile?.absolutePath, imageVersion) {
        previewBitmap = if (billFile != null && billFile.exists()) {
            withContext(Dispatchers.IO) {
                WarrantyVaultHelper.decodeScaledBitmap(billFile, 900)
            }
        } else null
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
                .heightIn(max = 760.dp)
                .padding(vertical = 12.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = item.productName,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            Surface(
                                color = statusColor.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = localizedWarrantyStatusLabel(status),
                                    color = statusColor,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                            Text(
                                text = localizedDaysBadge(days),
                                color = statusColor,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.action_close),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Bill Photo Preview Box (Local or Cloud Synced; Tap for Full-Screen Zoom)
                    val bmp = previewBitmap
                    if (bmp != null || item.cloudUrl.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(210.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color.Black.copy(alpha = 0.08f))
                                .clickable { if (bmp != null) onViewPhotoFullScreen() }
                                .testTag("warranty_detail_bill_photo")
                        ) {
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = stringResource(R.string.warranty_field_bill_photo),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                AsyncImage(
                                    model = item.cloudUrl,
                                    contentDescription = stringResource(R.string.warranty_field_bill_photo),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Surface(
                                color = Color.Black.copy(alpha = 0.6f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        if (bmp != null) Icons.Default.ZoomIn else Icons.Default.CloudDone,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = if (bmp != null) stringResource(R.string.warranty_detail_bill_tap_zoom) else "Cloud Synced",
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    } else {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ReceiptLong,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = if (item.localImageFileName.isNotBlank()) {
                                        stringResource(R.string.warranty_photo_missing_device)
                                    } else {
                                        stringResource(R.string.warranty_detail_no_photo)
                                    },
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }

                    // Metadata Details Card
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            WarrantyDetailRow(stringResource(R.string.warranty_field_category), localizedWarrantyCategory(item.category))
                            if (item.brandOrStore.isNotBlank()) {
                                WarrantyDetailRow(stringResource(R.string.warranty_field_brand), item.brandOrStore)
                            }
                            WarrantyDetailRow(
                                stringResource(R.string.warranty_field_purchase_date),
                                WarrantyVaultHelper.formatDisplayDate(item.purchaseDate)
                            )
                            if (item.purchasePrice > 0.0) {
                                WarrantyDetailRow(stringResource(R.string.warranty_field_price), formatInr(item.purchasePrice))
                            }
                            WarrantyDetailRow(
                                stringResource(R.string.warranty_field_duration),
                                localizedWarrantyDuration(item.warrantyDuration)
                            )
                            WarrantyDetailRow(
                                stringResource(R.string.warranty_field_expiry_date),
                                WarrantyVaultHelper.formatDisplayDate(item.expiryDate),
                                valueColor = statusColor
                            )
                            if (item.serialNumber.isNotBlank()) {
                                WarrantyDetailRow(stringResource(R.string.warranty_field_serial), item.serialNumber)
                            }
                            if (item.notes.isNotBlank()) {
                                WarrantyDetailRow(stringResource(R.string.warranty_field_notes), item.notes)
                            }
                        }
                    }

                    // Reminder info chip
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.NotificationsActive,
                            contentDescription = null,
                            tint = Color(0xFF0EA5E9),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(R.string.warranty_detail_reminders_note),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Primary Actions Row: Share Bill + Extend Warranty
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onShareBill,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("warranty_detail_share_btn")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.warranty_action_share_bill), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onExtendClick,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Color(0xFF10B981)),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("warranty_detail_extend_btn")
                    ) {
                        Icon(Icons.Default.Update, contentDescription = null, tint = Color(0xFF10B981), modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.warranty_action_extend), color = Color(0xFF10B981), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Secondary Actions Row: Edit + Delete
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onEditClick,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                            .testTag("warranty_detail_edit_btn")
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.warranty_action_edit), fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = onDeleteClick,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.6f)),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                            .testTag("warranty_detail_delete_btn")
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, tint = Color(0xFFEF4444), modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.warranty_action_delete), color = Color(0xFFEF4444), fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun WarrantyDetailRow(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp,
            modifier = Modifier.weight(0.42f)
        )
        Text(
            text = value,
            color = valueColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(0.58f)
        )
    }
}

@Composable
internal fun ExtendWarrantyDialog(
    item: WarrantyItem,
    onDismiss: () -> Unit,
    onConfirmExtend: (String) -> Unit
) {
    val context = LocalContext.current
    var proposedExpiry by remember(item) {
        mutableStateOf(WarrantyVaultHelper.extendExpiryDate(item.expiryDate, 12))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Update, contentDescription = null, tint = Color(0xFF10B981))
                Text(stringResource(R.string.warranty_extend_dialog_title), fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(
                        R.string.warranty_extend_current_expiry,
                        WarrantyVaultHelper.formatDisplayDate(item.expiryDate)
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val quickOptions = listOf(
                        6 to stringResource(R.string.warranty_extend_plus_6m),
                        12 to stringResource(R.string.warranty_extend_plus_1y),
                        24 to stringResource(R.string.warranty_extend_plus_2y)
                    )
                    quickOptions.forEach { (months, label) ->
                        val targetDate = WarrantyVaultHelper.extendExpiryDate(item.expiryDate, months)
                        val isSelected = proposedExpiry == targetDate
                        FilterChip(
                            selected = isSelected,
                            onClick = { proposedExpiry = targetDate },
                            label = { Text(label, fontSize = 11.sp) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                OutlinedButton(
                    onClick = {
                        val cal = WarrantyVaultHelper.parseIsoToCalendar(proposedExpiry) ?: Calendar.getInstance()
                        DatePickerDialog(
                            context,
                            { _, y, m, d ->
                                proposedExpiry = String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d)
                            },
                            cal.get(Calendar.YEAR),
                            cal.get(Calendar.MONTH),
                            cal.get(Calendar.DAY_OF_MONTH)
                        ).show()
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.warranty_extend_pick_custom), fontSize = 12.sp)
                }
                Text(
                    text = stringResource(
                        R.string.warranty_extend_new_expiry,
                        WarrantyVaultHelper.formatDisplayDate(proposedExpiry)
                    ),
                    color = Color(0xFF10B981),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmExtend(proposedExpiry) },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                modifier = Modifier.testTag("warranty_extend_confirm_btn")
            ) {
                Text(stringResource(R.string.warranty_extend_confirm), color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    )
}

@Composable
internal fun FullScreenBillPhotoViewerDialog(
    item: WarrantyItem,
    billFile: File,
    onShareBill: () -> Unit,
    onDismiss: () -> Unit
) {
    var fullBitmap by remember(billFile.absolutePath) { mutableStateOf<Bitmap?>(null) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    LaunchedEffect(billFile.absolutePath) {
        fullBitmap = withContext(Dispatchers.IO) {
            WarrantyVaultHelper.decodeScaledBitmap(billFile, 1800)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .statusBarsPadding()
                .navigationBarsPadding()
                .testTag("warranty_fullscreen_viewer")
        ) {
            val bmp = fullBitmap
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = item.productName,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onDoubleTap = {
                                    if (scale > 1.2f) {
                                        scale = 1f
                                        offset = Offset.Zero
                                    } else {
                                        scale = 2.5f
                                    }
                                }
                            )
                        }
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val nextScale = (scale * zoom).coerceIn(1f, 5f)
                                scale = nextScale
                                offset = if (nextScale > 1.01f) {
                                    Offset(
                                        x = (offset.x + pan.x).coerceIn(-1200f, 1200f),
                                        y = (offset.y + pan.y).coerceIn(-1600f, 1600f)
                                    )
                                } else {
                                    Offset.Zero
                                }
                            }
                        }
                        .graphicsLayer(
                            scaleX = scale,
                            scaleY = scale,
                            translationX = offset.x,
                            translationY = offset.y
                        )
                )
            } else {
                CircularProgressIndicator(
                    color = Color.White,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            // Top overlay bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.action_close),
                            tint = Color.White
                        )
                    }
                    Column {
                        Text(
                            text = item.productName,
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.warranty_viewer_zoom_hint),
                            color = Color.White.copy(alpha = 0.75f),
                            fontSize = 11.sp
                        )
                    }
                }

                Button(
                    onClick = onShareBill,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .heightIn(min = 44.dp)
                        .testTag("warranty_viewer_share_btn")
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.warranty_action_share_bill), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
