package com.example.data

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class FirestoreRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("يجب تسجيل الدخول أولًا بحساب Google.")

    private fun nowLabel(): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())

    private fun <T> observeUserCollection(collectionName: String, clazz: Class<T>, uid: String): Flow<List<T>> =
        db.collection(collectionName)
            .whereEqualTo("userId", uid)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }

    fun observeConnectedAccounts(uid: String): Flow<List<ConnectedAccount>> =
        observeUserCollection("connected_accounts", ConnectedAccount::class.java, uid)

    fun observePages(uid: String): Flow<List<FacebookPage>> =
        observeUserCollection("facebook_pages", FacebookPage::class.java, uid)
            .map { list -> list.sortedByDescending { it.selected } }

    fun observeScheduledPosts(uid: String): Flow<List<ScheduledPost>> =
        observeUserCollection("scheduled_posts", ScheduledPost::class.java, uid)
            .map { list -> list.sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) } }

    fun observePublishedPosts(uid: String): Flow<List<PublishedPost>> =
        observeUserCollection("published_posts", PublishedPost::class.java, uid)
            .map { list -> list.sortedByDescending { it.publishedAtEpochMs } }

    fun observeComments(uid: String): Flow<List<PageComment>> =
        observeUserCollection("comments", PageComment::class.java, uid)
            .map { list -> list.sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) } }

    fun observeMessages(uid: String): Flow<List<PageMessage>> =
        observeUserCollection("messages", PageMessage::class.java, uid)
            .map { list -> list.sortedByDescending { it.lastMessageAtEpochMs } }

    fun observeAnalytics(uid: String): Flow<List<AnalyticsSnapshot>> =
        observeUserCollection("analytics", AnalyticsSnapshot::class.java, uid)

    fun observeActivityLogs(uid: String): Flow<List<ActivityLog>> =
        observeUserCollection("activity_logs", ActivityLog::class.java, uid)
            .map { list -> list.sortedByDescending { it.createdAt ?: Timestamp(0, 0) } }

    fun observeGroups(uid: String): Flow<List<FacebookGroupPlan>> =
        observeUserCollection("facebook_groups", FacebookGroupPlan::class.java, uid)
            .map { list -> list.sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) } }

    fun observeSettings(uid: String): Flow<AutomationSettings?> =
        db.collection("automation_settings").document(uid)
            .snapshots()
            .map { snapshot ->
                if (!snapshot.exists()) null
                else snapshot.toObject(AutomationSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }

    suspend fun ensureUserProfileAndSettings(): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            val user = auth.currentUser!!
            val userRef = db.collection("users").document(uid)
            path = userRef.path
            val userSnap = userRef.get().await()
            if (!userSnap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to (user.displayName?.takeIf { it.isNotBlank() } ?: "مدير الصفحة"),
                    "email" to (user.email ?: ""),
                    "photoUrl" to (user.photoUrl?.toString() ?: ""),
                    "language" to "ar",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                userRef.set(payload).await()
            }

            val settingsRef = db.collection("automation_settings").document(uid)
            path = settingsRef.path
            val settingsSnap = settingsRef.get().await()
            if (!settingsSnap.exists()) {
                val defaults = mapOf(
                    "userId" to uid,
                    "globalAutomationPaused" to false,
                    "autoPublishEnabled" to false,
                    "autoReplyComments" to false,
                    "autoReplyMessages" to false,
                    "dailyPostLimit" to 3L,
                    "defaultDialect" to "EGYPTIAN_AR",
                    "businessInfo" to "",
                    "faqRules" to "",
                    "notificationsEnabled" to true,
                    "backendBaseUrl" to "",
                    "metaAppId" to "",
                    "darkMode" to false,
                    "language" to "ar",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                settingsRef.set(defaults).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun selectPage(pages: List<FacebookPage>, targetPageDocId: String): Result<Unit> {
        val path = "facebook_pages/$targetPageDocId"
        return try {
            val uid = requireUserId()
            val batch = db.batch()
            pages.forEach { page ->
                if (page.id.isNotBlank() && page.userId == uid) {
                    val ref = db.collection("facebook_pages").document(page.id)
                    batch.update(
                        ref,
                        mapOf(
                            "selected" to (page.id == targetPageDocId),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun togglePageAutoPublish(pageDocId: String, enabled: Boolean): Result<Unit> {
        val path = "facebook_pages/$pageDocId"
        return try {
            requireUserId()
            db.collection("facebook_pages").document(pageDocId).update(
                mapOf(
                    "autoPublishEnabled" to enabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun createScheduledPost(
        pageId: String,
        pageName: String,
        content: String,
        postType: PostType,
        dialect: PostDialect,
        hashtags: String,
        imageUrl: String,
        scheduledDate: String,
        scheduledTime: String,
        scheduledForEpochMs: Long,
        dailyLimit: Long,
        status: OperationStatus = OperationStatus.SCHEDULED
    ): Result<String> {
        var path = "scheduled_posts"
        return try {
            val uid = requireUserId()
            val cleanContent = content.trim()
            require(cleanContent.isNotEmpty() && cleanContent.length <= 5000) {
                "محتوى المنشور يجب أن يكون بين 1 و5000 حرف."
            }
            val safeImageUrl = imageUrl.trim().takeIf { it.startsWith("https://") || it.startsWith("http://") }.orEmpty()
            val docRef = db.collection("scheduled_posts").document()
            path = docRef.path
            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "pageId" to pageId.ifBlank { "unlinked_page" },
                "pageName" to pageName.ifBlank { "صفحة غير مربوطة" },
                "content" to cleanContent,
                "postType" to postType.name,
                "dialect" to dialect.name,
                "hashtags" to hashtags.trim().take(900),
                "scheduledDate" to scheduledDate.ifBlank { "2026-12-30" },
                "scheduledTime" to scheduledTime.ifBlank { "18:00" },
                "scheduledForEpochMs" to scheduledForEpochMs,
                "dailyLimit" to dailyLimit.coerceIn(1L, 50L),
                "status" to status.name,
                "idempotencyKey" to "post_${UUID.randomUUID().toString().replace("-", "").take(20)}",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (safeImageUrl.isNotEmpty()) payload["imageUrl"] = safeImageUrl
            docRef.set(payload).await()

            logActivity(
                pageId = pageId,
                pageName = pageName,
                postType = postType.labelAr,
                action = if (status == OperationStatus.SCHEDULED) "تمت جدولة منشور جديد" else "تم حفظ مسودة منشور",
                status = status,
                reason = ""
            )
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun cancelScheduledPost(postId: String, pageName: String): Result<Unit> {
        val path = "scheduled_posts/$postId"
        return try {
            requireUserId()
            db.collection("scheduled_posts").document(postId).update(
                mapOf(
                    "status" to OperationStatus.CANCELLED.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logActivity("", pageName, "", "تم إلغاء منشور مجدول", OperationStatus.CANCELLED)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteScheduledPost(postId: String): Result<Unit> {
        val path = "scheduled_posts/$postId"
        return try {
            requireUserId()
            db.collection("scheduled_posts").document(postId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun updateCommentAiSuggestion(commentDocId: String, category: String, suggestedReply: String): Result<Unit> {
        val path = "comments/$commentDocId"
        return try {
            requireUserId()
            db.collection("comments").document(commentDocId).update(
                mapOf(
                    "category" to category,
                    "aiSuggestedReply" to suggestedReply.take(1900),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateMessageAiSuggestion(messageDocId: String, category: String, suggestedReply: String): Result<Unit> {
        val path = "messages/$messageDocId"
        return try {
            requireUserId()
            db.collection("messages").document(messageDocId).update(
                mapOf(
                    "category" to category,
                    "aiSuggestedReply" to suggestedReply.take(1900),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateAutomationSettings(updates: Map<String, Any>): Result<Unit> {
        var path = "automation_settings"
        return try {
            val uid = requireUserId()
            val ref = db.collection("automation_settings").document(uid)
            path = ref.path
            val safeUpdates = updates.toMutableMap()
            safeUpdates["updatedAt"] = FieldValue.serverTimestamp()
            ref.update(safeUpdates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveFacebookGroup(
        groupName: String,
        groupUrl: String,
        category: String,
        draftContent: String,
        targetScheduleLabel: String,
        notes: String
    ): Result<Unit> {
        var path = "facebook_groups"
        return try {
            val uid = requireUserId()
            val cleanUrl = groupUrl.trim()
            require(cleanUrl.startsWith("https://") || cleanUrl.startsWith("http://")) {
                "رابط الجروب يجب أن يبدأ بـ https:// أو http://"
            }
            val docRef = db.collection("facebook_groups").document()
            path = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "groupName" to groupName.trim().take(190),
                    "groupUrl" to cleanUrl.take(900),
                    "category" to category.trim().take(100),
                    "draftContent" to draftContent.trim().take(4900),
                    "targetScheduleLabel" to targetScheduleLabel.trim().take(110),
                    "notes" to notes.trim().take(1400),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateGroupDraft(groupId: String, draftContent: String, targetScheduleLabel: String): Result<Unit> {
        val path = "facebook_groups/$groupId"
        return try {
            requireUserId()
            db.collection("facebook_groups").document(groupId).update(
                mapOf(
                    "draftContent" to draftContent.trim().take(4900),
                    "targetScheduleLabel" to targetScheduleLabel.trim().take(110),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteGroup(groupId: String): Result<Unit> {
        val path = "facebook_groups/$groupId"
        return try {
            requireUserId()
            db.collection("facebook_groups").document(groupId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun logActivity(
        pageId: String,
        pageName: String,
        postType: String,
        action: String,
        status: OperationStatus,
        reason: String = "",
        permalink: String = ""
    ): Result<Unit> {
        var path = "activity_logs"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("activity_logs").document()
            path = docRef.path
            val safePermalink = permalink.takeIf { it.startsWith("https://") || it.startsWith("http://") }.orEmpty()
            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "pageId" to pageId.take(120),
                "pageName" to pageName.take(190),
                "postType" to postType.take(50),
                "action" to action.take(290),
                "status" to status.name,
                "reason" to reason.take(950),
                "postCreatedAtLabel" to nowLabel(),
                "publishedAtLabel" to if (status == OperationStatus.PUBLISHED) nowLabel() else "",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (safePermalink.isNotEmpty()) payload["permalink"] = safePermalink
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteActivityLog(logId: String): Result<Unit> {
        val path = "activity_logs/$logId"
        return try {
            requireUserId()
            db.collection("activity_logs").document(logId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
