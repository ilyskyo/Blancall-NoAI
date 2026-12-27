// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.ui.practice

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ilyskyo.blancall.algorithm.AnswerChecker
import com.ilyskyo.blancall.algorithm.BlancallGenerator
import com.ilyskyo.blancall.algorithm.PracticeCoverage
import com.ilyskyo.blancall.algorithm.TableCodec
import com.ilyskyo.blancall.algorithm.TableData
import com.ilyskyo.blancall.algorithm.TableLayout
import com.ilyskyo.blancall.data.handwriting.HandwritingScript
import com.ilyskyo.blancall.ui.common.AnimatedOverlayPresence
import com.ilyskyo.blancall.ui.common.TableArticleGrid
import com.ilyskyo.blancall.ui.common.suppressAsPalmMisTouch
import com.ilyskyo.blancall.ui.handwriting.AnswerInputField
import com.ilyskyo.blancall.ui.handwriting.HandwritingAnswerSheet
import com.ilyskyo.blancall.ui.theme.AppPrefs
import com.ilyskyo.blancall.ui.theme.SmoothRoundedCornerShape

/**
 * 表格文章的练习渲染（句子挖空 / 字词挖空）。
 *
 * 选空与判分仍完全走既有的 [BlancallGenerator] 结果：句子按「线性正文里的句索引」映射回单元格，
 * 表格只是渲染容器 —— 所以挖空位置就是原文被挖掉的地方（格内填空），不另起一套挖空算法。
 */

/** 句索引 → 单元格的公共映射（两模式共用） */
private data class TableSentenceMap(
    val spans: List<com.ilyskyo.blancall.algorithm.TableCellSpan>,
    val cellToSpan: Map<Pair<Int, Int>, Int>,
    val byCell: List<List<Int>>,
)

private fun buildTableMap(content: String, table: TableData): TableSentenceMap {
    val spans = TableCodec.linearize(table).spans
    val cellToSpan = spans.mapIndexed { i, sp -> (sp.row to sp.col) to i }.toMap()
    val sentenceCells = TableLayout.sentenceCellIndices(content, table)
    val byCell = TableLayout.sentencesByCell(sentenceCells, spans.size)
    return TableSentenceMap(spans, cellToSpan, byCell)
}

// ═══════════════════════════════════════════
//  句子挖空 · 表格
// ═══════════════════════════════════════════

@Composable
internal fun TableSentenceClozeContent(
    table: TableData,
    content: String,
    blancall: BlancallGenerator.SentenceClozeResult,
    userAnswers: Map<Int, String>,
    checkResults: Map<Int, AnswerChecker.CheckDetail>,
    isSubmitted: Boolean,
    hintChars: Map<Int, Char> = emptyMap(),
    weakHints: Int = 0,
    strongHints: Int = 0,
    coverage: PracticeCoverage? = null,
    analysis: String? = null,
    analysisLoading: Boolean = false,
    analysisError: Boolean = false,
    onRetryAnalysis: () -> Unit = {},
    onViewArticleData: (() -> Unit)? = null,
    onBlankFocus: (Int) -> Unit = {},
    onAnswerChange: (Int, String) -> Unit,
    onInkCommitted: ((Int, List<List<androidx.compose.ui.geometry.Offset>>, Int, Int) -> Unit)? = null,
    showBlankLength: Boolean = false,
    showPunctuationHints: Boolean = false,
) {
    val blanks = blancall.blanks
    val totalBlanks = blanks.size
    var currentBlankIndex by remember { mutableIntStateOf(0) }
    LaunchedEffect(totalBlanks) {
        currentBlankIndex = if (totalBlanks <= 0) 0 else currentBlankIndex.coerceIn(0, totalBlanks - 1)
    }
    var sheetBlankIndex by remember { mutableStateOf<Int?>(null) }
    val handwritingMode by AppPrefs.handwritingInputEnabledFlow.collectAsStateWithLifecycle()
    LaunchedEffect(currentBlankIndex, isSubmitted) {
        if (!isSubmitted && totalBlanks > 0) onBlankFocus(currentBlankIndex)
    }
    val tableMap = remember(content, table) { buildTableMap(content, table) }
    val blanksBySentence = remember(blanks) {
        blanks.groupBy { it.sentenceIndex }.mapValues { (_, list) -> list.sortedBy { it.startInSentence } }
    }
    val currentScript = HandwritingScript.forAnswer(blanks.getOrNull(currentBlankIndex)?.originalText.orEmpty())
    val currentExpectedNext: Char? = blanks.getOrNull(currentBlankIndex)?.originalText
        ?.getOrNull((userAnswers[currentBlankIndex] ?: "").length)

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
        ) {
            if (isSubmitted) {
                BlancallScoreCard(
                    checkResults = checkResults,
                    onViewArticleData = onViewArticleData,
                    weakHints = weakHints,
                    strongHints = strongHints,
                    coverage = coverage,
                )
                Spacer(Modifier.height(8.dp))
            }
            TableArticleGrid(
                table = table,
                modifier = Modifier.fillMaxWidth(),
                minColumnDp = 84.dp,
            ) { row, col, _, _ ->
                val spanIdx = tableMap.cellToSpan[row to col] ?: -1
                val cellSentences = if (spanIdx >= 0) tableMap.byCell.getOrElse(spanIdx) { emptyList() } else emptyList()
                if (cellSentences.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        cellSentences.forEach { sIdx ->
                            val sentence = blancall.sentences.getOrNull(sIdx) ?: return@forEach
                            val sentenceBlanks = blanksBySentence[sIdx].orEmpty()
                            if (sentenceBlanks.isEmpty()) {
                                Text(
                                    sentence,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            } else {
                                FlowRow(
                                    modifier = Modifier.padding(vertical = 1.dp),
                                ) {
                                    var lastPos = 0
                                    for (blank in sentenceBlanks) {
                                        if (blank.startInSentence > lastPos) {
                                            Text(
                                                sentence.substring(lastPos, blank.startInSentence),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                        }
                                        SentenceBlankInline(
                                            blank = blank,
                                            isCurrent = blank.index == currentBlankIndex,
                                            answer = userAnswers[blank.index],
                                            checkResult = checkResults[blank.index],
                                            isSubmitted = isSubmitted,
                                            hintChar = hintChars[blank.index],
                                            lengthHint = if (showBlankLength && !isSubmitted) {
                                                blank.originalText.length.takeIf { it > 0 }
                                            } else null,
                                            showPunctuationHints = showPunctuationHints,
                                            compact = true,
                                            onPenTap = {
                                                currentBlankIndex = blank.index
                                                sheetBlankIndex = blank.index
                                            },
                                            onClick = {
                                                if (!suppressAsPalmMisTouch()) {
                                                    currentBlankIndex = blank.index
                                                    if (handwritingMode) sheetBlankIndex = blank.index
                                                }
                                            },
                                        )
                                        lastPos = blank.endInSentence
                                    }
                                    if (lastPos < sentence.length) {
                                        Text(
                                            sentence.substring(lastPos),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        if (!isSubmitted && totalBlanks > 0) {
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            AnswerInputField(
                value = userAnswers[currentBlankIndex] ?: "",
                onValueChange = { onAnswerChange(currentBlankIndex, it) },
                modifier = Modifier.fillMaxWidth(),
                placeholder = stringResource(com.ilyskyo.blancall.R.string.practice_answer_placeholder),
                hintChar = hintChars[currentBlankIndex],
                maxLines = 3,
                minHeight = 74.dp,
                expectedNextChar = currentExpectedNext,
                expectedWord = blanks.getOrNull(currentBlankIndex)?.originalText
                    ?.drop((userAnswers[currentBlankIndex] ?: "").length)
                    ?.takeIf { it.isNotEmpty() },
                script = currentScript,
                onInkCommitted = { s, w, h ->
                    onInkCommitted?.invoke(currentBlankIndex, s, w, h)
                },
                onPenTap = { sheetBlankIndex = currentBlankIndex },
            )
            Spacer(Modifier.height(4.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(
                    onClick = { if (currentBlankIndex > 0) currentBlankIndex-- },
                    enabled = currentBlankIndex > 0,
                ) { Text(stringResource(com.ilyskyo.blancall.R.string.practice_previous)) }
                TextButton(
                    onClick = { if (currentBlankIndex < totalBlanks - 1) currentBlankIndex++ },
                    enabled = currentBlankIndex < totalBlanks - 1,
                ) { Text(stringResource(com.ilyskyo.blancall.R.string.practice_next)) }
            }
        }
    }

    AnimatedOverlayPresence(target = sheetBlankIndex.takeIf { !isSubmitted }) { sheetIdx ->
        HandwritingAnswerSheet(
            answer = userAnswers[sheetIdx] ?: "",
            hintChar = hintChars[sheetIdx],
            blankLabel = stringResource(com.ilyskyo.blancall.R.string.blank_label, sheetIdx + 1),
            onAnswerChange = { onAnswerChange(sheetIdx, it) },
            onDismissRequest = { sheetBlankIndex = null },
            script = HandwritingScript.forAnswer(blanks.getOrNull(sheetIdx)?.originalText.orEmpty()),
            expectedNextChar = blanks.getOrNull(sheetIdx)?.originalText
                ?.getOrNull((userAnswers[sheetIdx] ?: "").length),
            expectedWord = blanks.getOrNull(sheetIdx)?.originalText
                ?.drop((userAnswers[sheetIdx] ?: "").length)
                ?.takeIf { it.isNotEmpty() },
            onInkCommitted = { s, w, h -> onInkCommitted?.invoke(sheetIdx, s, w, h) },
        )
    }
}

// ═══════════════════════════════════════════
//  字词挖空 · 表格（空格内直接输入）
// ═══════════════════════════════════════════

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TableWordClozeContent(
    table: TableData,
    content: String,
    blancall: BlancallGenerator.WordClozeResult,
    userAnswers: Map<Int, String>,
    checkResults: Map<Int, AnswerChecker.CheckDetail>,
    isSubmitted: Boolean,
    hintChars: Map<Int, Char> = emptyMap(),
    showBlankLength: Boolean = false,
    weakHints: Int = 0,
    strongHints: Int = 0,
    analysis: String? = null,
    analysisLoading: Boolean = false,
    analysisError: Boolean = false,
    onRetryAnalysis: () -> Unit = {},
    onViewArticleData: (() -> Unit)? = null,
    onBlankFocus: (Int) -> Unit = {},
    onAnswerChange: (Int, String) -> Unit,
) {
    LaunchedEffect(userAnswers, isSubmitted) {
        if (isSubmitted) return@LaunchedEffect
        val firstUnfinished = blancall.blanks.indexOfFirst { userAnswers[it.index].isNullOrEmpty() }
        if (firstUnfinished >= 0) onBlankFocus(firstUnfinished)
    }
    // 当前作答空：格内直接输入没有底部输入框，必须自己标出来在填哪一个
    var currentBlank by remember { mutableStateOf(-1) }
    LaunchedEffect(userAnswers, isSubmitted) {
        if (isSubmitted) return@LaunchedEffect
        val target = blancall.blanks.firstOrNull { userAnswers[it.index].isNullOrEmpty() }?.index
            ?: blancall.blanks.firstOrNull()?.index
        if (target != null) currentBlank = target
    }
    val tableMap = remember(content, table) { buildTableMap(content, table) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        if (isSubmitted) {
            BlancallScoreCard(
                checkResults = checkResults,
                onViewArticleData = onViewArticleData,
                weakHints = weakHints,
                strongHints = strongHints,
            )
            Spacer(Modifier.height(8.dp))
        }
        TableArticleGrid(
            table = table,
            modifier = Modifier.fillMaxWidth(),
            minColumnDp = 96.dp,
        ) { row, col, _, _ ->
            val spanIdx = tableMap.cellToSpan[row to col] ?: -1
            val cellSentences = if (spanIdx >= 0) tableMap.byCell.getOrElse(spanIdx) { emptyList() } else emptyList()
            if (cellSentences.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    cellSentences.forEach { sIdx ->
                        val ws = blancall.sentences.getOrNull(sIdx)
                        if (ws == null) {
                            Text(
                                text = "",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        } else {
                            val parts = ws.text.split("___")
                            if (parts.size != ws.blanks.size + 1) {
                                // 兜底：占位符与空列表对不上（脏数据）时按纯文本展示，不崩不丢字
                                Text(
                                    ws.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            } else {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(1.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    ws.blanks.forEachIndexed { i, blankIdx ->
                                        val before = parts[i]
                                        if (before.isNotEmpty()) {
                                            Text(
                                                before,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                        }
                                        val blank = blancall.blanks.getOrNull(blankIdx)
                                        if (blank != null) {
                                            TableWordBlankField(
                                                value = userAnswers[blankIdx] ?: "",
                                                onValueChange = { onAnswerChange(blankIdx, it) },
                                                isSubmitted = isSubmitted,
                                                checkDetail = checkResults[blankIdx],
                                                hintChar = hintChars[blankIdx],
                                                showBlankLength = showBlankLength,
                                                answerLength = blank.originalChar.length,
                                                enabled = true,
                                                isCurrent = blankIdx == currentBlank,
                                                onActivate = { currentBlank = blankIdx },
                                            )
                                        } else {
                                            Text(
                                                "___",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    val tail = parts.lastOrNull().orEmpty()
                                    if (tail.isNotEmpty()) {
                                        Text(
                                            tail,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

/**
 * 格子内的字词填空输入框：替换被挖掉的字词原位显示，直接输入。
 * 提交后改为结果回显（对：主题色；错：错误色 + 「→ 正确答案」）。
 */
@Composable
private fun TableWordBlankField(
    value: String,
    onValueChange: (String) -> Unit,
    isSubmitted: Boolean,
    checkDetail: AnswerChecker.CheckDetail?,
    hintChar: Char?,
    showBlankLength: Boolean,
    answerLength: Int,
    enabled: Boolean,
    isCurrent: Boolean = false,
    onActivate: () -> Unit = {},
) {
    val shape = SmoothRoundedCornerShape(6.dp)
    val isCorrect = checkDetail?.result == AnswerChecker.Result.CORRECT
    if (isSubmitted) {
        val bg = if (isCorrect) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.32f)
        else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.32f)
        val fg = if (isCorrect) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
        Row(
            modifier = Modifier
                .clip(shape)
                .background(bg)
                .border(1.dp, fg.copy(alpha = 0.55f), shape)
                .padding(horizontal = 6.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = value.ifBlank { stringResource(com.ilyskyo.blancall.R.string.not_filled) },
                style = MaterialTheme.typography.bodyMedium,
                color = fg,
            )
            if (!isCorrect && checkDetail != null) {
                Text(
                    text = " → ${checkDetail.correctAnswer}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        return
    }
    var focused by remember { mutableStateOf(false) }
    // 宽度按答案字数估算，不用 fillMaxWidth：格内是 FlowRow，
    // 输入框一旦撑满整行，同句剩下的文字就会被挤到下一行，出现「一个宽框 + 一个孤字」
    val fieldWidth = (answerLength.coerceIn(1, 6) * 15 + 30).dp
    val active = focused || isCurrent
    val container = when {
        active -> MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    }
    val line = if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.80f)
    else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)
    val placeholder = if (showBlankLength) "＿".repeat(answerLength.coerceIn(1, 4)) else "＿＿"
    Box(
        modifier = Modifier
            .width(fieldWidth)
            .clip(shape)
            .background(container)
            .border(if (active) 1.5.dp else 1.dp, line, shape)
            .padding(horizontal = 6.dp, vertical = 3.dp),
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged {
                    focused = it.isFocused
                    if (it.isFocused) onActivate()
                },
            decorationBox = { innerTextField ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.weight(1f, fill = false)) {
                        if (value.isEmpty()) {
                            Text(
                                text = placeholder,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            )
                        }
                        innerTextField()
                    }
                    HintGhost(hintChar, show = hintChar != null)
                }
            },
        )
    }
}
