package com.rahuldevmurari.expensepro.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rahuldevmurari.expensepro.R
import com.rahuldevmurari.expensepro.data.model.ShoppingListEntity
import com.rahuldevmurari.expensepro.data.model.ShoppingListItem
import com.rahuldevmurari.expensepro.data.model.TransactionEntity
import com.rahuldevmurari.expensepro.ui.components.formatInr
import com.rahuldevmurari.expensepro.ui.viewmodel.ExpenseViewModel
import com.rahuldevmurari.expensepro.util.ImageCompressorUtil
import com.rahuldevmurari.expensepro.util.MoneyAndDateUtils
import com.rahuldevmurari.expensepro.util.OfflineMediaSyncWorker
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

private val SHOPPING_UNITS = listOf("kg", "g", "L", "ml", "pkt", "pcs")

@Composable
fun ShoppingChecklistScreen(viewModel: ExpenseViewModel) {
    val lists by viewModel.shoppingLists.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedListId by remember { mutableStateOf<String?>(null) }
    var showListDialog by remember { mutableStateOf(false) }
    var editingList by remember { mutableStateOf<ShoppingListEntity?>(null) }
    var deleteConfirmList by remember { mutableStateOf<ShoppingListEntity?>(null) }

    var showItemDialog by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<ShoppingListItem?>(null) }
    var showConvertDialog by remember { mutableStateOf(false) }

    val selectedList = remember(lists, selectedListId) {
        lists.firstOrNull { it.id == selectedListId }
    }

    BackHandler {
        if (selectedList != null) selectedListId = null else viewModel.navigateTo("smart_folder")
    }

    if (selectedList != null) {
        Box(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("shopping_detail_screen"),
                contentPadding = PaddingValues(bottom = 160.dp)
            ) {
                item(key = "header") {
                    SubScreenHeader(
                        title = selectedList.title,
                        subtitle = if (selectedList.status == "Completed") stringResource(R.string.shop_completed) else stringResource(R.string.shop_active),
                        onBack = { selectedListId = null },
                        actionButton = {
                            Row {
                                IconButton(
                                    onClick = {
                                        editingList = selectedList
                                        showListDialog = true
                                    }
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.shop_edit_list))
                                }
                                IconButton(onClick = { deleteConfirmList = selectedList }) {
                                    Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.shop_delete_list_title), tint = Color(0xFFEF4444))
                                }
                            }
                        }
                    )
                }

                item(key = "add_item_bar") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                editingItem = null
                                showItemDialog = true
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("shop_add_item_btn")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.shop_add_item), fontWeight = FontWeight.Bold)
                        }
                    }
                }

                if (selectedList.items.isEmpty()) {
                    item(key = "empty_items") {
                        Text(
                            text = stringResource(R.string.shop_no_items),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(28.dp)
                        )
                    }
                } else {
                    items(items = selectedList.items, key = { it.id }) { item ->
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
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = item.isChecked,
                                    onCheckedChange = { checked ->
                                        val updatedItems = selectedList.items.map {
                                            if (it.id == item.id) it.copy(isChecked = checked) else it
                                        }
                                        viewModel.saveShoppingList(selectedList.copy(items = updatedItems))
                                    }
                                )
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable {
                                            editingItem = item
                                            showItemDialog = true
                                        }
                                ) {
                                    Text(
                                        text = item.name,
                                        color = if (item.isChecked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        textDecoration = if (item.isChecked) TextDecoration.LineThrough else TextDecoration.None
                                    )
                                    Text(
                                        text = "${MoneyAndDateUtils.formatEditableDecimal(item.qty)} ${item.unit} × ${formatInr(item.estimatedRate)}",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 11.sp
                                    )
                                }
                                Text(
                                    text = formatInr(item.lineTotal),
                                    color = if (item.isChecked) Color(0xFF10B981) else MaterialTheme.colorScheme.onSurface,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                IconButton(
                                    onClick = {
                                        val remaining = selectedList.items.filterNot { it.id == item.id }
                                        viewModel.saveShoppingList(selectedList.copy(items = remaining))
                                    }
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.action_delete), tint = Color(0xFFEF4444), modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }

            // Live Totals Footer + 1-Tap Convert to Expense
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 8.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(stringResource(R.string.shop_est_total), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
                            Text(formatInr(selectedList.estimatedTotal), fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onSurface)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(stringResource(R.string.shop_checked_count, selectedList.checkedCount, selectedList.items.size), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(stringResource(R.string.shop_checked_total), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
                            Text(formatInr(selectedList.checkedTotal), fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF10B981))
                        }
                    }
                    Button(
                        onClick = { showConvertDialog = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("shop_convert_expense_btn")
                    ) {
                        Icon(Icons.Default.ShoppingCartCheckout, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.shop_convert_expense), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        if (showItemDialog) {
            ShoppingItemFormDialog(
                editing = editingItem,
                onDismiss = { showItemDialog = false },
                onSave = { newItem ->
                    val updatedItems = if (editingItem == null) {
                        selectedList.items + newItem
                    } else {
                        selectedList.items.map { if (it.id == newItem.id) newItem else it }
                    }
                    viewModel.saveShoppingList(selectedList.copy(items = updatedItems))
                    showItemDialog = false
                }
            )
        }

        if (showConvertDialog) {
            ConvertShoppingToExpenseDialog(
                list = selectedList,
                onDismiss = { showConvertDialog = false },
                onConfirm = { amount, account, category, dateIso, receiptUri ->
                    val txId = "tx_${UUID.randomUUID().toString().take(10)}"
                    val summaryItems = selectedList.items
                        .filter { it.isChecked }
                        .ifEmpty { selectedList.items }
                        .joinToString(", ") { "${it.name} (${MoneyAndDateUtils.formatEditableDecimal(it.qty)}${it.unit})" }
                        .take(450)

                    scope.launch {
                        var savedFileName = ""
                        var localFile: File? = null
                        if (receiptUri != null) {
                            val compressed = ImageCompressorUtil.compressAndSaveImageUri(
                                context = context,
                                sourceUri = receiptUri,
                                module = "receipts",
                                targetBaseName = "shop_$txId"
                            )
                            compressed?.let { res ->
                                savedFileName = res.fileName
                                localFile = res.file
                            }
                        }

                        val tx = TransactionEntity(
                            id = txId,
                            amount = amount,
                            type = "Expense",
                            category = category,
                            note = selectedList.title,
                            account = account,
                            date = MoneyAndDateUtils.clampToTodayIso(dateIso),
                            remarks = summaryItems,
                            receiptLocalFileName = savedFileName,
                            timestamp = System.currentTimeMillis()
                        )
                        viewModel.addTransaction(tx)
                        localFile?.let { file ->
                            OfflineMediaSyncWorker.enqueueMediaUpload(
                                context = context,
                                module = OfflineMediaSyncWorker.MODULE_RECEIPTS,
                                itemId = txId,
                                localFile = file,
                                mimeType = "image/jpeg"
                            )
                        }
                        viewModel.saveShoppingList(
                            selectedList.copy(
                                status = "Completed",
                                finalBillAmount = amount,
                                expenseTransactionId = txId,
                                receiptLocalFileName = savedFileName
                            )
                        )
                        showConvertDialog = false
                        Toast.makeText(context, context.getString(R.string.shop_completed), Toast.LENGTH_SHORT).show()
                    }
                }
            )
        }
    } else {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("shopping_lists_screen"),
            contentPadding = PaddingValues(bottom = 88.dp)
        ) {
            item(key = "header") {
                SubScreenHeader(
                    title = stringResource(R.string.shop_title),
                    subtitle = stringResource(R.string.shop_subtitle),
                    onBack = { viewModel.navigateTo("smart_folder") },
                    actionButton = {
                        Button(
                            onClick = {
                                editingList = null
                                showListDialog = true
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("shop_new_list_btn")
                        ) {
                            Text(stringResource(R.string.shop_add_list), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                )
            }

            if (lists.isNotEmpty()) {
                item(key = "copy_last_bar") {
                    OutlinedButton(
                        onClick = {
                            val latest = lists.first()
                            val monthTitle = SimpleDateFormat("MMM yyyy", Locale.getDefault()).format(Date()) + " Kirana"
                            val cloned = ShoppingListEntity(
                                id = "shop_${UUID.randomUUID().toString().take(8)}",
                                title = monthTitle,
                                monthTag = SimpleDateFormat("yyyy-MM", Locale.US).format(Date()),
                                items = latest.items.map { it.copy(id = "item_${UUID.randomUUID().toString().take(6)}", isChecked = false) },
                                status = "Active",
                                timestamp = System.currentTimeMillis()
                            )
                            viewModel.saveShoppingList(cloned)
                            selectedListId = cloned.id
                            Toast.makeText(context, context.getString(R.string.shop_copied_toast), Toast.LENGTH_SHORT).show()
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .heightIn(min = 48.dp)
                            .testTag("shop_copy_last_btn")
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.shop_copy_last), fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (lists.isEmpty()) {
                item(key = "empty") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(stringResource(R.string.shop_empty), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                    }
                }
            } else {
                items(items = lists, key = { it.id }) { list ->
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { selectedListId = list.id }
                            .testTag("shop_card_${list.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = list.title,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Surface(
                                        color = if (list.status == "Completed") Color(0xFF10B981).copy(alpha = 0.14f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = if (list.status == "Completed") stringResource(R.string.shop_completed) else stringResource(R.string.shop_active),
                                            color = if (list.status == "Completed") Color(0xFF10B981) else MaterialTheme.colorScheme.primary,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "${stringResource(R.string.shop_checked_count, list.checkedCount, list.items.size)} • ${formatInr(if (list.finalBillAmount > 0.0) list.finalBillAmount else list.estimatedTotal)}",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 12.sp
                                )
                            }
                            IconButton(onClick = { deleteConfirmList = list }) {
                                Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.shop_delete_list_title), tint = Color(0xFFEF4444), modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showListDialog) {
        var title by remember { mutableStateOf(editingList?.title ?: (SimpleDateFormat("MMM yyyy", Locale.getDefault()).format(Date()) + " Kirana")) }
        AlertDialog(
            onDismissRequest = { showListDialog = false },
            title = { Text(if (editingList == null) stringResource(R.string.shop_add_list) else stringResource(R.string.shop_edit_list)) },
            text = {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.shop_list_title_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val clean = title.trim()
                        if (clean.isEmpty()) return@Button
                        val entity = editingList?.copy(title = clean) ?: ShoppingListEntity(
                            id = "shop_${UUID.randomUUID().toString().take(8)}",
                            title = clean,
                            monthTag = SimpleDateFormat("yyyy-MM", Locale.US).format(Date()),
                            timestamp = System.currentTimeMillis()
                        )
                        viewModel.saveShoppingList(entity)
                        selectedListId = entity.id
                        showListDialog = false
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showListDialog = false }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.cal_cancel))
                }
            }
        )
    }

    deleteConfirmList?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteConfirmList = null },
            title = { Text(stringResource(R.string.shop_delete_list_title)) },
            text = { Text(stringResource(R.string.shop_delete_list_msg)) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteShoppingList(target.id)
                        if (selectedListId == target.id) selectedListId = null
                        deleteConfirmList = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirmList = null }) {
                    Text(stringResource(R.string.cal_cancel))
                }
            }
        )
    }
}

@Composable
private fun ShoppingItemFormDialog(
    editing: ShoppingListItem?,
    onDismiss: () -> Unit,
    onSave: (ShoppingListItem) -> Unit
) {
    var name by remember { mutableStateOf(editing?.name ?: "") }
    var qtyStr by remember { mutableStateOf(MoneyAndDateUtils.formatEditableDecimal(editing?.qty ?: 1.0)) }
    var unit by remember { mutableStateOf(editing?.unit ?: "kg") }
    var rateStr by remember { mutableStateOf(editing?.let { MoneyAndDateUtils.formatEditableDecimal(it.estimatedRate, true) } ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (editing == null) stringResource(R.string.shop_add_item) else stringResource(R.string.shop_edit_item)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.shop_item_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = qtyStr,
                        onValueChange = { qtyStr = MoneyAndDateUtils.sanitizeDecimalInput(it, 2) },
                        label = { Text(stringResource(R.string.shop_item_qty)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = rateStr,
                        onValueChange = { rateStr = MoneyAndDateUtils.sanitizeDecimalInput(it, 2) },
                        label = { Text(stringResource(R.string.shop_item_rate)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(stringResource(R.string.shop_item_unit), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SHOPPING_UNITS.forEach { u ->
                        FilterChip(
                            selected = unit == u,
                            onClick = { unit = u },
                            label = { Text(u) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val clean = name.trim()
                    if (clean.isEmpty()) return@Button
                    onSave(
                        ShoppingListItem(
                            id = editing?.id ?: "item_${UUID.randomUUID().toString().take(6)}",
                            name = clean,
                            qty = (qtyStr.toDoubleOrNull() ?: 1.0).coerceAtLeast(0.0),
                            unit = unit,
                            estimatedRate = (rateStr.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0),
                            isChecked = editing?.isChecked ?: false
                        )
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

@Composable
private fun ConvertShoppingToExpenseDialog(
    list: ShoppingListEntity,
    onDismiss: () -> Unit,
    onConfirm: (amount: Double, account: String, category: String, dateIso: String, receiptUri: Uri?) -> Unit
) {
    val defaultAmt = if (list.checkedTotal > 0.0) list.checkedTotal else list.estimatedTotal
    var amountStr by remember { mutableStateOf(MoneyAndDateUtils.formatEditableDecimal(defaultAmt, true)) }
    var account by remember { mutableStateOf("Bank") }
    var category by remember { mutableStateOf("🛒 Groceries") }
    var dateIso by remember { mutableStateOf(SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())) }
    var receiptUri by remember { mutableStateOf<Uri?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) receiptUri = uri
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.shop_convert_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = amountStr,
                    onValueChange = { amountStr = MoneyAndDateUtils.sanitizeDecimalInput(it, 2) },
                    label = { Text(stringResource(R.string.shop_final_amount)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("Bank", "Cash", "Credit Card").forEach { acc ->
                        FilterChip(
                            selected = account == acc,
                            onClick = { account = acc },
                            label = { Text(acc) }
                        )
                    }
                }
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text("Category") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = dateIso,
                    onValueChange = { dateIso = it },
                    label = { Text("Date (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Default.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (receiptUri != null) stringResource(R.string.shop_receipt_attached) else stringResource(R.string.shop_receipt_attach))
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amountStr.toDoubleOrNull() ?: 0.0
                    if (amt <= 0.0) return@Button
                    onConfirm(amt, account, category.ifBlank { "🛒 Groceries" }, dateIso.trim(), receiptUri)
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
