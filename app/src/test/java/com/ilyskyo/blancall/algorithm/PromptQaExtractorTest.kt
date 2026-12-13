// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.algorithm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PromptQaExtractorTest {

    @Test
    fun `冒号结构生成是什么问答`() {
        val out = PromptQaExtractor.extract("细胞学说：细胞是生物体结构和功能的基本单位。")
        assertEquals(1, out.size)
        assertTrue(out[0].question.contains("细胞学说"))
        assertTrue(out[0].answer.contains("基本单位"))
    }

    @Test
    fun `定义句与包括句都能抽取`() {
        val out = PromptQaExtractor.extract(
            """
            细胞膜是细胞的边界。
            细胞器包括线粒体、叶绿体和高尔基体。
            """.trimIndent()
        )
        assertEquals(2, out.size)
        assertTrue(out.any { it.question.contains("细胞膜") })
        assertTrue(out.any { it.question.contains("细胞器") && it.question.contains("哪些") })
    }

    @Test
    fun `过短或纯符号行被跳过`() {
        assertTrue(PromptQaExtractor.extract("：\n甲：").isEmpty())
        assertTrue(PromptQaExtractor.extract("这是一个很长但没有提示结构的普通句子，不应该被抽取成问答卡。").isEmpty())
    }
}
