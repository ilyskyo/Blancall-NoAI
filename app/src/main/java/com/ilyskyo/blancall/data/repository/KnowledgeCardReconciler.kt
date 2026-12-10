// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.data.repository

import com.ilyskyo.blancall.algorithm.KnowledgeCardKey

/**
 * 知识卡片跨存储的**启动对账**（补偿事务）。
 *
 * 问答卡的问题/答案只存在 `knowledge_card_configs.json`，记忆状态存在 `fsrs_state.json`。
 * 删除一套配置时由界面先删配置、再删对应的 FSRS 键；两步之间进程被杀就会留下孤儿状态。
 * 孤儿不会让界面出错（到期统计会按“有配置只认配置卡”过滤掉它），但会永久占存储，
 * 而且一旦用户重建同 id 的卡就会突然继承旧进度。
 *
 * 这里在每次启动后做一次幂等对账：只清理**问答卡**里已无任何配置引用的键。
 * 句子卡不动 —— 它可能对应文章原句，删掉就真丢学习进度了。
 *
 * 安全边界：配置读盘失败（[KnowledgeCardConfigStore.allEntryKeysOrNull] 返回 null）时整体跳过。
 */
object KnowledgeCardReconciler {

    /**
     * @return 实际清理的键数量；读盘失败或无需清理时返回 0
     */
    fun pruneOrphanQaStates(
        configStore: KnowledgeCardConfigStore,
        fsrsStore: FsrsStateStore,
    ): Int {
        val referenced = configStore.allEntryKeysOrNull() ?: return 0
        val orphans = fsrsStore.allSentenceStates().keys.filter { key ->
            KnowledgeCardKey.isQa(key) && key !in referenced
        }
        if (orphans.isEmpty()) return 0
        return fsrsStore.removeSentenceKeys(orphans)
    }
}
