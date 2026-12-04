package com.rahuldevmurari.expensepro.ui.screens

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.rahuldevmurari.expensepro.R
import com.rahuldevmurari.expensepro.data.model.WarrantyItem
import com.rahuldevmurari.expensepro.ui.components.formatInr
import com.rahuldevmurari.expensepro.ui.viewmodel.ExpenseViewModel
import com.rahuldevmurari.expensepro.util.WarrantyStatus
import com.rahuldevmurari.expensepro.util.WarrantyVaultHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

private enum class WarrantyStatusFilter {
    ALL, ACTIVE, EXPIRING_SOON, EXPIRED
}

@Composable
fun WarrantyVaultScreen(viewModel: ExpenseViewModel) {
    val context = LocalContext.current
    val allItems by viewModel.warrantyItems.collectAsState()
    val highlightedId by viewModel.highlightedWarrantyId.collectAsState()

    var statusFilter by remember { mutableStateOf(WarrantyStatusFilter.ALL) }
    var categoryFilter by remember { mutableStateOf("ALL") }
    var searchQuery by remember { mutableStateOf("") }

    var showAddEditDialog by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<WarrantyItem?>(null) }
    var selectedDetailItem by remember { mutableStateOf<WarrantyItem?>(null) }
    var extendingItem by remember { mutableStateOf<WarrantyItem?>(null) }
    var deletingItem by remember { mutableStateOf<WarrantyItem?>(null) }
    var fullScreenViewerItem by remember { mutableStateOf<WarrantyItem?>(null) }
    var imageVersion by remember { mutableIntStateOf(0) }

    // Deep-link from 15d/7d/1d/Expiry notification: open the exact item detail automatically
    LaunchedEffect(highlightedId, allItems) {
        val targetId = highlightedId
        if (!targetId.isNullOrBlank()) {
            val match = allItems.firstOrNull { it.id == targetId }
            if (match != null) {
                selectedDetailItem = match
                viewModel.clearHighlightedWarrantyId()
            }
        }
    }

    // Keep open detail dialog synced when the item is edited or extended
    LaunchedEffect(allItems) {
        selectedDetailItem?.let { current ->
            val updated = allItems.firstOrNull { it.id == current.id }
            if (updated != null && updated != current) {
                selectedDetailItem = updated
            }
        }
    }

    val totalCount = allItems.size
    val activeCount = remember(allItems) {
        allItems.count { WarrantyVaultHelper.getStatus(it.expiryDate) == WarrantyStatus.ACTIVE }
    }
    val expiringCount = remember(allItems) {
        allItems.count { WarrantyVaultHelper.getStatus(it.expiryDate) == WarrantyStatus.EXPIRING_SOON }
    }
    val expiredCount = remember(allItems) {
        allItems.count { WarrantyVaultHelper.getStatus(it.expiryDate) == WarrantyStatus.EXPIRED }
    }

    val filteredItems = remember(allItems, statusFilter, categoryFilter, searchQuery) {
        val q = searchQuery.trim()
        allItems.filter { item ->
            val st = WarrantyVaultHelper.getStatus(item.expiryDate)
            val statusMatches = when (statusFilter) {
                WarrantyStatusFilter.ALL -> true
                WarrantyStatusFilter.ACTIVE -> st == WarrantyStatus.ACTIVE
                WarrantyStatusFilter.EXPIRING_SOON -> st == WarrantyStatus.EXPIRING_SOON
                WarrantyStatusFilter.EXPIRED -> st == WarrantyStatus.EXPIRED
            }
            val catMatches = categoryFilter == "ALL" || item.category.equals(categoryFilter, ignoreCase = true)
            val queryMatches = q.isBlank() ||
                item.productName.contains(q, ignoreCase = true) ||
                item.brandOrStore.contains(q, ignoreCase = true) ||
                item.category.contains(q, ignoreCase = true) ||
                item.serialNumber.contains(q, ignoreCase = true) ||
                item.notes.contains(q, ignoreCase = true)
            statusMatches && catMatches && queryMatches
        }.sortedWith(
            compareBy<WarrantyItem> {
                when (WarrantyVaultHelper.getStatus(it.expiryDate)) {
                    WarrantyStatus.EXPIRING_SOON -> 0
                    WarrantyStatus.ACTIVE -> 1
                    WarrantyStatus.EXPIRED -> 2
                }
            }.thenBy { WarrantyVaultHelper.daysUntilExpiry(it.expiryDate) }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("warranty_vault_screen"),
        contentPadding = PaddingValues(bottom = 28.dp)
    ) {
        // Header with Back + Add Bill CTA
        item(key = "warranty_header") {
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
                            .testTag("warranty_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.warranty_vault_title),
                            color = MaterialTheme.colorScheme.onBackground,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.warranty_vault_subtitle),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Button(
                    onClick = {
                        editingItem = null
                        showAddEditDialog = true
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .heightIn(min = 44.dp)
                        .testTag("warranty_add_bill_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.warranty_add_bill_btn),
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }

        // Top Summary Chips (Tappable status filters)
        item(key = "warranty_summary_chips") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                WarrantySummaryChip(
                    label = stringResource(R.string.warranty_stat_total),
                    count = totalCount,
                    accent = Color(0xFF2563EB),
                    selected = statusFilter == WarrantyStatusFilter.ALL,
                    testTag = "warranty_chip_all",
                    onClick = { statusFilter = WarrantyStatusFilter.ALL }
                )
                WarrantySummaryChip(
                    label = stringResource(R.string.warranty_stat_active),
                    count = activeCount,
                    accent = Color(0xFF10B981),
                    selected = statusFilter == WarrantyStatusFilter.ACTIVE,
                    testTag = "warranty_chip_active",
                    onClick = {
                        statusFilter = if (statusFilter == WarrantyStatusFilter.ACTIVE) {
                            WarrantyStatusFilter.ALL
                        } else {
                            WarrantyStatusFilter.ACTIVE
                        }
                    }
                )
                WarrantySummaryChip(
                    label = stringResource(R.string.warranty_stat_expiring),
                    count = expiringCount,
                    accent = Color(0xFFF59E0B),
                    selected = statusFilter == WarrantyStatusFilter.EXPIRING_SOON,
                    testTag = "warranty_chip_expiring",
                    onClick = {
                        statusFilter = if (statusFilter == WarrantyStatusFilter.EXPIRING_SOON) {
                            WarrantyStatusFilter.ALL
                        } else {
                            WarrantyStatusFilter.EXPIRING_SOON
                        }
                    }
                )
                WarrantySummaryChip(
                    label = stringResource(R.string.warranty_stat_expired),
                    count = expiredCount,
                    accent = Color(0xFFEF4444),
                    selected = statusFilter == WarrantyStatusFilter.EXPIRED,
                    testTag = "warranty_chip_expired",
                    onClick = {
                        statusFilter = if (statusFilter == WarrantyStatusFilter.EXPIRED) {
                            WarrantyStatusFilter.ALL
                        } else {
                            WarrantyStatusFilter.EXPIRED
                        }
                    }
                )
            }
        }

        // Search Input + Category Filter Row
        item(key = "warranty_search_and_category") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.warranty_search_placeholder),
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = stringResource(R.string.action_close),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("warranty_search_input")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val catOptions = listOf("ALL") + WarrantyVaultHelper.allCategories
                    catOptions.forEach { catKey ->
                        val isSelected = categoryFilter == catKey
                        FilterChip(
                            selected = isSelected,
                            onClick = { categoryFilter = catKey },
                            label = {
                                Text(
                                    text = localizedWarrantyCategory(catKey),
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("warranty_cat_chip_$catKey")
                        )
                    }
                }
            }
        }

        // Empty State vs Filtered List
        if (allItems.isEmpty()) {
            item(key = "warranty_empty_state") {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 16.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF0EA5E9).copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.VerifiedUser,
                                contentDescription = null,
                                tint = Color(0xFF0EA5E9),
                                modifier = Modifier.size(34.dp)
                            )
                        }
                        Text(
                            text = stringResource(R.string.warranty_empty_title),
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = stringResource(R.string.warranty_empty_sub),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center,
                            lineHeight = 18.sp
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Button(
                            onClick = {
                                editingItem = null
                                showAddEditDialog = true
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("warranty_empty_add_button")
                        ) {
                            Icon(Icons.Default.AddAPhoto, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.warranty_add_bill_btn),
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        } else if (filteredItems.isEmpty()) {
            item(key = "warranty_no_matches") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.warranty_no_matches),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp
                    )
                }
            }
        } else {
            items(filteredItems, key = { it.id }) { item ->
                WarrantyItemCard(
                    item = item,
                    imageVersion = imageVersion,
                    onCardClick = { selectedDetailItem = item },
                    onThumbnailClick = {
                        val file = WarrantyVaultHelper.getBillImageFile(context, item.localImageFileName)
                        if (file != null) {
                            fullScreenViewerItem = item
                        } else {
                            selectedDetailItem = item
                        }
                    },
                    onShareClick = {
                        val file = WarrantyVaultHelper.getBillImageFile(context, item.localImageFileName)
                        WarrantyVaultHelper.shareBill(context, item, file)
                    }
                )
            }
        }
    }

    // Add / Edit Warranty Dialog
    if (showAddEditDialog) {
        AddEditWarrantyDialog(
            editingItem = editingItem,
            onDismiss = {
                showAddEditDialog = false
                editingItem = null
            },
            onSave = { saved ->
                viewModel.saveWarrantyItem(saved)
                imageVersion++
                showAddEditDialog = false
                editingItem = null
                Toast.makeText(
                    context,
                    context.getString(R.string.warranty_saved_toast),
                    Toast.LENGTH_SHORT
                ).show()
            }
        )
    }

    // Detail Dialog with Bill Preview, Share, Extend, Edit, Delete
    selectedDetailItem?.let { item ->
        WarrantyDetailDialog(
            item = item,
            imageVersion = imageVersion,
            onDismiss = { selectedDetailItem = null },
            onViewPhotoFullScreen = {
                fullScreenViewerItem = item
            },
            onShareBill = {
                val file = WarrantyVaultHelper.getBillImageFile(context, item.localImageFileName)
                WarrantyVaultHelper.shareBill(context, item, file)
            },
            onExtendClick = {
                extendingItem = item
            },
            onEditClick = {
                selectedDetailItem = null
                editingItem = item
                showAddEditDialog = true
            },
            onDeleteClick = {
                deletingItem = item
            }
        )
    }

    // Extend Warranty Dialog
    extendingItem?.let { item ->
        ExtendWarrantyDialog(
            item = item,
            onDismiss = { extendingItem = null },
            onConfirmExtend = { newExpiryDate ->
                viewModel.extendWarrantyItem(item, newExpiryDate)
                extendingItem = null
                Toast.makeText(
                    context,
                    context.getString(R.string.warranty_extended_toast),
                    Toast.LENGTH_SHORT
                ).show()
            }
        )
    }

    // Delete Confirmation Dialog
    deletingItem?.let { item ->
        AlertDialog(
            onDismissRequest = { deletingItem = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    text = stringResource(R.string.warranty_delete_confirm_title),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.warranty_delete_confirm_desc, item.productName),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteWarrantyItem(item)
                        if (selectedDetailItem?.id == item.id) {
                            selectedDetailItem = null
                        }
                        deletingItem = null
                        Toast.makeText(
                            context,
                            context.getString(R.string.warranty_deleted_toast),
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444)),
                    modifier = Modifier.testTag("warranty_confirm_delete_btn")
                ) {
                    Text(stringResource(R.string.warranty_action_delete), color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingItem = null }) {
                    Text(stringResource(R.string.action_cancel), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        )
    }

    // Full-Screen Zoomable Bill Photo Viewer
    fullScreenViewerItem?.let { item ->
        val billFile = WarrantyVaultHelper.getBillImageFile(context, item.localImageFileName)
        if (billFile != null) {
            FullScreenBillPhotoViewerDialog(
                item = item,
                billFile = billFile,
                onShareBill = { WarrantyVaultHelper.shareBill(context, item, billFile) },
                onDismiss = { fullScreenViewerItem = null }
            )
        } else {
            fullScreenViewerItem = null
        }
    }
}

@Composable
private fun WarrantySummaryChip(
    label: String,
    count: Int,
    accent: Color,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        color = if (selected) accent else accent.copy(alpha = 0.12f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, if (selected) accent else accent.copy(alpha = 0.35f)),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clickable { onClick() }
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = count.toString(),
                color = if (selected) Color.White else accent,
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = label,
                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun WarrantyItemCard(
    item: WarrantyItem,
    imageVersion: Int,
    onCardClick: () -> Unit,
    onThumbnailClick: () -> Unit,
    onShareClick: () -> Unit
) {
    val context = LocalContext.current
    val status = remember(item.expiryDate) { WarrantyVaultHelper.getStatus(item.expiryDate) }
    val days = remember(item.expiryDate) { WarrantyVaultHelper.daysUntilExpiry(item.expiryDate) }
    val statusColor = warrantyStatusColor(status)
    val billFile = remember(item.localImageFileName, imageVersion) {
        WarrantyVaultHelper.getBillImageFile(context, item.localImageFileName)
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.42f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clickable { onCardClick() }
            .testTag("warranty_card_${item.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Bill Photo Thumbnail (Local or Cloud Synced, else Category Icon Placeholder)
            WarrantyBillThumbnail(
                billFile = billFile,
                cloudUrl = item.cloudUrl,
                category = item.category,
                accentColor = statusColor,
                imageVersion = imageVersion,
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onThumbnailClick() }
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = item.productName,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(end = 6.dp)
                    )
                    Surface(
                        color = statusColor.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = localizedWarrantyStatusLabel(status),
                            color = statusColor,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }

                val subInfo = buildString {
                    append(localizedWarrantyCategory(item.category))
                    if (item.brandOrStore.isNotBlank()) {
                        append(" • ")
                        append(item.brandOrStore)
                    }
                    if (item.purchasePrice > 0.0) {
                        append(" • ")
                        append(formatInr(item.purchasePrice))
                    }
                }
                Text(
                    text = subInfo,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = localizedDaysBadge(days),
                        color = statusColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onShareClick,
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("warranty_card_share_${item.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = stringResource(R.string.warranty_action_share_bill),
                            tint = Color(0xFF2563EB),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun WarrantyBillThumbnail(
    billFile: File?,
    category: String,
    accentColor: Color,
    imageVersion: Int,
    modifier: Modifier = Modifier,
    cloudUrl: String = ""
) {
    var bitmap by remember(billFile?.absolutePath, imageVersion) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(billFile?.absolutePath, imageVersion) {
        bitmap = if (billFile != null && billFile.exists()) {
            withContext(Dispatchers.IO) {
                WarrantyVaultHelper.decodeScaledBitmap(billFile, 320)
            }
        } else {
            null
        }
    }

    Box(
        modifier = modifier.background(accentColor.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = stringResource(R.string.warranty_field_bill_photo),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else if (cloudUrl.isNotBlank()) {
            AsyncImage(
                model = cloudUrl,
                contentDescription = stringResource(R.string.warranty_field_bill_photo),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = warrantyCategoryIcon(category),
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

internal fun warrantyStatusColor(status: WarrantyStatus): Color = when (status) {
    WarrantyStatus.ACTIVE -> Color(0xFF10B981)
    WarrantyStatus.EXPIRING_SOON -> Color(0xFFF59E0B)
    WarrantyStatus.EXPIRED -> Color(0xFFEF4444)
}

internal fun warrantyCategoryIcon(category: String): ImageVector = when (category) {
    WarrantyVaultHelper.CATEGORY_ELECTRONICS -> Icons.Default.Devices
    WarrantyVaultHelper.CATEGORY_APPLIANCE -> Icons.Default.Kitchen
    WarrantyVaultHelper.CATEGORY_VEHICLE_PART -> Icons.Default.DirectionsCar
    WarrantyVaultHelper.CATEGORY_FURNITURE -> Icons.Default.Chair
    else -> Icons.Default.ReceiptLong
}

@Composable
internal fun localizedWarrantyCategory(categoryKey: String): String = when (categoryKey) {
    "ALL" -> stringResource(R.string.warranty_cat_all)
    WarrantyVaultHelper.CATEGORY_ELECTRONICS -> stringResource(R.string.warranty_cat_electronics)
    WarrantyVaultHelper.CATEGORY_APPLIANCE -> stringResource(R.string.warranty_cat_appliance)
    WarrantyVaultHelper.CATEGORY_VEHICLE_PART -> stringResource(R.string.warranty_cat_vehicle_part)
    WarrantyVaultHelper.CATEGORY_FURNITURE -> stringResource(R.string.warranty_cat_furniture)
    else -> stringResource(R.string.warranty_cat_other)
}

@Composable
internal fun localizedWarrantyDuration(durationKey: String): String = when (durationKey) {
    WarrantyVaultHelper.DURATION_6M -> stringResource(R.string.warranty_dur_6m)
    WarrantyVaultHelper.DURATION_1Y -> stringResource(R.string.warranty_dur_1y)
    WarrantyVaultHelper.DURATION_2Y -> stringResource(R.string.warranty_dur_2y)
    WarrantyVaultHelper.DURATION_3Y -> stringResource(R.string.warranty_dur_3y)
    WarrantyVaultHelper.DURATION_5Y -> stringResource(R.string.warranty_dur_5y)
    else -> stringResource(R.string.warranty_dur_custom)
}

@Composable
internal fun localizedWarrantyStatusLabel(status: WarrantyStatus): String = when (status) {
    WarrantyStatus.ACTIVE -> stringResource(R.string.warranty_stat_active)
    WarrantyStatus.EXPIRING_SOON -> stringResource(R.string.warranty_stat_expiring)
    WarrantyStatus.EXPIRED -> stringResource(R.string.warranty_stat_expired)
}

@Composable
internal fun localizedDaysBadge(days: Long): String = when {
    days == 0L -> stringResource(R.string.warranty_expires_today)
    days == 1L -> stringResource(R.string.warranty_expires_tomorrow)
    days > 1L -> stringResource(R.string.warranty_days_left, days.toInt())
    days == -1L -> stringResource(R.string.warranty_expired_yesterday)
    else -> stringResource(R.string.warranty_expired_days_ago, abs(days).toInt())
}
