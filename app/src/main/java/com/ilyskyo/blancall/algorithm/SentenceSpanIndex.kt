// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.algorithm

/**
 * 章节正文的句子坐标索引：把全文空位区间映射成「句索引 + 句内区间」。
 *
 * 与 [SentenceSplitter.splitWithPositions] 同一口径；导入器不自己再实现一套切句，
 * 否则自定义挖空配置的 s 坐标会与练习页/统计页对不上。
 */
object SentenceSpanIndex {

    data class Span(
        val text: String,
        val start: Int,
        val end: Int,
    )

    data class SentenceBlank(
        val sentenceIndex: Int,
        val startInSentence: Int,
        val endInSentence: Int,
        val answer: String,
    )

    fun build(content: String): List<Span> =
        // 必须与 CustomClozeStore/PracticeViewModel 的 SentenceSplitter.split(content) 默认口径一致：
        // 单换行也作为句子分隔。PDF 导入保留原始换行，若这里改成 false，
        // 自定义挖空配置的 s 坐标会整体错位。
        SentenceSplitter.splitWithPositions(content, treatNewlineAsSentence = true)
            .map { Span(it.text, it.startIndex, it.endIndex) }

    fun indexOf(spans: List<Span>, offset: Int): Int {
        if (spans.isEmpty()) return -1
        var lo = 0
        var hi = spans.lastIndex
        while (lo <= hi) {
            val mid = (lo + hi) / 2
            val s = spans[mid]
            when {
                offset < s.start -> hi = mid - 1
                offset >= s.end -> lo = mid + 1
                else -> return mid
            }
        }
        // 空位恰好落在句末标点后的空白里：归到前一句，便于区间 clamp
        return (lo - 1).coerceIn(0, spans.lastIndex)
    }

    /** 把章节内空位映射成句子坐标；越界/空答案返回 null。 */
    fun toSentenceBlank(
        content: String,
        spans: List<Span>,
        start: Int,
        end: Int,
        answer: String,
    ): SentenceBlank? {
        if (spans.isEmpty() || start < 0 || end <= start || end > content.length) return null
        val idx = indexOf(spans, start)
        if (idx < 0) return null
        val sentence = spans[idx]
        val a = (start - sentence.start).coerceIn(0, sentence.text.length)
        val b = (end - sentence.start).coerceIn(0, sentence.text.length)
        if (b <= a) return null
        val trimmed = answer.trim()
        if (trimmed.isEmpty()) return null
        return SentenceBlank(idx, a, b, trimmed)
    }
}
