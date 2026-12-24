package com.rahuldevmurari.expensepro

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rahuldevmurari.expensepro.auth.AuthManager
import com.rahuldevmurari.expensepro.security.BiometricAuthManager
import com.rahuldevmurari.expensepro.ui.components.*
import com.rahuldevmurari.expensepro.ui.screens.*
import com.rahuldevmurari.expensepro.ui.theme.MyApplicationTheme
import com.rahuldevmurari.expensepro.ui.viewmodel.ExpenseViewModel
import com.rahuldevmurari.expensepro.ui.viewmodel.ExpenseViewModelFactory
import com.rahuldevmurari.expensepro.util.ApkInstallerUtil
import com.rahuldevmurari.expensepro.util.AppLanguageManager
import com.rahuldevmurari.expensepro.util.ExpenseWorkScheduler
import com.rahuldevmurari.expensepro.util.NotificationHelper
import com.rahuldevmurari.expensepro.util.StartupSafety
import com.rahuldevmurari.expensepro.widget.ExpenseWidgetProvider
import com.google.firebase.auth.FirebaseAuth
import java.text.SimpleDateFormat
import java.util.Locale

class MainActivity : FragmentActivity() {
    private val openAddTxTrigger = mutableStateOf(false)
    private val openAddTxQuickType = mutableStateOf<String?>(null)
    private val openAddTxQuickAmount = mutableStateOf<Double?>(null)
    private val openAddTxQuickNote = mutableStateOf<String?>(null)
    private val openAddTxTemplateId = mutableStateOf<String?>(null)
    private val pendingRouteFromIntent = mutableStateOf<String?>(null)
    private val pendingWarrantyIdFromIntent = mutableStateOf<String?>(null)
    private val pendingInviteIdFromIntent = mutableStateOf<String?>(null)
    private val pendingInviteCodeFromIntent = mutableStateOf<String?>(null)
    private val sharedPaymentTextFromIntent = mutableStateOf<String?>(null)

    override fun attachBaseContext(newBase: Context) {
        val wrapped = try {
            AppLanguageManager.wrapContext(newBase)
        } catch (t: Throwable) {
            StartupSafety.recordException("MainActivity", "Failed to wrap base context locale", t)
            newBase
        }
        super.attachBaseContext(wrapped)
    }

    private fun processLaunchIntent(intent: Intent?) {
        if (intent == null) return
        try {
            if (intent.getBooleanExtra(ExpenseWidgetProvider.EXTRA_OPEN_ADD_TX, false)) {
                openAddTxTrigger.value = true
                openAddTxQuickType.value = intent.getStringExtra(ExpenseWidgetProvider.EXTRA_OPEN_QUICK_TYPE)
                openAddTxTemplateId.value = intent.getStringExtra(ExpenseWidgetProvider.EXTRA_APPLY_TEMPLATE_ID)
                val qAmt = intent.getDoubleExtra(ExpenseWidgetProvider.EXTRA_QUICK_AMOUNT, 0.0)
                openAddTxQuickAmount.value = if (qAmt > 0.0) qAmt else null
                openAddTxQuickNote.value = intent.getStringExtra(ExpenseWidgetProvider.EXTRA_QUICK_NOTE)
                intent.removeExtra(ExpenseWidgetProvider.EXTRA_OPEN_ADD_TX)
                intent.removeExtra(ExpenseWidgetProvider.EXTRA_OPEN_QUICK_TYPE)
                intent.removeExtra(ExpenseWidgetProvider.EXTRA_APPLY_TEMPLATE_ID)
                intent.removeExtra(ExpenseWidgetProvider.EXTRA_QUICK_AMOUNT)
                intent.removeExtra(ExpenseWidgetProvider.EXTRA_QUICK_NOTE)
            }
            val targetRoute = intent.getStringExtra(NotificationHelper.EXTRA_OPEN_SCREEN)
            if (!targetRoute.isNullOrBlank()) {
                pendingRouteFromIntent.value = targetRoute
                intent.removeExtra(NotificationHelper.EXTRA_OPEN_SCREEN)
            }
            val targetWarrantyId = intent.getStringExtra(NotificationHelper.EXTRA_WARRANTY_ID)
            if (!targetWarrantyId.isNullOrBlank()) {
                pendingWarrantyIdFromIntent.value = targetWarrantyId
                intent.removeExtra(NotificationHelper.EXTRA_WARRANTY_ID)
            }
            val targetInviteId = intent.getStringExtra(NotificationHelper.EXTRA_INVITE_ID)
            if (!targetInviteId.isNullOrBlank()) {
                pendingInviteIdFromIntent.value = targetInviteId
                intent.removeExtra(NotificationHelper.EXTRA_INVITE_ID)
            }
            val targetInviteCode = intent.getStringExtra(NotificationHelper.EXTRA_INVITE_CODE)
            if (!targetInviteCode.isNullOrBlank()) {
                pendingInviteCodeFromIntent.value = targetInviteCode.trim().uppercase(Locale.US)
                intent.removeExtra(NotificationHelper.EXTRA_INVITE_CODE)
            }
            if (intent.action == Intent.ACTION_VIEW) {
                val data = intent.data
                if (data != null &&
                    data.scheme.equals("expensepro", ignoreCase = true) &&
                    data.host.equals("join", ignoreCase = true)
                ) {
                    val codeParam = data.getQueryParameter("code")?.trim()?.uppercase(Locale.US)
                    if (!codeParam.isNullOrBlank()) {
                        pendingInviteCodeFromIntent.value = codeParam
                        pendingRouteFromIntent.value = "partner"
                    }
                    intent.data = null
                }
            }
            if (intent.action == Intent.ACTION_SEND && intent.type?.startsWith("text/") == true) {
                val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
                    ?: intent.getStringExtra(Intent.EXTRA_SUBJECT)
                if (!sharedText.isNullOrBlank()) {
                    sharedPaymentTextFromIntent.value = sharedText
                    intent.removeExtra(Intent.EXTRA_TEXT)
                    intent.removeExtra(Intent.EXTRA_SUBJECT)
                }
            }
        } catch (t: Throwable) {
            StartupSafety.recordException("MainActivity", "Failed to process launch intent extras", t)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        try {
            setIntent(intent)
            processLaunchIntent(intent)
        } catch (t: Throwable) {
            StartupSafety.recordException("MainActivity", "Failed handling onNewIntent", t)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppLanguageManager.ensureActivityLocale(this)

        try {
            enableEdgeToEdge()
        } catch (t: Throwable) {
            StartupSafety.recordException("MainActivity", "enableEdgeToEdge failed on startup", t)
        }

        val appCtx = applicationContext ?: this
        try {
            StartupSafety.ensureFirebaseInitialized(appCtx)
        } catch (t: Throwable) {
            StartupSafety.recordException("MainActivity", "Firebase startup check failed", t)
        }

        processLaunchIntent(intent)

        try {
            NotificationHelper.ensureChannels(appCtx)
        } catch (t: Throwable) {
            StartupSafety.recordException("MainActivity", "Notification channel creation failed", t)
        }

        try {
            ApkInstallerUtil.recordInstalledVersionAndClearUpdateAlerts(appCtx)
        } catch (t: Throwable) {
            StartupSafety.recordException("MainActivity", "Startup update alert cleanup failed", t)
        }

        try {
            ExpenseWorkScheduler.scheduleAll(appCtx)
        } catch (t: Throwable) {
            StartupSafety.recordException("MainActivity", "WorkManager scheduling failed on startup", t)
        }

        try {
            com.rahuldevmurari.expensepro.util.TrashPurgeWorker.scheduleDaily(appCtx)
        } catch (t: Throwable) {
            StartupSafety.recordException("MainActivity", "TrashPurgeWorker scheduling failed on startup", t)
        }

        setContent {
            val context = LocalContext.current
            var currentUser by remember {
                mutableStateOf(AuthManager.getCurrentUserSafely(context))
            }

            val isBiometricLockConfigured = remember {
                StartupSafety.runSafely("MainActivity", "read biometric lock setting", false) {
                    BiometricAuthManager.isBiometricLockEnabled(context)
                }
            }
            var isAppUnlocked by rememberSaveable { mutableStateOf(!isBiometricLockConfigured) }

            DisposableEffect(Unit) {
                val firebaseAuth = AuthManager.getAuthOrNull(context)
                val listener = FirebaseAuth.AuthStateListener { auth ->
                    try {
                        val user = auth.currentUser
                        currentUser = user
                        StartupSafety.setUserIdentifierSafely(user?.uid)
                    } catch (t: Throwable) {
                        StartupSafety.recordException("MainActivity", "Error in AuthStateListener callback", t)
                    }
                }
                try {
                    firebaseAuth?.addAuthStateListener(listener)
                } catch (t: Throwable) {
                    StartupSafety.recordException("MainActivity", "Failed to add AuthStateListener", t)
                }
                onDispose {
                    try {
                        firebaseAuth?.removeAuthStateListener(listener)
                    } catch (t: Throwable) {
                        StartupSafety.recordException("MainActivity", "Failed to remove AuthStateListener", t)
                    }
                }
            }

            // Silent Auto-Sign-In on App Startup
            LaunchedEffect(Unit) {
                try {
                    val credentialManager = try {
                        CredentialManager.create(context)
                    } catch (t: Throwable) {
                        StartupSafety.recordException("MainActivity", "CredentialManager.create failed on startup", t)
                        null
                    }
                    AuthManager.attemptAutoSignIn(
                        context = context,
                        credentialManager = credentialManager,
                        onAuthSuccess = {
                            currentUser = AuthManager.getCurrentUserSafely(context)
                        },
                        onUnauthenticated = {},
                        scope = this
                    )
                } catch (t: Throwable) {
                    StartupSafety.recordException("MainActivity", "Silent auto-sign-in failed on startup", t)
                }
            }

            val signedInUser = currentUser

            if (!isAppUnlocked) {
                MyApplicationTheme(darkTheme = true) {
                    BiometricLockScreen(
                        onUnlockSuccess = {
                            isAppUnlocked = true
                        }
                    )
                }
            } else if (signedInUser == null) {
                MyApplicationTheme(darkTheme = true) {
                    AuthScreen(
                        onAuthSuccess = {
                            currentUser = AuthManager.getCurrentUserSafely(context)
                        }
                    )
                }
            } else {
                key(signedInUser.uid) {
                    val viewModel: ExpenseViewModel = viewModel(
                        key = signedInUser.uid,
                        factory = ExpenseViewModelFactory(appContext = context.applicationContext ?: context)
                    )
                    val isDarkTheme by viewModel.isDarkTheme.collectAsState()
                    val recentsPrivacyBlurEnabled by viewModel.recentsPrivacyBlurEnabled.collectAsState()

                    LaunchedEffect(recentsPrivacyBlurEnabled) {
                        try {
                            if (recentsPrivacyBlurEnabled) {
                                window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
                            } else {
                                window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
                            }
                        } catch (t: Throwable) {
                            StartupSafety.recordException("MainActivity", "FLAG_SECURE update failed", t)
                        }
                    }

                    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
                    DisposableEffect(lifecycleOwner, viewModel) {
                        var wentToBackground = false
                        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                            when (event) {
                                androidx.lifecycle.Lifecycle.Event.ON_STOP -> {
                                    wentToBackground = true
                                    viewModel.recordAppBackgroundedNow()
                                }
                                androidx.lifecycle.Lifecycle.Event.ON_START -> {
                                    if (wentToBackground) {
                                        wentToBackground = false
                                        val bioOn = StartupSafety.runSafely("MainActivity", "bio check", false) {
                                            BiometricAuthManager.isBiometricLockEnabled(context)
                                        }
                                        if (bioOn && viewModel.shouldRequireBiometricOnReturn()) {
                                            isAppUnlocked = false
                                        }
                                    }
                                }
                                else -> Unit
                            }
                        }
                        lifecycleOwner.lifecycle.addObserver(observer)
                        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                    }

                    LaunchedEffect(signedInUser.uid) {
                        com.rahuldevmurari.expensepro.util.ExpenseProMessagingService.syncTokenForSignedInUser(context)
                    }

                    MyApplicationTheme(darkTheme = isDarkTheme) {
                        ExpenseProMainApp(
                            viewModel = viewModel,
                            openAddTxTrigger = openAddTxTrigger.value,
                            openAddTxQuickType = openAddTxQuickType.value,
                            openAddTxQuickAmount = openAddTxQuickAmount.value,
                            openAddTxQuickNote = openAddTxQuickNote.value,
                            openAddTxTemplateId = openAddTxTemplateId.value,
                            onConsumedAddTxTrigger = {
                                openAddTxTrigger.value = false
                                openAddTxQuickType.value = null
                                openAddTxQuickAmount.value = null
                                openAddTxQuickNote.value = null
                                openAddTxTemplateId.value = null
                            },
                            pendingIntentRoute = pendingRouteFromIntent.value,
                            onConsumedIntentRoute = { pendingRouteFromIntent.value = null },
                            pendingWarrantyId = pendingWarrantyIdFromIntent.value,
                            onConsumedWarrantyId = { pendingWarrantyIdFromIntent.value = null },
                            pendingInviteId = pendingInviteIdFromIntent.value,
                            pendingInviteCode = pendingInviteCodeFromIntent.value,
                            onConsumedInviteDeepLink = {
                                pendingInviteIdFromIntent.value = null
                                pendingInviteCodeFromIntent.value = null
                            },
                            sharedPaymentText = sharedPaymentTextFromIntent.value,
                            onConsumedSharedPaymentText = { sharedPaymentTextFromIntent.value = null }
                        )
                    }
                }
            }
        }
    }
}

data class NavItem(
    val id: String,
    val title: String,
    val icon: ImageVector
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ExpenseProMainApp(
    viewModel: ExpenseViewModel,
    openAddTxTrigger: Boolean = false,
    openAddTxQuickType: String? = null,
    openAddTxQuickAmount: Double? = null,
    openAddTxQuickNote: String? = null,
    openAddTxTemplateId: String? = null,
    onConsumedAddTxTrigger: () -> Unit = {},
    pendingIntentRoute: String? = null,
    onConsumedIntentRoute: () -> Unit = {},
    pendingWarrantyId: String? = null,
    onConsumedWarrantyId: () -> Unit = {},
    pendingInviteId: String? = null,
    pendingInviteCode: String? = null,
    onConsumedInviteDeepLink: () -> Unit = {},
    sharedPaymentText: String? = null,
    onConsumedSharedPaymentText: () -> Unit = {}
) {
    val context = LocalContext.current
    val isDarkTheme by viewModel.isDarkTheme.collectAsState()
    val currentScreen by viewModel.currentScreen.collectAsState()
    val isTxSheetOpen by viewModel.isTxSheetOpen.collectAsState()
    val editingTx by viewModel.editingTransaction.collectAsState()
    val isBudgetDialogOpen by viewModel.isBudgetDialogOpen.collectAsState()
    val isSubDialogOpen by viewModel.isSubDialogOpen.collectAsState()
    val editingSub by viewModel.editingSubscription.collectAsState()
    val isGlobalSearchOpen by viewModel.isGlobalSearchOpen.collectAsState()
    val isBankStatementSheetOpen by viewModel.isBankStatementSheetOpen.collectAsState()
    val lockedFeaturePrompt by viewModel.lockedFeaturePrompt.collectAsState()
    var showQuickAddMenu by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val isLoanDialogOpen by viewModel.isLoanDialogOpen.collectAsState()
    val isUpcomingDialogOpen by viewModel.isUpcomingDialogOpen.collectAsState()
    val isExportDialogOpen by viewModel.isExportDialogOpen.collectAsState()
    val isPdfDialogOpen by viewModel.isPdfDialogOpen.collectAsState()
    val isInstallApkDialogOpen by viewModel.isInstallApkDialogOpen.collectAsState()
    val allTransactions by viewModel.transactions.collectAsState()
    val selectedDayForTx by viewModel.selectedDayForTx.collectAsState()
    val filterCalendar by viewModel.filterCalendar.collectAsState()
    val metrics by viewModel.metrics.collectAsState()
    val userName by viewModel.userName.collectAsState()
    val financeStartDate by viewModel.financeStartDate.collectAsState()
    val financeEndDate by viewModel.financeEndDate.collectAsState()
    val latestReleaseInfo by viewModel.latestReleaseInfo.collectAsState()
    val isCheckingUpdate by viewModel.isCheckingUpdate.collectAsState()

    val activeLang by AppLanguageManager.currentLanguage.collectAsState()
    val monthFormat = remember(activeLang) { SimpleDateFormat("MMMM yyyy", Locale.getDefault()) }
    val monthYearLabel = monthFormat.format(filterCalendar.time)

    // Silent once-per-session GitHub Releases update check on app launch
    LaunchedEffect(Unit) {
        try {
            viewModel.checkForAppUpdate(isManual = false)
        } catch (t: Throwable) {
            StartupSafety.recordException("MainActivity", "Silent GitHub update check failed", t)
        }
    }

    // Request POST_NOTIFICATIONS ONLY on Android 13+ (API 33+); Android 6.0-12 needs no runtime prompt
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* Gracefully respected regardless of user choice */ }

    LaunchedEffect(Unit) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) {
                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        } catch (t: Throwable) {
            StartupSafety.recordException("MainActivity", "Notification permission check/request failed", t)
        }
    }

    LaunchedEffect(openAddTxTrigger) {
        if (openAddTxTrigger) {
            val matchedTemplate = if (!openAddTxTemplateId.isNullOrBlank()) {
                viewModel.quickTemplates.value.firstOrNull { it.id == openAddTxTemplateId }
            } else null
            viewModel.openAddTransactionSheet(
                tx = null,
                prefilledAmount = matchedTemplate?.amount ?: openAddTxQuickAmount,
                prefilledNote = matchedTemplate?.title ?: openAddTxQuickNote,
                prefilledType = openAddTxQuickType ?: if (matchedTemplate != null) "Expense" else null
            )
            onConsumedAddTxTrigger()
        }
    }

    LaunchedEffect(pendingIntentRoute) {
        if (!pendingIntentRoute.isNullOrBlank()) {
            viewModel.navigateTo(pendingIntentRoute)
            onConsumedIntentRoute()
        }
    }

    LaunchedEffect(pendingWarrantyId) {
        if (!pendingWarrantyId.isNullOrBlank()) {
            viewModel.openWarrantyFromNotification(pendingWarrantyId)
            onConsumedWarrantyId()
        }
    }

    LaunchedEffect(pendingInviteId, pendingInviteCode) {
        if (!pendingInviteId.isNullOrBlank() || !pendingInviteCode.isNullOrBlank()) {
            viewModel.openFamilyInviteFromDeepLinkOrNotification(
                inviteId = pendingInviteId,
                inviteCode = pendingInviteCode
            )
            onConsumedInviteDeepLink()
        }
    }

    LaunchedEffect(sharedPaymentText) {
        if (!sharedPaymentText.isNullOrBlank()) {
            viewModel.openAddTransactionFromSharedText(sharedPaymentText)
            onConsumedSharedPaymentText()
        }
    }

    // Back button handling: return to home screen if on a sub-screen
    BackHandler(enabled = currentScreen != "home") {
        viewModel.navigateTo("home")
    }

    val bottomNavItems = listOf(
        NavItem("home", stringResource(R.string.nav_home), Icons.Default.Home),
        NavItem("finance", stringResource(R.string.nav_finance), Icons.Default.PieChart),
        NavItem("accounts", stringResource(R.string.nav_accounts), Icons.Default.AccountBalanceWallet),
        NavItem("goals", stringResource(R.string.nav_gullak), Icons.Default.Savings),
        NavItem("more", stringResource(R.string.nav_more), Icons.Default.Layers)
    )

    val isMainTab = bottomNavItems.any { it.id == currentScreen }

    val snackbarHostState = remember { SnackbarHostState() }
    val lastSoftDeleted by viewModel.lastSoftDeleted.collectAsState()
    LaunchedEffect(lastSoftDeleted) {
        if (lastSoftDeleted != null) {
            val res = snackbarHostState.showSnackbar(
                message = context.getString(R.string.trash_moved_snackbar),
                actionLabel = context.getString(R.string.action_undo),
                duration = SnackbarDuration.Long
            )
            if (res == SnackbarResult.ActionPerformed) {
                viewModel.undoLastSoftDelete()
            } else {
                viewModel.clearLastSoftDeleted()
            }
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            if (isMainTab) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 6.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(if (isDarkTheme) 16.dp else 8.dp)
                ) {
                    bottomNavItems.forEach { item ->
                        val selected = currentScreen == item.id
                        NavigationBarItem(
                            selected = selected,
                            onClick = { viewModel.navigateTo(item.id) },
                            icon = {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = item.title,
                                    modifier = Modifier.size(22.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = item.title,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Color(0xFF2563EB),
                                selectedTextColor = Color(0xFF2563EB),
                                unselectedIconColor = if (isDarkTheme) Color(0xFF9CA3AF) else Color(0xFF64748B),
                                unselectedTextColor = if (isDarkTheme) Color(0xFF9CA3AF) else Color(0xFF64748B),
                                indicatorColor = Color(0xFF2563EB).copy(alpha = if (isDarkTheme) 0.25f else 0.12f)
                            )
                        )
                    }
                }
            }
        },
        floatingActionButton = {
            if (currentScreen == "home") {
                Box(contentAlignment = Alignment.BottomEnd) {
                    Surface(
                        color = Color(0xFF2563EB),
                        contentColor = Color.White,
                        shape = RoundedCornerShape(18.dp),
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .shadow(
                                12.dp,
                                RoundedCornerShape(18.dp),
                                ambientColor = Color(0xFF2563EB),
                                spotColor = Color(0xFF2563EB)
                            )
                            .combinedClickable(
                                onClick = { viewModel.openAddTransactionSheet() },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    showQuickAddMenu = true
                                }
                            )
                            .testTag("home_fab_add")
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = stringResource(R.string.quick_add_hint),
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = showQuickAddMenu,
                        onDismissRequest = { showQuickAddMenu = false },
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.testTag("home_quick_add_menu")
                    ) {
                        Text(
                            text = stringResource(R.string.quick_add_title).uppercase(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.quick_add_expense), fontWeight = FontWeight.SemiBold) },
                            leadingIcon = { Icon(Icons.Default.ArrowUpward, null, tint = Color(0xFFEF4444)) },
                            onClick = {
                                showQuickAddMenu = false
                                viewModel.openAddTransactionSheet(prefilledType = "Expense")
                            },
                            modifier = Modifier.testTag("quick_add_expense_item")
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.quick_add_income), fontWeight = FontWeight.SemiBold) },
                            leadingIcon = { Icon(Icons.Default.ArrowDownward, null, tint = Color(0xFF10B981)) },
                            onClick = {
                                showQuickAddMenu = false
                                viewModel.openAddTransactionSheet(prefilledType = "Income")
                            },
                            modifier = Modifier.testTag("quick_add_income_item")
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.quick_add_udhaar), fontWeight = FontWeight.SemiBold) },
                            leadingIcon = { Icon(Icons.Default.Handshake, null, tint = Color(0xFF0EA5E9)) },
                            onClick = {
                                showQuickAddMenu = false
                                viewModel.navigateTo("udhaar")
                            },
                            modifier = Modifier.testTag("quick_add_udhaar_item")
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.quick_add_subscription), fontWeight = FontWeight.SemiBold) },
                            leadingIcon = { Icon(Icons.Default.Subscriptions, null, tint = Color(0xFF8B5CF6)) },
                            onClick = {
                                showQuickAddMenu = false
                                viewModel.navigateTo("subscriptions")
                                viewModel.openSubDialog(true)
                            },
                            modifier = Modifier.testTag("quick_add_subscription_item")
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.quick_add_scan_bill), fontWeight = FontWeight.SemiBold) },
                            leadingIcon = { Icon(Icons.Default.DocumentScanner, null, tint = Color(0xFFF59E0B)) },
                            onClick = {
                                showQuickAddMenu = false
                                viewModel.navigateTo("vehicle_docs")
                            },
                            modifier = Modifier.testTag("quick_add_scan_bill_item")
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Crossfade(
                targetState = currentScreen,
                animationSpec = tween(durationMillis = 140),
                label = "ScreenTransition"
            ) { screen ->
                when (screen) {
                    "home" -> HomeScreen(viewModel = viewModel)
                    "finance" -> FinanceScreen(viewModel = viewModel)
                    "accounts" -> AccountsScreen(viewModel = viewModel)
                    "categories" -> CategoriesScreen(viewModel = viewModel)
                    "budgets" -> BudgetsScreen(viewModel = viewModel)
                    "merchants" -> MerchantsScreen(viewModel = viewModel)
                    "subscriptions" -> SubscriptionsScreen(viewModel = viewModel)
                    "loans" -> LoansScreen(viewModel = viewModel)
                    "upcoming" -> UpcomingScreen(viewModel = viewModel)
                    "partner" -> PartnerScreen(viewModel = viewModel)
                    "notifications" -> NotificationsScreen(viewModel = viewModel)
                    "help" -> HelpScreen(viewModel = viewModel)
                    "udhaar" -> UdhaarScreen(viewModel = viewModel)
                    "goals" -> GoalsScreen(viewModel = viewModel)
                    "smart_folder" -> SmartFolderScreen(viewModel = viewModel)
                    "calculator" -> CalculatorScreen(viewModel = viewModel)
                    "recurring" -> RecurringEntriesScreen(viewModel = viewModel)
                    "fuel_mileage" -> FuelMileageScreen(viewModel = viewModel)
                    "warranty_vault" -> WarrantyVaultScreen(viewModel = viewModel)
                    "investments" -> InvestmentsScreen(viewModel = viewModel)
                    "credit_card_bills" -> CreditCardBillsScreen(viewModel = viewModel)
                    "vehicle_docs" -> VehicleDocsScreen(viewModel = viewModel)
                    "bill_split" -> BillSplitScreen(viewModel = viewModel)
                    "ca_tax_report" -> CaTaxReportScreen(viewModel = viewModel)
                    "admin_desk" -> AdminDeskScreen(viewModel = viewModel)
                    "notif_settings" -> NotificationSettingsScreen(viewModel = viewModel)
                    "trip_wallet" -> TripWalletScreen(viewModel = viewModel)
                    "shopping_lists" -> ShoppingChecklistScreen(viewModel = viewModel)
                    "utility_meters" -> UtilityMeterScreen(viewModel = viewModel)
                    "cashflow_forecast" -> CashflowForecastScreen(viewModel = viewModel)
                    "refund_watchlist" -> RefundWatchlistScreen(viewModel = viewModel)
                    "byaj_ledger" -> ByajLedgerScreen(viewModel = viewModel)
                    "sinking_funds" -> SinkingFundScreen(viewModel = viewModel)
                    "medical_bills" -> MedicalBillsScreen(viewModel = viewModel)
                    "trash" -> {
                        val trashItems by viewModel.trashItems.collectAsState()
                        TrashScreen(
                            trashItems = trashItems,
                            onBack = { viewModel.navigateTo("more") },
                            onRestore = { viewModel.restoreFromTrash(it) },
                            onDeletePermanently = { viewModel.deletePermanentlyFromTrash(it) },
                            onEmptyTrash = { viewModel.emptyTrash() }
                        )
                    }
                    "categories_manager" -> {
                        val customCats by viewModel.customCategories.collectAsState()
                        CategoriesManagerScreen(
                            customCategories = customCats,
                            allTransactions = allTransactions,
                            onBack = { viewModel.navigateTo("more") },
                            onSaveCategory = { viewModel.saveCustomCategory(it) },
                            onDeleteCategory = { viewModel.deleteCustomCategory(it.id) },
                            onMergeCategories = { src, target, delCustom ->
                                viewModel.mergeCategories(src, target, delCustom)
                            }
                        )
                    }
                    "auto_category_rules" -> {
                        val rules by viewModel.categoryRules.collectAsState()
                        val customCats by viewModel.customCategories.collectAsState()
                        val availCats = remember(customCats) {
                            customCats.map { it.name }.distinct().sorted()
                        }
                        AutoCategoryRulesScreen(
                            rules = rules,
                            availableCategories = availCats,
                            onBack = { viewModel.navigateTo("more") },
                            onSaveRule = { viewModel.saveCategoryRule(it) },
                            onDeleteRule = { viewModel.deleteCategoryRule(it.id) }
                        )
                    }
                    "more" -> MoreScreen(viewModel = viewModel)
                    else -> HomeScreen(viewModel = viewModel)
                }
            }

            // 1. Transaction Sheet
            if (isTxSheetOpen) {
                val prefilledDate by viewModel.prefilledDateForTx.collectAsState()
                val prefilledScope by viewModel.prefilledScopeForTx.collectAsState()
                val prefilledAmount by viewModel.prefilledAmountForTx.collectAsState()
                val prefilledNote by viewModel.prefilledNoteForTx.collectAsState()
                val prefilledType by viewModel.prefilledTypeForTx.collectAsState()
                val prefilledTripId by viewModel.prefilledTripIdForTx.collectAsState()
                val tripWallets by viewModel.tripWallets.collectAsState()
                val customCategories by viewModel.customCategories.collectAsState()
                val categoryRules by viewModel.categoryRules.collectAsState()
                var selectedTripIdForSave by remember(editingTx?.id, prefilledTripId) {
                    mutableStateOf(editingTx?.tripId ?: prefilledTripId)
                }
                var selectedCategorySplitsForSave by remember(editingTx?.id) {
                    mutableStateOf(editingTx?.categorySplits)
                }
                var selectedSubcategoryForSave by remember(editingTx?.id) {
                    mutableStateOf(editingTx?.subcategory)
                }
                var tripPaidByForSave by remember(editingTx?.id) {
                    mutableStateOf(editingTx?.paidByMember ?: "")
                }
                var tripSplitBetweenForSave by remember(editingTx?.id) {
                    mutableStateOf(editingTx?.splitBetweenMembers)
                }
                var tripSplitModeForSave by remember(editingTx?.id) {
                    mutableStateOf(editingTx?.splitMode ?: "EQUAL")
                }
                var tripExactSharesForSave by remember(editingTx?.id) {
                    mutableStateOf(editingTx?.exactMemberShares)
                }
                AddTransactionBottomSheet(
                    editingTx = editingTx,
                    prefilledDate = prefilledDate,
                    prefilledScope = prefilledScope,
                    prefilledAmount = prefilledAmount,
                    prefilledNote = prefilledNote,
                    prefilledType = prefilledType,
                    prefilledTripId = prefilledTripId,
                    availableTrips = tripWallets,
                    onTripSelected = { selectedTripIdForSave = it },
                    onCategorySplitsChanged = { selectedCategorySplitsForSave = it },
                    onTripSplitChanged = { paidBy, splitBetween, splitMode, exactShares ->
                        tripPaidByForSave = paidBy
                        tripSplitBetweenForSave = splitBetween
                        tripSplitModeForSave = splitMode
                        tripExactSharesForSave = exactShares
                    },
                    customCategories = customCategories,
                    categoryRules = categoryRules,
                    onSubcategoryChanged = { selectedSubcategoryForSave = it },
                    onOpenCategoriesManager = {
                        viewModel.closeTransactionSheet()
                        viewModel.navigateTo("categories_manager")
                    },
                    onQuickJumpUdhaar = {
                        viewModel.closeTransactionSheet()
                        viewModel.navigateTo("udhaar")
                    },
                    onQuickJumpSubscription = {
                        viewModel.closeTransactionSheet()
                        viewModel.navigateTo("subscriptions")
                        viewModel.openSubDialog(true)
                    },
                    onQuickJumpScanBill = {
                        viewModel.closeTransactionSheet()
                        viewModel.navigateTo("vehicle_docs")
                    },
                    existingTransactions = allTransactions,
                    isBillOcrAllowed = viewModel.canAccessFeature(com.rahuldevmurari.expensepro.data.model.FeatureKeys.BILL_OCR),
                    isDuplicateAlertAllowed = viewModel.canAccessFeature(com.rahuldevmurari.expensepro.data.model.FeatureKeys.DUPLICATE_ALERT),
                    onBillOcrLocked = {
                        viewModel.openUpgradePlanSheet(com.rahuldevmurari.expensepro.data.model.FeatureKeys.BILL_OCR)
                    },
                    onDismiss = { viewModel.closeTransactionSheet() },
                    onSave = { id, amt, type, cat, note, acc, date, scope, tags, loc, rem, fuelVeh, fuelOdo, fuelQty, fuelUnit, receiptLocal, receiptCloud ->
                        viewModel.saveTransaction(
                            id = id,
                            amount = amt,
                            type = type,
                            category = cat,
                            note = note,
                            account = acc,
                            date = date,
                            scope = scope,
                            tags = tags,
                            location = loc,
                            remarks = rem,
                            fuelVehicleName = fuelVeh,
                            fuelOdometerKm = fuelOdo,
                            fuelQuantity = fuelQty,
                            fuelUnit = fuelUnit,
                            receiptLocalFileName = receiptLocal,
                            receiptCloudUrl = receiptCloud,
                            tripId = selectedTripIdForSave,
                            categorySplits = selectedCategorySplitsForSave,
                            isInternalTransfer = type.equals("Transfer", ignoreCase = true),
                            paidByMember = tripPaidByForSave,
                            splitBetweenMembers = tripSplitBetweenForSave,
                            splitMode = tripSplitModeForSave,
                            exactMemberShares = tripExactSharesForSave,
                            subcategory = selectedSubcategoryForSave
                        )
                    }
                )
            }

            // 1b. Global Quick Search Sheet
            if (isGlobalSearchOpen) {
                GlobalSearchSheet(
                    viewModel = viewModel,
                    onDismiss = { viewModel.openGlobalSearch(false) }
                )
            }

            // 1c. Bank Statement PDF / CSV Import Sheet
            if (isBankStatementSheetOpen) {
                BankStatementImportSheet(
                    viewModel = viewModel,
                    onDismiss = { viewModel.openBankStatementSheet(false) }
                )
            }

            // 2. Budget Dialog
            if (isBudgetDialogOpen) {
                BudgetDialog(
                    monthLabel = monthYearLabel,
                    onDismiss = { viewModel.openBudgetDialog(false) },
                    onSave = { cat, limit -> viewModel.saveBudget(cat, limit) }
                )
            }

            // 3. Subscription Brand Picker & Details Sheet
            if (isSubDialogOpen) {
                SubscriptionFlowSheet(
                    editingSub = editingSub,
                    availableAccounts = viewModel.getAvailableAccountNames(),
                    onDismiss = { viewModel.openSubDialog(false) },
                    onSave = { req ->
                        viewModel.saveSubscription(
                            name = req.name,
                            amount = req.amount,
                            cycleMonths = req.cycleMonths,
                            startDate = req.startDate,
                            endDate = req.endDate,
                            existingId = editingSub?.id,
                            brandId = req.brandId,
                            brandDomain = req.brandDomain,
                            category = req.category,
                            planName = req.planName,
                            customDays = req.customDays,
                            paymentAccount = req.paymentAccount,
                            reminder = req.reminder,
                            notes = req.notes,
                            customLogoLocalPath = req.customLogoLocalPath,
                            customLogoCloudUrl = req.customLogoCloudUrl
                        )
                    }
                )
            }

            // 4. Loan Dialog
            if (isLoanDialogOpen) {
                LoanFormDialog(
                    initialLoan = null,
                    onDismiss = { viewModel.openLoanDialog(false) },
                    onSave = { loan, prevDue ->
                        viewModel.saveLoanEntity(loan, prevDue)
                    }
                )
            }

            // 5. Upcoming Dialog
            if (isUpcomingDialogOpen) {
                CustomUpcomingBillDialog(
                    initialItem = null,
                    onDismiss = { viewModel.openUpcomingDialog(false) },
                    onSave = { item, prevDue ->
                        viewModel.saveUpcomingEntity(item, prevDue)
                    }
                )
            }

            // 6. Day Transactions Dialog
            if (selectedDayForTx != null) {
                val dayNum = selectedDayForTx!!
                val targetMonth = filterCalendar.get(java.util.Calendar.MONTH) + 1
                val targetYear = filterCalendar.get(java.util.Calendar.YEAR)
                val formattedDateStr = String.format(Locale.US, "%04d-%02d-%02d", targetYear, targetMonth, dayNum)

                val dayTxs = com.rahuldevmurari.expensepro.util.MoneyAndDateUtils.sortTransactionsDescending(
                    metrics.monthTransactions.filter { tx ->
                        com.rahuldevmurari.expensepro.util.MoneyAndDateUtils.extractDayOfMonth(tx.date, tx.timestamp) == dayNum
                    }
                )
                DayTransactionsDialog(
                    dayNumber = dayNum,
                    monthYearLabel = monthYearLabel,
                    formattedDateStr = formattedDateStr,
                    transactions = dayTxs,
                    onDismiss = { viewModel.setSelectedDayForTx(null) },
                    onAddTransaction = { dateStr ->
                        viewModel.openAddTransactionSheet(prefilledDate = dateStr)
                    }
                )
            }

            // Active Custom Date Range (for Finance PDF & Excel Export)
            val customRangeLabel = remember(financeStartDate, financeEndDate) {
                if (!financeStartDate.isNullOrBlank() && !financeEndDate.isNullOrBlank()) {
                    "$financeStartDate to $financeEndDate"
                } else null
            }
            val customRangeTransactions = remember(allTransactions, financeStartDate, financeEndDate) {
                if (!financeStartDate.isNullOrBlank() && !financeEndDate.isNullOrBlank()) {
                    allTransactions.filter {
                        com.rahuldevmurari.expensepro.util.MoneyAndDateUtils.isDateInRange(
                            it.date, financeStartDate, financeEndDate, it.timestamp
                        )
                    }
                } else null
            }

            // 7. Export to Excel Dialog
            if (isExportDialogOpen) {
                ExportExcelDialog(
                    allTransactions = allTransactions,
                    currentMonthCalendar = filterCalendar,
                    customDateRangeLabel = customRangeLabel,
                    customRangeTransactions = customRangeTransactions,
                    customRangeStartDate = financeStartDate,
                    onDismiss = { viewModel.closeExportDialog() }
                )
            }

            // 8. PDF Monthly Passbook Dialog
            if (isPdfDialogOpen) {
                PdfPassbookDialog(
                    userName = userName,
                    allTransactions = allTransactions,
                    currentMonthCalendar = filterCalendar,
                    metrics = metrics,
                    customDateRangeLabel = customRangeLabel,
                    customRangeTransactions = customRangeTransactions,
                    customRangeStartDate = financeStartDate,
                    onDismiss = { viewModel.closePdfDialog() }
                )
            }

            // 9. Install APK & GitHub Auto-Update Dialog
            if (isInstallApkDialogOpen) {
                InstallApkDialog(
                    releaseInfo = latestReleaseInfo,
                    isCheckingUpdate = isCheckingUpdate,
                    onCheckUpdateClick = {
                        viewModel.checkForAppUpdate(isManual = true) { msg ->
                            android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
                        }
                    },
                    onDismiss = { viewModel.closeInstallApkDialog() }
                )
            }

            // 10. Dynamic Plan Upgrade Sheet
            lockedFeaturePrompt?.let { lockedKey ->
                UpgradePlanSheet(
                    viewModel = viewModel,
                    lockedFeatureKey = lockedKey,
                    onDismiss = { viewModel.dismissUpgradeSheet() }
                )
            }
        }
    }
}
