// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.algorithm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ParagraphSentenceRangeTest {

    @Test
    fun `paragraphs map to inclusive sentence ranges in order`() {
        val content = "第1章 标题\n\n第一句。第二句。\n第三句续写。\n\n第四句。"
        val ranges = ParagraphSentenceRange.rangesForParagraphs(content)
        // 全文章节切句：0 标题 / 1 第一句 / 2 第二句 / 3 第三句续写 / 4 第四句
        assertEquals(listOf(0..0, 1..3, 4..4), ranges)
    }

    @Test
    fun `duplicate paragraphs map by position rather than text`() {
        val content = "甲段第一句。\n\n乙段第一句。\n\n甲段第一句。"
        assertEquals(
            listOf(0..0, 1..1, 2..2),
            ParagraphSentenceRange.rangesForParagraphs(content),
        )
    }

    @Test
    fun `blank paragraphs are skipped like the reader does`() {
        val content = "\n\n第一句。\n\n   \n\n第二句。\n\n"
        assertEquals(
            listOf(0..0, 1..1),
            ParagraphSentenceRange.rangesForParagraphs(content),
        )
        assertEquals(emptyList<IntRange?>(), ParagraphSentenceRange.rangesForParagraphs(""))
    }

    @Test
    fun `soft line breaks inside a paragraph stay in one sentence`() {
        val content = "①细胞是一个有机体，一切动植物都由细胞发育而来，并由细胞\n和细胞产物构成；\n\n②新细胞是由老细胞分裂产生的。"
        val ranges = ParagraphSentenceRange.rangesForParagraphs(content)
        // 规范切句：软换行留在第一段那一句里，段落 0 覆盖句 0，段落 1 覆盖句 1
        assertEquals(listOf(0..0, 1..1), ranges)
        assertEquals(
            listOf(
                "①细胞是一个有机体，一切动植物都由细胞发育而来，并由细胞和细胞产物构成；",
                "②新细胞是由老细胞分裂产生的。",
            ),
            SentenceSplitter.split(content),
        )
    }

    @Test
    fun `selection parameter parses only canonical non-negative ranges`() {
        assertEquals(3..5, ParagraphSentenceRange.parseSelection("3-5"))
        assertEquals(4..4, ParagraphSentenceRange.parseSelection(" 4-4 "))
        assertEquals(0..0, ParagraphSentenceRange.parseSelection("0-0"))
        assertNull(ParagraphSentenceRange.parseSelection(""))
        assertNull(ParagraphSentenceRange.parseSelection("abc"))
        assertNull(ParagraphSentenceRange.parseSelection("5-3"))
        assertNull(ParagraphSentenceRange.parseSelection("-1-2"))
        assertNull(ParagraphSentenceRange.parseSelection("1-2-3"))
        assertNull(ParagraphSentenceRange.parseSelection("3-"))
        assertNull(ParagraphSentenceRange.parseSelection("3"))
    }
}
