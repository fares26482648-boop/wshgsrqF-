package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.ScheduleSend
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.auth.authStateFlow
import com.example.auth.signOutUser
import com.example.core.ThemePreferences
import com.example.core.configureAppCheck
import com.example.ui.components.NoticeBanner
import com.example.ui.screens.ActivityLogsScreen
import com.example.ui.screens.AiAssistantScreen
import com.example.ui.screens.AnalyticsScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.AutoPublishScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.GrowthScreen
import com.example.ui.screens.GroupsScreen
import com.example.ui.screens.InboxScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.FacebookAiManagerTheme
import com.example.viewmodel.MainViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val oauthCallbackUri = MutableStateFlow<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // STEP 1: Mandatory App Check configuration with launch intent before any UI or ViewModels
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        captureOAuthUri(intent)

        setContent {
            val themePrefs = remember { ThemePreferences(applicationContext) }
            val darkMode by themePrefs.darkModeFlow.collectAsStateWithLifecycle(initialValue = false)
            val arabicRtl by themePrefs.arabicRtlFlow.collectAsStateWithLifecycle(initialValue = true)
            val pendingCallback by oauthCallbackUri.collectAsStateWithLifecycle()

            FacebookAiManagerTheme(darkTheme = darkMode, rtl = arabicRtl) {
                AppRoot(
                    darkMode = darkMode,
                    arabicRtl = arabicRtl,
                    oauthCallbackUri = pendingCallback,
                    onConsumeOAuthUri = { oauthCallbackUri.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureOAuthUri(intent)
    }

    private fun captureOAuthUri(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme == "fbaimanager" && data.host == "oauth") {
            oauthCallbackUri.value = data
        }
    }
}

private data class DrawerNavItem(val route: String, val label: String, val icon: ImageVector)

private val drawerItems = listOf(
    DrawerNavItem("dashboard", "الرئيسية", Icons.Rounded.Dashboard),
    DrawerNavItem("autopublish", "النشر التلقائي والجدولة", Icons.Rounded.ScheduleSend),
    DrawerNavItem("ai", "مساعد الذكاء الاصطناعي", Icons.Rounded.AutoAwesome),
    DrawerNavItem("inbox", "التعليقات والرسائل", Icons.Rounded.ChatBubbleOutline),
    DrawerNavItem("growth", "نمو الصفحة والمتابعون", Icons.Rounded.TrendingUp),
    DrawerNavItem("groups", "إدارة الجروبات", Icons.Rounded.Groups),
    DrawerNavItem("analytics", "لوحة الإحصائيات", Icons.Rounded.BarChart),
    DrawerNavItem("logs", "سجل العمليات", Icons.Rounded.History),
    DrawerNavItem("settings", "الإعدادات وربط Facebook", Icons.Rounded.Settings),
)

@Composable
private fun AppRoot(
    darkMode: Boolean,
    arabicRtl: Boolean,
    oauthCallbackUri: Uri?,
    onConsumeOAuthUri: () -> Unit
) {
    val auth = remember { Firebase.auth }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            val context = LocalContext.current
            val vm: MainViewModel = viewModel(
                key = user.uid,
                factory = MainViewModel.provideFactory(context, user.uid)
            )
            MainAuthenticatedShell(
                vm = vm,
                darkMode = darkMode,
                arabicRtl = arabicRtl,
                oauthCallbackUri = oauthCallbackUri,
                onConsumeOAuthUri = onConsumeOAuthUri
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainAuthenticatedShell(
    vm: MainViewModel,
    darkMode: Boolean,
    arabicRtl: Boolean,
    oauthCallbackUri: Uri?,
    onConsumeOAuthUri: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var currentRoute by remember { mutableStateOf("dashboard") }
    var inboxTab by remember { mutableStateOf(0) }

    val accounts by vm.connectedAccounts.collectAsStateWithLifecycle()
    val pages by vm.pages.collectAsStateWithLifecycle()
    val scheduled by vm.scheduledPosts.collectAsStateWithLifecycle()
    val published by vm.publishedPosts.collectAsStateWithLifecycle()
    val comments by vm.comments.collectAsStateWithLifecycle()
    val messages by vm.messages.collectAsStateWithLifecycle()
    val analytics by vm.analytics.collectAsStateWithLifecycle()
    val logs by vm.activityLogs.collectAsStateWithLifecycle()
    val groups by vm.groups.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val notice by vm.notice.collectAsStateWithLifecycle()
    val isBusy by vm.isBusy.collectAsStateWithLifecycle()
    val aiPostResult by vm.aiPostResult.collectAsStateWithLifecycle()
    val aiTextState by vm.aiTextState.collectAsStateWithLifecycle()
    val aiImageState by vm.aiImageState.collectAsStateWithLifecycle()
    val pendingOAuthUrl by vm.pendingOAuthUrl.collectAsStateWithLifecycle()

    LaunchedEffect(pendingOAuthUrl) {
        val url = pendingOAuthUrl ?: return@LaunchedEffect
        vm.consumePendingOAuthUrl()
        vm.openExternalUrl(context, url)
    }

    LaunchedEffect(oauthCallbackUri) {
        val uri = oauthCallbackUri ?: return@LaunchedEffect
        onConsumeOAuthUri()
        vm.handleOAuthCallbackUri(uri)
    }

    BackHandler(enabled = currentRoute != "dashboard" || drawerState.isOpen) {
        if (drawerState.isOpen) {
            scope.launch { drawerState.close() }
        } else {
            currentRoute = "dashboard"
        }
    }

    val routeTitle = drawerItems.firstOrNull { it.route == currentRoute }?.label ?: "Facebook AI Manager"

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet {
                Column(modifier = Modifier.padding(16.dp).windowInsetsPadding(WindowInsets.safeDrawing)) {
                    Text("Facebook AI Manager", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                    Text(
                        "إدارة ذكية ورسمية لصفحات الأعمال",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                HorizontalDivider()
                Spacer(Modifier.height(8.dp))
                drawerItems.forEach { item ->
                    NavigationDrawerItem(
                        icon = { Icon(item.icon, contentDescription = item.label) },
                        label = { Text(item.label) },
                        selected = currentRoute == item.route,
                        onClick = {
                            currentRoute = item.route
                            scope.launch { drawerState.close() }
                        },
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                    )
                }
            }
        }
    ) {
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                TopAppBar(
                    title = { Text(routeTitle, style = MaterialTheme.typography.titleLarge) },
                    navigationIcon = {
                        IconButton(
                            onClick = { scope.launch { drawerState.open() } },
                            modifier = Modifier.testTag("open_drawer_button")
                        ) {
                            Icon(Icons.Rounded.Menu, contentDescription = "فتح القائمة الجانبية")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )
            },
            bottomBar = {
                NavigationBar(windowInsets = WindowInsets.navigationBars) {
                    val bottomItems = listOf(
                        DrawerNavItem("dashboard", "الرئيسية", Icons.Rounded.Dashboard),
                        DrawerNavItem("autopublish", "النشر", Icons.Rounded.ScheduleSend),
                        DrawerNavItem("ai", "الذكاء", Icons.Rounded.AutoAwesome),
                        DrawerNavItem("inbox", "الرسائل", Icons.Rounded.ChatBubbleOutline),
                        DrawerNavItem("settings", "الإعدادات", Icons.Rounded.Settings)
                    )
                    bottomItems.forEach { item ->
                        NavigationBarItem(
                            selected = currentRoute == item.route,
                            onClick = { currentRoute = item.route },
                            icon = { Icon(item.icon, contentDescription = item.label) },
                            label = { Text(item.label, maxLines = 1) },
                            modifier = Modifier.testTag("nav_${item.route}")
                        )
                    }
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                AnimatedVisibility(visible = notice != null) {
                    notice?.let { NoticeBanner(it, onDismiss = { vm.clearNotice() }) }
                }
                Box(modifier = Modifier.weight(1f)) {
                    when (currentRoute) {
                        "dashboard" -> DashboardScreen(
                            accountState = accounts,
                            pagesState = pages,
                            scheduledState = scheduled,
                            analyticsState = analytics,
                            logsState = logs,
                            settingsState = settings,
                            onConnectFacebook = { vm.startFacebookLogin() },
                            onSyncPages = { vm.syncPages() },
                            onNavigate = { route -> currentRoute = route }
                        )
                        "autopublish" -> AutoPublishScreen(
                            pagesState = pages,
                            scheduledState = scheduled,
                            settingsState = settings,
                            aiPostResult = aiPostResult,
                            isBusy = isBusy,
                            onGenerateAiPost = { t, d, p -> vm.generateAiPost(t, d, p) },
                            onTogglePageAutoPublish = { id, en -> vm.togglePageAutoPublish(id, en) },
                            onSchedulePost = { c, pt, d, h, img, sd, st, ep, lim, imm ->
                                vm.schedulePost(c, pt, d, h, img, sd, st, ep, lim, imm)
                            },
                            onPublishNow = { vm.publishExistingNow(it) },
                            onCancelPost = { id, pn -> vm.cancelPost(id, pn) },
                            onDeletePost = { vm.deletePost(it) },
                            onOpenUrl = { vm.openExternalUrl(context, it) }
                        )
                        "ai" -> AiAssistantScreen(
                            textState = aiTextState,
                            imageState = aiImageState,
                            onGeneratePost = { t, d, p -> vm.generateAiPost(t, d, p) },
                            onRunTool = { vm.runAiAssistantTool(it) },
                            onGenerateImage = { vm.generateAiImage(it) },
                            onUseInScheduler = { currentRoute = "autopublish" }
                        )
                        "inbox" -> InboxScreen(
                            initialTab = inboxTab,
                            commentsState = comments,
                            messagesState = messages,
                            settingsState = settings,
                            isBusy = isBusy,
                            onSyncComments = { vm.syncComments() },
                            onSuggestCommentReply = { vm.suggestCommentReply(it) },
                            onSendCommentReply = { c, txt -> vm.sendCommentReply(c, txt) },
                            onModerateComment = { c, act -> vm.moderateComment(c, act) },
                            onSyncMessages = { vm.syncMessages() },
                            onSuggestMessageReply = { vm.suggestMessageReply(it) },
                            onSendMessageReply = { m, txt -> vm.sendMessageReply(m, txt) },
                            onToggleAutoReplyComments = {
                                vm.updateSettings(mapOf("autoReplyComments" to it), null)
                            },
                            onToggleAutoReplyMessages = {
                                vm.updateSettings(mapOf("autoReplyMessages" to it), null)
                            }
                        )
                        "growth" -> GrowthScreen(
                            pagesState = pages,
                            publishedState = published,
                            aiTextState = aiTextState,
                            onAnalyzeGrowth = { vm.analyzeGrowthAndContent() },
                            onOpenAiStudio = { currentRoute = "ai" }
                        )
                        "groups" -> GroupsScreen(
                            groupsState = groups,
                            isBusy = isBusy,
                            onAddGroup = { n, u, c, s, nt -> vm.addGroup(n, u, c, s, nt) },
                            onGenerateGroupPost = { g, t, d -> vm.generateUniqueGroupPost(g, t, d) },
                            onDeleteGroup = { vm.deleteGroup(it) },
                            onOpenUrl = { vm.openExternalUrl(context, it) }
                        )
                        "analytics" -> AnalyticsScreen(
                            pagesState = pages,
                            analyticsState = analytics,
                            isBusy = isBusy,
                            onSyncAnalytics = { vm.syncAnalytics(it) }
                        )
                        "logs" -> ActivityLogsScreen(
                            logsState = logs,
                            onOpenUrl = { vm.openExternalUrl(context, it) }
                        )
                        "settings" -> SettingsScreen(
                            accountState = accounts,
                            pagesState = pages,
                            settingsState = settings,
                            darkMode = darkMode,
                            arabicRtl = arabicRtl,
                            isBusy = isBusy,
                            onConnectFacebook = { vm.startFacebookLogin() },
                            onDisconnectFacebook = { vm.disconnectFacebook() },
                            onSyncPages = { vm.syncPages() },
                            onSelectPage = { vm.selectPage(it) },
                            onUpdateSettings = { u, m -> vm.updateSettings(u, m) },
                            onToggleDarkMode = { vm.setDarkMode(it) },
                            onToggleArabicRtl = { vm.setLanguageRtl(it) },
                            onSignOut = {
                                signOutUser(credentialManager, scope)
                            }
                        )
                    }
                }
            }
        }
    }
}
