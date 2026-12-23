package com.example.ai

import android.util.Log
import com.example.data.model.Driver
import com.example.data.model.ServiceTariffItem
import com.example.utils.FarsiUtils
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

class PersianVoiceOrderParser {

    companion object {
        private const val TAG = "PersianVoiceOrderParser"
        private const val PRIMARY_MODEL = "gemini-4-hydrogen"
        private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L
        private const val MIN_AUDIO_BYTES = 512
        private const val MAX_AUDIO_BYTES = 18 * 1024 * 1024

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

    private val voiceOrderSchema = Schema.obj(
        properties = mapOf(
            "transcript" to Schema.string(
                description = "دقیق‌ترین متن پیاده‌سازی‌شده به زبان فارسی معیار و خوانا از گفتار کاربر"
            ),
            "customerName" to Schema.string(
                description = "نام و نام خانوادگی خالص مشتری بدون هیچ لقب یا پیشوند (بدون آقا، آقای، خانم، مهندس، دکتر؛ یا خالی اگر گفته نشده)"
            ),
            "customerPhone" to Schema.string(
                description = "شماره تماس مشتری با ارقام انگلیسی و شروع با 0 مانند 09123456789 یا 021... حتی اگر +98 بود (یا خالی اگر گفته نشده یا از آخرین تماس استفاده می‌شود)"
            ),
            "useLatestIncomingCall" to Schema.boolean(
                description = "true اگر گوینده خواست از آخرین تماس ورودی/تماس آخر استفاده شود و شماره نخواند؛ در غیر این صورت false"
            ),
            "customerAddress" to Schema.string(
                description = "آدرس کامل پستی، محله، خیابان، کوچه، پلاک و واحد (یا خالی اگر گفته نشده)"
            ),
            "subscriptionCode" to Schema.string(
                description = "کد اشتراک یا شماره پرونده مشتری اگر در صدا ذکر شده (یا خالی)"
            ),
            "carpets" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "carpetTypeHint" to Schema.string(
                            description = "نوع یا جنس فرش/موکت/قالیچه مطابق فهرست تعرفه‌ها (مثل ماشینی 1200 شانه، دستبافت کاشان، موکت و گلیم)"
                        ),
                        "lengthMeters" to Schema.double(
                            description = "طول فرش به متر (در صورت ذکر ابعاد مثلا 4 در 3، یا 0 اگر فقط متراژ گفته شده)"
                        ),
                        "widthMeters" to Schema.double(
                            description = "عرض فرش به متر (در صورت ذکر ابعاد، یا 0 اگر فقط متراژ گفته شده)"
                        ),
                        "areaSqm" to Schema.double(
                            description = "مساحت کل به مترمربع (مثل 12 یا 9 یا 6؛ اگر ابعاد گفته شده طول*عرض)"
                        ),
                        "quantity" to Schema.integer(
                            description = "تعداد تخته فرش با این مشخصات (پیش‌فرض 1)"
                        ),
                        "serviceHints" to Schema.array(
                            items = Schema.string(),
                            description = "لیست خدمات درخواستی مثل شستشوی عادی، اعلاشویی و نانو، لکه‌بری تخصصی، رفوگری و ترمیمی، شیرازه دوزی"
                        ),
                        "hasStain" to Schema.boolean(
                            description = "آیا لکه، چربی، سوختگی یا کثیفی خاص ذکر شده است؟"
                        ),
                        "stainDetails" to Schema.string(
                            description = "شرح لکه یا آسیب فرش (یا خالی)"
                        ),
                        "notes" to Schema.string(
                            description = "توضیحات اختصاصی همین تخته فرش (یا خالی)"
                        )
                    ),
                    optionalProperties = listOf(
                        "lengthMeters",
                        "widthMeters",
                        "stainDetails",
                        "notes"
                    )
                ),
                description = "لیست تخته فرش‌ها و اقلام ثبت‌شده در سفارش"
            ),
            "pickupDate" to Schema.string(
                description = "تاریخ جمع‌آوری به فرمت شمسی YYYY/MM/DD (یا خالی برای پیش‌فرض امروز)"
            ),
            "deliveryDate" to Schema.string(
                description = "تاریخ تحویل به فرمت شمسی YYYY/MM/DD (یا خالی برای پیش‌فرض)"
            ),
            "discountAmount" to Schema.integer(
                description = "مبلغ تخفیف به تومان به صورت عدد صحیح (مثلا 100000 برای صد هزار تومان؛ یا 0)"
            ),
            "depositAmount" to Schema.integer(
                description = "مبلغ بیعانه یا پیش‌پرداخت به تومان به صورت عدد صحیح (مثلا 500000؛ یا 0)"
            ),
            "paymentMethodKey" to Schema.enumeration(
                values = listOf("unpaid", "cash", "pos", "card_to_card", "online"),
                description = "روش پرداخت: unpaid پرداخت نشده، cash نقدی، pos کارتخوان، card_to_card کارت به کارت، online پرداخت آنلاین"
            ),
            "driverNameHint" to Schema.string(
                description = "نام سفیر یا راننده اگر ذکر شده باشد (یا خالی)"
            ),
            "notes" to Schema.string(
                description = "توضیحات کلی سفارش مثل زمان مراجعه، طبقه، بدون آسانسور، حساسیت شستشو (یا خالی)"
            ),
            "confidenceWarnings" to Schema.array(
                items = Schema.string(),
                description = "هشدارهای کوتاه فارسی در صورت ابهام یا نامشخص بودن بخشی از صدا جهت بررسی توسط اپراتور"
            )
        ),
        optionalProperties = listOf(
            "customerName",
            "customerPhone",
            "customerAddress",
            "subscriptionCode",
            "pickupDate",
            "deliveryDate",
            "discountAmount",
            "depositAmount",
            "driverNameHint",
            "notes",
            "confidenceWarnings",
            "useLatestIncomingCall"
        )
    )

    private val sharedSystemInstruction = content {
        text(
            """
            تو دستیار هوشمند و متخصص ثبت سفارش قالیشویی بزبان فارسی هستی.
            وظیفه تو گوش دادن دقیق به ویس یا خواندن دستور متنی اپراتور/منشی با هر لهجه و گویش ایرانی (تهرانی، اصفهانی، شیرازی، مشهدی، تبریزی، شمالی، جنوبی، کردی، لری، محاوره‌ای و تندگویی) است.
            سفارش را به صورت دقیق، بدون حدس‌های بی‌اساس و کاملاً ساختاریافته استخراج کن.

            قواعد کلیدی درک محاوره فارسی و قالیشویی:
            1. نام مشتری بدون پیشوند/لقب: هرگز «آقا»، «آقای»، «خانم»، «بانو»، «سرکار»، «جناب»، «مهندس»، «دکتر»، «حاج» را در ابتدای customerName ثبت نکن؛ مثلاً «سفارش آقای بخشی» => customerName: "بخشی" و «خانم مریم کریمی» => customerName: "مریم کریمی".
            2. شماره تماس و آخرین تماس:
               - همه شماره‌های ایرانی (موبایل یا ثابت، حتی اگر با +98 یا 0098 باشد) را به فرمت شروع با 0 و ارقام انگلیسی تبدیل کن (مثلاً +989123456789 -> "09123456789").
               - اگر گوینده گفت «آخرین تماس»، «تماس آخر»، «تماس اخیر» یا «همین تماس» و شماره‌ای نخواند، حتماً useLatestIncomingCall را true بگذار و customerPhone را خالی بگذار.
            3. واحدهای پول ایران: در محاوره مردم گاهی می‌گویند «صد تومن» یا «پونصد تومن» یا «دو میلیون» که منظورشان در قالیشویی معمولاً «۱۰۰,۰۰۰ تومان»، «۵۰۰,۰۰۰ تومان» یا «۲,۰۰۰,۰۰۰ تومان» است؛ با توجه به زمینه (بیعانه/تخفیف) به تومان واقعی تبدیل کن، ولی اگر گفت «پنجاه هزار تومان» همان 50000 است.
            4. ابعاد و متراژ فرش:
               - «دوازده متری» => areaSqm: 12, lengthMeters: 4, widthMeters: 3
               - «نه متری» => areaSqm: 9, lengthMeters: 3.5, widthMeters: 2.5
               - «شش متری» => areaSqm: 6, lengthMeters: 3, widthMeters: 2
               - «چهار متری» یا «قالیچه» => areaSqm: 4, lengthMeters: 2.5, widthMeters: 1.5
               - «سه متری» => areaSqm: 3, lengthMeters: 2, widthMeters: 1.5
               - «کناره» یا «راهرو» => اگر طول/عرض گفته نشده 3 در 1، و اگر گفته شد «کناره 4 متری» یعنی 4 در 1.
               - اگر چند نوع/ابعاد مختلف گفته شد هر کدام را آیتم جداگانه در carpets بگذار و quantity همان نوع را دقیق تنظیم کن.
            5. تطبیق با لیست تعرفه‌ها و خدمات و رانندگان کارخانه که در پیام کاربر ارسال شده: نزدیک‌ترین نام دقیق از لیست را در carpetTypeHint و serviceHints و driverNameHint بگذار.
            6. تاریخ‌های نسبی («امروز»، «فردا»، «پس‌فردا»، «سه روز دیگه»، «پنجشنبه») را با توجه به تاریخ شمسی مرجع امروز به فرمت دقیق YYYY/MM/DD شمسی تبدیل کن.
            7. هرگز فیلد خالی را با داده جعلی پر نکن؛ اگر بخشی گفته نشده رشته خالی یا 0 برگردان و در صورت نیاز در confidenceWarnings یادآوری کن تا کاربر قبل از تایید نهایی بازبینی کند.
            """.trimIndent()
        )
    }

    private fun buildGenerationConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = voiceOrderSchema
        maxOutputTokens = 4096
        temperature = 0.1f
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel: GenerativeModel by lazy {
        // gemini-4-hydrogen defaults to HIGH and rejects MINIMAL with HTTP 400; LOW balances speed and accuracy.
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = buildGenerationConfig(ThinkingLevel.LOW),
            systemInstruction = sharedSystemInstruction
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = buildGenerationConfig(ThinkingLevel.MINIMAL),
            systemInstruction = sharedSystemInstruction
        )
    }

    suspend fun parseAudioOrder(
        audioBytes: ByteArray,
        tariffs: List<ServiceTariffItem>,
        drivers: List<Driver>
    ): VoiceOrderExtraction {
        if (audioBytes.size < MIN_AUDIO_BYTES) {
            throw IllegalArgumentException("صدای ضبط‌شده بسیار کوتاه یا خالی است؛ لطفاً واضح‌تر صحبت کنید.")
        }
        if (audioBytes.size > MAX_AUDIO_BYTES) {
            throw IllegalArgumentException("حجم فایل صوتی بیش از حد مجاز است؛ لطفاً سفارش را در یک ویس کوتاه‌تر بیان کنید.")
        }

        val contextPrompt = buildContextPrompt(tariffs = tariffs, drivers = drivers)
        val promptContent = content {
            inlineData(audioBytes, "audio/mp4")
            text(
                """
                به این فایل صوتی فارسی گوش بده، متن کامل آن را با تمام جزئیات پیاده‌سازی کن و اطلاعات سفارش قالیشویی را در قالب JSON استخراج کن.
                $contextPrompt
                """.trimIndent()
            )
        }
        return executeStructuredExtraction(promptContent)
    }

    suspend fun parseTextOrder(
        spokenOrTypedText: String,
        tariffs: List<ServiceTariffItem>,
        drivers: List<Driver>
    ): VoiceOrderExtraction {
        val cleanText = spokenOrTypedText.trim()
        if (cleanText.isBlank()) {
            throw IllegalArgumentException("متن سفارش خالی است؛ لطفاً مشخصات سفارش را بیان یا تایپ کنید.")
        }

        val contextPrompt = buildContextPrompt(tariffs = tariffs, drivers = drivers)
        val promptContent = content {
            text(
                """
                متن سفارش زیر را تحلیل کن و در فیلد transcript عین متن تمیزشده را قرار بده و تمام بخش‌های سفارش را در JSON استخراج کن:

                متن کاربر:
                «$cleanText»

                $contextPrompt
                """.trimIndent()
            )
        }
        return executeStructuredExtraction(promptContent)
    }

    private suspend fun executeStructuredExtraction(prompt: Content): VoiceOrderExtraction {
        val rawJson = try {
            runWithFallback { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                    }
                }
                buffer.toString()
            }
        } catch (e: ResponseStoppedException) {
            throw IllegalStateException(
                "پاسخ هوش مصنوعی به دلیل محدودیت خروجی یا محتوا متوقف شد؛ لطفاً دستور را کوتاه‌تر یا واضح‌تر بیان کنید.",
                e
            )
        }
        if (rawJson.isBlank()) {
            throw IllegalStateException("مدل هوش مصنوعی پاسخی برنگرداند؛ لطفاً دوباره تلاش کنید.")
        }
        return try {
            PersianVoiceOrderMapper.parseVoiceOrderResponseJson(rawJson)
        } catch (e: JSONException) {
            throw IllegalStateException(
                "ساختار پاسخ هوش مصنوعی قابل خواندن نبود؛ لطفاً دوباره تلاش کنید.",
                e
            )
        }
    }

    private fun buildContextPrompt(
        tariffs: List<ServiceTariffItem>,
        drivers: List<Driver>
    ): String {
        val today = FarsiUtils.getCurrentJalaliDate(0)
        val tomorrow = FarsiUtils.getCurrentJalaliDate(1)
        val dayAfterTomorrow = FarsiUtils.getCurrentJalaliDate(2)
        val plus3Days = FarsiUtils.getCurrentJalaliDate(3)

        val activeTariffs = tariffs.filter { it.isActive }
        val carpetTypes = activeTariffs.filter {
            it.category.contains("carpet", ignoreCase = true) ||
                it.category.contains("wash", ignoreCase = true) ||
                it.unit.contains("متر")
        }.joinToString("، ") { "${it.name} (${it.rate} تومان/متر)" }
            .ifBlank { "ماشینی 700 شانه، ماشینی 1200 شانه، ماشینی 1500 شانه، دستبافت کاشان، دستبافت تبریز، دستبافت ابریشم قم، موکت و گلیم، فرش بلژیکی و فانتزی" }

        val serviceTypes = activeTariffs.filter {
            it.category.contains("service", ignoreCase = true) ||
                it.category.contains("repair", ignoreCase = true) ||
                it.category.contains("extra", ignoreCase = true)
        }.joinToString("، ") { it.name }
            .ifBlank { "شستشوی عادی، اعلاشویی و نانو، لکه‌بری تخصصی، رفوگری و ترمیمی، شیرازه دوزی" }

        val driverNames = drivers.joinToString("، ") { it.name }.ifBlank { "ثبت نشده" }

        return """
            اطلاعات مرجع کارخانه برای تطبیق دقیق:
            - تاریخ شمسی امروز: $today
            - فردا: $tomorrow | پس‌فردا: $dayAfterTomorrow | سه روز بعد: $plus3Days
            - انواع فرش فعال کارخانه: $carpetTypes
            - خدمات تخصصی فعال: $serviceTypes
            - لیست رانندگان و سفیران فعلی: $driverNames
        """.trimIndent()
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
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
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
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
