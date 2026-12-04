package com.rahuldevmurari.expensepro.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.window.DialogProperties
import com.rahuldevmurari.expensepro.R
import com.rahuldevmurari.expensepro.data.model.AppSubscriptionConfig
import com.rahuldevmurari.expensepro.data.model.CustomPlan
import com.rahuldevmurari.expensepro.data.model.FeatureKeys
import com.rahuldevmurari.expensepro.data.model.PaymentRecord
import com.rahuldevmurari.expensepro.data.model.UserSubscriptionProfile
import com.rahuldevmurari.expensepro.util.MoneyAndDateUtils
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

@Composable
internal fun AdminManageUserDialog(
    user: UserSubscriptionProfile,
    config: AppSubscriptionConfig,
    onDismiss: () -> Unit,
    onRecordPaymentForUser: (UserSubscriptionProfile) -> Unit,
    onSave: (planId: String, planName: String, expiryMs: Long?, overrides: Map<String, Boolean>) -> Unit
) {
    val context = LocalContext.current
    val orderedPlans = remember(config) { config.orderedPlans() }
    val dateFmt = remember { SimpleDateFormat("dd MMM yyyy", Locale.US) }
    val dayMs = 24L * 60L * 60L * 1000L

    var selectedPlanId by remember(user) { mutableStateOf(user.planId.ifBlank { config.defaultFreePlan().planId }) }
    var expiryMs by remember(user) { mutableStateOf(user.expiryTimestamp) }
    var customDaysInput by remember { mutableStateOf("") }
    var overrides by remember(user) { mutableStateOf(user.featureOverrides) }

    val selectedPlan = orderedPlans.firstOrNull { it.planId.equals(selectedPlanId, ignoreCase = true) }
        ?: config.defaultFreePlan()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 700.dp)
                .testTag("admin_manage_user_dialog")
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = user.displayName.ifBlank { user.email },
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = user.email,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "UID: ${user.uid}",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            IconButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("User UID", user.uid))
                                    Toast.makeText(context, context.getString(R.string.admin_uid_copied_toast), Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = stringResource(R.string.action_copy), modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close))
                    }
                }

                // Quick action: Record / Update Payment for this user
                OutlinedButton(
                    onClick = { onRecordPaymentForUser(user) },
                    border = BorderStroke(1.dp, Color(0xFF10B981)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("admin_user_record_payment_btn")
                ) {
                    Icon(Icons.Default.Payments, contentDescription = null, tint = Color(0xFF10B981), modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.admin_record_payment_for_user_btn),
                        color = Color(0xFF10B981),
                        fontWeight = FontWeight.Bold
                    )
                }

                // Assign Custom Plan
                Text(
                    text = stringResource(R.string.admin_assign_plan_header),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    orderedPlans.forEach { plan ->
                        FilterChip(
                            selected = selectedPlan.planId.equals(plan.planId, ignoreCase = true),
                            onClick = {
                                selectedPlanId = plan.planId
                                if (plan.isDefaultFree) expiryMs = null
                            },
                            label = { Text(plan.name, fontWeight = FontWeight.Bold) }
                        )
                    }
                }

                // Validity Presets & Custom Days
                Text(
                    text = stringResource(R.string.admin_expiry_validity_header),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = when {
                        selectedPlan.isDefaultFree -> stringResource(R.string.plan_status_free_tier)
                        expiryMs == null -> stringResource(R.string.plan_status_lifetime)
                        expiryMs!! < System.currentTimeMillis() -> stringResource(R.string.plan_status_expired)
                        else -> stringResource(R.string.plan_status_valid_till, dateFmt.format(Date(expiryMs!!)))
                    },
                    color = Color(0xFF2563EB),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )

                val validityPresets = listOf(
                    30 to stringResource(R.string.admin_validity_1m),
                    90 to stringResource(R.string.admin_validity_3m),
                    180 to stringResource(R.string.admin_validity_6m),
                    365 to stringResource(R.string.admin_validity_1y)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    validityPresets.forEach { (days, label) ->
                        OutlinedButton(
                            onClick = { expiryMs = System.currentTimeMillis() + days.toLong() * dayMs },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(label, fontSize = 11.sp, maxLines = 1)
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = { expiryMs = null },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(R.string.admin_validity_lifetime), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { expiryMs = System.currentTimeMillis() - dayMs },
                        border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.6f)),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(R.string.admin_validity_expire_now), fontSize = 11.sp, color = Color(0xFFEF4444), fontWeight = FontWeight.Bold)
                    }
                }

                // Custom Days Input
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = customDaysInput,
                        onValueChange = { customDaysInput = it.filter { ch -> ch.isDigit() }.take(4) },
                        label = { Text(stringResource(R.string.admin_custom_days_label)) },
                        keyboardOptions = KeyboardOptions(
                            capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                            autoCorrectEnabled = false,
                            keyboardType = KeyboardType.Number,
                            imeAction = androidx.compose.ui.text.input.ImeAction.Done
                        ),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            val d = customDaysInput.toIntOrNull()
                            if (d != null && d > 0) {
                                expiryMs = System.currentTimeMillis() + d.toLong() * dayMs
                                customDaysInput = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                        modifier = Modifier.heightIn(min = 50.dp)
                    ) {
                        Text(stringResource(R.string.action_apply), color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

                // Per-feature Overrides
                Text(
                    text = stringResource(R.string.admin_feature_overrides_header),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FeatureKeys.ALL_ORDERED.forEach { fk ->
                    val currentOverride = overrides[fk] // null = Default, true = Allow, false = Lock
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = localizedFeatureLabel(fk),
                            fontSize = 12.sp,
                            modifier = Modifier.weight(1f).padding(end = 6.dp),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf(
                                null to stringResource(R.string.admin_override_default),
                                true to stringResource(R.string.admin_override_allow),
                                false to stringResource(R.string.admin_override_lock)
                            ).forEach { (value, label) ->
                                FilterChip(
                                    selected = currentOverride == value,
                                    onClick = {
                                        overrides = if (value == null) overrides - fk else overrides + (fk to value)
                                    },
                                    label = { Text(label, fontSize = 10.sp) }
                                )
                            }
                        }
                    }
                }

                Button(
                    onClick = { onSave(selectedPlan.planId, selectedPlan.name, expiryMs, overrides) },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("admin_save_user_sub_btn")
                ) {
                    Text(stringResource(R.string.action_save), color = Color.White, fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}

@Composable
internal fun AdminPaymentEditorDialog(
    existingRecord: PaymentRecord?,
    preselectedUser: UserSubscriptionProfile?,
    allUsers: List<UserSubscriptionProfile>,
    config: AppSubscriptionConfig,
    onDismiss: () -> Unit,
    onSave: (record: PaymentRecord, activateUserPlan: Boolean) -> Unit
) {
    val context = LocalContext.current
    val orderedPlans = remember(config) { config.orderedPlans() }
    val dateFmt = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }

    var userQuery by remember { mutableStateOf(preselectedUser?.email ?: existingRecord?.userEmail ?: "") }
    var pickedUser by remember {
        mutableStateOf(
            preselectedUser ?: existingRecord?.let { rec ->
                allUsers.firstOrNull { it.uid == rec.userId } ?: UserSubscriptionProfile(
                    uid = rec.userId,
                    email = rec.userEmail,
                    displayName = rec.userName
                )
            }
        )
    }
    var selectedPlanId by remember {
        mutableStateOf(
            existingRecord?.planId
                ?: orderedPlans.firstOrNull { !it.isDefaultFree }?.planId
                ?: config.defaultFreePlan().planId
        )
    }
    val selectedPlan = orderedPlans.firstOrNull { it.planId.equals(selectedPlanId, ignoreCase = true) }
        ?: orderedPlans.firstOrNull()

    var amountInput by remember {
        mutableStateOf(
            existingRecord?.amount?.let { MoneyAndDateUtils.formatEditableDecimal(it) }
                ?: selectedPlan?.yearlyPrice?.takeIf { it > 0.0 }?.let { MoneyAndDateUtils.formatEditableDecimal(it) }
                ?: ""
        )
    }
    var dateInput by remember {
        mutableStateOf(dateFmt.format(Date(existingRecord?.paymentDate ?: System.currentTimeMillis())))
    }
    var paymentMode by remember { mutableStateOf(existingRecord?.paymentMode?.ifBlank { "UPI" } ?: "UPI") }
    var utrInput by remember { mutableStateOf(existingRecord?.utrOrRef.orEmpty()) }
    var validityDaysInput by remember {
        mutableStateOf(
            when (val vd = existingRecord?.validityDays ?: 365) {
                -1 -> "LIFETIME"
                else -> vd.toString()
            }
        )
    }
    var status by remember { mutableStateOf(existingRecord?.status ?: "VERIFIED") }
    var notesInput by remember { mutableStateOf(existingRecord?.notes.orEmpty()) }
    var activatePlan by remember { mutableStateOf(status.equals("VERIFIED", ignoreCase = true)) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 700.dp)
                .testTag("admin_payment_editor_dialog")
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (existingRecord == null) {
                            stringResource(R.string.admin_add_manual_payment_title)
                        } else {
                            stringResource(R.string.admin_edit_payment_title)
                        },
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close))
                    }
                }

                // User picker (editable when adding manual payment without preselected user)
                if (existingRecord == null && preselectedUser == null) {
                    OutlinedTextField(
                        value = userQuery,
                        onValueChange = { userQuery = it },
                        label = { Text(stringResource(R.string.admin_pick_user_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    val matchingUsers = remember(allUsers, userQuery) {
                        val q = userQuery.trim()
                        allUsers.filter { u ->
                            q.isBlank() ||
                                u.displayName.contains(q, ignoreCase = true) ||
                                u.email.contains(q, ignoreCase = true) ||
                                u.uid.contains(q, ignoreCase = true)
                        }.take(4)
                    }
                    matchingUsers.forEach { candidate ->
                        val isPicked = pickedUser?.uid == candidate.uid
                        Surface(
                            color = if (isPicked) Color(0xFF2563EB).copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, if (isPicked) Color(0xFF2563EB) else MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    pickedUser = candidate
                                    userQuery = candidate.email
                                }
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(candidate.displayName.ifBlank { candidate.email }, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                Text(candidate.email, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                } else {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(pickedUser?.displayName?.ifBlank { pickedUser?.email.orEmpty() }.orEmpty(), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text(pickedUser?.email.orEmpty(), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                // Plan chips
                Text(stringResource(R.string.admin_assign_plan_header), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    orderedPlans.forEach { p ->
                        FilterChip(
                            selected = selectedPlanId.equals(p.planId, ignoreCase = true),
                            onClick = {
                                selectedPlanId = p.planId
                                if (existingRecord == null && p.yearlyPrice > 0.0) {
                                    amountInput = MoneyAndDateUtils.formatEditableDecimal(p.yearlyPrice)
                                }
                            },
                            label = { Text(p.name, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                        )
                    }
                }

                // Amount & Date
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = amountInput,
                        onValueChange = { amountInput = MoneyAndDateUtils.sanitizeDecimalInput(it).take(12) },
                        label = { Text(stringResource(R.string.admin_payment_amount_label)) },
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
                        value = dateInput,
                        onValueChange = { dateInput = it.take(10) },
                        label = { Text(stringResource(R.string.admin_payment_date_label)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Mode (UPI / Cash / Bank)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        "UPI" to stringResource(R.string.admin_pay_mode_upi),
                        "Cash" to stringResource(R.string.admin_pay_mode_cash),
                        "Bank" to stringResource(R.string.admin_pay_mode_bank)
                    ).forEach { (modeKey, label) ->
                        FilterChip(
                            selected = paymentMode.equals(modeKey, ignoreCase = true),
                            onClick = { paymentMode = modeKey },
                            label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                OutlinedTextField(
                    value = utrInput,
                    onValueChange = { utrInput = it },
                    label = { Text(stringResource(R.string.upgrade_utr_optional_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Validity selector
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "30" to stringResource(R.string.admin_validity_1m),
                        "90" to stringResource(R.string.admin_validity_3m),
                        "180" to stringResource(R.string.admin_validity_6m),
                        "365" to stringResource(R.string.admin_validity_1y),
                        "LIFETIME" to stringResource(R.string.admin_validity_lifetime)
                    ).forEach { (valStr, label) ->
                        FilterChip(
                            selected = validityDaysInput == valStr,
                            onClick = { validityDaysInput = valStr },
                            label = { Text(label, fontSize = 11.sp) }
                        )
                    }
                }

                // Status selector
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        "PENDING" to stringResource(R.string.payment_status_pending),
                        "VERIFIED" to stringResource(R.string.payment_status_verified),
                        "REJECTED" to stringResource(R.string.payment_status_rejected)
                    ).forEach { (stKey, label) ->
                        FilterChip(
                            selected = status.equals(stKey, ignoreCase = true),
                            onClick = {
                                status = stKey
                                activatePlan = stKey == "VERIFIED"
                            },
                            label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                OutlinedTextField(
                    value = notesInput,
                    onValueChange = { notesInput = it },
                    label = { Text(stringResource(R.string.admin_payment_notes_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (status.equals("VERIFIED", ignoreCase = true)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.admin_also_activate_plan_toggle),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(checked = activatePlan, onCheckedChange = { activatePlan = it })
                    }
                }

                Button(
                    onClick = {
                        val user = pickedUser
                        if (user == null || user.uid.isBlank()) {
                            Toast.makeText(context, context.getString(R.string.admin_select_user_required_toast), Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        val parsedAmount = amountInput.toDoubleOrNull() ?: 0.0
                        val parsedDate = try {
                            dateFmt.parse(dateInput.trim())?.time ?: System.currentTimeMillis()
                        } catch (_: Exception) {
                            System.currentTimeMillis()
                        }
                        val validityDays = if (validityDaysInput == "LIFETIME") -1 else (validityDaysInput.toIntOrNull() ?: 365)
                        val billingCycle = when (validityDays) {
                            -1 -> "LIFETIME"
                            30 -> "MONTHLY"
                            365 -> "YEARLY"
                            else -> "CUSTOM"
                        }
                        val record = PaymentRecord(
                            paymentId = existingRecord?.paymentId ?: "pay_${UUID.randomUUID().toString().take(12)}",
                            userId = user.uid,
                            userEmail = user.email,
                            userName = user.displayName.ifBlank { user.email },
                            planId = selectedPlan?.planId ?: selectedPlanId,
                            planName = selectedPlan?.name ?: selectedPlanId,
                            billingCycle = billingCycle,
                            validityDays = validityDays,
                            amount = parsedAmount,
                            paymentDate = parsedDate,
                            paymentMode = paymentMode,
                            utrOrRef = utrInput.trim(),
                            status = status,
                            notes = notesInput.trim(),
                            createdAt = existingRecord?.createdAt ?: System.currentTimeMillis()
                        )
                        onSave(record, status.equals("VERIFIED", ignoreCase = true) && activatePlan)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("admin_save_payment_record_btn")
                ) {
                    Text(stringResource(R.string.action_save), color = Color.White, fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}

@Composable
internal fun AdminPlanEditorDialog(
    existingPlan: CustomPlan?,
    nextOrderIndex: Int,
    onDismiss: () -> Unit,
    onSave: (CustomPlan) -> Unit
) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(existingPlan?.name.orEmpty()) }
    var tagline by remember { mutableStateOf(existingPlan?.tagline.orEmpty()) }
    var monthlyPrice by remember { mutableStateOf(MoneyAndDateUtils.formatEditableDecimal(existingPlan?.monthlyPrice ?: 0.0)) }
    var yearlyPrice by remember { mutableStateOf(MoneyAndDateUtils.formatEditableDecimal(existingPlan?.yearlyPrice ?: 0.0)) }
    var unlimitedAccounts by remember { mutableStateOf((existingPlan?.maxAccounts ?: -1) < 0) }
    var maxAccountsInput by remember { mutableStateOf(if ((existingPlan?.maxAccounts ?: -1) > 0) existingPlan!!.maxAccounts.toString() else "2") }
    var isActive by remember { mutableStateOf(existingPlan?.isActive ?: true) }
    var featureMap by remember {
        mutableStateOf(
            FeatureKeys.ALL_ORDERED.associateWith { fk ->
                existingPlan?.hasFeature(fk) ?: false
            }
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 700.dp)
                .testTag("admin_plan_editor_dialog")
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (existingPlan == null) {
                            stringResource(R.string.admin_create_plan_title)
                        } else {
                            stringResource(R.string.admin_edit_plan_title, existingPlan.name)
                        },
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close))
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.admin_plan_name_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = tagline,
                    onValueChange = { tagline = it },
                    label = { Text(stringResource(R.string.admin_plan_tagline_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (existingPlan?.isDefaultFree != true) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = monthlyPrice,
                            onValueChange = { monthlyPrice = MoneyAndDateUtils.sanitizeDecimalInput(it).take(10) },
                            label = { Text(stringResource(R.string.admin_plan_monthly_price_label)) },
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
                            value = yearlyPrice,
                            onValueChange = { yearlyPrice = MoneyAndDateUtils.sanitizeDecimalInput(it).take(10) },
                            label = { Text(stringResource(R.string.admin_plan_yearly_price_label)) },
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
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.plan_accounts_unlimited), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Switch(checked = unlimitedAccounts, onCheckedChange = { unlimitedAccounts = it })
                }

                if (!unlimitedAccounts) {
                    OutlinedTextField(
                        value = maxAccountsInput,
                        onValueChange = { maxAccountsInput = it.filter { ch -> ch.isDigit() }.take(2) },
                        label = { Text(stringResource(R.string.admin_plan_max_accounts_label)) },
                        keyboardOptions = KeyboardOptions(
                            capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                            autoCorrectEnabled = false,
                            keyboardType = KeyboardType.Number,
                            imeAction = androidx.compose.ui.text.input.ImeAction.Done
                        ),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (existingPlan?.isDefaultFree != true) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(stringResource(R.string.admin_plan_active_toggle), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Switch(checked = isActive, onCheckedChange = { isActive = it })
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                Text(
                    text = stringResource(R.string.admin_plan_features_header),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                FeatureKeys.ALL_ORDERED.forEach { fk ->
                    val enabled = featureMap[fk] == true
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { featureMap = featureMap + (fk to !enabled) }
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = localizedFeatureLabel(fk),
                            fontSize = 12.sp,
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        )
                        Switch(
                            checked = enabled,
                            onCheckedChange = { featureMap = featureMap + (fk to it) }
                        )
                    }
                }

                Button(
                    onClick = {
                        val cleanName = name.trim()
                        if (cleanName.isBlank()) {
                            Toast.makeText(context, context.getString(R.string.admin_plan_name_required_toast), Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        val generatedId = existingPlan?.planId ?: run {
                            val slug = cleanName.uppercase(Locale.US).replace(Regex("[^A-Z0-9]+"), "_").trim('_').take(16)
                            if (slug.isBlank()) "PLAN_${System.currentTimeMillis() % 10000}" else "${slug}_${(10..99).random()}"
                        }
                        val isDefFree = existingPlan?.isDefaultFree == true
                        val saved = CustomPlan(
                            planId = generatedId,
                            name = cleanName,
                            tagline = tagline.trim(),
                            monthlyPrice = if (isDefFree) 0.0 else MoneyAndDateUtils.roundTo2((monthlyPrice.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)),
                            yearlyPrice = if (isDefFree) 0.0 else MoneyAndDateUtils.roundTo2((yearlyPrice.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)),
                            maxAccounts = if (unlimitedAccounts) -1 else (maxAccountsInput.toIntOrNull() ?: 2).coerceIn(1, 50),
                            isDefaultFree = isDefFree,
                            isActive = if (isDefFree) true else isActive,
                            orderIndex = existingPlan?.orderIndex ?: nextOrderIndex,
                            features = featureMap
                        )
                        onSave(saved)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("admin_save_custom_plan_btn")
                ) {
                    Text(stringResource(R.string.action_save), color = Color.White, fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}
