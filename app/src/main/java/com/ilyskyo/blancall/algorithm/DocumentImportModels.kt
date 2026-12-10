// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.algorithm

/** 文档在导入流程中的角色。 */
enum class DocumentFileRole {
    FULL,
    BLANK,
    ANSWER,
    UNKNOWN,
}

/** 导入输入文件（页文本已抽取，尚未清洗）。 */
data class DocumentFileInput(
    val index: Int,
    val fileName: String,
    val pageCount: Int,
    val pages: List<String>,
) {
    val text: String get() = pages.joinToString("\n")
}

/** 角色识别结果。 */
data class RoleGuess(
    val role: DocumentFileRole,
    val confidence: Float,
)

/** 空位来源，用于预览与置信度展示。 */
enum class BlankSource {
    /** 完整版 vs 挖空版逐页比对 */
    DIFF,
    /** 文本下划线（___ / ＿） */
    UNDERLINE,
    /** 行内/行首/行尾空隙 */
    GAP,
    /** 表格空单元格 */
    TABLE_CELL,
    /** 括号空 */
    BRACKET,
    /** 答案表里有、但找不到位置 */
    ANSWER_ONLY,
}

/** 页内空位（start/end 是页文本下标）。 */
data class PageBlank(
    val pageIndex: Int,
    val start: Int,
    val end: Int,
    val answer: String,
    val confidence: Float = 1f,
    val source: BlankSource = BlankSource.DIFF,
)

/** 章节内空位（start/end 是章节正文下标）。 */
data class DocumentBlank(
    val start: Int,
    val end: Int,
    val answer: String,
    val confidence: Float = 1f,
    val source: BlankSource = BlankSource.DIFF,
)

/** 问答卡草稿。 */
data class QaDraft(
    val question: String,
    val answer: String,
)

/** 句子卡草稿。 */
data class SentenceDraft(
    /** 原句（背面答案） */
    val sentence: String,
    /** 正面提示（挖空句） */
    val question: String,
)

/** 一个章节的解析结果。 */
data class ChapterPlan(
    val title: String,
    val startPage: Int,
    val endPage: Int,
    val content: String,
    val blanks: List<DocumentBlank>,
    val qaDrafts: List<QaDraft> = emptyList(),
    val sentenceDrafts: List<SentenceDraft> = emptyList(),
) {
    val charCount: Int get() = content.length
}

/** 解析报告里的可本地化警告（算法层不直接产出 UI 文案）。 */
sealed class ImportWarning {
    object FullOnly : ImportWarning()
    object MissingFull : ImportWarning()
    object MissingBlankText : ImportWarning()
    object AnswerUnparsed : ImportWarning()
    data class PageMismatch(val fullPages: Int, val blankPages: Int, val alignedPages: Int) : ImportWarning()
    data class NotSubsequence(val pages: Int) : ImportWarning()
    data class LowMatch(val percent: Int) : ImportWarning()

    /** 只有挖空版+答案版：位置来自版面识别，置信度低于完整版 diff。 */
    data class GeometryMode(
        val candidates: Int,
        val matched: Int,
        val expected: Int,
    ) : ImportWarning()
}

/** 整份文档的解析报告。 */
data class DocumentParseReport(
    val pageCount: Int,
    val chapters: List<ChapterPlan>,
    val totalBlanks: Int,
    val expectedAnswers: Int,
    val matchedAnswers: Int,
    val warnings: List<ImportWarning>,
    val roles: Map<Int, DocumentFileRole>,
    val groupName: String,
    val sourceName: String,
) {
    val matchRate: Float
        get() = if (expectedAnswers <= 0) 1f
        else (matchedAnswers.toFloat() / expectedAnswers).coerceIn(0f, 1f)
}

/** 生成预设。 */
enum class CardPreset {
    LEAN,
    STANDARD,
    FULL,
}
