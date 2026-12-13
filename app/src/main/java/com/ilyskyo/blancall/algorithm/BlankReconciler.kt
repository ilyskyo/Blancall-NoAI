// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.algorithm

/**
 * 把逐页 diff 得到的插入段与「纯答案版」的按页答案对账。
 *
 * diff 的最大问题不是找不到答案，而是**相邻两个空被连成一段**：
 * 例如完整版「血Ca2+过低会引起抽搐」，挖空版可能把两处都删掉，
 * diff 只得到一段「血Ca2+过低会引起抽搐」，答案表却是两条。
 *
 * 本类只做两件事：
 * 1. 若一段插入文本恰好能拆成若干条答案的拼接，按答案表拆成多个相邻空；
 * 2. 统计答案表里有多少条能在 diff 结果中找到（用于覆盖率报告）。
 *
 * 不强行按答案表顺序重排 diff 结果：表格/多栏页的提取顺序与答案编号顺序可能不同，
 * 强行对齐会把正确答案挂到错误位置。位置永远以 diff 为准，答案表只做拆分与校验。
 */
object BlankReconciler {

    data class Result(
        val blanks: List<PageBlank>,
        val matchedAnswers: Int,
        val expectedAnswers: Int,
        /** 答案表里有、但在本页 diff 结果中找不到的答案 */
        val unmatchedAnswers: List<String> = emptyList(),
    )

    fun reconcile(
        pageText: String,
        blanks: List<PageBlank>,
        expected: List<String>,
    ): Result {
        if (blanks.isEmpty()) {
            val missed = expected.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            return Result(emptyList(), 0, expected.size, missed)
        }
        val cleanedExpected = expected
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
        val expanded = mutableListOf<PageBlank>()
        blanks.forEach { blank ->
            val parts = splitByAnswers(blank.answer, cleanedExpected)
            if (parts.size <= 1) {
                expanded += blank
            } else {
                var cursor = blank.start
                var ok = true
                val sub = mutableListOf<PageBlank>()
                parts.forEach { part ->
                    val idx = pageText.indexOf(part, cursor)
                    if (idx < 0 || idx + part.length > blank.end) {
                        ok = false
                        return@forEach
                    }
                    sub += blank.copy(
                        start = idx,
                        end = idx + part.length,
                        answer = part,
                        confidence = (blank.confidence - 0.05f).coerceAtLeast(0.5f),
                    )
                    cursor = idx + part.length
                }
                if (ok && sub.isNotEmpty()) expanded += sub else expanded += blank
            }
        }
        // 统计覆盖率：答案表条目出现在任一 diff 答案中即视为命中
        val expandedToConcept = expandToExpected(pageText, expanded, cleanedExpected)
        val merged = mergeSplitAnswers(pageText, expandedToConcept, cleanedExpected)
        val unmatched = cleanedExpected.filterNot { ans ->
            val normalized = normalizeForMatch(ans)
            merged.any { item ->
                val candidate = normalizeForMatch(item.answer)
                candidate == normalized || candidate.contains(normalized) ||
                    (candidate.length >= 2 && normalized.contains(candidate))
            }
        }
        return Result(merged, cleanedExpected.size - unmatched.size, expected.size, unmatched)
    }

    /**
     * 源文档可能只挖了概念词的一部分（如「端粒学说」只挖掉「学说」，留下「端粒」）。
     * 若空白答案是答案表条目的连续子串，且紧邻的原文正好补全缺失的前缀/后缀，
     * 就把空扩展到整个概念。只在原文逐字匹配时动手，不凭空改字。
     */
    private fun expandToExpected(
        pageText: String,
        blanks: List<PageBlank>,
        expected: List<String>,
    ): List<PageBlank> {
        if (blanks.isEmpty() || expected.isEmpty()) return blanks
        val list = blanks.toMutableList()
        expected.sortedByDescending { it.length }.forEach { ans ->
            if (list.any { it.answer == ans }) return@forEach
            var done = false
            for (i in list.indices) {
                if (done) break
                val b = list[i]
                if (b.answer.isEmpty()) continue
                val pos = ans.indexOf(b.answer)
                if (pos < 0) continue
                val prefix = ans.substring(0, pos)
                val suffix = ans.substring(pos + b.answer.length)
                var newStart = b.start
                var newEnd = b.end
                if (prefix.isNotEmpty()) {
                    val start = b.start - prefix.length
                    if (start < 0 || pageText.substring(start, b.start) != prefix) continue
                    newStart = start
                }
                if (suffix.isNotEmpty()) {
                    val end = b.end + suffix.length
                    if (end > pageText.length || pageText.substring(b.end, end) != suffix) continue
                    newEnd = end
                }
                if (newStart == b.start && newEnd == b.end) continue
                val overlaps = list.any { other ->
                    other !== b && other.start < newEnd && other.end > newStart
                }
                if (!overlaps) {
                    list[i] = b.copy(start = newStart, end = newEnd, answer = ans)
                    done = true
                }
            }
        }
        return list
    }

    /**
     * 贪心对齐可能把同一个答案拆成相邻两段（在重复字/保留分隔符处断开）。
     * 若连续 2~4 段在原文中的完整切片恰好等于答案表某条答案，就合并回一个空。
     * 这比“按答案表强行重排”安全：只在合并后的原文切片完全匹配时才动手。
     */
    private fun mergeSplitAnswers(
        pageText: String,
        blanks: List<PageBlank>,
        expected: List<String>,
    ): List<PageBlank> {
        if (blanks.size < 2 || expected.isEmpty()) return blanks
        val list = blanks.sortedBy { it.start }.toMutableList()
        val target = expected.filter { ans ->
            list.none { it.answer == ans }
        }.sortedByDescending { it.length }
        for (ans in target) {
            var mergedAny = false
            var i = 0
            while (i < list.size && !mergedAny) {
                var j = i + 1
                while (j < list.size && j <= i + 3) {
                    val first = list[i]
                    val last = list[j]
                    if (last.start < first.end) {
                        j++
                        continue
                    }
                    val span = pageText.substring(
                        first.start.coerceIn(0, pageText.length),
                        last.end.coerceIn(0, pageText.length),
                    ).trim()
                    if (span == ans) {
                        list[i] = PageBlank(
                            pageIndex = first.pageIndex,
                            start = first.start,
                            end = last.end,
                            answer = ans,
                            confidence = minOf(first.confidence, last.confidence),
                            source = first.source,
                        )
                        // 删除 i+1..j
                        repeat(j - i) { list.removeAt(i + 1) }
                        mergedAny = true
                        break
                    }
                    j++
                }
                if (!mergedAny) i++
            }
        }
        return list
    }

    private fun normalizeForMatch(text: String): String =
        text.filterNot { it.isWhitespace() || it in "。．.，,；;：:、（）()【】[] \u00A0\u3000" }

    /**
     * 尝试把 [text] 拆成 [answers] 中若干条目的拼接（允许任意顺序，优先长答案）。
     * 拆不开或只能拆成一条时返回原文本的单元素列表。
     */
    internal fun splitByAnswers(text: String, answers: List<String>): List<String> {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || answers.isEmpty()) return listOf(text)
        val candidates = answers
            .filter { it.isNotEmpty() && trimmed.contains(it) }
            .sortedByDescending { it.length }
        if (candidates.size <= 1) return listOf(text)
        val memo = HashMap<String, List<String>?>()
        fun solve(rest: String, depth: Int): List<String>? {
            if (rest.isEmpty()) return emptyList()
            if (depth > 12) return null
            memo[rest]?.let { return it }
            for (a in candidates) {
                if (!rest.startsWith(a)) continue
                val next = rest.substring(a.length)
                val tail = solve(next, depth + 1)
                if (tail != null) {
                    val result = listOf(a) + tail
                    memo[rest] = result
                    return result
                }
            }
            memo[rest] = null
            return null
        }
        val parts = solve(trimmed, 0) ?: return listOf(text)
        return if (parts.size > 1) parts else listOf(text)
    }
}
