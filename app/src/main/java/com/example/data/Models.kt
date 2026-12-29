package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class PostType(val labelAr: String) {
    TEXT("نصي"),
    IMAGE("صورة"),
    MARKETING("تسويقي");
    companion object {
        fun fromRaw(raw: String?): PostType = entries.firstOrNull { it.name == raw } ?: TEXT
    }
}

enum class PostDialect(val labelAr: String) {
    EGYPTIAN_AR("لهجة مصرية"),
    STANDARD_AR("عربية فصحى"),
    MIXED("مزيج تسويقي");
    companion object {
        fun fromRaw(raw: String?): PostDialect = entries.firstOrNull { it.name == raw } ?: EGYPTIAN_AR
    }
}

enum class OperationStatus(val labelAr: String) {
    PENDING("قيد الانتظار"),
    SCHEDULED("تمت الجدولة"),
    PUBLISHING("جاري النشر"),
    PUBLISHED("تم النشر"),
    FAILED("فشل النشر"),
    CANCELLED("تم الإلغاء");
    companion object {
        fun fromRaw(raw: String?): OperationStatus = entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class CommentCategory(val labelAr: String) {
    QUESTION("استفسار"),
    COMPLIMENT("إشادة"),
    COMPLAINT("شكوى"),
    PURCHASE("طلب شراء"),
    SPAM("مزعج"),
    GENERAL("عام");
    companion object {
        fun fromRaw(raw: String?): CommentCategory = entries.firstOrNull { it.name == raw } ?: GENERAL
    }
}

enum class MessageCategory(val labelAr: String) {
    FAQ("سؤال متكرر"),
    ORDER("طلب"),
    SUPPORT("دعم فني"),
    PRICE("استفسار سعر"),
    GENERAL("عام");
    companion object {
        fun fromRaw(raw: String?): MessageCategory = entries.firstOrNull { it.name == raw } ?: GENERAL
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val photoUrl: String = "",
    val language: String = "ar",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ConnectedAccount(
    @DocumentId val id: String = "",
    val userId: String = "",
    val fbUserId: String = "",
    val fbUserName: String = "",
    val fbAvatarUrl: String = "",
    val connectionStatus: String = "DISCONNECTED",
    val grantedScopes: List<String> = emptyList(),
    val missingScopes: List<String> = emptyList(),
    val tokenExpiresAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FacebookPage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val pageId: String = "",
    val pageName: String = "",
    val category: String = "",
    val pictureUrl: String = "",
    val followersCount: Long = 0L,
    val fanCount: Long = 0L,
    val selected: Boolean = false,
    val autoPublishEnabled: Boolean = false,
    val engagementRate: Double = 0.0,
    val weeklyReach: Long = 0L,
    val pageTasks: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ScheduledPost(
    @DocumentId val id: String = "",
    val userId: String = "",
    val pageId: String = "",
    val pageName: String = "",
    val content: String = "",
    val postType: String = "TEXT",
    val dialect: String = "EGYPTIAN_AR",
    val hashtags: String = "",
    val imageUrl: String = "",
    val scheduledDate: String = "",
    val scheduledTime: String = "",
    val scheduledForEpochMs: Long = 0L,
    val dailyLimit: Long = 3L,
    val status: String = "SCHEDULED",
    val publishedPermalink: String = "",
    val fbPostId: String = "",
    val errorMessage: String = "",
    val idempotencyKey: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PublishedPost(
    @DocumentId val id: String = "",
    val userId: String = "",
    val pageId: String = "",
    val pageName: String = "",
    val fbPostId: String = "",
    val content: String = "",
    val postType: String = "TEXT",
    val permalink: String = "",
    val imageUrl: String = "",
    val likesCount: Long = 0L,
    val commentsCount: Long = 0L,
    val sharesCount: Long = 0L,
    val reachCount: Long = 0L,
    val publishedAtEpochMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PageComment(
    @DocumentId val id: String = "",
    val userId: String = "",
    val pageId: String = "",
    val fbCommentId: String = "",
    val fbPostId: String = "",
    val authorName: String = "",
    val message: String = "",
    val commentDate: String = "",
    val category: String = "GENERAL",
    val aiSuggestedReply: String = "",
    val replyText: String = "",
    val replied: Boolean = false,
    val hidden: Boolean = false,
    val permissionStatus: String = "AVAILABLE",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PageMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val pageId: String = "",
    val conversationId: String = "",
    val senderName: String = "",
    val senderPsid: String = "",
    val lastMessage: String = "",
    val category: String = "GENERAL",
    val aiSuggestedReply: String = "",
    val lastReplyText: String = "",
    val replied: Boolean = false,
    val withinReplyWindow: Boolean = true,
    val lastMessageAtEpochMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AnalyticsSnapshot(
    @DocumentId val id: String = "",
    val userId: String = "",
    val pageId: String = "",
    val period: String = "WEEK",
    val followersCount: Long = 0L,
    val postsCount: Long = 0L,
    val reachCount: Long = 0L,
    val impressionsCount: Long = 0L,
    val engagementRate: Double = 0.0,
    val seriesLabels: List<String> = emptyList(),
    val seriesValues: List<Long> = emptyList(),
    val topPostSummary: String = "",
    val insightsPermissionAvailable: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AutomationSettings(
    @DocumentId val id: String = "",
    val userId: String = "",
    val globalAutomationPaused: Boolean = false,
    val autoPublishEnabled: Boolean = false,
    val autoReplyComments: Boolean = false,
    val autoReplyMessages: Boolean = false,
    val dailyPostLimit: Long = 3L,
    val defaultDialect: String = "EGYPTIAN_AR",
    val businessInfo: String = "",
    val faqRules: String = "",
    val notificationsEnabled: Boolean = true,
    val backendBaseUrl: String = "",
    val metaAppId: String = "",
    val darkMode: Boolean = false,
    val language: String = "ar",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ActivityLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val pageId: String = "",
    val pageName: String = "",
    val postType: String = "",
    val action: String = "",
    val status: String = "PENDING",
    val permalink: String = "",
    val reason: String = "",
    val postCreatedAtLabel: String = "",
    val publishedAtLabel: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FacebookGroupPlan(
    @DocumentId val id: String = "",
    val userId: String = "",
    val groupName: String = "",
    val groupUrl: String = "",
    val category: String = "",
    val draftContent: String = "",
    val targetScheduleLabel: String = "",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
