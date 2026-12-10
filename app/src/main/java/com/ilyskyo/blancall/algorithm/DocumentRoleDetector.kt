// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.algorithm

import kotlin.math.abs

/**
 * 识别「完整版 / 挖空版 / 答案版」。
 *
 * 判定顺序：答案版特征最强（页码 + 共 N 项 + 编号列表），先摘出去；
 * 剩下的同页数文件中，字符数明显更少的是挖空版，最多的是完整版。
 * 文件名只做加分，不作为唯一依据。
 */
object DocumentRoleDetector {

    private val pageHeader = Regex("第\\s*\\d+\\s*页")
    private val itemCount = Regex("共\\s*\\d+\\s*项")
    private val numberedLine = Regex("(?m)^\\s*\\d+\\s*\\.\\s*$")

    fun detect(files: List<DocumentFileInput>): Map<Int, RoleGuess> {
        if (files.isEmpty()) return emptyMap()
        if (files.size == 1) {
            val f = files.first()
            val name = f.fileName.lowercase()
            val role = when {
                looksLikeAnswer(f) -> DocumentFileRole.ANSWER
                name.contains("挖空") || name.contains("填空") || name.contains("blank") ->
                    DocumentFileRole.BLANK
                else -> DocumentFileRole.FULL
            }
            return mapOf(f.index to RoleGuess(role, if (role == DocumentFileRole.FULL) 0.55f else 0.85f))
        }

        val answerScores = files.associate { it.index to answerScore(it) }
        val answer = answerScores.maxByOrNull { it.value }?.takeIf { it.value >= 3f }?.key
        val rest = files.filter { it.index != answer }
        val result = mutableMapOf<Int, RoleGuess>()
        if (answer != null) result[answer] = RoleGuess(DocumentFileRole.ANSWER, 0.95f)

        if (rest.size == 1) {
            val other = rest.first()
            val role = when {
                other.fileName.contains("挖空") || other.fileName.contains("填空") ||
                    other.fileName.contains("blank") -> DocumentFileRole.BLANK
                else -> DocumentFileRole.FULL
            }
            result[other.index] = RoleGuess(role, 0.7f)
            return result
        }

        if (rest.isNotEmpty()) {
            val sorted = rest.sortedBy { it.text.length }
            val blank = sorted.first()
            val full = sorted.last()
            // 页数相同且字符数差距足够大时才敢认定；否则两份都按待确认处理
            val pageSame = full.pageCount == blank.pageCount
            val shorter = blank.text.length < full.text.length * 0.95
            val confidence = when {
                pageSame && shorter -> 0.9f
                shorter -> 0.7f
                else -> 0.5f
            }
            result[full.index] = RoleGuess(DocumentFileRole.FULL, confidence)
            result[blank.index] = RoleGuess(DocumentFileRole.BLANK, confidence)
            // 多于两份时剩余文件保持 UNKNOWN，让用户手动指定
            rest.dropLast(1).drop(1).forEach { extra ->
                result[extra.index] = RoleGuess(DocumentFileRole.UNKNOWN, 0.3f)
            }
        }
        return result
    }

    private fun looksLikeAnswer(file: DocumentFileInput): Boolean {
        val text = normalizeSpaces(file.text)
        return pageHeader.findAll(text).count() >= 3 && itemCount.findAll(text).count() >= 3
    }

    private fun answerScore(file: DocumentFileInput): Float {
        val text = normalizeSpaces(file.text)
        var score = 0f
        score += pageHeader.findAll(text).count().coerceAtMost(20) * 0.5f
        score += itemCount.findAll(text).count().coerceAtMost(20) * 1.5f
        val numbered = numberedLine.findAll(text).count()
        if (numbered >= 5) score += 2f
        if (numbered >= 20) score += 2f
        val name = file.fileName.lowercase()
        if (name.contains("答案") || name.contains("answer") || name.contains("key")) score += 3f
        // 答案版通常页数明显少于原文
        if (file.pageCount <= 2) score -= 1f
        return score
    }

    /** 仅用于 UI 提示：两份文件的文本量是否接近（越接近，越像同版式）。 */
    fun textLengthRatio(a: DocumentFileInput, b: DocumentFileInput): Float {
        val max = maxOf(a.text.length, b.text.length).coerceAtLeast(1)
        return abs(a.text.length - b.text.length).toFloat() / max
    }

    private fun normalizeSpaces(text: String): String =
        text.replace('\u00A0', ' ').replace('\u3000', ' ')
}
