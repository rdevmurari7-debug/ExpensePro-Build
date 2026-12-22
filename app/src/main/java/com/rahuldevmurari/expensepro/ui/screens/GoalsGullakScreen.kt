package com.rahuldevmurari.expensepro.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.rahuldevmurari.expensepro.R
import com.rahuldevmurari.expensepro.data.model.MonthComparisonPoint
import com.rahuldevmurari.expensepro.data.model.SavingsGoal
import com.rahuldevmurari.expensepro.data.model.TransactionEntity
import com.rahuldevmurari.expensepro.data.model.UdhaarEntry
import com.rahuldevmurari.expensepro.ui.components.formatInr
import com.rahuldevmurari.expensepro.ui.viewmodel.ExpenseViewModel
import com.rahuldevmurari.expensepro.ui.viewmodel.MonthlyMetrics
import com.rahuldevmurari.expensepro.util.DeviceHelpers
import com.rahuldevmurari.expensepro.util.LocationDetectResult
import com.rahuldevmurari.expensepro.util.PdfPassbookExporter
import com.rahuldevmurari.expensepro.util.PhoneContactItem
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.pow
import kotlin.math.roundToInt

import android.app.DatePickerDialog
import androidx.compose.ui.draw.alpha
import com.rahuldevmurari.expensepro.util.GullakSavingPlanCalculator
import com.rahuldevmurari.expensepro.util.SavingPlanInterval
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.util.concurrent.TimeUnit


// 4. SAVINGS GOALS / GULLAK SCREEN (Target Tracker + Live Progress Bar)
// ============================================================================
@Composable
fun GoalsScreen(viewModel: ExpenseViewModel) {
    val context = LocalContext.current
    val goals by viewModel.savingsGoals.collectAsState()

    var showCreateGoalDialog by remember { mutableStateOf(false) }
    var editingGoal by remember { mutableStateOf<SavingsGoal?>(null) }
    var selectedGoalForDeposit by remember { mutableStateOf<SavingsGoal?>(null) }

    val totalTarget = remember(goals) { goals.sumOf { it.targetAmount } }
    val totalSaved = remember(goals) { goals.sumOf { it.savedAmount } }
    val overallProgress = if (totalTarget > 0) (totalSaved / totalTarget).toFloat().coerceIn(0f, 1f) else 0f

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            SubScreenHeader(
                title = stringResource(R.string.goals_title),
                subtitle = stringResource(R.string.goals_subtitle),
                onBack = { viewModel.navigateTo("home") },
                actionButton = {
                    Row(
                        modifier = Modifier.wrapContentWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { viewModel.navigateTo("smart_folder") },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, Color(0xFF2563EB)),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier
                                .wrapContentWidth()
                                .testTag("gullak_folder_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.FolderSpecial,
                                contentDescription = stringResource(R.string.home_smart_folder),
                                tint = Color(0xFF2563EB),
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = stringResource(R.string.goals_folder_btn),
                                color = Color(0xFF2563EB),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        OutlinedButton(
                            onClick = { viewModel.navigateTo("sinking_funds") },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, Color(0xFF0F766E)),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier
                                .wrapContentWidth()
                                .testTag("gullak_sinking_shortcut")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Savings,
                                contentDescription = stringResource(R.string.gullak_sinking_shortcut),
                                tint = Color(0xFF0F766E),
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = stringResource(R.string.gullak_sinking_shortcut),
                                color = Color(0xFF0F766E),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        Button(
                            onClick = { showCreateGoalDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier
                                .wrapContentWidth()
                                .testTag("gullak_new_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = stringResource(R.string.goals_new_btn),
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = stringResource(R.string.goals_new_btn),
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            )
        }

        // Overall Gullak Summary Banner
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF1E3A8A), Color(0xFF0F172A))
                            )
                        )
                        .padding(20.dp)
                ) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(stringResource(R.string.goals_total_savings), color = Color(0xFF93C5FD), fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(formatInr(totalSaved), color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
                                Text(stringResource(R.string.goals_of_total_target, formatInr(totalTarget)), color = Color(0xFFCBD5E1), fontSize = 12.sp)
                            }
                            Surface(
                                color = Color(0xFF10B981).copy(alpha = 0.2f),
                                shape = CircleShape
                            ) {
                                Text(
                                    text = "${(overallProgress * 100).roundToInt()}%",
                                    color = Color(0xFF34D399),
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        LinearProgressIndicator(
                            progress = { overallProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = Color(0xFF10B981),
                            trackColor = Color.White.copy(alpha = 0.18f)
                        )
                    }
                }
            }
        }

        // Quick 1-Tap Preset Templates
        item {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                Text(
                    text = stringResource(R.string.goals_quick_templates),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val presets = listOf(
                        Triple("📱", "New iPhone", 75000.0),
                        Triple("🏍️", "Dream Bike", 120000.0),
                        Triple("🛡️", "Emergency Fund", 100000.0),
                        Triple("✈️", "Diwali Trip", 50000.0),
                        Triple("💍", "Gold / Jewellery", 60000.0)
                    )
                    presets.forEach { (emoji, title, amt) ->
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.clickable {
                                viewModel.addSavingsGoal(
                                    title = title,
                                    emoji = emoji,
                                    targetAmount = amt,
                                    initialSaved = 0.0,
                                    deadline = "Dec 2026",
                                    colorHex = 0xFF2563EB
                                )
                                Toast.makeText(context, "$emoji $title Gullak created!", Toast.LENGTH_SHORT).show()
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(emoji, fontSize = 15.sp)
                                Column {
                                    Text("+ $title", color = MaterialTheme.colorScheme.onSurface, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    Text(formatInr(amt), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (goals.isEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("🏺", fontSize = 38.sp)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(stringResource(R.string.goals_empty_title), color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            stringResource(R.string.goals_empty_sub),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        } else {
            items(goals, key = { it.id }) { goal ->
                val progress = if (goal.targetAmount > 0) (goal.savedAmount / goal.targetAmount).toFloat().coerceIn(0f, 1f) else 0f
                val pct = (progress * 100).roundToInt()
                val remaining = (goal.targetAmount - goal.savedAmount).coerceAtLeast(0.0)
                val isCompleted = goal.savedAmount >= goal.targetAmount
                val accent = if (isCompleted) Color(0xFF10B981) else Color(goal.colorHex)

                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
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
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.weight(1f).padding(end = 8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(CircleShape)
                                        .background(accent.copy(alpha = 0.15f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(goal.emoji, fontSize = 22.sp)
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            goal.title,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (isCompleted) {
                                            Surface(
                                                color = Color(0xFF10B981).copy(alpha = 0.16f),
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Text(
                                                    stringResource(R.string.goals_completed_badge),
                                                    color = Color(0xFF10B981),
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    maxLines = 1,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = if (goal.deadline.isNotBlank()) stringResource(R.string.goals_target_label, goal.deadline) else stringResource(R.string.goals_personal_default),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                IconButton(
                                    onClick = { editingGoal = goal },
                                    modifier = Modifier
                                        .size(32.dp)
                                        .testTag("gullak_edit_btn_${goal.id}")
                                ) {
                                    Icon(
                                        Icons.Default.Edit,
                                        contentDescription = stringResource(R.string.goals_edit_action),
                                        tint = Color(0xFF2563EB),
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.deleteSavingsGoal(goal.id) },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = stringResource(R.string.action_delete),
                                        tint = Color(0xFFEF4444),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        val savedPlanInterval = SavingPlanInterval.fromKey(goal.planFrequency)
                        if (savedPlanInterval != null && goal.planInstallmentAmount > 0.0) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Surface(
                                color = accent.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, accent.copy(alpha = 0.3f)),
                                modifier = Modifier.testTag("gullak_plan_badge_${goal.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CalendarMonth,
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = stringResource(
                                            R.string.goals_plan_card_badge,
                                            formatInr(goal.planInstallmentAmount),
                                            savingPlanIntervalLabel(savedPlanInterval)
                                        ),
                                        color = accent,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(stringResource(R.string.goals_saved_in_gullak), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "${formatInr(goal.savedAmount)} / ${formatInr(goal.targetAmount)}",
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "$pct%",
                                color = accent,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = accent,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isCompleted) stringResource(R.string.goals_target_achieved) else stringResource(R.string.goals_more_needed, formatInr(remaining)),
                                color = if (isCompleted) Color(0xFF10B981) else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(end = 8.dp)
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        viewModel.addMoneyToGoal(goal.id, 1000.0)
                                        Toast.makeText(context, "+₹1,000 → ${goal.title}", Toast.LENGTH_SHORT).show()
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text("+ ₹1,000", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                }

                                Button(
                                    onClick = { selectedGoalForDeposit = goal },
                                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Icon(Icons.Default.Savings, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(stringResource(R.string.goals_add_money_btn), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateGoalDialog) {
        GullakGoalEditorDialog(
            existingGoal = null,
            onDismiss = { showCreateGoalDialog = false },
            onSave = { title, emoji, target, saved, deadline, planFreq, planInstallment ->
                viewModel.addSavingsGoal(
                    title = title,
                    emoji = emoji,
                    targetAmount = target,
                    initialSaved = saved,
                    deadline = deadline,
                    colorHex = 0xFF2563EB,
                    planFrequency = planFreq,
                    planInstallmentAmount = planInstallment
                )
                showCreateGoalDialog = false
            }
        )
    }

    if (editingGoal != null) {
        val currentGoal = editingGoal!!
        GullakGoalEditorDialog(
            existingGoal = currentGoal,
            onDismiss = { editingGoal = null },
            onSave = { title, emoji, target, saved, deadline, planFreq, planInstallment ->
                viewModel.updateSavingsGoal(
                    currentGoal.copy(
                        title = title,
                        emoji = emoji,
                        targetAmount = target,
                        savedAmount = saved,
                        deadline = deadline,
                        planFrequency = planFreq,
                        planInstallmentAmount = planInstallment
                    )
                )
                editingGoal = null
            }
        )
    }

    if (selectedGoalForDeposit != null) {
        val goal = selectedGoalForDeposit!!
        var amountInput by remember { mutableStateOf("2000") }

        AlertDialog(
            onDismissRequest = { selectedGoalForDeposit = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(stringResource(R.string.goals_deposit_dialog_title, goal.emoji, goal.title), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        stringResource(R.string.goals_current_saved, formatInr(goal.savedAmount), formatInr(goal.targetAmount)),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("500", "1000", "2000", "5000").forEach { preset ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.clickable { amountInput = preset }
                            ) {
                                Text(
                                    "+₹$preset",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = amountInput,
                        onValueChange = { amountInput = com.rahuldevmurari.expensepro.util.MoneyAndDateUtils.sanitizeDecimalInput(it) },
                        label = { Text(stringResource(R.string.goals_deposit_amount_label)) },
                        keyboardOptions = KeyboardOptions(
                            capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                            autoCorrectEnabled = false,
                            keyboardType = KeyboardType.Decimal,
                            imeAction = androidx.compose.ui.text.input.ImeAction.Done
                        ),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val amt = amountInput.toDoubleOrNull() ?: 0.0
                        if (amt > 0) {
                            viewModel.addMoneyToGoal(goal.id, amt)
                            Toast.makeText(context, "+${formatInr(amt)} → ${goal.title}", Toast.LENGTH_SHORT).show()
                        }
                        selectedGoalForDeposit = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))
                ) {
                    Text(stringResource(R.string.goals_deposit_btn), color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedGoalForDeposit = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun savingPlanIntervalLabel(interval: SavingPlanInterval): String {
    return when (interval) {
        SavingPlanInterval.DAILY -> stringResource(R.string.goals_plan_daily)
        SavingPlanInterval.WEEKLY -> stringResource(R.string.goals_plan_weekly)
        SavingPlanInterval.HALF_MONTHLY -> stringResource(R.string.goals_plan_half_monthly)
        SavingPlanInterval.MONTHLY -> stringResource(R.string.goals_plan_monthly)
        SavingPlanInterval.QUARTERLY -> stringResource(R.string.goals_plan_quarterly)
        SavingPlanInterval.HALF_YEARLY -> stringResource(R.string.goals_plan_half_yearly)
        SavingPlanInterval.YEARLY -> stringResource(R.string.goals_plan_yearly)
    }
}

@Composable
private fun GullakGoalEditorDialog(
    existingGoal: SavingsGoal?,
    onDismiss: () -> Unit,
    onSave: (
        title: String,
        emoji: String,
        targetAmount: Double,
        savedAmount: Double,
        deadline: String,
        planFrequency: String,
        planInstallmentAmount: Double
    ) -> Unit
) {
    val context = LocalContext.current
    val defaultDeadline = remember { GullakSavingPlanCalculator.defaultTargetDateString(6) }

    var title by remember(existingGoal?.id) { mutableStateOf(existingGoal?.title ?: "") }
    var emoji by remember(existingGoal?.id) { mutableStateOf(existingGoal?.emoji ?: "🎯") }
    var targetStr by remember(existingGoal?.id) {
        mutableStateOf(
            existingGoal?.targetAmount?.let {
                if (it % 1.0 == 0.0) it.toLong().toString() else it.toString()
            } ?: "50000"
        )
    }
    var savedStr by remember(existingGoal?.id) {
        mutableStateOf(
            existingGoal?.savedAmount?.let {
                if (it % 1.0 == 0.0) it.toLong().toString() else it.toString()
            } ?: "0"
        )
    }
    var deadline by remember(existingGoal?.id) {
        mutableStateOf(existingGoal?.deadline?.ifBlank { defaultDeadline } ?: defaultDeadline)
    }
    var selectedInterval by remember(existingGoal?.id) {
        mutableStateOf(SavingPlanInterval.fromKey(existingGoal?.planFrequency))
    }

    val targetAmount = targetStr.toDoubleOrNull() ?: 0.0
    val savedAmount = savedStr.toDoubleOrNull() ?: 0.0
    val planCalc = remember(targetAmount, savedAmount, deadline) {
        GullakSavingPlanCalculator.calculate(
            targetAmount = targetAmount,
            savedAmount = savedAmount,
            deadline = deadline
        )
    }

    // Clear selection automatically if the shortened target date disables the chosen interval
    LaunchedEffect(planCalc) {
        val current = selectedInterval
        if (current != null) {
            val matching = planCalc.options.firstOrNull { it.interval == current }
            if (matching == null || !matching.isEnabled) {
                selectedInterval = null
            }
        }
    }

    val openDatePicker = {
        val initialMillis = GullakSavingPlanCalculator.parseTargetDateMillis(deadline)
            ?: Calendar.getInstance().apply { add(Calendar.MONTH, 6) }.timeInMillis
        val cal = Calendar.getInstance().apply { timeInMillis = initialMillis }
        val dlg = DatePickerDialog(
            context,
            { _, y, m, d ->
                val picked = Calendar.getInstance().apply {
                    set(Calendar.YEAR, y)
                    set(Calendar.MONTH, m)
                    set(Calendar.DAY_OF_MONTH, d)
                }
                deadline = GullakSavingPlanCalculator.formatTargetDate(picked.timeInMillis)
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        )
        dlg.datePicker.minDate = System.currentTimeMillis() + TimeUnit.DAYS.toMillis(1)
        dlg.show()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = stringResource(
                    if (existingGoal == null) R.string.goals_create_dialog_title
                    else R.string.goals_edit_dialog_title
                ),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("📱", "🏍️", "🛡️", "✈️", "🏠", "💍").forEach { em ->
                        Surface(
                            color = if (emoji == em) Color(0xFF2563EB).copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant,
                            shape = CircleShape,
                            modifier = Modifier
                                .size(38.dp)
                                .clickable { emoji = em }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(em, fontSize = 18.sp)
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.goals_name_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = targetStr,
                    onValueChange = { targetStr = com.rahuldevmurari.expensepro.util.MoneyAndDateUtils.sanitizeDecimalInput(it) },
                    label = { Text(stringResource(R.string.goals_target_amount_label)) },
                    keyboardOptions = KeyboardOptions(
                        capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        keyboardType = KeyboardType.Decimal,
                        imeAction = androidx.compose.ui.text.input.ImeAction.Next
                    ),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = savedStr,
                    onValueChange = { savedStr = com.rahuldevmurari.expensepro.util.MoneyAndDateUtils.sanitizeDecimalInput(it) },
                    label = { Text(stringResource(R.string.goals_already_saved_label)) },
                    keyboardOptions = KeyboardOptions(
                        capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        keyboardType = KeyboardType.Decimal,
                        imeAction = androidx.compose.ui.text.input.ImeAction.Next
                    ),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = deadline,
                        onValueChange = { deadline = it },
                        label = { Text(stringResource(R.string.goals_target_month_label)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    FilledTonalIconButton(
                        onClick = openDatePicker,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("gullak_pick_date_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.CalendarMonth,
                            contentDescription = stringResource(R.string.goals_pick_date_btn),
                            tint = Color(0xFF2563EB)
                        )
                    }
                }

                // Quick target horizon buttons (3M, 6M, 1Y, 2Y)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("3M" to 3, "6M" to 6, "1Y" to 12, "2Y" to 24).forEach { (label, months) ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    deadline = GullakSavingPlanCalculator.defaultTargetDateString(months)
                                }
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(vertical = 6.dp)
                            ) {
                                Text(
                                    text = "+$label",
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // Smart Target Saving Plan Calculator (7 Intervals)
                HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("gullak_saving_plan_calculator"),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoGraph,
                            contentDescription = null,
                            tint = Color(0xFF2563EB),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(R.string.goals_plan_section_title),
                            color = Color(0xFF2563EB),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.6.sp
                        )
                    }

                    when {
                        targetAmount > 0.0 && planCalc.remainingAmount <= 0.0 -> {
                            Text(
                                text = stringResource(R.string.goals_plan_already_met),
                                color = Color(0xFF10B981),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        !planCalc.targetDateValid -> {
                            Text(
                                text = stringResource(R.string.goals_plan_enter_future_date),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp
                            )
                        }
                        else -> {
                            Text(
                                text = stringResource(
                                    R.string.goals_plan_summary,
                                    formatInr(planCalc.remainingAmount),
                                    planCalc.remainingDays
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = stringResource(R.string.goals_plan_tap_hint),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 10.sp
                            )

                            Spacer(modifier = Modifier.height(2.dp))

                            val rows = planCalc.options.chunked(2)
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                rows.forEach { rowItems ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        rowItems.forEach { opt ->
                                            val isSelected = selectedInterval == opt.interval && opt.isEnabled
                                            val borderColor = when {
                                                isSelected -> Color(0xFF2563EB)
                                                opt.isEnabled -> MaterialTheme.colorScheme.outline
                                                else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                                            }
                                            val bgColor = when {
                                                isSelected -> Color(0xFF2563EB).copy(alpha = 0.14f)
                                                opt.isEnabled -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                                            }
                                            Surface(
                                                color = bgColor,
                                                shape = RoundedCornerShape(10.dp),
                                                border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .alpha(if (opt.isEnabled) 1f else 0.45f)
                                                    .then(
                                                        if (opt.isEnabled) {
                                                            Modifier.clickable {
                                                                selectedInterval =
                                                                    if (selectedInterval == opt.interval) null else opt.interval
                                                            }
                                                        } else {
                                                            Modifier
                                                        }
                                                    )
                                                    .testTag("gullak_plan_option_${opt.interval.key.lowercase(Locale.US)}")
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                                ) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Text(
                                                            text = savingPlanIntervalLabel(opt.interval),
                                                            color = if (isSelected) Color(0xFF2563EB) else MaterialTheme.colorScheme.onSurfaceVariant,
                                                            fontSize = 10.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                        if (isSelected) {
                                                            Icon(
                                                                imageVector = Icons.Default.CheckCircle,
                                                                contentDescription = null,
                                                                tint = Color(0xFF2563EB),
                                                                modifier = Modifier.size(14.dp)
                                                            )
                                                        }
                                                    }
                                                    Text(
                                                        text = if (opt.isEnabled) {
                                                            formatInr(opt.amountPerCycle)
                                                        } else {
                                                            stringResource(R.string.goals_plan_unavailable)
                                                        },
                                                        color = if (opt.isEnabled) {
                                                            if (isSelected) Color(0xFF2563EB) else MaterialTheme.colorScheme.onSurface
                                                        } else {
                                                            MaterialTheme.colorScheme.onSurfaceVariant
                                                        },
                                                        fontSize = if (opt.isEnabled) 13.sp else 10.sp,
                                                        fontWeight = if (opt.isEnabled) FontWeight.ExtraBold else FontWeight.Medium,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                        if (rowItems.size == 1) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val target = targetStr.toDoubleOrNull() ?: 0.0
                    val saved = savedStr.toDoubleOrNull() ?: 0.0
                    if (title.isNotBlank() && target > 0) {
                        val chosenOption = selectedInterval?.let { sel ->
                            planCalc.options.firstOrNull { it.interval == sel && it.isEnabled }
                        }
                        onSave(
                            title,
                            emoji,
                            target,
                            saved,
                            deadline,
                            chosenOption?.interval?.key ?: "",
                            chosenOption?.amountPerCycle ?: 0.0
                        )
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                modifier = Modifier.testTag("gullak_dialog_save_btn")
            ) {
                Text(
                    text = stringResource(
                        if (existingGoal == null) R.string.goals_create_btn
                        else R.string.goals_save_changes_btn
                    ),
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

// ============================================================================
