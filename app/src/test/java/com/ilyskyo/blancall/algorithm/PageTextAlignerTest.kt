// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.algorithm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PageTextAlignerTest {

    @Test
    fun `逐页找出被删掉的答案片段`() {
        val full = "1.细胞学说（1）建立者：施莱登、施旺\n（2）内容：一切动植物都由细胞发育而来"
        val blank = "1.细胞学说（1）建立者：、\n（2）内容：都由细胞发育而来"
        val result = PageTextAligner.alignPage(0, full, blank)
        assertTrue(result.blankIsSubsequence)
        assertEquals(listOf("施莱登", "施旺", "一切动植物"), result.blanks.map { it.answer })
        result.blanks.forEach { blankItem ->
            assertEquals(blankItem.answer, full.substring(blankItem.start, blankItem.end))
        }
    }

    @Test
    fun `空白版多出字符时判定为非子序列`() {
        val result = PageTextAligner.alignPage(0, "细胞学说", "细胞学说X")
        assertTrue(!result.blankIsSubsequence)
        assertTrue(result.blanks.isEmpty())
    }

    @Test
    fun `换行与空格不影响对齐`() {
        val full = "细胞是一个有机体，一切动植物都由细胞发育而来，并由细胞和细胞产物构成。"
        val blank = "细胞是一个有机体，\n都由细胞发育而来，并由\n构成。"
        val result = PageTextAligner.alignPage(0, full, blank)
        assertTrue(result.blankIsSubsequence)
        assertEquals(listOf("一切动植物", "细胞和细胞产物"), result.blanks.map { it.answer })
    }
}
