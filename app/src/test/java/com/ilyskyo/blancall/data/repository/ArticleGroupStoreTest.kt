// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class ArticleGroupStoreTest {

    private fun newStore(): Pair<ArticleGroupStore, File> {
        val dir = Files.createTempDirectory("blancall-group-store-test").toFile()
        return ArticleGroupStore.createForTest(File(dir, "article_groups.json")) to dir
    }

    @Test
    fun `新建组与文章链接可往返`() {
        val (store, dir) = newStore()
        val group = store.create("一轮复习", 0x112233, "生物清单.pdf", 120, 1)
        assertNotNull(group)
        assertTrue(store.setArticleGroup(12L, group!!.id))
        assertTrue(store.setArticleGroup(13L, group.id))

        val reopened = ArticleGroupStore.createForTest(File(dir, "article_groups.json"))
        val data = reopened.snapshot()
        assertEquals(1, data.groups.size)
        assertEquals("一轮复习", data.groups[0].name)
        assertEquals(0x112233, data.groups[0].color)
        assertEquals(120, data.groups[0].sourcePages)
        assertEquals(listOf(12L, 13L), data.articleIdsOf(group.id))
        assertEquals(group.id, data.groupOf(12L)?.id)
        assertTrue(File(dir, "article_groups.json").readText().contains("#112233"))
    }

    @Test
    fun `重名与空名被拒`() {
        val (store, _) = newStore()
        assertNotNull(store.create("A组", 0x111111))
        assertNull(store.create("a组", 0x222222))
        assertNull(store.create("  ", 0x333333))
    }

    @Test
    fun `删除组不删文章链接之外的任何东西`() {
        val (store, _) = newStore()
        val g = store.create("B组", 0x445566)!!
        store.setArticleGroups(listOf(1L, 2L, 3L), g.id)
        assertTrue(store.delete(g.id))
        val data = store.snapshot()
        assertTrue(data.groups.isEmpty())
        assertTrue(data.links.isEmpty())
    }

    @Test
    fun `移出分组与批量移出`() {
        val (store, _) = newStore()
        val g = store.create("C组", 0x778899)!!
        store.setArticleGroups(listOf(1L, 2L), g.id)
        assertTrue(store.setArticleGroup(1L, 0L))
        assertEquals(listOf(2L), store.snapshot().articleIdsOf(g.id))
        store.setArticleGroups(listOf(2L), 0L)
        assertTrue(store.snapshot().links.isEmpty())
    }

    @Test
    fun `未知组不能绑定文章`() {
        val (store, _) = newStore()
        assertFalse(store.setArticleGroup(1L, 999L))
        assertTrue(store.snapshot().links.isEmpty())
    }

    @Test
    fun `主文件损坏时回读备份并保留损坏现场`() {
        val (store, dir) = newStore()
        val g = store.create("D组", 0xABCDEF)!!
        val file = File(dir, "article_groups.json")
        val healthy = file.readText()
        File(dir, "article_groups.json.bak").writeText(healthy)
        file.writeText("{oops")

        val reopened = ArticleGroupStore.createForTest(file)
        assertEquals(g.id, reopened.snapshot().groups.firstOrNull()?.id)
        assertTrue(dir.listFiles().orEmpty().any { it.name.startsWith("article_groups.json.corrupt-") })
    }
}
