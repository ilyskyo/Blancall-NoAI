// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.ui.import

import com.ilyskyo.blancall.ui.navigation.AppRoutes

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.ilyskyo.blancall.R
import com.ilyskyo.blancall.algorithm.CardPreset
import com.ilyskyo.blancall.algorithm.DocumentFileRole
import com.ilyskyo.blancall.algorithm.ImportWarning
import com.ilyskyo.blancall.ui.common.BackButton
import com.ilyskyo.blancall.ui.common.GlassCard
import com.ilyskyo.blancall.ui.common.PressTier
import com.ilyskyo.blancall.ui.common.pressClick
import com.ilyskyo.blancall.ui.common.TopBarTitle
import com.ilyskyo.blancall.ui.theme.SmoothRoundedCornerShape

/**
 * 文档组导入向导：选择 1~3 份 PDF → 角色识别 → 解析报告 → 生成练习包。
 *
 * 这是「完整版 + 挖空版 + 答案版」三件套的主入口；
 * 单文件完整版也走这里，由规划器降级为本地挖空 + 规则问答。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DocumentImportScreen(navController: NavController) {
    val vm: DocumentImportViewModel = viewModel()
    val state by vm.state.collectAsState()
    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        vm.addFiles(uris)
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var previewChapter by remember { mutableStateOf<Int?>(null) }
    var exportJson by remember { mutableStateOf<String?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val json = exportJson
        exportJson = null
        if (uri != null && json != null) {
            scope.launch {
                withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(json.toByteArray(Charsets.UTF_8))
                        }
                    }
                }
            }
        }
    }

    LaunchedEffect(state.phase, state.groupId) {
        if (state.phase == DocumentImportViewModel.Phase.DONE) {
            if (state.groupId > 0L) {
                navController.navigate(AppRoutes.articleGroup(state.groupId)) {
                    popUpTo(AppRoutes.IMPORT_DOC) { inclusive = true }
                }
            } else {
                navController.popBackStack()
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize()
                .padding(horizontal = 20.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BackButton(onClick = { navController.popBackStack() })
                Spacer(Modifier.width(12.dp))
                TopBarTitle(text = stringResource(R.string.document_import_title))
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = stringResource(R.string.document_import_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))

                OutlinedButton(
                    onClick = { picker.launch(arrayOf("application/pdf")) },
                    enabled = state.phase == DocumentImportViewModel.Phase.PICK ||
                        state.phase == DocumentImportViewModel.Phase.PREVIEW,
                    shape = SmoothRoundedCornerShape(12.dp),
                ) {
                    Text(stringResource(R.string.document_import_pick))
                }
                Spacer(Modifier.height(12.dp))

                if (state.slots.isEmpty()) {
                    Text(
                        text = stringResource(R.string.document_import_no_files),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    state.slots.forEachIndexed { index, slot ->
                        FileSlotCard(
                            name = slot.name,
                            role = slot.role,
                            pageCount = slot.pageCount,
                            charCount = slot.charCount,
                            onRole = { vm.setRole(index, it) },
                            onRemove = { vm.removeFile(index) },
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                }

                if (state.slots.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Button(
                        onClick = { vm.parse() },
                        enabled = state.phase == DocumentImportViewModel.Phase.PICK ||
                            state.phase == DocumentImportViewModel.Phase.PREVIEW,
                        modifier = Modifier.fillMaxWidth(),
                        shape = SmoothRoundedCornerShape(12.dp),
                    ) {
                        Text(stringResource(R.string.document_import_parse))
                    }
                }

                if (state.phase == DocumentImportViewModel.Phase.PARSING ||
                    state.phase == DocumentImportViewModel.Phase.WRITING
                ) {
                    Spacer(Modifier.height(16.dp))
                    if (state.phase == DocumentImportViewModel.Phase.WRITING) {
                        LinearProgressIndicator(
                            progress = { state.progress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        // 解析阶段没有细粒度进度：用不定进度条，
                        // 避免用户看到一个永远停在 0 的进度条。
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    if (state.progressText.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = state.progressText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                state.error?.let { error ->
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                val report = state.report
                if (report != null) {
                    Spacer(Modifier.height(18.dp))
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = SmoothRoundedCornerShape(16.dp),
                        backdrop = false,
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = stringResource(R.string.document_import_summary),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.document_import_pages, report.pageCount) +
                                    "  ·  " + stringResource(R.string.document_import_chapters, report.chapters.size) +
                                    "  ·  " + stringResource(R.string.document_import_blanks, report.totalBlanks) +
                                    if (report.expectedAnswers > 0) {
                                        "  ·  " + stringResource(
                                            R.string.document_import_match,
                                            (report.matchRate * 100).toInt(),
                                        )
                                    } else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            report.warnings.forEach { warning ->
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "· " + warningText(warning),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.document_import_preset),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Medium,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PresetChip(CardPreset.LEAN, state.preset, vm::setPreset)
                        PresetChip(CardPreset.STANDARD, state.preset, vm::setPreset)
                        PresetChip(CardPreset.FULL, state.preset, vm::setPreset)
                    }

                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.document_import_options),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Medium,
                    )
                    OptionRow(
                        label = stringResource(R.string.document_import_opt_group),
                        checked = state.options.createGroup,
                    ) { vm.updateOptions { it.copy(createGroup = !it.createGroup) } }
                    OptionRow(
                        label = stringResource(R.string.document_import_opt_split),
                        checked = state.options.splitChapters,
                    ) { vm.updateOptions { it.copy(splitChapters = !it.splitChapters) } }
                    OptionRow(
                        label = stringResource(R.string.document_import_opt_cloze),
                        checked = state.options.writeCloze,
                    ) { vm.updateOptions { it.copy(writeCloze = !it.writeCloze) } }
                    OptionRow(
                        label = stringResource(R.string.document_import_opt_qa),
                        checked = state.options.writeQaCards,
                    ) { vm.updateOptions { it.copy(writeQaCards = !it.writeQaCards) } }
                    OptionRow(
                        label = stringResource(R.string.document_import_opt_sentence),
                        checked = state.options.writeSentenceCards,
                    ) { vm.updateOptions { it.copy(writeSentenceCards = !it.writeSentenceCards) } }

                    if (state.requireReview) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.document_import_review_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }

                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(R.string.document_import_select_chapters),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { vm.buildReportJson()?.let { exportJson = it; exportLauncher.launch("blancall-import-report.json") } }) {
                            Text(stringResource(R.string.document_import_export_report))
                        }
                    }
                    report.chapters.forEachIndexed { index, chapter ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .pressClick(tier = PressTier.Plain) { previewChapter = index }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = index in state.selectedChapters,
                                onCheckedChange = { vm.toggleChapter(index) },
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = chapter.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 2,
                                )
                                Text(
                                    text = "p${chapter.startPage + 1}-${chapter.endPage + 1}  ·  " +
                                        stringResource(R.string.document_import_chars, chapter.charCount) +
                                        "  ·  " +
                                        stringResource(R.string.document_import_chapter_blanks, chapter.blanks.size) +
                                        if (chapter.expectedAnswers > 0) {
                                            "  ·  " + stringResource(
                                                R.string.document_import_match,
                                                (chapter.matchRate * 100).toInt(),
                                            )
                                        } else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (state.requireReview) {
                                    Text(
                                        text = stringResource(
                                            if (index in state.reviewedChapters) {
                                                R.string.document_import_blank_reviewed
                                            } else {
                                                R.string.document_import_blank_unreviewed
                                            }
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (index in state.reviewedChapters) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.error
                                        },
                                    )
                                }
                            }
                        }
                    }

                    val lowPages = report.pageMatches.filter { it.expected > 0 && it.rate < 0.7f }
                    if (lowPages.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.document_import_low_pages),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                        lowPages.take(12).forEach { page ->
                            Text(
                                text = stringResource(
                                    R.string.document_import_page_match,
                                    page.pageIndex + 1,
                                    page.matched,
                                    page.expected,
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (report.unmatchedAnswers.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.document_import_unmatched),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                        report.unmatchedAnswers.take(10).forEach { missed ->
                            Text(
                                text = stringResource(
                                    R.string.document_import_page_answer,
                                    missed.pageIndex + 1,
                                    missed.answer,
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    // 缺少完整版时无法识别空位：只导入挖空版正文会得到一批没有练习的
                    // 半成品文章，直接禁止写入，让用户先补完整版。
                    val missingFull = report.warnings.any { it is ImportWarning.MissingFull }
                    val unreviewed = state.requireReview &&
                        state.selectedChapters.any { it !in state.reviewedChapters }
                    Button(
                        onClick = { vm.write() },
                        enabled = !missingFull &&
                            !unreviewed &&
                            state.selectedChapters.isNotEmpty() &&
                            (state.phase == DocumentImportViewModel.Phase.PREVIEW ||
                                state.phase == DocumentImportViewModel.Phase.DONE),
                        modifier = Modifier.fillMaxWidth(),
                        shape = SmoothRoundedCornerShape(12.dp),
                    ) {
                        Text(stringResource(R.string.document_import_write))
                    }
                }
            }
        }
    }

    previewChapter?.let { index ->
        val report = state.report
        val chapter = report?.chapters?.getOrNull(index)
        if (report != null && chapter != null) {
            ChapterBlanksSheet(
                chapter = chapter,
                chapterIndex = index,
                requireReview = state.requireReview,
                reviewed = index in state.reviewedChapters,
                onDismiss = { previewChapter = null },
                onAnswer = { blankIndex, answer -> vm.updateBlankAnswer(index, blankIndex, answer) },
                onDelete = { blankIndex -> vm.deleteBlank(index, blankIndex) },
                onMerge = { blankIndex -> vm.mergeBlankWithNext(index, blankIndex) },
                onReviewed = { vm.setChapterReviewed(index, it) },
            )
        }
    }
}

@Composable
private fun OptionRow(label: String, checked: Boolean, onToggle: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressClick(tier = PressTier.Plain, onClick = onToggle)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = { onToggle() })
        Text(text = label, style = MaterialTheme.typography.bodySmall)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FileSlotCard(
    name: String,
    role: DocumentFileRole,
    pageCount: Int,
    charCount: Int,
    onRole: (DocumentFileRole) -> Unit,
    onRemove: () -> Unit,
) {
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = SmoothRoundedCornerShape(14.dp),
        backdrop = false,
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = name,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                    )
                    Text(
                        text = stringResource(R.string.document_import_pages, pageCount) +
                            "  ·  " + stringResource(R.string.document_import_chars, charCount),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = onRemove) {
                    Text(stringResource(R.string.document_import_remove))
                }
            }
            Spacer(Modifier.height(4.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                RoleChip(DocumentFileRole.FULL, role, onRole)
                RoleChip(DocumentFileRole.BLANK, role, onRole)
                RoleChip(DocumentFileRole.ANSWER, role, onRole)
                RoleChip(DocumentFileRole.UNKNOWN, role, onRole)
            }
        }
    }
}

@Composable
private fun RoleChip(
    value: DocumentFileRole,
    selected: DocumentFileRole,
    onRole: (DocumentFileRole) -> Unit,
) {
    val label = when (value) {
        DocumentFileRole.FULL -> R.string.document_import_role_full
        DocumentFileRole.BLANK -> R.string.document_import_role_blank
        DocumentFileRole.ANSWER -> R.string.document_import_role_answer
        DocumentFileRole.UNKNOWN -> R.string.document_import_role_unknown
    }
    FilterChip(
        selected = selected == value,
        onClick = { onRole(value) },
        label = { Text(stringResource(label)) },
    )
}

@Composable
private fun PresetChip(
    value: CardPreset,
    selected: CardPreset,
    onSelect: (CardPreset) -> Unit,
) {
    val label = when (value) {
        CardPreset.LEAN -> R.string.document_import_preset_lean
        CardPreset.STANDARD -> R.string.document_import_preset_standard
        CardPreset.FULL -> R.string.document_import_preset_full
    }
    FilterChip(
        selected = selected == value,
        onClick = { onSelect(value) },
        label = { Text(stringResource(label)) },
    )
}

@Composable
private fun warningText(warning: ImportWarning): String = when (warning) {
    is ImportWarning.FullOnly -> stringResource(R.string.document_warning_full_only)
    is ImportWarning.MissingFull -> stringResource(R.string.document_warning_missing_full)
    is ImportWarning.MissingBlankText -> stringResource(R.string.document_warning_missing_blank_text)
    is ImportWarning.AnswerUnparsed -> stringResource(R.string.document_warning_answer_unparsed)
    is ImportWarning.PageMismatch -> stringResource(
        R.string.document_warning_page_mismatch,
        warning.fullPages,
        warning.blankPages,
        warning.alignedPages,
    )
    is ImportWarning.NotSubsequence -> stringResource(
        R.string.document_warning_not_subsequence,
        warning.pages,
    )
    is ImportWarning.LowMatch -> stringResource(
        R.string.document_warning_low_match,
        warning.percent,
    )
    is ImportWarning.GeometryMode -> stringResource(
        R.string.document_warning_geometry,
        warning.candidates,
        warning.matched,
        warning.expected,
    )
    is ImportWarning.AnswerLocated -> stringResource(
        R.string.document_warning_answer_located,
        warning.matched,
        warning.expected,
    )
    is ImportWarning.NoChapterTitle -> stringResource(R.string.document_warning_no_chapter)
}
