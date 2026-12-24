package com.rahuldevmurari.expensepro.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rahuldevmurari.expensepro.BuildConfig
import com.rahuldevmurari.expensepro.data.model.AdminPushTestRequest
import com.rahuldevmurari.expensepro.data.model.UserSubscriptionProfile
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AdminUserHealthContent(
    users: List<UserSubscriptionProfile>,
    onSendTestPush: (UserSubscriptionProfile, (AdminPushTestRequest?, String?) -> Unit) -> Unit
) {
    var search by remember { mutableStateOf("") }
    val pushStatusMap = remember { mutableStateMapOf<String, String>() }

    val nowMs = System.currentTimeMillis()
    val sevenDaysMs = 7L * 24L * 60L * 60L * 1000L
    val currentVersionCode = BuildConfig.VERSION_CODE

    val activePaidCount = remember(users, nowMs) {
        users.count { u ->
            !u.planId.equals("FREE", ignoreCase = true) &&
                (u.expiryTimestamp == null || u.expiryTimestamp > nowMs)
        }
    }
    val expiringSoonCount = remember(users, nowMs) {
        users.count { u ->
            val exp = u.expiryTimestamp ?: return@count false
            exp in nowMs..(nowMs + sevenDaysMs)
        }
    }
    val outdatedCount = remember(users, currentVersionCode) {
        users.count { u -> u.appVersionCode in 1 until currentVersionCode }
    }

    val versionDistribution = remember(users) {
        users.groupBy { it.appVersion.ifBlank { "Legacy / Unknown" } }
            .mapValues { it.value.size }
            .entries
            .sortedByDescending { it.value }
    }

    val filtered = remember(users, search) {
        val q = search.trim().lowercase(Locale.US)
        if (q.isEmpty()) users
        else users.filter {
            it.displayName.lowercase(Locale.US).contains(q) ||
                it.email.lowercase(Locale.US).contains(q) ||
                it.appVersion.lowercase(Locale.US).contains(q) ||
                it.planName.lowercase(Locale.US).contains(q)
        }
    }.sortedByDescending { it.lastActiveAt }

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        // KPI 2x2 Summary Grid
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            HealthKpiCard("Total Users", "${users.size}", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
            HealthKpiCard("Active Paid", "$activePaidCount", Color(0xFF059669), Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            HealthKpiCard("Expiring (7d)", "$expiringSoonCount", Color(0xFFD97706), Modifier.weight(1f))
            HealthKpiCard("Outdated App", "$outdatedCount", MaterialTheme.colorScheme.error, Modifier.weight(1f))
        }

        // App Version Distribution Bars
        if (versionDistribution.isNotEmpty()) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "App Version Distribution (Latest: v${BuildConfig.VERSION_NAME})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    val maxCount = versionDistribution.maxOfOrNull { it.value }?.coerceAtLeast(1) ?: 1
                    versionDistribution.forEach { (ver, cnt) ->
                        val frac = cnt.toFloat() / maxCount.toFloat()
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(ver, style = MaterialTheme.typography.labelMedium)
                                Text("$cnt user${if (cnt == 1) "" else "s"}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(frac)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(
                                            if (ver == BuildConfig.VERSION_NAME) Color(0xFF059669)
                                            else MaterialTheme.colorScheme.primary
                                        )
                                )
                            }
                        }
                    }
                }
            }
        }

        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            placeholder = { Text("Search user, email, version, plan...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("admin_health_search_input")
        )

        val dateFmt = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()) }

        filtered.forEach { user ->
            val exp = user.expiryTimestamp
            val expLabel = when {
                exp == null -> user.planName
                exp < nowMs -> "Expired"
                exp <= nowMs + sevenDaysMs -> "Expiring Soon"
                else -> "Active"
            }
            val expColor = when (expLabel) {
                "Expired" -> MaterialTheme.colorScheme.error
                "Expiring Soon" -> Color(0xFFD97706)
                else -> Color(0xFF059669)
            }
            val pushState = pushStatusMap[user.uid]

            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_health_user_${user.uid}")
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = user.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = user.email,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(
                            color = expColor.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = expLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = expColor,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "App: v${user.appVersion.ifBlank { "?" }} (${user.platform})",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (user.appVersionCode in 1 until currentVersionCode) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (user.lastActiveAt > 0L) {
                            Text(
                                text = "Seen: ${dateFmt.format(Date(user.lastActiveAt))}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            onClick = {
                                pushStatusMap[user.uid] = "Sending..."
                                onSendTestPush(user) { req, err ->
                                    pushStatusMap[user.uid] = when {
                                        err != null -> "Error: $err"
                                        req == null -> "Queued"
                                        req.status == "SENT" -> "Delivered ✓"
                                        req.status == "NO_TOKEN" -> "No FCM Token"
                                        req.status == "FAILED" -> "Failed: ${req.errorMessage.ifBlank { "Error" }}"
                                        else -> "Queued (${req.status})"
                                    }
                                }
                            },
                            modifier = Modifier.testTag("send_test_push_${user.uid}")
                        ) {
                            Icon(Icons.Default.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Send Test Push", maxLines = 1)
                        }
                        if (!pushState.isNullOrBlank()) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = pushState,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = when {
                                    pushState.startsWith("Delivered") -> Color(0xFF059669)
                                    pushState.startsWith("Error") || pushState.startsWith("Failed") || pushState == "No FCM Token" -> MaterialTheme.colorScheme.error
                                    else -> MaterialTheme.colorScheme.primary
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HealthKpiCard(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = accent.copy(alpha = 0.1f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Spacer(modifier = Modifier.height(4.dp))
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = accent)
        }
    }
}
