// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.algorithm

/**
 * 文档导入用的文本清洗与归一化。
 *
 * 目标不是“排版还原”，而是让完整版与挖空版在同一口径下逐页可比：
 * - 去控制字符、全角空格、连续空白；
 * - 去掉两版共有的页眉/页脚/页码（否则 diff 会把页码当成答案）；
 * - 归一化时删除所有空白，同时保留 normIndex -> rawIndex 映射，
 *   这样 diff 出来的插入段可以精确映射回正文的字符区间。
 */
object PageTextNormalizer {

    data class NormalizedText(
        val text: String,
        /** norm 下标 -> 原始 text 下标；长度 = text.length + 1（末尾哨兵） */
        val indexMap: IntArray,
    ) {
        fun rawStart(normIndex: Int): Int = indexMap[normIndex.coerceIn(0, indexMap.lastIndex)]
        fun rawEndExclusive(normEnd: Int): Int {
            if (normEnd <= 0) return 0
            val last = indexMap[(normEnd - 1).coerceIn(0, indexMap.lastIndex)]
            return (last + 1).coerceAtMost(indexMap.last())
        }
    }

    /** 单页基础清洗：保留换行，去掉控制字符与不可见空格，压缩连续空白。 */
    fun cleanPage(raw: String): String {
        var s = raw.replace("\r\n", "\n").replace('\r', '\n')
        s = s.replace(Regex("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F\\u007F]"), "")
        s = s.replace('\u3000', ' ')
        s = s.replace(Regex("[\\u00A0\\u2002\\u2003\\u2009\\u202F\\t]"), " ")
        s = s.replace(Regex("[ ]{2,}"), " ")
        // 连续 3 行以上空行压成 1 个空行，避免页间距影响阅读
        s = s.replace(Regex("\\n[ ]*\\n[ ]*\\n+"), "\n\n")
        return s.trim()
    }

    /**
     * 跨页去页眉页脚：
     * - 统计每页首/尾各 2 行，出现于 >=70% 页面的行视为运行页眉/页脚；
     * - 首/尾行中纯数字（页码）一律去掉；
     * - 只处理首尾，避免误删正文中的重复句。
     */
    fun stripRunningHeaders(pages: List<String>): List<String> {
        val cleaned = pages.map(::cleanPage)
        if (cleaned.size < 3) return cleaned
        val repeated = HashSet<String>()
        listOf(0, 1, -1, -2).forEach { offset ->
            val counts = HashMap<String, Int>()
            cleaned.forEach { page ->
                val lines = page.split('\n')
                val idx = if (offset >= 0) offset else lines.size + offset
                val line = lines.getOrNull(idx)?.trim().orEmpty()
                if (line.isNotEmpty()) counts[line] = (counts[line] ?: 0) + 1
            }
            val threshold = maxOf(3, cleaned.size * 7 / 10)
            counts.filterValues { it >= threshold }.keys.forEach { repeated += it }
        }
        if (repeated.isEmpty()) return cleaned
        return cleaned.map { page ->
            val lines = page.split('\n')
            lines.filterIndexed { idx, line ->
                val t = line.trim()
                if (t.isEmpty()) return@filterIndexed true
                if (t in repeated) return@filterIndexed false
                val nearEdge = idx <= 1 || idx >= lines.size - 2
                if (nearEdge && t.matches(Regex("^\\d{1,4}$"))) return@filterIndexed false
                true
            }.joinToString("\n").trim()
        }
    }

    /** 删除所有空白字符（含换行），并记录下标映射。 */
    fun normalize(text: String): NormalizedText {
        val sb = StringBuilder(text.length)
        val map = IntArray(text.length + 1)
        var mapped = 0
        for (i in text.indices) {
            val ch = text[i]
            if (!ch.isWhitespace() && ch != '\u00A0' && ch != '\u3000') {
                sb.append(ch)
            } else {
                continue
            }
            map[mapped++] = i
        }
        // 末尾哨兵：norm 的最后位置映射到原文末尾
        val trimmed = IntArray(mapped + 1)
        System.arraycopy(map, 0, trimmed, 0, mapped)
        trimmed[mapped] = text.length
        return NormalizedText(sb.toString(), trimmed)
    }
}
