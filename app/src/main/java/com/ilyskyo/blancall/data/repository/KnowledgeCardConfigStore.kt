// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.data.repository

import com.ilyskyo.blancall.algorithm.KnowledgeCardKey
import com.ilyskyo.blancall.data.model.KnowledgeCardKind
import com.ilyskyo.blancall.util.AtomicFiles
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 「知识卡片」按文章保存的多套配置（knowledge_card_configs.json，version 1）。
 *
 * 一套配置 = 这篇文章要练的有序卡片列表：
 * - [EntryType.BUILTIN]：句子卡片（文章原句 / 补全卡）。key 沿用句子态键
 *   `s:<articleId>:<hash>`，因此改问题/答案不会丢失 FSRS 学习进度；文章里同一句只出现一次。
 * - [EntryType.CUSTOM]：问答卡片。key 使用独立的 `s:-<数字>:custom` 命名空间。
 *
 * 每篇文章有且只有一个「当前配置」；当前配置存在时，这篇文章的知识卡片队列只取配置里的卡。
 * 没有当前配置（或从未建过配置）时按文章原句自动抽句子卡片。
 *
 * 读写语义：原子写、主文件损坏回读 .bak、两者都坏时拒绝写盘，
 * 避免把用户手工配出来的卡片库清空。旧文件名 sentence_card_configs.json 会在首次读取时
 * 复制为 knowledge_card_configs.json（仅开发期迁移，幂等）。
 */
class KnowledgeCardConfigStore private constructor(private val file: File) {

    enum class EntryType(val raw: String) {
        BUILTIN("builtin"),
        CUSTOM("custom"),
        ;

        companion object {
            fun from(raw: String): EntryType? = values().firstOrNull { it.raw == raw }
        }
    }

    data class Entry(
        val type: EntryType,
        /** 句子态键：BUILTIN = `s:<articleId>:<hash>`，CUSTOM = `s:-<id>:custom` */
        val key: String,
        /** 正面提示；BUILTIN 可为空（普通句子卡），CUSTOM 必填 */
        val question: String,
        /** 要背的答案；BUILTIN 可覆盖文章原句，CUSTOM 必填 */
        val answer: String,
    ) {
        val isCustom: Boolean get() = type == EntryType.CUSTOM

        /** 卡型：BUILTIN = 句子卡片，CUSTOM = 问答卡片。 */
        val kind: KnowledgeCardKind
            get() = if (type == EntryType.CUSTOM) KnowledgeCardKind.QA else KnowledgeCardKind.SENTENCE
    }

    data class Config(
        val id: Long,
        val name: String,
        val createdAt: Long,
        val entries: List<Entry>,
    )

    data class ArticleState(
        val selectedId: Long,
        val configs: List<Config>,
    ) {
        val selected: Config? get() = configs.firstOrNull { it.id == selectedId }
    }

    data class DeleteResult(
        val state: ArticleState,
        /** 被删掉的自定义卡句子态键，调用方据此清理记忆状态 */
        val removedCustomKeys: List<String>,
    )

    private val lock = Any()
    private var loadFailed = false

    /**
     * 配置变更计数：每次成功写盘 +1。
     *
     * 首页据此判断「配置有没有在别的页面被我改过」——没变就不再每次回到首页都重读磁盘；
     * 变了才重算每日卡。此前首页用 Lifecycle.ON_RESUME 无条件重读，切页回来必刷新一次。
     */
    private val _revision = MutableStateFlow(0L)
    val revision: StateFlow<Long> = _revision.asStateFlow()

    companion object {
        /** 2：BUILTIN 键切到规范句（2026-12-15）；旧文件为 1。 */
        private const val CURRENT_VERSION = 2

        /** 配置卡 id 段起点：按文章分配，避免不同文章的问答卡片互相撞 id */
        private const val CUSTOM_ID_BASE = 1_000_000_000_000L
        private const val CUSTOM_ID_STRIDE = 1_000_000L

        @Volatile
        private var instance: KnowledgeCardConfigStore? = null

        fun getInstance(filesDir: File): KnowledgeCardConfigStore =
            instance ?: synchronized(this) {
                val target = File(filesDir, "knowledge_card_configs.json")
                migrateLegacyFile(filesDir, "sentence_card_configs.json", target)
                instance ?: KnowledgeCardConfigStore(target).also { instance = it }
            }

        /**
         * 开发期文件改名迁移：旧文件名存在、新文件名不存在时复制一次。
         * 功能未发布，本迁移只用于保留开发机数据；幂等，失败不阻塞新文件创建。
         */
        private fun migrateLegacyFile(filesDir: File, legacyName: String, target: File) {
            val legacy = File(filesDir, legacyName)
            if (!target.exists() && legacy.isFile) {
                runCatching { legacy.copyTo(target, overwrite = false) }
                runCatching {
                    val legacyBak = File(filesDir, "$legacyName.bak")
                    if (legacyBak.isFile) {
                        legacyBak.copyTo(File(filesDir, target.name + ".bak"), overwrite = false)
                    }
                }
            }
        }

        /** 仅测试使用。 */
        internal fun createForTest(file: File): KnowledgeCardConfigStore = KnowledgeCardConfigStore(file)

        fun isBuiltinKey(key: String): Boolean = KnowledgeCardKey.isSentenceShape(key)

        fun isCustomKey(key: String): Boolean = KnowledgeCardKey.isQa(key)

        /** CUSTOM key → 数值 id；只接受本 Store 生成的精确键形。 */
        fun cardIdFromKey(key: String): Long? = KnowledgeCardKey.qaCardId(key)

        /** 数值 id → CUSTOM 键；与 [cardIdFromKey] 互逆。 */
        fun keyFor(id: Long): String = KnowledgeCardKey.qa(id)

        /**
         * 新建配置内自定义卡的键。articleId 决定号段，existing 用于同段内避重；
         * 号段整体从 1e12 起，旧版自建卡的 1、2、3… 不会撞上。
         */
        fun newCustomKey(articleId: Long, existing: Set<String>): String {
            val base = CUSTOM_ID_BASE + articleId.coerceAtLeast(0L) * CUSTOM_ID_STRIDE
            var n = 1L
            while (true) {
                val key = KnowledgeCardKey.qa(base + n)
                if (key !in existing) return key
                n++
            }
        }
    }

    /** 某篇文章的全部配置与当前选中项；文章不存在/读盘失败时返回空状态。 */
    fun articleState(articleId: Long): ArticleState = synchronized(lock) {
        if (articleId < 0L) return ArticleState(0L, emptyList())
        runCatching { parseArticle(readRoot(), articleId) }
            .getOrElse { ArticleState(0L, emptyList()) }
    }

    /** 当前选中配置；没有选中或配置已被删返回 null（= 保持旧版自动抽卡）。 */
    fun selectedConfig(articleId: Long): Config? = articleState(articleId).selected

    /**
     * 全部「当前配置」：articleId → 配置（含空卡配置）。
     * 空卡配置也保留 key，表示「这篇文章明确不练卡」，不能退回自动抽句。
     */
    fun selectedConfigs(): Map<Long, Config> = synchronized(lock) {
        val root = runCatching { readRoot() }.getOrElse { return emptyMap() }
        val articles = root.optJSONObject("articles") ?: return emptyMap()
        val out = LinkedHashMap<Long, Config>()
        val keys = articles.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val articleId = key.toLongOrNull() ?: continue
            if (articleId <= 0L) continue
            val state = runCatching { parseArticle(root, articleId) }.getOrNull() ?: continue
            state.selected?.let { out[articleId] = it }
        }
        out
    }

    /**
     * 某篇文章**所有配置**里已占用的卡片键。
     *
     * 新增自定义卡时必须以此为避重集合：同一篇文章可能有多套配置，
     * 只看当前配置会让两套配置生成相同的 `s:-<id>:custom`，
     * 进而共享 FSRS 状态，删除其中一套时还会把另一套的学习记录一起清掉。
     */
    fun usedEntryKeys(articleId: Long): Set<String> = synchronized(lock) {
        if (articleId < 0L) return emptySet()
        val root = runCatching { readRoot() }.getOrElse { return emptySet() }
        val arr = root.optJSONObject("articles")
            ?.optJSONObject(articleId.toString())
            ?.optJSONArray("configs")
            ?: return emptySet()
        readConfigs(arr).flatMapTo(HashSet()) { cfg -> cfg.entries.map { it.key } }
    }

    /**
     * 全库已引用的卡片键（所有文章、所有配置）。
     *
     * 返回值是 `null` 表示**读盘失败**（主文件与备份都坏/版本更新），调用方必须放弃
     * “清理未被引用的问答卡状态”这类动作 —— 否则一次读盘失败就会把用户全部问答卡进度删光。
     * 文件从未存在时返回空集（确实没有任何配置，遗留问答卡键可以安全清理）。
     */
    fun allEntryKeysOrNull(): Set<String>? = synchronized(lock) {
        val bak = File(file.parentFile, file.name + ".bak")
        if (!file.isFile && !bak.isFile) return emptySet()
        val root = readRoot()
        if (loadFailed) return null
        val articles = root.optJSONObject("articles") ?: return emptySet()
        val out = HashSet<String>()
        val keys = articles.keys()
        while (keys.hasNext()) {
            val articleId = keys.next().toLongOrNull() ?: continue
            val state = runCatching { parseArticle(root, articleId) }.getOrNull() ?: continue
            state.configs.forEach { cfg -> cfg.entries.forEach { out += it.key } }
        }
        out
    }

    /**
     * 新建或更新一套配置。id<=0 视为新建（自动分配 id，默认名「配置N」）。
     * 输入非法、写盘失败返回 null；成功返回最新文章状态。
     */
    fun saveConfig(articleId: Long, config: Config): ArticleState? = synchronized(lock) {
        if (articleId < 0L) return null
        val cleaned = normalizeEntries(config.entries)
        if (cleaned == null) return null
        try {
            val root = readRoot()
            val (stateObj, arr) = articleObj(articlesOf(root), articleId)
            val existing = readConfigs(arr)
            val id = if (config.id > 0L) config.id else (existing.maxOfOrNull { it.id } ?: 0L) + 1L
            if (id <= 0L) return null
            val old = existing.firstOrNull { it.id == id }
            val createdAt = when {
                old != null -> old.createdAt
                config.createdAt > 0L -> config.createdAt
                else -> System.currentTimeMillis()
            }
            val name = config.name.trim().ifEmpty { "Config $id" }
            val next = Config(id, name, createdAt, cleaned)
            val nextList = existing.filterNot { it.id == id }.plus(next).sortedBy { it.createdAt }
            val selected = stateObj.optLong("selectedId", 0L).takeIf { sid ->
                sid > 0L && nextList.any { it.id == sid }
            } ?: 0L
            writeArticleState(articlesOf(root), articleId, selected, nextList)
            writeRoot(root)
            parseArticle(root, articleId)
        } catch (_: Exception) {
            null
        }
    }

    /** 设为当前配置；configId<=0 表示清除当前配置（回到自动抽卡）。 */
    fun setSelected(articleId: Long, configId: Long): ArticleState? = synchronized(lock) {
        if (articleId < 0L) return null
        try {
            val root = readRoot()
            val articles = articlesOf(root)
            val stateObj = articles.optJSONObject(articleId.toString()) ?: return null
            val existing = readConfigs(stateObj.optJSONArray("configs") ?: JSONArray())
            if (configId > 0L && existing.none { it.id == configId }) return null
            writeArticleState(articles, articleId, configId, existing)
            writeRoot(root)
            parseArticle(root, articleId)
        } catch (_: Exception) {
            null
        }
    }

    /** 重命名；空白名称沿用原名。 */
    fun renameConfig(articleId: Long, configId: Long, name: String): ArticleState? = synchronized(lock) {
        if (articleId < 0L || configId <= 0L) return null
        try {
            val root = readRoot()
            val articles = articlesOf(root)
            val stateObj = articles.optJSONObject(articleId.toString()) ?: return null
            val existing = readConfigs(stateObj.optJSONArray("configs") ?: JSONArray())
            val old = existing.firstOrNull { it.id == configId } ?: return null
            val renamed = old.copy(name = name.trim().ifEmpty { old.name })
            val nextList = existing.map { if (it.id == configId) renamed else it }
            val selected = stateObj.optLong("selectedId", 0L)
            writeArticleState(articles, articleId, selected, nextList)
            writeRoot(root)
            parseArticle(root, articleId)
        } catch (_: Exception) {
            null
        }
    }

    /** 复制一套配置；自定义卡分配新键，避免两套配置共享一份学习状态。 */
    fun duplicateConfig(articleId: Long, configId: Long, newName: String): ArticleState? = synchronized(lock) {
        if (articleId < 0L || configId <= 0L) return null
        try {
            val root = readRoot()
            val articles = articlesOf(root)
            val stateObj = articles.optJSONObject(articleId.toString()) ?: return null
            val existing = readConfigs(stateObj.optJSONArray("configs") ?: JSONArray())
            val source = existing.firstOrNull { it.id == configId } ?: return null
            val used = existing.flatMapTo(HashSet()) { cfg -> cfg.entries.map { it.key } }
            val copied = source.entries.map { e ->
                if (e.type == EntryType.CUSTOM) {
                    val key = newCustomKey(articleId, used)
                    used += key
                    e.copy(key = key)
                } else e
            }
            val id = (existing.maxOfOrNull { it.id } ?: 0L) + 1L
            val name = newName.trim().ifEmpty { source.name }
            val nextList = existing.plus(
                Config(id, name, System.currentTimeMillis(), copied)
            ).sortedBy { it.createdAt }
            val selected = stateObj.optLong("selectedId", 0L)
            writeArticleState(articles, articleId, selected, nextList)
            writeRoot(root)
            parseArticle(root, articleId)
        } catch (_: Exception) {
            null
        }
    }

    /** 删除一套配置；若删的是当前配置，当前项清空（回到自动抽卡）。 */
    fun deleteConfig(articleId: Long, configId: Long): DeleteResult? = synchronized(lock) {
        if (articleId < 0L || configId <= 0L) return null
        try {
            val root = readRoot()
            val articles = articlesOf(root)
            val stateObj = articles.optJSONObject(articleId.toString()) ?: return null
            val existing = readConfigs(stateObj.optJSONArray("configs") ?: JSONArray())
            val removed = existing.firstOrNull { it.id == configId } ?: return null
            val nextList = existing.filterNot { it.id == configId }
            val selected = stateObj.optLong("selectedId", 0L).takeIf { id ->
                id > 0L && nextList.any { it.id == id }
            } ?: 0L
            writeArticleState(articles, articleId, selected, nextList)
            writeRoot(root)
            DeleteResult(
                parseArticle(root, articleId),
                removed.entries.filter { it.type == EntryType.CUSTOM }.map { it.key },
            )
        } catch (_: Exception) {
            null
        }
    }

    /** 文章删除时的级联清理；返回被删配置里的自定义卡键，供调用方清理 FSRS 状态。 */
    fun removeArticle(articleId: Long): List<String>? = synchronized(lock) {
        if (articleId <= 0L) return emptyList()
        try {
            val root = readRoot()
            val articles = articlesOf(root)
            val stateObj = articles.optJSONObject(articleId.toString()) ?: return emptyList()
            val removed = readConfigs(stateObj.optJSONArray("configs") ?: JSONArray()).flatMap { cfg ->
                cfg.entries.filter { it.type == EntryType.CUSTOM }.map { it.key }
            }
            articles.remove(articleId.toString())
            writeRoot(root)
            removed
        } catch (_: Exception) {
            null
        }
    }

    // ── JSON ──────────────────────────────────────────────────────────────

    private fun readRoot(): JSONObject {
        runCatching { SentenceSchemaMigration.ensureMigrated(file.parentFile!!) }
        val mainExists = file.isFile
        if (mainExists) {
            try {
                return validateRoot(JSONObject(file.readText()))
            } catch (_: Exception) {
                preserveCorruptFile()
            }
        }
        val bak = File(file.parentFile, file.name + ".bak")
        if (bak.isFile) {
            try {
                return validateRoot(JSONObject(bak.readText()))
            } catch (_: Exception) {
                // 主文件与备份都不可读：保持写保护
            }
        }
        if (mainExists || bak.isFile) loadFailed = true
        return emptyRoot()
    }

    private fun validateRoot(root: JSONObject): JSONObject {
        val version = root.optInt("version", CURRENT_VERSION)
        if (StoreVersion.isFromNewerApp(version, CURRENT_VERSION, "KnowledgeCardConfigStore")) {
            loadFailed = true
        } else {
            loadFailed = false
            articlesOf(root)
        }
        return root
    }

    private fun preserveCorruptFile() {
        runCatching {
            file.copyTo(File(file.parentFile, file.name + ".corrupt-" + System.currentTimeMillis()), overwrite = true)
        }
    }

    private fun writeRoot(root: JSONObject) {
        if (loadFailed) throw IOException("store is read-only after a read failure")
        if (SentenceSchemaMigration.isBlocked(file.parentFile)) {
            throw IOException("store is read-only until sentence schema migration completes")
        }
        root.put("version", CURRENT_VERSION)
        root.put("sentenceKeySchema", SentenceSchemaMigration.CURRENT_SCHEMA)
        AtomicFiles.writeTextAtomic(file, root.toString())
        _revision.value = _revision.value + 1L
    }

    private fun emptyRoot(): JSONObject =
        JSONObject()
            .put("version", CURRENT_VERSION)
            .put("sentenceKeySchema", SentenceSchemaMigration.CURRENT_SCHEMA)
            .put("articles", JSONObject())

    private fun articlesOf(root: JSONObject): JSONObject =
        root.optJSONObject("articles") ?: JSONObject().also { root.put("articles", it) }

    /** 取（必要时创建）某篇文章的配置容器对象与其中的 configs 数组。 */
    private fun articleObj(articles: JSONObject, articleId: Long): Pair<JSONObject, JSONArray> {
        val state = articles.optJSONObject(articleId.toString()) ?: JSONObject().also {
            it.put("selectedId", 0L)
            it.put("configs", JSONArray())
            articles.put(articleId.toString(), it)
        }
        val arr = state.optJSONArray("configs") ?: JSONArray().also { state.put("configs", it) }
        return state to arr
    }

    private fun parseArticle(root: JSONObject, articleId: Long): ArticleState {
        val articles = root.optJSONObject("articles") ?: return ArticleState(0L, emptyList())
        val obj = articles.optJSONObject(articleId.toString()) ?: return ArticleState(0L, emptyList())
        val arr = obj.optJSONArray("configs") ?: return ArticleState(0L, emptyList())
        val configs = readConfigs(arr)
        val selected = obj.optLong("selectedId", 0L).takeIf { id ->
            id > 0L && configs.any { it.id == id }
        } ?: 0L
        return ArticleState(selected, configs)
    }

    private fun readConfigs(arr: JSONArray): List<Config> {
        val out = ArrayList<Config>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            parseConfig(o)?.let(out::add)
        }
        return out.sortedBy { it.createdAt }
    }

    private fun parseConfig(o: JSONObject): Config? {
        val id = o.optLong("id", 0L)
        if (id <= 0L) return null
        val entries = ArrayList<Entry>()
        val arr = o.optJSONArray("entries") ?: JSONArray()
        for (i in 0 until arr.length()) {
            val e = arr.optJSONObject(i) ?: continue
            val type = EntryType.from(e.optString("type", "")) ?: continue
            val key = e.optString("key", "")
            val question = e.optString("question", "").trim()
            val answer = e.optString("answer", "").trim()
            if (answer.isEmpty()) continue
            if (type == EntryType.BUILTIN && !isBuiltinKey(key)) continue
            if (type == EntryType.CUSTOM && (!isCustomKey(key) || question.isEmpty())) continue
            entries += Entry(type, key, question, answer)
        }
        return Config(
            id = id,
            name = o.optString("name", "Config $id"),
            createdAt = o.optLong("createdAt", 0L),
            entries = entries.distinctBy { it.key },
        )
    }

    private fun normalizeEntries(entries: List<Entry>): List<Entry>? {
        val out = ArrayList<Entry>(entries.size)
        val seen = HashSet<String>()
        for (e in entries) {
            val key = e.key.trim()
            val question = e.question.trim()
            val answer = e.answer.trim()
            if (answer.isEmpty()) return null
            when (e.type) {
                EntryType.BUILTIN -> {
                    if (!isBuiltinKey(key)) return null
                }
                EntryType.CUSTOM -> {
                    if (!isCustomKey(key) || question.isEmpty()) return null
                }
            }
            if (!seen.add(key)) continue
            out += Entry(e.type, key, question, answer)
        }
        return out
    }

    private fun writeConfigs(arr: JSONArray, configs: List<Config>) {
        while (arr.length() > 0) arr.remove(arr.length() - 1)
        configs.forEach { cfg ->
            val entries = JSONArray()
            cfg.entries.forEach { e ->
                entries.put(
                    JSONObject()
                        .put("type", e.type.raw)
                        .put("key", e.key)
                        .put("question", e.question)
                        .put("answer", e.answer)
                )
            }
            arr.put(
                JSONObject()
                    .put("id", cfg.id)
                    .put("name", cfg.name)
                    .put("createdAt", cfg.createdAt)
                    .put("entries", entries)
            )
        }
    }

    private fun writeArticleState(
        articles: JSONObject,
        articleId: Long,
        selectedId: Long,
        configs: List<Config>,
    ) {
        val state = JSONObject()
            .put("selectedId", selectedId.coerceAtLeast(0L))
        val arr = JSONArray()
        writeConfigs(arr, configs)
        state.put("configs", arr)
        articles.put(articleId.toString(), state)
    }
}
