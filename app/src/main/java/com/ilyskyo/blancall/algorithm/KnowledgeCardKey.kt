// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.algorithm

/**
 * 知识卡片记忆键的**类型化解析**。
 *
 * 为什么需要它：句子卡片与问答卡片共用 `s:` 命名空间，靠“第二段是负数 + 第三段是 custom”
 * 区分。此前这套规则散落在 [SentenceSelector]、`KnowledgeCardConfigStore`、`StudyCoach`、
 * 首页与桌面组件里，任何一处漏判都会让问答卡被当成句子卡（文章 id 解析成负数）或反过来。
 * 现在磁盘格式只在这里定义一次，其它地方只消费 [Parsed] / [articleIdOf]。
 *
 * 磁盘格式保持原样，不做迁移：
 * - 句子卡片：`s:<articleId>:<hash16>`（articleId > 0）
 * - 问答卡片：`s:-<cardId>:custom`（cardId > 0）
 */
object KnowledgeCardKey {

    /** 与 [SentenceSelector.SENTENCE_KEY_PREFIX] 同一个字面量；只在这里出现一次。 */
    const val PREFIX = "s:"

    /** 问答卡片键的固定尾段。 */
    const val QA_SUFFIX = "custom"

    /** 解析结果。`Unknown` 只用于容错：调用方应原样保留键，不要静默删数据。 */
    sealed interface Parsed {
        val raw: String

        data class Sentence(val articleId: Long, val hash: String) : Parsed {
            override val raw: String get() = KnowledgeCardKey.sentence(articleId, hash)
        }

        data class Qa(val cardId: Long) : Parsed {
            override val raw: String get() = KnowledgeCardKey.qa(cardId)
        }

        data class Unknown(override val raw: String) : Parsed
    }

    /**
     * 严格解析：只有 articleId > 0 的句子卡、cardId > 0 的问答卡才算有效。
     *
     * `s:5:custom` 这种“正数 + custom”的脏键不猜测意图，归为 [Parsed.Unknown]；
     * `s:-5:abc` 同样归为 Unknown（负数只属于问答卡命名空间）。
     */
    fun parse(raw: String): Parsed {
        if (!raw.startsWith(PREFIX)) return Parsed.Unknown(raw)
        val parts = raw.split(':')
        if (parts.size != 3 || parts[2].isBlank()) return Parsed.Unknown(raw)
        val number = parts[1].toLongOrNull() ?: return Parsed.Unknown(raw)
        if (parts[2] == QA_SUFFIX) {
            return if (number < 0L) Parsed.Qa(-number) else Parsed.Unknown(raw)
        }
        return if (number > 0L) Parsed.Sentence(number, parts[2]) else Parsed.Unknown(raw)
    }

    /** 句子卡键的归属文章；问答卡必须由配置映射提供归属，这里返回 null。 */
    fun articleIdOf(raw: String): Long? = (parse(raw) as? Parsed.Sentence)?.articleId

    /**
     * 旧配置文件的“形似句子键”判定（与历史 `isBuiltinKey` 逐字等价）。
     *
     * 刻意比 [parse] 宽松：历史配置里可能存在 articleId ≤ 0 的 BUILTIN 条目，
     * 它们靠配置自身的文章归属仍可展示。宁可保留脏键让用户可见，也不静默丢卡。
     */
    fun isSentenceShape(raw: String): Boolean {
        if (!raw.startsWith(PREFIX)) return false
        val parts = raw.split(':')
        return parts.size == 3 && parts[1].toLongOrNull() != null && parts[2].isNotBlank()
    }

    /** 是否为合法的问答卡键（`s:-<cardId>:custom`，cardId > 0）。 */
    fun isQa(raw: String): Boolean = parse(raw) is Parsed.Qa

    /** 问答卡数值 id；非问答卡返回 null。 */
    fun qaCardId(raw: String): Long? = (parse(raw) as? Parsed.Qa)?.cardId

    fun sentence(articleId: Long, hash: String): String = "$PREFIX$articleId:$hash"

    fun qa(cardId: Long): String {
        require(cardId > 0L) { "card id must be positive" }
        return "$PREFIX-$cardId:$QA_SUFFIX"
    }
}
