// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.data.repository

import com.ilyskyo.blancall.data.model.KnowledgeCardKind
import com.ilyskyo.blancall.util.AtomicFiles
import org.json.JSONObject
import java.io.File

/**
 * 「知识卡片」每日快照持久化（knowledge_card.json，旧文件名 sentence_card.json 自动复制迁移）。
 *
 * 只存"今天抽到的那一张卡"：日期 + 卡片键 + 归属文章 + 答案与位置快照 + 标题快照 + 卡型/问题。
 * 同一天内重复进入页面必须展示同一张卡（抽卡幂等），跨日由 [KnowledgeCardCoordinator] 重抽。
 *
 * 与其它 Store 的差异：**不设 loadFailed 写保护**——快照是可再生数据
 * （损坏/缺失只意味着今天没抽过），直接重抽覆盖即可，无需 corrupt 保留与拒绝写盘。
 * 写盘仍保持「tmp + rename（+ .bak 轮换）」的原子语义，避免写一半被杀导致 JSON 损坏。
 *
 * 文件格式：
 * {"version":1,"date":"2026-09-24","key":"s:12:ab12cd34ef56ab78","articleId":12,
 *  "text":"……","start":345,"end":372,"title":"沁园春·长沙","kind":"SENTENCE","question":null}
 */
class KnowledgeCardStore private constructor(private val file: File) {

    /** 今日卡片快照 */
    data class Snapshot(
        /** 抽取日期（yyyy-MM-dd，系统默认时区，与 FSRS 同日判定同口径） */
        val date: String,
        /** 卡片记忆状态键：句子卡片 `s:<articleId>:<hash16>`，问答卡片 `s:-<id>:custom` */
        val key: String,
        /** 归属文章 id */
        val articleId: Long,
        /** 要背的答案快照（句子卡片 = 句文；问答卡片 = 答案文本） */
        val text: String,
        /** 答案在文章全文中的起始字符位置（-1 = 未知；问答卡片恒为 -1） */
        val start: Int,
        /** 答案在文章全文中的结束字符位置（exclusive；-1 = 未知） */
        val end: Int,
        /** 文章标题快照（文章被删时的展示兜底） */
        val title: String,
        /** 卡型：句子卡片 / 问答卡片（旧快照缺省按句子卡片） */
        val kind: KnowledgeCardKind = KnowledgeCardKind.SENTENCE,
        /** 问答卡片的问题（正面提示）；句子卡片为 null */
        val question: String? = null,
    )

    private val lock = Any()
    private val bak = File(file.parentFile, file.name + ".bak")

    companion object {
        private const val CURRENT_VERSION = 1

        @Volatile
        private var instance: KnowledgeCardStore? = null

        fun getInstance(filesDir: File): KnowledgeCardStore =
            instance ?: synchronized(this) {
                val target = File(filesDir, "knowledge_card.json")
                migrateLegacyFile(filesDir, "sentence_card.json", target)
                instance ?: KnowledgeCardStore(target).also { instance = it }
            }

        /** 开发期文件改名迁移：旧文件存在、新文件不存在时复制一次；幂等，失败不阻塞。 */
        private fun migrateLegacyFile(filesDir: File, legacyName: String, target: File) {
            val legacy = File(filesDir, legacyName)
            if (!target.exists() && legacy.isFile) {
                runCatching { legacy.copyTo(target, overwrite = false) }
                runCatching {
                    val legacyBak = File(filesDir, "$legacyName.bak")
                    if (legacyBak.isFile) {
                        legacyBak.copyTo(File(filesDir, target.name + ".bak"), overwrite = false)
                    }
                }
            }
        }
    }

    /** 读取今日卡片快照；无快照或文件损坏返回 null（调用方据此重抽） */
    fun today(): Snapshot? = synchronized(lock) { readLocked() }

    /**
     * 仅当同日尚无快照时写入（锁内判日）：
     * 首个写入生效，后续同日调用直接返回已存在的快照——保证同一天并发/重复调用只抽一次。
     */
    fun setTodayIfAbsent(date: String, snapshot: Snapshot): Snapshot = synchronized(lock) {
        val cur = readLocked()
        if (cur != null && cur.date == date) return cur
        writeLocked(snapshot)
        snapshot
    }

    /**
     * 覆盖同日快照：快照失效（文章被编辑/配置被改）或卡型切换后重抽时使用。
     * 只覆盖同一天；跨日快照一律视作过期，直接写入新快照。
     */
    fun replaceToday(snapshot: Snapshot): Snapshot = synchronized(lock) {
        // 调用方已判定旧快照失效/卡型切换；跨日写入同样安全（旧快照已过期）。
        writeLocked(snapshot)
        snapshot
    }

    /** 删除今日快照（今日句所属文章被删除时的级联清理） */
    fun clearIfArticle(articleId: Long) {
        synchronized(lock) {
            val cur = readLocked()
            if (cur != null && cur.articleId == articleId) {
                runCatching { file.delete() }
                runCatching { bak.delete() }
            }
        }
    }

    /** 清除今日快照（快照失效——文章被编辑导致句文不存在——后重抽用） */
    fun clear() {
        synchronized(lock) {
            runCatching { file.delete() }
            runCatching { bak.delete() }
        }
    }

    private fun readLocked(): Snapshot? = try {
        if (!file.exists()) null else parse(JSONObject(file.readText()))
    } catch (_: Exception) {
        null
    }

    private fun parse(o: JSONObject): Snapshot? {
        val date = o.optString("date", "")
        val key = o.optString("key", "")
        val text = o.optString("text", "")
        if (date.isBlank() || key.isBlank() || text.isBlank()) return null
        return Snapshot(
            date = date,
            key = key,
            articleId = o.optLong("articleId", -1L),
            text = text,
            start = o.optInt("start", -1),
            end = o.optInt("end", -1),
            title = o.optString("title", ""),
            kind = runCatching {
                KnowledgeCardKind.valueOf(o.optString("kind", KnowledgeCardKind.SENTENCE.name))
            }.getOrDefault(KnowledgeCardKind.SENTENCE),
            question = o.optString("question", "").takeIf { it.isNotBlank() },
        )
    }

    private fun writeLocked(s: Snapshot) {
        try {
            file.parentFile?.mkdirs()
            val json = JSONObject()
                .put("version", CURRENT_VERSION)
                .put("date", s.date)
                .put("key", s.key)
                .put("articleId", s.articleId)
                .put("text", s.text)
                .put("start", s.start)
                .put("end", s.end)
                .put("title", s.title)
                .put("kind", s.kind.name)
            s.question?.takeIf { it.isNotBlank() }?.let { json.put("question", it) }
            // 原子写 + fsync + 备份轮换统一到 AtomicFiles（tmp → fsync → .bak → rename → 目录 fsync）
            AtomicFiles.writeTextAtomic(file, json.toString())
        } catch (_: Exception) { /* 写失败不阻塞展示，下次 ensureToday 重试 */ }
    }
}
