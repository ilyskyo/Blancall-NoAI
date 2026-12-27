// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.algorithm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** 最小 XLSX 解析器：共享字符串 / 内联字符串 / 数值 / 布尔 / 公式缓存值 / 多工作表 */
class TableXlsxParserTest {

    private fun zipOf(entries: Map<String, String>): ByteArray {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            entries.forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
        return bytes.toByteArray()
    }

    private fun workbook(sheets: List<Pair<String, String>>, rels: List<Pair<String, String>>): String =
        """<?xml version="1.0" encoding="UTF-8"?>
        <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
                  xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
          <sheets>
            ${sheets.joinToString("\n") { (name, rid) -> """<sheet name="$name" sheetId="${sheets.indexOfFirst { it.second == rid } + 1}" r:id="$rid"/>""" }}
          </sheets>
        </workbook>""".trimIndent()

    private fun relsXml(rels: List<Pair<String, String>>): String =
        """<?xml version="1.0" encoding="UTF-8"?>
        <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
          ${rels.joinToString("\n") { (rid, target) -> """<Relationship Id="$rid" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="$target"/>""" }}
        </Relationships>""".trimIndent()

    private fun sheetXml(rows: String): String =
        """<?xml version="1.0" encoding="UTF-8"?>
        <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
          <sheetData>$rows</sheetData>
        </worksheet>""".trimIndent()

    @Test
    fun `解析共享字符串、内联字符串、数值、布尔与公式缓存值`() {
        val bytes = zipOf(
            mapOf(
                "xl/workbook.xml" to workbook(
                    listOf("成绩" to "rId1"),
                    listOf("rId1" to "worksheets/sheet1.xml"),
                ),
                "xl/_rels/workbook.xml.rels" to relsXml(listOf("rId1" to "worksheets/sheet1.xml")),
                "xl/sharedStrings.xml" to """<?xml version="1.0" encoding="UTF-8"?>
                    <sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
                      <si><t>姓名</t></si>
                      <si><r><t>张</t></r><r><t>三</t></r></si>
                      <si><rPh sb="0" eb="1"><t>よう</t></rPh><t>李四</t></si>
                      <si><t>数学</t></si>
                    </sst>""".trimIndent(),
                "xl/worksheets/sheet1.xml" to sheetXml(
                    """
                    <row r="1"><c r="A1" t="s"><v>0</v></c><c r="B1" t="s"><v>3</v></c></row>
                    <row r="2"><c r="A2" t="s"><v>1</v></c><c r="B2"><v>95</v></c><c r="C2" t="b"><v>1</v></c></row>
                    <row r="3"><c r="A3" t="s"><v>2</v></c><c r="B3"><f>SUM(B2:B2)</f><v>95</v></c></row>
                    <row r="4"><c r="A4" t="inlineStr"><is><t>王五</t></is></c><c r="B4"><v>88</v></c></row>
                    """.trimIndent()
                ),
            )
        )
        val table = TableXlsxParser.parse(bytes)!!
        assertEquals(1, table.headerRows)
        assertEquals(4, table.rowCount)
        assertEquals(3, table.colCount)
        assertEquals(listOf("姓名", "数学", ""), table.rows[0])
        assertEquals(listOf("张三", "95", "TRUE"), table.rows[1])
        assertEquals(listOf("李四", "95", ""), table.rows[2])
        assertEquals(listOf("王五", "88", ""), table.rows[3])
    }

    @Test
    fun `多工作表按 workbook 顺序合并并保留表名行`() {
        val bytes = zipOf(
            mapOf(
                "xl/workbook.xml" to workbook(
                    listOf("成绩" to "rId2", "说明" to "rId1"),
                    listOf("rId1" to "worksheets/sheet1.xml", "rId2" to "worksheets/sheet2.xml"),
                ),
                "xl/_rels/workbook.xml.rels" to relsXml(
                    listOf("rId1" to "/xl/worksheets/sheet1.xml", "rId2" to "worksheets/sheet2.xml")
                ),
                "xl/worksheets/sheet1.xml" to sheetXml(
                    """<row r="1"><c r="A1" t="inlineStr"><is><t>备注</t></is></c></row>"""
                ),
                "xl/worksheets/sheet2.xml" to sheetXml(
                    """<row r="1"><c r="A1" t="inlineStr"><is><t>科目</t></is></c></row>
                       <row r="2"><c r="A2" t="inlineStr"><is><t>数学</t></is></c></row>"""
                ),
            )
        )
        val table = TableXlsxParser.parse(bytes)!!
        assertEquals(1, table.headerRows)
        assertEquals(1, table.colCount)
        assertEquals(
            listOf(
                listOf("成绩"),
                listOf("科目"),
                listOf("数学"),
                listOf(""),
                listOf("说明"),
                listOf("备注"),
            ),
            table.rows,
        )
    }

    @Test
    fun `损坏文件与空表返回 null`() {
        assertNull(TableXlsxParser.parse(byteArrayOf(1, 2, 3, 4)))
        assertNull(TableXlsxParser.parse(zipOf(emptyMap())))
        val emptySheet = zipOf(
            mapOf(
                "xl/workbook.xml" to workbook(listOf("空表" to "rId1"), listOf("rId1" to "worksheets/sheet1.xml")),
                "xl/_rels/workbook.xml.rels" to relsXml(listOf("rId1" to "worksheets/sheet1.xml")),
                "xl/worksheets/sheet1.xml" to sheetXml("""<row r="1"><c r="A1" t="inlineStr"><is><t></t></is></c></row>"""),
            )
        )
        assertNull(TableXlsxParser.parse(emptySheet))
    }

    @Test
    fun `列引用换算与稀疏列对齐`() {
        val bytes = zipOf(
            mapOf(
                "xl/workbook.xml" to workbook(listOf("S" to "rId1"), listOf("rId1" to "worksheets/sheet1.xml")),
                "xl/_rels/workbook.xml.rels" to relsXml(listOf("rId1" to "worksheets/sheet1.xml")),
                "xl/worksheets/sheet1.xml" to sheetXml(
                    """<row r="1"><c r="C1" t="inlineStr"><is><t>丙</t></is></c><c t="inlineStr"><is><t>丁</t></is></c></row>"""
                ),
            )
        )
        val table = TableXlsxParser.parse(bytes)!!
        assertEquals(1, table.rowCount)
        assertEquals(4, table.colCount)
        assertEquals(listOf("", "", "丙", "丁"), table.rows[0])
        assertTrue(table.rows[0].size == table.colCount)
    }
}
