// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.algorithm

import org.junit.Assert.assertEquals
import org.junit.Test

class DocumentRoleDetectorTest {

    private fun file(index: Int, name: String, pages: Int, text: String) =
        DocumentFileInput(index, name, pages, text.split('\n'))

    @Test
    fun `三份文件按答案版 挖空版 完整版识别`() {
        val answerText = buildString {
            repeat(4) { i ->
                append("第 ${i + 1} 页 共 2 项\n1.\n甲\n2.\n乙\n")
            }
        }
        val full = file(0, "教材完整版.pdf", 4, "第一章 细胞\n细胞是基本单位。\n".repeat(20))
        val blank = file(1, "教材挖空版.pdf", 4, "第一章 细胞\n是基本单位。\n".repeat(20))
        val answer = file(2, "教材纯答案版.pdf", 2, answerText)
        val roles = DocumentRoleDetector.detect(listOf(full, blank, answer))
        assertEquals(DocumentFileRole.FULL, roles[0]?.role)
        assertEquals(DocumentFileRole.BLANK, roles[1]?.role)
        assertEquals(DocumentFileRole.ANSWER, roles[2]?.role)
    }

    @Test
    fun `单份文件默认完整版`() {
        val roles = DocumentRoleDetector.detect(
            listOf(file(0, "复习资料.pdf", 3, "第一章 细胞\n细胞是基本单位。"))
        )
        assertEquals(DocumentFileRole.FULL, roles[0]?.role)
    }

    @Test
    fun `单份文件文件名含挖空时识别为挖空版`() {
        val roles = DocumentRoleDetector.detect(
            listOf(file(0, "复习资料_挖空版.pdf", 3, "第一章 细胞\n是基本单位。"))
        )
        assertEquals(DocumentFileRole.BLANK, roles[0]?.role)
    }
}
