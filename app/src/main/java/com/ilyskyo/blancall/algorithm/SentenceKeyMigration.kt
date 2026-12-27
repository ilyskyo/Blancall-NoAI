// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.algorithm

/**
 * 句子切分口径统一（2026-12-15）的纯函数迁移规划器。
 *
 * 输入同一篇文章的当前正文与盘上已有句子键：
 * - 用冻结的旧切句（`treatNewlineAsSentence = true`）重算旧片段键；
 * - 用规范切句重算新句键；
 * - 按原文区间包含关系把每个旧片段归属到唯一新句；
 * - 多个旧键归到同一新键时由 [mergeStates] 决定唯一保留状态。
 *
 * 映射只认“同原文重算”的确定性关系，不做文本相似度猜测：找不到唯一归属的旧键
 * 由调用方归档，不删、不乱挂。
 */
object SentenceKeyMigration {

    const val CURRENT_SCHEMA = 2

    data class Plan(
        /** 已有旧键 → 新键（只包含能唯一映射的） */
        val oldToNew: Map<String, String>,
        /** 新键 → 全部来源旧键（已按字典序排序，来源按 key 去重） */
        val newToOldKeys: Map<String, List<String>>,
        /** 旧键文本 → 旧片段文本（识别“答案是否被用户改过”用） */
        val legacyTextByKey: Map<String, String>,
        /** 新键 → 规范句文本 */
        val canonicalTextByKey: Map<String, String>,
        /** 该文章前缀下无法唯一映射的旧键（按字典序） */
        val unmappedOldKeys: List<String>,
    )

    fun plan(articleId: Long, content: String, existingKeys: Set<String>): Plan {
        val prefix = "${KnowledgeCardKey.PREFIX}$articleId:"
        val existingForArticle = existingKeys.filter { it.startsWith(prefix) }.toSet()
        val legacySpans = SentenceSplitter.splitWithPositions(content, treatNewlineAsSentence = true)
        val canonicalSpans = SentenceSplitter.splitWithPositions(content)

        // 每个旧 span 对应的旧键与原文范围（旧 text 已 trim，起止可用 startIndex + text.length）
        data class LegacyOcc(val key: String, val start: Int, val endExclusive: Int, val text: String)

        val occurrences = ArrayList<LegacyOcc>(legacySpans.size)
        val legacyTextByKey = HashMap<String, String>()
        for (sp in legacySpans) {
            if (sp.text.isBlank()) continue
            val key = SentenceSelector.sentenceKey(articleId, sp.text)
            legacyTextByKey.putIfAbsent(key, sp.text)
            val start = sp.startIndex
            val end = start + sp.text.length
            occurrences.add(LegacyOcc(key, start, end, sp.text))
        }
        val canonicalTextByKey = LinkedHashMap<String, String>()
        val canonicalRanges = ArrayList<Triple<String, Int, Int>>() // key,start,end
        for (sp in canonicalSpans) {
            if (sp.text.isBlank()) continue
            val key = SentenceSelector.sentenceKey(articleId, sp.text)
            canonicalTextByKey[key] = sp.text
            canonicalRanges.add(Triple(key, sp.startIndex, sp.endIndex))
        }

        // key -> 归属到的新 key 集合；同一旧文本在文中多处出现且归到不同新句 -> 歧义不迁移
        val targetsByOldKey = HashMap<String, MutableSet<String>>()
        for (occ in occurrences) {
            val newIdx = canonicalRanges.indexOfFirst { (_, start, end) ->
                occ.start >= start && occ.endExclusive <= end
            }
            if (newIdx < 0) continue
            targetsByOldKey.getOrPut(occ.key) { LinkedHashSet() }.add(canonicalRanges[newIdx].first)
        }
        val oldToNew = LinkedHashMap<String, String>()
        val newToOld = LinkedHashMap<String, MutableSet<String>>()
        val unmapped = ArrayList<String>()
        for (key in existingForArticle.sorted()) {
            val targets = targetsByOldKey[key]
            if (targets == null || targets.size != 1) {
                unmapped.add(key)
                continue
            }
            val newKey = targets.first()
            oldToNew[key] = newKey
            newToOld.getOrPut(newKey) { LinkedHashSet() }.add(key)
        }
        // 没在盘上但存在旧 span 的键不必输出；已存在的按 newToOld 分组。
        return Plan(
            oldToNew = oldToNew,
            newToOldKeys = newToOld.mapValues { (_, v) -> v.sorted() }.toSortedMap(),
            legacyTextByKey = legacyTextByKey,
            canonicalTextByKey = canonicalTextByKey,
            unmappedOldKeys = unmapped,
        )
    }

    /**
     * 合并多个旧键的 FSRS 状态（同一新句）。
     *
     * 规则（与计划文档一致）：
     * - 主状态：lastReview 最大 → reviewCount 最大 → stability 最大 → oldKey 字典序最小；
     * - difficulty/stability/due/lastReview/lastRating 全取自主状态（不跨来源拼接）；
     * - reviewCount / lapses 为各来源之和（各来源按 key 去重后，防重复累计；溢出截到 Int.MAX_VALUE）。
     *
     * @param sources 来源 (旧键, 状态)；调用方保证同一 key 只出现一次
     */
    fun mergeStates(sources: List<Pair<String, FsrsEngine.CardState>>): FsrsEngine.CardState {
        require(sources.isNotEmpty()) { "sources must not be empty" }
        val ordered = sources.sortedWith(
            compareByDescending<Pair<String, FsrsEngine.CardState>> { it.second.lastReview }
                .thenByDescending { it.second.reviewCount }
                .thenByDescending { it.second.stability }
                .thenBy { it.first }
        )
        val survivor = ordered.first().second
        var count = 0L
        var lapses = 0L
        for ((_, s) in ordered) {
            count += s.reviewCount.coerceAtLeast(0)
            lapses += s.lapses.coerceAtLeast(0)
        }
        return survivor.copy(
            reviewCount = count.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
            lapses = lapses.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
        )
    }
}
