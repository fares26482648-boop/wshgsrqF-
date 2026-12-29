package com.example.viewmodel

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.BuildConfig
import com.example.core.ThemePreferences
import com.example.core.mapFirestoreErrorToArabic
import com.example.data.ActivityLog
import com.example.data.AnalyticsSnapshot
import com.example.data.AutomationSettings
import com.example.data.BackendApiClient
import com.example.data.ConnectedAccount
import com.example.data.FacebookGroupPlan
import com.example.data.FacebookPage
import com.example.data.FirestoreRepository
import com.example.data.GeminiAiService
import com.example.data.GeneratedPostResult
import com.example.data.OperationStatus
import com.example.data.PageComment
import com.example.data.PageMessage
import com.example.data.PostDialect
import com.example.data.PostType
import com.example.data.PublishedPost
import com.example.data.ScheduledPost
import com.example.data.UiState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "MainViewModel"
private const val STOP_TIMEOUT = 5_000L

data class ActionNotice(
    val message: String,
    val isError: Boolean = false,
    val setupHint: String = ""
)

sealed interface AiTextUiState {
    data object Idle : AiTextUiState
    data object Loading : AiTextUiState
    data class Streaming(val text: String) : AiTextUiState
    data class Success(val text: String) : AiTextUiState
    data class Error(val message: String) : AiTextUiState
}

sealed interface AiImageUiState {
    data object Idle : AiImageUiState
    data object Loading : AiImageUiState
    data class Success(val bitmap: Bitmap) : AiImageUiState
    data class Error(val message: String) : AiImageUiState
}

class MainViewModel(
    private val repository: FirestoreRepository,
    private val aiService: GeminiAiService,
    private val backendApi: BackendApiClient,
    private val themePrefs: ThemePreferences,
    val currentUserId: String
) : ViewModel() {

    private fun <T> Flow<T>.toSafeUiState(label: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Error observing $label", root)
                emit(UiState.Error(mapFirestoreErrorToArabic(root)))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT),
                initialValue = UiState.Loading
            )

    val connectedAccounts: StateFlow<UiState<List<ConnectedAccount>>> =
        repository.observeConnectedAccounts(currentUserId).toSafeUiState("connected_accounts")

    val pages: StateFlow<UiState<List<FacebookPage>>> =
        repository.observePages(currentUserId).toSafeUiState("facebook_pages")

    val scheduledPosts: StateFlow<UiState<List<ScheduledPost>>> =
        repository.observeScheduledPosts(currentUserId).toSafeUiState("scheduled_posts")

    val publishedPosts: StateFlow<UiState<List<PublishedPost>>> =
        repository.observePublishedPosts(currentUserId).toSafeUiState("published_posts")

    val comments: StateFlow<UiState<List<PageComment>>> =
        repository.observeComments(currentUserId).toSafeUiState("comments")

    val messages: StateFlow<UiState<List<PageMessage>>> =
        repository.observeMessages(currentUserId).toSafeUiState("messages")

    val analytics: StateFlow<UiState<List<AnalyticsSnapshot>>> =
        repository.observeAnalytics(currentUserId).toSafeUiState("analytics")

    val activityLogs: StateFlow<UiState<List<ActivityLog>>> =
        repository.observeActivityLogs(currentUserId).toSafeUiState("activity_logs")

    val groups: StateFlow<UiState<List<FacebookGroupPlan>>> =
        repository.observeGroups(currentUserId).toSafeUiState("facebook_groups")

    val settings: StateFlow<UiState<AutomationSettings?>> =
        repository.observeSettings(currentUserId).toSafeUiState("automation_settings")

    private val _notice = MutableStateFlow<ActionNotice?>(null)
    val notice: StateFlow<ActionNotice?> = _notice.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _aiPostResult = MutableStateFlow<GeneratedPostResult?>(null)
    val aiPostResult: StateFlow<GeneratedPostResult?> = _aiPostResult.asStateFlow()

    private val _aiTextState = MutableStateFlow<AiTextUiState>(AiTextUiState.Idle)
    val aiTextState: StateFlow<AiTextUiState> = _aiTextState.asStateFlow()

    private val _aiImageState = MutableStateFlow<AiImageUiState>(AiImageUiState.Idle)
    val aiImageState: StateFlow<AiImageUiState> = _aiImageState.asStateFlow()

    private val _pendingOAuthUrl = MutableStateFlow<String?>(null)
    val pendingOAuthUrl: StateFlow<String?> = _pendingOAuthUrl.asStateFlow()

    init {
        viewModelScope.launch {
            repository.ensureUserProfileAndSettings()
        }
    }

    fun clearNotice() {
        _notice.value = null
    }

    fun consumePendingOAuthUrl() {
        _pendingOAuthUrl.value = null
    }

    private fun currentBackendUrl(): String {
        return (settings.value as? UiState.Success)?.data?.backendBaseUrl.orEmpty().trim()
    }

    private fun currentSelectedPage(): FacebookPage? {
        val list = (pages.value as? UiState.Success)?.data.orEmpty()
        return list.firstOrNull { it.selected } ?: list.firstOrNull()
    }

    private fun showError(message: String, hint: String = "") {
        _notice.value = ActionNotice(message = message, isError = true, setupHint = hint)
    }

    private fun showSuccess(message: String) {
        _notice.value = ActionNotice(message = message, isError = false)
    }

    // --- Official Meta OAuth 2.0 Flow ---
    fun startFacebookLogin() {
        val backend = currentBackendUrl()
        if (backend.isBlank()) {
            showError(
                message = "يرجى إعداد رابط السيرفر السحابي (Cloud Run) أولًا لبدء ربط Facebook OAuth 2.0 الرسمي.",
                hint = "انتقل إلى الإعدادات > إعدادات السيرفر السحابي وأدخل رابط HTTPS لخدمة Cloud Run (راجع ملف DEPLOYMENT_AR.md)."
            )
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val res = backendApi.startMetaOAuth(backend)
            _isBusy.value = false
            if (res.ok) {
                val url = res.json?.optString("loginUrl").orEmpty()
                val state = res.json?.optString("state").orEmpty()
                if (url.startsWith("https://") && state.isNotBlank()) {
                    themePrefs.setPendingOauthState(state)
                    _pendingOAuthUrl.value = url
                } else {
                    showError("استجابة غير مكتملة من السيرفر لبدء Meta OAuth.")
                }
            } else {
                showError(res.errorMessage, res.setupHint)
            }
        }
    }

    fun handleOAuthCallbackUri(uri: Uri) {
        val code = uri.getQueryParameter("code")
        val state = uri.getQueryParameter("state")
        val errorDesc = uri.getQueryParameter("error_description")
        if (!errorDesc.isNullOrBlank()) {
            showError("تم إلغاء تسجيل الدخول عبر Facebook: $errorDesc")
            return
        }
        if (code.isNullOrBlank() || state.isNullOrBlank()) return

        viewModelScope.launch {
            val expectedState = themePrefs.pendingOauthStateFlow.first()
            if (expectedState.isNotBlank() && expectedState != state) {
                showError("تم رفض الاتصال لعدم تطابق رمز الأمان (OAuth state).")
                return@launch
            }
            themePrefs.setPendingOauthState("")
            _isBusy.value = true
            val res = backendApi.exchangeMetaOAuth(currentBackendUrl(), code, state)
            _isBusy.value = false
            if (res.ok) {
                val count = res.json?.optInt("pagesCount", 0) ?: 0
                val missing = res.json?.optJSONArray("missingScopes")
                val hint = if (missing != null && missing.length() > 0) {
                    "ملاحظة: بعض الصلاحيات غير ممنوحة بعد: $missing"
                } else ""
                showSuccess("تم ربط حساب Facebook ومزامنة $count صفحة بنجاح.")
                if (hint.isNotBlank()) showError(hint, "أضف الصلاحيات من لوحة Meta Developer وأعد الاتصال.")
            } else {
                showError(res.errorMessage, res.setupHint)
            }
        }
    }

    fun disconnectFacebook() {
        viewModelScope.launch {
            _isBusy.value = true
            val res = backendApi.disconnectMeta(currentBackendUrl())
            _isBusy.value = false
            if (res.ok) showSuccess("تم فصل حساب Facebook وحذف الرموز المشفرة من السيرفر.")
            else showError(res.errorMessage, res.setupHint)
        }
    }

    fun syncPages() {
        viewModelScope.launch {
            _isBusy.value = true
            val res = backendApi.syncPages(currentBackendUrl())
            _isBusy.value = false
            if (res.ok) showSuccess("تم تحديث قائمة الصفحات وعدد المتابعين بنجاح.")
            else showError(res.errorMessage, res.setupHint)
        }
    }

    fun selectPage(pageDocId: String) {
        val currentList = (pages.value as? UiState.Success)?.data.orEmpty()
        viewModelScope.launch {
            repository.selectPage(currentList, pageDocId)
                .onFailure { showError(mapFirestoreErrorToArabic(it)) }
        }
    }

    fun togglePageAutoPublish(pageDocId: String, enabled: Boolean) {
        viewModelScope.launch {
            repository.togglePageAutoPublish(pageDocId, enabled)
                .onFailure { showError(mapFirestoreErrorToArabic(it)) }
        }
    }

    // --- Auto Publish & Scheduling ---
    fun schedulePost(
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
    ) {
        val page = currentSelectedPage()
        if (content.isBlank()) {
            showError("يرجى كتابة محتوى المنشور أو توليده بالذكاء الاصطناعي أولًا.")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val createResult = repository.createScheduledPost(
                pageId = page?.pageId.orEmpty(),
                pageName = page?.pageName ?: "صفحة غير مربوطة",
                content = content,
                postType = postType,
                dialect = dialect,
                hashtags = hashtags,
                imageUrl = imageUrl,
                scheduledDate = scheduledDate,
                scheduledTime = scheduledTime,
                scheduledForEpochMs = scheduledForEpochMs,
                dailyLimit = dailyLimit,
                status = if (publishImmediately) OperationStatus.PENDING else OperationStatus.SCHEDULED
            )
            createResult.onSuccess { postId ->
                if (publishImmediately) {
                    if (page == null) {
                        _isBusy.value = false
                        showError(
                            "تم حفظ المنشور في السجل، لكن النشر الفعلي يتطلب ربط صفحة Facebook رسميًا أولًا.",
                            "اربط حساب Facebook عبر OAuth 2.0 من شاشة الإعدادات."
                        )
                        return@launch
                    }
                    val pubRes = backendApi.publishNow(currentBackendUrl(), postId)
                    if (pubRes.ok) {
                        showSuccess("تم نشر المنشور فعليًا على صفحة ${page.pageName}.")
                    } else {
                        showError(pubRes.errorMessage, pubRes.setupHint)
                    }
                } else {
                    showSuccess("تمت جدولة المنشور وحفظه في Firestore. سيتولى السيرفر السحابي نشره في الموعد المحدد.")
                }
            }.onFailure {
                showError(mapFirestoreErrorToArabic(it))
            }
            _isBusy.value = false
        }
    }

    fun publishExistingNow(postId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = backendApi.publishNow(currentBackendUrl(), postId)
            _isBusy.value = false
            if (res.ok) showSuccess("تم نشر المنشور بنجاح على Facebook.")
            else showError(res.errorMessage, res.setupHint)
        }
    }

    fun cancelPost(postId: String, pageName: String) {
        viewModelScope.launch {
            repository.cancelScheduledPost(postId, pageName)
                .onSuccess { showSuccess("تم إلغاء المنشور المجدول.") }
                .onFailure { showError(mapFirestoreErrorToArabic(it)) }
        }
    }

    fun deletePost(postId: String) {
        viewModelScope.launch {
            repository.deleteScheduledPost(postId)
                .onSuccess { showSuccess("تم حذف المنشور من القائمة.") }
                .onFailure { showError(mapFirestoreErrorToArabic(it)) }
        }
    }

    // --- Gemini AI Assistant (Firebase AI Logic) ---
    fun generateAiPost(topic: String, dialect: PostDialect, postType: PostType) {
        if (topic.isBlank()) {
            showError("أدخل فكرة أو موضوع المنشور أولًا.")
            return
        }
        val businessInfo = (settings.value as? UiState.Success)?.data?.businessInfo.orEmpty()
        val previous = (publishedPosts.value as? UiState.Success)?.data
            ?.take(3)?.joinToString("\n") { "- ${it.content.take(120)}" }.orEmpty()
        viewModelScope.launch {
            _aiTextState.value = AiTextUiState.Loading
            aiService.generateStructuredPost(topic, dialect, postType, businessInfo, previous)
                .onSuccess { post ->
                    _aiPostResult.value = post
                    val formatted = buildString {
                        if (post.headline.isNotBlank()) appendLine("العنوان: ${post.headline}\n")
                        appendLine(post.content)
                        if (post.hashtags.isNotBlank()) appendLine("\n${post.hashtags}")
                        if (post.bestTime.isNotBlank()) appendLine("\nأفضل وقت للنشر: ${post.bestTime}")
                    }
                    _aiTextState.value = AiTextUiState.Success(formatted)
                }
                .onFailure { e ->
                    _aiTextState.value = AiTextUiState.Error(e.localizedMessage ?: "فشل توليد المنشور بالذكاء الاصطناعي.")
                }
        }
    }

    fun runAiAssistantTool(prompt: String) {
        if (prompt.isBlank()) {
            showError("اكتب سؤالك أو الموضوع المطلوب أولًا.")
            return
        }
        viewModelScope.launch {
            _aiTextState.value = AiTextUiState.Loading
            val res = aiService.streamAssistantPrompt(prompt) { partial ->
                _aiTextState.value = AiTextUiState.Streaming(partial)
            }
            res.onSuccess { _aiTextState.value = AiTextUiState.Success(it) }
                .onFailure { _aiTextState.value = AiTextUiState.Error(it.localizedMessage ?: "فشل استدعاء Gemini.") }
        }
    }

    fun analyzeGrowthAndContent() {
        val page = currentSelectedPage()
        val posts = (publishedPosts.value as? UiState.Success)?.data.orEmpty()
        val prompt = buildString {
            appendLine("قم بتحليل نمو صفحة Facebook التالية وقدّم خطة عملية حقيقية لزيادة المتابعين بشكل شرعي (بدون طلبات صداقة أو طرق وهمية):")
            appendLine("اسم الصفحة: ${page?.pageName ?: "غير مربوطة بعد"}")
            appendLine("المتابعون الحاليون: ${page?.followersCount ?: 0}")
            appendLine("عدد المنشورات المسجلة: ${posts.size}")
            if (posts.isNotEmpty()) {
                appendLine("ملخص أحدث المنشورات:")
                posts.take(5).forEach {
                    appendLine("- إعجابات:${it.likesCount} تعليقات:${it.commentsCount} | ${it.content.take(80)}")
                }
            }
            appendLine("اقترح: 1) أنواع المحتوى الأعلى تفاعلاً 2) أوقات النشر المناسبة 3) أفكار منشورات ترويجية 4) خطوات تحسين الدعوة للمتابعة.")
        }
        runAiAssistantTool(prompt)
    }

    fun generateAiImage(prompt: String) {
        if (prompt.isBlank()) {
            showError("اكتب وصف الصورة المطلوبة أولًا.")
            return
        }
        viewModelScope.launch {
            _aiImageState.value = AiImageUiState.Loading
            aiService.generatePostImage(prompt)
                .onSuccess { _aiImageState.value = AiImageUiState.Success(it) }
                .onFailure { _aiImageState.value = AiImageUiState.Error(it.localizedMessage ?: "تعذر توليد الصورة.") }
        }
    }

    // --- Comments ---
    fun syncComments() {
        val page = currentSelectedPage() ?: run {
            showError("اربط صفحة Facebook أولًا لمزامنة التعليقات.")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val res = backendApi.syncComments(currentBackendUrl(), page.pageId)
            _isBusy.value = false
            if (res.ok) showSuccess("تم جلب التعليقات المتاحة عبر Meta Graph API.")
            else showError(res.errorMessage, res.setupHint)
        }
    }

    fun suggestCommentReply(comment: PageComment) {
        val s = (settings.value as? UiState.Success)?.data
        val dialect = PostDialect.fromRaw(s?.defaultDialect)
        viewModelScope.launch {
            _isBusy.value = true
            aiService.classifyAndSuggestReply(
                text = comment.message,
                isMessage = false,
                businessInfo = s?.businessInfo.orEmpty(),
                faqRules = s?.faqRules.orEmpty(),
                dialect = dialect
            ).onSuccess { res ->
                repository.updateCommentAiSuggestion(comment.id, res.category, res.reply)
                showSuccess("تم تصنيف التعليق واقتراح الرد بالذكاء الاصطناعي.")
            }.onFailure {
                showError(it.localizedMessage ?: "تعذر اقتراح الرد.")
            }
            _isBusy.value = false
        }
    }

    fun sendCommentReply(comment: PageComment, replyText: String) {
        if (replyText.isBlank()) return
        viewModelScope.launch {
            _isBusy.value = true
            val res = backendApi.replyComment(currentBackendUrl(), comment.id, comment.pageId, comment.fbCommentId, replyText)
            _isBusy.value = false
            if (res.ok) showSuccess("تم إرسال الرد على Facebook بنجاح.")
            else showError(res.errorMessage, res.setupHint)
        }
    }

    fun moderateComment(comment: PageComment, action: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = backendApi.moderateComment(currentBackendUrl(), comment.id, comment.pageId, comment.fbCommentId, action)
            _isBusy.value = false
            if (res.ok) showSuccess("تم تنفيذ الإجراء على التعليق.")
            else showError(res.errorMessage, res.setupHint)
        }
    }

    // --- Messages ---
    fun syncMessages() {
        val page = currentSelectedPage() ?: run {
            showError("اربط صفحة Facebook أولًا لمزامنة الرسائل.")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val res = backendApi.syncMessages(currentBackendUrl(), page.pageId)
            _isBusy.value = false
            if (res.ok) showSuccess("تم تحديث المحادثات المتاحة من Messenger API.")
            else showError(res.errorMessage, res.setupHint)
        }
    }

    fun suggestMessageReply(msg: PageMessage) {
        val s = (settings.value as? UiState.Success)?.data
        val dialect = PostDialect.fromRaw(s?.defaultDialect)
        viewModelScope.launch {
            _isBusy.value = true
            aiService.classifyAndSuggestReply(
                text = msg.lastMessage,
                isMessage = true,
                businessInfo = s?.businessInfo.orEmpty(),
                faqRules = s?.faqRules.orEmpty(),
                dialect = dialect
            ).onSuccess { res ->
                repository.updateMessageAiSuggestion(msg.id, res.category, res.reply)
                showSuccess("تم تصنيف الرسالة واقتراح رد ذكي.")
            }.onFailure {
                showError(it.localizedMessage ?: "تعذر اقتراح رد الرسالة.")
            }
            _isBusy.value = false
        }
    }

    fun sendMessageReply(msg: PageMessage, replyText: String) {
        if (!msg.withinReplyWindow) {
            showError("انتهت نافذة الرد الرسمية من Meta (24 ساعة). التزامًا بسياسة Meta لا يمكن الإرسال.")
            return
        }
        if (replyText.isBlank()) return
        viewModelScope.launch {
            _isBusy.value = true
            val res = backendApi.replyMessage(currentBackendUrl(), msg.id, msg.pageId, msg.senderPsid, replyText)
            _isBusy.value = false
            if (res.ok) showSuccess("تم إرسال الرد عبر Messenger API.")
            else showError(res.errorMessage, res.setupHint)
        }
    }

    // --- Analytics ---
    fun syncAnalytics(period: String) {
        val page = currentSelectedPage() ?: run {
            showError("اربط صفحة Facebook أولًا لجلب إحصائيات Insights الحقيقية.")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val res = backendApi.syncAnalytics(currentBackendUrl(), page.pageId, period)
            _isBusy.value = false
            if (res.ok) showSuccess("تم تحديث الإحصائيات الحقيقية من Meta Insights.")
            else showError(res.errorMessage, res.setupHint)
        }
    }

    // --- Groups Planner (Meta Policy Safe — no automated posting) ---
    fun addGroup(name: String, url: String, category: String, scheduleLabel: String, notes: String) {
        if (name.isBlank() || url.isBlank()) {
            showError("أدخل اسم الجروب ورابطه الصحيح.")
            return
        }
        viewModelScope.launch {
            repository.saveFacebookGroup(name, url, category, "", scheduleLabel, notes)
                .onSuccess { showSuccess("تم حفظ الجروب في خطة المحتوى.") }
                .onFailure { showError(mapFirestoreErrorToArabic(it)) }
        }
    }

    fun generateUniqueGroupPost(group: FacebookGroupPlan, topic: String, dialect: PostDialect) {
        viewModelScope.launch {
            _isBusy.value = true
            val prompt = "اكتب منشورًا فريدًا وغير مكرر ${dialect.labelAr} مخصصًا لجروب فيسبوك باسم \"${group.groupName}\" (تصنيف: ${group.category}). الموضوع: $topic. اجعله متوافقًا مع قواعد الجروبات وتفاعليًا دون لهجة إعلانية فجة."
            aiService.streamAssistantPrompt(prompt) {}
                .onSuccess { draft ->
                    repository.updateGroupDraft(group.id, draft, group.targetScheduleLabel)
                    showSuccess("تم تجهيز منشور مخصص للجروب بالذكاء الاصطناعي.")
                }
                .onFailure { showError(it.localizedMessage ?: "فشل توليد منشور الجروب.") }
            _isBusy.value = false
        }
    }

    fun deleteGroup(groupId: String) {
        viewModelScope.launch {
            repository.deleteGroup(groupId)
                .onFailure { showError(mapFirestoreErrorToArabic(it)) }
        }
    }

    // --- Settings & Global Kill-Switch ---
    fun updateSettings(updates: Map<String, Any>, successMsg: String? = null) {
        viewModelScope.launch {
            repository.updateAutomationSettings(updates)
                .onSuccess { if (!successMsg.isNullOrBlank()) showSuccess(successMsg) }
                .onFailure { showError(mapFirestoreErrorToArabic(it)) }
        }
    }

    fun setDarkMode(enabled: Boolean) {
        viewModelScope.launch {
            themePrefs.setDarkMode(enabled)
            repository.updateAutomationSettings(mapOf("darkMode" to enabled))
        }
    }

    fun setLanguageRtl(arabic: Boolean) {
        viewModelScope.launch {
            themePrefs.setArabicRtl(arabic)
            repository.updateAutomationSettings(mapOf("language" to if (arabic) "ar" else "en"))
        }
    }

    fun openExternalUrl(context: Context, url: String) {
        if (!url.startsWith("https://") && !url.startsWith("http://")) {
            showError("الرابط غير صالح.")
            return
        }
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: Exception) {
            showError("تعذر فتح الرابط على هذا الجهاز.")
        }
    }

    companion object {
        fun provideFactory(
            context: Context,
            uid: String
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val appCtx = context.applicationContext
                MainViewModel(
                    repository = FirestoreRepository(appCtx),
                    aiService = GeminiAiService(),
                    backendApi = BackendApiClient(),
                    themePrefs = ThemePreferences(appCtx),
                    currentUserId = uid
                )
            }
        }
    }
}
