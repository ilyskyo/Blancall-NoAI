// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.ui.theme

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.ilyskyo.blancall.algorithm.FsrsEngine
import com.ilyskyo.blancall.data.model.KnowledgeCardKind
import com.ilyskyo.blancall.ui.common.Motion
import com.ilyskyo.blancall.util.ImportLimits
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 应用偏好设置（SharedPreferences 持久化）
 */
object AppPrefs {
    /** 大卡片手势指引的 coachKey（单一来源，页面与引导页共用）。 */
    const val COACH_KNOWLEDGE_CARD_GESTURE = "knowledge_card_gesture"

    private lateinit var prefs: SharedPreferences

    private val _autoIndentEnabledFlow = MutableStateFlow(true)
    /** 段落首行自动缩进开关（导入时给未缩进段落补两格；关闭后不再新增缩进） */
    val autoIndentEnabledFlow: StateFlow<Boolean> = _autoIndentEnabledFlow.asStateFlow()

    private val _importSizeLimitEnabledFlow = MutableStateFlow(true)
    /** 导入大小限制开关（开启时按 50 MB 文件 / 5 万字正文截断；关闭后不设上限） */
    val importSizeLimitEnabledFlow: StateFlow<Boolean> = _importSizeLimitEnabledFlow.asStateFlow()

    /** 主题色索引（0=靛蓝 … 5=石墨）：权威来源已迁到 [AppearanceStore]（要能被备份带走） */
    val accentColorFlow: StateFlow<Int> get() = AppearanceStore.accentColorFlow

    private val _subtitleFlow = MutableStateFlow("Fill the blank, recall the knowledge.")
    /** 首页副标题（默认品牌标语，可自定义） */
    val subtitleFlow: StateFlow<String> = _subtitleFlow.asStateFlow()

    /** 浅色模式米黄底色开关：权威来源已迁到 [AppearanceStore] */
    val lightBeigeBackgroundFlow: StateFlow<Boolean> get() = AppearanceStore.lightBeigeBackgroundFlow

    private val _navLiquidGlassFlow = MutableStateFlow(true)
    /** 底部导航栏液态玻璃开关：关闭后玻璃层隐藏，回退纯色底（性能/功耗优先） */
    val navLiquidGlassFlow: StateFlow<Boolean> = _navLiquidGlassFlow.asStateFlow()

    private val _practiceBackWarningDisabledFlow = MutableStateFlow(false)
    /** 练习页返回未保存提示：勾选「不再提示」后置 true，返回直接退出不弹窗 */
    val practiceBackWarningDisabledFlow: StateFlow<Boolean> = _practiceBackWarningDisabledFlow.asStateFlow()

    private val _reviewTemplateFlow = MutableStateFlow("standard")
    /** 复习模板 ID（sprint / standard / deep） */
    val reviewTemplateFlow: StateFlow<String> = _reviewTemplateFlow.asStateFlow()

    private val _hiddenArticleIdsFlow = MutableStateFlow<Set<Long>>(emptySet())
    /** 首页隐藏的文章 ID 集合（仅从首页“最近文章”移除，不从文章列表删除） */
    val hiddenArticleIdsFlow: StateFlow<Set<Long>> = _hiddenArticleIdsFlow.asStateFlow()
    
    private val _firstLaunchDoneFlow = MutableStateFlow(false)
    /** 首次使用引导是否已完成（开屏页 + 欢迎帮助页只出现在第一次使用） */
    val firstLaunchDoneFlow: StateFlow<Boolean> = _firstLaunchDoneFlow.asStateFlow()
    
    private val _useSimilarityRatingFlow = MutableStateFlow(true)
    /** 练习评级方式：true=默写相似度→四档（FSRS-6 默认）；false=旧正确率→四档（回退） */
    val useSimilarityRatingFlow: StateFlow<Boolean> = _useSimilarityRatingFlow.asStateFlow()

    private val _builtInLibraryKeysFlow = MutableStateFlow<Set<String>>(emptySet())
    /** 已启用的内置素材库 key 集合（如 "western"=西方思想）。非空时底部导航栏显示「素材库」入口；可扩展多个库 */
    val builtInLibraryKeysFlow: StateFlow<Set<String>> = _builtInLibraryKeysFlow.asStateFlow()

    private val _onboardingSeenFlow = MutableStateFlow(false)
    /** 首次使用引导页是否已看过（首启展示一次，之后可在设置里重看） */
    val onboardingSeenFlow: StateFlow<Boolean> = _onboardingSeenFlow.asStateFlow()

    private val _libraryDisclaimerSeenFlow = MutableStateFlow<Set<String>>(emptySet())
    /** 已看过「非官方内容免责提示」的素材库 id 集合（如 "gaokao"），每个库首次打开提示一次 */
    val libraryDisclaimerSeenFlow: StateFlow<Set<String>> = _libraryDisclaimerSeenFlow.asStateFlow()

    private val _pdfViewModeFlow = MutableStateFlow("text")
    /** PDF 预览视图模式：text=纯文本排版，image=原 PDF 图片渲染；跨篇目持久记忆 */
    val pdfViewModeFlow: StateFlow<String> = _pdfViewModeFlow.asStateFlow()

    /**
     * 触感强度：off / light / standard / strong，默认 standard。
     * 存字符串而不是枚举：本对象不依赖 ui 层类型（枚举在 ui.common.Haptics 里），
     * 也便于两版各自加同一条 key 时不必同步枚举定义。
     */
    private val _hapticLevelFlow = MutableStateFlow("standard")
    val hapticLevelFlow: StateFlow<String> = _hapticLevelFlow.asStateFlow()

    /** 保留错题手写墨迹（错题回顾）：默认开启；关闭后新练习不再存档，已存数据保留 */
    private val _keepInkEnabledFlow = MutableStateFlow(true)
    val keepInkEnabledFlow: StateFlow<Boolean> = _keepInkEnabledFlow.asStateFlow()

    /**
     * 手写面板下方的符号栏（标点快捷排）是否显示，默认显示。
     *
     * 与 [handwritingSymbolsCjkFlow] 是两层：本开关回答「有没有这一排」，
     * 那两项回答「这一排是哪几个字」。关掉的真实场景是小屏 / 分屏时想把那一行
     * 高度让给书写区，或者用户的标点本来就全靠手写。
     */
    private val _handwritingSymbolBarFlow = MutableStateFlow(true)
    val handwritingSymbolBarFlow: StateFlow<Boolean> = _handwritingSymbolBarFlow.asStateFlow()

    /**
     * 符号栏的中文 / 英文两套字符，按文种各取一套（空串 = 该文种不显示这一排）。
     *
     * 为什么存字符串而不是字符集合：符号里有全角标点、也有 ↑↓⇌ 这类非 ASCII 字符，
     * 字符串是最省事、也最容易被备份/导出工具原样搬运的形态。解析见
     * `ui.handwriting.symbolsOf`（按 UTF-16 码元拆，非 BMP 字符会丢弃）。
     *
     * 默认值与旧实现写死的 PUNCT_CJK / PUNCT_LATIN 逐字一致 —— 升级不改变任何手感。
     */
    private val _handwritingSymbolsCjkFlow = MutableStateFlow(DEFAULT_SYMBOLS_CJK)
    val handwritingSymbolsCjkFlow: StateFlow<String> = _handwritingSymbolsCjkFlow.asStateFlow()
    private val _handwritingSymbolsLatinFlow = MutableStateFlow(DEFAULT_SYMBOLS_LATIN)
    val handwritingSymbolsLatinFlow: StateFlow<String> = _handwritingSymbolsLatinFlow.asStateFlow()

    /**
     * 低相似度识别是否**直接上屏**，默认关。
     *
     * - 关 = 现状：top-1 置信度不足 0.80、或与 top-2 拉不开 0.15 时，停在候选条等用户点选；
     * - 开 = 中文单字与连写都直接取 top-1（用户原话「低相似度不选字，直接上最高相似度的」）。
     *
     * 边界（刻意不给开关）：**拉丁整词路径不受影响**（那里用的是整词阈值与答案先验，
     * 见 `latinWordChars`）；**两道守卫也不放开** —— 「疑似多字切不开」与「期望字在
     * 字表外」拦的是「写错了自己也不知道」，那和「懒得挑字」不是同一件事。
     */
    private val _handwritingAutoCommitWeakFlow = MutableStateFlow(false)
    val handwritingAutoCommitWeakFlow: StateFlow<Boolean> = _handwritingAutoCommitWeakFlow.asStateFlow()

    private val _handwritingInputEnabledFlow = MutableStateFlow(false)
    /**
     * 作答输入方式：false=键盘输入（默认），true=手写输入。
     *
     * 用户明确要求「选了笔就一直用笔，直到自己切回键盘」——因此这是**跨页面、跨启动持久**的偏好，
     * 而不是每次进练习页都要重新点一次的一次性开关。切换入口是答题输入框**内部右下角**的
     * 「手写/键盘」按钮。
     */
    val handwritingInputEnabledFlow: StateFlow<Boolean> = _handwritingInputEnabledFlow.asStateFlow()

    /**
     * 作答输入框里的「手写/键盘」切换胶囊是否显示，默认显示。
     *
     * 关掉只是**隐藏入口**，不改 [handwritingInputEnabled]：最后一次使用的方式继续生效，
     * 想换方式时到设置页「阅读与练习 → 练习」里改。
     */
    private val _handwritingModeSwitchFlow = MutableStateFlow(true)
    val handwritingModeSwitchFlow: StateFlow<Boolean> = _handwritingModeSwitchFlow.asStateFlow()

    private val _articleTagFilterFlow = MutableStateFlow<Set<Long>>(emptySet())
    /** 文章列表标签筛选：选中的标签 id 集合（空且 includeUntagged=false 时 = 不筛选「全部」） */
    val articleTagFilterFlow: StateFlow<Set<Long>> = _articleTagFilterFlow.asStateFlow()

    private val _articleTagIncludeUntaggedFlow = MutableStateFlow(false)
    /** 文章列表标签筛选：是否同时包含「未分类」（无标签）文章 */
    val articleTagIncludeUntaggedFlow: StateFlow<Boolean> = _articleTagIncludeUntaggedFlow.asStateFlow()

    /** 文章列表文章组筛选：0 = 全部，-1 = 未分组，>0 = 指定组 id */
    private val _articleGroupFilterFlow = MutableStateFlow(0L)
    val articleGroupFilterFlow: StateFlow<Long> = _articleGroupFilterFlow.asStateFlow()

    private val _knowledgeCardTagFilterFlow = MutableStateFlow<Set<Long>>(emptySet())
    /** 知识卡片抽句范围标签筛选：选中的标签 id 集合（空 = 标签维度不限） */
    val knowledgeCardTagFilterFlow: StateFlow<Set<Long>> = _knowledgeCardTagFilterFlow.asStateFlow()

    private val _knowledgeCardKindFlow = MutableStateFlow(KnowledgeCardKind.SENTENCE)
    /** 知识卡片的“卡型”：问答卡片 / 句子卡片。 */
    val knowledgeCardKindFlow: StateFlow<KnowledgeCardKind> = _knowledgeCardKindFlow.asStateFlow()

    /**
     * 「句子卡片」回忆面是否挖空遮挡：true（默认）= 先只给每分句首字，揭晓后才看整句。
     * 关掉即整句直出 —— 那是「快速过一遍」的用法，与默认的「先回忆再自评」是两种节奏，
     * 所以它必须是用户可切换并可记住的选择，而不是写死的。
     */

    /**
     * 「字数提示」：在每个挖空旁标出这一空有几个字（句子挖空才有多字数，字词挖空恒为 1）。
     * 与 [hintContentEnabled] 是两个独立维度 —— 用户可能只想看长度、不想被喂字。
     */
    private val _hintLengthEnabledFlow = MutableStateFlow(true)
    val hintLengthEnabledFlow: StateFlow<Boolean> = _hintLengthEnabledFlow.asStateFlow()

    /**
     * 「内容提示」：超时后先淡显下一个字（弱）、再自动填入（强）。
     * 旧版只有一个总开关 `show_hints`，无法与字数提示分开；这里拆成独立项，两个维度可任意组合。
     */
    private val _hintContentEnabledFlow = MutableStateFlow(true)
    val hintContentEnabledFlow: StateFlow<Boolean> = _hintContentEnabledFlow.asStateFlow()

    /**
     * 「标点提示」：把空内被挖去的标点（逗号、顿号等）按原样显示，默认开。
     * 默认开的原因：空可能被挖成一大段，空内不给标点就连
     * 「这一空是一句还是五句」都看不出来，等于把断句也一起交给运气。
     * 标点不是要默写的字，照原样显示不泄露任何答案；想要更硬的难度可在提示设置里关掉。
     */
    private val _hintPunctuationEnabledFlow = MutableStateFlow(true)
    val hintPunctuationEnabledFlow: StateFlow<Boolean> = _hintPunctuationEnabledFlow.asStateFlow()

    /**
     * 已看过的「使用指引」key 集合（CoachMark 一次性提示）。
     * 用集合而不是一堆 boolean：每加一处引导不必再动一次 AppPrefs；
     * 设置页的「重新播放使用指引」就是把它清空。
     */
    private val _coachSeenFlow = MutableStateFlow<Set<String>>(emptySet())
    val coachSeenFlow: StateFlow<Set<String>> = _coachSeenFlow.asStateFlow()
    /** 知识卡片的“卡型”：问答卡片 / 句子卡片。 */
    var knowledgeCardKind: KnowledgeCardKind
        get() = if (::prefs.isInitialized) {
            prefs.getString("knowledge_card_kind", null)
                ?.let { runCatching { KnowledgeCardKind.valueOf(it) }.getOrNull() }
                ?: _knowledgeCardKindFlow.value
        } else {
            _knowledgeCardKindFlow.value
        }
        set(value) {
            if (::prefs.isInitialized) {
                prefs.edit { putString("knowledge_card_kind", value.name) }
                _knowledgeCardKindFlow.value = value
            }
        }

    private val _sentenceClozeEnabledFlow = MutableStateFlow(true)
    val sentenceClozeEnabledFlow: StateFlow<Boolean> = _sentenceClozeEnabledFlow.asStateFlow()
    /**
     * 「首次见到的句子也遮挡」（默认关 = 新句先给全文认读）。
     * 只在 [sentenceClozeEnabled] 为真时有意义 —— 总开关关掉时本项不生效。
     */
    private val _sentenceClozeNewEnabledFlow = MutableStateFlow(false)
    val sentenceClozeNewEnabledFlow: StateFlow<Boolean> = _sentenceClozeNewEnabledFlow.asStateFlow()

    private val _sentenceTapExitEnabledFlow = MutableStateFlow(false)
    /** 点按评级换卡时是否播放「旧卡向上飞出」的动画 */
    val sentenceTapExitEnabledFlow: StateFlow<Boolean> = _sentenceTapExitEnabledFlow.asStateFlow()

    private val _sentenceTapExitSpeedFlow = MutableStateFlow(Motion.TAP_EXIT_DEFAULT_SPEED)
    /** 点按飞出速率读数（0f 最慢 … 1f 最快） */
    val sentenceTapExitSpeedFlow: StateFlow<Float> = _sentenceTapExitSpeedFlow.asStateFlow()

    private val _knowledgeCardArticleFilterFlow = MutableStateFlow<Set<Long>>(emptySet())
    /** 句子卡片抽句范围文章筛选：选中的文章 id 集合（空 = 文章维度不限；与标签维度组合见 resolveSentencePool） */
    val knowledgeCardArticleFilterFlow: StateFlow<Set<Long>> = _knowledgeCardArticleFilterFlow.asStateFlow()

    private val _readingFontFlow = MutableStateFlow(17f)
    /** 阅读字号(px)，14~24 可调 */
    val readingFontFlow: StateFlow<Float> = _readingFontFlow.asStateFlow()

    private val _readingLineHeightFlow = MutableStateFlow(2.0f)
    /** 阅读行距（行高倍数，1.4~2.4） */
    val readingLineHeightFlow: StateFlow<Float> = _readingLineHeightFlow.asStateFlow()

    private val _readingBgModeFlow = MutableStateFlow(0)
    /** 阅读背景模式：0=跟随主题 1=米白纸张 2=纯白（深色模式永远纯黑） */
    val readingBgModeFlow: StateFlow<Int> = _readingBgModeFlow.asStateFlow()

    private val _readingLayoutModeFlow = MutableStateFlow(0)
    /** 阅读布局模式：0=整篇滚动 1=章节翻页 */
    val readingLayoutModeFlow: StateFlow<Int> = _readingLayoutModeFlow.asStateFlow()

    private val _readingFontFamilyFlow = MutableStateFlow(0)
    /** 阅读字体：0=系统默认 1=宋体 2=黑体 3=等宽 */
    val readingFontFamilyFlow: StateFlow<Int> = _readingFontFamilyFlow.asStateFlow()

    private val _readingFontIdFlow = MutableStateFlow("0")
    /** 阅读字体 id（预设/系统字体路径/导入字体），字体选择唯一权威来源 */
    val readingFontIdFlow: StateFlow<String> = _readingFontIdFlow.asStateFlow()

    private val _readingFontWeightFlow = MutableStateFlow(400)
    /** 阅读字重：霞鹜文楷为 300/400/500 三个真实字重，其余字体为 400/700 两档 */
    val readingFontWeightFlow: StateFlow<Int> = _readingFontWeightFlow.asStateFlow()

    private val _readingOcclusionEnabledFlow = MutableStateFlow(false)
    /** 是否启用阅读背诵遮挡 */
    val readingOcclusionEnabledFlow: StateFlow<Boolean> = _readingOcclusionEnabledFlow.asStateFlow()

    private val _readingOcclusionModeFlow = MutableStateFlow("long")
    /** 阅读遮挡强度：long=长遮挡（遮多）/ short=短遮挡（遮少）/ mixed=混合长短遮挡 */
    val readingOcclusionModeFlow: StateFlow<String> = _readingOcclusionModeFlow.asStateFlow()

    private val _readingOcclusionColorFlow = MutableStateFlow(0)
    /** 阅读遮挡挡片颜色索引（0-5 马卡龙淡色） */
    val readingOcclusionColorFlow: StateFlow<Int> = _readingOcclusionColorFlow.asStateFlow()

    private val _readingOcclusionCustomConfigIdFlow = MutableStateFlow(-1L)
    /** 当前使用的自定义遮挡配置 id（配合 readingOcclusionMode == "custom"；-1 = 未选择） */
    val readingOcclusionCustomConfigIdFlow: StateFlow<Long> = _readingOcclusionCustomConfigIdFlow.asStateFlow()

    // ── 设置页布局：紧凑（概览 + 二级页）/ 完整（分区平铺）──
    // 存「紧凑」这个正向语义而不是「完整」：默认值必须与新装用户看到的一致，
    // 若存负向 key（默认 false = 紧凑），读代码的人会把 false 当成「没配置」而写反分支。
    // 不进备份：布局形态是设备上的界面偏好，换机后跟着数据走没有意义（AppPrefs 本身也不在备份包里）。
    private val _settingsCompactFlow = MutableStateFlow(true)
    val settingsCompactFlow: StateFlow<Boolean> = _settingsCompactFlow.asStateFlow()

    /** 是否已看过「双击标题可切换布局」的一次性引导（看过就不再出现） */
    private val _settingsLayoutHintSeenFlow = MutableStateFlow(false)
    val settingsLayoutHintSeenFlow: StateFlow<Boolean> = _settingsLayoutHintSeenFlow.asStateFlow()

    @SuppressLint("ApplySharedPref")
    fun init(context: Context) {
        prefs = context.applicationContext.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        _autoIndentEnabledFlow.value = prefs.getBoolean("auto_indent_enabled", true)
        _importSizeLimitEnabledFlow.value = prefs.getBoolean("import_size_limit_enabled", true)
        ImportLimits.enabled = _importSizeLimitEnabledFlow.value
        _subtitleFlow.value = prefs.getString("subtitle", "Fill the blank, recall the knowledge.") ?: "Fill the blank, recall the knowledge."
        _navLiquidGlassFlow.value = prefs.getBoolean("nav_liquid_glass", true)
        _practiceBackWarningDisabledFlow.value = prefs.getBoolean("practice_back_warning_disabled", false)
        _reviewTemplateFlow.value = prefs.getString("review_template", "standard") ?: "standard"
        _hiddenArticleIdsFlow.value = prefs.getStringSet("hidden_articles", emptySet())
            ?.mapNotNull { it.toLongOrNull() }?.toSet() ?: emptySet()
        _firstLaunchDoneFlow.value = prefs.getBoolean("first_launch_done", false)
        _useSimilarityRatingFlow.value = prefs.getBoolean("use_similarity_rating", true)
        _builtInLibraryKeysFlow.value = prefs.getStringSet("built_in_library_keys", emptySet())?.toSet() ?: emptySet()
        _onboardingSeenFlow.value = prefs.getBoolean("onboarding_seen", false)
        _libraryDisclaimerSeenFlow.value = prefs.getStringSet("library_disclaimer_seen", emptySet())?.toSet() ?: emptySet()
        _pdfViewModeFlow.value = prefs.getString("pdf_view_mode", "text") ?: "text"
        _hapticLevelFlow.value = prefs.getString("haptic_level", "standard") ?: "standard"
        _settingsCompactFlow.value = prefs.getBoolean("settings_layout_compact", true)
        _settingsLayoutHintSeenFlow.value = prefs.getBoolean("settings_layout_hint_seen", false)
        _handwritingInputEnabledFlow.value = prefs.getBoolean("handwriting_input_enabled", false)
        _handwritingModeSwitchFlow.value = prefs.getBoolean("handwriting_mode_switch", true)
        _keepInkEnabledFlow.value = prefs.getBoolean("keep_ink_enabled", true)
        _handwritingSymbolBarFlow.value = prefs.getBoolean("handwriting_symbol_bar", true)
        _handwritingSymbolsCjkFlow.value = normalizeSymbols(
            prefs.getString("handwriting_symbols_cjk", DEFAULT_SYMBOLS_CJK) ?: DEFAULT_SYMBOLS_CJK
        )
        _handwritingSymbolsLatinFlow.value = normalizeSymbols(
            prefs.getString("handwriting_symbols_latin", DEFAULT_SYMBOLS_LATIN) ?: DEFAULT_SYMBOLS_LATIN
        )
        _handwritingAutoCommitWeakFlow.value = prefs.getBoolean("handwriting_auto_commit_weak", false)
        _articleTagFilterFlow.value = prefs.getStringSet("article_tag_filter", emptySet())
            ?.mapNotNull { it.toLongOrNull() }?.toSet() ?: emptySet()
        _articleTagIncludeUntaggedFlow.value = prefs.getBoolean("article_tag_include_untagged", false)
        _articleGroupFilterFlow.value = prefs.getLong("article_group_filter", 0L)
        // 抽卡范围筛选：优先读新键；旧键 sentence_* 仅做一次性读取迁移，不再写入。
        val tagFilter = preferNewPref(
            prefs.getStringSet("knowledge_card_tag_filter", null),
            prefs.getStringSet("sentence_tag_filter", null),
        )
        _knowledgeCardTagFilterFlow.value = parseIdSet(tagFilter)
        val articleFilter = preferNewPref(
            prefs.getStringSet("knowledge_card_article_filter", null),
            prefs.getStringSet("sentence_article_filter", null),
        )
        _knowledgeCardArticleFilterFlow.value = parseIdSet(articleFilter)
        _knowledgeCardKindFlow.value = prefs.getString("knowledge_card_kind", null)
            ?.let { runCatching { KnowledgeCardKind.valueOf(it) }.getOrNull() }
            ?: KnowledgeCardKind.SENTENCE
        _sentenceClozeEnabledFlow.value = prefs.getBoolean("sentence_cloze_enabled", true)
        _sentenceClozeNewEnabledFlow.value = prefs.getBoolean("sentence_cloze_new_enabled", false)
        _sentenceTapExitEnabledFlow.value = prefs.getBoolean("sentence_tap_exit_enabled", false)
        _sentenceTapExitSpeedFlow.value =
            prefs.getFloat("sentence_tap_exit_speed", Motion.TAP_EXIT_DEFAULT_SPEED).coerceIn(0f, 1f)
        _hintLengthEnabledFlow.value = prefs.getBoolean("hint_length_enabled", true)
        _hintContentEnabledFlow.value = prefs.getBoolean("hint_content_enabled", true)
        _hintPunctuationEnabledFlow.value = prefs.getBoolean("hint_punctuation_enabled", true)
        // 使用指引看过记录：旧键 "sentence_card_gesture" 迁移为 "knowledge_card_gesture"，
        // 避免升级后同一个指引又弹一次。
        val seen = prefs.getStringSet("coach_seen", emptySet()) ?: emptySet()
        _coachSeenFlow.value = seen.mapTo(HashSet(seen.size)) { migrateCoachSeenKey(it) }
        _readingFontFlow.value = prefs.getFloat("reading_font", 17f).coerceIn(14f, 36f)
        _readingLineHeightFlow.value = prefs.getFloat("reading_line_height", 2.0f).coerceIn(1.4f, 2.4f)
        _readingBgModeFlow.value = prefs.getInt("reading_bg_mode", 0)
        _readingLayoutModeFlow.value = prefs.getInt("reading_layout_mode", 0).coerceIn(0, 1)
        _readingFontFamilyFlow.value = prefs.getInt("reading_font_family", 0).coerceIn(0, 3)
        // 阅读字体 id（"0".."3"=预设；绝对路径=系统字体；"imp:x"=导入字体）。
        // 首次升级迁移：旧版仅有 reading_font_family，将其转换为等价 fontId 保留用户选择。
        if (!prefs.contains("reading_font_id")) {
            _readingFontIdFlow.value = prefs.getInt("reading_font_family", 0).coerceIn(0, 3).toString()
        } else {
            _readingFontIdFlow.value = prefs.getString("reading_font_id", "0") ?: "0"
        }
        _readingFontWeightFlow.value = prefs.getInt("reading_font_weight", 400).coerceIn(300, 900)
        _readingOcclusionEnabledFlow.value = prefs.getBoolean("reading_occlusion_enabled", false)
        _readingOcclusionModeFlow.value =
            prefs.getString("reading_occlusion_mode", "long")?.takeIf { it in setOf("long", "short", "mixed", "custom") } ?: "long"
        _readingOcclusionColorFlow.value = prefs.getInt("reading_occlusion_color", 0).coerceIn(0, 5)
        _readingOcclusionCustomConfigIdFlow.value = prefs.getLong("reading_occlusion_custom_config_id", -1L)
    }

    /** 导入大小限制开关：同步到 [ImportLimits]，供文件解析与各导入页读取 */
    var importSizeLimitEnabled: Boolean
        get() = if (::prefs.isInitialized) prefs.getBoolean("import_size_limit_enabled", true) else true
        set(value) {
            if (::prefs.isInitialized) {
                prefs.edit { putBoolean("import_size_limit_enabled", value) }
                _importSizeLimitEnabledFlow.value = value
                ImportLimits.enabled = value
            }
        }

    /** 段落首行自动缩进开关 */
    var autoIndentEnabled: Boolean
        get() = if (::prefs.isInitialized) prefs.getBoolean("auto_indent_enabled", true) else true
        set(value) {
            if (::prefs.isInitialized) {
                prefs.edit { putBoolean("auto_indent_enabled", value) }
                _autoIndentEnabledFlow.value = value
            }
        }

    var accentColorIndex: Int
        get() = AppearanceStore.state.value.accentIndex
        set(value) { AppearanceStore.setAccentIndex(value) }

    var subtitle: String
        get() = if (::prefs.isInitialized) prefs.getString("subtitle", "Fill the blank, recall the knowledge.") ?: "Fill the blank, recall the knowledge." else "Fill the blank, recall the knowledge."
        set(value) {
            if (::prefs.isInitialized) {
                prefs.edit { putString("subtitle", value) }
                _subtitleFlow.value = value
            }
        }

    /**
     * 「句子卡片」是否开启挖空遮挡（默认开）。
     * 这是用户对**记忆方式**的长期偏好，必须被记住且随时可改。
     */
    var sentenceClozeEnabled: Boolean
        get() = if (::prefs.isInitialized) prefs.getBoolean("sentence_cloze_enabled", true) else true
        set(value) {
            if (::prefs.isInitialized) {
                prefs.edit { putBoolean("sentence_cloze_enabled", value) }
                _sentenceClozeEnabledFlow.value = value
            }
        }

    /**
     * 首次见到的句子（从没评过级的新句）是否也遮挡，默认关。
     * 关 = 新句先给全文（输入），遮 = 连新句也先考一次（Anki 式正反面）。
     */
    var sentenceClozeNewEnabled: Boolean
        get() = if (::prefs.isInitialized) prefs.getBoolean("sentence_cloze_new_enabled", false) else false
        set(value) {
            if (::prefs.isInitialized) {
                prefs.edit { putBoolean("sentence_cloze_new_enabled", value) }
                _sentenceClozeNewEnabledFlow.value = value
            }
        }

    /**
     * 点按评级换卡时是否播放「旧卡向上飞出」的动画。
     * 只影响点击 → 不影响上下滑动翻卡（那是手势本体，没有开关）。
     */
    var sentenceTapExitEnabled: Boolean
        get() = if (::prefs.isInitialized) prefs.getBoolean("sentence_tap_exit_enabled", false) else false
        set(value) {
            if (::prefs.isInitialized) {
                prefs.edit { putBoolean("sentence_tap_exit_enabled", value) }
                _sentenceTapExitEnabledFlow.value = value
            }
        }

    /** 点按飞出速率读数（0f 最慢 … 1f 最快）；落盘请用 [previewSentenceTapExitSpeed] + [flushSentenceTapExitSpeed] */
    val sentenceTapExitSpeed: Float
        get() = if (::prefs.isInitialized) _sentenceTapExitSpeedFlow.value else Motion.TAP_EXIT_DEFAULT_SPEED

    /**
     * 拖动中只改内存：每帧落盘会把 UI 卡住（AtomicFiles 每次 fsync + rename），
     * 与 [AppearanceStore.preview] 同一套纪律。松手时调 [flushSentenceTapExitSpeed]。
     */
    fun previewSentenceTapExitSpeed(speed: Float) {
        _sentenceTapExitSpeedFlow.value = speed.coerceIn(0f, 1f)
    }

    /** 把拖动期间的速率写回磁盘（只在 onValueChangeFinished 调一次） */
    fun flushSentenceTapExitSpeed() {
        if (!::prefs.isInitialized) return
        prefs.edit { putFloat("sentence_tap_exit_speed", _sentenceTapExitSpeedFlow.value.coerceIn(0f, 1f)) }
    }

    /** 挖空旁是否标出字数 */
    var hintLengthEnabled: Boolean
        get() = if (::prefs.isInitialized) prefs.getBoolean("hint_length_enabled", true) else true
        set(value) {
            if (::prefs.isInitialized) {
                prefs.edit { putBoolean("hint_length_enabled", value) }
                _hintLengthEnabledFlow.value = value
            }
        }

    /** 超时是否给内容提示（淡显 → 自动填字） */
    var hintContentEnabled: Boolean
        get() = if (::prefs.isInitialized) prefs.getBoolean("hint_content_enabled", true) else true
        set(value) {
            if (::prefs.isInitialized) {
                prefs.edit { putBoolean("hint_content_enabled", value) }
                _hintContentEnabledFlow.value = value
            }
        }

    /** 空内被挖去的标点是否按原样显示（默认开） */
    var hintPunctuationEnabled: Boolean
        get() = if (::prefs.isInitialized) prefs.getBoolean("hint_punctuation_enabled", true) else false
        set(value) {
            if (::prefs.isInitialized) {
                prefs.edit { putBoolean("hint_punctuation_enabled", value) }
                _hintPunctuationEnabledFlow.value = value
            }
        }

    /** 标记某条使用指引已看过 */
    fun markCoachSeen(key: String) {
        if (!::prefs.isInitialized) return
        val next = _coachSeenFlow.value + key
        prefs.edit { putStringSet("coach_seen", next) }
        _coachSeenFlow.value = next
    }

    /** 单条重播：把某条指引重新标为未看过，供「使用引导」逐条现场演示 */
    fun unmarkCoachSeen(key: String) {
        if (!::prefs.isInitialized) return
        if (key !in _coachSeenFlow.value) return
        val next = _coachSeenFlow.value - key
        prefs.edit { putStringSet("coach_seen", next) }
        _coachSeenFlow.value = next
    }

    /** 「重新播放使用指引」：清空已看记录，下次进入各页会重新演示 */
    fun resetCoachMarks() {
        if (!::prefs.isInitialized) return
        prefs.edit { putStringSet("coach_seen", emptySet()) }
        _coachSeenFlow.value = emptySet()
    }

    /**
     * 浅色模式米黄底色开关（深色模式始终纯黑）。
     *
     * ⚠️ 已迁至 [AppearanceStore]（要能被一键备份带走），这里保留转发只为不打断旧调用点。
     */
    var lightBeigeBackgroundEnabled: Boolean
        get() = AppearanceStore.state.value.beigeBackground
        set(value) { AppearanceStore.update { it.copy(beigeBackground = value) } }

    /** 底部导航栏液态玻璃开关（关闭后回退纯色底） */
    var navLiquidGlassEnabled: Boolean
        get() = if (::prefs.isInitialized) prefs.getBoolean("nav_liquid_glass", true) else true
        set(value) {
            if (::prefs.isInitialized) {
                prefs.edit { putBoolean("nav_liquid_glass", value) }
                _navLiquidGlassFlow.value = value
            }
        }

    /** 练习页返回未保存提示开关（勾选「不再提示」后 true：返回直接退出） */
    var practiceBackWarningDisabled: Boolean
        get() = if (::prefs.isInitialized) prefs.getBoolean("practice_back_warning_disabled", false) else false
        set(value) {
            if (::prefs.isInitialized) {
                prefs.edit { putBoolean("practice_back_warning_disabled", value) }
                _practiceBackWarningDisabledFlow.value = value
            }
        }

    var reviewTemplateId: String
        get() = if (::prefs.isInitialized) prefs.getString("review_template", "standard") ?: "standard" else "standard"
        set(value) {
            if (::prefs.isInitialized) {
                prefs.edit { putString("review_template", value) }
                _reviewTemplateFlow.value = value
                // 同步 FSRS 目标留存率（「复习频率」设置 = FSRS 复习强度）
                FsrsEngine.configure(FsrsEngine.DEFAULT_PARAMS, FsrsEngine.retentionForTemplate(value))
            }
        }

    /** 将文章加入首页隐藏列表（仅从首页"最近文章"移除，不从文章列表删除） */
    fun hideArticleFromHome(id: Long) {
        if (::prefs.isInitialized) {
            val current = _hiddenArticleIdsFlow.value
            if (id !in current) {
                val updated = current + id
                prefs.edit { putStringSet("hidden_articles", updated.map { it.toString() }.toSet()) }
                _hiddenArticleIdsFlow.value = updated
            }
        }
    }

    /**
     * 上次已提示「学习数据」弹窗时的累计练习次数（-1 = 尚未建立基线）。
     * 首页学习数据弹窗只在**做完一次新练习**后弹，故需要一条跨进程的基线：
     * 冷启动时记录是异步读盘的，先见空列表再变真实值，只看次数会把历史练习误判成「刚做完」。
     */
    fun statsPopupBaseline(): Int =
        if (::prefs.isInitialized) prefs.getInt("stats_popup_baseline", -1) else -1

    /** 记录「学习数据」弹窗基线（见 [statsPopupBaseline]） */
    fun setStatsPopupBaseline(practices: Int) {
        if (::prefs.isInitialized) prefs.edit { putInt("stats_popup_baseline", practices) }
    }

    // ── 赞赏邀请（完成态轻入口，见 ui/common/DonationInvite.kt）──

    /**
     * 累计「完成一次挖空练习 / 走完一轮句子卡」的次数。
     * 赞赏邀请的门槛依据：不足 5 次说明用户还没验证过产品价值，此时请求只会消耗信任
     * （KC/Mak/Ofek：价值低时「用后付费」的效应会逆转）。
     */
    val donationCompletionCount: Int
        get() = if (::prefs.isInitialized) prefs.getInt("donation_completion_count", 0) else 0

    /** 累计一次完成事件。只由评分卡与句子卡完成页调用，避免任何一处重复计数。 */
    fun noteDonationCompletion() {
        if (::prefs.isInitialized) {
            prefs.edit { putInt("donation_completion_count", donationCompletionCount + 1) }
        }
    }

    /** 赞赏邀请上次出现的时刻（0 = 从未出现）。既是冷却锚点，也是跨位置的去重锁。 */
    var donationInviteShownAt: Long
        get() = if (::prefs.isInitialized) prefs.getLong("donation_invite_shown_at", 0L) else 0L
        set(value) {
            if (::prefs.isInitialized) prefs.edit { putLong("donation_invite_shown_at", value) }
        }

    /** 用户点过「不再提示」——此后任何位置都不再出现邀请，且不再累加展示次数。 */
    var donationInviteDismissed: Boolean
        get() = if (::prefs.isInitialized) prefs.getBoolean("donation_invite_dismissed", false) else false
        set(value) {
            if (::prefs.isInitialized) prefs.edit { putBoolean("donation_invite_dismissed", value) }
        }

    /** 练习评级方式开关：相似度→四档（默认）/ 正确率→四档（回退旧行为） */
    var useSimilarityRating: Boolean
        get() = if (::prefs.isInitialized) prefs.getBoolean("use_similarity_rating", true) else true
        set(value) {
            if (::prefs.isInitialized) {
                prefs.edit { putBoolean("use_similarity_rating", value) }
                _useSimilarityRatingFlow.value = value
            }
        }

    /** 判断某个内置素材库是否已启用（如 "western"=西方思想） */
    fun isLibraryEnabled(key: String): Boolean =
        if (::prefs.isInitialized) prefs.getStringSet("built_in_library_keys", emptySet())?.contains(key) == true else false

    /** 启用/禁用某个内置素材库；空集合表示未启用任何库，底部「素材库」入口随之隐藏 */
    fun setLibraryEnabled(key: String, enabled: Boolean) {
        if (!::prefs.isInitialized) return
        val set = (prefs.getStringSet("built_in_library_keys", emptySet()) ?: emptySet()).toMutableSet()
        if (enabled) set.add(key) else set.remove(key)
        prefs.edit { putStringSet("built_in_library_keys", set) }
        _builtInLibraryKeysFlow.value = set.toSet()
    }

    /** 首次使用引导页是否已看过；首启展示一次后置为 true，之后可从设置里重看 */
    var onboardingSeen: Boolean
        get() = if (::prefs.isInitialized) prefs.getBoolean("onboarding_seen", false) else false
        set(value) {
            if (::prefs.isInitialized) {
                prefs.edit { putBoolean("onboarding_seen", value) }
                _onboardingSeenFlow.value = value
            }
        }

    /** 某个素材库是否已看过「非官方内容免责提示」（如 "gaokao"） */
    fun isDisclaimerSeen(libId: String): Boolean =
        if (::prefs.isInitialized) prefs.getStringSet("library_disclaimer_seen", emptySet())?.contains(libId) == true else false

    /** 标记某个素材库已看过免责提示（之后不再弹） */
    fun markDisclaimerSeen(libId: String) {
        if (!::prefs.isInitialized) return
        val set = (prefs.getStringSet("library_disclaimer_seen", emptySet()) ?: emptySet()).toMutableSet()
        set.add(libId)
        prefs.edit { putStringSet("library_disclaimer_seen", set) }
        _libraryDisclaimerSeenFlow.value = set.toSet()
    }

    /** 设置 PDF 预览视图模式（text=纯文本排版 / image=原 PDF 图片渲染），跨篇目持久记忆 */
    fun setPdfViewMode(mode: String) {
        if (!::prefs.isInitialized) return
        prefs.edit { putString("pdf_view_mode", mode) }
        _pdfViewModeFlow.value = mode
    }

    /** 设置触感强度：off / light / standard / strong（枚举定义在 ui.common.Haptics） */
    fun setHapticLevel(level: String) {
        if (!::prefs.isInitialized) return
        prefs.edit { putString("haptic_level", level) }
        _hapticLevelFlow.value = level
    }

    /** 当前 PDF 预览视图模式（text=纯文本排版 / image=原 PDF 图片渲染） */
    fun pdfViewMode(): String = _pdfViewModeFlow.value

    /**
     * 设置页是否用紧凑布局：true=概览 + 二级页，false=全部分区平铺（旧观感）。
     * 切换入口有两个：标题栏右侧的自绘胶囊（主入口，可被读屏发现）、双击标题（专家捷径）。
     */
    var settingsCompact: Boolean
        get() = if (::prefs.isInitialized) prefs.getBoolean("settings_layout_compact", true) else true
        set(value) {
            if (::prefs.isInitialized) prefs.edit { putBoolean("settings_layout_compact", value) }
            _settingsCompactFlow.value = value
        }

    /** 记下「已看过布局切换提示」；只在用户主动关掉提示卡时调用 */
    fun markSettingsLayoutHintSeen() {
        if (::prefs.isInitialized) prefs.edit { putBoolean("settings_layout_hint_seen", true) }
        _settingsLayoutHintSeenFlow.value = true
    }

    /**
     * 作答输入方式（跨页面／跨启动持久）：true=手写输入，false=键盘输入。
     * 见 [handwritingInputEnabledFlow] 的说明——用户要求「选了笔就一直用笔」。
     */
    var handwritingInputEnabled: Boolean
        get() = if (::prefs.isInitialized) prefs.getBoolean("handwriting_input_enabled", false) else false
        set(value) {
            if (::prefs.isInitialized) {
                prefs.edit { putBoolean("handwriting_input_enabled", value) }
                _handwritingInputEnabledFlow.value = value
            }
        }

    /** 「手写/键盘」切换胶囊是否显示（见 [handwritingModeSwitchFlow]），默认显示 */
    var handwritingModeSwitch: Boolean
        get() = if (::prefs.isInitialized) prefs.getBoolean("handwriting_mode_switch", true) else true
        set(value) {
            if (::prefs.isInitialized) {
                prefs.edit { putBoolean("handwriting_mode_switch", value) }
                _handwritingModeSwitchFlow.value = value
            }
        }

    /** 保留错题手写墨迹（错题回顾）：默认开启 */
    var keepInkEnabled: Boolean
        get() = if (::prefs.isInitialized) prefs.getBoolean("keep_ink_enabled", true) else true
        set(value) {
            if (::prefs.isInitialized) {
                prefs.edit { putBoolean("keep_ink_enabled", value) }
                _keepInkEnabledFlow.value = value
            }
        }

    /** 手写符号栏是否显示（见 [handwritingSymbolBarFlow]），默认显示 */
    var handwritingSymbolBar: Boolean
        get() = if (::prefs.isInitialized) prefs.getBoolean("handwriting_symbol_bar", true) else true
        set(value) {
            if (::prefs.isInitialized) {
                prefs.edit { putBoolean("handwriting_symbol_bar", value) }
                _handwritingSymbolBarFlow.value = value
            }
        }

    /** 符号栏字符（中文）。写入前走 [normalizeSymbols]：去空白、去重、限长。 */
    var handwritingSymbolsCjk: String
        get() = if (::prefs.isInitialized) {
            prefs.getString("handwriting_symbols_cjk", DEFAULT_SYMBOLS_CJK) ?: DEFAULT_SYMBOLS_CJK
        } else {
            DEFAULT_SYMBOLS_CJK
        }
        set(value) {
            if (!::prefs.isInitialized) return
            val v = normalizeSymbols(value)
            prefs.edit { putString("handwriting_symbols_cjk", v) }
            _handwritingSymbolsCjkFlow.value = v
        }

    /** 符号栏字符（拉丁/英文），规则同上。 */
    var handwritingSymbolsLatin: String
        get() = if (::prefs.isInitialized) {
            prefs.getString("handwriting_symbols_latin", DEFAULT_SYMBOLS_LATIN) ?: DEFAULT_SYMBOLS_LATIN
        } else {
            DEFAULT_SYMBOLS_LATIN
        }
        set(value) {
            if (!::prefs.isInitialized) return
            val v = normalizeSymbols(value)
            prefs.edit { putString("handwriting_symbols_latin", v) }
            _handwritingSymbolsLatinFlow.value = v
        }

    /** 低相似度识别直接上屏（见 [handwritingAutoCommitWeakFlow]），默认关 */
    var handwritingAutoCommitWeak: Boolean
        get() = if (::prefs.isInitialized) {
            prefs.getBoolean("handwriting_auto_commit_weak", false)
        } else {
            false
        }
        set(value) {
            if (::prefs.isInitialized) {
                prefs.edit { putBoolean("handwriting_auto_commit_weak", value) }
                _handwritingAutoCommitWeakFlow.value = value
            }
        }

    /**
     * 设置文章列表标签筛选（[selectedTagIds] 空且 [includeUntagged] = false 时表示「全部」）。
     * 以字符串存 Long 集合（SP StringSet），读取容错解析（非法项丢弃）。
     */
    fun setArticleTagFilter(selectedTagIds: Set<Long>, includeUntagged: Boolean) {
        if (!::prefs.isInitialized) return
        prefs.edit {
            putStringSet("article_tag_filter", selectedTagIds.map { it.toString() }.toSet())
            putBoolean("article_tag_include_untagged", includeUntagged)
        }
        _articleTagFilterFlow.value = selectedTagIds
        _articleTagIncludeUntaggedFlow.value = includeUntagged
    }

    /** 设置文章列表文章组筛选（0 = 全部，-1 = 未分组，>0 = 组 id） */
    fun setArticleGroupFilter(groupId: Long) {
        if (!::prefs.isInitialized) return
        prefs.edit { putLong("article_group_filter", groupId) }
        _articleGroupFilterFlow.value = groupId
    }

    /** 设置知识卡片抽卡范围标签筛选（空集 = 标签维度不限） */
    fun setKnowledgeCardTagFilter(selectedTagIds: Set<Long>) {
        if (!::prefs.isInitialized) return
        prefs.edit { putStringSet("knowledge_card_tag_filter", selectedTagIds.map { it.toString() }.toSet()) }
        _knowledgeCardTagFilterFlow.value = selectedTagIds
    }

    /** 设置知识卡片抽卡范围文章筛选（空集 = 文章维度不限） */
    fun setKnowledgeCardArticleFilter(selectedArticleIds: Set<Long>) {
        if (!::prefs.isInitialized) return
        prefs.edit { putStringSet("knowledge_card_article_filter", selectedArticleIds.map { it.toString() }.toSet()) }
        _knowledgeCardArticleFilterFlow.value = selectedArticleIds
    }
    // ── 沉浸阅读模式设置 ──

    /** 阅读字号(px) */
    var readingFont: Float
        get() = if (::prefs.isInitialized) _readingFontFlow.value else 17f
        set(value) {
            if (::prefs.isInitialized) {
                prefs.edit { putFloat("reading_font", value.coerceIn(14f, 36f)) }
                _readingFontFlow.value = value.coerceIn(14f, 36f)
            }
        }

    /** 阅读行距（行高倍数） */
    var readingLineHeight: Float
        get() = if (::prefs.isInitialized) _readingLineHeightFlow.value else 2.0f
        set(value) {
            if (::prefs.isInitialized) {
                prefs.edit { putFloat("reading_line_height", value.coerceIn(1.4f, 2.4f)) }
                _readingLineHeightFlow.value = value.coerceIn(1.4f, 2.4f)
            }
        }

    /** 阅读背景模式：0=跟随主题 1=米白 2=纯白（深色模式永远纯黑） */
    var readingBgMode: Int
        get() = if (::prefs.isInitialized) _readingBgModeFlow.value else 0
        set(value) {
            if (::prefs.isInitialized) {
                prefs.edit { putInt("reading_bg_mode", value.coerceIn(0, 2)) }
                _readingBgModeFlow.value = value.coerceIn(0, 2)
            }
        }

    /** 阅读布局模式：0=整篇滚动 1=章节翻页 */
    var readingLayoutMode: Int
        get() = if (::prefs.isInitialized) _readingLayoutModeFlow.value else 0
        set(value) {
            if (::prefs.isInitialized) {
                prefs.edit { putInt("reading_layout_mode", value.coerceIn(0, 1)) }
                _readingLayoutModeFlow.value = value.coerceIn(0, 1)
            }
        }

    /** 阅读字体：0=系统默认 1=宋体(Serif) 2=黑体(SansSerif) 3=等宽(Monospace) */
    var readingFontFamily: Int
        get() = if (::prefs.isInitialized) _readingFontFamilyFlow.value else 0
        set(value) {
            if (::prefs.isInitialized) {
                prefs.edit { putInt("reading_font_family", value.coerceIn(0, 3)) }
                _readingFontFamilyFlow.value = value.coerceIn(0, 3)
            }
        }

    /** 阅读字体 id：预设("0".."3") / 系统字体绝对路径 / 导入字体("imp:文件名")，作为字体选择的唯一权威来源 */
    var readingFontId: String
        get() = if (::prefs.isInitialized) _readingFontIdFlow.value else "0"
        set(value) {
            if (::prefs.isInitialized) {
                prefs.edit { putString("reading_font_id", value) }
                _readingFontIdFlow.value = value
            }
        }

    /** 阅读字重（300/400/500/700） */
    var readingFontWeight: Int
        get() = if (::prefs.isInitialized) _readingFontWeightFlow.value else 400
        set(value) {
            if (::prefs.isInitialized) {
                prefs.edit { putInt("reading_font_weight", value) }
                _readingFontWeightFlow.value = value
            }
        }

    /** 是否启用阅读背诵遮挡 */
    var readingOcclusionEnabled: Boolean
        get() = if (::prefs.isInitialized) _readingOcclusionEnabledFlow.value else false
        set(value) {
            if (::prefs.isInitialized) {
                prefs.edit { putBoolean("reading_occlusion_enabled", value) }
                _readingOcclusionEnabledFlow.value = value
            }
        }

    /** 阅读遮挡强度：long=长遮挡（遮多）/ short=短遮挡（遮少）/ mixed=混合长短遮挡 / custom=自定义配置 */
    var readingOcclusionMode: String
        get() = if (::prefs.isInitialized) _readingOcclusionModeFlow.value else "long"
        set(value) {
            val v = if (value in setOf("long", "short", "mixed", "custom")) value else "long"
            if (::prefs.isInitialized) {
                prefs.edit { putString("reading_occlusion_mode", v) }
                _readingOcclusionModeFlow.value = v
            }
        }

    /** 阅读遮挡挡片颜色索引（0-5 马卡龙淡色，默认 0=樱花粉） */
    var readingOcclusionColor: Int
        get() = if (::prefs.isInitialized) prefs.getInt("reading_occlusion_color", 0) else 0
        set(value) {
            val v = value.coerceIn(0, 5)
            if (::prefs.isInitialized) {
                prefs.edit { putInt("reading_occlusion_color", v) }
                _readingOcclusionColorFlow.value = v
            }
        }

    /** 当前使用的自定义遮挡配置 id（配合 readingOcclusionMode == "custom"；-1 = 未选择） */
    var readingOcclusionCustomConfigId: Long
        get() = if (::prefs.isInitialized) _readingOcclusionCustomConfigIdFlow.value else -1L
        set(value) {
            if (::prefs.isInitialized) {
                prefs.edit { putLong("reading_occlusion_custom_config_id", value) }
                _readingOcclusionCustomConfigIdFlow.value = value
            }
        }

    /** 文章阅读位置（0~1 全文进度），按字符比例存储，字号变化后仍可定位 */
    fun getReadingPos(articleId: Long): Float =
        if (::prefs.isInitialized) prefs.getFloat("reading_pos_${articleId}", 0f) else 0f

    /** 保存文章阅读位置（0~1 全文进度） */
    fun setReadingPos(articleId: Long, fraction: Float) {
        if (::prefs.isInitialized) {
            prefs.edit { putFloat("reading_pos_${articleId}", fraction.coerceIn(0f, 1f)) }
        }
    }

    /** 文章累计阅读秒数（跨次进入累计） */
    fun getReadingSeconds(articleId: Long): Long =
        if (::prefs.isInitialized) prefs.getLong("reading_sec_${articleId}", 0L) else 0L

    /** 追加文章阅读秒数 */
    fun addReadingSeconds(articleId: Long, seconds: Long) {
        if (::prefs.isInitialized && seconds > 0) {
            prefs.edit { putLong("reading_sec_${articleId}", getReadingSeconds(articleId) + seconds) }
        }
    }

    /** 删除某篇文章的阅读位置与累计时长（删除文章/文章 id 即将复用时调用）。 */
    fun clearArticleReadingState(articleId: Long) {
        if (!::prefs.isInitialized) return
        prefs.edit {
            remove("reading_pos_$articleId")
            remove("reading_sec_$articleId")
        }
    }

    // ── 个人阅读速度（剩余时间估算的依据）──
    // 存"速度 + 样本量"而不是只存速度：样本量决定这个速度值有多可信（UI 要据此
    // 区分「默认值」与「按你的阅读记录」），也是下次融合新样本时的权重依据。
    // 这三项属于设备侧行为统计，不进一键备份的固定清单（备份里带的是学习数据本身）。

    /** 个人阅读速度（标准字/分钟）；<= 0 = 尚未校准，调用方落到 350 默认值 */
    fun getReadingSpeedCpm(): Float =
        if (::prefs.isInitialized) prefs.getFloat("reading_speed_cpm", 0f) else 0f

    /** 累计有效阅读秒数（只统计"正在读"的时间） */
    fun getReadingSpeedSampleSeconds(): Long =
        if (::prefs.isInitialized) prefs.getLong("reading_speed_sample_sec", 0L) else 0L

    /** 累计已读标准字数 */
    fun getReadingSpeedSampleChars(): Float =
        if (::prefs.isInitialized) prefs.getFloat("reading_speed_sample_chars", 0f) else 0f

    /** 写回融合后的速度与累计样本量 */
    fun setReadingSpeed(cpm: Float, sampleSeconds: Long, sampleChars: Float) {
        if (!::prefs.isInitialized) return
        prefs.edit {
            putFloat("reading_speed_cpm", cpm.coerceAtLeast(0f))
            putLong("reading_speed_sample_sec", sampleSeconds.coerceAtLeast(0L))
            putFloat("reading_speed_sample_chars", sampleChars.coerceAtLeast(0f))
        }
    }

    /** 重置阅读速度统计（回到默认速度，样本清零） */
    fun resetReadingSpeed() {
        if (!::prefs.isInitialized) return
        prefs.edit {
            remove("reading_speed_cpm")
            remove("reading_speed_sample_sec")
            remove("reading_speed_sample_chars")
        }
    }

    /** 首次使用引导是否已完成（开屏页与欢迎帮助页只在第一次出现） */
    var firstLaunchDone: Boolean
        get() = if (::prefs.isInitialized) prefs.getBoolean("first_launch_done", false) else false
        set(value) {
            if (::prefs.isInitialized) {
                prefs.edit { putBoolean("first_launch_done", value) }
                _firstLaunchDoneFlow.value = value
            }
        }

    /**
     * 符号栏默认字符（中文）：逐字为 `，。、？！：；`（7 个全角标点），
     * 与旧实现写死的 `PUNCT_CJK` 逐字一致 —— 默认值必须等于旧行为，升级不改手感。
     *
     * 为什么写成码位转义而不是直接写字符：全仓有一条「硬编码中文字符串只许减少」的
     * 棘轮守卫（`HardcodedChineseRatchetTest`）。符号是**数据**不是界面文案 ——
     * 它不随 UI 语言变（跟答案文种走），放进 strings.xml 只会被当成 6 份待翻译文案
     * 去维护。转义让它不进棘轮计数，语义与可读性由本行注释兜住。
     */
    const val DEFAULT_SYMBOLS_CJK = "\uFF0C\u3002\u3001\uFF1F\uFF01\uFF1A\uFF1B"

    /** 符号栏默认字符（拉丁/英文）：英文标点本就该是半角。 */
    const val DEFAULT_SYMBOLS_LATIN = ",.?!;:'-"

    /**
     * 「这个字符能不能上符号栏」的唯一判据：**一个符号，不是一个字**。
     *
     * 判据是「不是字母、不是数字、不是空白、不是半个代理对」，**希腊字母除外**。
     * 为什么这条粗糙的规则反而可靠：汉字在 `isLetterOrDigit` 里是 letter，拉丁字母、
     * 日文假名、韩文、西里尔字母、全角字母 `Ａ` 同理，一并挡掉；而全部标点与数学符号
     * （全角 `，。、`、`≤ ⇌ ° ×`、半角 `,./`）都是 punctuation/symbol，一律放行 ——
     * 不用维护「哪些 Unicode 块算字」的白名单，也就不会漏掉某种文字。
     *
     * 希腊字母必须放行：`Δ Σ Ω π` 在理科填空里当符号用，预设池里本来就有 `Δ`。
     * 若按「字母一律拒」处理，用户勾了 Δ 会被 [normalizeSymbols] 悄悄丢掉。
     *
     * 放这里而不是放设置页：读盘时要靠它把**历史脏数据**（旧版允许输入汉字整句）
     * 一并清掉，否则升级后符号栏里还躺着一排汉字。
     */
    fun isSymbolChar(ch: Char): Boolean {
        if (ch.isWhitespace() || ch.isHighSurrogate() || ch.isLowSurrogate()) return false
        if (Character.UnicodeScript.of(ch.code) == Character.UnicodeScript.GREEK) return true
        return !ch.isLetterOrDigit()
    }

    /**
     * 规范化符号串：丢空白、丢非符号字符（见 [isSymbolChar]）、丢非 BMP 字符、去重、保序。
     *
     * **没有条数上限**（7.6.4 起）。旧实现截到 12 条：理由是手机宽度一行放得下 7–9 个键，
     * 12 个最多折成两行，再多就把右侧「清空/收起」挤出可视区。那个前提是「折行」——
     * 面板里那一行现在是 `LazyRow` 横滑，行高恒定、右侧按钮不动，于是「多到放不下」
     * 不再是错误状态，而只是一种正常的浏览状态。上限随之取消，勾几个就是几个。
     *
     * - 丢非符号：符号栏是一键一个标点，汉字/单词/整句混进来既点不出字也挤占横滑空间；
     * - 去重：两个键写同一个字，用户点哪个都一样，纯属误点来源；
     * - 丢代理项：存储里绝不留半个代理对 —— 否则渲染出来是豆腐块、字数统计也会翻倍。
     *   代价是不支持 BMP 外字符（emoji），而化学/数学符号全在 BMP 内。
     */
    fun normalizeSymbols(raw: String): String {
        val seen = LinkedHashSet<Char>()
        for (ch in raw) {
            if (!isSymbolChar(ch)) continue
            seen.add(ch)
        }
        return seen.joinToString("")
    }
}

/** 旧版 coachKey：只用于读盘迁移，禁止再写入。 */
internal const val LEGACY_COACH_SENTENCE_CARD_GESTURE = "sentence_card_gesture"

/** 新键优先、旧键兜底：偏好键改名后的统一读取语义。 */
internal fun <T> preferNewPref(newValue: T?, legacyValue: T?): T? = newValue ?: legacyValue

/** SharedPreferences 的 id 集合（字符串）→ 数值集合；脏值直接丢弃。 */
internal fun parseIdSet(raw: Set<String>?): Set<Long> =
    raw?.mapNotNull { it.toLongOrNull() }?.toSet() ?: emptySet()

/** 旧 coachKey → 新 coachKey；其余原样（纯函数，供迁移单测）。 */
internal fun migrateCoachSeenKey(key: String): String =
    if (key == LEGACY_COACH_SENTENCE_CARD_GESTURE) AppPrefs.COACH_KNOWLEDGE_CARD_GESTURE else key
