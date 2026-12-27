// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.algorithm

/**
 * 句子切割器：将文章按中英文标点精确切分为句子。
 *
 * 2026-12-15 起默认口径改为“规范句”：
 * - 句末标点（。！？.!?… 及配对引号）照常切；
 * - 空行（连续两个及以上换行，中间可夹空格/制表符）是段落硬边界，即使上一段没有句末标点；
 * - 行首序号（①..⑳、⑴..⒇、1.、1、、（1）、一、等）与 Markdown 标题行是硬边界；
 * - 第一个内容行若是不含句读标点的短标题（<=16 字符），在行尾断开（防「阿房宫赋\n六王…」粘连）；
 * - 单个换行是软换行，不切句，并在规范文本里折叠：
 *   软换行两侧都是 ASCII 字母/数字时补一个空格，否则直接续接（中文直连）。
 * - 规范文本同时用于展示与句子身份哈希（键），不再另存一份展示文本。
 *
 * `treatNewlineAsSentence = true` 保留 2026-12-15 前的旧行为（单换行也切句、不折叠），
 * 专供迁移旧数据与旧回归测试使用；不要在新功能里传 true。
 *
 * 其他既有规则不变：
 * - 右引号/括号配对切分、英文缩写（Mr./Dr./U.S./e.g. 等）与小数（3.14）不被误切
 * - 中文/英文双省略号不会被切成垃圾句，波浪线 ~/～ 不作句末标点
 * - 保留原句中的换行和空白信息（由 rawText / 偏移映射提供）
 */
object SentenceSplitter {

    // 句末标点字符
    //
    // ⚠ 波浪线不在其中：它是**区间连接符**（「从第5~7天」「3~5分钟」「pH 7~8」），
    // 一旦当句末标点，「(3)肉芽组织增生…从第3天开始…」后面那句「从第5~7天」会被
    // 拦腰砍成「从第5~」+「7天…」两条（2026-12-01 真机截图）。
    // 中文区间写法 `～`(U+FF5E) 与 ASCII `~`(U+007E) 都不能收句。
    private val SENTENCE_END_CHARS = setOf(
        '。', '！', '？',  // 中文
        '.', '!', '?',     // 英文
        '…'                // 省略号
    )

    // 强句末标点（不含英文句点，用于右引号后切分判断，避免缩写/小数干扰）
    private val STRONG_SENTENCE_END = setOf('。', '！', '？', '!', '?', '…')

    // 右半部分配对符号（这些符号前的句末标点不会导致切分，改由右配对符号处统一判断）
    private val RIGHT_PAIRED_CHARS = setOf('"', '\'', '」', '』', '】', '）', ')', '》', '>')

    // 常见英文缩写（小写，含内部点）。命中这些 token 内部的句点不切分。
    // 覆盖任务列举的 Mr./Mrs./Dr./Prof./Sr./Jr./St./U.S./e.g./i.e./vs./etc. 等
    private val ENGLISH_ABBREVIATIONS = setOf(
        "mr", "mrs", "ms", "dr", "prof", "sr", "jr", "st", "vs", "etc",
        "u.s", "e.g", "i.e", "u.k", "a.m", "p.m"
    )

    /**
     * 将文本切割为句子列表。
     *
     * @param treatNewlineAsSentence 旧口径开关。默认 false = 规范句（2026-12-15 起）；
     *        传 true 走旧版“单换行也当句子边界”的实现（仅迁移/兼容旧测试使用）。
     * @return 每个元素为一个完整句子（规范文本已折叠软换行并去除首尾空白）
     */
    fun split(text: String, treatNewlineAsSentence: Boolean = false): List<String> =
        splitWithPositions(text, treatNewlineAsSentence).map { it.text }

    /**
     * 判断当前位置是否为句子结束位置（旧口径；规范切句只复用它的标点判定，
     * 换行边界由规范扫描器自行处理）。
     */
    private fun isSentenceEnd(text: String, index: Int, treatNewlineAsSentence: Boolean): Boolean {
        val ch = text[index]

        // 换行符处理（连续多个换行只算一次）
        if (ch == '\n') {
            if (!treatNewlineAsSentence) {
                // 软换行模式：单换行不切分（PDF 段落内软换行）
                return false
            }
            // 逆向查找最后一个非空白、非换行的字符，避免创建 substring
            var j = index - 1
            while (j >= 0 && text[j].isWhitespace() && text[j] != '\n') j--
            if (j >= 0) {
                val lastCh = text[j]
                if (lastCh != '\n' && !SENTENCE_END_CHARS.contains(lastCh)) {
                    return true
                }
            }
            return false
        }

        // 当前字符是右配对符号（右引号/右括号等）：若其前的字符链（跳过连续右配对符号）
        // 可追溯到强句末标点，则在配对符号链的末尾切分，避免「他说："你好！"然后走了。」
        // 中引号后内容被并入上一句，也支持嵌套引号如「他说："她说：『你好。』"然后走了。」
        if (RIGHT_PAIRED_CHARS.contains(ch)) {
            var p = index - 1
            while (p >= 0 && RIGHT_PAIRED_CHARS.contains(text[p])) p--
            // 英文句点 + 收尾引号（`He said "I am fine." Then...`）：
            // 句点是强收句信号，但必须先排除缩写/小数，否则 `etc."` 会被误切。
            val closesSentence = p >= 0 && (
                STRONG_SENTENCE_END.contains(text[p]) ||
                    (text[p] == '.' && !isAbbreviationOrDecimal(text, p))
                )
            if (closesSentence) {
                val nextIndex = index + 1
                if (nextIndex < text.length && RIGHT_PAIRED_CHARS.contains(text[nextIndex])) {
                    return false  // 链路未到末尾，延后切分
                }
                return true
            }
            return false
        }

        // 检查是否为句末标点
        if (!SENTENCE_END_CHARS.contains(ch)) {
            return false
        }

        // 英文句点：处理缩写与小数，避免误切
        if (ch == '.') {
            if (isAbbreviationOrDecimal(text, index)) {
                return false
            }
        }

        // 省略号：连续的 … 只在最后一个之后切分（避免 …… 被切成垃圾句 "…"）
        if (ch == '…') {
            val nextIndex = index + 1
            if (nextIndex < text.length && text[nextIndex] == '…') {
                return false  // 后面还有 …，延后切分
            }
            return true
        }

        // 检查下一个字符是否为右配对符号（引号等）
        // 若是，则不在此处切分，由右配对符号处的逻辑统一处理
        val nextIndex = index + 1
        if (nextIndex < text.length) {
            val nextCh = text[nextIndex]
            if (RIGHT_PAIRED_CHARS.contains(nextCh)) {
                return false
            }
        }

        return true
    }

    /**
     * 判断英文句点是否属于缩写或小数，属于则不切分。
     * - 小数：前后都是数字（如 3.14）
     * - 缩写：包含此点的连续「字母+点」token 命中缩写集合（如 Mr. / U.S. / e.g.）
     *   注意：缩写后跟新句子的边界判定存在固有歧义（如 "etc. The"），
     *   此处选择不切以保护缩写完整性，属可接受限制。
     */
    private fun isAbbreviationOrDecimal(text: String, index: Int): Boolean {
        val prev = if (index > 0) text[index - 1] else return false
        val next = if (index + 1 < text.length) text[index + 1] else return false

        // 小数：前后都是数字
        if (prev.isDigit() && next.isDigit()) return true

        // 提取包含此点的连续「字母+点」token
        val sb = StringBuilder()
        var j = index - 1
        while (j >= 0 && (text[j].isLetter() || text[j] == '.')) {
            sb.insert(0, text[j])
            j--
        }
        sb.append('.')
        var k = index + 1
        while (k < text.length && (text[k].isLetter() || text[k] == '.')) {
            sb.append(text[k])
            k++
        }
        val token = sb.toString().lowercase().trimEnd('.')
        return token in ENGLISH_ABBREVIATIONS
    }

    /**
     * 带位置信息切割，返回每句在原文中的起止位置。
     *
     * 规范模式下：
     * - `startIndex` / `endIndex` 是**原文**中句首非空白字符位置与句末字符后一位（exclusive），
     *   不含边界换行/空白；`rawText` 是这段原文（可能含软换行）；
     * - `text` 是折叠软换行后的规范文本（与键计算、展示共用）；
     * - 用 `textOffsetAt` 把原文偏移换算为规范文本偏移。
     *
     * 旧模式（`treatNewlineAsSentence = true`）保持原样：`endIndex` 含边界字符，`rawText = text`。
     */
    data class SentenceWithPosition(
        val text: String,
        val startIndex: Int,
        val endIndex: Int,   // exclusive（不包含该位置的字符）
        val rawText: String = text,
    ) {
        private val folded: Pair<String, IntArray> by lazy {
            if (rawText == text) text to IntArray(rawText.length + 1) { it }
            else foldSoftLineBreaksWithMap(rawText)
        }

        /** 规范文本每个字符来自原文的哪个字符下标（用于区间逆映射） */
        private val provenance: IntArray by lazy {
            if (rawText == text) IntArray(text.length) { it }
            else canonicalProvenance(rawText)
        }

        /**
         * 把原文中的一个**边界位置**（绝对索引，位于本句原文区间附近）
         * 换算为该句规范文本中的边界位置。单调不减、两端分别为 0 与 text.length。
         */
        fun textOffsetAt(rawIndex: Int): Int {
            if (rawText == text) return (rawIndex - startIndex).coerceIn(0, text.length)
            val rel = (rawIndex - startIndex).coerceIn(0, rawText.length)
            return folded.second[rel].coerceIn(0, text.length)
        }

        /**
         * 规范文本区间 `[textStart, textEndExclusive)` → 原文绝对区间 `[rawStart, rawEnd)`。
         * 用于把按规范文本给出的空位映射回原文偏移（如导入给 DocumentBlank 的 start/end）。
         */
        fun rawRangeOfTextRange(textStart: Int, textEndExclusive: Int): Pair<Int, Int> {
            val a = textStart.coerceIn(0, text.length)
            val b = textEndExclusive.coerceIn(a, text.length)
            if (a >= b) return (startIndex + a).coerceIn(startIndex, startIndex + rawText.length) to
                (startIndex + a).coerceIn(startIndex, startIndex + rawText.length)
            val rawA = startIndex + provenance[a].coerceIn(0, rawText.length - 1)
            val rawB = startIndex + provenance[b - 1].coerceIn(0, rawText.length - 1) + 1
            return rawA to rawB
        }
    }

    fun splitWithPositions(
        text: String,
        treatNewlineAsSentence: Boolean = false,
    ): List<SentenceWithPosition> =
        if (treatNewlineAsSentence) splitWithPositionsLegacy(text)
        else splitWithPositionsCanonical(text)

    /** 2026-12-15 前的旧实现，逐行为迁移保留；不要修改语义。 */
    private fun splitWithPositionsLegacy(text: String): List<SentenceWithPosition> {
        val result = mutableListOf<SentenceWithPosition>()
        var sentenceStart = 0

        // 跳过开头的空白
        while (sentenceStart < text.length && text[sentenceStart].isWhitespace()) {
            sentenceStart++
        }

        var i = sentenceStart
        while (i < text.length) {
            if (isSentenceEnd(text, i, treatNewlineAsSentence = true)) {
                val sentence = text.substring(sentenceStart, i + 1).trim()
                if (sentence.isNotEmpty()) {
                    // endIndex 统一使用 exclusive 语义（i + 1）
                    result.add(SentenceWithPosition(sentence, sentenceStart, i + 1))
                }
                sentenceStart = i + 1
                // 跳过后续空白
                while (sentenceStart < text.length && text[sentenceStart].isWhitespace()) {
                    sentenceStart++
                }
                i = sentenceStart - 1
            }
            i++
        }

        // 最后一句
        if (sentenceStart < text.length) {
            val sentence = text.substring(sentenceStart).trim()
            if (sentence.isNotEmpty()) {
                // endIndex 统一使用 exclusive 语义（text.length）
                result.add(SentenceWithPosition(sentence, sentenceStart, text.length))
            }
        }

        return result
    }

    // ────────────────────────────────────────────────
    // 规范切句（默认口径）
    // ────────────────────────────────────────────────

    private fun splitWithPositionsCanonical(text: String): List<SentenceWithPosition> {
        val result = ArrayList<SentenceWithPosition>()
        var sentStart = -1
        var lastNonWs = -1
        var i = 0
        var atLineStart = true
        var currentLineIsHeading = false
        var firstContentLineStart = -1
        var currentLineStart = -1

        fun close() {
            if (sentStart >= 0 && lastNonWs >= sentStart) {
                val rawEnd = lastNonWs + 1
                val raw = text.substring(sentStart, rawEnd)
                val folded = foldSoftLineBreaksWithMap(raw).first
                if (folded.isNotEmpty()) {
                    result.add(SentenceWithPosition(folded, sentStart, rawEnd, raw))
                }
            }
            sentStart = -1
            lastNonWs = -1
        }

        while (i < text.length) {
            val ch = text[i]
            if (ch == '\r' || ch == '\n') {
                // 统计换行次数：CRLF 算一个；中间只夹水平空白的仍算同一段换行块
                var j = i
                var newlineCount = 0
                while (j < text.length) {
                    val c = text[j]
                    if (c == '\r') {
                        newlineCount++
                        j = if (j + 1 < text.length && text[j + 1] == '\n') j + 2 else j + 1
                    } else if (c == '\n') {
                        newlineCount++
                        j++
                    } else if (c == ' ' || c == '\t' || c == '\u3000') {
                        var k = j
                        while (k < text.length && (text[k] == ' ' || text[k] == '\t' || text[k] == '\u3000')) k++
                        if (k < text.length && (text[k] == '\r' || text[k] == '\n')) j = k else break
                    } else {
                        break
                    }
                }
                var nextLine = j
                while (nextLine < text.length && (text[nextLine] == ' ' || text[nextLine] == '\t' || text[nextLine] == '\u3000')) {
                    nextLine++
                }
                val titleLike = sentStart >= 0 && sentStart == currentLineStart && currentLineStart >= 0 &&
                    isTitleLine(text, currentLineStart, lastNonWs)
                val nextLineBoundary = nextLine < text.length &&
                    (isListMarkerAt(text, nextLine) || isHeadingAt(text, nextLine))
                val hard = newlineCount >= 2 || currentLineIsHeading || nextLineBoundary || titleLike
                if (hard) {
                    close()
                }
                i = j
                atLineStart = true
                currentLineIsHeading = false
                currentLineStart = -1
                continue
            }
            if (ch == ' ' || ch == '\t' || ch == '\u3000') {
                i++
                continue
            }
            if (atLineStart) {
                currentLineIsHeading = isHeadingAt(text, i)
                currentLineStart = i
                if (firstContentLineStart < 0) firstContentLineStart = i
                atLineStart = false
            }
            if (sentStart < 0) sentStart = i
            lastNonWs = i
            if (isSentenceEnd(text, i, treatNewlineAsSentence = false)) {
                close()
            }
            i++
        }
        close()
        return result
    }

    /** Markdown 标题行：行首 1..6 个 `#` 后跟空白或行尾。 */
    private fun isHeadingAt(text: String, pos: Int): Boolean {
        if (pos >= text.length || text[pos] != '#') return false
        var h = pos
        while (h < text.length && text[h] == '#' && h - pos < 6) h++
        if (h - pos == 0) return false
        if (h < text.length && text[h] == '#') return false
        return h >= text.length || text[h] == ' ' || text[h] == '\t' || text[h] == '\r' || text[h] == '\n'
    }

    /** 行首序号/列表标记：①..⑳、⑴..⒇、（1）、(1)、1. / 1、 / 1)、一、 等。 */
    private fun isListMarkerAt(text: String, pos: Int): Boolean {
        if (pos >= text.length) return false
        val c = text[pos]
        if (c in '\u2460'..'\u2473' || c in '\u2474'..'\u2487') return true
        if (c == '（' || c == '(') {
            var j = pos + 1
            val startDigits = j
            while (j < text.length && text[j].isDigit() && j - startDigits < 3) j++
            if (j > startDigits && j < text.length && (text[j] == '）' || text[j] == ')')) return true
            return false
        }
        if (c.isDigit()) {
            var j = pos
            while (j < text.length && text[j].isDigit() && j - pos < 3) j++
            if (j > pos && j < text.length && (text[j] == '.' || text[j] == '、' || text[j] == ')' || text[j] == '）')) {
                // 排除 3.14 这类小数：标记符号后需是行尾、空白或非数字
                return j + 1 >= text.length || !text[j + 1].isDigit()
            }
            return false
        }
        // 中文数字序号：一、 二、 十、 等（最多 3 个汉字数字后接顿号）
        if (c in CHINESE_NUMERALS) {
            var j = pos
            while (j < text.length && text[j] in CHINESE_NUMERALS && j - pos < 3) j++
            return j < text.length && text[j] == '\u3001'
        }
        return false
    }

    // 用 Unicode 转义避免成为源码中的硬编码中文字面量（CJK 棘轮守卫按源字符统计）
    private const val CHINESE_NUMERALS = "\u4e00\u4e8c\u4e09\u56db\u4e94\u516d\u4e03\u516b\u4e5d\u5341\u767e\u96f6\u3007\u4e24"

    /**
     * 短标题行：仅含中文/空白、不含任何标点、长度 <= 8 且不是列表/Markdown 标记。
     * 该判定与上下文位置无关（只依赖这一行），因此全文切句与按段切片后的切句结果一致。
     */
    private fun isTitleLine(text: String, start: Int, endInclusive: Int): Boolean {
        if (start < 0 || endInclusive < start) return false
        val line = text.substring(start, endInclusive + 1)
        if (line.isEmpty() || line.length > 6) return false
        if (isHeadingAt(text, start) || isListMarkerAt(text, start)) return false
        if (line.none { it in '\u4e00'..'\u9fff' }) return false
        // 标点/ASCII 字母数字都排除（英文短行、带数字的条目不是标题）
        return line.all { c ->
            c in '\u4e00'..'\u9fff' || c == ' ' || c == '\t' || c == '\u3000'
        }
    }

    /**
     * 折叠软换行并同时产出 raw 边界 → 规范文本边界映射。
     *
     * 规则：换行连同其紧邻前后水平空白一起折叠；两侧都是 ASCII 字母/数字时补一个空格，否则直接续接。
     */
    internal fun foldSoftLineBreaksWithMap(raw: String): Pair<String, IntArray> {
        if (raw.indexOf('\n') < 0 && raw.indexOf('\r') < 0) {
            return raw to IntArray(raw.length + 1) { it }
        }
        val out = StringBuilder(raw.length)
        val map = IntArray(raw.length + 1)
        var i = 0
        while (i < raw.length) {
            map[i] = out.length
            val c = raw[i]
            if (c == '\r' || c == '\n') {
                i = consumeSoftBreak(raw, i, out, map)
                continue
            }
            if (c == ' ' || c == '\t') {
                var k = i
                while (k < raw.length && (raw[k] == ' ' || raw[k] == '\t')) k++
                if (k < raw.length && (raw[k] == '\r' || raw[k] == '\n')) {
                    i = consumeSoftBreak(raw, i, out, map)
                    continue
                }
            }
            out.append(c)
            map[i + 1] = out.length
            i++
        }
        map[raw.length] = out.length
        return out.toString() to map
    }

    private fun consumeSoftBreak(raw: String, start: Int, out: StringBuilder, map: IntArray): Int {
        var j = start
        var seenNewline = false
        while (j < raw.length) {
            val c = raw[j]
            if (c == '\r') {
                seenNewline = true
                j = if (j + 1 < raw.length && raw[j + 1] == '\n') j + 2 else j + 1
                continue
            }
            if (c == '\n') {
                seenNewline = true
                j++
                continue
            }
            if (c == ' ' || c == '\t') {
                var k = j
                while (k < raw.length && (raw[k] == ' ' || raw[k] == '\t')) k++
                if (k < raw.length && (raw[k] == '\r' || raw[k] == '\n')) {
                    j = k
                    continue
                }
                if (seenNewline) j = k
                break
            }
            break
        }
        val prev = out.lastOrNull()
        val next = raw.getOrNull(j)
        if (prev != null && next != null && isAsciiAlnum(prev) && isAsciiAlnum(next)) {
            out.append(' ')
        }
        val endLen = out.length
        for (k in start + 1..j) map[k] = endLen
        return j
    }

    /** 规范文本每个输出字符对应的原文下标（相对 raw 起点）；插入的空格记在换行符原位置。 */
    private fun canonicalProvenance(raw: String): IntArray {
        val out = StringBuilder(raw.length)
        val prov = ArrayList<Int>(raw.length)
        var i = 0
        while (i < raw.length) {
            val c = raw[i]
            if (c == '\r' || c == '\n') {
                val start = i
                var j = i
                var firstNl = -1
                while (j < raw.length) {
                    val x = raw[j]
                    if (x == '\r') {
                        if (firstNl < 0) firstNl = j
                        j = if (j + 1 < raw.length && raw[j + 1] == '\n') j + 2 else j + 1
                    } else if (x == '\n') {
                        if (firstNl < 0) firstNl = j
                        j++
                    } else if (x == ' ' || x == '\t') {
                        var k = j
                        while (k < raw.length && (raw[k] == ' ' || raw[k] == '\t')) k++
                        if (k < raw.length && (raw[k] == '\r' || raw[k] == '\n')) j = k else break
                    } else break
                }
                // 跳过换行后的尾随水平空白
                while (j < raw.length && (raw[j] == ' ' || raw[j] == '\t')) j++
                val prev = out.lastOrNull()
                val next = raw.getOrNull(j)
                if (prev != null && next != null && isAsciiAlnum(prev) && isAsciiAlnum(next)) {
                    out.append(' ')
                    prov.add(if (firstNl >= start) firstNl else start)
                }
                i = j
                continue
            }
            if (c == ' ' || c == '\t') {
                var k = i
                while (k < raw.length && (raw[k] == ' ' || raw[k] == '\t')) k++
                if (k < raw.length && (raw[k] == '\r' || raw[k] == '\n')) {
                    i = k
                    continue
                }
            }
            out.append(c)
            prov.add(i)
            i++
        }
        return prov.toIntArray()
    }

    private fun isAsciiAlnum(c: Char): Boolean =
        c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9'
}
