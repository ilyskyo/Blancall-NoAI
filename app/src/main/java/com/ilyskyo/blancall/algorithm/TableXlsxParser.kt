// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.algorithm

import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

/**
 * 最小 XLSX 读取器：只取单元格文本 / 数值（公式取缓存值），不处理样式与合并单元格。
 *
 * XLSX = zip + 少量 XML（sharedStrings / workbook / worksheets），不引第三方库；
 * 只用 java.util.zip + javax.xml，Android 与 JVM 单测都能直接跑。
 */
object TableXlsxParser {

    /** 单个 zip 条目解压上限（防 zip 炸弹把内存撑爆） */
    private const val MAX_ENTRY_BYTES = 32 * 1024 * 1024

    fun parse(bytes: ByteArray): TableData? {
        val entries = readEntries(bytes) ?: return null
        val sharedStrings = entries["xl/sharedStrings.xml"]?.let { parseSharedStrings(it) }.orEmpty()
        val sheetRefs = resolveSheets(entries)
        if (sheetRefs.isEmpty()) return null

        val sheets = ArrayList<Pair<String, List<List<String>>>>()
        for ((path, name) in sheetRefs) {
            val xml = entries[path] ?: continue
            val rows = parseSheetRows(xml, sharedStrings)
            if (rows.any { row -> row.any { it.isNotBlank() } }) sheets += name to rows
        }
        if (sheets.isEmpty()) return null

        val merged = ArrayList<List<String>>()
        for ((name, rows) in sheets) {
            if (sheets.size > 1) {
                if (merged.isNotEmpty()) merged += listOf(listOf(""))
                merged += listOf(listOf(name))
            }
            merged += rows
        }
        val table = TableCodec.normalize(merged, headerRows = if (merged.size >= 2) 1 else 0)
        return table.takeIf { !it.isEmpty }
    }

    // ─────────────────── zip ───────────────────

    private fun readEntries(bytes: ByteArray): Map<String, ByteArray>? {
        val out = LinkedHashMap<String, ByteArray>()
        return try {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    val name = entry.name.removePrefix("/")
                    if (!entry.isDirectory && isWanted(name)) {
                        out[name] = zip.readBytesLimited(MAX_ENTRY_BYTES) ?: return null
                    }
                    entry = zip.nextEntry
                }
            }
            out
        } catch (_: Exception) {
            null
        }
    }

    private fun isWanted(name: String): Boolean =
        name == "xl/sharedStrings.xml" ||
            name == "xl/workbook.xml" ||
            name == "xl/_rels/workbook.xml.rels" ||
            (name.startsWith("xl/worksheets/") && name.endsWith(".xml"))

    private fun ZipInputStream.readBytesLimited(limit: Int): ByteArray? {
        val buf = ByteArrayOutputStream()
        val tmp = ByteArray(8192)
        var total = 0
        while (true) {
            val n = read(tmp)
            if (n < 0) break
            total += n
            if (total > limit) return null
            buf.write(tmp, 0, n)
        }
        return buf.toByteArray()
    }

    // ─────────────────── XML ───────────────────

    private fun parseXml(bytes: ByteArray): Element? {
        return try {
            val factory = DocumentBuilderFactory.newInstance()
            runCatching { factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { factory.isExpandEntityReferences = false }
            val builder = factory.newDocumentBuilder()
            builder.parse(ByteArrayInputStream(bytes)).documentElement
        } catch (_: Exception) {
            null
        }
    }

    /** 工作表顺序（路径 + 表名）：优先按 workbook.xml 的 sheet 顺序 + rels；失败则按文件名排序 */
    private fun resolveSheets(entries: Map<String, ByteArray>): List<Pair<String, String>> {
        val wbBytes = entries["xl/workbook.xml"]
        val relsBytes = entries["xl/_rels/workbook.xml.rels"]
        if (wbBytes != null && relsBytes != null) {
            val rels = HashMap<String, String>()
            parseXml(relsBytes)?.let { root ->
                val list = root.getElementsByTagName("Relationship")
                for (i in 0 until list.length) {
                    val el = list.item(i) as? Element ?: continue
                    val id = el.getAttribute("Id")
                    val target = el.getAttribute("Target")
                    if (id.isNotEmpty() && target.isNotEmpty()) {
                        val normalized = target.removePrefix("/").let {
                            if (it.startsWith("xl/")) it else "xl/$it"
                        }
                        rels[id] = normalized
                    }
                }
            }
            val ordered = ArrayList<Pair<String, String>>()
            parseXml(wbBytes)?.let { root ->
                val sheets = root.getElementsByTagName("sheet")
                for (i in 0 until sheets.length) {
                    val el = sheets.item(i) as? Element ?: continue
                    val rid = el.getAttribute("r:id").ifEmpty { el.getAttribute("id") }
                    val target = rels[rid]
                    if (target != null && entries.containsKey(target)) {
                        ordered += target to el.getAttribute("name").ifBlank { "#${ordered.size + 1}" }
                    }
                }
            }
            if (ordered.isNotEmpty()) return ordered
        }
        return entries.keys
            .filter { it.startsWith("xl/worksheets/") && it.endsWith(".xml") }
            .sortedWith(compareBy({ it.substringAfterLast("sheet").substringBefore('.').toIntOrNull() ?: Int.MAX_VALUE }, { it }))
            .map { path -> path to (path.substringAfterLast("sheet").substringBefore('.').ifBlank { path }) }
    }

    private fun parseSharedStrings(bytes: ByteArray): List<String> {
        val root = parseXml(bytes) ?: return emptyList()
        val out = ArrayList<String>()
        val list = root.getElementsByTagName("si")
        for (i in 0 until list.length) {
            val el = list.item(i) as? Element ?: continue
            out += collectText(el)
        }
        return out
    }

    /** 收集 `<si>` / `<is>` 下所有 `<t>` 文本，跳过注音（rPh / phoneticPr） */
    private fun collectText(parent: Element): String {
        val sb = StringBuilder()
        fun walk(node: Node) {
            if (node is Element) {
                val tag = node.tagName.substringAfter(':')
                if (tag == "rPh" || tag == "phoneticPr") return
                if (tag == "t") {
                    sb.append(node.textContent)
                    return
                }
            }
            var child = node.firstChild
            while (child != null) {
                walk(child)
                child = child.nextSibling
            }
        }
        walk(parent)
        return sb.toString()
    }

    private fun parseSheetRows(bytes: ByteArray, sharedStrings: List<String>): List<List<String>> {
        val root = parseXml(bytes) ?: return emptyList()
        val rowMap = HashMap<Int, HashMap<Int, String>>()
        var maxRow = 0
        var maxCol = 0
        val rowNodes = root.getElementsByTagName("row")
        for (i in 0 until rowNodes.length) {
            val rowEl = rowNodes.item(i) as? Element ?: continue
            val rowIdx = rowEl.getAttribute("r").toIntOrNull()?.minus(1) ?: (i)
            val cellMap = rowMap.getOrPut(rowIdx) { HashMap() }
            var nextCol = 0
            var child = rowEl.firstChild
            while (child != null) {
                val cellEl = child as? Element
                if (cellEl != null && cellEl.tagName.substringAfter(':') == "c") {
                    val ref = cellEl.getAttribute("r")
                    val colIdx = columnIndex(ref) ?: nextCol
                    nextCol = colIdx + 1
                    val type = cellEl.getAttribute("t")
                    val value = when (type) {
                        "s" -> firstDescendantText(cellEl, "v")?.trim()?.toIntOrNull()
                            ?.let { sharedStrings.getOrNull(it) } ?: ""
                        "inlineStr" -> firstDescendantElement(cellEl, "is")?.let { collectText(it) } ?: ""
                        "b" -> if (firstDescendantText(cellEl, "v")?.trim() == "1") "TRUE" else "FALSE"
                        "e" -> ""
                        else -> firstDescendantText(cellEl, "v") ?: ""
                    }
                    if (value.isNotEmpty()) {
                        cellMap[colIdx] = value
                        if (rowIdx > maxRow) maxRow = rowIdx
                        if (colIdx > maxCol) maxCol = colIdx
                    }
                }
                child = child.nextSibling
            }
        }
        if (rowMap.isEmpty()) return emptyList()
        val rows = ArrayList<List<String>>(maxRow + 1)
        for (r in 0..maxRow) {
            val cells = rowMap[r]
            val row = ArrayList<String>(maxCol + 1)
            for (c in 0..maxCol) row.add(cells?.get(c) ?: "")
            rows += row
        }
        return rows
    }

    private fun firstDescendantText(parent: Element, tag: String): String? {
        val list = parent.getElementsByTagName(tag)
        if (list.length == 0) return null
        return (list.item(0) as? Element)?.textContent
    }

    private fun firstDescendantElement(parent: Element, tag: String): Element? {
        val list = parent.getElementsByTagName(tag)
        if (list.length == 0) return null
        return list.item(0) as? Element
    }

    /** "C12" → 列下标 2（0 起）；格式不对返回 null */
    private fun columnIndex(ref: String): Int? {
        if (ref.isEmpty()) return null
        var n = 0
        var seen = false
        for (ch in ref) {
            val up = ch.uppercaseChar()
            if (up in 'A'..'Z') {
                n = n * 26 + (up - 'A' + 1)
                seen = true
            } else break
        }
        return if (seen) n - 1 else null
    }
}
