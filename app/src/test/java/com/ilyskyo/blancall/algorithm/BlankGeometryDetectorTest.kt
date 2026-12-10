// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.algorithm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BlankGeometryDetectorTest {

    private fun key(vararg answers: String): AnswerKeyParser.AnswerKey =
        AnswerKeyParser.AnswerKey(mapOf(1 to answers.toList()), answers.size)

    @Test
    fun `bracket is filled and layout gap that already has the answer is skipped`() {
        val result = BlankGeometryDetector.rebuild(
            listOf("细胞（  ）是基本单位。建立者：    达尔文"),
            key("细胞膜", "达尔文"),
        )
        val page = result.pages.single()
        // 行内空隙后面已经紧跟着「达尔文」，它只是排版间距，不能再填一次
        assertEquals("细胞（细胞膜）是基本单位。建立者： 达尔文", page)
        assertEquals(1, result.matchedAnswers)
        assertEquals(listOf("细胞膜"), result.pageBlanks.map { it.answer })
        result.pageBlanks.forEach { blank ->
            assertEquals(blank.answer, page.substring(blank.start, blank.end))
        }
    }

    @Test
    fun `layout gap without following answer is filled`() {
        val result = BlankGeometryDetector.rebuild(
            listOf("建立者：    是达尔文"),
            key("施莱登"),
        )
        assertEquals("建立者：施莱登是达尔文", result.pages.single())
        assertEquals(1, result.matchedAnswers)
    }

    @Test
    fun `underline candidate is replaced and mapped`() {
        val result = BlankGeometryDetector.rebuild(
            listOf("光合作用的场所是____。"),
            key("叶绿体"),
        )
        assertEquals("光合作用的场所是叶绿体。", result.pages.single())
        val blank = result.pageBlanks.single()
        assertEquals("叶绿体", result.pages.single().substring(blank.start, blank.end))
    }

    @Test
    fun `without answers nothing is rebuilt or mapped`() {
        val result = BlankGeometryDetector.rebuild(
            listOf("细胞（  ）是基本单位"),
            AnswerKeyParser.AnswerKey(emptyMap(), 0),
        )
        assertTrue(result.pageBlanks.isEmpty())
        assertEquals(0, result.matchedAnswers)
        assertTrue(result.pages.single().contains("（"))
    }

    @Test
    fun `high confidence candidates win when there are more candidates than answers`() {
        val result = BlankGeometryDetector.rebuild(
            listOf("甲____乙    丙"),
            key("丁"),
        )
        // 下划线（高置信度）被选中；未配答案的行内空隙会被清洗压缩
        assertEquals("甲丁乙 丙", result.pages.single())
        assertEquals(1, result.pageBlanks.size)
        assertEquals("丁", result.pageBlanks.single().answer)
    }
}
