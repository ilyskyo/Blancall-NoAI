// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.ui.list

import com.ilyskyo.blancall.ui.navigation.AppRoutes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.ilyskyo.blancall.R
import com.ilyskyo.blancall.algorithm.EbbinghausScheduler
import com.ilyskyo.blancall.algorithm.ReviewTemplate
import com.ilyskyo.blancall.data.model.Article
import com.ilyskyo.blancall.data.model.ArticleGroup
import com.ilyskyo.blancall.data.repository.ArticleGroupStore
import com.ilyskyo.blancall.data.repository.ArticleRepository
import com.ilyskyo.blancall.data.repository.FsrsStateStore
import com.ilyskyo.blancall.data.repository.RecordRepository
import com.ilyskyo.blancall.ui.common.AnimatedOverlayPresence
import com.ilyskyo.blancall.ui.common.AppIcon
import com.ilyskyo.blancall.ui.common.AppIconKind
import com.ilyskyo.blancall.ui.common.BackButton
import com.ilyskyo.blancall.ui.common.BlancallAlertDialog
import com.ilyskyo.blancall.ui.common.BlancallEmptyState
import com.ilyskyo.blancall.ui.common.BlancallSpinner
import com.ilyskyo.blancall.ui.common.GlassDropdownMenu
import com.ilyskyo.blancall.ui.common.GlassMenuItem
import com.ilyskyo.blancall.ui.common.rememberDataReady
import com.ilyskyo.blancall.ui.common.TopBarTitle
import com.ilyskyo.blancall.ui.theme.AppPrefs
import com.ilyskyo.blancall.ui.theme.SmoothRoundedCornerShape
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Locale

/** 文章组详情：组内文章列表 + 组级练习入口。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ArticleGroupDetailScreen(navController: NavController, groupId: Long) {
    val context = LocalContext.current
    val groupStore = remember { ArticleGroupStore.getInstance(context.filesDir) }
    val groupData by groupStore.data.collectAsState()
    val articleRepo = remember {
        ArticleRepository.getInstance(context.filesDir.resolve("articles.json").absolutePath)
    }
    val allArticles by articleRepo.allArticles.collectAsState(initial = emptyList())
    // 组与文章库都是异步读盘：就绪前不能把空表当成「组不存在 / 组内无文章」
    val groupsReady = rememberDataReady(
        groupId,
        load = { withContext(Dispatchers.IO) { groupStore.snapshot() } },
        hasStoredData = { groupStore.data.value.groups.isNotEmpty() },
        hasObservedData = { groupData.groups.isNotEmpty() },
    )
    val articlesReady = rememberDataReady(
        load = { articleRepo.awaitLoaded() },
        hasStoredData = { articleRepo.loadedSnapshot().isNotEmpty() },
        hasObservedData = { allArticles.isNotEmpty() },
    )
    var menuOpen by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<ArticleGroup?>(null) }
    var deleteTarget by remember { mutableStateOf<ArticleGroup?>(null) }
    var removeTarget by remember { mutableStateOf<Article?>(null) }

    val group = groupData.groups.firstOrNull { it.id == groupId }
    val ids = groupData.articleIdsOf(groupId).toSet()
    val articles = remember(ids, allArticles) { allArticles.filter { it.id in ids } }
    val dateFormat = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }

    // 与列表页同一套复习状态口径：组详情里的每篇文章要显示真实的待复习/已完成，
    // 不能一律写「未开始」。
    val recordRepo = remember {
        RecordRepository.getInstance(context.filesDir.resolve("records.json").absolutePath)
    }
    val allRecords by recordRepo.records.collectAsState()
    val recordsByArticle = remember(allRecords) { allRecords.groupBy { it.articleId } }
    val fsrsStore = remember {
        FsrsStateStore.getInstance(context.filesDir.resolve("fsrs_state.json").absolutePath)
    }
    var fsrsStates by remember { mutableStateOf(fsrsStore.allStates()) }
    var pausedArticleIds by remember { mutableStateOf(fsrsStore.pausedArticleIds()) }
    var enrolledIds by remember { mutableStateOf(fsrsStore.enrolledIds()) }
    val fsrsRevision by fsrsStore.revision.collectAsState()
    LaunchedEffect(fsrsRevision) {
        fsrsStore.awaitLoaded()
        fsrsStates = fsrsStore.allStates()
        pausedArticleIds = fsrsStore.pausedArticleIds()
        enrolledIds = fsrsStore.enrolledIds()
    }
    val reviewTemplateId by AppPrefs.reviewTemplateFlow.collectAsState()
    val reviewTemplate = remember(reviewTemplateId) { ReviewTemplate.fromId(reviewTemplateId) }
    val reviewStatusByArticle by produceState<Map<Long, EbbinghausScheduler.ReviewStatus>>(
        initialValue = emptyMap(),
        articles, recordsByArticle, fsrsStates, reviewTemplate, pausedArticleIds, enrolledIds,
    ) {
        value = withContext(Dispatchers.Default) {
            articles.associate { article ->
                article.id to EbbinghausScheduler.getReviewStatus(
                    fsrsStates[article.id],
                    recordsByArticle[article.id] ?: emptyList(),
                    reviewTemplate,
                    paused = article.id in pausedArticleIds,
                    inPlan = article.id in enrolledIds,
                )
            }
        }
    }

    val startedCount = remember(articles, recordsByArticle, fsrsStates) {
        articles.count { article ->
            recordsByArticle[article.id].orEmpty().isNotEmpty() ||
                (fsrsStates[article.id]?.reviewCount ?: 0) > 0
        }
    }
    val dueCount = reviewStatusByArticle.values.count {
        it is EbbinghausScheduler.ReviewStatus.DUE
    }
    val accuracy = remember(articles, recordsByArticle) {
        val records = articles.flatMap { recordsByArticle[it.id].orEmpty() }
        val total = records.sumOf { it.totalBlanks }
        if (total <= 0) null else (records.sumOf { it.correctCount } * 100 / total)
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
                    .padding(top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BackButton(onClick = { navController.popBackStack() })
                Spacer(Modifier.width(12.dp))
                TopBarTitle(
                    text = group?.name ?: stringResource(R.string.document_groups_title),
                    modifier = Modifier.weight(1f),
                )
                group?.let { current ->
                    Box {
                        IconButton(
                            onClick = { menuOpen = true },
                            modifier = Modifier.size(40.dp),
                        ) {
                            AppIcon(
                                kind = AppIconKind.MoreVert,
                                modifier = Modifier.size(22.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        GlassDropdownMenu(
                            expanded = menuOpen,
                            onDismissRequest = { menuOpen = false },
                        ) {
                            GlassMenuItem(
                                onClick = {
                                    menuOpen = false
                                    renameTarget = current
                                },
                                label = { Text(stringResource(R.string.rename_action)) },
                            )
                            GlassMenuItem(
                                onClick = {
                                    menuOpen = false
                                    deleteTarget = current
                                },
                                label = {
                                    Text(
                                        stringResource(R.string.document_group_delete),
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                },
                            )
                        }
                    }
                }
            }

            if (groupsReady && articlesReady) {
                Text(
                    text = stringResource(R.string.document_group_article_count, articles.size) +
                        "  ·  " + stringResource(R.string.document_group_chars, articles.sumOf { it.content.length }),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (articles.isNotEmpty()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = stringResource(
                            R.string.document_group_progress,
                            startedCount,
                            articles.size,
                        ) + "  ·  " + stringResource(R.string.document_group_due, dueCount) +
                            (accuracy?.let {
                                "  ·  " + stringResource(R.string.document_group_avg_accuracy, it)
                            } ?: ""),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))

            if (articles.isNotEmpty()) {
                val join = articles.joinToString(",") { it.id.toString() }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // 跨文复习 / 问答默写不支持表格文章：组内含表格就置灰不可点
                    val groupHasTable = articles.any { it.isTable }
                    Button(
                        onClick = { navController.navigate(AppRoutes.cross(joinedArticleIds = join)) },
                        enabled = !groupHasTable,
                        shape = SmoothRoundedCornerShape(12.dp),
                    ) {
                        Text(stringResource(R.string.document_group_practice))
                    }
                    Button(
                        onClick = { navController.navigate(AppRoutes.qaDictationGroup(joinedArticleIds = join)) },
                        enabled = !groupHasTable,
                        shape = SmoothRoundedCornerShape(12.dp),
                    ) {
                        Text(stringResource(R.string.qa_dictation))
                    }
                    Button(
                        onClick = { navController.navigate(AppRoutes.knowledgeCards(groupId = groupId)) },
                        shape = SmoothRoundedCornerShape(12.dp),
                    ) {
                        Text(stringResource(R.string.reader_knowledge_cards))
                    }
                }
                Spacer(Modifier.height(12.dp))
            }

            if (!groupsReady || !articlesReady) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    BlancallSpinner(size = 26.dp)
                }
            } else if (articles.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    BlancallEmptyState(
                        icon = AppIconKind.ArticleGroup,
                        title = stringResource(R.string.document_group_empty_articles),
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    items(articles, key = { it.id }) { article ->
                        ArticleCard(
                            article = article,
                            dateFormat = dateFormat,
                            reviewStatus = reviewStatusByArticle[article.id]
                                ?: EbbinghausScheduler.ReviewStatus.NOT_STARTED,
                            onClick = { navController.navigate(AppRoutes.reader(article.id)) },
                            onLongClick = { removeTarget = article },
                            onPractice = { navController.navigate(AppRoutes.practice(article.id)) },
                        )
                    }
                }
            }
        }
    }

    LaunchedEffect(groupId, groupsReady, groupData.groups) {
        if (groupsReady && groupData.groups.isNotEmpty() && group == null) {
            // 组被删除：返回列表，避免停在空页
            navController.popBackStack()
        }
    }

    AnimatedOverlayPresence(visible = renameTarget != null) {
        renameTarget?.let { current ->
            ArticleGroupRenameDialog(
                group = current,
                store = groupStore,
                onDismiss = { renameTarget = null },
            )
        }
    }
    AnimatedOverlayPresence(visible = deleteTarget != null) {
        deleteTarget?.let { current ->
            ArticleGroupDeleteDialog(
                group = current,
                store = groupStore,
                onDismiss = { deleteTarget = null },
                // 删除成功后立即返回列表；删除只解除分组，文章本身保留
                onDeleted = { navController.popBackStack() },
            )
        }
    }
    AnimatedOverlayPresence(visible = removeTarget != null) {
        removeTarget?.let { article ->
            BlancallAlertDialog(
                onDismissRequest = { removeTarget = null },
                title = { Text(stringResource(R.string.document_group_move_none), fontWeight = FontWeight.SemiBold) },
                text = { Text(stringResource(R.string.document_group_remove_confirm, article.title)) },
                confirmButton = {
                    TextButton(onClick = {
                        groupStore.setArticleGroup(article.id, 0L)
                        removeTarget = null
                    }) {
                        Text(stringResource(R.string.document_group_move_none), color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { removeTarget = null }) {
                        Text(stringResource(R.string.cancel))
                    }
                },
            )
        }
    }
}
