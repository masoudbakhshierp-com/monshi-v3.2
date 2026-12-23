package com.example.ai

import android.util.Log
import com.example.data.model.NeshanCandidate
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseStoppedException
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
import org.json.JSONException
import org.json.JSONObject

data class NeshanAddressQueryPlan(
    val detectedCity: String,
    val primaryNeshanQuery: String,
    val fallbackNeshanQuery: String,
    val buildingDetails: String,
    val interpretationSummary: String,
    val queryWithPlaque: String = ""
)

data class NeshanAddressMatchResult(
    val bestCandidateIndex: Int,
    val selectedCandidate: NeshanCandidate,
    val extractedAddress: String,
    val confidence: String,
    val reason: String
)

data class RankedAddressCandidate(
    val candidate: NeshanCandidate,
    val rank: Int,
    val similarityScore: Int,
    val similarityPercent: Int,
    val distanceKm: Double?,
    val totalScore: Double,
    val extractedAddress: String,
    val confidence: String,
    val reason: String
)

sealed interface NeshanAiAddressUiState {
    data object Idle : NeshanAiAddressUiState
    data class Analyzing(
        val sourceAddress: String,
        val statusMessage: String
    ) : NeshanAiAddressUiState

    data class Success(
        val sourceAddress: String,
        val extractedAddress: String,
        val selectedCandidate: NeshanCandidate,
        val confidence: String,
        val reason: String
    ) : NeshanAiAddressUiState

    data class NoMatch(
        val sourceAddress: String,
        val searchedQuery: String,
        val message: String
    ) : NeshanAiAddressUiState

    data class Error(
        val sourceAddress: String,
        val message: String
    ) : NeshanAiAddressUiState
}

class NeshanAddressAiAnalyzer {

    companion object {
        private const val TAG = "NeshanAddressAi"
        private const val PRIMARY_MODEL = "gemini-4-hydrogen"
        private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L

        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded"
        )
    }

    private val queryPlanSchema = Schema.obj(
        properties = mapOf(
            "detectedCity" to Schema.string(
                description = "نام شهر تشخیص‌داده‌شده در آدرس به فارسی (در صورت نبودن نام شهر در آدرس، نام شهر پیش‌فرض کارخانه)"
            ),
            "primaryNeshanQuery" to Schema.string(
                description = "عبارت کوتاه، دقیق و قابل جستجو در نقشه نشان (شامل محله، خیابان یا بلوار اصلی و کوچه اصلی؛ بدون پلاک، طبقه، واحد، زنگ یا نام مغازه متفرقه)"
            ),
            "fallbackNeshanQuery" to Schema.string(
                description = "عبارت گسترده‌تر و مطمئن‌تر (مثلاً فقط نام محله و خیابان اصلی) برای زمانی که جستجوی اول نتیجه‌ای برنگرداند"
            ),
            "buildingDetails" to Schema.string(
                description = "جزئیات پلاک، طبقه، واحد، زنگ یا نشانه تکمیلی آدرس ورودی (یا خالی اگر ندارد)"
            ),
            "interpretationSummary" to Schema.string(
                description = "خلاصه کوتاه فارسی درباره ساختار استخراج‌شده از آدرس مشتری"
            )
        ),
        optionalProperties = listOf("detectedCity", "fallbackNeshanQuery", "buildingDetails", "interpretationSummary")
    )

    private val matchRankSchema = Schema.obj(
        properties = mapOf(
            "bestCandidateIndex" to Schema.integer(
                description = "اندیس عددی (شروع از 0) نزدیک‌ترین و منطبق‌ترین نتیجه از فهرست نتایج نقشه نشان"
            ),
            "extractedAddress" to Schema.string(
                description = "آدرس پستی کامل، استاندارد و تمیز به فارسی که نام خیابان/محله تاییدشده نقشه نشان را با جزئیات پلاک/واحد/کوچه مشتری ترکیب می‌کند"
            ),
            "confidence" to Schema.enumeration(
                values = listOf("high", "medium", "low"),
                description = "میزان تطابق آدرس مشتری با نتیجه منتخب نقشه نشان"
            ),
            "analysisReason" to Schema.string(
                description = "توضیح کوتاه یک‌جمله‌ای به فارسی درباره دلیل انتخاب این آدرس به عنوان نزدیک‌ترین گزینه روی نقشه نشان"
            )
        ),
        optionalProperties = listOf("analysisReason")
    )

    private val querySystemInstruction = content {
        text(
            """
            تو متخصص پردازش آدرس‌های فارسی ایران و موتور جستجوی نقشه بلد (Balad Maps) هستی.
            کاربر در مرحله اول ثبت سفارش قالیشویی آدرس را به صورت محاوره‌ای، ناقص، دارای غلط املایی یا همراه با جزئیات واحد و پلاک وارد می‌کند.
            وظیفه تو استخراج بهترین عبارت‌های جستجو برای API نقشه بلد است:
            1. در primaryNeshanQuery خیابان، بلوار و کوچه را به شکل تمیز استخراج کن و طبقه، واحد، زنگ و توضیحات آپارتمان را در buildingDetails نگه دار.
            2. اختصارات متداول آدرس‌های ایرانی را اصلاح کن (مثلاً «خ» -> خیابان، «ک» -> کوچه، «بل» -> بلوار، «م» -> میدان، «آباد» چسبیده/جدا مثل «سعادت اباد» -> «سعادت آباد»).
            3. اگر نام شهر در متن نبود از شهر کارخانه استفاده کن.
            4. fallbackNeshanQuery را کمی کلی‌تر (مثلاً محله + خیابان اصلی) بنویس تا اگر کوچه در نقشه ثبت نشده بود، محدوده نزدیک پیدا شود.
            """.trimIndent()
        )
    }

    private val rankSystemInstruction = content {
        text(
            """
            تو متخصص تطبیق هوشمند آدرس مشتری با نتایج واقعی نقشه بلد (Balad Maps) هستی.
            آدرس خام مشتری و فهرست نتایج برگردانده‌شده از نقشه بلد به تو داده می‌شود.
            وظیفه تو:
            1. نزدیک‌ترین و دقیق‌ترین نتیجه را بر اساس تطابق نام شهر، محله، بزرگراه/بلوار/خیابان اصلی، فرعی/کوچه و پلاک انتخاب کن (bestCandidateIndex).
            2. یک آدرس استاندارد، تمیز و قابل استفاده برای راننده (extractedAddress) تولید کن که موقعیت تاییدشده نقشه بلد را حفظ کند و جزئیات پلاک/واحد/کوچه مشتری را هم در انتهای آن بیاورد.
            3. هرگز مختصات یا خیابانی که در لیست نتایج نیست اختراع نکن؛ فقط از بین نتایج ارائه‌شده انتخاب کن.
            """.trimIndent()
        )
    }

    private fun buildGenerationConfig(schema: Schema, level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = schema
        maxOutputTokens = 4096
        temperature = 0.1f
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryQueryModel: GenerativeModel by lazy {
        // gemini-4-hydrogen defaults to HIGH and rejects MINIMAL with HTTP 400; LOW keeps latency low.
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = buildGenerationConfig(queryPlanSchema, ThinkingLevel.LOW),
            systemInstruction = querySystemInstruction
        )
    }

    private val fallbackQueryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = buildGenerationConfig(queryPlanSchema, ThinkingLevel.MINIMAL),
            systemInstruction = querySystemInstruction
        )
    }

    private val primaryRankModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = buildGenerationConfig(matchRankSchema, ThinkingLevel.LOW),
            systemInstruction = rankSystemInstruction
        )
    }

    private val fallbackRankModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = buildGenerationConfig(matchRankSchema, ThinkingLevel.MINIMAL),
            systemInstruction = rankSystemInstruction
        )
    }

    suspend fun extractNeshanQueries(
        rawAddress: String,
        workshopCity: String,
        workshopAddress: String
    ): NeshanAddressQueryPlan {
        val clean = rawAddress.trim()
        require(clean.length >= 3) { "آدرس برای تحلیل هوشمند بسیار کوتاه است." }

        val prompt = content {
            text(
                """
                آدرس ورودی مشتری در مرحله اول:
                «$clean»

                اطلاعات مرجع محدوده کارخانه:
                - شهر پیش‌فرض کارخانه: ${workshopCity.ifBlank { "نامشخص" }}
                - آدرس کارخانه: ${workshopAddress.ifBlank { "ثبت نشده" }}

                عبارت‌های جستجوی بهینه برای نقشه بلد و جزئیات ساختمان را در قالب JSON استخراج کن.
                """.trimIndent()
            )
        }

        val jsonText = streamJsonWithFallback(
            primary = primaryQueryModel,
            fallback = fallbackQueryModel,
            prompt = prompt
        )
        return parseQueryPlanJson(jsonText, fallbackAddress = clean, fallbackCity = workshopCity)
    }

    suspend fun selectBestNeshanMatch(
        rawAddress: String,
        queryPlan: NeshanAddressQueryPlan,
        candidates: List<NeshanCandidate>
    ): NeshanAddressMatchResult {
        require(candidates.isNotEmpty()) { "فهرست نتایج نقشه بلد خالی است." }

        val limited = candidates.take(15)
        val candidatesBlock = limited.mapIndexed { idx, c ->
            buildString {
                append("[$idx] عنوان: ${c.title}")
                if (c.neighbourhood.isNotBlank()) append(" | محله: ${c.neighbourhood}")
                if (c.address.isNotBlank()) append(" | نشانی بلد: ${c.address}")
                append(" | مختصات: (${c.lat}, ${c.lng})")
            }
        }.joinToString("\n")

        val prompt = content {
            text(
                """
                آدرس خام مشتری در مرحله اول:
                «${rawAddress.trim()}»

                تحلیل اولیه:
                - شهر: ${queryPlan.detectedCity.ifBlank { "نامشخص" }}
                - عبارت جستجو: ${queryPlan.primaryNeshanQuery}
                - جزئیات پلاک/واحد مشتری: ${queryPlan.buildingDetails.ifBlank { "ندارد" }}

                نتایج واقعی دریافت‌شده از نقشه بلد:
                $candidatesBlock

                نزدیک‌ترین گزینه را بر اساس اندیس [0..${limited.lastIndex}] انتخاب و آدرس نهایی استاندارد را استخراج کن.
                """.trimIndent()
            )
        }

        val jsonText = streamJsonWithFallback(
            primary = primaryRankModel,
            fallback = fallbackRankModel,
            prompt = prompt
        )
        return parseMatchRankJson(
            rawJson = jsonText,
            rawAddress = rawAddress,
            queryPlan = queryPlan,
            candidates = limited
        )
    }

    internal fun parseQueryPlanJson(
        rawJson: String,
        fallbackAddress: String,
        fallbackCity: String
    ): NeshanAddressQueryPlan {
        val obj = try {
            JSONObject(rawJson)
        } catch (e: JSONException) {
            throw IllegalStateException("پاسخ هوش مصنوعی برای تحلیل آدرس معتبر نبود؛ لطفاً دوباره تلاش کنید.", e)
        }
        val detectedCity = obj.optString("detectedCity").trim().ifBlank { fallbackCity.trim() }
        val primaryQuery = obj.optString("primaryNeshanQuery").trim().ifBlank { fallbackAddress.trim() }
        val fallbackQuery = obj.optString("fallbackNeshanQuery").trim()
        val buildingDetails = obj.optString("buildingDetails").trim()
        val summary = obj.optString("interpretationSummary").trim()
        return NeshanAddressQueryPlan(
            detectedCity = detectedCity,
            primaryNeshanQuery = primaryQuery,
            fallbackNeshanQuery = fallbackQuery,
            buildingDetails = buildingDetails,
            interpretationSummary = summary
        )
    }

    internal fun parseMatchRankJson(
        rawJson: String,
        rawAddress: String,
        queryPlan: NeshanAddressQueryPlan,
        candidates: List<NeshanCandidate>
    ): NeshanAddressMatchResult {
        require(candidates.isNotEmpty()) { "فهرست نتایج نقشه نشان خالی است." }
        val obj = try {
            JSONObject(rawJson)
        } catch (e: JSONException) {
            throw IllegalStateException("ساختار پاسخ هوش مصنوعی در تطبیق آدرس معتبر نبود؛ لطفاً دوباره تلاش کنید.", e)
        }
        val rawIdx = obj.optInt("bestCandidateIndex", 0)
        val safeIdx = rawIdx.coerceIn(0, candidates.lastIndex)
        val chosen = candidates[safeIdx]
        val defaultMerged = buildString {
            val base = chosen.address.ifBlank { chosen.title }.trim()
            append(base)
            if (queryPlan.buildingDetails.isNotBlank() && !base.contains(queryPlan.buildingDetails)) {
                if (isNotEmpty()) append("، ")
                append(queryPlan.buildingDetails)
            }
        }.ifBlank { rawAddress.trim() }

        val extracted = obj.optString("extractedAddress").trim().ifBlank { defaultMerged }
        val confidence = obj.optString("confidence").trim().lowercase().let {
            if (it in setOf("high", "medium", "low")) it else "medium"
        }
        val reason = obj.optString("analysisReason").trim().ifBlank {
            "نزدیک‌ترین آدرس منطبق با «${chosen.title}» روی نقشه بلد استخراج شد."
        }
        return NeshanAddressMatchResult(
            bestCandidateIndex = safeIdx,
            selectedCandidate = chosen,
            extractedAddress = extracted,
            confidence = confidence,
            reason = reason
        )
    }

    private suspend fun streamJsonWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        prompt: Content
    ): String {
        val raw = try {
            runWithFallback(primary = primary, fallback = fallback) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                    }
                }
                buffer.toString().trim()
            }
        } catch (e: ResponseStoppedException) {
            throw IllegalStateException(
                "پاسخ هوش مصنوعی به دلیل محدودیت خروجی یا محتوا متوقف شد؛ لطفاً آدرس را کوتاه‌تر بنویسید.",
                e
            )
        }
        if (raw.isBlank()) {
            throw IllegalStateException("مدل هوش مصنوعی پاسخی برای تحلیل آدرس برنگرداند.")
        }
        return raw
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
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over to $FALLBACK_MODEL", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; failing over to $FALLBACK_MODEL", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }
}
