package com.rahuldevmurari.expensepro.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rahuldevmurari.expensepro.R
import com.rahuldevmurari.expensepro.data.model.FamilyInvite
import java.net.URLEncoder

/**
 * Opens WhatsApp with a localized invite message containing both the 6-char invite code
 * and a clickable deep link `expensepro://join?code=XXXXXX`.
 */
fun shareFamilyInviteOnWhatsApp(context: Context, invite: FamilyInvite) {
    val code = invite.inviteCode.ifBlank { invite.groupId }
    val deepLink = "expensepro://join?code=$code"
    val sender = invite.fromName.ifBlank { invite.fromEmail }
    val msg = context.getString(
        R.string.family_whatsapp_invite_message,
        sender,
        invite.groupName.ifBlank { context.getString(R.string.family_default_group_name) },
        code,
        deepLink
    )
    val url = "https://wa.me/?text=${URLEncoder.encode(msg, "UTF-8")}"
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (_: Exception) {
        Toast.makeText(context, context.getString(R.string.family_whatsapp_open_error), Toast.LENGTH_SHORT).show()
    }
}

/**
 * Unmissable green banner rendered at the top of BOTH PartnerFamilyScreen and NotificationsCenterScreen
 * whenever the user has pending incoming Family Invites.
 */
@Composable
fun PendingFamilyInvitesBanner(
    invites: List<FamilyInvite>,
    isLoading: Boolean,
    onAccept: (FamilyInvite) -> Unit,
    onDecline: (FamilyInvite) -> Unit,
    onOpenPartner: (() -> Unit)? = null
) {
    if (invites.isEmpty()) return

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .testTag("pending_family_invites_banner"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.family_pending_invites_header, invites.size),
                color = Color(0xFF10B981),
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.8.sp
            )
            if (onOpenPartner != null) {
                Text(
                    text = stringResource(R.string.family_open_hub_action),
                    color = Color(0xFF10B981),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clickable { onOpenPartner() }
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                        .testTag("pending_invite_open_hub_btn")
                )
            }
        }

        invites.forEach { invite ->
            val senderLabel = invite.fromName.ifBlank { invite.fromEmail }
            val codeDisplay = invite.inviteCode.ifBlank { invite.groupId }
            Surface(
                color = Color(0xFF10B981).copy(alpha = 0.12f),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.5.dp, Color(0xFF10B981).copy(alpha = 0.65f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pending_invite_card_${invite.inviteId}")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF10B981).copy(alpha = 0.22f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.GroupAdd,
                                contentDescription = stringResource(R.string.family_invite_icon_desc),
                                tint = Color(0xFF10B981),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.family_invite_from_title, senderLabel),
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stringResource(
                                    R.string.family_invite_group_code_meta,
                                    invite.groupName.ifBlank { stringResource(R.string.family_default_group_name) },
                                    codeDisplay,
                                    invite.relation
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onDecline(invite) },
                            enabled = !isLoading,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.6f)),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("decline_invite_btn_${invite.inviteId}")
                        ) {
                            Text(
                                text = stringResource(R.string.family_action_decline),
                                color = Color(0xFFEF4444),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Button(
                            onClick = { onAccept(invite) },
                            enabled = !isLoading,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("accept_invite_btn_${invite.inviteId}")
                        ) {
                            if (isLoading) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.family_action_accept_join),
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Dialog shown automatically when user taps a `expensepro://join?code=XXXXXX` deep link,
 * taps a Family Invite push notification, or verifies a 6-character code in PartnerFamilyScreen.
 */
@Composable
fun DeepLinkFamilyInviteDialog(
    invite: FamilyInvite,
    isLoading: Boolean,
    onAccept: (FamilyInvite) -> Unit,
    onDecline: (FamilyInvite) -> Unit,
    onDismiss: () -> Unit
) {
    val sender = invite.fromName.ifBlank { invite.fromEmail }
    val groupTitle = invite.groupName.ifBlank { stringResource(R.string.family_default_group_name) }
    val codeDisplay = invite.inviteCode.ifBlank { invite.groupId }

    AlertDialog(
        onDismissRequest = { if (!isLoading) onDismiss() },
        containerColor = MaterialTheme.colorScheme.surface,
        icon = {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF10B981).copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Groups,
                    contentDescription = null,
                    tint = Color(0xFF10B981),
                    modifier = Modifier.size(26.dp)
                )
            }
        },
        title = {
            Text(
                text = stringResource(R.string.family_deeplink_dialog_title),
                fontWeight = FontWeight.ExtraBold,
                fontSize = 17.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.family_deeplink_dialog_body, sender, groupTitle),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 13.sp
                )
                Surface(
                    color = Color(0xFF2563EB).copy(alpha = 0.10f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.family_code_label_short),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = codeDisplay,
                            color = Color(0xFF2563EB),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.5.sp
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onAccept(invite) },
                enabled = !isLoading,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("deeplink_accept_invite_btn")
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                } else {
                    Text(
                        text = stringResource(R.string.family_action_accept_join),
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = { onDecline(invite) },
                enabled = !isLoading,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("deeplink_decline_invite_btn")
            ) {
                Text(
                    text = stringResource(R.string.family_action_decline),
                    color = Color(0xFFEF4444),
                    fontWeight = FontWeight.Bold
                )
            }
        }
    )
}
