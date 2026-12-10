// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.algorithm

/**
 * 把文档空位规划成三类练习产物：
 * - 挖空配置（全部有效空，忠实还原原文）；
 * - 问答默写卡（按预设筛选，控制数量）；
 * - 问答句子卡（每句一张，答案=完整原句）。
 *
 * 纯函数，不依赖 Android/存储，便于单测与双版本复用。
 */
object PracticePackagePlanner {

    data class ClozeSpec(
        val sentenceIndex: Int,
        val startInSentence: Int,
        val endInSentence: Int,
    )

    data class Plan(
        val clozeSpecs: List<ClozeSpec> = emptyList(),
        val qaDrafts: List<QaDraft> = emptyList(),
        val sentenceDrafts: List<SentenceDraft> = emptyList(),
        val skippedBlanks: Int = 0,
    )

    private const val LEAN_CAP = 40
    private const val STANDARD_CAP = 80
    private const val SENTENCE_CAP = 60

    private data class Candidate(
        val sentenceIndex: Int,
        val start: Int,
        val end: Int,
        val answer: String,
        val sentence: String,
        val promptLike: Boolean,
    )

    fun plan(
        content: String,
        blanks: List<DocumentBlank>,
        preset: CardPreset = CardPreset.STANDARD,
    ): Plan {
        if (content.isBlank() || blanks.isEmpty()) return Plan()
        val spans = SentenceSpanIndex.build(content)
        if (spans.isEmpty()) return Plan()

        val cloze = mutableListOf<ClozeSpec>()
        val candidates = mutableListOf<Candidate>()
        var skipped = 0
        blanks.sortedBy { it.start }.forEach { blank ->
            val mapped = SentenceSpanIndex.toSentenceBlank(
                content, spans, blank.start, blank.end, blank.answer
            )
            if (mapped == null) {
                skipped++
                return@forEach
            }
            cloze += ClozeSpec(mapped.sentenceIndex, mapped.startInSentence, mapped.endInSentence)
            val sentence = spans[mapped.sentenceIndex].text
            if (sentence.isBlank() || isExcludedSentence(sentence)) {
                skipped++
                return@forEach
            }
            val answer = cleanAnswer(mapped.answer)
            if (answer.isEmpty() || isTrivialAnswer(answer)) {
                skipped++
                return@forEach
            }
            val promptLike = isPromptLike(sentence, mapped.startInSentence)
            candidates += Candidate(
                sentenceIndex = mapped.sentenceIndex,
                start = mapped.startInSentence,
                end = mapped.endInSentence,
                answer = answer,
                sentence = sentence,
                promptLike = promptLike,
            )
        }

        val selected = selectCandidates(candidates, preset)
        val qa = buildQaDrafts(selected)
        // 一问一卡：已经被问答卡覆盖的空，不再生成句子卡；其余空各自生成一张单空句子卡。
        // 这样同一个空不会同时以“问答卡”和“句子卡”出现，避免重复复习。
        val qaKeys = selected.mapTo(HashSet()) { Triple(it.sentenceIndex, it.start, it.end) }
        val sentenceDrafts = buildSentenceDrafts(
            candidates.filterNot { Triple(it.sentenceIndex, it.start, it.end) in qaKeys }
        )
        return Plan(
            clozeSpecs = cloze.distinct(),
            qaDrafts = qa,
            sentenceDrafts = sentenceDrafts,
            skippedBlanks = skipped,
        )
    }

    private fun selectCandidates(
        candidates: List<Candidate>,
        preset: CardPreset,
    ): List<Candidate> {
        val filtered = candidates.filter { c ->
            when (preset) {
                CardPreset.LEAN ->
                    (c.promptLike || c.answer.length in 3..12) && c.answer.length in 2..20
                CardPreset.STANDARD ->
                    c.answer.length in 2..20
                CardPreset.FULL -> true
            }
        }.distinctBy { it.sentenceIndex to (it.start to it.end) }
        val cap = when (preset) {
            CardPreset.LEAN -> LEAN_CAP
            CardPreset.STANDARD -> STANDARD_CAP
            CardPreset.FULL -> Int.MAX_VALUE
        }
        if (filtered.size <= cap) return filtered
        // 均匀抽样：不能只取前 N 个空，否则每章只覆盖开头
        return (0 until cap).map { i ->
            filtered[(i.toLong() * filtered.size / cap).toInt().coerceIn(filtered.indices)]
        }
    }

    private fun buildQaDrafts(selected: List<Candidate>): List<QaDraft> {
        val out = LinkedHashMap<String, QaDraft>()
        selected.forEach { c ->
            val question = buildQuestion(c)
            if (question.isBlank()) return@forEach
            val key = question + "\u0000" + c.answer
            out.putIfAbsent(key, QaDraft(question, c.answer))
        }
        return out.values.toList()
    }

    private fun buildQuestion(c: Candidate): String {
        val s = c.sentence
        val a = c.start.coerceIn(0, s.length)
        val b = c.end.coerceIn(a, s.length)
        if (b <= a) return ""
        val before = s.substring(0, a)
        val after = s.substring(b)
        val marker = "＿＿"
        // 提示式空与普通空展示一致：保留原句，把空替换为下划线。
        // promptLike 只在 LEAN 预设的筛选里使用，不影响问题文本。
        return "$before$marker$after".trim()
    }

    /**
     * 每个空一张单空句子卡。
     *
     * 只接收“没有被问答卡选中”的空；同一句有多个空时，各自成为一张卡，
     * 而不是把多个空塞进同一张卡 —— 一张卡只考一个事实，复习路径才稳定。
     */
    private fun buildSentenceDrafts(candidates: List<Candidate>): List<SentenceDraft> {
        val drafts = mutableListOf<SentenceDraft>()
        candidates.sortedWith(compareBy({ it.sentenceIndex }, { it.start })).forEach { c ->
            val sentence = c.sentence
            if (sentence.isBlank()) return@forEach
            val a = c.start.coerceIn(0, sentence.length)
            val b = c.end.coerceIn(a, sentence.length)
            if (b <= a) return@forEach
            val display = sentence.substring(0, a) + "＿＿" + sentence.substring(b)
            if (display == sentence) return@forEach
            drafts += SentenceDraft(sentence = sentence, question = "\u8865\u5168\uFF1A$display")
        }
        if (drafts.size <= SENTENCE_CAP) return drafts
        return (0 until SENTENCE_CAP).map { i ->
            drafts[(i.toLong() * drafts.size / SENTENCE_CAP).toInt().coerceIn(drafts.indices)]
        }
    }

    private fun isPromptLike(sentence: String, startInSentence: Int): Boolean {
        if (startInSentence <= 0 || startInSentence > sentence.length) return false
        val before = sentence.substring(0, startInSentence).trimEnd()
        return before.endsWith("：") || before.endsWith(":") ||
            before.endsWith("？") || before.endsWith("?") ||
            before.endsWith("____") || before.endsWith("＿＿")
    }

    private fun isExcludedSentence(sentence: String): Boolean {
        val markers = listOf("【判断】", "【解析】", "【答案】", "【例】")
        return markers.any { sentence.contains(it) }
    }

    private fun isTrivialAnswer(answer: String): Boolean {
        if (answer.length == 1 && answer[0] in "×√") return true
        if (answer.matches(Regex("^[A-Da-d]$"))) return true
        if (answer.matches(Regex("^[0-9]+$"))) return true
        if (answer.matches(Regex("^[①-⑳]+$"))) return true
        if (answer.all { it.isWhitespace() || it in "。．.，,；;：:、（）()[]【】" }) return true
        return false
    }

    private fun cleanAnswer(raw: String): String =
        raw.trim().trimEnd('。', '．', '.', '；', ';', '，', ',')
}
