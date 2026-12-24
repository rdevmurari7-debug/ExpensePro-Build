package com.rahuldevmurari.expensepro.ui.components

import android.Manifest
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import androidx.core.content.FileProvider
import coil.compose.rememberAsyncImagePainter
import com.rahuldevmurari.expensepro.R
import com.rahuldevmurari.expensepro.data.model.CategorySplit
import com.rahuldevmurari.expensepro.data.model.TransactionEntity
import com.rahuldevmurari.expensepro.data.model.TripWalletEntity
import com.rahuldevmurari.expensepro.util.DeviceHelpers
import com.rahuldevmurari.expensepro.util.DuplicateDetector
import com.rahuldevmurari.expensepro.util.ImageCompressorUtil
import com.rahuldevmurari.expensepro.util.LocationDetectResult
import com.rahuldevmurari.expensepro.util.MoneyAndDateUtils
import com.rahuldevmurari.expensepro.util.OfflineMediaSyncWorker
import com.rahuldevmurari.expensepro.util.ReceiptOcrHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

val EXPENSE_CATEGORIES = listOf(
    "🛒 Groceries", "🥦 Vegetables", "🍔 Dining & Fast Food", "🍿 Entertainment",
    "⛽ Petrol / Fuel", "🛠️ Vehicle Care", "🚖 Traveling", "💊 Medicine",
    "📚 Education & Fees", "💡 Utility Bills", "🏡 Rent & Maint.", "🗓️ All EMI",
    "💳 Credit-Card Bill", "🛡️ Insurance & Invest", "🛍️ Clothes & Personal", "📌 Misc / Other"
)

val INCOME_CATEGORIES = listOf(
    "💰 Salary Credit", "💰 Money In / Credit", "💸 Business Profit", "💵 Cash Added", "🔄 Bank Return"
)

val TRANSFER_CATEGORIES = listOf(
    "🏦 Self Bank Transfer", "💳 Credit Card Bill", "💸 Cash Withdrawal", "📱 Wallet Transfer"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddTransactionBottomSheet(
    editingTx: TransactionEntity?,
    prefilledDate: String? = null,
    prefilledScope: String = "personal",
    prefilledAmount: Double? = null,
    prefilledNote: String? = null,
    prefilledType: String? = null,
    onQuickJumpUdhaar: (() -> Unit)? = null,
    onQuickJumpSubscription: (() -> Unit)? = null,
    onQuickJumpScanBill: (() -> Unit)? = null,
    existingTransactions: List<TransactionEntity> = emptyList(),
    isBillOcrAllowed: Boolean = true,
    isDuplicateAlertAllowed: Boolean = true,
    onBillOcrLocked: (() -> Unit)? = null,
    onViewExistingTransaction: ((TransactionEntity) -> Unit)? = null,
    prefilledTripId: String? = null,
    availableTrips: List<TripWalletEntity> = emptyList(),
    onTripSelected: ((String?) -> Unit)? = null,
    onCategorySplitsChanged: ((List<CategorySplit>?) -> Unit)? = null,
    onTripSplitChanged: ((paidBy: String, splitBetween: List<String>?, splitMode: String, exactShares: Map<String, Double>?) -> Unit)? = null,
    customCategories: List<com.rahuldevmurari.expensepro.data.model.CustomCategoryEntity> = emptyList(),
    categoryRules: List<com.rahuldevmurari.expensepro.data.model.CategoryRuleEntity> = emptyList(),
    onSubcategoryChanged: ((String?) -> Unit)? = null,
    onOpenCategoriesManager: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    onSave: (
        id: String?,
        amount: Double,
        type: String,
        category: String,
        note: String,
        account: String,
        date: String,
        scope: String,
        tags: String,
        location: String,
        remarks: String,
        fuelVehicleName: String?,
        fuelOdometerKm: Double?,
        fuelQuantity: Double?,
        fuelUnit: String,
        receiptLocalFileName: String,
        receiptCloudUrl: String
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val todayStr = remember {
        SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
    }

    val initialFromAcc = remember(editingTx) {
        val rawAcc = editingTx?.account ?: "Cash"
        if (rawAcc.contains("->") || rawAcc.contains("→")) {
            rawAcc.split("->", "→").firstOrNull()?.trim()?.ifBlank { "Bank" } ?: "Bank"
        } else {
            rawAcc
        }
    }
    val initialToAcc = remember(editingTx) {
        val rawAcc = editingTx?.account ?: ""
        if (rawAcc.contains("->") || rawAcc.contains("→")) {
            rawAcc.split("->", "→").getOrNull(1)?.trim()?.ifBlank { "Cash" } ?: "Cash"
        } else {
            if (initialFromAcc == "Bank") "Cash" else "Bank"
        }
    }

    var selectedType by remember(editingTx, prefilledType) {
        mutableStateOf(editingTx?.type ?: prefilledType ?: "Expense")
    }
    var selectedTripId by remember(editingTx, prefilledTripId) {
        mutableStateOf(editingTx?.tripId ?: prefilledTripId)
    }
    var isSplitEnabled by remember(editingTx) {
        mutableStateOf(!editingTx?.categorySplits.isNullOrEmpty())
    }
    var splitDrafts by remember(editingTx) {
        val existing = editingTx?.categorySplits
        mutableStateOf(
            if (!existing.isNullOrEmpty() && existing.size >= 2) {
                existing.map { Triple(it.category, MoneyAndDateUtils.formatEditableDecimal(it.amount), it.note) }
            } else {
                listOf(
                    Triple(EXPENSE_CATEGORIES.getOrElse(0) { "Groceries" }, "", ""),
                    Triple(EXPENSE_CATEGORIES.getOrElse(1) { "Food" }, "", "")
                )
            }
        )
    }
    var splitErrorText by remember { mutableStateOf<String?>(null) }
    var splitDropdownIndex by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(selectedTripId) {
        onTripSelected?.invoke(selectedTripId)
    }
    LaunchedEffect(isSplitEnabled, splitDrafts, selectedType) {
        if (selectedType == "Expense" && isSplitEnabled) {
            val mapped = splitDrafts.mapNotNull { (c, a, n) ->
                val v = a.toDoubleOrNull() ?: 0.0
                if (c.isNotBlank() && v > 0.0) CategorySplit(category = c, amount = v, note = n.trim()) else null
            }
            onCategorySplitsChanged?.invoke(mapped.takeIf { it.size >= 2 })
        } else {
            onCategorySplitsChanged?.invoke(null)
        }
    }
    var amountText by remember(editingTx, prefilledAmount) {
        mutableStateOf(
            (editingTx?.amount ?: prefilledAmount)?.let {
                if (it > 0.0) MoneyAndDateUtils.formatEditableDecimal(it) else ""
            } ?: ""
        )
    }
    var noteText by remember(editingTx, prefilledNote) { mutableStateOf(editingTx?.note ?: prefilledNote ?: "") }
    var selectedAccount by remember(editingTx) { mutableStateOf(initialFromAcc) }
    var selectedToAccount by remember(editingTx) { mutableStateOf(initialToAcc) }
    var dateText by remember(editingTx, prefilledDate) {
        mutableStateOf(
            editingTx?.date ?: MoneyAndDateUtils.clampToTodayIso(prefilledDate ?: todayStr)
        )
    }
    var selectedScope by remember(editingTx, prefilledScope) {
        mutableStateOf(
            when {
                (editingTx?.scope ?: prefilledScope).equals("business", ignoreCase = true) -> "business"
                (editingTx?.scope ?: prefilledScope).equals("family", ignoreCase = true) ||
                    (editingTx?.scope ?: prefilledScope).equals("shared", ignoreCase = true) -> "family"
                else -> "personal"
            }
        )
    }
    var tripPaidBy by remember(editingTx) { mutableStateOf(editingTx?.paidByMember ?: "") }
    var tripSplitMembers by remember(editingTx) { mutableStateOf(editingTx?.splitBetweenMembers ?: emptyList()) }
    var tripSplitMode by remember(editingTx) { mutableStateOf(editingTx?.splitMode?.ifBlank { "EQUAL" } ?: "EQUAL") }
    var tripExactShareTexts by remember(editingTx) {
        mutableStateOf<Map<String, String>>(
            editingTx?.exactMemberShares?.mapValues { (_, v) ->
                if (v > 0.0) MoneyAndDateUtils.formatEditableDecimal(v) else ""
            } ?: emptyMap()
        )
    }
    LaunchedEffect(selectedTripId, availableTrips) {
        val activeMembers = availableTrips.firstOrNull { it.id == selectedTripId }?.members.orEmpty()
        if (activeMembers.isNotEmpty()) {
            if (tripPaidBy.isBlank() || tripPaidBy !in activeMembers) {
                tripPaidBy = activeMembers.first()
            }
            if (tripSplitMembers.isEmpty() || tripSplitMembers.none { it in activeMembers }) {
                tripSplitMembers = activeMembers
            } else {
                tripSplitMembers = tripSplitMembers.filter { it in activeMembers }
            }
        }
    }
    LaunchedEffect(selectedTripId, tripPaidBy, tripSplitMembers, tripSplitMode, tripExactShareTexts, selectedType) {
        val activeMembers = availableTrips.firstOrNull { it.id == selectedTripId }?.members.orEmpty()
        if (selectedType == "Expense" && !selectedTripId.isNullOrBlank() && activeMembers.isNotEmpty()) {
            val sharesMap = if (tripSplitMode == "EXACT") {
                tripSplitMembers.mapNotNull { m ->
                    val v = tripExactShareTexts[m]?.toDoubleOrNull() ?: 0.0
                    if (v > 0.0) m to v else null
                }.toMap().takeIf { it.isNotEmpty() }
            } else null
            onTripSplitChanged?.invoke(
                tripPaidBy,
                tripSplitMembers.takeIf { it.isNotEmpty() },
                tripSplitMode,
                sharesMap
            )
        } else {
            onTripSplitChanged?.invoke("", null, "EQUAL", null)
        }
    }

    val matchingCustomCategories = remember(customCategories, selectedType) {
        customCategories.filter {
            (selectedType == "Income" && it.type.equals("Income", ignoreCase = true)) ||
                (selectedType != "Income" && selectedType != "Transfer" && !it.type.equals("Income", ignoreCase = true))
        }.sortedBy { it.orderIndex }
    }
    val categories = remember(selectedType, matchingCustomCategories) {
        when (selectedType) {
            "Income" -> (INCOME_CATEGORIES + matchingCustomCategories.map { "${it.emoji} ${it.name}".trim() }).distinct()
            "Transfer" -> TRANSFER_CATEGORIES
            else -> (EXPENSE_CATEGORIES + matchingCustomCategories.map { "${it.emoji} ${it.name}".trim() }).distinct()
        }
    }

    var selectedCategory by remember(editingTx, selectedType) {
        mutableStateOf(editingTx?.category ?: categories.first())
    }
    var selectedSubcategory by remember(editingTx) {
        mutableStateOf(editingTx?.subcategory)
    }
    var userManuallyPickedCategory by remember(editingTx) {
        mutableStateOf(editingTx != null)
    }
    var matchedRuleBadge by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(selectedSubcategory) {
        onSubcategoryChanged?.invoke(selectedSubcategory?.takeIf { it.isNotBlank() })
    }

    LaunchedEffect(noteText, categoryRules, selectedType, userManuallyPickedCategory) {
        if (!userManuallyPickedCategory && editingTx == null && selectedType != "Transfer" && noteText.isNotBlank()) {
            val match = com.rahuldevmurari.expensepro.util.CategoryRuleMatcher.findBestMatch(noteText, categoryRules)
            if (match != null) {
                val matchedCat = categories.firstOrNull {
                    it.equals(match.category, ignoreCase = true) ||
                        it.substringAfter(" ").trim().equals(match.category, ignoreCase = true)
                } ?: match.category
                selectedCategory = matchedCat
                selectedSubcategory = match.subcategory?.takeIf { it.isNotBlank() }
                matchedRuleBadge = match.keyword
                if (match.scope.isNotBlank()) {
                    selectedScope = match.scope
                }
                if (match.account.isNotBlank()) {
                    selectedAccount = match.account
                }
            } else {
                matchedRuleBadge = null
            }
        }
    }

    val availableSubcategories = remember(selectedCategory, matchingCustomCategories) {
        matchingCustomCategories.firstOrNull {
            "${it.emoji} ${it.name}".trim().equals(selectedCategory, ignoreCase = true) ||
                it.name.equals(selectedCategory, ignoreCase = true) ||
                it.name.equals(selectedCategory.substringAfter(" ").trim(), ignoreCase = true)
        }?.subcategories.orEmpty()
    }

    var showTagsField by remember(editingTx) { mutableStateOf(!editingTx?.tags.isNullOrEmpty()) }
    var tagsText by remember(editingTx) { mutableStateOf(editingTx?.tags ?: "") }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showLocationField by remember(editingTx) { mutableStateOf(!editingTx?.location.isNullOrEmpty()) }
    var locationText by remember(editingTx) { mutableStateOf(editingTx?.location ?: "") }
    var isDetectingLocation by remember { mutableStateOf(false) }

    fun triggerGpsDetection() {
        if (isDetectingLocation) return
        scope.launch {
            isDetectingLocation = true
            when (val res = DeviceHelpers.detectCurrentAreaOrCity(context)) {
                is LocationDetectResult.Success -> {
                    locationText = res.locationText
                    Toast.makeText(context, "Location detected: ${res.locationText}", Toast.LENGTH_SHORT).show()
                }
                is LocationDetectResult.Error -> {
                    Toast.makeText(context, res.message, Toast.LENGTH_SHORT).show()
                }
            }
            isDetectingLocation = false
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
                DeviceHelpers.hasLocationPermission(context)
        if (granted) {
            triggerGpsDetection()
        } else {
            Toast.makeText(
                context,
                "Location permission denied. You can still type location manually.",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    var showRemarksField by remember(editingTx) { mutableStateOf(!editingTx?.remarks.isNullOrEmpty()) }
    var remarksText by remember(editingTx) { mutableStateOf(editingTx?.remarks ?: "") }

    // Optional Vehicle Fuel & Mileage state (shown for Petrol/Fuel/CNG/Vehicle expenses)
    var fuelVehicleText by remember(editingTx) { mutableStateOf("") }
    var fuelOdoText by remember(editingTx) { mutableStateOf("") }
    var fuelQtyText by remember(editingTx) { mutableStateOf("") }
    var fuelUnit by remember(editingTx) { mutableStateOf("L") }

    val isFuelCategory = selectedType == "Expense" && (
        selectedCategory.contains("Petrol", ignoreCase = true) ||
            selectedCategory.contains("Fuel", ignoreCase = true) ||
            selectedCategory.contains("CNG", ignoreCase = true) ||
            selectedCategory.contains("Vehicle", ignoreCase = true)
    )

    var isCategoryDropdownExpanded by remember { mutableStateOf(false) }
    var isAccountDropdownExpanded by remember { mutableStateOf(false) }
    var isToAccountDropdownExpanded by remember { mutableStateOf(false) }

    // v4.2 Bill / Receipt OCR state
    var receiptLocalFileName by remember(editingTx) { mutableStateOf(editingTx?.receiptLocalFileName.orEmpty()) }
    var receiptCloudUrl by remember(editingTx) { mutableStateOf(editingTx?.receiptCloudUrl.orEmpty()) }
    var receiptSizeLabel by remember { mutableStateOf("") }
    var isScanningReceipt by remember { mutableStateOf(false) }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }

    // v4.2 Duplicate Alert state
    var duplicateMatch by remember { mutableStateOf<TransactionEntity?>(null) }
    var viewingExistingTx by remember { mutableStateOf<TransactionEntity?>(null) }

    fun handleReceiptImageUri(uri: Uri) {
        if (isScanningReceipt) return
        scope.launch {
            isScanningReceipt = true
            try {
                val baseName = "rcpt_${System.currentTimeMillis()}"
                val saved = withContext(Dispatchers.IO) {
                    ImageCompressorUtil.compressAndSaveImageUri(
                        context = context,
                        sourceUri = uri,
                        module = OfflineMediaSyncWorker.MODULE_RECEIPTS,
                        targetBaseName = baseName
                    )
                }
                if (saved != null) {
                    receiptLocalFileName = saved.fileName
                    receiptSizeLabel = "${(saved.sizeBytes / 1024L).coerceAtLeast(1L)} KB"
                    val extracted = ReceiptOcrHelper.extractFromFile(saved.file)
                    var filledAny = false
                    if (extracted.amount != null && extracted.amount > 0.0) {
                        amountText = MoneyAndDateUtils.formatEditableDecimal(extracted.amount)
                        filledAny = true
                    }
                    var clampedFutureOcrDate = false
                    if (extracted.dateIso.isNotBlank()) {
                        if (MoneyAndDateUtils.isFutureIsoDate(extracted.dateIso)) {
                            dateText = todayStr
                            clampedFutureOcrDate = true
                        } else {
                            dateText = extracted.dateIso
                        }
                        filledAny = true
                    }
                    if (extracted.merchantOrNote.isNotBlank()) {
                        noteText = extracted.merchantOrNote
                        filledAny = true
                    }
                    if (extracted.suggestedCategory.isNotBlank() && selectedType == "Expense" && categories.contains(extracted.suggestedCategory)) {
                        selectedCategory = extracted.suggestedCategory
                        filledAny = true
                    }
                    if (extracted.merchantOrNote.isNotBlank() && selectedType != "Transfer") {
                        val ruleMatch = com.rahuldevmurari.expensepro.util.CategoryRuleMatcher.findBestMatch(extracted.merchantOrNote, categoryRules)
                        if (ruleMatch != null) {
                            selectedCategory = categories.firstOrNull {
                                it.equals(ruleMatch.category, ignoreCase = true) ||
                                    it.substringAfter(" ").trim().equals(ruleMatch.category, ignoreCase = true)
                            } ?: ruleMatch.category
                            selectedSubcategory = ruleMatch.subcategory?.takeIf { it.isNotBlank() }
                            matchedRuleBadge = ruleMatch.keyword
                            filledAny = true
                        }
                    }
                    val toastRes = when {
                        clampedFutureOcrDate -> R.string.ocr_future_date_clamped
                        filledAny -> R.string.ocr_autofilled
                        else -> R.string.ocr_no_fields
                    }
                    Toast.makeText(context, context.getString(toastRes), Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, context.getString(R.string.ocr_failed), Toast.LENGTH_SHORT).show()
                }
            } catch (_: Exception) {
                Toast.makeText(context, context.getString(R.string.ocr_failed), Toast.LENGTH_SHORT).show()
            } finally {
                isScanningReceipt = false
            }
        }
    }

    val receiptGalleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            handleReceiptImageUri(uri)
        }
    }

    val receiptCameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val file = pendingCameraFile
        if (success && file != null && file.exists() && file.length() > 0L) {
            handleReceiptImageUri(Uri.fromFile(file))
        }
        pendingCameraFile = null
    }

    fun launchReceiptCamera() {
        if (!isBillOcrAllowed) {
            onBillOcrLocked?.invoke()
            return
        }
        try {
            val cacheDir = File(context.cacheDir, "ocr_cam").apply { if (!exists()) mkdirs() }
            val photoFile = File(cacheDir, "bill_${System.currentTimeMillis()}.jpg")
            pendingCameraFile = photoFile
            val photoUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                photoFile
            )
            receiptCameraLauncher.launch(photoUri)
        } catch (_: Exception) {
            pendingCameraFile = null
            Toast.makeText(context, context.getString(R.string.ocr_camera_unavailable), Toast.LENGTH_SHORT).show()
        }
    }

    fun launchReceiptGallery() {
        if (!isBillOcrAllowed) {
            onBillOcrLocked?.invoke()
            return
        }
        receiptGalleryLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    fun commitSave(amt: Double) {
        if (MoneyAndDateUtils.isFutureIsoDate(dateText)) {
            Toast.makeText(
                context,
                context.getString(R.string.tx_future_date_error),
                Toast.LENGTH_SHORT
            ).show()
            return
        }
        val finalAccount = if (selectedType == "Transfer") {
            "$selectedAccount -> $selectedToAccount"
        } else {
            selectedAccount
        }
        val parsedOdo = if (isFuelCategory) fuelOdoText.toDoubleOrNull() else null
        val parsedQty = if (isFuelCategory) fuelQtyText.toDoubleOrNull() else null
        val parsedVehicle = if (isFuelCategory && fuelVehicleText.isNotBlank()) fuelVehicleText.trim() else null
        onSave(
            editingTx?.id,
            amt,
            selectedType,
            selectedCategory,
            noteText,
            finalAccount,
            dateText,
            selectedScope,
            tagsText,
            locationText,
            remarksText,
            parsedVehicle,
            parsedOdo,
            parsedQty,
            fuelUnit,
            receiptLocalFileName,
            receiptCloudUrl
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = 12.dp)
                    .width(44.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.outlineVariant)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp)
                .verticalScroll(rememberScrollState())
        ) {
            // Type Switcher: Debit, Credit, Transfer
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf("Expense" to "Debit", "Income" to "Credit", "Transfer" to "Transfer").forEach { (typeVal, label) ->
                    val isSelected = selectedType == typeVal
                    val activeBg = when (typeVal) {
                        "Expense" -> Color(0xFFEF4444)
                        "Income" -> Color(0xFF10B981)
                        else -> Color(0xFF3B82F6)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSelected) activeBg else Color.Transparent)
                            .clickable {
                                selectedType = typeVal
                                selectedCategory = when (typeVal) {
                                    "Income" -> INCOME_CATEGORIES.first()
                                    "Transfer" -> {
                                        if (selectedAccount == "Cash") {
                                            selectedAccount = "Bank"
                                            selectedToAccount = "Cash"
                                        } else if (selectedAccount == selectedToAccount) {
                                            selectedToAccount = if (selectedAccount == "Bank") "Cash" else "Bank"
                                        }
                                        TRANSFER_CATEGORIES.first()
                                    }
                                    else -> EXPENSE_CATEGORIES.first()
                                }
                            }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }
            }

            if (editingTx == null && (onQuickJumpUdhaar != null || onQuickJumpSubscription != null || onQuickJumpScanBill != null)) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.quick_add_switch_label),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp
                    )
                    if (onQuickJumpUdhaar != null) {
                        AssistChip(
                            onClick = onQuickJumpUdhaar,
                            label = {
                                Text(
                                    text = stringResource(R.string.quick_add_udhaar),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Handshake,
                                    contentDescription = null,
                                    tint = Color(0xFF10B981),
                                    modifier = Modifier.size(15.dp)
                                )
                            },
                            modifier = Modifier.testTag("tx_sheet_jump_udhaar")
                        )
                    }
                    if (onQuickJumpSubscription != null) {
                        AssistChip(
                            onClick = onQuickJumpSubscription,
                            label = {
                                Text(
                                    text = stringResource(R.string.quick_add_subscription),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Subscriptions,
                                    contentDescription = null,
                                    tint = Color(0xFF8B5CF6),
                                    modifier = Modifier.size(15.dp)
                                )
                            },
                            modifier = Modifier.testTag("tx_sheet_jump_subscription")
                        )
                    }
                    if (onQuickJumpScanBill != null) {
                        AssistChip(
                            onClick = onQuickJumpScanBill,
                            label = {
                                Text(
                                    text = stringResource(R.string.quick_add_scan_bill),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.DocumentScanner,
                                    contentDescription = null,
                                    tint = Color(0xFFF59E0B),
                                    modifier = Modifier.size(15.dp)
                                )
                            },
                            modifier = Modifier.testTag("tx_sheet_jump_scan_bill")
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // v4.2 Scan Bill / Receipt OCR Bar (Camera FileProvider + Gallery Photo Picker)
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.38f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tx_scan_bill_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ReceiptLong,
                                contentDescription = stringResource(R.string.ocr_scan_bill_btn),
                                tint = Color(0xFFF59E0B),
                                modifier = Modifier.size(18.dp)
                            )
                            Column {
                                Text(
                                    text = stringResource(R.string.ocr_scan_bill_btn),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (isScanningReceipt) {
                                        stringResource(R.string.ocr_scanning)
                                    } else {
                                        stringResource(R.string.ocr_scan_bill_sub)
                                    },
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 10.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (isScanningReceipt) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = Color(0xFFF59E0B)
                            )
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                AssistChip(
                                    onClick = { launchReceiptCamera() },
                                    label = {
                                        Text(
                                            text = stringResource(R.string.ocr_camera),
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.PhotoCamera,
                                            contentDescription = stringResource(R.string.ocr_camera),
                                            modifier = Modifier.size(14.dp)
                                        )
                                    },
                                    modifier = Modifier.testTag("tx_ocr_camera_btn")
                                )
                                AssistChip(
                                    onClick = { launchReceiptGallery() },
                                    label = {
                                        Text(
                                            text = stringResource(R.string.ocr_gallery),
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.PhotoLibrary,
                                            contentDescription = stringResource(R.string.ocr_gallery),
                                            modifier = Modifier.size(14.dp)
                                        )
                                    },
                                    modifier = Modifier.testTag("tx_ocr_gallery_btn")
                                )
                            }
                        }
                    }

                    if (receiptLocalFileName.isNotBlank() || receiptCloudUrl.isNotBlank()) {
                        val previewFile = remember(receiptLocalFileName) {
                            if (receiptLocalFileName.isNotBlank()) {
                                ImageCompressorUtil.getAttachmentFile(
                                    context,
                                    OfflineMediaSyncWorker.MODULE_RECEIPTS,
                                    receiptLocalFileName
                                )
                            } else null
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            val painterModel: Any? = previewFile ?: receiptCloudUrl.takeIf { it.isNotBlank() }
                            if (painterModel != null) {
                                Image(
                                    painter = rememberAsyncImagePainter(model = painterModel),
                                    contentDescription = stringResource(R.string.ocr_receipt_attached, receiptSizeLabel.ifBlank { "Cloud" }),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                )
                            }
                            Text(
                                text = stringResource(
                                    R.string.ocr_receipt_attached,
                                    receiptSizeLabel.ifBlank { "OK" }
                                ),
                                color = Color(0xFF10B981),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            TextButton(
                                onClick = {
                                    receiptLocalFileName = ""
                                    receiptCloudUrl = ""
                                    receiptSizeLabel = ""
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.ocr_remove_receipt),
                                    color = Color(0xFFEF4444),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Amount Input Card
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(14.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "₹",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(end = 12.dp)
                    )
                    TextField(
                        value = amountText,
                        onValueChange = { amountText = MoneyAndDateUtils.sanitizeDecimalInput(it) },
                        placeholder = { Text("0.00", color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f), fontSize = 24.sp, fontWeight = FontWeight.Bold) },
                        keyboardOptions = KeyboardOptions(
                            capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                            autoCorrectEnabled = false,
                            keyboardType = KeyboardType.Decimal,
                            imeAction = androidx.compose.ui.text.input.ImeAction.Next
                        ),
                        singleLine = true,
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent
                        ),
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Note / Merchant Input
            OutlinedTextField(
                value = noteText,
                onValueChange = { noteText = it },
                label = { Text("Merchant / Item note (e.g. Zomato Burger)", color = MaterialTheme.colorScheme.onSurfaceVariant) },
                leadingIcon = { Icon(Icons.Default.Notes, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color(0xFF3B82F6),
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(12.dp))

            if (selectedType == "Transfer") {
                // Date Picker full width for Transfer
                DatePickerField(
                    date = dateText,
                    onDateChange = { dateText = it },
                    label = "Transfer Date (Tap to Pick)",
                    modifier = Modifier.fillMaxWidth(),
                    maxDateMillis = MoneyAndDateUtils.todayEndMillis()
                )

                Spacer(modifier = Modifier.height(12.dp))

                // From Account -> To Account Row (fixes missing money on Transfer!)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // From Account (- Minus) — entire box clickable
                    ClickableSelectorBox(
                        value = selectedAccount,
                        label = "From Account (-)",
                        labelColor = Color(0xFFEF4444),
                        borderColor = MaterialTheme.colorScheme.outline,
                        testTagName = "from_account_selector_box",
                        onClick = { isAccountDropdownExpanded = true },
                        modifier = Modifier.weight(1f)
                    )

                    Icon(
                        imageVector = Icons.Default.ArrowForward,
                        contentDescription = "Transfer To",
                        tint = Color(0xFF3B82F6),
                        modifier = Modifier.padding(top = 6.dp).size(20.dp)
                    )

                    // To Account (+ Plus) — entire box clickable
                    ClickableSelectorBox(
                        value = selectedToAccount,
                        label = "To Account (+)",
                        labelColor = Color(0xFF10B981),
                        borderColor = MaterialTheme.colorScheme.outline,
                        testTagName = "to_account_selector_box",
                        onClick = { isToAccountDropdownExpanded = true },
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                // Date and Single Account Row for Expense / Income
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Date field with mini calendar picker
                    DatePickerField(
                        date = dateText,
                        onDateChange = { dateText = it },
                        label = "Date (Tap to Pick)",
                        modifier = Modifier.weight(1f),
                        maxDateMillis = MoneyAndDateUtils.todayEndMillis()
                    )

                    // Account field (Cash, Bank, Credit Card) — entire box clickable
                    ClickableSelectorBox(
                        value = selectedAccount,
                        label = "Account",
                        labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        borderColor = MaterialTheme.colorScheme.outline,
                        testTagName = "account_selector_box",
                        onClick = { isAccountDropdownExpanded = true },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Category Selector — entire box clickable, opens clean 2-column grid dialog
            ClickableSelectorBox(
                value = if (!selectedSubcategory.isNullOrBlank()) "$selectedCategory › $selectedSubcategory" else selectedCategory,
                label = "Category",
                labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                borderColor = MaterialTheme.colorScheme.outline,
                testTagName = "category_selector_box",
                onClick = { isCategoryDropdownExpanded = true },
                modifier = Modifier.fillMaxWidth()
            )

            if (matchedRuleBadge != null || onOpenCategoriesManager != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (matchedRuleBadge != null) {
                        Text(
                            text = "Auto-matched: \"$matchedRuleBadge\"",
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                    if (onOpenCategoriesManager != null && selectedType != "Transfer") {
                        TextButton(
                            onClick = onOpenCategoriesManager,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.testTag("tx_manage_categories_btn")
                        ) {
                            Text(
                                text = "Manage",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            if (availableSubcategories.isNotEmpty() && selectedType != "Transfer") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    availableSubcategories.forEach { sub ->
                        val sel = selectedSubcategory.equals(sub, ignoreCase = true)
                        FilterChip(
                            selected = sel,
                            onClick = { selectedSubcategory = if (sel) null else sub },
                            label = { Text(sub, fontSize = 11.sp, maxLines = 1) },
                            modifier = Modifier.testTag("tx_subcategory_chip_${sub.lowercase()}")
                        )
                    }
                }
            }

            // Optional Fuel & Mileage inputs for Petrol / Fuel / CNG / Vehicle expenses
            if (isFuelCategory) {
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(14.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.LocalGasStation,
                                contentDescription = null,
                                tint = Color(0xFFF59E0B),
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Fuel & Mileage Log (Optional)",
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        OutlinedTextField(
                            value = fuelVehicleText,
                            onValueChange = { fuelVehicleText = it },
                            label = { Text("Vehicle Name (e.g. WagonR CNG, Activa)", fontSize = 11.sp) },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("tx_fuel_vehicle_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = fuelOdoText,
                                onValueChange = { fuelOdoText = MoneyAndDateUtils.sanitizeDecimalInput(it) },
                                label = { Text("Odometer (km)", fontSize = 11.sp) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                                    autoCorrectEnabled = false,
                                    keyboardType = KeyboardType.Decimal,
                                    imeAction = androidx.compose.ui.text.input.ImeAction.Next
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("tx_fuel_odo_input")
                            )
                            OutlinedTextField(
                                value = fuelQtyText,
                                onValueChange = { fuelQtyText = MoneyAndDateUtils.sanitizeDecimalInput(it) },
                                label = { Text("Fuel ($fuelUnit)", fontSize = 11.sp) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                                    autoCorrectEnabled = false,
                                    keyboardType = KeyboardType.Decimal,
                                    imeAction = androidx.compose.ui.text.input.ImeAction.Done
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("tx_fuel_qty_input")
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Unit:",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            listOf("L" to "Litres (L)", "kg" to "CNG (kg)").forEach { (uVal, uLabel) ->
                                FilterChip(
                                    selected = fuelUnit == uVal,
                                    onClick = { fuelUnit = uVal },
                                    label = { Text(uLabel, fontSize = 11.sp, maxLines = 1, softWrap = false) }
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Visibility (3-Way Scope: Personal / Family / Business)
            val isFamilySelected = selectedScope.equals("family", ignoreCase = true) || selectedScope.equals("shared", ignoreCase = true)
            val isBusinessSelected = selectedScope.equals("business", ignoreCase = true)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    Triple("personal", stringResource(R.string.scope_personal_label), Color(0xFF2563EB)),
                    Triple("family", stringResource(R.string.scope_family_label), Color(0xFF10B981)),
                    Triple("business", stringResource(R.string.scope_business_label), Color(0xFFF59E0B))
                ).forEach { (scVal, scLabel, accent) ->
                    val isSel = when (scVal) {
                        "family" -> isFamilySelected
                        "business" -> isBusinessSelected
                        else -> !isFamilySelected && !isBusinessSelected
                    }
                    Surface(
                        color = if (isSel) accent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, if (isSel) accent else MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clickable { selectedScope = scVal }
                            .testTag("tx_scope_$scVal")
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = scLabel,
                                color = if (isSel) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (isFamilySelected) {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = remarksText,
                    onValueChange = { remarksText = it },
                    label = { Text("Spent / Added By (e.g. Husband, Wife, Partner)", fontSize = 11.sp) },
                    placeholder = { Text("Leave blank to use your name automatically", fontSize = 11.sp) },
                    leadingIcon = { Icon(Icons.Default.Person, contentDescription = null, tint = Color(0xFF2563EB)) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFF2563EB),
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Extra Metadata Toggle Pills
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = showTagsField,
                    onClick = { showTagsField = !showTagsField },
                    label = { Text("# Tags", fontSize = 10.sp, maxLines = 1) },
                    leadingIcon = { Icon(Icons.Default.Tag, contentDescription = null, modifier = Modifier.size(13.dp)) },
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = showLocationField,
                    onClick = { showLocationField = !showLocationField },
                    label = { Text("Location", fontSize = 10.sp, maxLines = 1) },
                    leadingIcon = { Icon(Icons.Default.LocationOn, contentDescription = null, modifier = Modifier.size(13.dp)) },
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = showRemarksField,
                    onClick = { showRemarksField = !showRemarksField },
                    label = { Text("Remarks", fontSize = 10.sp, maxLines = 1) },
                    leadingIcon = { Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(13.dp)) },
                    modifier = Modifier.weight(1f)
                )
            }

            if (showTagsField) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = tagsText,
                    onValueChange = { tagsText = it },
                    placeholder = { Text("#trip, #work, #party", color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFF3B82F6),
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (showLocationField) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = locationText,
                        onValueChange = { locationText = it },
                        placeholder = {
                            Text(
                                "Location (e.g. Andheri, Mumbai)",
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                fontSize = 13.sp
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.LocationOn,
                                contentDescription = "Location",
                                tint = Color(0xFF3B82F6),
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFF3B82F6),
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tx_location_input")
                    )

                    FilledTonalIconButton(
                        onClick = {
                            if (DeviceHelpers.hasLocationPermission(context)) {
                                triggerGpsDetection()
                            } else {
                                locationPermissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            }
                        },
                        enabled = !isDetectingLocation,
                        shape = RoundedCornerShape(12.dp),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = Color(0xFF2563EB).copy(alpha = 0.14f),
                            contentColor = Color(0xFF2563EB)
                        ),
                        modifier = Modifier
                            .size(52.dp)
                            .testTag("detect_gps_location_button")
                    ) {
                        if (isDetectingLocation) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = Color(0xFF2563EB)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.MyLocation,
                                contentDescription = "Detect GPS Location",
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }

            if (showRemarksField) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = remarksText,
                    onValueChange = { remarksText = it },
                    placeholder = { Text("📝 Extra notes / details", color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFF3B82F6),
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Trip / Event Tag Selector (optional)
            val activeTrips = remember(availableTrips, selectedTripId) {
                availableTrips.filter { it.status == "Active" || it.id == selectedTripId }
            }
            if (activeTrips.isNotEmpty() && selectedType == "Expense") {
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = stringResource(R.string.trip_tag_label),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedTripId == null,
                        onClick = { selectedTripId = null },
                        label = { Text(stringResource(R.string.trip_tag_none), fontSize = 12.sp) },
                        modifier = Modifier.testTag("tx_trip_chip_none")
                    )
                    activeTrips.forEach { trip ->
                        FilterChip(
                            selected = selectedTripId == trip.id,
                            onClick = { selectedTripId = if (selectedTripId == trip.id) null else trip.id },
                            label = { Text(trip.title, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            leadingIcon = { Icon(Icons.Default.Luggage, null, modifier = Modifier.size(15.dp)) },
                            modifier = Modifier.testTag("tx_trip_chip_${trip.id}")
                        )
                    }
                }

                val selectedTripObj = activeTrips.firstOrNull { it.id == selectedTripId }
                val tripMembers = selectedTripObj?.members.orEmpty()
                if (selectedTripObj != null && tripMembers.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF0D9488).copy(alpha = 0.08f),
                        border = BorderStroke(1.dp, Color(0xFF0D9488).copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.trip_split_paid_by_label),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0D9488)
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                tripMembers.forEach { m ->
                                    FilterChip(
                                        selected = tripPaidBy == m,
                                        onClick = { tripPaidBy = m },
                                        label = { Text(m, fontSize = 11.sp, maxLines = 1) },
                                        modifier = Modifier.testTag("tx_trip_paid_by_$m")
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.trip_split_between_label),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FilterChip(
                                        selected = tripSplitMode == "EQUAL",
                                        onClick = { tripSplitMode = "EQUAL" },
                                        label = { Text(stringResource(R.string.trip_split_equal), fontSize = 11.sp) },
                                        modifier = Modifier.testTag("tx_trip_split_equal")
                                    )
                                    FilterChip(
                                        selected = tripSplitMode == "EXACT",
                                        onClick = { tripSplitMode = "EXACT" },
                                        label = { Text(stringResource(R.string.trip_split_exact), fontSize = 11.sp) },
                                        modifier = Modifier.testTag("tx_trip_split_exact")
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                tripMembers.forEach { m ->
                                    val isIn = m in tripSplitMembers
                                    FilterChip(
                                        selected = isIn,
                                        onClick = {
                                            tripSplitMembers = if (isIn && tripSplitMembers.size > 1) {
                                                tripSplitMembers - m
                                            } else if (!isIn) {
                                                tripSplitMembers + m
                                            } else {
                                                tripSplitMembers
                                            }
                                        },
                                        label = { Text(m, fontSize = 11.sp, maxLines = 1) },
                                        modifier = Modifier.testTag("tx_trip_split_member_$m")
                                    )
                                }
                            }

                            if (tripSplitMode == "EXACT") {
                                tripSplitMembers.forEach { m ->
                                    OutlinedTextField(
                                        value = tripExactShareTexts[m].orEmpty(),
                                        onValueChange = { raw ->
                                            tripExactShareTexts = tripExactShareTexts + (m to MoneyAndDateUtils.sanitizeDecimalInput(raw))
                                        },
                                        label = { Text("$m (₹)", fontSize = 11.sp) },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("tx_trip_exact_$m")
                                    )
                                }
                                val totalAmt = amountText.toDoubleOrNull() ?: 0.0
                                val exactSum = tripSplitMembers.sumOf { tripExactShareTexts[it]?.toDoubleOrNull() ?: 0.0 }
                                if (totalAmt > 0.0) {
                                    val diff = totalAmt - exactSum
                                    Text(
                                        text = stringResource(
                                            R.string.trip_split_exact_status,
                                            formatInr(exactSum),
                                            formatInr(diff)
                                        ),
                                        fontSize = 11.sp,
                                        color = if (kotlin.math.abs(diff) <= 0.05) Color(0xFF10B981) else Color(0xFFEF4444),
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Feature 1: 1 Bill -> Multi-Category Split (Expense/Debit only)
            if (selectedType == "Expense") {
                val totalBill = amountText.toDoubleOrNull() ?: 0.0
                val assignedSum = splitDrafts.sumOf { it.second.toDoubleOrNull() ?: 0.0 }
                val remaining = totalBill - assignedSum
                val isMatched = totalBill > 0.0 && kotlin.math.abs(remaining) <= 0.01

                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(
                        1.dp,
                        if (isSplitEnabled && !isMatched && totalBill > 0.0) Color(0xFFEF4444).copy(alpha = 0.6f)
                        else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.CallSplit, null, tint = Color(0xFF0284C7), modifier = Modifier.size(18.dp))
                                Text(
                                    text = stringResource(R.string.tx_split_toggle),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Switch(
                                checked = isSplitEnabled,
                                onCheckedChange = { checked ->
                                    isSplitEnabled = checked
                                    splitErrorText = null
                                    if (checked && splitDrafts.size < 2) {
                                        splitDrafts = listOf(
                                            Triple(selectedCategory, if (totalBill > 0) "" else "", ""),
                                            Triple(EXPENSE_CATEGORIES.firstOrNull { it != selectedCategory } ?: "Food", "", "")
                                        )
                                    }
                                },
                                modifier = Modifier.testTag("tx_split_toggle_switch")
                            )
                        }

                        if (isSplitEnabled) {
                            // Live assigned/remaining bar
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(
                                        R.string.tx_split_assigned_of,
                                        formatInr(assignedSum),
                                        formatInr(totalBill)
                                    ),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = when {
                                        isMatched -> stringResource(R.string.tx_split_matched)
                                        remaining > 0.01 -> stringResource(R.string.tx_split_remaining, formatInr(remaining))
                                        else -> stringResource(R.string.tx_split_over, formatInr(-remaining))
                                    },
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = when {
                                        isMatched -> Color(0xFF059669)
                                        remaining > 0.01 -> Color(0xFFD97706)
                                        else -> Color(0xFFDC2626)
                                    }
                                )
                            }

                            splitDrafts.forEachIndexed { idx, row ->
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(modifier = Modifier.weight(1.3f)) {
                                            OutlinedButton(
                                                onClick = { splitDropdownIndex = idx },
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                                modifier = Modifier.fillMaxWidth().height(48.dp)
                                            ) {
                                                Text(
                                                    text = row.first,
                                                    fontSize = 11.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Icon(Icons.Default.ArrowDropDown, null, modifier = Modifier.size(16.dp))
                                            }
                                            DropdownMenu(
                                                expanded = splitDropdownIndex == idx,
                                                onDismissRequest = { splitDropdownIndex = null }
                                            ) {
                                                EXPENSE_CATEGORIES.forEach { catOption ->
                                                    DropdownMenuItem(
                                                        text = { Text(catOption, fontSize = 13.sp) },
                                                        onClick = {
                                                            splitDrafts = splitDrafts.toMutableList().apply {
                                                                this[idx] = row.copy(first = catOption)
                                                            }
                                                            splitDropdownIndex = null
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                        OutlinedTextField(
                                            value = row.second,
                                            onValueChange = { raw ->
                                                val clean = MoneyAndDateUtils.sanitizeDecimalInput(raw)
                                                splitDrafts = splitDrafts.toMutableList().apply {
                                                    this[idx] = row.copy(second = clean)
                                                }
                                                splitErrorText = null
                                            },
                                            placeholder = { Text(stringResource(R.string.tx_split_row_amount), fontSize = 11.sp) },
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            modifier = Modifier.weight(1f).testTag("tx_split_amt_$idx")
                                        )
                                        if (splitDrafts.size > 2) {
                                            IconButton(
                                                onClick = {
                                                    splitDrafts = splitDrafts.toMutableList().apply { removeAt(idx) }
                                                    splitErrorText = null
                                                },
                                                modifier = Modifier.size(48.dp)
                                            ) {
                                                Icon(Icons.Default.Close, contentDescription = "Remove", tint = Color(0xFFEF4444), modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                    OutlinedTextField(
                                        value = row.third,
                                        onValueChange = { n ->
                                            splitDrafts = splitDrafts.toMutableList().apply {
                                                this[idx] = row.copy(third = n.take(60))
                                            }
                                        },
                                        placeholder = { Text(stringResource(R.string.tx_split_row_note), fontSize = 11.sp) },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (splitDrafts.size < 5) {
                                    TextButton(
                                        onClick = {
                                            val used = splitDrafts.map { it.first }.toSet()
                                            val nextCat = EXPENSE_CATEGORIES.firstOrNull { it !in used } ?: EXPENSE_CATEGORIES.first()
                                            splitDrafts = splitDrafts + Triple(nextCat, "", "")
                                        },
                                        modifier = Modifier.testTag("tx_split_add_row_btn")
                                    ) {
                                        Text(stringResource(R.string.tx_split_add_row), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                                Spacer(Modifier.weight(1f))
                                if (remaining > 0.01) {
                                    FilledTonalButton(
                                        onClick = {
                                            val targetIdx = splitDrafts.indexOfLast { it.second.isBlank() || (it.second.toDoubleOrNull() ?: 0.0) == 0.0 }
                                                .takeIf { it >= 0 } ?: splitDrafts.lastIndex
                                            val curVal = splitDrafts[targetIdx].second.toDoubleOrNull() ?: 0.0
                                            val filled = MoneyAndDateUtils.formatEditableDecimal(curVal + remaining)
                                            splitDrafts = splitDrafts.toMutableList().apply {
                                                this[targetIdx] = this[targetIdx].copy(second = filled)
                                            }
                                            splitErrorText = null
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier.testTag("tx_split_fill_remaining_btn")
                                    ) {
                                        Text(stringResource(R.string.tx_split_fill_remaining), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            splitErrorText?.let { err ->
                                Text(err, color = Color(0xFFDC2626), fontSize = 11.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Save Button
            val saveBtnColor = when (selectedType) {
                "Expense" -> Color(0xFFEF4444)
                "Income" -> Color(0xFF10B981)
                else -> Color(0xFF3B82F6)
            }

            Button(
                onClick = {
                    val amt = amountText.toDoubleOrNull()
                    if (amt != null && amt > 0) {
                        if (MoneyAndDateUtils.isFutureIsoDate(dateText)) {
                            Toast.makeText(
                                context,
                                context.getString(R.string.tx_future_date_error),
                                Toast.LENGTH_SHORT
                            ).show()
                            return@Button
                        }
                        if (selectedType == "Expense" && isSplitEnabled) {
                            val assigned = splitDrafts.sumOf { it.second.toDoubleOrNull() ?: 0.0 }
                            val validCount = splitDrafts.count { (it.second.toDoubleOrNull() ?: 0.0) > 0.0 }
                            if (validCount < 2 || kotlin.math.abs(assigned - amt) > 0.01) {
                                splitErrorText = context.getString(R.string.tx_split_validation_mismatch, formatInr(amt))
                                return@Button
                            }
                            onCategorySplitsChanged?.invoke(
                                splitDrafts.mapNotNull { (c, a, n) ->
                                    val v = a.toDoubleOrNull() ?: 0.0
                                    if (c.isNotBlank() && v > 0.0) CategorySplit(c, v, n.trim()) else null
                                }
                            )
                        } else {
                            onCategorySplitsChanged?.invoke(null)
                        }
                        val finalAccount = if (selectedType == "Transfer") {
                            "$selectedAccount -> $selectedToAccount"
                        } else {
                            selectedAccount
                        }
                        val foundDup = if (editingTx == null && isDuplicateAlertAllowed && existingTransactions.isNotEmpty()) {
                            DuplicateDetector.findDuplicate(
                                existingTransactions = existingTransactions,
                                amount = amt,
                                date = dateText,
                                type = selectedType,
                                account = finalAccount,
                                note = noteText,
                                excludeId = editingTx?.id
                            )
                        } else null

                        if (foundDup != null) {
                            duplicateMatch = foundDup
                        } else {
                            commitSave(amt)
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = saveBtnColor),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Text(
                    text = if (editingTx != null) stringResource(R.string.tx_update_button) else stringResource(R.string.tx_save_button),
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
            }
        }
    }

    // Modern Account Selector Dialog
    if (isAccountDropdownExpanded) {
        AccountSelectorDialog(
            title = if (selectedType == "Transfer") "Select From Account" else "Select Account",
            selectedAccount = selectedAccount,
            onSelect = { acc ->
                val prevFrom = selectedAccount
                selectedAccount = acc
                if (selectedType == "Transfer" && selectedToAccount == acc) {
                    selectedToAccount = if (prevFrom != acc) prevFrom else if (acc == "Bank") "Cash" else "Bank"
                }
                isAccountDropdownExpanded = false
            },
            onDismiss = { isAccountDropdownExpanded = false }
        )
    }

    // Modern To-Account Selector Dialog (Transfer mode)
    if (isToAccountDropdownExpanded) {
        AccountSelectorDialog(
            title = "Select To Account",
            selectedAccount = selectedToAccount,
            onSelect = { acc ->
                val prevTo = selectedToAccount
                selectedToAccount = acc
                if (selectedAccount == acc) {
                    selectedAccount = if (prevTo != acc) prevTo else if (acc == "Cash") "Bank" else "Cash"
                }
                isToAccountDropdownExpanded = false
            },
            onDismiss = { isToAccountDropdownExpanded = false }
        )
    }

    // Modern 2-Column Grid Category Picker Dialog
    if (isCategoryDropdownExpanded) {
        CategoryGridPickerDialog(
            title = "Select $selectedType Category",
            categories = categories,
            selectedCategory = selectedCategory,
            onSelect = { cat ->
                userManuallyPickedCategory = true
                matchedRuleBadge = null
                selectedCategory = cat
                selectedSubcategory = null
                if (selectedType == "Transfer") {
                    when {
                        cat.contains("Cash Withdrawal", ignoreCase = true) -> {
                            selectedAccount = "Bank"
                            selectedToAccount = "Cash"
                        }
                        cat.contains("Credit Card Bill", ignoreCase = true) -> {
                            selectedAccount = "Bank"
                            selectedToAccount = "Credit Card"
                        }
                    }
                }
                isCategoryDropdownExpanded = false
            },
            onDismiss = { isCategoryDropdownExpanded = false }
        )
    }

    // v4.2 Duplicate Entry Alert Dialog (Cancel / View Existing / Save Anyway)
    duplicateMatch?.let { dup ->
        AlertDialog(
            onDismissRequest = { duplicateMatch = null },
            icon = {
                Icon(
                    imageVector = Icons.Default.WarningAmber,
                    contentDescription = stringResource(R.string.dup_title),
                    tint = Color(0xFFF59E0B)
                )
            },
            title = {
                Text(
                    text = stringResource(R.string.dup_title),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = stringResource(
                        R.string.dup_desc,
                        MoneyAndDateUtils.formatInrSmart(dup.amount),
                        dup.date,
                        dup.note.ifBlank { dup.category },
                        dup.account
                    ),
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val amt = amountText.toDoubleOrNull()
                        duplicateMatch = null
                        if (amt != null && amt > 0.0) {
                            commitSave(amt)
                        }
                    },
                    modifier = Modifier.testTag("dup_save_anyway_btn")
                ) {
                    Text(stringResource(R.string.dup_save_anyway))
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = { duplicateMatch = null },
                        modifier = Modifier.testTag("dup_cancel_btn")
                    ) {
                        Text(stringResource(R.string.dup_cancel))
                    }
                    TextButton(
                        onClick = {
                            val target = dup
                            duplicateMatch = null
                            if (onViewExistingTransaction != null) {
                                onViewExistingTransaction(target)
                            } else {
                                viewingExistingTx = target
                            }
                        },
                        modifier = Modifier.testTag("dup_view_existing_btn")
                    ) {
                        Text(stringResource(R.string.dup_view_existing))
                    }
                }
            }
        )
    }

    viewingExistingTx?.let { existing ->
        AlertDialog(
            onDismissRequest = { viewingExistingTx = null },
            title = { Text(stringResource(R.string.dup_existing_detail_title), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${existing.type}: ${MoneyAndDateUtils.formatInrSmart(existing.amount)}", fontWeight = FontWeight.Bold)
                    Text("${existing.category} • ${existing.account}")
                    Text("Date: ${existing.date}")
                    if (existing.note.isNotBlank()) Text("Note: ${existing.note}")
                }
            },
            confirmButton = {
                TextButton(onClick = { viewingExistingTx = null }) {
                    Text(stringResource(R.string.action_close))
                }
            }
        )
    }
}

@Composable
private fun ClickableSelectorBox(
    value: String,
    label: String,
    labelColor: Color,
    borderColor: Color,
    testTagName: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier) {
        OutlinedTextField(
            value = value,
            onValueChange = {},
            readOnly = true,
            enabled = false,
            singleLine = true,
            label = {
                Text(
                    text = label,
                    color = labelColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            trailingIcon = {
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = label,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            colors = OutlinedTextFieldDefaults.colors(
                disabledTextColor = MaterialTheme.colorScheme.onSurface,
                disabledBorderColor = borderColor,
                disabledLabelColor = labelColor,
                disabledTrailingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                disabledContainerColor = Color.Transparent
            ),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )
        // Full-box transparent touch overlay so tapping anywhere on text, icon, or border triggers picker
        Box(
            modifier = Modifier
                .matchParentSize()
                .clip(RoundedCornerShape(14.dp))
                .clickable(onClick = onClick)
                .testTag(testTagName)
        )
    }
}

@Composable
private fun AccountSelectorDialog(
    title: String,
    selectedAccount: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val accountOptions = listOf(
        Triple("Cash", "Physical cash & wallet", Icons.Default.Payments),
        Triple("Bank", "Bank account, UPI & Debit", Icons.Default.AccountBalance),
        Triple("Credit Card", "Credit card spends & EMIs", Icons.Default.CreditCard)
    )

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = title,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                accountOptions.forEach { (name, subtitle, icon) ->
                    val isSelected = selectedAccount.equals(name, ignoreCase = true)
                    Surface(
                        color = if (isSelected) Color(0xFF2563EB).copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) Color(0xFF2563EB) else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 58.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onSelect(name) }
                            .testTag("account_option_${name.lowercase().replace(" ", "_")}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isSelected) Color(0xFF2563EB)
                                            else MaterialTheme.colorScheme.surface
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = if (isSelected) Color.White else Color(0xFF2563EB),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = name,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = subtitle,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = "Selected",
                                    tint = Color(0xFF2563EB),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryGridPickerDialog(
    title: String,
    categories: List<String>,
    selectedCategory: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = title,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                ) {
                    items(categories) { cat ->
                        val isSelected = selectedCategory == cat
                        val splitIdx = cat.indexOf(' ')
                        val emoji = if (splitIdx > 0) cat.substring(0, splitIdx) else "📌"
                        val label = if (splitIdx > 0) cat.substring(splitIdx + 1).trim() else cat

                        Surface(
                            color = if (isSelected) Color(0xFF2563EB).copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) Color(0xFF2563EB) else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onSelect(cat) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = emoji,
                                    fontSize = 18.sp
                                )
                                Text(
                                    text = label,
                                    color = if (isSelected) Color(0xFF2563EB) else MaterialTheme.colorScheme.onSurface,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    lineHeight = 15.sp,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

