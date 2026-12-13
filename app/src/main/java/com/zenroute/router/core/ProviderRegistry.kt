package com.zenroute.router.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

class ProviderRegistry(
    private val appPrefs: AppPrefs,
    private val keyVault: KeyVault
) {
    private val builtInProviders = listOf(
        ProviderSpec(
            id = "groq",
            name = "Groq",
            tagline = "Ultra-fast LPU • Llama, Qwen & GPT-OSS",
            baseUrl = "https://api.groq.com/openai/v1",
            protocol = ProviderProtocol.OPENAI_COMPATIBLE,
            fallbackModels = listOf("llama-3.1-8b-instant", "llama-3.3-70b-versatile", "qwen/qwen3-32b"),
            strictPrivacySafe = true,
            freeTierNote = "Free developer tier • live models auto-fetched",
            consoleUrl = "https://console.groq.com/keys",
            accentHex = 0xFFFF8C5A
        ),
        ProviderSpec(
            id = "openrouter",
            name = "OpenRouter Free",
            tagline = "DeepSeek, Llama, Qwen, Gemma :free pool",
            baseUrl = "https://openrouter.ai/api/v1",
            protocol = ProviderProtocol.OPENAI_COMPATIBLE,
            filterFreeOnly = true,
            fallbackModels = listOf("openrouter/free"),
            strictPrivacySafe = false,
            freeTierNote = "Auto-filters strictly to :free models on sync",
            consoleUrl = "https://openrouter.ai/keys",
            accentHex = 0xFFC59BFF
        ),
        ProviderSpec(
            id = "gemini",
            name = "Google Gemini",
            tagline = "Long-context Gemini Flash & Pro models",
            baseUrl = "https://generativelanguage.googleapis.com/v1beta",
            protocol = ProviderProtocol.GEMINI_NATIVE,
            fallbackModels = listOf("gemini-2.5-flash", "gemini-2.5-flash-lite", "gemini-2.0-flash"),
            strictPrivacySafe = false,
            freeTierNote = "Free Google AI Studio API key • live catalog",
            consoleUrl = "https://aistudio.google.com/apikey",
            accentHex = 0xFF7EB6FF
        ),
        ProviderSpec(
            id = "nvidia_nim",
            name = "NVIDIA NIM",
            tagline = "Free DeepSeek, Kimi, Llama & Nemotron",
            baseUrl = "https://integrate.api.nvidia.com/v1",
            protocol = ProviderProtocol.OPENAI_COMPATIBLE,
            fallbackModels = listOf(
                "deepseek-ai/deepseek-r1",
                "meta/llama-3.3-70b-instruct",
                "qwen/qwen2.5-coder-32b-instruct"
            ),
            strictPrivacySafe = true,
            freeTierNote = "Free build.nvidia.com API key • hosts DeepSeek",
            consoleUrl = "https://build.nvidia.com/explore/discover",
            accentHex = 0xFF76B900
        ),
        ProviderSpec(
            id = "cloudflare",
            name = "Cloudflare Workers AI",
            tagline = "10,000 free Neurons/day • Llama & DeepSeek",
            baseUrl = "https://api.cloudflare.com/client/v4/accounts/{account_id}/ai/v1",
            protocol = ProviderProtocol.CLOUDFLARE_WORKERS,
            requiresAccountId = true,
            fallbackModels = listOf(
                "@cf/meta/llama-3.3-70b-instruct-fp8-fast",
                "@cf/meta/llama-3.1-8b-instruct-fast",
                "@cf/deepseek-ai/deepseek-r1-distill-qwen-32b",
                "@cf/qwen/qwen2.5-coder-32b-instruct"
            ),
            strictPrivacySafe = true,
            freeTierNote = "Requires Cloudflare Account ID + Workers AI token",
            consoleUrl = "https://dash.cloudflare.com/?to=/:account/ai/workers-ai",
            accentHex = 0xFFF48120
        ),
        ProviderSpec(
            id = "zai",
            name = "Z.ai (GLM)",
            tagline = "GLM Flash & Coding models • OpenAI API",
            baseUrl = "https://api.z.ai/api/paas/v4",
            protocol = ProviderProtocol.OPENAI_COMPATIBLE,
            fallbackModels = listOf("glm-4.5-flash", "glm-4-flash", "glm-5.3-flash"),
            strictPrivacySafe = false,
            freeTierNote = "Free GLM Flash tier via Z.ai Developer Console",
            consoleUrl = "https://z.ai/manage-apikey/apikey-list",
            accentHex = 0xFF56CCF2
        ),
        ProviderSpec(
            id = "cerebras",
            name = "Cerebras",
            tagline = "Wafer-scale 2000+ tok/s • Llama & Qwen",
            baseUrl = "https://api.cerebras.ai/v1",
            protocol = ProviderProtocol.OPENAI_COMPATIBLE,
            fallbackModels = listOf("llama3.1-8b", "llama-3.3-70b", "qwen-3-32b"),
            strictPrivacySafe = true,
            freeTierNote = "High-speed free daily token quota",
            consoleUrl = "https://cloud.cerebras.ai/",
            accentHex = 0xFF7CFFCB
        ),
        ProviderSpec(
            id = "mistral",
            name = "Mistral AI",
            tagline = "Mistral Small, Large & Codestral models",
            baseUrl = "https://api.mistral.ai/v1",
            protocol = ProviderProtocol.OPENAI_COMPATIBLE,
            fallbackModels = listOf("mistral-small-latest", "open-mistral-nemo", "codestral-latest"),
            strictPrivacySafe = false,
            freeTierNote = "Free Experiment tier • live models auto-fetched",
            consoleUrl = "https://console.mistral.ai/api-keys/",
            accentHex = 0xFFFFD166
        ),
        ProviderSpec(
            id = "sambanova",
            name = "SambaNova",
            tagline = "Fast DeepSeek, Llama & Qwen inference",
            baseUrl = "https://api.sambanova.ai/v1",
            protocol = ProviderProtocol.OPENAI_COMPATIBLE,
            fallbackModels = listOf("Meta-Llama-3.3-70B-Instruct", "Meta-Llama-3.1-8B-Instruct", "DeepSeek-R1-Distill-Llama-70B"),
            strictPrivacySafe = true,
            freeTierNote = "Free cloud tier • live models auto-fetched",
            consoleUrl = "https://cloud.sambanova.ai/apis",
            accentHex = 0xFF66E3FF
        ),
        ProviderSpec(
            id = "github_models",
            name = "GitHub Models",
            tagline = "Free GPT-4o, DeepSeek, Llama & Phi via PAT",
            baseUrl = "https://models.github.ai/inference",
            modelsUrl = "https://models.github.ai/catalog/models",
            protocol = ProviderProtocol.OPENAI_COMPATIBLE,
            fallbackModels = listOf("openai/gpt-4o-mini", "openai/gpt-4o", "deepseek/DeepSeek-R1"),
            strictPrivacySafe = true,
            freeTierNote = "Use a GitHub Personal Access Token (models:read)",
            consoleUrl = "https://github.com/settings/tokens",
            accentHex = 0xFFD0D7DE
        ),
        ProviderSpec(
            id = "huggingface",
            name = "Hugging Face Router",
            tagline = "Unified free router for DeepSeek & Qwen",
            baseUrl = "https://router.huggingface.co/v1",
            protocol = ProviderProtocol.OPENAI_COMPATIBLE,
            fallbackModels = listOf("deepseek-ai/DeepSeek-R1", "Qwen/Qwen2.5-Coder-32B-Instruct"),
            strictPrivacySafe = true,
            freeTierNote = "Free monthly HF Inference credits via Access Token",
            consoleUrl = "https://huggingface.co/settings/tokens",
            accentHex = 0xFFFFD21E
        ),
        ProviderSpec(
            id = "cohere",
            name = "Cohere",
            tagline = "Command A & Command R free Trial key",
            baseUrl = "https://api.cohere.ai/compatibility/v1",
            modelsUrl = "https://api.cohere.com/v1/models?endpoint=chat",
            protocol = ProviderProtocol.OPENAI_COMPATIBLE,
            fallbackModels = listOf("command-a-03-2025", "command-r-plus-08-2024", "command-r-08-2024"),
            strictPrivacySafe = false,
            freeTierNote = "Free Trial API key (1,000 calls/month)",
            consoleUrl = "https://dashboard.cohere.com/api-keys",
            accentHex = 0xFF39D39F
        ),
        ProviderSpec(
            id = "chutes",
            name = "Chutes AI",
            tagline = "DeepSeek V3/R1 & open models on Bittensor",
            baseUrl = "https://llm.chutes.ai/v1",
            protocol = ProviderProtocol.OPENAI_COMPATIBLE,
            fallbackModels = listOf("deepseek-ai/DeepSeek-R1", "deepseek-ai/DeepSeek-V3-0324"),
            strictPrivacySafe = true,
            freeTierNote = "OpenAI-compatible DeepSeek & open-weights API",
            consoleUrl = "https://chutes.ai/",
            accentHex = 0xFFA78BFA
        )
    )

    private val _providers = MutableStateFlow<List<ProviderSpec>>(emptyList())
    val providers: StateFlow<List<ProviderSpec>> = _providers.asStateFlow()

    private val _syncingIds = MutableStateFlow<Set<String>>(emptySet())
    val syncingIds: StateFlow<Set<String>> = _syncingIds.asStateFlow()

    init {
        reload()
    }

    fun reload() {
        _providers.value = builtInProviders + appPrefs.loadCustomProviders()
    }

    fun findById(id: String): ProviderSpec? = _providers.value.firstOrNull { it.id == id }

    fun getModelsFor(providerId: String): List<String> {
        val cached = appPrefs.settings.value.cachedModels[providerId]
        if (!cached.isNullOrEmpty()) return cached
        return findById(providerId)?.fallbackModels.orEmpty()
    }

    fun connectedProviders(strictPrivacyOnly: Boolean = false): List<ProviderSpec> {
        return _providers.value.filter { spec ->
            hasValidCredentials(spec) && (!strictPrivacyOnly || spec.strictPrivacySafe)
        }
    }

    fun hasValidCredentials(spec: ProviderSpec): Boolean {
        val hasKey = keyVault.hasApiKey(spec.id)
        if (!hasKey) return false
        if (spec.requiresAccountId) {
            return appPrefs.getAccountId(spec.id).isNotBlank()
        }
        return true
    }

    suspend fun syncModelsForProvider(providerId: String): Result<List<String>> = withContext(Dispatchers.IO) {
        val spec = findById(providerId) ?: return@withContext Result.failure(IllegalArgumentException("Unknown provider"))
        val apiKey = keyVault.getApiKey(providerId)
            ?: return@withContext Result.failure(IllegalStateException("No API key saved for ${spec.name}"))
        val accountId = appPrefs.getAccountId(providerId)
        if (spec.requiresAccountId && accountId.isBlank()) {
            return@withContext Result.failure(IllegalStateException("${spec.name} requires an Account ID"))
        }

        _syncingIds.value = _syncingIds.value + providerId
        try {
            val fetched = UpstreamClient.fetchAvailableModels(spec, apiKey, accountId)
            val finalModels = if (fetched.isNotEmpty()) fetched else spec.fallbackModels
            appPrefs.saveCachedModels(providerId, finalModels)
            Result.success(finalModels)
        } catch (e: Exception) {
            // Keep fallback models if none cached yet so the user is never stuck with an empty list
            if (appPrefs.settings.value.cachedModels[providerId].isNullOrEmpty() && spec.fallbackModels.isNotEmpty()) {
                appPrefs.saveCachedModels(providerId, spec.fallbackModels)
            }
            Result.failure(e)
        } finally {
            _syncingIds.value = _syncingIds.value - providerId
        }
    }

    fun addCustomProvider(
        name: String,
        baseUrl: String,
        model: String,
        apiKey: String,
        strictPrivacySafe: Boolean
    ): ProviderSpec {
        val cleanUrl = baseUrl.trim().trimEnd('/')
        val id = "custom_" + System.currentTimeMillis().toString(36)
        val cleanModel = model.trim()
        val spec = ProviderSpec(
            id = id,
            name = name.trim(),
            tagline = "Custom OpenAI-Compatible Endpoint",
            baseUrl = cleanUrl,
            protocol = ProviderProtocol.OPENAI_COMPATIBLE,
            fallbackModels = if (cleanModel.isNotBlank()) listOf(cleanModel) else emptyList(),
            strictPrivacySafe = strictPrivacySafe,
            freeTierNote = "Custom endpoint • live /models supported",
            consoleUrl = cleanUrl,
            accentHex = 0xFFA6C8FF,
            isCustom = true
        )
        val updatedCustom = appPrefs.loadCustomProviders() + spec
        appPrefs.saveCustomProviders(updatedCustom)
        if (apiKey.isNotBlank()) {
            keyVault.saveApiKey(id, apiKey)
        }
        if (cleanModel.isNotBlank()) {
            appPrefs.saveCachedModels(id, listOf(cleanModel))
        }
        reload()
        return spec
    }

    fun removeCustomProvider(id: String) {
        val updated = appPrefs.loadCustomProviders().filterNot { it.id == id }
        appPrefs.saveCustomProviders(updated)
        keyVault.saveApiKey(id, "")
        appPrefs.saveCachedModels(id, emptyList())
        appPrefs.removeFavoritesForProvider(id)
        reload()
    }
}
