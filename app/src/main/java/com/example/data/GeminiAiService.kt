package com.example.data

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "GeminiAiService"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val IMAGE_TIMEOUT_MS = 60_000L

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable", "overloaded", "high demand",
    "resource exhausted", "resource_exhausted",
    "quota", "rate limit", "too many requests", "deadline exceeded"
)

data class GeneratedPostResult(
    val headline: String,
    val content: String,
    val hashtags: String,
    val bestTime: String
)

data class ClassifiedReplyResult(
    val category: String,
    val reply: String
)

class GeminiAiService {
    private val systemPrompt = content {
        text(
            "أنت خبير تسويق رقمي وإدارة صفحات Facebook Business محترف تتحدث العربية بطلاقة (بما في ذلك اللهجة المصرية الطبيعية والجذابة). " +
                "قدّم محتوى متنوعًا، طبيعيًا، مبتكرًا دون تكرار أو كليشيهات، ومناسبًا لسياسات Meta الرسمية."
        )
    }

    private fun createTextModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig { thinkingLevel = level }
            },
            systemInstruction = systemPrompt
        )

    private val primaryTextModel by lazy {
        createTextModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    private val fallbackTextModel by lazy {
        createTextModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private val postSchema = Schema.obj(
        properties = mapOf(
            "headline" to Schema.string(description = "عنوان تسويقي جذاب"),
            "content" to Schema.string(description = "نص منشور فيسبوك كامل وطبيعي"),
            "hashtags" to Schema.string(description = "هاشتاجات مناسبة مفصولة بمسافة"),
            "bestTime" to Schema.string(description = "أفضل وقت مقترح للنشر")
        )
    )

    private fun postConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = postSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryPostModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = postConfig(ThinkingLevel.LOW),
            systemInstruction = systemPrompt
        )
    }

    private val fallbackPostModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = postConfig(ThinkingLevel.MINIMAL),
            systemInstruction = systemPrompt
        )
    }

    private val replySchema = Schema.obj(
        properties = mapOf(
            "category" to Schema.enumeration(
                values = listOf("QUESTION", "COMPLIMENT", "COMPLAINT", "PURCHASE", "SPAM", "GENERAL", "FAQ", "ORDER", "SUPPORT", "PRICE"),
                description = "تصنيف الرسالة أو التعليق"
            ),
            "reply" to Schema.string(description = "رد عربي مهذب ومختصر واحترافي")
        )
    )

    private fun replyConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = replySchema
        maxOutputTokens = 2048
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryReplyModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = replyConfig(ThinkingLevel.LOW),
            systemInstruction = systemPrompt
        )
    }

    private val fallbackReplyModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = replyConfig(ThinkingLevel.MINIMAL),
            systemInstruction = systemPrompt
        )
    }

    private val imageModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
            }
        )
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) || TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; failing over to gemini-3.5-flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary model transient failure; failing over to gemini-3.5-flash-lite", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun generateStructuredPost(
        topic: String,
        dialect: PostDialect,
        postType: PostType,
        pageContext: String,
        previousPostsSnippet: String = ""
    ): Result<GeneratedPostResult> = try {
        val prompt = buildString {
            appendLine("اكتب منشور فيسبوك احترافي وجديد كليًا.")
            appendLine("الموضوع: $topic")
            appendLine("نوع المنشور: ${postType.labelAr}")
            appendLine("الأسلوب واللهجة: ${dialect.labelAr}")
            if (pageContext.isNotBlank()) appendLine("معلومات النشاط التجاري: $pageContext")
            if (previousPostsSnippet.isNotBlank()) {
                appendLine("تجنب تكرار الأفكار أو العبارات من المنشورات السابقة التالية:")
                appendLine(previousPostsSnippet.take(700))
            }
            appendLine("أعد النتيجة بالصيغة المطلوبة (headline, content, hashtags, bestTime).")
        }
        val jsonStr = runWithFallback(primaryPostModel, fallbackPostModel) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            sb.toString()
        }
        val obj = JSONObject(jsonStr)
        Result.success(
            GeneratedPostResult(
                headline = obj.optString("headline", ""),
                content = obj.optString("content", ""),
                hashtags = obj.optString("hashtags", ""),
                bestTime = obj.optString("bestTime", "08:00 م")
            )
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "Failed to generate structured post", e)
        Result.failure(e)
    }

    suspend fun streamAssistantPrompt(
        prompt: String,
        onChunk: (String) -> Unit
    ): Result<String> = try {
        val full = runWithFallback(primaryTextModel, fallbackTextModel) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    sb.append(delta)
                    onChunk(sb.toString())
                }
            }
            sb.toString()
        }
        if (full.isBlank()) Result.failure(IllegalStateException("لم يُرجع النموذج أي نص."))
        else Result.success(full)
    } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "AI stream timed out", e)
        Result.failure(Exception("انتهت مهلة التوليد. يرجى المحاولة مجددًا."))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "AI stream failed", e)
        Result.failure(e)
    }

    suspend fun classifyAndSuggestReply(
        text: String,
        isMessage: Boolean,
        businessInfo: String,
        faqRules: String,
        dialect: PostDialect
    ): Result<ClassifiedReplyResult> = try {
        val kind = if (isMessage) "رسالة Messenger واردة" else "تعليق على منشور Facebook"
        val prompt = buildString {
            appendLine("قم بتصنيف $kind واقتراح رد ذكي ومهذب ${dialect.labelAr}:")
            appendLine("النص: \"$text\"")
            if (businessInfo.isNotBlank()) appendLine("معلومات الصفحة/المنتجات: $businessInfo")
            if (faqRules.isNotBlank()) appendLine("قواعد الرد والأسئلة المتكررة: $faqRules")
            appendLine(
                if (isMessage) "استخدم أحد التصنيفات: FAQ, ORDER, SUPPORT, PRICE, GENERAL"
                else "استخدم أحد التصنيفات: QUESTION, COMPLIMENT, COMPLAINT, PURCHASE, SPAM, GENERAL"
            )
        }
        val jsonStr = runWithFallback(primaryReplyModel, fallbackReplyModel) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            sb.toString()
        }
        val obj = JSONObject(jsonStr)
        Result.success(
            ClassifiedReplyResult(
                category = obj.optString("category", "GENERAL"),
                reply = obj.optString("reply", "")
            )
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "Failed to classify/suggest reply", e)
        Result.failure(e)
    }

    suspend fun generatePostImage(prompt: String): Result<Bitmap> = try {
        val bitmap = withTimeout(IMAGE_TIMEOUT_MS) {
            val response = imageModel.generateContent(
                "Clean high-resolution social media marketing graphic without clutter or watermarks. $prompt"
            )
            response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<ImagePart>()
                ?.firstOrNull()?.image
        }
        if (bitmap != null) Result.success(bitmap)
        else Result.failure(IllegalStateException("لم يُرجع نموذج توليد الصور أي صورة. قد يتطلب المشروع خطة Blaze في Firebase."))
    } catch (e: TimeoutCancellationException) {
        Result.failure(Exception("انتهت مهلة توليد الصورة (60 ثانية). يرجى المحاولة مرة أخرى."))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "Image generation failed", e)
        Result.failure(e)
    }
}
