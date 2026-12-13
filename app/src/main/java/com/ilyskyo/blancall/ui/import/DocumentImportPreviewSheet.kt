// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.ui.import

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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ilyskyo.blancall.R
import com.ilyskyo.blancall.algorithm.ChapterPlan
import com.ilyskyo.blancall.algorithm.DocumentBlank
import com.ilyskyo.blancall.ui.common.GlassModalBottomSheet
import com.ilyskyo.blancall.ui.theme.SmoothRoundedCornerShape

/**
 * 章节空位预览面板。
 *
 * 逐空展示上下文与答案，可改答案、删除误识别空、合并相邻空；
 * 「挖空版+答案版」几何识别的章节在写入前必须在这里核对一次。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChapterBlanksSheet(
    chapter: ChapterPlan,
    chapterIndex: Int,
    requireReview: Boolean,
    reviewed: Boolean,
    onDismiss: () -> Unit,
    onAnswer: (Int, String) -> Unit,
    onDelete: (Int) -> Unit,
    onMerge: (Int) -> Unit,
    onReviewed: (Boolean) -> Unit,
) {
    GlassModalBottomSheet(onDismissRequest = onDismiss, contentScrollable = false) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(top = 4.dp, bottom = 20.dp),
        ) {
            Text(
                text = chapter.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.document_import_chapter_blanks, chapter.blanks.size),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (requireReview) {
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = reviewed, onCheckedChange = onReviewed)
                    Text(
                        text = stringResource(R.string.document_import_blank_review),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            if (chapter.blanks.isEmpty()) {
                Text(
                    text = stringResource(R.string.document_import_no_files),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 430.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(chapter.blanks, key = { _, b -> "${chapterIndex}_${b.start}_${b.end}" }) { index, blank ->
                        BlankRow(
                            blank = blank,
                            canMerge = chapter.blanks.getOrNull(index + 1)?.let { next ->
                                next.start >= blank.end &&
                                    chapter.content.substring(blank.end, next.start).isBlank()
                            } == true,
                            onAnswer = { onAnswer(index, it) },
                            onDelete = { onDelete(index) },
                            onMerge = { onMerge(index) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BlankRow(
    blank: DocumentBlank,
    canMerge: Boolean,
    onAnswer: (String) -> Unit,
    onDelete: () -> Unit,
    onMerge: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (blank.confidence < 0.7f) {
                Text(
                    text = stringResource(R.string.document_import_low_confidence),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
                Spacer(Modifier.width(8.dp))
            }
            Spacer(Modifier.weight(1f))
            if (canMerge) {
                TextButton(onClick = onMerge) {
                    Text(stringResource(R.string.document_import_merge_next))
                }
            }
            TextButton(onClick = onDelete) {
                Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
            }
        }
        TextField(
            value = blank.answer,
            onValueChange = onAnswer,
            singleLine = false,
            maxLines = 3,
            modifier = Modifier.fillMaxWidth(),
            shape = SmoothRoundedCornerShape(10.dp),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
            ),
        )
    }
}
