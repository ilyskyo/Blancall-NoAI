// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.algorithm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AnswerKeyAlignerTest {

    @Test
    fun `按页序定位答案并忽略空白差异`() {
        val pages = listOf("细胞 是 生物体的 基本单位。\n细胞膜 控制 物质进出。")
        val key = AnswerKeyParser.AnswerKey(
            byPage = mapOf(1 to listOf("基本单位", "物质进出")),
            total = 2,
        )
        val result = AnswerKeyAligner.locate(pages, key)
        assertEquals(2, result.pageBlanks.size)
        assertEquals("基本单位", result.pageBlanks[0].answer)
        assertEquals("物质进出", result.pageBlanks[1].answer)
        assertEquals(2, result.pageMatches.first().matched)
        assertTrue(result.unmatched.isEmpty())
        assertEquals(BlankSource.ANSWER_KEY, result.pageBlanks[0].source)
    }

    @Test
    fun `定位不到的答案进入未匹配列表`() {
        val pages = listOf("细胞是基本单位。")
        val key = AnswerKeyParser.AnswerKey(
            byPage = mapOf(1 to listOf("细胞", "不存在的答案")),
            total = 2,
        )
        val result = AnswerKeyAligner.locate(pages, key)
        assertEquals(1, result.pageBlanks.size)
        assertEquals(1, result.unmatched.size)
        assertEquals("不存在的答案", result.unmatched.first().answer)
    }

    @Test
    fun `答案表为空时不产生空位`() {
        val result = AnswerKeyAligner.locate(
            listOf("细胞是基本单位。"),
            AnswerKeyParser.AnswerKey(emptyMap(), 0),
        )
        assertTrue(result.pageBlanks.isEmpty())
        assertTrue(result.pageMatches.isEmpty())
    }
}
