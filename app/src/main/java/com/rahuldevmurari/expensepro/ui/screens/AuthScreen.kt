package com.rahuldevmurari.expensepro.ui.screens

import android.app.Activity
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import com.rahuldevmurari.expensepro.auth.AuthManager
import com.rahuldevmurari.expensepro.util.StartupSafety

@Composable
fun AuthScreen(
    onAuthSuccess: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()
    val credentialInitPair = remember {
        try {
            CredentialManager.create(context) to null
        } catch (t: Throwable) {
            StartupSafety.recordException("AuthScreen", "CredentialManager.create failed", t)
            null to "CredentialManager.create failed:\n${StartupSafety.formatThrowableDetails(t)}"
        }
    }
    val credentialManager = credentialInitPair.first
    val credentialInitError = credentialInitPair.second

    var isLoading by remember { mutableStateOf(false) }
    var pendingPriorCredentialErrors by rememberSaveable { mutableStateOf<String?>(null) }
    var errorMessage by rememberSaveable {
        mutableStateOf<String?>(
            AuthManager.lastSignInError
                ?: StartupSafety.lastInitError
                ?: StartupSafety.startupWarning
                ?: credentialInitError
        )
    }

    val legacyGoogleSignInLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { activityResult ->
        AuthManager.handleLegacyGoogleSignInResult(
            context = context,
            resultCode = activityResult.resultCode,
            data = activityResult.data,
            priorCredentialErrors = pendingPriorCredentialErrors,
            onAuthSuccess = {
                val signedInUser = AuthManager.getCurrentUserSafely(context)
                isLoading = false
                pendingPriorCredentialErrors = null
                if (signedInUser != null) {
                    onAuthSuccess()
                } else {
                    val msg = "GoogleSignInClient fallback succeeded, but FirebaseAuth.currentUser is null.\n" +
                        "[pkg=${context.packageName}, webClientId=${AuthManager.getClientId(context)}]"
                    Log.e("AuthScreen", msg)
                    errorMessage = msg
                }
            },
            onAuthError = { err ->
                Log.e("AuthScreen", "GoogleSignInClient fallback failed: $err")
                isLoading = false
                pendingPriorCredentialErrors = null
                errorMessage = err
            },
            scope = scope
        )
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color(0xFF0A0A0C)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(28.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Unique ExpensePro App Branding Emblem
            com.rahuldevmurari.expensepro.ui.components.ExpenseProBrandLogo(size = 84.dp)

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = "ExpensePro",
                color = Color.White,
                fontSize = 32.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.5).sp
            )

            Text(
                text = "100% Firebase Cloud Personal Finance",
                color = Color(0xFF9CA3AF),
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 6.dp)
            )

            Spacer(modifier = Modifier.height(32.dp))

            // Feature Highlights Card
            Surface(
                color = Color(0xFF151517),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, Color(0xFF232325)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    FeatureRow(
                        icon = Icons.Default.CloudDone,
                        title = "Real-time Firebase Cloud",
                        subtitle = "Every record is stored directly in your cloud ledger"
                    )
                    FeatureRow(
                        icon = Icons.Default.Lock,
                        title = "Private & Secure",
                        subtitle = "Strict per-user isolation under your Google account"
                    )
                    FeatureRow(
                        icon = Icons.Default.Sync,
                        title = "Zero Local Clutter",
                        subtitle = "Instant access across devices with live updates"
                    )
                }
            }

            Spacer(modifier = Modifier.height(28.dp))

            if (errorMessage != null) {
                Surface(
                    color = Color(0xFF7F1D1D).copy(alpha = 0.3f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp)
                        .testTag("auth_error_banner")
                ) {
                    SelectionContainer {
                        Text(
                            text = errorMessage ?: "",
                            color = Color(0xFFFCA5A5),
                            fontSize = 11.sp,
                            lineHeight = 16.sp,
                            fontFamily = FontFamily.Monospace,
                            textAlign = TextAlign.Start,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            // Mandatory Google Sign-In Button
            Button(
                onClick = {
                    if (activity == null) {
                        val msg = "Activity context unavailable for Google Sign-In."
                        Log.e("AuthScreen", msg)
                        errorMessage = msg
                        return@Button
                    }
                    isLoading = true
                    errorMessage = null
                    pendingPriorCredentialErrors = null
                    AuthManager.onGoogleSignInClicked(
                        activity = activity,
                        credentialManager = credentialManager,
                        onAuthSuccess = {
                            val signedInUser = AuthManager.getCurrentUserSafely(context)
                            isLoading = false
                            if (signedInUser != null) {
                                onAuthSuccess()
                            } else {
                                val msg = "Google Sign-In returned success, but FirebaseAuth.currentUser is null.\n" +
                                    "[pkg=${context.packageName}, webClientId=${AuthManager.getClientId(context)}]"
                                Log.e("AuthScreen", msg)
                                errorMessage = msg
                            }
                        },
                        onAuthError = { err ->
                            Log.e("AuthScreen", "Sign-In failed: $err")
                            isLoading = false
                            errorMessage = err
                        },
                        scope = scope,
                        onAuthCancelled = { cancelDetail ->
                            Log.w("AuthScreen", "Sign-In returned without signing in: $cancelDetail")
                            isLoading = false
                            errorMessage = cancelDetail
                        },
                        onLaunchLegacySignInIntent = { signInIntent, priorErrors ->
                            pendingPriorCredentialErrors = priorErrors
                            try {
                                legacyGoogleSignInLauncher.launch(signInIntent)
                            } catch (t: Throwable) {
                                val launchErr = "Failed to launch GoogleSignInClient fallback:\n" +
                                    "${StartupSafety.formatThrowableDetails(t)}\n$priorErrors"
                                Log.e("AuthScreen", launchErr, t)
                                isLoading = false
                                pendingPriorCredentialErrors = null
                                errorMessage = launchErr
                            }
                        }
                    )
                },
                enabled = !isLoading,
                colors = ButtonDefaults.buttonColors(containerColor = Color.White),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("google_sign_in_button")
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = Color.Black,
                        strokeWidth = 2.dp
                    )
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = "Sign in with Google",
                            color = Color.Black,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "Google Sign-In is required to securely store and access your financial records in Firebase Cloud.",
                color = Color(0xFF9CA3AF),
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                lineHeight = 16.sp,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
        }
    }
}

@Composable
private fun FeatureRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(Color(0xFF1E3A8A).copy(alpha = 0.3f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color(0xFF60A5FA),
                modifier = Modifier.size(18.dp)
            )
        }
        Column {
            Text(title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = Color(0xFF9CA3AF), fontSize = 11.sp)
        }
    }
}
