// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 偏好键改名的纯逻辑守卫：
 * - 新键优先、旧键兜底（`sentence_*` → `knowledge_card_*`）；
 * - id 集合解析丢弃脏值；
 * - 旧 coachKey 迁移为新 coachKey，升级后同一个使用指引不会重复弹出。
 */
class AppPrefsMigrationTest {

    @Test
    fun `新偏好键存在时以新键为准`() {
        assertEquals(
            setOf("11", "22"),
            preferNewPref(setOf("11", "22"), setOf("33")),
        )
    }

    @Test
    fun `新偏好键缺失时回退旧键`() {
        assertEquals(setOf("33"), preferNewPref(null, setOf("33")))
        assertNull(preferNewPref<String>(null, null))
    }

    @Test
    fun `id 集合解析丢弃脏值`() {
        assertEquals(setOf(1L, 2L), parseIdSet(setOf("1", "x", "", "2")))
        assertEquals(emptySet<Long>(), parseIdSet(null))
    }

    @Test
    fun `旧手势指引键迁移为新键`() {
        assertEquals(
            AppPrefs.COACH_KNOWLEDGE_CARD_GESTURE,
            migrateCoachSeenKey(LEGACY_COACH_SENTENCE_CARD_GESTURE),
        )
        assertEquals("practice_more_long_press", migrateCoachSeenKey("practice_more_long_press"))
    }
}
