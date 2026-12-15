package com.zenroute.router.core

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Private internal-storage skill & plugin vault (`filesDir/zenroute_skills_v1/`).
 * - Completely isolated from Downloads/external storage so users cannot accidentally delete skills.
 * - Survives in-place APK updates.
 * - Persists each skill atomically to its own JSON file on a serialized IO dispatcher.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SkillStore(context: Context) {

    private val skillsDir = File(context.filesDir, "zenroute_skills_v1").apply { mkdirs() }
    private val ioDispatcher = Dispatchers.IO.limitedParallelism(1)
    private val ioScope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val lock = Any()

    private val _skills = MutableStateFlow<List<InstalledSkill>>(emptyList())
    val skills: StateFlow<List<InstalledSkill>> = _skills.asStateFlow()

    init {
        ioScope.launch {
            val loaded = loadAllFromDisk()
            synchronized(lock) {
                val existing = _skills.value
                if (existing.isEmpty()) {
                    _skills.value = loaded
                } else {
                    val existingIds = existing.map { it.id }.toSet()
                    _skills.value = (existing + loaded.filterNot { it.id in existingIds })
                        .sortedBy { it.name.lowercase() }
                }
            }
        }
    }

    fun saveSkill(skill: InstalledSkill): InstalledSkill {
        val normalized = skill.copy(
            id = SkillTokenEstimator.slugify(skill.id),
            estimatedTokens = SkillTokenEstimator.estimate(skill.coreRules)
        )
        synchronized(lock) {
            val list = _skills.value.filterNot { it.id == normalized.id }.toMutableList()
            list.add(normalized)
            _skills.value = list.sortedBy { it.name.lowercase() }
        }
        ioScope.launch { writeSkillFile(normalized) }
        return normalized
    }

    fun deleteSkill(skillId: String): Boolean {
        val targetId = SkillTokenEstimator.slugify(skillId)
        val existed: Boolean
        synchronized(lock) {
            val before = _skills.value.size
            _skills.value = _skills.value.filterNot { it.id == targetId || it.id == skillId }
            existed = _skills.value.size < before
        }
        if (existed) {
            ioScope.launch {
                deleteSkillFile(targetId)
                if (skillId != targetId) deleteSkillFile(skillId)
            }
        }
        return existed
    }

    fun updateCoreRules(skillId: String, newRules: String, isCompacted: Boolean = true): InstalledSkill? {
        val existing = findById(skillId) ?: return null
        val updated = existing.copy(
            coreRules = newRules.trim(),
            estimatedTokens = SkillTokenEstimator.estimate(newRules),
            isCompacted = isCompacted
        )
        return saveSkill(updated)
    }

    fun findById(id: String): InstalledSkill? = _skills.value.firstOrNull { it.id == id }

    fun findByIdOrName(query: String): InstalledSkill? {
        val q = query.trim().lowercase().removePrefix("@")
        if (q.isEmpty()) return null
        val all = _skills.value
        all.firstOrNull { it.id.equals(q, ignoreCase = true) }?.let { return it }
        all.firstOrNull { it.name.equals(q, ignoreCase = true) }?.let { return it }
        val slugQ = SkillTokenEstimator.slugify(q)
        all.firstOrNull { it.id == slugQ }?.let { return it }
        val prefixHits = all.filter { it.id.startsWith(q) || it.name.lowercase().startsWith(q) }
        if (prefixHits.size == 1) return prefixHits.first()
        val containsHits = all.filter { it.id.contains(q) || it.name.lowercase().contains(q) }
        if (containsHits.size == 1) return containsHits.first()
        return null
    }

    fun resolveActiveSkills(ids: List<String>): List<InstalledSkill> {
        if (ids.isEmpty()) return emptyList()
        val map = _skills.value.associateBy { it.id }
        return ids.mapNotNull { map[it] }.distinctBy { it.id }
    }

    fun findCommand(
        rawCommandName: String,
        activeSkillIds: List<String>
    ): Pair<InstalledSkill, SkillCommand>? {
        val cmdKey = rawCommandName.trim().removePrefix("/").lowercase()
        if (cmdKey.isEmpty()) return null

        val all = _skills.value
        val activeSet = activeSkillIds.toSet()
        val prioritized = all.filter { it.id in activeSet } + all.filterNot { it.id in activeSet }

        for (skill in prioritized) {
            skill.commands.firstOrNull { it.name.equals(cmdKey, ignoreCase = true) }?.let {
                return skill to it
            }
        }
        return null
    }

    fun findReferenceDoc(skill: InstalledSkill, query: String): SkillReferenceDoc? {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return skill.references.firstOrNull()
        skill.references.firstOrNull {
            it.title.equals(q, ignoreCase = true) ||
                it.path.equals(q, ignoreCase = true) ||
                it.path.substringAfterLast('/').removeSuffix(".md").equals(q, ignoreCase = true)
        }?.let { return it }
        return skill.references.firstOrNull {
            it.title.lowercase().contains(q) || it.path.lowercase().contains(q)
        }
    }

    private fun safeFileName(id: String): String {
        val clean = id.replace(Regex("[^a-zA-Z0-9._\\-]"), "_")
        return "$clean.json"
    }

    private fun writeSkillFile(skill: InstalledSkill) {
        runCatching {
            if (!skillsDir.exists()) skillsDir.mkdirs()
            val name = safeFileName(skill.id)
            val target = File(skillsDir, name)
            val tmp = File(skillsDir, "$name.tmp")
            val json = serializeSkill(skill).toString()
            tmp.writeText(json, Charsets.UTF_8)
            if (!tmp.renameTo(target)) {
                target.writeText(json, Charsets.UTF_8)
                runCatching { tmp.delete() }
            }
        }
    }

    private fun deleteSkillFile(id: String) {
        runCatching {
            val target = File(skillsDir, safeFileName(id))
            if (target.exists()) target.delete()
        }
    }

    private fun loadAllFromDisk(): List<InstalledSkill> {
        val out = ArrayList<InstalledSkill>()
        skillsDir.listFiles()?.forEach { file ->
            if (!file.name.endsWith(".json")) return@forEach
            runCatching {
                out.add(parseSkill(JSONObject(file.readText(Charsets.UTF_8))))
            }
        }
        return out.sortedBy { it.name.lowercase() }
    }

    private fun serializeSkill(s: InstalledSkill): JSONObject {
        val cmdArr = JSONArray()
        s.commands.forEach { c ->
            cmdArr.put(JSONObject().apply {
                put("name", c.name)
                put("description", c.description)
                put("promptTemplate", c.promptTemplate)
            })
        }
        val refArr = JSONArray()
        s.references.forEach { r ->
            refArr.put(JSONObject().apply {
                put("path", r.path)
                put("title", r.title)
                put("content", r.content)
            })
        }
        return JSONObject().apply {
            put("id", s.id)
            put("name", s.name)
            put("description", s.description)
            put("sourceUrl", s.sourceUrl)
            put("coreRules", s.coreRules)
            put("commands", cmdArr)
            put("references", refArr)
            put("estimatedTokens", s.estimatedTokens)
            put("isCompacted", s.isCompacted)
            put("installedAtMs", s.installedAtMs)
            put("versionTag", s.versionTag)
        }
    }

    private fun parseSkill(o: JSONObject): InstalledSkill {
        val cmdArr = o.optJSONArray("commands") ?: JSONArray()
        val cmds = buildList {
            for (i in 0 until cmdArr.length()) {
                val c = cmdArr.getJSONObject(i)
                val name = c.optString("name", "").trim()
                val tpl = c.optString("promptTemplate", "")
                if (name.isNotBlank() && tpl.isNotBlank()) {
                    add(SkillCommand(name = name, description = c.optString("description", ""), promptTemplate = tpl))
                }
            }
        }
        val refArr = o.optJSONArray("references") ?: JSONArray()
        val refs = buildList {
            for (i in 0 until refArr.length()) {
                val r = refArr.getJSONObject(i)
                val content = r.optString("content", "")
                if (content.isNotBlank()) {
                    add(
                        SkillReferenceDoc(
                            path = r.optString("path", "doc_$i.md"),
                            title = r.optString("title", "Reference $i"),
                            content = content
                        )
                    )
                }
            }
        }
        val core = o.optString("coreRules", "")
        return InstalledSkill(
            id = o.getString("id"),
            name = o.optString("name", o.getString("id")),
            description = o.optString("description", ""),
            sourceUrl = o.optString("sourceUrl", ""),
            coreRules = core,
            commands = cmds,
            references = refs,
            estimatedTokens = o.optInt("estimatedTokens", SkillTokenEstimator.estimate(core)),
            isCompacted = o.optBoolean("isCompacted", false),
            installedAtMs = o.optLong("installedAtMs", System.currentTimeMillis()),
            versionTag = o.optString("versionTag", "")
        )
    }
}
