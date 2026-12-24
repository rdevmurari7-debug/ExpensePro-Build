package com.rahuldevmurari.expensepro.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rahuldevmurari.expensepro.data.model.CategoryRuleEntity
import java.util.UUID

private val DEFAULT_RULE_CATEGORIES = listOf(
    "🛒 Groceries", "🍔 Dining & Fast Food", "⛽ Petrol / Fuel", "🥦 Vegetables",
    "💡 Utility Bills", "🏡 Rent & Maint.", "💊 Medicine", "🛍️ Clothes & Personal",
    "🍿 Entertainment", "🛠️ Vehicle Care", "🗓️ All EMI", "📱 Recharge / Data",
    "🎓 Education", "✈️ Travel", "💰 Salary Credit", "💸 Business Profit", "📌 Misc / Other"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AutoCategoryRulesScreen(
    rules: List<CategoryRuleEntity>,
    availableCategories: List<String> = DEFAULT_RULE_CATEGORIES,
    onBack: () -> Unit,
    onSaveRule: (CategoryRuleEntity) -> Unit,
    onDeleteRule: (CategoryRuleEntity) -> Unit
) {
    BackHandler { onBack() }

    val mergedCategories = remember(availableCategories) {
        (DEFAULT_RULE_CATEGORIES + availableCategories).distinct()
    }

    var showAddDialog by remember { mutableStateOf(false) }
    var editingRule by remember { mutableStateOf<CategoryRuleEntity?>(null) }
    var deleteCandidate by remember { mutableStateOf<CategoryRuleEntity?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "Auto-Category Rules",
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("rules_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                modifier = Modifier.testTag("add_category_rule_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add Rule")
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
            ) {
                Text(
                    text = "If a note, bank statement line, or OCR bill contains a keyword (case-insensitive), ExpensePro automatically suggests the category, subcategory, scope, and account.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }

            if (rules.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                        Icon(
                            Icons.Default.AutoFixHigh,
                            contentDescription = null,
                            modifier = Modifier.size(52.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            "No auto-category rules yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "Example: keyword \"swiggy\" -> Dining & Fast Food, or \"dmart\" -> Groceries.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 96.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(rules, key = { it.id }) { rule ->
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("category_rule_card_${rule.id}")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "\"${rule.keyword}\"",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = buildString {
                                            append(rule.category)
                                            if (rule.subcategory.isNotBlank()) append(" • ${rule.subcategory}")
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    val extras = listOfNotNull(
                                        rule.scope.takeIf { it.isNotBlank() }?.replaceFirstChar { it.uppercase() },
                                        rule.account.takeIf { it.isNotBlank() }
                                    ).joinToString(" • ")
                                    if (extras.isNotBlank()) {
                                        Text(
                                            text = extras,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Switch(
                                    checked = rule.isActive,
                                    onCheckedChange = { onSaveRule(rule.copy(isActive = it)) }
                                )
                                IconButton(onClick = { editingRule = rule }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit Rule")
                                }
                                IconButton(onClick = { deleteCandidate = rule }) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = "Delete Rule",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog || editingRule != null) {
        RuleEditDialog(
            initial = editingRule,
            categories = mergedCategories,
            onDismiss = {
                showAddDialog = false
                editingRule = null
            },
            onSave = {
                onSaveRule(it)
                showAddDialog = false
                editingRule = null
            }
        )
    }

    deleteCandidate?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            title = { Text("Delete Rule?") },
            text = { Text("Remove auto-category rule for \"${target.keyword}\"?") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteRule(target)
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RuleEditDialog(
    initial: CategoryRuleEntity?,
    categories: List<String>,
    onDismiss: () -> Unit,
    onSave: (CategoryRuleEntity) -> Unit
) {
    var keyword by remember { mutableStateOf(initial?.keyword.orEmpty()) }
    var category by remember { mutableStateOf(initial?.category ?: categories.firstOrNull().orEmpty()) }
    var subcategory by remember { mutableStateOf(initial?.subcategory.orEmpty()) }
    var scope by remember { mutableStateOf(initial?.scope.orEmpty()) }
    var account by remember { mutableStateOf(initial?.account.orEmpty()) }
    var catExpanded by remember { mutableStateOf(false) }
    var scopeExpanded by remember { mutableStateOf(false) }
    var accExpanded by remember { mutableStateOf(false) }

    val scopes = listOf("" to "Keep Current", "personal" to "Personal", "family" to "Family", "business" to "Business")
    val accounts = listOf("" to "Keep Current", "Cash" to "Cash", "Bank" to "Bank", "Credit Card" to "Credit Card")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "New Keyword Rule" else "Edit Rule") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = keyword,
                    onValueChange = { keyword = it },
                    label = { Text("Keyword (e.g., zomato, dmart)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rule_keyword_input")
                )
                ExposedDropdownMenuBox(expanded = catExpanded, onExpandedChange = { catExpanded = !catExpanded }) {
                    OutlinedTextField(
                        value = category,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Category") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = catExpanded) },
                        modifier = Modifier.menuAnchor().fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = catExpanded, onDismissRequest = { catExpanded = false }) {
                        categories.forEach { cat ->
                            DropdownMenuItem(
                                text = { Text(cat) },
                                onClick = {
                                    category = cat
                                    catExpanded = false
                                }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = subcategory,
                    onValueChange = { subcategory = it },
                    label = { Text("Subcategory (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                ExposedDropdownMenuBox(expanded = scopeExpanded, onExpandedChange = { scopeExpanded = !scopeExpanded }) {
                    OutlinedTextField(
                        value = scopes.firstOrNull { it.first == scope }?.second ?: "Keep Current",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Scope (optional)") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = scopeExpanded) },
                        modifier = Modifier.menuAnchor().fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = scopeExpanded, onDismissRequest = { scopeExpanded = false }) {
                        scopes.forEach { (key, label) ->
                            DropdownMenuItem(
                                text = { Text(label) },
                                onClick = {
                                    scope = key
                                    scopeExpanded = false
                                }
                            )
                        }
                    }
                }
                ExposedDropdownMenuBox(expanded = accExpanded, onExpandedChange = { accExpanded = !accExpanded }) {
                    OutlinedTextField(
                        value = accounts.firstOrNull { it.first == account }?.second ?: "Keep Current",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Account (optional)") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = accExpanded) },
                        modifier = Modifier.menuAnchor().fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = accExpanded, onDismissRequest = { accExpanded = false }) {
                        accounts.forEach { (key, label) ->
                            DropdownMenuItem(
                                text = { Text(label) },
                                onClick = {
                                    account = key
                                    accExpanded = false
                                }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = keyword.trim().isNotBlank() && category.isNotBlank(),
                onClick = {
                    onSave(
                        CategoryRuleEntity(
                            id = initial?.id ?: "rule_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(5)}",
                            keyword = keyword.trim(),
                            category = category,
                            subcategory = subcategory.trim(),
                            scope = scope,
                            account = account,
                            isActive = initial?.isActive ?: true,
                            timestamp = initial?.timestamp ?: System.currentTimeMillis()
                        )
                    )
                },
                modifier = Modifier.testTag("save_category_rule_button")
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
