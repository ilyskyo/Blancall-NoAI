// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.ui.navigation

/**
 * 应用内路由的唯一事实来源。
 *
 * 为什么要有这个对象：导航是**字符串协议**，编译器不校验拼写、参数顺序和默认值。
 * 以前同一个页面在 20 多个文件里各写一遍 `"practice/$articleId?mode=..."`，
 * 参数顺序写反、默认值漏写、页面改名漏改，都只能在运行时炸。
 *
 * 约定：
 * 1. **路由串必须逐字节保持不变**。通知、深链、`RevealNav` 的基础路由匹配都直接把
 *    字符串当协议用，改动一个字都可能让旧通知点不开、转场丢失。因此 builder 只在
 *    参数非默认值时才追加 query，生成的串与迁移前手写的串完全一致。
 * 2. **参数顺序以模板为准**：builder 追加 query 的顺序必须与 [PATTERNS] 里模板的顺序一致。
 * 3. 需要转义的 query 值（`Uri.encode`）由调用方先编码再传入 —— builder 保持纯 Kotlin，
 *    才能在 JVM 单测里直接验证（`android.net.Uri` 在单测里是 stub）。
 *
 * 新增页面：先在这里登记模板 + builder，再在 `AppNavigation.kt` 用模板注册，最后改调用点。
 * `NavigationRouteGuardTest` 会拦住「用了没注册」和「又写回裸字符串」两种情况。
 */
object AppRoutes {

    // ══════════════════════════════════════════════════════
    // 静态路由（无参数）
    // ══════════════════════════════════════════════════════

    // 底部导航根页面
    const val HOME = "home"
    const val LIST = "list"
    const val OVERVIEW = "overview"
    const val PHILO = "philo"

    const val IMPORT = "import"
    const val IMPORT_DOC = "import_doc"
    const val SHARE_IMPORT = "share_import"
    const val ARTICLE_GROUPS = "article_groups"
    const val SEARCH = "search"
    const val SETTINGS = "settings"
    const val TODAY_PLAN = "today_plan"
    const val DUE_LIST = "due_list"
    const val ONBOARDING = "onboarding"
    const val GUIDE = "guide"
    const val HELP = "help"
    const val CONTENT_PACKS = "content_packs"
    const val PHILO_PACKS = "philo_packs"
    const val DATA_INTERCHANGE = "data_interchange"
    const val STUDY_FLOW = "study_flow"
    const val AI_CONFIG = "ai_config"

    // 基础页标识：路由的首个路径段，用于底部 tab 归属与转场分发。
    // 它们不是可直接导航的完整路由（reader / knowledge_cards 还用 builder 补参数）。
    const val READER_BASE = "reader"
    const val KNOWLEDGE_CARDS_BASE = "knowledge_cards"
    const val STATISTICS_BASE = "statistics"
    const val STUDY_TASK_BASE = "study_task"
    const val MISTAKES_BASE = "mistakes"

    // ══════════════════════════════════════════════════════
    // 参数化路由模板（NavHost 注册用，也是 builder 的顺序依据）
    // ══════════════════════════════════════════════════════

    const val ARTICLE_GROUP_PATTERN = "article_group/{groupId}"
    const val READER_PATTERN = "reader/{articleId}?read={read}"
    const val KNOWLEDGE_CARD_CONFIGS_PATTERN = "knowledge_card_configs/{articleId}"
    const val KNOWLEDGE_CARD_CONFIG_EDIT_PATTERN =
        "knowledge_card_config_edit/{articleId}?configId={configId}"
    const val CUSTOM_CLOZE_LIST_PATTERN = "custom_cloze_list/{articleId}?pick={pick}"
    const val CUSTOM_CLOZE_EDIT_PATTERN =
        "custom_cloze_edit/{articleId}?configId={configId}&pick={pick}&select={select}"
    const val QA_DICTATION_PATTERN = "qa_dictation/{articleId}"
    const val QA_DICTATION_GROUP_PATTERN = "qa_dictation_group/{articleIds}"
    const val PRACTICE_PATTERN = "practice/{articleId}?mode={mode}&resume={resume}" +
        "&sectionMode={sectionMode}&configId={configId}&focusSentence={focusSentence}" +
        "&oneShot={oneShot}&budget={budget}&guide={guide}"
    const val CROSS_PATTERN = "cross/{articleIds}?budget={budget}"
    const val STUDY_TASK_PATTERN = "study_task/{articleId}"
    const val TAG_MANAGER_PATTERN = "tag_manager?tagId={tagId}"
    const val TAG_PATTERN = "tag/{tagId}"
    const val KNOWLEDGE_CARDS_PATTERN =
        "knowledge_cards?limit={limit}&articleId={articleId}&tagId={tagId}&groupId={groupId}&focus={focus}"
    const val PHILO_CONTENT_PATTERN = "philo_content/{libraryId}"
    const val PDF_PREVIEW_PATTERN = "pdf_preview?asset={asset}&title={title}"
    const val PRACTICE_HISTORY_PATTERN = "practice_history?day={day}&errorType={errorType}"
    const val STATISTICS_PATTERN = "statistics/{articleId}"
    const val MISTAKES_PATTERN = "mistakes?articleId={articleId}&errorType={errorType}"
    const val AI_PATTERN = "ai?ids={ids}"
    const val AI_HISTORY_PATTERN = "ai_history?section={section}"
    const val AI_ANALYSIS_PATTERN = "ai_analysis/{createdAt}"
    const val AI_RESUME_PATTERN = "ai_resume/{sessionId}"
    const val AI_PROFILE_EDIT_PATTERN = "ai_profile_edit/{type}?id={id}"

    // ══════════════════════════════════════════════════════
    // 使用引导里的占位模板
    //
    // GuideAction.route 是一个「把 {id} 替换成真实文章 id」的模板，不是直接导航串，
    // 所以单独命名，避免和上面的 NavHost 模板（参数名不同）混用。
    // ══════════════════════════════════════════════════════

    const val GUIDE_READER_TEMPLATE = "reader/{id}"
    const val GUIDE_READER_MASK_TEMPLATE = "reader/{id}?read=true"
    const val GUIDE_PRACTICE_TEMPLATE = "practice/{id}?guide=true"
    const val GUIDE_CUSTOM_CLOZE_TEMPLATE = "custom_cloze_list/{id}"
    const val GUIDE_AI_TEMPLATE = "ai?ids={id}"

    /**
     * NavHost 参数名：模板、`navArgument`、读取三处共用同一常量。
     * 以前三处各写一遍字符串，改名时漏一处只会在运行时变成默认值（页面静默丢参）。
     */
    object Args {
        const val ARTICLE_ID = "articleId"
        const val READ = "read"
        const val GROUP_ID = "groupId"
        const val CONFIG_ID = "configId"
        const val PICK = "pick"
        const val SELECT = "select"
        const val ARTICLE_IDS = "articleIds"
        const val MODE = "mode"
        const val RESUME = "resume"
        const val SECTION_MODE = "sectionMode"
        const val FOCUS_SENTENCE = "focusSentence"
        const val ONE_SHOT = "oneShot"
        const val BUDGET = "budget"
        const val GUIDE = "guide"
        const val TAG_ID = "tagId"
        const val LIMIT = "limit"
        const val FOCUS = "focus"
        const val LIBRARY_ID = "libraryId"
        const val ASSET = "asset"
        const val TITLE = "title"
        const val DAY = "day"
        const val ERROR_TYPE = "errorType"
        const val IDS = "ids"
        const val SECTION = "section"
        const val CREATED_AT = "createdAt"
        const val SESSION_ID = "sessionId"
        const val TYPE = "type"
        const val ID = "id"
    }

    // ══════════════════════════════════════════════════════
    // Builders —— 生成的串必须与迁移前手写串逐字节一致
    // ══════════════════════════════════════════════════════

    fun articleGroup(groupId: Long): String = "article_group/$groupId"

    fun reader(articleId: Long, read: Boolean = false): String =
        if (read) "reader/$articleId?read=true" else "reader/$articleId"

    fun knowledgeCardConfigs(articleId: Long): String =
        "knowledge_card_configs/$articleId"

    fun knowledgeCardConfigEdit(articleId: Long, configId: Long? = null): String =
        if (configId != null) "knowledge_card_config_edit/$articleId?configId=$configId"
        else "knowledge_card_config_edit/$articleId"

    fun customClozeList(articleId: Long, pick: Boolean = false): String =
        if (pick) "custom_cloze_list/$articleId?pick=true" else "custom_cloze_list/$articleId"

    /**
     * [select] 是长按段落映射出的句子下标范围（含两端），进入编辑页时默认选中；
     * 默认值不入串，已有调用生成的串保持逐字节不变。
     */
    fun customClozeEdit(
        articleId: Long,
        configId: Long? = null,
        pick: Boolean = false,
        select: IntRange? = null,
    ): String {
        val params = buildList {
            if (configId != null) add("configId=$configId")
            if (pick) add("pick=true")
            if (select != null && select.first >= 0 && select.last >= select.first) {
                add("select=${select.first}-${select.last}")
            }
        }
        return if (params.isEmpty()) "custom_cloze_edit/$articleId"
        else "custom_cloze_edit/$articleId?" + params.joinToString("&")
    }

    fun qaDictation(articleId: Long): String = "qa_dictation/$articleId"

    fun qaDictationGroup(articleIds: List<Long>): String =
        qaDictationGroup(articleIds.joinToString(","))

    /** 已经用逗号拼好的 id 串（页面里本来就有这种局部变量）。 */
    fun qaDictationGroup(joinedArticleIds: String): String =
        "qa_dictation_group/$joinedArticleIds"

    /**
     * 练习页。[mode] / [sectionMode] 传枚举名；空串等同不限定。
     * 其余参数按模板顺序（mode, resume, sectionMode, configId, focusSentence,
     * oneShot, budget, guide）追加，默认值不入串。
     */
    fun practice(
        articleId: Long,
        mode: String? = null,
        resume: Boolean = false,
        sectionMode: String? = null,
        configId: Long = -1L,
        focusSentence: Int = -1,
        oneShot: Long = 0L,
        budget: Int = 0,
        guide: Boolean = false,
    ): String {
        val params = buildList {
            mode?.takeIf { it.isNotBlank() }?.let { add("mode=$it") }
            if (resume) add("resume=true")
            sectionMode?.takeIf { it.isNotBlank() }?.let { add("sectionMode=$it") }
            if (configId >= 0L) add("configId=$configId")
            if (focusSentence >= 0) add("focusSentence=$focusSentence")
            if (oneShot != 0L) add("oneShot=$oneShot")
            if (budget != 0) add("budget=$budget")
            if (guide) add("guide=true")
        }
        return if (params.isEmpty()) "practice/$articleId"
        else "practice/$articleId?" + params.joinToString("&")
    }

    fun cross(articleIds: List<Long>, budget: Int = 0): String =
        cross(articleIds.joinToString(","), budget)

    /** 已经用逗号拼好的 id 串。 */
    fun cross(joinedArticleIds: String, budget: Int = 0): String {
        val path = "cross/$joinedArticleIds"
        return if (budget != 0) "$path?budget=$budget" else path
    }

    fun studyTask(articleId: Long): String = "study_task/$articleId"

    fun tagManager(tagId: Long? = null): String =
        if (tagId != null) "tag_manager?tagId=$tagId" else "tag_manager"

    fun tag(tagId: Long): String = "tag/$tagId"

    /**
     * 知识卡片大卡片页。[focus] 是**已编码**的卡片键（调用方负责 `Uri.encode`）。
     */
    fun knowledgeCards(
        limit: Int = 0,
        articleId: Long = -1L,
        tagId: Long = -1L,
        groupId: Long = -1L,
        focus: String? = null,
    ): String {
        val params = buildList {
            if (limit != 0) add("limit=$limit")
            if (articleId >= 0L) add("articleId=$articleId")
            if (tagId >= 0L) add("tagId=$tagId")
            if (groupId >= 0L) add("groupId=$groupId")
            focus?.takeIf { it.isNotEmpty() }?.let { add("focus=$it") }
        }
        return if (params.isEmpty()) "knowledge_cards"
        else "knowledge_cards?" + params.joinToString("&")
    }

    fun philoContent(libraryId: String): String = "philo_content/$libraryId"

    /** [encodedAsset] / [encodedTitle] 必须已由调用方编码。 */
    fun pdfPreview(encodedAsset: String, encodedTitle: String? = null): String =
        if (encodedTitle != null) "pdf_preview?asset=$encodedAsset&title=$encodedTitle"
        else "pdf_preview?asset=$encodedAsset"

    fun practiceHistory(dayEpoch: Long = 0L, errorType: String? = null): String {
        val params = buildList {
            if (dayEpoch != 0L) add("day=$dayEpoch")
            errorType?.takeIf { it.isNotBlank() }?.let { add("errorType=$it") }
        }
        return if (params.isEmpty()) "practice_history"
        else "practice_history?" + params.joinToString("&")
    }

    fun statistics(articleId: Long): String = "statistics/$articleId"

    fun mistakes(articleId: Long = -1L, errorType: String? = null): String {
        val params = buildList {
            if (articleId >= 0L) add("articleId=$articleId")
            errorType?.takeIf { it.isNotBlank() }?.let { add("errorType=$it") }
        }
        return if (params.isEmpty()) "mistakes"
        else "mistakes?" + params.joinToString("&")
    }

    fun ai(articleIds: List<Long>): String = ai(articleIds.joinToString(","))

    /** 已经用逗号拼好的 id 串。 */
    fun ai(joinedArticleIds: String): String = "ai?ids=$joinedArticleIds"

    fun aiHistory(section: String? = null): String =
        if (section != null) "ai_history?section=$section" else "ai_history"

    fun aiAnalysis(createdAt: Long): String = "ai_analysis/$createdAt"

    fun aiResume(sessionId: Long): String = "ai_resume/$sessionId"

    fun aiProfileEdit(type: String, profileId: String? = null): String =
        if (profileId != null) "ai_profile_edit/$type?id=$profileId"
        else "ai_profile_edit/$type"

    // ══════════════════════════════════════════════════════
    // 导航守卫测试用的元数据
    //
    // 单测拿不到源码里的调用表达式求值结果，这里把「名字 → 路由串」显式列出来，
    // 让 `NavigationRouteGuardTest` 能校验：调用的每个目标都在 NavHost 注册过。
    // ══════════════════════════════════════════════════════

    /** 常量名 → 静态路由串。 */
    val staticRouteValues: Map<String, String> = mapOf(
        "HOME" to HOME,
        "LIST" to LIST,
        "OVERVIEW" to OVERVIEW,
        "PHILO" to PHILO,
        "IMPORT" to IMPORT,
        "IMPORT_DOC" to IMPORT_DOC,
        "SHARE_IMPORT" to SHARE_IMPORT,
        "ARTICLE_GROUPS" to ARTICLE_GROUPS,
        "SEARCH" to SEARCH,
        "SETTINGS" to SETTINGS,
        "TODAY_PLAN" to TODAY_PLAN,
        "DUE_LIST" to DUE_LIST,
        "ONBOARDING" to ONBOARDING,
        "GUIDE" to GUIDE,
        "HELP" to HELP,
        "CONTENT_PACKS" to CONTENT_PACKS,
        "PHILO_PACKS" to PHILO_PACKS,
        "DATA_INTERCHANGE" to DATA_INTERCHANGE,
        "STUDY_FLOW" to STUDY_FLOW,
        "AI_CONFIG" to AI_CONFIG,
    )

    /** 模板常量名 → 模板串。 */
    val patternValues: Map<String, String> = mapOf(
        "ARTICLE_GROUP_PATTERN" to ARTICLE_GROUP_PATTERN,
        "READER_PATTERN" to READER_PATTERN,
        "KNOWLEDGE_CARD_CONFIGS_PATTERN" to KNOWLEDGE_CARD_CONFIGS_PATTERN,
        "KNOWLEDGE_CARD_CONFIG_EDIT_PATTERN" to KNOWLEDGE_CARD_CONFIG_EDIT_PATTERN,
        "CUSTOM_CLOZE_LIST_PATTERN" to CUSTOM_CLOZE_LIST_PATTERN,
        "CUSTOM_CLOZE_EDIT_PATTERN" to CUSTOM_CLOZE_EDIT_PATTERN,
        "QA_DICTATION_PATTERN" to QA_DICTATION_PATTERN,
        "QA_DICTATION_GROUP_PATTERN" to QA_DICTATION_GROUP_PATTERN,
        "PRACTICE_PATTERN" to PRACTICE_PATTERN,
        "CROSS_PATTERN" to CROSS_PATTERN,
        "STUDY_TASK_PATTERN" to STUDY_TASK_PATTERN,
        "TAG_MANAGER_PATTERN" to TAG_MANAGER_PATTERN,
        "TAG_PATTERN" to TAG_PATTERN,
        "KNOWLEDGE_CARDS_PATTERN" to KNOWLEDGE_CARDS_PATTERN,
        "PHILO_CONTENT_PATTERN" to PHILO_CONTENT_PATTERN,
        "PDF_PREVIEW_PATTERN" to PDF_PREVIEW_PATTERN,
        "PRACTICE_HISTORY_PATTERN" to PRACTICE_HISTORY_PATTERN,
        "STATISTICS_PATTERN" to STATISTICS_PATTERN,
        "MISTAKES_PATTERN" to MISTAKES_PATTERN,
        "AI_PATTERN" to AI_PATTERN,
        "AI_HISTORY_PATTERN" to AI_HISTORY_PATTERN,
        "AI_ANALYSIS_PATTERN" to AI_ANALYSIS_PATTERN,
        "AI_RESUME_PATTERN" to AI_RESUME_PATTERN,
        "AI_PROFILE_EDIT_PATTERN" to AI_PROFILE_EDIT_PATTERN,
    )

    /**
     * 模板常量名 → 该模板的参数名列表（顺序与模板一致）。
     *
     * 这是给守卫测试用的第三份「可执行文档」：测试会把模板里的 `{arg}` 抽出来逐项比对，
     * 任何模板改参数却忘了同步这里，都会立刻变红。
     */
    val patternArgs: Map<String, List<String>> = mapOf(
        "ARTICLE_GROUP_PATTERN" to listOf(Args.GROUP_ID),
        "READER_PATTERN" to listOf(Args.ARTICLE_ID, Args.READ),
        "KNOWLEDGE_CARD_CONFIGS_PATTERN" to listOf(Args.ARTICLE_ID),
        "KNOWLEDGE_CARD_CONFIG_EDIT_PATTERN" to listOf(Args.ARTICLE_ID, Args.CONFIG_ID),
        "CUSTOM_CLOZE_LIST_PATTERN" to listOf(Args.ARTICLE_ID, Args.PICK),
        "CUSTOM_CLOZE_EDIT_PATTERN" to listOf(Args.ARTICLE_ID, Args.CONFIG_ID, Args.PICK, Args.SELECT),
        "QA_DICTATION_PATTERN" to listOf(Args.ARTICLE_ID),
        "QA_DICTATION_GROUP_PATTERN" to listOf(Args.ARTICLE_IDS),
        "PRACTICE_PATTERN" to listOf(
            Args.ARTICLE_ID, Args.MODE, Args.RESUME, Args.SECTION_MODE, Args.CONFIG_ID,
            Args.FOCUS_SENTENCE, Args.ONE_SHOT, Args.BUDGET, Args.GUIDE,
        ),
        "CROSS_PATTERN" to listOf(Args.ARTICLE_IDS, Args.BUDGET),
        "STUDY_TASK_PATTERN" to listOf(Args.ARTICLE_ID),
        "TAG_MANAGER_PATTERN" to listOf(Args.TAG_ID),
        "TAG_PATTERN" to listOf(Args.TAG_ID),
        "KNOWLEDGE_CARDS_PATTERN" to listOf(Args.LIMIT, Args.ARTICLE_ID, Args.TAG_ID, Args.GROUP_ID, Args.FOCUS),
        "PHILO_CONTENT_PATTERN" to listOf(Args.LIBRARY_ID),
        "PDF_PREVIEW_PATTERN" to listOf(Args.ASSET, Args.TITLE),
        "PRACTICE_HISTORY_PATTERN" to listOf(Args.DAY, Args.ERROR_TYPE),
        "STATISTICS_PATTERN" to listOf(Args.ARTICLE_ID),
        "MISTAKES_PATTERN" to listOf(Args.ARTICLE_ID, Args.ERROR_TYPE),
        "AI_PATTERN" to listOf(Args.IDS),
        "AI_HISTORY_PATTERN" to listOf(Args.SECTION),
        "AI_ANALYSIS_PATTERN" to listOf(Args.CREATED_AT),
        "AI_RESUME_PATTERN" to listOf(Args.SESSION_ID),
        "AI_PROFILE_EDIT_PATTERN" to listOf(Args.TYPE, Args.ID),
    )

    /** 所有参数化 builder 名 → 基础页（模板首个路径段）。 */
    val builderBaseRoutes: Map<String, String> = mapOf(
        "articleGroup" to "article_group",
        "reader" to "reader",
        "knowledgeCardConfigs" to "knowledge_card_configs",
        "knowledgeCardConfigEdit" to "knowledge_card_config_edit",
        "customClozeList" to "custom_cloze_list",
        "customClozeEdit" to "custom_cloze_edit",
        "qaDictation" to "qa_dictation",
        "qaDictationGroup" to "qa_dictation_group",
        "practice" to "practice",
        "cross" to "cross",
        "studyTask" to "study_task",
        "tagManager" to "tag_manager",
        "tag" to "tag",
        "knowledgeCards" to "knowledge_cards",
        "philoContent" to "philo_content",
        "pdfPreview" to "pdf_preview",
        "practiceHistory" to "practice_history",
        "statistics" to "statistics",
        "mistakes" to "mistakes",
        "ai" to "ai",
        "aiHistory" to "ai_history",
        "aiAnalysis" to "ai_analysis",
        "aiResume" to "ai_resume",
        "aiProfileEdit" to "ai_profile_edit",
    )
}
