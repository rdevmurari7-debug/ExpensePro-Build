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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import com.rahuldevmurari.expensepro.BuildConfig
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
    val monthText = monthFormat.format(filterCalendar.time)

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
                        .height(48.dp)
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
            items(budgets) { b ->
                val spent = metrics.categoryTotals[b.category] ?: 0.0
                val percent = if (b.limit > 0) (spent / b.limit) * 100 else 0.0
                val progressFraction = if (b.limit > 0) (spent / b.limit).toFloat().coerceIn(0f, 1f) else 0f
                val isOver = spent > b.limit

                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(b.category, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text("${formatInr(spent)} / ${formatInr(b.limit)}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { progressFraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = if (isOver) Color(0xFFEF4444) else Color(0xFFA855F7),
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )

                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isOver) "Limit Exceeded!" else "${Math.round(percent)}% used",
                                color = if (isOver) Color(0xFFEF4444) else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            IconButton(onClick = { viewModel.deleteBudget(b.id) }, modifier = Modifier.size(24.dp)) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color(0xFFEF4444), modifier = Modifier.size(16.dp))
                            }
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
    val metrics by viewModel.metrics.collectAsState()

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
            val filterCalendar by viewModel.filterCalendar.collectAsState()
            val monthFormat = SimpleDateFormat("MMMM yyyy", Locale.getDefault())
            val monthText = monthFormat.format(filterCalendar.time)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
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
        }

        if (metrics.merchantTotals.isEmpty()) {
            item {
                Box(modifier = Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                    Text("Add descriptions/notes to expenses to track merchants.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                }
            }
        } else {
            items(metrics.merchantTotals.entries.sortedByDescending { it.value }.toList()) { (merchant, amt) ->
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
}

// --------------------------------------------------------------------------
