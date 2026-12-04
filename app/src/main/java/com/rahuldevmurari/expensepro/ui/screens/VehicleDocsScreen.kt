package com.rahuldevmurari.expensepro.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.rahuldevmurari.expensepro.R
import com.rahuldevmurari.expensepro.data.model.VehicleDocument
import com.rahuldevmurari.expensepro.ui.viewmodel.ExpenseViewModel
import com.rahuldevmurari.expensepro.util.DocumentOcrHelper
import com.rahuldevmurari.expensepro.util.ExpiryBadgeStatus
import com.rahuldevmurari.expensepro.util.ImageCompressorUtil
import com.rahuldevmurari.expensepro.util.OfflineMediaSyncWorker
import com.rahuldevmurari.expensepro.util.SmartFoldersHelper
import com.rahuldevmurari.expensepro.util.WarrantyVaultHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

@Composable
fun VehicleDocsScreen(viewModel: ExpenseViewModel) {
    var addDialogTrigger by remember { mutableIntStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("vehicle_docs_screen")
    ) {
        // Standalone Header (back to Smart Folder)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f).padding(end = 8.dp)
            ) {
                IconButton(
                    onClick = { viewModel.navigateTo("smart_folder") },
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface)
                        .testTag("vehicle_docs_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.action_back),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Column {
                    Text(
                        text = stringResource(R.string.vdoc_title),
                        color = MaterialTheme.colorScheme.onBackground,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.vdoc_subtitle),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Button(
                onClick = { addDialogTrigger++ },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706)),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier.testTag("vehicle_docs_add_button")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.vdoc_add_btn), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        VehicleDocsListContent(
            viewModel = viewModel,
            externalAddTrigger = addDialogTrigger,
            modifier = Modifier.weight(1f)
        )
    }
}

/**
 * Reusable Vehicle & Document Expiry list & dialogs with Photo/PDF attachment + on-device ML Kit OCR auto-fill.
 * Used both inside standalone VehicleDocsScreen and as Tab 2 inside FuelMileageScreen.
 */
@Composable
fun VehicleDocsListContent(
    viewModel: ExpenseViewModel,
    externalAddTrigger: Int = 0,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val docs by viewModel.vehicleDocs.collectAsState()

    var selectedTypeFilter by remember { mutableStateOf("ALL") }
    var showAddEditDialog by remember { mutableStateOf(false) }
    var editingDoc by remember { mutableStateOf<VehicleDocument?>(null) }
    var renewingDoc by remember { mutableStateOf<VehicleDocument?>(null) }
    var deletingDoc by remember { mutableStateOf<VehicleDocument?>(null) }
    var viewingAttachmentDoc by remember { mutableStateOf<VehicleDocument?>(null) }

    LaunchedEffect(externalAddTrigger) {
        if (externalAddTrigger > 0) {
            editingDoc = null
            showAddEditDialog = true
        }
    }

    val safeCount = remember(docs) {
        docs.count { SmartFoldersHelper.getExpiryBadgeStatus(it.expiryDate, 30L) == ExpiryBadgeStatus.SAFE }
    }
    val expiringCount = remember(docs) {
        docs.count { SmartFoldersHelper.getExpiryBadgeStatus(it.expiryDate, 30L) == ExpiryBadgeStatus.EXPIRING_SOON }
    }
    val expiredCount = remember(docs) {
        docs.count { SmartFoldersHelper.getExpiryBadgeStatus(it.expiryDate, 30L) == ExpiryBadgeStatus.EXPIRED }
    }

    val filteredDocs = remember(docs, selectedTypeFilter) {
        val base = if (selectedTypeFilter == "ALL") docs else docs.filter { it.docType == selectedTypeFilter }
        base.sortedWith(
            compareBy<VehicleDocument> {
                when (SmartFoldersHelper.getExpiryBadgeStatus(it.expiryDate, 30L)) {
                    ExpiryBadgeStatus.EXPIRED -> 0
                    ExpiryBadgeStatus.EXPIRING_SOON -> 1
                    ExpiryBadgeStatus.SAFE -> 2
                }
            }.thenBy { WarrantyVaultHelper.daysUntilExpiry(it.expiryDate) }
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 28.dp)
    ) {
        // Status Summary Row
        item(key = "vdoc_summary") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VehicleStatusSummaryPill(
                    label = stringResource(R.string.vdoc_status_safe),
                    count = safeCount,
                    accent = Color(0xFF059669),
                    modifier = Modifier.weight(1f)
                )
                VehicleStatusSummaryPill(
                    label = stringResource(R.string.vdoc_status_expiring),
                    count = expiringCount,
                    accent = Color(0xFFD97706),
                    modifier = Modifier.weight(1f)
                )
                VehicleStatusSummaryPill(
                    label = stringResource(R.string.vdoc_status_expired),
                    count = expiredCount,
                    accent = Color(0xFFDC2626),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Document Type Filter Chips
        item(key = "vdoc_filters") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedTypeFilter == "ALL",
                    onClick = { selectedTypeFilter = "ALL" },
                    label = { Text(stringResource(R.string.vdoc_type_all), fontSize = 12.sp) }
                )
                SmartFoldersHelper.allVehicleDocTypes.forEach { t ->
                    FilterChip(
                        selected = selectedTypeFilter == t,
                        onClick = { selectedTypeFilter = t },
                        label = { Text(localizedVehicleDocType(t), fontSize = 12.sp) }
                    )
                }
            }
        }

        if (filteredDocs.isEmpty()) {
            item(key = "vdoc_empty") {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.DirectionsCar,
                            contentDescription = null,
                            tint = Color(0xFFD97706),
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = stringResource(R.string.vdoc_empty_title),
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = stringResource(R.string.vdoc_empty_subtitle),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            items(filteredDocs, key = { it.id }) { doc ->
                VehicleDocCard(
                    doc = doc,
                    onMarkRenewed = { renewingDoc = doc },
                    onEdit = {
                        editingDoc = doc
                        showAddEditDialog = true
                    },
                    onDelete = { deletingDoc = doc },
                    onOpenAttachment = {
                        val isPdf = doc.mimeType.equals("application/pdf", ignoreCase = true) ||
                            doc.localFileName.endsWith(".pdf", ignoreCase = true)
                        val localFile = ImageCompressorUtil.getAttachmentFile(
                            context,
                            OfflineMediaSyncWorker.MODULE_VEHICLE_DOCS,
                            doc.localFileName
                        )
                        if (isPdf) {
                            if (localFile != null && localFile.exists()) {
                                openLocalPdfDocument(context, localFile)
                            } else if (doc.cloudUrl.isNotBlank()) {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, android.net.Uri.parse(doc.cloudUrl))
                                    )
                                }.onFailure {
                                    Toast.makeText(context, context.getString(R.string.vdoc_pdf_viewer_missing), Toast.LENGTH_SHORT).show()
                                }
                            } else {
                                Toast.makeText(context, context.getString(R.string.vdoc_attachment_missing), Toast.LENGTH_SHORT).show()
                            }
                        } else {
                            viewingAttachmentDoc = doc
                        }
                    }
                )
            }
        }
    }

    if (showAddEditDialog) {
        AddEditVehicleDocDialog(
            initialDoc = editingDoc,
            onDismiss = { showAddEditDialog = false },
            onSave = { saved ->
                viewModel.saveVehicleDoc(saved)
                showAddEditDialog = false
                Toast.makeText(context, context.getString(R.string.vdoc_toast_saved), Toast.LENGTH_SHORT).show()
            }
        )
    }

    renewingDoc?.let { target ->
        RenewVehicleDocDialog(
            doc = target,
            onDismiss = { renewingDoc = null },
            onConfirm = { newExpiry ->
                viewModel.markVehicleDocRenewed(target, newExpiry)
                renewingDoc = null
                Toast.makeText(context, context.getString(R.string.vdoc_toast_renewed), Toast.LENGTH_SHORT).show()
            }
        )
    }

    viewingAttachmentDoc?.let { target ->
        VehicleDocImagePreviewDialog(
            doc = target,
            onDismiss = { viewingAttachmentDoc = null }
        )
    }

    deletingDoc?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingDoc = null },
            title = { Text(stringResource(R.string.vdoc_delete_title), fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.vdoc_delete_body, target.title)) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteVehicleDoc(target.id)
                        deletingDoc = null
                        Toast.makeText(context, context.getString(R.string.vdoc_toast_deleted), Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                ) {
                    Text(stringResource(R.string.sf_action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingDoc = null }) {
                    Text(stringResource(R.string.sf_action_cancel))
                }
            }
        )
    }
}

private fun openLocalPdfDocument(context: android.content.Context, pdfFile: File) {
    try {
        val uri = WarrantyVaultHelper.getFileProviderUri(context, pdfFile)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/pdf")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, context.getString(R.string.vdoc_view_pdf)))
    } catch (_: Throwable) {
        Toast.makeText(context, context.getString(R.string.vdoc_pdf_viewer_missing), Toast.LENGTH_SHORT).show()
    }
}

@Composable
private fun VehicleDocImagePreviewDialog(
    doc: VehicleDocument,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val localFile = remember(doc.localFileName) {
        ImageCompressorUtil.getAttachmentFile(
            context,
            OfflineMediaSyncWorker.MODULE_VEHICLE_DOCS,
            doc.localFileName
        )
    }
    val model: Any? = localFile ?: doc.cloudUrl.takeIf { it.isNotBlank() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = Color.Black.copy(alpha = 0.94f),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (model != null) {
                    AsyncImage(
                        model = model,
                        contentDescription = doc.title,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp)
                    )
                } else {
                    Text(
                        text = stringResource(R.string.vdoc_attachment_missing),
                        color = Color.White,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .background(Color.Black.copy(alpha = 0.65f))
                        .statusBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = doc.title,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close), tint = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun VehicleStatusSummaryPill(
    label: String,
    count: Int,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.3f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = count.toString(),
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
                color = accent
            )
            Text(
                text = label,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun VehicleDocCard(
    doc: VehicleDocument,
    onMarkRenewed: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onOpenAttachment: () -> Unit
) {
    val context = LocalContext.current
    val daysLeft = WarrantyVaultHelper.daysUntilExpiry(doc.expiryDate)
    val status = SmartFoldersHelper.getExpiryBadgeStatus(doc.expiryDate, 30L)
    val badgeColor = when (status) {
        ExpiryBadgeStatus.EXPIRED -> Color(0xFFDC2626)
        ExpiryBadgeStatus.EXPIRING_SOON -> Color(0xFFD97706)
        ExpiryBadgeStatus.SAFE -> Color(0xFF059669)
    }
    val statusLabel = when (status) {
        ExpiryBadgeStatus.EXPIRED -> stringResource(R.string.vdoc_status_expired)
        ExpiryBadgeStatus.EXPIRING_SOON -> stringResource(R.string.vdoc_status_expiring)
        ExpiryBadgeStatus.SAFE -> stringResource(R.string.vdoc_status_safe)
    }
    val daysText = when {
        daysLeft < 0L -> stringResource(R.string.vdoc_expired_days_ago, abs(daysLeft).toInt())
        daysLeft == 0L -> stringResource(R.string.vdoc_expires_today)
        else -> stringResource(R.string.vdoc_expires_in_days, daysLeft.toInt())
    }
    val hasAttachment = doc.localFileName.isNotBlank() || doc.cloudUrl.isNotBlank()
    val isPdf = doc.mimeType.equals("application/pdf", ignoreCase = true) ||
        doc.localFileName.endsWith(".pdf", ignoreCase = true)
    val localFile = remember(doc.localFileName) {
        ImageCompressorUtil.getAttachmentFile(
            context,
            OfflineMediaSyncWorker.MODULE_VEHICLE_DOCS,
            doc.localFileName
        )
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .testTag("vehicle_doc_card_${doc.id}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                        ) {
                            Text(
                                text = localizedVehicleDocType(doc.docType),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = badgeColor.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = statusLabel,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = badgeColor,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = doc.title,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (doc.vehicleOrDocNumber.isNotBlank()) {
                        Text(
                            text = "${stringResource(R.string.vdoc_label_number)}: ${doc.vehicleOrDocNumber}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (doc.providerOrGarage.isNotBlank()) {
                        Text(
                            text = "${stringResource(R.string.vdoc_label_provider)}: ${doc.providerOrGarage}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (hasAttachment && !isPdf) {
                        val thumbModel: Any? = localFile ?: doc.cloudUrl.takeIf { it.isNotBlank() }
                        if (thumbModel != null) {
                            AsyncImage(
                                model = thumbModel,
                                contentDescription = doc.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onOpenAttachment() }
                                    .testTag("vdoc_thumb_${doc.id}")
                            )
                            Spacer(Modifier.width(4.dp))
                        }
                    }
                    IconButton(onClick = onEdit, modifier = Modifier.size(36.dp)) {
                        Icon(
                            Icons.Default.Edit,
                            contentDescription = stringResource(R.string.sf_action_edit),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                        Icon(
                            Icons.Default.DeleteOutline,
                            contentDescription = stringResource(R.string.sf_action_delete),
                            tint = Color(0xFFDC2626),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (hasAttachment) {
                Surface(
                    color = Color(0xFF2563EB).copy(alpha = 0.10f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, Color(0xFF2563EB).copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenAttachment() }
                        .testTag("vdoc_attachment_chip_${doc.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (isPdf) Icons.Default.PictureAsPdf else Icons.Default.Image,
                                contentDescription = null,
                                tint = if (isPdf) Color(0xFFEF4444) else Color(0xFF2563EB),
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (isPdf) stringResource(R.string.vdoc_view_pdf) else stringResource(R.string.vdoc_view_photo),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (doc.cloudUrl.isNotBlank()) {
                            Icon(
                                imageVector = Icons.Default.CloudDone,
                                contentDescription = "Cloud Synced",
                                tint = Color(0xFF10B981),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "${stringResource(R.string.vdoc_label_expiry)}: ${WarrantyVaultHelper.formatDisplayDate(doc.expiryDate)}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = daysText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = badgeColor
                    )
                }
                Button(
                    onClick = onMarkRenewed,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.vdoc_btn_mark_renewed), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun AddEditVehicleDocDialog(
    initialDoc: VehicleDocument?,
    onDismiss: () -> Unit,
    onSave: (VehicleDocument) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val today = remember { WarrantyVaultHelper.todayIsoDate() }
    val docId = remember(initialDoc?.id) { initialDoc?.id ?: "vdoc_${System.currentTimeMillis()}" }

    var title by remember { mutableStateOf(initialDoc?.title ?: "") }
    var docType by remember { mutableStateOf(initialDoc?.docType ?: SmartFoldersHelper.DOC_TYPE_INSURANCE) }
    var number by remember { mutableStateOf(initialDoc?.vehicleOrDocNumber ?: "") }
    var expiryDate by remember {
        mutableStateOf(
            initialDoc?.expiryDate ?: SmartFoldersHelper.addMonthsToIso(
                today,
                SmartFoldersHelper.defaultRenewMonthsForDocType(docType)
            )
        )
    }
    var provider by remember { mutableStateOf(initialDoc?.providerOrGarage ?: "") }
    var notes by remember { mutableStateOf(initialDoc?.notes ?: "") }
    var localFileName by remember { mutableStateOf(initialDoc?.localFileName ?: "") }
    var mimeType by remember { mutableStateOf(initialDoc?.mimeType ?: "") }
    var cloudUrl by remember { mutableStateOf(initialDoc?.cloudUrl ?: "") }
    var attachedSizeKb by remember { mutableStateOf<Long?>(null) }
    var isScanningOcr by remember { mutableStateOf(false) }
    var ocrStatusNote by remember { mutableStateOf<String?>(null) }

    fun runOcrOnSavedFile(file: File, fileMime: String, overwriteNonEmpty: Boolean) {
        scope.launch {
            isScanningOcr = true
            ocrStatusNote = null
            val extracted = DocumentOcrHelper.extractFromLocalFile(context, file, fileMime)
            isScanningOcr = false
            var fieldsFilled = 0
            if (extracted.detectedDocType.isNotBlank() && (overwriteNonEmpty || initialDoc == null)) {
                docType = extracted.detectedDocType
                fieldsFilled++
            }
            if (extracted.detectedNumber.isNotBlank() && (overwriteNonEmpty || number.isBlank())) {
                number = extracted.detectedNumber
                fieldsFilled++
            }
            if (extracted.detectedExpiryDateIso.isNotBlank()) {
                expiryDate = extracted.detectedExpiryDateIso
                fieldsFilled++
            }
            if (extracted.detectedProvider.isNotBlank() && (overwriteNonEmpty || provider.isBlank())) {
                provider = extracted.detectedProvider
                fieldsFilled++
            }
            if (extracted.detectedTitle.isNotBlank() && (overwriteNonEmpty || title.isBlank())) {
                title = extracted.detectedTitle
                fieldsFilled++
            }
            if (extracted.detectedNotes.isNotBlank() && notes.isBlank()) {
                notes = extracted.detectedNotes
            }
            ocrStatusNote = if (fieldsFilled > 0) {
                context.getString(R.string.vdoc_ocr_autofilled, fieldsFilled)
            } else {
                context.getString(R.string.vdoc_ocr_no_fields)
            }
        }
    }

    fun handlePickedUri(uri: android.net.Uri) {
        scope.launch {
            isScanningOcr = true
            val result = withContext(Dispatchers.IO) {
                ImageCompressorUtil.saveImageOrPdfUri(
                    context = context,
                    sourceUri = uri,
                    module = OfflineMediaSyncWorker.MODULE_VEHICLE_DOCS,
                    targetBaseName = docId
                )
            }
            if (result == null) {
                isScanningOcr = false
                Toast.makeText(context, context.getString(R.string.vdoc_attach_failed), Toast.LENGTH_SHORT).show()
                return@launch
            }
            if (localFileName.isNotBlank() && localFileName != initialDoc?.localFileName) {
                ImageCompressorUtil.deleteAttachmentFile(context, OfflineMediaSyncWorker.MODULE_VEHICLE_DOCS, localFileName)
            }
            localFileName = result.fileName
            mimeType = result.mimeType
            cloudUrl = ""
            attachedSizeKb = (result.sizeBytes / 1024L).coerceAtLeast(1L)
            runOcrOnSavedFile(result.file, result.mimeType, overwriteNonEmpty = false)
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) handlePickedUri(uri)
    }

    val pdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) handlePickedUri(uri)
    }

    AlertDialog(
        onDismissRequest = { if (!isScanningOcr) onDismiss() },
        title = {
            Text(
                text = stringResource(if (initialDoc == null) R.string.vdoc_dialog_add_title else R.string.vdoc_dialog_edit_title),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Attach Photo / PDF + On-device OCR Auto-Fill Banner
                Surface(
                    color = Color(0xFF2563EB).copy(alpha = 0.08f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Color(0xFF2563EB).copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.DocumentScanner,
                                contentDescription = null,
                                tint = Color(0xFF2563EB),
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.vdoc_ocr_banner_title),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF2563EB)
                            )
                        }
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
                                enabled = !isScanningOcr,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 44.dp)
                                    .testTag("vdoc_attach_photo_btn")
                            ) {
                                Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.vdoc_btn_attach_photo), fontSize = 11.sp, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = {
                                    pdfPickerLauncher.launch(arrayOf("application/pdf"))
                                },
                                enabled = !isScanningOcr,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 44.dp)
                                    .testTag("vdoc_attach_pdf_btn")
                            ) {
                                Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.vdoc_btn_attach_pdf), fontSize = 11.sp, maxLines = 1)
                            }
                        }

                        if (isScanningOcr) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Text(
                                    text = stringResource(R.string.vdoc_ocr_scanning),
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (localFileName.isNotBlank() || cloudUrl.isNotBlank()) {
                            val isPdfFile = mimeType.equals("application/pdf", ignoreCase = true) ||
                                localFileName.endsWith(".pdf", ignoreCase = true)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = if (isPdfFile) Icons.Default.PictureAsPdf else Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = Color(0xFF10B981),
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = buildString {
                                            append(if (isPdfFile) "PDF" else "Photo")
                                            attachedSizeKb?.let { append(" (${it} KB)") }
                                        },
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFF10B981),
                                        maxLines = 1
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    val savedFile = ImageCompressorUtil.getAttachmentFile(
                                        context,
                                        OfflineMediaSyncWorker.MODULE_VEHICLE_DOCS,
                                        localFileName
                                    )
                                    if (savedFile != null && !isScanningOcr) {
                                        TextButton(
                                            onClick = { runOcrOnSavedFile(savedFile, mimeType, overwriteNonEmpty = true) },
                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                        ) {
                                            Text(stringResource(R.string.vdoc_ocr_rescan), fontSize = 11.sp)
                                        }
                                    }
                                    TextButton(
                                        onClick = {
                                            if (localFileName != initialDoc?.localFileName) {
                                                ImageCompressorUtil.deleteAttachmentFile(
                                                    context,
                                                    OfflineMediaSyncWorker.MODULE_VEHICLE_DOCS,
                                                    localFileName
                                                )
                                            }
                                            localFileName = ""
                                            mimeType = ""
                                            cloudUrl = ""
                                            attachedSizeKb = null
                                        },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                    ) {
                                        Text(stringResource(R.string.warranty_remove_photo), color = Color(0xFFEF4444), fontSize = 11.sp)
                                    }
                                }
                            }
                        }

                        ocrStatusNote?.let { noteText ->
                            Text(
                                text = noteText,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF059669)
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.vdoc_field_title)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = stringResource(R.string.vdoc_field_doc_type),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SmartFoldersHelper.allVehicleDocTypes.forEach { t ->
                        FilterChip(
                            selected = docType == t,
                            onClick = {
                                docType = t
                                if (initialDoc == null) {
                                    expiryDate = SmartFoldersHelper.addMonthsToIso(
                                        today,
                                        SmartFoldersHelper.defaultRenewMonthsForDocType(t)
                                    )
                                }
                            },
                            label = { Text(localizedVehicleDocType(t), fontSize = 11.sp) }
                        )
                    }
                }
                OutlinedTextField(
                    value = number,
                    onValueChange = { number = it },
                    label = { Text(stringResource(R.string.vdoc_field_number)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                IsoDatePickerRow(
                    label = stringResource(R.string.vdoc_field_expiry_date),
                    isoDate = expiryDate,
                    onClick = { showIsoDatePicker(context, expiryDate) { expiryDate = it } }
                )
                OutlinedTextField(
                    value = provider,
                    onValueChange = { provider = it },
                    label = { Text(stringResource(R.string.vdoc_field_provider)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(stringResource(R.string.vdoc_field_notes)) },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = title.isNotBlank() && expiryDate.isNotBlank() && !isScanningOcr,
                onClick = {
                    val saved = VehicleDocument(
                        id = docId,
                        title = title.trim(),
                        docType = docType,
                        vehicleOrDocNumber = number.trim(),
                        expiryDate = expiryDate.trim(),
                        providerOrGarage = provider.trim(),
                        notes = notes.trim(),
                        timestamp = initialDoc?.timestamp ?: System.currentTimeMillis(),
                        localFileName = localFileName,
                        mimeType = mimeType,
                        cloudUrl = cloudUrl
                    )
                    onSave(saved)
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706)),
                modifier = Modifier.testTag("vdoc_save_btn")
            ) {
                Text(stringResource(R.string.sf_action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = { if (!isScanningOcr) onDismiss() }) {
                Text(stringResource(R.string.sf_action_cancel))
            }
        }
    )
}

@Composable
private fun RenewVehicleDocDialog(
    doc: VehicleDocument,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val context = LocalContext.current
    val baseDate = remember(doc) {
        if (WarrantyVaultHelper.daysUntilExpiry(doc.expiryDate) >= 0L) doc.expiryDate
        else WarrantyVaultHelper.todayIsoDate()
    }
    var newExpiry by remember {
        mutableStateOf(
            SmartFoldersHelper.addMonthsToIso(
                baseDate,
                SmartFoldersHelper.defaultRenewMonthsForDocType(doc.docType)
            )
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.vdoc_renew_dialog_title), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.vdoc_renew_dialog_desc, doc.title),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        6 to R.string.vdoc_renew_6m,
                        12 to R.string.vdoc_renew_1y,
                        24 to R.string.vdoc_renew_2y,
                        60 to R.string.vdoc_renew_5y
                    ).forEach { (months, labelRes) ->
                        AssistChip(
                            onClick = { newExpiry = SmartFoldersHelper.addMonthsToIso(baseDate, months) },
                            label = { Text(stringResource(labelRes), fontSize = 11.sp) }
                        )
                    }
                }
                IsoDatePickerRow(
                    label = stringResource(R.string.vdoc_renew_custom_date),
                    isoDate = newExpiry,
                    onClick = { showIsoDatePicker(context, newExpiry) { newExpiry = it } }
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(newExpiry) },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669))
            ) {
                Text(stringResource(R.string.sf_action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.sf_action_cancel))
            }
        }
    )
}

@Composable
internal fun localizedVehicleDocType(docType: String): String = when (docType) {
    SmartFoldersHelper.DOC_TYPE_INSURANCE -> stringResource(R.string.vdoc_type_insurance)
    SmartFoldersHelper.DOC_TYPE_PUC -> stringResource(R.string.vdoc_type_puc)
    SmartFoldersHelper.DOC_TYPE_SERVICE -> stringResource(R.string.vdoc_type_service)
    SmartFoldersHelper.DOC_TYPE_RC -> stringResource(R.string.vdoc_type_rc)
    SmartFoldersHelper.DOC_TYPE_DL -> stringResource(R.string.vdoc_type_dl)
    else -> docType
}
