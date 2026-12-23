package com.example.data.remote

import android.content.Context
import com.example.BuildConfig
import com.example.data.model.ManagerSession
import java.net.URI

class ManagerSupabaseConfig(context: Context) {

    private val securePrefs = SecurePrefsHelper(context, PREFS_NAME)

    companion object {
        private const val PREFS_NAME = "zm_manager_prefs"
        private const val KEY_PANEL_URL = "panel_web_url"
        private const val KEY_URL = "custom_supabase_url"
        private const val KEY_ANON_KEY = "custom_supabase_anon_key"
        private const val KEY_ACCESS_TOKEN = "session_access_token"
        private const val KEY_REFRESH_TOKEN = "session_refresh_token"
        private const val KEY_EMAIL = "session_email"
        private const val KEY_USER_ID = "session_user_id"
        private const val KEY_EXPIRES_AT = "session_expires_at"
        private const val KEY_THEME_MODE = "ui_theme_mode"
        private const val KEY_INVOICE_ROUTE_TEMPLATE = "panel_invoice_route_template"
        private const val KEY_INVOICE_ROUTE_PANEL = "panel_invoice_route_url"
        private const val KEY_AUTO_SYNC_ENABLED = "ui_auto_sync_enabled"
        private const val KEY_MANUAL_OFFLINE_MODE = "ui_manual_offline_mode"
        private const val KEY_AUTO_SYNC_ON_RECONNECT = "ui_auto_sync_on_reconnect"

        const val PRIMARY_SUPABASE_URL = "https://vnvjpfajosfevmriolts.supabase.co"
        val KNOWN_INVALID_REFS = setOf(
            "oagrzbdjxhhkrqlfjqri",
            "eofavazsqwqzrmjvknrw",
            "cymeqpkoxwoqjyuuzhur",
            "your-project",
            "demo-placeholder"
        )
    }

    enum class AppThemeMode(val storageKey: String, val label: String) {
        SYSTEM("system", "هماهنگ با گوشی"),
        LIGHT("light", "نمای روشن"),
        DARK("dark", "نمای تیره");

        companion object {
            fun fromKey(raw: String?): AppThemeMode =
                entries.firstOrNull { it.storageKey.equals(raw, ignoreCase = true) } ?: SYSTEM
        }
    }

    val buildDefaultUrl: String = run {
        val raw = try { BuildConfig.SUPABASE_URL } catch (_: Throwable) { "" }.trim().removeSuffix("/")
        if (raw.startsWith("https://", ignoreCase = true) && KNOWN_INVALID_REFS.none { raw.contains(it) }) raw else PRIMARY_SUPABASE_URL
    }

    val buildDefaultAnonKey: String = run {
        val raw = try { BuildConfig.SUPABASE_ANON_KEY } catch (_: Throwable) { "" }.trim()
        if (raw.isNotBlank() && raw != "your_anon_key" && !raw.contains("placeholder")) raw else ""
    }

    val buildDefaultBaladApiKey: String = run {
        val raw = try { BuildConfig.BALAD_API_KEY } catch (_: Throwable) { "" }.trim()
        if (raw.isNotBlank() && !raw.contains("placeholder", ignoreCase = true)) raw else ""
    }

    fun getBaladApiKey(): String = buildDefaultBaladApiKey

    fun getPanelUrl(): String {
        val raw = securePrefs.getPlainString(KEY_PANEL_URL, "").trim().removeSuffix("/")
        return if (raw.startsWith("https://", ignoreCase = true)) raw else ""
    }

    fun getUrl(): String {
        val saved = securePrefs.getSensitiveString(KEY_URL, "").trim().removeSuffix("/")
        return if (saved.startsWith("https://", ignoreCase = true) && KNOWN_INVALID_REFS.none { saved.contains(it) }) {
            saved
        } else {
            buildDefaultUrl
        }
    }

    fun getSupabaseHost(): String {
        return runCatching { URI(getUrl()).host.orEmpty() }.getOrDefault("")
    }

    fun getAnonKey(): String {
        val saved = securePrefs.getSensitiveString(KEY_ANON_KEY, "").trim()
        return if (saved.length > 20) saved else buildDefaultAnonKey
    }

    fun isConfigured(): Boolean {
        val url = getUrl()
        val key = getAnonKey()
        return url.startsWith("https://", ignoreCase = true) &&
            KNOWN_INVALID_REFS.none { url.contains(it) } &&
            key.length > 20 &&
            !key.contains("placeholder")
    }

    fun savePanelConfig(panelUrl: String, supabaseUrl: String, anonKey: String) {
        val cleanPanel = panelUrl.trim().removeSuffix("/")
        val cleanSupabase = supabaseUrl.trim().removeSuffix("/")
        val cleanKey = anonKey.trim()
        if (cleanPanel.startsWith("https://", ignoreCase = true)) {
            val prevPanel = getPanelUrl()
            securePrefs.putPlainString(KEY_PANEL_URL, cleanPanel)
            if (prevPanel != cleanPanel) {
                securePrefs.putPlainString(KEY_INVOICE_ROUTE_TEMPLATE, null)
                securePrefs.putPlainString(KEY_INVOICE_ROUTE_PANEL, null)
            }
        } else if (cleanPanel.isBlank()) {
            securePrefs.putPlainString(KEY_PANEL_URL, null)
            securePrefs.putPlainString(KEY_INVOICE_ROUTE_TEMPLATE, null)
            securePrefs.putPlainString(KEY_INVOICE_ROUTE_PANEL, null)
        }
        if (cleanSupabase.startsWith("https://", ignoreCase = true)) {
            securePrefs.putSensitiveString(KEY_URL, cleanSupabase)
        } else if (cleanSupabase.isBlank()) {
            securePrefs.putSensitiveString(KEY_URL, null)
        }
        if (cleanKey.isNotBlank()) {
            securePrefs.putSensitiveString(KEY_ANON_KEY, cleanKey)
        } else {
            securePrefs.putSensitiveString(KEY_ANON_KEY, null)
        }
    }

    fun getInvoiceRouteTemplate(panelUrl: String = getPanelUrl()): String {
        val cleanPanel = panelUrl.trim().removeSuffix("/")
        if (cleanPanel.isBlank()) return ""
        val cachedForPanel = securePrefs.getPlainString(KEY_INVOICE_ROUTE_PANEL, "").trim().removeSuffix("/")
        if (cachedForPanel != cleanPanel) return ""
        return securePrefs.getPlainString(KEY_INVOICE_ROUTE_TEMPLATE, "").trim()
    }

    fun saveInvoiceRouteTemplate(panelUrl: String, template: String) {
        val cleanPanel = panelUrl.trim().removeSuffix("/")
        val cleanTemplate = template.trim()
        if (cleanPanel.startsWith("https://", ignoreCase = true) && cleanTemplate.isNotBlank()) {
            securePrefs.putPlainString(KEY_INVOICE_ROUTE_PANEL, cleanPanel)
            securePrefs.putPlainString(KEY_INVOICE_ROUTE_TEMPLATE, cleanTemplate)
        }
    }

    fun saveSession(session: ManagerSession) {
        securePrefs.putSensitiveString(KEY_ACCESS_TOKEN, session.accessToken)
        securePrefs.putSensitiveString(KEY_REFRESH_TOKEN, session.refreshToken)
        securePrefs.putSensitiveString(KEY_EMAIL, session.email)
        securePrefs.putSensitiveString(KEY_USER_ID, session.userId)
        securePrefs.putSensitiveLong(KEY_EXPIRES_AT, session.expiresAtEpochSec)
    }

    fun loadSession(): ManagerSession? {
        val access = securePrefs.getSensitiveString(KEY_ACCESS_TOKEN, "")
        if (access.isBlank()) return null
        val refresh = securePrefs.getSensitiveString(KEY_REFRESH_TOKEN, "")
        val email = securePrefs.getSensitiveString(KEY_EMAIL, "")
        val userId = securePrefs.getSensitiveString(KEY_USER_ID, "")
        val expiresAt = securePrefs.getSensitiveLong(KEY_EXPIRES_AT, 0L)
        return ManagerSession(
            accessToken = access,
            refreshToken = refresh,
            email = email,
            userId = userId,
            expiresAtEpochSec = expiresAt
        )
    }

    fun clearSession() {
        securePrefs.removeKeys(
            KEY_ACCESS_TOKEN,
            KEY_REFRESH_TOKEN,
            KEY_USER_ID,
            KEY_EXPIRES_AT,
            KEY_EMAIL
        )
    }

    fun getLastEmail(): String = securePrefs.getSensitiveString(KEY_EMAIL, "")

    fun getThemeMode(): AppThemeMode {
        val raw = securePrefs.getPlainString(KEY_THEME_MODE, AppThemeMode.SYSTEM.storageKey)
        return AppThemeMode.fromKey(raw)
    }

    fun setThemeMode(mode: AppThemeMode) {
        securePrefs.putPlainString(KEY_THEME_MODE, mode.storageKey)
    }

    fun isAutoSyncEnabled(): Boolean = securePrefs.getBoolean(KEY_AUTO_SYNC_ENABLED, true)

    fun setAutoSyncEnabled(enabled: Boolean) {
        securePrefs.putBoolean(KEY_AUTO_SYNC_ENABLED, enabled)
    }

    fun isManualOfflineMode(): Boolean = securePrefs.getBoolean(KEY_MANUAL_OFFLINE_MODE, false)

    fun setManualOfflineMode(enabled: Boolean) {
        securePrefs.putBoolean(KEY_MANUAL_OFFLINE_MODE, enabled)
    }

    fun isAutoSyncOnReconnectEnabled(): Boolean = securePrefs.getBoolean(KEY_AUTO_SYNC_ON_RECONNECT, true)

    fun setAutoSyncOnReconnectEnabled(enabled: Boolean) {
        securePrefs.putBoolean(KEY_AUTO_SYNC_ON_RECONNECT, enabled)
    }
}
