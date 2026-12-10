// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.ui.viewmodel

import com.ilyskyo.blancall.algorithm.FsrsEngine
import org.junit.Assert.assertEquals
import org.junit.Test

/** 问答默写与挖空练习共用的评级解析（相似度/正确率两条通道 + 强提示封顶）。 */
class PracticeRatingTest {

    @Test
    fun `相似度通道边界`() {
        assertEquals(FsrsEngine.Rating.AGAIN, ratingFor(0.59f, 1f, true, false))
        assertEquals(FsrsEngine.Rating.HARD, ratingFor(0.60f, 1f, true, false))
        assertEquals(FsrsEngine.Rating.HARD, ratingFor(0.84f, 1f, true, false))
        assertEquals(FsrsEngine.Rating.GOOD, ratingFor(0.85f, 1f, true, false))
        assertEquals(FsrsEngine.Rating.GOOD, ratingFor(0.96f, 1f, true, false))
        assertEquals(FsrsEngine.Rating.EASY, ratingFor(0.97f, 1f, true, false))
    }

    @Test
    fun `正确率通道边界`() {
        assertEquals(FsrsEngine.Rating.AGAIN, ratingFor(1f, 0.39f, false, false))
        assertEquals(FsrsEngine.Rating.HARD, ratingFor(1f, 0.40f, false, false))
        assertEquals(FsrsEngine.Rating.HARD, ratingFor(1f, 0.69f, false, false))
        assertEquals(FsrsEngine.Rating.GOOD, ratingFor(1f, 0.70f, false, false))
        assertEquals(FsrsEngine.Rating.GOOD, ratingFor(1f, 0.89f, false, false))
        assertEquals(FsrsEngine.Rating.EASY, ratingFor(1f, 0.90f, false, false))
    }

    @Test
    fun `强提示最高只给 HARD`() {
        assertEquals(FsrsEngine.Rating.HARD, ratingFor(0.99f, 1f, true, true))
        assertEquals(FsrsEngine.Rating.HARD, ratingFor(1f, 0.99f, false, true))
        // 本来就低于 HARD 的不被抬高
        assertEquals(FsrsEngine.Rating.AGAIN, ratingFor(0.1f, 0.1f, true, true))
        assertEquals(FsrsEngine.Rating.AGAIN, ratingFor(0.5f, 0.5f, true, true))
    }
}
