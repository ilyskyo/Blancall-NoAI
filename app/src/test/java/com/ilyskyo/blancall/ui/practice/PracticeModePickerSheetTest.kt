// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.ui.practice

import com.ilyskyo.blancall.ui.viewmodel.BlancallMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PracticeModePickerSheetTest {

    @Test
    fun `默认入口先列三种核心模式再列扩展模式`() {
        val items = modePickerItems()

        assertEquals(5, items.size)
        assertEquals(
            listOf(
                PickerSelection.Base(BlancallMode.SENTENCE),
                PickerSelection.Base(BlancallMode.WORD),
                PickerSelection.Base(BlancallMode.REVERSE),
            ),
            items.take(3).map { it.selection },
        )
        assertEquals(List(3) { ModePickerGroup.CORE }, items.take(3).map { it.group })
        assertEquals(
            listOf(PickerSelection.QaDictation, PickerSelection.Custom),
            items.drop(3).map { it.selection },
        )
        assertEquals(List(2) { ModePickerGroup.EXTENDED }, items.drop(3).map { it.group })
        assertTrue(items.all { it.enabled })
    }

    @Test
    fun `表格文章只禁用反向默写与问答默写`() {
        val items = modePickerItems(tableArticle = true).associateBy { it.selection }

        assertEquals(true, items.getValue(PickerSelection.Base(BlancallMode.SENTENCE)).enabled)
        assertEquals(true, items.getValue(PickerSelection.Base(BlancallMode.WORD)).enabled)
        assertFalse(items.getValue(PickerSelection.Base(BlancallMode.REVERSE)).enabled)
        assertFalse(items.getValue(PickerSelection.QaDictation).enabled)
        assertTrue(items.getValue(PickerSelection.Custom).enabled)
    }

    @Test
    fun `练习中切换模式可只展示三种基础模式`() {
        val items = modePickerItems(showCustom = false, showQa = false)

        assertEquals(3, items.size)
        assertTrue(items.all { it.group == ModePickerGroup.CORE })
        assertTrue(items.map { it.selection }.contains(PickerSelection.Base(BlancallMode.REVERSE)))
    }

    @Test
    fun `非单篇场景可单独关闭问答默写`() {
        val items = modePickerItems(showCustom = true, showQa = false)

        assertEquals(4, items.size)
        assertTrue(items.none { it.selection == PickerSelection.QaDictation })
        assertTrue(items.any { it.selection == PickerSelection.Custom })
    }

    @Test
    fun `每个选项的资源有效且选择结果互不重复`() {
        val items = modePickerItems()

        assertTrue(items.all { it.labelRes != 0 && it.hintRes != 0 })
        assertEquals(items.size, items.map { it.selection }.toSet().size)
    }
}
