package com.zenroute.router.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class ProviderRegistry(
    private val appPrefs: AppPrefs,
    private val keyVault: KeyVault
) {
    private val builtInProviders = listOf(
        ProviderSpec(
            id = "groq",
            name = "Groq",
            tagline = "Sub-200ms LPU inference • Llama 3.3",
            baseUrl = "https://api.groq.com/openai/v1",
            protocol = ProviderProtocol.OPENAI_COMPATIBLE,
            fastModel = "llama-3.1-8b-instant",
            smartModel = "llama-3.3-70b-versatile",
            codeModel = "llama-3.3-70b-versatile",
            strictPrivacySafe = true,
            freeTierNote = "High RPM free tier, zero-training API terms",
            consoleUrl = "https://console.groq.com/keys",
            accentHex = 0xFFFF8C5A
        ),
        ProviderSpec(
            id = "cerebras",
            name = "Cerebras",
            tagline = "Wafer-scale speed • 2000+ tok/s",
            baseUrl = "https://api.cerebras.ai/v1",
            protocol = ProviderProtocol.OPENAI_COMPATIBLE,
            fastModel = "llama3.1-8b",
            smartModel = "llama-3.3-70b",
            codeModel = "qwen-3-32b",
            strictPrivacySafe = true,
            freeTierNote = "Generous daily free tokens, ultra-low latency",
            consoleUrl = "https://cloud.cerebras.ai/",
            accentHex = 0xFF7CFFCB
        ),
        ProviderSpec(
            id = "gemini",
            name = "Google Gemini",
            tagline = "Long context & strong reasoning",
            baseUrl = "https://generativelanguage.googleapis.com/v1beta",
            protocol = ProviderProtocol.GEMINI_NATIVE,
            fastModel = "gemini-2.5-flash",
            smartModel = "gemini-2.5-flash",
            codeModel = "gemini-2.5-flash",
            strictPrivacySafe = false,
            freeTierNote = "Free AI Studio tier (may log prompts on free tier)",
            consoleUrl = "https://aistudio.google.com/apikey",
            accentHex = 0xFF7EB6FF
        ),
        ProviderSpec(
            id = "openrouter",
            name = "OpenRouter Free",
            tagline = "Auto-pool across free open models",
            baseUrl = "https://openrouter.ai/api/v1",
            protocol = ProviderProtocol.OPENAI_COMPATIBLE,
            fastModel = "openrouter/free",
            smartModel = "openrouter/free",
            codeModel = "openrouter/free",
            strictPrivacySafe = false,
            freeTierNote = "Aggregated :free endpoints with daily caps",
            consoleUrl = "https://openrouter.ai/keys",
            accentHex = 0xFFC59BFF
        ),
        ProviderSpec(
            id = "mistral",
            name = "Mistral AI",
            tagline = "Clean reasoning & coding models",
            baseUrl = "https://api.mistral.ai/v1",
            protocol = ProviderProtocol.OPENAI_COMPATIBLE,
            fastModel = "mistral-small-latest",
            smartModel = "mistral-medium-latest",
            codeModel = "codestral-latest",
            strictPrivacySafe = false,
            freeTierNote = "Experiment free tier (opt-in training policy)",
            consoleUrl = "https://console.mistral.ai/api-keys/",
            accentHex = 0xFFFFD166
        ),
        ProviderSpec(
            id = "sambanova",
            name = "SambaNova",
            tagline = "Fast Llama & DeepSeek inference",
            baseUrl = "https://api.sambanova.ai/v1",
            protocol = ProviderProtocol.OPENAI_COMPATIBLE,
            fastModel = "Meta-Llama-3.1-8B-Instruct",
            smartModel = "Meta-Llama-3.3-70B-Instruct",
            codeModel = "Qwen2.5-Coder-32B-Instruct",
            strictPrivacySafe = true,
            freeTierNote = "Free developer cloud credits & API tier",
            consoleUrl = "https://cloud.sambanova.ai/apis",
            accentHex = 0xFF66E3FF
        )
    )

    private val _providers = MutableStateFlow<List<ProviderSpec>>(emptyList())
    val providers: StateFlow<List<ProviderSpec>> = _providers.asStateFlow()

    init {
        reload()
    }

    fun reload() {
        _providers.value = builtInProviders + appPrefs.loadCustomProviders()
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
        val spec = ProviderSpec(
            id = id,
            name = name.trim(),
            tagline = "Custom OpenAI-Compatible Endpoint",
            baseUrl = cleanUrl,
            protocol = ProviderProtocol.OPENAI_COMPATIBLE,
            fastModel = model.trim(),
            smartModel = model.trim(),
            codeModel = model.trim(),
            strictPrivacySafe = strictPrivacySafe,
            freeTierNote = "User-configured provider",
            consoleUrl = cleanUrl,
            accentHex = 0xFFA6C8FF,
            isCustom = true
        )
        val updatedCustom = appPrefs.loadCustomProviders() + spec
        appPrefs.saveCustomProviders(updatedCustom)
        if (apiKey.isNotBlank()) {
            keyVault.saveApiKey(id, apiKey)
        }
        reload()
        return spec
    }

    fun removeCustomProvider(id: String) {
        val updated = appPrefs.loadCustomProviders().filterNot { it.id == id }
        appPrefs.saveCustomProviders(updated)
        keyVault.saveApiKey(id, "")
        reload()
    }

    fun orderedCandidates(virtualModel: String, strictPrivacy: Boolean): List<ProviderSpec> {
        val all = _providers.value.filter { spec ->
            keyVault.hasApiKey(spec.id) && (!strictPrivacy || spec.strictPrivacySafe)
        }
        val priorityOrder = when (virtualModel.lowercase()) {
            "auto-fast" -> listOf("groq", "cerebras", "sambanova", "gemini", "mistral", "openrouter")
            "auto-code" -> listOf("cerebras", "groq", "mistral", "gemini", "sambanova", "openrouter")
            "auto-smart" -> listOf("gemini", "groq", "openrouter", "cerebras", "mistral", "sambanova")
            else -> listOf("groq", "cerebras", "gemini", "openrouter", "mistral", "sambanova")
        }
        return all.sortedBy { spec ->
            val idx = priorityOrder.indexOf(spec.id)
            if (idx == -1) priorityOrder.size else idx
        }
    }

    fun selectModelFor(spec: ProviderSpec, requestedModel: String): String {
        return when (requestedModel.lowercase()) {
            "auto-fast", "auto", "" -> spec.fastModel
            "auto-smart" -> spec.smartModel
            "auto-code" -> spec.codeModel
            else -> {
                if (requestedModel.contains("/") && spec.id == "openrouter") requestedModel
                else if (spec.isCustom) spec.fastModel
                else spec.smartModel
            }
        }
    }
}
