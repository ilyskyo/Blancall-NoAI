// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.algorithm

/**
 * 「纯答案版」解析器。
 *
 * 版式（本套资料）：
 * ```
 * 第 1 页 共 17 项
 * 1.
 * 施莱登
 * 2.
 * 施旺
 * 第 2 页（续） 共 32 项
 * 24.
 * C、H、O、N...
 * ```
 * 页码是**原始 PDF 页码**，不是答案版自身页码；`（续）` 表示同一原页跨答案版多页。
 * 解析失败不抛异常，返回空表，由上层降级为「只用完整版 diff」。
 */
object AnswerKeyParser {

    data class AnswerKey(
        /** 原页码（1 基） -> 该页有序答案 */
        val byPage: Map<Int, List<String>>,
        val total: Int,
    ) {
        val pageCount: Int get() = byPage.size
    }

    private val pageHeader = Regex("第\\s*(\\d+)\\s*页(?:（续）)?\\s*共\\s*(\\d+)\\s*项")
    private val numbered = Regex("^\\s*(\\d+)\\s*[.．、]\\s*(.*)$")

    fun parse(text: String): AnswerKey {
        if (text.isBlank()) return AnswerKey(emptyMap(), 0)
        val byPage = LinkedHashMap<Int, MutableList<String>>()
        // PDF 文本层常用 U+00A0（不断行空格）分隔页码；Java/Kotlin 的 \s 默认不匹配它，
        // 不先归一化会导致「第 1 页 共 17 项」整段识别失败。
        // 另外页头常被 PDF 拆成两行（「第 1 页」/「共 17 项」），先合并成一行再逐行解析。
        val normalized = text.replace('\u00A0', ' ').replace('\u3000', ' ')
            .replace(
                Regex("(\u7B2C\\s*\\d+\\s*\u9875(?:\uFF08\u7EED\uFF09)?)\\s*\\n\\s*(\u5171)"),
                "$1 $2",
            )
        val lines = normalized.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        var currentPage = 0
        var i = 0
        while (i < lines.size) {
            val line = lines[i].trim()
            if (line.isEmpty()) {
                i++
                continue
            }
            val header = pageHeader.find(line)
            if (header != null) {
                currentPage = header.groupValues[1].toIntOrNull() ?: 0
                if (currentPage > 0) byPage.getOrPut(currentPage) { mutableListOf() }
                i++
                continue
            }
            if (currentPage <= 0) {
                i++
                continue
            }
            val m = numbered.matchEntire(line)
            if (m != null) {
                val inline = m.groupValues[2].trim()
                val answer = if (inline.isNotEmpty()) {
                    inline
                } else {
                    var next = i + 1
                    while (next < lines.size && lines[next].trim().isEmpty()) next++
                    if (next < lines.size && pageHeader.find(lines[next].trim()) == null &&
                        numbered.matchEntire(lines[next].trim()) == null
                    ) {
                        i = next
                        lines[next].trim()
                    } else {
                        ""
                    }
                }
                if (answer.isNotEmpty()) {
                    byPage.getOrPut(currentPage) { mutableListOf() }.add(answer)
                }
            }
            i++
        }
        val frozen = byPage.mapValues { it.value.toList() }
        return AnswerKey(frozen, frozen.values.sumOf { it.size })
    }
}
