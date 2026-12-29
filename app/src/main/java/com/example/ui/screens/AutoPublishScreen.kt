package com.example.ui.screens

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Publish
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.AutomationSettings
import com.example.data.FacebookPage
import com.example.data.GeneratedPostResult
import com.example.data.OperationStatus
import com.example.data.PostDialect
import com.example.data.PostType
import com.example.data.ScheduledPost
import com.example.data.UiState
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.GlassCard
import com.example.ui.components.StatusBadge
import java.util.Calendar
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AutoPublishScreen(
    pagesState: UiState<List<FacebookPage>>,
    scheduledState: UiState<List<ScheduledPost>>,
    settingsState: UiState<AutomationSettings?>,
    aiPostResult: GeneratedPostResult?,
    isBusy: Boolean,
    onGenerateAiPost: (topic: String, dialect: PostDialect, type: PostType) -> Unit,
    onTogglePageAutoPublish: (pageDocId: String, enabled: Boolean) -> Unit,
    onSchedulePost: (
        content: String,
        postType: PostType,
        dialect: PostDialect,
        hashtags: String,
        imageUrl: String,
        scheduledDate: String,
        scheduledTime: String,
        scheduledForEpochMs: Long,
        dailyLimit: Long,
        publishImmediately: Boolean
    ) -> Unit,
    onPublishNow: (String) -> Unit,
    onCancelPost: (String, String) -> Unit,
    onDeletePost: (String) -> Unit,
    onOpenUrl: (String) -> Unit
) {
    val context = LocalContext.current
    val pages = (pagesState as? UiState.Success)?.data.orEmpty()
    val activePage = pages.firstOrNull { it.selected } ?: pages.firstOrNull()
    val posts = (scheduledState as? UiState.Success)?.data.orEmpty()
    val settings = (settingsState as? UiState.Success)?.data

    var topic by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var hashtags by remember { mutableStateOf("") }
    var imageUrl by remember { mutableStateOf("") }
    var pickedPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var postType by remember { mutableStateOf(PostType.TEXT) }
    var dialect by remember { mutableStateOf(PostDialect.EGYPTIAN_AR) }
    var dailyLimit by remember { mutableFloatStateOf((settings?.dailyPostLimit ?: 3L).toFloat()) }
    var showPreview by remember { mutableStateOf(false) }

    val cal = remember { Calendar.getInstance().apply { add(Calendar.HOUR_OF_DAY, 2) } }
    var scheduledDate by remember {
        mutableStateOf(
            String.format(
                Locale.US,
                "%04d-%02d-%02d",
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH) + 1,
                cal.get(Calendar.DAY_OF_MONTH)
            )
        )
    }
    var scheduledTime by remember {
        mutableStateOf(
            String.format(Locale.US, "%02d:%02d", cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
        )
    }
    var scheduledEpochMs by remember { mutableStateOf(cal.timeInMillis) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pickedPhotoUri = uri
            postType = PostType.IMAGE
        }
    }

    LaunchedEffect(aiPostResult) {
        if (aiPostResult != null) {
            content = buildString {
                if (aiPostResult.headline.isNotBlank()) appendLine(aiPostResult.headline)
                append(aiPostResult.content)
            }
            hashtags = aiPostResult.hashtags
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Active Page & Auto-Publish Toggle
        item {
            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("النشر التلقائي السحابي", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = activePage?.let { "الصفحة المستهدفة: ${it.pageName}" }
                                ?: "لا توجد صفحة مربوطة — يمكنك حفظ المسودات والجدولة بعد ربط Facebook",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (activePage != null) {
                        Switch(
                            checked = activePage.autoPublishEnabled,
                            onCheckedChange = { onTogglePageAutoPublish(activePage.id, it) },
                            modifier = Modifier.testTag("toggle_auto_publish_switch")
                        )
                    }
                }
            }
        }

        // Composer Card
        item {
            GlassCard {
                Text("إنشاء وجدولة منشور", style = MaterialTheme.typography.titleMedium)

                // Post type chips
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PostType.entries.forEach { t ->
                        FilterChip(
                            selected = postType == t,
                            onClick = { postType = t },
                            label = { Text(t.labelAr) }
                        )
                    }
                }

                // Dialect chips
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PostDialect.entries.forEach { d ->
                        FilterChip(
                            selected = dialect == d,
                            onClick = { dialect = d },
                            label = { Text(d.labelAr) }
                        )
                    }
                }

                // AI Quick Draft row
                OutlinedTextField(
                    value = topic,
                    onValueChange = { topic = it },
                    label = { Text("فكرة المنشور للذكاء الاصطناعي") },
                    placeholder = { Text("مثال: عرض خصم 20% بمناسبة الصيف") },
                    modifier = Modifier.fillMaxWidth().testTag("ai_topic_input"),
                    singleLine = true
                )
                OutlinedButton(
                    onClick = { onGenerateAiPost(topic, dialect, postType) },
                    modifier = Modifier.fillMaxWidth().testTag("generate_post_ai_button")
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("إنشاء المنشور والهاشتاجات بـ Gemini")
                }

                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("نص المنشور") },
                    modifier = Modifier.fillMaxWidth().height(130.dp).testTag("post_content_input"),
                    maxLines = 7
                )
                OutlinedTextField(
                    value = hashtags,
                    onValueChange = { hashtags = it },
                    label = { Text("الهاشتاجات") },
                    modifier = Modifier.fillMaxWidth().testTag("post_hashtags_input"),
                    singleLine = true
                )

                // Image URL for real Graph API photo publish + Zero-permission Photo Picker preview
                OutlinedTextField(
                    value = imageUrl,
                    onValueChange = { imageUrl = it },
                    label = { Text("رابط صورة عامة HTTPS (للنشر الرسمي على Facebook)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.testTag("pick_photo_button")
                    ) {
                        Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("اختيار صورة من الجهاز")
                    }
                }
                if (pickedPhotoUri != null || imageUrl.startsWith("https://")) {
                    AsyncImage(
                        model = pickedPhotoUri ?: imageUrl,
                        contentDescription = "معاينة الصورة",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(170.dp)
                            .clip(RoundedCornerShape(14.dp))
                    )
                }

                // Date & Time pickers
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            DatePickerDialog(
                                context,
                                { _, y, m, d ->
                                    cal.set(y, m, d)
                                    scheduledDate = String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d)
                                    scheduledEpochMs = cal.timeInMillis
                                },
                                cal.get(Calendar.YEAR),
                                cal.get(Calendar.MONTH),
                                cal.get(Calendar.DAY_OF_MONTH)
                            ).show()
                        },
                        modifier = Modifier.weight(1f).testTag("pick_date_button")
                    ) {
                        Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(4.dp))
                        Text(scheduledDate)
                    }
                    OutlinedButton(
                        onClick = {
                            TimePickerDialog(
                                context,
                                { _, h, min ->
                                    cal.set(Calendar.HOUR_OF_DAY, h)
                                    cal.set(Calendar.MINUTE, min)
                                    scheduledTime = String.format(Locale.US, "%02d:%02d", h, min)
                                    scheduledEpochMs = cal.timeInMillis
                                },
                                cal.get(Calendar.HOUR_OF_DAY),
                                cal.get(Calendar.MINUTE),
                                true
                            ).show()
                        },
                        modifier = Modifier.weight(1f).testTag("pick_time_button")
                    ) {
                        Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(4.dp))
                        Text(scheduledTime)
                    }
                }

                Column {
                    Text(
                        text = "عدد المنشورات اليومية المسموح بها: ${dailyLimit.toInt()}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Slider(
                        value = dailyLimit,
                        onValueChange = { dailyLimit = it },
                        valueRange = 1f..10f,
                        steps = 8
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { showPreview = true },
                        modifier = Modifier.weight(1f).testTag("preview_post_button")
                    ) {
                        Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("معاينة")
                    }
                    Button(
                        onClick = {
                            onSchedulePost(
                                content, postType, dialect, hashtags, imageUrl,
                                scheduledDate, scheduledTime, scheduledEpochMs,
                                dailyLimit.toLong(), false
                            )
                        },
                        enabled = !isBusy,
                        modifier = Modifier.weight(1f).testTag("schedule_post_button")
                    ) {
                        Text("جدولة")
                    }
                }
                Button(
                    onClick = {
                        onSchedulePost(
                            content, postType, dialect, hashtags, imageUrl,
                            scheduledDate, scheduledTime, System.currentTimeMillis(),
                            dailyLimit.toLong(), true
                        )
                    },
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth().testTag("publish_now_button")
                ) {
                    Icon(Icons.Rounded.Publish, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("نشر فوري على صفحة Facebook")
                }
            }
        }

        // Scheduled Queue List
        item {
            Text("قائمة المنشورات المجدولة والمنشورة", style = MaterialTheme.typography.titleMedium)
        }
        if (posts.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Rounded.Schedule,
                    title = "لا توجد منشورات في الجدول",
                    subtitle = "اكتب منشورًا أو أنشئه بالذكاء الاصطناعي ثم اضغط جدولة ليقوم Cloud Run بنشره تلقائيًا."
                )
            }
        } else {
            items(posts, key = { it.id }) { post ->
                val status = OperationStatus.fromRaw(post.status)
                GlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(post.pageName, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${post.scheduledDate} • ${post.scheduledTime} • ${PostType.fromRaw(post.postType).labelAr}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusBadge(status)
                    }
                    Text(post.content, style = MaterialTheme.typography.bodyMedium, maxLines = 4)
                    if (post.errorMessage.isNotBlank()) {
                        Text(
                            text = "سبب الفشل: ${post.errorMessage}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (status == OperationStatus.SCHEDULED || status == OperationStatus.PENDING || status == OperationStatus.FAILED) {
                            OutlinedButton(onClick = { onPublishNow(post.id) }) {
                                Text("نشر الآن")
                            }
                            TextButton(onClick = { onCancelPost(post.id, post.pageName) }) {
                                Text("إلغاء")
                            }
                        }
                        if (post.publishedPermalink.isNotBlank()) {
                            OutlinedButton(onClick = { onOpenUrl(post.publishedPermalink) }) {
                                Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(4.dp))
                                Text("عرض الرابط")
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = { onDeletePost(post.id) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف المنشور")
                        }
                    }
                }
            }
        }
    }

    if (showPreview) {
        AlertDialog(
            onDismissRequest = { showPreview = false },
            title = { Text("معاينة المنشور قبل التفعيل") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(activePage?.pageName ?: "صفحة الأعمال", style = MaterialTheme.typography.titleSmall)
                    Text(content.ifBlank { "لا يوجد محتوى بعد." }, style = MaterialTheme.typography.bodyMedium)
                    if (hashtags.isNotBlank()) {
                        Text(hashtags, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
                    }
                    Text(
                        "الموعد: $scheduledDate الساعة $scheduledTime",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showPreview = false }) { Text("إغلاق") }
            }
        )
    }
}
