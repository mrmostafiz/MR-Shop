package com.example.ui.notices

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.entities.ShopNoticeEntity
import com.example.ui.components.StatusPill
import com.example.ui.theme.BrandYellowSoft
import com.example.ui.theme.ExpenseCoral
import com.example.ui.theme.NavyInk
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueContainer
import com.example.utils.DateTimeUtils
import com.example.utils.LocalAppLanguage
import com.example.utils.LocalAppStrings

@Composable
fun NoticeCenterDialog(
    isAdmin: Boolean,
    notices: List<ShopNoticeEntity>,
    readNoticeUuids: Set<String>,
    onMarkAllRead: () -> Unit,
    onPublishNotice: (String, String, String, (Result<Unit>) -> Unit) -> Unit,
    onDeleteNotice: (ShopNoticeEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val language = LocalAppLanguage.current

    var showComposer by remember { mutableStateOf(false) }
    var titleInput by remember { mutableStateOf("") }
    var messageInput by remember { mutableStateOf("") }
    var targetRole by remember { mutableStateOf("ALL") }
    var formError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        onMarkAllRead()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Campaign, contentDescription = null, tint = PrimaryBlue)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.noticesTitle, fontWeight = FontWeight.Bold)
                }
                if (isAdmin) {
                    TextButton(
                        onClick = { showComposer = !showComposer },
                        modifier = Modifier.testTag("toggle_compose_notice_button")
                    ) {
                        Text(if (showComposer) strings.cancel else strings.sendNotice)
                    }
                }
            }
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isAdmin && showComposer) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp)
                        ) {
                            OutlinedTextField(
                                value = titleInput,
                                onValueChange = { titleInput = it; formError = null },
                                label = { Text(strings.noticeTitleLabel) },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("notice_title_input")
                            )
                            OutlinedTextField(
                                value = messageInput,
                                onValueChange = { messageInput = it; formError = null },
                                label = { Text(strings.noticeMessageLabel) },
                                minLines = 2,
                                maxLines = 4,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("notice_message_input")
                            )
                            Text(
                                text = strings.noticeTargetLabel,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                listOf(
                                    "ALL" to strings.noticeTargetAll,
                                    "MANAGER" to strings.noticeTargetManager,
                                    "SALES_STAFF" to strings.noticeTargetSalesman
                                ).forEach { (key, label) ->
                                    FilterChip(
                                        selected = targetRole == key,
                                        onClick = { targetRole = key },
                                        label = { Text(label, maxLines = 1) }
                                    )
                                }
                            }
                            formError?.let { err ->
                                Text(err, color = ExpenseCoral, style = MaterialTheme.typography.bodySmall)
                            }
                            Button(
                                onClick = {
                                    if (titleInput.isBlank() || messageInput.isBlank()) {
                                        formError = "${strings.noticeTitleLabel} / ${strings.noticeMessageLabel}"
                                        return@Button
                                    }
                                    onPublishNotice(titleInput, messageInput, targetRole) { res ->
                                        res.onSuccess {
                                            Toast.makeText(context, strings.noticeSentMsg, Toast.LENGTH_SHORT).show()
                                            titleInput = ""
                                            messageInput = ""
                                            showComposer = false
                                        }.onFailure { err ->
                                            formError = err.message ?: "Failed"
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("publish_notice_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.sendNotice)
                            }
                        }
                    }
                    HorizontalDivider()
                }

                if (notices.isEmpty()) {
                    Text(
                        text = strings.noNoticesMsg,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(340.dp)
                    ) {
                        items(notices, key = { it.uuid }) { notice ->
                            val unread = notice.uuid !in readNoticeUuids
                            val targetLabel = when (notice.targetRole) {
                                "MANAGER" -> strings.noticeTargetManager
                                "SALES_STAFF" -> strings.noticeTargetSalesman
                                else -> strings.noticeTargetAll
                            }
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (unread) BrandYellowSoft else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                )
                            ) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = notice.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (unread) NavyInk else MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.weight(1f)
                                        )
                                        StatusPill(
                                            text = targetLabel,
                                            color = PrimaryBlue,
                                            background = PrimaryBlueContainer
                                        )
                                        if (isAdmin) {
                                            IconButton(
                                                onClick = { onDeleteNotice(notice) },
                                                modifier = Modifier.size(28.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Delete,
                                                    contentDescription = strings.delete,
                                                    tint = ExpenseCoral,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = notice.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (unread) NavyInk else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "${notice.senderName} • ${DateTimeUtils.formatDateTime(notice.createdAt, language)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(strings.close) }
        }
    )
}
