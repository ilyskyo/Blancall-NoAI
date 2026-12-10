// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.algorithm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** 问答默写会话聚合的纯逻辑测试。 */
class QaDictationScoringTest {

    private fun outcome(
        cardId: Long,
        answer: String,
        input: String,
        articleId: Long = 1L,
    ): QaDictationScoring.CardOutcome {
        val clauses = BlancallGenerator.splitDictationClauses(answer)
        val check = AnswerChecker.checkDictation(clauses, input)
        val sim = DictationScorer.score(answer, input)
        return QaDictationScoring.CardOutcome(
            cardId = cardId,
            articleId = articleId,
            cardIndex = 0,
            check = check,
            similarity = sim,
            clauseCount = clauses.size,
        )
    }

    @Test
    fun `单卡全对时正确数等于分句数`() {
        val o = outcome(1L, "床前明月光，疑是地上霜。", "床前明月光，疑是地上霜。")
        val summary = QaDictationScoring.summarize(listOf(o))
        assertEquals(2, summary.totalClauses)
        assertEquals(2, summary.correctCount)
        assertTrue(summary.similarity > 0.99f)
        assertTrue(summary.overallScore > 0.99f)
    }

    @Test
    fun `多卡只在会话末尾 floor 一次`() {
        // 每张卡 0.6 分、1 个分句：逐卡 floor 会得到 0+0，正确口径应为 floor(1.2)=1
        val check = AnswerChecker.DictationCheckResult(emptyList(), 0.6f, 0.6f, 0.6f, 0.6f)
        val a = QaDictationScoring.CardOutcome(1L, 1L, 0, check, 0.6f, 1)
        val b = QaDictationScoring.CardOutcome(2L, 1L, 1, check, 0.6f, 1)
        val summary = QaDictationScoring.summarize(listOf(a, b))
        assertEquals(2, summary.totalClauses)
        assertEquals(1, summary.correctCount)
        assertEquals(0.6f, summary.accuracy, 0.0001f)
        assertEquals(0.6f, summary.similarity, 0.0001f)
        assertEquals(0.6f, summary.overallScore, 0.0001f)
    }

    @Test
    fun `空结果返回全零`() {
        val summary = QaDictationScoring.summarize(emptyList())
        assertEquals(0, summary.totalClauses)
        assertEquals(0, summary.correctCount)
        assertEquals(0f, summary.similarity, 0.0001f)
    }

    @Test
    fun `合并错题时跨卡偏移不冲突`() {
        val a = outcome(1L, "甲乙。", "甲丙。")
        val b = outcome(2L, "丁戊。", "")
        val clauses = mapOf(1L to listOf("甲乙。"), 2L to listOf("丁戊。"))
        val merged = QaDictationScoring.mergeMistakes(listOf(a, b), clauses)
        assertTrue(merged.isNotEmpty())
        assertEquals(merged.map { it.blankIndex }.sorted(), merged.map { it.blankIndex })
        assertEquals(merged.map { it.blankIndex }.distinct().size, merged.size)
        assertTrue(merged.all { it.sentenceText.isEmpty() && it.sentenceIndex == -1 })
        assertTrue(merged.all { it.articleId == 1L })
    }

    @Test
    fun `分句函数与反向默写生成结果一致`() {
        val text = "甲，乙。丙；丁！戊"
        val expected = BlancallGenerator.generateDictation(text).clauses
        assertEquals(expected, BlancallGenerator.splitDictationClauses(text))
    }

    @Test
    fun `相似度权重按分句数加权`() {
        val longCheck = AnswerChecker.DictationCheckResult(emptyList(), 1f, 1f, 1f, 1f)
        val shortCheck = AnswerChecker.DictationCheckResult(emptyList(), 0f, 0f, 0f, 0f)
        val long = QaDictationScoring.CardOutcome(1L, 1L, 0, longCheck, 1f, 3)
        val short = QaDictationScoring.CardOutcome(2L, 1L, 1, shortCheck, 0f, 1)
        val summary = QaDictationScoring.summarize(listOf(long, short))
        assertEquals(4, summary.totalClauses)
        assertEquals(3, summary.correctCount)
        assertTrue(abs(summary.similarity - 0.75f) < 0.0001f)
        assertTrue(abs(summary.accuracy - 0.75f) < 0.0001f)
    }
}
