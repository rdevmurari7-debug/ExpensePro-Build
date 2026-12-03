package com.rahuldevmurari.expensepro.ui.screens

import android.Manifest
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.rahuldevmurari.expensepro.data.model.FuelLog
import com.rahuldevmurari.expensepro.data.model.QuickTemplate
import com.rahuldevmurari.expensepro.data.model.RecurringEntry
import com.rahuldevmurari.expensepro.ui.components.EXPENSE_CATEGORIES
import com.rahuldevmurari.expensepro.ui.components.INCOME_CATEGORIES
import com.rahuldevmurari.expensepro.ui.components.formatInr
import com.rahuldevmurari.expensepro.ui.viewmodel.ExpenseViewModel
import com.rahuldevmurari.expensepro.util.NotificationHelper
import com.rahuldevmurari.expensepro.util.NotificationSettings
import androidx.compose.ui.res.stringResource
import com.rahuldevmurari.expensepro.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ============================================================================
// FEATURE #7: 1-TAP QUICK TEMPLATES (ROZ KE KHARCHE) ON HOME SCREEN
// ============================================================================
@Composable
fun QuickTemplatesHomeRow(
    templates: List<QuickTemplate>,
    onApplyTemplate: (QuickTemplate) -> Unit,
    onOpenManage: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.home_quick_templates_title),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = stringResource(R.string.home_quick_templates_manage),
                color = Color(0xFF2563EB),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clickable { onOpenManage() }
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            templates.forEach { tpl ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Color(0xFF2563EB).copy(alpha = 0.35f)),
                    modifier = Modifier
                        .heightIn(min = 44.dp)
                        .clickable { onApplyTemplate(tpl) }
                        .testTag("quick_template_chip_${tpl.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(text = tpl.icon.ifBlank { "⚡" }, fontSize = 14.sp)
                        Text(
                            text = "${tpl.title} ${formatInr(tpl.amount)}",
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            // + Add Chip
            Surface(
                color = Color(0xFF2563EB).copy(alpha = 0.14f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Color(0xFF2563EB)),
                modifier = Modifier
                    .heightIn(min = 44.dp)
                    .clickable { onOpenManage() }
                    .testTag("quick_template_add_chip")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add Quick Template", tint = Color(0xFF2563EB), modifier = Modifier.size(16.dp))
                    Text(
                        text = stringResource(R.string.home_quick_templates_add),
                        color = Color(0xFF2563EB),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
fun ManageQuickTemplatesDialog(
    templates: List<QuickTemplate>,
    onSave: (title: String, amount: Double, category: String, account: String, icon: String) -> Unit,
    onDelete: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var title by remember { mutableStateOf("") }
    var amountStr by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(EXPENSE_CATEGORIES.first()) }
    var selectedAccount by remember { mutableStateOf("Cash") }
    var selectedIcon by remember { mutableStateOf("☕") }
    var catMenuOpen by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 600.dp)
                .imePadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "1-Tap Quick Templates",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close", modifier = Modifier.size(18.dp))
                    }
                }

                // Quick Preset Suggestions
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        Triple("Chai", "20", "☕"),
                        Triple("Doodh", "60", "🥛"),
                        Triple("CNG", "300", "⛽"),
                        Triple("Auto", "50", "🚖"),
                        Triple("Lunch", "150", "🍛")
                    ).forEach { (t, a, ic) ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.clickable {
                                title = t
                                amountStr = a
                                selectedIcon = ic
                            }
                        ) {
                            Text(
                                text = "$ic $t ₹$a",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                // Icon selector
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("☕", "🥛", "⛽", "🚖", "🍔", "🛒", "💊").forEach { em ->
                        Surface(
                            color = if (selectedIcon == em) Color(0xFF2563EB).copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant,
                            shape = CircleShape,
                            modifier = Modifier
                                .size(36.dp)
                                .clickable { selectedIcon = em }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(em, fontSize = 16.sp)
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Title (e.g. Chai)") },
                        singleLine = true,
                        modifier = Modifier.weight(1.2f)
                    )
                    OutlinedTextField(
                        value = amountStr,
                        onValueChange = { amountStr = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        label = { Text("₹ Amt") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(0.8f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("Cash", "Bank", "Credit Card").forEach { acc ->
                        FilterChip(
                            selected = selectedAccount == acc,
                            onClick = { selectedAccount = acc },
                            label = { Text(acc, fontSize = 11.sp, maxLines = 1, softWrap = false) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = selectedCategory,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Category") },
                        trailingIcon = {
                            Icon(Icons.Default.ArrowDropDown, contentDescription = null, modifier = Modifier.clickable { catMenuOpen = true })
                        },
                        modifier = Modifier.fillMaxWidth().clickable { catMenuOpen = true }
                    )
                    DropdownMenu(expanded = catMenuOpen, onDismissRequest = { catMenuOpen = false }) {
                        EXPENSE_CATEGORIES.forEach { cat ->
                            DropdownMenuItem(
                                text = { Text(cat) },
                                onClick = {
                                    selectedCategory = cat
                                    catMenuOpen = false
                                }
                            )
                        }
                    }
                }

                Button(
                    onClick = {
                        val amt = amountStr.toDoubleOrNull() ?: 0.0
                        if (title.isBlank() || amt <= 0.0) {
                            Toast.makeText(context, "Enter title and amount", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        onSave(title, amt, selectedCategory, selectedAccount, selectedIcon)
                        title = ""
                        amountStr = ""
                        Toast.makeText(context, "Template saved to Cloud!", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp).testTag("save_quick_template_button")
                ) {
                    Text("+ Save Quick Template", color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }

                if (templates.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                    Text("SAVED TEMPLATES (${templates.size})", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    templates.forEach { tpl ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${tpl.icon} ${tpl.title} • ${formatInr(tpl.amount)} (${tpl.accountType})",
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(end = 8.dp)
                            )
                            IconButton(onClick = { onDelete(tpl.id) }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color(0xFFEF4444), modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

// ============================================================================
// FEATURE #8: AUTO-RECURRING ENTRIES SCREEN (SALARY, RENT, SIP, BROADBAND, EMI)
// ============================================================================
@Composable
fun RecurringEntriesScreen(viewModel: ExpenseViewModel) {
    val context = LocalContext.current
    val recurringList by viewModel.recurringEntries.collectAsState()
    var showAddDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 28.dp)
    ) {
        item {
            SubScreenHeader(
                title = "Auto-Recurring",
                subtitle = "Auto-post Salary, Rent, SIP, Broadband & EMI monthly",
                onBack = { viewModel.navigateTo("more") },
                actionButton = {
                    Button(
                        onClick = { showAddDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.wrapContentWidth().testTag("recurring_add_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                }
            )
        }

        // Status & Run Now Banner
        item {
            Surface(
                color = Color(0xFF2563EB).copy(alpha = 0.1f),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, Color(0xFF2563EB).copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "Background Auto-Posting Active",
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Entries post once per month on their scheduled day",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            val posted = viewModel.runDueRecurringNow()
                            Toast.makeText(
                                context,
                                if (posted > 0) "Posted $posted due recurring entries!" else "All due entries are already up-to-date.",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.wrapContentWidth()
                    ) {
                        Text("Check Now", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                }
            }
        }

        if (recurringList.isEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth().padding(16.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Autorenew, contentDescription = null, tint = Color(0xFF2563EB), modifier = Modifier.size(40.dp))
                        Text("No Auto-Recurring rules yet", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(
                            "Add Salary, House Rent, Mutual Fund SIP, WiFi/Broadband or Loan EMI to auto-log every month.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        } else {
            items(recurringList, key = { it.id }) { item ->
                val isIncome = item.type == "Income"
                val accent = if (isIncome) Color(0xFF10B981) else Color(0xFFEF4444)
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 5.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = item.title,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Surface(
                                    color = accent.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = "Day ${item.dayOfMonth}",
                                        color = accent,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = "${item.category} • ${item.account}" +
                                        if (item.lastPostedMonth.isNotBlank()) " • Last: ${item.lastPostedMonth}" else "",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = (if (isIncome) "+ " else "- ") + formatInr(item.amount),
                                color = accent,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Switch(
                                checked = item.isActive,
                                onCheckedChange = { viewModel.toggleRecurringActive(item) }
                            )
                            IconButton(
                                onClick = { viewModel.deleteRecurringEntry(item.id) },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color(0xFFEF4444), modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var title by remember { mutableStateOf("") }
        var amountStr by remember { mutableStateOf("") }
        var type by remember { mutableStateOf("Expense") }
        var account by remember { mutableStateOf("Bank") }
        var dayStr by remember { mutableStateOf("1") }
        var category by remember { mutableStateOf("🏡 Rent & Maint.") }
        var catExpanded by remember { mutableStateOf(false) }

        val cats = if (type == "Income") INCOME_CATEGORIES else EXPENSE_CATEGORIES

        Dialog(onDismissRequest = { showAddDialog = false }) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth().imePadding()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Add Auto-Recurring Rule", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)

                    // Quick presets
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("Salary" to "Income", "House Rent" to "Expense", "SIP" to "Expense", "Broadband" to "Expense", "EMI" to "Expense").forEach { (preset, pType) ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.clickable {
                                    title = preset
                                    type = pType
                                    category = if (pType == "Income") INCOME_CATEGORIES.first() else EXPENSE_CATEGORIES.first()
                                }
                            ) {
                                Text(preset, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                            }
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = type == "Expense",
                            onClick = { type = "Expense"; category = EXPENSE_CATEGORIES.first() },
                            label = { Text("Debit (Expense)", fontSize = 12.sp, maxLines = 1, softWrap = false) },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = type == "Income",
                            onClick = { type = "Income"; category = INCOME_CATEGORIES.first() },
                            label = { Text("Credit (Income)", fontSize = 12.sp, maxLines = 1, softWrap = false) },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Title (e.g. Salary, Rent, Jio Fiber)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = amountStr,
                            onValueChange = { amountStr = it.filter { ch -> ch.isDigit() || ch == '.' } },
                            label = { Text("Amount (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1.2f)
                        )
                        OutlinedTextField(
                            value = dayStr,
                            onValueChange = { dayStr = it.filter { ch -> ch.isDigit() }.take(2) },
                            label = { Text("Day (1-28)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(0.8f)
                        )
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Bank", "Cash", "Credit Card").forEach { acc ->
                            FilterChip(
                                selected = account == acc,
                                onClick = { account = acc },
                                label = { Text(acc, fontSize = 11.sp, maxLines = 1, softWrap = false) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = category,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Category") },
                            trailingIcon = { Icon(Icons.Default.ArrowDropDown, contentDescription = null) },
                            modifier = Modifier.fillMaxWidth().clickable { catExpanded = true }
                        )
                        DropdownMenu(expanded = catExpanded, onDismissRequest = { catExpanded = false }) {
                            cats.forEach { c ->
                                DropdownMenuItem(text = { Text(c) }, onClick = { category = c; catExpanded = false })
                            }
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = { showAddDialog = false },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 46.dp)
                        ) {
                            Text("Cancel", maxLines = 1, softWrap = false)
                        }
                        Button(
                            onClick = {
                                val amt = amountStr.toDoubleOrNull() ?: 0.0
                                val day = (dayStr.toIntOrNull() ?: 1).coerceIn(1, 28)
                                if (title.isBlank() || amt <= 0.0) {
                                    Toast.makeText(context, "Enter valid title and amount", Toast.LENGTH_SHORT).show()
                                    return@Button
                                }
                                viewModel.saveRecurringEntry(title, amt, type, category, account, day)
                                showAddDialog = false
                                Toast.makeText(context, "Auto-recurring rule saved!", Toast.LENGTH_SHORT).show()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 46.dp)
                        ) {
                            Text("Save Rule", color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}

// ============================================================================
// FEATURE #9: VEHICLE FUEL & MILEAGE TRACKER SCREEN
// ============================================================================
@Composable
fun FuelMileageScreen(viewModel: ExpenseViewModel) {
    val context = LocalContext.current
    val fuelLogs by viewModel.fuelLogs.collectAsState()
    var showAddDialog by remember { mutableStateOf(false) }
    var activeTab by remember { mutableIntStateOf(0) } // 0 = Fuel & Mileage, 1 = Vehicle & Doc Expiry
    var addVehicleDocTrigger by remember { mutableIntStateOf(0) }

    val currentYm = remember { SimpleDateFormat("yyyy-MM", Locale.US).format(Date()) }
    val groupedByVehicle = remember(fuelLogs) {
        fuelLogs.groupBy { it.vehicleName.trim().ifBlank { "My Vehicle" } }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        SubScreenHeader(
            title = if (activeTab == 0) "Mileage & Fuel" else androidx.compose.ui.res.stringResource(com.rahuldevmurari.expensepro.R.string.vdoc_title),
            subtitle = if (activeTab == 0) "Live km/L or km/kg mileage & monthly fuel spend" else androidx.compose.ui.res.stringResource(com.rahuldevmurari.expensepro.R.string.vdoc_subtitle),
            onBack = { viewModel.navigateTo("smart_folder") },
            actionButton = {
                if (activeTab == 0) {
                    Button(
                        onClick = { showAddDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF59E0B)),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.wrapContentWidth().testTag("fuel_add_log_button")
                    ) {
                        Icon(Icons.Default.LocalGasStation, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Log", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                } else {
                    Button(
                        onClick = { addVehicleDocTrigger++ },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706)),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.wrapContentWidth().testTag("fuel_tab_add_vdoc_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            androidx.compose.ui.res.stringResource(com.rahuldevmurari.expensepro.R.string.vdoc_add_btn),
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        )

        // 2-Tab Switcher: Fuel & Mileage | Vehicle & Doc Expiry
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                0 to androidx.compose.ui.res.stringResource(com.rahuldevmurari.expensepro.R.string.vdoc_tab_fuel_mileage),
                1 to androidx.compose.ui.res.stringResource(com.rahuldevmurari.expensepro.R.string.vdoc_tab_vehicle_docs)
            ).forEach { (idx, label) ->
                val isSelected = activeTab == idx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSelected) Color(0xFFD97706) else Color.Transparent)
                        .clickable { activeTab = idx }
                        .padding(vertical = 9.dp, horizontal = 6.dp)
                        .testTag("fuel_screen_tab_$idx"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (activeTab == 1) {
            VehicleDocsListContent(
                viewModel = viewModel,
                externalAddTrigger = addVehicleDocTrigger,
                modifier = Modifier.weight(1f)
            )
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(bottom = 28.dp)
            ) {

        if (groupedByVehicle.isEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth().padding(16.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.LocalGasStation, contentDescription = null, tint = Color(0xFFF59E0B), modifier = Modifier.size(42.dp))
                        Text("No Fuel / Mileage logs yet", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(
                            "Log your Petrol, Diesel, or CNG refills here or directly from '+ Add Expense' under Petrol/Fuel to track live vehicle mileage!",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        } else {
            // Vehicle Summary Cards
            groupedByVehicle.forEach { (vehicleName, logs) ->
                item(key = "veh_summary_$vehicleName") {
                    val sortedByOdo = logs.sortedBy { it.odometerKm }
                    val latestMileage: Double? = if (sortedByOdo.size >= 2) {
                        val last = sortedByOdo.last()
                        val prev = sortedByOdo[sortedByOdo.size - 2]
                        val dist = last.odometerKm - prev.odometerKm
                        if (dist > 0.0 && last.fuelQuantity > 0.0) dist / last.fuelQuantity else null
                    } else null

                    val avgMileage: Double? = if (sortedByOdo.size >= 2) {
                        val totalDist = sortedByOdo.last().odometerKm - sortedByOdo.first().odometerKm
                        val totalFuelAfterFirst = sortedByOdo.drop(1).sumOf { it.fuelQuantity }
                        if (totalDist > 0.0 && totalFuelAfterFirst > 0.0) totalDist / totalFuelAfterFirst else null
                    } else null

                    val monthlySpend = logs.filter { it.date.startsWith(currentYm) }.sumOf { it.amount }
                    val unit = sortedByOdo.lastOrNull()?.unit ?: "L"

                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Default.DirectionsCar, contentDescription = null, tint = Color(0xFFF59E0B))
                                    Text(vehicleName, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text(
                                    text = "${logs.size} refills",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp
                                )
                            }

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Surface(
                                    color = Color(0xFF10B981).copy(alpha = 0.12f),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text("LIVE MILEAGE", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFF10B981))
                                        Text(
                                            text = if (latestMileage != null) "${String.format(Locale.US, "%.1f", latestMileage)} km/$unit" else "Need 2 logs",
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color(0xFF10B981),
                                            maxLines = 1
                                        )
                                        if (avgMileage != null) {
                                            Text("Avg: ${String.format(Locale.US, "%.1f", avgMileage)} km/$unit", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                                Surface(
                                    color = Color(0xFFF59E0B).copy(alpha = 0.12f),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text("THIS MONTH FUEL", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFFD97706))
                                        Text(
                                            text = formatInr(monthlySpend),
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1
                                        )
                                        Text("Odo: ${sortedByOdo.last().odometerKm.toLong()} km", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    text = "REFILL HISTORY",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                )
            }

            items(fuelLogs, key = { it.id }) { log ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = "${log.vehicleName} • ${log.fuelQuantity} ${log.unit}",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${log.date} • Odo: ${log.odometerKm.toLong()} km",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(formatInr(log.amount), color = Color(0xFFEF4444), fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                            IconButton(onClick = { viewModel.deleteFuelLog(log.id) }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color(0xFFEF4444), modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
            }
        }
    }

    if (showAddDialog) {
        var vehicle by remember { mutableStateOf(fuelLogs.firstOrNull()?.vehicleName ?: "My Bike / Car") }
        var odoStr by remember { mutableStateOf("") }
        var qtyStr by remember { mutableStateOf("") }
        var amtStr by remember { mutableStateOf("") }
        var unit by remember { mutableStateOf("L") }

        Dialog(onDismissRequest = { showAddDialog = false }) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth().imePadding()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Add Fuel & Mileage Log", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                    OutlinedTextField(
                        value = vehicle,
                        onValueChange = { vehicle = it },
                        label = { Text("Vehicle Name (e.g. WagonR CNG, Activa)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = odoStr,
                        onValueChange = { odoStr = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        label = { Text("Current Odometer Reading (km)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = qtyStr,
                            onValueChange = { qtyStr = it.filter { ch -> ch.isDigit() || ch == '.' } },
                            label = { Text("Fuel Qty ($unit)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = amtStr,
                            onValueChange = { amtStr = it.filter { ch -> ch.isDigit() || ch == '.' } },
                            label = { Text("Total ₹") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = unit == "L",
                            onClick = { unit = "L" },
                            label = { Text("Petrol/Diesel (L)", fontSize = 11.sp, maxLines = 1, softWrap = false) },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = unit == "kg",
                            onClick = { unit = "kg" },
                            label = { Text("CNG (kg)", fontSize = 11.sp, maxLines = 1, softWrap = false) },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = { showAddDialog = false },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 46.dp)
                        ) {
                            Text("Cancel", maxLines = 1, softWrap = false)
                        }
                        Button(
                            onClick = {
                                val odo = odoStr.toDoubleOrNull() ?: 0.0
                                val qty = qtyStr.toDoubleOrNull() ?: 0.0
                                val amt = amtStr.toDoubleOrNull() ?: 0.0
                                if (vehicle.isBlank() || odo <= 0.0 || qty <= 0.0) {
                                    Toast.makeText(context, "Enter valid vehicle, odometer & fuel qty", Toast.LENGTH_SHORT).show()
                                    return@Button
                                }
                                val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                                viewModel.saveFuelLog(vehicle, odo, qty, unit, amt, today)
                                showAddDialog = false
                                Toast.makeText(context, "Fuel log saved!", Toast.LENGTH_SHORT).show()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF59E0B)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 46.dp)
                        ) {
                            Text("Save Log", color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}

// ============================================================================
// PART 2: COMPLETE ANDROID 6.0+ NOTIFICATIONS & ALERTS SETTINGS SCREEN
// ============================================================================
@Composable
fun NotificationSettingsScreen(viewModel: ExpenseViewModel) {
    val context = LocalContext.current
    var settings by remember { mutableStateOf(NotificationHelper.loadSettings(context)) }
    var hasPermission by remember { mutableStateOf(NotificationHelper.hasNotificationPermission(context)) }

    var highExpInput by remember { mutableStateOf(settings.highExpenseLimit.toLong().toString()) }
    var lowCashInput by remember { mutableStateOf(settings.lowCashLimit.toLong().toString()) }
    var lowBankInput by remember { mutableStateOf(settings.lowBankLimit.toLong().toString()) }

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted || NotificationHelper.hasNotificationPermission(context)
        if (hasPermission) {
            Toast.makeText(context, "Notifications enabled!", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(context, "Notification permission denied. Enable in Phone Settings.", Toast.LENGTH_LONG).show()
        }
    }

    fun updateSettings(updated: NotificationSettings) {
        settings = updated
        NotificationHelper.saveSettings(context, updated)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 28.dp)
    ) {
        item {
            SubScreenHeader(
                title = "Notifications & Alerts",
                subtitle = "Android 6.0+ compatible smart alerts & limits",
                onBack = { viewModel.navigateTo("more") }
            )
        }

        // Android 13+ Runtime Permission Banner
        if (!hasPermission) {
            item {
                Surface(
                    color = Color(0xFFEF4444).copy(alpha = 0.12f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text("Notification Permission Required", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFFEF4444))
                            Text("Allow notifications to receive alerts on Android 13+", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Button(
                            onClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444)),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text("Allow", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }

        // Master Toggle + Send Test Notification
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, if (settings.masterEnabled) Color(0xFF2563EB) else MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text("Master Notifications", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                            Text("Enable or pause all ExpensePro alerts", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = settings.masterEnabled,
                            onCheckedChange = { updateSettings(settings.copy(masterEnabled = it)) },
                            modifier = Modifier.testTag("notif_master_switch")
                        )
                    }

                    Button(
                        onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !NotificationHelper.hasNotificationPermission(context)) {
                                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                val sent = NotificationHelper.sendTestNotification(context)
                                Toast.makeText(
                                    context,
                                    if (sent) "Test notification sent!" else "Enable notifications in phone settings",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 46.dp)
                            .testTag("send_test_notification_button")
                    ) {
                        Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Send Test Notification", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                }
            }
        }

        // Individual Category Toggles
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("ALERT CATEGORIES", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)

                    NotifToggleRow("Udhaar 7d/15d Overdue & Part Pay", "Overdue badges, kisht & split alerts", settings.udhaarOverdue) {
                        updateSettings(settings.copy(udhaarOverdue = it))
                    }
                    NotifToggleRow("Auto-Recurring Entries Posted", "Notify when Salary/Rent/SIP auto-posts", settings.recurringAlerts) {
                        updateSettings(settings.copy(recurringAlerts = it))
                    }
                    NotifToggleRow("Budget 80% / 100% Instant Alert", "Warn immediately on monthly budget crossing", settings.budgetAlerts) {
                        updateSettings(settings.copy(budgetAlerts = it))
                    }
                    NotifToggleRow("Upcoming Bills, EMI & Subscriptions", "Reminders 3 days, 1 day & same day", settings.upcomingBills) {
                        updateSettings(settings.copy(upcomingBills = it))
                    }
                    NotifToggleRow("Low Balance Alert (Cash & Bank)", "Instant alert when Cash/Bank drops low", settings.lowBalance) {
                        updateSettings(settings.copy(lowBalance = it))
                    }
                    NotifToggleRow("High Expense Alert", "Instant alert for large single expenses", settings.highExpense) {
                        updateSettings(settings.copy(highExpense = it))
                    }
                    NotifToggleRow("Gullak Milestones (50%/75%/100%)", "Celebrate savings milestones & monthly check", settings.gullakMilestones) {
                        updateSettings(settings.copy(gullakMilestones = it))
                    }
                    NotifToggleRow("Vehicle Mileage Update", "Live km/L or km/kg & monthly fuel spend", settings.mileageAlerts) {
                        updateSettings(settings.copy(mileageAlerts = it))
                    }
                    NotifToggleRow("Daily Safe-to-Spend (9 AM) & Hisab (9 PM)", "Daily morning budget & night entry reminder", settings.dailyReminders) {
                        updateSettings(settings.copy(dailyReminders = it))
                    }
                    NotifToggleRow("Weekly Summary & Monthly 1st PDF", "Sunday 8 PM summary & 1st-of-month passbook", settings.weeklyMonthlySummary) {
                        updateSettings(settings.copy(weeklyMonthlySummary = it))
                    }
                    NotifToggleRow("Family Room Alerts", "Instant alert when a partner or family member adds an entry", settings.smsFamilyAlerts) {
                        updateSettings(settings.copy(smsFamilyAlerts = it))
                    }
                }
            }
        }

        // Editable Alert Threshold Limits
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("CUSTOM ALERT LIMITS (₹)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)

                    OutlinedTextField(
                        value = highExpInput,
                        onValueChange = { highExpInput = it.filter { ch -> ch.isDigit() } },
                        label = { Text("High Expense Alert Threshold (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = lowCashInput,
                            onValueChange = { lowCashInput = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Low Cash (< ₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = lowBankInput,
                            onValueChange = { lowBankInput = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Low Bank (< ₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Button(
                        onClick = {
                            val hi = highExpInput.toDoubleOrNull() ?: 5000.0
                            val lc = lowCashInput.toDoubleOrNull() ?: 500.0
                            val lb = lowBankInput.toDoubleOrNull() ?: 2000.0
                            updateSettings(
                                settings.copy(
                                    highExpenseLimit = hi,
                                    lowCashLimit = lc,
                                    lowBankLimit = lb
                                )
                            )
                            Toast.makeText(context, "Alert limits saved!", Toast.LENGTH_SHORT).show()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp)
                    ) {
                        Text("Save Alert Limits", color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

@Composable
private fun NotifToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
