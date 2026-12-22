package com.rahuldevmurari.expensepro.ui.components

import android.Manifest
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.rahuldevmurari.expensepro.R
import com.rahuldevmurari.expensepro.util.ExpenseWorkScheduler
import com.rahuldevmurari.expensepro.util.NotificationHelper

@Composable
fun NotificationHealthFixCard(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var notifGranted by remember { mutableStateOf(NotificationHelper.hasNotificationPermission(context)) }
    var exactAlarmGranted by remember { mutableStateOf(ExpenseWorkScheduler.canScheduleExactAlarms(context)) }
    var batteryUnrestricted by remember { mutableStateOf(ExpenseWorkScheduler.isIgnoringBatteryOptimizations(context)) }

    fun refreshHealth() {
        notifGranted = NotificationHelper.hasNotificationPermission(context)
        exactAlarmGranted = ExpenseWorkScheduler.canScheduleExactAlarms(context)
        batteryUnrestricted = ExpenseWorkScheduler.isIgnoringBatteryOptimizations(context)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshHealth()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notifGranted = granted || NotificationHelper.hasNotificationPermission(context)
        if (!notifGranted) {
            Toast.makeText(context, context.getString(R.string.notif_health_toast_enable_first), Toast.LENGTH_SHORT).show()
        }
    }

    val allHealthy = notifGranted && exactAlarmGranted && batteryUnrestricted
    val okColor = Color(0xFF10B981)
    val warnColor = Color(0xFFF59E0B)
    val accentBlue = Color(0xFF2563EB)
    val headerAccent = if (allHealthy) okColor else warnColor

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, headerAccent.copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .testTag("notification_health_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header + Status Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = stringResource(R.string.notif_health_title),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = stringResource(R.string.notif_health_subtitle),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp
                    )
                }
                Surface(
                    color = headerAccent.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, headerAccent.copy(alpha = 0.4f))
                ) {
                    Text(
                        text = stringResource(
                            if (allHealthy) R.string.notif_health_badge_ok else R.string.notif_health_badge_fix
                        ),
                        color = headerAccent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

            // 1. Notification Permission
            HealthCheckRow(
                icon = Icons.Default.NotificationsActive,
                title = stringResource(R.string.notif_health_perm_title),
                description = stringResource(
                    if (notifGranted) R.string.notif_health_perm_desc_ok else R.string.notif_health_perm_desc_off
                ),
                isOk = notifGranted,
                actionLabel = stringResource(
                    if (notifGranted) R.string.notif_health_btn_ok else R.string.notif_health_btn_enable
                ),
                buttonTag = "notif_health_perm_button",
                onActionClick = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        if (!ExpenseWorkScheduler.openExactAlarmSettings(context)) {
                            Toast.makeText(
                                context,
                                context.getString(R.string.notif_health_toast_settings_failed),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                }
            )

            // 2. Exact Alarm Permission
            HealthCheckRow(
                icon = Icons.Default.Alarm,
                title = stringResource(R.string.notif_health_exact_title),
                description = stringResource(
                    if (exactAlarmGranted) R.string.notif_health_exact_desc_ok else R.string.notif_health_exact_desc_off
                ),
                isOk = exactAlarmGranted,
                actionLabel = stringResource(
                    if (exactAlarmGranted) R.string.notif_health_btn_ok else R.string.notif_health_btn_fix
                ),
                buttonTag = "notif_health_exact_button",
                onActionClick = {
                    if (!ExpenseWorkScheduler.openExactAlarmSettings(context)) {
                        Toast.makeText(
                            context,
                            context.getString(R.string.notif_health_toast_settings_failed),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            )

            // 3. Battery Optimization
            HealthCheckRow(
                icon = Icons.Default.BatteryChargingFull,
                title = stringResource(R.string.notif_health_battery_title),
                description = stringResource(
                    if (batteryUnrestricted) R.string.notif_health_battery_desc_ok else R.string.notif_health_battery_desc_off
                ),
                isOk = batteryUnrestricted,
                actionLabel = stringResource(
                    if (batteryUnrestricted) R.string.notif_health_btn_ok else R.string.notif_health_btn_fix
                ),
                buttonTag = "notif_health_battery_button",
                onActionClick = {
                    if (!ExpenseWorkScheduler.openBatteryOptimizationSettings(context)) {
                        Toast.makeText(
                            context,
                            context.getString(R.string.notif_health_toast_settings_failed),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

            // Instant Test & 10-Second Exact Alarm Test Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            !NotificationHelper.hasNotificationPermission(context)
                        ) {
                            permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            val sent = NotificationHelper.sendTestNotification(context)
                            Toast.makeText(
                                context,
                                context.getString(
                                    if (sent) R.string.notif_health_toast_instant_sent
                                    else R.string.notif_health_toast_enable_first
                                ),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accentBlue),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("notif_health_test_instant_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.NotificationsActive,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.notif_health_test_instant),
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            !NotificationHelper.hasNotificationPermission(context)
                        ) {
                            permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            val ok = ExpenseWorkScheduler.scheduleTestAlarm(context, 10_000L)
                            Toast.makeText(
                                context,
                                context.getString(
                                    if (ok) R.string.notif_health_toast_10s_scheduled
                                    else R.string.notif_health_toast_enable_first
                                ),
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, accentBlue.copy(alpha = 0.6f)),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("notif_health_test_10s_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Schedule,
                        contentDescription = null,
                        tint = accentBlue,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.notif_health_test_10s),
                        color = accentBlue,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Reschedule All Active Reminders Button
            TextButton(
                onClick = {
                    ExpenseWorkScheduler.scheduleAll(context)
                    ExpenseWorkScheduler.enqueueRescheduleAllReminders(context)
                    Toast.makeText(
                        context,
                        context.getString(R.string.notif_health_reschedule_toast),
                        Toast.LENGTH_SHORT
                    ).show()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("notif_health_reschedule_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.notif_health_reschedule_btn),
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun HealthCheckRow(
    icon: ImageVector,
    title: String,
    description: String,
    isOk: Boolean,
    actionLabel: String,
    buttonTag: String,
    onActionClick: () -> Unit
) {
    val okColor = Color(0xFF10B981)
    val warnColor = Color(0xFFF59E0B)
    val tint = if (isOk) okColor else warnColor

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(tint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = tint,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = description,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
                lineHeight = 14.sp
            )
        }
        if (isOk) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(horizontal = 6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = actionLabel,
                    tint = okColor,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = actionLabel,
                    color = okColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        } else {
            Button(
                onClick = onActionClick,
                colors = ButtonDefaults.buttonColors(containerColor = warnColor),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag(buttonTag)
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = actionLabel,
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
    }
}
