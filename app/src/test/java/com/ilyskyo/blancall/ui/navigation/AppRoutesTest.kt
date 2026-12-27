// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 路由 builder 的字节级契约。
 *
 * 通知、深链、`RevealNav` 的基础路由匹配都把路由串当协议用；builder 一旦多写一个
 * `&`、少写一个默认值，旧通知就会点不开。这里把迁移前手写串固化成断言 ——
 * 以后改 builder 时，任何字节差异都会立刻变红。
 */
class AppRoutesTest {

    @Test
    fun `静态路由保持原样`() {
        assertEquals("home", AppRoutes.HOME)
        assertEquals("list", AppRoutes.LIST)
        assertEquals("overview", AppRoutes.OVERVIEW)
        assertEquals("philo", AppRoutes.PHILO)
        assertEquals("import_doc", AppRoutes.IMPORT_DOC)
        assertEquals("study_flow", AppRoutes.STUDY_FLOW)
        assertEquals("today_plan", AppRoutes.TODAY_PLAN)
        assertEquals("due_list", AppRoutes.DUE_LIST)
    }

    @Test
    fun `简单参数路由保持原样`() {
        assertEquals("reader/42", AppRoutes.reader(42))
        assertEquals("reader/42?read=true", AppRoutes.reader(42, read = true))
        assertEquals("article_group/7", AppRoutes.articleGroup(7))
        assertEquals("knowledge_card_configs/42", AppRoutes.knowledgeCardConfigs(42))
        assertEquals("knowledge_card_config_edit/42", AppRoutes.knowledgeCardConfigEdit(42))
        assertEquals(
            "knowledge_card_config_edit/42?configId=7",
            AppRoutes.knowledgeCardConfigEdit(42, configId = 7),
        )
        assertEquals("qa_dictation/42", AppRoutes.qaDictation(42))
        assertEquals("qa_dictation_group/1,2,3", AppRoutes.qaDictationGroup(listOf(1, 2, 3)))
        assertEquals("qa_dictation_group/1,2", AppRoutes.qaDictationGroup("1,2"))
        assertEquals("study_task/42", AppRoutes.studyTask(42))
        assertEquals("tag/7", AppRoutes.tag(7))
        assertEquals("tag_manager", AppRoutes.tagManager())
        assertEquals("tag_manager?tagId=7", AppRoutes.tagManager(7))
        assertEquals("statistics/42", AppRoutes.statistics(42))
        assertEquals("philo_content/western", AppRoutes.philoContent("western"))
        assertEquals("pdf_preview?asset=a%2Fb", AppRoutes.pdfPreview("a%2Fb"))
        assertEquals(
            "pdf_preview?asset=a%2Fb&title=T",
            AppRoutes.pdfPreview("a%2Fb", "T"),
        )
    }

    @Test
    fun `自定义挖空路由保持原样`() {
        assertEquals("custom_cloze_list/42", AppRoutes.customClozeList(42))
        assertEquals("custom_cloze_list/42?pick=true", AppRoutes.customClozeList(42, pick = true))
        assertEquals("custom_cloze_edit/42", AppRoutes.customClozeEdit(42))
        assertEquals("custom_cloze_edit/42?pick=true", AppRoutes.customClozeEdit(42, pick = true))
        assertEquals(
            "custom_cloze_edit/42?configId=7",
            AppRoutes.customClozeEdit(42, configId = 7),
        )
        assertEquals(
            "custom_cloze_edit/42?configId=7&pick=true",
            AppRoutes.customClozeEdit(42, configId = 7, pick = true),
        )
        assertEquals(
            "custom_cloze_edit/42?select=3-5",
            AppRoutes.customClozeEdit(42, select = 3..5),
        )
        assertEquals(
            "custom_cloze_edit/42?configId=7&pick=true&select=3-5",
            AppRoutes.customClozeEdit(42, configId = 7, pick = true, select = 3..5),
        )
        // 无效范围不生成参数（旧串保持原样）
        assertEquals("custom_cloze_edit/42", AppRoutes.customClozeEdit(42, select = 5..3))
        assertEquals("custom_cloze_edit/42", AppRoutes.customClozeEdit(42, select = -1..2))
    }

    @Test
    fun `练习路由参数顺序与默认值保持原样`() {
        assertEquals("practice/42", AppRoutes.practice(42))
        assertEquals("practice/42?mode=SENTENCE", AppRoutes.practice(42, mode = "SENTENCE"))
        assertEquals("practice/42?resume=true", AppRoutes.practice(42, resume = true))
        assertEquals("practice/42?configId=7", AppRoutes.practice(42, configId = 7))
        assertEquals("practice/42?guide=true", AppRoutes.practice(42, guide = true))
        assertEquals(
            "practice/42?mode=SENTENCE&sectionMode=WEAKNESS",
            AppRoutes.practice(42, mode = "SENTENCE", sectionMode = "WEAKNESS"),
        )
        assertEquals(
            "practice/42?mode=SENTENCE&focusSentence=3",
            AppRoutes.practice(42, mode = "SENTENCE", focusSentence = 3),
        )
        assertEquals(
            "practice/42?mode=SENTENCE&oneShot=9",
            AppRoutes.practice(42, mode = "SENTENCE", oneShot = 9),
        )
        assertEquals(
            "practice/42?mode=SENTENCE&sectionMode=WEAKNESS&configId=7" +
                "&focusSentence=3&oneShot=9&budget=15&guide=true",
            AppRoutes.practice(
                42,
                mode = "SENTENCE",
                sectionMode = "WEAKNESS",
                configId = 7,
                focusSentence = 3,
                oneShot = 9,
                budget = 15,
                guide = true,
            ),
        )
        // 空串等同「不限定」，不能生成 `mode=` 这种空参数
        assertEquals("practice/42", AppRoutes.practice(42, mode = " ", sectionMode = ""))
    }

    @Test
    fun `跨文与知识卡片路由保持原样`() {
        assertEquals("cross/1,2", AppRoutes.cross(listOf(1, 2)))
        assertEquals("cross/1,2", AppRoutes.cross("1,2"))
        assertEquals("cross/1,2?budget=10", AppRoutes.cross(listOf(1, 2), budget = 10))
        assertEquals("knowledge_cards", AppRoutes.knowledgeCards())
        assertEquals("knowledge_cards?articleId=42", AppRoutes.knowledgeCards(articleId = 42))
        assertEquals("knowledge_cards?tagId=7", AppRoutes.knowledgeCards(tagId = 7))
        assertEquals("knowledge_cards?focus=k", AppRoutes.knowledgeCards(focus = "k"))
        assertEquals(
            "knowledge_cards?limit=50&articleId=42&tagId=7&focus=k",
            AppRoutes.knowledgeCards(limit = 50, articleId = 42, tagId = 7, focus = "k"),
        )
    }

    @Test
    fun `统计与错题路由保持原样`() {
        assertEquals("practice_history", AppRoutes.practiceHistory())
        assertEquals("practice_history?day=20000", AppRoutes.practiceHistory(dayEpoch = 20000))
        assertEquals(
            "practice_history?day=20000&errorType=WORD",
            AppRoutes.practiceHistory(dayEpoch = 20000, errorType = "WORD"),
        )
        assertEquals("mistakes", AppRoutes.mistakes())
        assertEquals("mistakes?articleId=42", AppRoutes.mistakes(articleId = 42))
        assertEquals("mistakes?errorType=WORD", AppRoutes.mistakes(errorType = "WORD"))
        assertEquals(
            "mistakes?articleId=42&errorType=WORD",
            AppRoutes.mistakes(articleId = 42, errorType = "WORD"),
        )
    }

    @Test
    fun `AI 路由保持原样`() {
        assertEquals("ai?ids=1,2", AppRoutes.ai(listOf(1, 2)))
        assertEquals("ai?ids=1,2", AppRoutes.ai("1,2"))
        assertEquals("ai_history", AppRoutes.aiHistory())
        assertEquals("ai_history?section=analysis", AppRoutes.aiHistory("analysis"))
        assertEquals("ai_analysis/100", AppRoutes.aiAnalysis(100))
        assertEquals("ai_resume/8", AppRoutes.aiResume(8))
        assertEquals("ai_profile_edit/chat", AppRoutes.aiProfileEdit("chat"))
        assertEquals("ai_profile_edit/chat?id=x1", AppRoutes.aiProfileEdit("chat", profileId = "x1"))
    }

    @Test
    fun `NavHost 模板参数顺序与 builder 一致`() {
        assertEquals(
            "practice/{articleId}?mode={mode}&resume={resume}" +
                "&sectionMode={sectionMode}&configId={configId}&focusSentence={focusSentence}" +
                "&oneShot={oneShot}&budget={budget}&guide={guide}",
            AppRoutes.PRACTICE_PATTERN,
        )
        assertEquals(
            "knowledge_cards?limit={limit}&articleId={articleId}&tagId={tagId}&groupId={groupId}&focus={focus}",
            AppRoutes.KNOWLEDGE_CARDS_PATTERN,
        )
        assertEquals(
            "custom_cloze_edit/{articleId}?configId={configId}&pick={pick}&select={select}",
            AppRoutes.CUSTOM_CLOZE_EDIT_PATTERN,
        )
        assertEquals("reader/{articleId}?read={read}", AppRoutes.READER_PATTERN)
    }
}
