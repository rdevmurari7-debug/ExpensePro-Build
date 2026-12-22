package com.rahuldevmurari.expensepro.ui.components

import android.app.DatePickerDialog
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rahuldevmurari.expensepro.R
import com.rahuldevmurari.expensepro.data.model.SubscriptionBrand
import com.rahuldevmurari.expensepro.data.model.SubscriptionCatalog
import com.rahuldevmurari.expensepro.data.model.SubscriptionCategory
import com.rahuldevmurari.expensepro.data.model.SubscriptionEntity
import com.rahuldevmurari.expensepro.util.ImageCompressorUtil
import com.rahuldevmurari.expensepro.util.MoneyAndDateUtils
import com.rahuldevmurari.expensepro.util.OfflineMediaSyncWorker
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class SubscriptionSaveRequest(
    val name: String,
    val amount: Double,
    val cycleMonths: Int,
    val customDays: Int,
    val startDate: String,
    val endDate: String,
    val brandId: String,
    val brandDomain: String,
    val category: String,
    val planName: String,
    val paymentAccount: String,
    val reminder: Boolean,
    val notes: String,
    val customLogoLocalPath: String,
    val customLogoCloudUrl: String
)

/**
 * Orchestrates the 2-step Subscription flow:
 *  - New subscription -> Searchable Brand Picker Sheet -> Tap logo tile -> Details Popup
 *  - Edit subscription -> Details Popup directly (with "Change" button to switch brand)
 */
@Composable
fun SubscriptionFlowSheet(
    editingSub: SubscriptionEntity? = null,
    availableAccounts: List<String> = listOf("Bank", "Cash", "Credit Card"),
    onDismiss: () -> Unit,
    onSave: (SubscriptionSaveRequest) -> Unit
) {
    var step by remember(editingSub) {
        mutableStateOf(if (editingSub == null) "picker" else "details")
    }
    var selectedBrand by remember(editingSub) {
        mutableStateOf(
            if (editingSub != null) {
                SubscriptionCatalog.findById(editingSub.brandId)
                    ?: SubscriptionCatalog.findByNameOrDomain(editingSub.name, editingSub.brandDomain)
            } else {
                null
            }
        )
    }
    var isCustomSelected by remember(editingSub) {
        mutableStateOf(editingSub != null && selectedBrand == null)
    }

    if (step == "picker") {
        SubscriptionBrandPickerSheet(
            onDismiss = onDismiss,
            onSelectBrand = { brand ->
                selectedBrand = brand
                isCustomSelected = false
                step = "details"
            },
            onSelectCustom = {
                selectedBrand = null
                isCustomSelected = true
                step = "details"
            }
        )
    } else {
        SubscriptionDetailsSheet(
            editingSub = editingSub,
            initialBrand = selectedBrand,
            isCustomBrand = isCustomSelected,
            availableAccounts = availableAccounts,
            onChangeBrand = { step = "picker" },
            onDismiss = onDismiss,
            onSave = onSave
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubscriptionBrandPickerSheet(
    onDismiss: () -> Unit,
    onSelectBrand: (SubscriptionBrand) -> Unit,
    onSelectCustom: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<SubscriptionCategory?>(null) }

    val filteredBrands = remember(searchQuery, selectedCategory) {
        val q = searchQuery.trim().lowercase(Locale.US)
        SubscriptionCatalog.brands.filter { brand ->
            val matchesCat = selectedCategory == null || brand.category == selectedCategory
            val matchesQuery = q.isBlank() ||
                brand.name.lowercase(Locale.US).contains(q) ||
                brand.domain.lowercase(Locale.US).contains(q) ||
                brand.category.key.lowercase(Locale.US).contains(q)
            matchesCat && matchesQuery
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.sub_picker_title),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.sub_picker_subtitle),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("sub_picker_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.sub_cancel_btn),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Search bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = {
                    Text(
                        text = stringResource(R.string.sub_picker_search_hint),
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(20.dp))
                },
                trailingIcon = {
                    if (searchQuery.isNotBlank()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color(0xFF10B981),
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sub_picker_search_input")
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Category Filter Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedCategory == null,
                    onClick = { selectedCategory = null },
                    label = { Text(stringResource(R.string.sub_cat_all), fontSize = 12.sp, maxLines = 1) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Color(0xFF10B981).copy(alpha = 0.16f),
                        selectedLabelColor = Color(0xFF10B981)
                    ),
                    modifier = Modifier.heightIn(min = 48.dp)
                )
                SubscriptionCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        label = { Text(stringResource(cat.labelRes), fontSize = 12.sp, maxLines = 1) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFF10B981).copy(alpha = 0.16f),
                            selectedLabelColor = Color(0xFF10B981)
                        ),
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Responsive Brand Grid (3 columns on phones, 4 on wider tablets/foldables)
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 240.dp, max = 440.dp)
            ) {
                val columns = if (maxWidth >= 520.dp) 4 else 3
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    // Always pin "+ Custom" tile at the very top
                    item(key = "custom_brand_tile") {
                        Surface(
                            color = Color(0xFF10B981).copy(alpha = 0.08f),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.2.dp, Color(0xFF10B981).copy(alpha = 0.55f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 98.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { onSelectCustom() }
                                .testTag("sub_picker_custom_tile")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0xFF10B981).copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = stringResource(R.string.sub_picker_custom_tile),
                                        tint = Color(0xFF10B981),
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "+ ${stringResource(R.string.sub_picker_custom_tile)}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF10B981),
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    items(filteredBrands, key = { it.id }) { brand ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 98.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { onSelectBrand(brand) }
                                .testTag("sub_brand_tile_${brand.id}")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp, vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                SubscriptionLogoIcon(brand = brand, size = 44.dp)
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = brand.name,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    lineHeight = 13.sp,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            if (filteredBrands.isEmpty()) {
                Text(
                    text = stringResource(R.string.sub_picker_no_results),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubscriptionDetailsSheet(
    editingSub: SubscriptionEntity? = null,
    initialBrand: SubscriptionBrand? = null,
    isCustomBrand: Boolean = false,
    availableAccounts: List<String> = listOf("Bank", "Cash", "Credit Card"),
    onChangeBrand: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (SubscriptionSaveRequest) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sdf = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
    val today = remember { sdf.format(Date()) }

    val isCustomMode = isCustomBrand || initialBrand == null

    var nameText by remember(editingSub, initialBrand, isCustomBrand) {
        mutableStateOf(
            when {
                initialBrand != null && editingSub == null -> initialBrand.name
                initialBrand != null && editingSub != null && editingSub.brandId != initialBrand.id -> initialBrand.name
                else -> editingSub?.name.orEmpty()
            }
        )
    }
    var domainText by remember(editingSub, initialBrand, isCustomBrand) {
        mutableStateOf(
            when {
                initialBrand != null -> initialBrand.domain
                else -> editingSub?.brandDomain.orEmpty()
            }
        )
    }
    var planNameText by remember(editingSub) { mutableStateOf(editingSub?.planName.orEmpty()) }
    var amountText by remember(editingSub) {
        mutableStateOf(
            if (editingSub != null && editingSub.amount > 0.0) {
                if (editingSub.amount % 1.0 == 0.0) editingSub.amount.toLong().toString()
                else editingSub.amount.toString()
            } else ""
        )
    }

    // Cycle mode: 1 (Monthly), 3 (Quarterly), 6 (Half-Yearly), 12 (Yearly), -1 (Custom Days)
    var selectedCycleMode by remember(editingSub, initialBrand) {
        mutableIntStateOf(
            when {
                editingSub != null && editingSub.customDays > 0 -> -1
                editingSub != null && editingSub.cycleMonths in listOf(1, 3, 6, 12) -> editingSub.cycleMonths
                editingSub != null -> -1
                initialBrand != null && initialBrand.defaultCycleMonths in listOf(1, 3, 6, 12) -> initialBrand.defaultCycleMonths
                else -> 1
            }
        )
    }
    var customDaysText by remember(editingSub) {
        mutableStateOf(
            when {
                editingSub != null && editingSub.customDays > 0 -> editingSub.customDays.toString()
                editingSub != null && editingSub.cycleMonths !in listOf(1, 3, 6, 12) -> (editingSub.cycleMonths * 30).toString()
                else -> "30"
            }
        )
    }

    var startDateText by remember(editingSub) {
        mutableStateOf(editingSub?.startDate?.takeIf { it.isNotBlank() } ?: today)
    }
    var endDateText by remember(editingSub) {
        mutableStateOf(
            editingSub?.endDate?.takeIf { it.isNotBlank() }
                ?: SubscriptionCatalog.computeNextRenewalDate(
                    startDateIso = today,
                    cycleMonths = initialBrand?.defaultCycleMonths ?: 1,
                    customDays = 0
                )
        )
    }

    val accountChoices = remember(availableAccounts, editingSub) {
        buildList {
            add("Bank")
            add("Cash")
            add("Credit Card")
            availableAccounts.forEach { acc ->
                val clean = acc.trim()
                if (clean.isNotBlank() && none { it.equals(clean, ignoreCase = true) }) {
                    add(clean)
                }
            }
            val cur = editingSub?.paymentAccount?.trim().orEmpty()
            if (cur.isNotBlank() && none { it.equals(cur, ignoreCase = true) }) {
                add(cur)
            }
        }
    }
    var selectedAccount by remember(editingSub) {
        mutableStateOf(editingSub?.paymentAccount?.takeIf { it.isNotBlank() } ?: "Bank")
    }
    var accountExpanded by remember { mutableStateOf(false) }

    var reminderEnabled by remember(editingSub) { mutableStateOf(editingSub?.reminder ?: true) }
    var notesText by remember(editingSub) { mutableStateOf(editingSub?.notes.orEmpty()) }

    var customLogoLocalPath by remember(editingSub, initialBrand) {
        mutableStateOf(if (initialBrand != null && editingSub?.brandId != initialBrand.id) "" else editingSub?.customLogoLocalPath.orEmpty())
    }
    var customLogoCloudUrl by remember(editingSub, initialBrand) {
        mutableStateOf(if (initialBrand != null && editingSub?.brandId != initialBrand.id) "" else editingSub?.customLogoCloudUrl.orEmpty())
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val saved = ImageCompressorUtil.compressAndSaveImageUri(
                context = context,
                sourceUri = uri,
                module = OfflineMediaSyncWorker.MODULE_SUBSCRIPTION_LOGOS,
                targetBaseName = "sub_logo_${System.currentTimeMillis()}"
            )
            if (saved != null && saved.sizeBytes <= 980_000L) {
                customLogoLocalPath = saved.file.absolutePath
                customLogoCloudUrl = ""
                Toast.makeText(context, context.getString(R.string.sub_logo_saved_toast), Toast.LENGTH_SHORT).show()
            } else if (saved != null) {
                // Keep compressed output (ImageCompressorUtil guarantees <= 1 MB)
                customLogoLocalPath = saved.file.absolutePath
                customLogoCloudUrl = ""
                Toast.makeText(context, context.getString(R.string.sub_logo_saved_toast), Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, context.getString(R.string.sub_logo_failed_toast), Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun recalculateEndDate(newStart: String, cycleMode: Int, customDaysRaw: String) {
        val cDays = if (cycleMode == -1) customDaysRaw.toIntOrNull()?.coerceIn(1, 3650) ?: 30 else 0
        val cMonths = if (cycleMode > 0) cycleMode else 1
        endDateText = SubscriptionCatalog.computeNextRenewalDate(newStart, cMonths, cDays)
    }

    fun openDatePicker(initialIso: String, onPicked: (String) -> Unit) {
        val cal = Calendar.getInstance()
        runCatching {
            val parsed = sdf.parse(initialIso)
            if (parsed != null) cal.time = parsed
        }
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                val picked = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, dayOfMonth)
                onPicked(picked)
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    val effectiveCategory = remember(initialBrand, editingSub) {
        initialBrand?.category?.key ?: editingSub?.category?.takeIf { it.isNotBlank() } ?: "Custom"
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(
                        if (editingSub == null) R.string.sub_details_add_title
                        else R.string.sub_details_edit_title
                    ),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.sub_cancel_btn)
                    )
                }
            }

            // Brand Preview Banner
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SubscriptionLogoIcon(
                        name = nameText.ifBlank { initialBrand?.name ?: "S" },
                        brandId = initialBrand?.id.orEmpty(),
                        brandDomain = domainText,
                        customLogoLocalPath = customLogoLocalPath,
                        customLogoCloudUrl = customLogoCloudUrl,
                        size = 52.dp
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = nameText.ifBlank { stringResource(R.string.sub_custom_badge) },
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (initialBrand != null) {
                                stringResource(initialBrand.category.labelRes)
                            } else {
                                stringResource(R.string.sub_custom_badge)
                            },
                            fontSize = 11.sp,
                            color = Color(0xFF10B981),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    TextButton(
                        onClick = onChangeBrand,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("sub_change_brand_button")
                    ) {
                        Text(
                            text = stringResource(R.string.sub_change_brand_btn),
                            color = Color(0xFF2563EB),
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            // Custom Brand Controls (Service Name, Domain Auto-Logo, Gallery Logo Picker)
            if (isCustomMode) {
                OutlinedTextField(
                    value = nameText,
                    onValueChange = { nameText = it },
                    label = { Text(stringResource(R.string.sub_field_service_name)) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Next
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sub_name_input")
                )

                OutlinedTextField(
                    value = domainText,
                    onValueChange = { domainText = it },
                    label = { Text(stringResource(R.string.sub_field_domain_label)) },
                    placeholder = { Text(stringResource(R.string.sub_field_domain_hint), fontSize = 12.sp) },
                    leadingIcon = { Icon(Icons.Default.Language, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Next
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sub_domain_input")
                )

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
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("sub_pick_logo_button")
                    ) {
                        Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.sub_pick_logo_btn),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                    if (customLogoLocalPath.isNotBlank() || customLogoCloudUrl.isNotBlank()) {
                        OutlinedButton(
                            onClick = {
                                if (customLogoLocalPath.isNotBlank()) {
                                    runCatching { File(customLogoLocalPath).delete() }
                                }
                                customLogoLocalPath = ""
                                customLogoCloudUrl = ""
                            },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFEF4444)),
                            border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.sub_remove_logo_btn), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Plan Name (Optional)
            OutlinedTextField(
                value = planNameText,
                onValueChange = { planNameText = it },
                label = { Text(stringResource(R.string.sub_field_plan_name)) },
                placeholder = { Text(stringResource(R.string.sub_field_plan_hint), fontSize = 12.sp) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Next
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sub_plan_input")
            )

            // Amount (Pure numeric decimal keypad — whole rupees & paise)
            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = MoneyAndDateUtils.sanitizeDecimalInput(it) },
                label = { Text(stringResource(R.string.sub_field_amount)) },
                leadingIcon = {
                    Text(
                        text = "₹",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF10B981)
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Next
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color(0xFF10B981)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sub_amount_input")
            )

            // Billing Cycle Chips
            Text(
                text = stringResource(R.string.sub_field_cycle_label),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val cycleOptions = listOf(
                1 to stringResource(R.string.sub_cycle_monthly),
                3 to stringResource(R.string.sub_cycle_quarterly),
                6 to stringResource(R.string.sub_cycle_half_yearly),
                12 to stringResource(R.string.sub_cycle_yearly),
                -1 to stringResource(R.string.sub_cycle_custom_days)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                cycleOptions.forEach { (mode, label) ->
                    FilterChip(
                        selected = selectedCycleMode == mode,
                        onClick = {
                            selectedCycleMode = mode
                            recalculateEndDate(startDateText, mode, customDaysText)
                        },
                        label = { Text(label, fontSize = 12.sp, maxLines = 1) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFF10B981).copy(alpha = 0.16f),
                            selectedLabelColor = Color(0xFF10B981)
                        ),
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }

            if (selectedCycleMode == -1) {
                OutlinedTextField(
                    value = customDaysText,
                    onValueChange = { raw ->
                        val digits = raw.filter { it.isDigit() }.take(4)
                        customDaysText = digits
                        if ((digits.toIntOrNull() ?: 0) > 0) {
                            recalculateEndDate(startDateText, -1, digits)
                        }
                    },
                    label = { Text(stringResource(R.string.sub_field_custom_days)) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Next
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sub_custom_days_input")
                )
            }

            // Start Date & Next Renewal Date Pickers
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = startDateText,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(stringResource(R.string.sub_field_start_date), maxLines = 1) },
                    trailingIcon = {
                        IconButton(onClick = {
                            openDatePicker(startDateText) { picked ->
                                startDateText = picked
                                recalculateEndDate(picked, selectedCycleMode, customDaysText)
                            }
                        }) {
                            Icon(Icons.Default.CalendarToday, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .clickable {
                            openDatePicker(startDateText) { picked ->
                                startDateText = picked
                                recalculateEndDate(picked, selectedCycleMode, customDaysText)
                            }
                        }
                )
                OutlinedTextField(
                    value = endDateText,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(stringResource(R.string.sub_field_next_renewal), maxLines = 1) },
                    trailingIcon = {
                        IconButton(onClick = {
                            openDatePicker(endDateText) { picked ->
                                endDateText = picked
                            }
                        }) {
                            Icon(Icons.Default.CalendarToday, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .clickable {
                            openDatePicker(endDateText) { picked ->
                                endDateText = picked
                            }
                        }
                )
            }

            // Payment Account / Autopay Source Dropdown
            ExposedDropdownMenuBox(
                expanded = accountExpanded,
                onExpandedChange = { accountExpanded = !accountExpanded }
            ) {
                OutlinedTextField(
                    value = selectedAccount,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(stringResource(R.string.sub_field_payment_account)) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = accountExpanded) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                )
                ExposedDropdownMenu(
                    expanded = accountExpanded,
                    onDismissRequest = { accountExpanded = false }
                ) {
                    accountChoices.forEach { acc ->
                        DropdownMenuItem(
                            text = { Text(acc) },
                            onClick = {
                                selectedAccount = acc
                                accountExpanded = false
                            }
                        )
                    }
                }
            }

            // Reminder Toggle
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.NotificationsActive,
                            contentDescription = null,
                            tint = if (reminderEnabled) Color(0xFF10B981) else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.sub_field_reminder_title),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.sub_field_reminder_desc),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = reminderEnabled,
                        onCheckedChange = { reminderEnabled = it },
                        modifier = Modifier.testTag("sub_reminder_switch")
                    )
                }
            }

            // Notes
            OutlinedTextField(
                value = notesText,
                onValueChange = { notesText = it },
                label = { Text(stringResource(R.string.sub_field_notes)) },
                maxLines = 2,
                shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Done
                ),
                modifier = Modifier.fillMaxWidth()
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))

            // Save Button
            Button(
                onClick = {
                    val cleanName = nameText.trim()
                    if (cleanName.isBlank()) {
                        Toast.makeText(context, context.getString(R.string.sub_validation_name), Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    val parsedAmt = amountText.toDoubleOrNull()
                    if (parsedAmt == null || parsedAmt <= 0.0) {
                        Toast.makeText(context, context.getString(R.string.sub_validation_amount), Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    val customDaysVal = if (selectedCycleMode == -1) {
                        val d = customDaysText.toIntOrNull()
                        if (d == null || d !in 1..3650) {
                            Toast.makeText(context, context.getString(R.string.sub_validation_days), Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        d
                    } else 0
                    val cycleMonthsVal = if (selectedCycleMode > 0) selectedCycleMode else 1

                    onSave(
                        SubscriptionSaveRequest(
                            name = cleanName,
                            amount = parsedAmt,
                            cycleMonths = cycleMonthsVal,
                            customDays = customDaysVal,
                            startDate = startDateText,
                            endDate = endDateText,
                            brandId = initialBrand?.id.orEmpty(),
                            brandDomain = SubscriptionCatalog.normalizeDomain(domainText).ifBlank { initialBrand?.domain.orEmpty() },
                            category = effectiveCategory,
                            planName = planNameText.trim(),
                            paymentAccount = selectedAccount,
                            reminder = reminderEnabled,
                            notes = notesText.trim(),
                            customLogoLocalPath = customLogoLocalPath,
                            customLogoCloudUrl = customLogoCloudUrl
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("sub_save_button")
            ) {
                Text(
                    text = stringResource(R.string.sub_save_btn),
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
