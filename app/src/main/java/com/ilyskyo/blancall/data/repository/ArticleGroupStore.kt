// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.data.repository

import android.util.Log
import com.ilyskyo.blancall.algorithm.ColorOps
import com.ilyskyo.blancall.data.model.ArticleGroup
import com.ilyskyo.blancall.data.model.ArticleGroupData
import com.ilyskyo.blancall.util.AtomicFiles
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * 文章组存储（filesDir/article_groups.json）。
 *
 * 数据模型：
 * ```
 * {"version":1,
 *  "groups":[{"id":1,"name":"一轮复习","color":"#A8C7B8","createdAt":...,"sortOrder":0,
 *             "sourceName":"...","sourcePages":120,"parserVersion":1}],
 *  "links":{"12":1,"13":1}}
 * ```
 *
 * 语义：
 * - 一篇文章最多属于一个组（links 是 articleId -> groupId，不是多对多）；
 * - groupId=0 / 不在 links 中 = 未分组；
 * - 删除组只删组和 links，不删文章；
 * - 删除文章时由调用方清理 link。
 *
 * 可靠性与并发语义对齐 TagStore：单例 + synchronized(lock) + 主文件损坏回读 .bak +
 * loadFailed 写保护 + AtomicFiles 原子写 + 每次读取都从磁盘重读。
 */
class ArticleGroupStore private constructor(private val file: File) {

    private val lock = Any()
    private var loadFailed = false

    private val _data = MutableStateFlow(ArticleGroupData())
    val data: StateFlow<ArticleGroupData> = _data.asStateFlow()

    companion object {
        private const val CURRENT_VERSION = 1
        private const val FALLBACK_COLOR = 0xA8C7B8
        private const val MAX_NAME_LENGTH = 80

        @Volatile
        private var instance: ArticleGroupStore? = null

        fun getInstance(filesDir: File): ArticleGroupStore =
            instance ?: synchronized(this) {
                instance ?: ArticleGroupStore(File(filesDir, "article_groups.json")).also { instance = it }
            }

        internal fun createForTest(file: File): ArticleGroupStore = ArticleGroupStore(file)
    }

    /** 读取根节点；主文件损坏先保留现场，再回读 .bak。 */
    private fun readRoot(): JSONObject {
        if (file.exists()) {
            try {
                loadFailed = false
                return migrate(JSONObject(file.readText()))
            } catch (_: Exception) {
                loadFailed = true
                preserveCorruptFile()
            }
        }
        val bak = File(file.parentFile, file.name + ".bak")
        if (bak.exists()) {
            try {
                loadFailed = false
                return migrate(JSONObject(bak.readText()))
            } catch (_: Exception) {
                // 主文件与备份都不可读：保持写保护
            }
        }
        return JSONObject()
    }

    private fun preserveCorruptFile() {
        try {
            val dst = File(file.parentFile, file.name + ".corrupt-" + System.currentTimeMillis())
            if (!file.renameTo(dst)) file.copyTo(dst, overwrite = true)
        } catch (_: Exception) { /* 保留失败不影响主流程 */ }
    }

    private fun migrate(root: JSONObject): JSONObject {
        val v = root.optInt("version", 1)
        if (StoreVersion.isFromNewerApp(v, CURRENT_VERSION, "ArticleGroupStore")) {
            loadFailed = true
            return root
        }
        if (v < CURRENT_VERSION) root.put("version", CURRENT_VERSION)
        return root
    }

    private fun parse(root: JSONObject): ArticleGroupData {
        val groupsArr = root.optJSONArray("groups") ?: JSONArray()
        val groups = mutableListOf<ArticleGroup>()
        val seenIds = mutableSetOf<Long>()
        val seenNames = mutableSetOf<String>()
        for (i in 0 until groupsArr.length()) {
            val o = groupsArr.optJSONObject(i) ?: continue
            val id = o.optLong("id", 0L)
            if (id <= 0L || !seenIds.add(id)) continue
            val name = o.optString("name", "").trim()
            if (name.isEmpty() || !seenNames.add(name.lowercase())) continue
            groups += ArticleGroup(
                id = id,
                name = name,
                color = ColorOps.parseHex(o.optString("color", "")) ?: FALLBACK_COLOR,
                createdAt = o.optLong("createdAt", 0L),
                sortOrder = o.optInt("sortOrder", 0),
                sourceName = o.optString("sourceName", ""),
                sourcePages = o.optInt("sourcePages", 0),
                parserVersion = o.optInt("parserVersion", 0),
                expectedAnswers = o.optInt("expectedAnswers", 0),
                matchedAnswers = o.optInt("matchedAnswers", 0),
                blankCount = o.optInt("blankCount", 0),
                answerPages = parseAnswerPages(o.optJSONObject("answerPages")),
            )
        }
        val validIds = groups.mapTo(HashSet()) { it.id }
        val links = mutableMapOf<Long, Long>()
        root.optJSONObject("links")?.let { linksObj ->
            val keys = linksObj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val articleId = key.toLongOrNull() ?: continue
                val groupId = linksObj.optLong(key, 0L)
                if (articleId > 0L && groupId in validIds) links[articleId] = groupId
            }
        }
        return ArticleGroupData(groups = groups, links = links)
    }

    private fun parseAnswerPages(obj: JSONObject?): Map<Int, Int> {
        if (obj == null) return emptyMap()
        val out = LinkedHashMap<Int, Int>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val page = key.toIntOrNull() ?: continue
            if (page > 0) out[page] = obj.optInt(key, 0).coerceAtLeast(0)
        }
        return out
    }

    private fun readDataLocked(): ArticleGroupData {
        val parsed = parse(readRoot())
        _data.value = parsed
        return parsed
    }

    private fun writeLocked(d: ArticleGroupData) {
        if (loadFailed) {
            Log.e("ArticleGroupStore", "group store read failed; write blocked to avoid overwriting groups: ${file.absolutePath}")
            return
        }
        try {
            val root = JSONObject().put("version", CURRENT_VERSION)
            root.put("groups", JSONArray().apply {
                d.groups.forEach { g ->
                    put(
                        JSONObject()
                            .put("id", g.id)
                            .put("name", g.name)
                            .put("color", ColorOps.toHex(g.color))
                            .put("createdAt", g.createdAt)
                            .put("sortOrder", g.sortOrder)
                            .put("sourceName", g.sourceName)
                            .put("sourcePages", g.sourcePages)
                            .put("parserVersion", g.parserVersion)
                            .put("expectedAnswers", g.expectedAnswers)
                            .put("matchedAnswers", g.matchedAnswers)
                            .put("blankCount", g.blankCount)
                            .put("answerPages", JSONObject().apply {
                                g.answerPages.keys.sorted().forEach { page ->
                                    put(page.toString(), g.answerPages[page] ?: 0)
                                }
                            })
                    )
                }
            })
            val linksObj = JSONObject()
            d.links.keys.sorted().forEach { articleId ->
                val groupId = d.links[articleId] ?: return@forEach
                if (groupId > 0L) linksObj.put(articleId.toString(), groupId)
            }
            root.put("links", linksObj)
            AtomicFiles.writeTextAtomic(file, root.toString())
        } catch (e: Exception) {
            Log.e("ArticleGroupStore", "write failed", e)
        }
    }

    private inline fun <T> mutate(block: (ArticleGroupData, Long) -> Pair<ArticleGroupData, T>): T =
        synchronized(lock) {
            val current = readDataLocked()
            val (newData, result) = block(current, (current.groups.maxOfOrNull { it.id } ?: 0L) + 1L)
            writeLocked(newData)
            _data.value = newData
            result
        }

    /** 刷新并返回当前快照；UI 首帧调用一次完成 priming。 */
    fun snapshot(): ArticleGroupData = synchronized(lock) { readDataLocked() }

    fun create(
        name: String,
        color: Int,
        sourceName: String = "",
        sourcePages: Int = 0,
        parserVersion: Int = 0,
        expectedAnswers: Int = 0,
        matchedAnswers: Int = 0,
        blankCount: Int = 0,
        answerPages: Map<Int, Int> = emptyMap(),
    ): ArticleGroup? = mutate { d, nextId ->
        val trimmed = name.trim()
        val invalid = trimmed.isEmpty() ||
            trimmed.length > MAX_NAME_LENGTH ||
            d.groups.any { it.name.equals(trimmed, ignoreCase = true) }
        if (invalid) {
            d to null
        } else {
            val group = ArticleGroup(
                id = nextId,
                name = trimmed,
                color = color and 0xFFFFFF,
                createdAt = System.currentTimeMillis(),
                sortOrder = d.groups.size,
                sourceName = sourceName.trim(),
                sourcePages = sourcePages.coerceAtLeast(0),
                parserVersion = parserVersion,
                expectedAnswers = expectedAnswers.coerceAtLeast(0),
                matchedAnswers = matchedAnswers.coerceAtLeast(0),
                blankCount = blankCount.coerceAtLeast(0),
                answerPages = answerPages,
            )
            d.copy(groups = d.groups + group) to group
        }
    }

    fun rename(id: Long, name: String): Boolean = mutate { d, _ ->
        val trimmed = name.trim()
        val target = d.groups.firstOrNull { it.id == id }
        val invalid = trimmed.isEmpty() ||
            trimmed.length > MAX_NAME_LENGTH ||
            d.groups.any { it.id != id && it.name.equals(trimmed, ignoreCase = true) }
        if (target == null || invalid) {
            d to false
        } else {
            d.copy(groups = d.groups.map { if (it.id == id) it.copy(name = trimmed) else it }) to true
        }
    }

    fun setColor(id: Long, color: Int): Boolean = mutate { d, _ ->
        val exists = d.groups.any { it.id == id }
        if (!exists) {
            d to false
        } else {
            d.copy(groups = d.groups.map { if (it.id == id) it.copy(color = color and 0xFFFFFF) else it }) to true
        }
    }

    /** 删除组：只删组与 links，不删文章。 */
    fun delete(id: Long): Boolean = mutate { d, _ ->
        val exists = d.groups.any { it.id == id }
        if (!exists) {
            d to false
        } else {
            d.copy(
                groups = d.groups.filterNot { it.id == id },
                links = d.links.filterValues { it != id },
            ) to true
        }
    }

    /** 设置单篇文章的组；groupId<=0 表示移出分组。 */
    fun setArticleGroup(articleId: Long, groupId: Long): Boolean = mutate { d, _ ->
        if (articleId <= 0L) return@mutate d to false
        if (groupId <= 0L) {
            d.copy(links = d.links - articleId) to true
        } else if (d.groups.none { it.id == groupId }) {
            d to false
        } else {
            d.copy(links = d.links + (articleId to groupId)) to true
        }
    }

    /** 批量设置文章组；groupId<=0 表示全部移出分组。 */
    fun setArticleGroups(articleIds: Collection<Long>, groupId: Long): Boolean = mutate { d, _ ->
        val ids = articleIds.filter { it > 0L }.toSet()
        if (ids.isEmpty()) return@mutate d to false
        if (groupId > 0L && d.groups.none { it.id == groupId }) return@mutate d to false
        val links = d.links.toMutableMap()
        ids.forEach { articleId ->
            if (groupId > 0L) links[articleId] = groupId else links.remove(articleId)
        }
        d.copy(links = links) to true
    }

    fun removeArticle(articleId: Long) = mutate { d, _ ->
        if (articleId <= 0L || articleId !in d.links) d to Unit
        else d.copy(links = d.links - articleId) to Unit
    }

    fun removeArticles(articleIds: Collection<Long>) = mutate { d, _ ->
        val ids = articleIds.toSet()
        if (d.links.keys.none { it in ids }) d to Unit
        else d.copy(links = d.links.filterKeys { it !in ids }) to Unit
    }
}
