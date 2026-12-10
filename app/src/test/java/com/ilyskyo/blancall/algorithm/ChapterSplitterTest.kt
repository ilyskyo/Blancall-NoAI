// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.algorithm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChapterSplitterTest {

    @Test
    fun `按章切分并保留册名前缀`() {
        val pages = listOf(
            "2027届高三生物必修一知识清单\n第1章 走近细胞\n细胞学说建立者：施莱登",
            "第2章 组成细胞的分子\n细胞中的元素：C、H、O",
        )
        val chapter = ChapterSplitter.split(pages, emptyList(), "生物清单")
        assertEquals(2, chapter.size)
        assertEquals("必修一 · 第1章 走近细胞", chapter[0].title)
        assertTrue(chapter[0].content.contains("施莱登"))
        assertTrue(chapter[1].content.contains("C、H、O"))
        assertEquals(0, chapter[0].startPage)
        assertEquals(1, chapter[1].startPage)
    }

    @Test
    fun `页内空位映射到章节内坐标`() {
        val pages = listOf(
            "第1章 走近细胞\n细胞学说建立者：施莱登",
            "第2章 组成细胞的分子\n细胞中的元素：C、H、O",
        )
        val page0 = pages[0]
        val start = page0.indexOf("施莱登")
        val blanks = listOf(PageBlank(0, start, start + 3, "施莱登"))
        val chapter = ChapterSplitter.split(pages, blanks, "生物清单")
        val first = chapter.first()
        val blank = first.blanks.first()
        assertEquals("施莱登", first.content.substring(blank.start, blank.end))
    }

    @Test
    fun `没有标题时按字符分块`() {
        val text = (1..8000).joinToString("") { "细胞" }
        val pages = text.chunked(4000)
        val chapter = ChapterSplitter.split(pages, emptyList(), "无标题文档")
        assertTrue(chapter.isNotEmpty())
        assertTrue(chapter.all { it.content.length <= 45_000 })
    }
}
