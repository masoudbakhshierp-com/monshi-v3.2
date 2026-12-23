package com.example.data.remote

import android.util.Base64
import com.example.call.CustomerCallCache
import com.example.data.model.CarpetItem
import com.example.data.model.ChatMessage
import com.example.data.model.Customer
import com.example.data.model.Driver
import com.example.data.model.DriverOfficeSettlement
import com.example.data.model.ManagerSession
import com.example.data.model.NeshanCandidate
import com.example.data.model.Order
import com.example.data.model.InventoryItem
import com.example.data.model.PanelSubscriptionState
import com.example.data.model.PaymentMethod
import com.example.data.model.PaymentStatus
import com.example.data.model.ServiceTariffItem
import com.example.data.model.SmsTemplate
import com.example.data.model.SmsTemplateParam
import com.example.data.model.SettlementStatus
import com.example.data.model.WashStage
import com.example.data.model.WorkshopSettings
import com.example.utils.DriverChatUtils
import com.example.utils.FarsiUtils
import com.example.utils.IranCityLocator
import com.example.utils.TimestampUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

class SessionExpiredException(message: String) : IllegalStateException(message)

class SupabaseConflictException(message: String) : IllegalStateException(message)

data class DiscoveredPanelConfig(
    val panelUrl: String,
    val supabaseUrl: String,
    val supabaseHost: String,
    val anonKey: String,
    val workshopName: String?,
    val elapsedMs: Long
)

class ManagerSupabaseClient(private val config: ManagerSupabaseConfig) {

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val refreshLock = Any()
    private val resolvedCityCache = ConcurrentHashMap<String, String>()

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()

    // =========================================================================
    // Authentication & Panel Discovery
    // =========================================================================

    suspend fun discoverAndTestPanel(rawPanelUrl: String): Result<DiscoveredPanelConfig> = withContext(Dispatchers.IO) {
        val normalizedInput = normalizeHttpsPanelUrl(rawPanelUrl)
            ?: return@withContext Result.failure(
                IllegalArgumentException("آدرس پنل معتبر نیست یا از HTTPS استفاده نمی‌کند. مثال صحیح: https://panel.example.com")
            )

        val startMs = System.currentTimeMillis()
        try {
            val uri = URI(normalizedInput)
            val origin = "https://${uri.authority}"

            var foundSupabaseUrl: String? = null
            var foundAnonKey: String? = null

            fun scanTextForConfig(text: String) {
                if (text.isBlank()) return
                if (foundSupabaseUrl == null) {
                    val urlMatches = SUPABASE_URL_REGEX.findAll(text).map { it.value.trimEnd('/') }.toList()
                    foundSupabaseUrl = urlMatches.firstOrNull { candidate ->
                        isTrustedSupabaseUrl(candidate)
                    }
                }
                if (foundAnonKey == null) {
                    val pubKey = PUBLISHABLE_KEY_REGEX.find(text)?.value
                    if (!pubKey.isNullOrBlank()) {
                        foundAnonKey = pubKey
                    } else {
                        for (match in JWT_REGEX.findAll(text)) {
                            if (isSupabaseAnonJwt(match.value)) {
                                foundAnonKey = match.value
                                break
                            }
                        }
                    }
                }
            }

            // 1. Fetch main panel HTML page
            val htmlBody = fetchTextUrl(normalizedInput)
                ?: return@withContext Result.failure(
                    Exception("امکان دسترسی به آدرس پنل ($normalizedInput) وجود ندارد. اتصال اینترنت و صحت آدرس را بررسی کنید.")
                )
            scanTextForConfig(htmlBody)

            // 2. Scan linked JS bundles strictly from the SAME origin only (prevents scraping third-party CDN/external hosts)
            if (foundSupabaseUrl == null || foundAnonKey == null) {
                val baseUri = URI(normalizedInput.trimEnd('/') + "/")
                val scriptSrcs = SCRIPT_SRC_REGEX.findAll(htmlBody)
                    .mapNotNull { it.groupValues.getOrNull(1)?.trim() }
                    .plus(
                        MODULE_PRELOAD_REGEX.findAll(htmlBody)
                            .mapNotNull { it.groupValues.getOrNull(1)?.trim() }
                    )
                    .distinct()
                    .filter { src ->
                        src.isNotBlank() &&
                            !src.contains("googletagmanager", ignoreCase = true) &&
                            !src.contains("google-analytics", ignoreCase = true) &&
                            !src.contains("cloudflareinsights", ignoreCase = true)
                    }
                    .sortedByDescending { it.contains("assets/") || it.contains("index") || it.contains("main") }
                    .take(10)
                    .toList()

                for (src in scriptSrcs) {
                    if (foundSupabaseUrl != null && foundAnonKey != null) break
                    val resolvedUri = runCatching { baseUri.resolve(src) }.getOrNull() ?: continue
                    if (!resolvedUri.scheme.equals("https", ignoreCase = true)) continue
                    if (!resolvedUri.authority.equals(uri.authority, ignoreCase = true)) continue
                    val jsBody = fetchTextUrl(resolvedUri.toString()) ?: continue
                    scanTextForConfig(jsBody)
                }
            }

            // 3. Fallback: check common runtime config endpoints on the SAME panel origin
            if (foundSupabaseUrl == null || foundAnonKey == null) {
                val fallbackPaths = listOf("/config.json", "/env.js", "/env-config.js", "/api/config")
                for (path in fallbackPaths) {
                    if (foundSupabaseUrl != null && foundAnonKey != null) break
                    val body = fetchTextUrl("$origin$path") ?: continue
                    scanTextForConfig(body)
                }
            }

            val resolvedUrl = foundSupabaseUrl
            val resolvedKey = foundAnonKey

            if (resolvedUrl.isNullOrBlank() || resolvedKey.isNullOrBlank() || !isTrustedSupabaseUrl(resolvedUrl)) {
                return@withContext Result.failure(
                    Exception("آدرس رسمی Supabase یا کلید عمومی معتبر در پنل ($normalizedInput) یافت نشد.")
                )
            }

            val supabaseHost = runCatching { URI(resolvedUrl).host.orEmpty() }.getOrDefault("")

            // 4. Verify live connectivity to the discovered Supabase backend
            val verifyReq = Request.Builder()
                .url("$resolvedUrl/auth/v1/settings")
                .addHeader("apikey", resolvedKey)
                .get()
                .build()

            httpClient.newCall(verifyReq).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(
                        Exception("پنل شناسایی شد اما سرور Supabase پاسخ نداد (کد ${resp.code}).")
                    )
                }
                val elapsed = System.currentTimeMillis() - startMs
                var workshopName: String? = null
                val restReq = Request.Builder()
                    .url("$resolvedUrl/rest/v1/workshop_settings?select=name&limit=1")
                    .addHeader("apikey", resolvedKey)
                    .addHeader("Authorization", "Bearer ${config.loadSession()?.accessToken ?: resolvedKey}")
                    .get()
                    .build()
                runCatching {
                    httpClient.newCall(restReq).execute().use { restResp ->
                        val bodyStr = restResp.body?.string().orEmpty()
                        if (restResp.isSuccessful && bodyStr.trim().startsWith("[")) {
                            val arr = JSONArray(bodyStr)
                            if (arr.length() > 0) {
                                workshopName = arr.getJSONObject(0).optString("name").takeIf { it.isNotBlank() }
                            }
                        }
                    }
                }

                Result.success(
                    DiscoveredPanelConfig(
                        panelUrl = normalizedInput,
                        supabaseUrl = resolvedUrl,
                        supabaseHost = supabaseHost,
                        anonKey = resolvedKey,
                        workshopName = workshopName,
                        elapsedMs = elapsed
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(
                Exception("خطا در اتصال به پنل: ${e.localizedMessage ?: "عدم دسترسی به شبکه"}")
            )
        }
    }

    private fun normalizeHttpsPanelUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return null
        if (trimmed.startsWith("http://", ignoreCase = true)) return null
        val withScheme = if (trimmed.startsWith("https://", ignoreCase = true)) {
            trimmed
        } else {
            "https://$trimmed"
        }
        return runCatching {
            val uri = URI(withScheme)
            val host = uri.host ?: return null
            if (!uri.scheme.equals("https", ignoreCase = true)) return null
            if (!host.contains(".") || isDisallowedHost(host)) return null
            val path = uri.path?.takeIf { it.isNotBlank() && it != "/" }?.trimEnd('/') ?: ""
            "https://${uri.authority}$path"
        }.getOrNull()
    }

    private fun isDisallowedHost(host: String): Boolean {
        val h = host.lowercase(Locale.US)
        return h == "localhost" ||
            h.startsWith("127.") ||
            h.startsWith("10.") ||
            h.startsWith("192.168.") ||
            h.startsWith("169.254.") ||
            h.endsWith(".local") ||
            h.endsWith(".internal")
    }

    private fun isTrustedSupabaseUrl(url: String): Boolean {
        val clean = url.trim().trimEnd('/')
        if (!clean.matches(TRUSTED_SUPABASE_URL_EXACT)) return false
        return ManagerSupabaseConfig.KNOWN_INVALID_REFS.none { clean.contains(it) }
    }

    private fun fetchTextUrl(url: String): String? {
        if (!url.startsWith("https://", ignoreCase = true)) return null
        return try {
            val req = Request.Builder()
                .url(url)
                .addHeader("Accept", "text/html,application/javascript,application/json,*/*")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) null else resp.body?.string()
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun isSupabaseAnonJwt(jwt: String): Boolean {
        val parts = jwt.split(".")
        if (parts.size != 3) return false
        return try {
            val payloadBytes = Base64.decode(parts[1], Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
            val json = JSONObject(String(payloadBytes, Charsets.UTF_8))
            val role = json.optString("role")
            val iss = json.optString("iss")
            role == "anon" || iss.equals("supabase", ignoreCase = true)
        } catch (_: Exception) {
            false
        }
    }

    suspend fun discoverInvoiceRouteTemplate(rawPanelUrl: String): String? = withContext(Dispatchers.IO) {
        val normalizedInput = normalizeHttpsPanelUrl(rawPanelUrl) ?: return@withContext null
        try {
            val uri = URI(normalizedInput)
            val htmlBody = fetchTextUrl(normalizedInput) ?: return@withContext null
            extractInvoiceRouteTemplateFromScript(htmlBody)?.let { return@withContext it }

            val baseUri = URI(normalizedInput.trimEnd('/') + "/")
            val scriptSrcs = SCRIPT_SRC_REGEX.findAll(htmlBody)
                .mapNotNull { it.groupValues.getOrNull(1)?.trim() }
                .plus(
                    MODULE_PRELOAD_REGEX.findAll(htmlBody)
                        .mapNotNull { it.groupValues.getOrNull(1)?.trim() }
                )
                .distinct()
                .filter { src ->
                    src.isNotBlank() &&
                        !src.contains("googletagmanager", ignoreCase = true) &&
                        !src.contains("google-analytics", ignoreCase = true) &&
                        !src.contains("cloudflareinsights", ignoreCase = true)
                }
                .sortedByDescending { it.contains("assets/") || it.contains("index") || it.contains("main") }
                .take(6)
                .toList()

            for (src in scriptSrcs) {
                val resolvedUri = runCatching { baseUri.resolve(src) }.getOrNull() ?: continue
                if (!resolvedUri.scheme.equals("https", ignoreCase = true)) continue
                if (!resolvedUri.authority.equals(uri.authority, ignoreCase = true)) continue
                val jsBody = fetchTextUrl(resolvedUri.toString()) ?: continue
                extractInvoiceRouteTemplateFromScript(jsBody)?.let { return@withContext it }
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    internal fun extractInvoiceRouteTemplateFromScript(scriptText: String): String? {
        if (scriptText.isBlank()) return null
        val usesHashRouter = scriptText.contains("HashRouter") || scriptText.contains("createHashRouter")
        val hashPrefix = if (usesHashRouter) "/#" else ""

        // 1) Explicit origin interpolation / concatenation in minified JS bundles (e.g. `${window.location.origin}/invoice/${code}`, `${origin}/?track=${code}`)
        val originTemplateRegex = Regex(
            """\$\{[^}]*origin[^}]*\}([#/]*(?:customer[-_]?invoice|invoice|factor|bill|receipt|track(?:ing)?|order)[a-zA-Z0-9_/?=&-]*)\$\{([^}]+)\}"""
        )
        val directTemplateRegex = Regex(
            """`([#/]*(?:customer[-_]?invoice|invoice|factor|bill|receipt|track(?:ing)?)\/)\$\{([^}]+)\}"""
        )
        val concatRegex = Regex(
            """location\.origin\s*\+\s*["']([#/]*(?:customer[-_]?invoice|invoice|factor|bill|receipt|track(?:ing)?|order)[a-zA-Z0-9_/?=&-]*)["']"""
        )
        for (regex in listOf(originTemplateRegex, directTemplateRegex, concatRegex)) {
            val m = regex.find(scriptText)
            if (m != null) {
                val rawPrefix = m.groupValues.getOrNull(1).orEmpty().trim()
                val rawVar = m.groupValues.getOrNull(2).orEmpty().lowercase(Locale.US)
                val placeholder = if (rawVar.contains("tracking") || rawVar.contains("code")) "{code}"
                else if (rawVar.contains("orderid") || rawVar.endsWith(".id") || rawVar == "id") "{id}"
                else "{code}"
                val normalized = when {
                    rawPrefix.startsWith("/#") || rawPrefix.startsWith("#") -> {
                        if (rawPrefix.startsWith("#")) "/$rawPrefix" else rawPrefix
                    }
                    rawPrefix.startsWith("/?") -> rawPrefix
                    rawPrefix.startsWith("?") -> "/$rawPrefix"
                    else -> "$hashPrefix$rawPrefix"
                }
                return "$normalized$placeholder"
            }
        }

        // 2) Query parameter pattern (?track=, ?invoice=, ?factor=, ?tracking_code=)
        val queryRegex = Regex("""["'`]/?\?(track|tracking|tracking_code|trackingCode|invoice|factor|order)=["'`]""")
        queryRegex.find(scriptText)?.let { match ->
            val key = match.groupValues[1]
            return "/?$key={code}"
        }

        // 3) React Router / SPA route path definitions (e.g. path:"/invoice/:id", path:"/track/:code")
        val routeRegex = Regex("""path\s*:\s*["'](/?(?:#/)?(?:customer[-_]?invoice|invoice|factor|bill|receipt|track(?:ing)?)/:([a-zA-Z0-9_]+))["']""")
        routeRegex.find(scriptText)?.let { match ->
            val routePath = match.groupValues[1]
            val param = match.groupValues[2].lowercase(Locale.US)
            val cleanBase = "/" + routePath.substringBefore(":").trimStart('/')
            val placeholder = if (param == "id" || param == "orderid") "{id}" else "{code}"
            val withHash = if (cleanBase.startsWith("/#")) cleanBase else "$hashPrefix$cleanBase"
            return "$withHash$placeholder"
        }

        return null
    }

    companion object {
        private val SUPABASE_URL_REGEX = Regex("""https://[a-zA-Z0-9-]+\.supabase\.co""")
        private val TRUSTED_SUPABASE_URL_EXACT = Regex("""^https://[a-zA-Z0-9-]{6,64}\.supabase\.co$""")
        private val PUBLISHABLE_KEY_REGEX = Regex("""sb_publishable_[A-Za-z0-9_-]{16,}""")
        private val JWT_REGEX = Regex("""eyJ[A-Za-z0-9_-]{10,}\.[A-Za-z0-9_-]{10,}\.[A-Za-z0-9_-]{10,}""")
        private val SCRIPT_SRC_REGEX = Regex("""<script[^>]+src=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
        private val MODULE_PRELOAD_REGEX = Regex("""<link[^>]+rel=["']modulepreload["'][^>]+href=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    }

    suspend fun signInWithPassword(email: String, password: String): Result<ManagerSession> = withContext(Dispatchers.IO) {
        if (!config.isConfigured()) {
            return@withContext Result.failure(
                IllegalStateException("اتصال به پنل هنوز تنظیم نشده است. لطفاً ابتدا آدرس پنل مدیریت را وارد کنید.")
            )
        }
        val baseUrl = config.getUrl()
        val anonKey = config.getAnonKey()

        try {
            val payload = JSONObject().apply {
                put("email", email.trim())
                put("password", password)
            }
            val request = Request.Builder()
                .url("$baseUrl/auth/v1/token?grant_type=password")
                .addHeader("apikey", anonKey)
                .addHeader("Content-Type", "application/json")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()

            httpClient.newCall(request).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val json = runCatching { JSONObject(raw) }.getOrNull()
                    val msg = json?.optString("error_description")
                        ?.ifBlank { json.optString("msg") }
                        ?.ifBlank { json.optString("message") }
                        ?: raw
                    val persianMsg = when {
                        msg.contains("Invalid login credentials", ignoreCase = true) ->
                            "ایمیل سازمانی یا رمز عبور وارد شده اشتباه است."
                        msg.contains("Email not confirmed", ignoreCase = true) ->
                            "حساب کاربری هنوز تأیید نشده است."
                        msg.contains("Invalid API key", ignoreCase = true) ->
                            "کلید Anon Key واردشده نامعتبر است."
                        else -> "خطا در ورود (${resp.code}): $msg"
                    }
                    return@withContext Result.failure(Exception(persianMsg))
                }

                val json = JSONObject(raw)
                val accessToken = json.optString("access_token")
                val refreshToken = json.optString("refresh_token")
                val expiresIn = json.optLong("expires_in", 3600L)
                val userObj = json.optJSONObject("user")
                val userEmail = userObj?.optString("email")?.ifBlank { email.trim() } ?: email.trim()
                val userId = userObj?.optString("id") ?: ""

                if (accessToken.isBlank()) {
                    return@withContext Result.failure(Exception("توکن نشست از سرور دریافت نشد."))
                }

                val session = ManagerSession(
                    accessToken = accessToken,
                    refreshToken = refreshToken,
                    email = userEmail,
                    userId = userId,
                    expiresAtEpochSec = (System.currentTimeMillis() / 1000L) + expiresIn
                )
                config.saveSession(session)
                Result.success(session)
            }
        } catch (e: Exception) {
            Result.failure(Exception("عدم برقراری ارتباط با سرور احراز هویت: ${e.localizedMessage ?: "خطای شبکه"}"))
        }
    }

    /**
     * رفرش همگام و قفل‌شده توکن (Synchronized Double-Checked) تا درخواست‌های هم‌زمان توکن چرخشی قبلی را باطل نکنند.
     */
    private fun refreshSessionBlocking(attemptedRefreshToken: String): ManagerSession? {
        if (!config.isConfigured() || attemptedRefreshToken.isBlank()) return null
        synchronized(refreshLock) {
            val latest = config.loadSession()
            val nowSec = System.currentTimeMillis() / 1000L
            if (latest != null &&
                latest.refreshToken.isNotBlank() &&
                latest.refreshToken != attemptedRefreshToken &&
                latest.expiresAtEpochSec > nowSec + 60L
            ) {
                return latest
            }

            val tokenToSend = latest?.refreshToken?.ifBlank { attemptedRefreshToken } ?: attemptedRefreshToken
            val baseUrl = config.getUrl()
            val anonKey = config.getAnonKey()
            val payload = JSONObject().put("refresh_token", tokenToSend)
            val req = Request.Builder()
                .url("$baseUrl/auth/v1/token?grant_type=refresh_token")
                .addHeader("apikey", anonKey)
                .addHeader("Content-Type", "application/json")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()

            return try {
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return null
                    val json = JSONObject(resp.body?.string().orEmpty())
                    val access = json.optString("access_token")
                    if (access.isBlank()) return null
                    val newRefresh = json.optString("refresh_token").ifBlank { tokenToSend }
                    val expiresIn = json.optLong("expires_in", 3600L)
                    val userObj = json.optJSONObject("user")
                    val existing = config.loadSession()
                    val updated = ManagerSession(
                        accessToken = access,
                        refreshToken = newRefresh,
                        email = userObj?.optString("email")?.ifBlank { existing?.email ?: "" } ?: (existing?.email ?: ""),
                        userId = userObj?.optString("id")?.ifBlank { existing?.userId ?: "" } ?: (existing?.userId ?: ""),
                        expiresAtEpochSec = (System.currentTimeMillis() / 1000L) + expiresIn
                    )
                    config.saveSession(updated)
                    updated
                }
            } catch (_: Exception) {
                null
            }
        }
    }

    private fun getAuthTokenOrThrow(): Pair<String, String> {
        val session = config.loadSession()
            ?: throw SessionExpiredException("نشست کاربری یافت نشد. لطفاً دوباره وارد شوید.")
        val nowSec = System.currentTimeMillis() / 1000L
        if (session.expiresAtEpochSec > 0L && nowSec >= session.expiresAtEpochSec - 60L) {
            val refreshed = refreshSessionBlocking(session.refreshToken)
            if (refreshed != null) return refreshed.accessToken to refreshed.refreshToken
        }
        return session.accessToken to session.refreshToken
    }

    private fun executeRest(
        pathWithQuery: String,
        method: String = "GET",
        bodyJson: String? = null,
        preferHeader: String? = null
    ): String {
        if (!config.isConfigured()) {
            throw IllegalStateException("پیکربندی Supabase انجام نشده است.")
        }
        val baseUrl = config.getUrl()
        val anonKey = config.getAnonKey()
        val (initialAccess, initialRefresh) = getAuthTokenOrThrow()

        fun buildRequest(authToken: String): Request {
            val builder = Request.Builder()
                .url("$baseUrl/rest/v1/$pathWithQuery")
                .addHeader("apikey", anonKey)
                .addHeader("Authorization", "Bearer $authToken")
                .addHeader("Content-Type", "application/json")
            if (preferHeader != null) {
                builder.addHeader("Prefer", preferHeader)
            }
            when (method) {
                "GET" -> builder.get()
                "POST" -> builder.post((bodyJson ?: "{}").toRequestBody(jsonMediaType))
                "PATCH" -> builder.patch((bodyJson ?: "{}").toRequestBody(jsonMediaType))
                "DELETE" -> builder.delete()
            }
            return builder.build()
        }

        httpClient.newCall(buildRequest(initialAccess)).execute().use { resp ->
            if (resp.code == 401) {
                val refreshTok = config.loadSession()?.refreshToken?.ifBlank { initialRefresh } ?: initialRefresh
                val refreshed = refreshSessionBlocking(refreshTok)
                if (refreshed != null) {
                    httpClient.newCall(buildRequest(refreshed.accessToken)).execute().use { retryResp ->
                        val retryRaw = retryResp.body?.string().orEmpty()
                        if (retryResp.code == 409) {
                            throw SupabaseConflictException("تداخل شناسه/تغییر هم‌زمان در سرور (409): $retryRaw")
                        }
                        if (!retryResp.isSuccessful) {
                            throw Exception("خطای سرور (${retryResp.code}): $retryRaw")
                        }
                        return retryRaw
                    }
                } else {
                    config.clearSession()
                    throw SessionExpiredException("نشست شما منقضی شده است. لطفاً مجدداً وارد شوید.")
                }
            }
            val raw = resp.body?.string().orEmpty()
            if (resp.code == 409) {
                throw SupabaseConflictException("تداخل شناسه/تغییر هم‌زمان در سرور (409): $raw")
            }
            if (!resp.isSuccessful) {
                throw Exception("خطای دیتابیس (${resp.code}): $raw")
            }
            return raw
        }
    }

    // =========================================================================
    // Workshop, Tariffs, Customers
    // =========================================================================

    suspend fun fetchWorkshopSettings(): WorkshopSettings? = withContext(Dispatchers.IO) {
        val raw = executeRest("workshop_settings?select=*&limit=1")
        val arr = JSONArray(raw)
        if (arr.length() == 0) return@withContext null
        rowToWorkshop(arr.getJSONObject(0))
    }

    /**
     * دریافت سریع نام کارگاه همگام‌شده با پنل برای تماس‌های پس‌زمینه.
     */
    suspend fun fetchWorkshopNameQuick(): String? = withContext(Dispatchers.IO) {
        if (!config.isConfigured()) return@withContext null
        val url = "${config.getUrl()}/rest/v1/workshop_settings?select=name&limit=1"
        val token = config.loadSession()?.accessToken?.takeIf { it.isNotBlank() } ?: config.getAnonKey()
        val req = Request.Builder()
            .url(url)
            .addHeader("apikey", config.getAnonKey())
            .addHeader("Authorization", "Bearer $token")
            .get()
            .build()
        runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string().orEmpty().trim()
                if (!body.startsWith("[")) return@use null
                val arr = JSONArray(body)
                if (arr.length() == 0) return@use null
                val row = arr.getJSONObject(0)
                if (!row.has("name") || row.isNull("name")) return@use null
                row.optString("name").trim().takeIf { it.isNotBlank() && it != "null" }
            }
        }.getOrNull()
    }

    suspend fun fetchTariffs(): List<ServiceTariffItem> = withContext(Dispatchers.IO) {
        val raw = executeRest("service_tariffs?select=*&order=name.asc")
        val arr = JSONArray(raw)
        val result = mutableListOf<ServiceTariffItem>()
        for (i in 0 until arr.length()) {
            result.add(rowToTariff(arr.getJSONObject(i)))
        }
        result
    }

    suspend fun fetchCustomers(): List<Customer> = withContext(Dispatchers.IO) {
        val raw = try {
            executeRest("customers?select=*&order=created_at.desc")
        } catch (e: SessionExpiredException) {
            throw e
        } catch (_: Exception) {
            executeRest("customers?select=*")
        }
        val arr = JSONArray(raw)
        val result = mutableListOf<Customer>()
        for (i in 0 until arr.length()) {
            result.add(rowToCustomer(arr.getJSONObject(i)))
        }
        result
    }

    /**
     * جستجوی هدفمند تک‌مشتری بر اساس شماره تماس نرمال‌شده (بدون دانلود کل جدول مشتریان).
     */
    suspend fun fetchCustomerByPhone(rawPhone: String): Customer? = withContext(Dispatchers.IO) {
        val norm = CustomerCallCache.normalizePhone(rawPhone)
        val digits = norm.filter { it.isDigit() }
        if (digits.length < 7) return@withContext null

        val lastDigits = if (digits.length >= 10) digits.takeLast(10) else digits
        val encNorm = URLEncoder.encode(norm, "UTF-8")
        val encTail = URLEncoder.encode("*$lastDigits", "UTF-8")
        val raw = try {
            executeRest("customers?select=*&or=(phone.eq.$encNorm,phone.ilike.$encTail)&limit=5")
        } catch (e: SessionExpiredException) {
            throw e
        } catch (_: Exception) {
            return@withContext null
        }

        val arr = JSONArray(raw)
        for (i in 0 until arr.length()) {
            val cand = rowToCustomer(arr.getJSONObject(i))
            if (CustomerCallCache.phonesMatch(cand.phone, norm)) {
                return@withContext cand
            }
        }
        null
    }

    internal fun customerToRemoteJson(customer: Customer): JSONObject {
        val normalizedPhone = CustomerCallCache.normalizePhone(customer.phone).ifBlank { customer.phone }
        return JSONObject().apply {
            put("id", customer.id)
            put("subscription_code", customer.subscriptionCode)
            put("name", customer.name)
            put("phone", normalizedPhone)
            put("address", customer.address)
            put("lat", customer.lat ?: 0.0)
            put("lng", customer.lng ?: 0.0)
            if (customer.notes.isNotBlank()) put("notes", customer.notes)
            if (customer.createdAt.isNotBlank()) put("created_at", customer.createdAt)
            put("orders_count", customer.ordersCount)
            put("total_spent", customer.totalSpent)
        }
    }

    suspend fun createCustomer(customer: Customer): Customer = withContext(Dispatchers.IO) {
        val normalizedPhone = CustomerCallCache.normalizePhone(customer.phone).ifBlank { customer.phone }
        val row = customerToRemoteJson(customer)
        val raw = try {
            executeRest("customers", method = "POST", bodyJson = row.toString(), preferHeader = "return=representation")
        } catch (e: Exception) {
            // اگر ستون‌های آمار (orders_count/total_spent) در دیتابیس این پنل وجود ندارند، کل درج رد می‌شد؛
            // پس بدون آن‌ها دوباره تلاش می‌کنیم (پنل خودش آمار را محاسبه می‌کند).
            val m = e.message.orEmpty()
            if (e !is SupabaseConflictException && (m.contains("orders_count") || m.contains("total_spent") || m.contains("PGRST204"))) {
                row.remove("orders_count")
                row.remove("total_spent")
                executeRest("customers", method = "POST", bodyJson = row.toString(), preferHeader = "return=representation")
            } else {
                throw e
            }
        }
        val arr = JSONArray(raw)
        if (arr.length() > 0) rowToCustomer(arr.getJSONObject(0)) else customer.copy(phone = normalizedPhone)
    }

    suspend fun updateCustomerStats(customerId: String, ordersCount: Int, totalSpent: Long): Customer? = withContext(Dispatchers.IO) {
        val encodedId = URLEncoder.encode(customerId, "UTF-8")
        val patch = JSONObject().apply {
            put("orders_count", ordersCount)
            put("total_spent", totalSpent)
        }
        val raw = try {
            executeRest(
                "customers?id=eq.$encodedId",
                method = "PATCH",
                bodyJson = patch.toString(),
                preferHeader = "return=representation"
            )
        } catch (e: Exception) {
            val m = e.message.orEmpty()
            if (m.contains("orders_count") || m.contains("total_spent") || m.contains("PGRST204")) {
                return@withContext null // ستون‌های آمار در این دیتابیس نیست؛ خطا نادیده گرفته می‌شود
            }
            throw e
        }
        val arr = JSONArray(raw)
        if (arr.length() > 0) rowToCustomer(arr.getJSONObject(0)) else null
    }

    /**
     * همگام‌سازی آدرس/مختصات مشتری با آخرین سفارش ثبت‌شده (مختصات 0.0 = نامشخص؛ ستون‌ها NOT NULL هستند).
     * فقط فیلدهای داده‌شده به‌روزرسانی می‌شوند.
     */
    suspend fun updateCustomerLocation(
        customerId: String,
        address: String?,
        lat: Double?,
        lng: Double?
    ): Customer? = withContext(Dispatchers.IO) {
        val patch = JSONObject()
        if (!address.isNullOrBlank()) patch.put("address", address.trim())
        if (lat != null && lng != null && lat in -85.0..85.0 && lng in -180.0..180.0 &&
            (kotlin.math.abs(lat) > 0.0001 || kotlin.math.abs(lng) > 0.0001)
        ) {
            patch.put("lat", lat)
            patch.put("lng", lng)
        }
        if (patch.length() == 0) return@withContext null
        val encodedId = URLEncoder.encode(customerId, "UTF-8")
        val raw = executeRest(
            "customers?id=eq.$encodedId",
            method = "PATCH",
            bodyJson = patch.toString(),
            preferHeader = "return=representation"
        )
        val arr = JSONArray(raw)
        if (arr.length() > 0) rowToCustomer(arr.getJSONObject(0)) else null
    }


    // =========================================================================
    // Subscription lock (panel_subscription_state)
    // =========================================================================

    /** وضعیت قفل اشتراک پنل. null یعنی نامشخص (خطای شبکه/تابع موجود نیست) → قفل فرض نمی‌شود. */
    suspend fun fetchSubscriptionState(): PanelSubscriptionState? = withContext(Dispatchers.IO) {
        try {
            val raw = executeRest("rpc/panel_subscription_state", method = "POST", bodyJson = "{}")
            val trimmed = raw.trim()
            val obj = when {
                trimmed.startsWith("[") -> JSONArray(trimmed).optJSONObject(0)
                trimmed.startsWith("{") -> JSONObject(trimmed)
                else -> null
            } ?: return@withContext null
            fun str(k: String) = obj.optString(k).takeIf { it.isNotBlank() && it != "null" }
            PanelSubscriptionState(
                locked = obj.optBoolean("locked", false),
                reason = str("reason"),
                expiresAt = str("expires_at"),
                message = str("message")
            )
        } catch (e: SessionExpiredException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    // =========================================================================
    // SMS (sms_templates / sms_logs / sms-ir edge function)
    // =========================================================================

    suspend fun fetchSmsTemplates(): List<SmsTemplate> = withContext(Dispatchers.IO) {
        val arr = JSONArray(executeRest("sms_templates?select=*"))
        val out = mutableListOf<SmsTemplate>()
        for (i in 0 until arr.length()) {
            val r = arr.getJSONObject(i)
            var params = r.opt("parameters")
            if (params is String) params = runCatching { JSONArray(params) }.getOrNull()
            val plist = mutableListOf<SmsTemplateParam>()
            if (params is JSONArray) {
                for (j in 0 until params.length()) {
                    val p = params.optJSONObject(j) ?: continue
                    plist.add(SmsTemplateParam(p.optString("name"), p.optString("valueTemplate")))
                }
            }
            out.add(
                SmsTemplate(
                    id = r.optString("id"),
                    stageKey = r.optString("stage_key"),
                    isAutoSend = r.optBoolean("is_auto_send", false),
                    messagePattern = r.optString("message_pattern").takeIf { it != "null" } ?: "",
                    templateId = r.optString("template_id").takeIf { it.isNotBlank() && it != "null" },
                    parameters = plist
                )
            )
        }
        out
    }

    /**
     * ثبت لاگ پیامک با کلید یکتای رویداد (جلوگیری از ارسال تکراری).
     * null = این رویداد قبلاً ثبت/ارسال شده؛ در غیر این صورت شناسه‌ی لاگ برای به‌روزرسانی وضعیت
     * (رشته‌ی خالی یعنی لاگ ذخیره نشد ولی ارسال انجام شود).
     */
    suspend fun insertSmsLogIfNew(
        id: String,
        recipientName: String,
        phone: String,
        orderId: String,
        messageText: String,
        eventKey: String
    ): String? = withContext(Dispatchers.IO) {
        val row = JSONObject().apply {
            put("id", id)
            put("recipient_name", recipientName)
            put("phone_number", phone)
            put("order_id", orderId)
            put("message_text", messageText)
            put("sent_at", "همین الان")
            put("status", "pending")
            put("event_key", eventKey)
            put("sender_type", "sms_gateway")
        }
        try {
            executeRest("sms_logs", method = "POST", bodyJson = row.toString(), preferHeader = "return=minimal")
            id
        } catch (e: Exception) {
            val m = e.message.orEmpty()
            if (e is SupabaseConflictException || m.contains("23505") || m.contains("duplicate", ignoreCase = true)) {
                val existing = runCatching {
                    JSONArray(executeRest("sms_logs?select=id,status&event_key=eq.${URLEncoder.encode(eventKey, "UTF-8")}&limit=1"))
                }.getOrNull()
                val ex = existing?.optJSONObject(0)
                val st = ex?.optString("status").orEmpty()
                if (ex != null && (st == "failed" || st == "pending")) {
                    runCatching {
                        executeRest(
                            "sms_logs?id=eq.${URLEncoder.encode(ex.optString("id"), "UTF-8")}",
                            method = "PATCH",
                            bodyJson = JSONObject().put("status", "pending").put("message_text", messageText).toString()
                        )
                    }
                    ex.optString("id")
                } else {
                    null
                }
            } else {
                "" // خطای نامرتبط با تکراری بودن: ارسال انجام شود (مثل پنل)، لاگ ثبت نشده
            }
        }
    }

    suspend fun updateSmsLogStatus(logId: String, status: String) = withContext(Dispatchers.IO) {
        runCatching {
            executeRest(
                "sms_logs?id=eq.${URLEncoder.encode(logId, "UTF-8")}",
                method = "PATCH",
                bodyJson = JSONObject().put("status", status).toString()
            )
        }
    }

    suspend fun sendSmsPattern(mobile: String, templateId: Long, parameters: List<Pair<String, String>>): Boolean =
        withContext(Dispatchers.IO) {
            val body = JSONObject().apply {
                put("mobile", mobile)
                put("templateId", templateId)
                put("parameters", JSONArray().also { arr ->
                    parameters.forEach { (n, v) -> arr.put(JSONObject().put("name", n).put("value", v)) }
                })
            }
            val res = executeEdgeFunctionPost("sms-ir/verify-pattern", body.toString()) ?: return@withContext false
            if (res.first !in 200..299) return@withContext false
            runCatching { JSONObject(res.second).optBoolean("success", false) }.getOrDefault(false)
        }

    // =========================================================================
    // Inventory (کسر مواد مصرفی هنگام ثبت سفارش، مثل پنل)
    // =========================================================================

    suspend fun fetchInventory(): List<InventoryItem> = withContext(Dispatchers.IO) {
        val arr = JSONArray(executeRest("inventory_items?select=id,name,current_stock,usage_per_meter"))
        val out = mutableListOf<InventoryItem>()
        for (i in 0 until arr.length()) {
            val r = arr.getJSONObject(i)
            out.add(
                InventoryItem(
                    id = r.optString("id"),
                    name = r.optString("name"),
                    currentStock = r.optDouble("current_stock", 0.0),
                    usagePerMeter = r.optDouble("usage_per_meter", 0.0)
                )
            )
        }
        out
    }

    suspend fun updateInventoryStock(itemId: String, newStock: Double) = withContext(Dispatchers.IO) {
        executeRest(
            "inventory_items?id=eq.${URLEncoder.encode(itemId, "UTF-8")}",
            method = "PATCH",
            bodyJson = JSONObject().put("current_stock", newStock).toString()
        )
    }

    private fun executeEdgeFunctionPost(path: String, bodyJson: String): Pair<Int, String>? {
        if (!config.isConfigured()) return null
        config.loadSession() ?: return null
        val baseUrl = config.getUrl()
        val anonKey = config.getAnonKey()
        val tokenPair = runCatching { getAuthTokenOrThrow() }.getOrNull() ?: return null

        fun buildReq(authToken: String): Request = Request.Builder()
            .url("$baseUrl/functions/v1/$path")
            .addHeader("apikey", anonKey)
            .addHeader("Authorization", "Bearer $authToken")
            .addHeader("Accept", "application/json")
            .addHeader("Content-Type", "application/json")
            .post(bodyJson.toRequestBody(jsonMediaType))
            .build()

        return try {
            httpClient.newCall(buildReq(tokenPair.first)).execute().use { resp ->
                if (resp.code == 401 && tokenPair.second.isNotBlank()) {
                    val refreshed = refreshSessionBlocking(tokenPair.second)
                    if (refreshed != null) {
                        httpClient.newCall(buildReq(refreshed.accessToken)).execute().use { retry ->
                            return retry.code to retry.body?.string().orEmpty()
                        }
                    }
                }
                resp.code to resp.body?.string().orEmpty()
            }
        } catch (_: Exception) {
            null
        }
    }

    // =========================================================================
    // Orders CRUD
    // =========================================================================

    private fun parseJsonArraySafe(raw: String): JSONArray {
        val trimmed = raw.trim()
        return if (trimmed.startsWith("[")) {
            runCatching { JSONArray(trimmed) }.getOrElse { JSONArray() }
        } else {
            JSONArray()
        }
    }

    suspend fun fetchOrders(): List<Order> = withContext(Dispatchers.IO) {
        val pageSize = 1000
        val seenIds = HashSet<String>()
        val result = mutableListOf<Order>()
        var useOrderedQuery = true

        for (page in 0 until 5) {
            val offset = page * pageSize
            val raw = try {
                val query = if (useOrderedQuery) {
                    "orders?select=*&order=created_at.desc&limit=$pageSize&offset=$offset"
                } else {
                    "orders?select=*&limit=$pageSize&offset=$offset"
                }
                executeRest(query)
            } catch (e: SessionExpiredException) {
                throw e
            } catch (e: Exception) {
                if (useOrderedQuery && isMissingColumnOrSchemaError(e)) {
                    useOrderedQuery = false
                    executeRest("orders?select=*&limit=$pageSize&offset=$offset")
                } else {
                    throw e
                }
            }

            val arr = parseJsonArraySafe(raw)
            var addedInPage = 0
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val order = rowToOrder(obj)
                if (seenIds.add(order.id)) {
                    result.add(order)
                    addedInPage++
                }
            }
            if (arr.length() < pageSize || addedInPage == 0) {
                break
            }
        }
        result
    }

    suspend fun fetchOrderById(orderId: String): Order? = withContext(Dispatchers.IO) {
        val encodedId = URLEncoder.encode(orderId, "UTF-8")
        val raw = executeRest("orders?select=*&id=eq.$encodedId&limit=1")
        val arr = parseJsonArraySafe(raw)
        val obj = arr.optJSONObject(0)
        if (obj != null) rowToOrder(obj) else null
    }

    suspend fun fetchOrderByTrackingCode(trackingCode: String): Order? = withContext(Dispatchers.IO) {
        val clean = trackingCode.trim()
        if (clean.isBlank()) return@withContext null
        val encodedCode = URLEncoder.encode(clean, "UTF-8")
        val raw = executeRest("orders?select=*&tracking_code=eq.$encodedCode&limit=1")
        val arr = parseJsonArraySafe(raw)
        val obj = arr.optJSONObject(0)
        if (obj != null) rowToOrder(obj) else null
    }

    private fun isMissingColumnOrSchemaError(error: Throwable): Boolean {
        val msg = error.message.orEmpty()
        return msg.contains("42703") ||
            msg.contains("PGRST204") ||
            msg.contains("does not exist", ignoreCase = true) ||
            (msg.contains("Could not find", ignoreCase = true) && msg.contains("column", ignoreCase = true))
    }

    suspend fun fetchMaxOrderSequence(): Int? = withContext(Dispatchers.IO) {
        val primaryRaw = runCatching {
            executeRest("orders?select=order_sequence,tracking_code&order=order_sequence.desc.nullslast&limit=1")
        }.getOrNull()
        if (!primaryRaw.isNullOrBlank()) {
            val arr = runCatching { JSONArray(primaryRaw) }.getOrNull()
            if (arr != null) {
                if (arr.length() == 0) return@withContext 0
                val obj = arr.getJSONObject(0)
                val seq = if (obj.has("order_sequence") && !obj.isNull("order_sequence")) obj.optInt("order_sequence", 0) else 0
                if (seq > 0) return@withContext seq
                val extracted = FarsiUtils.extractOrderSequence(obj.optString("tracking_code"))
                if (extracted > 0) return@withContext extracted
            }
        }

        // Fallback when orders.order_sequence column is absent in the remote PostgreSQL schema
        val fallbackRaw = runCatching {
            executeRest("orders?select=tracking_code&order=created_at.desc&limit=30")
        }.getOrNull() ?: return@withContext null
        val fallbackArr = runCatching { JSONArray(fallbackRaw) }.getOrNull() ?: return@withContext null
        var maxSeq = 0
        for (i in 0 until fallbackArr.length()) {
            val code = fallbackArr.optJSONObject(i)?.optString("tracking_code").orEmpty()
            val seq = FarsiUtils.extractOrderSequence(code)
            if (seq > maxSeq) maxSeq = seq
        }
        maxSeq
    }

    suspend fun createOrder(order: Order): Order = withContext(Dispatchers.IO) {
        val row = orderToJson(order)
        val raw = try {
            executeRest("orders", method = "POST", bodyJson = row.toString(), preferHeader = "return=representation")
        } catch (e: Exception) {
            if (row.has("order_sequence") &&
                isMissingColumnOrSchemaError(e) &&
                e.message.orEmpty().contains("order_sequence", ignoreCase = true)
            ) {
                row.remove("order_sequence")
                executeRest("orders", method = "POST", bodyJson = row.toString(), preferHeader = "return=representation")
            } else {
                throw e
            }
        }
        val arr = JSONArray(raw)
        if (arr.length() > 0) rowToOrder(arr.getJSONObject(0)) else order
    }

    private fun executeOrderPatchWithFallback(filterQuery: String, patchBody: JSONObject): JSONArray {
        val workingPatch = JSONObject(patchBody.toString())
        val raw = try {
            executeRest(
                filterQuery,
                method = "PATCH",
                bodyJson = workingPatch.toString(),
                preferHeader = "return=representation"
            )
        } catch (e: Exception) {
            if (workingPatch.has("updated_at") &&
                isMissingColumnOrSchemaError(e) &&
                e.message.orEmpty().contains("updated_at", ignoreCase = true)
            ) {
                workingPatch.remove("updated_at")
                executeRest(
                    filterQuery,
                    method = "PATCH",
                    bodyJson = workingPatch.toString(),
                    preferHeader = "return=representation"
                )
            } else {
                throw e
            }
        }
        return parseJsonArraySafe(raw)
    }

    suspend fun updateOrder(
        orderId: String,
        patch: JSONObject,
        fallbackTrackingCode: String? = null
    ): Order? = withContext(Dispatchers.IO) {
        val encodedId = URLEncoder.encode(orderId, "UTF-8")
        val primaryArr = executeOrderPatchWithFallback("orders?id=eq.$encodedId", patch)
        primaryArr.optJSONObject(0)?.let { return@withContext rowToOrder(it) }

        val trackingTarget = fallbackTrackingCode?.trim()?.takeIf { it.isNotBlank() } ?: orderId
        val encodedTracking = URLEncoder.encode(trackingTarget, "UTF-8")
        val fallbackArr = executeOrderPatchWithFallback("orders?tracking_code=eq.$encodedTracking", patch)
        fallbackArr.optJSONObject(0)?.let { return@withContext rowToOrder(it) }

        // If representation was empty (e.g., 204 or RLS), verify whether server persisted expected stage
        val expectedStage = patch.optString("stage").takeIf { it.isNotBlank() }
        if (expectedStage != null) {
            val verified = runCatching {
                fetchOrderById(orderId) ?: fetchOrderByTrackingCode(trackingTarget)
            }.getOrNull()
            if (verified != null && verified.stage == WashStage.fromWireOrNull(expectedStage)) {
                return@withContext verified
            }
        }
        null
    }

    suspend fun deleteOrder(orderId: String) = withContext(Dispatchers.IO) {
        val encodedId = URLEncoder.encode(orderId, "UTF-8")
        executeRest("orders?id=eq.$encodedId", method = "DELETE")
    }

    // =========================================================================
    // Drivers & Live Locations (strictly excludes unused api_key column)
    // =========================================================================

    internal fun candidateDriverQueries(): List<String> = listOf(
        "drivers?select=driver_id,name,phone,vehicle_plate,vehicle_model,app_status&order=created_at.desc",
        "drivers?select=driver_id,name,phone,vehicle_plate,vehicle_model,app_status",
        "drivers?select=driver_id,name,phone,vehicle_plate",
        "drivers?select=id,name,phone,vehicle_plate,vehicle_model,app_status",
        "drivers?select=*"
    )

    data class DriverLiveLocationSnapshot(
        val driverId: String,
        val lat: Double,
        val lng: Double,
        val speedKmh: Int,
        val isOnline: Boolean,
        val updatedAtMs: Long,
        val updatedAtLabel: String,
        val headingDeg: Float = 0f
    )

    private fun optNonBlankStringField(obj: JSONObject, vararg keys: String): String {
        for (key in keys) {
            if (!obj.has(key) || obj.isNull(key)) continue
            val value = obj.optString(key, "").trim()
            if (value.isNotBlank() && !value.equals("null", ignoreCase = true)) {
                return value
            }
        }
        return ""
    }

    private fun optFiniteDoubleField(obj: JSONObject, vararg keys: String): Double? {
        for (key in keys) {
            if (!obj.has(key) || obj.isNull(key)) continue
            val value = obj.optDouble(key, Double.NaN)
            if (!value.isNaN() && value.isFinite()) {
                return value
            }
        }
        return null
    }

    internal fun parseLiveLocationsMap(
        rawJson: String,
        nowMs: Long = System.currentTimeMillis()
    ): Map<String, DriverLiveLocationSnapshot> {
        val locArr = parseJsonArraySafe(rawJson)
        val result = LinkedHashMap<String, DriverLiveLocationSnapshot>()
        val fiveMinutesMs = 5 * 60 * 1000L
        for (i in 0 until locArr.length()) {
            val obj = locArr.optJSONObject(i) ?: continue
            val dId = optNonBlankStringField(obj, "driver_id", "user_id", "uid", "id")
            if (dId.isBlank()) continue
            val lat = optFiniteDoubleField(obj, "latitude", "lat", "current_lat", "last_lat") ?: continue
            val lng = optFiniteDoubleField(obj, "longitude", "lng", "lon", "current_lng", "last_lng") ?: continue
            if (lat !in -85.0..85.0 || lng !in -180.0..180.0) continue
            if (kotlin.math.abs(lat) < 0.0001 && kotlin.math.abs(lng) < 0.0001) continue

            val updatedIso = optNonBlankStringField(obj, "updated_at", "recorded_at", "location_updated_at", "timestamp", "created_at")
            val updatedAtMs = TimestampUtils.parseIsoTimestampMs(updatedIso)
            val prev = result[dId]
            if (prev != null && prev.updatedAtMs > updatedAtMs && updatedAtMs > 0L) continue

            val online = updatedAtMs > 0L && (nowMs - updatedAtMs) < fiveMinutesMs
            val speedKmhVal = optFiniteDoubleField(obj, "speed_kmh")?.takeIf { it >= 0.0 }
            val speedMpsVal = optFiniteDoubleField(obj, "speed_mps", "speed")?.takeIf { it >= 0.0 }
            val speedKmh = when {
                speedKmhVal != null -> Math.round(speedKmhVal).toInt()
                speedMpsVal != null -> Math.round(speedMpsVal * 3.6).toInt()
                else -> 0
            }
            val rawHeading = optFiniteDoubleField(obj, "heading", "bearing", "course")?.toFloat() ?: 0f
            val normalizedHeading = ((rawHeading % 360f) + 360f) % 360f
            val updatedLabel = TimestampUtils.formatIsoTimeHm(updatedIso)
            result[dId] = DriverLiveLocationSnapshot(
                driverId = dId,
                lat = lat,
                lng = lng,
                speedKmh = speedKmh,
                isOnline = online,
                updatedAtMs = updatedAtMs,
                updatedAtLabel = updatedLabel,
                headingDeg = normalizedHeading
            )
        }
        return result
    }

    suspend fun fetchLiveLocations(): Map<String, DriverLiveLocationSnapshot> = withContext(Dispatchers.IO) {
        val candidateQueries = listOf(
            "live_locations?select=*&order=updated_at.desc&limit=500",
            "live_locations?select=*&order=created_at.desc&limit=500",
            "live_locations?select=*&limit=500",
            "live_locations?select=driver_id,latitude,longitude,speed_mps,heading,updated_at&limit=500",
            "live_locations?select=driver_id,latitude,longitude,speed_mps,updated_at&limit=500"
        )
        var rawLocs: String? = null
        var lastSchemaError: Exception? = null
        for (query in candidateQueries) {
            try {
                rawLocs = executeRest(query)
                break
            } catch (e: SessionExpiredException) {
                throw e
            } catch (e: Exception) {
                if (isMissingColumnOrSchemaError(e)) {
                    lastSchemaError = e
                } else {
                    throw e
                }
            }
        }
        val resolvedRaw = rawLocs ?: throw (lastSchemaError ?: IllegalStateException("خطا در دریافت موقعیت زنده رانندگان"))
        parseLiveLocationsMap(resolvedRaw)
    }

    suspend fun fetchDrivers(): List<Driver> = withContext(Dispatchers.IO) {
        var rawDrivers: String? = null
        var lastSchemaError: Exception? = null
        for (query in candidateDriverQueries()) {
            try {
                rawDrivers = executeRest(query)
                break
            } catch (e: SessionExpiredException) {
                throw e
            } catch (e: Exception) {
                if (isMissingColumnOrSchemaError(e)) {
                    lastSchemaError = e
                } else {
                    throw e
                }
            }
        }
        val resolvedRaw = rawDrivers ?: throw (lastSchemaError ?: IllegalStateException("خطا در دریافت فهرست رانندگان"))
        val arr = JSONArray(resolvedRaw)
        val drivers = mutableListOf<Driver>()
        for (i in 0 until arr.length()) {
            drivers.add(rowToDriver(arr.getJSONObject(i)))
        }
        if (drivers.isEmpty()) return@withContext drivers

        // خطای نشست باید به بالا برسد؛ سایر خطاها لاگ می‌شوند (فهرست رانندگان بدون موقعیت زنده همچنان نمایش داده می‌شود)
        val locByDriver = try {
            fetchLiveLocations()
        } catch (e: SessionExpiredException) {
            throw e
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.w("ManagerSupabaseClient", "fetchLiveLocations failed: ${e.message}")
            emptyMap()
        }
        drivers.map { drv ->
            val loc = locByDriver[drv.id]
                ?: drv.secondaryId.takeIf { it.isNotBlank() }?.let { locByDriver[it] }
            if (loc == null) {
                drv
            } else if (drv.lastLocationEpochMs > 0L && loc.updatedAtMs in 1L until drv.lastLocationEpochMs) {
                drv
            } else {
                drv.copy(
                    currentLat = loc.lat,
                    currentLng = loc.lng,
                    speedKmh = loc.speedKmh,
                    isOnline = loc.isOnline,
                    lastLocationEpochMs = loc.updatedAtMs,
                    lastLocationLabel = loc.updatedAtLabel,
                    headingDeg = loc.headingDeg
                )
            }
        }
    }

    // =========================================================================
    // Driver Office Settlements
    // =========================================================================

    suspend fun fetchSettlements(): List<DriverOfficeSettlement> = withContext(Dispatchers.IO) {
        val raw = executeRest("driver_office_settlements?select=*&order=created_at.desc")
        val arr = JSONArray(raw)
        val list = mutableListOf<DriverOfficeSettlement>()
        for (i in 0 until arr.length()) {
            list.add(rowToSettlement(arr.getJSONObject(i)))
        }
        list
    }

    suspend fun createSettlement(settlement: DriverOfficeSettlement): DriverOfficeSettlement = withContext(Dispatchers.IO) {
        val row = settlementToJson(settlement)
        val raw = executeRest(
            "driver_office_settlements",
            method = "POST",
            bodyJson = row.toString(),
            preferHeader = "return=representation"
        )
        val arr = JSONArray(raw)
        if (arr.length() > 0) rowToSettlement(arr.getJSONObject(0)) else settlement
    }

    suspend fun updateSettlement(settlementId: String, patch: JSONObject): DriverOfficeSettlement? = withContext(Dispatchers.IO) {
        val encodedId = URLEncoder.encode(settlementId, "UTF-8")
        val raw = executeRest(
            "driver_office_settlements?id=eq.$encodedId",
            method = "PATCH",
            bodyJson = patch.toString(),
            preferHeader = "return=representation"
        )
        val arr = JSONArray(raw)
        if (arr.length() > 0) rowToSettlement(arr.getJSONObject(0)) else null
    }

    suspend fun deleteSettlement(settlementId: String) = withContext(Dispatchers.IO) {
        val encodedId = URLEncoder.encode(settlementId, "UTF-8")
        executeRest("driver_office_settlements?id=eq.$encodedId", method = "DELETE")
    }

    // =========================================================================
    // Driver Chat Messages
    // =========================================================================

    suspend fun fetchChatMessages(): List<ChatMessage> = withContext(Dispatchers.IO) {
        val raw = try {
            executeRest("chat_messages?select=*&order=created_at.asc")
        } catch (e: SessionExpiredException) {
            throw e
        } catch (_: Exception) {
            executeRest("chat_messages?select=*")
        }
        val arr = JSONArray(raw)
        val list = mutableListOf<ChatMessage>()
        for (i in 0 until arr.length()) {
            list.add(rowToChatMessage(arr.getJSONObject(i)))
        }
        list
    }

    suspend fun sendChatMessage(message: ChatMessage): ChatMessage = withContext(Dispatchers.IO) {
        val row = JSONObject().apply {
            put("id", message.id)
            put("sender", message.sender)
            put("sender_name", message.senderName)
            if (!message.driverId.isNullOrBlank()) {
                put("driver_id", message.driverId)
            }
            put("text", message.text)
            if (message.timestampLabel.isNotBlank()) {
                put("ts_label", message.timestampLabel)
            }
            if (!message.imageUrl.isNullOrBlank()) {
                put("image_url", message.imageUrl)
            }
            if (message.isVoice) {
                put("is_voice", true)
            }
            if (message.audioDuration != null) {
                put("audio_duration", message.audioDuration)
            }
            if (message.locationLat != null && message.locationLng != null) {
                put("location_lat", message.locationLat)
                put("location_lng", message.locationLng)
                if (!message.locationLabel.isNullOrBlank()) {
                    put("location_label", message.locationLabel)
                }
            }
        }
        val raw = executeRest(
            "chat_messages",
            method = "POST",
            bodyJson = row.toString(),
            preferHeader = "return=representation"
        )
        val arr = JSONArray(raw)
        if (arr.length() > 0) rowToChatMessage(arr.getJSONObject(0)) else message
    }

    // =========================================================================
    // Neshan Maps Search, Geocoding & Reverse Geocoding (No Hardcoded Keys)
    // =========================================================================

    private fun executeEdgeFunctionGet(pathWithQuery: String): Pair<Int, String>? {
        if (!config.isConfigured()) return null
        config.loadSession() ?: return null
        val baseUrl = config.getUrl()
        val anonKey = config.getAnonKey()
        var tokenPair = runCatching { getAuthTokenOrThrow() }.getOrNull() ?: return null

        fun buildReq(authToken: String): Request {
            return Request.Builder()
                .url("$baseUrl/functions/v1/$pathWithQuery")
                .addHeader("apikey", anonKey)
                .addHeader("Authorization", "Bearer $authToken")
                .addHeader("Accept", "application/json")
                .addHeader("Content-Type", "application/json")
                .get()
                .build()
        }

        return try {
            httpClient.newCall(buildReq(tokenPair.first)).execute().use { resp ->
                if (resp.code == 401 && tokenPair.second.isNotBlank()) {
                    val refreshed = refreshSessionBlocking(tokenPair.second)
                    if (refreshed != null) {
                        httpClient.newCall(buildReq(refreshed.accessToken)).execute().use { retryResp ->
                            return retryResp.code to retryResp.body?.string().orEmpty()
                        }
                    }
                }
                resp.code to resp.body?.string().orEmpty()
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun resolveEffectiveBaladApiKey(customApiKey: String?): String {
        val envKey = config.getBaladApiKey().trim()
        if (envKey.isNotBlank()) return envKey
        val fallback = customApiKey?.trim().orEmpty()
        return if (fallback.isNotBlank() && !fallback.startsWith("service.")) fallback else ""
    }

    private fun executeBaladGet(url: String, apiKey: String): Pair<Int, String> {
        fun callWithHeader(headerName: String, headerValue: String): Pair<Int, String> {
            val req = Request.Builder()
                .url(url)
                .addHeader(headerName, headerValue)
                .addHeader("Accept", "application/json")
                .addHeader("User-Agent", "ZomorodSecretaryAndroid/1.0")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                return resp.code to resp.body?.string().orEmpty()
            }
        }

        val primary = callWithHeader("Authorization", "Bearer $apiKey")
        if (primary.first == 401 || primary.first == 403) {
            return callWithHeader("x-api-key", apiKey)
        }
        return primary
    }

    internal fun parseBaladCandidates(rawJson: String, fallbackTerm: String = ""): List<NeshanCandidate> {
        if (rawJson.isBlank()) return emptyList()
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return emptyList()
        val dataObj = root.optJSONObject("data") ?: root
        val results = dataObj.optJSONArray("results")
            ?: dataObj.optJSONArray("items")
            ?: dataObj.optJSONArray("features")
            ?: return emptyList()

        fun extractLatLng(obj: JSONObject): Pair<Double, Double>? {
            fun fromLatLngObj(o: JSONObject?): Pair<Double, Double>? {
                if (o == null) return null
                val latVal = when {
                    o.has("lat") && !o.isNull("lat") -> o.optDouble("lat", Double.NaN)
                    o.has("latitude") && !o.isNull("latitude") -> o.optDouble("latitude", Double.NaN)
                    o.has("y") && !o.isNull("y") -> o.optDouble("y", Double.NaN)
                    else -> Double.NaN
                }
                val lngVal = when {
                    o.has("lng") && !o.isNull("lng") -> o.optDouble("lng", Double.NaN)
                    o.has("lon") && !o.isNull("lon") -> o.optDouble("lon", Double.NaN)
                    o.has("longitude") && !o.isNull("longitude") -> o.optDouble("longitude", Double.NaN)
                    o.has("x") && !o.isNull("x") -> o.optDouble("x", Double.NaN)
                    else -> Double.NaN
                }
                return if (!latVal.isNaN() && !lngVal.isNaN() && latVal in 24.0..41.0 && lngVal in 43.0..64.0) {
                    latVal to lngVal
                } else null
            }

            fun fromCoordArray(arr: JSONArray?): Pair<Double, Double>? {
                if (arr == null || arr.length() < 2) return null
                val a = arr.optDouble(0, Double.NaN)
                val b = arr.optDouble(1, Double.NaN)
                if (a.isNaN() || b.isNaN()) return null
                // GeoJSON / Balad standard [lng, lat] (Iran: lng ~ 43..64, lat ~ 24..41)
                return when {
                    b in 24.0..41.0 && a in 43.0..64.0 -> b to a
                    a in 24.0..41.0 && b in 43.0..64.0 -> a to b
                    else -> null
                }
            }

            fromLatLngObj(obj.optJSONObject("center_point"))?.let { return it }
            val geom = obj.optJSONObject("geometry") ?: obj.optJSONObject("geom")
            fromLatLngObj(geom?.optJSONObject("center_point"))?.let { return it }
            fromCoordArray(geom?.optJSONArray("coordinates"))?.let { return it }
            fromLatLngObj(obj.optJSONObject("location"))?.let { return it }
            return fromLatLngObj(obj)
        }

        val out = mutableListOf<NeshanCandidate>()
        for (i in 0 until results.length()) {
            val rawObj = results.optJSONObject(i) ?: continue
            val props = rawObj.optJSONObject("properties") ?: rawObj
            val (itemLat, itemLng) = extractLatLng(rawObj) ?: extractLatLng(props) ?: continue

            val title = optNonBlankStringField(props, "maintext", "title", "name", "text")
            val subtitle = optNonBlankStringField(props, "subtitle", "formatted_address", "address", "full_address")
            val components = props.optJSONObject("components")
            val neighbourhood = optNonBlankStringField(
                props,
                "neighborhood_name",
                "neighbourhood",
                "neighborhood",
                "region"
            ).ifBlank {
                if (components != null) optNonBlankStringField(components, "neighborhood", "neighbourhood", "suburb") else ""
            }
            val cityName = optNonBlankStringField(props, "city", "county")
                .ifBlank { if (components != null) optNonBlankStringField(components, "city", "county") else "" }
            val plaqueStr = optNonBlankStringField(props, "plaque", "house_number")
                .ifBlank { if (components != null) optNonBlankStringField(components, "plaque", "house_number") else "" }

            val baseAddr = subtitle.ifBlank {
                listOf(cityName, neighbourhood, title)
                    .filter { it.isNotBlank() }
                    .distinct()
                    .joinToString("، ")
            }
            val composedAddress = if (plaqueStr.isNotBlank() && !baseAddr.contains(plaqueStr)) {
                val cleanPlaque = plaqueStr.removePrefix("پلاک").trim()
                if (baseAddr.isNotBlank()) "$baseAddr، پلاک $cleanPlaque" else "پلاک $cleanPlaque"
            } else {
                baseAddr
            }
            val displayTitle = title.ifBlank {
                neighbourhood.ifBlank { composedAddress.ifBlank { fallbackTerm } }
            }

            out.add(
                NeshanCandidate(
                    title = displayTitle,
                    address = composedAddress,
                    neighbourhood = neighbourhood,
                    lat = itemLat,
                    lng = itemLng
                )
            )
        }
        return out
    }

    internal fun parseBaladReverseAddress(rawJson: String): String? {
        if (rawJson.isBlank()) return null
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return null
        val data = root.optJSONObject("data") ?: root
        val direct = optNonBlankStringField(data, "formatted_address", "address", "full_address", "route_name")
        val components = data.optJSONObject("components")
        val plaque = if (components != null) optNonBlankStringField(components, "plaque", "house_number") else ""
        if (direct.isNotBlank()) {
            return if (plaque.isNotBlank() && !direct.contains(plaque)) {
                "$direct، پلاک ${plaque.removePrefix("پلاک").trim()}"
            } else {
                direct
            }
        }
        if (components != null) {
            val city = optNonBlankStringField(components, "city", "county", "town")
            val neighborhood = optNonBlankStringField(components, "neighborhood", "neighbourhood", "suburb")
            val street = optNonBlankStringField(components, "street", "road", "route")
            val plaquePart = plaque.takeIf { it.isNotBlank() }?.let { "پلاک ${it.removePrefix("پلاک").trim()}" }
            return listOfNotNull(
                city.takeIf { it.isNotBlank() },
                neighborhood.takeIf { it.isNotBlank() },
                street.takeIf { it.isNotBlank() },
                plaquePart
            ).distinct().joinToString("، ").takeIf { it.isNotBlank() }
        }
        return null
    }

    private fun resolveCityForCoordsBlocking(lat: Double, lng: Double, customApiKey: String?): String {
        IranCityLocator.detectCityByCoords(lat, lng)?.let { return it.name }

        val cellKey = String.format(Locale.US, "%.1f,%.1f", lat, lng)
        resolvedCityCache[cellKey]?.takeIf { IranCityLocator.isValidCityName(it) }?.let { return it }

        fun extractCityFromBalad(body: String): String? {
            val root = runCatching { JSONObject(body) }.getOrNull() ?: return null
            val data = root.optJSONObject("data") ?: root
            val components = data.optJSONObject("components")
            val rawCity = optNonBlankStringField(components ?: data, "city", "county")
                .ifBlank { optNonBlankStringField(data, "city", "county") }
            val cleaned = rawCity.removePrefix("شهرستان ").removePrefix("شهر ").trim()
            if (IranCityLocator.isValidCityName(cleaned)) {
                return cleaned
            }
            val formatted = optNonBlankStringField(data, "formatted_address", "address")
            return IranCityLocator.findByName(formatted)?.name
        }

        val baladKey = resolveEffectiveBaladApiKey(customApiKey)
        if (baladKey.isNotBlank()) {
            val directCity = runCatching {
                val (code, body) = executeBaladGet(
                    url = "https://reverse-geocoding.services.balad.ir/v1/?location=$lng,$lat",
                    apiKey = baladKey
                )
                if (code in 200..299) extractCityFromBalad(body) else null
            }.getOrNull()
            if (!directCity.isNullOrBlank()) {
                resolvedCityCache[cellKey] = directCity
                return directCity
            }
        }
        return ""
    }

    private fun simplifyIranAddressForNominatim(raw: String): String {
        return raw
            .replace(Regex("""(?:پلاک|پ|واحد|و|طبقه|ط|زنگ|کد\s*پستی)\s*[:.]?\s*[0-9۰-۹a-zA-Z]+"""), " ")
            .replace(Regex("""[،,;]+"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun fetchNominatimCityCandidatesResult(
        query: String,
        resolvedCity: String,
        centerLat: Double,
        centerLng: Double,
        spanLat: Double,
        spanLng: Double
    ): Result<List<NeshanCandidate>> {
        fun queryNominatimOnce(rawTerm: String): Result<List<NeshanCandidate>> {
            return try {
                val fullQuery = if (resolvedCity.isNotBlank() && !rawTerm.contains(resolvedCity)) {
                    "$rawTerm، $resolvedCity"
                } else {
                    rawTerm
                }
                val encodedQ = URLEncoder.encode(fullQuery, "UTF-8")
                val left = centerLng - spanLng * 1.8
                val right = centerLng + spanLng * 1.8
                val top = centerLat + spanLat * 1.8
                val bottom = centerLat - spanLat * 1.8
                val url = "https://nominatim.openstreetmap.org/search?format=jsonv2&accept-language=fa" +
                    "&countrycodes=ir&addressdetails=1&limit=12&viewbox=$left,$top,$right,$bottom&q=$encodedQ"
                val req = Request.Builder()
                    .url(url)
                    .addHeader("User-Agent", "ZomorodSecretaryAndroid/1.0")
                    .addHeader("Accept", "application/json")
                    .get()
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        return Result.failure(Exception("خطای سرویس نقشه (${resp.code})"))
                    }
                    val bodyStr = resp.body?.string().orEmpty()
                    val arr = runCatching { JSONArray(bodyStr) }.getOrNull()
                        ?: return Result.failure(Exception("پاسخ سرویس نقشه معتبر نبود."))
                    val out = mutableListOf<NeshanCandidate>()
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val itemLat = obj.optString("lat").toDoubleOrNull() ?: continue
                        val itemLng = obj.optString("lon").toDoubleOrNull() ?: continue
                        if (itemLat !in 24.0..41.0 || itemLng !in 43.0..64.0) continue
                        val addrObj = obj.optJSONObject("address")
                        val road = addrObj?.optString("road").takeIf { !it.isNullOrBlank() }
                        val suburb = addrObj?.optString("suburb").takeIf { !it.isNullOrBlank() }
                            ?: addrObj?.optString("neighbourhood").takeIf { !it.isNullOrBlank() }
                        val cityField = addrObj?.optString("city").takeIf { !it.isNullOrBlank() }
                            ?: addrObj?.optString("town").takeIf { !it.isNullOrBlank() }
                        val name = obj.optString("name").takeIf { it.isNotBlank() && it != "null" }
                        val displayName = obj.optString("display_name").takeIf { it.isNotBlank() && it != "null" }
                        val title = name ?: road ?: suburb ?: rawTerm
                        val fullAddr = listOfNotNull(cityField, suburb, road ?: name)
                            .distinct()
                            .joinToString("، ")
                            .ifBlank { displayName.orEmpty() }
                        out.add(
                            NeshanCandidate(
                                title = title,
                                address = fullAddr,
                                neighbourhood = suburb ?: "",
                                lat = itemLat,
                                lng = itemLng
                            )
                        )
                    }
                    Result.success(out)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

        val primary = queryNominatimOnce(query)
        val primaryList = primary.getOrNull()
        if (primaryList != null && primaryList.isNotEmpty()) {
            return primary
        }
        val simplified = simplifyIranAddressForNominatim(query)
        if (simplified.length >= 2 && simplified != query.trim()) {
            val secondary = queryNominatimOnce(simplified)
            if (secondary.isSuccess) return secondary
        }
        return primary
    }

    internal fun mergeAndRankCityCandidates(
        primaryCityScoped: List<NeshanCandidate>,
        geocodeCandidates: List<NeshanCandidate>,
        secondaryRaw: List<NeshanCandidate>,
        resolvedCity: String,
        anchorLat: Double,
        anchorLng: Double,
        searchTerm: String = ""
    ): List<NeshanCandidate> {
        val combined = LinkedHashMap<String, NeshanCandidate>()
        fun addUnique(list: List<NeshanCandidate>) {
            for (cand in list) {
                val key = "${Math.round(cand.lat * 2500.0)}_${Math.round(cand.lng * 2500.0)}"
                val existing = combined[key]
                if (existing == null || cand.address.length > existing.address.length) {
                    combined[key] = cand
                }
            }
        }

        addUnique(geocodeCandidates)
        addUnique(primaryCityScoped)
        addUnique(secondaryRaw)

        if (combined.isEmpty()) return emptyList()

        val cleanCity = resolvedCity.trim()
        val cleanTerm = searchTerm.trim()
        val maxCityRadiusKm = (IranCityLocator.findByName(cleanCity)?.metroRadiusKm ?: 35.0) + 20.0

        val sorted = combined.values.sortedWith(
            compareByDescending<NeshanCandidate> { cand ->
                val matchesCityText = cleanCity.isNotBlank() &&
                    (cand.address.contains(cleanCity) || cand.title.contains(cleanCity))
                val inCityRadius = IranCityLocator.approxDistanceKm(cand.lat, cand.lng, anchorLat, anchorLng) <= maxCityRadiusKm
                when {
                    matchesCityText && inCityRadius -> 3
                    inCityRadius -> 2
                    matchesCityText -> 1
                    else -> 0
                }
            }.thenByDescending { cand ->
                if (cleanTerm.isBlank()) {
                    0
                } else {
                    val t = cand.title.trim()
                    val a = cand.address.trim()
                    when {
                        t.equals(cleanTerm, ignoreCase = true) -> 4
                        t.contains("بلوار $cleanTerm") || t.contains("خیابان $cleanTerm") || t.contains("میدان $cleanTerm") || t.contains("محله $cleanTerm") -> 3
                        t.contains(cleanTerm, ignoreCase = true) || cand.neighbourhood.contains(cleanTerm, ignoreCase = true) -> 2
                        a.contains(cleanTerm, ignoreCase = true) -> 1
                        else -> 0
                    }
                }
            }.thenBy { cand ->
                if (cand.address.isNotBlank()) 0 else 1
            }
        )
        return sorted.take(25)
    }

    suspend fun searchNeshanAddress(
        term: String,
        lat: Double,
        lng: Double,
        city: String? = null,
        customApiKey: String? = null
    ): Result<List<NeshanCandidate>> = withContext(Dispatchers.IO) {
        val clean = term.trim()
        if (clean.length < 2) return@withContext Result.success(emptyList())

        val rawLat = if (lat in 24.0..41.0) lat else 35.6992
        val rawLng = if (lng in 43.0..64.0) lng else 51.3380

        val explicitCity = city?.trim()?.takeIf { IranCityLocator.isValidCityName(it) } ?: ""
        val cityInfoByCoords = IranCityLocator.detectCityByCoords(rawLat, rawLng)
        val resolvedCity = explicitCity.ifBlank {
            cityInfoByCoords?.name ?: resolveCityForCoordsBlocking(rawLat, rawLng, customApiKey)
        }
        val cityInfo = IranCityLocator.findByName(resolvedCity) ?: cityInfoByCoords

        val safeLat = cityInfo?.centerLat ?: rawLat
        val safeLng = cityInfo?.centerLng ?: rawLng
        val cameraParam = String.format(Locale.US, "%.6f,%.6f", safeLng, safeLat)

        val citySearchTerm = if (resolvedCity.isNotBlank() && !clean.contains(resolvedCity)) {
            "$resolvedCity، $clean"
        } else {
            clean
        }
        val encodedRaw = URLEncoder.encode(clean, "UTF-8")
        val encodedCitySearch = URLEncoder.encode(citySearchTerm, "UTF-8")

        val baladKey = resolveEffectiveBaladApiKey(customApiKey)
        val hadCleanZeroResult = AtomicBoolean(false)
        val lastErrorMsg = AtomicReference<String?>(null)

        fun queryBaladEndpoint(endpoint: String, encodedQuery: String): List<NeshanCandidate> {
            if (baladKey.isBlank()) return emptyList()
            return try {
                val url = "https://search.services.balad.ir/$endpoint?text=$encodedQuery&camera=$cameraParam"
                val (code, rawBody) = executeBaladGet(url = url, apiKey = baladKey)
                if (code in 200..299) {
                    hadCleanZeroResult.set(true)
                    parseBaladCandidates(rawBody, fallbackTerm = clean)
                } else {
                    lastErrorMsg.compareAndSet(null, "خطای سرویس مسیریاب بلد ($code)")
                    emptyList()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastErrorMsg.compareAndSet(null, e.localizedMessage ?: "عدم دسترسی به سرویس بلد")
                emptyList()
            }
        }

        val (baladGeoCity, baladGeoRaw, baladServicePoi, osmResults) = coroutineScope {
            val geoCityDef = async {
                withTimeoutOrNull(8000L) { queryBaladEndpoint("v5/geocoding/", encodedCitySearch) }.orEmpty()
            }
            val geoRawDef = async {
                if (encodedRaw != encodedCitySearch) {
                    withTimeoutOrNull(8000L) { queryBaladEndpoint("v5/geocoding/", encodedRaw) }.orEmpty()
                } else {
                    emptyList()
                }
            }
            val serviceDef = async {
                withTimeoutOrNull(8000L) { queryBaladEndpoint("v5/service/", encodedCitySearch) }.orEmpty()
            }
            val osmDef = async {
                val res = withTimeoutOrNull(6500L) {
                    fetchNominatimCityCandidatesResult(
                        query = clean,
                        resolvedCity = resolvedCity,
                        centerLat = safeLat,
                        centerLng = safeLng,
                        spanLat = cityInfo?.sweepDeltaLat ?: 0.09,
                        spanLng = cityInfo?.sweepDeltaLng ?: 0.12
                    )
                }
                if (res == null) {
                    emptyList()
                } else {
                    res.fold(
                        onSuccess = { list ->
                            hadCleanZeroResult.set(true)
                            list
                        },
                        onFailure = { err ->
                            lastErrorMsg.compareAndSet(null, err.localizedMessage ?: "عدم دسترسی به سرویس نقشه")
                            emptyList()
                        }
                    )
                }
            }
            listOf(geoCityDef.await(), geoRawDef.await(), serviceDef.await(), osmDef.await())
        }

        if (baladGeoCity.isNotEmpty() || baladGeoRaw.isNotEmpty() || baladServicePoi.isNotEmpty()) {
            val mergedBalad = mergeAndRankCityCandidates(
                primaryCityScoped = baladGeoRaw + baladServicePoi,
                geocodeCandidates = baladGeoCity,
                secondaryRaw = osmResults,
                resolvedCity = resolvedCity,
                anchorLat = safeLat,
                anchorLng = safeLng,
                searchTerm = clean
            )
            if (mergedBalad.isNotEmpty()) {
                return@withContext Result.success(mergedBalad)
            }
        }

        if (osmResults.isNotEmpty()) {
            val rankedOsm = mergeAndRankCityCandidates(
                primaryCityScoped = emptyList(),
                geocodeCandidates = emptyList(),
                secondaryRaw = osmResults,
                resolvedCity = resolvedCity,
                anchorLat = safeLat,
                anchorLng = safeLng,
                searchTerm = clean
            )
            if (rankedOsm.isNotEmpty()) {
                return@withContext Result.success(rankedOsm)
            }
        }

        if (hadCleanZeroResult.get()) {
            Result.success(emptyList())
        } else {
            Result.failure(Exception(lastErrorMsg.get() ?: "امکان ارتباط با سرویس جستجوی بلد برقرار نشد."))
        }
    }

    suspend fun reverseGeocodeNeshan(
        lat: Double,
        lng: Double,
        customApiKey: String? = null
    ): String? = withContext(Dispatchers.IO) {
        val baladKey = resolveEffectiveBaladApiKey(customApiKey)
        if (baladKey.isNotBlank()) {
            val endpoints = listOf(
                "https://reverse-geocoding.services.balad.ir/v1/?location=$lng,$lat",
                "https://reverse-geocoding.services.balad.ir/v1/features?location=$lng,$lat"
            )
            for (url in endpoints) {
                val resolved = try {
                    val (code, body) = executeBaladGet(url = url, apiKey = baladKey)
                    if (code in 200..299) parseBaladReverseAddress(body) else null
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                if (!resolved.isNullOrBlank()) return@withContext resolved
            }
        }

        try {
            val osmUrl = "https://nominatim.openstreetmap.org/reverse?format=jsonv2&accept-language=fa&lat=$lat&lon=$lng"
            val osmReq = Request.Builder()
                .url(osmUrl)
                .addHeader("User-Agent", "ZomorodSecretaryAndroid/1.0")
                .addHeader("Accept", "application/json")
                .get()
                .build()
            httpClient.newCall(osmReq).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val json = JSONObject(resp.body?.string().orEmpty())
                val addrObj = json.optJSONObject("address")
                val road = addrObj?.optString("road").takeIf { !it.isNullOrBlank() && it != "null" }
                val suburb = addrObj?.optString("suburb").takeIf { !it.isNullOrBlank() && it != "null" }
                    ?: addrObj?.optString("neighbourhood").takeIf { !it.isNullOrBlank() && it != "null" }
                val city = addrObj?.optString("city").takeIf { !it.isNullOrBlank() && it != "null" }
                    ?: addrObj?.optString("town").takeIf { !it.isNullOrBlank() && it != "null" }
                listOfNotNull(city, suburb, road)
                    .distinct()
                    .joinToString("، ")
                    .ifBlank { json.optString("display_name").takeIf { it.isNotBlank() && it != "null" }.orEmpty() }
                    .ifBlank { null }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    // =========================================================================
    // JSON Mappers
    // =========================================================================

    private fun optNullableCoord(row: JSONObject, key: String): Double? {
        if (!row.has(key) || row.isNull(key)) return null
        val v = row.optDouble(key, Double.NaN)
        return if (v.isNaN() || v == 0.0) null else v
    }

    /**
     * خواندن جفت مختصات از ردیف دیتابیس با پشتیبانی از نام‌های جایگزین ستون (lat/lng، latitude/longitude،
     * customer_lat/customer_lng). مقدار صفر (نشانه‌ی «نامشخص» در ستون‌های NOT NULL)، NaN و خارج از محدوده
     * نادیده گرفته می‌شود و جفت بعدی بررسی می‌شود؛ lat و lng همیشه با هم معتبر یا با هم نامشخص‌اند.
     */
    private fun optCoordPair(row: JSONObject): Pair<Double, Double>? {
        val keyPairs = listOf(
            "lat" to "lng",
            "latitude" to "longitude",
            "customer_lat" to "customer_lng"
        )
        for ((latKey, lngKey) in keyPairs) {
            val lat = optNullableCoord(row, latKey) ?: continue
            val lng = optNullableCoord(row, lngKey) ?: continue
            if (lat !in -85.0..85.0 || lng !in -180.0..180.0) continue
            return lat to lng
        }
        return null
    }

    private fun rowToWorkshop(row: JSONObject): WorkshopSettings {
        val phonesArr = row.optJSONArray("phones")
        val phones = mutableListOf<String>()
        if (phonesArr != null) {
            for (i in 0 until phonesArr.length()) {
                phonesArr.optString(i).takeIf { it.isNotBlank() }?.let { phones.add(it) }
            }
        }
        val rawCity = if (row.has("city") && !row.isNull("city")) row.optString("city").trim() else ""
        val rawName = if (row.has("name") && !row.isNull("name")) row.optString("name").trim() else ""
        return WorkshopSettings(
            id = row.optString("id", "main"),
            name = rawName.takeIf { it.isNotBlank() && it != "null" } ?: "کارگاه قالیشویی",
            city = rawCity.takeIf { it.isNotBlank() && it != "null" } ?: "",
            address = row.optString("address", ""),
            phones = phones,
            lat = optNullableCoord(row, "lat") ?: 35.7219,
            lng = optNullableCoord(row, "lng") ?: 51.3347,
            neshanApiKey = row.optString("neshan_api_key").takeIf { it.isNotBlank() && it != "null" },
            orderCodePrefix = row.optString("order_code_prefix", "ZM").ifBlank { "ZM" },
            orderCodeStartNumber = row.optInt("order_code_start_number", 1001),
            orderCodeIncludeYear = row.optBoolean("order_code_include_year", true),
            customerCodePrefix = row.optString("customer_code_prefix", "ZM").ifBlank { "ZM" },
            customerCodeStartNumber = row.optInt("customer_code_start_number", 800),
            panelBaseUrl = row.optString("panel_base_url").takeIf { it.isNotBlank() && it != "null" }?.trim() ?: ""
        )
    }

    private fun rowToTariff(row: JSONObject): ServiceTariffItem {
        val rate = if (row.has("rate") && !row.isNull("rate")) {
            row.optLong("rate", 0L)
        } else {
            row.optLong("unit_price_per_meter", 0L)
        }
        val minAreaVal = when {
            row.has("min_area") && !row.isNull("min_area") -> row.optDouble("min_area")
            row.has("minimum_area") && !row.isNull("minimum_area") -> row.optDouble("minimum_area")
            else -> null
        }
        return ServiceTariffItem(
            id = row.optString("id"),
            name = row.optString("name"),
            category = row.optString("category"),
            categoryLabel = row.optString("category_label").ifBlank { row.optString("category") },
            pricingType = row.optString("pricing_type", "per_square_meter"),
            unit = row.optString("unit", "مترمربع"),
            rate = rate,
            description = row.optString("description", ""),
            minArea = minAreaVal,
            isActive = if (row.has("is_active") && !row.isNull("is_active")) row.optBoolean("is_active", true) else true,
            isPopular = row.optBoolean("is_popular", false)
        )
    }

    private fun rowToCustomer(row: JSONObject): Customer {
        return Customer(
            id = row.optString("id"),
            subscriptionCode = row.optString("subscription_code", ""),
            name = row.optString("name", ""),
            phone = row.optString("phone", ""),
            address = row.optString("address", "").takeIf { it != "null" } ?: "",
            lat = optCoordPair(row)?.first,
            lng = optCoordPair(row)?.second,
            notes = row.optString("notes", "").takeIf { it != "null" } ?: "",
            createdAt = row.optString("created_at", ""),
            ordersCount = row.optInt("orders_count", 0),
            totalSpent = row.optLong("total_spent", 0L)
        )
    }

    private fun rowToDriver(row: JSONObject): Driver {
        val primaryDriverId = optNonBlankStringField(row, "driver_id")
        val rowId = optNonBlankStringField(row, "id")
        val resolvedId = primaryDriverId.ifBlank { rowId }
        val resolvedSecondaryId = if (primaryDriverId.isNotBlank() && rowId.isNotBlank() && primaryDriverId != rowId) {
            rowId
        } else {
            ""
        }
        val directLat = optFiniteDoubleField(row, "current_lat", "lat", "latitude", "last_lat")
            ?.takeIf { it in -85.0..85.0 } ?: 0.0
        val directLng = optFiniteDoubleField(row, "current_lng", "lng", "lon", "longitude", "last_lng")
            ?.takeIf { it in -180.0..180.0 } ?: 0.0
        val hasDirectCoords = kotlin.math.abs(directLat) > 0.0001 || kotlin.math.abs(directLng) > 0.0001
        val directUpdatedIso = optNonBlankStringField(row, "location_updated_at", "updated_at", "last_seen")
        val directUpdatedMs = TimestampUtils.parseIsoTimestampMs(directUpdatedIso)
        val fiveMinutesMs = 5 * 60 * 1000L
        val directOnline = if (hasDirectCoords && directUpdatedMs > 0L) {
            (System.currentTimeMillis() - directUpdatedMs) < fiveMinutesMs
        } else {
            row.optBoolean("is_online", false)
        }
        val directSpeedKmhVal = optFiniteDoubleField(row, "speed_kmh")?.takeIf { it >= 0.0 }
        val directSpeedMpsVal = optFiniteDoubleField(row, "speed_mps", "speed")?.takeIf { it >= 0.0 }
        val directSpeedKmh = when {
            directSpeedKmhVal != null -> Math.round(directSpeedKmhVal).toInt()
            directSpeedMpsVal != null -> Math.round(directSpeedMpsVal * 3.6).toInt()
            else -> 0
        }
        val directHeading = optFiniteDoubleField(row, "heading", "bearing")?.toFloat() ?: 0f

        return Driver(
            id = resolvedId,
            name = row.optString("name"),
            phone = row.optString("phone"),
            vehiclePlate = row.optString("vehicle_plate"),
            vehicleModel = row.optString("vehicle_model"),
            appStatus = row.optString("app_status", "active"),
            currentLat = if (hasDirectCoords) directLat else 0.0,
            currentLng = if (hasDirectCoords) directLng else 0.0,
            speedKmh = directSpeedKmh,
            isOnline = directOnline,
            lastLocationEpochMs = if (hasDirectCoords) directUpdatedMs else 0L,
            lastLocationLabel = if (hasDirectCoords) TimestampUtils.formatIsoTimeHm(directUpdatedIso) else "",
            headingDeg = directHeading,
            secondaryId = resolvedSecondaryId
        )
    }

    private fun rowToSettlement(row: JSONObject): DriverOfficeSettlement {
        val orderIdsArr = row.optJSONArray("order_ids")
        val orderIds = mutableListOf<String>()
        if (orderIdsArr != null) {
            for (i in 0 until orderIdsArr.length()) {
                orderIdsArr.optString(i).takeIf { it.isNotBlank() }?.let { orderIds.add(it) }
            }
        }
        return DriverOfficeSettlement(
            id = row.optString("id"),
            driverId = row.optString("driver_id"),
            driverName = row.optString("driver_name"),
            date = row.optString("date"),
            totalCash = row.optLong("total_cash", 0L),
            totalPos = row.optLong("total_pos", 0L),
            totalCardToCard = row.optLong("total_card_to_card", 0L),
            totalOnline = row.optLong("total_online", 0L),
            totalAmount = row.optLong("total_amount", 0L),
            ordersCount = row.optInt("orders_count", orderIds.size),
            returnedOrdersCount = row.optInt("returned_orders_count", 0),
            orderIds = orderIds,
            status = SettlementStatus.fromWire(row.optString("status")),
            createdAt = row.optString("created_at"),
            approvedAt = row.optString("approved_at").takeIf { it.isNotBlank() && it != "null" },
            notes = row.optString("notes").takeIf { it.isNotBlank() && it != "null" }
        )
    }

    private fun settlementToJson(s: DriverOfficeSettlement): JSONObject {
        return JSONObject().apply {
            put("id", s.id)
            put("driver_id", s.driverId)
            put("driver_name", s.driverName)
            put("date", s.date)
            put("total_cash", s.totalCash)
            put("total_pos", s.totalPos)
            put("total_card_to_card", s.totalCardToCard)
            put("total_online", s.totalOnline)
            put("total_amount", s.totalAmount)
            put("orders_count", s.ordersCount)
            put("returned_orders_count", s.returnedOrdersCount)
            put("order_ids", JSONArray(s.orderIds))
            put("status", s.status.wireValue)
            put("created_at", s.createdAt)
            if (s.approvedAt != null) put("approved_at", s.approvedAt)
            if (s.notes != null) put("notes", s.notes)
        }
    }

    internal fun rowToOrder(row: JSONObject): Order {
        val carpetsArr = row.optJSONArray("carpets") ?: run {
            val rawCarpets = row.optString("carpets", "").trim()
            if (rawCarpets.startsWith("[")) runCatching { JSONArray(rawCarpets) }.getOrNull() else null
        } ?: JSONArray()
        val carpets = mutableListOf<CarpetItem>()
        for (i in 0 until carpetsArr.length()) {
            val c = carpetsArr.optJSONObject(i) ?: continue
            val srvArr = c.optJSONArray("services")
            val services = mutableListOf<String>()
            if (srvArr != null) {
                for (j in 0 until srvArr.length()) {
                    srvArr.optString(j).takeIf { it.isNotBlank() && it != "null" }?.let { services.add(it) }
                }
            }
            val cType = c.optString("carpetType").takeIf { it.isNotBlank() && it != "null" }
                ?: c.optString("carpet_type").takeIf { it.isNotBlank() && it != "null" }
                ?: c.optString("type").takeIf { it.isNotBlank() && it != "null" }
                ?: ""
            val cLength = c.optDouble("length", 0.0).takeIf { !it.isNaN() } ?: 0.0
            val cWidth = c.optDouble("width", 0.0).takeIf { !it.isNaN() } ?: 0.0
            val rawArea = c.optDouble("area", 0.0).takeIf { !it.isNaN() } ?: 0.0
            val cArea = if (rawArea > 0.0) rawArea else Math.round(cLength * cWidth * 100.0) / 100.0
            carpets.add(
                CarpetItem(
                    id = c.optString("id"),
                    carpetType = cType,
                    length = cLength,
                    width = cWidth,
                    area = cArea,
                    services = services,
                    notes = c.optString("notes", "").takeIf { it != "null" } ?: "",
                    hasStain = c.optBoolean("hasStain", c.optBoolean("has_stain", false)),
                    stainDetails = c.optString("stainDetails", c.optString("stain_details", "")).takeIf { it != "null" } ?: "",
                    tagCode = c.optString("tagCode", c.optString("tag_code", "")).takeIf { it != "null" } ?: "",
                    barcodeTag = c.optString("barcodeTag", c.optString("barcode_tag", "")).takeIf { it != "null" } ?: "",
                    rackLocation = c.optString("rackLocation", c.optString("rack_location", c.optString("rack", ""))).takeIf { it != "null" } ?: "",
                    unitPricePerMeter = c.optLong("unitPricePerMeter", c.optLong("unit_price_per_meter", 0L)),
                    totalPrice = c.optLong("totalPrice", c.optLong("total_price", 0L))
                )
            )
        }

        val smsArr = row.optJSONArray("sms_sent_history")
        val smsHistory = mutableListOf<String>()
        if (smsArr != null) {
            for (i in 0 until smsArr.length()) {
                smsArr.optString(i).takeIf { it.isNotBlank() && it != "null" }?.let { smsHistory.add(it) }
            }
        }

        val totalAmt = row.optLong("total_amount", 0L)
        val taxAmt = row.optLong("tax_amount", 0L)
        val discountAmt = row.optLong("discount_amount", 0L)
        val rawFinal = row.optLong("final_payable", 0L)
        val grossPayable = (totalAmt + taxAmt - discountAmt).coerceAtLeast(0L)
        val depositAmt = row.optLong("deposit_amount", 0L)
        val prepaidRaw = if (row.has("prepaid_amount") && !row.isNull("prepaid_amount")) row.optLong("prepaid_amount", depositAmt) else depositAmt
        val remainingRaw: Long? = if (row.has("remaining_amount") && !row.isNull("remaining_amount")) row.optLong("remaining_amount", 0L) else null
        val finalPay: Long
        val prepaidAmt: Long
        val remainingAmt: Long
        if (depositAmt > 0L && prepaidRaw == 0L && (remainingRaw ?: 0L) == 0L &&
            rawFinal > 0L && rawFinal == (grossPayable - depositAmt).coerceAtLeast(0L)
        ) {
            // سفارش‌های ثبت‌شده با فرم پنل: final_payable بعد از کسر بیعانه ذخیره شده و prepaid/remaining صفر است
            finalPay = grossPayable
            prepaidAmt = depositAmt
            remainingAmt = rawFinal
        } else {
            finalPay = if (rawFinal > 0L) rawFinal else grossPayable
            prepaidAmt = prepaidRaw
            remainingAmt = remainingRaw ?: (finalPay - prepaidAmt).coerceAtLeast(0L)
        }

        val rawArea = row.optDouble("total_area", 0.0)
        val resolvedArea = if (!rawArea.isNaN() && rawArea > 0.0) {
            rawArea
        } else {
            Math.round(carpets.sumOf { it.area } * 100.0) / 100.0
        }

        val resolvedStage = listOf(
            "stage",
            "wash_stage",
            "washing_stage",
            "workshop_stage",
            "order_stage",
            "current_stage",
            "status"
        ).firstNotNullOfOrNull { key ->
            val rawVal = row.optString(key).takeIf { it.isNotBlank() && it != "null" }
            WashStage.fromWireOrNull(rawVal)
        } ?: WashStage.REGISTERED

        val resolvedRackCode = listOf("rack_code", "dirty_rack_code", "warehouse_rack_code")
            .firstNotNullOfOrNull { key ->
                row.optString(key).takeIf { it.isNotBlank() && it != "null" }
            }

        return Order(
            id = row.optString("id"),
            orderSequence = if (row.has("order_sequence") && !row.isNull("order_sequence")) row.optInt("order_sequence") else null,
            trackingCode = row.optString("tracking_code").ifBlank { row.optString("id") },
            subscriptionCode = row.optString("subscription_code").takeIf { it != "null" } ?: "",
            customerName = row.optString("customer_name"),
            customerPhone = row.optString("customer_phone"),
            customerAddress = row.optString("customer_address").takeIf { it != "null" } ?: "",
            lat = optCoordPair(row)?.first,
            lng = optCoordPair(row)?.second,
            carpets = carpets,
            totalArea = resolvedArea,
            totalAmount = totalAmt,
            depositAmount = depositAmt,
            prepaidAmount = prepaidAmt,
            remainingAmount = remainingAmt,
            discountAmount = discountAmt,
            taxAmount = taxAmt,
            finalPayable = finalPay,
            paymentMethod = PaymentMethod.fromWire(row.optString("payment_method")),
            paymentStatus = PaymentStatus.fromWire(row.optString("payment_status")),
            stage = resolvedStage,
            driverId = row.optString("driver_id").takeIf { it.isNotBlank() && it != "null" },
            driverName = row.optString("driver_name").takeIf { it.isNotBlank() && it != "null" },
            rackCode = resolvedRackCode,
            cleanRackCode = row.optString("clean_rack_code").takeIf { it.isNotBlank() && it != "null" },
            returnReason = row.optString("return_reason").takeIf { it.isNotBlank() && it != "null" },
            customerSignatureUrl = row.optString("customer_signature_url").takeIf { it.isNotBlank() && it != "null" },
            officeSettled = row.optBoolean("office_settled", false),
            officeSettledAt = row.optString("office_settled_at").takeIf { it.isNotBlank() && it != "null" },
            pickupDate = row.optString("pickup_date").takeIf { it != "null" } ?: "",
            deliveryDate = row.optString("delivery_date").takeIf { it != "null" } ?: "",
            createdAt = row.optString("created_at").takeIf { it != "null" } ?: "",
            updatedAt = row.optString("updated_at").takeIf { it != "null" } ?: "",
            notes = row.optString("notes").takeIf { it != "null" } ?: "",
            smsSentHistory = smsHistory,
            invoiceUrl = listOf("invoice_url", "invoice_link", "customer_invoice_url", "factor_url")
                .firstNotNullOfOrNull { key ->
                    row.optString(key).takeIf {
                        it.isNotBlank() && it != "null" && it.startsWith("http", ignoreCase = true)
                    }
                }
        )
    }

    internal fun orderToJson(order: Order): JSONObject {
        val carpetsArr = JSONArray()
        for (c in order.carpets) {
            carpetsArr.put(JSONObject().apply {
                put("id", c.id)
                put("carpetType", c.carpetType)
                put("length", c.length)
                put("width", c.width)
                put("area", c.area)
                put("services", JSONArray(c.services))
                if (c.notes.isNotBlank()) put("notes", c.notes)
                put("hasStain", c.hasStain)
                if (c.stainDetails.isNotBlank()) put("stainDetails", c.stainDetails)
                put("tagCode", c.tagCode)
                if (c.barcodeTag.isNotBlank()) put("barcodeTag", c.barcodeTag)
                if (c.rackLocation.isNotBlank()) put("rackLocation", c.rackLocation)
                put("unitPricePerMeter", c.unitPricePerMeter)
                put("totalPrice", c.totalPrice)
            })
        }
        return JSONObject().apply {
            put("id", order.id)
            if (order.orderSequence != null) put("order_sequence", order.orderSequence)
            put("tracking_code", order.trackingCode)
            if (order.subscriptionCode.isNotBlank()) put("subscription_code", order.subscriptionCode)
            put("customer_name", order.customerName)
            put("customer_phone", order.customerPhone)
            put("customer_address", order.customerAddress)
            put("lat", order.lat ?: 0.0)
            put("lng", order.lng ?: 0.0)
            put("carpets", carpetsArr)
            put("total_area", order.totalArea)
            put("total_amount", order.totalAmount)
            put("deposit_amount", order.depositAmount)
            put("prepaid_amount", order.prepaidAmount)
            put("remaining_amount", order.remainingAmount)
            put("discount_amount", order.discountAmount)
            put("tax_amount", order.taxAmount)
            put("final_payable", order.finalPayable)
            put("payment_method", order.paymentMethod.wireValue)
            put("payment_status", order.paymentStatus.wireValue)
            put("stage", order.stage.wireValue)
            put("driver_id", order.driverId ?: JSONObject.NULL)
            put("driver_name", order.driverName ?: JSONObject.NULL)
            put("office_settled", order.officeSettled)
            if (order.officeSettledAt != null) put("office_settled_at", order.officeSettledAt)
            put("pickup_date", order.pickupDate)
            put("delivery_date", order.deliveryDate)
            if (order.createdAt.isNotBlank()) put("created_at", order.createdAt)
            put("notes", order.notes)
            put("sms_sent_history", JSONArray(order.smsSentHistory))
        }
    }

    internal fun rowToChatMessage(row: JSONObject): ChatMessage {
        val created = row.optString("created_at")
        val tsLabel = row.optString("ts_label").takeIf { it.isNotBlank() && it != "null" }
            ?: TimestampUtils.formatIsoTimeHm(created)
        val locObj = row.optJSONObject("location")
        val lat = when {
            row.has("location_lat") && !row.isNull("location_lat") -> row.optDouble("location_lat", Double.NaN).takeIf { !it.isNaN() }
            locObj != null && locObj.has("lat") -> locObj.optDouble("lat", Double.NaN).takeIf { !it.isNaN() }
            else -> null
        }
        val lng = when {
            row.has("location_lng") && !row.isNull("location_lng") -> row.optDouble("location_lng", Double.NaN).takeIf { !it.isNaN() }
            locObj != null && locObj.has("lng") -> locObj.optDouble("lng", Double.NaN).takeIf { !it.isNaN() }
            else -> null
        }
        val locLabel = row.optString("location_label").takeIf { it.isNotBlank() && it != "null" }
            ?: locObj?.optString("label")?.takeIf { it.isNotBlank() && it != "null" }

        val rawSender = row.optString("sender", "driver").ifBlank { "driver" }
        val resolvedDriverId = listOf("driver_id", "courier_id", "sender_driver_id")
            .firstNotNullOfOrNull { key -> row.optString(key).takeIf { it.isNotBlank() && it != "null" } }
            ?: if (rawSender == "driver") {
                listOf("sender_id", "user_id").firstNotNullOfOrNull { key ->
                    row.optString(key).takeIf { it.isNotBlank() && it != "null" }
                }
            } else null

        val primarySenderName = row.optString("sender_name").takeIf { it.isNotBlank() && it != "null" } ?: ""
        val nestedDriverName = row.optJSONObject("driver")?.optString("name")
            ?.takeIf { it.isNotBlank() && it != "null" }
            ?: row.optJSONObject("drivers")?.optString("name")
                ?.takeIf { it.isNotBlank() && it != "null" }
        val fallbackSenderName = listOf("driver_name", "sender_full_name", "full_name")
            .firstNotNullOfOrNull { key ->
                row.optString(key).takeIf {
                    it.isNotBlank() && it != "null" && !DriverChatUtils.isGenericDriverSenderName(it)
                }
            }
            ?: nestedDriverName?.takeIf { !DriverChatUtils.isGenericDriverSenderName(it) }
        val resolvedSenderName = when {
            primarySenderName.isNotBlank() && !DriverChatUtils.isGenericDriverSenderName(primarySenderName) -> primarySenderName
            fallbackSenderName != null -> fallbackSenderName
            else -> primarySenderName
        }

        return ChatMessage(
            id = row.optString("id"),
            sender = rawSender,
            senderName = resolvedSenderName,
            driverId = resolvedDriverId,
            text = row.optString("text"),
            timestampLabel = tsLabel,
            createdAt = created,
            imageUrl = row.optString("image_url").takeIf { it.isNotBlank() && it != "null" },
            isVoice = row.optBoolean("is_voice", false),
            audioDuration = if (row.has("audio_duration") && !row.isNull("audio_duration")) row.optInt("audio_duration") else null,
            locationLat = lat,
            locationLng = lng,
            locationLabel = locLabel
        )
    }
}
