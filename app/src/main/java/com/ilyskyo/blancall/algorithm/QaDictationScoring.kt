// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.algorithm

import com.ilyskyo.blancall.data.model.MistakeDetail
import kotlin.math.floor

/**
 * 问答默写的纯判分/聚合逻辑（无 Android、无存储依赖，可在 JVM 单测里直接跑）。
 *
 * 口径与反向默写一致：
 * - 每张卡的 answer 先用 [BlancallGenerator.splitDictationClauses] 切分句；
 * - 逐卡用 [AnswerChecker.checkDictation] 得到覆盖率/准确率/顺序/综合得分；
 * - 会话级只在最后 floor 一次正确数，避免逐卡 floor 在多卡时系统性低估。
 */
object QaDictationScoring {

    /**
     * 一张已提交卡的判分结果。
     *
     * [clauseCount] 是该卡答案切出的分句数；会话的 totalBlanks 与 correctCount 都以它为权重，
     * 与反向默写“按分句计数”的记录口径一致。
     */
    data class CardOutcome(
        val cardId: Long,
        val articleId: Long,
        val cardIndex: Int,
        val check: AnswerChecker.DictationCheckResult,
        val similarity: Float,
        val clauseCount: Int,
    ) {
        /** 这张卡对会话正确数的贡献（未 floor，最后统一取整） */
        val scoreContribution: Float get() = check.overallScore * clauseCount
    }

    /** 会话汇总（占比均为 0..1） */
    data class SessionSummary(
        val totalClauses: Int,
        val correctCount: Int,
        val similarity: Float,
        val coverage: Float,
        val accuracy: Float,
        val order: Float,
        val overallScore: Float,
    )

    /**
     * 汇总多张卡的判分结果。
     *
     * 覆盖率/准确率/顺序都按分句数加权；综合得分沿用 `checkDictation` 的权重
     * （0.4 覆盖 + 0.4 准确 + 0.2 顺序），让汇总分与单句判分是同一把尺。
     */
    fun summarize(outcomes: List<CardOutcome>): SessionSummary {
        if (outcomes.isEmpty()) {
            return SessionSummary(0, 0, 0f, 0f, 0f, 0f, 0f)
        }
        val total = outcomes.sumOf { it.clauseCount }.coerceAtLeast(1)
        val scoreSum = outcomes.sumOf { it.scoreContribution.toDouble() }.toFloat()
        val similarity = outcomes.sumOf { (it.similarity * it.clauseCount).toDouble() }
            .toFloat() / total
        val coverage = outcomes.sumOf { (it.check.coverageRate * it.clauseCount).toDouble() }
            .toFloat() / total
        val order = outcomes.sumOf { (it.check.orderCorrectRate * it.clauseCount).toDouble() }
            .toFloat() / total
        val accuracy = scoreSum / total
        val overall = (coverage * 0.4f + accuracy * 0.4f + order * 0.2f).coerceIn(0f, 1f)
        return SessionSummary(
            totalClauses = total,
            // 只在会话末尾 floor 一次：逐卡 floor 会对每张卡各丢一次小数
            correctCount = floor(scoreSum).toInt().coerceIn(0, total),
            similarity = similarity.coerceIn(0f, 1f),
            coverage = coverage.coerceIn(0f, 1f),
            accuracy = accuracy.coerceIn(0f, 1f),
            order = order.coerceIn(0f, 1f),
            overallScore = overall,
        )
    }

    /**
     * 把会话汇总包装成 [AnswerChecker.DictationCheckResult]，
     * 直接交给现有 `DictationScoreCard` 渲染（它只读四个比率，不读 sentences）。
     */
    fun toCheckResult(summary: SessionSummary): AnswerChecker.DictationCheckResult =
        AnswerChecker.DictationCheckResult(
            sentences = emptyList(),
            coverageRate = summary.coverage,
            accuracyRate = summary.accuracy,
            orderCorrectRate = summary.order,
            overallScore = summary.overallScore,
        )

    /**
     * 合并各卡的分句错题。
     *
     * `DictationMistakes.assemble` 的 blankIndex 是**卡内**分句序号；多卡合并时必须整体偏移，
     * 否则第二张卡的错处会与第一张撞号。`sentenceText` 留空、`sentenceIndex` 留 -1：
     * 问答卡的分句坐标不是文章句子坐标，错题本/热力图不应据此回映射。
     */
    fun mergeMistakes(
        outcomes: List<CardOutcome>,
        clausesByCardId: Map<Long, List<String>>,
    ): List<MistakeDetail> {
        val merged = mutableListOf<MistakeDetail>()
        var offset = 0
        for (outcome in outcomes) {
            val clauses = clausesByCardId[outcome.cardId].orEmpty()
            DictationMistakes.assemble(clauses, outcome.check).forEach { mistake ->
                merged += mistake.copy(
                    blankIndex = mistake.blankIndex + offset,
                    sentenceIndex = -1,
                    sentenceText = "",
                    articleId = outcome.articleId,
                )
            }
            offset += clauses.size
        }
        return merged.sortedBy { it.blankIndex }
    }
}
