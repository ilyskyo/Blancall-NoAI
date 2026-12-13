// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.ui.import

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ilyskyo.blancall.R
import com.ilyskyo.blancall.algorithm.CardPreset
import com.ilyskyo.blancall.algorithm.ChapterPlan
import com.ilyskyo.blancall.algorithm.DocumentBlank
import com.ilyskyo.blancall.algorithm.DocumentFileInput
import com.ilyskyo.blancall.algorithm.DocumentFileRole
import com.ilyskyo.blancall.algorithm.DocumentImportOptions
import com.ilyskyo.blancall.algorithm.DocumentImportPlanner
import com.ilyskyo.blancall.algorithm.DocumentParseReport
import com.ilyskyo.blancall.algorithm.DocumentRoleDetector
import com.ilyskyo.blancall.algorithm.ImportWarning
import com.ilyskyo.blancall.algorithm.PracticePackagePlanner
import com.ilyskyo.blancall.algorithm.SentenceSelector
import com.ilyskyo.blancall.algorithm.SentenceSpanIndex
import com.ilyskyo.blancall.data.model.Article
import com.ilyskyo.blancall.data.repository.ArticleGroupStore
import com.ilyskyo.blancall.data.repository.ArticleRepository
import com.ilyskyo.blancall.data.repository.CustomClozeStore
import com.ilyskyo.blancall.data.repository.KnowledgeCardConfigStore
import com.ilyskyo.blancall.util.DocumentPdfExtractor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

/**
 * 文档组导入的状态机：选文件 → 识别角色 → 解析 → 预览 → 写入。
 *
 * 解析与写入都放 IO/Default 线程；UI 只持有报告摘要与章节列表。
 */
class DocumentImportViewModel(application: Application) : AndroidViewModel(application) {

    private companion object {
        /** 完整版 / 挖空版 / 答案版：一次最多三份 */
        const val MAX_FILES = 3
    }

    enum class Phase { PICK, PARSING, PREVIEW, WRITING, DONE, FAILED }

    data class FileSlot(
        val uri: Uri,
        val name: String,
        val role: DocumentFileRole,
        val pageCount: Int,
        val pages: List<String>,
        val confidence: Float = 0f,
    ) {
        // 全文拼接只在首次使用时做一次：UI 每帧读 charCount，
        // 若每次 get 都 join 几 MB 的页文本，会让选文件页持续掉帧。
        val text: String by lazy { pages.joinToString("\n") }
        val charCount: Int get() = text.length
    }

    data class UiState(
        val phase: Phase = Phase.PICK,
        val slots: List<FileSlot> = emptyList(),
        val report: DocumentParseReport? = null,
        val selectedChapters: Set<Int> = emptySet(),
        val preset: CardPreset = CardPreset.STANDARD,
        val progress: Float = 0f,
        val progressText: String = "",
        val error: String? = null,
        val groupId: Long = 0L,
        val options: DocumentImportOptions = DocumentImportOptions(),
        /** 几何模式要求逐章核对；核对过的章节下标 */
        val reviewedChapters: Set<Int> = emptySet(),
        /** 本次报告是否来自「挖空版+答案版」几何识别 */
        val requireReview: Boolean = false,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private val app = application
    private val articleRepository =
        ArticleRepository.getInstance(application.filesDir.resolve("articles.json").absolutePath)
    private val groupStore = ArticleGroupStore.getInstance(application.filesDir)
    private val clozeStore = CustomClozeStore.getInstance(application.filesDir)
    private val configStore = KnowledgeCardConfigStore.getInstance(application.filesDir)

    /** 选择文件后抽取页文本并自动识别角色。 */
    fun addFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val room = MAX_FILES - _state.value.slots.size
        if (room <= 0) return
        viewModelScope.launch {
            _state.value = _state.value.copy(
                phase = Phase.PARSING,
                error = null,
                progressText = app.getString(R.string.document_import_reading),
            )
            val added = withContext(Dispatchers.IO) {
                uris.take(room).mapNotNull { uri ->
                    runCatching {
                        val doc = DocumentPdfExtractor.extract(app, uri)
                        FileSlot(
                            uri = uri,
                            name = doc.fileName,
                            role = DocumentFileRole.UNKNOWN,
                            pageCount = doc.pageCount,
                            pages = doc.pages,
                        )
                    }.getOrNull()
                }
            }
            if (added.isEmpty()) {
                _state.value = _state.value.copy(
                    phase = Phase.PICK,
                    error = app.getString(R.string.document_import_error_read),
                )
                return@launch
            }
            // 并发添加时仍以 3 个文件为上限，并避免同一 URI 出现两次
            val slots = (_state.value.slots + added)
                .distinctBy { it.uri }
                .take(MAX_FILES)
            val withRoles = assignRoles(slots)
            _state.value = _state.value.copy(
                phase = Phase.PICK,
                slots = withRoles,
                progressText = "",
            )
        }
    }

    private fun assignRoles(slots: List<FileSlot>): List<FileSlot> {
        val inputs = slots.mapIndexed { index, slot ->
            DocumentFileInput(index, slot.name, slot.pageCount, slot.pages)
        }
        val guesses = DocumentRoleDetector.detect(inputs)
        val used = HashSet<DocumentFileRole>()
        return slots.mapIndexed { index, slot ->
            val guess = guesses[index]
            val role = if (guess != null && used.add(guess.role)) guess.role else DocumentFileRole.UNKNOWN
            slot.copy(role = role, confidence = guess?.confidence ?: 0f)
        }
    }

    fun setRole(index: Int, role: DocumentFileRole) {
        // 解析/写入期间文件集合已被快照：此时改角色会让 UI 与进行中的任务不一致
        if (_state.value.phase == Phase.PARSING || _state.value.phase == Phase.WRITING) return
        val slots = _state.value.slots.toMutableList()
        val current = slots.getOrNull(index) ?: return
        slots[index] = current.copy(role = role)
        // 同一角色只保留一个：把其它同角色槽位降级为 UNKNOWN
        if (role != DocumentFileRole.UNKNOWN) {
            for (i in slots.indices) {
                if (i != index && slots[i].role == role) {
                    slots[i] = slots[i].copy(role = DocumentFileRole.UNKNOWN)
                }
            }
        }
        _state.value = _state.value.copy(slots = slots)
    }

    fun removeFile(index: Int) {
        if (_state.value.phase == Phase.PARSING || _state.value.phase == Phase.WRITING) return
        val slots = _state.value.slots.toMutableList()
        if (index !in slots.indices) return
        slots.removeAt(index)
        _state.value = _state.value.copy(slots = slots, report = null, selectedChapters = emptySet())
    }

    fun setPreset(preset: CardPreset) {
        _state.value = _state.value.copy(preset = preset)
    }

    fun toggleChapter(index: Int) {
        val selected = _state.value.selectedChapters.toMutableSet()
        if (!selected.add(index)) selected.remove(index)
        _state.value = _state.value.copy(selectedChapters = selected)
    }

    fun selectAllChapters() {
        val report = _state.value.report ?: return
        _state.value = _state.value.copy(selectedChapters = report.chapters.indices.toSet())
    }

    fun updateOptions(transform: (DocumentImportOptions) -> DocumentImportOptions) {
        _state.value = _state.value.copy(options = transform(_state.value.options))
    }

    /** 修改某个空的答案；区间不变，只改展示/生成的答案文本。 */
    fun updateBlankAnswer(chapterIndex: Int, blankIndex: Int, answer: String) {
        mutateChapter(chapterIndex) { chapter, blanks ->
            val target = blanks.getOrNull(blankIndex) ?: return@mutateChapter blanks
            blanks[blankIndex] = target.copy(answer = answer)
            blanks
        }
    }

    /** 删除一个误识别的空。 */
    fun deleteBlank(chapterIndex: Int, blankIndex: Int) {
        mutateChapter(chapterIndex) { _, blanks ->
            if (blankIndex !in blanks.indices) return@mutateChapter blanks
            blanks.toMutableList().also { it.removeAt(blankIndex) }
        }
    }

    /**
     * 合并当前空与下一个空（仅当两者之间没有正文或只有空白）。
     * 合并后的答案取原文切片，绝不拼接两条答案造字。
     */
    fun mergeBlankWithNext(chapterIndex: Int, blankIndex: Int) {
        mutateChapter(chapterIndex) { chapter, blanks ->
            val current = blanks.getOrNull(blankIndex) ?: return@mutateChapter blanks
            val next = blanks.getOrNull(blankIndex + 1) ?: return@mutateChapter blanks
            if (next.start < current.end) return@mutateChapter blanks
            val gap = chapter.content.substring(current.end, next.start)
            if (gap.isNotBlank()) return@mutateChapter blanks
            val merged = current.copy(
                end = next.end,
                answer = chapter.content.substring(current.start, next.end).trim(),
                confidence = minOf(current.confidence, next.confidence),
            )
            blanks.toMutableList().also {
                it[blankIndex] = merged
                it.removeAt(blankIndex + 1)
            }
        }
    }

    fun setChapterReviewed(chapterIndex: Int, reviewed: Boolean) {
        val state = _state.value
        val next = state.reviewedChapters.toMutableSet()
        if (reviewed) next += chapterIndex else next -= chapterIndex
        _state.value = state.copy(reviewedChapters = next)
    }

    private fun mutateChapter(
        chapterIndex: Int,
        block: (ChapterPlan, MutableList<DocumentBlank>) -> MutableList<DocumentBlank>,
    ) {
        val state = _state.value
        val report = state.report ?: return
        val chapter = report.chapters.getOrNull(chapterIndex) ?: return
        val updated = block(chapter, chapter.blanks.toMutableList())
        val chapters = report.chapters.toMutableList()
        chapters[chapterIndex] = chapter.copy(
            blanks = updated,
            qaDrafts = emptyList(),
            sentenceDrafts = emptyList(),
        )
        _state.value = state.copy(
            report = report.copy(
                chapters = chapters,
                totalBlanks = chapters.sumOf { it.blanks.size },
            ),
            reviewedChapters = state.reviewedChapters - chapterIndex,
        )
    }

    /** 预览页「导出报告」：结构化 JSON，便于排查匹配率与未匹配答案。 */
    fun buildReportJson(): String? {
        val report = _state.value.report ?: return null
        return runCatching {
            JSONObject()
                .put("version", 1)
                .put("sourceName", report.sourceName)
                .put("groupName", report.groupName)
                .put("pageCount", report.pageCount)
                .put("expectedAnswers", report.expectedAnswers)
                .put("matchedAnswers", report.matchedAnswers)
                .put("totalBlanks", report.totalBlanks)
                .put("matchRate", report.matchRate)
                .put("warnings", JSONArray().apply {
                    report.warnings.forEach { put(it.javaClass.simpleName) }
                })
                .put("pageMatches", JSONArray().apply {
                    report.pageMatches.forEach { m ->
                        put(
                            JSONObject()
                                .put("page", m.pageIndex + 1)
                                .put("expected", m.expected)
                                .put("matched", m.matched)
                        )
                    }
                })
                .put("unmatchedAnswers", JSONArray().apply {
                    report.unmatchedAnswers.forEach { u ->
                        put(JSONObject().put("page", u.pageIndex + 1).put("answer", u.answer))
                    }
                })
                .put("chapters", JSONArray().apply {
                    report.chapters.forEach { ch ->
                        put(
                            JSONObject()
                                .put("title", ch.title)
                                .put("startPage", ch.startPage + 1)
                                .put("endPage", ch.endPage + 1)
                                .put("chars", ch.charCount)
                                .put("blanks", ch.blanks.size)
                                .put("expectedAnswers", ch.expectedAnswers)
                                .put("matchedAnswers", ch.matchedAnswers)
                        )
                    }
                })
                .toString(2)
        }.getOrNull()
    }

    fun parse() {
        val slots = _state.value.slots
        val full = slots.firstOrNull { it.role == DocumentFileRole.FULL }
        val blank = slots.firstOrNull { it.role == DocumentFileRole.BLANK }
        val answer = slots.firstOrNull { it.role == DocumentFileRole.ANSWER }
        if (full == null && blank == null) {
            _state.value = _state.value.copy(error = app.getString(R.string.document_import_error_no_role))
            return
        }
        viewModelScope.launch {
            _state.value = _state.value.copy(
                phase = Phase.PARSING,
                error = null,
                progress = 0f,
                progressText = app.getString(R.string.document_import_parsing),
            )
            val preset = _state.value.preset
            val groupName = (full ?: blank ?: answer)?.name
                ?.substringBeforeLast('.')?.ifBlank { app.getString(R.string.document_import_default_group) }
                ?: app.getString(R.string.document_import_default_group)
            // 解析是纯算法但会处理整本文档：任何意外都不能让 viewModelScope
            // 抛到默认异常处理器（那会直接闪退），失败要回到可选文件的状态。
            val parsed = withContext(Dispatchers.Default) {
                runCatching {
                    DocumentImportPlanner.build(
                        DocumentImportPlanner.Input(
                            // 用引用定位：两份内容完全相同的 PDF 用 equals 会定位到同一个下标
                            full = full?.toInput(slots.indexOfFirst { it === full }),
                            blank = blank?.toInput(slots.indexOfFirst { it === blank }),
                            answer = answer?.toInput(slots.indexOfFirst { it === answer }),
                            roles = slots.mapIndexed { i, s -> i to s.role }.toMap(),
                            groupName = groupName,
                            preset = preset,
                        )
                    )
                }
            }
            parsed.onSuccess { report ->
                _state.value = _state.value.copy(
                    phase = Phase.PREVIEW,
                    report = report,
                    selectedChapters = report.chapters.indices.toSet(),
                    progress = 1f,
                    progressText = "",
                    reviewedChapters = emptySet(),
                    requireReview = report.warnings.any { it is ImportWarning.GeometryMode },
                )
            }.onFailure { t ->
                if (t is CancellationException) throw t
                _state.value = _state.value.copy(
                    phase = Phase.PICK,
                    error = t.message ?: app.getString(R.string.document_import_error_parse),
                    progress = 0f,
                    progressText = "",
                )
            }
        }
    }

    private fun FileSlot.toInput(index: Int): DocumentFileInput =
        DocumentFileInput(index, name, pageCount, pages)

    fun write() {
        val state = _state.value
        val report = state.report ?: return
        val chapters = report.chapters.filterIndexed { i, _ -> i in state.selectedChapters }
        if (chapters.isEmpty()) {
            _state.value = state.copy(error = app.getString(R.string.document_import_error_no_chapter))
            return
        }
        if (state.requireReview &&
            state.selectedChapters.any { it !in state.reviewedChapters }
        ) {
            _state.value = state.copy(error = app.getString(R.string.document_import_error_review))
            return
        }
        // 预设在进入写入前快照：写入期间用户仍可能点预设 chip，
        // 边写边变会让同一组文章用两套预设生成卡片。
        val preset = state.preset
        val options = state.options
        viewModelScope.launch {
            _state.value = _state.value.copy(
                phase = Phase.WRITING,
                error = null,
                progress = 0f,
                progressText = app.getString(R.string.document_import_creating_group),
            )
            val result = withContext(Dispatchers.IO) {
                try {
                    Result.success(writePackage(report, chapters, preset, options))
                } catch (e: CancellationException) {
                    // 页面被关闭：writePackage 已在 NonCancellable 里回滚，这里继续向上传播
                    throw e
                } catch (t: Throwable) {
                    Result.failure(t)
                }
            }
            result.onSuccess { groupId ->
                _state.value = _state.value.copy(
                    phase = Phase.DONE,
                    progress = 1f,
                    progressText = "",
                    groupId = groupId,
                )
            }.onFailure { t ->
                _state.value = _state.value.copy(
                    phase = Phase.PREVIEW,
                    error = t.message ?: app.getString(R.string.document_import_error_write),
                    progress = 0f,
                    progressText = "",
                )
            }
        }
    }

    private suspend fun writePackage(
        report: DocumentParseReport,
        selectedChapters: List<ChapterPlan>,
        preset: CardPreset,
        options: DocumentImportOptions,
    ): Long {
        val chapters = if (options.splitChapters) {
            selectedChapters
        } else {
            listOf(mergeChapters(selectedChapters, report.groupName))
        }
        val groupName = uniqueGroupName(report.groupName)
        val group = if (options.createGroup) {
            groupStore.create(
                name = groupName,
                color = 0xA8C7B8,
                sourceName = report.sourceName,
                sourcePages = report.pageCount,
                parserVersion = 1,
                expectedAnswers = report.expectedAnswers,
                matchedAnswers = report.matchedAnswers,
                blankCount = report.totalBlanks,
                answerPages = report.pageMatches.associate { (it.pageIndex + 1) to it.expected },
            ) ?: throw IllegalStateException(app.getString(R.string.document_import_error_group))
        } else {
            null
        }

        // 任何一步失败（包括页面被关闭导致的取消）都要把已建的文章与组回滚，
        // 否则用户重试时会得到一份重复的文章组，且难以分辨哪次是半成品。
        var createdIds: List<Long> = emptyList()
        try {
            val articles = chapters.map { chapter ->
                Article(
                    title = chapter.title.ifBlank { app.getString(R.string.document_import_default_group) },
                    content = chapter.content,
                    autoIndent = false,
                    author = "",
                )
            }
            createdIds = articleRepository.insertAll(articles)
            if (createdIds.size != chapters.size) {
                throw IllegalStateException(app.getString(R.string.document_import_error_incomplete))
            }
            if (group != null) groupStore.setArticleGroups(createdIds, group.id)

            chapters.forEachIndexed { index, chapter ->
                val articleId = createdIds[index]
                val planned = PracticePackagePlanner.plan(chapter.content, chapter.blanks, preset)
                val chapterForCards = chapter.copy(
                    qaDrafts = planned.qaDrafts.ifEmpty { chapter.qaDrafts },
                    sentenceDrafts = planned.sentenceDrafts.ifEmpty { chapter.sentenceDrafts },
                )
                if (options.writeCloze) {
                    val spans = SentenceSpanIndex.build(chapter.content)
                    val specs = chapter.blanks.mapNotNull { blank ->
                        SentenceSpanIndex.toSentenceBlank(
                            chapter.content, spans, blank.start, blank.end, blank.answer
                        )
                    }.map {
                        CustomClozeStore.BlankSpec(it.sentenceIndex, it.startInSentence, it.endInSentence)
                    }.distinct()
                    if (specs.isNotEmpty()) {
                        clozeStore.saveConfig(
                            articleId,
                            CustomClozeStore.CustomConfig(
                                id = 0L,
                                name = app.getString(R.string.document_import_cloze_name),
                                createdAt = 0L,
                                blanks = specs,
                                mode = "WORD",
                                levels = emptyList(),
                                contentHash = md5(chapter.content),
                            ),
                        )
                    }
                }

                val entries = buildConfigEntries(
                    articleId,
                    chapterForCards,
                    includeSentence = options.writeSentenceCards,
                    includeQa = options.writeQaCards,
                )
                if (entries.isNotEmpty()) {
                    val saved = configStore.saveConfig(
                        articleId,
                        KnowledgeCardConfigStore.Config(
                            id = 0L,
                            name = app.getString(R.string.document_import_config_name),
                            createdAt = 0L,
                            entries = entries,
                        ),
                    )
                    val created = saved?.configs?.maxByOrNull { it.id }
                    if (created != null) configStore.setSelected(articleId, created.id)
                }
                _state.value = _state.value.copy(
                    progress = (index + 1).toFloat() / chapters.size,
                    progressText = app.getString(
                        R.string.document_import_writing_progress,
                        index + 1,
                        chapters.size,
                        chapter.title,
                    ),
                )
            }
            return group?.id ?: 0L
        } catch (t: Throwable) {
            withContext(NonCancellable) {
                runCatching {
                    if (createdIds.isNotEmpty()) {
                        // 章节循环里可能已写入部分挖空/卡片配置：一并清掉，别留孤儿配置
                        createdIds.forEach { id ->
                            runCatching { clozeStore.removeArticle(id) }
                            runCatching { configStore.removeArticle(id) }
                        }
                        articleRepository.deleteAll(createdIds.toSet())
                    }
                }
                if (group != null) runCatching { groupStore.delete(group.id) }
            }
            throw t
        }
    }

    /** 不拆章：把选中的章节拼成一篇，空位偏移同步平移。 */
    private fun mergeChapters(chapters: List<ChapterPlan>, groupName: String): ChapterPlan {
        val content = StringBuilder()
        val blanks = mutableListOf<DocumentBlank>()
        chapters.forEach { chapter ->
            if (content.isNotEmpty()) content.append('\n')
            val offset = content.length
            chapter.blanks.forEach { blank ->
                blanks += blank.copy(start = blank.start + offset, end = blank.end + offset)
            }
            content.append(chapter.content)
        }
        return ChapterPlan(
            title = groupName,
            startPage = chapters.firstOrNull()?.startPage ?: 0,
            endPage = chapters.lastOrNull()?.endPage ?: 0,
            content = content.toString(),
            blanks = blanks.sortedBy { it.start },
        )
    }

    private fun buildConfigEntries(
        articleId: Long,
        chapter: ChapterPlan,
        includeSentence: Boolean,
        includeQa: Boolean,
    ): List<KnowledgeCardConfigStore.Entry> {
        val used = HashSet<String>()
        val out = mutableListOf<KnowledgeCardConfigStore.Entry>()
        if (includeSentence) {
            chapter.sentenceDrafts.forEach { draft ->
                val key = SentenceSelector.sentenceKey(articleId, draft.sentence)
                if (used.add(key)) {
                    out += KnowledgeCardConfigStore.Entry(
                        type = KnowledgeCardConfigStore.EntryType.BUILTIN,
                        key = key,
                        question = draft.question,
                        answer = draft.sentence,
                    )
                }
            }
        }
        if (includeQa) {
            chapter.qaDrafts.forEach { draft ->
                val key = KnowledgeCardConfigStore.newCustomKey(articleId, used)
                used += key
                out += KnowledgeCardConfigStore.Entry(
                    type = KnowledgeCardConfigStore.EntryType.CUSTOM,
                    key = key,
                    question = draft.question,
                    answer = draft.answer,
                )
            }
        }
        return out
    }

    private fun uniqueGroupName(base: String): String {
        // 组名上限与 ArticleGroupStore.MAX_NAME_LENGTH=80 一致。
        // 基础名先压到 72 字，给「（N）」后缀留足空间；
        // 不能先截 80 再拼后缀，否则截断会吃掉后缀、循环里得到同一个名字。
        // ArticleGroupStore.create 的重名判断是 ignoreCase：这里也必须按小写比较，
        // 否则「Math」与「math」会被判为可用，最终建组失败。
        val existing = groupStore.snapshot().groups.map { it.name.lowercase() }.toSet()
        val trimmed = base.trim()
            .ifBlank { app.getString(R.string.document_import_default_group) }
            .take(72)
        if (trimmed.lowercase() !in existing) return trimmed
        for (i in 2..9999) {
            val candidate = "$trimmed（$i）"
            if (candidate.lowercase() !in existing) return candidate
        }
        return "$trimmed（${System.currentTimeMillis() % 100000}）".take(80)
    }

    private fun md5(text: String): String {
        val digest = MessageDigest.getInstance("MD5").digest(text.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

}
