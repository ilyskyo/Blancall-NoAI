// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.algorithm

/**
 * 「只有挖空版 + 答案版」时的版面空位识别（P2 几何模式的文本层实现）。
 *
 * 挖空版通常直接删掉答案字符（不是画下划线），PDF 文本层能留下的几何线索只有：
 * - 下划线 / 连续圆点（题目自带的填空线）；
 * - 括号空（`（  ）`、`( )`、`【 】`）；
 * - 行内连续空白（删字后保留的对齐/制表间隙，表格空单元格也常落成这种形态）。
 *
 * 本识别器只负责「找位置 + 按页顺序配答案 + 把答案填回正文」：
 * 1. 在未压缩空白的原始页文本上找候选空；
 * 2. 每页候选按置信度取前 N 个（N = 答案表该页条数），再按位置顺序一一配对；
 * 3. 用私用区标记包住答案，交给 [PageTextNormalizer.stripRunningHeaders] 清洗/去页眉，
 *    再从标记反推每个答案在最终正文中的精确区间。
 *
 * 结果一定是「可解释的」：匹配不上的答案不会被凭空造位置，只体现在匹配率上，
 * 由预览页让用户决定是否继续。
 */
object BlankGeometryDetector {

    data class Result(
        /** 已清洗、去页眉、去掉标记的最终页文本 */
        val pages: List<String>,
        /** 坐标基于 [pages] */
        val pageBlanks: List<PageBlank>,
        /** 原始页面上识别到的候选空总数（含未配上答案的） */
        val candidateCount: Int,
        /** 成功配上答案的数量 */
        val matchedAnswers: Int,
        /** 逐页答案匹配统计 */
        val pageMatches: List<PageMatch> = emptyList(),
        /** 答案表里有、但本页没有候选空可配的答案 */
        val unmatchedAnswers: List<UnmatchedAnswer> = emptyList(),
    )

    private const val MARK_START = '\uE000'
    private const val MARK_END = '\uE001'

    private data class Candidate(
        val start: Int,
        val end: Int,
        val confidence: Float,
        val source: BlankSource,
    )

    private val underline = Regex("_{2,}|\uFF3F{2,}|\\.{4,}|\u2026{2,}")
    private val bracket = Regex(
        "(\uFF08[ \\t\\u3000\\u00A0]*\uFF09)|(\\([ \\t]*\\))|(\u3010[ \\t]*\u3011)|(\\[[ \\t]*\\])"
    )
    private val gap = Regex("[ \\t\\u3000\\u00A0]{3,}")

    fun rebuild(rawPages: List<String>, answerKey: AnswerKeyParser.AnswerKey): Result {
        if (rawPages.isEmpty()) return Result(emptyList(), emptyList(), 0, 0)
        var candidateCount = 0
        var matched = 0
        val pageMatches = mutableListOf<PageMatch>()
        val unmatched = mutableListOf<UnmatchedAnswer>()

        // 1) 在未压缩空白的原始页上替换候选（从后往前，保证前面候选的坐标有效）
        val marked = rawPages.mapIndexed { index, raw ->
            val pageNo = index + 1
            val expected = answerKey.byPage[pageNo].orEmpty()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            val candidates = detectCandidates(raw)
            candidateCount += candidates.size
            if (expected.isEmpty()) return@mapIndexed raw
            if (candidates.isEmpty()) {
                pageMatches += PageMatch(index, expected.size, 0)
                expected.forEach { unmatched += UnmatchedAnswer(index, it) }
                return@mapIndexed raw
            }

            val pool = if (candidates.size <= expected.size) {
                candidates.toMutableList()
            } else {
                // 候选多于答案：优先高置信度（下划线/括号），再按位置排序
                candidates.sortedWith(compareByDescending<Candidate> { it.confidence }.thenBy { it.start })
                    .take(expected.size)
                    .sortedBy { it.start }
                    .toMutableList()
            }
            // 行内空隙后面若已经紧跟着答案本身，说明那只是排版间距而不是空位：
            // 直接填答案会造成「达尔文达尔文」这种重复，必须跳过。
            val pairs = mutableListOf<Pair<Candidate, String>>()
            for (answer in expected) {
                val index = pool.indexOfFirst { candidate ->
                    candidate.source != BlankSource.GAP ||
                        !raw.substring(candidate.end.coerceAtMost(raw.length))
                            .trimStart()
                            .startsWith(answer)
                }
                if (index < 0) break
                pairs += pool.removeAt(index) to answer
            }
            pageMatches += PageMatch(index, expected.size, pairs.size)
            expected.drop(pairs.size).forEach { unmatched += UnmatchedAnswer(index, it) }
            val sb = StringBuilder(raw)
            pairs.sortedByDescending { it.first.start }.forEach { (candidate, answer) ->
                sb.replace(candidate.start, candidate.end, "$MARK_START$answer$MARK_END")
                matched++
            }
            sb.toString()
        }

        // 2) 复用统一清洗（压缩空白 / 去页眉页脚）；标记字符不在清洗的删除范围内
        val cleaned = PageTextNormalizer.stripRunningHeaders(marked)

        // 3) 从标记反推最终文本与空位坐标
        val pages = ArrayList<String>(cleaned.size)
        val blanks = ArrayList<PageBlank>()
        cleaned.forEachIndexed { index, page ->
            val out = StringBuilder(page.length)
            var cursor = 0
            while (cursor < page.length) {
                val startMark = page.indexOf(MARK_START, cursor)
                if (startMark < 0) {
                    out.append(page, cursor, page.length)
                    break
                }
                out.append(page, cursor, startMark)
                val endMark = page.indexOf(MARK_END, startMark + 1)
                if (endMark < 0) {
                    out.append(page, startMark, page.length)
                    break
                }
                val answer = page.substring(startMark + 1, endMark).trim()
                val start = out.length
                out.append(answer)
                val end = out.length
                if (answer.isNotEmpty() && end > start) {
                    blanks += PageBlank(
                        pageIndex = index,
                        start = start,
                        end = end,
                        answer = answer,
                        // 版面识别置信度刻意压低：预览必须逐章核对
                        confidence = 0.55f,
                        source = BlankSource.GAP,
                    )
                }
                cursor = endMark + 1
            }
            pages += out.toString()
        }
        return Result(
            pages = pages,
            pageBlanks = blanks,
            candidateCount = candidateCount,
            matchedAnswers = matched,
            pageMatches = pageMatches,
            unmatchedAnswers = unmatched.take(100),
        )
    }

    /** 识别一页里的候选空；重叠候选只保留置信度高的一个。 */
    private fun detectCandidates(page: String): List<Candidate> {
        if (page.isEmpty()) return emptyList()
        val found = mutableListOf<Candidate>()
        underline.findAll(page).forEach { m ->
            found += Candidate(m.range.first, m.range.last + 1, 0.8f, BlankSource.UNDERLINE)
        }
        bracket.findAll(page).forEach { m ->
            // 只挖括号内部，保留括号本身
            val start = m.range.first + 1
            val end = m.range.last
            if (end > start) found += Candidate(start, end, 0.7f, BlankSource.BRACKET)
        }
        gap.findAll(page).forEach { m ->
            val before = page.getOrNull(m.range.first - 1)
            val after = page.getOrNull(m.range.last + 1)
            // 行首缩进 / 行尾留白不是空位（噪声远大于信号）
            if (before == null || before == '\n' || before == '\r') return@forEach
            if (after == null || after == '\n' || after == '\r') return@forEach
            found += Candidate(m.range.first, m.range.last + 1, 0.45f, BlankSource.GAP)
        }
        if (found.isEmpty()) return emptyList()
        val result = mutableListOf<Candidate>()
        found.sortedWith(compareBy<Candidate> { it.start }.thenByDescending { it.confidence }).forEach { c ->
            if (result.none { it.start < c.end && it.end > c.start }) result += c
        }
        return result.sortedBy { it.start }
    }
}
