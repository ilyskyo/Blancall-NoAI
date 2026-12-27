// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.algorithm

/**
 * 阅读页「长按段落」到全文章节句下标的映射。
 *
 * 阅读页按 `\n\n` 切段落（trim 后展示），而自定义挖空编辑器按 [SentenceSplitter.split]
 * 全量切句 —— 两套位置必须能对上，长按段落进入挖空编辑时才能默认选中这一段对应的句子。
 * 只做纯字符串计算，供 JVM 单测直接覆盖。
 */
object ParagraphSentenceRange {

    /** 段落分隔符（与 ReaderScreen 的段落切分保持一致）。 */
    private const val PARAGRAPH_DELIMITER = "\n\n"

    /**
     * 逐段返回该段覆盖的句子下标范围（含两端）；没有句子的段落返回 null。
     *
     * 顺序与 `content.split("\n\n").map { it.trim() }.filter { it.isNotEmpty() }` 一一对应。
     */
    fun rangesForParagraphs(content: String): List<IntRange?> {
        if (content.isEmpty()) return emptyList()
        val sentences = SentenceSplitter.splitWithPositions(content)
        val out = ArrayList<IntRange?>()
        // 段落与句子均按字符位置升序：游标只前进不回退，整体 O(段落数 + 句子数)。
        // 表格文章每个单元格是一段（可达数千段），原来逐段 indexOfFirst/indexOfLast 全表扫是 O(P×S)。
        var sentenceCursor = 0
        var rawStart = 0
        while (rawStart <= content.length) {
            val sep = content.indexOf(PARAGRAPH_DELIMITER, rawStart)
            val rawEnd = if (sep < 0) content.length else sep
            val raw = content.substring(rawStart, rawEnd)
            val lead = raw.indexOfFirst { !it.isWhitespace() }
            val tail = raw.indexOfLast { !it.isWhitespace() }
            if (lead >= 0 && tail >= lead) {
                val start = rawStart + lead
                val endExclusive = rawStart + tail + 1
                while (sentenceCursor < sentences.size && sentences[sentenceCursor].endIndex <= start) {
                    sentenceCursor++
                }
                var first = -1
                var last = -1
                var k = sentenceCursor
                while (k < sentences.size && sentences[k].startIndex < endExclusive) {
                    if (sentences[k].endIndex > start) {
                        if (first < 0) first = k
                        last = k
                    }
                    k++
                }
                out += if (first >= 0 && last >= first) first..last else null
            }
            if (sep < 0) break
            rawStart = sep + PARAGRAPH_DELIMITER.length
        }
        return out
    }

    /** 解析路由参数 `select=start-end`（含两端）；格式不合法或无意义时返回 null。 */
    fun parseSelection(raw: String): IntRange? {
        val text = raw.trim()
        if (text.isEmpty()) return null
        val dash = text.indexOf('-')
        if (dash <= 0 || dash >= text.length - 1 || text.indexOf('-', dash + 1) >= 0) return null
        val start = text.substring(0, dash).toIntOrNull() ?: return null
        val end = text.substring(dash + 1).toIntOrNull() ?: return null
        if (start < 0 || end < start) return null
        return start..end
    }
}
