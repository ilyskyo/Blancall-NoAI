// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.ui.statistics

import com.ilyskyo.blancall.algorithm.DayBucket
import com.ilyskyo.blancall.algorithm.WeaknessMath
import com.ilyskyo.blancall.data.model.PracticeRecord
import com.ilyskyo.blancall.data.model.toErrorType
import java.time.LocalDate

/**
 * 全量统计聚合（纯函数）。
 *
 * 从 OverviewScreen 的 remember 块里搬出来：输入只有记录、今天和错误类型聚合，
 * 输出 OverviewStats，不碰 Compose、不读全局状态，单测可以直接构造记录验证口径。
 */
internal fun computeOverviewStats(
    allRecords: List<PracticeRecord>,
    today: LocalDate,
    mistakeAgg: Pair<Map<String, Int>, Int>,
): OverviewStats {
    val totalPractices = allRecords.size
    val totalCorrect = allRecords.sumOf { it.correctCount }
    val totalBlanks = allRecords.sumOf { it.totalBlanks }
    val overallRate = if (totalBlanks > 0) totalCorrect.toFloat() / totalBlanks else 0f

    val byArticle = allRecords.groupBy { it.articleId }
    // 覆盖文章数不含跨文练习（articleId=-1，无单篇归属）
    val articleCount = byArticle.keys.count { it > 0L }

    // 各模式统计（含反向默写）
    val sentenceRecords = allRecords.filter { it.mode == "SENTENCE" }
    val wordRecords = allRecords.filter { it.mode == "WORD" }
    val reverseRecords = allRecords.filter { it.mode == "REVERSE" }
    val sentenceRate = if (sentenceRecords.sumOf { it.totalBlanks } > 0)
        sentenceRecords.sumOf { it.correctCount }.toFloat() / sentenceRecords.sumOf { it.totalBlanks } else 0f
    val wordRate = if (wordRecords.sumOf { it.totalBlanks } > 0)
        wordRecords.sumOf { it.correctCount }.toFloat() / wordRecords.sumOf { it.totalBlanks } else 0f
    val reverseRate = if (reverseRecords.sumOf { it.totalBlanks } > 0)
        reverseRecords.sumOf { it.correctCount }.toFloat() / reverseRecords.sumOf { it.totalBlanks } else 0f

    // 趋势（最近 7 个**日历天** vs 更早）：分界与热力图、今日次数同源。
    // 旧实现用滚动窗口 `now - 7*86400000`，于是一天里不同时区/夏令时的用户看到的
    // 「最近 7 天」和热力图上那 7 列根本不是同七天。
    val weekStart = DayBucket.startOfLastDays(today, 7)
    val recentRecords = allRecords.filter { it.timestamp >= weekStart }
    val recentCorrect = recentRecords.sumOf { it.correctCount }
    val recentBlanks = recentRecords.sumOf { it.totalBlanks }
    val recentRate = if (recentBlanks > 0) recentCorrect.toFloat() / recentBlanks else 0f
    val olderRecords = allRecords.filter { it.timestamp < weekStart && it.timestamp > 0 }
    val olderCorrect = olderRecords.sumOf { it.correctCount }
    val olderBlanks = olderRecords.sumOf { it.totalBlanks }
    val olderRate = if (olderBlanks > 0) olderCorrect.toFloat() / olderBlanks else 0f

    // 易错文章（正确率最低的 3 篇；不含跨文练习——articleId=-1 无单篇统计页）。
    // 两道门槛都是为了让这张榜说真话：
    // ① 空提交（totalBlanks=0）不进榜 —— 旧实现里 t==0 会算出 rate=0f，而 sortedBy 把 0 排最前，
    //    于是一篇只交过空练习的文章会被判为「最弱」并置顶，用户点进去什么也看不见；
    // ② 填空总数不足 MIN_BLANKS 的样本不进榜 —— 练 1 次得 6/10 与练 30 次得 78/100 混排时，
    //    前者几乎必然占前排，而那只是「刚巧只练了一次」。
    // 排序用收缩后的错误率（先验=整页平均错误率），展示仍用真实累计正确率：
    // 前者只决定谁先上榜，后者是用户练出来的数，不能偷偷改写。
    val overallErrorPrior = 1f - overallRate
    val weakestArticles = byArticle.entries
        .mapNotNull { (articleId, articleRecords) ->
            if (articleId <= 0L) return@mapNotNull null
            val t = articleRecords.sumOf { it.totalBlanks }
            if (t < WeaknessMath.MIN_BLANKS) return@mapNotNull null
            val c = articleRecords.sumOf { it.correctCount }
            WeakArticle(articleId, c.toFloat() / t, articleRecords.size) to
                WeaknessMath.adjustedErrorRate((t - c).coerceAtLeast(0), t, overallErrorPrior)
        }
        .sortedByDescending { it.second }
        .take(3)
        .map { it.first }

    // 错误类型汇总：复用上方单次聚合结果，不再 flatMap 重复扫描。
    // GLYPH_CONFUSED 是后加的桶：旧记录里那一类错落在 TYPO（当时判题分不出形近），
    // 不追溯重算 —— 两桶分开计，旧数据随新练习积累自然稀释。
    val typoCount = mistakeAgg.first["TYPO"] ?: 0
    val glyphCount = mistakeAgg.first["GLYPH_CONFUSED"] ?: 0
    val missingCount = mistakeAgg.first["MISSING"] ?: 0
    val extraCount = mistakeAgg.first["EXTRA"] ?: 0
    val orderCount = mistakeAgg.first["WRONG_ORDER"] ?: 0
    val incorrectCount = mistakeAgg.first["INCORRECT"] ?: 0
    val totalMistakes = mistakeAgg.second

    val totalDuration = allRecords.sumOf { it.duration }

    // 近 84 天（12 周）每日练习次数：与趋势、streak 同一个 DayBucket 口径（设备时区的日历天）
    val countByDate = allRecords.groupingBy { DayBucket.localDate(it.timestamp) }.eachCount()
    val dailyCounts = (83 downTo 0).map { daysAgo ->
        countByDate[today.minusDays(daysAgo.toLong())] ?: 0
    }

    // 今日已练习次数（同样用系统时区）
    val todayCount = countByDate[today] ?: 0

    return OverviewStats(
        totalPractices = totalPractices,
        totalCorrect = totalCorrect,
        totalBlanks = totalBlanks,
        overallRate = overallRate,
        articleCount = articleCount,
        sentenceCount = sentenceRecords.size,
        wordCount = wordRecords.size,
        reverseCount = reverseRecords.size,
        sentenceRate = sentenceRate,
        wordRate = wordRate,
        reverseRate = reverseRate,
        recentCount = recentRecords.size,
        recentRate = recentRate,
        olderCount = olderRecords.size,
        olderRate = olderRate,
        weakestArticles = weakestArticles,
        typoCount = typoCount,
        glyphCount = glyphCount,
        missingCount = missingCount,
        extraCount = extraCount,
        orderCount = orderCount,
        incorrectCount = incorrectCount,
        totalMistakes = totalMistakes,
        totalDuration = totalDuration,
        dailyCounts = dailyCounts,
        todayCount = todayCount
    )
}
