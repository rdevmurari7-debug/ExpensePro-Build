package com.rahuldevmurari.expensepro.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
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
import coil.compose.AsyncImage
import com.rahuldevmurari.expensepro.R
import com.rahuldevmurari.expensepro.data.model.CustomPlan
import com.rahuldevmurari.expensepro.data.model.FeatureKeys
import com.rahuldevmurari.expensepro.ui.viewmodel.ExpenseViewModel
import com.rahuldevmurari.expensepro.util.MoneyAndDateUtils
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val PlanAccentPalette = listOf(
    Color(0xFF64748B),
    Color(0xFF2563EB),
    Color(0xFFD97706),
    Color(0xFF10B981),
    Color(0xFF8B5CF6),
    Color(0xFFEC4899)
)

internal fun planAccentForIndex(index: Int, plan: CustomPlan): Color {
    if (plan.isDefaultFree) return PlanAccentPalette[0]
    return PlanAccentPalette[(index % (PlanAccentPalette.size - 1)) + 1]
}

@Composable
internal fun localizedFeatureLabel(key: String): String = when (key) {
    FeatureKeys.FAMILY_SYNC -> stringResource(R.string.feature_label_family_sync)
    FeatureKeys.GULLAK -> stringResource(R.string.feature_label_gullak)
    FeatureKeys.UDHAAR -> stringResource(R.string.feature_label_udhaar)
    FeatureKeys.BILL_SPLIT -> stringResource(R.string.feature_label_bill_split)
    FeatureKeys.UNLIMITED_ACCOUNTS -> stringResource(R.string.feature_label_unlimited_accounts)
    FeatureKeys.EXPORT_REPORTS -> stringResource(R.string.feature_label_export_reports)
    FeatureKeys.SMART_FOLDER -> stringResource(R.string.feature_label_smart_folder)
    FeatureKeys.INVESTMENTS -> stringResource(R.string.feature_label_investments)
    FeatureKeys.WARRANTY_VAULT -> stringResource(R.string.feature_label_warranty_vault)
    FeatureKeys.CREDIT_CARD_BILLS -> stringResource(R.string.feature_label_credit_card_bills)
    FeatureKeys.VEHICLE_DOCS -> stringResource(R.string.feature_label_vehicle_docs)
    FeatureKeys.CA_TAX_REPORT -> stringResource(R.string.feature_label_ca_tax_report)
    FeatureKeys.BILL_OCR -> stringResource(R.string.feature_label_bill_ocr)
    FeatureKeys.BANK_STATEMENT_IMPORT -> stringResource(R.string.feature_label_bank_import)
    FeatureKeys.DUPLICATE_ALERT -> stringResource(R.string.feature_label_duplicate_alert)
    FeatureKeys.HOME_WIDGET -> stringResource(R.string.feature_label_home_widget)
    FeatureKeys.BRAND_LOGO_CATALOG -> stringResource(R.string.feature_label_brand_logos)
    FeatureKeys.GLOBAL_SEARCH -> stringResource(R.string.feature_label_global_search)
    FeatureKeys.TRIP_WALLET -> stringResource(R.string.feature_label_trip_wallet)
    FeatureKeys.SHOPPING_CHECKLIST -> stringResource(R.string.feature_label_shopping_checklist)
    FeatureKeys.UTILITY_METER_TRACKER -> stringResource(R.string.feature_label_utility_meter)
    FeatureKeys.CASHFLOW_FORECAST -> stringResource(R.string.feature_label_cashflow_forecast)
    FeatureKeys.LOAN_PREPAYMENT_CALC -> stringResource(R.string.feature_label_loan_prepayment)
    FeatureKeys.REFUND_WATCHLIST -> stringResource(R.string.feature_label_refund_watchlist)
    FeatureKeys.BYAJ_LEDGER -> stringResource(R.string.feature_label_byaj_ledger)
    FeatureKeys.MULTI_CATEGORY_SPLIT -> stringResource(R.string.feature_label_multi_split)
    FeatureKeys.CREDIT_CARD_OPTIMIZER -> stringResource(R.string.feature_label_cc_optimizer)
    FeatureKeys.SINKING_FUND_PLANNER -> stringResource(R.string.feature_label_sinking_fund)
    FeatureKeys.MEDICAL_BILLS_CLAIMS -> stringResource(R.string.feature_label_medical_bills)
    else -> FeatureKeys.displayLabel(key)
}

@Composable
fun UpgradePlanSheet(
    viewModel: ExpenseViewModel,
    lockedFeatureKey: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val config by viewModel.subscriptionConfig.collectAsState()
    val profile by viewModel.currentUserProfile.collectAsState()
    val myRecords by viewModel.myPaymentRecords.collectAsState()

    val activePlans = remember(config) { config.activePlans() }
    val paidPlans = remember(activePlans) { activePlans.filter { !it.isDefaultFree } }

    val initialSelectedPlanId = remember(paidPlans, lockedFeatureKey) {
        val matchingForFeature = if (lockedFeatureKey.isNotBlank() && lockedFeatureKey != "upgrade") {
            paidPlans
                .filter { it.hasFeature(lockedFeatureKey) }
                .minByOrNull { it.yearlyPrice.takeIf { p -> p > 0.0 } ?: it.monthlyPrice }
        } else null
        matchingForFeature?.planId
            ?: paidPlans.firstOrNull()?.planId
            ?: activePlans.lastOrNull()?.planId
            ?: ""
    }

    var selectedPlanId by remember(initialSelectedPlanId) { mutableStateOf(initialSelectedPlanId) }
    var billingCycle by remember { mutableStateOf("YEARLY") } // "MONTHLY" or "YEARLY"
    var utrInput by remember { mutableStateOf("") }

    val selectedPlan: CustomPlan? = remember(activePlans, selectedPlanId) {
        activePlans.firstOrNull { it.planId.equals(selectedPlanId, ignoreCase = true) }
            ?: paidPlans.firstOrNull()
            ?: activePlans.lastOrNull()
    }

    val suggestedPrice = remember(selectedPlan, billingCycle) {
        if (selectedPlan == null) 0.0
        else if (billingCycle == "MONTHLY") selectedPlan.monthlyPrice else selectedPlan.yearlyPrice
    }

    var amountPaidInput by remember(selectedPlanId, billingCycle, suggestedPrice) {
        mutableStateOf(if (suggestedPrice > 0.0) MoneyAndDateUtils.formatEditableDecimal(suggestedPrice) else "")
    }

    val activePlanId = profile.effectivePlan(config = config)
    val activePlanName = profile.effectivePlanName(config = config)
    val dateFmt = remember { SimpleDateFormat("dd MMM yyyy", Locale.US) }

    val expiryLabel = when {
        profile.isAdmin() -> stringResource(R.string.plan_status_admin_unlimited)
        profile.isDefaultFreePlan(config) -> stringResource(R.string.plan_status_free_tier)
        profile.expiryTimestamp == null -> stringResource(R.string.plan_status_lifetime)
        profile.isExpired(config = config) -> stringResource(R.string.plan_status_expired)
        else -> stringResource(R.string.plan_status_valid_till, dateFmt.format(Date(profile.expiryTimestamp!!)))
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.92f)
                .testTag("upgrade_plan_sheet")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.upgrade_sheet_title),
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = stringResource(R.string.upgrade_current_plan_summary, activePlanName, expiryLabel),
                            color = Color(0xFF10B981),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("upgrade_close_btn")) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close))
                    }
                }

                // Locked Feature Banner
                if (lockedFeatureKey.isNotBlank() && lockedFeatureKey != "upgrade") {
                    Surface(
                        color = Color(0xFFF59E0B).copy(alpha = 0.14f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Default.Lock, contentDescription = null, tint = Color(0xFFD97706), modifier = Modifier.size(18.dp))
                            Text(
                                text = stringResource(
                                    R.string.upgrade_feature_locked_banner,
                                    localizedFeatureLabel(lockedFeatureKey)
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                // Billing Cycle Switcher
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = billingCycle == "MONTHLY",
                        onClick = { billingCycle = "MONTHLY" },
                        label = { Text(stringResource(R.string.upgrade_cycle_monthly), fontWeight = FontWeight.Bold) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("upgrade_cycle_monthly")
                    )
                    FilterChip(
                        selected = billingCycle == "YEARLY",
                        onClick = { billingCycle = "YEARLY" },
                        label = { Text(stringResource(R.string.upgrade_cycle_yearly), fontWeight = FontWeight.Bold) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("upgrade_cycle_yearly")
                    )
                }

                // Dynamic Active Plan Cards
                activePlans.forEachIndexed { idx, plan ->
                    val accent = planAccentForIndex(idx, plan)
                    val isSelectable = !plan.isDefaultFree
                    val isSelected = selectedPlan?.planId.equals(plan.planId, ignoreCase = true)
                    val isCurrent = activePlanId.equals(plan.planId, ignoreCase = true)
                    val price = if (billingCycle == "MONTHLY") plan.monthlyPrice else plan.yearlyPrice
                    val unlockedFeatures = FeatureKeys.ALL_ORDERED.filter { plan.hasFeature(it) }
                    val accountsLabel = if (plan.maxAccounts < 0) {
                        stringResource(R.string.plan_accounts_unlimited)
                    } else {
                        stringResource(R.string.plan_accounts_limited, plan.maxAccounts)
                    }

                    Surface(
                        color = if (isSelected) accent.copy(alpha = 0.11f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(
                            if (isSelected) 2.dp else 1.dp,
                            if (isSelected) accent else MaterialTheme.colorScheme.outline
                        ),
                        onClick = { if (isSelectable) selectedPlanId = plan.planId },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("upgrade_plan_card_${plan.planId.lowercase(Locale.US)}")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = plan.name,
                                        color = accent,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (isCurrent) {
                                        Surface(
                                            color = Color(0xFF10B981).copy(alpha = 0.18f),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = stringResource(R.string.plan_badge_active),
                                                color = Color(0xFF10B981),
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = if (price <= 0.0) {
                                        stringResource(R.string.plan_price_free)
                                    } else if (billingCycle == "MONTHLY") {
                                        stringResource(R.string.plan_price_monthly_fmt, MoneyAndDateUtils.formatIndianNumber(price, false))
                                    } else {
                                        stringResource(R.string.plan_price_yearly_fmt, MoneyAndDateUtils.formatIndianNumber(price, false))
                                    },
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }

                            if (plan.tagline.isNotBlank()) {
                                Text(
                                    text = plan.tagline,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp
                                )
                            }

                            Surface(
                                color = accent.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = accountsLabel,
                                    color = accent,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                unlockedFeatures.forEach { fk ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            tint = accent,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = localizedFeatureLabel(fk),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Payment Details (Admin UPI ID + QR + Amount + Optional UTR + Submit & Notify on WhatsApp)
                if (selectedPlan != null && !selectedPlan.isDefaultFree) {
                    val effectivePayable = amountPaidInput.toDoubleOrNull()?.takeIf { it > 0.0 }
                        ?: suggestedPrice

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, Color(0xFF2563EB).copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = stringResource(R.string.upgrade_pay_header, selectedPlan.name, MoneyAndDateUtils.formatIndianNumber(effectivePayable, false)),
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.ExtraBold
                            )

                            if (config.adminQrCloudUrl.isNotBlank()) {
                                AsyncImage(
                                    model = config.adminQrCloudUrl,
                                    contentDescription = stringResource(R.string.upgrade_admin_qr_desc),
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .size(190.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color.White)
                                        .padding(6.dp)
                                )
                            }

                            if (config.adminUpiId.isNotBlank()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = stringResource(R.string.upgrade_upi_display, config.adminUpiId),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(
                                        onClick = {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                            cm?.setPrimaryClip(ClipData.newPlainText("Admin UPI", config.adminUpiId))
                                            Toast.makeText(
                                                context,
                                                context.getString(R.string.upgrade_upi_copied_toast),
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        },
                                        modifier = Modifier.testTag("upgrade_copy_upi_btn")
                                    ) {
                                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(stringResource(R.string.action_copy))
                                    }
                                }
                            }

                            if (config.adminUpiId.isNotBlank() && effectivePayable > 0.0) {
                                Button(
                                    onClick = {
                                        val note = Uri.encode("ExpensePro ${selectedPlan.name} $billingCycle")
                                        val upiAmt = String.format(Locale.US, "%.2f", effectivePayable)
                                        val upiUri = Uri.parse(
                                            "upi://pay?pa=${Uri.encode(config.adminUpiId)}&pn=ExpensePro&am=$upiAmt&cu=INR&tn=$note"
                                        )
                                        try {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, upiUri))
                                        } catch (_: Exception) {
                                            Toast.makeText(
                                                context,
                                                context.getString(R.string.upgrade_no_upi_app_toast),
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("upgrade_pay_upi_btn")
                                ) {
                                    Icon(Icons.Default.AccountBalanceWallet, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.upgrade_pay_via_upi), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

                            OutlinedTextField(
                                value = amountPaidInput,
                                onValueChange = { amountPaidInput = MoneyAndDateUtils.sanitizeDecimalInput(it).take(12) },
                                label = { Text(stringResource(R.string.upgrade_amount_paid_label)) },
                                keyboardOptions = KeyboardOptions(
                                    capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None,
                                    autoCorrectEnabled = false,
                                    keyboardType = KeyboardType.Decimal,
                                    imeAction = androidx.compose.ui.text.input.ImeAction.Next
                                ),
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("upgrade_amount_input")
                            )

                            OutlinedTextField(
                                value = utrInput,
                                onValueChange = { utrInput = it },
                                label = { Text(stringResource(R.string.upgrade_utr_optional_label)) },
                                placeholder = { Text(stringResource(R.string.upgrade_utr_placeholder)) },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("upgrade_utr_input")
                            )

                            Button(
                                onClick = {
                                    val finalAmt = amountPaidInput.toDoubleOrNull()?.takeIf { it > 0.0 }
                                        ?: suggestedPrice
                                    val validityDays = if (billingCycle == "MONTHLY") 30 else 365
                                    val cleanUtr = utrInput.trim()

                                    viewModel.submitUserPaymentRecord(
                                        planId = selectedPlan.planId,
                                        planName = selectedPlan.name,
                                        billingCycle = billingCycle,
                                        validityDays = validityDays,
                                        amount = finalAmt,
                                        utrOrRef = cleanUtr
                                    )

                                    Toast.makeText(
                                        context,
                                        context.getString(R.string.upgrade_request_submitted_toast),
                                        Toast.LENGTH_LONG
                                    ).show()

                                    val cycleLabel = if (billingCycle == "MONTHLY") {
                                        context.getString(R.string.upgrade_cycle_monthly)
                                    } else {
                                        context.getString(R.string.upgrade_cycle_yearly)
                                    }
                                    val waMessage = context.getString(
                                        R.string.upgrade_whatsapp_payment_msg,
                                        profile.displayName.ifBlank { profile.email },
                                        profile.email,
                                        profile.uid,
                                        selectedPlan.name,
                                        cycleLabel,
                                        MoneyAndDateUtils.formatIndianNumber(finalAmt, false),
                                        cleanUtr.ifBlank { "-" }
                                    )
                                    val digits = config.adminWhatsAppNumber.filter { it.isDigit() }
                                    val encoded = URLEncoder.encode(waMessage, "UTF-8")
                                    val waUrl = if (digits.isNotBlank()) {
                                        val phone = if (digits.length == 10) "91$digits" else digits
                                        "https://wa.me/$phone?text=$encoded"
                                    } else {
                                        "https://api.whatsapp.com/send?text=$encoded"
                                    }
                                    try {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(waUrl)))
                                    } catch (_: Exception) {
                                        Toast.makeText(
                                            context,
                                            context.getString(R.string.family_whatsapp_open_error),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                    utrInput = ""
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 50.dp)
                                    .testTag("upgrade_submit_notify_whatsapp_btn")
                            ) {
                                Icon(Icons.Default.Chat, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.upgrade_submit_and_whatsapp_btn),
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                }

                // My Payment Records History
                if (myRecords.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.upgrade_my_requests_title),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    myRecords.take(8).forEach { rec ->
                        val statusColor = when (rec.status.uppercase(Locale.US)) {
                            "VERIFIED", "APPROVED" -> Color(0xFF10B981)
                            "REJECTED" -> Color(0xFFEF4444)
                            else -> Color(0xFFF59E0B)
                        }
                        val statusText = when (rec.status.uppercase(Locale.US)) {
                            "VERIFIED", "APPROVED" -> stringResource(R.string.payment_status_verified)
                            "REJECTED" -> stringResource(R.string.payment_status_rejected)
                            else -> stringResource(R.string.payment_status_pending)
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, statusColor.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${rec.planName.ifBlank { rec.planId }} (${rec.billingCycle}) • ₹${rec.amount.toInt()}",
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = statusText,
                                        color = statusColor,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                                Text(
                                    text = "${dateFmt.format(Date(rec.paymentDate))} • ${rec.paymentMode}" +
                                        if (rec.utrOrRef.isNotBlank()) " • ${rec.utrOrRef}" else "",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp
                                )
                                if (rec.notes.isNotBlank()) {
                                    Text(
                                        text = rec.notes,
                                        color = statusColor,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
