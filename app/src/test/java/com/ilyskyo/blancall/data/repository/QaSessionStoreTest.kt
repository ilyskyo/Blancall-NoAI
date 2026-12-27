// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.data.repository

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * 问答默写会话存档（`qa_session.json`）的读写守卫。
 *
 * 这份文件唯一的用途是「进程被杀之后能接着练」，所以它有两件事必须做对：
 * ① 写出去的东西能原样读回来（含作答原文与已累计时长）；
 * ② 读不回来的东西必须**返回 null 而不是抛异常、更不能半截生效** ——
 *    恢复一半的会话会让用户看到一串点不开的空题，比没有存档还糟。
 */
class QaSessionStoreTest {

    private fun newStore(name: String): Pair<QaSessionStore, File> {
        val dir = Files.createTempDirectory("blancall-qa-session-$name").toFile()
        return QaSessionStore.getInstance(dir) to dir
    }

    private fun session(
        queue: List<Long> = listOf(11L, 12L),
        inputs: Map<Long, String> = mapOf(11L to "钙离子", 12L to "光反应"),
        elapsedMs: Long = 65_000L,
    ) = QaSessionStore.Session(
        articleIds = listOf(7L),
        cards = listOf(
            QaSessionStore.Card(11L, 7L, "植物细胞里储存 Ca²⁺ 的细胞器？", "液泡", true),
            QaSessionStore.Card(12L, 7L, "光合作用中释放氧气的过程？", "光反应", true),
            QaSessionStore.Card(13L, 0L, "通用卡问题", "通用卡答案", false),
        ),
        queue = queue,
        inputs = inputs,
        elapsedMs = elapsedMs,
    )

    @Test
    fun `写入后能原样读回`() {
        val (store, dir) = newStore("roundtrip")
        store.write(session())

        val restored = store.read()
        assertNotNull(restored)
        requireNotNull(restored)
        assertEquals(listOf(7L), restored.articleIds)
        assertEquals(listOf(11L, 12L), restored.queue)
        assertEquals(3, restored.cards.size)
        assertEquals("液泡", restored.cards[0].answer)
        assertFalse(restored.cards[2].articleScoped)
        assertEquals(mapOf(11L to "钙离子", 12L to "光反应"), restored.inputs)
        assertEquals(65_000L, restored.elapsedMs)
        // 派生字段：解锁进度要用它显示「已提交 X / Y」
        assertEquals(2, restored.total)
        assertEquals(2, restored.done)
        assertTrue(File(dir, "qa_session.json").isFile)
    }

    @Test
    fun `部分提交时只记已答的卡`() {
        val (store, _) = newStore("partial")
        store.write(session(inputs = mapOf(11L to "钙离子")))
        val restored = store.read()
        assertNotNull(restored)
        requireNotNull(restored)
        assertEquals(2, restored.total)
        assertEquals(1, restored.done)
        assertNull(restored.inputs[12L])
    }

    @Test
    fun `没有存档时返回null`() {
        val (store, _) = newStore("absent")
        assertNull(store.read())
    }

    @Test
    fun `损坏的json返回null且不抛异常`() {
        val (store, dir) = newStore("broken")
        File(dir, "qa_session.json").writeText("{ 这不是 json")
        assertNull(store.read())
    }

    @Test
    fun `版本不认识的存档一律不认`() {
        val (store, dir) = newStore("version")
        val root = JSONObject()
            .put("version", 999)
            .put("articleIds", JSONArray().put(7L))
            .put("queue", JSONArray().put(11L))
            .put("cards", JSONArray().put(JSONObject().put("id", 11L).put("answer", "液泡")))
        File(dir, "qa_session.json").writeText(root.toString())
        assertNull(store.read())
    }

    @Test
    fun `队列里的卡在快照里找不到就整份不认`() {
        val (store, dir) = newStore("dangling")
        val root = JSONObject()
            .put("version", 1)
            .put("queue", JSONArray().put(11L).put(404L))
            .put("cards", JSONArray().put(JSONObject().put("id", 11L).put("answer", "液泡")))
        File(dir, "qa_session.json").writeText(root.toString())
        // 恢复一半 = 一串点不开的空题，宁可从勾选页重来
        assertNull(store.read())
    }

    @Test
    fun `空队列不算有效存档`() {
        val (store, dir) = newStore("empty-queue")
        val root = JSONObject()
            .put("version", 1)
            .put("queue", JSONArray())
            .put("cards", JSONArray().put(JSONObject().put("id", 11L).put("answer", "液泡")))
        File(dir, "qa_session.json").writeText(root.toString())
        assertNull(store.read())
    }

    @Test
    fun `未知卡片的作答原文被丢掉而不是整份失败`() {
        val (store, dir) = newStore("stray-input")
        val root = JSONObject()
            .put("version", 1)
            .put("queue", JSONArray().put(11L))
            .put("cards", JSONArray().put(JSONObject().put("id", 11L).put("answer", "液泡")))
            .put(
                "inputs",
                JSONArray()
                    .put(JSONObject().put("cardId", 11L).put("input", "液泡"))
                    .put(JSONObject().put("cardId", 999L).put("input", "多余的"))
            )
        File(dir, "qa_session.json").writeText(root.toString())

        val restored = store.read()
        assertNotNull(restored)
        requireNotNull(restored)
        assertEquals(setOf(11L), restored.inputs.keys)
    }

    @Test
    fun `清除会一并删掉伴生文件`() {
        val (store, dir) = newStore("clear")
        store.write(session(elapsedMs = 1_000L))
        val main = File(dir, "qa_session.json")
        assertTrue(main.isFile)
        // 再写一次会轮换出 .bak；clear 之后不该留下任何残留
        store.write(session(elapsedMs = 2_000L))
        assertTrue(File(dir, "qa_session.json.bak").isFile)

        store.clear()
        assertFalse(main.exists())
        assertFalse(File(dir, "qa_session.json.bak").exists())
        assertNull(store.read())
    }

    @Test
    fun `负数时长按零处理`() {
        val (store, dir) = newStore("negative")
        val root = JSONObject()
            .put("version", 1)
            .put("queue", JSONArray().put(11L))
            .put("cards", JSONArray().put(JSONObject().put("id", 11L).put("answer", "液泡")))
            .put("elapsedMs", -5_000L)
        File(dir, "qa_session.json").writeText(root.toString())
        val restored = store.read()
        assertNotNull(restored)
        requireNotNull(restored)
        assertEquals(0L, restored.elapsedMs)
    }
}
