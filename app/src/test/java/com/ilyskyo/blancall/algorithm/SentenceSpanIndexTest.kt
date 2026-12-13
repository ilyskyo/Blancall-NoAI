// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.algorithm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SentenceSpanIndexTest {

    @Test
    fun `空位映射到句索引与句内区间`() {
        val content = "细胞是基本单位。细胞膜控制物质进出。"
        val spans = SentenceSpanIndex.build(content)
        assertEquals(2, spans.size)
        val start = content.indexOf("基本单位")
        val blank = SentenceSpanIndex.toSentenceBlank(
            content, spans, start, start + "基本单位".length, "基本单位"
        )
        assertNotNull(blank)
        assertEquals(0, blank!!.sentenceIndex)
        assertEquals("基本单位", blank.answer)
        assertEquals(start, blank.startInSentence)
    }

    @Test
    fun `越界与空答案返回 null`() {
        val content = "细胞是基本单位。"
        val spans = SentenceSpanIndex.build(content)
        assertNull(SentenceSpanIndex.toSentenceBlank(content, spans, -1, 2, "细"))
        assertNull(SentenceSpanIndex.toSentenceBlank(content, spans, 0, content.length + 1, "细胞"))
        assertNull(SentenceSpanIndex.toSentenceBlank(content, spans, 0, 2, " "))
    }

    @Test
    fun `句末标点后的空白归到前一句`() {
        val content = "甲。 乙。"
        val spans = SentenceSpanIndex.build(content)
        val index = SentenceSpanIndex.indexOf(spans, 2)
        assertEquals(0, index)
    }
}
