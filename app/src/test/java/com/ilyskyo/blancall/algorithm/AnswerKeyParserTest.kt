// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.algorithm

import org.junit.Assert.assertEquals
import org.junit.Test

class AnswerKeyParserTest {

    @Test
    fun `按原页码解析续页答案`() {
        val text = """
            2027届高三生物一轮复习知识清单 · 挖空答案
            第 1 页 共 3 项
            1.
            施莱登
            2.
            施旺
            3.
            一切动植物
            第 2 页（续） 共 2 项
            1.
            相对独立
            2.
            统一性
            第 2 页 共 4 项
            3.
            细胞水平
            4.
            合作，共同完成
        """.trimIndent()
        val key = AnswerKeyParser.parse(text)
        assertEquals(2, key.pageCount)
        assertEquals(
            listOf("施莱登", "施旺", "一切动植物", "相对独立", "统一性", "细胞水平", "合作，共同完成"),
            key.byPage[1].orEmpty() + key.byPage[2].orEmpty(),
        )
        assertEquals(7, key.total)
    }

    @Test
    fun `单行答案也能解析`() {
        val text = """
            第 5 页 共 2 项
            1. 脂肪、磷脂和固醇
            2. 良好的储能物质
        """.trimIndent()
        val key = AnswerKeyParser.parse(text)
        assertEquals(listOf("脂肪、磷脂和固醇", "良好的储能物质"), key.byPage[5])
    }
}
