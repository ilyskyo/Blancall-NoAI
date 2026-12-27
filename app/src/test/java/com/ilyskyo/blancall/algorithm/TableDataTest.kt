// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.algorithm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 表格模型：分隔符解析、规范化、线性化、JSON 编解码、句 → 单元格映射 */
class TableDataTest {

    @Test
    fun `csv 解析支持引号包裹、转义引号与引号内逗号`() {
        val csv = listOf(
            "姓名,简介",
            "张三,\"你好，世界\"",
            "李四,\"他说\"\"行\"\"\"",
        ).joinToString("\n")
        val table = TableCodec.parseDelimited(csv)
        assertEquals(3, table.rowCount)
        assertEquals(2, table.colCount)
        assertEquals(1, table.headerRows)
        assertEquals(listOf("姓名", "简介"), table.rows[0])
        assertEquals(listOf("张三", "你好，世界"), table.rows[1])
        assertEquals(listOf("李四", "他说\"行\""), table.rows[2])
    }

    @Test
    fun `csv 引号内换行折叠为空格并处理 CRLF 与 BOM`() {
        val csv = "\uFEFFa,b\r\n\"x\r\ny\",z\r\n"
        val table = TableCodec.parseDelimited(csv)
        assertEquals(2, table.rowCount)
        assertEquals(listOf("x y", "z"), table.rows[1])
    }

    @Test
    fun `自动嗅探分号与制表符，显式分隔符优先`() {
        val semi = TableCodec.parseDelimited("a;b;c\n1;2;3")
        assertEquals(3, semi.colCount)
        assertEquals(listOf("a", "b", "c"), semi.rows[0])

        val tsvAuto = TableCodec.parseDelimited("a\tb\n1\t2")
        assertEquals(listOf("a", "b"), tsvAuto.rows[0])

        val tsvExplicit = TableCodec.parseDelimited("a\tb\n1\t2", delimiter = '\t')
        assertEquals(2, tsvExplicit.colCount)
        assertEquals(listOf("1", "2"), tsvExplicit.rows[1])
    }

    @Test
    fun `规范化补齐列宽并去掉尾部空行空列，中间空位保留`() {
        val table = TableCodec.normalize(
            listOf(
                listOf("a", "", ""),
                listOf("b", "c", ""),
                listOf("", "", ""),
            )
        )
        assertEquals(2, table.rowCount)
        assertEquals(2, table.colCount)
        assertEquals(1, table.headerRows)
        assertEquals(listOf("a", ""), table.rows[0])
        assertEquals(listOf("b", "c"), table.rows[1])
    }

    @Test
    fun `单行表格默认无表头，显式表头数被夹紧`() {
        val single = TableCodec.normalize(listOf(listOf("a", "b")))
        assertEquals(0, single.headerRows)

        val explicitZero = TableCodec.normalize(listOf(listOf("a"), listOf("b")), headerRows = 0)
        assertEquals(0, explicitZero.headerRows)

        val clamped = TableCodec.normalize(listOf(listOf("a"), listOf("b")), headerRows = 9)
        assertEquals(2, clamped.headerRows)
    }

    @Test
    fun `空表规范化与解码均返回空`() {
        val empty = TableCodec.normalize(listOf(listOf("", ""), listOf("")))
        assertTrue(empty.isEmpty)
        assertEquals(0, empty.rowCount)
        assertNull(TableCodec.decode(TableCodec.encode(empty)))
        assertNull(TableCodec.decode("not json"))
        assertNull(TableCodec.decode(""))
    }

    @Test
    fun `线性化按行优先拼接单元格并用空行分隔，区间准确`() {
        val table = TableCodec.normalize(
            listOf(
                listOf("姓名", "科目"),
                listOf("张三", "数学。英语！"),
            )
        )
        val linear = TableCodec.linearize(table)
        assertEquals("姓名\n\n科目\n\n张三\n\n数学。英语！", linear.text)
        assertEquals(4, linear.spans.size)
        assertEquals(TableCellSpan(0, 0, 0, 2), linear.spans[0])
        assertEquals(TableCellSpan(0, 1, 4, 6), linear.spans[1])
        assertEquals(TableCellSpan(1, 0, 8, 10), linear.spans[2])
        assertEquals(TableCellSpan(1, 1, 12, 18), linear.spans[3])
        linear.spans.forEach { sp ->
            assertEquals(table.rows[sp.row][sp.col], linear.text.substring(sp.start, sp.end))
        }
    }

    @Test
    fun `JSON 编解码往返保留空单元格与表头设置`() {
        val table = TableCodec.normalize(
            listOf(
                listOf("A", "", "C"),
                listOf("1", "", "3"),
            ),
            headerRows = 1,
        )
        val decoded = TableCodec.decode(TableCodec.encode(table))
        assertEquals(table, decoded)
    }

    @Test
    fun `句子到单元格映射：多句同格与无标点单元格`() {
        val table = TableCodec.normalize(
            listOf(
                listOf("姓名", "科目"),
                listOf("张三", "数学。英语！"),
            )
        )
        val content = TableCodec.linearize(table).text
        assertEquals(
            listOf(0, 1, 2, 3, 3),
            TableLayout.sentenceCellIndices(content, table),
        )
        val spans = TableCodec.linearize(table).spans
        val byCell = TableLayout.sentencesByCell(listOf(0, 1, 2, 3, 3), spans.size)
        assertEquals(listOf(listOf(0), listOf(1), listOf(2), listOf(3, 4)), byCell)

        // 单元格没有句末标点：空行是硬边界，不会跨格粘成一句
        val plain = TableCodec.normalize(listOf(listOf("apple", "banana")))
        val plainText = TableCodec.linearize(plain).text
        assertEquals(
            listOf(0, 1),
            TableLayout.sentenceCellIndices(plainText, plain),
        )
    }

    @Test
    fun `线性正文切句与挖空生成在表格文本上保持可用`() {
        val table = TableCodec.normalize(
            listOf(
                listOf("单词", "释义"),
                listOf("apple", "苹果。"),
                listOf("banana", "香蕉。"),
            )
        )
        val content = TableCodec.linearize(table).text
        val sentenceCloze = BlancallGenerator.generateSentenceCloze(content)
        assertTrue(sentenceCloze.blanks.isNotEmpty())
        sentenceCloze.blanks.forEach { blank ->
            assertTrue(blank.sentenceIndex in sentenceCloze.sentences.indices)
        }
        val wordCloze = BlancallGenerator.generateWordCloze(content)
        assertTrue(wordCloze.blanks.isNotEmpty())
        val cells = TableLayout.sentenceCellIndices(content, table)
        assertEquals(sentenceCloze.sentences.size, cells.size)
        assertTrue(cells.all { it >= 0 })
    }
    @Test
    fun `字词候选把 NaHCO3 与 Al(OH)3 当整词（count=1 时直接整式成空）`() {
        val one = TableCodec.normalize(listOf(listOf("名", "式"), listOf("小苏打", "NaHCO3")))
        val c1 = TableCodec.linearize(one).text
        val r1 = BlancallGenerator.generateWordCloze(
            c1, count = 1, focusSentenceIndices = TableLayout.bodySentenceIndices(c1, one)
        )
        assertEquals(listOf("NaHCO3"), r1.blanks.map { it.originalChar })

        val two = TableCodec.normalize(listOf(listOf("名", "式"), listOf("明矾成分", "Al(OH)3")))
        val c2 = TableCodec.linearize(two).text
        val r2 = BlancallGenerator.generateWordCloze(
            c2, count = 1, focusSentenceIndices = TableLayout.bodySentenceIndices(c2, two)
        )
        assertEquals(listOf("Al(OH)3"), r2.blanks.map { it.originalChar })
    }

    @Test
    fun `纯化学式表格要求空数大于候选数时不拆式也不丢空`() {
        val table = TableCodec.normalize(
            listOf(
                listOf("物质", "化学式"),
                listOf("小苏打", "NaHCO3"),
                listOf("熟石灰", "Ca(OH)2"),
                listOf("乙醇", "C2H5OH"),
            )
        )
        val content = TableCodec.linearize(table).text
        val res = BlancallGenerator.generateWordCloze(
            content,
            count = 50,
            focusSentenceIndices = TableLayout.bodySentenceIndices(content, table),
        )
        assertEquals(
            setOf("NaHCO3", "Ca(OH)2", "C2H5OH"),
            res.blanks.map { it.originalChar }.toSet(),
        )
    }
}
