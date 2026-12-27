// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.ui.practice

import com.ilyskyo.blancall.ui.navigation.AppRoutes

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.ilyskyo.blancall.R
import com.ilyskyo.blancall.algorithm.FsrsEngine
import com.ilyskyo.blancall.algorithm.QaDictationScoring
import com.ilyskyo.blancall.data.handwriting.HandwritingScript
import com.ilyskyo.blancall.ui.common.AnimatedOverlayPresence
import com.ilyskyo.blancall.ui.common.BackButton
import com.ilyskyo.blancall.ui.common.BlancallAlertDialog
import com.ilyskyo.blancall.ui.common.GlassCard
import com.ilyskyo.blancall.ui.common.PressTier
import com.ilyskyo.blancall.ui.common.TopBarTitle
import com.ilyskyo.blancall.ui.common.pressClick
import com.ilyskyo.blancall.ui.handwriting.AnswerInputField
import com.ilyskyo.blancall.ui.theme.SmoothRoundedCornerShape
import com.ilyskyo.blancall.ui.viewmodel.QaDictationViewModel

/**
 * 「问答默写」练习页：勾选问答卡 → 逐卡默写 → 反向默写同款判分 → 会话汇总。
 *
 * 与 [PracticeScreen] 分开：本页不依赖文章挖空内容，只消费 [QaDictationViewModel] 的
 * 卡片队列；入口在练习模式选择器的第 5 项（`PickerSelection.QaDictation`）。
 */
@Composable
fun QaDictationScreen(navController: NavController, articleId: Long) {
    QaDictationScreen(navController, listOf(articleId))
}

/** 组级问答默写：合并多篇文章当前配置里的自定义问答卡。 */
@Composable
fun QaDictationScreen(navController: NavController, articleIds: List<Long>) {
    val vm: QaDictationViewModel = viewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(articleIds) { vm.load(articleIds) }

    // 从「去创建问答卡」返回时重载；只在空态/失败态触发，不打扰进行中的练习
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) vm.reloadIfEmpty()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var showExitDialog by remember { mutableStateOf(false) }
    var showGeneralLibrary by remember { mutableStateOf(false) }

    fun requestBack() {
        when (state.phase) {
            QaDictationViewModel.Phase.PRACTICE -> {
                if (state.outcomes.isNotEmpty() || state.outcome != null) showExitDialog = true
                else navController.popBackStack()
            }
            else -> navController.popBackStack()
        }
    }

    BackHandler(onBack = ::requestBack)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BackButton(onClick = ::requestBack)
            Spacer(Modifier.width(12.dp))
            TopBarTitle(
                text = stringResource(R.string.qa_dictation),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.weight(1f))
            if (state.phase == QaDictationViewModel.Phase.PRACTICE && state.queue.isNotEmpty()) {
                Text(
                    stringResource(
                        R.string.qa_progress,
                        (state.cursor + 1).coerceAtMost(state.queue.size),
                        state.queue.size,
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (state.outcomes.isNotEmpty() || state.outcome != null) {
                    Spacer(Modifier.width(6.dp))
                    TextButton(onClick = { vm.finishEarly() }) {
                        Text(
                            stringResource(R.string.qa_finish_action),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }
        }

        when (state.phase) {
            QaDictationViewModel.Phase.LOADING -> Box(
                Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(modifier = Modifier.size(28.dp))
            }

            QaDictationViewModel.Phase.EMPTY,
            QaDictationViewModel.Phase.FAILED -> QaEmptyState(
                failed = state.phase == QaDictationViewModel.Phase.FAILED,
                onCreate = { navController.navigate(AppRoutes.knowledgeCards(articleId = articleIds.firstOrNull() ?: 0L)) },
                onRetry = { vm.reload() },
                onBack = { navController.popBackStack() },
            )

            QaDictationViewModel.Phase.PICK -> QaPickContent(
                state = state,
                onToggle = vm::toggle,
                onSelectAll = vm::selectAll,
                onDeselectAll = vm::deselectAll,
                onStart = vm::start,
                onManageGeneral = { showGeneralLibrary = true },
                onResume = vm::resumeSession,
                onDiscardSession = vm::discardSession,
            )

            QaDictationViewModel.Phase.PRACTICE -> QaPracticeContent(
                state = state,
                onSubmit = vm::submitCurrent,
                onNext = vm::next,
                onInputChange = vm::updateInput,
            )

            QaDictationViewModel.Phase.RESULT -> QaResultContent(
                state = state,
                onRestart = vm::restart,
                onBack = { navController.popBackStack() },
            )
        }
    }

    AnimatedOverlayPresence(visible = showExitDialog) {
        BlancallAlertDialog(
            onDismissRequest = { showExitDialog = false },
            title = {
                Text(
                    stringResource(R.string.qa_exit_title),
                    fontWeight = FontWeight.SemiBold,
                )
            },
            text = { Text(stringResource(R.string.qa_exit_body)) },
            confirmButton = {
                TextButton(onClick = {
                    showExitDialog = false
                    navController.popBackStack()
                }) {
                    Text(
                        stringResource(R.string.back),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showExitDialog = false }) {
                    Text(stringResource(R.string.continue_action))
                }
            },
        )
    }

    if (showGeneralLibrary) {
        QaCardLibrarySheet(
            onDismiss = {
                showGeneralLibrary = false
                vm.reload()
            },
        )
    }
}

@Composable
private fun QaPickContent(
    state: QaDictationViewModel.UiState,
    onToggle: (Long) -> Unit,
    onSelectAll: () -> Unit,
    onDeselectAll: () -> Unit,
    onStart: () -> Unit,
    onManageGeneral: () -> Unit,
    onResume: () -> Unit,
    onDiscardSession: () -> Unit,
) {
    val articleCards = state.items.filter { it.articleScoped }
    val generalCards = state.items.filterNot { it.articleScoped }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp)
            .navigationBarsPadding(),
    ) {
        state.resume?.let { info ->
            QaResumeCard(
                info = info,
                onContinue = onResume,
                onDiscard = onDiscardSession,
            )
            Spacer(Modifier.height(10.dp))
        }
        if (state.articleTitle.isNotBlank()) {
            Text(
                state.articleTitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.qa_pick_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.weight(1f))
            Text(
                stringResource(R.string.selected_of_total, state.selectedIds.size, state.items.size),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onSelectAll) {
                Text(stringResource(R.string.select_all), style = MaterialTheme.typography.labelMedium)
            }
            TextButton(onClick = onDeselectAll) {
                Text(stringResource(R.string.deselect_all), style = MaterialTheme.typography.labelMedium)
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            contentPadding = PaddingValues(bottom = 12.dp),
        ) {
            if (articleCards.isNotEmpty()) {
                item(key = "article_header") { QaSectionHeader(stringResource(R.string.qa_pick_article)) }
                items(articleCards, key = { it.id }) { card ->
                    QaCardRow(card, card.id in state.selectedIds, onToggle)
                }
            }
            if (generalCards.isNotEmpty()) {
                item(key = "general_header") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            QaSectionHeader(stringResource(R.string.qa_pick_general))
                        }
                        TextButton(onClick = onManageGeneral) {
                            Text(
                                stringResource(R.string.qa_general_manage),
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }
                items(generalCards, key = { it.id }) { card ->
                    QaCardRow(card, card.id in state.selectedIds, onToggle)
                }
            } else {
                item(key = "general_manage") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            QaSectionHeader(stringResource(R.string.qa_pick_general))
                        }
                        TextButton(onClick = onManageGeneral) {
                            Text(
                                stringResource(R.string.qa_general_manage),
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }
            }
        }

        Button(
            onClick = onStart,
            enabled = state.selectedIds.isNotEmpty(),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp),
            shape = SmoothRoundedCornerShape(14.dp),
        ) {
            Text(stringResource(R.string.start_action), style = MaterialTheme.typography.labelLarge)
        }
        Spacer(Modifier.height(12.dp))
    }
}

/**
 * 「上次练到一半」提示条：进程被杀（或中途退出）后，已提交的卡还在磁盘上。
 *
 * 放勾选页顶部而不是自动恢复：用户可能只是想重新挑卡，
 * 自动跳进上次的队列会让人以为选卡界面坏了。
 */
@Composable
private fun QaResumeCard(
    info: QaDictationViewModel.ResumeInfo,
    onContinue: () -> Unit,
    onDiscard: () -> Unit,
) {
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = SmoothRoundedCornerShape(18.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        // 默写页专注作答、无氛围背景：纯染色即可
        backdrop = false
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text(
                stringResource(R.string.qa_resume_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.qa_resume_progress, info.done, info.total),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = onContinue,
                    modifier = Modifier.height(40.dp),
                    shape = SmoothRoundedCornerShape(12.dp),
                ) {
                    Text(
                        stringResource(R.string.qa_resume_continue),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                Spacer(Modifier.width(8.dp))
                TextButton(onClick = onDiscard) {
                    Text(
                        stringResource(R.string.qa_resume_discard),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun QaSectionHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
    )
}

@Composable
private fun QaCardRow(
    card: QaDictationViewModel.CardItem,
    checked: Boolean,
    onToggle: (Long) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressClick(tier = PressTier.Plain) { onToggle(card.id) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = { onToggle(card.id) })
        Spacer(Modifier.width(6.dp))
        Column(Modifier.weight(1f)) {
            Text(
                card.question,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                pluralStringResource(
                    R.plurals.char_count,
                    card.answer.length,
                    card.answer.length,
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
}

@Composable
private fun QaPracticeContent(
    state: QaDictationViewModel.UiState,
    onSubmit: () -> Unit,
    onNext: () -> Unit,
    onInputChange: (String) -> Unit,
) {
    val cardId = state.queue.getOrNull(state.cursor)
    val card = state.items.firstOrNull { it.id == cardId }
    if (card == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(modifier = Modifier.size(28.dp))
        }
        return
    }
    val answer = card.answer
    val script = remember(answer) { HandwritingScript.forAnswer(answer) }
    val expectedNext = if (state.outcome == null) answer.getOrNull(state.input.length) else null
    val expectedWord = remember(answer, state.input, state.outcome) {
        if (state.outcome != null) return@remember null
        val rest = answer.drop(state.input.length).trimStart()
        rest.takeWhile { it.isLetter() && it.code < 0x2E80 }.takeIf { it.isNotEmpty() }
    }
    val submitted = state.outcome != null

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp)
            .imePadding(),
    ) {
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(top = 4.dp, bottom = 12.dp),
        ) {
            item(key = "question") {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = SmoothRoundedCornerShape(20.dp),
                    containerColor = MaterialTheme.colorScheme.surface,
                    backdrop = false
                ) {
                    Column(Modifier.fillMaxWidth().padding(18.dp)) {
                        Text(
                            if (card.articleScoped && state.articleTitle.isNotBlank()) {
                                state.articleTitle
                            } else {
                                stringResource(R.string.qa_card_label)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            card.question,
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            item(key = "answer_label") {
                Text(
                    stringResource(R.string.qa_card_answer),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }

            item(key = "input") {
                AnswerInputField(
                    value = state.input,
                    onValueChange = onInputChange,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = stringResource(R.string.answer_placeholder),
                    enabled = !submitted && !state.busy,
                    maxLines = Int.MAX_VALUE,
                    minHeight = 100.dp,
                    allowHandwritingSwitch = !submitted,
                    script = script,
                    expectedNextChar = expectedNext,
                    expectedWord = expectedWord,
                )
            }

            if (state.errorRes != null) {
                item(key = "error") {
                    Text(
                        stringResource(state.errorRes),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }

            if (!submitted) {
                item(key = "submit") {
                    Button(
                        onClick = onSubmit,
                        enabled = state.input.isNotBlank() && !state.busy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = SmoothRoundedCornerShape(14.dp),
                    ) {
                        if (state.busy) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp))
                        } else {
                            Text(
                                stringResource(R.string.practice_submit),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
            } else {
                state.outcome?.let { outcome ->
                    item(key = "score") {
                        DictationScoreCard(
                            result = outcome.check,
                            onViewArticleData = null,
                            a11yScoreRes = R.string.a11y_qa_score,
                        )
                    }
                    item(key = "correct_answer") {
                        SelectionContainer {
                            Text(
                                stringResource(R.string.answer_correct_label, card.answer),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                    item(key = "next") {
                        Button(
                            onClick = onNext,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                            shape = SmoothRoundedCornerShape(14.dp),
                        ) {
                            Text(
                                stringResource(
                                    if (state.cursor < state.queue.lastIndex) R.string.practice_next
                                    else R.string.done
                                ),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QaResultContent(
    state: QaDictationViewModel.UiState,
    onRestart: () -> Unit,
    onBack: () -> Unit,
) {
    val summary = state.summary ?: return
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
            .navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(28.dp))
        Text(
            stringResource(R.string.done),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(18.dp))
        DictationScoreCard(
            result = QaDictationScoring.toCheckResult(summary),
            onViewArticleData = null,
            a11yScoreRes = R.string.a11y_qa_score,
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text = stringResource(R.string.qa_completed_cards, state.outcomes.size),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val ratingCounts = state.ratings.values.groupingBy { it }.eachCount()
        listOf(
            FsrsEngine.Rating.AGAIN to R.string.rating_again,
            FsrsEngine.Rating.HARD to R.string.rating_hard,
            FsrsEngine.Rating.GOOD to R.string.rating_good,
            FsrsEngine.Rating.EASY to R.string.rating_easy,
        ).forEach { (rating, label) ->
            val count = ratingCounts[rating.value] ?: 0
            if (count > 0) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(label) + " · " + count,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(24.dp))
        Button(
            onClick = onRestart,
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = SmoothRoundedCornerShape(14.dp),
        ) {
            Text(stringResource(R.string.review_again), style = MaterialTheme.typography.labelLarge)
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = onBack,
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = SmoothRoundedCornerShape(14.dp),
        ) {
            Text(stringResource(R.string.back), style = MaterialTheme.typography.labelLarge)
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun QaEmptyState(
    failed: Boolean,
    onCreate: () -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            stringResource(
                if (failed) R.string.qa_load_failed else R.string.qa_pick_empty
            ),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        if (!failed) {
            Text(
                stringResource(R.string.qa_card_empty),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.height(24.dp))
        if (!failed) {
            Button(
                onClick = onCreate,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = SmoothRoundedCornerShape(14.dp),
            ) {
                Text(stringResource(R.string.qa_card_add), style = MaterialTheme.typography.labelLarge)
            }
            Spacer(Modifier.height(8.dp))
        }
        // 「重试」只在真正读盘失败时出现；没有卡片不是错误，别把它和「返回」并排堆成三行 CTA
        if (failed) {
            TextButton(onClick = onRetry) {
                Text(stringResource(R.string.retry))
            }
        }
        TextButton(onClick = onBack) {
            Text(stringResource(R.string.back))
        }
    }
}
