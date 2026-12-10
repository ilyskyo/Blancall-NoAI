// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.algorithm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PracticePackagePlannerTest {

    private fun blank(content: String, answer: String): DocumentBlank {
        val start = content.indexOf(answer)
        require(start >= 0)
        return DocumentBlank(start, start + answer.length, answer)
    }

    @Test
    fun `问答卡使用目标空替换并保留上下文`() {
        val content = "细胞学说的建立者：施莱登、施旺。"
        val plan = PracticePackagePlanner.plan(
            content,
            listOf(blank(content, "施莱登"), blank(content, "施旺")),
            CardPreset.STANDARD,
        )
        assertTrue(plan.qaDrafts.any { it.answer == "施莱登" && it.question.contains("＿＿") })
        assertTrue(plan.qaDrafts.any { it.answer == "施旺" })
        assertEquals(2, plan.clozeSpecs.size)
        assertEquals(listOf(0), plan.clozeSpecs.map { it.sentenceIndex }.distinct())
    }

    @Test
    fun `句子卡正面挖空背面原句`() {
        val content = "细胞是一个相对独立的单位，能够独立完成各种复杂的生命活动。"
        val answer = "能够独立完成各种复杂的生命活动"
        val plan = PracticePackagePlanner.plan(
            content,
            listOf(blank(content, answer)),
            CardPreset.LEAN,
        )
        assertTrue(plan.qaDrafts.isEmpty())
        val card = plan.sentenceDrafts.single()
        assertEquals(content, card.sentence)
        assertTrue(card.question.contains("＿＿"))
        assertTrue(!card.question.contains(answer))
    }

    @Test
    fun `同一个空不会同时生成问答卡和句子卡`() {
        val content = "细胞学说的建立者：施莱登、施旺。"
        val plan = PracticePackagePlanner.plan(
            content,
            listOf(blank(content, "施莱登")),
            CardPreset.STANDARD,
        )
        assertTrue(plan.qaDrafts.any { it.answer == "施莱登" })
        assertTrue(plan.sentenceDrafts.isEmpty())
    }

    @Test
    fun `精简预设跳过单字功能词`() {
        val content = "显微镜操作时，偏哪，载玻片就向哪移。"
        val plan = PracticePackagePlanner.plan(
            content,
            listOf(blank(content, "偏")),
            CardPreset.LEAN,
        )
        assertTrue(plan.qaDrafts.isEmpty())
    }

    @Test
    fun `解析区不生成问答卡`() {
        val content = "【解析】该实验说明水的光解并非必须与糖的合成相关联。"
        val plan = PracticePackagePlanner.plan(
            content,
            listOf(blank(content, "水的光解并非必须与糖的合成相关联")),
            CardPreset.STANDARD,
        )
        assertTrue(plan.qaDrafts.isEmpty())
    }
}
