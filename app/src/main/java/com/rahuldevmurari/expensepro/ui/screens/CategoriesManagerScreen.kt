package com.rahuldevmurari.expensepro.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MergeType
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rahuldevmurari.expensepro.data.model.CustomCategoryEntity
import com.rahuldevmurari.expensepro.data.model.TransactionEntity
import java.util.UUID

private val CATEGORY_EMOJI_CHOICES = listOf(
    "🏷️", "🛒", "🍔", "⛽", "💡", "🏡", "💊", "🎓", "✈️", "🛍️",
    "🎬", "📱", "🛠️", "🎁", "💰", "💼", "📈", "🏦", "🐶", "☕",
    "🧾", "🏋️", "👶", "🚗", "🌿", "🧹", "📦", "💎"
)

private val CATEGORY_COLOR_CHOICES = listOf(
    0xFF2563EB, 0xFF059669, 0xFFD97706, 0xFFDC2626,
    0xFF7C3AED, 0xFFDB2777, 0xFF0891B2, 0xFF4F46E5,
    0xFF65A30D, 0xFFEA580C, 0xFF0D9488, 0xFF64748B
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CategoriesManagerScreen(
    customCategories: List<CustomCategoryEntity>,
    allTransactions: List<TransactionEntity>,
    onBack: () -> Unit,
    onSaveCategory: (CustomCategoryEntity) -> Unit,
    onDeleteCategory: (CustomCategoryEntity) -> Unit,
    onMergeCategories: (sourceFullLabel: String, targetFullLabel: String, deleteSourceCustom: CustomCategoryEntity?) -> Unit
) {
    BackHandler { onBack() }

    var selectedTab by remember { mutableStateOf(0) } // 0 = Expense, 1 = Income
    val currentType = if (selectedTab == 0) "Expense" else "Income"
    val filteredCategories = remember(customCategories, currentType) {
        customCategories
            .filter { it.type.equals(currentType, ignoreCase = true) }
            .sortedWith(compareBy<CustomCategoryEntity> { it.orderIndex }.thenBy { it.name })
    }

    var editingCategory by remember { mutableStateOf<CustomCategoryEntity?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var deleteCandidate by remember { mutableStateOf<CustomCategoryEntity?>(null) }
    var showMergeDialog by remember { mutableStateOf(false) }

    val allKnownLabels = remember(customCategories, allTransactions) {
        val set = LinkedHashSet<String>()
        customCategories.forEach { set.add("${it.emoji} ${it.name}".trim()) }
        allTransactions.forEach { tx ->
            if (tx.category.isNotBlank()) set.add(tx.category)
            tx.categorySplits?.forEach { sp ->
                if (sp.category.isNotBlank()) set.add(sp.category)
            }
        }
        set.toList().sorted()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Categories & Subcategories",
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("categories_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showMergeDialog = true },
                        modifier = Modifier.testTag("merge_categories_button")
                    ) {
                        Icon(Icons.Default.MergeType, contentDescription = "Merge Categories")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                modifier = Modifier.testTag("add_custom_category_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add Category")
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Expense") },
                    modifier = Modifier.testTag("cat_tab_expense")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Income") },
                    modifier = Modifier.testTag("cat_tab_income")
                )
            }

            if (filteredCategories.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "No custom $currentType categories yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Tap + to add custom categories with emojis, colors, and subcategories. Use the merge icon above to combine existing categories.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 96.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    itemsIndexed(filteredCategories, key = { _, it -> it.id }) { idx, cat ->
                        val catLabel = "${cat.emoji} ${cat.name}".trim()
                        val txCount = remember(allTransactions, catLabel) {
                            allTransactions.count {
                                it.category.equals(catLabel, ignoreCase = true) ||
                                    it.categorySplits?.any { sp -> sp.category.equals(catLabel, ignoreCase = true) } == true
                            }
                        }
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("custom_cat_card_${cat.id}")
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(CircleShape)
                                            .background(Color(cat.colorHex).copy(alpha = 0.2f))
                                    ) {
                                        Text(text = cat.emoji, style = MaterialTheme.typography.titleMedium)
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = cat.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "$txCount tx • ${cat.subcategories.size} subcategor${if (cat.subcategories.size == 1) "y" else "ies"}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(
                                        enabled = idx > 0,
                                        onClick = {
                                            val prev = filteredCategories[idx - 1]
                                            onSaveCategory(cat.copy(orderIndex = idx - 1))
                                            onSaveCategory(prev.copy(orderIndex = idx))
                                        }
                                    ) {
                                        Icon(Icons.Default.ArrowUpward, contentDescription = "Move Up")
                                    }
                                    IconButton(
                                        enabled = idx < filteredCategories.lastIndex,
                                        onClick = {
                                            val next = filteredCategories[idx + 1]
                                            onSaveCategory(cat.copy(orderIndex = idx + 1))
                                            onSaveCategory(next.copy(orderIndex = idx))
                                        }
                                    ) {
                                        Icon(Icons.Default.ArrowDownward, contentDescription = "Move Down")
                                    }
                                }
                                if (cat.subcategories.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        cat.subcategories.forEach { sub ->
                                            Surface(
                                                color = MaterialTheme.colorScheme.secondaryContainer,
                                                shape = RoundedCornerShape(8.dp)
                                            ) {
                                                Text(
                                                    text = sub,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { editingCategory = cat },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Edit", maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = { deleteCandidate = cat },
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            contentColor = MaterialTheme.colorScheme.error
                                        ),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Delete", maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog || editingCategory != null) {
        CategoryEditDialog(
            initial = editingCategory,
            defaultType = currentType,
            nextOrderIndex = filteredCategories.size,
            onDismiss = {
                showAddDialog = false
                editingCategory = null
            },
            onSave = { entity ->
                onSaveCategory(entity)
                showAddDialog = false
                editingCategory = null
            }
        )
    }

    deleteCandidate?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            title = { Text("Delete Category?") },
            text = { Text("Delete \"${target.emoji} ${target.name}\"? Existing transactions will keep their category text unless merged.") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteCategory(target)
                        deleteCandidate = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidate = null }) { Text("Cancel") }
            }
        )
    }

    if (showMergeDialog) {
        MergeCategoriesDialog(
            knownLabels = allKnownLabels,
            customCategories = customCategories,
            onDismiss = { showMergeDialog = false },
            onMerge = { src, dst, delCat ->
                onMergeCategories(src, dst, delCat)
                showMergeDialog = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryEditDialog(
    initial: CustomCategoryEntity?,
    defaultType: String,
    nextOrderIndex: Int,
    onDismiss: () -> Unit,
    onSave: (CustomCategoryEntity) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var emoji by remember { mutableStateOf(initial?.emoji ?: "🏷️") }
    var colorHex by remember { mutableLongStateOf(initial?.colorHex ?: 0xFF2563EB) }
    var type by remember { mutableStateOf(initial?.type ?: defaultType) }
    var subInput by remember { mutableStateOf("") }
    var subcategories by remember { mutableStateOf(initial?.subcategories ?: emptyList()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "New Custom Category" else "Edit Category") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Category Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cat_name_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssistChip(
                        onClick = { type = "Expense" },
                        label = { Text(if (type == "Expense") "✓ Expense" else "Expense") }
                    )
                    AssistChip(
                        onClick = { type = "Income" },
                        label = { Text(if (type == "Income") "✓ Income" else "Income") }
                    )
                }
                Text("Emoji", style = MaterialTheme.typography.labelMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CATEGORY_EMOJI_CHOICES.forEach { e ->
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(
                                    if (emoji == e) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                                .clickable { emoji = e }
                        ) { Text(e) }
                    }
                }
                Text("Color", style = MaterialTheme.typography.labelMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CATEGORY_COLOR_CHOICES.forEach { c ->
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color(c))
                                .then(
                                    if (colorHex == c) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                    else Modifier
                                )
                                .clickable { colorHex = c }
                        )
                    }
                }
                Text("Subcategories (optional)", style = MaterialTheme.typography.labelMedium)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = subInput,
                        onValueChange = { subInput = it },
                        placeholder = { Text("e.g., Dairy, Snacks") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            val cleaned = subInput.trim()
                            if (cleaned.isNotBlank() && subcategories.none { it.equals(cleaned, ignoreCase = true) }) {
                                subcategories = subcategories + cleaned
                                subInput = ""
                            }
                        }
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Add subcategory")
                    }
                }
                if (subcategories.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        subcategories.forEach { sub ->
                            AssistChip(
                                onClick = { subcategories = subcategories.filterNot { it == sub } },
                                label = { Text(sub) },
                                trailingIcon = {
                                    Icon(Icons.Default.Close, contentDescription = "Remove", modifier = Modifier.size(14.dp))
                                }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.trim().isNotBlank(),
                onClick = {
                    val entity = CustomCategoryEntity(
                        id = initial?.id ?: "cat_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(5)}",
                        name = name.trim(),
                        type = type,
                        emoji = emoji,
                        colorHex = colorHex,
                        orderIndex = initial?.orderIndex ?: nextOrderIndex,
                        subcategories = subcategories,
                        timestamp = initial?.timestamp ?: System.currentTimeMillis()
                    )
                    onSave(entity)
                },
                modifier = Modifier.testTag("save_custom_category_button")
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MergeCategoriesDialog(
    knownLabels: List<String>,
    customCategories: List<CustomCategoryEntity>,
    onDismiss: () -> Unit,
    onMerge: (sourceLabel: String, targetLabel: String, deleteSource: CustomCategoryEntity?) -> Unit
) {
    var source by remember { mutableStateOf(knownLabels.firstOrNull().orEmpty()) }
    var target by remember { mutableStateOf(knownLabels.getOrNull(1) ?: knownLabels.firstOrNull().orEmpty()) }
    var sourceExpanded by remember { mutableStateOf(false) }
    var targetExpanded by remember { mutableStateOf(false) }

    val matchingCustomSource = remember(source, customCategories) {
        customCategories.firstOrNull { "${it.emoji} ${it.name}".trim().equals(source, ignoreCase = true) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Merge Categories") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Moves all transactions and category splits from the source category into the target category.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                ExposedDropdownMenuBox(expanded = sourceExpanded, onExpandedChange = { sourceExpanded = !sourceExpanded }) {
                    OutlinedTextField(
                        value = source,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("From (Source)") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = sourceExpanded) },
                        modifier = Modifier.menuAnchor().fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = sourceExpanded, onDismissRequest = { sourceExpanded = false }) {
                        knownLabels.forEach { lbl ->
                            DropdownMenuItem(
                                text = { Text(lbl) },
                                onClick = {
                                    source = lbl
                                    sourceExpanded = false
                                }
                            )
                        }
                    }
                }
                ExposedDropdownMenuBox(expanded = targetExpanded, onExpandedChange = { targetExpanded = !targetExpanded }) {
                    OutlinedTextField(
                        value = target,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Into (Target)") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = targetExpanded) },
                        modifier = Modifier.menuAnchor().fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = targetExpanded, onDismissRequest = { targetExpanded = false }) {
                        knownLabels.forEach { lbl ->
                            DropdownMenuItem(
                                text = { Text(lbl) },
                                onClick = {
                                    target = lbl
                                    targetExpanded = false
                                }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = source.isNotBlank() && target.isNotBlank() && source != target,
                onClick = { onMerge(source, target, matchingCustomSource) },
                modifier = Modifier.testTag("confirm_merge_categories_button")
            ) { Text("Merge Now") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
