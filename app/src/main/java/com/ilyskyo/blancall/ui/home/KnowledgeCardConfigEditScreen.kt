// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.ui.home

import android.widget.Toast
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.ilyskyo.blancall.R
import com.ilyskyo.blancall.algorithm.SentenceSelector
import com.ilyskyo.blancall.algorithm.SentenceSplitter
import com.ilyskyo.blancall.data.model.Article
import com.ilyskyo.blancall.data.repository.ArticleRepository
import com.ilyskyo.blancall.data.repository.FsrsStateStore
import com.ilyskyo.blancall.data.repository.KnowledgeCardConfigStore
import com.ilyskyo.blancall.data.repository.KnowledgeCardConfigStore.Entry
import com.ilyskyo.blancall.data.repository.KnowledgeCardConfigStore.EntryType
import com.ilyskyo.blancall.ui.common.AnimatedOverlayPresence
import com.ilyskyo.blancall.ui.common.AppIcon
import com.ilyskyo.blancall.ui.common.AppIconKind
import com.ilyskyo.blancall.ui.common.BackButton
import com.ilyskyo.blancall.ui.common.BlancallSpinner
import com.ilyskyo.blancall.ui.common.DeleteConfirmDialog
import com.ilyskyo.blancall.ui.common.GlassCard
import com.ilyskyo.blancall.ui.common.GlassModalBottomSheet
import com.ilyskyo.blancall.ui.common.PressTier
import com.ilyskyo.blancall.ui.common.TopBarTitle
import com.ilyskyo.blancall.ui.common.pressClick
import com.ilyskyo.blancall.ui.theme.SmoothRoundedCornerShape
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 单篇文章的句子卡配置编辑页：原句卡与自定义问答卡混排。
 * 所有修改只写 [KnowledgeCardConfigStore]，不改文章原文；原句卡沿用句子态键，学习进度不丢。
 */
@Composable
fun KnowledgeCardConfigEditScreen(
    navController: NavController,
    articleId: Long,
    configId: Long,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val store = remember { KnowledgeCardConfigStore.getInstance(context.filesDir) }
    val fsrsStore = remember {
        FsrsStateStore.getInstance(context.filesDir.resolve("fsrs_state.json").absolutePath)
    }

    var article by remember { mutableStateOf<Article?>(null) }
    var config by remember { mutableStateOf<KnowledgeCardConfigStore.Config?>(null) }
    var loading by remember { mutableStateOf(true) }
    // 当前文章所有配置已占用的卡片键：新增自定义卡时避重。
    // 只看当前配置会让同一文章的多套配置生成相同 key，进而共享 FSRS 状态。
    var allUsedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showPicker by remember { mutableStateOf(false) }
    var editorEntry by remember { mutableStateOf<Entry?>(null) }
    var editorIndex by remember { mutableStateOf<Int?>(null) }
    var deleteConfirmKey by remember { mutableStateOf<String?>(null) }
    fun reload() {
        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                val art = runCatching {
                    ArticleRepository(context.filesDir.resolve("articles.json").absolutePath)
                        .getArticleById(articleId)
                }.getOrNull()
                val state = store.articleState(articleId)
                Triple(
                    art,
                    state.configs.firstOrNull { it.id == configId },
                    state.configs.flatMapTo(HashSet()) { cfg -> cfg.entries.map { e -> e.key } },
                )
            }
            article = loaded.first
            config = loaded.second
            allUsedKeys = loaded.third
            loading = false
        }
    }

    LaunchedEffect(articleId, configId) { reload() }

    fun persist(next: List<Entry>, onDone: (() -> Unit)? = null) {
        val cfg = config ?: return
        scope.launch {
            val saved = withContext(Dispatchers.IO) {
                store.saveConfig(articleId, cfg.copy(entries = next))
            }
            if (saved == null) {
                Toast.makeText(context, resources.getString(R.string.save_failed), Toast.LENGTH_SHORT).show()
                return@launch
            }
            config = saved.configs.firstOrNull { it.id == cfg.id } ?: cfg.copy(entries = next)
            allUsedKeys = allUsedKeys + next.map { it.key }
            onDone?.invoke()
        }
    }

    fun deleteEntry(index: Int) {
        val entry = config?.entries?.getOrNull(index) ?: return
        val next = config!!.entries.filterIndexed { i, _ -> i != index }
        persist(next) {
            if (entry.type == EntryType.CUSTOM) {
                scope.launch(Dispatchers.IO) {
                    fsrsStore.removeSentenceKeys(listOf(entry.key))
                }
            }
        }
    }

    /**
     * 删除前的分流：只有真正练过（存在 FSRS 状态）的问答卡才弹「学习进度也会清除」确认，
     * 未学习的卡直接删，少一次无意义打断；同时让编辑弹窗里的删除也走这条确认路径。
     */
    fun requestDeleteEntry(entry: Entry) {
        if (entry.type != EntryType.CUSTOM) {
            val index = config?.entries?.indexOfFirst { it.key == entry.key } ?: -1
            if (index >= 0) deleteEntry(index)
            return
        }
        scope.launch {
            val hasProgress = withContext(Dispatchers.IO) {
                fsrsStore.awaitLoaded()
                fsrsStore.getSentence(entry.key) != null
            }
            if (hasProgress) {
                deleteConfirmKey = entry.key
            } else {
                val index = config?.entries?.indexOfFirst { it.key == entry.key } ?: -1
                if (index >= 0) deleteEntry(index)
            }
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
                    .padding(top = 12.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BackButton(onClick = { navController.popBackStack() })
                Spacer(Modifier.width(12.dp))
                TopBarTitle(
                    text = config?.name ?: stringResource(R.string.knowledge_card_config_edit_title),
                    modifier = Modifier.weight(1f),
                )

                IconButton(onClick = { showPicker = true }, modifier = Modifier.size(40.dp)) {
                    AppIcon(
                        kind = AppIconKind.Add,
                        modifier = Modifier.size(22.dp),
                        tint = MaterialTheme.colorScheme.onSurface,
                        contentDescription = stringResource(R.string.knowledge_card_config_add_from_article),
                    )
                }
            }
            article?.let {
                Text(
                    it.title.ifBlank { stringResource(R.string.untitled_article) },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(
                stringResource(R.string.knowledge_card_config_editor_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))

            when {
                loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    BlancallSpinner(size = 26.dp)
                }
                config == null -> Text(
                    stringResource(R.string.knowledge_card_config_missing),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
                else -> {
                    val entries = config!!.entries
                    if (entries.isEmpty()) {
                        Text(
                            stringResource(R.string.knowledge_card_config_empty_deck),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 24.dp),
                        )
                    }
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 16.dp),
                    ) {
                        itemsIndexed(entries, key = { _, e -> e.key }) { index, entry ->
                            EntryRow(
                                entry = entry,
                                onClick = {
                                    editorEntry = entry
                                    editorIndex = index
                                },
                                onDelete = {
                                    requestDeleteEntry(entry)
                                },
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(top = 8.dp, bottom = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = { showPicker = true },
                            modifier = Modifier.weight(1f).height(48.dp),
                            shape = SmoothRoundedCornerShape(14.dp),
                        ) {
                            Text(stringResource(R.string.knowledge_card_config_add_from_article))
                        }
                        Button(
                            onClick = {
                                editorEntry = Entry(
                                    type = EntryType.CUSTOM,
                                    key = KnowledgeCardConfigStore.newCustomKey(
                                        articleId,
                                        allUsedKeys + entries.map { it.key },
                                    ),
                                    question = "",
                                    answer = "",
                                )
                                editorIndex = null
                            },
                            modifier = Modifier.weight(1f).height(48.dp),
                            shape = SmoothRoundedCornerShape(14.dp),
                        ) {
                            Text(stringResource(R.string.knowledge_card_config_add_custom))
                        }
                    }
                }
            }
        }
    }

    AnimatedOverlayPresence(visible = deleteConfirmKey != null) {
        deleteConfirmKey?.let { key ->
            DeleteConfirmDialog(
                title = stringResource(R.string.delete_card),
                message = stringResource(R.string.knowledge_card_config_entry_delete_confirm),
                onConfirm = {
                    deleteConfirmKey = null
                    val index = config?.entries?.indexOfFirst { it.key == key } ?: -1
                    if (index >= 0) deleteEntry(index)
                },
                onDismiss = { deleteConfirmKey = null },
            )
        }
    }

    AnimatedOverlayPresence(visible = showPicker) {
        val candidates = remember(article, config) {
            val art = article ?: return@remember emptyList()
            val existing = config?.entries?.mapTo(HashSet()) { it.key } ?: emptySet()
            SentenceSelector.candidates(art).map { pick ->
                PickCandidate(pick.key, pick.text, pick.key in existing)
            }
        }
        SentencePickerSheet(
            candidates = candidates,
            onDismiss = { showPicker = false },
            onConfirm = { selected ->
                showPicker = false
                config?.let { cfg ->
                    val existingKeys = cfg.entries.mapTo(HashSet()) { it.key }
                    val additions = selected
                        .filterNot { it.key in existingKeys }
                        .map {
                            Entry(
                                type = EntryType.BUILTIN,
                                key = it.key,
                                question = "",
                                answer = it.text,
                            )
                        }
                    if (additions.isNotEmpty()) persist(cfg.entries + additions)
                }
            },
        )
    }

    val currentEditor = editorEntry
    AnimatedOverlayPresence(visible = currentEditor != null) {
        currentEditor?.let { entry ->
            CardEntryEditorSheet(
                entry = entry,
                isNew = editorIndex == null,
                onDismiss = { editorEntry = null },
                onSave = { question, answer ->
                    config?.let { cfg ->
                        val index = editorIndex
                        val next = if (index == null) {
                            cfg.entries + entry.copy(question = question, answer = answer)
                        } else {
                            cfg.entries.mapIndexed { i, e ->
                                if (i == index) e.copy(question = question, answer = answer) else e
                            }
                        }
                        editorEntry = null
                        persist(next)
                    }
                },
                onDelete = editorIndex?.let {
                    {
                        editorEntry = null
                        requestDeleteEntry(entry)
                    }
                },
                onConvertToQa = if (entry.type == EntryType.BUILTIN && editorIndex != null) {
                    convert@{
                        val cfg = config ?: return@convert
                        val used = allUsedKeys + cfg.entries.map { it.key }
                        val newKey = KnowledgeCardConfigStore.newCustomKey(articleId, used)
                        val question = entry.question.ifBlank { entry.answer.take(20) }
                        val next = cfg.entries.filterNot { it.key == entry.key } + Entry(
                            type = EntryType.CUSTOM,
                            key = newKey,
                            question = question,
                            answer = entry.answer,
                        )
                        editorEntry = null
                        persist(next) {
                            // 复制句子卡片的 FSRS 进度到新的问答卡片；旧 key 不删，
                            // 其它配置可能还在使用同一句的句子卡片。
                            scope.launch(Dispatchers.IO) {
                                val old = fsrsStore.getSentence(entry.key)
                                if (old != null) fsrsStore.saveSentence(newKey, old)
                            }
                        }
                    }
                } else null,
            )
        }
    }
}

@Composable
private fun EntryRow(
    entry: Entry,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .pressClick(tier = PressTier.Card, onClick = onClick),
        shape = SmoothRoundedCornerShape(16.dp),
        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.30f),
        // 配置列表逐行项：纯染色，不跑逐卡模糊
        backdrop = false
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 14.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(
                        if (entry.type == EntryType.BUILTIN) R.string.knowledge_card_config_entry_builtin
                        else R.string.knowledge_card_config_entry_custom
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                )
                if (entry.question.isNotBlank()) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        entry.question,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    entry.answer,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(40.dp)) {
                AppIcon(
                    kind = AppIconKind.Close,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    contentDescription = stringResource(R.string.delete),
                )
            }
        }
    }
}

private data class PickCandidate(
    val key: String,
    val text: String,
    val added: Boolean,
)

/**
 * 从文章详情页「就地加问答卡」的落库入口。
 *
 * - 文章还没有当前配置：先按全部合格原句建一套（保证切到配置后不会只剩一张卡），并设为当前；
 * - 问答卡片一律写 CUSTOM，即使答案正好是文章原句也不改写原句卡；
 * - 已有完全相同的问答卡片时只更新问题/答案，不重复新建；
 * - 所有配置的键一起避重，避免两套配置共享同一个 FSRS key。
 */
internal suspend fun addQaCardToArticleConfig(
    store: KnowledgeCardConfigStore,
    article: Article,
    question: String,
    answer: String,
    defaultConfigName: (Int) -> String,
): KnowledgeCardConfigStore.Config? = withContext(Dispatchers.IO) {
    val q = question.trim()
    val a = answer.trim()
    if (q.isEmpty() || a.isEmpty()) return@withContext null
    val state = store.articleState(article.id)
    val config = state.selected ?: run {
        val entries = SentenceSelector.candidates(article).map { pick ->
            Entry(
                type = EntryType.BUILTIN,
                key = pick.key,
                question = "",
                answer = pick.text,
            )
        }
        val saved = store.saveConfig(
            article.id,
            KnowledgeCardConfigStore.Config(0L, defaultConfigName(state.configs.size + 1), 0L, entries),
        ) ?: return@withContext null
        val created = saved.configs.maxByOrNull { it.id } ?: return@withContext null
        store.setSelected(article.id, created.id)
        created
    }
    val existing = config.entries.firstOrNull {
        it.type == EntryType.CUSTOM && it.question == q && it.answer == a
    }
    val next = if (existing != null) {
        config.entries.map {
            if (it.key == existing.key) it.copy(question = q, answer = a) else it
        }
    } else {
        config.entries + Entry(
            type = EntryType.CUSTOM,
            key = KnowledgeCardConfigStore.newCustomKey(article.id, store.usedEntryKeys(article.id)),
            question = q,
            answer = a,
        )
    }
    val saved = store.saveConfig(article.id, config.copy(entries = next)) ?: return@withContext null
    saved.configs.firstOrNull { it.id == config.id }
}

/**
 * 文章详情页长按「句子卡」的落库入口。
 *
 * 段落内按 `treatNewlineAsSentence = false` 切句：段落里的单换行通常是 PDF/粘贴的软换行，
 * 不是句子边界；仍按句末标点切，因此「①…并由细胞 / 和细胞产物构成；」会作为一张完整句子卡。
 * 没有当前配置时与问答卡入口一致：先按全部原句建一套并设为当前，保证卡片立刻能练到。
 *
 * @return 保存后的配置；段落里没有合格句或写盘失败时返回 null。
 */
internal suspend fun addSentenceCardsToArticleConfig(
    store: KnowledgeCardConfigStore,
    article: Article,
    paragraph: String,
    defaultConfigName: (Int) -> String,
): KnowledgeCardConfigStore.Config? = withContext(Dispatchers.IO) {
    val texts = SentenceSplitter.split(paragraph, treatNewlineAsSentence = false)
        .map { it.trim() }
        .filter { SentenceSelector.isEligible(it) }
        .distinct()
    if (texts.isEmpty()) return@withContext null
    val state = store.articleState(article.id)
    val config = state.selected ?: run {
        val entries = SentenceSelector.candidates(article).map { pick ->
            Entry(EntryType.BUILTIN, pick.key, "", pick.text)
        }
        val saved = store.saveConfig(
            article.id,
            KnowledgeCardConfigStore.Config(0L, defaultConfigName(state.configs.size + 1), 0L, entries),
        ) ?: return@withContext null
        val created = saved.configs.maxByOrNull { it.id } ?: return@withContext null
        store.setSelected(article.id, created.id)
        created
    }
    var next = config.entries
    for (text in texts) {
        val key = SentenceSelector.sentenceKey(article.id, text)
        if (next.any { it.key == key }) continue
        next = next + Entry(EntryType.BUILTIN, key, "", text)
    }
    if (next.size == config.entries.size) return@withContext config
    val saved = store.saveConfig(article.id, config.copy(entries = next)) ?: return@withContext null
    saved.configs.firstOrNull { it.id == config.id }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun SentencePickerSheet(
    candidates: List<PickCandidate>,
    onDismiss: () -> Unit,
    onConfirm: (List<PickCandidate>) -> Unit,
) {
    val selected = remember(candidates) {
        androidx.compose.runtime.mutableStateListOf<PickCandidate>()
    }
    GlassModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(top = 4.dp, bottom = 20.dp),
        ) {
            Text(
                stringResource(R.string.knowledge_card_config_pick_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.knowledge_card_config_pick_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            if (candidates.isEmpty()) {
                Text(
                    stringResource(R.string.knowledge_card_config_no_article_sentences),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 440.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    itemsIndexed(candidates, key = { _, c -> c.key }) { _, c ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(SmoothRoundedCornerShape(10.dp))
                                .pressClick(enabled = !c.added) {
                                    if (!selected.remove(c)) selected.add(c)
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = c.added || c in selected,
                                onCheckedChange = null,
                                enabled = !c.added,
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                c.text,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (c.added) {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                } else MaterialTheme.colorScheme.onSurface,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (c.added) {
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    stringResource(R.string.knowledge_card_config_already_added),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = { onConfirm(selected.toList()) },
                enabled = selected.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = SmoothRoundedCornerShape(14.dp),
            ) {
                Text(stringResource(R.string.knowledge_card_config_add_selected, selected.size))
            }
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun CardEntryEditorSheet(
    entry: Entry,
    isNew: Boolean,
    onDismiss: () -> Unit,
    onSave: (question: String, answer: String) -> Unit,
    onDelete: (() -> Unit)?,
    onConvertToQa: (() -> Unit)? = null,
) {
    var question by remember(entry.key) { mutableStateOf(entry.question) }
    var answer by remember(entry.key) { mutableStateOf(entry.answer) }
    val isBuiltin = entry.type == EntryType.BUILTIN
    // 内容自带 verticalScroll：外层 GlassModalBottomSheet 默认再包一层滚动，
    // 内层会收到无限高约束而崩溃（「自己写问答」闪退根因），故关闭外层滚动。
    GlassModalBottomSheet(onDismissRequest = onDismiss, contentScrollable = false) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = 4.dp, bottom = 24.dp),
        ) {
            Text(
                stringResource(
                    when {
                        isNew -> R.string.knowledge_card_config_add_custom
                        isBuiltin -> R.string.knowledge_card_config_edit_builtin
                        else -> R.string.knowledge_card_config_edit_custom
                    }
                ),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(
                    if (isBuiltin) R.string.knowledge_card_config_builtin_hint
                    else R.string.knowledge_card_config_editor_hint
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            ConfigField(
                value = question,
                onValueChange = { question = it },
                label = stringResource(R.string.qa_card_question),
                placeholder = stringResource(R.string.qa_card_question_hint),
                minHeight = 76.dp,
            )
            Spacer(Modifier.height(14.dp))
            ConfigField(
                value = answer,
                onValueChange = { answer = it },
                label = stringResource(R.string.qa_card_answer),
                placeholder = stringResource(R.string.qa_card_answer_hint),
                minHeight = 120.dp,
            )
            Spacer(Modifier.height(18.dp))
            if (isBuiltin && onConvertToQa != null) {
                TextButton(onClick = onConvertToQa) {
                    Text(stringResource(R.string.knowledge_card_config_convert_to_qa))
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text(
                            stringResource(R.string.knowledge_card_config_remove),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = { onSave(question.trim(), answer.trim()) },
                    enabled = answer.isNotBlank() && (isBuiltin || question.isNotBlank()),
                    shape = SmoothRoundedCornerShape(14.dp),
                ) { Text(stringResource(R.string.save)) }
            }
        }
    }
}

@Composable
private fun ConfigField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String,
    minHeight: androidx.compose.ui.unit.Dp,
) {
    Text(
        label,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
    )
    TextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = minHeight),
        placeholder = { Text(placeholder) },
        shape = SmoothRoundedCornerShape(16.dp),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f),
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
    )
}
