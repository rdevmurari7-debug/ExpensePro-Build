package com.rahuldevmurari.expensepro.ui.screens

import android.app.Activity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import android.widget.Toast
import androidx.fragment.app.FragmentActivity
import com.rahuldevmurari.expensepro.security.BiometricAuthManager
import com.rahuldevmurari.expensepro.security.BiometricStatus
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import com.rahuldevmurari.expensepro.BuildConfig
import com.rahuldevmurari.expensepro.R
import com.rahuldevmurari.expensepro.auth.AuthManager
import com.rahuldevmurari.expensepro.ui.components.CHART_COLORS
import com.rahuldevmurari.expensepro.ui.components.formatInr
import com.rahuldevmurari.expensepro.ui.viewmodel.ExpenseViewModel
import java.text.SimpleDateFormat
import java.util.Locale


// 3. Budgets Screen
// --------------------------------------------------------------------------
@Composable
fun BudgetsScreen(viewModel: ExpenseViewModel) {
    val budgets by viewModel.budgets.collectAsState()
    val metrics by viewModel.metrics.collectAsState()
    val filterCalendar by viewModel.filterCalendar.collectAsState()

    val monthFormat = SimpleDateFormat("MMMM yyyy", Locale.getDefault())
    val ymFormat = SimpleDateFormat("yyyy-MM", Locale.US)
    val monthText = monthFormat.format(filterCalendar.time)
    val targetYm = ymFormat.format(filterCalendar.time)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = 80.dp)
    ) {
        item {
            SubScreenHeader(
                title = "Monthly Budgets",
                subtitle = "Control your category spending",
                onBack = { viewModel.navigateTo("home") }
            )
        }

        item {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                // Month cycler
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { viewModel.changeMonth(-1) }) {
                        Icon(Icons.Default.ChevronLeft, contentDescription = "Prev", tint = MaterialTheme.colorScheme.onSurface)
                    }
                    Text(monthText, color = Color(0xFF2563EB), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    IconButton(onClick = { viewModel.changeMonth(1) }) {
                        Icon(Icons.Default.ChevronRight, contentDescription = "Next", tint = MaterialTheme.colorScheme.onSurface)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Button(
                    onClick = { viewModel.openBudgetDialog(true) },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(1.dp, Color(0xFFA855F7).copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("budget_create_btn")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = Color(0xFFA855F7))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Create New Budget", color = Color(0xFFA855F7), fontWeight = FontWeight.Bold)
                }
            }
        }

        if (budgets.isEmpty()) {
            item {
                Box(modifier = Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                    Text("No budgets set for $monthText.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                }
            }
        } else {
            items(budgets, key = { it.id }) { b ->
                val spent = metrics.categoryTotals[b.category] ?: 0.0
                val rollover = remember(b.category, b.rolloverEnabled, targetYm, metrics.monthTransactions) {
                    if (b.rolloverEnabled) viewModel.computeBudgetRollover(b.category, targetYm) else 0.0
                }
                val available = (b.limit + rollover).coerceAtLeast(0.0)
                val percent = if (available > 0) (spent / available) * 100 else 0.0
                val progressFraction = if (available > 0) (spent / available).toFloat().coerceIn(0f, 1f) else 0f
                val isOver = spent >= available && available > 0.0
                val isNear = !isOver && percent >= 80.0
                val barColor = when {
                    isOver -> Color(0xFFEF4444)
                    isNear -> Color(0xFFF59E0B)
                    else -> Color(0xFFA855F7)
                }

                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, if (isOver) Color(0xFFEF4444).copy(alpha = 0.5f) else if (isNear) Color(0xFFF59E0B).copy(alpha = 0.5f) else MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .testTag("budget_card_${b.id}")
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(b.category, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            Text("${formatInr(spent)} / ${formatInr(available)}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }

                        if (b.rolloverEnabled && rollover > 0.0) {
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = stringResource(
                                    R.string.budget_rollover_formula,
                                    formatInr(b.limit),
                                    formatInr(rollover),
                                    formatInr(available)
                                ),
                                color = Color(0xFF0D9488),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { progressFraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = barColor,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )

                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = when {
                                        isOver -> stringResource(R.string.budget_badge_100)
                                        isNear -> stringResource(R.string.budget_badge_80, Math.round(percent).toInt())
                                        else -> "${Math.round(percent)}% used"
                                    },
                                    color = if (isOver) Color(0xFFEF4444) else if (isNear) Color(0xFFD97706) else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            IconButton(
                                onClick = { viewModel.deleteBudget(b.id) },
                                modifier = Modifier.testTag("budget_delete_${b.id}")
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color(0xFFEF4444), modifier = Modifier.size(18.dp))
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.budget_rollover_toggle),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = b.rolloverEnabled,
                                onCheckedChange = { viewModel.toggleBudgetRollover(b) },
                                modifier = Modifier.testTag("budget_rollover_switch_${b.id}")
                            )
                        }
                    }
                }
            }
        }
    }
}

// --------------------------------------------------------------------------
// 4. Merchants Screen
// --------------------------------------------------------------------------
@Composable
fun MerchantsScreen(viewModel: ExpenseViewModel) {
    val context = LocalContext.current
    val metrics by viewModel.metrics.collectAsState()
    val allTransactions by viewModel.transactions.collectAsState()
    val filterCalendar by viewModel.filterCalendar.collectAsState()
    var showMergeDialog by remember { mutableStateOf(false) }

    val allMerchantNames = remember(allTransactions) {
        allTransactions
            .filter { !it.isTransferEntry && it.type.equals("Expense", ignoreCase = true) && it.note.isNotBlank() }
            .map { it.note.trim() }
            .distinct()
            .sortedBy { it.lowercase(Locale.US) }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = 80.dp)
    ) {
        item {
            SubScreenHeader(
                title = "Top Merchants",
                subtitle = "Where you spend the most",
                onBack = { viewModel.navigateTo("home") }
            )
        }

        item {
            val monthFormat = SimpleDateFormat("MMMM yyyy", Locale.getDefault())
            val monthText = monthFormat.format(filterCalendar.time)

            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { viewModel.changeMonth(-1) }) {
                        Icon(Icons.Default.ChevronLeft, contentDescription = "Prev", tint = MaterialTheme.colorScheme.onSurface)
                    }
                    Text(monthText, color = Color(0xFF2563EB), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    IconButton(onClick = { viewModel.changeMonth(1) }) {
                        Icon(Icons.Default.ChevronRight, contentDescription = "Next", tint = MaterialTheme.colorScheme.onSurface)
                    }
                }

                if (allMerchantNames.size >= 2) {
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = { showMergeDialog = true },
                        border = BorderStroke(1.dp, Color(0xFFF97316)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("merchant_merge_open_btn")
                    ) {
                        Icon(Icons.Default.MergeType, contentDescription = null, tint = Color(0xFFF97316), modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.merchant_merge_btn),
                            color = Color(0xFFF97316),
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }

        if (metrics.merchantTotals.isEmpty()) {
            item {
                Box(modifier = Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                    Text("Add descriptions/notes to expenses to track merchants.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                }
            }
        } else {
            items(metrics.merchantTotals.entries.sortedByDescending { it.value }.toList(), key = { it.key }) { (merchant, amt) ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFF97316).copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Storefront, contentDescription = null, tint = Color(0xFFF97316), modifier = Modifier.size(20.dp))
                            }
                            Text(merchant, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        }
                        Text(formatInr(amt), color = Color(0xFFEF4444), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (showMergeDialog) {
        MergeMerchantsDialog(
            allMerchants = allMerchantNames,
            onDismiss = { showMergeDialog = false },
            onMerge = { variants, canonical ->
                val count = viewModel.mergeMerchants(variants, canonical)
                showMergeDialog = false
                Toast.makeText(
                    context,
                    context.getString(R.string.merchant_merge_done_toast, count, canonical),
                    Toast.LENGTH_SHORT
                ).show()
            }
        )
    }
}

@Composable
private fun MergeMerchantsDialog(
    allMerchants: List<String>,
    onDismiss: () -> Unit,
    onMerge: (variants: Set<String>, canonicalName: String) -> Unit
) {
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var canonicalName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.merchant_merge_title), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.merchant_merge_hint),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = canonicalName,
                    onValueChange = { canonicalName = it },
                    label = { Text(stringResource(R.string.merchant_merge_canonical_label)) },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("merchant_merge_canonical_input")
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp)
                ) {
                    items(allMerchants, key = { it }) { name ->
                        val isChecked = name in selected
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .clickable {
                                    selected = if (isChecked) selected - name else selected + name
                                    if (!isChecked && canonicalName.isBlank()) {
                                        canonicalName = name
                                    }
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = isChecked,
                                onCheckedChange = { checked ->
                                    selected = if (checked) selected + name else selected - name
                                    if (checked && canonicalName.isBlank()) {
                                        canonicalName = name
                                    }
                                }
                            )
                            Text(
                                text = name,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onMerge(selected, canonicalName.trim()) },
                enabled = selected.size >= 2 && canonicalName.trim().isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF97316)),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("merchant_merge_confirm_btn")
            ) {
                Text(stringResource(R.string.merchant_merge_confirm_btn), color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.sub_cancel_btn))
            }
        }
    )
}

// --------------------------------------------------------------------------
