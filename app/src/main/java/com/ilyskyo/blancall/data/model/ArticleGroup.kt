// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.data.model

/**
 * 文章组模型与组库快照（一篇文章最多属于一个组）。
 *
 * - [color] 为 0xRRGGBB；持久化时写 "#RRGGBB"。
 * - [ArticleGroupData.links]：articleId -> groupId；不存在 = 未分组。
 * - 组只做一层：册/章通过文章标题与组详情分节表达，不做树形目录。
 */
data class ArticleGroup(
    val id: Long,
    val name: String,
    val color: Int,
    val createdAt: Long,
    val sortOrder: Int = 0,
    /** 导入来源文件名（可选） */
    val sourceName: String = "",
    /** 来源页数（可选） */
    val sourcePages: Int = 0,
    /** 解析器版本（可选） */
    val parserVersion: Int = 0,
)

/** 组库快照（不可变；由 [com.ilyskyo.blancall.data.repository.ArticleGroupStore] 的 StateFlow 发布） */
data class ArticleGroupData(
    val groups: List<ArticleGroup> = emptyList(),
    val links: Map<Long, Long> = emptyMap(),
) {
    fun groupOf(articleId: Long): ArticleGroup? {
        val groupId = links[articleId] ?: return null
        return groups.firstOrNull { it.id == groupId }
    }

    fun articleIdsOf(groupId: Long): List<Long> =
        links.filterValues { it == groupId }.keys.sorted()
}
