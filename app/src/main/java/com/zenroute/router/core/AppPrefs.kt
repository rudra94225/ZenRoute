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
    val autoFailoverEnabled: Boolean = true,
    val selectedProviderId: String = "",
    val selectedModelId: String = "",
    val favorites: List<FavoriteModel> = emptyList(),
    val blockedModels: Set<String> = emptySet(),
    val cachedModels: Map<String, List<String>> = emptyMap(),
    val accountIds: Map<String, String> = emptyMap(),
    val updateRepo: String = "rudra94225/ZenRoute",
    val onboardingDone: Boolean = false,
    val tutorialDone: Boolean = false,
    val profile: UserProfile = UserProfile()
)

class AppPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("zenroute_prefs_v1", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<RouterSettings> = _settings.asStateFlow()

    private fun load(): RouterSettings {
        val onboardingDone = prefs.getBoolean("onboarding_done", false)
        val tutorialDone = if (prefs.contains("tutorial_done")) {
            prefs.getBoolean("tutorial_done", false)
        } else {
            onboardingDone
        }
        return RouterSettings(
            port = prefs.getInt("port", 8080),
            lanEnabled = prefs.getBoolean("lan_enabled", false),
            strictPrivacyMode = prefs.getBoolean("strict_privacy", false),
            autoFailoverEnabled = prefs.getBoolean("auto_failover", true),
            selectedProviderId = prefs.getString("selected_provider_id", "") ?: "",
            selectedModelId = prefs.getString("selected_model_id", "") ?: "",
            favorites = loadFavorites(),
            blockedModels = loadBlockedModels(),
            cachedModels = loadCachedModels(),
            accountIds = loadAccountIds(),
            updateRepo = prefs.getString("update_repo", "rudra94225/ZenRoute") ?: "rudra94225/ZenRoute",
            onboardingDone = onboardingDone,
            tutorialDone = tutorialDone,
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

    fun setTutorialDone(done: Boolean) {
        prefs.edit().putBoolean("tutorial_done", done).apply()
        _settings.value = _settings.value.copy(tutorialDone = done)
    }

    fun completePreTourOnboarding() {
        prefs.edit()
            .putBoolean("onboarding_done", true)
            .putBoolean("tutorial_done", false)
            .apply()
        _settings.value = _settings.value.copy(
            onboardingDone = true,
            tutorialDone = false
        )
    }

    fun setLanEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("lan_enabled", enabled).apply()
        _settings.value = _settings.value.copy(lanEnabled = enabled)
    }

    fun setStrictPrivacyMode(enabled: Boolean) {
        prefs.edit().putBoolean("strict_privacy", enabled).apply()
        _settings.value = _settings.value.copy(strictPrivacyMode = enabled)
    }

    fun setAutoFailoverEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("auto_failover", enabled).apply()
        _settings.value = _settings.value.copy(autoFailoverEnabled = enabled)
    }

    fun setUpdateRepo(repo: String) {
        val clean = repo.trim().removePrefix("https://github.com/").removePrefix("http://github.com/").trim('/')
        prefs.edit().putString("update_repo", clean).apply()
        _settings.value = _settings.value.copy(updateRepo = clean)
    }

    fun setActiveSelection(providerId: String, modelId: String) {
        prefs.edit()
            .putString("selected_provider_id", providerId)
            .putString("selected_model_id", modelId)
            .apply()
        _settings.value = _settings.value.copy(
            selectedProviderId = providerId,
            selectedModelId = modelId
        )
    }

    fun setPort(port: Int) {
        val safePort = port.coerceIn(1024, 65535)
        prefs.edit().putInt("port", safePort).apply()
        _settings.value = _settings.value.copy(port = safePort)
    }

    fun saveAccountId(providerId: String, accountId: String) {
        val map = _settings.value.accountIds.toMutableMap()
        val trimmed = accountId.trim()
        if (trimmed.isEmpty()) map.remove(providerId) else map[providerId] = trimmed
        val obj = JSONObject()
        map.forEach { (k, v) -> obj.put(k, v) }
        prefs.edit().putString("account_ids", obj.toString()).apply()
        _settings.value = _settings.value.copy(accountIds = map)
    }

    fun getAccountId(providerId: String): String = _settings.value.accountIds[providerId].orEmpty()

    fun saveCachedModels(providerId: String, models: List<String>) {
        val cleaned = models.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val map = _settings.value.cachedModels.toMutableMap()
        if (cleaned.isEmpty()) map.remove(providerId) else map[providerId] = cleaned
        val obj = JSONObject()
        map.forEach { (k, v) ->
            val arr = JSONArray()
            v.forEach { arr.put(it) }
            obj.put(k, arr)
        }
        prefs.edit().putString("cached_models", obj.toString()).apply()

        var selProv = _settings.value.selectedProviderId
        var selModel = _settings.value.selectedModelId
        val firstAllowed = cleaned.firstOrNull { !isModelBlocked(providerId, it) }
        if (firstAllowed != null) {
            if (selProv.isBlank()) {
                selProv = providerId
                selModel = firstAllowed
            } else if (selProv == providerId && (selModel.isBlank() || selModel !in cleaned || isModelBlocked(providerId, selModel))) {
                selModel = firstAllowed
            }
            prefs.edit()
                .putString("selected_provider_id", selProv)
                .putString("selected_model_id", selModel)
                .apply()
        }

        _settings.value = _settings.value.copy(
            cachedModels = map,
            selectedProviderId = selProv,
            selectedModelId = selModel
        )
    }

    fun toggleFavorite(providerId: String, modelId: String): FavoriteToggleResult {
        val current = _settings.value.favorites.toMutableList()
        val existingIdx = current.indexOfFirst { it.providerId == providerId && it.modelId == modelId }
        if (existingIdx >= 0) {
            current.removeAt(existingIdx)
            persistFavorites(current)
            return FavoriteToggleResult.REMOVED
        }
        val countForProvider = current.count { it.providerId == providerId }
        if (countForProvider >= MAX_FAVORITES_PER_PROVIDER) {
            return FavoriteToggleResult.LIMIT_REACHED
        }
        current.add(FavoriteModel(providerId, modelId))
        persistFavorites(current)
        return FavoriteToggleResult.ADDED
    }

    fun removeFavoritesForProvider(providerId: String) {
        val filtered = _settings.value.favorites.filterNot { it.providerId == providerId }
        persistFavorites(filtered)
    }

    fun isFavorite(providerId: String, modelId: String): Boolean {
        return _settings.value.favorites.any { it.providerId == providerId && it.modelId == modelId }
    }

    fun favoriteCountForProvider(providerId: String): Int {
        return _settings.value.favorites.count { it.providerId == providerId }
    }

    fun blockKey(providerId: String, modelId: String): String = "$providerId::$modelId"

    fun isModelBlocked(providerId: String, modelId: String): Boolean {
        return blockKey(providerId, modelId) in _settings.value.blockedModels
    }

    fun blockedCountForProvider(providerId: String): Int {
        val prefix = "$providerId::"
        return _settings.value.blockedModels.count { it.startsWith(prefix) }
    }

    fun toggleBlockedModel(providerId: String, modelId: String): Boolean {
        val key = blockKey(providerId, modelId)
        val updated = _settings.value.blockedModels.toMutableSet()
        val nowBlocked = if (key in updated) {
            updated.remove(key)
            false
        } else {
            updated.add(key)
            true
        }
        val arr = JSONArray()
        updated.forEach { arr.put(it) }
        prefs.edit().putString("blocked_models", arr.toString()).apply()

        var favs = _settings.value.favorites
        val selProv = _settings.value.selectedProviderId
        var selModel = _settings.value.selectedModelId

        if (nowBlocked) {
            if (favs.any { it.providerId == providerId && it.modelId == modelId }) {
                favs = favs.filterNot { it.providerId == providerId && it.modelId == modelId }
                persistFavorites(favs)
            }
            if (selProv == providerId && selModel == modelId) {
                val cached = _settings.value.cachedModels[providerId].orEmpty()
                selModel = cached.firstOrNull { blockKey(providerId, it) !in updated }.orEmpty()
                prefs.edit().putString("selected_model_id", selModel).apply()
            }
        }

        _settings.value = _settings.value.copy(
            blockedModels = updated,
            favorites = favs,
            selectedProviderId = selProv,
            selectedModelId = selModel
        )
        return nowBlocked
    }

    private fun persistFavorites(list: List<FavoriteModel>) {
        val arr = JSONArray()
        list.forEach { fav ->
            arr.put(JSONObject().apply {
                put("providerId", fav.providerId)
                put("modelId", fav.modelId)
            })
        }
        prefs.edit().putString("favorite_models", arr.toString()).apply()
        _settings.value = _settings.value.copy(favorites = list)
    }

    private fun loadFavorites(): List<FavoriteModel> {
        val raw = prefs.getString("favorite_models", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val pid = o.optString("providerId", "")
                    val mid = o.optString("modelId", "")
                    if (pid.isNotBlank() && mid.isNotBlank()) add(FavoriteModel(pid, mid))
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun loadBlockedModels(): Set<String> {
        val raw = prefs.getString("blocked_models", null) ?: return emptySet()
        return runCatching {
            val arr = JSONArray(raw)
            buildSet {
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i, "")
                    if (v.isNotBlank()) add(v)
                }
            }
        }.getOrDefault(emptySet())
    }

    private fun loadCachedModels(): Map<String, List<String>> {
        val raw = prefs.getString("cached_models", null) ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            val out = LinkedHashMap<String, List<String>>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val arr = obj.optJSONArray(k) ?: continue
                val list = buildList {
                    for (i in 0 until arr.length()) {
                        val m = arr.optString(i, "")
                        if (m.isNotBlank()) add(m)
                    }
                }
                if (list.isNotEmpty()) out[k] = list
            }
            out
        }.getOrDefault(emptyMap())
    }

    private fun loadAccountIds(): Map<String, String> {
        val raw = prefs.getString("account_ids", null) ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            val out = LinkedHashMap<String, String>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = obj.optString(k, "")
                if (v.isNotBlank()) out[k] = v
            }
            out
        }.getOrDefault(emptyMap())
    }

    fun loadCustomProviders(): List<ProviderSpec> {
        val raw = prefs.getString("custom_providers", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val model = o.optString("model", "")
                    add(
                        ProviderSpec(
                            id = o.getString("id"),
                            name = o.getString("name"),
                            tagline = o.optString("tagline", "Custom OpenAI-Compatible Endpoint"),
                            baseUrl = o.getString("baseUrl"),
                            protocol = ProviderProtocol.OPENAI_COMPATIBLE,
                            fallbackModels = if (model.isNotBlank()) listOf(model) else emptyList(),
                            strictPrivacySafe = o.optBoolean("strictPrivacySafe", true),
                            freeTierNote = "Custom endpoint • live /models supported",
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
                    put("model", p.fallbackModels.firstOrNull().orEmpty())
                    put("strictPrivacySafe", p.strictPrivacySafe)
                }
            )
        }
        prefs.edit().putString("custom_providers", arr.toString()).apply()
    }

    companion object {
        const val MAX_FAVORITES_PER_PROVIDER = 2
    }
}
