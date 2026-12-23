package com.example.ai

import com.example.data.model.Driver
import com.example.data.model.ServiceTariffItem
import com.example.utils.FarsiUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

class IranOpenAiCompatibleClient {

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(28, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()

    suspend fun testConnection(
        baseUrl: String,
        apiKey: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanBase = baseUrl.trim().removeSuffix("/")
            require(cleanBase.startsWith("https://", true) || cleanBase.startsWith("http://", true)) {
                "آدرس سرور باید با https:// یا http:// شروع شود."
            }
            require(apiKey.isNotBlank()) {
                "کلید دسترسی (API Key) درگاه وارد نشده است."
            }
            val request = Request.Builder()
                .url("$cleanBase/models")
                .addHeader("Authorization", "Bearer ${apiKey.trim()}")
                .get()
                .build()
            httpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val body = resp.body?.string().orEmpty()
                    throw IOException("پاسخ سرور: HTTP ${resp.code} ${extractErrorMessage(body)}")
                }
                "اتصال مستقیم به درگاه بدون فیلترشکن با موفقیت برقرار شد (HTTP ${resp.code})."
            }
        }
    }

    suspend fun transcribeAudio(
        baseUrl: String,
        apiKey: String,
        audioModel: String,
        audioBytes: ByteArray
    ): String = withContext(Dispatchers.IO) {
        if (audioBytes.size < 512) {
            throw IllegalArgumentException("صدای ضبط‌شده کوتاه یا خالی است.")
        }
        val cleanBase = baseUrl.trim().removeSuffix("/")
        val cleanKey = apiKey.trim()
        require(cleanBase.isNotBlank() && cleanKey.isNotBlank()) {
            "درگاه بدون فیلترشکن هنوز تنظیم نشده است."
        }

        val multipart = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(
                "file",
                "voice_order.m4a",
                audioBytes.toRequestBody("audio/mp4".toMediaType())
            )
            .addFormDataPart("model", audioModel.ifBlank { VoiceAiPreferences.DEFAULT_AUDIO_MODEL })
            .addFormDataPart("language", "fa")
            .addFormDataPart("response_format", "json")
            .build()

        val request = Request.Builder()
            .url("$cleanBase/audio/transcriptions")
            .addHeader("Authorization", "Bearer $cleanKey")
            .post(multipart)
            .build()

        httpClient.newCall(request).execute().use { resp ->
            val rawBody = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IOException("خطای تبدیل صدا به متن (HTTP ${resp.code}): ${extractErrorMessage(rawBody)}")
            }
            val json = JSONObject(rawBody)
            val text = json.optString("text").trim()
            if (text.isBlank()) {
                throw IllegalStateException("متنی از فایل صوتی استخراج نشد.")
            }
            text
        }
    }

    suspend fun extractOrderFromText(
        baseUrl: String,
        apiKey: String,
        chatModel: String,
        transcriptText: String,
        tariffs: List<ServiceTariffItem>,
        drivers: List<Driver>
    ): VoiceOrderExtraction = withContext(Dispatchers.IO) {
        val cleanBase = baseUrl.trim().removeSuffix("/")
        val cleanKey = apiKey.trim()
        val cleanText = transcriptText.trim()
        require(cleanBase.isNotBlank() && cleanKey.isNotBlank()) {
            "درگاه بدون فیلترشکن تنظیم نشده است."
        }
        require(cleanText.isNotBlank()) {
            "متن گفتار خالی است."
        }

        val systemPrompt = """
            تو دستیار هوشمند ثبت سفارش قالیشویی بزبان فارسی هستی. تمام لهجه‌ها و گویش‌های فارسی ایران را دقیق درک می‌کنی.
            خروجی باید فقط یک شیء JSON معتبر مطابق ساختار زیر باشد (بدون هیچ متن اضافه یا کدبلاک):
            {
              "transcript": "متن تمیزشده سفارش",
              "customerName": "",
              "customerPhone": "09xxxxxxxxx",
              "useLatestIncomingCall": false,
              "customerAddress": "",
              "subscriptionCode": "",
              "carpets": [
                {
                  "carpetTypeHint": "",
                  "lengthMeters": 4.0,
                  "widthMeters": 3.0,
                  "areaSqm": 12.0,
                  "quantity": 1,
                  "serviceHints": ["شستشوی عادی"],
                  "hasStain": false,
                  "stainDetails": "",
                  "notes": ""
                }
              ],
              "pickupDate": "YYYY/MM/DD",
              "deliveryDate": "YYYY/MM/DD",
              "discountAmount": 0,
              "depositAmount": 0,
              "paymentMethodKey": "unpaid",
              "driverNameHint": "",
              "notes": "",
              "confidenceWarnings": []
            }
            قواعد:
            - هرگز لقب «آقا»، «آقای»، «خانم»، «بانو»، «مهندس»، «دکتر» یا «حاج» را اول customerName ننویس (مثلاً «سفارش آقای بخشی» => "بخشی").
            - اگر کاربر گفت «آخرین تماس»، «تماس آخر» یا «تماس اخیر» و شماره نداد، useLatestIncomingCall را true بگذار و customerPhone را خالی بگذار.
            - شماره‌های ایرانی (حتی +98 یا 0098) همیشه با 0 اول نوشته شوند (مثل 09123456789).
            - paymentMethodKey فقط یکی از unpaid | cash | pos | card_to_card | online باشد.
            - اعداد محاوره مثل «پونصد تومن بیعانه» یعنی 500000 و «صد تومن تخفیف» یعنی 100000.
            - متراژ استاندارد: 12 متری -> 4x3، 9 متری -> 3.5x2.5، 6 متری -> 3x2، 4 متری/قالیچه -> 2.5x1.5، کناره -> 3x1.
        """.trimIndent()

        val today = FarsiUtils.getCurrentJalaliDate(0)
        val tomorrow = FarsiUtils.getCurrentJalaliDate(1)
        val dayAfter = FarsiUtils.getCurrentJalaliDate(2)
        val plus3 = FarsiUtils.getCurrentJalaliDate(3)
        val activeTariffs = tariffs.filter { it.isActive }
        val carpetTypes = activeTariffs.filter {
            it.category.contains("carpet", true) || it.category.contains("wash", true) || it.unit.contains("متر")
        }.joinToString("، ") { it.name }
        val serviceTypes = activeTariffs.filter {
            it.category.contains("service", true) || it.category.contains("repair", true) || it.category.contains("extra", true)
        }.joinToString("، ") { it.name }
        val driverNames = drivers.joinToString("، ") { it.name }

        val userPrompt = """
            متن سفارش: «$cleanText»

            مرجع کارخانه:
            امروز: $today | فردا: $tomorrow | پس‌فردا: $dayAfter | 3 روز بعد: $plus3
            انواع فرش کارخانه: ${carpetTypes.ifBlank { "ماشینی 700 شانه، ماشینی 1200 شانه، دستبافت کاشان، موکت و گلیم" }}
            خدمات فعال: ${serviceTypes.ifBlank { "شستشوی عادی، اعلاشویی و نانو، لکه‌بری تخصصی، رفوگری و ترمیمی" }}
            رانندگان: ${driverNames.ifBlank { "نامشخص" }}
        """.trimIndent()

        val payload = JSONObject().apply {
            put("model", chatModel.ifBlank { VoiceAiPreferences.DEFAULT_CHAT_MODEL })
            put("temperature", 0.1)
            put("response_format", JSONObject().put("type", "json_object"))
            put("messages", JSONArray().apply {
                put(JSONObject().put("role", "system").put("content", systemPrompt))
                put(JSONObject().put("role", "user").put("content", userPrompt))
            })
        }

        val request = Request.Builder()
            .url("$cleanBase/chat/completions")
            .addHeader("Authorization", "Bearer $cleanKey")
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        httpClient.newCall(request).execute().use { resp ->
            val rawBody = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IOException("خطای تحلیل هوشمند (HTTP ${resp.code}): ${extractErrorMessage(rawBody)}")
            }
            val root = JSONObject(rawBody)
            val contentJson = root.optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content")
                ?.trim()
                .orEmpty()
            if (contentJson.isBlank()) {
                throw IllegalStateException("پاسخ JSON از سرویس دریافت نشد.")
            }
            val normalizedJson = stripJsonCodeFenceIfAny(contentJson)
            PersianVoiceOrderMapper.parseVoiceOrderResponseJson(normalizedJson)
        }
    }

    private fun stripJsonCodeFenceIfAny(raw: String): String {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("```")) return trimmed
        val firstBrace = trimmed.indexOf('{')
        val lastBrace = trimmed.lastIndexOf('}')
        return if (firstBrace >= 0 && lastBrace > firstBrace) {
            trimmed.substring(firstBrace, lastBrace + 1)
        } else {
            trimmed
        }
    }

    private fun extractErrorMessage(body: String): String {
        return runCatching {
            val obj = JSONObject(body)
            obj.optJSONObject("error")?.optString("message")
                ?.takeIf { it.isNotBlank() }
                ?: obj.optString("message").takeIf { it.isNotBlank() }
                ?: ""
        }.getOrDefault("")
    }
}
