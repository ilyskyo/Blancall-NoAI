// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.ui.practice

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ilyskyo.blancall.R
import com.ilyskyo.blancall.data.repository.KnowledgeCardConfigStore
import com.ilyskyo.blancall.ui.common.BlancallAlertDialog
import com.ilyskyo.blancall.ui.common.GlassModalBottomSheet
import com.ilyskyo.blancall.ui.theme.SmoothRoundedCornerShape
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 通用问答卡管理面板（articleId=0 的配置）。
 *
 * 通用卡不属于任何文章，可在任意文章的问答默写里手动勾选；
 * 存储仍是 [KnowledgeCardConfigStore] 的 CUSTOM 条目，和文章卡共用同一套 FSRS 键空间。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun QaCardLibrarySheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { KnowledgeCardConfigStore.getInstance(context.filesDir) }
    var configId by remember { mutableStateOf(0L) }
    var entries by remember { mutableStateOf<List<KnowledgeCardConfigStore.Entry>>(emptyList()) }
    var editing by remember { mutableStateOf<KnowledgeCardConfigStore.Entry?>(null) }
    var showEditor by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            val config = store.selectedConfig(0L)
            if (config != null) {
                configId = config.id
                entries = config.entries.filter {
                    it.type == KnowledgeCardConfigStore.EntryType.CUSTOM
                }
            } else {
                val saved = store.saveConfig(
                    0L,
                    KnowledgeCardConfigStore.Config(
                        id = 0L,
                        name = context.getString(R.string.qa_general_config_name),
                        createdAt = 0L,
                        entries = emptyList(),
                    ),
                )
                val created = saved?.configs?.maxByOrNull { it.id }
                if (created != null) {
                    configId = created.id
                    store.setSelected(0L, created.id)
                }
            }
        }
    }

    fun persist(next: List<KnowledgeCardConfigStore.Entry>) {
        entries = next
        scope.launch {
            withContext(Dispatchers.IO) {
                store.saveConfig(
                    0L,
                    KnowledgeCardConfigStore.Config(
                        id = configId,
                        name = context.getString(R.string.qa_general_config_name),
                        createdAt = 0L,
                        entries = next,
                    ),
                )
                if (configId > 0L) store.setSelected(0L, configId)
            }
        }
    }

    GlassModalBottomSheet(onDismissRequest = onDismiss, contentScrollable = false) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(top = 4.dp, bottom = 20.dp),
        ) {
            Text(
                text = stringResource(R.string.qa_pick_general),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.qa_general_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            if (entries.isEmpty()) {
                Text(
                    text = stringResource(R.string.qa_card_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    items(entries, key = { it.key }) { entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = entry.question,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = entry.answer,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(Modifier.width(6.dp))
                            TextButton(onClick = {
                                editing = entry
                                showEditor = true
                            }) {
                                Text(stringResource(R.string.qa_card_edit))
                            }
                            TextButton(onClick = {
                                persist(entries.filterNot { it.key == entry.key })
                            }) {
                                Text(
                                    stringResource(R.string.delete),
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = {
                    editing = null
                    showEditor = true
                },
                modifier = Modifier.fillMaxWidth(),
                shape = SmoothRoundedCornerShape(12.dp),
            ) {
                Text(stringResource(R.string.qa_card_add))
            }
        }
    }

    if (showEditor) {
        QaCardEditorDialog(
            entry = editing,
            onDismiss = { showEditor = false },
            onSave = { question, answer ->
                val old = editing
                val used = entries.mapTo(HashSet()) { it.key }
                val next = if (old == null) {
                    entries + KnowledgeCardConfigStore.Entry(
                        type = KnowledgeCardConfigStore.EntryType.CUSTOM,
                        key = KnowledgeCardConfigStore.newCustomKey(0L, used),
                        question = question,
                        answer = answer,
                    )
                } else {
                    entries.map {
                        if (it.key == old.key) it.copy(question = question, answer = answer) else it
                    }
                }
                persist(next)
                showEditor = false
            },
        )
    }
}

@Composable
private fun QaCardEditorDialog(
    entry: KnowledgeCardConfigStore.Entry?,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
) {
    var question by remember(entry?.key) { mutableStateOf(entry?.question.orEmpty()) }
    var answer by remember(entry?.key) { mutableStateOf(entry?.answer.orEmpty()) }
    BlancallAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(if (entry == null) R.string.qa_card_add else R.string.qa_card_edit),
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TextField(
                    value = question,
                    onValueChange = { question = it },
                    label = { Text(stringResource(R.string.qa_card_question)) },
                    placeholder = { Text(stringResource(R.string.qa_card_question_hint)) },
                    minLines = 2,
                    shape = SmoothRoundedCornerShape(10.dp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
                    ),
                )
                TextField(
                    value = answer,
                    onValueChange = { answer = it },
                    label = { Text(stringResource(R.string.qa_card_answer)) },
                    placeholder = { Text(stringResource(R.string.qa_card_answer_hint)) },
                    minLines = 3,
                    shape = SmoothRoundedCornerShape(10.dp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
                    ),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(question.trim(), answer.trim()) },
                enabled = question.isNotBlank() && answer.isNotBlank(),
            ) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}
