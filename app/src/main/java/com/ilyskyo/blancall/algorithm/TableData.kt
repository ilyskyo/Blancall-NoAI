// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.algorithm

import org.json.JSONArray
import org.json.JSONObject

/**
 * 表格文章的数据模型（纯数据，不依赖 Android）。
 *
 * 文章正文永远存 `content`（由本表线性化得到的纯文本）：
 * - 每个非空单元格是一段，段间用空行分隔；
 * - 于是既有切句 / 挖空 / FSRS / 统计全部照旧跑在 `content` 上，不需要第二套算法；
 * - 展示时再按 [TableLayout] 把「句 → 单元格」映射回表格。
 *
 * 这样表格只是「另一种渲染」，不是另一条学习链路。
 */
data class TableData(
    val rows: List<List<String>>,
    /** 前多少行按表头样式渲染（0 = 无表头） */
    val headerRows: Int = 1,
) {
    val rowCount: Int get() = rows.size
    val colCount: Int get() = rows.maxOfOrNull { it.size } ?: 0

    /** 没有任何非空单元格 = 空表 */
    val isEmpty: Boolean get() = rows.all { row -> row.all { it.isEmpty() } }
}

/** 某个单元格在线性正文里的字符区间 `[start, end)` */
data class TableCellSpan(
    val row: Int,
    val col: Int,
    val start: Int,
    val end: Int,
)

/** 表格线性化结果：正文 + 每个非空单元格对应的字符区间 */
data class TableLinearText(
    val text: String,
    val spans: List<TableCellSpan>,
)

/** 表格的存储 / 解析 / 线性化（全部是纯函数，JVM 单测直接覆盖） */
object TableCodec {

    const val CURRENT_VERSION = 1

    private fun isAsciiWhitespace(c: Char): Boolean =
        c == ' ' || c == '\t' || c == '\n' || c == '\u000B' || c == '\u000C' || c == '\r'

    /**
     * 单元格清洗：折叠换行/连续空白为单空格并去首尾空白（保证一个单元格永远不跨段）。
     *
     * 手写单次扫描替代 `Regex("\\s+").replace`：大表（上万单元格）里每个单元格都走一次正则
     * 会在解析/线性化/启动自愈时放大成明显卡顿；绝大多数单元格不含 ASCII 空白，直接快路径返回。
     */
    fun cleanCell(raw: String): String {
        val n = raw.length
        if (n == 0) return ""
        var hasAsciiWs = false
        for (c in raw) {
            if (isAsciiWhitespace(c)) {
                hasAsciiWs = true
                break
            }
        }
        if (!hasAsciiWs) {
            return if (raw[0].isWhitespace() || raw[n - 1].isWhitespace()) raw.trim() else raw
        }
        val sb = StringBuilder(n)
        var pendingSpace = false
        for (c in raw) {
            if (isAsciiWhitespace(c)) {
                if (sb.isNotEmpty()) pendingSpace = true
            } else {
                if (pendingSpace) {
                    sb.append(' ')
                    pendingSpace = false
                }
                sb.append(c)
            }
        }
        var start = 0
        var end = sb.length
        while (start < end && sb[start].isWhitespace()) start++
        while (end > start && sb[end - 1].isWhitespace()) end--
        return if (start == 0 && end == sb.length) sb.toString() else sb.substring(start, end)
    }

    /**
     * 规范化：清洗每个单元格、行宽补齐到最大列数、去掉尾部全空的行与列。
     * 保留中间的空单元格/空行（它们在表格里是位置信息，不是噪音）。
     */
    fun normalize(rows: List<List<String>>, headerRows: Int = -1): TableData {
        var cleaned = rows.map { row -> row.map(::cleanCell) }
        // 去掉尾部全空行
        while (cleaned.isNotEmpty() && cleaned.last().all { it.isEmpty() }) {
            cleaned = cleaned.dropLast(1)
        }
        if (cleaned.isEmpty()) return TableData(emptyList(), 0)
        val cols = cleaned.maxOf { it.size }
        val padded = cleaned.map { row ->
            if (row.size == cols) row else row + List(cols - row.size) { "" }
        }
        // 去掉尾部全空列
        var lastNonEmptyCol = -1
        for (c in 0 until cols) {
            if (padded.any { it[c].isNotEmpty() }) lastNonEmptyCol = c
        }
        val trimmed = if (lastNonEmptyCol < cols - 1) {
            padded.map { it.subList(0, lastNonEmptyCol + 1) }
        } else padded
        val header = when {
            headerRows >= 0 -> headerRows.coerceIn(0, trimmed.size)
            trimmed.size >= 2 -> 1
            else -> 0
        }
        return TableData(trimmed, header)
    }

    /** 线性化：非空单元格按行优先拼成正文，单元格之间用空行（`\n\n`）分隔 */
    fun linearize(table: TableData): TableLinearText {
        val sb = StringBuilder()
        val spans = ArrayList<TableCellSpan>()
        table.rows.forEachIndexed { r, row ->
            row.forEachIndexed { c, raw ->
                val cell = cleanCell(raw)
                if (cell.isEmpty()) return@forEachIndexed
                if (sb.isNotEmpty()) sb.append("\n\n")
                val start = sb.length
                sb.append(cell)
                spans += TableCellSpan(r, c, start, sb.length)
            }
        }
        return TableLinearText(sb.toString(), spans)
    }

    /** 序列化为文章里的 tableData 字段（JSON 字符串） */
    fun encode(table: TableData): String {
        val root = JSONObject()
        root.put("v", CURRENT_VERSION)
        root.put("header", table.headerRows)
        val rowsArray = JSONArray()
        table.rows.forEach { row ->
            rowsArray.put(JSONArray().apply { row.forEach { put(it) } })
        }
        root.put("rows", rowsArray)
        return root.toString()
    }

    /** 反序列化；格式不对返回 null（调用方回退成普通文本，不让坏数据拖垮页面） */
    fun decode(json: String?): TableData? {
        if (json.isNullOrBlank()) return null
        return runCatching {
            val root = JSONObject(json)
            val rowsArray = root.optJSONArray("rows") ?: return null
            val rows = ArrayList<List<String>>(rowsArray.length())
            for (i in 0 until rowsArray.length()) {
                val arr = rowsArray.optJSONArray(i) ?: continue
                rows += List(arr.length()) { j -> arr.optString(j, "") }
            }
            if (rows.isEmpty()) return null
            val header = root.optInt("header", if (rows.size >= 2) 1 else 0)
            normalize(rows, header).takeIf { !it.isEmpty }
        }.getOrNull()
    }

    // ─────────────────── CSV / TSV ───────────────────

    /**
     * 解析分隔符文本（CSV / TSV，RFC 4180：双引号包裹、`""` 转义、引号内可含分隔符与换行）。
     * @param delimiter null = 自动嗅探（逗号 / 制表符 / 分号取出现最多者）
     */
    fun parseDelimited(text: String, delimiter: Char? = null): TableData {
        val clean = text.removePrefix("\uFEFF")
        val delim = delimiter ?: detectDelimiter(clean)
        val rows = ArrayList<List<String>>()
        var row = ArrayList<String>()
        val cell = StringBuilder()
        var inQuotes = false
        var i = 0
        fun endCell() {
            row.add(cell.toString())
            cell.clear()
        }
        fun endRow() {
            endCell()
            rows.add(row)
            row = ArrayList()
        }
        while (i < clean.length) {
            val c = clean[i]
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < clean.length && clean[i + 1] == '"') {
                        cell.append('"')
                        i += 2
                        continue
                    }
                    inQuotes = false
                    i++
                    continue
                }
                cell.append(c)
                i++
                continue
            }
            when (c) {
                '"' -> if (cell.isEmpty()) inQuotes = true else cell.append(c)
                delim -> endCell()
                '\r' -> {
                    if (i + 1 < clean.length && clean[i + 1] == '\n') i++
                    endRow()
                }
                '\n' -> endRow()
                else -> cell.append(c)
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) endRow()
        return normalize(rows)
    }

    /** 自动嗅探分隔符：只看引号外的字符，取出现次数最多的候选（并列时按逗号 > 制表符 > 分号） */
    fun detectDelimiter(text: String): Char {
        val candidates = charArrayOf(',', '\t', ';')
        val counts = IntArray(candidates.size)
        var inQuotes = false
        var lines = 0
        var i = 0
        while (i < text.length && lines < 12) {
            val c = text[i]
            if (c == '"') {
                inQuotes = !inQuotes
                i++
                continue
            }
            if (!inQuotes) {
                if (c == '\n') {
                    lines++
                } else {
                    val idx = candidates.indexOf(c)
                    if (idx >= 0) counts[idx]++
                }
            }
            i++
        }
        var best = 0
        for (k in 1 until candidates.size) if (counts[k] > counts[best]) best = k
        return if (counts[best] == 0) ',' else candidates[best]
    }
}

/** 句子 → 单元格映射（练习页 / 自定义挖空编辑器共用） */
object TableLayout {

    /** 句索引 → 所在单元格（[TableLinearText.spans] 的下标；-1 = 不在任何单元格内） */
    fun sentenceCellIndices(content: String, table: TableData): List<Int> {
        val spans = TableCodec.linearize(table).spans
        return sentenceCellIndices(content, spans)
    }

    fun sentenceCellIndices(content: String, spans: List<TableCellSpan>): List<Int> {
        if (spans.isEmpty() || content.isEmpty()) return emptyList()
        val sentences = SentenceSplitter.splitWithPositions(content)
        return sentences.map { s ->
            // 区间按 start 升序（线性化按行优先写入），二分找最后一个 start <= pos 的单元格
            var lo = 0
            var hi = spans.size - 1
            var hit = -1
            while (lo <= hi) {
                val mid = (lo + hi) ushr 1
                if (spans[mid].start <= s.startIndex) {
                    hit = mid
                    lo = mid + 1
                } else {
                    hi = mid - 1
                }
            }
            if (hit >= 0 && s.startIndex < spans[hit].end && s.startIndex >= spans[hit].start) hit else -1
        }
    }

    /** 每个单元格（按 spans 下标）拥有的句索引列表（升序） */
    fun sentencesByCell(sentenceCells: List<Int>, cellCount: Int): List<List<Int>> {
        val out = List(cellCount) { ArrayList<Int>() }
        sentenceCells.forEachIndexed { sentenceIdx, cellIdx ->
            if (cellIdx in 0 until cellCount) out[cellIdx].add(sentenceIdx)
        }
        return out
    }

    /**
     * 每个句子所在的行号（-1 = 不在任何非空单元格内）。
     * 用于把「表头行」排除在挖空之外 —— 表头是列名（如「知识点 / 内容 / 要点」），
     * 挖掉之后表格失去语义，用户在练习页只会看到一排编号空框。
     */
    fun sentenceRows(content: String, table: TableData): List<Int> {
        val spans = TableCodec.linearize(table).spans
        return sentenceCellIndices(content, spans).map { spanIdx ->
            spans.getOrNull(spanIdx)?.row ?: -1
        }
    }

    /**
     * 参与背诵的句子下标：排除表头行，且（多列表格）排除第一列。
     *
     * - 表头是列名（「知识点 / 内容 / 要点」），挖掉后表格就只剩编号空框；
     * - 第一列通常是**行名/词条**（「光合作用」「呼吸作用」），它是这一行的线索 ——
     *   全挖掉等于把表格变成一张空白网格，用户既无法定位也背不下来。
     * 单列表格没有可留的行名，只排除表头。
     *
     * 表头为 0 或剩余句子为空时返回 null = 不限制（回退整篇）。
     */
    fun bodySentenceIndices(content: String, table: TableData): Set<Int>? {
        if (table.headerRows <= 0) return null
        val spans = TableCodec.linearize(table).spans
        val cells = sentenceCellIndices(content, spans)
        val keepFirstColumn = table.colCount >= 2
        val body = cells.indices.filter { i ->
            val span = spans.getOrNull(cells[i]) ?: return@filter true
            span.row >= table.headerRows && !(keepFirstColumn && span.col == 0)
        }.toSet()
        return body.takeIf { it.isNotEmpty() }
    }
}
