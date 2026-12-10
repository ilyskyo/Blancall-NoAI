// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.ui.statistics

import com.ilyskyo.blancall.data.model.PracticeRecord
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/**
 * 全量统计口径测试。
 *
 * 这段聚合原先藏在 OverviewScreen 的 remember 里，只能靠肉眼看页面验证；搬成纯函数后，
 * 用三条记录就能锁住几个最容易改错的约定：跨文练习计入总量但不算覆盖文章、近 7 天按
 * 日历天切分、错误类型走归并后的桶。
 */
class OverviewStatsTest {

    private val today: LocalDate = LocalDate.of(2026, 12, 7)

    private fun millisAt(daysAgo: Long): Long =
        today.minusDays(daysAgo).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    @Test
    fun `跨文练习计入总量但不计入覆盖文章`() {
        val records = listOf(
            record(articleId = 1, mode = "SENTENCE", blanks = 10, correct = 8, daysAgo = 0, duration = 1000),
            record(articleId = 1, mode = "WORD", blanks = 5, correct = 5, daysAgo = 10, duration = 2000),
            record(articleId = -1, mode = "SENTENCE", blanks = 4, correct = 2, daysAgo = 0, duration = 500),
        )
        val stats = computeOverviewStats(records, today, emptyMap<String, Int>() to 0)

        assertEquals(3, stats.totalPractices)
        assertEquals(15, stats.totalCorrect)
        assertEquals(19, stats.totalBlanks)
        assertEquals(15f / 19f, stats.overallRate, 0.0001f)
        assertEquals("articleId=-1 是跨文练习，不能算作覆盖文章", 1, stats.articleCount)
        assertEquals(2, stats.sentenceCount)
        assertEquals(1, stats.wordCount)
        assertEquals(0, stats.reverseCount)
        assertEquals(3500L, stats.totalDuration)
    }

    @Test
    fun `近七天按日历天切分而不是滚动毫秒`() {
        val records = listOf(
            record(articleId = 1, mode = "SENTENCE", blanks = 10, correct = 8, daysAgo = 0),
            record(articleId = 1, mode = "WORD", blanks = 5, correct = 5, daysAgo = 10),
        )
        val stats = computeOverviewStats(records, today, emptyMap<String, Int>() to 0)

        assertEquals(1, stats.recentCount)
        assertEquals(1, stats.olderCount)
        assertEquals(0.8f, stats.recentRate, 0.0001f)
        assertEquals(1f, stats.olderRate, 0.0001f)
    }

    @Test
    fun `错误桶按归并后的类型计数`() {
        val records = listOf(record(articleId = 1, mode = "SENTENCE", blanks = 10, correct = 8))
        val mistakes = mapOf("TYPO" to 2, "MISSING" to 1, "GHOST" to 9) to 3
        val stats = computeOverviewStats(records, today, mistakes)

        assertEquals(2, stats.typoCount)
        assertEquals(1, stats.missingCount)
        assertEquals(3, stats.totalMistakes)
        assertEquals("聚合表之外的键不能偷偷计入总数", 3, stats.totalMistakes)
    }

    @Test
    fun `今日次数与每日数组同源`() {
        val records = listOf(
            record(articleId = 1, mode = "SENTENCE", blanks = 1, correct = 1, daysAgo = 0),
            record(articleId = 1, mode = "SENTENCE", blanks = 1, correct = 0, daysAgo = 0),
            record(articleId = 1, mode = "SENTENCE", blanks = 1, correct = 1, daysAgo = 1),
        )
        val stats = computeOverviewStats(records, today, emptyMap<String, Int>() to 0)

        assertEquals(84, stats.dailyCounts.size)
        assertEquals(2, stats.todayCount)
        assertEquals(2, stats.dailyCounts.last())
        assertEquals(1, stats.dailyCounts[stats.dailyCounts.size - 2])
    }

    private fun record(
        articleId: Long,
        mode: String,
        blanks: Int,
        correct: Int,
        daysAgo: Long = 0,
        duration: Long = 0,
    ) = PracticeRecord(
        articleId = articleId,
        mode = mode,
        totalBlanks = blanks,
        correctCount = correct,
        timestamp = millisAt(daysAgo),
        duration = duration,
    )
}
