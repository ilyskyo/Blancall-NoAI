// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.algorithm

/**
 * 「完整版 + 答案版」的答案定位。
 *
 * 两份文件的共同点只有答案表里的页码与条目顺序：答案版没有挖空位置，
 * 完整版没有空位标记。因此按页取答案表，在完整版该页里**从上一处答案之后**
 * 顺序查找每一条答案，找到即得到一个空；找不到就计入未匹配。
 *
 * 查找忽略空白差异（换行/空格/全角空格），但返回的区间仍是完整版原文的坐标，
 * 空位文本取答案表条目，不凭空造字。置信度低于 diff，预览页默认要求逐章核对。
 */
object AnswerKeyAligner {

    data class Result(
        val pages: List<String>,
        val pageBlanks: List<PageBlank>,
        val pageMatches: List<PageMatch>,
        val unmatched: List<UnmatchedAnswer>,
    )

    fun locate(pages: List<String>, answerKey: AnswerKeyParser.AnswerKey): Result {
        if (pages.isEmpty() || answerKey.total <= 0) {
            return Result(pages, emptyList(), emptyList(), emptyList())
        }
        val blanks = mutableListOf<PageBlank>()
        val matches = mutableListOf<PageMatch>()
        val unmatched = mutableListOf<UnmatchedAnswer>()
        pages.forEachIndexed { pageIndex, page ->
            val expected = answerKey.byPage[pageIndex + 1].orEmpty()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            if (expected.isEmpty()) return@forEachIndexed
            val norm = normalizeWithMap(page)
            var cursorRaw = 0
            var cursorNorm = 0
            var matched = 0
            expected.forEach { answer ->
                val normAnswer = normalizeText(answer)
                if (normAnswer.isEmpty()) return@forEach
                val pos = norm.text.indexOf(normAnswer, cursorNorm)
                if (pos < 0) {
                    unmatched += UnmatchedAnswer(pageIndex, answer)
                    return@forEach
                }
                val start = norm.rawIndex[pos]
                val end = norm.rawIndex[pos + normAnswer.length - 1] + 1
                if (end <= start || start < cursorRaw) {
                    unmatched += UnmatchedAnswer(pageIndex, answer)
                    return@forEach
                }
                blanks += PageBlank(
                    pageIndex = pageIndex,
                    start = start,
                    end = end,
                    answer = answer,
                    // 低于 diff：位置来自顺序查找，重复答案附近可能偏移
                    confidence = 0.6f,
                    source = BlankSource.ANSWER_KEY,
                )
                matched++
                cursorRaw = end
                cursorNorm = pos + normAnswer.length
            }
            matches += PageMatch(pageIndex = pageIndex, expected = expected.size, matched = matched)
        }
        return Result(pages, blanks, matches, unmatched.take(100))
    }

    private data class Normalized(val text: String, val rawIndex: IntArray)

    /** 去掉所有空白，同时记录每个归一化字符在原文中的下标。 */
    private fun normalizeWithMap(raw: String): Normalized {
        val sb = StringBuilder(raw.length)
        val map = IntArray(raw.length)
        var n = 0
        raw.forEachIndexed { index, ch ->
            if (!ch.isWhitespace()) {
                sb.append(ch)
                map[n] = index
                n++
            }
        }
        return Normalized(sb.toString(), if (n == map.size) map else map.copyOf(n))
    }

    private fun normalizeText(text: String): String {
        val sb = StringBuilder(text.length)
        text.forEach { if (!it.isWhitespace()) sb.append(it) }
        return sb.toString()
    }
}
