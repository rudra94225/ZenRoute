package com.zenroute.router.core

import java.util.Locale

data class SkillCommand(
    val name: String,
    val description: String = "",
    val promptTemplate: String
)

data class SkillReferenceDoc(
    val path: String,
    val title: String,
    val content: String
)

data class InstalledSkill(
    val id: String,
    val name: String,
    val description: String = "",
    val sourceUrl: String = "",
    val coreRules: String,
    val commands: List<SkillCommand> = emptyList(),
    val references: List<SkillReferenceDoc> = emptyList(),
    val estimatedTokens: Int = SkillTokenEstimator.estimate(coreRules),
    val isCompacted: Boolean = false,
    val installedAtMs: Long = System.currentTimeMillis(),
    val versionTag: String = ""
)

object SkillTokenEstimator {
    fun estimate(text: String): Int {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return 0
        return ((trimmed.length + 3) / 4).coerceAtLeast(1)
    }

    fun format(tokens: Int): String = when {
        tokens <= 0 -> "0 tok"
        tokens < 1000 -> "~$tokens tok"
        else -> "~${String.format(Locale.US, "%.1fk", tokens / 1000.0)} tok"
    }

    fun slugify(raw: String): String {
        val clean = raw.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .take(48)
        return clean.ifBlank { "skill-${System.currentTimeMillis() % 10000}" }
    }
}

/**
 * Deterministic, byte-identical system prompt composer.
 * - Keeps active skills sorted stably by skill ID so upstream prompt/prefix caches
 *   (e.g. Gemini, DeepSeek-backed endpoints) can reuse the identical system prefix across turns.
 * - Uses Claude-style progressive disclosure: only compact Core Rules are pinned per turn;
 *   plugin slash commands and secondary reference docs are appended at the tail for one turn only.
 */
object SkillPromptComposer {

    fun composeSystemPrompt(
        basePrompt: String,
        activeSkills: List<InstalledSkill>,
        oneTurnCommand: Pair<InstalledSkill, SkillCommand>? = null,
        oneTurnReference: Pair<InstalledSkill, SkillReferenceDoc>? = null
    ): String {
        val sb = StringBuilder()
        sb.append(basePrompt.trim())

        val orderedSkills = activeSkills
            .distinctBy { it.id }
            .sortedBy { it.id }

        if (orderedSkills.isNotEmpty()) {
            sb.append("\n\n=== ACTIVE ZENROUTE SKILLS (APPLY STRICTLY ACROSS ALL TURNS) ===\n")
            orderedSkills.forEach { skill ->
                sb.append("\n--- SKILL: ").append(skill.name).append(" (").append(skill.id).append(") ---\n")
                sb.append(skill.coreRules.trim()).append("\n")
                if (skill.references.isNotEmpty()) {
                    val docNames = skill.references.joinToString(", ") { it.title.ifBlank { it.path } }
                    sb.append("[On-demand reference docs available via /ref ")
                        .append(skill.id)
                        .append(" <doc>: ")
                        .append(docNames)
                        .append("]\n")
                }
            }
        }

        // One-turn command template sits AFTER the static prefix to preserve prefix caching
        if (oneTurnCommand != null) {
            val (skill, cmd) = oneTurnCommand
            if (orderedSkills.none { it.id == skill.id }) {
                sb.append("\n--- ONE-TURN SKILL CONTEXT: ").append(skill.name).append(" ---\n")
                sb.append(skill.coreRules.trim()).append("\n")
            }
            sb.append("\n--- ONE-TURN COMMAND: /").append(cmd.name).append(" ---\n")
            sb.append(cmd.promptTemplate.trim()).append("\n")
        }

        // One-turn reference doc sits at the tail so it never bloats subsequent turns
        if (oneTurnReference != null) {
            val (skill, ref) = oneTurnReference
            sb.append("\n--- ONE-TURN REFERENCE DOC (")
                .append(skill.id)
                .append(": ")
                .append(ref.path)
                .append(") ---\n")
            sb.append(ref.content.trim()).append("\n")
        }

        return sb.toString()
    }
}
