package com.zenroute.router.core

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class UserProfile(
    val username: String = "",
    val email: String = ""
)

data class RouterSettings(
    val port: Int = 8080,
    val lanEnabled: Boolean = false,
    val strictPrivacyMode: Boolean = false,
    val defaultVirtualModel: String = "auto-fast",
    val onboardingDone: Boolean = false,
    val profile: UserProfile = UserProfile()
)

class AppPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("zenroute_prefs_v1", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<RouterSettings> = _settings.asStateFlow()

    private fun load(): RouterSettings {
        return RouterSettings(
            port = prefs.getInt("port", 8080),
            lanEnabled = prefs.getBoolean("lan_enabled", false),
            strictPrivacyMode = prefs.getBoolean("strict_privacy", false),
            defaultVirtualModel = prefs.getString("default_model", "auto-fast") ?: "auto-fast",
            onboardingDone = prefs.getBoolean("onboarding_done", false),
            profile = UserProfile(
                username = prefs.getString("username", "") ?: "",
                email = prefs.getString("email", "") ?: ""
            )
        )
    }

    fun updateProfile(username: String, email: String) {
        prefs.edit()
            .putString("username", username.trim())
            .putString("email", email.trim())
            .apply()
        _settings.value = _settings.value.copy(
            profile = UserProfile(username.trim(), email.trim())
        )
    }

    fun setOnboardingDone(done: Boolean) {
        prefs.edit().putBoolean("onboarding_done", done).apply()
        _settings.value = _settings.value.copy(onboardingDone = done)
    }

    fun setLanEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("lan_enabled", enabled).apply()
        _settings.value = _settings.value.copy(lanEnabled = enabled)
    }

    fun setStrictPrivacyMode(enabled: Boolean) {
        prefs.edit().putBoolean("strict_privacy", enabled).apply()
        _settings.value = _settings.value.copy(strictPrivacyMode = enabled)
    }

    fun setDefaultVirtualModel(model: String) {
        prefs.edit().putString("default_model", model).apply()
        _settings.value = _settings.value.copy(defaultVirtualModel = model)
    }

    fun setPort(port: Int) {
        val safePort = port.coerceIn(1024, 65535)
        prefs.edit().putInt("port", safePort).apply()
        _settings.value = _settings.value.copy(port = safePort)
    }

    fun loadCustomProviders(): List<ProviderSpec> {
        val raw = prefs.getString("custom_providers", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        ProviderSpec(
                            id = o.getString("id"),
                            name = o.getString("name"),
                            tagline = o.optString("tagline", "Custom OpenAI-Compatible Endpoint"),
                            baseUrl = o.getString("baseUrl"),
                            protocol = ProviderProtocol.OPENAI_COMPATIBLE,
                            fastModel = o.getString("model"),
                            smartModel = o.getString("model"),
                            codeModel = o.getString("model"),
                            strictPrivacySafe = o.optBoolean("strictPrivacySafe", true),
                            freeTierNote = "Custom endpoint",
                            consoleUrl = o.optString("baseUrl", ""),
                            accentHex = 0xFFA6C8FF,
                            isCustom = true
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveCustomProviders(list: List<ProviderSpec>) {
        val arr = JSONArray()
        list.forEach { p ->
            arr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("tagline", p.tagline)
                    put("baseUrl", p.baseUrl)
                    put("model", p.fastModel)
                    put("strictPrivacySafe", p.strictPrivacySafe)
                }
            )
        }
        prefs.edit().putString("custom_providers", arr.toString()).apply()
    }
}
