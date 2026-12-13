// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.ui.list

import com.ilyskyo.blancall.ui.navigation.AppRoutes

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import android.widget.Toast
import com.ilyskyo.blancall.R
import com.ilyskyo.blancall.algorithm.EbbinghausScheduler
import com.ilyskyo.blancall.algorithm.ReviewTemplate
import com.ilyskyo.blancall.data.model.ArticleGroup
import com.ilyskyo.blancall.data.repository.ArticleGroupStore
import com.ilyskyo.blancall.data.repository.ArticleRepository
import com.ilyskyo.blancall.data.repository.FsrsStateStore
import com.ilyskyo.blancall.data.repository.RecordRepository
import com.ilyskyo.blancall.ui.theme.AppPrefs
import java.text.SimpleDateFormat
import java.util.Locale
import com.ilyskyo.blancall.ui.common.AnimatedOverlayPresence
import com.ilyskyo.blancall.ui.common.AppIcon
import com.ilyskyo.blancall.ui.common.AppIconKind
import com.ilyskyo.blancall.ui.common.BackButton
import com.ilyskyo.blancall.ui.common.BlancallAlertDialog
import com.ilyskyo.blancall.ui.common.GlassCard
import com.ilyskyo.blancall.ui.common.GlassDropdownMenu
import com.ilyskyo.blancall.ui.common.GlassMenuItem
import com.ilyskyo.blancall.ui.common.rememberDataReady
import com.ilyskyo.blancall.ui.common.TopBarTitle
import com.ilyskyo.blancall.ui.tag.TagColorPicker
import com.ilyskyo.blancall.ui.theme.SmoothRoundedCornerShape
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 文章组卡片列表：一个导入文档 = 一个组。 */
@Composable
fun ArticleGroupsScreen(navController: NavController) {
    val context = LocalContext.current
    val store = remember { ArticleGroupStore.getInstance(context.filesDir) }
    val data by store.data.collectAsState()
    // 文章组异步读盘：首帧空表只是初值，不能显示「还没有文章组」
    val groupsReady = rememberDataReady(
        load = { withContext(Dispatchers.IO) { store.snapshot() } },
        hasStoredData = { store.data.value.groups.isNotEmpty() },
        hasObservedData = { data.groups.isNotEmpty() },
    )
    // 组里可能残留已删除文章的悬挂 link（例如恢复备份时只带了组文件）：
    // 统计文章数时按真实文章过滤，避免卡片上显示一个不存在的数量。
    val articleRepo = remember {
        ArticleRepository.getInstance(context.filesDir.resolve("articles.json").absolutePath)
    }
    val allArticles by articleRepo.allArticles.collectAsState(initial = emptyList())
    val existingIds = remember(allArticles) { allArticles.mapTo(HashSet()) { it.id } }
    // 文章库异步读盘：组卡上的篇数要等真实文章表到达后才可信
    val articlesReady = rememberDataReady(
        load = { articleRepo.awaitLoaded() },
        hasStoredData = { articleRepo.loadedSnapshot().isNotEmpty() },
        hasObservedData = { allArticles.isNotEmpty() },
    )

    val recordRepo = remember {
        RecordRepository.getInstance(context.filesDir.resolve("records.json").absolutePath)
    }
    val allRecords by recordRepo.records.collectAsState()
    val fsrsStore = remember {
        FsrsStateStore.getInstance(context.filesDir.resolve("fsrs_state.json").absolutePath)
    }
    val fsrsRevision by fsrsStore.revision.collectAsState()
    var fsrsStates by remember { mutableStateOf(fsrsStore.allStates()) }
    var pausedIds by remember { mutableStateOf(fsrsStore.pausedArticleIds()) }
    var enrolledIds by remember { mutableStateOf(fsrsStore.enrolledIds()) }
    LaunchedEffect(fsrsRevision) {
        fsrsStore.awaitLoaded()
        fsrsStates = fsrsStore.allStates()
        pausedIds = fsrsStore.pausedArticleIds()
        enrolledIds = fsrsStore.enrolledIds()
    }
    val templateId by AppPrefs.reviewTemplateFlow.collectAsState()
    val template = remember(templateId) { ReviewTemplate.fromId(templateId) }
    val recordsByArticle = remember(allRecords) { allRecords.groupBy { it.articleId } }
    data class GroupStat(val started: Int, val due: Int, val lastStudy: Long?)
    val statsByGroup by produceState<Map<Long, GroupStat>>(
        initialValue = emptyMap(),
        data.groups, allArticles, recordsByArticle, fsrsStates, pausedIds, enrolledIds, template,
    ) {
        value = withContext(Dispatchers.Default) {
            val byId = allArticles.associateBy { it.id }
            data.groups.associate { group ->
                val groupArticles = data.articleIdsOf(group.id).mapNotNull { byId[it] }
                var started = 0
                var due = 0
                var last: Long? = null
                groupArticles.forEach { article ->
                    val records = recordsByArticle[article.id].orEmpty()
                    if (records.isNotEmpty() || (fsrsStates[article.id]?.reviewCount ?: 0) > 0) started++
                    if (EbbinghausScheduler.getReviewStatus(
                            fsrsStates[article.id],
                            records,
                            template,
                            paused = article.id in pausedIds,
                            inPlan = article.id in enrolledIds,
                        ) is EbbinghausScheduler.ReviewStatus.DUE
                    ) due++
                    records.maxOfOrNull { it.timestamp }?.let { last = maxOf(last ?: it, it) }
                }
                group.id to GroupStat(started, due, last)
            }
        }
    }
    val lastStudyFormat = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }

    // 组操作：⋯ 菜单 → 重命名 / 删除（删除只解除分组，文章保留）
    var menuGroupId by remember { mutableStateOf<Long?>(null) }
    var renameTarget by remember { mutableStateOf<ArticleGroup?>(null) }
    var deleteTarget by remember { mutableStateOf<ArticleGroup?>(null) }
    var createOpen by remember { mutableStateOf(false) }

    // 组列表的就绪由 rememberDataReady 负责（会自行 snapshot）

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
                    text = stringResource(R.string.document_groups_title),
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { createOpen = true }) {
                    Text(stringResource(R.string.document_group_create))
                }
            }

            if (!groupsReady || !articlesReady) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                }
            } else if (data.groups.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = stringResource(R.string.document_groups_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = { navController.navigate(AppRoutes.IMPORT_DOC) }) {
                            Text(stringResource(R.string.document_import_title))
                        }
                        Spacer(Modifier.height(6.dp))
                        TextButton(onClick = { createOpen = true }) {
                            Text(stringResource(R.string.document_group_create))
                        }
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    items(data.groups, key = { it.id }) { group ->
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            shape = SmoothRoundedCornerShape(18.dp),
                            backdrop = false,
                            onClick = { navController.navigate(AppRoutes.articleGroup(group.id)) },
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(androidx.compose.ui.graphics.Color(0xFF000000.toInt() or group.color)),
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = group.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = stringResource(
                                            R.string.document_group_article_count,
                                            data.articleIdsOf(group.id).count { it in existingIds },
                                        ) + if (group.sourcePages > 0)
                                            "  ·  " + stringResource(R.string.document_import_pages, group.sourcePages)
                                        else "",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    val stat = statsByGroup[group.id]
                                    if (stat != null) {
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = stringResource(
                                                R.string.document_group_progress,
                                                stat.started,
                                                data.articleIdsOf(group.id).count { it in existingIds },
                                            ) + "  ·  " + stringResource(R.string.document_group_due, stat.due) +
                                                "  ·  " + (stat.lastStudy?.let {
                                                    stringResource(
                                                        R.string.document_group_last_study,
                                                        lastStudyFormat.format(it),
                                                    )
                                                } ?: stringResource(R.string.document_group_no_study)),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                Box {
                                    IconButton(
                                        onClick = { menuGroupId = group.id },
                                        modifier = Modifier.size(36.dp),
                                    ) {
                                        AppIcon(
                                            kind = AppIconKind.MoreVert,
                                            modifier = Modifier.size(20.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    GlassDropdownMenu(
                                        expanded = menuGroupId == group.id,
                                        onDismissRequest = { menuGroupId = null },
                                    ) {
                                        GlassMenuItem(
                                            onClick = {
                                                menuGroupId = null
                                                renameTarget = group
                                            },
                                            label = { Text(stringResource(R.string.rename_action)) },
                                        )
                                        GlassMenuItem(
                                            onClick = {
                                                menuGroupId = null
                                                deleteTarget = group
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
                    }
                }
            }
        }
    }

    AnimatedOverlayPresence(visible = renameTarget != null) {
        renameTarget?.let { group ->
            ArticleGroupRenameDialog(
                group = group,
                store = store,
                onDismiss = { renameTarget = null },
            )
        }
    }
    AnimatedOverlayPresence(visible = deleteTarget != null) {
        deleteTarget?.let { group ->
            ArticleGroupDeleteDialog(
                group = group,
                store = store,
                onDismiss = { deleteTarget = null },
            )
        }
    }
    AnimatedOverlayPresence(visible = createOpen) {
        if (createOpen) {
            ArticleGroupCreateDialog(
                store = store,
                onDismiss = { createOpen = false },
            )
        }
    }
}

/** 手动新建空分组：不经过文档导入也能先建组，再从列表多选移入。 */
@Composable
internal fun ArticleGroupCreateDialog(
    store: ArticleGroupStore,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    BlancallAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(R.string.document_group_create), fontWeight = FontWeight.SemiBold)
        },
        text = {
            TextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                label = { Text(stringResource(R.string.document_group_name_hint)) },
                shape = SmoothRoundedCornerShape(10.dp),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
                ),
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isEmpty()) return@TextButton
                    scope.launch {
                        val created = withContext(Dispatchers.IO) {
                            store.create(name = trimmed, color = 0xA8C7B8)
                        }
                        if (created != null) {
                            onDismiss()
                        } else {
                            Toast.makeText(
                                context,
                                context.getString(R.string.document_group_rename_failed),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    }
                },
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

/** 组重命名：重名/超长/空名由 Store 拒绝，这里只负责提示。 */
@Composable
internal fun ArticleGroupRenameDialog(
    group: ArticleGroup,
    store: ArticleGroupStore,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember(group.id) { mutableStateOf(group.name) }
    var color by remember(group.id) { mutableStateOf(group.color) }
    BlancallAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(R.string.rename_action), fontWeight = FontWeight.SemiBold)
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                TextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    shape = SmoothRoundedCornerShape(10.dp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
                    ),
                )
                Spacer(Modifier.height(10.dp))
                TagColorPicker(
                    color = color,
                    previewName = name,
                    onColorChange = { color = it },
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val trimmed = name.trim()
                if (trimmed.isEmpty()) return@TextButton
                scope.launch {
                    val ok = withContext(Dispatchers.IO) {
                        val renamed = store.rename(group.id, trimmed)
                        if (renamed) store.setColor(group.id, color)
                        renamed
                    }
                    if (ok) {
                        onDismiss()
                    } else {
                        Toast.makeText(
                            context,
                            context.getString(R.string.document_group_rename_failed),
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                }
            }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

/** 删除组：只删组与归属关系，组内文章保留为「未分组」。 */
@Composable
internal fun ArticleGroupDeleteDialog(
    group: ArticleGroup,
    store: ArticleGroupStore,
    onDismiss: () -> Unit,
    onDeleted: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    BlancallAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(R.string.document_group_delete), fontWeight = FontWeight.SemiBold)
        },
        text = {
            Text(
                stringResource(R.string.document_group_delete_confirm, group.name),
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            TextButton(onClick = {
                scope.launch {
                    val ok = withContext(Dispatchers.IO) { store.delete(group.id) }
                    if (ok) {
                        onDismiss()
                        onDeleted()
                    } else {
                        Toast.makeText(
                            context,
                            context.getString(R.string.save_failed),
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                }
            }) {
                Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}
