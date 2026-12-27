// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.ui.home

import com.ilyskyo.blancall.ui.navigation.AppRoutes

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.ilyskyo.blancall.R
import com.ilyskyo.blancall.algorithm.SentenceSelector
import com.ilyskyo.blancall.data.model.Article
import com.ilyskyo.blancall.data.repository.ArticleRepository
import com.ilyskyo.blancall.data.repository.FsrsStateStore
import com.ilyskyo.blancall.data.repository.KnowledgeCardConfigStore
import com.ilyskyo.blancall.ui.common.AnimatedOverlayPresence
import com.ilyskyo.blancall.ui.common.AppIcon
import com.ilyskyo.blancall.ui.common.AppIconKind
import com.ilyskyo.blancall.ui.common.BackButton
import com.ilyskyo.blancall.ui.common.BlancallAlertDialog
import com.ilyskyo.blancall.ui.common.BlancallSpinner
import com.ilyskyo.blancall.ui.common.GlassDropdownMenu
import com.ilyskyo.blancall.ui.common.GlassMenuItem
import com.ilyskyo.blancall.ui.common.PressTier
import com.ilyskyo.blancall.ui.common.TopBarTitle
import com.ilyskyo.blancall.ui.common.combinedPress
import com.ilyskyo.blancall.ui.common.pressClick
import com.ilyskyo.blancall.ui.theme.SmoothRoundedCornerShape
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 「句子卡片」按文章的配置管理页。
 *
 * 一篇文章可以有多套配置（配置一、配置二…），每套配置决定这篇文章在句子卡片里练哪些卡。
 * 点配置进入编辑；左侧圆勾 / 菜单「设为当前配置」决定哪套生效；「恢复自动抽卡」清除当前配置。
 */
@Composable
fun KnowledgeCardConfigListScreen(
    navController: NavController,
    articleId: Long,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val store = remember { KnowledgeCardConfigStore.getInstance(context.filesDir) }
    val fsrsStore = remember {
        FsrsStateStore.getInstance(context.filesDir.resolve("fsrs_state.json").absolutePath)
    }

    var article by remember { mutableStateOf<Article?>(null) }
    var state by remember {
        mutableStateOf(KnowledgeCardConfigStore.ArticleState(0L, emptyList()))
    }
    var loading by remember { mutableStateOf(true) }
    var menuForId by remember { mutableStateOf<Long?>(null) }
    var showNewMenu by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<KnowledgeCardConfigStore.Config?>(null) }
    var renameText by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<KnowledgeCardConfigStore.Config?>(null) }

    fun reload() {
        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                val art = runCatching {
                    ArticleRepository(context.filesDir.resolve("articles.json").absolutePath)
                        .getArticleById(articleId)
                }.getOrNull()
                art to store.articleState(articleId)
            }
            article = loaded.first
            state = loaded.second
            loading = false
        }
    }

    LaunchedEffect(articleId) { reload() }

    fun nextDefaultName(): String {
        val used = state.configs.map { it.name }.toSet()
        var n = state.configs.size + 1
        while (true) {
            val name = resources.getString(R.string.knowledge_card_config_default_name, n)
            if (name !in used) return name
            n++
        }
    }

    fun createConfig(withAllSentences: Boolean) {
        val art = article ?: return
        scope.launch {
            val entries = if (withAllSentences) {
                SentenceSelector.candidates(art).map { pick ->
                    KnowledgeCardConfigStore.Entry(
                        type = KnowledgeCardConfigStore.EntryType.BUILTIN,
                        key = pick.key,
                        question = "",
                        answer = pick.text,
                    )
                }
            } else emptyList()
            val name = nextDefaultName()
            val saved = withContext(Dispatchers.IO) {
                store.saveConfig(
                    articleId,
                    KnowledgeCardConfigStore.Config(0L, name, 0L, entries),
                )
            }
            if (saved == null) {
                Toast.makeText(context, resources.getString(R.string.save_failed), Toast.LENGTH_SHORT).show()
                return@launch
            }
            val created = saved.configs.maxByOrNull { it.id } ?: return@launch
            withContext(Dispatchers.IO) { store.setSelected(articleId, created.id) }
            reload()
            navController.navigate(AppRoutes.knowledgeCardConfigEdit(articleId, configId = created.id))
        }
    }

    fun selectConfig(configId: Long) {
        scope.launch {
            withContext(Dispatchers.IO) { store.setSelected(articleId, configId) }
            reload()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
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
                    .padding(top = 12.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BackButton(onClick = { navController.popBackStack() })
                Spacer(Modifier.width(12.dp))
                TopBarTitle(
                    text = stringResource(R.string.knowledge_card_config_title),
                    modifier = Modifier.weight(1f),
                )
                Box {
                    Button(
                        onClick = { showNewMenu = true },
                        shape = SmoothRoundedCornerShape(10.dp),
                    ) {
                        Text(stringResource(R.string.new_short))
                    }
                    GlassDropdownMenu(
                        expanded = showNewMenu,
                        onDismissRequest = { showNewMenu = false },
                    ) {
                        GlassMenuItem(
                            onClick = {
                                showNewMenu = false
                                createConfig(withAllSentences = true)
                            },
                            label = {
                                Text(
                                    stringResource(R.string.knowledge_card_config_new_full),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            },
                        )
                        GlassMenuItem(
                            onClick = {
                                showNewMenu = false
                                createConfig(withAllSentences = false)
                            },
                            label = {
                                Text(
                                    stringResource(R.string.knowledge_card_config_new_blank),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            },
                        )
                    }
                }
            }

            article?.let {
                Text(
                    it.title.ifBlank { stringResource(R.string.untitled_article) },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.knowledge_card_config_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(14.dp))

            when {
                loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    BlancallSpinner(size = 26.dp)
                }
                article == null -> Text(
                    stringResource(R.string.knowledge_card_config_article_missing),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 32.dp),
                ) {
                    if (state.configs.isEmpty()) {
                        item {
                            Column {
                                Spacer(Modifier.height(16.dp))
                                Text(
                                    stringResource(R.string.knowledge_card_config_empty),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(SmoothRoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.06f))
                                        .padding(16.dp),
                                )
                                Spacer(Modifier.height(12.dp))
                                Button(
                                    onClick = { createConfig(withAllSentences = true) },
                                    modifier = Modifier.fillMaxWidth().height(48.dp),
                                    shape = SmoothRoundedCornerShape(14.dp),
                                ) {
                                    Text(stringResource(R.string.knowledge_card_config_new_full))
                                }
                                TextButton(
                                    onClick = { createConfig(withAllSentences = false) },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(stringResource(R.string.knowledge_card_config_new_blank))
                                }
                            }
                        }
                    } else {
                        items(state.configs, key = { it.id }) { cfg ->
                            ConfigRow(
                                config = cfg,
                                selected = cfg.id == state.selectedId,
                                onClick = {
                                    navController.navigate(
                                        AppRoutes.knowledgeCardConfigEdit(
                                            articleId,
                                            configId = cfg.id,
                                        )
                                    )
                                },
                                onSelect = { selectConfig(cfg.id) },
                                onMenu = { menuForId = cfg.id },
                                menuExpanded = menuForId == cfg.id,
                                onDismissMenu = { menuForId = null },
                                onSetCurrent = {
                                    menuForId = null
                                    selectConfig(cfg.id)
                                },
                                onAuto = {
                                    menuForId = null
                                    selectConfig(0L)
                                },
                                onRename = {
                                    menuForId = null
                                    renameTarget = cfg
                                    renameText = cfg.name
                                },
                                onDuplicate = {
                                    menuForId = null
                                    scope.launch {
                                        val newName = resources.getString(
                                            R.string.knowledge_card_config_copy_name,
                                            cfg.name,
                                        )
                                        withContext(Dispatchers.IO) {
                                            store.duplicateConfig(articleId, cfg.id, newName)
                                        }
                                        reload()
                                    }
                                },
                                onDelete = {
                                    menuForId = null
                                    deleteTarget = cfg
                                },
                            )
                        }
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .navigationBarsPadding()
                                    .padding(top = 4.dp),
                            ) {
                                TextButton(
                                    onClick = { selectConfig(0L) },
                                    enabled = state.selectedId != 0L,
                                ) {
                                    Text(stringResource(R.string.knowledge_card_config_auto))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    AnimatedOverlayPresence(visible = renameTarget != null) {
        BlancallAlertDialog(
            onDismissRequest = { renameTarget = null },
            title = {
                Text(
                    stringResource(R.string.knowledge_card_config_rename),
                    fontWeight = FontWeight.SemiBold,
                )
            },
            text = {
                TextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    shape = SmoothRoundedCornerShape(10.dp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val target = renameTarget ?: return@TextButton
                    val newName = renameText.trim()
                    renameTarget = null
                    if (newName.isNotBlank()) {
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                store.renameConfig(articleId, target.id, newName)
                            }
                            reload()
                        }
                    }
                }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    AnimatedOverlayPresence(target = deleteTarget) { target ->
        BlancallAlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = {
                Text(
                    stringResource(R.string.knowledge_card_config_delete),
                    fontWeight = FontWeight.SemiBold,
                )
            },
            text = {
                Text(
                    stringResource(R.string.knowledge_card_config_delete_confirm, target.name),
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    deleteTarget = null
                    scope.launch {
                        val result = withContext(Dispatchers.IO) {
                            store.deleteConfig(articleId, target.id)
                        }
                        if (result != null && result.removedCustomKeys.isNotEmpty()) {
                            withContext(Dispatchers.IO) {
                                fsrsStore.removeSentenceKeys(result.removedCustomKeys)
                            }
                        }
                        reload()
                    }
                }) {
                    Text(
                        stringResource(R.string.delete),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun ConfigRow(
    config: KnowledgeCardConfigStore.Config,
    selected: Boolean,
    onClick: () -> Unit,
    onSelect: () -> Unit,
    onMenu: () -> Unit,
    menuExpanded: Boolean,
    onDismissMenu: () -> Unit,
    onSetCurrent: () -> Unit,
    onAuto: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
) {
    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(SmoothRoundedCornerShape(14.dp))
                .background(
                    if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                )
                .combinedPress(tier = PressTier.Card, onClick = onClick, onLongClick = onMenu)
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .pressClick { onSelect() },
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    AppIcon(
                        kind = AppIconKind.Check,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.primary,
                        contentDescription = stringResource(R.string.knowledge_card_config_current),
                    )
                } else {
                    Box(
                        Modifier
                            .size(18.dp)
                            .border(
                                1.5.dp,
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                                CircleShape,
                            )
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        config.name,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (selected) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            stringResource(R.string.knowledge_card_config_current),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .background(
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                    SmoothRoundedCornerShape(6.dp),
                                )
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    stringResource(R.string.knowledge_card_config_card_count, config.entries.size),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val preview = config.entries.firstOrNull()
                if (preview != null) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        preview.answer,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(onClick = onMenu, modifier = Modifier.size(36.dp)) {
                AppIcon(
                    kind = AppIconKind.MoreVert,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    contentDescription = stringResource(R.string.more),
                )
            }
        }
        GlassDropdownMenu(expanded = menuExpanded, onDismissRequest = onDismissMenu) {
            if (selected) {
                GlassMenuItem(
                    onClick = onAuto,
                    label = {
                        Text(
                            stringResource(R.string.knowledge_card_config_auto),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    },
                )
            } else {
                GlassMenuItem(
                    onClick = onSetCurrent,
                    label = {
                        Text(
                            stringResource(R.string.knowledge_card_config_set_current),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    },
                )
            }
            GlassMenuItem(
                onClick = onRename,
                label = {
                    Text(
                        stringResource(R.string.knowledge_card_config_rename),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                },
            )
            GlassMenuItem(
                onClick = onDuplicate,
                label = {
                    Text(
                        stringResource(R.string.knowledge_card_config_duplicate),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                },
            )
            GlassMenuItem(
                onClick = onDelete,
                label = {
                    Text(
                        stringResource(R.string.delete),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                },
            )
        }
    }
}
