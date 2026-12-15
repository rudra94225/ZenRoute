package com.zenroute.router.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

/**
 * Pure-Kotlin GitHub & local file skill/plugin installer (zero Termux, zero external dependencies).
 * - Fetches SKILL.md, AGENTS.md, CLAUDE.md, .cursorrules, slash commands (in commands/),
 *   and progressive-disclosure references (in references/) directly from GitHub.
 * - Falls back automatically to raw.githubusercontent.com if GitHub REST API is rate-limited.
 * - Auto-compacts noisy README/CLI setup boilerplate so plugins stay lean on tokens.
 */
object SkillInstaller {

    private const val MAX_CORE_CHARS = 24_000
    private const val MAX_COMMAND_CHARS = 8_000
    private const val MAX_REF_CHARS = 14_000
    private const val MAX_COMMANDS = 16
    private const val MAX_REFS = 8

    private val CORE_FILENAMES = listOf(
        "skill.md",
        "agents.md",
        "claude.md",
        ".cursorrules",
        "system.md",
        "rules.md",
        "instructions.md",
        "prompt.md"
    )

    private val NOISY_HEADING_KEYWORDS = listOf(
        "installation", "install", "quick start", "quickstart", "getting started",
        "setup", "prerequisites", "requirements", "cli usage", "contributing",
        "license", "credits", "acknowledgments", "acknowledgements", "changelog",
        "sponsor", "support me", "star history", "badges", "table of contents"
    )

    private data class ParsedGitHubTarget(
        val owner: String,
        val repo: String,
        val branch: String?,
        val subPath: String,
        val isSingleFile: Boolean,
        val directRawUrl: String?
    )

    private data class FrontmatterResult(
        val name: String?,
        val description: String?,
        val body: String
    )

    suspend fun installFromGitHub(rawInput: String): Result<InstalledSkill> = withContext(Dispatchers.IO) {
        runCatching {
            val cleaned = rawInput.trim().trim('"', '\'', '<', '>')
            if (cleaned.isBlank()) error("Enter a GitHub repository URL (e.g. https://github.com/DietrichGebert/ponytail).")

            val target = parseGitHubTarget(cleaned)
                ?: error("Unsupported URL. Use https://github.com/owner/repo, owner/repo, or a direct raw GitHub .md link.")

            val directUrl = target.directRawUrl
            if (target.isSingleFile && !directUrl.isNullOrBlank()) {
                val rawText = httpGetText(directUrl)
                    ?: error("Could not download file from $directUrl")
                return@runCatching buildSingleFileSkill(
                    rawText = rawText,
                    fallbackName = target.subPath.substringAfterLast('/').substringBeforeLast('.').ifBlank { target.repo },
                    sourceUrl = cleaned,
                    versionTag = target.branch ?: "raw"
                )
            }

            // 1. Resolve default branch & repo description (gracefully handles GitHub API rate limits)
            val repoMeta = fetchRepoMetadata(target.owner, target.repo)
            val branchCandidates = buildList<String> {
                target.branch?.takeIf { it.isNotBlank() }?.let { add(it) }
                repoMeta?.first?.takeIf { it.isNotBlank() }?.let { if (it !in this) add(it) }
                if ("main" !in this) add("main")
                if ("master" !in this) add("master")
            }

            var resolvedBranch = branchCandidates.first()
            var treePaths: List<String> = emptyList()
            for (br in branchCandidates) {
                val paths = fetchRepoTree(target.owner, target.repo, br)
                if (paths != null && paths.isNotEmpty()) {
                    resolvedBranch = br
                    treePaths = paths
                    break
                }
            }

            val prefix = target.subPath.trim('/').let { if (it.isEmpty()) "" else "$it/" }
            val scopedPaths = if (prefix.isEmpty()) treePaths else treePaths.filter { it.startsWith(prefix, ignoreCase = true) }

            val coreContents = LinkedHashMap<String, String>()
            val commands = ArrayList<SkillCommand>()
            val references = ArrayList<SkillReferenceDoc>()

            if (scopedPaths.isNotEmpty()) {
                val coreCandidates = pickCorePaths(scopedPaths, prefix)
                for (path in coreCandidates.take(3)) {
                    val txt = fetchRawGitHubFile(target.owner, target.repo, resolvedBranch, path)
                    if (!txt.isNullOrBlank()) {
                        coreContents[path] = txt
                    }
                }

                val cmdPaths = pickCommandPaths(scopedPaths, prefix)
                for (path in cmdPaths.take(MAX_COMMANDS)) {
                    val txt = fetchRawGitHubFile(target.owner, target.repo, resolvedBranch, path) ?: continue
                    parseCommandFile(path, txt)?.let { commands.add(it) }
                }

                val refPaths = pickReferencePaths(scopedPaths, prefix, coreCandidates.toSet(), cmdPaths.toSet())
                for (path in refPaths.take(MAX_REFS)) {
                    val txt = fetchRawGitHubFile(target.owner, target.repo, resolvedBranch, path) ?: continue
                    val fm = extractFrontmatter(txt)
                    val compactRef = compactMarkdownRules(fm.body, MAX_REF_CHARS)
                    if (compactRef.isNotBlank()) {
                        val title = fm.name?.takeIf { it.isNotBlank() }
                            ?: path.substringAfterLast('/').substringBeforeLast('.')
                        references.add(SkillReferenceDoc(path = path, title = title, content = compactRef))
                    }
                }
            } else {
                // Direct raw fallback when GitHub API tree listing is rate-limited
                val fallbackProbes = listOf(
                    "SKILL.md", "AGENTS.md", "CLAUDE.md", ".claude/CLAUDE.md",
                    ".cursorrules", "RULES.md", "SYSTEM.md", "README.md"
                )
                for (br in branchCandidates) {
                    for (file in fallbackProbes) {
                        val probePath = prefix + file
                        val txt = fetchRawGitHubFile(target.owner, target.repo, br, probePath)
                        if (!txt.isNullOrBlank()) {
                            resolvedBranch = br
                            coreContents[probePath] = txt
                            if (!file.equals("README.md", ignoreCase = true)) break
                        }
                    }
                    if (coreContents.isNotEmpty()) break
                }
            }

            if (coreContents.isEmpty() && commands.isEmpty()) {
                error("No SKILL.md, AGENTS.md, CLAUDE.md, or Markdown rules found in ${target.owner}/${target.repo}.")
            }

            var detectedName: String? = null
            var detectedDesc: String? = null
            val mergedCore = StringBuilder()

            coreContents.forEach { (path, rawText) ->
                val fm = extractFrontmatter(rawText)
                if (detectedName.isNullOrBlank() && !fm.name.isNullOrBlank()) detectedName = fm.name
                if (detectedDesc.isNullOrBlank() && !fm.description.isNullOrBlank()) detectedDesc = fm.description
                val cleanedBody = compactMarkdownRules(fm.body, MAX_CORE_CHARS)
                if (cleanedBody.isNotBlank()) {
                    if (mergedCore.isNotEmpty()) mergedCore.append("\n\n")
                    if (coreContents.size > 1) {
                        mergedCore.append("### Source: ").append(path.substringAfterLast('/')).append("\n")
                    }
                    mergedCore.append(cleanedBody)
                }
            }

            val finalCore = trimCoreWithNotice(
                mergedCore.toString().ifBlank {
                    "Apply the bundled commands and guidelines from ${target.repo}."
                }
            )

            val subSlug = target.subPath.trim('/').substringAfterLast('/').takeIf { it.isNotBlank() }
            val displayName = detectedName?.trim()?.takeIf { it.isNotBlank() }
                ?: (subSlug ?: target.repo)
            val skillId = SkillTokenEstimator.slugify(subSlug ?: target.repo)
            val desc = detectedDesc?.trim()?.takeIf { it.isNotBlank() }
                ?: repoMeta?.second?.trim()?.takeIf { it.isNotBlank() }
                ?: "Installed from ${target.owner}/${target.repo}"

            InstalledSkill(
                id = skillId,
                name = displayName,
                description = desc.take(160),
                sourceUrl = "https://github.com/${target.owner}/${target.repo}" +
                    if (target.subPath.isNotBlank()) "/tree/$resolvedBranch/${target.subPath}" else "",
                coreRules = finalCore,
                commands = commands.distinctBy { it.name },
                references = references,
                estimatedTokens = SkillTokenEstimator.estimate(finalCore),
                isCompacted = true,
                installedAtMs = System.currentTimeMillis(),
                versionTag = resolvedBranch
            )
        }
    }

    fun installFromLocalFile(displayName: String, rawTextContent: String): Result<InstalledSkill> = runCatching {
        val text = rawTextContent.trim()
        if (text.isBlank()) error("Selected file has no readable text or Markdown content.")

        val zipSectionRegex = Regex("={20,}\\nFILE:\\s*([^\\n]+)\\n={20,}\\n")
        val matches = zipSectionRegex.findAll(text).toList()

        if (matches.isNotEmpty()) {
            val fileMap = LinkedHashMap<String, String>()
            for (i in matches.indices) {
                val path = matches[i].groupValues[1].trim()
                val start = matches[i].range.last + 1
                val end = if (i + 1 < matches.size) matches[i + 1].range.first else text.length
                val body = text.substring(start, end).trim()
                if (body.isNotBlank()) fileMap[path] = body
            }

            val allPaths = fileMap.keys.toList()
            val corePaths = pickCorePaths(allPaths, "")
            val cmdPaths = pickCommandPaths(allPaths, "")
            val refPaths = pickReferencePaths(allPaths, "", corePaths.toSet(), cmdPaths.toSet())

            var detectedName: String? = null
            var detectedDesc: String? = null
            val mergedCore = StringBuilder()

            val chosenCore = if (corePaths.isNotEmpty()) corePaths.take(3) else allPaths.take(2)
            for (p in chosenCore) {
                val fm = extractFrontmatter(fileMap[p].orEmpty())
                if (detectedName.isNullOrBlank() && !fm.name.isNullOrBlank()) detectedName = fm.name
                if (detectedDesc.isNullOrBlank() && !fm.description.isNullOrBlank()) detectedDesc = fm.description
                val body = compactMarkdownRules(fm.body, MAX_CORE_CHARS)
                if (body.isNotBlank()) {
                    if (mergedCore.isNotEmpty()) mergedCore.append("\n\n")
                    mergedCore.append(body)
                }
            }

            val commands = cmdPaths.take(MAX_COMMANDS).mapNotNull { p ->
                parseCommandFile(p, fileMap[p].orEmpty())
            }.distinctBy { it.name }

            val refs = refPaths.take(MAX_REFS).mapNotNull { p ->
                val fm = extractFrontmatter(fileMap[p].orEmpty())
                val body = compactMarkdownRules(fm.body, MAX_REF_CHARS)
                if (body.isNotBlank()) {
                    SkillReferenceDoc(
                        path = p,
                        title = fm.name?.takeIf { it.isNotBlank() } ?: p.substringAfterLast('/').substringBeforeLast('.'),
                        content = body
                    )
                } else null
            }

            val baseTitle = displayName.substringBeforeLast('.').ifBlank { "local-skill" }
            val name = detectedName ?: baseTitle
            val finalCore = trimCoreWithNotice(mergedCore.toString())
            if (finalCore.isBlank()) error("Archive did not contain readable Markdown/text rules.")

            return@runCatching InstalledSkill(
                id = SkillTokenEstimator.slugify(name),
                name = name,
                description = (detectedDesc ?: "Imported locally from $displayName").take(160),
                sourceUrl = "local:$displayName",
                coreRules = finalCore,
                commands = commands,
                references = refs,
                estimatedTokens = SkillTokenEstimator.estimate(finalCore),
                isCompacted = true,
                installedAtMs = System.currentTimeMillis(),
                versionTag = "local"
            )
        }

        val unwrapped = unwrapAttachedFileFence(text)
        buildSingleFileSkill(
            rawText = unwrapped,
            fallbackName = displayName.substringBeforeLast('.').ifBlank { "local-skill" },
            sourceUrl = "local:$displayName",
            versionTag = "local"
        )
    }

    fun installFromInlineRules(
        name: String,
        description: String,
        rules: String,
        source: String = "ai-created"
    ): InstalledSkill {
        val cleanName = name.trim().ifBlank { "custom-skill" }
        val compacted = trimCoreWithNotice(compactMarkdownRules(rules, MAX_CORE_CHARS))
        return InstalledSkill(
            id = SkillTokenEstimator.slugify(cleanName),
            name = cleanName,
            description = description.trim().ifBlank { "Custom ZenRoute skill" }.take(160),
            sourceUrl = source,
            coreRules = compacted,
            commands = emptyList(),
            references = emptyList(),
            estimatedTokens = SkillTokenEstimator.estimate(compacted),
            isCompacted = true,
            installedAtMs = System.currentTimeMillis(),
            versionTag = "custom"
        )
    }

    private fun buildSingleFileSkill(
        rawText: String,
        fallbackName: String,
        sourceUrl: String,
        versionTag: String
    ): InstalledSkill {
        val fm = extractFrontmatter(rawText)
        val cleanName = fm.name?.trim()?.takeIf { it.isNotBlank() } ?: fallbackName
        val compacted = trimCoreWithNotice(compactMarkdownRules(fm.body, MAX_CORE_CHARS))
        if (compacted.isBlank()) error("No usable rules text found in $fallbackName.")
        return InstalledSkill(
            id = SkillTokenEstimator.slugify(cleanName),
            name = cleanName,
            description = (fm.description?.trim()?.takeIf { it.isNotBlank() } ?: "Installed from $sourceUrl").take(160),
            sourceUrl = sourceUrl,
            coreRules = compacted,
            commands = emptyList(),
            references = emptyList(),
            estimatedTokens = SkillTokenEstimator.estimate(compacted),
            isCompacted = true,
            installedAtMs = System.currentTimeMillis(),
            versionTag = versionTag
        )
    }

    private fun unwrapAttachedFileFence(text: String): String {
        val match = Regex("^\\[Attached file:[^\\n]+]\\n```[^\\n]*\\n([\\s\\S]*?)\\n```\\s*$").matchEntire(text)
        return match?.groupValues?.get(1)?.trim() ?: text
    }

    private fun parseGitHubTarget(raw: String): ParsedGitHubTarget? {
        val cleaned = raw.trim().removeSuffix(".git").trimEnd('/')

        val rawRegex = Regex("^https?://raw\\.githubusercontent\\.com/([^/]+)/([^/]+)/([^/]+)/(.+)$", RegexOption.IGNORE_CASE)
        rawRegex.matchEntire(cleaned)?.let { m ->
            return ParsedGitHubTarget(
                owner = m.groupValues[1],
                repo = m.groupValues[2],
                branch = m.groupValues[3],
                subPath = m.groupValues[4],
                isSingleFile = true,
                directRawUrl = cleaned
            )
        }

        val ghRegex = Regex(
            "^https?://(?:www\\.)?github\\.com/([^/]+)/([^/?#]+)(?:/(blob|tree)/([^/]+)(?:/([^?#]*))?)?.*$",
            RegexOption.IGNORE_CASE
        )
        ghRegex.matchEntire(cleaned)?.let { m ->
            val owner = m.groupValues[1]
            val repo = m.groupValues[2]
            val mode = m.groupValues[3].lowercase(Locale.US)
            val branch = m.groupValues[4].takeIf { it.isNotBlank() }
            val sub = m.groupValues[5].trim('/')
            val isBlob = mode == "blob" && branch != null && sub.isNotBlank()
            val directRaw = if (isBlob && branch != null) buildRawUrl(owner, repo, branch, sub) else null
            return ParsedGitHubTarget(
                owner = owner,
                repo = repo,
                branch = branch,
                subPath = sub,
                isSingleFile = isBlob,
                directRawUrl = directRaw
            )
        }

        val shortRegex = Regex("^([A-Za-z0-9_.-]+)/([A-Za-z0-9_.-]+)$")
        shortRegex.matchEntire(cleaned)?.let { m ->
            return ParsedGitHubTarget(
                owner = m.groupValues[1],
                repo = m.groupValues[2],
                branch = null,
                subPath = "",
                isSingleFile = false,
                directRawUrl = null
            )
        }

        return null
    }

    private fun pickCorePaths(paths: List<String>, prefix: String): List<String> {
        fun rel(p: String): String = if (prefix.isEmpty()) p else p.removePrefix(prefix)

        val prioritized = ArrayList<Pair<Int, String>>()
        for (p in paths) {
            val r = rel(p)
            val low = r.lowercase(Locale.US)
            val file = low.substringAfterLast('/')
            val depth = r.count { it == '/' }

            if (low.contains("/commands/") || low.startsWith("commands/")) continue

            val score = when {
                file == "skill.md" && depth == 0 -> 0
                file == "agents.md" && depth == 0 -> 1
                file == "claude.md" && depth == 0 -> 2
                low == ".claude/claude.md" -> 3
                file == ".cursorrules" && depth == 0 -> 4
                file == "system.md" || file == "rules.md" -> 5 + depth
                file == "skill.md" -> 6 + depth
                file == "agents.md" || file == "claude.md" -> 7 + depth
                file in CORE_FILENAMES -> 10 + depth
                else -> -1
            }
            if (score >= 0) prioritized.add(score to p)
        }

        if (prioritized.isNotEmpty()) {
            return prioritized.sortedWith(compareBy<Pair<Int, String>>({ it.first }, { it.second.length })).map { it.second }
        }

        val readme = paths.firstOrNull { rel(it).equals("README.md", ignoreCase = true) }
        if (readme != null) return listOf(readme)
        return paths.filter { it.lowercase(Locale.US).endsWith(".md") }
            .sortedBy { it.count { c -> c == '/' } }
            .take(1)
    }

    private fun pickCommandPaths(paths: List<String>, prefix: String): List<String> {
        fun rel(p: String): String = if (prefix.isEmpty()) p else p.removePrefix(prefix)
        return paths.filter { p ->
            val low = rel(p).lowercase(Locale.US)
            val isMd = low.endsWith(".md") || low.endsWith(".txt")
            val isCmdDir = low.startsWith("commands/") ||
                low.contains("/commands/") ||
                low.startsWith(".claude/commands/") ||
                low.startsWith("prompts/commands/")
            isMd && isCmdDir && !low.endsWith("readme.md")
        }.sorted()
    }

    private fun pickReferencePaths(
        paths: List<String>,
        prefix: String,
        coreSet: Set<String>,
        cmdSet: Set<String>
    ): List<String> {
        fun rel(p: String): String = if (prefix.isEmpty()) p else p.removePrefix(prefix)
        return paths.filter { p ->
            if (p in coreSet || p in cmdSet) return@filter false
            val low = rel(p).lowercase(Locale.US)
            if (!low.endsWith(".md")) return@filter false
            if (low.endsWith("readme.md") || low.endsWith("changelog.md") || low.endsWith("license.md")) return@filter false
            low.startsWith("references/") ||
                low.contains("/references/") ||
                low.startsWith("docs/") ||
                low.contains("/docs/") ||
                low.startsWith("rules/") ||
                low.contains("/rules/")
        }.sorted()
    }

    private fun parseCommandFile(path: String, rawText: String): SkillCommand? {
        val fm = extractFrontmatter(rawText)
        val body = compactMarkdownRules(fm.body, MAX_COMMAND_CHARS)
        if (body.isBlank()) return null
        val fileSlug = path.substringAfterLast('/').substringBeforeLast('.')
        val cmdName = SkillTokenEstimator.slugify(fm.name?.takeIf { it.isNotBlank() } ?: fileSlug)
        val desc = fm.description?.takeIf { it.isNotBlank() }
            ?: body.lineSequence().firstOrNull { it.isNotBlank() && !it.startsWith("#") }?.take(96).orEmpty()
        return SkillCommand(
            name = cmdName,
            description = desc.take(100),
            promptTemplate = body
        )
    }

    private fun extractFrontmatter(raw: String): FrontmatterResult {
        val text = raw.replace("\r\n", "\n")
        if (!text.startsWith("---\n")) return FrontmatterResult(null, null, text)
        val endIdx = text.indexOf("\n---", startIndex = 4)
        if (endIdx < 0) return FrontmatterResult(null, null, text)
        val yaml = text.substring(4, endIdx)
        val body = text.substring(endIdx + 4).trimStart('\n', '\r')

        var name: String? = null
        var desc: String? = null
        yaml.lines().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.startsWith("name:", ignoreCase = true) && name == null) {
                name = trimmed.substringAfter(':').trim().trim('"', '\'')
            } else if (trimmed.startsWith("description:", ignoreCase = true) && desc == null) {
                desc = trimmed.substringAfter(':').trim().trim('"', '\'')
            }
        }
        return FrontmatterResult(name, desc, body)
    }

    /**
     * Strips badge images, HTML alignment wrappers, and desktop CLI setup sections
     * to keep token footprint tight while preserving all actionable engineering/design rules.
     */
    fun compactMarkdownRules(raw: String, maxChars: Int = MAX_CORE_CHARS): String {
        val lines = raw.replace("\r\n", "\n").lines()
        val out = StringBuilder()
        var skippingSectionLevel = 0
        var inCodeBlock = false

        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.startsWith("```")) {
                inCodeBlock = !inCodeBlock
                if (skippingSectionLevel == 0) out.append(line).append('\n')
                continue
            }

            if (!inCodeBlock) {
                val headingMatch = Regex("^(#{1,6})\\s+(.+)$").matchEntire(trimmed)
                if (headingMatch != null) {
                    val level = headingMatch.groupValues[1].length
                    val titleLow = headingMatch.groupValues[2].lowercase(Locale.US)
                    if (skippingSectionLevel > 0 && level <= skippingSectionLevel) {
                        skippingSectionLevel = 0
                    }
                    if (skippingSectionLevel == 0 && level >= 2 && NOISY_HEADING_KEYWORDS.any { titleLow.contains(it) }) {
                        skippingSectionLevel = level
                        continue
                    }
                }

                if (skippingSectionLevel > 0) continue

                if (trimmed.startsWith("[![") ||
                    trimmed.contains("img.shields.io") ||
                    trimmed.startsWith("<div") ||
                    trimmed.startsWith("</div") ||
                    trimmed.startsWith("<img ") ||
                    trimmed.startsWith("<p align=") ||
                    trimmed.startsWith("</p>")
                ) {
                    continue
                }
            } else if (skippingSectionLevel > 0) {
                continue
            }

            out.append(line.trimEnd()).append('\n')
        }

        val collapsed = out.toString()
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()

        return if (collapsed.length <= maxChars) collapsed else collapsed.take(maxChars).trimEnd()
    }

    private fun trimCoreWithNotice(text: String): String {
        if (text.length <= MAX_CORE_CHARS) return text.trim()
        return text.take(MAX_CORE_CHARS - 80).trimEnd() +
            "\n\n[Truncated for token budget - run /compact <skill> to distill cleanly]"
    }

    private fun fetchRepoMetadata(owner: String, repo: String): Pair<String, String>? {
        val raw = httpGetText("https://api.github.com/repos/$owner/$repo", githubApi = true) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            val branch = obj.optString("default_branch", "main").ifBlank { "main" }
            val desc = obj.optString("description", "")
            branch to desc
        }.getOrNull()
    }

    private fun fetchRepoTree(owner: String, repo: String, branch: String): List<String>? {
        val encBranch = URLEncoder.encode(branch, "UTF-8")
        val raw = httpGetText(
            "https://api.github.com/repos/$owner/$repo/git/trees/$encBranch?recursive=1",
            githubApi = true
        ) ?: return null
        return runCatching {
            val arr = JSONObject(raw).optJSONArray("tree") ?: return@runCatching null
            buildList<String> {
                for (i in 0 until arr.length()) {
                    val item = arr.getJSONObject(i)
                    if (item.optString("type") == "blob") {
                        val path = item.optString("path", "")
                        if (path.isNotBlank()) add(path)
                    }
                }
            }
        }.getOrNull()
    }

    private fun fetchRawGitHubFile(owner: String, repo: String, branch: String, path: String): String? {
        return httpGetText(buildRawUrl(owner, repo, branch, path), githubApi = false)
    }

    private fun buildRawUrl(owner: String, repo: String, branch: String, path: String): String {
        val encodedPath = path.split('/').joinToString("/") { seg ->
            URLEncoder.encode(seg, "UTF-8").replace("+", "%20")
        }
        return "https://raw.githubusercontent.com/$owner/$repo/$branch/$encodedPath"
    }

    private fun httpGetText(urlStr: String, githubApi: Boolean = false): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 12_000
                readTimeout = 20_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "ZenRoute-Android-SkillInstaller")
                if (githubApi) {
                    setRequestProperty("Accept", "application/vnd.github+json")
                }
            }
            if (conn.responseCode !in 200..299) return null
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }
}
