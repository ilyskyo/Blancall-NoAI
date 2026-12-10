// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.algorithm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 到期口径的唯一真相：首页「还有 N 张」、桌面组件、通知都必须得到同一组数字。
 *
 * 这些用例刻意覆盖此前三份实现各自漏掉的分支（配置卡、问答卡归属、暂停、未学新卡）。
 */
class KnowledgeCardDueTest {

    private val now = 1_700_000_000_000L
    private val sentenceDue = KnowledgeCardKey.sentence(7L, "abc123")
    private val qaDue = KnowledgeCardKey.qa(9L)

    private fun state(due: Long, reviewCount: Int = 1) =
        FsrsEngine.CardState(due = due, reviewCount = reviewCount)

    private fun scope(
        articles: Set<Long> = setOf(7L, 8L),
        paused: Set<Long> = emptySet(),
        configured: Set<Long> = emptySet(),
        cardArticleIds: Map<String, Long> = emptyMap(),
    ) = KnowledgeCardDue.Scope(articles, paused, configured, cardArticleIds)

    @Test
    fun `句子卡按键归属并计入到期`() {
        val states = mapOf(sentenceDue to state(now - 1))
        assertEquals(1, KnowledgeCardDue.count(states, now, scope()))
    }

    @Test
    fun `问答卡必须靠配置映射归属`() {
        val states = mapOf(qaDue to state(now - 1))
        assertEquals(0, KnowledgeCardDue.count(states, now, scope()))
        assertEquals(1, KnowledgeCardDue.count(states, now, scope(cardArticleIds = mapOf(qaDue to 8L))))
    }

    @Test
    fun `已删文章、暂停文章与未学新卡都不算到期`() {
        val deleted = KnowledgeCardKey.sentence(99L, "x")
        val paused = KnowledgeCardKey.sentence(8L, "y")
        val states = mapOf(
            deleted to state(now - 1),
            paused to state(now - 1),
            KnowledgeCardKey.sentence(7L, "new") to state(now - 1, reviewCount = 0),
        )
        assertEquals(0, KnowledgeCardDue.count(states, now, scope(paused = setOf(8L))))
    }

    @Test
    fun `有当前配置的文章只认配置里的卡`() {
        val legacy = KnowledgeCardKey.sentence(7L, "legacy")
        val configuredCard = KnowledgeCardKey.sentence(7L, "current")
        val states = mapOf(
            legacy to state(now - 1),
            configuredCard to state(now - 1),
        )
        val s = scope(
            configured = setOf(7L),
            cardArticleIds = mapOf(configuredCard to 7L),
        )
        assertEquals(1, KnowledgeCardDue.count(states, now, s))
        assertFalse(KnowledgeCardDue.isDue(legacy, states.getValue(legacy), now, s))
        assertTrue(KnowledgeCardDue.isDue(configuredCard, states.getValue(configuredCard), now, s))
    }

    @Test
    fun `未来到期不计入但保留在候选里供分钟 tick 使用`() {
        val future = KnowledgeCardKey.sentence(7L, "future")
        val states = mapOf(future to state(now + 60_000))
        assertEquals(0, KnowledgeCardDue.count(states, now, scope()))
        assertEquals(1, KnowledgeCardDue.collectAll(states, scope()).size)
        assertEquals(1, KnowledgeCardDue.collect(states, now + 60_000, scope()).size)
    }

    @Test
    fun `排除今日卡得到首页口径`() {
        val other = KnowledgeCardKey.sentence(8L, "other")
        val states = mapOf(sentenceDue to state(now - 1), other to state(now - 1))
        assertEquals(2, KnowledgeCardDue.count(states, now, scope()))
        assertEquals(1, KnowledgeCardDue.count(states, now, scope(), excludedKey = sentenceDue))
    }

    @Test
    fun `非知识卡片键不参与统计`() {
        val states = mapOf("custom:7" to state(now - 1), "s:7" to state(now - 1))
        assertEquals(0, KnowledgeCardDue.count(states, now, scope()))
    }
}
