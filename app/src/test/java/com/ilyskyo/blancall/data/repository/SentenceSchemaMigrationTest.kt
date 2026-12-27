// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.data.repository

import com.ilyskyo.blancall.algorithm.ContentFingerprint
import com.ilyskyo.blancall.algorithm.KnowledgeCardKey
import com.ilyskyo.blancall.algorithm.SentenceSelector
import com.ilyskyo.blancall.algorithm.SentenceSplitter
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** 规范句 schema 一次性迁移的端到端（临时目录）测试。 */
class SentenceSchemaMigrationTest {

    private val content = "①由细胞膜包裹并由细胞\n和细胞产物构成；\n②由细胞质构成。"
    private val canonicalSentences = listOf("①由细胞膜包裹并由细胞和细胞产物构成；", "②由细胞质构成。")

    private fun writeLegacyFixture(dir: File): Map<String, String> {
        val articleId = 7L
        File(dir, "articles.json").writeText(
            JSONArray().put(
                JSONObject().put("id", articleId).put("title", "细胞").put("content", content)
            ).toString()
        )
        val legacy = SentenceSplitter.splitWithPositions(content, treatNewlineAsSentence = true)
        val k0 = SentenceSelector.sentenceKey(articleId, legacy[0].text) // ①...
        val k1 = SentenceSelector.sentenceKey(articleId, legacy[1].text) // 和细胞...
        val k2 = SentenceSelector.sentenceKey(articleId, legacy[2].text) // ②...
        val canonicalNewKey = SentenceSelector.sentenceKey(articleId, canonicalSentences[0])
        val qaKey = KnowledgeCardKey.qa(1_000_000_000_005L)

        File(dir, "fsrs_state.json").writeText(
            JSONObject()
                .put("version", 3)
                .put("7", JSONObject().put("difficulty", 5.0).put("stability", 10.0).put("due", 1).put("lastReview", 1).put("reviewCount", 9).put("lapses", 0))
                .put(
                    k0,
                    JSONObject()
                        .put("difficulty", 3.0).put("stability", 1.0).put("due", 100)
                        .put("lastReview", 10).put("reviewCount", 1).put("lapses", 0).put("lastRating", "HARD")
                )
                .put(
                    k1,
                    JSONObject()
                        .put("difficulty", 7.0).put("stability", 4.0).put("due", 900)
                        .put("lastReview", 50).put("reviewCount", 3).put("lapses", 2).put("lastRating", "GOOD")
                )
                .put(k2, JSONObject().put("difficulty", 4.0).put("stability", 2.0).put("due", 200).put("lastReview", 20).put("reviewCount", 1).put("lapses", 0))
                .put(
                    SentenceSelector.sentenceKey(articleId, "文章里已不存在的旧句子。"),
                    JSONObject().put("difficulty", 1.0).put("stability", 1.0).put("due", 1).put("lastReview", 1).put("reviewCount", 1)
                )
                .put(qaKey, JSONObject().put("difficulty", 2.0).put("stability", 1.0).put("due", 1).put("lastReview", 1).put("reviewCount", 1))
                .toString()
        )

        File(dir, "knowledge_card_configs.json").writeText(
            JSONObject().put("version", 1).put(
                "articles",
                JSONObject().put(
                    "7",
                    JSONObject()
                        .put("selectedId", 1)
                        .put(
                            "configs",
                            JSONArray().put(
                                JSONObject()
                                    .put("id", 1).put("name", "配置1").put("createdAt", 1)
                                    .put(
                                        "entries",
                                        JSONArray()
                                            // 自动答案的碎片条目
                                            .put(JSONObject().put("type", "builtin").put("key", k0).put("question", "").put("answer", legacy[0].text))
                                            // 同组第二碎片：答案被用户改过（带提示），应保留用户答案
                                            .put(JSONObject().put("type", "builtin").put("key", k1).put("question", "用户提示").put("answer", "用户改写的答案"))
                                            .put(JSONObject().put("type", "custom").put("key", qaKey).put("question", "问").put("answer", "答"))
                                    )
                            )
                        )
                )
            ).toString()
        )

        val hash = ContentFingerprint.md5Hex(content)
        File(dir, "custom_cloze.json").writeText(
            JSONObject().put("version", 1).put(
                "articles",
                JSONObject().put(
                    "7",
                    JSONArray().put(
                        JSONObject()
                            .put("id", 1).put("name", "挖空").put("createdAt", 1).put("mode", "WORD")
                            .put("levels", JSONArray().put(0).put(1).put(0))
                            .put("contentHash", hash)
                            .put(
                                "blanks",
                                JSONArray()
                                    // 旧 span 1 的「和」：应映射到新句 0 对应偏移
                                    .put(JSONObject().put("s", 1).put("a", 0).put("b", 1))
                                    // 旧 span 2 的「细胞」：应映射到新句 1
                                    .put(JSONObject().put("s", 2).put("a", 2).put("b", 4))
                            )
                    )
                )
            ).toString()
        )

        File(dir, "fsrs_reviews.jsonl").writeText(
            listOf(
                JSONObject().put("v", 2).put("key", k0).put("ts", 10).put("rating", 3).put("elapsedMs", 0).put("d", 3).put("s", 1).put("due", 100).put("reps", 1).put("lapses", 0).toString(),
                JSONObject().put("v", 2).put("key", k1).put("ts", 50).put("rating", 3).put("elapsedMs", 40).put("d", 7).put("s", 4).put("due", 900).put("reps", 3).put("lapses", 2).toString(),
            ).joinToString("\n") + "\n"
        )
        File(dir, "practice_state_7.json").writeText(
            JSONObject().put("articleId", 7).put("mode", "SENTENCE").put("clozeJson", "{}").toString()
        )
        return mapOf("k0" to k0, "k1" to k1, "k2" to k2, "new" to canonicalNewKey, "qa" to qaKey)
    }

    @Test
    fun `一次迁移重写四类文件并可幂等重跑`() {
        val dir = Files.createTempDirectory("blancall-sentence-migration").toFile()
        val keys = writeLegacyFixture(dir)
        val report = SentenceSchemaMigration.migrateIfNeeded(dir)
        assertTrue(report.error ?: "", report.migrated)
        assertEquals(3, report.mappedKeys)
        assertEquals(1, report.mergedGroups)
        assertEquals(1, report.unmappedKeys)

        // 备份目录存在且包含迁移前文件
        val backupRoot = File(dir, "sentence_migration")
        assertTrue(backupRoot.isDirectory)
        val backup = backupRoot.listFiles()!!.first { it.isDirectory }
        assertTrue(File(backup, "fsrs_state.json").isFile)
        assertTrue(File(backup, "custom_cloze.json").isFile)
        assertTrue(File(backup, "practice_state_7.json").isFile)

        // FSRS：合并后主状态取最新(lastReview=50)，次数 1+3 相加；未变键保留；旧键消失；QA 不动
        val fsrs = JSONObject(File(dir, "fsrs_state.json").readText())
        assertEquals(4, fsrs.getInt("version"))
        assertEquals(2, fsrs.getInt("sentenceKeySchema"))
        val state = fsrs.getJSONObject(keys["new"]!!)
        assertEquals(50L, state.getLong("lastReview"))
        assertEquals(900L, state.getLong("due"))
        assertEquals(4, state.getInt("reviewCount"))
        assertEquals(2, state.getInt("lapses"))
        assertEquals("GOOD", state.getString("lastRating"))
        assertFalse(fsrs.has(keys["k0"]!!))
        assertFalse(fsrs.has(keys["k1"]!!))
        assertTrue(fsrs.has(keys["k2"]!!))
        assertTrue(fsrs.has(keys["qa"]!!))
        assertTrue(fsrs.has("7"))

        // 配置：两碎片合并到一条，保留用户改写答案与提示；CUSTOM 未动
        val cfg = JSONObject(File(dir, "knowledge_card_configs.json").readText())
        assertEquals(2, cfg.getInt("version"))
        val entries = cfg.getJSONObject("articles").getJSONObject("7")
            .getJSONArray("configs").getJSONObject(0).getJSONArray("entries")
        assertEquals(2, entries.length())
        val builtin = entries.getJSONObject(0)
        assertEquals(keys["new"], builtin.getString("key"))
        assertEquals("用户提示", builtin.getString("question"))
        assertEquals("用户改写的答案", builtin.getString("answer"))
        assertEquals("custom", entries.getJSONObject(1).getString("type"))
        assertEquals(keys["qa"], entries.getJSONObject(1).getString("key"))

        // 挖空：旧句 1「和」映射到新句 0 对应偏移；旧句 2「细胞」映射到新句 1 偏移 1..3；levels 取最大
        val cloze = JSONObject(File(dir, "custom_cloze.json").readText())
        assertEquals(2, cloze.getInt("version"))
        val c0 = cloze.getJSONObject("articles").getJSONArray("7").getJSONObject(0)
        val newSentences = SentenceSplitter.split(content)
        assertEquals(canonicalSentences, newSentences)
        val b0 = c0.getJSONArray("blanks").getJSONObject(0)
        assertEquals(0, b0.getInt("s"))
        assertEquals("和", newSentences[0].substring(b0.getInt("a"), b0.getInt("b")))
        val b1 = c0.getJSONArray("blanks").getJSONObject(1)
        assertEquals(1, b1.getInt("s"))
        assertEquals("细胞", newSentences[1].substring(b1.getInt("a"), b1.getInt("b")))
        assertEquals(2, c0.getJSONArray("levels").length())
        assertEquals(1, c0.getJSONArray("levels").getInt(0))
        assertEquals(ContentFingerprint.md5Hex(content), c0.getString("contentHash"))

        // 复习日志：旧键改写为 v3 新键
        val lines = File(dir, "fsrs_reviews.jsonl").readLines().filter { it.isNotBlank() }
        val l0 = JSONObject(lines[0])
        assertEquals(3, l0.getInt("v"))
        assertEquals(keys["new"], l0.getString("key"))
        assertEquals(10L, l0.getLong("ts"))

        // 进行中现场已移入备份
        assertFalse(File(dir, "practice_state_7.json").exists())

        // 幂等重跑：不再迁移，文件字节不变
        val snapshot = listOf("fsrs_state.json", "knowledge_card_configs.json", "custom_cloze.json", "fsrs_reviews.jsonl")
            .associateWith { File(dir, it).readText() }
        val second = SentenceSchemaMigration.migrateIfNeeded(dir)
        assertFalse(second.migrated)
        for ((name, text) in snapshot) assertEquals(name, text, File(dir, name).readText())
    }

    @Test
    fun `失配 contentHash 的挖空保留旧 hash 以便继续提示`() {
        val dir = Files.createTempDirectory("blancall-sentence-migration-hash").toFile()
        writeLegacyFixture(dir)
        val f = File(dir, "custom_cloze.json")
        val root = JSONObject(f.readText())
        val c0 = root.getJSONObject("articles").getJSONArray("7").getJSONObject(0)
        c0.put("contentHash", "deadbeef")
        f.writeText(root.toString())
        SentenceSchemaMigration.migrateIfNeeded(dir)
        val after = JSONObject(f.readText()).getJSONObject("articles").getJSONArray("7").getJSONObject(0)
        assertEquals("deadbeef", after.getString("contentHash"))
        assertEquals(2, after.getJSONArray("blanks").length())
    }

    @Test
    fun `中断后仅部分文件已迁移时重跑得到同一结果`() {
        val goodDir = Files.createTempDirectory("blancall-sentence-migration-full").toFile()
        writeLegacyFixture(goodDir)
        assertTrue(SentenceSchemaMigration.migrateIfNeeded(goodDir).migrated)
        val finalFsrs = File(goodDir, "fsrs_state.json").readText()

        // 模拟进程在写完配置/挖空后、写 fsrs 前被杀：fsrs 仍是旧内容，其它文件已是 schema 2
        val dir = Files.createTempDirectory("blancall-sentence-migration-partial").toFile()
        writeLegacyFixture(dir)
        SentenceSchemaMigration.migrateIfNeeded(dir)
        val backup = File(dir, "sentence_migration").listFiles()!!.first { it.isDirectory }
        File(backup, "fsrs_state.json").copyTo(File(dir, "fsrs_state.json"), overwrite = true)
        val configBefore = File(dir, "knowledge_card_configs.json").readText()
        val clozeBefore = File(dir, "custom_cloze.json").readText()

        val second = SentenceSchemaMigration.migrateIfNeeded(dir)
        assertTrue(second.migrated)
        assertEquals(finalFsrs, File(dir, "fsrs_state.json").readText())
        assertEquals(configBefore, File(dir, "knowledge_card_configs.json").readText())
        assertEquals(clozeBefore, File(dir, "custom_cloze.json").readText())
    }

    @Test
    fun `文章库损坏时中止迁移且不改动任何文件`() {
        val dir = Files.createTempDirectory("blancall-sentence-migration-corrupt").toFile()
        writeLegacyFixture(dir)
        File(dir, "articles.json").writeText("{broken")
        val fsrsBefore = File(dir, "fsrs_state.json").readText()
        val clozeBefore = File(dir, "custom_cloze.json").readText()
        SentenceSchemaMigration.invalidate(dir)
        SentenceSchemaMigration.ensureMigrated(dir)
        assertTrue(SentenceSchemaMigration.isBlocked(dir))
        assertEquals(fsrsBefore, File(dir, "fsrs_state.json").readText())
        assertEquals(clozeBefore, File(dir, "custom_cloze.json").readText())
    }
}
