// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.algorithm

/**
 * 完整版 / 挖空版逐页比对。
 *
 * 这两份 PDF 的关系是「同版式、把答案字符删掉」：挖空版去空白后的文本，
 * 是完整版去空白后文本的**子序列**。因此不需要昂贵的 LCS：
 * 顺序扫描完整版，凡是挖空版没有对应字符的连续区间，就是被删掉的答案。
 *
 * 优点：O(n)、实现简单、对换行重排不敏感。
 * 代价：重复字符附近的空位边界可能偏移一两个字，但答案文本本身仍然是完整版里的真实片段，
 * 不会凭空造字；预览阶段可人工修正。
 */
object PageTextAligner {

    data class PageAlignResult(
        val blanks: List<PageBlank>,
        /** false = 挖空版不是完整版的子序列（可能不是同一份资料/抽取差异过大） */
        val blankIsSubsequence: Boolean,
    )

    /**
     * @param pageIndex 页号（0 基）
     * @param fullText 完整版该页清洗后的文本
     * @param blankText 挖空版该页清洗后的文本
     */
    fun alignPage(pageIndex: Int, fullText: String, blankText: String): PageAlignResult {
        val full = PageTextNormalizer.normalize(fullText)
        val blank = PageTextNormalizer.normalize(blankText)
        val runs = insertedRuns(blank.text, full.text)
            ?: return PageAlignResult(emptyList(), blankIsSubsequence = false)
        val blanks = runs.mapNotNull { range ->
            val start = full.rawStart(range.first)
            val end = full.rawEndExclusive(range.last + 1)
            if (end <= start) return@mapNotNull null
            val answer = fullText.substring(start, end)
            if (answer.isBlank()) null
            else PageBlank(
                pageIndex = pageIndex,
                start = start,
                end = end,
                answer = answer,
                confidence = 0.95f,
                source = BlankSource.DIFF,
            )
        }
        return PageAlignResult(blanks, blankIsSubsequence = true)
    }

    /**
     * 返回完整版中「多出来」的连续区间（下标基于 [full]）。
     * 返回 null 表示 [blank] 不是 [full] 的子序列。
     */
    fun insertedRuns(blank: String, full: String): List<IntRange>? {
        if (blank.isEmpty()) return listOf(full.indices)
        var i = 0
        var j = 0
        val runs = mutableListOf<IntRange>()
        while (j < blank.length) {
            if (i >= full.length) return null
            if (full[i] == blank[j]) {
                i++
                j++
            } else {
                val start = i
                while (i < full.length && full[i] != blank[j]) i++
                if (i >= full.length) return null
                runs += start until i
            }
        }
        if (i < full.length) runs += i until full.length
        return runs
    }
}
