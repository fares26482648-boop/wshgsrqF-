package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.ScheduleSend
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.ActivityLog
import com.example.data.AnalyticsSnapshot
import com.example.data.AutomationSettings
import com.example.data.ConnectedAccount
import com.example.data.FacebookPage
import com.example.data.OperationStatus
import com.example.data.ScheduledPost
import com.example.data.UiState
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.GlassCard
import com.example.ui.components.LineMetricChart
import com.example.ui.components.PermissionNoticeCard
import com.example.ui.components.StatTile
import com.example.ui.components.StatusBadge
import com.example.ui.theme.AiCyan
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.FbBlue
import com.example.ui.theme.RoseDanger

@Composable
fun DashboardScreen(
    accountState: UiState<List<ConnectedAccount>>,
    pagesState: UiState<List<FacebookPage>>,
    scheduledState: UiState<List<ScheduledPost>>,
    analyticsState: UiState<List<AnalyticsSnapshot>>,
    logsState: UiState<List<ActivityLog>>,
    settingsState: UiState<AutomationSettings?>,
    onConnectFacebook: () -> Unit,
    onSyncPages: () -> Unit,
    onNavigate: (String) -> Unit
) {
    val account = (accountState as? UiState.Success)?.data?.firstOrNull()
    val pages = (pagesState as? UiState.Success)?.data.orEmpty()
    val activePage = pages.firstOrNull { it.selected } ?: pages.firstOrNull()
    val scheduled = (scheduledState as? UiState.Success)?.data.orEmpty()
    val analytics = (analyticsState as? UiState.Success)?.data?.firstOrNull()
    val logs = (logsState as? UiState.Success)?.data.orEmpty()
    val settings = (settingsState as? UiState.Success)?.data

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Active Page Hero Card
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = Color(0xFF0C1B33),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Image(
                        painter = painterResource(R.drawable.fb_ai_hero_banner_1798535221229),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        alpha = 0.35f,
                        modifier = Modifier.matchParentSize()
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(Color(0xE60B192C), Color(0xCC1877F2))
                                )
                            )
                    )
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (!activePage?.pictureUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = activePage?.pictureUrl,
                                    contentDescription = activePage?.pageName,
                                    modifier = Modifier
                                        .size(54.dp)
                                        .clip(CircleShape),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(54.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.18f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Link,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = activePage?.pageName ?: "لم يتم ربط صفحة بعد",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = Color.White
                                )
                                Text(
                                    text = when {
                                        account == null -> "حالة الاتصال: غير متصل بـ Meta OAuth"
                                        account.connectionStatus == "CONNECTED" -> "متصل رسميًا عبر Meta Graph API"
                                        else -> "حالة الاتصال: ${account.connectionStatus}"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFDBEAFE)
                                )
                            }
                        }

                        if (settings?.globalAutomationPaused == true) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = RoseDanger.copy(alpha = 0.9f)
                            ) {
                                Text(
                                    text = "تم إيقاف جميع المهام التلقائية (وضع الإيقاف الطارئ)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onConnectFacebook,
                                colors = ButtonDefaults.buttonColors(containerColor = Color.White),
                                modifier = Modifier.testTag("hero_connect_fb_button")
                            ) {
                                Text(
                                    text = if (account == null) "ربط Facebook الرسمي" else "إعادة الاتصال",
                                    color = FbBlue,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (account != null) {
                                OutlinedButton(
                                    onClick = onSyncPages,
                                    modifier = Modifier.testTag("hero_sync_pages_button")
                                ) {
                                    Icon(
                                        Icons.Rounded.Sync,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.size(4.dp))
                                    Text("مزامنة", color = Color.White)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Honest permission / connection banner if not connected
        if (activePage == null) {
            item {
                PermissionNoticeCard(
                    title = "لا توجد بيانات صفحة حقيقية معروضة",
                    body = "التزامًا بالدقة، لا يعرض التطبيق أي أرقام أو متابعين افتراضيين. اضبط رابط السيرفر السحابي (Cloud Run) واربط حساب Facebook Business عبر Meta OAuth 2.0 الرسمي لجلب صفحاتك وإحصائياتك الحقيقية.",
                    actionLabel = "إعداد الاتصال",
                    onAction = { onNavigate("settings") }
                )
            }
        }

        // Real KPI Grid
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile(
                    title = "المتابعون",
                    value = activePage?.followersCount?.toString() ?: "—",
                    subtitle = if (activePage != null) "بيانات رسمية" else "اربط صفحة",
                    icon = Icons.Rounded.People,
                    accent = FbBlue,
                    modifier = Modifier.weight(1f)
                )
                StatTile(
                    title = "مجدولة للنشر",
                    value = scheduled.count { it.status == "SCHEDULED" }.toString(),
                    subtitle = "في Firestore",
                    icon = Icons.Rounded.ScheduleSend,
                    accent = AiCyan,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile(
                    title = "معدل التفاعل",
                    value = if (analytics != null && analytics.insightsPermissionAvailable)
                        "${analytics.engagementRate}%" else "—",
                    subtitle = if (analytics?.insightsPermissionAvailable == true) "من Insights" else "يتطلب read_insights",
                    icon = Icons.Rounded.TrendingUp,
                    accent = EmeraldSuccess,
                    modifier = Modifier.weight(1f)
                )
                StatTile(
                    title = "منشورات منشورة",
                    value = scheduled.count { it.status == "PUBLISHED" }.toString(),
                    subtitle = "عبر Graph API",
                    icon = Icons.Rounded.BarChart,
                    accent = AmberWarning,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Quick Actions Grid
        item {
            Text(
                text = "إجراءات سريعة",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickActionChip("النشر التلقائي", Icons.Rounded.ScheduleSend, Modifier.weight(1f)) {
                    onNavigate("autopublish")
                }
                QuickActionChip("مساعد AI", Icons.Rounded.AutoAwesome, Modifier.weight(1f)) {
                    onNavigate("ai")
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickActionChip("التعليقات والرسائل", Icons.Rounded.ChatBubbleOutline, Modifier.weight(1f)) {
                    onNavigate("inbox")
                }
                QuickActionChip("الجروبات والنمو", Icons.Rounded.Groups, Modifier.weight(1f)) {
                    onNavigate("groups")
                }
            }
        }

        // Real Chart (only rendered when real Meta Insights exist)
        item {
            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("أداء الوصول الأسبوعي", style = MaterialTheme.typography.titleMedium)
                    FilledTonalButton(onClick = { onNavigate("analytics") }) {
                        Text("التفاصيل")
                    }
                }
                val values = analytics?.seriesValues.orEmpty()
                if (values.isNotEmpty() && analytics?.insightsPermissionAvailable == true) {
                    LineMetricChart(values = values)
                } else {
                    Text(
                        text = "لا توجد إحصائيات Insights مزامنة بعد. اربط صفحة بصلاحية read_insights لعرض الرسم البياني الحقيقي للوصول.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Recent Activity Logs
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("أحدث العمليات", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "عرض السجل الكامل",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clickable { onNavigate("logs") }
                        .padding(vertical = 8.dp, horizontal = 4.dp)
                )
            }
        }

        if (logs.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Rounded.ScheduleSend,
                    title = "لا توجد عمليات مسجلة بعد",
                    subtitle = "عند جدولة منشور أو مزامنة صفحة سيظهر كل حدث وحالته هنا فورًا.",
                    actionLabel = "إنشاء أول منشور",
                    onAction = { onNavigate("autopublish") }
                )
            }
        } else {
            items(logs.take(4), key = { it.id }) { log ->
                GlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(log.action, style = MaterialTheme.typography.titleSmall)
                            if (log.pageName.isNotBlank()) {
                                Text(
                                    text = "${log.pageName} • ${log.postCreatedAtLabel}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        StatusBadge(OperationStatus.fromRaw(log.status))
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickActionChip(
    label: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .height(58.dp)
            .clickable(onClick = onClick)
            .testTag("quick_$label"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            }
            Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}
