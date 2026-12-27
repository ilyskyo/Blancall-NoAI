// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ilyskyo.blancall.R
import com.ilyskyo.blancall.algorithm.SentenceSplitter
import com.ilyskyo.blancall.ui.common.GlassModalBottomSheet
import com.ilyskyo.blancall.ui.theme.SmoothRoundedCornerShape

/**
 * 文章详情页长按段落后的「就地添加问答卡」面板。
 *
 * 段落原句只是填充按钮：点「问」把该句填进问题、点「答」填进答案；
 * 两个输入框始终可以直接改，所以不选原句也能写完全自定义的问答。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun QuickAddQaSheet(
    paragraph: String,
    onDismiss: () -> Unit,
    onSave: (question: String, answer: String) -> Unit,
) {
    var question by remember(paragraph) { mutableStateOf("") }
    var answer by remember(paragraph) { mutableStateOf("") }
    val sentences = remember(paragraph) {
        // 规范切句已折叠软换行（中文直连、英文补空格），这里直接展示即可。
        SentenceSplitter.split(paragraph)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
    }
    // 内容自带 verticalScroll：外层 GlassModalBottomSheet 默认再包一层滚动，
    // 内层会收到无限高约束而崩溃（长按段落闪退根因），故关闭外层滚动。
    GlassModalBottomSheet(onDismissRequest = onDismiss, contentScrollable = false) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = 4.dp, bottom = 24.dp),
        ) {
            Text(
                stringResource(R.string.qa_card_quick_add_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.qa_card_quick_add_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(14.dp))
            QuickField(
                value = question,
                onValueChange = { question = it },
                label = stringResource(R.string.qa_card_question),
                placeholder = stringResource(R.string.qa_card_question_hint),
                minHeight = 72.dp,
            )
            Spacer(Modifier.height(12.dp))
            QuickField(
                value = answer,
                onValueChange = { answer = it },
                label = stringResource(R.string.qa_card_answer),
                placeholder = stringResource(R.string.qa_card_answer_hint),
                minHeight = 110.dp,
            )
            if (sentences.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                Text(
                    stringResource(R.string.qa_card_quick_add_paragraph),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                sentences.forEach { sentence ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            sentence,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { question = sentence }) {
                            Text(stringResource(R.string.qa_card_pick_question))
                        }
                        TextButton(onClick = { answer = sentence }) {
                            Text(stringResource(R.string.qa_card_pick_answer))
                        }
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = { onSave(question.trim(), answer.trim()) },
                    enabled = question.isNotBlank() && answer.isNotBlank(),
                    shape = SmoothRoundedCornerShape(14.dp),
                ) { Text(stringResource(R.string.save)) }
            }
        }
    }
}

@Composable
private fun QuickField(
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
