// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.algorithm

/**
 * 把一份长文档按「第X章 / 第X节 / 册名」切成多篇。
 *
 * 优先按章切；没有章标题时按节切；都没有时按字符数分块。
 * 每块硬上限 45,000 字，保证低于导入的 50,000 字限制。
 * 同时把页内空位映射成章节内坐标。
 */
object ChapterSplitter {

    private const val MAX_CHAPTER_CHARS = 45_000
    private const val FALLBACK_CHUNK_CHARS = 25_000
    private const val PREFACE_SUFFIX = "（前言）"

    private val chapterRegex = Regex("^第\\s*[0-9一二三四五六七八九十百零]+\\s*章")
    private val sectionRegex = Regex("^第\\s*[0-9一二三四五六七八九十百零]+\\s*节")
    private val bookRegex = Regex("(选择性必修[一二三四五六七八九]|必修[一二三四五六七八九])")

    private data class Heading(
        val start: Int,
        val title: String,
        val pageIndex: Int,
        val isChapter: Boolean,
        val book: String,
    )

    private data class Range(val start: Int, val end: Int, val title: String, val pageIndex: Int)

    /** 切分结果：`usedFallback=true` 表示没有识别到章/节标题，按字符数分块。 */
    data class SplitResult(
        val chapters: List<ChapterPlan>,
        val usedFallback: Boolean,
    )

    fun split(
        pages: List<String>,
        blanks: List<PageBlank>,
        documentName: String,
    ): List<ChapterPlan> = splitWithReport(pages, blanks, documentName).chapters

    fun splitWithReport(
        pages: List<String>,
        blanks: List<PageBlank>,
        documentName: String,
    ): SplitResult {
        if (pages.isEmpty()) return SplitResult(emptyList(), usedFallback = false)
        val pageStarts = IntArray(pages.size)
        var cursor = 0
        pages.forEachIndexed { i, page ->
            pageStarts[i] = cursor
            cursor += page.length + 1
        }
        val documentText = pages.joinToString("\n")
        val headings = collectHeadings(pages, pageStarts)
        val chapterHeadings = headings.filter { it.isChapter }
        val sections = headings.filter { !it.isChapter }
        val primary = when {
            chapterHeadings.size >= 2 -> chapterHeadings
            sections.size >= 2 -> sections
            else -> emptyList()
        }

        val ranges = if (primary.isEmpty()) {
            chunkBySize(documentText, documentName)
        } else {
            buildRanges(documentText, primary, documentName)
        }

        val expanded = mutableListOf<Range>()
        ranges.forEach { range ->
            if (range.end - range.start <= MAX_CHAPTER_CHARS) {
                expanded += range
            } else {
                // 超长章：先按节切，再按字符分块
                val innerSections = sections.filter { it.start in range.start until range.end }
                if (innerSections.size >= 2) {
                    splitByHeadings(range, innerSections, documentText).forEach { part ->
                        if (part.end - part.start <= MAX_CHAPTER_CHARS) expanded += part
                        else expanded += chunkRange(documentText, part, FALLBACK_CHUNK_CHARS)
                    }
                } else {
                    expanded += chunkRange(documentText, range, FALLBACK_CHUNK_CHARS)
                }
            }
        }

        val chapters = expanded.mapNotNull { range ->
            val raw = documentText.substring(range.start, range.end)
            val leading = raw.indexOfFirst { !it.isWhitespace() }
            if (leading < 0) return@mapNotNull null
            val trailing = raw.indexOfLast { !it.isWhitespace() }
            if (trailing < leading) return@mapNotNull null
            val contentStart = range.start + leading
            val contentEnd = range.start + trailing + 1
            val content = documentText.substring(contentStart, contentEnd)
            if (content.isBlank()) return@mapNotNull null
            val chapterBlanks = blanks.mapNotNull { b ->
                val globalStart = pageStarts.getOrElse(b.pageIndex) { 0 } + b.start
                val globalEnd = pageStarts.getOrElse(b.pageIndex) { 0 } + b.end
                if (globalStart < contentStart || globalEnd > contentEnd || globalEnd <= globalStart) {
                    null
                } else {
                    DocumentBlank(
                        start = globalStart - contentStart,
                        end = globalEnd - contentStart,
                        answer = b.answer,
                        confidence = b.confidence,
                        source = b.source,
                    )
                }
            }.sortedBy { it.start }
            val endPage = pageAt(pageStarts, contentEnd - 1).coerceAtLeast(range.pageIndex)
            ChapterPlan(
                title = range.title.ifBlank { "$documentName（第 ${expanded.indexOf(range) + 1} 部分）" },
                startPage = range.pageIndex,
                endPage = endPage,
                content = content,
                blanks = chapterBlanks,
            )
        }
        return SplitResult(chapters = chapters, usedFallback = primary.isEmpty())
    }

    private fun collectHeadings(pages: List<String>, pageStarts: IntArray): List<Heading> {
        val out = mutableListOf<Heading>()
        var book = ""
        pages.forEachIndexed { pageIndex, page ->
            var offset = 0
            page.split('\n').forEach { line ->
                val trimmed = line.trim()
                val lineStart = offset + (line.indexOfFirst { !it.isWhitespace() }.takeIf { it >= 0 } ?: 0)
                if (trimmed.isNotEmpty()) {
                    bookRegex.find(trimmed)?.let { book = it.value }
                    val isChapter = chapterRegex.containsMatchIn(trimmed)
                    val isSection = sectionRegex.containsMatchIn(trimmed)
                    if ((isChapter || isSection) && trimmed.length <= 80) {
                        out += Heading(
                            start = pageStarts[pageIndex] + lineStart,
                            title = normalizeTitle(trimmed, book),
                            pageIndex = pageIndex,
                            isChapter = isChapter,
                            book = book,
                        )
                    }
                }
                offset += line.length + 1
            }
        }
        return out
    }

    private fun normalizeTitle(raw: String, book: String): String {
        val clean = raw.replace(Regex("\\s{2,}"), " ").trim()
        if (book.isBlank() || clean.contains(book)) return clean
        return "$book · $clean"
    }

    private fun buildRanges(
        text: String,
        headings: List<Heading>,
        documentName: String,
    ): List<Range> {
        val out = mutableListOf<Range>()
        val first = headings.first()
        // 第一章之前的短内容通常是书名页/册名，不单独成篇；
        // 超过 200 字才视为前言，避免把书名页导入成一章垃圾正文。
        if (first.start > 200 && text.substring(0, first.start).isNotBlank()) {
            out += Range(0, first.start, "$documentName$PREFACE_SUFFIX", 0)
        }
        headings.forEachIndexed { i, h ->
            val end = headings.getOrNull(i + 1)?.start ?: text.length
            if (end > h.start) out += Range(h.start, end, h.title, h.pageIndex)
        }
        return out
    }

    private fun splitByHeadings(range: Range, headings: List<Heading>, text: String): List<Range> {
        val out = mutableListOf<Range>()
        // 章标题之后、第一节标题之前的内容（章引言/学习目标）同样不能丢：
        // 超长章按节切时，这一小段原本会掉在第一节之前。
        val firstStart = headings.first().start.coerceAtLeast(range.start)
        if (firstStart > range.start && text.substring(range.start, firstStart).isNotBlank()) {
            out += Range(range.start, firstStart, "${range.title}$PREFACE_SUFFIX", range.pageIndex)
        }
        headings.forEachIndexed { i, h ->
            val start = h.start.coerceAtLeast(range.start)
            val end = headings.getOrNull(i + 1)?.start?.coerceAtMost(range.end) ?: range.end
            if (end > start) out += Range(start, end, h.title, h.pageIndex)
        }
        return out
    }

    private fun chunkBySize(text: String, documentName: String): List<Range> {
        if (text.isBlank()) return emptyList()
        val out = mutableListOf<Range>()
        var start = 0
        var part = 1
        while (start < text.length) {
            var end = (start + FALLBACK_CHUNK_CHARS).coerceAtMost(text.length)
            if (end < text.length) {
                val newline = text.lastIndexOf('\n', end)
                if (newline > start + 1_000) end = newline
            }
            out += Range(start, end, "$documentName（第 $part 部分）", 0)
            start = end
            part++
        }
        return out
    }

    private fun chunkRange(text: String, range: Range, maxChars: Int): List<Range> {
        val out = mutableListOf<Range>()
        var start = range.start
        var part = 1
        while (start < range.end) {
            var end = (start + maxChars).coerceAtMost(range.end)
            if (end < range.end) {
                val newline = text.lastIndexOf('\n', end)
                if (newline > start + 1_000) end = newline
            }
            out += Range(start, end, "${range.title}（$part）", range.pageIndex)
            start = end
            part++
        }
        return out
    }

    private fun pageAt(pageStarts: IntArray, offset: Int): Int {
        if (pageStarts.isEmpty()) return 0
        var lo = 0
        var hi = pageStarts.lastIndex
        var ans = 0
        while (lo <= hi) {
            val mid = (lo + hi) / 2
            if (pageStarts[mid] <= offset) {
                ans = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        return ans
    }
}
