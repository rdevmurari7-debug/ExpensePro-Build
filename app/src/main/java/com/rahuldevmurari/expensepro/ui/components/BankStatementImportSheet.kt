package com.rahuldevmurari.expensepro.ui.components

import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.rahuldevmurari.expensepro.R
import com.rahuldevmurari.expensepro.data.model.FeatureKeys
import com.rahuldevmurari.expensepro.ui.viewmodel.ExpenseViewModel
import com.rahuldevmurari.expensepro.util.BankStatementParser
import com.rahuldevmurari.expensepro.util.CsvColumnMapping
import com.rahuldevmurari.expensepro.util.DuplicateDetector
import com.rahuldevmurari.expensepro.util.MoneyAndDateUtils
import com.rahuldevmurari.expensepro.util.ParsedStatementRow
import com.rahuldevmurari.expensepro.util.StatementParseResult
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BankStatementImportSheet(
    viewModel: ExpenseViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val existingTransactions by viewModel.transactions.collectAsState()
    val categoryRules by viewModel.categoryRules.collectAsState()
    val duplicateAlertAllowed = viewModel.canAccessFeature(FeatureKeys.DUPLICATE_ALERT)

    val accountOptions = remember { viewModel.getAvailableAccountNames().ifEmpty { listOf("Bank", "Cash", "Credit Card") } }
    var targetAccount by remember { mutableStateOf(accountOptions.firstOrNull { it.equals("Bank", ignoreCase = true) } ?: accountOptions.first()) }
    var isAccountMenuOpen by remember { mutableStateOf(false) }

    var isParsing by remember { mutableStateOf(false) }
    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var selectedFileName by remember { mutableStateOf("") }
    var parsedRows by remember { mutableStateOf<List<ParsedStatementRow>>(emptyList()) }
    var usedOcrFallback by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var showPasswordDialog by remember { mutableStateOf(false) }
    var pdfPasswordInput by remember { mutableStateOf("") }

    var mappingTable by remember { mutableStateOf<List<List<String>>?>(null) }
    var draftMapping by remember { mutableStateOf(CsvColumnMapping()) }

    var categoryPickerRowIndex by remember { mutableStateOf<Int?>(null) }

    val duplicateRowIds = remember(parsedRows, existingTransactions, targetAccount, duplicateAlertAllowed) {
        if (!duplicateAlertAllowed || parsedRows.isEmpty()) {
            emptySet()
        } else {
            parsedRows.mapNotNull { row ->
                val dup = DuplicateDetector.findDuplicate(
                    existingTransactions = existingTransactions,
                    amount = row.amount,
                    date = row.date,
                    type = row.type,
                    account = targetAccount,
                    note = row.note
                )
                if (dup != null) row.id else null
            }.toSet()
        }
    }

    fun resolveDisplayName(uri: Uri): String {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull().orEmpty()
    }

    fun runParse(uri: Uri, nameHint: String, password: String? = null) {
        scope.launch {
            isParsing = true
            errorMessage = null
            when (val res = BankStatementParser.parseUri(context, uri, nameHint, password)) {
                is StatementParseResult.Success -> {
                    parsedRows = res.rows.map { row ->
                        val rule = com.rahuldevmurari.expensepro.util.CategoryRuleMatcher.findBestMatch(row.note, categoryRules)
                        if (rule != null) row.copy(category = rule.category) else row
                    }
                    usedOcrFallback = res.usedOcrFallback
                    mappingTable = null
                    showPasswordDialog = false
                }
                is StatementParseResult.NeedsColumnMapping -> {
                    mappingTable = res.rawTable
                    draftMapping = res.suggestedMapping
                    showPasswordDialog = false
                }
                is StatementParseResult.PasswordRequired -> {
                    showPasswordDialog = true
                }
                is StatementParseResult.Error -> {
                    errorMessage = res.message
                    parsedRows = emptyList()
                    showPasswordDialog = false
                }
            }
            isParsing = false
        }
    }

    val openDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            selectedUri = uri
            val displayName = resolveDisplayName(uri)
            selectedFileName = displayName.ifBlank { uri.lastPathSegment.orEmpty() }
            runParse(uri, selectedFileName)
        }
    }

    val selectedCount = remember(parsedRows) { parsedRows.count { it.selected } }
    val selectedDebit = remember(parsedRows) { parsedRows.filter { it.selected && it.type == "Expense" }.sumOf { it.amount } }
    val selectedCredit = remember(parsedRows) { parsedRows.filter { it.selected && it.type == "Income" }.sumOf { it.amount } }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.90f)
                .testTag("bank_statement_import_sheet")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.stmt_import_title),
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.stmt_import_sub),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextButton(
                        onClick = {
                            onDismiss()
                            viewModel.navigateTo("auto_category_rules")
                        },
                        modifier = Modifier.testTag("stmt_auto_rules_btn")
                    ) {
                        Text("Rules", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("stmt_close_btn")) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.action_close)
                        )
                    }
                }

                // File Picker & Target Account Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = {
                            openDocLauncher.launch(
                                arrayOf(
                                    "text/csv",
                                    "text/comma-separated-values",
                                    "text/plain",
                                    "application/pdf",
                                    "application/vnd.ms-excel"
                                )
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("stmt_pick_file_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.UploadFile,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = selectedFileName.ifBlank { stringResource(R.string.stmt_pick_file_btn) },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Box {
                        OutlinedButton(
                            onClick = { isAccountMenuOpen = true },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("stmt_target_account_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.AccountBalance,
                                contentDescription = stringResource(R.string.stmt_target_account),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = targetAccount,
                                maxLines = 1,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        DropdownMenu(
                            expanded = isAccountMenuOpen,
                            onDismissRequest = { isAccountMenuOpen = false }
                        ) {
                            accountOptions.forEach { acc ->
                                DropdownMenuItem(
                                    text = { Text(acc) },
                                    onClick = {
                                        targetAccount = acc
                                        isAccountMenuOpen = false
                                    }
                                )
                            }
                        }
                    }
                }

                if (isParsing) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(stringResource(R.string.stmt_parsing), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                errorMessage?.let { msg ->
                    Surface(
                        color = Color(0xFFEF4444).copy(alpha = 0.12f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = msg,
                            color = Color(0xFFEF4444),
                            fontSize = 12.sp,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                if (usedOcrFallback && parsedRows.isNotEmpty()) {
                    Surface(
                        color = Color(0xFFF59E0B).copy(alpha = 0.14f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.stmt_ocr_note),
                            color = Color(0xFFD97706),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }

                if (parsedRows.isEmpty() && !isParsing && mappingTable == null) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Description,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(44.dp)
                            )
                            Text(
                                text = stringResource(R.string.stmt_empty_hint),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.5.sp
                            )
                        }
                    }
                } else if (parsedRows.isNotEmpty()) {
                    // Summary + Select All / Clear All
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.stmt_summary_line,
                                    selectedCount,
                                    MoneyAndDateUtils.formatInrSmart(selectedDebit),
                                    MoneyAndDateUtils.formatInrSmart(selectedCredit)
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (duplicateRowIds.isNotEmpty()) {
                                    Text(
                                        text = stringResource(R.string.stmt_duplicate_count, duplicateRowIds.size),
                                        color = Color(0xFFD97706),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                } else {
                                    Spacer(modifier = Modifier.width(1.dp))
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    TextButton(
                                        onClick = { parsedRows = parsedRows.map { it.copy(selected = true) } },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text(stringResource(R.string.stmt_select_all), fontSize = 11.sp)
                                    }
                                    TextButton(
                                        onClick = { parsedRows = parsedRows.map { it.copy(selected = false) } },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text(stringResource(R.string.stmt_deselect_all), fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }

                    // Review List
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(parsedRows, key = { _, item -> item.id }) { index, row ->
                            val isDup = duplicateRowIds.contains(row.id)
                            val isIncome = row.type.equals("Income", ignoreCase = true)
                            val badgeColor = if (isIncome) Color(0xFF10B981) else Color(0xFFEF4444)

                            Surface(
                                color = if (isDup) Color(0xFFF59E0B).copy(alpha = 0.08f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (isDup) Color(0xFFF59E0B).copy(alpha = 0.55f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Checkbox(
                                            checked = row.selected,
                                            onCheckedChange = { checked ->
                                                parsedRows = parsedRows.toMutableList().apply {
                                                    this[index] = row.copy(selected = checked)
                                                }
                                            },
                                            modifier = Modifier.testTag("stmt_row_check_$index")
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = row.date,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(badgeColor.copy(alpha = 0.16f))
                                                        .clickable {
                                                            val nextType = if (isIncome) "Expense" else "Income"
                                                            val nextCat = if (nextType == "Income") {
                                                                INCOME_CATEGORIES.first()
                                                            } else {
                                                                EXPENSE_CATEGORIES.first()
                                                            }
                                                            parsedRows = parsedRows.toMutableList().apply {
                                                                this[index] = row.copy(type = nextType, category = nextCat)
                                                            }
                                                        }
                                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                                ) {
                                                    Text(
                                                        text = if (isIncome) stringResource(R.string.stmt_credit_badge) else stringResource(R.string.stmt_debit_badge),
                                                        color = badgeColor,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.ExtraBold
                                                    )
                                                }
                                                if (isDup) {
                                                    Box(
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(6.dp))
                                                            .background(Color(0xFFF59E0B).copy(alpha = 0.2f))
                                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                                    ) {
                                                        Text(
                                                            text = stringResource(R.string.dup_badge),
                                                            color = Color(0xFFD97706),
                                                            fontSize = 9.5.sp,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                    }
                                                }
                                            }
                                            Text(
                                                text = MoneyAndDateUtils.formatInrSmart(row.amount),
                                                color = badgeColor,
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                        }
                                        AssistChip(
                                            onClick = { categoryPickerRowIndex = index },
                                            label = {
                                                Text(
                                                    text = row.category.ifBlank { "Misc" },
                                                    fontSize = 10.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            },
                                            modifier = Modifier.widthIn(max = 128.dp)
                                        )
                                    }
                                    OutlinedTextField(
                                        value = row.note,
                                        onValueChange = { newNote ->
                                            parsedRows = parsedRows.toMutableList().apply {
                                                this[index] = row.copy(note = newNote)
                                            }
                                        },
                                        singleLine = true,
                                        placeholder = { Text(stringResource(R.string.stmt_note_hint), fontSize = 11.sp) },
                                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }

                    // Bottom Import Action
                    Button(
                        onClick = {
                            val importedCount = viewModel.batchImportStatementRows(parsedRows, targetAccount)
                            Toast.makeText(
                                context,
                                context.getString(R.string.stmt_imported_toast, importedCount, targetAccount),
                                Toast.LENGTH_SHORT
                            ).show()
                            onDismiss()
                        },
                        enabled = selectedCount > 0,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("stmt_import_selected_btn")
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.stmt_import_selected, selectedCount),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }

    // PDF Password Dialog
    if (showPasswordDialog) {
        AlertDialog(
            onDismissRequest = { showPasswordDialog = false },
            title = { Text(stringResource(R.string.stmt_password_title), fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = pdfPasswordInput,
                    onValueChange = { pdfPasswordInput = it },
                    label = { Text(stringResource(R.string.stmt_password_hint), fontSize = 12.sp) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("stmt_pdf_password_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val u = selectedUri ?: return@Button
                        runParse(u, selectedFileName, pdfPasswordInput)
                    },
                    modifier = Modifier.testTag("stmt_pdf_unlock_btn")
                ) {
                    Text(stringResource(R.string.stmt_password_unlock))
                }
            },
            dismissButton = {
                TextButton(onClick = { showPasswordDialog = false }) {
                    Text(stringResource(R.string.stmt_password_cancel))
                }
            }
        )
    }

    // CSV Manual Column Mapping Dialog
    mappingTable?.let { table ->
        val headerCols = table.getOrNull(draftMapping.headerRowIndex).orEmpty()
        AlertDialog(
            onDismissRequest = { mappingTable = null },
            title = { Text(stringResource(R.string.stmt_column_mapping_title), fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.stmt_column_mapping_desc),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    CsvColumnSelectorRow(
                        label = stringResource(R.string.stmt_col_date),
                        headers = headerCols,
                        selectedIdx = draftMapping.dateCol,
                        onSelect = { draftMapping = draftMapping.copy(dateCol = it) }
                    )
                    CsvColumnSelectorRow(
                        label = stringResource(R.string.stmt_col_note),
                        headers = headerCols,
                        selectedIdx = draftMapping.narrationCol,
                        onSelect = { draftMapping = draftMapping.copy(narrationCol = it) }
                    )
                    CsvColumnSelectorRow(
                        label = stringResource(R.string.stmt_col_debit),
                        headers = headerCols,
                        selectedIdx = draftMapping.debitCol,
                        onSelect = { draftMapping = draftMapping.copy(debitCol = it) }
                    )
                    CsvColumnSelectorRow(
                        label = stringResource(R.string.stmt_col_credit),
                        headers = headerCols,
                        selectedIdx = draftMapping.creditCol,
                        onSelect = { draftMapping = draftMapping.copy(creditCol = it) }
                    )
                    CsvColumnSelectorRow(
                        label = stringResource(R.string.stmt_col_amount),
                        headers = headerCols,
                        selectedIdx = draftMapping.amountCol,
                        onSelect = { draftMapping = draftMapping.copy(amountCol = it) }
                    )
                    CsvColumnSelectorRow(
                        label = stringResource(R.string.stmt_col_drcr),
                        headers = headerCols,
                        selectedIdx = draftMapping.drCrCol,
                        onSelect = { draftMapping = draftMapping.copy(drCrCol = it) }
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val rows = BankStatementParser.applyCsvMapping(table, draftMapping)
                        if (rows.isEmpty()) {
                            errorMessage = context.getString(R.string.stmt_no_rows)
                        } else {
                            parsedRows = rows
                            errorMessage = null
                        }
                        mappingTable = null
                    },
                    modifier = Modifier.testTag("stmt_apply_mapping_btn")
                ) {
                    Text(stringResource(R.string.stmt_apply_mapping))
                }
            },
            dismissButton = {
                TextButton(onClick = { mappingTable = null }) {
                    Text(stringResource(R.string.dup_cancel))
                }
            }
        )
    }

    // Per-row category picker
    categoryPickerRowIndex?.let { rowIdx ->
        val row = parsedRows.getOrNull(rowIdx)
        if (row != null) {
            val cats = if (row.type.equals("Income", ignoreCase = true)) INCOME_CATEGORIES else EXPENSE_CATEGORIES
            AlertDialog(
                onDismissRequest = { categoryPickerRowIndex = null },
                title = { Text(row.type, fontWeight = FontWeight.Bold) },
                text = {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        cats.forEach { cat ->
                            TextButton(
                                onClick = {
                                    parsedRows = parsedRows.toMutableList().apply {
                                        this[rowIdx] = row.copy(category = cat)
                                    }
                                    categoryPickerRowIndex = null
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(cat, modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { categoryPickerRowIndex = null }) {
                        Text(stringResource(R.string.action_close))
                    }
                }
            )
        }
    }
}

@Composable
private fun CsvColumnSelectorRow(
    label: String,
    headers: List<String>,
    selectedIdx: Int,
    onSelect: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = selectedIdx < 0,
                onClick = { onSelect(-1) },
                label = { Text(stringResource(R.string.stmt_col_none), fontSize = 10.5.sp) }
            )
            headers.forEachIndexed { idx, header ->
                FilterChip(
                    selected = selectedIdx == idx,
                    onClick = { onSelect(idx) },
                    label = { Text(header.ifBlank { "Col ${idx + 1}" }, fontSize = 10.5.sp, maxLines = 1) }
                )
            }
        }
    }
}
