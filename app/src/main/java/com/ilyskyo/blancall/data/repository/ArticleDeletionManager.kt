// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.data.repository

import android.app.Application
import android.content.Context
import android.util.Log
import com.ilyskyo.blancall.R
import com.ilyskyo.blancall.data.model.Article
import com.ilyskyo.blancall.ui.theme.AppPrefs
import com.ilyskyo.blancall.util.AtomicFiles
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * 文章删除的「可撤销」入口。
 *
 * 为什么不是删完再快照恢复：一篇文章牵动文章库、练习记录、FSRS、标签、分组、
 * 句子卡、挖空/遮挡配置、阅读位置与手写笔迹，逐项快照既容易漏，也容易在撤回窗口里
 * 覆盖别处的新数据。这里反过来做：
 *
 * 1. 立即把文章从文章库移除（界面马上消失）；
 * 2. 完整级联清理延迟 [CLEANUP_DELAY_MS] 执行，撤销窗口内所有数据原样留在磁盘；
 * 3. 窗口内撤回 → 把文章按原 id 放回文章库，其余数据本来就还在，等于完整恢复；
 * 4. 窗口结束 → 执行原有级联清理。
 *
 * 崩溃兜底：待提交的删除会先写入 `pending_article_deletions.json`。
 * 若进程在窗口内被杀，下次启动 [recoverPending] 会替用户完成清理，
 * 不会把「文章已删、级联数据还在」的孤儿状态带到下一次启动。
 */
object ArticleDeletionManager {

    private const val TAG = "ArticleDeletion"
    private const val UNDO_WINDOW_MS = 5_000L
    private const val CLEANUP_DELAY_MS = 6_000L
    private const val RESTORED_HOLD_MS = 2_400L
    private const val JOURNAL_FILE = "pending_article_deletions.json"

    /** 主线程只需要这两样：给 Toast 的标题（单篇 / 批量）与是否仍是「可撤销」状态。 */
    data class Notice(
        val seq: Long,
        val titles: List<String>,
        val restored: Boolean,
    ) {
        val canUndo: Boolean get() = !restored
    }

    private data class Pending(
        val seq: Long,
        val ids: Set<Long>,
        val articles: List<Article>,
        val titles: List<String>,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pending = ConcurrentHashMap<Long, Pending>()
    private val cleanupJobs = ConcurrentHashMap<Long, Job>()
    private val sequence = AtomicLong(0L)
    private val journalLock = Any()

    private val _notice = MutableStateFlow<Notice?>(null)
    val notice: StateFlow<Notice?> = _notice.asStateFlow()

    /**
     * 删除文章并给 UI 一条可撤销提示。
     * 文章库立即落盘移除；级联清理在窗口结束后执行。
     */
    fun deleteWithUndo(app: Application, articles: List<Article>) {
        val valid = articles.filter { it.id > 0L }
        if (valid.isEmpty()) return
        val ids = valid.mapTo(LinkedHashSet()) { it.id }
        val titles = valid.map { it.title.ifBlank { app.getString(R.string.untitled_article) } }
        val seq = sequence.incrementAndGet()
        pending[seq] = Pending(seq, ids, valid, titles)

        scope.launch {
            // 先记账再删文章：进程若在两者之间被杀，下次启动仍能补完清理
            runCatching { journalAdd(app, seq, ids) }
                .onFailure { Log.w(TAG, "写入待删除日志失败", it) }

            val repo = ArticleRepository.getInstance(
                app.filesDir.resolve("articles.json").absolutePath
            )
            try {
                repo.deleteAll(ids)
            } catch (e: Exception) {
                Log.e(TAG, "文章库删除失败", e)
                pending.remove(seq)
                runCatching { journalRemove(app, seq) }
                return@launch
            }

            publish(Notice(seq, titles, restored = false), UNDO_WINDOW_MS)
            cleanupJobs[seq] = scope.launch {
                delay(CLEANUP_DELAY_MS)
                // pending 已被撤销路径移除时，说明用户点过「撤销」，这里什么都不做
                val entry = pending.remove(seq) ?: return@launch
                cleanupJobs.remove(seq)
                performCleanup(app, entry.ids)
                runCatching { journalRemove(app, seq) }
                if (_notice.value?.seq == seq) _notice.value = null
            }
        }
    }

    /** 撤销一次仍在窗口内的删除：文章按原 id 回到文章库，级联数据因尚未清理而天然完整。 */
    fun undo(context: Context, seq: Long) {
        val app = context.applicationContext as? Application ?: return
        val entry = pending.remove(seq) ?: return
        cleanupJobs.remove(seq)?.cancel()
        // 先结束提示，避免用户在恢复过程中连点两次
        _notice.value = null

        scope.launch {
            val cleared = runCatching { journalRemove(app, seq) }.getOrDefault(false)
            if (!cleared) {
                // 日志没清掉就恢复文章，下次启动的崩溃兜底会把它当成未提交删除再删一次。
                // 宁可这次不恢复，也不能让文章复活后又被悄悄删掉。
                Log.e(TAG, "撤销失败：无法清除待删除日志，改为完成删除")
                performCleanup(app, entry.ids)
                return@launch
            }
            val repo = ArticleRepository.getInstance(
                app.filesDir.resolve("articles.json").absolutePath
            )
            try {
                repo.restore(entry.articles)
                publish(Notice(sequence.incrementAndGet(), entry.titles, restored = true), RESTORED_HOLD_MS)
            } catch (e: Exception) {
                // 恢复失败时不能留下「文章已删但级联数据还在」的半截状态，按原计划补完清理
                Log.e(TAG, "恢复文章失败，改为完成删除", e)
                performCleanup(app, entry.ids)
            }
        }
    }

    /**
     * 进程启动时补完上次没来得及提交的删除。
     * 正常走完撤销窗口或点击撤销的条目都会从日志里移除，这里只处理异常中断留下的。
     */
    fun recoverPending(app: Application) {
        scope.launch {
            val entries = synchronized(journalLock) { readJournal(app) }
            if (entries.isEmpty()) return@launch
            val repo = ArticleRepository.getInstance(
                app.filesDir.resolve("articles.json").absolutePath
            )
            entries.forEach { (seq, ids) ->
                runCatching { repo.deleteAll(ids) }
                    .onFailure { Log.e(TAG, "恢复删除时移除文章失败", it) }
                performCleanup(app, ids)
                runCatching { journalRemove(app, seq) }
            }
        }
    }

    private fun publish(notice: Notice, holdMs: Long) {
        _notice.value = notice
        val seq = notice.seq
        scope.launch {
            delay(holdMs)
            if (_notice.value?.seq == seq) _notice.value = null
        }
    }

    /**
     * 原有级联清理逻辑（从 ArticleViewModel 迁移而来）。
     */
    private suspend fun performCleanup(app: Application, ids: Set<Long>) {
        if (ids.isEmpty()) return
        try {
            val filesDir = app.filesDir
            val recordRepo = RecordRepository.getInstance(
                filesDir.resolve("records.json").absolutePath
            )
            val fsrsStore = FsrsStateStore.getInstance(
                filesDir.resolve("fsrs_state.json").absolutePath
            )
            try {
                // 文章组只做归属，不随文章一起删除；这里清理悬空 link
                ArticleGroupStore.getInstance(filesDir).removeArticles(ids)
                // 知识卡片配置里的问答卡片要连带清理，避免留下无法再从界面进入的孤儿状态
                val configStore = KnowledgeCardConfigStore.getInstance(filesDir)
                val configKeys = ids.flatMap { configStore.removeArticle(it).orEmpty() }
                if (configKeys.isNotEmpty()) fsrsStore.removeSentenceKeys(configKeys)
                ids.forEach { recordRepo.deleteByArticleId(it) }
                ids.forEach {
                    fsrsStore.remove(it)
                    fsrsStore.removeSentencesForArticle(it)
                }
                val clozeStore = CustomClozeStore.getInstance(filesDir)
                val maskStore = MaskConfigStore.getInstance(filesDir)
                val layout = HomeLayoutStore.getInstance(filesDir)
                // 先根据卡片反查（旧卡无 articleId 时需查配置库）再删配置，顺序不可颠倒
                val cards = layout.getCards()
                val keep = cards.filterNot { c ->
                    ids.any { id ->
                        when (c.type) {
                            HomeLayoutStore.CardType.CUSTOM_CLOZE ->
                                c.articleId == id ||
                                    (c.articleId <= 0L && runCatching { clozeStore.findArticleIdByConfigId(c.refId) }.getOrNull() == id)
                            HomeLayoutStore.CardType.CUSTOM_MASK ->
                                c.articleId == id ||
                                    (c.articleId <= 0L && runCatching { maskStore.findArticleIdByConfigId(c.refId) }.getOrNull() == id)
                            HomeLayoutStore.CardType.ARTICLE ->
                                c.refId == id || c.id == HomeLayoutStore.articleCardId(id)
                            else -> false
                        }
                    }
                }
                if (keep.size != cards.size) layout.saveCards(keep)
                ids.forEach { id ->
                    clozeStore.removeArticle(id)
                    maskStore.removeArticle(id)
                    filesDir.resolve("practice_state_$id.json").delete()
                    KnowledgeCardStore.getInstance(filesDir).clearIfArticle(id)
                    TagStore.getInstance(filesDir).removeArticle(id)
                    ReaderPrefsStore.getInstance(app).removeArticle(id)
                    ReadingMarkStore.getInstance(filesDir).removeArticle(id)
                    AppPrefs.clearArticleReadingState(id)
                    InkStore.getInstance(filesDir.resolve("ink").absolutePath)
                        .deleteByArticleId(id)
                }
            } catch (e: Exception) {
                Log.e(TAG, "级联清理失败", e)
            }
        } catch (e: Exception) {
            Log.e(TAG, "清理失败", e)
        }
    }

    // ── 待删除日志（崩溃兜底） ──

    private fun journalFile(app: Application) = File(app.filesDir, JOURNAL_FILE)

    private fun readJournal(app: Application): MutableList<Pair<Long, Set<Long>>> {
        val file = journalFile(app)
        if (!file.isFile) return mutableListOf()
        val arr = runCatching { JSONArray(file.readText()) }.getOrNull() ?: return mutableListOf()
        val out = mutableListOf<Pair<Long, Set<Long>>>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val seq = obj.optLong("seq", -1L)
            if (seq <= 0L) continue
            val idsArr = obj.optJSONArray("ids") ?: continue
            val ids = (0 until idsArr.length())
                .mapNotNull { idx -> idsArr.optLong(idx, 0L).takeIf { it > 0L } }
                .toSet()
            if (ids.isNotEmpty()) out += seq to ids
        }
        return out
    }

    private fun writeJournal(app: Application, entries: List<Pair<Long, Set<Long>>>) {
        val file = journalFile(app)
        if (entries.isEmpty()) {
            file.delete()
            return
        }
        val arr = JSONArray()
        entries.forEach { (seq, ids) ->
            arr.put(
                JSONObject()
                    .put("seq", seq)
                    .put("ids", JSONArray().apply { ids.forEach { put(it) } })
            )
        }
        AtomicFiles.writeTextAtomic(file, arr.toString())
    }

    private fun journalAdd(app: Application, seq: Long, ids: Set<Long>) {
        synchronized(journalLock) {
            val entries = readJournal(app)
            entries.removeAll { it.first == seq }
            entries += seq to ids
            writeJournal(app, entries)
        }
    }

    private fun journalRemove(app: Application, seq: Long): Boolean {
        synchronized(journalLock) {
            val entries = readJournal(app)
            if (!entries.removeAll { it.first == seq }) return true
            return runCatching { writeJournal(app, entries) }.isSuccess
        }
    }
}
