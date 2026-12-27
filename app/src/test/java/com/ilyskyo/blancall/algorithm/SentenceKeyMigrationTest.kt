// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.algorithm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 旧碎片键 → 新规范句键的映射与状态合并纯函数测试。 */
class SentenceKeyMigrationTest {

    @Test
    fun `旧两碎片归到同一新句且未变句键保持不变`() {
        val content = "稳定句。①由细胞膜包裹并由细胞\n和细胞产物构成；\n②由细胞质构成。"
        val legacy = SentenceSplitter.splitWithPositions(content, treatNewlineAsSentence = true)
        val oldKeys = legacy.map { SentenceSelector.sentenceKey(5L, it.text) }.toSet()
        val plan = SentenceKeyMigration.plan(5L, content, oldKeys)

        val unchangedOld = SentenceSelector.sentenceKey(5L, "稳定句。")
        assertEquals(unchangedOld, plan.oldToNew[unchangedOld])

        val mergedKeys = plan.newToOldKeys.entries.filter { it.value.size == 2 }
        assertEquals(1, mergedKeys.size)
        val newKey = mergedKeys.first().key
        assertTrue(plan.canonicalTextByKey[newKey]!!.contains("并由细胞和细胞产物构成；"))
        assertEquals(2, mergedKeys.first().value.size)
        assertTrue(plan.unmappedOldKeys.isEmpty())
    }

    @Test
    fun `重复句同文本只合并一次且不重复累计`() {
        val content = "重复句。中间句。重复句。"
        val legacy = SentenceSplitter.splitWithPositions(content, treatNewlineAsSentence = true)
        val keys = legacy.map { SentenceSelector.sentenceKey(9L, it.text) }.toSet()
        val plan = SentenceKeyMigration.plan(9L, content, keys)
        val repeatKey = SentenceSelector.sentenceKey(9L, "重复句。")
        assertTrue(plan.oldToNew[repeatKey] == repeatKey)
    }

    @Test
    fun `无法对应的旧键进入未映射列表不瞎猜`() {
        val content = "一句。两句。"
        val keys = setOf(
            SentenceSelector.sentenceKey(3L, "一句。"),
            SentenceSelector.sentenceKey(3L, "文章里早就不存在的老句子。"),
        )
        val plan = SentenceKeyMigration.plan(3L, content, keys)
        assertEquals(listOf(SentenceSelector.sentenceKey(3L, "文章里早就不存在的老句子。")), plan.unmappedOldKeys)
    }

    @Test
    fun `合并策略取最新主状态且次数前缀相加`() {
        val a = FsrsEngine.CardState(difficulty = 3.0, stability = 1.0, due = 100, lastReview = 10, reviewCount = 1, lapses = 0, lastRating = "HARD")
        val b = FsrsEngine.CardState(difficulty = 7.0, stability = 4.0, due = 900, lastReview = 50, reviewCount = 3, lapses = 2, lastRating = "GOOD")
        val merged = SentenceKeyMigration.mergeStates(listOf("s:1:a" to a, "s:1:b" to b))
        assertEquals(b.difficulty, merged.difficulty, 0.0)
        assertEquals(b.stability, merged.stability, 0.0)
        assertEquals(900, merged.due)
        assertEquals(50, merged.lastReview)
        assertEquals("GOOD", merged.lastRating)
        assertEquals(4, merged.reviewCount)
        assertEquals(2, merged.lapses)
    }

    @Test
    fun `合并同 lastReview 时按 reviewCount 与 stability 再按 key 决胜`() {
        val a = FsrsEngine.CardState(stability = 2.0, due = 1, lastReview = 100, reviewCount = 2)
        val b = FsrsEngine.CardState(stability = 5.0, due = 2, lastReview = 100, reviewCount = 2)
        val merged = SentenceKeyMigration.mergeStates(listOf("s:1:b" to b, "s:1:a" to a))
        assertEquals(5.0, merged.stability, 0.0)
        assertEquals(2, merged.due)
    }

    @Test
    fun `合并幂等且输入顺序无关`() {
        val a = FsrsEngine.CardState(stability = 1.0, due = 1, lastReview = 10, reviewCount = 1)
        val b = FsrsEngine.CardState(stability = 2.0, due = 2, lastReview = 20, reviewCount = 2, lapses = 1)
        val m1 = SentenceKeyMigration.mergeStates(listOf("k1" to a, "k2" to b))
        val m2 = SentenceKeyMigration.mergeStates(listOf("k2" to b, "k1" to a))
        val again = SentenceKeyMigration.mergeStates(listOf("k" to m1))
        assertEquals(m1, m2)
        assertEquals(m1, again)
    }
}
