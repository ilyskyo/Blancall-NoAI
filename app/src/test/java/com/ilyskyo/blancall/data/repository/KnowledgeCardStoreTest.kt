// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.data.repository

import com.ilyskyo.blancall.data.model.KnowledgeCardKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * [KnowledgeCardStore] 磁盘往返测试（JVM 版 org.json + 临时目录）。
 * 单例与目录经 [KnowledgeCardTestDir] 全测试进程共享；各用例自带 date 前缀隔离，互不依赖执行顺序。
 *
 * 覆盖：往返序列化、同日幂等（setTodayIfAbsent）、按文章清理、损坏文件降级（不抛异常、可重抽）。
 */
class KnowledgeCardStoreTest {

    companion object {
        private val dir = KnowledgeCardTestDir.dir
        private val store = KnowledgeCardTestDir.store
    }

    private fun snapshot(
        date: String,
        key: String = "s:12:ab12cd34ef56ab78",
        articleId: Long = 12,
        text: String = "春眠不觉晓，处处闻啼鸟。",
    ) = KnowledgeCardStore.Snapshot(
        date = date,
        key = key,
        articleId = articleId,
        text = text,
        start = 0,
        end = text.length,
        title = "春晓",
    )

    @Test
    fun `save new then read back round trip`() {
        val s = snapshot("2026-01-01")
        val saved = store.setTodayIfAbsent(s.date, s)
        assertEquals(s, saved)
        assertEquals(s, store.today())
    }

    @Test
    fun `setTodayIfAbsent 同日幂等保留首个快照`() {
        val first = snapshot("2026-02-02", text = "第一个句子内容。")
        val second = snapshot("2026-02-02", key = "s:12:ffffffffffffffff", text = "第二个句子内容。")
        val saved1 = store.setTodayIfAbsent(first.date, first)
        val saved2 = store.setTodayIfAbsent(second.date, second)
        assertEquals(first, saved1)
        assertEquals(first, saved2)
        assertEquals(first, store.today())
    }

    @Test
    fun `clearIfArticle 仅清理归属文章的快照`() {
        val s = snapshot("2026-03-03", articleId = 77)
        store.setTodayIfAbsent(s.date, s)
        store.clearIfArticle(78)
        assertNotNull("非归属文章不应清理", store.today())
        store.clearIfArticle(77)
        assertNull(store.today())
    }

    @Test
    fun `损坏文件读取返回 null 且可重新抽句写盘`() {
        val file = java.io.File(dir, "knowledge_card.json")
        file.writeText("{ 这不是合法 JSON")
        assertNull(store.today())
        val s = snapshot("2026-04-04")
        store.setTodayIfAbsent(s.date, s)
        assertEquals(s, store.today())
    }

    @Test
    fun `问答卡快照的卡型与问题往返保留`() {
        val s = snapshot(
            "2026-05-05",
            key = "s:-1000000000001:custom",
            text = "答案内容",
        ).copy(kind = KnowledgeCardKind.QA, question = "问题内容？")
        store.setTodayIfAbsent(s.date, s)
        assertEquals(s, store.today())
    }

    @Test
    fun `replaceToday 覆盖同日快照`() {
        val first = snapshot("2026-06-06", text = "旧句子内容。")
        store.setTodayIfAbsent(first.date, first)
        val replacement = snapshot(
            "2026-06-06",
            key = "s:-1000000000002:custom",
            text = "新答案",
        ).copy(kind = KnowledgeCardKind.QA, question = "新问题？")
        store.replaceToday(replacement)
        assertEquals(replacement, store.today())
    }

    @Test
    fun `旧快照无卡型字段时按句子卡片读取`() {
        val file = java.io.File(dir, "knowledge_card.json")
        file.writeText(
            """{"version":1,"date":"2026-07-07","key":"s:12:ab12cd34ef56ab78",""" +
                """"articleId":12,"text":"春眠不觉晓，处处闻啼鸟。","start":0,"end":11,"title":"春晓"}"""
        )
        val read = store.today()
        assertEquals("2026-07-07", read?.date)
        assertEquals(KnowledgeCardKind.SENTENCE, read?.kind)
        assertNull(read?.question)
    }
}
