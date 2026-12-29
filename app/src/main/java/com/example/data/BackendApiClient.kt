package com.example.data

import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class BackendResponse(
    val ok: Boolean,
    val json: JSONObject? = null,
    val errorMessage: String = "",
    val setupHint: String = ""
)

class BackendApiClient {
    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    private fun normalizeBaseUrl(raw: String): String =
        raw.trim().trimEnd('/')

    private suspend fun authorizedPost(baseUrl: String, path: String, payload: JSONObject): BackendResponse =
        withContext(Dispatchers.IO) {
            val cleanBase = normalizeBaseUrl(baseUrl)
            if (cleanBase.isEmpty() || (!cleanBase.startsWith("https://") && !cleanBase.startsWith("http://"))) {
                return@withContext BackendResponse(
                    ok = false,
                    errorMessage = "رابط السيرفر السحابي (Cloud Run) غير مُعدّ بعد.",
                    setupHint = "أضف رابط السيرفر الرسمي في شاشة الإعدادات أو عبر Cloud Run."
                )
            }
            val token = try {
                Firebase.auth.currentUser?.getIdToken(false)?.await()?.token
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (token.isNullOrBlank()) {
                return@withContext BackendResponse(
                    ok = false,
                    errorMessage = "انتهت جلسة تسجيل الدخول بـ Google."
                )
            }
            val request = Request.Builder()
                .url("$cleanBase$path")
                .addHeader("Authorization", "Bearer $token")
                .addHeader("Content-Type", "application/json")
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()
            try {
                http.newCall(request).execute().use { res ->
                    val bodyText = res.body?.string().orEmpty()
                    val obj = try { JSONObject(bodyText) } catch (_: Exception) { JSONObject() }
                    if (res.isSuccessful) {
                        BackendResponse(ok = true, json = obj)
                    } else {
                        BackendResponse(
                            ok = false,
                            json = obj,
                            errorMessage = obj.optString("message", "فشل الطلب (${res.code})."),
                            setupHint = obj.optString("setupHint", "")
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                BackendResponse(
                    ok = false,
                    errorMessage = "تعذر الاتصال بالسيرفر: ${e.localizedMessage ?: "خطأ شبكة"}",
                    setupHint = "تأكد من تشغيل خدمة Cloud Run وصحة رابط HTTPS."
                )
            }
        }

    suspend fun startMetaOAuth(baseUrl: String, redirectUri: String = "fbaimanager://oauth/callback"): BackendResponse =
        authorizedPost(baseUrl, "/api/meta/oauth/start", JSONObject().put("redirectUri", redirectUri))

    suspend fun exchangeMetaOAuth(
        baseUrl: String,
        code: String,
        state: String,
        redirectUri: String = "fbaimanager://oauth/callback"
    ): BackendResponse = authorizedPost(
        baseUrl,
        "/api/meta/oauth/exchange",
        JSONObject().put("code", code).put("state", state).put("redirectUri", redirectUri)
    )

    suspend fun disconnectMeta(baseUrl: String): BackendResponse =
        authorizedPost(baseUrl, "/api/meta/disconnect", JSONObject())

    suspend fun syncPages(baseUrl: String): BackendResponse =
        authorizedPost(baseUrl, "/api/meta/pages/sync", JSONObject())

    suspend fun publishNow(baseUrl: String, scheduledPostId: String): BackendResponse =
        authorizedPost(baseUrl, "/api/meta/posts/publish-now", JSONObject().put("scheduledPostId", scheduledPostId))

    suspend fun syncComments(baseUrl: String, pageId: String): BackendResponse =
        authorizedPost(baseUrl, "/api/meta/comments/sync", JSONObject().put("pageId", pageId))

    suspend fun replyComment(baseUrl: String, commentDocId: String, pageId: String, fbCommentId: String, replyText: String): BackendResponse =
        authorizedPost(
            baseUrl,
            "/api/meta/comments/reply",
            JSONObject()
                .put("commentDocId", commentDocId)
                .put("pageId", pageId)
                .put("fbCommentId", fbCommentId)
                .put("replyText", replyText)
        )

    suspend fun moderateComment(baseUrl: String, commentDocId: String, pageId: String, fbCommentId: String, action: String): BackendResponse =
        authorizedPost(
            baseUrl,
            "/api/meta/comments/moderate",
            JSONObject()
                .put("commentDocId", commentDocId)
                .put("pageId", pageId)
                .put("fbCommentId", fbCommentId)
                .put("action", action)
        )

    suspend fun syncMessages(baseUrl: String, pageId: String): BackendResponse =
        authorizedPost(baseUrl, "/api/meta/messages/sync", JSONObject().put("pageId", pageId))

    suspend fun replyMessage(baseUrl: String, messageDocId: String, pageId: String, recipientPsid: String, replyText: String): BackendResponse =
        authorizedPost(
            baseUrl,
            "/api/meta/messages/reply",
            JSONObject()
                .put("messageDocId", messageDocId)
                .put("pageId", pageId)
                .put("recipientPsid", recipientPsid)
                .put("replyText", replyText)
        )

    suspend fun syncAnalytics(baseUrl: String, pageId: String, period: String): BackendResponse =
        authorizedPost(
            baseUrl,
            "/api/meta/analytics/sync",
            JSONObject().put("pageId", pageId).put("period", period)
        )
}
