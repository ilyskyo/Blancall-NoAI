// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.ui.navigation

import com.ilyskyo.blancall.notification.NotificationHelper

/**
 * 通知动作 → 应用内路由。
 *
 * 抽成纯函数的原因：这段 `when` 以前埋在 Activity 里，只有真机点通知才能验证；
 * 一旦哪个分支写错，用户看到的是「点了通知落在首页」——静默失败，极难发现。
 * 现在它是纯 Kotlin，单测可以覆盖每一个 [NotificationHelper.NAV_*] 常量。
 *
 * @param aiResumeAction Pro 版「AI 回复完成」动作值（Std 无 AI，传 null）
 * @param aiSessionId AI 会话 id，仅 [aiResumeAction] 命中时使用
 */
internal fun notificationRoute(
    navAction: String?,
    articleId: Long,
    aiResumeAction: String? = null,
    aiSessionId: Long = 0L,
): String = when (navAction) {
    NotificationHelper.NAV_PRACTICE ->
        if (articleId > 0) AppRoutes.practice(articleId) else AppRoutes.HOME
    // 练习进行中：resume=true 才会从 practice_state 恢复答题现场，而不是重新开始
    NotificationHelper.NAV_RESUME_PRACTICE ->
        if (articleId > 0) AppRoutes.practice(articleId, resume = true) else AppRoutes.HOME
    NotificationHelper.NAV_KNOWLEDGE_CARDS -> AppRoutes.knowledgeCards()
    NotificationHelper.NAV_STUDY_TASK ->
        if (articleId > 0) AppRoutes.studyTask(articleId) else AppRoutes.STUDY_FLOW
    // 旧版本发出去的通知里可能还留着这个值（PendingIntent 会在系统里存很久），保留映射
    "statistics" -> if (articleId > 0) AppRoutes.statistics(articleId) else AppRoutes.OVERVIEW
    else -> if (aiResumeAction != null && navAction == aiResumeAction) {
        if (aiSessionId > 0) AppRoutes.aiResume(aiSessionId) else AppRoutes.HOME
    } else {
        AppRoutes.HOME
    }
}
