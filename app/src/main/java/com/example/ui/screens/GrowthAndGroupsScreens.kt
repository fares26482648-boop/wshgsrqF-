package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.FacebookGroupPlan
import com.example.data.FacebookPage
import com.example.data.PostDialect
import com.example.data.PublishedPost
import com.example.data.UiState
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.GlassCard
import com.example.ui.components.PermissionNoticeCard
import com.example.ui.components.StatTile
import com.example.ui.theme.AiCyan
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.FbBlue
import com.example.viewmodel.AiTextUiState

@Composable
fun GrowthScreen(
    pagesState: UiState<List<FacebookPage>>,
    publishedState: UiState<List<PublishedPost>>,
    aiTextState: AiTextUiState,
    onAnalyzeGrowth: () -> Unit,
    onOpenAiStudio: () -> Unit
) {
    val pages = (pagesState as? UiState.Success)?.data.orEmpty()
    val activePage = pages.firstOrNull { it.selected } ?: pages.firstOrNull()
    val published = (publishedState as? UiState.Success)?.data.orEmpty()
    val topPosts = published.sortedByDescending { it.likesCount + it.commentsCount + it.sharesCount }.take(3)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            PermissionNoticeCard(
                title = "نمو حقيقي وشرعي 100%",
                body = "يعتمد التطبيق على تحليل المحتوى والأوقات المثالية ومنشورات التفاعل فقط — دون أي طلبات صداقة تلقائية أو أنظمة وهمية مخالفة لسياسات Meta."
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile(
                    title = "المتابعون الحاليون",
                    value = activePage?.followersCount?.toString() ?: "—",
                    icon = Icons.Rounded.People,
                    accent = FbBlue,
                    modifier = Modifier.weight(1f)
                )
                StatTile(
                    title = "المنشورات المنشورة",
                    value = published.size.toString(),
                    icon = Icons.Rounded.TrendingUp,
                    accent = EmeraldSuccess,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        item {
            GlassCard {
                Text("تحليل النمو بالذكاء الاصطناعي", style = MaterialTheme.typography.titleMedium)
                Text(
                    "يقرأ Gemini بيانات صفحتك ومنشوراتك الحقيقية ليقترح خطة جذب متابعين حقيقية.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = onAnalyzeGrowth,
                    modifier = Modifier.fillMaxWidth().testTag("analyze_growth_btn")
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("إنشاء خطة نمو ذكية للصفحة")
                }
                if (aiTextState is AiTextUiState.Success) {
                    Text(aiTextState.text, style = MaterialTheme.typography.bodySmall)
                } else if (aiTextState is AiTextUiState.Streaming) {
                    Text(aiTextState.text, style = MaterialTheme.typography.bodySmall)
                } else if (aiTextState is AiTextUiState.Error) {
                    Text(aiTextState.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                OutlinedButton(onClick = onOpenAiStudio, modifier = Modifier.fillMaxWidth()) {
                    Text("إنشاء منشور ترويجي جديد")
                }
            }
        }

        item {
            Text("المنشورات الأكثر تفاعلًا", style = MaterialTheme.typography.titleMedium)
        }
        if (topPosts.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Rounded.TrendingUp,
                    title = "لا توجد منشورات منشورة بعد",
                    subtitle = "ستظهر هنا أعلى منشوراتك تفاعلًا بمجرد نشرها ومزامنتها عبر Graph API."
                )
            }
        } else {
            items(topPosts, key = { it.id }) { post ->
                GlassCard {
                    Text(post.content, style = MaterialTheme.typography.bodyMedium, maxLines = 3)
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text("إعجابات: ${post.likesCount}", style = MaterialTheme.typography.labelSmall, color = FbBlue)
                        Text("تعليقات: ${post.commentsCount}", style = MaterialTheme.typography.labelSmall, color = AiCyan)
                        Text("مشاركات: ${post.sharesCount}", style = MaterialTheme.typography.labelSmall, color = EmeraldSuccess)
                    }
                }
            }
        }
    }
}

@Composable
fun GroupsScreen(
    groupsState: UiState<List<FacebookGroupPlan>>,
    isBusy: Boolean,
    onAddGroup: (name: String, url: String, category: String, scheduleLabel: String, notes: String) -> Unit,
    onGenerateGroupPost: (FacebookGroupPlan, String, PostDialect) -> Unit,
    onDeleteGroup: (String) -> Unit,
    onOpenUrl: (String) -> Unit
) {
    val context = LocalContext.current
    val groups = (groupsState as? UiState.Success)?.data.orEmpty()
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("") }
    var schedule by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var draftTopic by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            PermissionNoticeCard(
                title = "توافق رسمي مع قيود Meta للجروبات",
                body = "لا توفر Meta واجهة رسمية للنشر الآلي في معظم الجروبات. يتيح لك هذا القسم تسجيل الجروبات، وتوليد محتوى مخصص مختلف لكل مجموعة بالذكاء الاصطناعي، ونسخه وفتح الجروب يدويًا بأمان."
            )
        }
        item {
            GlassCard {
                Text("إضافة جروب إلى الخطة", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("اسم الجروب") },
                    modifier = Modifier.fillMaxWidth().testTag("group_name_input"),
                    singleLine = true
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("رابط الجروب (https://www.facebook.com/groups/...)") },
                    modifier = Modifier.fillMaxWidth().testTag("group_url_input"),
                    singleLine = true
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = category,
                        onValueChange = { category = it },
                        label = { Text("التصنيف") },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = schedule,
                        onValueChange = { schedule = it },
                        label = { Text("موعد النشر") },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("ملاحظات / قواعد المجموعة") },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 2
                )
                Button(
                    onClick = {
                        onAddGroup(name, url, category, schedule, notes)
                        name = ""
                        url = ""
                        category = ""
                        schedule = ""
                        notes = ""
                    },
                    modifier = Modifier.fillMaxWidth().testTag("add_group_btn")
                ) {
                    Text("حفظ الجروب")
                }
            }
        }

        item {
            OutlinedTextField(
                value = draftTopic,
                onValueChange = { draftTopic = it },
                label = { Text("موضوع موحد لتوليد منشور مختلف لكل جروب") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
        }

        if (groups.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Rounded.Groups,
                    title = "لا توجد جروبات محفوظة",
                    subtitle = "أضف روابط جروباتك لتنظيم المحتوى وتوليد نصوص غير مكررة لكل مجتمع."
                )
            }
        } else {
            items(groups, key = { it.id }) { grp ->
                GlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(grp.groupName, style = MaterialTheme.typography.titleSmall)
                            Text(
                                listOf(grp.category, grp.targetScheduleLabel).filter { it.isNotBlank() }.joinToString(" • "),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { onDeleteGroup(grp.id) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف الجروب")
                        }
                    }
                    if (grp.draftContent.isNotBlank()) {
                        Text(grp.draftContent, style = MaterialTheme.typography.bodySmall)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                onGenerateGroupPost(
                                    grp,
                                    draftTopic.ifBlank { grp.groupName },
                                    PostDialect.EGYPTIAN_AR
                                )
                            },
                            enabled = !isBusy
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text("توليد نص")
                        }
                        if (grp.draftContent.isNotBlank()) {
                            OutlinedButton(onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("group_draft", grp.draftContent))
                            }) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(4.dp))
                                Text("نسخ")
                            }
                        }
                        OutlinedButton(onClick = { onOpenUrl(grp.groupUrl) }) {
                            Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text("فتح")
                        }
                    }
                }
            }
        }
    }
}
