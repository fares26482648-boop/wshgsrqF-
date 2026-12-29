package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.AutomationSettings
import com.example.data.CommentCategory
import com.example.data.MessageCategory
import com.example.data.PageComment
import com.example.data.PageMessage
import com.example.data.UiState
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.GlassCard
import com.example.ui.components.PermissionNoticeCard
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.EmeraldSuccess

@Composable
fun InboxScreen(
    initialTab: Int = 0,
    commentsState: UiState<List<PageComment>>,
    messagesState: UiState<List<PageMessage>>,
    settingsState: UiState<AutomationSettings?>,
    isBusy: Boolean,
    onSyncComments: () -> Unit,
    onSuggestCommentReply: (PageComment) -> Unit,
    onSendCommentReply: (PageComment, String) -> Unit,
    onModerateComment: (PageComment, String) -> Unit,
    onSyncMessages: () -> Unit,
    onSuggestMessageReply: (PageMessage) -> Unit,
    onSendMessageReply: (PageMessage, String) -> Unit,
    onToggleAutoReplyComments: (Boolean) -> Unit,
    onToggleAutoReplyMessages: (Boolean) -> Unit
) {
    var tabIndex by remember(initialTab) { mutableIntStateOf(initialTab) }
    val comments = (commentsState as? UiState.Success)?.data.orEmpty()
    val messages = (messagesState as? UiState.Success)?.data.orEmpty()
    val settings = (settingsState as? UiState.Success)?.data

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = tabIndex) {
            Tab(selected = tabIndex == 0, onClick = { tabIndex = 0 }, text = { Text("التعليقات (${comments.size})") })
            Tab(selected = tabIndex == 1, onClick = { tabIndex = 1 }, text = { Text("الرسائل (${messages.size})") })
        }

        if (tabIndex == 0) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    GlassCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("وضع الرد التلقائي على التعليقات", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "يتطلب صلاحيتي pages_read_engagement وpages_manage_engagement",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = settings?.autoReplyComments == true,
                                onCheckedChange = onToggleAutoReplyComments
                            )
                        }
                        Button(
                            onClick = onSyncComments,
                            enabled = !isBusy,
                            modifier = Modifier.fillMaxWidth().testTag("sync_comments_btn")
                        ) {
                            Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("جلب التعليقات من Meta Graph API")
                        }
                    }
                }
                if (comments.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Rounded.ChatBubbleOutline,
                            title = "لا توجد تعليقات مزامنة",
                            subtitle = "اضغط جلب التعليقات بعد ربط صفحتك الرسمية بمنصة Facebook."
                        )
                    }
                } else {
                    items(comments, key = { it.id }) { comment ->
                        CommentItemCard(
                            comment = comment,
                            onSuggest = { onSuggestCommentReply(comment) },
                            onSendReply = { onSendCommentReply(comment, it) },
                            onHide = { onModerateComment(comment, if (comment.hidden) "UNHIDE" else "HIDE") },
                            onDelete = { onModerateComment(comment, "DELETE") }
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    PermissionNoticeCard(
                        title = "التزام كامل بسياسة Meta للرسائل",
                        body = "تسمح Meta بالرد عبر pages_messaging داخل نافذة 24 ساعة فقط من آخر رسالة للعميل. سيتم منع أي إرسال خارج النافذة تلقائيًا."
                    )
                }
                item {
                    GlassCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("الرد التلقائي للأسئلة المتكررة", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "يعتمد على معلومات المنتجات وقواعد الأسئلة في الإعدادات",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = settings?.autoReplyMessages == true,
                                onCheckedChange = onToggleAutoReplyMessages
                            )
                        }
                        Button(
                            onClick = onSyncMessages,
                            enabled = !isBusy,
                            modifier = Modifier.fillMaxWidth().testTag("sync_messages_btn")
                        ) {
                            Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("تحديث محادثات Messenger")
                        }
                    }
                }
                if (messages.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Rounded.Forum,
                            title = "لا توجد محادثات بعد",
                            subtitle = "تظهر هنا رسائل صفحتك المسموح بالوصول إليها عبر صلاحية pages_messaging."
                        )
                    }
                } else {
                    items(messages, key = { it.id }) { msg ->
                        MessageItemCard(
                            msg = msg,
                            onSuggest = { onSuggestMessageReply(msg) },
                            onSend = { onSendMessageReply(msg, it) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CommentItemCard(
    comment: PageComment,
    onSuggest: () -> Unit,
    onSendReply: (String) -> Unit,
    onHide: () -> Unit,
    onDelete: () -> Unit
) {
    var replyDraft by remember(comment.aiSuggestedReply) { mutableStateOf(comment.aiSuggestedReply) }
    GlassCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(comment.authorName, style = MaterialTheme.typography.titleSmall)
                Text(
                    "${comment.commentDate} • ${CommentCategory.fromRaw(comment.category).labelAr}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (comment.replied) {
                Surface(shape = MaterialTheme.shapes.small, color = EmeraldSuccess.copy(alpha = 0.14f)) {
                    Text(
                        "تم الرد",
                        color = EmeraldSuccess,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
        Text(comment.message, style = MaterialTheme.typography.bodyMedium)
        if (comment.replyText.isNotBlank()) {
            Text(
                "ردك السابق: ${comment.replyText}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
        OutlinedTextField(
            value = replyDraft,
            onValueChange = { replyDraft = it },
            label = { Text("اكتب ردًا أو اطلب اقتراحًا من AI") },
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(onClick = onSuggest) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(4.dp))
                Text("رد ذكي")
            }
            Button(onClick = { onSendReply(replyDraft) }, enabled = replyDraft.isNotBlank()) {
                Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(4.dp))
                Text("إرسال")
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onHide) {
                Icon(Icons.Rounded.VisibilityOff, contentDescription = "إخفاء أو إظهار التعليق")
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف التعليق")
            }
        }
    }
}

@Composable
private fun MessageItemCard(
    msg: PageMessage,
    onSuggest: () -> Unit,
    onSend: (String) -> Unit
) {
    var replyDraft by remember(msg.aiSuggestedReply) { mutableStateOf(msg.aiSuggestedReply) }
    GlassCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(msg.senderName, style = MaterialTheme.typography.titleSmall)
                Text(
                    MessageCategory.fromRaw(msg.category).labelAr,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Surface(
                shape = MaterialTheme.shapes.small,
                color = if (msg.withinReplyWindow) EmeraldSuccess.copy(alpha = 0.14f) else AmberWarning.copy(alpha = 0.16f)
            ) {
                Text(
                    if (msg.withinReplyWindow) "ضمن نافذة 24 ساعة" else "انتهت النافذة",
                    color = if (msg.withinReplyWindow) EmeraldSuccess else AmberWarning,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
        Text(msg.lastMessage, style = MaterialTheme.typography.bodyMedium)
        OutlinedTextField(
            value = replyDraft,
            onValueChange = { replyDraft = it },
            label = { Text("نص الرد") },
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onSuggest) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(4.dp))
                Text("اقتراح AI")
            }
            Button(
                onClick = { onSend(replyDraft) },
                enabled = msg.withinReplyWindow && replyDraft.isNotBlank()
            ) {
                Text("إرسال")
            }
        }
    }
}
