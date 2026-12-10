// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.ui.navigation

import com.ilyskyo.blancall.notification.NotificationHelper
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 通知点击路由的穷举测试。
 *
 * 这段映射写错的代价是「点了通知落在首页」，用户说不出哪里不对，线上也未必报错。
 * 每个 [NotificationHelper.NAV_*] 常量都必须有确定的目标；articleId 缺失时要有安全回退。
 */
class NotificationRouteMappingTest {

    @Test
    fun `练习通知按 articleId 直达或回首页`() {
        assertEquals(
            AppRoutes.practice(42),
            notificationRoute(NotificationHelper.NAV_PRACTICE, articleId = 42),
        )
        assertEquals(
            AppRoutes.HOME,
            notificationRoute(NotificationHelper.NAV_PRACTICE, articleId = 0),
        )
    }

    @Test
    fun `练习恢复通知带 resume 参数`() {
        assertEquals(
            AppRoutes.practice(42, resume = true),
            notificationRoute(NotificationHelper.NAV_RESUME_PRACTICE, articleId = 42),
        )
        assertEquals(
            AppRoutes.HOME,
            notificationRoute(NotificationHelper.NAV_RESUME_PRACTICE, articleId = -1),
        )
    }

    @Test
    fun `知识卡片通知始终可用`() {
        assertEquals(
            AppRoutes.knowledgeCards(),
            notificationRoute(NotificationHelper.NAV_KNOWLEDGE_CARDS, articleId = 0),
        )
    }

    @Test
    fun `学习任务通知按 articleId 直达或回任务流`() {
        assertEquals(
            AppRoutes.studyTask(42),
            notificationRoute(NotificationHelper.NAV_STUDY_TASK, articleId = 42),
        )
        assertEquals(
            AppRoutes.STUDY_FLOW,
            notificationRoute(NotificationHelper.NAV_STUDY_TASK, articleId = 0),
        )
    }

    @Test
    fun `旧版统计动作兼容映射`() {
        assertEquals(
            AppRoutes.statistics(42),
            notificationRoute("statistics", articleId = 42),
        )
        assertEquals(
            AppRoutes.OVERVIEW,
            notificationRoute("statistics", articleId = 0),
        )
    }

    @Test
    fun `AI 会话动作按会话 id 直达或回首页`() {
        val action = "test_ai_resume"
        assertEquals(
            AppRoutes.aiResume(9),
            notificationRoute(
                navAction = action,
                articleId = 0,
                aiResumeAction = action,
                aiSessionId = 9,
            ),
        )
        assertEquals(
            AppRoutes.HOME,
            notificationRoute(
                navAction = action,
                articleId = 0,
                aiResumeAction = action,
                aiSessionId = 0,
            ),
        )
    }

    @Test
    fun `未知动作安全回首页`() {
        assertEquals(AppRoutes.HOME, notificationRoute(null, articleId = 42))
        assertEquals(AppRoutes.HOME, notificationRoute("unknown", articleId = 42))
        // AI 动作未注册时也不能被误判
        assertEquals(
            AppRoutes.HOME,
            notificationRoute("test_ai_resume", articleId = 42, aiResumeAction = null),
        )
    }
}
