// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.algorithm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentImportPlannerTest {

    private fun file(index: Int, name: String, pages: List<String>) =
        DocumentFileInput(index, name, pages.size, pages)

    @Test
    fun `完整版加挖空版加答案表端到端`() {
        val fullPages = listOf(
            """
            第1章 走近细胞
            1.细胞学说的建立者：施莱登、施旺。
            2.细胞是一个相对独立的单位。
            """.trimIndent(),
        )
        val blankPages = listOf(
            """
            第1章 走近细胞
            1.细胞学说的建立者：、。
            2.细胞是一个的单位。
            """.trimIndent(),
        )
        val answerPages = listOf(
            """
            第 1 页 共 3 项
            1. 施莱登
            2. 施旺
            3. 相对独立
            """.trimIndent(),
        )
        val report = DocumentImportPlanner.build(
            DocumentImportPlanner.Input(
                full = file(0, "完整版.pdf", fullPages),
                blank = file(1, "挖空版.pdf", blankPages),
                answer = file(2, "答案版.pdf", answerPages),
                groupName = "生物清单",
                preset = CardPreset.STANDARD,
            )
        )
        assertEquals(3, report.totalBlanks)
        assertEquals(3, report.expectedAnswers)
        assertEquals(3, report.matchedAnswers)
        assertEquals(1, report.chapters.size)
        val chapter = report.chapters.first()
        assertEquals(3, chapter.blanks.size)
        assertEquals(3, chapter.qaDrafts.size)
        // 三个空都被短答案问答卡覆盖：不再为同一个空重复生成句子卡
        assertEquals(0, chapter.sentenceDrafts.size)
        assertTrue(chapter.content.contains("施莱登"))
        assertTrue(report.matchRate > 0.99f)
    }

    @Test
    fun `完整版加答案版按页序定位答案`() {
        val fullPages = listOf(
            "第1章 走近细胞\n细胞学说的建立者：施莱登、施旺。\n细胞是一个相对独立的单位。"
        )
        val answerPages = listOf(
            """
            第 1 页 共 2 项
            1. 施莱登、施旺
            2. 相对独立
            """.trimIndent()
        )
        val report = DocumentImportPlanner.build(
            DocumentImportPlanner.Input(
                full = file(0, "完整版.pdf", fullPages),
                blank = null,
                answer = file(1, "答案版.pdf", answerPages),
                groupName = "生物清单",
                preset = CardPreset.STANDARD,
            )
        )
        assertEquals(2, report.expectedAnswers)
        assertEquals(2, report.matchedAnswers)
        assertEquals(2, report.totalBlanks)
        assertTrue(report.warnings.any { it is ImportWarning.AnswerLocated })
        assertEquals(2, report.pageMatches.first().matched)
        assertTrue(report.unmatchedAnswers.isEmpty())
    }

    @Test
    fun `只有完整版时生成本地挖空与规则问答`() {
        val content = "第1章 走近细胞\n细胞学说的建立者：施莱登、施旺。\n细胞是一个相对独立的单位。"
        val report = DocumentImportPlanner.build(
            DocumentImportPlanner.Input(
                full = file(0, "完整版.pdf", listOf(content)),
                blank = null,
                answer = null,
                groupName = "生物清单",
                preset = CardPreset.STANDARD,
            )
        )
        assertEquals(1, report.chapters.size)
        assertTrue(report.chapters.first().blanks.isNotEmpty())
        assertTrue(report.warnings.any { it is ImportWarning.FullOnly })
    }
}
