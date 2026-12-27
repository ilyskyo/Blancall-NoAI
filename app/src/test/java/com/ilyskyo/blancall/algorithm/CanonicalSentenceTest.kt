// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.algorithm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 规范切句（2026-12-15 口径）回归测试。 */
class CanonicalSentenceTest {

    @Test
    fun `中文软换行合并且序号列表各自成句`() {
        val text = "①由细胞膜包裹并由细胞\n和细胞产物构成；\n②由细胞质构成。"
        val s = SentenceSplitter.split(text)
        assertEquals(listOf("①由细胞膜包裹并由细胞和细胞产物构成；", "②由细胞质构成。"), s)
    }

    @Test
    fun `英文软换行补一个空格且连字符保留`() {
        assertEquals(
            listOf("The quick brown fox jumps.", "It is well-known."),
            SentenceSplitter.split("The quick brown\nfox jumps. It is well-\nknown.")
        )
    }

    @Test
    fun `空行即使没有句末标点也是硬边界`() {
        val s = SentenceSplitter.split("第一段没有标点\n\n第二段也没有标点")
        assertEquals(listOf("第一段没有标点", "第二段也没有标点"), s)
    }

    @Test
    fun `CRLF 与 LF 结果一致`() {
        val lf = "第一句缺少句号\n第二行续接。\r\n第二句。"
        val crlf = "第一句缺少句号\n第二行续接。\r\n第二句。"
        assertEquals(SentenceSplitter.split(lf), SentenceSplitter.split(crlf))
        assertEquals(
            listOf("第一句缺少句号第二行续接。", "第二句。"),
            SentenceSplitter.split("第一句缺少句号\r\n第二行续接。\r\n第二句。")
        )
    }

    @Test
    fun `重复句出现两次不合并位置`() {
        val s = SentenceSplitter.splitWithPositions("知识就是力量。中间一句。知识就是力量。")
        assertEquals(3, s.size)
        val key = SentenceSelector.sentenceKey(1L, "知识就是力量。")
        assertEquals(key, SentenceSelector.sentenceKey(1L, s[0].text))
        assertEquals(key, SentenceSelector.sentenceKey(1L, s[2].text))
        assertTrue(s[0].startIndex < s[2].startIndex)
    }

    @Test
    fun `Markdown 标题与无标点列表项不被粘连`() {
        assertEquals(
            listOf("# 标题", "正文一", "1、第一项", "2、第二项"),
            SentenceSplitter.split("# 标题\n正文一\n1、第一项\n2、第二项")
        )
    }

    @Test
    fun `规范文本偏移映射与原文区间可逆`() {
        val text = "word \n next 句子。"
        val spans = SentenceSplitter.splitWithPositions(text)
        assertEquals(1, spans.size)
        val sp = spans[0]
        assertEquals("word next 句子。", sp.text)
        val rawSentence = text.indexOf('句')
        val textSentence = sp.text.indexOf('句')
        assertEquals(textSentence, sp.textOffsetAt(rawSentence))
        val (a, b) = sp.rawRangeOfTextRange(0, sp.text.length)
        assertEquals("word \n next 句子。", text.substring(a, b))
        val (c, d) = sp.rawRangeOfTextRange(sp.text.indexOf("next"), sp.text.indexOf("next") + 4)
        assertEquals("next", text.substring(c, d))
    }

    @Test
    fun `旧口径开关仍保持换行切句`() {
        val text = "这是第一行没有句号\n这是第二行也没有句号"
        assertEquals(2, SentenceSplitter.split(text, treatNewlineAsSentence = true).size)
        assertEquals(1, SentenceSplitter.split(text).size)
    }
}
