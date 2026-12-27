// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.data.repository

import com.ilyskyo.blancall.util.AtomicFiles
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * 「问答默写」进行中会话的落盘（`qa_session.json`）。
 *
 * 解决的问题：问答默写的练习记录与 FSRS 评级只在**结算时**写一次。
 * 系统杀进程或崩溃后，这场练习已提交的卡会全部作废。这里把
 * 「卡快照 + 队列 + 每张已提交卡的作答原文」随提交逐步落盘，
 * 下次进页面时可以把半场练习接回来。
 *
 * 只存作答原文，不存分数：判分与评级在恢复时用同一套算法重算。
 * 好处是算法调整后旧会话仍然自洽，也不必把 0.4/0.4/0.2 这类权重写进磁盘格式。
 *
 * 生命周期：开始练习时写入，每次提交覆盖写入，结算完成或用户丢弃时删除。
 */
class QaSessionStore private constructor(private val file: File) {

    /** 会话里的一张卡（快照：配置被改也不影响已开始的这一场）。 */
    data class Card(
        val id: Long,
        val articleId: Long,
        val question: String,
        val answer: String,
        val articleScoped: Boolean,
    )

    data class Session(
        /** 进入练习时选中的文章集合（组级为多篇），用于「同一入口才提示续练」 */
        val articleIds: List<Long>,
        val cards: List<Card>,
        val queue: List<Long>,
        /** 已提交卡的作答原文：cardId → 用户输入 */
        val inputs: Map<Long, String>,
        /** 已累计的作答时长（毫秒），不含应用被杀期间的离线时间 */
        val elapsedMs: Long,
    ) {
        val total: Int get() = queue.size
        val done: Int get() = queue.count { it in inputs }
    }

    fun read(): Session? = runCatching {
        if (!file.isFile) return null
        val root = JSONObject(file.readText())
        if (root.optInt("version", 0) != VERSION) return null
        val articleIds = root.optJSONArray("articleIds").toLongList()
        val cards = buildList {
            val array = root.optJSONArray("cards") ?: JSONArray()
            for (i in 0 until array.length()) {
                val o = array.optJSONObject(i) ?: continue
                val id = o.optLong("id", 0L)
                if (id <= 0L) continue
                add(
                    Card(
                        id = id,
                        articleId = o.optLong("articleId", 0L),
                        question = o.optString("question", ""),
                        answer = o.optString("answer", ""),
                        articleScoped = o.optBoolean("articleScoped", true),
                    )
                )
            }
        }
        val queue = root.optJSONArray("queue").toLongList()
        val known = cards.mapTo(HashSet()) { it.id }
        val inputs = linkedMapOf<Long, String>()
        val inputArray = root.optJSONArray("inputs") ?: JSONArray()
        for (i in 0 until inputArray.length()) {
            val o = inputArray.optJSONObject(i) ?: continue
            val cardId = o.optLong("cardId", 0L)
            if (cardId !in known) continue
            inputs[cardId] = o.optString("input", "")
        }
        // 队列必须都能在快照里找到卡，否则恢复出来会是一串点不开的空题
        if (queue.isEmpty() || queue.any { it !in known }) return null
        Session(
            articleIds = articleIds,
            cards = cards,
            queue = queue,
            inputs = inputs,
            elapsedMs = root.optLong("elapsedMs", 0L).coerceAtLeast(0L),
        )
    }.getOrNull()

    fun write(session: Session) {
        val root = JSONObject()
            .put("version", VERSION)
            .put("articleIds", JSONArray().apply { session.articleIds.forEach { put(it) } })
            .put("elapsedMs", session.elapsedMs.coerceAtLeast(0L))
            .put("cards", JSONArray().apply {
                session.cards.forEach { card ->
                    put(
                        JSONObject()
                            .put("id", card.id)
                            .put("articleId", card.articleId)
                            .put("question", card.question)
                            .put("answer", card.answer)
                            .put("articleScoped", card.articleScoped)
                    )
                }
            })
            .put("queue", JSONArray().apply { session.queue.forEach { put(it) } })
            .put("inputs", JSONArray().apply {
                session.queue.forEach { cardId ->
                    val input = session.inputs[cardId] ?: return@forEach
                    put(JSONObject().put("cardId", cardId).put("input", input))
                }
            })
            .put("updatedAt", System.currentTimeMillis())
        AtomicFiles.writeTextAtomic(file, root.toString())
    }

    fun clear() {
        AtomicFiles.deleteWithCompanions(file)
    }

    private fun JSONArray?.toLongList(): List<Long> {
        val array = this ?: return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val value = array.optLong(i, 0L)
                if (value != 0L) add(value)
            }
        }
    }

    companion object {
        private const val VERSION = 1

        fun getInstance(filesDir: File): QaSessionStore =
            QaSessionStore(filesDir.resolve("qa_session.json"))
    }
}
