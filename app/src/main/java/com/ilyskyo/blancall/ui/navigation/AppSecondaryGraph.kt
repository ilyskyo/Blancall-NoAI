// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.ui.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.navigation.NavController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.ilyskyo.blancall.algorithm.ParagraphSentenceRange
import com.ilyskyo.blancall.ui.common.Motion
import com.ilyskyo.blancall.ui.common.MotionFade
import com.ilyskyo.blancall.ui.common.HeroEntry
import com.ilyskyo.blancall.ui.common.RevealPageShell
import com.ilyskyo.blancall.ui.common.revealEnter
import com.ilyskyo.blancall.ui.common.revealExit
import com.ilyskyo.blancall.ui.common.revealPopEnter
import com.ilyskyo.blancall.ui.common.revealPopExit
import com.ilyskyo.blancall.ui.home.KnowledgeCardScreen
import com.ilyskyo.blancall.ui.import.ImportScreen
import com.ilyskyo.blancall.ui.import.ShareImportScreen
import com.ilyskyo.blancall.ui.list.ListScreen
import com.ilyskyo.blancall.ui.practice.PracticeScreen
import com.ilyskyo.blancall.ui.practice.QaDictationScreen
import com.ilyskyo.blancall.ui.cloze.CustomClozeEditScreen
import com.ilyskyo.blancall.ui.cloze.CustomClozeListScreen
import com.ilyskyo.blancall.ui.settings.SettingsScreen
import com.ilyskyo.blancall.ui.statistics.StatisticsScreen
import com.ilyskyo.blancall.ui.statistics.MistakeNotebookScreen
import com.ilyskyo.blancall.ui.statistics.PracticeHistoryScreen
import com.ilyskyo.blancall.ui.search.SearchScreen
import com.ilyskyo.blancall.ui.tag.TagDetailScreen
import com.ilyskyo.blancall.ui.tag.TagManagerScreen
import com.ilyskyo.blancall.ui.viewmodel.BlancallMode
import com.ilyskyo.blancall.ui.viewmodel.SectionMode

internal fun androidx.navigation.NavGraphBuilder.appSecondaryDestinations(
    navController: androidx.navigation.NavController,
    transitions: AppNavTransitions,
    sharedText: String?,
    onSharedTextConsumed: () -> Unit,
) {
    composable(
        AppRoutes.IMPORT,
        enterTransition = transitions.enterSlide,
        exitTransition = transitions.exitSlide,
        popExitTransition = transitions.popExitSlide,
        popEnterTransition = transitions.popEnterSlide
    ) {
        ImportScreen(navController)
    }

    composable(
        AppRoutes.IMPORT_DOC,
        enterTransition = transitions.enterSlide,
        exitTransition = transitions.exitSlide,
        popExitTransition = transitions.popExitSlide,
        popEnterTransition = transitions.popEnterSlide
    ) {
        com.ilyskyo.blancall.ui.import.DocumentImportScreen(navController)
    }

    composable(
        AppRoutes.SHARE_IMPORT,
        enterTransition = transitions.enterSlide,
        exitTransition = transitions.exitSlide,
        popExitTransition = transitions.popExitSlide,
        popEnterTransition = transitions.popEnterSlide
    ) {
        ShareImportScreen(
            navController = navController,
            initialText = sharedText,
            onInitialConsumed = onSharedTextConsumed
        )
    }

    composable(
        route = AppRoutes.CUSTOM_CLOZE_LIST_PATTERN,
        arguments = listOf(
            navArgument(AppRoutes.Args.ARTICLE_ID) { type = NavType.LongType },
            navArgument(AppRoutes.Args.PICK) {
                type = NavType.StringType
                defaultValue = "false"
            }
        ),
        enterTransition = transitions.enterSlide,
        exitTransition = transitions.exitSlide,
        popExitTransition = transitions.popExitSlide,
        popEnterTransition = transitions.popEnterSlide
    ) { backStackEntry ->
        val articleId = backStackEntry.longArg(AppRoutes.Args.ARTICLE_ID, 0L)
        val pick = backStackEntry.arguments?.getString(AppRoutes.Args.PICK) == "true"
        CustomClozeListScreen(navController, articleId, pick)
    }

    composable(
        route = AppRoutes.CUSTOM_CLOZE_EDIT_PATTERN,
        arguments = listOf(
            navArgument(AppRoutes.Args.ARTICLE_ID) { type = NavType.LongType },
            navArgument(AppRoutes.Args.CONFIG_ID) {
                type = NavType.LongType
                defaultValue = -1L
            },
            navArgument(AppRoutes.Args.PICK) {
                type = NavType.StringType
                defaultValue = "false"
            },
            navArgument(AppRoutes.Args.SELECT) {
                type = NavType.StringType
                defaultValue = ""
            }
        ),
        enterTransition = transitions.enterSlide,
        exitTransition = transitions.exitSlide,
        popExitTransition = transitions.popExitSlide,
        popEnterTransition = transitions.popEnterSlide
    ) { backStackEntry ->
        val articleId = backStackEntry.longArg(AppRoutes.Args.ARTICLE_ID, 0L)
        val configId = backStackEntry.longArg(AppRoutes.Args.CONFIG_ID, -1L)
        val pick = backStackEntry.arguments?.getString(AppRoutes.Args.PICK) == "true"
        val selection = ParagraphSentenceRange.parseSelection(
            backStackEntry.stringArg(AppRoutes.Args.SELECT, "")
        )
        CustomClozeEditScreen(
            navController,
            articleId,
            configId,
            pick,
            initialSelection = selection,
        )
    }

    composable(
        route = AppRoutes.QA_DICTATION_PATTERN,
        arguments = listOf(
            navArgument(AppRoutes.Args.ARTICLE_ID) { type = NavType.LongType }
        ),
        enterTransition = transitions.enterSlide,
        exitTransition = transitions.exitSlide,
        popExitTransition = transitions.popExitSlide,
        popEnterTransition = transitions.popEnterSlide
    ) { backStackEntry ->
        val articleId = backStackEntry.longArg(AppRoutes.Args.ARTICLE_ID, 0L)
        QaDictationScreen(navController, articleId)
    }

    composable(
        route = AppRoutes.QA_DICTATION_GROUP_PATTERN,
        arguments = listOf(navArgument(AppRoutes.Args.ARTICLE_IDS) { type = NavType.StringType }),
        enterTransition = transitions.enterSlide,
        exitTransition = transitions.exitSlide,
        popExitTransition = transitions.popExitSlide,
        popEnterTransition = transitions.popEnterSlide
    ) { backStackEntry ->
        val ids = backStackEntry.arguments?.getString(AppRoutes.Args.ARTICLE_IDS)
            .orEmpty().split(",").mapNotNull { it.toLongOrNull() }
        if (ids.isNotEmpty()) QaDictationScreen(navController, ids)
    }

    composable(
        route = AppRoutes.PRACTICE_PATTERN,
        arguments = listOf(
            navArgument(AppRoutes.Args.ARTICLE_ID) { type = NavType.LongType },
            navArgument(AppRoutes.Args.MODE) {
                type = NavType.StringType
                defaultValue = ""
            },
            navArgument(AppRoutes.Args.RESUME) {
                type = NavType.StringType
                defaultValue = "false"
            },
            navArgument(AppRoutes.Args.SECTION_MODE) {
                type = NavType.StringType
                defaultValue = ""
            },
            navArgument(AppRoutes.Args.CONFIG_ID) {
                type = NavType.LongType
                defaultValue = -1L
            },
            navArgument(AppRoutes.Args.FOCUS_SENTENCE) {
                // 句级薄弱榜直达（B3-1）：只练该句所在段；-1 = 不聚焦
                type = NavType.IntType
                defaultValue = -1
            },
            navArgument(AppRoutes.Args.ONE_SHOT) {
                // 一次性挖空 token（遮挡转练 / 错题只练这一批）；0 = 无
                type = NavType.LongType
                defaultValue = 0L
            },
            navArgument(AppRoutes.Args.BUDGET) {
                // 时间预算（分钟）；0 = 无。到点只提醒收尾，不强制中断。
                type = NavType.IntType
                defaultValue = 0
            },
            navArgument(AppRoutes.Args.GUIDE) {
                // 使用引导进入：模式选择卡上多一句「先选模式再拖标题」的说明
                type = NavType.BoolType
                defaultValue = false
            }
        ),
        enterTransition = transitions.enterSlide,
        exitTransition = transitions.exitSlide,
        popExitTransition = transitions.popExitSlide,
        popEnterTransition = transitions.popEnterSlide
    ) { backStackEntry ->
        val articleId = backStackEntry.longArg(AppRoutes.Args.ARTICLE_ID, 0L)
        val modeStr = backStackEntry.stringArg(AppRoutes.Args.MODE, "")
        val resumeStr = backStackEntry.stringArg(AppRoutes.Args.RESUME, "false")
        val sectionModeStr = backStackEntry.stringArg(AppRoutes.Args.SECTION_MODE, "")
        val initialMode = try { BlancallMode.valueOf(modeStr) } catch (_: IllegalArgumentException) { null }
        val initialSectionMode = try { SectionMode.valueOf(sectionModeStr) } catch (_: IllegalArgumentException) { null }
        PracticeScreen(
            navController, listOf(articleId), initialMode,
            resume = resumeStr == "true",
            initialSectionMode = initialSectionMode,
            initialConfigId = backStackEntry.longArg(AppRoutes.Args.CONFIG_ID, -1L),
            initialFocusSentence = backStackEntry.intArg(AppRoutes.Args.FOCUS_SENTENCE, -1)
        )
    }

    composable(
        route = AppRoutes.CROSS_PATTERN,
        arguments = listOf(
            navArgument(AppRoutes.Args.ARTICLE_IDS) { type = NavType.StringType },
            navArgument(AppRoutes.Args.BUDGET) {
                type = NavType.IntType
                defaultValue = 0
            }
        ),
        enterTransition = transitions.enterSlide,
        exitTransition = transitions.exitSlide,
        popExitTransition = transitions.popExitSlide,
        popEnterTransition = transitions.popEnterSlide
    ) { backStackEntry ->
        val idsStr = backStackEntry.stringArg(AppRoutes.Args.ARTICLE_IDS, "")
        val ids = idsStr.split(",").mapNotNull { it.toLongOrNull() }
        if (ids.isEmpty()) {
            // ids 为空时不进入练习（避免 PracticeScreen 永远"准备中"），返回首页
            LaunchedEffect(Unit) {
                navController.navigate(AppRoutes.HOME) {
                    popUpTo(AppRoutes.HOME) { inclusive = true }
                }
            }
        } else {
            PracticeScreen(navController, ids)
        }
    }

    composable(
        AppRoutes.SETTINGS,
        enterTransition = transitions.enterSlide,
        exitTransition = transitions.exitSlide,
        popExitTransition = transitions.popExitSlide,
        // 返回时下层（设置页）不位移、只淡入，见 transitions.popEnterFade 的说明
        popEnterTransition = transitions.popEnterFade
    ) {
        SettingsScreen(navController)
    }

    composable(
        AppRoutes.TODAY_PLAN,
        enterTransition = { fadeIn(MotionFade.alpha(MotionFade.enter)) },
        exitTransition = { fadeOut(MotionFade.alpha(MotionFade.exit)) },
        popExitTransition = { fadeOut(MotionFade.alpha(MotionFade.exit)) },
        popEnterTransition = { fadeIn(MotionFade.alpha(MotionFade.enter)) }
    ) {
        HeroEntry(this) {
            com.ilyskyo.blancall.ui.home.TodayPlanScreen(navController)
        }
    }

    composable(
        AppRoutes.DUE_LIST,
        enterTransition = { fadeIn(MotionFade.alpha(MotionFade.enter)) },
        exitTransition = { fadeOut(MotionFade.alpha(MotionFade.exit)) },
        popExitTransition = { fadeOut(MotionFade.alpha(MotionFade.exit)) },
        popEnterTransition = { fadeIn(MotionFade.alpha(MotionFade.enter)) }
    ) {
        HeroEntry(this) {
            com.ilyskyo.blancall.ui.home.DueListScreen(navController)
        }
    }

    composable(
        AppRoutes.SEARCH,
        enterTransition = transitions.enterSlide,
        exitTransition = transitions.exitSlide,
        popExitTransition = transitions.popExitSlide,
        popEnterTransition = transitions.popEnterSlide
    ) {
        HeroEntry(this) {
            SearchScreen(navController)
        }
    }

    composable(
        route = AppRoutes.TAG_MANAGER_PATTERN,
        arguments = listOf(
            navArgument(AppRoutes.Args.TAG_ID) {
                type = NavType.LongType
                defaultValue = -1L
            }
        ),
        enterTransition = transitions.enterSlide,
        exitTransition = transitions.exitSlide,
        popExitTransition = transitions.popExitSlide,
        popEnterTransition = transitions.popEnterSlide
    ) { backStackEntry ->
        TagManagerScreen(
            navController,
            initialTagId = backStackEntry.longArg(AppRoutes.Args.TAG_ID, -1L),
        )
    }

    composable(
        route = AppRoutes.TAG_PATTERN,
        arguments = listOf(
            navArgument(AppRoutes.Args.TAG_ID) { type = NavType.LongType }
        ),
        enterTransition = transitions.enterSlide,
        exitTransition = transitions.exitSlide,
        popExitTransition = transitions.popExitSlide,
        popEnterTransition = transitions.popEnterSlide
    ) { backStackEntry ->
        val tagId = backStackEntry.longArg(AppRoutes.Args.TAG_ID, -1L)
        TagDetailScreen(navController, tagId)
    }

    composable(
        route = AppRoutes.KNOWLEDGE_CARDS_PATTERN,
        arguments = listOf(
            navArgument(AppRoutes.Args.LIMIT) {
                type = NavType.IntType
                defaultValue = 0
            },
            navArgument(AppRoutes.Args.ARTICLE_ID) {
                type = NavType.LongType
                defaultValue = -1L
            },
            navArgument(AppRoutes.Args.TAG_ID) {
                type = NavType.LongType
                defaultValue = -1L
            },
            navArgument(AppRoutes.Args.GROUP_ID) {
                type = NavType.LongType
                defaultValue = -1L
            },
            navArgument(AppRoutes.Args.FOCUS) {
                type = NavType.StringType
                defaultValue = ""
            }
        ),
        enterTransition = { revealEnter(transitions.enterSlide.invoke(this)) },
        exitTransition = { revealExit(transitions.exitSlide.invoke(this)) },
        popExitTransition = { revealPopExit(transitions.popExitSlide.invoke(this)) },
        popEnterTransition = { revealPopEnter(transitions.popEnterSlide.invoke(this)) }
    ) { backStackEntry ->
        val limit = backStackEntry.intArg(AppRoutes.Args.LIMIT, 0)
        val articleId = backStackEntry.longArg(AppRoutes.Args.ARTICLE_ID, -1L)
        val tagId = backStackEntry.longArg(AppRoutes.Args.TAG_ID, -1L)
        val groupId = backStackEntry.longArg(AppRoutes.Args.GROUP_ID, -1L)
        val focusKey = backStackEntry.stringArg(AppRoutes.Args.FOCUS)
        RevealPageShell(backStackEntry.id) {
            HeroEntry(this) {
                KnowledgeCardScreen(
                    navController,
                    queueLimit = limit,
                    scopeArticleId = articleId,
                    scopeTagId = tagId,
                    scopeGroupId = groupId,
                    focusKey = focusKey,
                )
            }
        }
    }

    composable(
        route = AppRoutes.PRACTICE_HISTORY_PATTERN,
        arguments = listOf(
            navArgument(AppRoutes.Args.DAY) {
                type = NavType.LongType
                defaultValue = 0L
            },
            navArgument(AppRoutes.Args.ERROR_TYPE) {
                type = NavType.StringType
                defaultValue = ""
            }
        ),
        enterTransition = transitions.enterSlide,
        exitTransition = transitions.exitSlide,
        popExitTransition = transitions.popExitSlide,
        popEnterTransition = transitions.popEnterSlide
    ) { backStackEntry ->
        PracticeHistoryScreen(
            navController,
            initialDayEpoch = backStackEntry.longArg(AppRoutes.Args.DAY, 0L),
            initialErrorType = backStackEntry.stringArg(AppRoutes.Args.ERROR_TYPE),
        )
    }

    composable(
        route = AppRoutes.STATISTICS_PATTERN,
        arguments = listOf(
            navArgument(AppRoutes.Args.ARTICLE_ID) { type = NavType.LongType }
        ),
        enterTransition = transitions.enterSlide,
        exitTransition = transitions.exitSlide,
        popExitTransition = transitions.popExitSlide,
        popEnterTransition = transitions.popEnterSlide
    ) { backStackEntry ->
        val articleId = backStackEntry.longArg(AppRoutes.Args.ARTICLE_ID, 0L)
        StatisticsScreen(navController, articleId)
    }

    composable(
        route = AppRoutes.MISTAKES_PATTERN,
        arguments = listOf(
            navArgument(AppRoutes.Args.ARTICLE_ID) {
                type = NavType.LongType
                defaultValue = -1L
            },
            navArgument(AppRoutes.Args.ERROR_TYPE) {
                type = NavType.StringType
                defaultValue = ""
            }
        ),
        enterTransition = transitions.enterSlide,
        exitTransition = transitions.exitSlide,
        popExitTransition = transitions.popExitSlide,
        popEnterTransition = transitions.popEnterSlide
    ) { backStackEntry ->
        MistakeNotebookScreen(
            navController,
            initialArticleId = backStackEntry.longArg(AppRoutes.Args.ARTICLE_ID, -1L),
            initialErrorType = backStackEntry.stringArg(AppRoutes.Args.ERROR_TYPE),
        )
    }

}
