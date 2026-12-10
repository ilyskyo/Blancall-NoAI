// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.algorithm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 知识卡片键的格式契约：磁盘上的老键必须逐字节保持可解析。
 *
 * 这些断言是“数据不迁移”的前提：只要这里全绿，换实现不会让用户的 FSRS 进度失联。
 */
class KnowledgeCardKeyTest {

    @Test
    fun `句子卡键可往返且能解析文章`() {
        val key = KnowledgeCardKey.sentence(42L, "ab12cd34ef56ab78")
        assertEquals("s:42:ab12cd34ef56ab78", key)
        val parsed = KnowledgeCardKey.parse(key)
        assertTrue(parsed is KnowledgeCardKey.Parsed.Sentence)
        assertEquals(42L, KnowledgeCardKey.articleIdOf(key))
    }

    @Test
    fun `问答卡键可往返且不冒充句子卡`() {
        val key = KnowledgeCardKey.qa(1_000_000_000_123L)
        assertEquals("s:-1000000000123:custom", key)
        assertTrue(KnowledgeCardKey.isQa(key))
        assertNull(KnowledgeCardKey.articleIdOf(key))
        assertEquals(1_000_000_000_123L, KnowledgeCardKey.qaCardId(key))
    }

    @Test
    fun `正数加 custom 不猜意图`() {
        val dirty = "s:5:custom"
        assertTrue(KnowledgeCardKey.parse(dirty) is KnowledgeCardKey.Parsed.Unknown)
        assertFalse(KnowledgeCardKey.isQa(dirty))
        // 历史配置校验曾把它当“形似句子键”，这里保持宽容以免静默丢卡
        assertTrue(KnowledgeCardKey.isSentenceShape(dirty))
    }

    @Test
    fun `负数非 custom 与非卡命名空间都归为未知`() {
        assertTrue(KnowledgeCardKey.parse("s:-5:abc") is KnowledgeCardKey.Parsed.Unknown)
        assertTrue(KnowledgeCardKey.parse("custom:1") is KnowledgeCardKey.Parsed.Unknown)
        assertTrue(KnowledgeCardKey.parse("s:1") is KnowledgeCardKey.Parsed.Unknown)
    }

    @Test
    fun `畸形键不抛异常`() {
        listOf("", "s:", "s:::", "s:abc:def", "s:1:", "x:1:2").forEach {
            assertNull(KnowledgeCardKey.articleIdOf(it))
            assertFalse(KnowledgeCardKey.isQa(it))
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun `非正数问答卡 id 拒绝生成`() {
        KnowledgeCardKey.qa(0L)
    }
}
