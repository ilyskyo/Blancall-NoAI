// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.algorithm

/**
 * 单文件完整版的规则问答抽取（NoAI 版也能用）。
 *
 * 只处理高置信度的「提示 → 内容」结构，不猜、不改写：
 * - `X：Y` → Q「X 是什么？」，A「Y」；
 * - `X是Y` / `X称为Y` → Q「X 是什么？」，A「Y」；
 * - `X包括Y` → Q「X 包括哪些？」，A「Y」。
 *
 * AI 增强是 Pro 的可选项，本类保证没有网络也能得到一批可用问答卡。
 */
object PromptQaExtractor {

    private val colon = Regex("^([^：:]{2,40})[：:]\\s*(.{1,120})$")
    private val definition = Regex("^(.{2,30}?)(是|称为|叫做)(.{2,120})$")
    private val include = Regex("^(.{2,30}?)(包括|分为|主要有)(.{2,120})$")

    fun extract(content: String, max: Int = 120): List<QaDraft> {
        if (content.isBlank() || max <= 0) return emptyList()
        val out = LinkedHashMap<String, QaDraft>()
        content.split('\n').forEach { rawLine ->
            val line = rawLine.trim()
            if (line.length !in 6..200) return@forEach
            val answer = when {
                colon.matches(line) -> {
                    val m = colon.matchEntire(line)!!
                    val q = m.groupValues[1].trim()
                    val a = m.groupValues[2].trim()
                    if (isGood(q, a)) QaDraft("$q \u662F\u4EC0\u4E48\uFF1F", clean(a)) else null
                }
                definition.matches(line) -> {
                    val m = definition.matchEntire(line)!!
                    val q = m.groupValues[1].trim()
                    val a = m.groupValues[3].trim()
                    if (isGood(q, a)) QaDraft("$q \u662F\u4EC0\u4E48\uFF1F", clean(a)) else null
                }
                include.matches(line) -> {
                    val m = include.matchEntire(line)!!
                    val q = m.groupValues[1].trim()
                    val a = m.groupValues[3].trim()
                    if (isGood(q, a)) QaDraft("$q \u5305\u62EC\u54EA\u4E9B\uFF1F", clean(a)) else null
                }
                else -> null
            }
            if (answer != null) {
                out.putIfAbsent(answer.question + "\u0000" + answer.answer, answer)
            }
        }
        return out.values.take(max)
    }

    private fun isGood(question: String, answer: String): Boolean {
        if (question.length !in 2..40) return false
        if (answer.length !in 2..120) return false
        if (question.any { it.isDigit() } && question.length < 4) return false
        if (answer.all { it in "。．.，,；;：:、（）()[]【】 " }) return false
        return true
    }

    private fun clean(answer: String): String =
        answer.trim().trimEnd('。', '．', '.', '；', ';', '，', ',')
}
