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
import com.rahuldevmurari.expensepro.util.AppLanguageManager
import com.rahuldevmurari.expensepro.util.BackupDataBundle
import com.rahuldevmurari.expensepro.util.BackupRestoreManager
import com.rahuldevmurari.expensepro.util.StartupSafety
import kotlinx.coroutines.launch

private const val ADMIN_BACKUP_EMAIL = "rdevmurari7@gmail.com"

// 9. More & Settings Screen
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
    val currentUserProfile by viewModel.currentUserProfile.collectAsState()
    val allPaymentsForAdmin by viewModel.allPaymentRequestsForAdmin.collectAsState()
    val isCurrentUserAdmin = viewModel.isCurrentUserAdmin()
    var showEditNameDialog by remember { mutableStateOf(false) }
    var draftName by remember(userName) { mutableStateOf(userName) }
    var showEditUpiDialog by remember { mutableStateOf(false) }
    var draftUpiId by remember(myUpiId) { mutableStateOf(myUpiId) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        stringResource(R.string.settings_title),
                        color = MaterialTheme.colorScheme.onBackground,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Surface(
                        color = Color(0xFF10B981).copy(alpha = 0.18f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "v${BuildConfig.VERSION_NAME}",
                            color = Color(0xFF10B981),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                Text(
                    stringResource(R.string.settings_subtitle),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val user = AuthManager.currentUser
                val context = LocalContext.current
                val activity = remember(context) { AppLanguageManager.findActivity(context) }
                val scope = rememberCoroutineScope()
                val credentialManager = remember {
                    try {
                        CredentialManager.create(context)
                    } catch (t: Throwable) {
                        StartupSafety.recordException("MoreScreen", "CredentialManager.create failed", t)
                        null
                    }
                }
                var showClearConfirmDialog by remember { mutableStateOf(false) }
                var showReloadConfirmDialog by remember { mutableStateOf(false) }

                // ================================================================
                // SECTION 1: PROFILE & ACCESS
                // ================================================================
                SettingsSectionHeader(
                    title = stringResource(R.string.settings_section_profile_access),
                    isFirst = true
                )

                // 1. User Profile Card (Google Account Cloud Sync)
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            draftName = userName
                            showEditNameDialog = true
                        }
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
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (user != null) Color(0xFF2563EB).copy(alpha = 0.2f)
                                        else MaterialTheme.colorScheme.surfaceVariant
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (user != null) Icons.Default.CloudDone else Icons.Default.Person,
                                    contentDescription = null,
                                    tint = if (user != null) Color(0xFF2563EB) else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Column {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        userName,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = "Edit Name",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                Text(
                                    if (user != null) (user.email ?: stringResource(R.string.settings_cloud_sync_active))
                                    else stringResource(R.string.settings_tap_edit_name_sub),
                                    color = if (user != null) Color(0xFF10B981) else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp
                                )
                            }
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
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    stringResource(R.string.settings_sign_out),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }

                // 2. Udhaar / Hisab-Kitab & Split Bill Card
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.navigateTo("udhaar") }
                        .testTag("settings_udhaar_top_card")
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
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF10B981).copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Handshake, contentDescription = null, tint = Color(0xFF10B981))
                            }
                            Column {
                                Text(
                                    stringResource(R.string.settings_udhaar_title),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    stringResource(R.string.settings_udhaar_sub),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp
                                )
                            }
                        }
                        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color(0xFF10B981))
                    }
                }

                // 3. My Plan & Upgrade Card
                val activePlanCode = currentUserProfile?.effectivePlan() ?: AdminConfig.PLAN_FREE
                val planBadgeColor = when (activePlanCode) {
                    AdminConfig.PLAN_GOLD -> Color(0xFFD97706)
                    AdminConfig.PLAN_SILVER -> Color(0xFF2563EB)
                    else -> Color(0xFF64748B)
                }
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, planBadgeColor.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.openUpgradePlanSheet("upgrade") }
                        .testTag("settings_my_plan_card")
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
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(planBadgeColor.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.WorkspacePremium, contentDescription = null, tint = planBadgeColor)
                            }
                            Column {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.settings_my_plan_title),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Surface(
                                        color = planBadgeColor.copy(alpha = 0.16f),
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = if (isCurrentUserAdmin) "ADMIN" else activePlanCode,
                                            color = planBadgeColor,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = stringResource(R.string.settings_my_plan_sub),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp
                                )
                            }
                        }
                        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = planBadgeColor)
                    }
                }

                // 4. Admin Desk Card (STRICTLY Admin-Only: rdevmurari7@gmail.com)
                if (isCurrentUserAdmin) {
                    val pendingReqCount = allPaymentsForAdmin.count { it.status.equals("PENDING", ignoreCase = true) }
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.2.dp, Color(0xFF7C3AED).copy(alpha = 0.6f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.navigateTo("admin_desk") }
                            .testTag("settings_admin_desk_card")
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
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF7C3AED).copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = Color(0xFF7C3AED))
                                }
                                Column {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.admin_desk_title),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        if (pendingReqCount > 0) {
                                            Surface(
                                                color = Color(0xFFEF4444).copy(alpha = 0.16f),
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Text(
                                                    text = "$pendingReqCount Pending",
                                                    color = Color(0xFFEF4444),
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = stringResource(R.string.admin_desk_subtitle),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color(0xFF7C3AED))
                        }
                    }
                }

                // 5. Smart Folder Shortcut Card (Single Unified Entry)
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFF0EA5E9).copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.navigateTo("smart_folder") }
                        .testTag("settings_smart_folder_card")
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
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF0EA5E9).copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.FolderSpecial, contentDescription = null, tint = Color(0xFF0EA5E9))
                            }
                            Column {
                                Text(
                                    text = stringResource(R.string.home_smart_folder),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = stringResource(R.string.sf_dedicated_folders_subtitle),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp
                                )
                            }
                        }
                        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color(0xFF0EA5E9))
                    }
                }

                // ================================================================
                // SECTION 2: TOOLS & REPORTS
                // ================================================================
                SettingsSectionHeader(
                    title = stringResource(R.string.settings_section_tools_reports)
                )

                // 6. Savings Goals / Gullak Card
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.navigateTo("goals") }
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
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFF59E0B).copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Savings, contentDescription = null, tint = Color(0xFFF59E0B))
                            }
                            Column {
                                Text(
                                    stringResource(R.string.settings_goals_title),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    stringResource(R.string.settings_goals_sub),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp
                                )
                            }
                        }
                        Icon(
                            Icons.Default.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // 7. Auto-Recurring Entries Card
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.navigateTo("recurring") }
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
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF0EA5E9).copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Autorenew, contentDescription = "Auto Recurring", tint = Color(0xFF0EA5E9))
                            }
                            Column {
                                Text(
                                    stringResource(R.string.settings_recurring),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    stringResource(R.string.settings_recurring_sub, recurringEntries.count { it.isActive }),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp
                                )
                            }
                        }
                        Icon(
                            Icons.Default.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // 8. EMI / SIP / GST Calculator Card
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.navigateTo("calculator") }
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
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFA855F7).copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Calculate, contentDescription = null, tint = Color(0xFFA855F7))
                            }
                            Column {
                                Text(
                                    stringResource(R.string.settings_calculator_title),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    stringResource(R.string.settings_calculator_sub),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp
                                )
                            }
                        }
                        Icon(
                            Icons.Default.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // 9. PDF Monthly Passbook & WhatsApp Share Card
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFF2563EB).copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.openPdfDialog() }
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
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF2563EB).copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = Color(0xFF2563EB))
                            }
                            Column {
                                Text(
                                    stringResource(R.string.settings_pdf_passbook),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    stringResource(R.string.settings_pdf_passbook_sub),
                                    color = Color(0xFF2563EB),
                                    fontSize = 11.sp
                                )
                            }
                        }
                        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color(0xFF2563EB))
                    }
                }

                // 10. Export to Excel (.CSV) Card
                val excelCardBg = if (isDarkTheme) Color(0xFF064E3B).copy(alpha = 0.25f) else Color(0xFFECFDF5)
                val excelCardText = if (isDarkTheme) Color.White else Color(0xFF065F46)
                val excelCardSub = if (isDarkTheme) Color(0xFF34D399) else Color(0xFF059669)
                Surface(
                    color = excelCardBg,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFF059669).copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.openExportDialog() }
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
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF10B981).copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.TableChart, contentDescription = null, tint = excelCardSub)
                            }
                            Column {
                                Text(
                                    stringResource(R.string.settings_export_excel),
                                    color = excelCardText,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    stringResource(R.string.settings_export_excel_sub),
                                    color = excelCardSub,
                                    fontSize = 11.sp
                                )
                            }
                        }
                        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = excelCardSub)
                    }
                }

                // ================================================================
                // SECTION 3: PREFERENCES & SECURITY
                // ================================================================
                SettingsSectionHeader(
                    title = stringResource(R.string.settings_section_preferences_security)
                )

                // 11. App Language Selector Card (English / हिंदी / ગુજરાતી)
                val savedLanguage = remember { AppLanguageManager.getSavedLanguage(context) }
                val currentLanguage by AppLanguageManager.currentLanguage.collectAsState()
                val activeLanguage = if (currentLanguage.isNotBlank()) currentLanguage else savedLanguage

                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFF6366F1).copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("app_language_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF6366F1).copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Translate,
                                    contentDescription = stringResource(R.string.settings_app_language),
                                    tint = Color(0xFF6366F1)
                                )
                            }
                            Column {
                                Text(
                                    text = stringResource(R.string.settings_app_language),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = stringResource(R.string.settings_app_language_sub),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AppLanguageManager.supportedLanguages.forEach { option ->
                                val isSelected = activeLanguage == option.code
                                Surface(
                                    color = if (isSelected) Color(0xFF6366F1) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        if (isSelected) Color(0xFF6366F1) else MaterialTheme.colorScheme.outline
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 44.dp)
                                        .testTag("language_option_${option.code}")
                                        .clickable {
                                            AppLanguageManager.setLanguage(context, option.code, activity)
                                        }
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
                                    ) {
                                        Text(
                                            text = option.nativeLabel,
                                            color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                                            fontSize = 13.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 12. My UPI ID (For Udhaar Dynamic QR) Card
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFF2563EB).copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            draftUpiId = myUpiId
                            showEditUpiDialog = true
                        }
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
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF2563EB).copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.QrCode2, contentDescription = "My UPI ID", tint = Color(0xFF2563EB))
                            }
                            Column {
                                Text(
                                    stringResource(R.string.settings_upi_id),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (myUpiId.isNotBlank()) myUpiId else stringResource(R.string.settings_upi_not_set),
                                    color = if (myUpiId.isNotBlank()) Color(0xFF10B981) else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Icon(
                            Icons.Default.Edit,
                            contentDescription = "Edit UPI ID",
                            tint = Color(0xFF2563EB),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // 13. Notifications & Alerts Settings Card
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.navigateTo("notif_settings") }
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
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFF59E0B).copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.NotificationsActive,
                                    contentDescription = "Notifications",
                                    tint = Color(0xFFF59E0B)
                                )
                            }
                            Column {
                                Text(
                                    stringResource(R.string.settings_notifications),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    stringResource(R.string.settings_notifications_sub),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp
                                )
                            }
                        }
                        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color(0xFFF59E0B))
                    }
                }

                // 14. Dark / Light Theme Toggle Card
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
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
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFF59E0B).copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isDarkTheme) Icons.Default.DarkMode else Icons.Default.LightMode,
                                    contentDescription = null,
                                    tint = Color(0xFFF59E0B)
                                )
                            }
                            Column {
                                Text(
                                    if (isDarkTheme) stringResource(R.string.settings_dark_theme)
                                    else stringResource(R.string.settings_light_theme),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    stringResource(R.string.settings_theme_sub),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp
                                )
                            }
                        }

                        Switch(
                            checked = isDarkTheme,
                            onCheckedChange = { viewModel.toggleTheme() }
                        )
                    }
                }

                // 15. Biometric App Lock Card (Fingerprint / Face ID)
                var isBiometricEnabled by remember { mutableStateOf(BiometricAuthManager.isBiometricLockEnabled(context)) }
                val biometricStatus = remember { BiometricAuthManager.getBiometricStatus(context) }
                val fragmentActivity = remember(context) { AppLanguageManager.findActivity(context) as? FragmentActivity }

                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(
                        1.dp,
                        if (isBiometricEnabled) Color(0xFF6366F1) else MaterialTheme.colorScheme.outline
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF6366F1).copy(alpha = 0.18f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Fingerprint,
                                        contentDescription = stringResource(R.string.settings_biometric_lock),
                                        tint = Color(0xFF6366F1)
                                    )
                                }
                                Column {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = stringResource(R.string.settings_biometric_lock),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        if (isBiometricEnabled) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Surface(
                                                color = Color(0xFF10B981).copy(alpha = 0.15f),
                                                shape = RoundedCornerShape(4.dp)
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.settings_biometric_active_badge),
                                                    color = Color(0xFF10B981),
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = if (isBiometricEnabled) stringResource(R.string.settings_biometric_enabled_sub)
                                        else stringResource(R.string.settings_biometric_disabled_sub),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 11.sp
                                    )
                                }
                            }

                            Switch(
                                checked = isBiometricEnabled,
                                onCheckedChange = { targetState ->
                                    if (fragmentActivity == null) {
                                        isBiometricEnabled = targetState
                                        BiometricAuthManager.setBiometricLockEnabled(context, targetState)
                                        return@Switch
                                    }

                                    if (targetState) {
                                        BiometricAuthManager.authenticate(
                                            activity = fragmentActivity,
                                            title = "Enable Biometric Security",
                                            subtitle = "Verify your fingerprint or face to lock Expense Tracker",
                                            onSuccess = {
                                                isBiometricEnabled = true
                                                BiometricAuthManager.setBiometricLockEnabled(context, true)
                                                Toast.makeText(
                                                    context,
                                                    "Biometric Lock Enabled Successfully!",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            },
                                            onError = { err ->
                                                Toast.makeText(
                                                    context,
                                                    "Security Verification Failed: $err",
                                                    Toast.LENGTH_SHORT
                                                ).show()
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
                        }

                        if (biometricStatus == BiometricStatus.NOT_ENROLLED) {
                            Text(
                                text = stringResource(R.string.settings_biometric_pin_note),
                                color = Color(0xFFD97706),
                                fontSize = 10.sp
                            )
                        }
                    }
                }

                // ================================================================
                // SECTION 4: CLOUD, UPDATES & SUPPORT
                // ================================================================
                SettingsSectionHeader(
                    title = stringResource(R.string.settings_section_cloud_updates_support)
                )

                // 16. Synced to Cloud / Offline Persistence Status Card
                val isSyncingNow by viewModel.isSyncingNow.collectAsState()
                val isSyncingPending = isNetworkAvailable && (isSyncingNow || pendingSyncCount > 0)
                val cloudAccent = when {
                    !isNetworkAvailable -> Color(0xFFF59E0B)
                    isSyncingPending -> Color(0xFF2563EB)
                    else -> Color(0xFF10B981)
                }
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, cloudAccent.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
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
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(cloudAccent.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = when {
                                        !isNetworkAvailable -> Icons.Default.CloudOff
                                        isSyncingPending -> Icons.Default.Sync
                                        else -> Icons.Default.CloudDone
                                    },
                                    contentDescription = null,
                                    tint = cloudAccent
                                )
                            }
                            Column {
                                Text(
                                    text = when {
                                        !isNetworkAvailable -> stringResource(R.string.settings_sync_offline_title)
                                        isSyncingPending -> stringResource(R.string.sync_syncing_title)
                                        else -> stringResource(R.string.sync_synced_title)
                                    },
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = when {
                                        !isNetworkAvailable -> if (pendingSyncCount > 0) stringResource(
                                            R.string.settings_sync_offline_queued_sub,
                                            pendingSyncCount
                                        ) else stringResource(R.string.settings_sync_offline_saved_sub)
                                        isSyncingPending -> stringResource(R.string.sync_uploading_sub, pendingSyncCount)
                                        else -> stringResource(R.string.settings_sync_cache_active_sub, lastSyncTime)
                                    },
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp
                                )
                            }
                        }
                        Text(
                            text = when {
                                !isNetworkAvailable -> stringResource(R.string.settings_badge_offline)
                                isSyncingPending -> stringResource(R.string.settings_badge_syncing)
                                else -> stringResource(R.string.settings_badge_synced)
                            },
                            color = cloudAccent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // 17. Admin-Only Local Backup & Restore (JSON) Card
                val isBackupAdmin = user?.email
                    ?.trim()
                    ?.equals(ADMIN_BACKUP_EMAIL, ignoreCase = true) == true

                if (isBackupAdmin) {
                    var isExportingBackup by remember { mutableStateOf(false) }
                    var isRestoringBackup by remember { mutableStateOf(false) }
                    var lastBackupSavedPath by remember { mutableStateOf<String?>(null) }
                    var pendingRestoreBundle by remember { mutableStateOf<BackupDataBundle?>(null) }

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

                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, Color(0xFF0EA5E9).copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("backup_restore_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF0EA5E9).copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Backup,
                                        contentDescription = stringResource(R.string.settings_backup_restore),
                                        tint = Color(0xFF0EA5E9)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.settings_backup_restore),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = stringResource(R.string.settings_backup_restore_sub),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 11.sp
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
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 44.dp)
                                        .testTag("export_json_backup_button")
                                ) {
                                    if (isExportingBackup) {
                                        CircularProgressIndicator(
                                            color = Color.White,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.CloudDownload,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = stringResource(R.string.settings_export_backup),
                                            color = Color.White,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                OutlinedButton(
                                    onClick = {
                                        restoreFileLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                    },
                                    enabled = !isExportingBackup && !isRestoringBackup,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, Color(0xFF0EA5E9)),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 44.dp)
                                        .testTag("restore_json_backup_button")
                                ) {
                                    if (isRestoringBackup) {
                                        CircularProgressIndicator(
                                            color = Color(0xFF0EA5E9),
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.Restore,
                                            contentDescription = null,
                                            tint = Color(0xFF0EA5E9),
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = stringResource(R.string.settings_restore_backup),
                                            color = Color(0xFF0EA5E9),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            if (!lastBackupSavedPath.isNullOrBlank()) {
                                Surface(
                                    color = Color(0xFF10B981).copy(alpha = 0.12f),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            tint = Color(0xFF10B981),
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "Saved: $lastBackupSavedPath",
                                            color = Color(0xFF10B981),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Restore Mode Confirmation Dialog (Merge vs Replace)
                    pendingRestoreBundle?.let { bundle ->
                        AlertDialog(
                            onDismissRequest = { if (!isRestoringBackup) pendingRestoreBundle = null },
                            containerColor = MaterialTheme.colorScheme.surface,
                            titleContentColor = MaterialTheme.colorScheme.onSurface,
                            title = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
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
                                        Column(
                                            modifier = Modifier.padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Text(
                                                "• Transactions: ${bundle.transactions.size}",
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                "• Udhaar Entries: ${bundle.udhaarEntries.size}",
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                "• Goals: ${bundle.savingsGoals.size} • Templates: ${bundle.quickTemplates.size}",
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                "• Fuel Logs: ${bundle.fuelLogs.size} • Budgets: ${bundle.budgets.size}",
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                "• Recurring: ${bundle.recurringEntries.size} • Bills/Loans/Subs: ${bundle.upcomingPayments.size + bundle.loans.size + bundle.subscriptions.size}",
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                "• Smart Folders: Inv ${bundle.investments.size} • Warranty ${bundle.warrantyItems.size} • CC ${bundle.creditCardBills.size} • Vehicle ${bundle.vehicleDocs.size}",
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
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
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 44.dp)
                                            .testTag("restore_merge_button")
                                    ) {
                                        Text(
                                            text = stringResource(R.string.settings_restore_merge),
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp
                                        )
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
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 44.dp)
                                            .testTag("restore_replace_button")
                                    ) {
                                        Text(
                                            text = stringResource(R.string.settings_restore_replace),
                                            color = Color(0xFFEF4444),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp
                                        )
                                    }
                                }
                            },
                            confirmButton = {},
                            dismissButton = {
                                TextButton(
                                    onClick = { pendingRestoreBundle = null },
                                    enabled = !isRestoringBackup
                                ) {
                                    Text(
                                        stringResource(R.string.action_cancel),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        )
                    }
                }

                // 18. App Update Checker Card (GitHub Releases Auto-Updater)
                val isCheckingUpdate by viewModel.isCheckingUpdate.collectAsState()
                val latestReleaseInfo by viewModel.latestReleaseInfo.collectAsState()
                val updateStatusMessage by viewModel.updateCheckStatusMessage.collectAsState()
                val isUpdateAvailable = latestReleaseInfo?.isUpdateAvailable == true
                val isCheckedUpToDate = latestReleaseInfo != null && !isUpdateAvailable
                val updateAccentColor = if (isUpdateAvailable) Color(0xFF2563EB) else Color(0xFF10B981)
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, updateAccentColor.copy(alpha = 0.55f)),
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
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(updateAccentColor.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isCheckedUpToDate) Icons.Default.CheckCircle else Icons.Default.SystemUpdate,
                                        contentDescription = stringResource(R.string.settings_check_update),
                                        tint = updateAccentColor
                                    )
                                }
                                Column {
                                    Text(
                                        text = when {
                                            isUpdateAvailable -> stringResource(R.string.settings_update_available)
                                            isCheckedUpToDate -> stringResource(R.string.settings_already_updated)
                                            else -> stringResource(R.string.settings_check_update)
                                        },
                                        color = if (isCheckedUpToDate) Color(0xFF10B981) else MaterialTheme.colorScheme.onSurface,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = when {
                                            isCheckingUpdate -> stringResource(R.string.settings_update_checking)
                                            isUpdateAvailable -> stringResource(
                                                R.string.settings_update_available_sub,
                                                BuildConfig.VERSION_NAME,
                                                latestReleaseInfo?.cleanVersion ?: ""
                                            )
                                            isCheckedUpToDate -> stringResource(
                                                R.string.settings_update_current_sub,
                                                BuildConfig.VERSION_NAME,
                                                BuildConfig.VERSION_CODE
                                            )
                                            !updateStatusMessage.isNullOrBlank() -> updateStatusMessage!!
                                            else -> stringResource(
                                                R.string.settings_update_current_sub,
                                                BuildConfig.VERSION_NAME,
                                                BuildConfig.VERSION_CODE
                                            )
                                        },
                                        color = if (isUpdateAvailable) Color(0xFF2563EB) else MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                            if (isCheckingUpdate) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = updateAccentColor
                                )
                            } else {
                                Icon(Icons.Default.Refresh, contentDescription = "Check Update", tint = updateAccentColor)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (isUpdateAvailable) {
                                Button(
                                    onClick = { viewModel.openInstallApkDialog() },
                                    enabled = !isCheckingUpdate,
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 44.dp)
                                        .testTag("more_check_update_button")
                                ) {
                                    Text(
                                        text = stringResource(R.string.action_download_install),
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            } else {
                                OutlinedButton(
                                    onClick = {
                                        viewModel.checkForAppUpdate(isManual = true) { msg ->
                                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                        }
                                    },
                                    enabled = !isCheckingUpdate,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.65f)),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 44.dp)
                                        .testTag("more_check_update_button")
                                ) {
                                    Text(
                                        text = if (isCheckedUpToDate) stringResource(R.string.action_check_again)
                                        else stringResource(R.string.action_check_now),
                                        color = Color(0xFF10B981),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }

                // 19. Install & Share App APK Card
                val apkCardBg = if (isDarkTheme) Color(0xFF1E3A8A).copy(alpha = 0.28f) else Color(0xFFEFF6FF)
                val apkCardText = if (isDarkTheme) Color.White else Color(0xFF1E40AF)
                val apkCardSub = if (isDarkTheme) Color(0xFF60A5FA) else Color(0xFF2563EB)
                Surface(
                    color = apkCardBg,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFF3B82F6).copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.openInstallApkDialog() }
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
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF3B82F6).copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.PhoneAndroid, contentDescription = null, tint = apkCardSub)
                            }
                            Column {
                                Text(
                                    stringResource(R.string.settings_install_apk),
                                    color = apkCardText,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    stringResource(R.string.settings_install_apk_sub),
                                    color = apkCardSub,
                                    fontSize = 11.sp
                                )
                            }
                        }
                        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = apkCardSub)
                    }
                }

                // 20. Help & Support Card
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.navigateTo("help") }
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
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF10B981).copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SupportAgent,
                                    contentDescription = null,
                                    tint = Color(0xFF10B981)
                                )
                            }
                            Column {
                                Text(
                                    text = stringResource(R.string.settings_help_support),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = stringResource(R.string.settings_help_sub),
                                    color = Color(0xFF10B981),
                                    fontSize = 11.sp
                                )
                            }
                        }
                        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color(0xFF10B981))
                    }
                }

                // 21. Clear All Data to Zero Card
                val clearText = if (isDarkTheme) Color.White else Color(0xFFDC2626)
                val clearSub = if (isDarkTheme) Color(0xFFFCA5A5) else Color(0xFFB91C1C)
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showClearConfirmDialog = true }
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
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFEF4444).copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.DeleteSweep, contentDescription = null, tint = Color(0xFFEF4444))
                            }
                            Column {
                                Text(
                                    stringResource(R.string.settings_clear_data),
                                    color = clearText,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    stringResource(R.string.settings_clear_data_sub),
                                    color = clearSub,
                                    fontSize = 11.sp
                                )
                            }
                        }
                        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color(0xFFEF4444))
                    }
                }

                // 22. Reload Sample Demo Data (STRICTLY Admin-Only: rdevmurari7@gmail.com)
                if (isCurrentUserAdmin) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showReloadConfirmDialog = true }
                            .testTag("settings_reload_sample_admin_card")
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
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF3B82F6).copy(alpha = 0.15f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, tint = Color(0xFF3B82F6))
                                }
                                Column {
                                    Text(
                                        stringResource(R.string.settings_reload_sample),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        stringResource(R.string.settings_reload_sample_sub),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                            Icon(
                                Icons.Default.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // 23. 1-Tap Share to ExpensePro Tip Card (Zero Restricted Permissions)
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFF2563EB).copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("share_to_expensepro_info_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF2563EB).copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = stringResource(R.string.settings_share_upi_title),
                                tint = Color(0xFF2563EB)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_share_upi_title),
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.settings_share_upi_sub),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp
                            )
                        }
                    }
                }

                // 24. App Info Footer Card
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    stringResource(R.string.app_name),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    color = Color(0xFF2563EB).copy(alpha = 0.15f),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = "v${BuildConfig.VERSION_NAME}",
                                        color = Color(0xFF2563EB),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                stringResource(R.string.settings_app_footer_sub),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp
                            )
                        }
                    }
                }

                // ================================================================
                // DIALOGS
                // ================================================================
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
                                    if (draftName.isNotBlank()) {
                                        viewModel.updateUserName(draftName)
                                    }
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
                        title = {
                            Text(stringResource(R.string.settings_clear_dialog_title), fontWeight = FontWeight.Bold)
                        },
                        text = {
                            Text(stringResource(R.string.settings_clear_dialog_desc))
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    viewModel.clearAllDataToZero()
                                    showClearConfirmDialog = false
                                    Toast.makeText(
                                        context,
                                        context.getString(R.string.settings_clear_done_toast),
                                        Toast.LENGTH_LONG
                                    ).show()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                            ) {
                                Text(
                                    stringResource(R.string.settings_clear_confirm_btn),
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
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
                        title = {
                            Text(stringResource(R.string.settings_reload_dialog_title), fontWeight = FontWeight.Bold)
                        },
                        text = {
                            Text(stringResource(R.string.settings_reload_dialog_desc))
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    viewModel.reloadSampleData()
                                    showReloadConfirmDialog = false
                                    Toast.makeText(
                                        context,
                                        context.getString(R.string.settings_reload_done_toast),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB))
                            ) {
                                Text(
                                    stringResource(R.string.settings_reload_confirm_btn),
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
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
        }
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
            top = if (isFirst) 2.dp else 10.dp
        )
    )
}
