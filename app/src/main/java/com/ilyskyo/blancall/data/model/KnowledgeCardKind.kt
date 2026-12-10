// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.data.model

/**
 * 知识卡片的卡型。
 *
 * - [SENTENCE]：句子卡片。文章原句、补全/挖空句都属于这一种，只进入句子卡片队列。
 * - [QA]：问答卡片。问题 → 答案，可自评，也可进入问答默写。
 *
 * 卡型是**存储层语义**，由 [com.ilyskyo.blancall.data.repository.KnowledgeCardConfigStore.EntryType]
 * 决定：BUILTIN = SENTENCE，CUSTOM = QA。不要用 "question 是否为空" 推断卡型 ——
 * 句子卡片也可以带提示问题（例如文档导入的“补全：…”）。
 */
enum class KnowledgeCardKind {
    SENTENCE,
    QA,
}
