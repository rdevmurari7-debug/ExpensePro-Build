package com.rahuldevmurari.expensepro.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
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
import androidx.fragment.app.FragmentActivity
import com.rahuldevmurari.expensepro.BuildConfig
import com.rahuldevmurari.expensepro.R
import com.rahuldevmurari.expensepro.auth.AuthManager
import com.rahuldevmurari.expensepro.data.model.AdminConfig
import com.rahuldevmurari.expensepro.security.BiometricAuthManager
import com.rahuldevmurari.expensepro.security.BiometricStatus
import com.rahuldevmurari.expensepro.ui.viewmodel.ExpenseViewModel
import android.net.Uri
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.rahuldevmurari.expensepro.util.AppLanguageManager
import com.rahuldevmurari.expensepro.util.BackupDataBundle
import com.rahuldevmurari.expensepro.util.BackupRestoreManager
import com.rahuldevmurari.expensepro.util.EncryptedBackupManager
import com.rahuldevmurari.expensepro.util.StartupSafety
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val ADMIN_BACKUP_EMAIL = "rdevmurari7@gmail.com"

// 9. More & Settings Screen (Grouped Compact Single-Line Rows)
// --------------------------------------------------------------------------
@Composable
fun MoreScreen(viewModel: ExpenseViewModel) {
    val isDarkTheme by viewModel.isDarkTheme.collectAsState()
    val userName by viewModel.userName.collectAsState()
    val myUpiId by viewModel.myUpiId.collectAsState()
    val recurringEntries by viewModel.recurringEntries.collectAsState()
    val isNetworkAvailable by viewModel.isNetworkAvailable.collectAsState()
    val pendingSyncCount by viewModel.pendingSyncCount.collectAsState()
    val lastSyncTime by viewModel.lastSyncTime.collectAsState()
    val isSyncingNow by viewModel.isSyncingNow.collectAsState()
    val isCheckingUpdate by viewModel.isCheckingUpdate.collectAsState()
    val latestReleaseInfo by viewModel.latestReleaseInfo.collectAsState()
    val updateStatusMessage by viewModel.updateCheckStatusMessage.collectAsState()
    val currentUserProfile by viewModel.currentUserProfile.collectAsState()
    val allPaymentsForAdmin by viewModel.allPaymentRequestsForAdmin.collectAsState()
    val trashItems by viewModel.trashItems.collectAsState()
    val recentsPrivacyBlurEnabled by viewModel.recentsPrivacyBlurEnabled.collectAsState()
    val biometricLockTimeoutMs by viewModel.biometricLockTimeoutMs.collectAsState()
    val isCurrentUserAdmin = viewModel.isCurrentUserAdmin()

    val user = AuthManager.currentUser
    val context = LocalContext.current
    val activity = remember(context) { AppLanguageManager.findActivity(context) }
    val fragmentActivity = remember(context) { activity as? FragmentActivity }
    val scope = rememberCoroutineScope()
    val credentialManager = remember {
        try {
            CredentialManager.create(context)
        } catch (t: Throwable) {
            StartupSafety.recordException("MoreScreen", "CredentialManager.create failed", t)
            null
        }
    }

    var showEditNameDialog by remember { mutableStateOf(false) }
    var draftName by remember(userName) { mutableStateOf(userName) }
    var showEditUpiDialog by remember { mutableStateOf(false) }
    var draftUpiId by remember(myUpiId) { mutableStateOf(myUpiId) }
    var showClearConfirmDialog by remember { mutableStateOf(false) }
    var showReloadConfirmDialog by remember { mutableStateOf(false) }

    val savedLanguage = remember { AppLanguageManager.getSavedLanguage(context) }
    val currentLanguage by AppLanguageManager.currentLanguage.collectAsState()
    val activeLanguage = if (currentLanguage.isNotBlank()) currentLanguage else savedLanguage

    var isBiometricEnabled by remember { mutableStateOf(BiometricAuthManager.isBiometricLockEnabled(context)) }
    val biometricStatus = remember { BiometricAuthManager.getBiometricStatus(context) }

    val isBackupAdmin = user?.email?.trim()?.equals(ADMIN_BACKUP_EMAIL, ignoreCase = true) == true
    var isExportingBackup by remember { mutableStateOf(false) }
    var isRestoringBackup by remember { mutableStateOf(false) }
    var lastBackupSavedPath by remember { mutableStateOf<String?>(null) }
    var pendingRestoreBundle by remember { mutableStateOf<BackupDataBundle?>(null) }

    // Encrypted .epbak backup & Full Data ZIP CSV states (available to ALL users)
    var showEncryptExportDialog by remember { mutableStateOf(false) }
    var exportPassphrase by remember { mutableStateOf("") }
    var exportPassphraseConfirm by remember { mutableStateOf("") }
    var pendingEncryptPassphrase by remember { mutableStateOf("") }
    var showDecryptImportDialog by remember { mutableStateOf(false) }
    var pendingDecryptUri by remember { mutableStateOf<Uri?>(null) }
    var importPassphrase by remember { mutableStateOf("") }
    var isWorkingEncrypted by remember { mutableStateOf(false) }
    var isExportingZip by remember { mutableStateOf(false) }

    val encryptedCreateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val pass = pendingEncryptPassphrase
        pendingEncryptPassphrase = ""
        if (uri != null && pass.length >= EncryptedBackupManager.MIN_PASSPHRASE_LENGTH) {
            scope.launch {
                isWorkingEncrypted = true
                val bundle = viewModel.buildBackupBundle()
                val res = EncryptedBackupManager.writeEncryptedBackupToUri(context, uri, bundle, pass)
                isWorkingEncrypted = false
                res.onSuccess { count ->
                    Toast.makeText(
                        context,
                        context.getString(R.string.epbak_export_success, count),
                        Toast.LENGTH_LONG
                    ).show()
                }.onFailure { err ->
                    Toast.makeText(
                        context,
                        "Encrypted backup failed: ${err.message ?: "Error"}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    val encryptedOpenLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pendingDecryptUri = uri
            importPassphrase = ""
            showDecryptImportDialog = true
        }
    }

    val zipCsvCreateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isExportingZip = true
                val bundle = viewModel.buildBackupBundle()
                val res = EncryptedBackupManager.exportFullDataZipCsvToUri(context, uri, bundle)
                isExportingZip = false
                res.onSuccess { fileCount ->
                    Toast.makeText(
                        context,
                        context.getString(R.string.zip_csv_export_success, fileCount),
                        Toast.LENGTH_LONG
                    ).show()
                }.onFailure { err ->
                    Toast.makeText(
                        context,
                        "ZIP export failed: ${err.message ?: "Error"}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    val restoreFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isRestoringBackup = true
                val parsed = BackupRestoreManager.parseBackupFromUri(context, uri)
                isRestoringBackup = false
                parsed.onSuccess { bundle ->
                    pendingRestoreBundle = bundle
                }.onFailure { err ->
                    Toast.makeText(
                        context,
                        "Invalid backup file: ${err.message ?: "Unable to read JSON"}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 28.dp)
    ) {
        // Screen Header
        item {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        stringResource(R.string.settings_title),
                        color = MaterialTheme.colorScheme.onBackground,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Surface(
                        color = Color(0xFF10B981).copy(alpha = 0.16f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = "v${BuildConfig.VERSION_NAME}",
                            color = Color(0xFF10B981),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    stringResource(R.string.settings_subtitle),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Admin Desk — strictly pinned at the top for rdevmurari7@gmail.com ONLY
                if (isCurrentUserAdmin) {
                    val pendingReqCount = allPaymentsForAdmin.count { it.status.equals("PENDING", ignoreCase = true) }
                    SettingsGroupCard(borderColor = Color(0xFF7C3AED).copy(alpha = 0.55f)) {
                        SettingsCompactRow(
                            icon = Icons.Default.AdminPanelSettings,
                            accent = Color(0xFF7C3AED),
                            title = stringResource(R.string.admin_desk_title),
                            subtitle = stringResource(R.string.admin_desk_subtitle),
                            badgeText = if (pendingReqCount > 0) "$pendingReqCount Pending" else stringResource(R.string.settings_admin_only_badge),
                            badgeColor = if (pendingReqCount > 0) Color(0xFFEF4444) else Color(0xFF7C3AED),
                            onClick = { viewModel.navigateTo("admin_desk") },
                            modifier = Modifier.testTag("settings_admin_desk_card")
                        )
                    }
                }

                // ================================================================
                // SECTION 1: PROFILE & ACCESS
                // ================================================================
                SettingsSectionHeader(
                    title = stringResource(R.string.settings_section_profile_access),
                    isFirst = !isCurrentUserAdmin
                )

                val activePlanCode = currentUserProfile?.effectivePlan() ?: AdminConfig.PLAN_FREE
                val planBadgeColor = when (activePlanCode) {
                    AdminConfig.PLAN_GOLD -> Color(0xFFD97706)
                    AdminConfig.PLAN_SILVER -> Color(0xFF2563EB)
                    else -> Color(0xFF64748B)
                }

                SettingsGroupCard {
                    // Profile row with inline Sign Out button
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 58.dp)
                            .clickable {
                                draftName = userName
                                showEditNameDialog = true
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(
                                    if (user != null) Color(0xFF2563EB).copy(alpha = 0.16f)
                                    else MaterialTheme.colorScheme.surfaceVariant
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (user != null) Icons.Default.CloudDone else Icons.Default.Person,
                                contentDescription = null,
                                tint = if (user != null) Color(0xFF2563EB) else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = userName,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = "Edit Name",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                            Text(
                                text = if (user != null) (user.email ?: stringResource(R.string.settings_cloud_sync_active))
                                else stringResource(R.string.settings_tap_edit_name_sub),
                                color = if (user != null) Color(0xFF10B981) else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (user != null) {
                            OutlinedButton(
                                onClick = {
                                    AuthManager.signOut(
                                        context = context,
                                        credentialManager = credentialManager,
                                        onSignOutComplete = {},
                                        scope = scope,
                                        onBeforeSignOut = { viewModel.stopSyncOnSignOut() }
                                    )
                                },
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.heightIn(min = 36.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_sign_out),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    SettingsRowDivider()

                    SettingsCompactRow(
                        icon = Icons.Default.Handshake,
                        accent = Color(0xFF10B981),
                        title = stringResource(R.string.settings_udhaar_title),
                        subtitle = stringResource(R.string.settings_udhaar_sub),
                        onClick = { viewModel.navigateTo("udhaar") },
                        modifier = Modifier.testTag("settings_udhaar_top_card")
                    )

                    SettingsRowDivider()

                    SettingsCompactRow(
                        icon = Icons.Default.WorkspacePremium,
                        accent = planBadgeColor,
                        title = stringResource(R.string.settings_my_plan_title),
                        subtitle = stringResource(R.string.settings_my_plan_sub),
                        badgeText = if (isCurrentUserAdmin) stringResource(R.string.settings_admin_only_badge) else activePlanCode,
                        badgeColor = planBadgeColor,
                        onClick = { viewModel.openUpgradePlanSheet("upgrade") },
                        modifier = Modifier.testTag("settings_my_plan_card")
                    )

                    SettingsRowDivider()

                    SettingsCompactRow(
                        icon = Icons.Default.FolderSpecial,
                        accent = Color(0xFF0EA5E9),
                        title = stringResource(R.string.home_smart_folder),
                        subtitle = stringResource(R.string.sf_dedicated_folders_subtitle),
                        onClick = { viewModel.navigateTo("smart_folder") },
                        modifier = Modifier.testTag("settings_smart_folder_card")
                    )
                }

                // ================================================================
                // SECTION 2: TOOLS & REPORTS
                // ================================================================
                SettingsSectionHeader(
                    title = stringResource(R.string.settings_section_tools_reports)
                )

                SettingsGroupCard {
                    SettingsCompactRow(
                        icon = Icons.Default.Savings,
                        accent = Color(0xFFF59E0B),
                        title = stringResource(R.string.settings_goals_title),
                        subtitle = stringResource(R.string.settings_goals_sub),
                        onClick = { viewModel.navigateTo("goals") }
                    )

                    SettingsRowDivider()

                    SettingsCompactRow(
                        icon = Icons.Default.Autorenew,
                        accent = Color(0xFF0EA5E9),
                        title = stringResource(R.string.settings_recurring),
                        subtitle = stringResource(R.string.settings_recurring_sub, recurringEntries.count { it.isActive }),
                        onClick = { viewModel.navigateTo("recurring") }
                    )

                    SettingsRowDivider()

                    SettingsCompactRow(
                        icon = Icons.Default.Calculate,
                        accent = Color(0xFFA855F7),
                        title = stringResource(R.string.settings_calculator_title),
                        subtitle = stringResource(R.string.settings_calculator_sub),
                        onClick = { viewModel.navigateTo("calculator") }
                    )

                    SettingsRowDivider()

                    SettingsCompactRow(
                        icon = Icons.Default.PictureAsPdf,
                        accent = Color(0xFF2563EB),
                        title = stringResource(R.string.settings_pdf_passbook),
                        subtitle = stringResource(R.string.settings_pdf_passbook_sub),
                        onClick = { viewModel.openPdfDialog() }
                    )

                    SettingsRowDivider()

                    SettingsCompactRow(
                        icon = Icons.Default.TableChart,
                        accent = Color(0xFF059669),
                        title = stringResource(R.string.settings_export_excel),
                        subtitle = stringResource(R.string.settings_export_excel_sub),
                        onClick = { viewModel.openExportDialog() }
                    )

                    SettingsRowDivider()

                    SettingsCompactRow(
                        icon = Icons.Default.UploadFile,
                        accent = Color(0xFF6366F1),
                        title = stringResource(R.string.stmt_import_title),
                        subtitle = stringResource(R.string.stmt_import_sub),
                        onClick = { viewModel.openBankStatementSheet(true) },
                        modifier = Modifier.testTag("settings_import_statement_row")
                    )

                    SettingsRowDivider()

                    SettingsCompactRow(
                        icon = Icons.Default.Category,
                        accent = Color(0xFFEC4899),
                        title = stringResource(R.string.settings_custom_categories_title),
                        subtitle = stringResource(R.string.settings_custom_categories_sub),
                        onClick = { viewModel.navigateTo("categories_manager") },
                        modifier = Modifier.testTag("settings_categories_manager_row")
                    )

                    SettingsRowDivider()

                    SettingsCompactRow(
                        icon = Icons.Default.AutoFixHigh,
                        accent = Color(0xFF8B5CF6),
                        title = stringResource(R.string.settings_auto_rules_title),
                        subtitle = stringResource(R.string.settings_auto_rules_sub),
                        onClick = { viewModel.navigateTo("auto_category_rules") },
                        modifier = Modifier.testTag("settings_auto_rules_row")
                    )

                    SettingsRowDivider()

                    SettingsCompactRow(
                        icon = Icons.Default.RestoreFromTrash,
                        accent = Color(0xFFEF4444),
                        title = stringResource(R.string.settings_trash_title),
                        subtitle = stringResource(R.string.settings_trash_sub),
                        badgeText = if (trashItems.isNotEmpty()) "${trashItems.size}" else null,
                        badgeColor = Color(0xFFEF4444),
                        onClick = { viewModel.navigateTo("trash") },
                        modifier = Modifier.testTag("settings_trash_row")
                    )
                }

                // ================================================================
                // SECTION 3: PREFERENCES & SECURITY
                // ================================================================
                SettingsSectionHeader(
                    title = stringResource(R.string.settings_section_preferences_security)
                )

                SettingsGroupCard {
                    // Compact Language Selector Row inside group
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                            .testTag("app_language_card"),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SettingsIconBadge(icon = Icons.Default.Translate, accent = Color(0xFF6366F1))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.settings_app_language),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = stringResource(R.string.settings_app_language_sub),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            AppLanguageManager.supportedLanguages.forEach { option ->
                                val isSelected = activeLanguage == option.code
                                Surface(
                                    color = if (isSelected) Color(0xFF6366F1) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        if (isSelected) Color(0xFF6366F1) else MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 40.dp)
                                        .testTag("language_option_${option.code}")
                                        .clickable {
                                            AppLanguageManager.setLanguage(context, option.code, activity)
                                        }
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)
                                    ) {
                                        Text(
                                            text = option.nativeLabel,
                                            color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                                            fontSize = 12.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    SettingsRowDivider()

                    SettingsCompactRow(
                        icon = Icons.Default.QrCode2,
                        accent = Color(0xFF2563EB),
                        title = stringResource(R.string.settings_upi_id),
                        subtitle = if (myUpiId.isNotBlank()) myUpiId else stringResource(R.string.settings_upi_not_set),
                        subtitleColor = if (myUpiId.isNotBlank()) Color(0xFF10B981) else MaterialTheme.colorScheme.onSurfaceVariant,
                        trailingIcon = Icons.Default.Edit,
                        onClick = {
                            draftUpiId = myUpiId
                            showEditUpiDialog = true
                        }
                    )

                    SettingsRowDivider()

                    SettingsCompactRow(
                        icon = Icons.Default.NotificationsActive,
                        accent = Color(0xFFF59E0B),
                        title = stringResource(R.string.settings_notifications),
                        subtitle = stringResource(R.string.settings_notifications_sub),
                        onClick = { viewModel.navigateTo("notif_settings") }
                    )

                    SettingsRowDivider()

                    // Theme toggle row
                    SettingsToggleRow(
                        icon = if (isDarkTheme) Icons.Default.DarkMode else Icons.Default.LightMode,
                        accent = Color(0xFFF59E0B),
                        title = if (isDarkTheme) stringResource(R.string.settings_dark_theme)
                        else stringResource(R.string.settings_light_theme),
                        subtitle = stringResource(R.string.settings_theme_sub),
                        checked = isDarkTheme,
                        onCheckedChange = { viewModel.toggleTheme() }
                    )

                    SettingsRowDivider()

                    // Biometric lock toggle row
                    Column(modifier = Modifier.fillMaxWidth()) {
                        SettingsToggleRow(
                            icon = Icons.Default.Fingerprint,
                            accent = Color(0xFF6366F1),
                            title = stringResource(R.string.settings_biometric_lock),
                            subtitle = if (isBiometricEnabled) stringResource(R.string.settings_biometric_enabled_sub)
                            else stringResource(R.string.settings_biometric_disabled_sub),
                            badgeText = if (isBiometricEnabled) stringResource(R.string.settings_biometric_active_badge) else null,
                            badgeColor = Color(0xFF10B981),
                            checked = isBiometricEnabled,
                            onCheckedChange = { targetState ->
                                if (fragmentActivity == null) {
                                    isBiometricEnabled = targetState
                                    BiometricAuthManager.setBiometricLockEnabled(context, targetState)
                                } else if (targetState) {
                                    BiometricAuthManager.authenticate(
                                        activity = fragmentActivity,
                                        title = "Enable Biometric Security",
                                        subtitle = "Verify your fingerprint or face to lock Expense Tracker",
                                        onSuccess = {
                                            isBiometricEnabled = true
                                            BiometricAuthManager.setBiometricLockEnabled(context, true)
                                            Toast.makeText(context, "Biometric Lock Enabled Successfully!", Toast.LENGTH_SHORT).show()
                                        },
                                        onError = { err ->
                                            Toast.makeText(context, "Security Verification Failed: $err", Toast.LENGTH_SHORT).show()
                                        },
                                        onCancel = {
                                            Toast.makeText(context, "Cancelled", Toast.LENGTH_SHORT).show()
                                        }
                                    )
                                } else {
                                    BiometricAuthManager.authenticate(
                                        activity = fragmentActivity,
                                        title = "Disable Biometric Security",
                                        subtitle = "Verify your identity to turn off app lock",
                                        onSuccess = {
                                            isBiometricEnabled = false
                                            BiometricAuthManager.setBiometricLockEnabled(context, false)
                                            Toast.makeText(context, "Biometric Lock Disabled", Toast.LENGTH_SHORT).show()
                                        },
                                        onError = { err ->
                                            Toast.makeText(context, "Verification Failed: $err", Toast.LENGTH_SHORT).show()
                                        },
                                        onCancel = {
                                            Toast.makeText(context, "Cancelled", Toast.LENGTH_SHORT).show()
                                        }
                                    )
                                }
                            }
                        )
                        if (biometricStatus == BiometricStatus.NOT_ENROLLED) {
                            Text(
                                text = stringResource(R.string.settings_biometric_pin_note),
                                color = Color(0xFFD97706),
                                fontSize = 10.sp,
                                modifier = Modifier.padding(start = 62.dp, end = 14.dp, bottom = 8.dp)
                            )
                        }
                    }

                    if (isBiometricEnabled) {
                        SettingsRowDivider()
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                SettingsIconBadge(icon = Icons.Default.Timer, accent = Color(0xFF6366F1))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.settings_biometric_timeout_title),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = stringResource(R.string.settings_biometric_timeout_sub),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(
                                    0L to stringResource(R.string.timeout_immediate),
                                    60_000L to stringResource(R.string.timeout_1m),
                                    300_000L to stringResource(R.string.timeout_5m),
                                    900_000L to stringResource(R.string.timeout_15m)
                                ).forEach { (ms, label) ->
                                    val selected = biometricLockTimeoutMs == ms
                                    Surface(
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 40.dp)
                                            .clickable { viewModel.setBiometricLockTimeout(ms) }
                                            .testTag("bio_timeout_$ms")
                                    ) {
                                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)) {
                                            Text(
                                                text = label,
                                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                                fontSize = 10.5.sp,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    SettingsRowDivider()

                    // Recents Privacy Blur (FLAG_SECURE)
                    SettingsToggleRow(
                        icon = Icons.Default.VisibilityOff,
                        accent = Color(0xFF0EA5E9),
                        title = stringResource(R.string.settings_privacy_blur_title),
                        subtitle = stringResource(R.string.settings_privacy_blur_sub),
                        checked = recentsPrivacyBlurEnabled,
                        onCheckedChange = { viewModel.setRecentsPrivacyBlur(it) }
                    )
                }

                // ================================================================
                // SECTION 4: CLOUD, UPDATES & SUPPORT
                // ================================================================
                SettingsSectionHeader(
                    title = stringResource(R.string.settings_section_cloud_updates_support)
                )

                val isSyncingPending = isNetworkAvailable && (isSyncingNow || pendingSyncCount > 0)
                val cloudAccent = when {
                    !isNetworkAvailable -> Color(0xFFF59E0B)
                    isSyncingPending -> Color(0xFF2563EB)
                    else -> Color(0xFF10B981)
                }

                val isUpdateAvailable = latestReleaseInfo?.isUpdateAvailable == true
                val isCheckedUpToDate = latestReleaseInfo != null && !isUpdateAvailable
                val updateAccentColor = if (isUpdateAvailable) Color(0xFF2563EB) else Color(0xFF10B981)

                SettingsGroupCard {
                    // Cloud sync status row
                    SettingsCompactRow(
                        icon = when {
                            !isNetworkAvailable -> Icons.Default.CloudOff
                            isSyncingPending -> Icons.Default.Sync
                            else -> Icons.Default.CloudDone
                        },
                        accent = cloudAccent,
                        title = when {
                            !isNetworkAvailable -> stringResource(R.string.settings_sync_offline_title)
                            isSyncingPending -> stringResource(R.string.sync_syncing_title)
                            else -> stringResource(R.string.sync_synced_title)
                        },
                        subtitle = when {
                            !isNetworkAvailable -> if (pendingSyncCount > 0) stringResource(
                                R.string.settings_sync_offline_queued_sub,
                                pendingSyncCount
                            ) else stringResource(R.string.settings_sync_offline_saved_sub)
                            isSyncingPending -> stringResource(R.string.sync_uploading_sub, pendingSyncCount)
                            else -> stringResource(R.string.settings_sync_cache_active_sub, lastSyncTime)
                        },
                        badgeText = when {
                            !isNetworkAvailable -> stringResource(R.string.settings_badge_offline)
                            isSyncingPending -> stringResource(R.string.settings_badge_syncing)
                            else -> stringResource(R.string.settings_badge_synced)
                        },
                        badgeColor = cloudAccent,
                        showChevron = false,
                        onClick = {
                            viewModel.syncNow()
                            Toast.makeText(
                                context,
                                when {
                                    !isNetworkAvailable -> context.getString(R.string.settings_sync_offline_toast)
                                    isSyncingPending -> context.getString(R.string.settings_sync_syncing_toast)
                                    else -> context.getString(R.string.sync_synced_title)
                                },
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    )

                    SettingsRowDivider()

                    // Update checker row
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("check_app_update_card")
                            .clickable(enabled = !isCheckingUpdate) {
                                if (isUpdateAvailable) {
                                    viewModel.openInstallApkDialog()
                                } else {
                                    viewModel.checkForAppUpdate(isManual = true) { msg ->
                                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                    }
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SettingsIconBadge(
                                icon = if (isCheckedUpToDate) Icons.Default.CheckCircle else Icons.Default.SystemUpdate,
                                accent = updateAccentColor
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = when {
                                        isUpdateAvailable -> stringResource(R.string.settings_update_available)
                                        isCheckedUpToDate -> stringResource(R.string.settings_already_updated)
                                        else -> stringResource(R.string.settings_check_update)
                                    },
                                    color = if (isCheckedUpToDate) Color(0xFF10B981) else MaterialTheme.colorScheme.onSurface,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = when {
                                        isCheckingUpdate -> stringResource(R.string.settings_update_checking)
                                        isUpdateAvailable -> stringResource(
                                            R.string.settings_update_available_sub,
                                            BuildConfig.VERSION_NAME,
                                            latestReleaseInfo?.cleanVersion ?: ""
                                        )
                                        !updateStatusMessage.isNullOrBlank() -> updateStatusMessage!!
                                        else -> stringResource(
                                            R.string.settings_update_current_sub,
                                            BuildConfig.VERSION_NAME,
                                            BuildConfig.VERSION_CODE
                                        )
                                    },
                                    color = if (isUpdateAvailable) Color(0xFF2563EB) else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (isCheckingUpdate) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = updateAccentColor
                                )
                            } else {
                                TextButton(
                                    onClick = {
                                        if (isUpdateAvailable) {
                                            viewModel.openInstallApkDialog()
                                        } else {
                                            viewModel.checkForAppUpdate(isManual = true) { msg ->
                                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                            }
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                    modifier = Modifier.testTag("more_check_update_button")
                                ) {
                                    Text(
                                        text = when {
                                            isUpdateAvailable -> stringResource(R.string.action_download_install)
                                            isCheckedUpToDate -> stringResource(R.string.action_check_again)
                                            else -> stringResource(R.string.action_check_now)
                                        },
                                        color = updateAccentColor,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    SettingsRowDivider()

                    // Install & Share APK
                    SettingsCompactRow(
                        icon = Icons.Default.PhoneAndroid,
                        accent = Color(0xFF3B82F6),
                        title = stringResource(R.string.settings_install_apk),
                        subtitle = stringResource(R.string.settings_install_apk_sub),
                        onClick = { viewModel.openInstallApkDialog() }
                    )

                    SettingsRowDivider()

                    // Help & Support
                    SettingsCompactRow(
                        icon = Icons.Default.SupportAgent,
                        accent = Color(0xFF10B981),
                        title = stringResource(R.string.settings_help_support),
                        subtitle = stringResource(R.string.settings_help_sub),
                        onClick = { viewModel.navigateTo("help") }
                    )

                    SettingsRowDivider()

                    // 1-Tap Share to ExpensePro info row
                    SettingsCompactRow(
                        icon = Icons.Default.Share,
                        accent = Color(0xFF2563EB),
                        title = stringResource(R.string.settings_share_upi_title),
                        subtitle = stringResource(R.string.settings_share_upi_sub),
                        showChevron = false,
                        onClick = null,
                        modifier = Modifier.testTag("share_to_expensepro_info_card")
                    )

                    SettingsRowDivider()

                    // Encrypted Backup (.epbak) & Full Data ZIP CSV Export (ALL users)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                            .testTag("encrypted_backup_card"),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SettingsIconBadge(icon = Icons.Default.EnhancedEncryption, accent = Color(0xFF10B981))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.settings_encrypted_backup_title),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = stringResource(R.string.settings_encrypted_backup_sub),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    exportPassphrase = ""
                                    exportPassphraseConfirm = ""
                                    showEncryptExportDialog = true
                                },
                                enabled = !isWorkingEncrypted && !isExportingZip,
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 42.dp)
                                    .testTag("export_epbak_button")
                            ) {
                                if (isWorkingEncrypted) {
                                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                                } else {
                                    Icon(Icons.Default.Lock, null, tint = Color.White, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = stringResource(R.string.action_export_epbak),
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = { encryptedOpenLauncher.launch(arrayOf("*/*")) },
                                enabled = !isWorkingEncrypted && !isExportingZip,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, Color(0xFF10B981)),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 42.dp)
                                    .testTag("restore_epbak_button")
                            ) {
                                Icon(Icons.Default.LockOpen, null, tint = Color(0xFF10B981), modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = stringResource(R.string.action_restore_epbak),
                                    color = Color(0xFF10B981),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                val ts = SimpleDateFormat("yyyy-MM-dd_HHmm", Locale.US).format(Date())
                                zipCsvCreateLauncher.launch("ExpensePro_FullData_$ts.zip")
                            },
                            enabled = !isWorkingEncrypted && !isExportingZip,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 42.dp)
                                .testTag("export_zip_csv_button")
                        ) {
                            if (isExportingZip) {
                                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                            } else {
                                Icon(Icons.Default.FolderZip, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.action_export_zip_csv),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // Admin-Only Local Backup & Restore (JSON)
                    if (isBackupAdmin) {
                        SettingsRowDivider()
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                                .testTag("backup_restore_card"),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                SettingsIconBadge(icon = Icons.Default.Backup, accent = Color(0xFF0EA5E9))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.settings_backup_restore),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = stringResource(R.string.settings_backup_restore_sub),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        scope.launch {
                                            isExportingBackup = true
                                            val bundle = viewModel.buildBackupBundle()
                                            val res = BackupRestoreManager.exportBackupToJson(context, bundle)
                                            isExportingBackup = false
                                            res.onSuccess { saved ->
                                                lastBackupSavedPath = saved.fullDisplayPath
                                                Toast.makeText(
                                                    context,
                                                    "Backup saved (${bundle.totalItemCount} items): ${saved.fullDisplayPath}",
                                                    Toast.LENGTH_LONG
                                                ).show()
                                            }.onFailure { err ->
                                                Toast.makeText(
                                                    context,
                                                    "Backup failed: ${err.message ?: "Error"}",
                                                    Toast.LENGTH_LONG
                                                ).show()
                                            }
                                        }
                                    },
                                    enabled = !isExportingBackup && !isRestoringBackup,
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0EA5E9)),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 40.dp)
                                        .testTag("export_json_backup_button")
                                ) {
                                    if (isExportingBackup) {
                                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                                    } else {
                                        Icon(Icons.Default.CloudDownload, null, tint = Color.White, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text(
                                            text = stringResource(R.string.settings_export_backup),
                                            color = Color.White,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                OutlinedButton(
                                    onClick = { restoreFileLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                                    enabled = !isExportingBackup && !isRestoringBackup,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, Color(0xFF0EA5E9)),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 40.dp)
                                        .testTag("restore_json_backup_button")
                                ) {
                                    if (isRestoringBackup) {
                                        CircularProgressIndicator(color = Color(0xFF0EA5E9), strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                                    } else {
                                        Icon(Icons.Default.Restore, null, tint = Color(0xFF0EA5E9), modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text(
                                            text = stringResource(R.string.settings_restore_backup),
                                            color = Color(0xFF0EA5E9),
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            if (!lastBackupSavedPath.isNullOrBlank()) {
                                Text(
                                    text = "Saved: $lastBackupSavedPath",
                                    color = Color(0xFF10B981),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // Admin-Only Testing Action: Reload Sample Data (HIDDEN from normal users)
                    if (isCurrentUserAdmin) {
                        SettingsRowDivider()
                        SettingsCompactRow(
                            icon = Icons.Default.Refresh,
                            accent = Color(0xFF3B82F6),
                            title = stringResource(R.string.settings_reload_sample),
                            subtitle = stringResource(R.string.settings_reload_sample_sub),
                            badgeText = stringResource(R.string.settings_reload_admin_tag),
                            badgeColor = Color(0xFF3B82F6),
                            onClick = { showReloadConfirmDialog = true },
                            modifier = Modifier.testTag("settings_reload_sample_admin_card")
                        )
                    }

                    SettingsRowDivider()

                    // Clear All Data to Zero
                    SettingsCompactRow(
                        icon = Icons.Default.DeleteSweep,
                        accent = Color(0xFFEF4444),
                        title = stringResource(R.string.settings_clear_data),
                        subtitle = stringResource(R.string.settings_clear_data_sub),
                        titleColor = if (isDarkTheme) Color(0xFFFCA5A5) else Color(0xFFDC2626),
                        onClick = { showClearConfirmDialog = true }
                    )
                }

                // Compact App Footer
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${stringResource(R.string.app_name)} v${BuildConfig.VERSION_NAME} • ${stringResource(R.string.settings_app_footer_sub)}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }

    // ================================================================
    // DIALOGS (100% preserved)
    // ================================================================
    pendingRestoreBundle?.let { bundle ->
        AlertDialog(
            onDismissRequest = { if (!isRestoringBackup) pendingRestoreBundle = null },
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Restore, contentDescription = null, tint = Color(0xFF0EA5E9))
                    Text(stringResource(R.string.settings_restore_dialog_title), fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Found ${bundle.totalItemCount} total records in backup" +
                            if (bundle.exportedAt.isNotBlank()) " (${bundle.exportedAt.take(10)})" else "",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("• Transactions: ${bundle.transactions.size}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("• Udhaar Entries: ${bundle.udhaarEntries.size}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("• Goals: ${bundle.savingsGoals.size} • Templates: ${bundle.quickTemplates.size}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("• Fuel Logs: ${bundle.fuelLogs.size} • Budgets: ${bundle.budgets.size}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("• Recurring: ${bundle.recurringEntries.size} • Bills/Loans/Subs: ${bundle.upcomingPayments.size + bundle.loans.size + bundle.subscriptions.size}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("• Smart Folders: Inv ${bundle.investments.size} • Warranty ${bundle.warrantyItems.size} • CC ${bundle.creditCardBills.size} • Vehicle ${bundle.vehicleDocs.size}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Text(
                        text = stringResource(R.string.settings_restore_choose_mode),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                    Button(
                        onClick = {
                            isRestoringBackup = true
                            viewModel.restoreFromBackup(bundle, replaceExisting = false) { _, msg ->
                                isRestoringBackup = false
                                pendingRestoreBundle = null
                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                            }
                        },
                        enabled = !isRestoringBackup,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).testTag("restore_merge_button")
                    ) {
                        Text(stringResource(R.string.settings_restore_merge), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            isRestoringBackup = true
                            viewModel.restoreFromBackup(bundle, replaceExisting = true) { _, msg ->
                                isRestoringBackup = false
                                pendingRestoreBundle = null
                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                            }
                        },
                        enabled = !isRestoringBackup,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, Color(0xFFEF4444)),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).testTag("restore_replace_button")
                    ) {
                        Text(stringResource(R.string.settings_restore_replace), color = Color(0xFFEF4444), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { pendingRestoreBundle = null }, enabled = !isRestoringBackup) {
                    Text(stringResource(R.string.action_cancel), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        )
    }

    if (showEncryptExportDialog) {
        val mismatch = exportPassphraseConfirm.isNotEmpty() && exportPassphrase != exportPassphraseConfirm
        val tooShort = exportPassphrase.isNotEmpty() && exportPassphrase.length < EncryptedBackupManager.MIN_PASSPHRASE_LENGTH
        AlertDialog(
            onDismissRequest = { showEncryptExportDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(stringResource(R.string.epbak_set_password_title), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.epbak_set_password_sub),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = exportPassphrase,
                        onValueChange = { exportPassphrase = it },
                        label = { Text(stringResource(R.string.epbak_password_label)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        isError = tooShort,
                        supportingText = if (tooShort) {
                            { Text("Minimum ${EncryptedBackupManager.MIN_PASSPHRASE_LENGTH} characters") }
                        } else null,
                        modifier = Modifier.fillMaxWidth().testTag("epbak_export_pass_input")
                    )
                    OutlinedTextField(
                        value = exportPassphraseConfirm,
                        onValueChange = { exportPassphraseConfirm = it },
                        label = { Text(stringResource(R.string.epbak_confirm_password_label)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        isError = mismatch,
                        supportingText = if (mismatch) {
                            { Text("Passwords do not match") }
                        } else null,
                        modifier = Modifier.fillMaxWidth().testTag("epbak_export_pass_confirm_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingEncryptPassphrase = exportPassphrase
                        showEncryptExportDialog = false
                        val ts = SimpleDateFormat("yyyy-MM-dd_HHmm", Locale.US).format(Date())
                        encryptedCreateLauncher.launch("ExpensePro_Backup_$ts.epbak")
                    },
                    enabled = exportPassphrase.length >= EncryptedBackupManager.MIN_PASSPHRASE_LENGTH &&
                        exportPassphrase == exportPassphraseConfirm,
                    modifier = Modifier.testTag("epbak_export_confirm_btn")
                ) {
                    Text(stringResource(R.string.action_save_file))
                }
            },
            dismissButton = {
                TextButton(onClick = { showEncryptExportDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (showDecryptImportDialog && pendingDecryptUri != null) {
        AlertDialog(
            onDismissRequest = {
                if (!isWorkingEncrypted) {
                    showDecryptImportDialog = false
                    pendingDecryptUri = null
                }
            },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(stringResource(R.string.epbak_enter_password_title), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.epbak_enter_password_sub),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = importPassphrase,
                        onValueChange = { importPassphrase = it },
                        label = { Text(stringResource(R.string.epbak_password_label)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth().testTag("epbak_import_pass_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val uri = pendingDecryptUri ?: return@Button
                        val pass = importPassphrase
                        scope.launch {
                            isWorkingEncrypted = true
                            val res = EncryptedBackupManager.readEncryptedBackupFromUri(context, uri, pass)
                            isWorkingEncrypted = false
                            res.onSuccess { bundle ->
                                showDecryptImportDialog = false
                                pendingDecryptUri = null
                                pendingRestoreBundle = bundle
                            }.onFailure { err ->
                                Toast.makeText(
                                    context,
                                    err.message ?: "Wrong password or invalid .epbak file.",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    },
                    enabled = !isWorkingEncrypted && importPassphrase.isNotEmpty(),
                    modifier = Modifier.testTag("epbak_import_decrypt_btn")
                ) {
                    if (isWorkingEncrypted) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    } else {
                        Text(stringResource(R.string.action_decrypt_preview))
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showDecryptImportDialog = false
                        pendingDecryptUri = null
                    },
                    enabled = !isWorkingEncrypted
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (showEditNameDialog) {
        AlertDialog(
            onDismissRequest = { showEditNameDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            title = { Text(stringResource(R.string.dialog_update_name_title), fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = draftName,
                    onValueChange = { draftName = it },
                    label = { Text(stringResource(R.string.dialog_your_name_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (draftName.isNotBlank()) viewModel.updateUserName(draftName)
                        showEditNameDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB))
                ) {
                    Text(stringResource(R.string.action_save), color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditNameDialog = false }) {
                    Text(stringResource(R.string.action_cancel), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        )
    }

    if (showEditUpiDialog) {
        AlertDialog(
            onDismissRequest = { showEditUpiDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            title = { Text(stringResource(R.string.settings_upi_dialog_title), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.settings_upi_dialog_desc),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                    OutlinedTextField(
                        value = draftUpiId,
                        onValueChange = { draftUpiId = it },
                        label = { Text(stringResource(R.string.settings_upi_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cleanUpi = draftUpiId.trim()
                        viewModel.updateMyUpiId(cleanUpi)
                        showEditUpiDialog = false
                        val toastMsg = if (cleanUpi.isNotBlank()) {
                            context.getString(R.string.settings_upi_saved_toast, cleanUpi)
                        } else {
                            context.getString(R.string.settings_upi_cleared_toast)
                        }
                        Toast.makeText(context, toastMsg, Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB))
                ) {
                    Text(stringResource(R.string.action_save), color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditUpiDialog = false }) {
                    Text(stringResource(R.string.action_cancel), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        )
    }

    if (showClearConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showClearConfirmDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            title = { Text(stringResource(R.string.settings_clear_dialog_title), fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.settings_clear_dialog_desc)) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearAllDataToZero()
                        showClearConfirmDialog = false
                        Toast.makeText(context, context.getString(R.string.settings_clear_done_toast), Toast.LENGTH_LONG).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                ) {
                    Text(stringResource(R.string.settings_clear_confirm_btn), color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirmDialog = false }) {
                    Text(stringResource(R.string.action_cancel), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        )
    }

    if (isCurrentUserAdmin && showReloadConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showReloadConfirmDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            title = { Text(stringResource(R.string.settings_reload_dialog_title), fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.settings_reload_dialog_desc)) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.reloadSampleData()
                        showReloadConfirmDialog = false
                        Toast.makeText(context, context.getString(R.string.settings_reload_done_toast), Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB))
                ) {
                    Text(stringResource(R.string.settings_reload_confirm_btn), color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showReloadConfirmDialog = false }) {
                    Text(stringResource(R.string.action_cancel), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        )
    }
}

@Composable
private fun SettingsSectionHeader(
    title: String,
    isFirst: Boolean = false
) {
    Text(
        text = title.uppercase(),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.8.sp,
        modifier = Modifier.padding(
            start = 4.dp,
            end = 4.dp,
            top = if (isFirst) 2.dp else 8.dp
        )
    )
}

@Composable
private fun SettingsGroupCard(
    borderColor: Color = MaterialTheme.colorScheme.outline.copy(alpha = 0.8f),
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth(), content = content)
    }
}

@Composable
private fun SettingsRowDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
        thickness = 0.7.dp,
        modifier = Modifier.padding(start = 62.dp, end = 14.dp)
    )
}

@Composable
private fun SettingsIconBadge(
    icon: ImageVector,
    accent: Color
) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(accent.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(19.dp)
        )
    }
}

@Composable
private fun SettingsCompactRow(
    icon: ImageVector,
    accent: Color,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    titleColor: Color? = null,
    subtitleColor: Color? = null,
    badgeText: String? = null,
    badgeColor: Color = accent,
    trailingIcon: ImageVector = Icons.Default.ChevronRight,
    showChevron: Boolean = true,
    onClick: (() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SettingsIconBadge(icon = icon, accent = accent)
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = title,
                    color = titleColor ?: MaterialTheme.colorScheme.onSurface,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (!badgeText.isNullOrBlank()) {
                    Surface(
                        color = badgeColor.copy(alpha = 0.15f),
                        shape = RoundedCornerShape(5.dp)
                    ) {
                        Text(
                            text = badgeText,
                            color = badgeColor,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }
            }
            Text(
                text = subtitle,
                color = subtitleColor ?: MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (showChevron) {
            Icon(
                imageVector = trailingIcon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun SettingsToggleRow(
    icon: ImageVector,
    accent: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    badgeText: String? = null,
    badgeColor: Color = accent
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SettingsIconBadge(icon = icon, accent = accent)
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = title,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (!badgeText.isNullOrBlank()) {
                    Surface(
                        color = badgeColor.copy(alpha = 0.15f),
                        shape = RoundedCornerShape(5.dp)
                    ) {
                        Text(
                            text = badgeText,
                            color = badgeColor,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }
            }
            Text(
                text = subtitle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}
