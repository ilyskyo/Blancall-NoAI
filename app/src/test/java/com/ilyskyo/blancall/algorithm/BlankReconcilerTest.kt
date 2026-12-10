// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.algorithm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BlankReconcilerTest {

    @Test
    fun `相邻两个空被合并时按答案表拆开`() {
        val text = "血Ca2+过低会引起抽搐"
        val merged = PageBlank(
            pageIndex = 0,
            start = 0,
            end = text.length,
            answer = text,
        )
        val result = BlankReconciler.reconcile(text, listOf(merged), listOf("血Ca2+过低会", "引起抽搐"))
        assertEquals(2, result.blanks.size)
        assertEquals("血Ca2+过低会", result.blanks[0].answer)
        assertEquals("引起抽搐", result.blanks[1].answer)
        assertEquals(text.substring(result.blanks[0].start, result.blanks[0].end), result.blanks[0].answer)
        assertEquals(2, result.matchedAnswers)
    }

    @Test
    fun `拆不开时保留原空并统计命中`() {
        val text = "细胞是一个相对独立的单位"
        val blank = PageBlank(0, 0, text.length, text)
        val result = BlankReconciler.reconcile(text, listOf(blank), listOf("相对独立", "单位"))
        assertEquals(1, result.blanks.size)
        assertEquals(2, result.matchedAnswers)
    }

    @Test
    fun `拆分不会超出原空范围`() {
        val text = "前缀ABC后缀"
        val blank = PageBlank(0, 2, 5, "ABC")
        val result = BlankReconciler.reconcile(text, listOf(blank), listOf("A", "BC"))
        assertTrue(result.blanks.all { it.start >= 2 && it.end <= 5 })
    }
}
