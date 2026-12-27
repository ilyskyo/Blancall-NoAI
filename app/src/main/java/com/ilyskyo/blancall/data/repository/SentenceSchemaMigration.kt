// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.data.repository

import android.util.Log
import com.ilyskyo.blancall.algorithm.ContentFingerprint
import com.ilyskyo.blancall.algorithm.FsrsEngine
import com.ilyskyo.blancall.algorithm.KnowledgeCardKey
import com.ilyskyo.blancall.algorithm.SentenceKeyMigration
import com.ilyskyo.blancall.algorithm.SentenceSelector
import com.ilyskyo.blancall.algorithm.SentenceSplitter
import com.ilyskyo.blancall.util.AtomicFiles
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * 句子切分口径统一（schema 2）的一次性、可重入迁移器。
 *
 * 为什么直接操作磁盘 JSON 而不调用各 Store：迁移必须在 Store 启动加载前完成，
 * 否则旧键会被新切句的消费者读成“孤儿/不存在”；写盘统一走 [AtomicFiles]，
 * 并且每份文件自身带版本/schema 标记，所以某一刻崩溃后下次启动只看未迁移的文件继续，
 * 不会重复累计 reviewCount，也不会把已迁移文件再改一次。
 *
 * 迁移前会把涉及的原文件完整复制到 `filesDir/sentence_migration/<时间戳>/`（不进一键备份清单）。
 * 旧键不保留为活跃条目：无法唯一映射的旧键同样只留在备份里，不按相似度硬挂到别的句子。
 */
object SentenceSchemaMigration {

    const val CURRENT_SCHEMA = SentenceKeyMigration.CURRENT_SCHEMA

    private val doneDirs = HashSet<String>()
    private val blockedDirs = HashSet<String>()

    data class Report(
        val migrated: Boolean,
        val mappedKeys: Int = 0,
        val mergedGroups: Int = 0,
        val unmappedKeys: Int = 0,
        val remappedClozeConfigs: Int = 0,
        val remappedBuiltinEntries: Int = 0,
        val archivedPracticeFiles: Int = 0,
        val rewrittenReviewLines: Int = 0,
        val error: String? = null,
    )

    @Synchronized
    fun ensureMigrated(filesDir: File) {
        val key = filesDir.absolutePath
        if (key in doneDirs) return
        if (key in blockedDirs) return
        try {
            val report = migrateIfNeeded(filesDir)
            if (report.error != null) {
                blockedDirs.add(key)
            } else {
                doneDirs.add(key)
            }
        } catch (e: Exception) {
            Log.e("SentenceSchemaMigration", "migration failed; backup kept for retry", e)
            blockedDirs.add(key)
        }
    }

    @Synchronized
    fun invalidate(filesDir: File) {
        doneDirs.remove(filesDir.absolutePath)
        blockedDirs.remove(filesDir.absolutePath)
    }

    /** 迁移失败过：Store 的写盘必须拒绝，避免用新 schema 标记覆盖旧键文件。 */
    @Synchronized
    fun isBlocked(filesDir: File?): Boolean =
        filesDir != null && filesDir.absolutePath in blockedDirs

    @Synchronized
    internal fun markDoneForTest(filesDir: File) {
        doneDirs.add(filesDir.absolutePath)
    }

    private class ArticleInfo(
        val id: Long,
        val content: String,
        val legacySpans: List<SentenceSplitter.SentenceWithPosition>,
        val canonicalSpans: List<SentenceSplitter.SentenceWithPosition>,
        val plan: SentenceKeyMigration.Plan,
        val canonicalIndexByKey: Map<String, Int>,
    )

    private data class Computed(
        val articles: Map<Long, ArticleInfo>,
        val backupDir: File?,
        val report: Report,
    )

    /**
     * 执行一次检查与迁移。测试可直接调用（不走 [doneDirs] 缓存）。
     */
    internal fun migrateIfNeeded(filesDir: File, now: Long = System.currentTimeMillis()): Report {
        val articlesFile = File(filesDir, "articles.json")
        val fsrsFile = File(filesDir, "fsrs_state.json")
        val configFile = File(filesDir, "knowledge_card_configs.json")
        val clozeFile = File(filesDir, "custom_cloze.json")
        val reviewFile = File(filesDir, "fsrs_reviews.jsonl")

        // 没有任何学习数据 / 没有文章库（例如单测临时目录初始化阶段）：无需迁移。
        if (!articlesFile.isFile) return Report(migrated = false)
        val articlesRoot = try {
            JSONArray(articlesFile.readText())
        } catch (e: Exception) {
            return Report(migrated = false, error = "articles.json parse failed, migration aborted: ${e.message}")
        }

        val articleContents = LinkedHashMap<Long, String>()
        for (i in 0 until articlesRoot.length()) {
            val o = articlesRoot.optJSONObject(i) ?: continue
            val id = o.optLong("id", 0L)
            if (id <= 0L) continue
            articleContents[id] = o.optString("content", "")
        }

        // 是否需要做任何一步
        val needFsrs = fsrsFile.isFile && needsFsrs(fsrsFile)
        val needConfig = configFile.isFile && needsConfig(configFile)
        val needCloze = clozeFile.isFile && needsCloze(clozeFile)
        val oldPracticeFiles = filesDir.listFiles()
            ?.filter { it.isFile && it.name.startsWith("practice_state_") && it.name.endsWith(".json") }
            ?.filter { file ->
                try {
                    JSONObject(file.readText()).optInt("sentenceKeySchema", 0) < CURRENT_SCHEMA
                } catch (_: Exception) {
                    true
                }
            }.orEmpty()
        val needReview = reviewFile.isFile && (needFsrs || needConfig || needCloze) && hasOldReviewLines(reviewFile)
        if (!needFsrs && !needConfig && !needCloze && oldPracticeFiles.isEmpty() && !needReview) {
            return Report(migrated = false)
        }

        val articles = HashMap<Long, ArticleInfo>()
        for ((id, content) in articleContents) {
            val legacySpans = SentenceSplitter.splitWithPositions(content, treatNewlineAsSentence = true)
            val canonicalSpans = SentenceSplitter.splitWithPositions(content)
            val legacyKeys = legacySpans.mapTo(HashSet()) { SentenceSelector.sentenceKey(id, it.text) }
            val plan = SentenceKeyMigration.plan(id, content, legacyKeys)
            val canonicalIndex = HashMap<String, Int>()
            canonicalSpans.forEachIndexed { idx, sp ->
                canonicalIndex.putIfAbsent(SentenceSelector.sentenceKey(id, sp.text), idx)
            }
            articles[id] = ArticleInfo(id, content, legacySpans, canonicalSpans, plan, canonicalIndex)
        }

        val backupDir = createBackup(
            filesDir, now,
            listOfNotNull(
                fsrsFile.takeIf { it.isFile },
                configFile.takeIf { it.isFile },
                clozeFile.takeIf { it.isFile },
                reviewFile.takeIf { it.isFile },
            ) + oldPracticeFiles.toList(),
        )

        var report = Report(migrated = true)
        try {
            // 先在内存里算好所有待写内容；解析阶段任何异常都不落盘。
            var newFsrsText: String? = null
            var newConfigText: String? = null
            var newClozeText: String? = null
            var newReviewText: String? = null

            if (needFsrs) {
                val r = transformFsrs(fsrsFile, articles)
                newFsrsText = r.first
                report = report.copy(
                    mappedKeys = r.second.mappedKeys,
                    mergedGroups = r.second.mergedGroups,
                    unmappedKeys = r.second.unmappedKeys,
                )
            }
            if (needConfig) {
                val r = transformConfig(configFile, articles)
                newConfigText = r.first
                report = report.copy(
                    remappedBuiltinEntries = r.second,
                    unmappedKeys = report.unmappedKeys + r.third.size,
                )
            }
            if (needCloze) {
                val r = transformCloze(clozeFile, articles)
                newClozeText = r.first
                report = report.copy(remappedClozeConfigs = r.second)
            }
            if (needReview) {
                val r = transformReviewLog(reviewFile, articles)
                newReviewText = r.first
                report = report.copy(rewrittenReviewLines = r.second)
            }

            // 逐文件原子写；每个写入后立刻带 schema，崩溃重跑会跳过已完成文件。
            newFsrsText?.let { AtomicFiles.writeTextAtomic(fsrsFile, it) }
            newConfigText?.let { AtomicFiles.writeTextAtomic(configFile, it) }
            newClozeText?.let { AtomicFiles.writeTextAtomic(clozeFile, it) }
            newReviewText?.let { AtomicFiles.writeTextAtomic(reviewFile, it) }

            var archived = 0
            for (f in oldPracticeFiles) {
                try {
                    if (f.delete()) archived++
                } catch (_: Exception) { }
            }
            report = report.copy(archivedPracticeFiles = archived)

            // 写完成标记（失败也不影响文件自身 schema 幂等）
            runCatching {
                val markerDir = backupDir ?: File(filesDir, "sentence_migration")
                File(markerDir, "manifest.json").writeText(
                    JSONObject()
                        .put("schema", CURRENT_SCHEMA)
                        .put("finishedAt", System.currentTimeMillis())
                        .put("mappedKeys", report.mappedKeys)
                        .put("mergedGroups", report.mergedGroups)
                        .put("unmappedKeys", report.unmappedKeys)
                        .put("remappedClozeConfigs", report.remappedClozeConfigs)
                        .put("archivedPracticeFiles", report.archivedPracticeFiles)
                        .put("rewrittenReviewLines", report.rewrittenReviewLines)
                        .toString()
                )
            }
            return report
        } catch (e: Exception) {
            Log.e("SentenceSchemaMigration", "migration write failed; rolling back from backup", e)
            rollback(filesDir, backupDir)
            return Report(migrated = false, error = "migration failed and rolled back: ${e.message}")
        }
    }

    // ── 版本判定 ──────────────────────────────────────────────

    private fun needsFsrs(file: File): Boolean = try {
        val o = JSONObject(file.readText())
        o.optInt("version", 1) < 4 || o.optInt("sentenceKeySchema", 0) < CURRENT_SCHEMA
    } catch (_: Exception) { true }

    private fun needsConfig(file: File): Boolean = try {
        val o = JSONObject(file.readText())
        o.optInt("version", 1) < 2 || o.optInt("sentenceKeySchema", 0) < CURRENT_SCHEMA
    } catch (_: Exception) { true }

    private fun needsCloze(file: File): Boolean = try {
        val o = JSONObject(file.readText())
        o.optInt("version", 1) < 2 || o.optInt("sentenceKeySchema", 0) < CURRENT_SCHEMA
    } catch (_: Exception) { true }

    private fun hasOldReviewLines(file: File): Boolean = try {
        file.useLines { seq ->
            seq.any { raw ->
                val line = raw.trim()
                if (line.isEmpty()) return@any false
                try {
                    val o = JSONObject(line)
                    o.optInt("v", 0) <= 2
                } catch (_: Exception) { false }
            }
        }
    } catch (_: Exception) { false }

    // ── 备份 / 回滚 ────────────────────────────────────────────

    private fun createBackup(filesDir: File, now: Long, files: List<File>): File? {
        if (files.isEmpty()) return null
        return try {
            val root = File(filesDir, "sentence_migration")
            root.mkdirs()
            var dir = File(root, "pre-$now")
            var n = 1
            while (dir.exists()) {
                dir = File(root, "pre-${now}-${n++}")
            }
            dir.mkdirs()
            for (f in files) {
                runCatching { f.copyTo(File(dir, f.name), overwrite = true) }
            }
            dir
        } catch (_: Exception) { null }
    }

    private fun rollback(filesDir: File, backupDir: File?) {
        if (backupDir == null || !backupDir.isDirectory) return
        runCatching {
            backupDir.listFiles()?.forEach { f ->
                if (f.isFile && f.name.endsWith(".json") || f.name.endsWith(".jsonl")) {
                    val dst = File(filesDir, f.name)
                    if (f.readText().isNotEmpty() || dst.exists()) {
                        runCatching { f.copyTo(dst, overwrite = true) }
                    }
                }
            }
        }
    }

    // ── Fsrs ──────────────────────────────────────────────────

    private fun transformFsrs(
        file: File,
        articles: Map<Long, ArticleInfo>,
    ): Pair<String, Report> {
        val root = JSONObject(file.readText())
        val oldVersion = root.optInt("version", 1)
        if (oldVersion >= 4 && root.optInt("sentenceKeySchema", 0) >= CURRENT_SCHEMA) {
            return root.toString() to Report(migrated = false)
        }
        val next = JSONObject()
        val sentenceKeyToStateJson = LinkedHashMap<String, JSONObject>()
        val qaAndOtherSKeys = LinkedHashMap<String, JSONObject>()
        val keys = root.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            if (key == "version" || key == "sentenceKeySchema") continue
            val value = root.opt(key) ?: continue
            if (!key.startsWith(KnowledgeCardKey.PREFIX)) {
                // 文章数值状态、paused、enrolled 等其余顶层字段原样保留
                next.put(key, value)
                continue
            }
            val obj = value as? JSONObject ?: continue
            when (val parsed = KnowledgeCardKey.parse(key)) {
                is KnowledgeCardKey.Parsed.Sentence -> sentenceKeyToStateJson[key] = obj
                is KnowledgeCardKey.Parsed.Qa -> qaAndOtherSKeys[key] = obj
                is KnowledgeCardKey.Parsed.Unknown -> qaAndOtherSKeys[key] = obj
            }
        }

        // 按文章聚合
        val byArticle = LinkedHashMap<Long, MutableList<Pair<String, JSONObject>>>()
        val orphanSentenceStates = LinkedHashMap<String, JSONObject>()
        for ((key, obj) in sentenceKeyToStateJson) {
            val aid = SentenceSelector.articleIdOf(key)
            if (aid == null || aid !in articles) {
                orphanSentenceStates[key] = obj
                continue
            }
            byArticle.getOrPut(aid) { ArrayList() }.add(key to obj)
        }

        val outStates = LinkedHashMap<String, JSONObject>()
        var mapped = 0
        var merged = 0
        var unmapped = orphanSentenceStates.size
        for ((aid, entries) in byArticle) {
            val info = articles[aid] ?: continue
            val groups = LinkedHashMap<String, MutableList<Pair<String, JSONObject>>>()
            for ((key, obj) in entries) {
                val newKey = info.plan.oldToNew[key]
                if (newKey == null) {
                    unmapped++
                    continue
                }
                mapped++
                groups.getOrPut(newKey) { ArrayList() }.add(key to obj)
            }
            for ((newKey, sources) in groups) {
                if (sources.size == 1 && sources[0].first == newKey) {
                    outStates[newKey] = sources[0].second
                    continue
                }
                if (sources.size > 1) merged++
                val parsedSources = sources.map { (k, o) -> k to parseState(o) }
                val mergedState = SentenceKeyMigration.mergeStates(parsedSources)
                outStates[newKey] = stateToJson(mergedState)
            }
        }

        for ((k, o) in outStates) next.put(k, o)
        for ((k, o) in qaAndOtherSKeys) next.put(k, o)
        next.put("version", 4)
        next.put("sentenceKeySchema", CURRENT_SCHEMA)
        val rep = Report(migrated = true, mappedKeys = mapped, mergedGroups = merged, unmappedKeys = unmapped)
        return next.toString() to rep
    }

    private fun parseState(o: JSONObject): FsrsEngine.CardState = FsrsEngine.CardState(
        difficulty = o.optDouble("difficulty", 0.0),
        stability = o.optDouble("stability", 0.0),
        due = o.optLong("due", 0L),
        lastReview = o.optLong("lastReview", 0L),
        reviewCount = o.optInt("reviewCount", 0),
        lapses = o.optInt("lapses", 0),
        lastRating = o.optString("lastRating", ""),
    )

    private fun stateToJson(s: FsrsEngine.CardState): JSONObject = JSONObject()
        .put("difficulty", s.difficulty)
        .put("stability", s.stability)
        .put("due", s.due)
        .put("lastReview", s.lastReview)
        .put("reviewCount", s.reviewCount)
        .put("lapses", s.lapses)
        .put("lastRating", s.lastRating)

    // ── KnowledgeCardConfig ───────────────────────────────────

    private fun transformConfig(
        file: File,
        articles: Map<Long, ArticleInfo>,
    ): Triple<String, Int, List<String>> {
        val root = JSONObject(file.readText())
        if (root.optInt("version", 1) >= 2 && root.optInt("sentenceKeySchema", 0) >= CURRENT_SCHEMA) {
            return Triple(root.toString(), 0, emptyList())
        }
        val rootArticles = root.optJSONObject("articles") ?: JSONObject()
        var remapped = 0
        val anomalies = ArrayList<String>()
        val articleKeys = rootArticles.keys()
        while (articleKeys.hasNext()) {
            val aidRaw = articleKeys.next()
            val aid = aidRaw.toLongOrNull() ?: continue
            val info = articles[aid] ?: continue
            val stateObj = rootArticles.optJSONObject(aidRaw) ?: continue
            val configs = stateObj.optJSONArray("configs") ?: continue
            for (ci in 0 until configs.length()) {
                val cfg = configs.optJSONObject(ci) ?: continue
                val entries = cfg.optJSONArray("entries") ?: continue
                val transformed = ArrayList<JSONObject>()
                val targetIndices = HashMap<String, Int>()
                val customizedByIndex = HashMap<Int, Boolean>()
                for (ei in 0 until entries.length()) {
                    val e = entries.optJSONObject(ei) ?: continue
                    val type = e.optString("type", "")
                    if (type != "builtin") {
                        transformed.add(e)
                        continue
                    }
                    val oldKey = e.optString("key", "")
                    val targetKey = info.plan.oldToNew[oldKey]
                        ?: if (oldKey in info.canonicalIndexByKey) oldKey else null
                    if (targetKey == null) {
                        // 无法判断的新/脏键：保留，不猜
                        anomalies.add(oldKey)
                        transformed.add(e)
                        continue
                    }
                    val oldText = info.plan.legacyTextByKey[oldKey]?.trim()
                    val rawAnswer = e.optString("answer", "").trim()
                    val customized = oldText != null && rawAnswer != oldText
                    val question = e.optString("question", "")
                    val canonicalText = info.plan.canonicalTextByKey[targetKey] ?: rawAnswer
                    val answerOut = when {
                        oldText == null -> rawAnswer
                        rawAnswer == oldText -> canonicalText
                        else -> rawAnswer
                    }
                    val candidate = JSONObject()
                        .put("type", "builtin")
                        .put("key", targetKey)
                        .put("question", question)
                        .put("answer", answerOut)
                    val existingIdx = targetIndices[targetKey]
                    if (existingIdx == null) {
                        targetIndices[targetKey] = transformed.size
                        customizedByIndex[transformed.size] = customized
                        transformed.add(candidate)
                        remapped++
                    } else {
                        // 合并重复 BUILTIN：优先保留用户改过的答案；其次保留有提示文案的；再其次保持先出现的
                        val exCustomized = customizedByIndex[existingIdx] ?: false
                        val exHasQuestion = transformed[existingIdx].optString("question").isNotBlank()
                        val chooseNew = (customized && !exCustomized) ||
                            (customized == exCustomized && question.isNotBlank() && !exHasQuestion)
                        if (chooseNew) {
                            transformed[existingIdx] = candidate
                            customizedByIndex[existingIdx] = customized
                        }
                        remapped++
                    }
                }
                val outArr = JSONArray()
                transformed.forEach { outArr.put(it) }
                cfg.put("entries", outArr)
            }
            stateObj.put("configs", configs)
        }
        root.put("articles", rootArticles)
        root.put("version", 2)
        root.put("sentenceKeySchema", CURRENT_SCHEMA)
        return Triple(root.toString(), remapped, anomalies)
    }

    // ── CustomCloze ───────────────────────────────────────────

    private fun transformCloze(
        file: File,
        articles: Map<Long, ArticleInfo>,
    ): Pair<String, Int> {
        val root = JSONObject(file.readText())
        if (root.optInt("version", 1) >= 2 && root.optInt("sentenceKeySchema", 0) >= CURRENT_SCHEMA) {
            return root.toString() to 0
        }
        val rootArticles = root.optJSONObject("articles") ?: JSONObject()
        var remappedConfigs = 0
        val keys = rootArticles.keys()
        while (keys.hasNext()) {
            val aidRaw = keys.next()
            val aid = aidRaw.toLongOrNull() ?: continue
            val info = articles[aid] ?: continue
            val arr = rootArticles.optJSONArray(aidRaw) ?: continue
            for (ci in 0 until arr.length()) {
                val cfg = arr.optJSONObject(ci) ?: continue
                val oldBlanks = cfg.optJSONArray("blanks") ?: continue
                val newBlanks = ArrayList<Triple<Int, Int, Int>>()
                for (bi in 0 until oldBlanks.length()) {
                    val b = oldBlanks.optJSONObject(bi) ?: continue
                    val s = b.optInt("s", -1)
                    val a = b.optInt("a", 0)
                    val bb = b.optInt("b", 0)
                    val oldSpan = info.legacySpans.getOrNull(s) ?: continue
                    val startRaw = oldSpan.startIndex + a.coerceIn(0, oldSpan.text.length)
                    val endRaw = oldSpan.startIndex + bb.coerceIn(0, oldSpan.text.length)
                    if (endRaw <= startRaw) continue
                    val newIdx = info.canonicalSpans.indexOfFirst { sp ->
                        startRaw >= sp.startIndex && endRaw <= sp.endIndex
                    }
                    if (newIdx < 0) continue
                    val newSpan = info.canonicalSpans[newIdx]
                    val na = newSpan.textOffsetAt(startRaw)
                    val nb = newSpan.textOffsetAt(endRaw)
                    if (nb > na) newBlanks.add(Triple(newIdx, na, nb))
                }
                val merged = normalizeRanges(newBlanks)
                val outBlanks = JSONArray()
                for ((s, a, b) in merged) {
                    outBlanks.put(JSONObject().put("s", s).put("a", a).put("b", b))
                }
                cfg.put("blanks", outBlanks)

                // levels：按新句索引取贡献旧片段粒度的最大值
                val oldLevels = cfg.optJSONArray("levels")
                if (oldLevels != null) {
                    val best = HashMap<Int, Int>()
                    for (oldIdx in 0 until oldLevels.length()) {
                        val lv = oldLevels.optInt(oldIdx, 0)
                        if (lv <= 0) continue
                        val oldSpan = info.legacySpans.getOrNull(oldIdx) ?: continue
                        val newIdx = info.canonicalSpans.indexOfFirst { sp ->
                            oldSpan.startIndex >= sp.startIndex && oldSpan.startIndex < sp.endIndex
                        }
                        if (newIdx >= 0) best[newIdx] = maxOf(best[newIdx] ?: 0, lv)
                    }
                    val newLevels = JSONArray()
                    for (idx in info.canonicalSpans.indices) newLevels.put(best[idx] ?: 0)
                    cfg.put("levels", newLevels)
                }

                // contentHash：匹配过的重新锚定（同值）；失配的保留原值让既有失配提示继续生效。
                val oldHash = cfg.optString("contentHash", "")
                if (oldHash.isNotEmpty()) {
                    val current = ContentFingerprint.md5Hex(info.content)
                    if (oldHash == current) cfg.put("contentHash", current)
                }
                remappedConfigs++
            }
        }
        root.put("articles", rootArticles)
        root.put("version", 2)
        root.put("sentenceKeySchema", CURRENT_SCHEMA)
        return root.toString() to remappedConfigs
    }

    private fun normalizeRanges(items: List<Triple<Int, Int, Int>>): List<Triple<Int, Int, Int>> {
        val bySentence = items.groupBy { it.first }
        val out = ArrayList<Triple<Int, Int, Int>>()
        for ((s, list) in bySentence.toSortedMap()) {
            val sorted = list.sortedWith(compareBy({ it.second }, { it.third }))
            var ca = -1
            var cb = -1
            for ((_, a, b) in sorted) {
                if (ca < 0) { ca = a; cb = b; continue }
                if (a <= cb) { cb = maxOf(cb, b) }
                else { out.add(Triple(s, ca, cb)); ca = a; cb = b }
            }
            if (ca >= 0) out.add(Triple(s, ca, cb))
        }
        return out
    }

    // ── ReviewLog ─────────────────────────────────────────────

    private fun transformReviewLog(
        file: File,
        articles: Map<Long, ArticleInfo>,
    ): Pair<String, Int> {
        val original = file.readText()
        val lines = original.lines()
        var changed = 0
        val out = ArrayList<String>(lines.size)
        for (raw in lines) {
            val line = raw.trim()
            if (line.isEmpty()) { out.add(raw); continue }
            val obj = try { JSONObject(line) } catch (_: Exception) { out.add(raw); continue }
            val v = obj.optInt("v", 0)
            if (v > 2) { out.add(raw); continue }
            val key = obj.optString("key", "")
            val parsed = KnowledgeCardKey.parse(key)
            if (parsed !is KnowledgeCardKey.Parsed.Sentence) { out.add(raw); continue }
            val info = articles[parsed.articleId] ?: run { out.add(raw); continue }
            val newKey = info.plan.oldToNew[key] ?: run { out.add(raw); continue }
            obj.put("key", newKey)
            obj.put("v", 3)
            out.add(obj.toString())
            changed++
        }
        if (changed == 0) return original to 0
        val joined = out.joinToString("\n") + if (original.endsWith("\n") && out.isNotEmpty()) "\n" else ""
        return joined to changed
    }
}
