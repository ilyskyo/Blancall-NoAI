// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.data.repository

import com.ilyskyo.blancall.data.model.KnowledgeCardKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class KnowledgeCardConfigStoreTest {
    @get:Rule
    val temp = TemporaryFolder()

    private fun store() = KnowledgeCardConfigStore.createForTest(temp.newFile().also { it.delete() })

    private fun builtin(articleId: Long = 1L, text: String = "原句答案") = KnowledgeCardConfigStore.Entry(
        type = KnowledgeCardConfigStore.EntryType.BUILTIN,
        key = com.ilyskyo.blancall.algorithm.SentenceSelector.sentenceKey(articleId, text),
        question = "",
        answer = text,
    )

    private fun custom(articleId: Long = 1L, existing: Set<String> = emptySet(), q: String = "问题", a: String = "答案") =
        KnowledgeCardConfigStore.Entry(
            type = KnowledgeCardConfigStore.EntryType.CUSTOM,
            key = KnowledgeCardConfigStore.newCustomKey(articleId, existing),
            question = q,
            answer = a,
        )

    @Test
    fun `builtin is sentence card and custom is qa card`() {
        assertEquals(KnowledgeCardKind.SENTENCE, builtin().kind)
        assertEquals(KnowledgeCardKind.QA, custom().kind)
    }

    @Test
    fun `save select rename duplicate and delete`() {
        val s = store()
        val first = s.saveConfig(1L, KnowledgeCardConfigStore.Config(0L, "配置一", 10L, listOf(builtin())))
        assertNotNull(first)
        assertEquals(1, first!!.configs.size)
        assertEquals(1L, first.configs[0].id)
        assertEquals("配置一", first.configs[0].name)

        val selected = s.setSelected(1L, first.configs[0].id)
        assertEquals(1L, selected!!.selectedId)
        assertEquals(first.configs[0].id, s.selectedConfig(1L)!!.id)

        val renamed = s.renameConfig(1L, 1L, "重点问答")!!
        assertEquals("重点问答", renamed.configs[0].name)

        val copied = s.duplicateConfig(1L, 1L, "配置二")!!
        assertEquals(2, copied.configs.size)
        assertEquals("配置二", copied.configs[1].name)
        // 复制后自定义卡必须换新键，不能和原配置共享学习状态
        val originalKey = copied.configs[0].entries.first().key
        assertEquals(originalKey, copied.configs[1].entries.first().key) // 原句键沿用

        val deleted = s.deleteConfig(1L, 1L)!!
        assertEquals(1, deleted.state.configs.size)
        assertEquals(0L, deleted.state.selectedId)
        assertTrue(deleted.removedCustomKeys.isEmpty())
    }

    @Test
    fun `custom entries get isolated keys and survive reload`() {
        val file = temp.newFile().also { it.delete() }
        val s = KnowledgeCardConfigStore.createForTest(file)
        val e = custom()
        val state = s.saveConfig(7L, KnowledgeCardConfigStore.Config(0L, "", 0L, listOf(e)))!!
        val key = state.configs[0].entries[0].key
        assertTrue(KnowledgeCardConfigStore.isCustomKey(key))
        assertTrue(key != KnowledgeCardConfigStore.keyFor(1L))

        val reloaded = KnowledgeCardConfigStore.createForTest(file).articleState(7L)
        assertEquals(1, reloaded.configs.size)
        assertEquals(key, reloaded.configs[0].entries[0].key)
        assertEquals("问题", reloaded.configs[0].entries[0].question)
        assertEquals("答案", reloaded.configs[0].entries[0].answer)
    }

    @Test
    fun `duplicate assigns new custom keys but keeps builtin keys`() {
        val s = store()
        val b = builtin()
        val c = custom()
        val state = s.saveConfig(3L, KnowledgeCardConfigStore.Config(0L, "A", 1L, listOf(b, c)))!!
        val copied = s.duplicateConfig(3L, state.configs[0].id, "B")!!
        val first = copied.configs[0].entries
        val second = copied.configs[1].entries
        assertEquals(first[0].key, second[0].key)
        assertTrue(first[1].key != second[1].key)
        assertTrue(KnowledgeCardConfigStore.isCustomKey(second[1].key))
    }

    @Test
    fun `selectedConfigs keeps an explicitly empty deck`() {
        val s = store()
        val state = s.saveConfig(9L, KnowledgeCardConfigStore.Config(0L, "空配置", 0L, emptyList()))!!
        s.setSelected(9L, state.configs[0].id)
        val map = s.selectedConfigs()
        assertTrue(map.containsKey(9L))
        assertTrue(map[9L]!!.entries.isEmpty())
    }

    @Test
    fun `delete returns custom keys for fsrs cleanup`() {
        val s = store()
        val c = custom(articleId = 5L)
        val state = s.saveConfig(5L, KnowledgeCardConfigStore.Config(0L, "A", 0L, listOf(c)))!!
        val result = s.deleteConfig(5L, state.configs[0].id)!!
        assertEquals(listOf(c.key), result.removedCustomKeys)
    }

    @Test
    fun `usedEntryKeys covers every config of the same article`() {
        val s = store()
        val firstCustom = custom(4L)
        val first = s.saveConfig(
            4L,
            KnowledgeCardConfigStore.Config(0L, "配置一", 0L, listOf(builtin(4L), firstCustom)),
        )!!
        val secondCustom = custom(4L, first.configs[0].entries.mapTo(HashSet()) { it.key })
        s.saveConfig(
            4L,
            KnowledgeCardConfigStore.Config(0L, "配置二", 0L, listOf(secondCustom)),
        )
        val used = s.usedEntryKeys(4L)
        assertTrue(firstCustom.key in used)
        assertTrue(secondCustom.key in used)
        // 其它文章的键不应混进来
        assertTrue(custom(5L).key !in used)
    }

    @Test
    fun `invalid entries are rejected atomically`() {
        val s = store()
        val badBlank = KnowledgeCardConfigStore.Entry(
            KnowledgeCardConfigStore.EntryType.CUSTOM,
            KnowledgeCardConfigStore.newCustomKey(1L, emptySet()),
            "问题",
            " ",
        )
        assertNull(s.saveConfig(1L, KnowledgeCardConfigStore.Config(0L, "A", 0L, listOf(badBlank))))
        val badBuiltin = KnowledgeCardConfigStore.Entry(
            KnowledgeCardConfigStore.EntryType.BUILTIN,
            "not-a-sentence-key",
            "",
            "答案",
        )
        assertNull(s.saveConfig(1L, KnowledgeCardConfigStore.Config(0L, "A", 0L, listOf(badBuiltin))))
        // articleId=0 是通用问答卡命名空间，允许写入；负数仍视为非法
        assertNotNull(s.saveConfig(0L, KnowledgeCardConfigStore.Config(0L, "A", 0L, listOf(builtin()))))
        assertNull(s.saveConfig(-1L, KnowledgeCardConfigStore.Config(0L, "A", 0L, listOf(builtin()))))
    }

    @Test
    fun `newer version and corrupt files block writes`() {
        val file = temp.newFile().also { it.delete() }
        file.writeText("""{"version":2,"articles":{}}""")
        val s = KnowledgeCardConfigStore.createForTest(file)
        assertNull(s.saveConfig(1L, KnowledgeCardConfigStore.Config(0L, "A", 0L, listOf(builtin()))))
        assertTrue(file.readText().contains("\"version\":2"))

        val file2 = temp.newFile().also { it.delete() }
        val s2 = KnowledgeCardConfigStore.createForTest(file2)
        file2.writeText("{broken")
        java.io.File(file2.parentFile, file2.name + ".bak").writeText("{also broken")
        assertNull(s2.saveConfig(1L, KnowledgeCardConfigStore.Config(0L, "A", 0L, listOf(builtin()))))
        assertEquals("{broken", file2.readText())
    }

    @Test
    fun `article removal deletes only that article`() {
        val s = store()
        val c1 = custom(articleId = 1L)
        val c2 = custom(articleId = 2L)
        s.saveConfig(1L, KnowledgeCardConfigStore.Config(0L, "A", 0L, listOf(c1)))
        s.saveConfig(2L, KnowledgeCardConfigStore.Config(0L, "B", 0L, listOf(c2)))
        assertEquals(listOf(c1.key), s.removeArticle(1L))
        assertTrue(s.articleState(1L).configs.isEmpty())
        assertEquals(1, s.articleState(2L).configs.size)
    }
}
