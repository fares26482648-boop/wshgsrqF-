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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PauseCircleOutline
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.ActivityLog
import com.example.data.AnalyticsSnapshot
import com.example.data.AutomationSettings
import com.example.data.ConnectedAccount
import com.example.data.FacebookPage
import com.example.data.OperationStatus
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
fun AnalyticsScreen(
    pagesState: UiState<List<FacebookPage>>,
    analyticsState: UiState<List<AnalyticsSnapshot>>,
    isBusy: Boolean,
    onSyncAnalytics: (String) -> Unit
) {
    var period by remember { mutableStateOf("WEEK") }
    val pages = (pagesState as? UiState.Success)?.data.orEmpty()
    val activePage = pages.firstOrNull { it.selected } ?: pages.firstOrNull()
    val snapshot = (analyticsState as? UiState.Success)?.data
        ?.firstOrNull { it.period == period && (activePage == null || it.pageId == activePage.pageId) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("لوحة الإحصائيات الحقيقية", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = period == "WEEK", onClick = { period = "WEEK" }, label = { Text("أسبوعي") })
                        FilterChip(selected = period == "MONTH", onClick = { period = "MONTH" }, label = { Text("شهري") })
                    }
                }
                Button(
                    onClick = { onSyncAnalytics(period) },
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth().testTag("sync_analytics_btn")
                ) {
                    Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("تحديث الإحصائيات من Meta Insights")
                }
            }
        }

        if (snapshot == null || !snapshot.insightsPermissionAvailable) {
            item {
                PermissionNoticeCard(
                    title = "لا توجد إحصائيات مزامنة بعد",
                    body = "يتطلب عرض الوصول والانطباعات ومعدل التفاعل الفعلي ربط الصفحة وتفعيل صلاحية read_insights من Meta Developer. لا يعرض التطبيق أرقامًا افتراضية على أنها حقيقية."
                )
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile(
                    title = "المتابعون",
                    value = activePage?.followersCount?.toString() ?: snapshot?.followersCount?.toString() ?: "—",
                    icon = Icons.Rounded.People,
                    accent = FbBlue,
                    modifier = Modifier.weight(1f)
                )
                StatTile(
                    title = "الوصول",
                    value = snapshot?.takeIf { it.insightsPermissionAvailable }?.reachCount?.toString() ?: "—",
                    icon = Icons.Rounded.Visibility,
                    accent = AiCyan,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile(
                    title = "معدل التفاعل",
                    value = snapshot?.takeIf { it.insightsPermissionAvailable }?.let { "${it.engagementRate}%" } ?: "—",
                    icon = Icons.Rounded.TrendingUp,
                    accent = EmeraldSuccess,
                    modifier = Modifier.weight(1f)
                )
                StatTile(
                    title = "الانطباعات",
                    value = snapshot?.takeIf { it.insightsPermissionAvailable }?.impressionsCount?.toString() ?: "—",
                    icon = Icons.Rounded.BarChart,
                    accent = AmberWarning,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        item {
            GlassCard {
                Text(
                    if (period == "WEEK") "منحنى الوصول خلال الأسبوع" else "منحنى الوصول خلال الشهر",
                    style = MaterialTheme.typography.titleMedium
                )
                val vals = snapshot?.seriesValues.orEmpty()
                if (vals.isNotEmpty() && snapshot?.insightsPermissionAvailable == true) {
                    LineMetricChart(values = vals)
                } else {
                    Text(
                        "بانتظار مزامنة بيانات Insights الحقيقية من صفحة Facebook.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun ActivityLogsScreen(
    logsState: UiState<List<ActivityLog>>,
    onOpenUrl: (String) -> Unit
) {
    val allLogs = (logsState as? UiState.Success)?.data.orEmpty()
    var filterStatus by remember { mutableStateOf<String?>(null) }
    val filtered = if (filterStatus == null) allLogs else allLogs.filter { it.status == filterStatus }

    Column(modifier = Modifier.fillMaxSize()) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                FilterChip(selected = filterStatus == null, onClick = { filterStatus = null }, label = { Text("الكل") })
            }
            items(
                listOf(
                    OperationStatus.PENDING,
                    OperationStatus.SCHEDULED,
                    OperationStatus.PUBLISHED,
                    OperationStatus.FAILED,
                    OperationStatus.CANCELLED
                )
            ) { st ->
                FilterChip(
                    selected = filterStatus == st.name,
                    onClick = { filterStatus = st.name },
                    label = { Text(st.labelAr) }
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (filtered.isEmpty()) {
                item {
                    EmptyStatePanel(
                        icon = Icons.Rounded.History,
                        title = "لا توجد سجلات مطابقة",
                        subtitle = "يُسجَّل هنا كل حدث إنشاء وجدولة ونشر وسبب الفشل عند حدوثه."
                    )
                }
            } else {
                items(filtered, key = { it.id }) { log ->
                    GlassCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(log.action, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            StatusBadge(OperationStatus.fromRaw(log.status))
                        }
                        Text(
                            text = buildString {
                                if (log.pageName.isNotBlank()) append("الصفحة: ${log.pageName} • ")
                                if (log.postType.isNotBlank()) append("النوع: ${log.postType} • ")
                                append("الإنشاء: ${log.postCreatedAtLabel}")
                                if (log.publishedAtLabel.isNotBlank()) append(" • النشر: ${log.publishedAtLabel}")
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (log.reason.isNotBlank()) {
                            Text(
                                "سبب الفشل: ${log.reason}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        if (log.permalink.isNotBlank()) {
                            OutlinedButton(onClick = { onOpenUrl(log.permalink) }) {
                                Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(4.dp))
                                Text("رابط المنشور")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(
    accountState: UiState<List<ConnectedAccount>>,
    pagesState: UiState<List<FacebookPage>>,
    settingsState: UiState<AutomationSettings?>,
    darkMode: Boolean,
    arabicRtl: Boolean,
    isBusy: Boolean,
    onConnectFacebook: () -> Unit,
    onDisconnectFacebook: () -> Unit,
    onSyncPages: () -> Unit,
    onSelectPage: (String) -> Unit,
    onUpdateSettings: (Map<String, Any>, String?) -> Unit,
    onToggleDarkMode: (Boolean) -> Unit,
    onToggleArabicRtl: (Boolean) -> Unit,
    onSignOut: () -> Unit
) {
    val account = (accountState as? UiState.Success)?.data?.firstOrNull()
    val pages = (pagesState as? UiState.Success)?.data.orEmpty()
    val settings = (settingsState as? UiState.Success)?.data

    var backendUrl by remember(settings?.backendBaseUrl) { mutableStateOf(settings?.backendBaseUrl.orEmpty()) }
    var metaAppId by remember(settings?.metaAppId) { mutableStateOf(settings?.metaAppId.orEmpty()) }
    var businessInfo by remember(settings?.businessInfo) { mutableStateOf(settings?.businessInfo.orEmpty()) }
    var faqRules by remember(settings?.faqRules) { mutableStateOf(settings?.faqRules.orEmpty()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Emergency Kill Switch
        item {
            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.PauseCircleOutline, contentDescription = null, tint = RoseDanger)
                        Column {
                            Text("إيقاف جميع المهام التلقائية", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "مفتاح الأمان لإيقاف النشر والرد التلقائي فورًا على السيرفر",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = settings?.globalAutomationPaused == true,
                        onCheckedChange = {
                            onUpdateSettings(mapOf("globalAutomationPaused" to it), if (it) "تم إيقاف جميع المهام التلقائية." else "تم استئناف الأتمتة.")
                        },
                        modifier = Modifier.testTag("kill_switch_toggle")
                    )
                }
            }
        }

        // Official Meta OAuth Account Card
        item {
            GlassCard {
                Text("ربط Facebook الرسمي (OAuth 2.0)", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = if (account == null) "الحالة: غير متصل"
                    else "الحساب: ${account.fbUserName} • الحالة: ${account.connectionStatus}",
                    style = MaterialTheme.typography.bodySmall
                )
                if (account != null && account.missingScopes.isNotEmpty()) {
                    Text(
                        text = "صلاحيات Meta مفقودة: ${account.missingScopes.joinToString(", ")}",
                        style = MaterialTheme.typography.labelSmall,
                        color = AmberWarning
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onConnectFacebook,
                        enabled = !isBusy,
                        modifier = Modifier.weight(1f).testTag("settings_connect_fb_btn")
                    ) {
                        Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(4.dp))
                        Text(if (account == null) "ربط الحساب" else "إعادة الاتصال")
                    }
                    if (account != null) {
                        OutlinedButton(onClick = onSyncPages, modifier = Modifier.weight(1f)) {
                            Text("تحديث الصفحات")
                        }
                    }
                }
                if (account != null) {
                    OutlinedButton(
                        onClick = onDisconnectFacebook,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = RoseDanger),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("فصل حساب Facebook وحذف الرموز")
                    }
                }
            }
        }

        // Managed Pages Selector
        if (pages.isNotEmpty()) {
            item {
                GlassCard {
                    Text("الصفحات المُدارة (${pages.size})", style = MaterialTheme.typography.titleMedium)
                    pages.forEach { p ->
                        FilterChip(
                            selected = p.selected,
                            onClick = { onSelectPage(p.id) },
                            label = { Text("${p.pageName} (${p.followersCount} متابع)") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        // Cloud Run Backend & Meta App ID (NO App Secret in Android!)
        item {
            GlassCard {
                Text("إعدادات السيرفر السحابي (Cloud Run)", style = MaterialTheme.typography.titleMedium)
                Text(
                    "لأقصى درجات الأمان، يُحفظ Meta App Secret ورموز الوصول المشفرة على السيرفر فقط، ولا يتم تخزين أي سر داخل تطبيق Android.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = backendUrl,
                    onValueChange = { backendUrl = it },
                    label = { Text("رابط Cloud Run HTTPS") },
                    placeholder = { Text("https://your-service.run.app") },
                    modifier = Modifier.fillMaxWidth().testTag("backend_url_input"),
                    singleLine = true
                )
                OutlinedTextField(
                    value = metaAppId,
                    onValueChange = { metaAppId = it },
                    label = { Text("Meta App ID (عام)") },
                    modifier = Modifier.fillMaxWidth().testTag("meta_app_id_input"),
                    singleLine = true
                )
                Button(
                    onClick = {
                        val map = mutableMapOf<String, Any>()
                        if (backendUrl.isNotBlank()) map["backendBaseUrl"] = backendUrl.trim()
                        if (metaAppId.isNotBlank()) map["metaAppId"] = metaAppId.trim()
                        if (map.isNotEmpty()) onUpdateSettings(map, "تم حفظ إعدادات السيرفر بنجاح.")
                    },
                    modifier = Modifier.fillMaxWidth().testTag("save_backend_settings_btn")
                ) {
                    Text("حفظ إعدادات الربط")
                }
            }
        }

        // AI & Business Knowledge
        item {
            GlassCard {
                Text("إعدادات Gemini وقاعدة الأسئلة المتكررة", style = MaterialTheme.typography.titleMedium)
                Text(
                    "وضع الذكاء الاصطناعي: Firebase AI Logic (بدون الحاجة لمفتاح GEMINI_API_KEY على الهاتف).",
                    style = MaterialTheme.typography.labelSmall,
                    color = EmeraldSuccess
                )
                OutlinedTextField(
                    value = businessInfo,
                    onValueChange = { businessInfo = it },
                    label = { Text("وصف النشاط التجاري والمنتجات") },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 4
                )
                OutlinedTextField(
                    value = faqRules,
                    onValueChange = { faqRules = it },
                    label = { Text("قواعد الرد على الأسئلة المتكررة (الأسعار/الشحن/المواعيد)") },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 4
                )
                Button(
                    onClick = {
                        onUpdateSettings(
                            mapOf("businessInfo" to businessInfo.trim(), "faqRules" to faqRules.trim()),
                            "تم حفظ معلومات النشاط وقواعد الذكاء الاصطناعي."
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("حفظ إعدادات الذكاء الاصطناعي")
                }
            }
        }

        // Appearance, Language & Notifications
        item {
            GlassCard {
                Text("المظهر واللغة والإشعارات", style = MaterialTheme.typography.titleMedium)
                SettingSwitchRow("الوضع الداكن", darkMode, onToggleDarkMode)
                SettingSwitchRow("اللغة العربية (RTL)", arabicRtl, onToggleArabicRtl)
                SettingSwitchRow("تفعيل الإشعارات", settings?.notificationsEnabled != false) {
                    onUpdateSettings(mapOf("notificationsEnabled" to it), null)
                }
            }
        }

        // Sign Out
        item {
            OutlinedButton(
                onClick = onSignOut,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = RoseDanger),
                modifier = Modifier.fillMaxWidth().testTag("sign_out_button")
            ) {
                Icon(Icons.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text("تسجيل الخروج من الحساب")
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
