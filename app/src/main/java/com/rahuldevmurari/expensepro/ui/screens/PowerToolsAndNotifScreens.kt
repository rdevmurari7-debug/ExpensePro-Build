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
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import com.rahuldevmurari.expensepro.data.model.FuelLog
import com.rahuldevmurari.expensepro.data.model.QuickTemplate
import com.rahuldevmurari.expensepro.data.model.RecurringEntry
import com.rahuldevmurari.expensepro.data.model.VehicleMaintenanceLog
import com.rahuldevmurari.expensepro.ui.components.EXPENSE_CATEGORIES
import com.rahuldevmurari.expensepro.ui.components.INCOME_CATEGORIES
import com.rahuldevmurari.expensepro.ui.components.NotificationHealthFixCard
import com.rahuldevmurari.expensepro.ui.components.formatInr
import com.rahuldevmurari.expensepro.ui.viewmodel.ExpenseViewModel
import com.rahuldevmurari.expensepro.util.MoneyAndDateUtils
import com.rahuldevmurari.expensepro.util.NotificationHelper
import com.rahuldevmurari.expensepro.util.NotificationSettings
import com.rahuldevmurari.expensepro.util.VehicleMileageCalculator
import androidx.compose.ui.res.stringResource
import com.rahuldevmurari.expensepro.R
import java.text.SimpleDateFormat
import java.util.Calendar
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
                        onValueChange = { amountStr = com.rahuldevmurari.expensepro.util.MoneyAndDateUtils.sanitizeDecimalInput(it) },
                        label = { Text("₹ Amt") },
                        keyboardOptions = KeyboardOptions(
                            capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                            autoCorrectEnabled = false,
                            keyboardType = KeyboardType.Decimal,
                            imeAction = androidx.compose.ui.text.input.ImeAction.Done
                        ),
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
    var editingRecurring by remember { mutableStateOf<RecurringEntry?>(null) }
    var confirmVariableEntry by remember { mutableStateOf<RecurringEntry?>(null) }
    var deleteConfirmEntry by remember { mutableStateOf<RecurringEntry?>(null) }
    val currentYm = remember { SimpleDateFormat("yyyy-MM", Locale.US).format(Date()) }
    val todayIso = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }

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
                        onClick = {
                            editingRecurring = null
                            showAddDialog = true
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.wrapContentWidth().heightIn(min = 48.dp).testTag("recurring_add_button")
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
                            text = "Pause, skip a month, set end limits or variable bills",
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
                        modifier = Modifier.wrapContentWidth().heightIn(min = 48.dp).testTag("recurring_check_now_btn")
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
                val isSkippedThisMonth = item.skippedMonths.contains(currentYm)
                val isPostedThisMonth = item.lastPostedMonth == currentYm
                val isEndedByMax = item.maxOccurrences > 0 && item.occurrencesPosted >= item.maxOccurrences
                val isEndedByDate = item.endDate.isNotBlank() && todayIso > item.endDate
                val isEnded = isEndedByMax || isEndedByDate

                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(
                        1.dp,
                        when {
                            item.isPaused -> Color(0xFFF59E0B).copy(alpha = 0.5f)
                            isEnded -> MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
                            else -> MaterialTheme.colorScheme.outline
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 5.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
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
                                Row(
                                    modifier = Modifier.padding(top = 4.dp).horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (item.isPaused) {
                                        StatusMiniBadge("Paused", Color(0xFFF59E0B))
                                    }
                                    if (isSkippedThisMonth) {
                                        StatusMiniBadge("Skipped $currentYm", Color(0xFF6366F1))
                                    }
                                    if (item.isVariableAmount) {
                                        StatusMiniBadge("Variable", Color(0xFF0EA5E9))
                                    }
                                    if (isEnded) {
                                        StatusMiniBadge(
                                            if (isEndedByMax) "Ended (${item.occurrencesPosted}/${item.maxOccurrences})" else "Ended (${item.endDate})",
                                            Color(0xFF64748B)
                                        )
                                    } else if (item.maxOccurrences > 0) {
                                        StatusMiniBadge("${item.occurrencesPosted}/${item.maxOccurrences} posted", Color(0xFF10B981))
                                    } else if (item.endDate.isNotBlank()) {
                                        StatusMiniBadge("Until ${item.endDate}", Color(0xFF64748B))
                                    }
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "${item.category} • ${item.account}" +
                                        if (item.lastPostedMonth.isNotBlank()) " • Last: ${item.lastPostedMonth}" else "",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = (if (isIncome) "+ " else "- ") +
                                        if (item.isVariableAmount && item.amount <= 0.0) "Variable ₹"
                                        else formatInr(item.amount) + if (item.isVariableAmount) " (est.)" else "",
                                    color = accent,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Switch(
                                    checked = item.isActive,
                                    onCheckedChange = { viewModel.toggleRecurringActive(item) },
                                    modifier = Modifier.testTag("rec_active_${item.id}")
                                )
                                IconButton(
                                    onClick = {
                                        editingRecurring = item
                                        showAddDialog = true
                                    },
                                    modifier = Modifier.testTag("rec_edit_${item.id}")
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit Rule", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = { deleteConfirmEntry = item },
                                    modifier = Modifier.testTag("rec_delete_${item.id}")
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete Rule", tint = Color(0xFFEF4444), modifier = Modifier.size(18.dp))
                                }
                            }
                        }

                        // Action chips: Pause/Resume, Skip This Month, Confirm & Log (for Variable)
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { viewModel.toggleRecurringPause(item) },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.heightIn(min = 48.dp).testTag("rec_pause_${item.id}")
                            ) {
                                Icon(
                                    if (item.isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    if (item.isPaused) "Resume" else "Pause",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }

                            if (!isSkippedThisMonth && !isPostedThisMonth && !isEnded) {
                                OutlinedButton(
                                    onClick = {
                                        viewModel.skipRecurringThisMonth(item)
                                        Toast.makeText(context, "Skipped ${item.title} for $currentYm", Toast.LENGTH_SHORT).show()
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("rec_skip_${item.id}")
                                ) {
                                    Icon(Icons.Default.SkipNext, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        "Skip This Month",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }

                            if (item.isVariableAmount && !isPostedThisMonth && !isSkippedThisMonth && !isEnded) {
                                Button(
                                    onClick = { confirmVariableEntry = item },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0EA5E9)),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("rec_confirm_var_${item.id}")
                                ) {
                                    Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        "Confirm & Log",
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        val editing = editingRecurring
        var title by remember(editing) { mutableStateOf(editing?.title.orEmpty()) }
        var amountStr by remember(editing) {
            mutableStateOf(editing?.amount?.takeIf { it > 0.0 }?.toString().orEmpty())
        }
        var type by remember(editing) { mutableStateOf(editing?.type?.ifBlank { null } ?: "Expense") }
        var account by remember(editing) { mutableStateOf(editing?.account?.ifBlank { null } ?: "Bank") }
        var dayStr by remember(editing) { mutableStateOf((editing?.dayOfMonth ?: 1).toString()) }
        var category by remember(editing) { mutableStateOf(editing?.category?.ifBlank { null } ?: "🏡 Rent & Maint.") }
        var catExpanded by remember { mutableStateOf(false) }
        var isVariableAmount by remember(editing) { mutableStateOf(editing?.isVariableAmount ?: false) }
        var endDate by remember(editing) { mutableStateOf(editing?.endDate.orEmpty()) }
        var maxOccStr by remember(editing) {
            mutableStateOf(editing?.maxOccurrences?.takeIf { it > 0 }?.toString().orEmpty())
        }

        val cats = if (type == "Income") INCOME_CATEGORIES else EXPENSE_CATEGORIES

        Dialog(onDismissRequest = { showAddDialog = false; editingRecurring = null }) {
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
                    Text(
                        if (editing == null) "Add Auto-Recurring Rule" else "Edit Auto-Recurring Rule",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold
                    )

                    if (editing == null) {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("Salary" to "Income", "House Rent" to "Expense", "SIP" to "Expense", "Broadband" to "Expense", "EMI" to "Expense").forEach { (preset, pType) ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clickable {
                                            title = preset
                                            type = pType
                                            category = if (pType == "Income") INCOME_CATEGORIES.first() else EXPENSE_CATEGORIES.first()
                                        }
                                ) {
                                    Text(preset, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                                }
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

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text("Variable Amount", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Ask for final amount before posting (e.g. Electricity/Credit bill)",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = isVariableAmount,
                            onCheckedChange = { isVariableAmount = it },
                            modifier = Modifier.testTag("rec_variable_switch")
                        )
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = amountStr,
                            onValueChange = { amountStr = MoneyAndDateUtils.sanitizeDecimalInput(it) },
                            label = { Text(if (isVariableAmount) "Est. Amount (₹)" else "Amount (₹)") },
                            keyboardOptions = KeyboardOptions(
                                capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                                autoCorrectEnabled = false,
                                keyboardType = KeyboardType.Decimal,
                                imeAction = androidx.compose.ui.text.input.ImeAction.Next
                            ),
                            singleLine = true,
                            modifier = Modifier.weight(1.2f)
                        )
                        OutlinedTextField(
                            value = dayStr,
                            onValueChange = { dayStr = it.filter { ch -> ch.isDigit() }.take(2) },
                            label = { Text("Day (1-28)") },
                            keyboardOptions = KeyboardOptions(
                                capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                                autoCorrectEnabled = false,
                                keyboardType = KeyboardType.Number,
                                imeAction = androidx.compose.ui.text.input.ImeAction.Next
                            ),
                            singleLine = true,
                            modifier = Modifier.weight(0.8f)
                        )
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = endDate,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("End Date (opt.)") },
                            placeholder = { Text("Never") },
                            trailingIcon = {
                                if (endDate.isNotBlank()) {
                                    IconButton(onClick = { endDate = "" }) {
                                        Icon(Icons.Default.Close, contentDescription = "Clear End Date", modifier = Modifier.size(16.dp))
                                    }
                                } else {
                                    IconButton(
                                        onClick = {
                                            val cal = Calendar.getInstance()
                                            DatePickerDialog(
                                                context,
                                                { _, y, m, d ->
                                                    endDate = String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d)
                                                },
                                                cal.get(Calendar.YEAR),
                                                cal.get(Calendar.MONTH),
                                                cal.get(Calendar.DAY_OF_MONTH)
                                            ).show()
                                        }
                                    ) {
                                        Icon(Icons.Default.DateRange, contentDescription = "Pick End Date", modifier = Modifier.size(16.dp))
                                    }
                                }
                            },
                            singleLine = true,
                            modifier = Modifier.weight(1.2f).testTag("rec_end_date_input")
                        )
                        OutlinedTextField(
                            value = maxOccStr,
                            onValueChange = { maxOccStr = it.filter { ch -> ch.isDigit() }.take(3) },
                            label = { Text("Max Runs") },
                            placeholder = { Text("∞") },
                            keyboardOptions = KeyboardOptions(
                                capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                                autoCorrectEnabled = false,
                                keyboardType = KeyboardType.Number,
                                imeAction = androidx.compose.ui.text.input.ImeAction.Done
                            ),
                            singleLine = true,
                            modifier = Modifier.weight(0.8f).testTag("rec_max_occ_input")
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
                            onClick = { showAddDialog = false; editingRecurring = null },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Text("Cancel", maxLines = 1, softWrap = false)
                        }
                        Button(
                            onClick = {
                                val amt = amountStr.toDoubleOrNull() ?: 0.0
                                val day = (dayStr.toIntOrNull() ?: 1).coerceIn(1, 28)
                                val maxOcc = (maxOccStr.toIntOrNull() ?: 0).coerceAtLeast(0)
                                if (title.isBlank() || (amt <= 0.0 && !isVariableAmount)) {
                                    Toast.makeText(context, "Enter valid title and amount", Toast.LENGTH_SHORT).show()
                                    return@Button
                                }
                                viewModel.saveRecurringEntry(
                                    title = title,
                                    amount = amt,
                                    type = type,
                                    category = category,
                                    account = account,
                                    dayOfMonth = day,
                                    existingId = editing?.id,
                                    isActive = editing?.isActive ?: true,
                                    lastPostedMonth = editing?.lastPostedMonth.orEmpty(),
                                    isPaused = editing?.isPaused ?: false,
                                    skippedMonths = editing?.skippedMonths.orEmpty(),
                                    endDate = endDate,
                                    maxOccurrences = maxOcc,
                                    occurrencesPosted = editing?.occurrencesPosted ?: 0,
                                    isVariableAmount = isVariableAmount,
                                    nextRunDate = editing?.nextRunDate.orEmpty()
                                )
                                showAddDialog = false
                                editingRecurring = null
                                Toast.makeText(context, "Auto-recurring rule saved!", Toast.LENGTH_SHORT).show()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("rec_save_btn")
                        ) {
                            Text("Save Rule", color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }

    confirmVariableEntry?.let { target ->
        var actualAmtStr by remember(target) {
            mutableStateOf(target.amount.takeIf { it > 0.0 }?.toString().orEmpty())
        }
        var selectedAcc by remember(target) { mutableStateOf(target.account.ifBlank { "Bank" }) }
        AlertDialog(
            onDismissRequest = { confirmVariableEntry = null },
            title = { Text("Confirm & Log ${target.title}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Enter the exact amount for $currentYm to log this ${target.type.lowercase()}.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = actualAmtStr,
                        onValueChange = { actualAmtStr = MoneyAndDateUtils.sanitizeDecimalInput(it) },
                        label = { Text("Final Amount (₹)") },
                        keyboardOptions = KeyboardOptions(
                            capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                            autoCorrectEnabled = false,
                            keyboardType = KeyboardType.Decimal,
                            imeAction = androidx.compose.ui.text.input.ImeAction.Done
                        ),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("rec_var_confirm_amount")
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Bank", "Cash", "Credit Card").forEach { acc ->
                            FilterChip(
                                selected = selectedAcc == acc,
                                onClick = { selectedAcc = acc },
                                label = { Text(acc, fontSize = 11.sp, maxLines = 1, softWrap = false) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val amt = actualAmtStr.toDoubleOrNull() ?: 0.0
                        if (amt <= 0.0) {
                            Toast.makeText(context, "Enter a valid amount > 0", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        viewModel.confirmVariableRecurring(target, amt, selectedAcc)
                        confirmVariableEntry = null
                        Toast.makeText(context, "Logged ${formatInr(amt)} for ${target.title}!", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0EA5E9)),
                    modifier = Modifier.testTag("rec_var_confirm_save")
                ) {
                    Text("Log Entry", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmVariableEntry = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    deleteConfirmEntry?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteConfirmEntry = null },
            title = { Text("Delete Recurring Rule?") },
            text = { Text("Remove \"${target.title}\" and cancel its scheduled reminders?") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteRecurringEntry(target.id)
                        deleteConfirmEntry = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                ) {
                    Text("Delete", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirmEntry = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun StatusMiniBadge(text: String, color: Color) {
    Surface(
        color = color.copy(alpha = 0.14f),
        shape = RoundedCornerShape(6.dp)
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

// ============================================================================
// FEATURE #9: VEHICLE FUEL & MILEAGE TRACKER SCREEN
// ============================================================================
@Composable
fun FuelMileageScreen(viewModel: ExpenseViewModel) {
    val context = LocalContext.current
    val fuelLogs by viewModel.fuelLogs.collectAsState()
    val maintenanceLogs by viewModel.vehicleMaintenanceLogs.collectAsState()
    var showAddDialog by remember { mutableStateOf(false) }
    var editingLog by remember { mutableStateOf<FuelLog?>(null) }
    var deleteFuelTarget by remember { mutableStateOf<FuelLog?>(null) }
    var showMaintDialog by remember { mutableStateOf(false) }
    var editingMaintLog by remember { mutableStateOf<VehicleMaintenanceLog?>(null) }
    var deleteMaintTarget by remember { mutableStateOf<VehicleMaintenanceLog?>(null) }
    var activeTab by remember { mutableIntStateOf(0) } // 0 = Fuel & Mileage, 1 = Vehicle & Doc Expiry
    var addVehicleDocTrigger by remember { mutableIntStateOf(0) }

    val currentYm = remember { SimpleDateFormat("yyyy-MM", Locale.US).format(Date()) }
    val summaries = remember(fuelLogs, maintenanceLogs) {
        VehicleMileageCalculator.calculateAll(fuelLogs, maintenanceLogs)
    }
    val summaryByVehicleKey = remember(summaries) {
        summaries.associateBy { it.vehicleName.trim().lowercase(Locale.US) }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        SubScreenHeader(
            title = if (activeTab == 0) "Mileage & Fuel" else androidx.compose.ui.res.stringResource(com.rahuldevmurari.expensepro.R.string.vdoc_title),
            subtitle = if (activeTab == 0) "Live km/L or km/kg, Cost/km & monthly fuel spend" else androidx.compose.ui.res.stringResource(com.rahuldevmurari.expensepro.R.string.vdoc_subtitle),
            onBack = { viewModel.navigateTo("smart_folder") },
            actionButton = {
                if (activeTab == 0) {
                    Button(
                        onClick = {
                            editingLog = null
                            showAddDialog = true
                        },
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

                if (summaries.isEmpty()) {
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
                                    "Log 2 Full Tank refills to see accurate Tank-to-Tank km/L (or km/kg). Add servicing & repairs below for Total Running Cost (₹/km)!",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                } else {
                    // Vehicle Summary Cards (Strict Tank-to-Tank + Total Running Cost ₹/km)
                    items(summaries, key = { "veh_summary_${it.vehicleName}" }) { summary ->
                        val vLogs = fuelLogs.filter { it.vehicleName.trim().equals(summary.vehicleName, ignoreCase = true) }
                        val lastLog = vLogs.maxByOrNull { it.odometerKm }
                        val monthlyFuel = vLogs.filter { it.date.startsWith(currentYm) }.sumOf { it.amount }
                        val unit = summary.unit.ifBlank { "L" }
                        val latestFuelType = lastLog?.fuelType?.ifBlank { null } ?: if (unit == "kg") "CNG" else "Petrol"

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
                                        Text(summary.vehicleName, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Surface(
                                            color = Color(0xFFF59E0B).copy(alpha = 0.16f),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = latestFuelType,
                                                color = Color(0xFFD97706),
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${vLogs.size} refills • ${summary.fullTankCount} full",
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
                                            Text("TANK-TO-TANK", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFF10B981))
                                            Text(
                                                text = if (summary.tankToTankMileage != null) {
                                                    "${String.format(Locale.US, "%.1f", summary.tankToTankMileage)} km/$unit"
                                                } else {
                                                    "Need 2 Full fills"
                                                },
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = Color(0xFF10B981),
                                                maxLines = 1
                                            )
                                            Text(
                                                text = if (lastLog != null) "Odo: ${lastLog.odometerKm.toLong()} km" else "No refills yet",
                                                fontSize = 10.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Surface(
                                        color = Color(0xFF2563EB).copy(alpha = 0.12f),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Column(modifier = Modifier.padding(10.dp)) {
                                            Text("TOTAL COST / KM", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFF2563EB))
                                            Text(
                                                text = if (summary.totalRunningCostPerKm != null) {
                                                    "₹${String.format(Locale.US, "%.2f", summary.totalRunningCostPerKm)}/km"
                                                } else "—",
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = Color(0xFF2563EB),
                                                maxLines = 1
                                            )
                                            Text(
                                                text = if (summary.fuelCostPerKm != null && summary.maintenanceCostPerKm != null) {
                                                    "Fuel ₹${String.format(Locale.US, "%.1f", summary.fuelCostPerKm)} • Svc ₹${String.format(Locale.US, "%.1f", summary.maintenanceCostPerKm)}"
                                                } else {
                                                    "Month: ${formatInr(monthlyFuel)}"
                                                },
                                                fontSize = 10.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Fuel: ${formatInr(summary.totalFuelCost)}",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "Service/Care: ${formatInr(summary.totalMaintenanceCost)}",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "Dist: ${summary.totalTrackedKm.toLong()} km",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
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
                        val vSummary = summaryByVehicleKey[log.vehicleName.trim().lowercase(Locale.US)]
                        val tankMileage = vSummary?.mileageByFullTankLogId?.get(log.id)

                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                        Text(
                                            text = "${log.vehicleName} • ${log.fuelQuantity} ${log.unit}",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        Surface(
                                            color = Color(0xFFF59E0B).copy(alpha = 0.14f),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = log.fuelType.ifBlank { if (log.unit == "kg") "CNG" else "Petrol" },
                                                color = Color(0xFFD97706),
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                            )
                                        }
                                        Surface(
                                            color = if (log.isFullTank) Color(0xFF10B981).copy(alpha = 0.14f) else Color(0xFF6366F1).copy(alpha = 0.14f),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = if (log.isFullTank) "Full Tank" else "Partial",
                                                color = if (log.isFullTank) Color(0xFF10B981) else Color(0xFF6366F1),
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = buildString {
                                            append(log.date)
                                            if (log.previousOdometerKm > 0.0) {
                                                append(" • ${log.previousOdometerKm.toLong()}→${log.odometerKm.toLong()} km")
                                            } else {
                                                append(" • Odo: ${log.odometerKm.toLong()} km")
                                            }
                                        },
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 11.sp
                                    )
                                    if (tankMileage != null) {
                                        Text(
                                            text = "Tank-to-Tank: ${String.format(Locale.US, "%.1f", tankMileage)} km/${log.unit}",
                                            color = Color(0xFF10B981),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    if (log.notes.isNotBlank()) {
                                        Text(
                                            text = log.notes,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(formatInr(log.amount), color = Color(0xFFEF4444), fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                                    IconButton(
                                        onClick = {
                                            editingLog = log
                                            showAddDialog = true
                                        },
                                        modifier = Modifier.testTag("fuel_edit_${log.id}")
                                    ) {
                                        Icon(Icons.Default.Edit, contentDescription = "Edit Fuel Log", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(
                                        onClick = { deleteFuelTarget = log },
                                        modifier = Modifier.testTag("fuel_delete_${log.id}")
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete Fuel Log", tint = Color(0xFFEF4444), modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                // Service / Repair / Tyre / Battery Maintenance Log section
                vehicleMaintenanceListSection(
                    maintenanceLogs = maintenanceLogs,
                    onAddClick = {
                        editingMaintLog = null
                        showMaintDialog = true
                    },
                    onEditClick = { mLog ->
                        editingMaintLog = mLog
                        showMaintDialog = true
                    },
                    onDeleteClick = { mLog ->
                        deleteMaintTarget = mLog
                    }
                )
            }
        }
    }

    if (showAddDialog) {
        val initialVehicle = editingLog?.vehicleName ?: fuelLogs.firstOrNull()?.vehicleName ?: "My Bike / Car"
        var vehicle by remember(editingLog) { mutableStateOf(initialVehicle) }
        var fuelType by remember(editingLog) {
            mutableStateOf(
                editingLog?.fuelType?.ifBlank { null }
                    ?: if (editingLog?.unit == "kg") "CNG" else "Petrol"
            )
        }
        val inferredPrevOdo = remember(vehicle, editingLog, fuelLogs) {
            if (editingLog != null) {
                editingLog?.previousOdometerKm?.takeIf { it > 0.0 }?.toLong()?.toString().orEmpty()
            } else {
                fuelLogs.filter { it.vehicleName.equals(vehicle.trim(), ignoreCase = true) }
                    .maxByOrNull { it.odometerKm }
                    ?.odometerKm?.toLong()?.toString().orEmpty()
            }
        }
        var prevOdoStr by remember(editingLog, inferredPrevOdo) { mutableStateOf(inferredPrevOdo) }
        var odoStr by remember(editingLog) {
            mutableStateOf(editingLog?.odometerKm?.takeIf { it > 0.0 }?.toLong()?.toString().orEmpty())
        }
        var qtyStr by remember(editingLog) {
            mutableStateOf(editingLog?.fuelQuantity?.takeIf { it > 0.0 }?.toString().orEmpty())
        }
        var amtStr by remember(editingLog) {
            mutableStateOf(editingLog?.amount?.takeIf { it > 0.0 }?.toLong()?.toString().orEmpty())
        }
        var dateStr by remember(editingLog) {
            mutableStateOf(editingLog?.date?.ifBlank { null } ?: SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()))
        }
        var isFullTank by remember(editingLog) { mutableStateOf(editingLog?.isFullTank ?: true) }
        var notesStr by remember(editingLog) { mutableStateOf(editingLog?.notes.orEmpty()) }
        val unit = if (fuelType == "CNG") "kg" else "L"

        val livePrev = prevOdoStr.toDoubleOrNull() ?: 0.0
        val liveCur = odoStr.toDoubleOrNull() ?: 0.0
        val liveQty = qtyStr.toDoubleOrNull() ?: 0.0
        val liveAmt = amtStr.toDoubleOrNull() ?: 0.0
        val liveDist = if (livePrev > 0.0 && liveCur > livePrev) liveCur - livePrev else 0.0
        val liveMileage = if (liveDist > 0.0 && liveQty > 0.0) liveDist / liveQty else null
        val liveCostKm = if (liveDist > 0.0 && liveAmt > 0.0) liveAmt / liveDist else null

        Dialog(onDismissRequest = { showAddDialog = false; editingLog = null }) {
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
                    Text(
                        text = if (editingLog == null) "Add Fuel & Mileage Log" else "Edit Fuel & Mileage Log",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    OutlinedTextField(
                        value = vehicle,
                        onValueChange = { vehicle = it },
                        label = { Text("Vehicle Name (e.g. WagonR CNG, Activa)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Fuel Type Selector: Petrol / Diesel / CNG
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Petrol", "Diesel", "CNG").forEach { ft ->
                            FilterChip(
                                selected = fuelType == ft,
                                onClick = { fuelType = ft },
                                label = {
                                    Text(
                                        text = if (ft == "CNG") "CNG (kg)" else "$ft (L)",
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                },
                                modifier = Modifier.weight(1f).testTag("fuel_type_chip_$ft")
                            )
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = prevOdoStr,
                            onValueChange = { prevOdoStr = com.rahuldevmurari.expensepro.util.MoneyAndDateUtils.sanitizeDecimalInput(it) },
                            label = { Text("Previous Odo (km)", fontSize = 11.sp) },
                            keyboardOptions = KeyboardOptions(
                                capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                                autoCorrectEnabled = false,
                                keyboardType = KeyboardType.Decimal,
                                imeAction = androidx.compose.ui.text.input.ImeAction.Next
                            ),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("fuel_prev_odo_input")
                        )
                        OutlinedTextField(
                            value = odoStr,
                            onValueChange = { odoStr = com.rahuldevmurari.expensepro.util.MoneyAndDateUtils.sanitizeDecimalInput(it) },
                            label = { Text("Current Odo (km)", fontSize = 11.sp) },
                            keyboardOptions = KeyboardOptions(
                                capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                                autoCorrectEnabled = false,
                                keyboardType = KeyboardType.Decimal,
                                imeAction = androidx.compose.ui.text.input.ImeAction.Next
                            ),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("fuel_curr_odo_input")
                        )
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = qtyStr,
                            onValueChange = { qtyStr = com.rahuldevmurari.expensepro.util.MoneyAndDateUtils.sanitizeDecimalInput(it) },
                            label = { Text("Fuel Qty ($unit)") },
                            keyboardOptions = KeyboardOptions(
                                capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                                autoCorrectEnabled = false,
                                keyboardType = KeyboardType.Decimal,
                                imeAction = androidx.compose.ui.text.input.ImeAction.Next
                            ),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = amtStr,
                            onValueChange = { amtStr = com.rahuldevmurari.expensepro.util.MoneyAndDateUtils.sanitizeDecimalInput(it) },
                            label = { Text("Total ₹") },
                            keyboardOptions = KeyboardOptions(
                                capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                                autoCorrectEnabled = false,
                                keyboardType = KeyboardType.Decimal,
                                imeAction = androidx.compose.ui.text.input.ImeAction.Done
                            ),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (liveMileage != null) {
                        Surface(
                            color = Color(0xFF10B981).copy(alpha = 0.12f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Trip: ${liveDist.toLong()} km • ${String.format(Locale.US, "%.1f", liveMileage)} km/$unit",
                                    color = Color(0xFF10B981),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                if (liveCostKm != null) {
                                    Text(
                                        text = "₹${String.format(Locale.US, "%.2f", liveCostKm)}/km",
                                        color = Color(0xFF2563EB),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold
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
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text("Full Tank Fill", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Turn off for partial top-ups (included in next Full Tank mileage)",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = isFullTank,
                            onCheckedChange = { isFullTank = it },
                            modifier = Modifier.testTag("fuel_full_tank_switch")
                        )
                    }

                    OutlinedTextField(
                        value = notesStr,
                        onValueChange = { notesStr = it },
                        label = { Text("Notes / Petrol Pump (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("fuel_notes_input")
                    )

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = { showAddDialog = false; editingLog = null },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Text("Cancel", maxLines = 1, softWrap = false)
                        }
                        Button(
                            onClick = {
                                val prevOdo = prevOdoStr.toDoubleOrNull() ?: 0.0
                                val odo = odoStr.toDoubleOrNull() ?: 0.0
                                val qty = qtyStr.toDoubleOrNull() ?: 0.0
                                val amt = amtStr.toDoubleOrNull() ?: 0.0
                                if (vehicle.isBlank() || odo <= 0.0 || qty <= 0.0) {
                                    Toast.makeText(context, "Enter valid vehicle, odometer & fuel qty", Toast.LENGTH_SHORT).show()
                                    return@Button
                                }
                                if (prevOdo > 0.0 && prevOdo >= odo) {
                                    Toast.makeText(context, "Current odometer must be greater than previous odometer", Toast.LENGTH_SHORT).show()
                                    return@Button
                                }
                                viewModel.saveFuelLog(
                                    vehicleName = vehicle,
                                    odometerKm = odo,
                                    fuelQuantity = qty,
                                    unit = unit,
                                    amount = amt,
                                    date = dateStr,
                                    existingId = editingLog?.id,
                                    fuelType = fuelType,
                                    previousOdometerKm = prevOdo,
                                    isFullTank = isFullTank,
                                    notes = notesStr.trim()
                                )
                                showAddDialog = false
                                editingLog = null
                                Toast.makeText(context, "Fuel log saved!", Toast.LENGTH_SHORT).show()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF59E0B)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("fuel_save_btn")
                        ) {
                            Text("Save Log", color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }

    if (showMaintDialog) {
        val defaultVehicle = editingMaintLog?.vehicleName?.ifBlank { null }
            ?: fuelLogs.firstOrNull()?.vehicleName
            ?: "My Bike / Car"
        VehicleMaintenanceDialog(
            editing = editingMaintLog,
            defaultVehicleName = defaultVehicle,
            onDismiss = { showMaintDialog = false; editingMaintLog = null },
            onSave = { entity, logAsExpense, paymentAccount ->
                viewModel.saveVehicleMaintenanceLog(entity, logAsExpense, paymentAccount)
                showMaintDialog = false
                editingMaintLog = null
                Toast.makeText(context, "Maintenance log saved!", Toast.LENGTH_SHORT).show()
            }
        )
    }

    deleteFuelTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteFuelTarget = null },
            title = { Text("Delete Fuel Log?") },
            text = { Text("Remove refill for ${target.vehicleName} on ${target.date} (${formatInr(target.amount)})?") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteFuelLog(target.id)
                        deleteFuelTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                ) {
                    Text("Delete", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteFuelTarget = null }) { Text("Cancel") }
            }
        )
    }

    deleteMaintTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteMaintTarget = null },
            title = { Text("Delete Maintenance Log?") },
            text = { Text("Remove ${target.type} record for ${target.vehicleName} on ${target.date} (${formatInr(target.cost)})?") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteVehicleMaintenanceLog(target)
                        deleteMaintTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                ) {
                    Text("Delete", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteMaintTarget = null }) { Text("Cancel") }
            }
        )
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

        // Notification Health & Fix Card (Live permission, exact alarm, battery, instant & 10s tests)
        item {
            NotificationHealthFixCard()
        }

        // Master Toggle
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, if (settings.masterEnabled) Color(0xFF2563EB) else MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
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
                        onValueChange = { highExpInput = com.rahuldevmurari.expensepro.util.MoneyAndDateUtils.sanitizeDecimalInput(it) },
                        label = { Text("High Expense Alert Threshold (₹)") },
                        keyboardOptions = KeyboardOptions(
                            capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                            autoCorrectEnabled = false,
                            keyboardType = KeyboardType.Decimal,
                            imeAction = androidx.compose.ui.text.input.ImeAction.Next
                        ),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = lowCashInput,
                            onValueChange = { lowCashInput = com.rahuldevmurari.expensepro.util.MoneyAndDateUtils.sanitizeDecimalInput(it) },
                            label = { Text("Low Cash (< ₹)") },
                            keyboardOptions = KeyboardOptions(
                                capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                                autoCorrectEnabled = false,
                                keyboardType = KeyboardType.Decimal,
                                imeAction = androidx.compose.ui.text.input.ImeAction.Next
                            ),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = lowBankInput,
                            onValueChange = { lowBankInput = com.rahuldevmurari.expensepro.util.MoneyAndDateUtils.sanitizeDecimalInput(it) },
                            label = { Text("Low Bank (< ₹)") },
                            keyboardOptions = KeyboardOptions(
                                capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                                autoCorrectEnabled = false,
                                keyboardType = KeyboardType.Decimal,
                                imeAction = androidx.compose.ui.text.input.ImeAction.Done
                            ),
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
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Text("Save Alert Limits", color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                }
            }
        }

        // Preferred Reminder Time & Quiet Hours Card (v4.4 Part B Item 14)
        item {
            fun formatTime12h(h: Int, m: Int): String {
                val cal = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, h.coerceIn(0, 23))
                    set(Calendar.MINUTE, m.coerceIn(0, 59))
                }
                return SimpleDateFormat("hh:mm a", Locale.US).format(cal.time)
            }

            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "SCHEDULE & QUIET HOURS",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    // Preferred Reminder Time
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text("Preferred Reminder Time", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Used when scheduling bills, EMIs & utility alerts",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                TimePickerDialog(
                                    context,
                                    { _, h, m ->
                                        val updated = settings.copy(preferredHour = h, preferredMinute = m)
                                        updateSettings(updated)
                                        Toast.makeText(context, "Reminder time updated to ${formatTime12h(h, m)}", Toast.LENGTH_SHORT).show()
                                    },
                                    settings.preferredHour,
                                    settings.preferredMinute,
                                    false
                                ).show()
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("notif_preferred_time_btn")
                        ) {
                            Text(
                                formatTime12h(settings.preferredHour, settings.preferredMinute),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))

                    NotifToggleRow(
                        title = "Quiet Hours",
                        subtitle = "Defer non-urgent reminders until morning",
                        checked = settings.quietHoursEnabled
                    ) {
                        updateSettings(settings.copy(quietHoursEnabled = it))
                    }

                    if (settings.quietHoursEnabled) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    TimePickerDialog(
                                        context,
                                        { _, h, m ->
                                            updateSettings(settings.copy(quietStartHour = h, quietStartMinute = m))
                                        },
                                        settings.quietStartHour,
                                        settings.quietStartMinute,
                                        false
                                    ).show()
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("notif_quiet_start_btn")
                            ) {
                                Text(
                                    "From ${formatTime12h(settings.quietStartHour, settings.quietStartMinute)}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    TimePickerDialog(
                                        context,
                                        { _, h, m ->
                                            updateSettings(settings.copy(quietEndHour = h, quietEndMinute = m))
                                        },
                                        settings.quietEndHour,
                                        settings.quietEndMinute,
                                        false
                                    ).show()
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("notif_quiet_end_btn")
                            ) {
                                Text(
                                    "Until ${formatTime12h(settings.quietEndHour, settings.quietEndMinute)}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false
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
