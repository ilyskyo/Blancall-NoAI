// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.algorithm

import kotlin.math.roundToInt

/**
 * 文档导入的编排器：角色 → 清洗 → 页对齐 → diff → 答案对账 → 分章 → 练习规划。
 *
 * 纯逻辑（不读文件/不写库），输入是已经抽取好的逐页文本，便于单测与双版本复用。
 */
object DocumentImportPlanner {

    data class Input(
        val full: DocumentFileInput?,
        val blank: DocumentFileInput?,
        val answer: DocumentFileInput?,
        val roles: Map<Int, DocumentFileRole> = emptyMap(),
        val groupName: String,
        val preset: CardPreset = CardPreset.STANDARD,
    )

    fun build(input: Input): DocumentParseReport {
        val warnings = mutableListOf<ImportWarning>()
        val sourceName = input.full?.fileName ?: input.blank?.fileName ?: input.answer?.fileName.orEmpty()
        val groupName = input.groupName.ifBlank { sourceName.substringBeforeLast('.').ifBlank { "\u5BFC\u5165\u6587\u6863" } }

        if (input.full == null) {
            // 只有挖空版（+答案版）：用版面线索（下划线/括号空/行内大间隙）定位空位，
            // 按页顺序把答案填回正文，再复用完整版同一套分章与卡片规划。
            // 识别不到时退回「可解释的空报告」，由 UI 禁用写入并提示补完整版。
            val blank = input.blank
            if (blank != null && input.answer != null) {
                val answerKey = AnswerKeyParser.parse(input.answer.text)
                if (answerKey.total > 0) {
                    val geometry = BlankGeometryDetector.rebuild(blank.pages, answerKey)
                    if (geometry.pageBlanks.isNotEmpty()) {
                        warnings += ImportWarning.GeometryMode(
                            candidates = geometry.candidateCount,
                            matched = geometry.matchedAnswers,
                            expected = answerKey.total,
                        )
                        val rate = geometry.matchedAnswers.toFloat() / answerKey.total
                        if (rate < 0.7f) {
                            warnings += ImportWarning.LowMatch((rate * 100).roundToInt())
                        }
                        val (chapters, usedFallback) = buildChapters(
                            pages = geometry.pages,
                            blanks = geometry.pageBlanks,
                            groupName = groupName,
                            preset = input.preset,
                            pageMatches = geometry.pageMatches,
                        )
                        if (usedFallback) warnings += ImportWarning.NoChapterTitle
                        return DocumentParseReport(
                            pageCount = geometry.pages.size,
                            chapters = chapters,
                            totalBlanks = geometry.pageBlanks.size,
                            expectedAnswers = answerKey.total,
                            matchedAnswers = geometry.matchedAnswers,
                            warnings = warnings,
                            roles = input.roles,
                            groupName = groupName,
                            sourceName = sourceName,
                            pageMatches = geometry.pageMatches,
                            unmatchedAnswers = geometry.unmatchedAnswers,
                        )
                    }
                }
            }
            val pages = input.blank?.pages?.map(PageTextNormalizer::cleanPage).orEmpty()
            val chapters = if (pages.isEmpty()) emptyList()
            else ChapterSplitter.split(pages, emptyList(), groupName)
            if (input.blank != null) warnings += ImportWarning.MissingFull
            if (input.answer != null) warnings += ImportWarning.AnswerUnparsed
            return DocumentParseReport(
                pageCount = pages.size,
                chapters = chapters,
                totalBlanks = 0,
                expectedAnswers = input.answer?.let { AnswerKeyParser.parse(it.text).total } ?: 0,
                matchedAnswers = 0,
                warnings = warnings,
                roles = input.roles,
                groupName = groupName,
                sourceName = sourceName,
            )
        }

        val fullPages = PageTextNormalizer.stripRunningHeaders(input.full.pages)
        val blankPages = input.blank?.let { PageTextNormalizer.stripRunningHeaders(it.pages) }
        val pageCount = fullPages.size

        if (input.blank == null) {
            // 次路径：完整版 + 答案版。答案表按页序在完整版原文里定位；
            // 找不到位置时仍可退回纯完整版的本地挖空，不阻塞导入。
            if (input.answer != null) {
                val answerKey = AnswerKeyParser.parse(input.answer.text)
                if (answerKey.total > 0) {
                    val located = AnswerKeyAligner.locate(fullPages, answerKey)
                    if (located.pageBlanks.isNotEmpty()) {
                        warnings += ImportWarning.AnswerLocated(
                            matched = located.pageBlanks.size,
                            expected = answerKey.total,
                        )
                        val rate = located.pageBlanks.size.toFloat() / answerKey.total
                        if (rate < 0.7f) {
                            warnings += ImportWarning.LowMatch((rate * 100).roundToInt())
                        }
                        val (chapters, usedFallback) = buildChapters(
                            pages = located.pages,
                            blanks = located.pageBlanks,
                            groupName = groupName,
                            preset = input.preset,
                            pageMatches = located.pageMatches,
                        )
                        if (usedFallback) warnings += ImportWarning.NoChapterTitle
                        return DocumentParseReport(
                            pageCount = pageCount,
                            chapters = chapters,
                            totalBlanks = located.pageBlanks.size,
                            expectedAnswers = answerKey.total,
                            matchedAnswers = located.pageBlanks.size,
                            warnings = warnings,
                            roles = input.roles,
                            groupName = groupName,
                            sourceName = sourceName,
                            pageMatches = located.pageMatches,
                            unmatchedAnswers = located.unmatched,
                        )
                    }
                } else {
                    warnings += ImportWarning.AnswerUnparsed
                }
            }
            warnings += ImportWarning.FullOnly
            val (chapters, usedFallback) = buildChapters(
                pages = fullPages,
                blanks = emptyList(),
                groupName = groupName,
                preset = input.preset,
                pageMatches = emptyList(),
                localCloze = true,
            )
            if (usedFallback) warnings += ImportWarning.NoChapterTitle
            return DocumentParseReport(
                pageCount = pageCount,
                chapters = chapters,
                totalBlanks = chapters.sumOf { it.blanks.size },
                expectedAnswers = 0,
                matchedAnswers = 0,
                warnings = warnings,
                roles = input.roles,
                groupName = groupName,
                sourceName = sourceName,
            )
        }

        if (blankPages == null || blankPages.isEmpty()) {
            warnings += ImportWarning.MissingBlankText
            return emptyReport(fullPages, pageCount, warnings, input, groupName, sourceName)
        }

        // 页对齐：页数不同时取较小值，并在报告中明确提示
        if (fullPages.size != blankPages.size) {
            warnings += ImportWarning.PageMismatch(
                fullPages = fullPages.size,
                blankPages = blankPages.size,
                alignedPages = minOf(fullPages.size, blankPages.size),
            )
        }
        val alignCount = minOf(fullPages.size, blankPages.size)
        val answerKey = input.answer?.let { AnswerKeyParser.parse(it.text) } ?: AnswerKeyParser.AnswerKey(emptyMap(), 0)
        if (input.answer != null && answerKey.total == 0) {
            warnings += ImportWarning.AnswerUnparsed
        }

        val pageBlanks = mutableListOf<PageBlank>()
        val pageMatches = mutableListOf<PageMatch>()
        val unmatched = mutableListOf<UnmatchedAnswer>()
        var expectedTotal = 0
        var matchedTotal = 0
        var notSubsequencePages = 0
        for (i in 0 until alignCount) {
            val expected = answerKey.byPage[i + 1].orEmpty()
            expectedTotal += expected.size
            val aligned = PageTextAligner.alignPage(i, fullPages[i], blankPages[i])
            if (!aligned.blankIsSubsequence) {
                notSubsequencePages++
                continue
            }
            val reconciled = BlankReconciler.reconcile(fullPages[i], aligned.blanks, expected)
            pageBlanks += reconciled.blanks
            matchedTotal += reconciled.matchedAnswers
            if (expected.isNotEmpty()) {
                pageMatches += PageMatch(i, expected.size, reconciled.matchedAnswers)
            }
            reconciled.unmatchedAnswers.forEach { unmatched += UnmatchedAnswer(i, it) }
        }
        if (notSubsequencePages > 0) {
            warnings += ImportWarning.NotSubsequence(notSubsequencePages)
        }
        if (expectedTotal > 0) {
            val rate = matchedTotal.toFloat() / expectedTotal
            if (rate < 0.7f) {
                warnings += ImportWarning.LowMatch((rate * 100).roundToInt())
            }
        }

        val (chapters, usedFallback) = buildChapters(
            pages = fullPages,
            blanks = pageBlanks,
            groupName = groupName,
            preset = input.preset,
            pageMatches = pageMatches,
        )
        if (usedFallback) warnings += ImportWarning.NoChapterTitle
        return DocumentParseReport(
            pageCount = pageCount,
            chapters = chapters,
            totalBlanks = pageBlanks.size,
            expectedAnswers = expectedTotal,
            matchedAnswers = matchedTotal,
            warnings = warnings,
            roles = input.roles,
            groupName = groupName,
            sourceName = sourceName,
            pageMatches = pageMatches,
            unmatchedAnswers = unmatched.take(100),
        )
    }

    /**
     * 切章 + 生成卡片，并把逐页匹配统计按章节页码范围归并到章节上。
     * [localCloze] 为 true 时（纯完整版降级路径）用本地算法生成挖空。
     */
    private fun buildChapters(
        pages: List<String>,
        blanks: List<PageBlank>,
        groupName: String,
        preset: CardPreset,
        pageMatches: List<PageMatch>,
        localCloze: Boolean = false,
    ): Pair<List<ChapterPlan>, Boolean> {
        val split = ChapterSplitter.splitWithReport(pages, blanks, groupName)
        val chapters = split.chapters.map { chapter ->
            val chapterBlanks = if (localCloze) localClozeBlanks(chapter.content) else chapter.blanks
            val plan = PracticePackagePlanner.plan(chapter.content, chapterBlanks, preset)
            val qa = if (localCloze) {
                plan.qaDrafts.ifEmpty { PromptQaExtractor.extract(chapter.content) }
            } else {
                plan.qaDrafts
            }
            val stats = pageMatches.filter { it.pageIndex in chapter.startPage..chapter.endPage }
            chapter.copy(
                blanks = chapterBlanks,
                qaDrafts = qa,
                sentenceDrafts = plan.sentenceDrafts,
                expectedAnswers = stats.sumOf { it.expected },
                matchedAnswers = stats.sumOf { it.matched },
            )
        }
        return chapters to split.usedFallback
    }

    private fun emptyReport(
        fullPages: List<String>,
        pageCount: Int,
        warnings: List<ImportWarning>,
        input: Input,
        groupName: String,
        sourceName: String,
    ): DocumentParseReport {
        val chapters = ChapterSplitter.split(fullPages, emptyList(), groupName)
        return DocumentParseReport(
            pageCount = pageCount,
            chapters = chapters,
            totalBlanks = 0,
            expectedAnswers = input.answer?.let { AnswerKeyParser.parse(it.text).total } ?: 0,
            matchedAnswers = 0,
            warnings = warnings,
            roles = input.roles,
            groupName = groupName,
            sourceName = sourceName,
        )
    }

    /**
     * 单文件完整版的本地挖空：直接复用 BlancallGenerator.generateWordCloze，
     * 把 WordBlankInfo 映射成章节内 BlankSpec。
     */
    internal fun localClozeBlanks(content: String): List<DocumentBlank> {
        if (content.isBlank()) return emptyList()
        val result = runCatching { BlancallGenerator.generateWordCloze(content) }.getOrNull()
            ?: return emptyList()
        val spans = SentenceSplitter.splitWithPositions(content)
        if (spans.size != result.sentences.size) return emptyList()
        val rebuilt = mutableListOf<DocumentBlank>()
        spans.forEachIndexed { sIdx, span ->
            result.sentences[sIdx].blanks.forEach { blankIndex ->
                val info = result.blanks.getOrNull(blankIndex) ?: return@forEach
                // BlancallGenerator 的空位偏移是**规范句文本**内的偏移；
                // DocumentBlank 要的是原文偏移，必须经 span 映射回去（软换行折叠后两者不同）。
                val (start, endRaw) = span.rawRangeOfTextRange(info.position, info.position + info.originalChar.length)
                val end = endRaw.coerceAtMost(content.length)
                if (end > start) {
                    rebuilt += DocumentBlank(
                        start = start,
                        end = end,
                        answer = info.originalChar,
                        confidence = 0.6f,
                        source = BlankSource.GAP,
                    )
                }
            }
        }
        return rebuilt.sortedBy { it.start }
    }
}
