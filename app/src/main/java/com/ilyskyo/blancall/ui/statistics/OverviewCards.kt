// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.ui.statistics


import com.ilyskyo.blancall.ui.common.MotionFade
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.ilyskyo.blancall.R
import com.ilyskyo.blancall.algorithm.StudyCoach
import com.ilyskyo.blancall.ui.common.AdaptiveChipRow
import com.ilyskyo.blancall.ui.common.AppIcon
import com.ilyskyo.blancall.ui.common.AppIconKind
import com.ilyskyo.blancall.ui.common.AnimatedOverlayPresence
import com.ilyskyo.blancall.ui.common.BlancallAlertDialog
import com.ilyskyo.blancall.ui.common.Motion

import com.ilyskyo.blancall.ui.common.TagChipUi
import com.ilyskyo.blancall.ui.common.TagDot
import com.ilyskyo.blancall.algorithm.TagOps

import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ilyskyo.blancall.algorithm.AchievementManager
import com.ilyskyo.blancall.algorithm.ForgettingPredictor
import com.ilyskyo.blancall.ui.theme.SmoothRoundedCornerShape
import kotlinx.coroutines.flow.first
import com.ilyskyo.blancall.ui.theme.Macaron
import com.ilyskyo.blancall.ui.common.GlassButton
import com.ilyskyo.blancall.ui.common.GlassCard
import com.ilyskyo.blancall.ui.common.MemoryDecayChart
import com.ilyskyo.blancall.ui.common.RadarChart
import com.ilyskyo.blancall.ui.common.pressClick

import java.time.LocalDate

import java.util.Locale

// ── 卡片入场动画包装 ──
@Composable
internal fun AnimatedOverviewCard(content: @Composable () -> Unit) {
    // rememberSaveable 而不是 remember：这张卡住在 LazyColumn 的 item 里，滚出视口后整棵子树会被
    // 回收 —— 用 remember 的话「已播」标记跟着丢，滚回来时又从 false 开始，入场动画会**重播一遍**
    // （用户读成「数据自己刷新了」）。带稳定 key 的 item 由 LazyColumn 的 SaveableStateHolder 保管状态，
    // 所以 rememberSaveable 能活过回收 —— 两者要一起用，缺一不可。
    var played by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { played = true }
    val progress by animateFloatAsState(
        targetValue = if (played) 1f else 0f,
        animationSpec = MotionFade.number(MotionFade.scoreReveal, 40),
        label = "overviewCardEnter"
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = progress
                translationY = (1f - progress) * 20.dp.toPx()
            }
    ) { content() }
}

/**
 * 标签分布单行：色点/中性点 + 名称 + 「N 篇 · 练习 X 次 · 正确率 Y%」+ 占比条（条长 ∝ 文章数）。
 * 多标签文章计入各自标签（各标签之和会大于总量）；「未分类」= 无任何标签的文章。
 */
@Composable
internal fun TagStatRow(
    stat: TagOps.TagStat,
    maxArticles: Int,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onClick == null) Modifier
                else Modifier.pressClick { onClick() }
            )
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (stat.tag != null) {
            TagDot(tag = TagChipUi(stat.tag.name, stat.tag.color, stat.tag.id), size = 10.dp)
        } else {
            Box(
                Modifier
                    .size(10.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant, CircleShape)
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            stat.tag?.name ?: stringResource(com.ilyskyo.blancall.R.string.uncategorized),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(
            stringResource(
                com.ilyskyo.blancall.R.string.stats_article_line,
                stat.articleCount, stat.practices, (stat.rate * 100).toInt()
            ),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (onClick != null) {
            Spacer(Modifier.width(2.dp))
            AppIcon(
                AppIconKind.ChevronRight,
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    Spacer(Modifier.height(4.dp))
    val barColor = stat.tag?.let { Color(0xFF000000.toInt() or (it.color and 0xFFFFFF)) }
        ?: MaterialTheme.colorScheme.outlineVariant
    val fraction = (stat.articleCount.toFloat() / maxArticles).coerceIn(0f, 1f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), SmoothRoundedCornerShape(3.dp))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction)
                .fillMaxHeight()
                .background(barColor, SmoothRoundedCornerShape(3.dp))
        )
    }
}

/**
 * 「建议下一步」卡：直接渲染今日计划的第一条。
 *
 * 以前这里自己排「到期文章 > 薄弱 > 句子」，与首页今日计划不同序，同一时刻两页推荐不同的事。
 * 现在优先级只存在于 [StudyCoach.buildPlan]，本卡只负责按 [StudyCoach.Kind] 换文案与入口 ——
 * 覆盖全部六种 Kind（含错题集训与每日目标），首页第一条是什么，这里就是什么。
 *
 * 为什么用薄荷绿：`continueP` 是这套马卡龙里语义为「继续 / 前进」的那一支，
 * 与「下一步」的动作含义同向；其余色相在别处已各自绑定了含义（info=信息、warn=警告）。
 */
@Composable
internal fun NextStepCard(
    plan: StudyCoach.Plan,
    weakest: StudyCoach.Weakest?,
    pausedArticleCount: Int,
    onOpenFlow: () -> Unit,
    onResume: (Long) -> Unit,
    onWeaknessDrill: (Long) -> Unit,
    onGoReview: () -> Unit,
    onGoArticle: (Long) -> Unit,
    onGoMistakes: () -> Unit,
    onGoDailyGoal: () -> Unit,
) {
    // 优先级由纯函数决定（可单测），这里只负责把第一条渲染成动作
    val step = NextStepDecider.fromPlan(plan)
    val hue = Macaron.continueP()
    // 「调整计划」不再单独占一行文字键：整卡点击即进入任务流（等同旧按钮效果），
    // 卡内的「继续/开始学习」按钮仍走自己的动作，GlassCard 的整卡点击不会吞掉内容区交互。
    GlassCard(
        containerColor = hue.fill,
        onClick = if (step == NextStep.AllClear) null else onOpenFlow,
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).background(hue.accent, RoundedCornerShape(50)))
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(com.ilyskyo.blancall.R.string.ov_next_step_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(Modifier.height(10.dp))
            when (step) {
                is NextStep.Resume -> {
                    val item = plan.items.firstOrNull()
                    NextStepPrimary(
                        headline = stringResource(
                            com.ilyskyo.blancall.R.string.today_plan_resume,
                            item?.title.orEmpty()
                        ),
                        scope = stringResource(
                            com.ilyskyo.blancall.R.string.today_plan_resume_detail,
                            item?.answered ?: 0,
                            item?.total ?: 0
                        ),
                        limit = null,
                        actionLabel = stringResource(com.ilyskyo.blancall.R.string.continue_action),
                        onAction = { onResume(step.articleId) },
                    )
                }
                is NextStep.DueArticle -> {
                    NextStepPrimary(
                        headline = stringResource(
                            com.ilyskyo.blancall.R.string.ov_next_step_due_article_title,
                            plan.items.firstOrNull()?.title.orEmpty()
                        ),
                        scope = stringResource(com.ilyskyo.blancall.R.string.ov_next_step_scope_article),
                        limit = null,
                        actionLabel = stringResource(com.ilyskyo.blancall.R.string.ov_next_step_action_start),
                        onAction = { onGoArticle(step.articleId) },
                    )
                }
                is NextStep.StartArticle -> {
                    NextStepPrimary(
                        headline = stringResource(
                            com.ilyskyo.blancall.R.string.ov_next_step_start_article_title,
                            plan.items.firstOrNull()?.title.orEmpty()
                        ),
                        scope = stringResource(com.ilyskyo.blancall.R.string.ov_next_step_scope_article),
                        limit = null,
                        actionLabel = stringResource(
                            com.ilyskyo.blancall.R.string.ov_next_step_action_start_learning
                        ),
                        onAction = { onGoArticle(step.articleId) },
                    )
                }
                is NextStep.WeaknessDrill -> {
                    // A2-9：读屏原先把标题和按钮读成两条互不相干的句子，缺「这是什么」。
                    // 标题区合并成一个语义节点，显式给出「最弱一篇 + 标题 + 正确率」（复用既有键）；
                    // 按钮留在合并之外，仍可单独聚焦、双击执行。
                    val weakLabel = stringResource(com.ilyskyo.blancall.R.string.weak_articles_title)
                    val weakValue = weakest?.let {
                        pluralStringResource(
                            com.ilyskyo.blancall.R.plurals.weak_row_value,
                            it.practiceCount,
                            (it.correctRate * 100).toInt(),
                            it.practiceCount
                        )
                    } ?: ""
                    NextStepPrimary(
                        headline = stringResource(
                            com.ilyskyo.blancall.R.string.ov_next_step_weak_title,
                            weakest?.title.orEmpty()
                        ),
                        scope = stringResource(com.ilyskyo.blancall.R.string.ov_next_step_scope_practice),
                        limit = null,
                        actionLabel = stringResource(com.ilyskyo.blancall.R.string.ov_next_step_action),
                        onAction = { onWeaknessDrill(step.articleId) },
                        a11y = "$weakLabel ${weakest?.title.orEmpty()} $weakValue",
                    )
                    // 次建议：还有到期卡片时给一条出口 —— 不做按钮，只做一行可点文字，
                    // 视觉权重明显低于主建议，读者不会以为要同时做两件
                    val dueKnowledgeCards = plan.items
                        .firstOrNull { it.kind == StudyCoach.Kind.KNOWLEDGE_CARDS }?.count ?: 0
                    if (dueKnowledgeCards > 0) {
                        Spacer(Modifier.height(8.dp))
                        NextStepSecondary(
                            text = stringResource(
                                com.ilyskyo.blancall.R.string.ov_next_step_also,
                                pluralStringResource(
                                    com.ilyskyo.blancall.R.plurals.ov_next_step_due_knowledge_cards,
                                    dueKnowledgeCards, dueKnowledgeCards
                                )
                            ),
                            onClick = onGoReview,
                        )
                    }
                }
                is NextStep.KnowledgeCards -> {
                    NextStepPrimary(
                        headline = pluralStringResource(
                            com.ilyskyo.blancall.R.plurals.ov_next_step_due_knowledge_cards,
                            step.count, step.count
                        ),
                        scope = stringResource(com.ilyskyo.blancall.R.string.ov_next_step_scope_knowledge_cards),
                        limit = stringResource(com.ilyskyo.blancall.R.string.ov_next_step_limit_knowledge_cards),
                        actionLabel = stringResource(com.ilyskyo.blancall.R.string.ov_next_step_go_knowledge_cards),
                        onAction = onGoReview,
                    )
                }
                is NextStep.MistakeDrill -> {
                    NextStepPrimary(
                        headline = stringResource(com.ilyskyo.blancall.R.string.today_plan_mistakes),
                        scope = stringResource(
                            com.ilyskyo.blancall.R.string.today_plan_mistake_detail,
                            step.count
                        ),
                        limit = null,
                        actionLabel = stringResource(com.ilyskyo.blancall.R.string.ov_next_step_go_mistakes),
                        onAction = onGoMistakes,
                    )
                }
                is NextStep.DailyGoal -> {
                    NextStepPrimary(
                        headline = stringResource(com.ilyskyo.blancall.R.string.today_plan_daily_goal),
                        scope = stringResource(
                            com.ilyskyo.blancall.R.string.today_plan_goal_detail,
                            step.gap
                        ),
                        limit = null,
                        actionLabel = stringResource(com.ilyskyo.blancall.R.string.ov_next_step_go_articles),
                        onAction = onGoDailyGoal,
                    )
                }
                NextStep.AllClear -> {
                    Text(
                        stringResource(com.ilyskyo.blancall.R.string.ov_next_step_all_clear),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stringResource(com.ilyskyo.blancall.R.string.ov_next_step_empty_body),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (pausedArticleCount > 0) {
                        Spacer(Modifier.height(6.dp))
                        TextButton(
                            onClick = onOpenFlow,
                            contentPadding = PaddingValues(horizontal = 0.dp, vertical = 2.dp)
                        ) {
                            Text(
                                stringResource(
                                    com.ilyskyo.blancall.R.string.today_plan_paused_hint,
                                    pausedArticleCount
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 主建议块：一句「做什么」+ 一行「在哪做 / 用什么方式」+ 一行「做不到什么」+ 一个按钮。
 *
 * 三段的分工是刻意的：
 * - headline 说**对象与数量**（复习 17 句到期句子）；
 * - scope 说**入口归属**（句子卡片 / 文章练习）—— 回答"这是哪个模式"；
 * - limit 说**能力边界**（不含字词挖空 / 反向默写）—— 回答"支不支持那几种挖空"。
 * 把这三件压成一句，任何一句都会被读漏；分成三行，每一行都短到不会被跳过。
 */
@Composable
private fun NextStepPrimary(
    headline: String,
    scope: String,
    limit: String?,
    actionLabel: String,
    onAction: () -> Unit,
    /** 读屏描述：非空时把标题区合并成一个语义节点（按钮留在外面，不吞掉「去练习」） */
    a11y: String? = null,
) {
    Column(
        modifier = if (a11y == null) {
            Modifier
        } else {
            Modifier.semantics(mergeDescendants = true) { contentDescription = a11y }
        }
    ) {
        Text(
            headline,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(3.dp))
        Text(
            scope,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (limit != null) {
            Spacer(Modifier.height(2.dp))
            Text(
                limit,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
            )
        }
    }
    Spacer(Modifier.height(12.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        GlassButton(onClick = onAction) {
            Text(
                actionLabel,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

/** 次建议：一行可点文字。刻意不做成按钮 —— 权重一高，就变成"两个都该点"。 */
@Composable
private fun NextStepSecondary(text: String, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 2.dp)
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.tertiary
        )
    }
}

// ════════════════════════════════════════════════════════
// 新增卡片组件
// ════════════════════════════════════════════════════════

/** 今日目标卡片：每日练习次数目标 + 完成度进度条 */
@Composable
internal fun TodayGoalCard(
    todayCount: Int,
    goal: Int,
    onGoalChange: (Int) -> Unit
) {
    val effectiveGoal = goal.coerceAtLeast(1)
    val fraction = (todayCount.toFloat() / effectiveGoal).coerceIn(0f, 1f)
    val achieved = todayCount >= effectiveGoal
    val goalOptions = listOf(1, 3, 5, 10)
    // 自定义目标次数输入
    var showCustomGoalDialog by remember { mutableStateOf(false) }
    var customGoalInput by remember { mutableStateOf("") }

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = if (achieved)
            MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)
        else null
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(
                        if (achieved) com.ilyskyo.blancall.R.string.daily_goal_achieved
                        else com.ilyskyo.blancall.R.string.today_plan_daily_goal
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    stringResource(
                        com.ilyskyo.blancall.R.string.daily_goal_progress,
                        todayCount, effectiveGoal
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (achieved) MaterialTheme.colorScheme.tertiary
                    else MaterialTheme.colorScheme.primary
                )
            }
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(SmoothRoundedCornerShape(4.dp)),
                color = if (achieved) MaterialTheme.colorScheme.tertiary
                else MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            AdaptiveChipRow(
                modifier = Modifier.fillMaxWidth(),
                spacing = 6.dp,
                alwaysLeading = 1,
                alwaysTrailing = 1,
                // 头部「目标」占第 0 位，预设从第 1 位开始；当前值必须可见
                keepIndices = if (goal in goalOptions) {
                    setOf(1 + goalOptions.indexOf(goal))
                } else {
                    emptySet()
                },
            ) {
                Text(stringResource(com.ilyskyo.blancall.R.string.goal_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                goalOptions.forEach { g ->
                    FilterChip(
                        selected = goal == g,
                        onClick = { onGoalChange(g) },
                        label = { AdaptiveChipLabel(stringResource(com.ilyskyo.blancall.R.string.goal_count_chip, g)) },
                        shape = SmoothRoundedCornerShape(8.dp)
                    )
                }
                // 自定义目标：已自定义时按钮显示实际次数
                FilterChip(
                    selected = goal !in goalOptions,
                    onClick = {
                        customGoalInput = if (goal in goalOptions) "" else goal.toString()
                        showCustomGoalDialog = true
                    },
                    label = {
                        AdaptiveChipLabel(
                            if (goal in goalOptions) stringResource(com.ilyskyo.blancall.R.string.custom)
                            else stringResource(com.ilyskyo.blancall.R.string.goal_count_chip, goal)
                        )
                    },
                    shape = SmoothRoundedCornerShape(8.dp)
                )
            }
        }
    }

    // ── 自定义目标次数输入对话框 ──
    AnimatedOverlayPresence(visible = showCustomGoalDialog) {
        BlancallAlertDialog(
            onDismissRequest = { showCustomGoalDialog = false },
            title = { Text(stringResource(com.ilyskyo.blancall.R.string.custom_goal_title)) },
            text = {
                OutlinedTextField(
                    value = customGoalInput,
                    onValueChange = { input ->
                        customGoalInput = input.filter { it.isDigit() }.take(3)
                    },
                    label = { Text(stringResource(com.ilyskyo.blancall.R.string.custom_goal_label)) },
                    suffix = { Text(stringResource(com.ilyskyo.blancall.R.string.goal_times_unit)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
            },
            confirmButton = {
                TextButton(
                    enabled = customGoalInput.toIntOrNull() != null,
                    onClick = {
                        customGoalInput.toIntOrNull()?.let { onGoalChange(it.coerceAtLeast(1)) }
                        showCustomGoalDialog = false
                    }
                ) { Text(stringResource(com.ilyskyo.blancall.R.string.ok)) }
            },
            dismissButton = {
                TextButton(onClick = { showCustomGoalDialog = false }) {
                    Text(stringResource(com.ilyskyo.blancall.R.string.cancel))
                }
            }
        )
    }
}

/**
 * 自适应单行文字：放不下时自动缩小字号，保证永远排在同一行（不换行）。
 * 用于选项卡/FilterChip 的 label，避免不同设备/字号下文字被挤成两行。
 */
@Composable
internal fun AdaptiveChipLabel(text: String) {
    val style = MaterialTheme.typography.labelSmall
    var fontSize by remember(text) { mutableStateOf(style.fontSize) }
    Text(
        text = text,
        maxLines = 1,
        overflow = TextOverflow.Clip,
        style = style.copy(fontSize = fontSize),
        onTextLayout = { result ->
            // 溢出时逐步缩小字号（下限 8sp），直到能单行放下
            if (result.hasVisualOverflow && fontSize.value > 11f) {
                fontSize = (fontSize.value - 0.5f).sp
            }
        }
    )
}

/** 遗忘曲线预测卡片：即将到期的文章列表，点击展开衰减曲线 */
@Composable
internal fun ForgettingPredictionCard(
    predictions: List<ForgettingPredictor.Prediction>,
    adaptiveIds: Set<Long> = emptySet(),
    dueTotal: Int = predictions.size,
    anchorArticleId: Long = 0L,
    onPracticeButtonPlaced: (Long, Rect) -> Unit = { _, _ -> },
    onPractice: (Long) -> Unit
) {
    // 当前展开的 articleId；同一时间只展开一条
    var expandedId by remember { mutableStateOf<Long?>(null) }

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        // 清新马卡龙：蜜桃淡彩卡面
        containerColor = Macaron.warn().fill
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(com.ilyskyo.blancall.R.string.due_soon_title),
                style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(6.dp))
            // 这句话原本无论如何都写「基于 FSRS 遗忘曲线模型预测」，而无 FSRS 状态的文章其实走的是
            // 模板推算（ForgettingPredictor 的 else 分支）—— 冷启动首帧更是每篇都还没状态，
            // 于是页面把编出来的曲线说成模型算的。现在按实际来源改口，并给估算条目单独打标。
            Text(
                if (predictions.isNotEmpty() && predictions.all { it.articleId in adaptiveIds })
                    stringResource(com.ilyskyo.blancall.R.string.fsrs_basis)
                else
                    stringResource(com.ilyskyo.blancall.R.string.fsrs_basis_mixed),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            // 只列 5 条却不报总量，用户会以为「就这么几篇要复习」——那正是这张卡要驱动行动的地方
            if (dueTotal > predictions.size) {
                Spacer(Modifier.height(4.dp))
                Text(stringResource(com.ilyskyo.blancall.R.string.due_more_hidden, dueTotal - predictions.size),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(10.dp))
            predictions.forEach { p ->
                val (badge, badgeColor) = urgencyBadge(p)
                val expanded = expandedId == p.articleId
                val retentionPercent = (p.retentionRate * 100).toInt()
                // 语义描述在组合期就拼好：semantics{} 不是 @Composable，里面不能取资源
                val itemDescription = stringResource(
                    com.ilyskyo.blancall.R.string.prediction_item_desc,
                    p.title,
                    retentionPercent,
                    stringResource(
                        if (expanded) com.ilyskyo.blancall.R.string.decay_expanded
                        else com.ilyskyo.blancall.R.string.decay_collapsed
                    )
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pressClick {
                            // 切换展开/收起；不直接跳练习，避免误触
                            expandedId = if (expanded) null else p.articleId
                        }
                        .semantics {
                            contentDescription = itemDescription
                        }
                        .padding(vertical = 6.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                p.title,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (p.articleId !in adaptiveIds) {
                                // 条目级标注：同一张卡里既有 FSRS 结果也有模板推算时，
                                // 只有逐条打标才不会让用户把估算值当成模型结论
                                Text(stringResource(com.ilyskyo.blancall.R.string.prediction_estimated),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.tertiary)
                            }
                            Text(
                                stringResource(
                                    com.ilyskyo.blancall.R.string.prediction_detail_line,
                                    p.practiceCount,
                                    (p.lastAccuracy * 100).toInt(),
                                    String.format(Locale.ROOT, "%.1f", p.memoryStrength)
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            shape = SmoothRoundedCornerShape(6.dp),
                            color = badgeColor.copy(alpha = 0.15f)
                        ) {
                            Text(
                                badge,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = badgeColor,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = expanded,
                        enter = fadeIn(MotionFade.alpha(MotionFade.enter)) +
                            expandVertically(Motion.contentSize()),
                        exit = fadeOut(MotionFade.alpha(MotionFade.exit)) +
                            shrinkVertically(Motion.contentSize()),
                    ) {
                        Column(Modifier.padding(top = 8.dp)) {
                            MemoryDecayChart(
                                decayCurve = p.decayCurve,
                                retentionRate = p.retentionRate,
                                weakestCurve = p.weakestCurve,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(6.dp))
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(
                                    onClick = { onPractice(p.articleId) },
                                    modifier = if (p.articleId == anchorArticleId) {
                                        Modifier.onGloballyPositioned { coords ->
                                            val pos = coords.positionInWindow()
                                            onPracticeButtonPlaced(
                                                p.articleId,
                                                Rect(pos.x, pos.y, pos.x + coords.size.width, pos.y + coords.size.height)
                                            )
                                        }
                                    } else Modifier,
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                                ) {
                                    Text("${stringResource(com.ilyskyo.blancall.R.string.go_practice)} ›",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 紧急度徽章文本与颜色（@Composable 以读取 MaterialTheme.colorScheme 与语言资源） */
@Composable
private fun urgencyBadge(p: ForgettingPredictor.Prediction): Pair<String, androidx.compose.ui.graphics.Color> {
    val c = MaterialTheme.colorScheme
    return when (p.urgency) {
        ForgettingPredictor.Urgency.OVERDUE -> {
            val days = -p.daysLeft
            pluralStringResource(com.ilyskyo.blancall.R.plurals.overdue_days, days, days) to c.error
        }
        ForgettingPredictor.Urgency.TODAY ->
            stringResource(com.ilyskyo.blancall.R.string.flow_group_today) to c.error
        ForgettingPredictor.Urgency.SOON ->
            pluralStringResource(com.ilyskyo.blancall.R.plurals.flow_days_later, p.daysLeft, p.daysLeft) to c.tertiary
        ForgettingPredictor.Urgency.LATER ->
            pluralStringResource(com.ilyskyo.blancall.R.plurals.flow_days_later, p.daysLeft, p.daysLeft) to c.onSurfaceVariant
        ForgettingPredictor.Urgency.NEW ->
            stringResource(com.ilyskyo.blancall.R.string.urgency_not_started) to c.onSurfaceVariant
        ForgettingPredictor.Urgency.MASTERED ->
            stringResource(com.ilyskyo.blancall.R.string.mastered) to c.primary
    }
}

/** 弱点画像卡片：雷达图 + 针对性训练建议 */
@Composable
internal fun WeaknessProfileCard(
    weakness: WeaknessProfile,
    onErrorClick: (String) -> Unit,
) {
    // 轴名走资源：这五个字原先在代码里写死中文，六语用户的统计页上整块是简体，
    // 而多语言守卫只比 res 目录、查不出它。
    val axes = listOf(
        stringResource(com.ilyskyo.blancall.R.string.radar_axis_typo),
        stringResource(com.ilyskyo.blancall.R.string.radar_axis_glyph),
        stringResource(com.ilyskyo.blancall.R.string.radar_axis_missing),
        stringResource(com.ilyskyo.blancall.R.string.radar_axis_extra),
        stringResource(com.ilyskyo.blancall.R.string.radar_axis_order),
        stringResource(com.ilyskyo.blancall.R.string.radar_axis_incorrect),
    )
    val values = listOf(
        weakness.typo, weakness.glyph, weakness.missing,
        weakness.extra, weakness.order, weakness.incorrect
    )
    val advice = trainingAdvice(weakness)

    GlassCard {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(com.ilyskyo.blancall.R.string.weakness_profile_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(8.dp))
            RadarChart(
                axes = axes,
                values = values,
                label = stringResource(
                    com.ilyskyo.blancall.R.string.weakness_total_mistakes,
                    weakness.totalMistakes
                )
            )
            // 每个维度都能下钻到对应错误类型的错题本：雷达图只回答「哪类多」，
            // 用户接下来要的是「哪些错」，不能让他再回列表自己筛。
            if (weakness.totalMistakes > 0) {
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val dimensions = listOf(
                        "TYPO" to weakness.typo,
                        "GLYPH_CONFUSED" to weakness.glyph,
                        "MISSING" to weakness.missing,
                        "EXTRA" to weakness.extra,
                        "WRONG_ORDER" to weakness.order,
                        "INCORRECT" to weakness.incorrect,
                    )
                    dimensions.forEachIndexed { index, (type, value) ->
                        if (value > 0f) {
                            GlassButton(
                                onClick = { onErrorClick(type) },
                                modifier = Modifier.height(30.dp),
                            ) {
                                Text(
                                    "${axes[index]} ${(value * 100).toInt()}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                thickness = 0.5.dp
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    advice,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** 根据弱点占比生成针对性训练建议 */
@Composable
private fun trainingAdvice(w: WeaknessProfile): String {
    if (w.totalMistakes == 0) {
        return stringResource(com.ilyskyo.blancall.R.string.weakness_advice_empty)
    }
    val max = maxOf(w.typo, w.glyph, w.missing, w.extra, w.order, w.incorrect)
    return when {
        w.incorrect == max -> stringResource(
            com.ilyskyo.blancall.R.string.weakness_advice_incorrect, (w.incorrect * 100).toInt()
        )
        w.typo == max -> stringResource(
            com.ilyskyo.blancall.R.string.weakness_advice_typo, (w.typo * 100).toInt()
        )
        w.glyph == max -> stringResource(
            com.ilyskyo.blancall.R.string.weakness_advice_glyph, (w.glyph * 100).toInt()
        )
        w.missing == max -> stringResource(
            com.ilyskyo.blancall.R.string.weakness_advice_missing, (w.missing * 100).toInt()
        )
        w.extra == max -> stringResource(
            com.ilyskyo.blancall.R.string.weakness_advice_extra, (w.extra * 100).toInt()
        )
        else -> stringResource(
            com.ilyskyo.blancall.R.string.weakness_advice_order, (w.order * 100).toInt()
        )
    }
}

/** 成就徽章卡片：按族分组，族内保持「初心→勤学→百炼」的阶梯顺序 */
@Composable
internal fun AchievementGridCard(
    achievements: List<AchievementManager.Achievement>,
    achievedAt: Map<String, Long>,
    justUnlocked: List<String>,
    onDismissUnlocked: () -> Unit
) {
    val unlockedCount = achievements.count { it.unlocked }
    val colors = MaterialTheme.colorScheme
    // 点开某一枚才展开它的说明：一行文案塞不进 72dp 宽的格子里，硬塞会让整排徽章变高
    var detailId by remember { mutableStateOf<String?>(null) }

    GlassCard {
        Column(Modifier.padding(16.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // 图标走矢量（emoji 在不同 ROM 上会长成完全不同的样子，也会打断读屏）
                    AppIcon(
                        kind = AppIconKind.Celebrate,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(com.ilyskyo.blancall.R.string.achievements_card_title),
                        style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface)
                }
                Text(stringResource(
                        com.ilyskyo.blancall.R.string.achievements_unlocked_count,
                        unlockedCount, achievements.size),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary)
            }
            // 刚刚解锁的那几枚：卡内给一行回执（低频事件，不弹层、不常驻）
            if (justUnlocked.isNotEmpty()) {
                // joinToString 不是 inline，lambda 里不能调 stringResource —— 边遍历边拼这一行
                val freshNames = StringBuilder()
                achievements.forEach { ach ->
                    if (ach.id in justUnlocked) {
                        if (freshNames.isNotEmpty()) freshNames.append("、")
                        freshNames.append(stringResource(achievementTitleRes(ach.id)))
                    }
                }
                if (freshNames.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        stringResource(
                            com.ilyskyo.blancall.R.string.achievement_unlocked_notice,
                            freshNames.toString()),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = colors.primary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(SmoothRoundedCornerShape(8.dp))
                            .background(colors.primaryContainer.copy(alpha = 0.30f))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onDismissUnlocked
                            )
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // 族内阶梯、族间分组；整族都还没解锁时也保留标题，让人看见「还有这一条路」
                AchievementManager.Family.entries.forEach { family ->
                    val members = achievements.filter { it.family == family }
                    if (members.isEmpty()) return@forEach
                    Text(stringResource(achievementFamilyRes(family)),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    AchievementBadgeFlow(
                        achievements = members,
                        achievedAt = achievedAt,
                        detailId = detailId,
                        onToggleDetail = { id -> detailId = if (detailId == id) null else id }
                    )
                }
            }
            achievements.firstOrNull { it.id == detailId }?.let { selected ->
                Spacer(Modifier.height(10.dp))
                Text(
                    stringResource(achievementDescRes(selected.id)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

/** 徽章项的获得日期：只在表里记过时刻才显示，没有就留空（不显示「未知」这种占位话） */
private fun earnedOnText(epochMilli: Long): String =
    java.time.Instant.ofEpochMilli(epochMilli)
        .atZone(java.time.ZoneId.systemDefault())
        .toLocalDate()
        .format(java.time.format.DateTimeFormatter.ofLocalizedDate(
            java.time.format.FormatStyle.MEDIUM))

/** 徽章网格（FlowRow 自动换行）：族内保持定义顺序，不再按解锁态打散阶梯 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AchievementBadgeFlow(
    achievements: List<AchievementManager.Achievement>,
    achievedAt: Map<String, Long>,
    detailId: String?,
    onToggleDetail: (String) -> Unit
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        achievements.forEach { ach ->
            AchievementBadgeItem(
                achievement = ach,
                earnedAt = achievedAt[ach.id],
                selected = detailId == ach.id,
                onToggleDetail = { onToggleDetail(ach.id) }
            )
        }
    }
}

/** 徽章 id → 资源键：数据层只给 id，文案一律在这里按界面语言取 */
@Composable
private fun achievementTitleRes(id: String): Int = when (id) {
    "first_practice" -> com.ilyskyo.blancall.R.string.ach_title_first_practice
    "practice_10" -> com.ilyskyo.blancall.R.string.ach_title_practice_10
    "practice_100" -> com.ilyskyo.blancall.R.string.ach_title_practice_100
    "streak_7" -> com.ilyskyo.blancall.R.string.ach_title_streak_7
    "streak_30" -> com.ilyskyo.blancall.R.string.ach_title_streak_30
    "streak_100" -> com.ilyskyo.blancall.R.string.ach_title_streak_100
    "perfect_one" -> com.ilyskyo.blancall.R.string.ach_title_perfect_one
    "perfect_ten" -> com.ilyskyo.blancall.R.string.ach_title_perfect_ten
    "all_modes" -> com.ilyskyo.blancall.R.string.ach_title_all_modes
    "focus_60" -> com.ilyskyo.blancall.R.string.ach_title_focus_60
    "deep_10" -> com.ilyskyo.blancall.R.string.ach_title_deep_10
    "memory_90" -> com.ilyskyo.blancall.R.string.ach_title_memory_90
    "memory_95" -> com.ilyskyo.blancall.R.string.ach_title_memory_95
    "due_cleared" -> com.ilyskyo.blancall.R.string.ach_title_due_cleared
    else -> com.ilyskyo.blancall.R.string.ach_title_first_practice
}

/**
 * 单个徽章项：已解锁 = 主色描边 + 获得日期；未解锁 = 淡显 + 迷你进度条。
 * 点一下展开这一枚的说明（同时给读屏一条完整的 contentDescription）。
 */
@Composable
private fun AchievementBadgeItem(
    achievement: AchievementManager.Achievement,
    earnedAt: Long? = null,
    selected: Boolean = false,
    onToggleDetail: () -> Unit = {}
) {
    val a = achievement
    val c = MaterialTheme.colorScheme
    val title = stringResource(achievementTitleRes(a.id))
    val detail = stringResource(achievementDescRes(a.id))
    val progressLine = stringResource(achievementProgressRes(a.unit), a.current, a.target)
    val stateLine = if (a.unlocked) {
        earnedAt?.let { earnedOnText(it) }?.let {
            stringResource(com.ilyskyo.blancall.R.string.achievement_earned_on, it)
        } ?: title
    } else progressLine

    Column(
        modifier = Modifier
            .width(72.dp)
            .clip(SmoothRoundedCornerShape(8.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onToggleDetail
            )
            .semantics { contentDescription = "$title。$detail。$stateLine" },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(
                    // 已解锁：淡主色底即可（外圈已有加粗主色描边区分），无需深色实底
                    if (a.unlocked) c.primaryContainer.copy(alpha = 0.35f)
                    else c.surfaceVariant.copy(alpha = 0.2f)
                )
                .then(
                    if (selected || a.unlocked) Modifier.border(
                        1.5.dp, c.primary.copy(alpha = if (a.unlocked) 0.9f else 0.5f), CircleShape)
                    else Modifier.border(1.dp, c.outlineVariant.copy(alpha = 0.4f), CircleShape)
                ),
            contentAlignment = Alignment.Center
        ) {
            AppIcon(
                kind = achievementFamilyIcon(a.family),
                modifier = Modifier.size(22.dp),
                tint = if (a.unlocked) c.primary else c.onSurfaceVariant.copy(alpha = 0.55f)
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            title,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.sp,
            fontWeight = if (a.unlocked) FontWeight.Medium else FontWeight.Normal,
            color = if (a.unlocked) c.onSurface
            else c.onSurfaceVariant.copy(alpha = 0.6f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        if (!a.unlocked) {
            Spacer(Modifier.height(3.dp))
            // 迷你进度条：一眼看出距离解锁还差多少
            LinearProgressIndicator(
                progress = { a.progress },
                modifier = Modifier
                    .width(52.dp)
                    .height(3.dp)
                    .clip(SmoothRoundedCornerShape(2.dp)),
                color = c.primary.copy(alpha = 0.6f),
                trackColor = c.surfaceVariant
            )
            Spacer(Modifier.height(2.dp))
            Text(
                progressLine,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 8.sp,
                color = c.onSurfaceVariant.copy(alpha = 0.6f),
                maxLines = 1
            )
        } else if (earnedAt != null && earnedAt > 0L) {
            // 解锁之后不再显示进度条，改成显示「什么时候拿到的」——
            // 徽章从「我还差多少」变成「我做到过什么」，这才是奖励该有的样子
            Spacer(Modifier.height(3.dp))
            Text(
                stringResource(com.ilyskyo.blancall.R.string.achievement_earned_on, earnedOnText(earnedAt)),
                style = MaterialTheme.typography.labelSmall,
                fontSize = 8.sp,
                color = c.onSurfaceVariant.copy(alpha = 0.7f),
                maxLines = 1
            )
        }
    }
}

/** 族 → 矢量图标：emoji 在定制 ROM 上会长成另一个样子，也读不出「是否解锁」 */
private fun achievementFamilyIcon(family: AchievementManager.Family): AppIconKind = when (family) {
    AchievementManager.Family.PRACTICE -> AppIconKind.Library
    AchievementManager.Family.STREAK -> AppIconKind.TrackChanges
    AchievementManager.Family.ACCURACY -> AppIconKind.Check
    AchievementManager.Family.BREADTH -> AppIconKind.Insights
    AchievementManager.Family.MEMORY -> AppIconKind.Refresh
}

@Composable
private fun achievementFamilyRes(family: AchievementManager.Family): Int = when (family) {
    AchievementManager.Family.PRACTICE -> com.ilyskyo.blancall.R.string.ach_family_practice
    AchievementManager.Family.STREAK -> com.ilyskyo.blancall.R.string.ach_family_streak
    AchievementManager.Family.ACCURACY -> com.ilyskyo.blancall.R.string.ach_family_accuracy
    AchievementManager.Family.BREADTH -> com.ilyskyo.blancall.R.string.ach_family_breadth
    AchievementManager.Family.MEMORY -> com.ilyskyo.blancall.R.string.ach_family_memory
}

@Composable
private fun achievementProgressRes(unit: AchievementManager.Unit): Int = when (unit) {
    AchievementManager.Unit.COUNT -> com.ilyskyo.blancall.R.string.ach_progress_count
    AchievementManager.Unit.DAY -> com.ilyskyo.blancall.R.string.ach_progress_day
    AchievementManager.Unit.KIND -> com.ilyskyo.blancall.R.string.ach_progress_kind
    AchievementManager.Unit.MINUTE -> com.ilyskyo.blancall.R.string.ach_progress_minute
    AchievementManager.Unit.PERCENT -> com.ilyskyo.blancall.R.string.ach_progress_percent
}

@Composable
private fun achievementDescRes(id: String): Int = when (id) {
    "first_practice" -> com.ilyskyo.blancall.R.string.ach_desc_first_practice
    "practice_10" -> com.ilyskyo.blancall.R.string.ach_desc_practice_10
    "practice_100" -> com.ilyskyo.blancall.R.string.ach_desc_practice_100
    "streak_7" -> com.ilyskyo.blancall.R.string.ach_desc_streak_7
    "streak_30" -> com.ilyskyo.blancall.R.string.ach_desc_streak_30
    "streak_100" -> com.ilyskyo.blancall.R.string.ach_desc_streak_100
    "perfect_one" -> com.ilyskyo.blancall.R.string.ach_desc_perfect_one
    "perfect_ten" -> com.ilyskyo.blancall.R.string.ach_desc_perfect_ten
    "all_modes" -> com.ilyskyo.blancall.R.string.ach_desc_all_modes
    "focus_60" -> com.ilyskyo.blancall.R.string.ach_desc_focus_60
    "deep_10" -> com.ilyskyo.blancall.R.string.ach_desc_deep_10
    "memory_90" -> com.ilyskyo.blancall.R.string.ach_desc_memory_90
    "memory_95" -> com.ilyskyo.blancall.R.string.ach_desc_memory_95
    "due_cleared" -> com.ilyskyo.blancall.R.string.ach_desc_due_cleared
    else -> com.ilyskyo.blancall.R.string.ach_desc_first_practice
}

/**
 * 下拉进入学习任务流的阈值：滚到顶后再拉这么远即「满格」，抬手即可进入（1:1 跟手，不含阻尼）。
 */
internal val OVERVIEW_FLOW_PULL_THRESHOLD = 88.dp

/**
 * 满格后「回退多少才算撤回」的容差。
 *
 * 抬手时手指常会回带几像素（系统也可能补一帧反向位移），若拿抬手瞬间的位移直接判阈值，
 * 就会出现「圆圈已画满、松手却差 1–2dp」的随机失败。闩锁只在这个距离内保持满格：
 * 回退超过它，圆环已明显倒退，才视为用户主动反悔。
 */
internal val OVERVIEW_FLOW_PULL_CANCEL_SLACK = 12.dp

/**
 * 满格后的阻尼余量：再多拉也只移动这么点，手感是「到顶了、拉不动」。
 * 留得很小，是为了让手往回退一点点就能看见圈环倒转（撤回必须立刻有反馈）。
 */
internal val OVERVIEW_FLOW_PULL_OVERSHOOT = 8.dp

/** 满格后继续下拉的阻尼系数（1 = 跟手，0 = 完全拉不动）。 */
internal const val OVERVIEW_FLOW_PULL_OVERSHOOT_RATIO = 0.08f
