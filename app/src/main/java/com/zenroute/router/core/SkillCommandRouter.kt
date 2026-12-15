package com.zenroute.router.core

data class SlashSuggestion(
    val insertText: String,
    val label: String,
    val detail: String,
    val badge: String
)

sealed class SlashAction {
    data object NotACommand : SlashAction()
    data class LocalNotice(
        val userLine: String,
        val markdown: String,
        val toast: String? = null
    ) : SlashAction()
    data class InstallGitHub(
        val userLine: String,
        val url: String,
        val autoPlug: Boolean
    ) : SlashAction()
    data class InstallAttachedFile(
        val userLine: String,
        val autoPlug: Boolean
    ) : SlashAction()
    data class CompactSkill(
        val userLine: String,
        val skill: InstalledSkill
    ) : SlashAction()
    data class RunPluginCommand(
        val userLine: String,
        val skill: InstalledSkill,
        val command: SkillCommand,
        val userArgs: String
    ) : SlashAction()
    data class RunWithReference(
        val userLine: String,
        val skill: InstalledSkill,
        val refDoc: SkillReferenceDoc,
        val userArgs: String
    ) : SlashAction()
}

/**
 * Zero-token local slash-command engine + inline autocomplete provider.
 * Handles /install, /plug, /unplug, /skills, /info, /compact, /ref, /uninstall, /help,
 * and plugin-specific commands (e.g. /ponytail-review) before any LLM API is touched.
 */
object SkillCommandRouter {

    private val BUILTIN_COMMANDS = listOf(
        Triple("/install ", "Install from GitHub URL", "0 tok"),
        Triple("/plug ", "Plug skill into this chat", "0 tok"),
        Triple("/unplug ", "Detach skill from this chat", "0 tok"),
        Triple("/skills", "List installed & active skills", "0 tok"),
        Triple("/info ", "Inspect rules & commands", "0 tok"),
        Triple("/compact ", "AI-compress skill to save tokens", "AI"),
        Triple("/ref ", "Load a reference doc for 1 turn", "1-turn"),
        Triple("/uninstall ", "Delete skill from private storage", "0 tok"),
        Triple("/help", "Show all slash commands", "0 tok")
    )

    fun isLocalZeroTokenCommand(draft: String): Boolean {
        val trimmed = draft.trim()
        if (!trimmed.startsWith("/")) return false
        val cmd = trimmed.substringBefore(' ').lowercase()
        return cmd in setOf("/install", "/plug", "/unplug", "/skills", "/info", "/uninstall", "/help")
    }

    fun getSuggestions(
        draft: String,
        installedSkills: List<InstalledSkill>,
        activeSkillIds: List<String>
    ): List<SlashSuggestion> {
        if (!draft.startsWith("/") || draft.contains('\n')) return emptyList()
        val activeSet = activeSkillIds.toSet()

        val firstSpace = draft.indexOf(' ')
        if (firstSpace > 0) {
            val cmd = draft.substring(0, firstSpace).lowercase()
            val argPart = draft.substring(firstSpace + 1).trimStart()

            return when (cmd) {
                "/plug" -> {
                    val q = argPart.lowercase()
                    installedSkills
                        .filter { it.id !in activeSet }
                        .filter { q.isEmpty() || it.id.contains(q) || it.name.lowercase().contains(q) }
                        .take(8)
                        .map { s ->
                            SlashSuggestion(
                                insertText = "/plug ${s.id}",
                                label = s.name,
                                detail = "@${s.id} • ${s.description.ifBlank { "Plug into current chat" }}",
                                badge = SkillTokenEstimator.format(s.estimatedTokens)
                            )
                        }
                }
                "/unplug" -> {
                    val q = argPart.lowercase()
                    val active = installedSkills.filter { it.id in activeSet }
                    val out = ArrayList<SlashSuggestion>()
                    if (active.size > 1 && ("all".startsWith(q) || q.isEmpty())) {
                        out.add(
                            SlashSuggestion(
                                insertText = "/unplug all",
                                label = "Unplug all (${active.size})",
                                detail = "Clear all skills from this chat",
                                badge = "0 tok"
                            )
                        )
                    }
                    active
                        .filter { q.isEmpty() || it.id.contains(q) || it.name.lowercase().contains(q) }
                        .forEach { s ->
                            out.add(
                                SlashSuggestion(
                                    insertText = "/unplug ${s.id}",
                                    label = s.name,
                                    detail = "Detach @${s.id} from this chat",
                                    badge = SkillTokenEstimator.format(s.estimatedTokens)
                                )
                            )
                        }
                    out.take(8)
                }
                "/info", "/uninstall", "/compact" -> {
                    val q = argPart.lowercase()
                    installedSkills
                        .filter { q.isEmpty() || it.id.contains(q) || it.name.lowercase().contains(q) }
                        .take(8)
                        .map { s ->
                            SlashSuggestion(
                                insertText = "$cmd ${s.id}",
                                label = s.name,
                                detail = "@${s.id} • ${s.commands.size} cmds",
                                badge = SkillTokenEstimator.format(s.estimatedTokens)
                            )
                        }
                }
                "/ref" -> {
                    val tokens = argPart.split(Regex("\\s+")).filter { it.isNotBlank() }
                    if (tokens.size <= 1 && !argPart.endsWith(" ")) {
                        val q = tokens.firstOrNull().orEmpty().lowercase()
                        installedSkills
                            .filter { it.references.isNotEmpty() }
                            .filter { q.isEmpty() || it.id.contains(q) || it.name.lowercase().contains(q) }
                            .take(8)
                            .map { s ->
                                SlashSuggestion(
                                    insertText = "/ref ${s.id} ",
                                    label = s.name,
                                    detail = "${s.references.size} reference docs",
                                    badge = "1-turn"
                                )
                            }
                    } else {
                        val skill = installedSkills.firstOrNull { it.id.equals(tokens[0], ignoreCase = true) }
                            ?: return emptyList()
                        val docQ = tokens.getOrNull(1).orEmpty().lowercase()
                        skill.references
                            .filter { docQ.isEmpty() || it.title.lowercase().contains(docQ) || it.path.lowercase().contains(docQ) }
                            .take(8)
                            .map { ref ->
                                val slug = ref.path.substringAfterLast('/').substringBeforeLast('.')
                                SlashSuggestion(
                                    insertText = "/ref ${skill.id} $slug ",
                                    label = ref.title,
                                    detail = ref.path,
                                    badge = SkillTokenEstimator.format(SkillTokenEstimator.estimate(ref.content))
                                )
                            }
                    }
                }
                "/install" -> {
                    if (argPart.isEmpty()) {
                        listOf(
                            SlashSuggestion(
                                insertText = "/install https://github.com/DietrichGebert/ponytail --plug",
                                label = "Example: Ponytail",
                                detail = "Install & plug lazy senior dev skill",
                                badge = "GitHub"
                            )
                        )
                    } else emptyList()
                }
                else -> emptyList()
            }
        }

        val q = draft.lowercase()
        val out = ArrayList<SlashSuggestion>()

        val orderedSkills = installedSkills.filter { it.id in activeSet } + installedSkills.filterNot { it.id in activeSet }
        for (skill in orderedSkills) {
            for (cmd in skill.commands) {
                val full = "/${cmd.name}"
                if (full.startsWith(q) || cmd.name.contains(q.removePrefix("/"))) {
                    out.add(
                        SlashSuggestion(
                            insertText = "$full ",
                            label = full,
                            detail = "${skill.name}: ${cmd.description.ifBlank { "Run plugin command" }}",
                            badge = if (skill.id in activeSet) "active" else "plugin"
                        )
                    )
                }
            }
        }

        for ((cmdText, desc, badge) in BUILTIN_COMMANDS) {
            val cleanCmd = cmdText.trim()
            if (cleanCmd.startsWith(q) || cleanCmd.contains(q.removePrefix("/"))) {
                out.add(
                    SlashSuggestion(
                        insertText = cmdText,
                        label = cleanCmd,
                        detail = desc,
                        badge = badge
                    )
                )
            }
        }

        return out.distinctBy { it.label }.take(10)
    }

    fun handle(
        rawInput: String,
        hasAttachedFile: Boolean,
        activeSkillIds: List<String>,
        skillStore: SkillStore,
        onPlugSkill: (InstalledSkill) -> Unit,
        onUnplugSkill: (String) -> Unit,
        onUnplugAll: () -> Unit,
        onUninstallSkill: (InstalledSkill) -> Unit
    ): SlashAction {
        val trimmed = rawInput.trim()
        if (!trimmed.startsWith("/")) return SlashAction.NotACommand

        val cmdToken = trimmed.substringBefore(' ').lowercase()
        val args = trimmed.substringAfter(' ', "").trim()

        return when (cmdToken) {
            "/help" -> SlashAction.LocalNotice(
                userLine = trimmed,
                markdown = buildHelpMarkdown()
            )

            "/skills" -> {
                val all = skillStore.skills.value
                val activeSet = activeSkillIds.toSet()
                val md = if (all.isEmpty()) {
                    "### Local Skills Vault (Private Storage)\n" +
                        "No skills installed yet.\n\n" +
                        "Install any GitHub repo with `/install https://github.com/owner/repo` " +
                        "(add `--plug` to attach immediately), or attach a `.md`/`.zip` file and send `/install`."
                } else {
                    buildString {
                        append("### Local Skills Vault (${all.size} installed)\n")
                        append("_Stored privately in app internal storage — safe from Downloads cleanup._\n\n")
                        all.forEach { s ->
                            val activeTag = if (s.id in activeSet) " **`ACTIVE IN THIS CHAT`**" else ""
                            val tok = SkillTokenEstimator.format(s.estimatedTokens)
                            val cmdInfo = if (s.commands.isNotEmpty()) " • ${s.commands.size} cmds" else ""
                            append("- **${s.name}** (`${s.id}`) — `$tok`$cmdInfo$activeTag\n")
                            if (s.description.isNotBlank()) {
                                append("  ${s.description}\n")
                            }
                        }
                        append("\nUse `/plug <id>`, `/unplug <id|all>`, `/info <id>`, `/compact <id>`, or `/uninstall <id>`.")
                    }
                }
                SlashAction.LocalNotice(userLine = trimmed, markdown = md)
            }

            "/install" -> {
                val tokens = args.split(Regex("\\s+")).filter { it.isNotBlank() }
                val autoPlug = tokens.any { it.equals("--plug", ignoreCase = true) || it.equals("-p", ignoreCase = true) }
                val urlArg = tokens.firstOrNull { !it.startsWith("-") }.orEmpty()

                if (urlArg.isBlank() && hasAttachedFile) {
                    SlashAction.InstallAttachedFile(userLine = trimmed, autoPlug = autoPlug)
                } else if (urlArg.isBlank()) {
                    SlashAction.LocalNotice(
                        userLine = trimmed,
                        markdown = "Provide a GitHub URL or attach a `.md`/`.zip` file first.\n\n" +
                            "**Examples:**\n" +
                            "- `/install https://github.com/DietrichGebert/ponytail`\n" +
                            "- `/install DietrichGebert/ponytail --plug`"
                    )
                } else {
                    SlashAction.InstallGitHub(userLine = trimmed, url = urlArg, autoPlug = autoPlug)
                }
            }

            "/plug" -> {
                if (args.isBlank()) {
                    return SlashAction.LocalNotice(
                        userLine = trimmed,
                        markdown = "Specify which installed skill to plug into this chat, e.g. `/plug ponytail`. Run `/skills` to see installed IDs."
                    )
                }
                val skill = skillStore.findByIdOrName(args)
                    ?: return SlashAction.LocalNotice(
                        userLine = trimmed,
                        markdown = "No installed skill matched **`$args`**. Run `/skills` to check installed names or `/install <github-url>` first."
                    )
                if (skill.id in activeSkillIds) {
                    return SlashAction.LocalNotice(
                        userLine = trimmed,
                        markdown = "**${skill.name}** (`${skill.id}`) is already plugged into this chat.",
                        toast = "${skill.name} already active"
                    )
                }
                onPlugSkill(skill)
                val tok = SkillTokenEstimator.format(skill.estimatedTokens)
                SlashAction.LocalNotice(
                    userLine = trimmed,
                    markdown = "Plugged **${skill.name}** (`${skill.id}`, `$tok`) into **this chat only**.\n\n" +
                        "It will stay active even if you switch models or hit a `429` failover—and new chats stay clean with 0 extra tokens.",
                    toast = "Plugged ${skill.name}"
                )
            }

            "/unplug" -> {
                if (args.isBlank()) {
                    return SlashAction.LocalNotice(
                        userLine = trimmed,
                        markdown = "Usage: `/unplug <skill-id>` or `/unplug all`."
                    )
                }
                if (args.equals("all", ignoreCase = true)) {
                    if (activeSkillIds.isEmpty()) {
                        return SlashAction.LocalNotice(
                            userLine = trimmed,
                            markdown = "This chat has no active skills plugged in."
                        )
                    }
                    onUnplugAll()
                    return SlashAction.LocalNotice(
                        userLine = trimmed,
                        markdown = "Detached all skills from this chat. They remain safely installed in private app storage.",
                        toast = "Unplugged all skills"
                    )
                }
                val skill = skillStore.findByIdOrName(args)
                val targetId = skill?.id ?: SkillTokenEstimator.slugify(args)
                if (targetId !in activeSkillIds) {
                    return SlashAction.LocalNotice(
                        userLine = trimmed,
                        markdown = "**`${skill?.name ?: args}`** is not currently plugged into this chat."
                    )
                }
                onUnplugSkill(targetId)
                SlashAction.LocalNotice(
                    userLine = trimmed,
                    markdown = "Detached **${skill?.name ?: targetId}** from this chat (still installed locally for other chats).",
                    toast = "Unplugged ${skill?.name ?: targetId}"
                )
            }

            "/info" -> {
                if (args.isBlank()) {
                    return SlashAction.LocalNotice(
                        userLine = trimmed,
                        markdown = "Usage: `/info <skill-id>`"
                    )
                }
                val skill = skillStore.findByIdOrName(args)
                    ?: return SlashAction.LocalNotice(
                        userLine = trimmed,
                        markdown = "No installed skill matched **`$args`**."
                    )
                val isActive = skill.id in activeSkillIds
                val md = buildString {
                    append("### ${skill.name} (`${skill.id}`)\n")
                    append("- **Status here:** ${if (isActive) "Plugged in (Active)" else "Not plugged in"}\n")
                    append("- **Token footprint:** `${SkillTokenEstimator.format(skill.estimatedTokens)}`")
                    if (skill.isCompacted) append(" _(compacted)_")
                    append("\n")
                    if (skill.sourceUrl.isNotBlank()) append("- **Source:** ${skill.sourceUrl}\n")
                    if (skill.commands.isNotEmpty()) {
                        append("- **Slash commands (1-turn load):** ")
                        append(skill.commands.joinToString(", ") { "`/${it.name}`" })
                        append("\n")
                    }
                    if (skill.references.isNotEmpty()) {
                        append("- **Reference docs (`/ref ${skill.id} <doc>`):** ")
                        append(skill.references.joinToString(", ") { "`${it.title}`" })
                        append("\n")
                    }
                    append("\n**Core Rules Preview:**\n> ")
                    append(skill.coreRules.take(550).replace("\n", "\n> "))
                    if (skill.coreRules.length > 550) append("...")
                }
                SlashAction.LocalNotice(userLine = trimmed, markdown = md)
            }

            "/uninstall" -> {
                if (args.isBlank()) {
                    return SlashAction.LocalNotice(
                        userLine = trimmed,
                        markdown = "Usage: `/uninstall <skill-id>` — permanently deletes the skill from private internal storage."
                    )
                }
                val skill = skillStore.findByIdOrName(args)
                    ?: return SlashAction.LocalNotice(
                        userLine = trimmed,
                        markdown = "No installed skill matched **`$args`**."
                    )
                onUninstallSkill(skill)
                SlashAction.LocalNotice(
                    userLine = trimmed,
                    markdown = "Uninstalled **${skill.name}** (`${skill.id}`) from private internal storage and detached it from all saved chats.",
                    toast = "Uninstalled ${skill.name}"
                )
            }

            "/compact" -> {
                if (args.isBlank()) {
                    return SlashAction.LocalNotice(
                        userLine = trimmed,
                        markdown = "Usage: `/compact <skill-id>` — uses your active model to compress a bulky skill into a lean, token-saving ruleset."
                    )
                }
                val skill = skillStore.findByIdOrName(args)
                    ?: return SlashAction.LocalNotice(
                        userLine = trimmed,
                        markdown = "No installed skill matched **`$args`**."
                    )
                SlashAction.CompactSkill(userLine = trimmed, skill = skill)
            }

            "/ref" -> {
                val parts = args.split(Regex("\\s+"), limit = 3).filter { it.isNotBlank() }
                if (parts.size < 2) {
                    return SlashAction.LocalNotice(
                        userLine = trimmed,
                        markdown = "Usage: `/ref <skill-id> <doc-name> [your question]` — loads a reference doc for **one turn only** to save tokens."
                    )
                }
                val skill = skillStore.findByIdOrName(parts[0])
                    ?: return SlashAction.LocalNotice(
                        userLine = trimmed,
                        markdown = "No installed skill matched **`${parts[0]}`**."
                    )
                val ref = skillStore.findReferenceDoc(skill, parts[1])
                    ?: return SlashAction.LocalNotice(
                        userLine = trimmed,
                        markdown = "No reference doc matched **`${parts[1]}`** in `${skill.id}`."
                    )
                val question = parts.getOrNull(2).orEmpty().ifBlank {
                    "Apply the reference guide '${ref.title}' to our current task."
                }
                SlashAction.RunWithReference(
                    userLine = trimmed,
                    skill = skill,
                    refDoc = ref,
                    userArgs = question
                )
            }

            else -> {
                val match = skillStore.findCommand(cmdToken, activeSkillIds)
                if (match != null) {
                    SlashAction.RunPluginCommand(
                        userLine = trimmed,
                        skill = match.first,
                        command = match.second,
                        userArgs = args
                    )
                } else {
                    SlashAction.LocalNotice(
                        userLine = trimmed,
                        markdown = "Unknown command **`$cmdToken`**. Type `/help` to see ZenRoute commands or `/skills` to check installed plugins."
                    )
                }
            }
        }
    }

    private fun buildHelpMarkdown(): String = buildString {
        append("### ZenRoute Skill Commands (0 Tokens)\n")
        append("- `/install <github-url>` — Install a plugin/skill privately inside the app (add `--plug` to activate immediately)\n")
        append("- `/install` _(with attached `.md`/`.zip`)_ — Import a local skill file privately\n")
        append("- `/plug <name>` — Plug an installed skill into **this chat only** (survives model switches & 429 failover)\n")
        append("- `/unplug <name | all>` — Detach from this chat without uninstalling\n")
        append("- `/skills` — List all installed skills, token sizes, and active status\n")
        append("- `/info <name>` — Inspect a skill's source, rules preview, commands, and reference docs\n")
        append("- `/compact <name>` — Compress a large skill with AI to cut token usage\n")
        append("- `/ref <skill> <doc> [prompt]` — Load a reference doc for **one turn only**\n")
        append("- `/uninstall <name>` — Permanently delete from private app storage & unplug everywhere\n")
        append("- `/<plugin-cmd> [prompt]` — Run any custom command bundled inside an installed skill")
    }
}
