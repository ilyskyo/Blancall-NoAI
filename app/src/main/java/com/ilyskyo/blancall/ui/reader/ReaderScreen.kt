// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.ui.reader

import com.ilyskyo.blancall.ui.navigation.AppRoutes

import android.widget.Toast
import com.ilyskyo.blancall.ui.common.AnimatedOverlayPresence
import com.ilyskyo.blancall.ui.common.FadeDialogWindow
import com.ilyskyo.blancall.ui.common.StateSwap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import com.ilyskyo.blancall.ui.common.BlancallAlertDialog
import com.ilyskyo.blancall.ui.common.HapticTier
import com.ilyskyo.blancall.ui.common.Motion
import com.ilyskyo.blancall.ui.common.MotionFade
import com.ilyskyo.blancall.ui.common.PressTier
import com.ilyskyo.blancall.ui.common.pressFeedback
import com.ilyskyo.blancall.ui.common.rememberHaptic
import androidx.compose.foundation.interaction.MutableInteractionSource
import com.ilyskyo.blancall.ui.common.AppIcon
import com.ilyskyo.blancall.ui.common.AppIconKind
import com.ilyskyo.blancall.ui.common.LiquidGlassPageBar
import com.ilyskyo.blancall.ui.theme.SmoothRoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.ilyskyo.blancall.algorithm.EbbinghausScheduler
import com.ilyskyo.blancall.algorithm.MaskToCloze
import com.ilyskyo.blancall.algorithm.ParagraphSentenceRange
import com.ilyskyo.blancall.algorithm.ReviewTemplate
import com.ilyskyo.blancall.algorithm.SentenceSplitter
import com.ilyskyo.blancall.algorithm.StudyFlow
import com.ilyskyo.blancall.algorithm.TagOps
import com.ilyskyo.blancall.algorithm.TextStatistics
import com.ilyskyo.blancall.data.model.Article
import com.ilyskyo.blancall.data.repository.CustomClozeStore
import com.ilyskyo.blancall.data.repository.FsrsStateStore
import com.ilyskyo.blancall.data.repository.KnowledgeCardConfigStore
import com.ilyskyo.blancall.data.repository.RecordRepository
import com.ilyskyo.blancall.data.repository.StatsRepository
import com.ilyskyo.blancall.data.repository.OneShotCloze
import com.ilyskyo.blancall.data.repository.ReviewSource
import com.ilyskyo.blancall.data.repository.TagStore
import com.ilyskyo.blancall.ui.common.BackButton
import com.ilyskyo.blancall.ui.common.TableReadOnlyView
import com.ilyskyo.blancall.ui.common.tableModelOf
import com.ilyskyo.blancall.ui.common.heroElement
import com.ilyskyo.blancall.ui.common.DeleteConfirmDialog
import com.ilyskyo.blancall.ui.common.GlassButton
import com.ilyskyo.blancall.ui.common.GlassCard
import com.ilyskyo.blancall.ui.common.GlassDropdownMenu
import com.ilyskyo.blancall.ui.common.GlassMenuItem
import com.ilyskyo.blancall.ui.common.GlassModalBottomSheet
import com.ilyskyo.blancall.ui.common.TagChipRow
import com.ilyskyo.blancall.ui.common.toChipUis
import com.ilyskyo.blancall.ui.common.pressClick
import com.ilyskyo.blancall.ui.home.QuickAddQaSheet
import com.ilyskyo.blancall.ui.home.addQaCardToArticleConfig
import com.ilyskyo.blancall.ui.home.addSentenceCardsToArticleConfig
import com.ilyskyo.blancall.ui.practice.PracticeModePickerSheet
import com.ilyskyo.blancall.ui.practice.PickerSelection
import com.ilyskyo.blancall.ui.tag.TagPickerSheet
import com.ilyskyo.blancall.ui.theme.AppPrefs
import com.ilyskyo.blancall.ui.viewmodel.ArticleViewModel
import com.ilyskyo.blancall.ui.common.appOutlinedTextFieldColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.ceil
import kotlin.math.roundToInt
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import com.ilyskyo.blancall.ui.theme.isBlancallDark
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.positionInWindow

@Composable
fun ReaderScreen(
    navController: NavController,
    articleId: Long,
    startReadingMode: Boolean = false,
) {
    val articleViewModel: ArticleViewModel = viewModel()
    val context = LocalContext.current
    val resources = LocalResources.current
    var article by remember { mutableStateOf<Article?>(null) }
    // 正文统计只在内容变化时算一次：顶栏主计数与长按弹窗共用同一份口径
    val textStats = remember(article?.content) {
        TextStatistics.analyze(article?.content.orEmpty())
    }
    // 表格文章：content 是单元格线性化后的正文；校验一致后按表格渲染
    val tableModel = remember(article?.id, article?.tableData, article?.content) { tableModelOf(article) }
    // 加载失败标记：articleId 无对应文章时展示“文章不存在”而非永久转圈
    var loadFailed by remember { mutableStateOf(false) }
    var isEditing by remember { mutableStateOf(false) }
    var readingMode by rememberSaveable { mutableStateOf(startReadingMode) }
    var editTitle by remember { mutableStateOf("") }
    var editContent by remember { mutableStateOf("") }
    var editAuthor by remember { mutableStateOf("") }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showModePicker by remember { mutableStateOf(false) }
    // 顶栏 ⋮ 菜单（编辑 / 删除收进菜单，避免并排按钮挤没标题）
    var showMoreMenu by remember { mutableStateOf(false) }
    var showFullscreenEdit by remember { mutableStateOf(false) }
    var showTextStats by remember { mutableStateOf(false) }
    // 顶栏右侧两行的实测高度：作者行始终占位，标题字号才不会随作者有无跳变
    var headerMetaHeightPx by remember { mutableIntStateOf(0) }
    // 长按顶栏标题 → 标题就地变成输入框（只编辑标题，不把整页推进编辑态）。
    // tick 用自增计数而不是 boolean：退出再长按要能重新要到焦点，LaunchedEffect 的 key 必须变化。
    var titleEditing by remember { mutableStateOf(false) }
    // 用 TextFieldValue 而不是 String：长按进入编辑时光标要落在标题末尾，
    // String 版首次聚焦时光标在开头，接着打字会插到最前面
    var titleDraft by remember { mutableStateOf(TextFieldValue("")) }
    // 首帧 onFocusChanged 会先报一次「没有焦点」，不挡就会一进编辑态立刻自我保存退出
    var titleHadFocus by remember { mutableStateOf(false) }
    var titleFocusTick by remember { mutableIntStateOf(0) }
    val titleFocusRequester = remember { FocusRequester() }
    val titleLongPressHaptic = rememberHaptic(HapticTier.Confirm)
    // 预测性返回跟手进度：编辑模式下侧滑返回时驱动编辑界面缩放/淡出动画
    // 用 Animatable 而不是 mutableStateOf —— 手势**取消**时要弹簧回位，
    // 直接写回 0f 会让停在半途的界面跳一下，读起来像丢帧而不是「东西回来了」。
    val editBackProgress = remember { Animatable(0f) }
    // 阅读模式返回跟手进度：侧滑返回时驱动阅读界面缩退淡出
    val readingBackProgress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    // ── 文章标签：编辑态标签行（即时生效）+ 选择面板 ──
    val tagStore = remember { TagStore.getInstance(context.filesDir) }
    val tagData by tagStore.data.collectAsState()
    // 首次进入 priming：IO 读盘 → 发布 StateFlow（跨页面改动即时反映）
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { tagStore.snapshot() } }
    val chipTagsByArticle = remember(tagData) {
        TagOps.tagsByArticle(tagData).mapValues { (_, list) -> list.toChipUis() }
    }
    var showTagPicker by remember { mutableStateOf(false) }
    // 句子卡片配置：长按段落就地加问答卡；⋮ 菜单进入本文配置管理
    val sentenceConfigStore = remember { KnowledgeCardConfigStore.getInstance(context.filesDir) }
    var qaParagraph by remember { mutableStateOf<String?>(null) }
    // 长按段落先选卡片类型：自定义挖空 / 自定义问答 / 句子卡
    var cardActionParagraph by remember { mutableStateOf<String?>(null) }
    // 长按段落在全文句子里的下标范围：进入自定义挖空编辑时默认选中
    var cardActionSelection by remember { mutableStateOf<IntRange?>(null) }
    val paragraphLongPressHaptic = rememberHaptic(HapticTier.Confirm)

    // 兜底（先注册、优先级低）：PredictiveBackHandler 在个别系统/场景下可能不拦截，
    // 保证编辑/阅读模式下返回键一定能退出当前模式，而不是直接退出页面
    BackHandler(enabled = isEditing) { isEditing = false }
    // 标题内联编辑：返回 = 放弃这一趟改动（回车/点到别处才是保存，撤销路径必须明确）
    BackHandler(enabled = titleEditing) { titleEditing = false }
    BackHandler(enabled = readingMode) { readingMode = false }
    BackHandler(enabled = cardActionParagraph != null) {
        cardActionParagraph = null
        cardActionSelection = null
    }

    // 编辑模式下拦截预测性返回手势（侧滑返回），先退出编辑模式而非直接返回上一页；
    // 手势跟手：进度驱动编辑界面缩小淡出，松手决定退出编辑或回弹
    PredictiveBackHandler(enabled = isEditing) { progressFlow ->
        try {
            progressFlow.collect { backEvent ->
                // 拖动中逐事件 snapTo：这一帧必须 1:1 跟手，排在补间后面就成「慢半拍」
                editBackProgress.snapTo(backEvent.progress)
            }
            // 手势完成 → 先关闭全屏，再退出编辑
            if (showFullscreenEdit) showFullscreenEdit = false
            else isEditing = false
            // 界面随即整体退场，进度归零不必补间
            editBackProgress.snapTo(0f)
        } catch (e: CancellationException) {
            // 手势取消 → 从半途弹簧回位
            scope.launch { editBackProgress.animateTo(0f, Motion.gestureRecover()) }
        }
    }

    // 沉浸阅读模式：拦截返回手势退出（回到常规详情页）。
    // 用 progressFlow 驱动阅读界面缩退，让「返回」有预测性跟手动画（ReadingModeScreen 内部响应）
    PredictiveBackHandler(enabled = readingMode) { progressFlow ->
        try {
            progressFlow.collect { readingBackProgress.snapTo(it.progress) }
            readingMode = false
            readingBackProgress.snapTo(0f)
        } catch (e: CancellationException) {
            scope.launch { readingBackProgress.animateTo(0f, Motion.gestureRecover()) }
        }
    }

    LaunchedEffect(articleId) {
        val loaded = articleViewModel.getArticleById(articleId)
        article = loaded
        loadFailed = loaded == null
        loaded?.let {
            editTitle = it.title
            editContent = it.content
            editAuthor = it.author
        }
    }

    // ── 计划状态条：练习次数 / 正确率 / 下次复习 ──
    // 数据源与统计页、任务流完全同源（RecordRepository + FsrsStateStore），不在这里另算一套口径。
    // initialValue 故意是 null：首帧不画，等存储加载完再出现，避免「0 次 → 12 次」的数字跳变。
    val fsrsStore = remember {
        FsrsStateStore.getInstance(context.filesDir.resolve("fsrs_state.json").absolutePath)
    }
    val recordRepo = remember {
        RecordRepository.getInstance(context.filesDir.resolve("records.json").absolutePath)
    }
    val allRecords by recordRepo.records.collectAsState()
    val articleRecords = remember(allRecords, articleId) {
        allRecords.filter { it.articleId == articleId }
    }
    val articleStats = remember(articleRecords) { StatsRepository.aggregateArticle(articleRecords) }
    val reviewTemplateId by AppPrefs.reviewTemplateFlow.collectAsState()
    val reviewTemplate = remember(reviewTemplateId) { ReviewTemplate.fromId(reviewTemplateId) }
    val fsrsRevision by fsrsStore.revision.collectAsState()
    val planSnapshot by produceState<ArticlePlanState?>(
        initialValue = null,
        articleId, fsrsRevision, articleRecords, articleStats, reviewTemplate,
    ) {
        fsrsStore.awaitLoaded()
        val state = fsrsStore.get(articleId)
        val hasFsrs = state != null && state.reviewCount > 0
        // 旧版/CSV 回灌只有记录、没有 FSRS 状态的文章也算练过
        val hasPractice = hasFsrs || articleRecords.isNotEmpty()
        value = ArticlePlanState(
            practiceCount = articleStats.totalPractices,
            accuracy = if (articleStats.totalBlanks > 0) articleStats.overallRate else null,
            inPlan = fsrsStore.isInPlan(articleId) || articleRecords.isNotEmpty(),
            // 没练过的计划成员：「到期」就是加入时刻（与今日计划、任务流同口径）。
            // 只有旧记录的文章没有 FSRS due，按复习模板兜底，不能缺省成 0。
            due = when {
                hasFsrs -> state!!.due
                else -> fsrsStore.enrolledArticles()[articleId]
                    ?: EbbinghausScheduler.nextReviewAt(reviewTemplate, articleRecords)
                    ?: 0L
            },
            hasPractice = hasPractice,
        )
    }

    // 编辑保存后若清掉了失效的句子记忆状态，明确告诉用户一句 —— 那些句子的学习进度
    // 是真被删了（不是「迁移」），不说就等于静默扣掉用户的数据。消费后归零，避免重复弹。
    val orphanPruned by articleViewModel.orphanStatesPruned.collectAsState()
    LaunchedEffect(orphanPruned) {
        if (orphanPruned > 0) {
            Toast.makeText(
                context,
                resources.getString(com.ilyskyo.blancall.R.string.sentence_states_pruned, orphanPruned),
                Toast.LENGTH_LONG
            ).show()
            articleViewModel.consumeOrphanNotice()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                // 先限宽再 fill：fillMaxSize 先把宽度钉成父宽，widthIn 就失效
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .fillMaxHeight()
                // 长按卡片动作面板打开时，把整页阅读内容高斯模糊，凸显玻璃选项卡。
                // blur 必须在 padding 之前、且用 Unbounded：模糊层要覆盖整块可读区（含内边距），
                // 否则模糊被裁在内容盒子边缘，贴着边距的正文会在模糊边界处出现硬切/断层。
                .then(
                    if (cardActionParagraph != null) {
                        Modifier.blur(18.dp, BlurredEdgeTreatment.Unbounded)
                    } else Modifier
                )
                .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 20.dp)
        ) {
        // 顶部导航（沉浸阅读模式下隐藏）
        if (!readingMode) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                // 编辑模式：取消编辑/保存按钮也跟随预测性返回手势
                //（透明度随进度 1→0 逐渐变透明，露出下层阅读内容）
                .then(
                    if (isEditing) Modifier.graphicsLayer {
                        val p = editBackProgress.value
                        val s = Motion.backShrinkScale(p)
                        scaleX = s
                        scaleY = s
                        alpha = 1f - p
                    } else Modifier
                ),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 左：返回按钮；编辑模式下点击 = 退出编辑（与系统返回手势一致），非编辑态返回上一页
            BackButton(onClick = {
                if (isEditing) isEditing = false else navController.popBackStack()
            })

            article?.let { art ->
                if (isEditing) {
                    // 编辑模式下右侧仅保留「保存」（取消编辑已由返回键承担），与顶端按钮同款磨砂玻璃风格
                    GlassButton(
                        onClick = {
                            if (editTitle.isNotBlank()) {
                                articleViewModel.updateArticle(
                                    art.copy(
                                        title = editTitle.trim(),
                                        content = editContent.trim(),
                                        author = editAuthor.trim()
                                    )
                                )
                                // 本地立即赋值以即时反映编辑结果（VM 未暴露当前文章 Flow，故保留本地同步赋值，避免与异步更新竞态时回显旧值）
                                article = art.copy(
                                    title = editTitle.trim(),
                                    content = editContent.trim(),
                                    author = editAuthor.trim()
                                )
                                isEditing = false
                            }
                        },
                        enabled = editTitle.isNotBlank(),
                        modifier = Modifier.height(40.dp)
                    ) {
                        Text(stringResource(com.ilyskyo.blancall.R.string.save), style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary)
                    }
                } else {
                    // 非编辑态：返回键右侧展示标题 +（作者 / 字数 上下堆叠），最右是 ⋮ 菜单（编辑/自定义挖空/删除）。
                    // 标题字号 = 右侧两行总高度（上下边缘与作者/字数对齐）。
                    // 作者行必须始终占位：未填作者时若省掉这一行，右侧只剩一行，标题会突然缩小。
                    val titleFontSize = if (headerMetaHeightPx > 0) {
                        // 标题字号 ≈ 右侧两行总高的 80%：视觉上与两行高度接近但不过大，
                        // 且不把顶栏 Row 撑高（保证作者/字数与按钮中心线对齐）
                        val d = LocalDensity.current
                        (headerMetaHeightPx / (d.density * d.fontScale) * 0.8f).sp
                    } else {
                        MaterialTheme.typography.titleLarge.fontSize
                    }
                    val countText = pluralStringResource(
                        textStats.unit.countPluralRes(),
                        textStats.primaryCount,
                        textStats.primaryCount
                    )
                    // 长按标题 = 标题就地进入可编辑态（作者、正文、底部操作栏都不动）。
                    // 只注册长按、不注册单击：标题本身没有点击行为，补个空 onClick 会让读屏
                    // 把它念成一个按了没反应的按钮。
                    val titleEditLabel = stringResource(com.ilyskyo.blancall.R.string.edit)
                    val enterTitleEdit: () -> Unit = {
                        titleLongPressHaptic()
                        titleDraft = TextFieldValue(art.title, TextRange(art.title.length))
                        titleHadFocus = false
                        titleEditing = true
                        titleFocusTick++
                    }
                    // 收起编辑态的两条路：回车 / 点到别处 = 保存；返回键 = 放弃（由 BackHandler 处理）。
                    // 先挡掉 titleEditing 已为 false 的调用 —— 退出时节点销毁还会再报一次失焦，
                    // 不挡就会把「返回键放弃」的草稿又存回去。
                    val commitTitleEdit: () -> Unit = {
                        if (titleEditing) {
                            val next = titleDraft.text.trim()
                            // 空标题不落盘：清空了就当没改，否则列表里出现无标题条目
                            if (next.isNotEmpty() && next != art.title) {
                                articleViewModel.updateArticle(art.copy(title = next))
                                // 本页没有对应 Flow，就地同步一份，避免异步更新竞态时回显旧值
                                article = art.copy(title = next)
                            }
                            titleEditing = false
                        }
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 12.dp)
                            .heroElement("article/${art.id}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (titleEditing) {
                            // 就地编辑：字号/字重/颜色与静态标题完全一致，只在下面多一条主题色细线，
                            // 这样「进入编辑态」是同一个标题变活，而不是换了个控件
                            val caretColor = MaterialTheme.colorScheme.primary
                            val ruleColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                            BasicTextField(
                                value = titleDraft,
                                onValueChange = { titleDraft = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.titleLarge.copy(
                                    fontSize = titleFontSize,
                                    lineHeight = titleFontSize,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onBackground
                                ),
                                cursorBrush = SolidColor(caretColor),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { commitTitleEdit() }),
                                modifier = Modifier
                                    .weight(1f)
                                    .focusRequester(titleFocusRequester)
                                    .onFocusChanged { state ->
                                        if (state.isFocused) titleHadFocus = true
                                        else if (titleHadFocus) commitTitleEdit()
                                    }
                                    .drawBehind {
                                        val y = size.height - 1.dp.toPx()
                                        drawLine(
                                            color = ruleColor,
                                            start = Offset(0f, y),
                                            end = Offset(size.width, y),
                                            strokeWidth = 1.dp.toPx()
                                        )
                                    }
                            )
                            // 长按进来就聚焦：键盘直接弹出、光标落在标题末尾，不用再点一次输入框
                            LaunchedEffect(titleFocusTick) {
                                withFrameNanos { }
                                runCatching { titleFocusRequester.requestFocus() }
                            }
                        } else {
                            // 标题永不省略：完整文本单行排版，切口用渐隐示意，
                            // 溢出时可横向拖动查看（同一 Text 节点平移，无字形替换）
                            HeaderScrollingTitle(
                                text = art.title,
                                fontSize = titleFontSize,
                                onLongPress = enterTitleEdit,
                                longPressLabel = titleEditLabel,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        ReaderHeaderMeta(
                            author = art.author,
                            countText = countText,
                            onMeasured = { headerMetaHeightPx = it },
                            onOpenStats = { showTextStats = true }
                        )
                    }
                    // ⋮ 三点菜单（顶部栏唯一操作按钮）：编辑 / 自定义挖空 / 删除 ——
                    // 按钮铺在顶部栏会占宽挤没标题（真机反馈），全部操作收进菜单；
                    // 图标（AppIconKind.MoreVert）与弹出菜单（GlassDropdownMenu/GlassMenuItem）
                    // 均复用项目通用组件，样式与其它页面 ⋮ 菜单完全一致。
                    Box {
                        IconButton(
                            onClick = { showMoreMenu = true },
                            modifier = Modifier.size(40.dp)
                        ) {
                            AppIcon(
                                kind = AppIconKind.MoreVert,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(22.dp),
                                contentDescription = stringResource(com.ilyskyo.blancall.R.string.more)
                            )
                        }
                        GlassDropdownMenu(
                            expanded = showMoreMenu,
                            onDismissRequest = { showMoreMenu = false }
                        ) {
                            // 编辑：与原顶部栏「编辑」按钮行为一致（进入编辑态）
                            GlassMenuItem(
                                onClick = { showMoreMenu = false; isEditing = true },
                                label = {
                                    Text(stringResource(com.ilyskyo.blancall.R.string.edit), style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface)
                                }
                            )
                            // 自定义挖空：与原顶部栏按钮行为一致（进入该文章的自定义挖空配置列表）
                            GlassMenuItem(
                                onClick = {
                                    showMoreMenu = false
                                    navController.navigate(AppRoutes.customClozeList(art.id))
                                },
                                label = {
                                    Text(stringResource(com.ilyskyo.blancall.R.string.custom_cloze), style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface)
                                }
                            )
                            // 句子卡片配置：每篇文章多套卡组（原句 + 自定义问答）
                            GlassMenuItem(
                                onClick = {
                                    showMoreMenu = false
                                    navController.navigate(AppRoutes.knowledgeCardConfigs(art.id))
                                },
                                label = {
                                    Text(stringResource(com.ilyskyo.blancall.R.string.knowledge_card_config_title), style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface)
                                }
                            )
                            // 删除：与原顶部栏「删除」按钮行为一致（弹原文确认框）
                            GlassMenuItem(
                                onClick = { showMoreMenu = false; showDeleteDialog = true },
                                label = {
                                    Text(stringResource(com.ilyskyo.blancall.R.string.delete), style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.error)
                                }
                            )
                        }
                    }
                }
            }
        }
        }

        Spacer(modifier = Modifier.height(8.dp))

        article?.let { art ->
            // 内容区：底层始终渲染阅读内容（编辑模式下供预测性返回手势露出）
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                // 固定分割线：位于滚动区之外，标题下方，不随正文上下滚动
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = if (isEditing) editBackProgress.value else 1f
                        }
                ) {
                    Spacer(modifier = Modifier.height(16.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    // 正文蓝色卡片与分割线之间的间距（略大，让内容区往下沉一点）
                    Spacer(modifier = Modifier.height(40.dp))
                }

                // ── 阅读内容（可滚动）：编辑模式下供预测性返回手势渐现露出 ──
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .then(
                            // 表格文章关闭这层渐进动画：滚动内容高度 = 整张表（可达几十万像素），
                            // 给它套 graphicsLayer 会在长表上生成超大图层，拖慢打开/编辑甚至崩图。
                            if (isEditing && tableModel == null) Modifier.graphicsLayer {
                                // 编辑模式手势返回：阅读内容随进度从透明渐现（与覆盖层渐隐互补，
                                // 确保下层详情页内容一定可见，而不是露出纯色背景）
                                alpha = if (isEditing) editBackProgress.value else 1f
                            } else Modifier
                        )
                ) {
                    // 正文区顶部留白：让正文蓝色卡片从分割线下方开始（适度下移，避免整屏空洞）
                    Spacer(modifier = Modifier.height(32.dp))

                    // 计划状态条：已练几次 / 正确率 / 下次复习；没进计划时这里就是「加入计划」的入口。
                    // 放正文上方而不是顶栏：顶栏标题字号由右侧两行 meta 的动态测量决定，塞进去会挤压标题。
                    planSnapshot?.let { plan ->
                        ArticlePlanBar(
                            plan = plan,
                            onEnroll = {
                                scope.launch {
                                    withContext(Dispatchers.IO) {
                                        fsrsStore.enroll(articleId, System.currentTimeMillis())
                                    }
                                }
                            }
                        )
                    }

                    val readingFontId by com.ilyskyo.blancall.ui.theme.AppPrefs.readingFontIdFlow.collectAsState()
                    val readingFontWeight by com.ilyskyo.blancall.ui.theme.AppPrefs.readingFontWeightFlow.collectAsState()
                    val readingFontFamily = remember(readingFontId, readingFontWeight) {
                        com.ilyskyo.blancall.ui.reader.ReaderFonts.resolveFontFamily(
                            context, readingFontId, readingFontWeight
                        ) ?: FontFamily.Default
                    }
                    val autoIndentEnabled by AppPrefs.autoIndentEnabledFlow.collectAsState()
                    val paragraphs = remember(art.content, tableModel) {
                        if (tableModel != null) emptyList()
                        else art.content.split("\n\n").map { it.trim() }.filter { it.isNotEmpty() }
                    }
                    // 段落 → 句下标映射只在长按段落时用到：延迟到首次长按再算，
                    // 避免打开文章（尤其每个单元格一段的表格文章）时在主线程预计算。
                    val paragraphSentenceRanges = remember(art.content) {
                        lazy(LazyThreadSafetyMode.NONE) {
                            ParagraphSentenceRange.rangesForParagraphs(art.content)
                        }
                    }
                    if (tableModel != null) {
                        // 表格文章：自带外框，直接放正文区（不再外面再包一层 Surface 圆角卡 → 双层外框）
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                        ) {
                                Text(
                                    stringResource(
                                        com.ilyskyo.blancall.R.string.table_dimensions,
                                        tableModel.rowCount,
                                        tableModel.colCount,
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.height(8.dp))
                                TableReadOnlyView(table = tableModel)
                        }
                    } else {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                            color = MaterialTheme.colorScheme.surface,
                            shape = SmoothRoundedCornerShape(12.dp),
                            tonalElevation = 1.dp
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp)
                            ) {
                            paragraphs.forEachIndexed { index, para ->
                                if (index > 0) Spacer(Modifier.height(10.dp))
                                Text(
                                    text = para,
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        textIndent = if (autoIndentEnabled && art.autoIndent)
                                            TextIndent(firstLine = 2.em) else TextIndent()
                                    ),
                                    fontFamily = readingFontFamily,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .pointerInput(art.id, index) {
                                            detectTapGestures(
                                                onLongPress = {
                                                    paragraphLongPressHaptic()
                                                    cardActionParagraph = para
                                                    cardActionSelection = paragraphSentenceRanges.value.getOrNull(index)
                                                }
                                            )
                                        }
                                        .semantics {
                                            onLongClick(
                                                label = resources.getString(
                                                    com.ilyskyo.blancall.R.string.card_action_title
                                                )
                                            ) {
                                                paragraphLongPressHaptic()
                                                cardActionParagraph = para
                                                cardActionSelection = paragraphSentenceRanges.value.getOrNull(index)
                                                true
                                            }
                                        }
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(
                                stringResource(com.ilyskyo.blancall.R.string.qa_card_quick_add_body_hint),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            }
                        }
                    }
                }

                // ── 编辑覆盖层：不透明背景 + 跟手动画
                //（透明度随进度 1→0 渐变，下层阅读内容逐渐显现）──
                if (isEditing) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                            // edge-to-edge 下 manifest 的 adjustResize 实测不生效（窗口零位移），
                            // imePadding 是把「内容」这一栏抬到键盘之上的唯一手段；放在 background 之后，
                            // 键盘弹起的动画过程中不会在底部露出下层阅读内容。
                            .imePadding()
                            .then(
                                // 表格文章不套整页缩放/淡出图层：编辑层同样包含整张长表，超大图层会卡顿/崩图
                                if (tableModel == null) Modifier.graphicsLayer {
                                    val p = editBackProgress.value
                                    val s = Motion.backShrinkScale(p)
                                    scaleX = s
                                    scaleY = s
                                    alpha = 1f - p
                                } else Modifier
                            )
                    ) {
                        Column(Modifier.fillMaxSize()) {
                            OutlinedTextField(
                                colors = appOutlinedTextFieldColors(),
                                value = editTitle,
                                onValueChange = { editTitle = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text(stringResource(com.ilyskyo.blancall.R.string.field_title)) },
                                singleLine = true,
                                shape = SmoothRoundedCornerShape(10.dp)
                            )

                            OutlinedTextField(
                                colors = appOutlinedTextFieldColors(),
                                value = editAuthor,
                                onValueChange = { editAuthor = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text(stringResource(com.ilyskyo.blancall.R.string.field_author_optional)) },
                                singleLine = true,
                                shape = SmoothRoundedCornerShape(10.dp)
                            )

                            // ── 标签行：点击打开选择面板；标签**即时生效**，
                            // 不随正文「保存/取消」回滚（与正文编辑语义解耦，防漏保存）──
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    stringResource(com.ilyskyo.blancall.R.string.tag),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.width(8.dp))
                                val myTags = chipTagsByArticle[articleId].orEmpty()
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(SmoothRoundedCornerShape(10.dp))
                                        .border(
                                            1.dp,
                                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                            SmoothRoundedCornerShape(10.dp)
                                        )
                                        .pressClick { showTagPicker = true }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    // 选完标签的一瞬间这块从提示文字变成徽标行；原来是硬切，
                                    // 看不出是同一个字段被填上了。两臂各自单根，后面的
                                    // Spacer(weight) 会把淡入期间多出来的宽度吸收掉。
                                    StateSwap(
                                        targetState = myTags.isEmpty(),
                                        label = "readerTagField"
                                    ) { empty ->
                                        if (empty) {
                                            Text(
                                                stringResource(com.ilyskyo.blancall.R.string.tap_to_choose_tags),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                            )
                                        } else {
                                            TagChipRow(tags = myTags, maxChips = 3)
                                        }
                                    }
                                    Spacer(Modifier.weight(1f))
                                    AppIcon(
                                        kind = AppIconKind.Add,
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            if (tableModel != null) {
                                // 表格文章：正文是表格线性化的产物，不提供文本编辑（改原文件重新导入）
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f)
                                        .verticalScroll(rememberScrollState())
                                ) {
                                    Text(
                                        stringResource(com.ilyskyo.blancall.R.string.table_edit_readonly_hint),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    TableReadOnlyView(table = tableModel)
                                }
                            } else {
                                OutlinedTextField(
                                    colors = appOutlinedTextFieldColors(),
                                    value = editContent,
                                    onValueChange = { editContent = it },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f),
                                    label = { Text(stringResource(com.ilyskyo.blancall.R.string.field_content)) },
                                    shape = SmoothRoundedCornerShape(10.dp)
                                )

                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        pluralStringResource(com.ilyskyo.blancall.R.plurals.char_count, editContent.length, editContent.length),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    TextButton(onClick = { showFullscreenEdit = true }) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            AppIcon(
                                                kind = AppIconKind.OpenInFull,
                                                modifier = Modifier.size(18.dp),
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text(stringResource(com.ilyskyo.blancall.R.string.fullscreen_edit))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // 液态玻璃操作栏：学习统计 / 阅读模式 / 句子卡 / AI / 开始练习
            // 玻璃 = LiquidGlassPageBar（自绘中性光斑采样源，bind 兄弟画布——
            // 不能 bind 页面宿主 pageHost：宿主是玻璃的祖先，PreDraw 反馈循环会致
            // RenderThread 栈溢出闪退；参数对齐导航栏基准（blur 6 / dispersion 0 / 折射 20·70 / 染色 0.04·0.06）
            // 注意：LiquidGlassView 不能条件移除（detach 必崩），故整条**常驻组合**，
            // 编辑/阅读模式下仅 alpha 归零并禁用点击。
            val barVisible = !isEditing && !readingMode
            val barAlpha by animateFloatAsState(
                targetValue = if (barVisible) 1f else 0f,
                animationSpec = MotionFade.number(MotionFade.enter),
                label = "actionBarAlpha"
            )
            val barCornerPx = with(LocalDensity.current) { 24.dp.toPx() }
            val barShape = SmoothRoundedCornerShape(barCornerPx)
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { alpha = barAlpha }
                    .shadow(
                        elevation = 10.dp,
                        shape = barShape,
                        ambientColor = Color.Black.copy(alpha = 0.15f),
                        spotColor = Color.Black.copy(alpha = 0.20f),
                        clip = false
                    )
            ) {
                val statsLabel = stringResource(com.ilyskyo.blancall.R.string.reader_stats)
                val modeLabel = stringResource(com.ilyskyo.blancall.R.string.reader_mode)
                val sentenceLabel = stringResource(com.ilyskyo.blancall.R.string.reader_knowledge_cards)
                val practiceLabel = stringResource(com.ilyskyo.blancall.R.string.reader_start_practice)
                // 整排共用一个字号：逐个自适应会让长标签单独缩小（日文「読書モード」比「学習統計」多一个字），
                // 一排里同时出现两三种字号。按真实槽宽量出「所有标签都能单行放下」的最大字号后全排统一。
                val actionLabelSize = rememberActionLabelSize(
                    weightedLabels = listOf(statsLabel, modeLabel, sentenceLabel, practiceLabel),
                    compactLabel = null,
                    rowWidth = maxWidth,
                )
                LiquidGlassPageBar(
                    cornerDp = 24,
                    // 纯透明无色玻璃：关闭色散（消除彩色边缘）、染色压到极低（接近导航栏般通透）
                    dispersion = 0f,
                    tintAlphaLight = 0.04f,
                    tintAlphaDark = 0.06f,
                    modifier = Modifier.matchParentSize()
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = ActionBarHPadding, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(ActionBarItemSpacing),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GlassActionItem(statsLabel, actionLabelSize, Modifier.weight(1f), enabled = barVisible) {
                        navController.navigate(AppRoutes.statistics(art.id))
                    }
                    // 表格文章也能进沉浸阅读（下方分支按表格形状纵向滚动展示）
                    GlassActionItem(modeLabel, actionLabelSize, Modifier.weight(1f), enabled = barVisible) {
                        readingMode = true
                    }
                    // 知识卡片：进入知识卡片大卡片界面（沿用既有 knowledge_cards 全局入口路由；
                    // 无触点锚点时浮起转场自动回退默认动画，不会错乱）
                    GlassActionItem(sentenceLabel, actionLabelSize, Modifier.weight(1f), enabled = barVisible) {
                        navController.navigate(AppRoutes.knowledgeCards(articleId = art.id))
                    }
                    GlassActionItem(
                        practiceLabel,
                        actionLabelSize,
                        Modifier
                            .weight(1f),
                        enabled = barVisible,
                        emphasized = true
                    ) {
                        showModePicker = true
                    }
                }
            }
        } ?: run {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                // 加载失败（文章不存在）时给出提示，而非永久转圈
                if (loadFailed) {
                    Text(stringResource(com.ilyskyo.blancall.R.string.article_missing), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    CircularProgressIndicator()
                }
            }
        }
    }

    // ── 沉浸阅读模式：全屏沉浸 + 章节翻页 + 断点续读 ──
    if (readingMode) {
        article?.let { art ->
            // 预测性返回跟手：阅读界面随返回进度缩退（用户偏好的外层缩退效果）
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        // 与编辑态同一套返回语言：缩放 + 淡出。改造前这里另写了
                        // `translationY = 进度 × 24f`，24 是 px 而非常量密度，
                        // 在 3x 屏上只有 8dp，几乎看不见；换成缩放后进度可感。
                        val p = readingBackProgress.value
                        val s = Motion.backShrinkScale(p)
                        scaleX = s
                        scaleY = s
                        alpha = 1f - p
                    }
            ) {
                if (tableModel != null) {
                    // 表格文章的沉浸阅读：保持表格形状，纵向滚动浏览
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Column(modifier = Modifier.widthIn(max = 600.dp).fillMaxSize()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                BackButton(onClick = { readingMode = false })
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = art.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .verticalScroll(rememberScrollState()),
                            ) {
                                Text(
                                    stringResource(
                                        com.ilyskyo.blancall.R.string.table_dimensions,
                                        tableModel.rowCount,
                                        tableModel.colCount,
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.height(8.dp))
                                TableReadOnlyView(table = tableModel)
                                Spacer(Modifier.height(24.dp))
                            }
                        }
                    }
                } else ReadingModeScreen(
                    article = art,
                    onExit = { readingMode = false },
                    onPracticeParagraph = { paragraphStart, spans ->
                        // 一次性快照：遮挡配置语义与挖空配置语义不混写（报告明确红线）。
                        // 段落起点 + 段内遮块 → 全文切句区间 → 一次性自定义挖空。
                        val sentenceRanges = MaskToCloze.convert(
                            paragraphStart = paragraphStart,
                            spans = spans,
                            sentences = SentenceSplitter.splitWithPositions(art.content),
                        )
                        if (sentenceRanges.isEmpty()) {
                            Toast.makeText(
                                context,
                                resources.getString(com.ilyskyo.blancall.R.string.reader_practice_section_failed),
                                Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            val cfg = CustomClozeStore.CustomConfig(
                                id = -1L,
                                name = resources.getString(com.ilyskyo.blancall.R.string.reader_practice_section_name),
                                createdAt = 0L,
                                blanks = sentenceRanges.map {
                                    CustomClozeStore.BlankSpec(it.sentenceIndex, it.a, it.b)
                                },
                                mode = "SENTENCE",
                            )
                            val token = OneShotCloze.put(art.id, cfg, ReviewSource.MASK_TO_CLOZE)
                            navController.navigate(AppRoutes.practice(art.id, mode = "SENTENCE", oneShot = token))
                        }
                    },
                    // 「练这一段」面板里的挖空方式：整篇按该方式开练（与底部「开始练习」同一入口）
                    onPracticeMode = { mode ->
                        navController.navigate(AppRoutes.practice(art.id, mode = mode.name))
                    }
                )
            }
        }
    }

    // 删除确认对话框（引用公共组件）
    AnimatedOverlayPresence(target = article.takeIf { showDeleteDialog }) { art ->
        DeleteConfirmDialog(
            title = stringResource(com.ilyskyo.blancall.R.string.confirm_delete_title),
            message = stringResource(com.ilyskyo.blancall.R.string.delete_article_confirm, art.title),
            onConfirm = {
                articleViewModel.deleteArticle(art)
                showDeleteDialog = false
                navController.popBackStack()
            },
            onDismiss = { showDeleteDialog = false }
        )
    }

    // 顶栏字数详情：长按（或点一下）字数打开，口径与顶栏主计数共用 TextStatistics
    AnimatedOverlayPresence(target = article?.takeIf { showTextStats }) { art ->
        TextStatsDialog(
            articleTitle = art.title,
            stats = textStats,
            onDismiss = { showTextStats = false }
        )
    }

    // 模式选择弹窗：常驻组件，内部状态控制显隐，保证退场动画完整播放
    PracticeModePickerSheet(
        visible = showModePicker,
        articleTitle = article?.title,
        tableArticle = tableModel != null,
        onDismiss = { showModePicker = false },
        onModeSelected = { sel ->
            showModePicker = false
            when (sel) {
                is PickerSelection.Base ->
                    navController.navigate(AppRoutes.practice(articleId, mode = sel.mode.name))
                PickerSelection.Custom ->
                    navController.navigate(AppRoutes.customClozeList(articleId, pick = true))
                PickerSelection.QaDictation ->
                    navController.navigate(AppRoutes.qaDictation(articleId))
            }
        }
    )

    // 标签选择面板（单篇）：标签即时落盘；取消/完成都只收起面板
    LaunchedEffect(showTagPicker, article) {
        // 文章尚未加载完成（极端时序）：收起请求，避免面板在文章到达后突然自己弹出
        if (showTagPicker && article == null) showTagPicker = false
    }
    AnimatedOverlayPresence(target = article.takeIf { showTagPicker }) { target ->
        TagPickerSheet(
            targets = listOf(target),
            onDismiss = { showTagPicker = false },
            onApplied = { showTagPicker = false },
        )
    }

    // ── 长按段落：先选卡片类型（挖空 / 问答 / 句子卡），再进入对应流程 ──
    AnimatedOverlayPresence(target = cardActionParagraph) { paragraph ->
        ReaderCardActionChooser(
            onDismiss = {
                cardActionParagraph = null
                cardActionSelection = null
            },
            onCustomCloze = {
                val selection = cardActionSelection
                cardActionParagraph = null
                cardActionSelection = null
                navController.navigate(AppRoutes.customClozeEdit(articleId, select = selection))
                // 有预选范围时编辑页已选中该段句子，不再提示「先点选」；映射失败才保留提示
                if (selection == null) {
                    Toast.makeText(
                        context,
                        resources.getString(com.ilyskyo.blancall.R.string.cloze_pick_blanks_first),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            },
            onCustomQa = {
                cardActionParagraph = null
                cardActionSelection = null
                qaParagraph = paragraph
            },
            onSentenceCard = {
                cardActionParagraph = null
                cardActionSelection = null
                article?.let { art ->
                    scope.launch {
                        val saved = withContext(Dispatchers.IO) {
                            addSentenceCardsToArticleConfig(
                                store = sentenceConfigStore,
                                article = art,
                                paragraph = paragraph,
                                defaultConfigName = { n ->
                                    resources.getString(
                                        com.ilyskyo.blancall.R.string.knowledge_card_config_default_name,
                                        n,
                                    )
                                },
                            )
                        }
                        Toast.makeText(
                            context,
                            if (saved == null) {
                                resources.getString(com.ilyskyo.blancall.R.string.save_failed)
                            } else {
                                resources.getString(
                                    com.ilyskyo.blancall.R.string.qa_card_quick_add_saved,
                                    saved.name,
                                )
                            },
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                }
            },
        )
    }

    // ── 长按段落：就地添加问答卡（原句可一键填入，也可完全自己写）──
    AnimatedOverlayPresence(target = qaParagraph) { paragraph ->
        QuickAddQaSheet(
            paragraph = paragraph,
            onDismiss = { qaParagraph = null },
            onSave = { question, answer ->
                article?.let { art ->
                    qaParagraph = null
                    scope.launch {
                        val saved = withContext(Dispatchers.IO) {
                            addQaCardToArticleConfig(
                                store = sentenceConfigStore,
                                article = art,
                                question = question,
                                answer = answer,
                                defaultConfigName = { n ->
                                    resources.getString(
                                        com.ilyskyo.blancall.R.string.knowledge_card_config_default_name,
                                        n,
                                    )
                                },
                            )
                        }
                        Toast.makeText(
                            context,
                            if (saved == null) {
                                resources.getString(com.ilyskyo.blancall.R.string.save_failed)
                            } else {
                                resources.getString(
                                    com.ilyskyo.blancall.R.string.qa_card_quick_add_saved,
                                    saved.name,
                                )
                            },
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                }
            },
        )
    }

    // ── 全屏编辑对话框 ──
    // 窗口存活条件带一项「退场还在播」：改造前只写 `if (showFullscreenEdit)`，flag 一翻
    // 窗口同帧被拆，于是下面那套 alpha + 14dp 位移只放过入场、退场从未上过屏。
    // 减动效时 animateFloatAsState 收到 MotionFade.alpha 的 snap 分支，alpha 同帧到 0、
    // 条件同帧失效 —— 是「跳过动画」，不是「等一个不会到来的完成信号」。
    FadeDialogWindow(
        visible = showFullscreenEdit,
        onDismissRequest = { showFullscreenEdit = false },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(com.ilyskyo.blancall.R.string.fullscreen_edit), style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = { showFullscreenEdit = false }) {
                    Text(stringResource(com.ilyskyo.blancall.R.string.done))
                }
            }
            Spacer(Modifier.height(12.dp))
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    colors = appOutlinedTextFieldColors(),
                    value = editContent,
                    onValueChange = { editContent = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 400.dp),
                    label = { Text(stringResource(com.ilyskyo.blancall.R.string.field_content)) },
                    shape = SmoothRoundedCornerShape(10.dp),
                    maxLines = Int.MAX_VALUE
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                pluralStringResource(com.ilyskyo.blancall.R.plurals.char_count, editContent.length, editContent.length),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
    }
}

/**
 * 顶栏标题：完整显示，绝不省略。
 *
 * 顶栏宽度装不下长标题时，**不**把尾部替换成省略号 —— 那会让「开始拖动」的瞬间
 * 发生一次字形替换（省略号消失、真字出现），动画再顺滑也遮不住。这里改为：
 * 完整文本照常排版、容器裁切，切口一侧用渐隐示意还有内容；横向拖动移动的是
 * 同一个 Text 节点的像素，没有重排也没有换字，因此拖动天然连续。
 *
 * 短标题不溢出时：无渐隐、无拖动，与普通 Text 无异。
 */
@Composable
private fun HeaderScrollingTitle(
    text: String,
    fontSize: TextUnit,
    onLongPress: () -> Unit,
    longPressLabel: String,
    modifier: Modifier = Modifier,
) {
    val scrollState = rememberScrollState()
    // 溢出判定必须等布局完成：ScrollState 的 maxValue 初值是 Int.MAX_VALUE（防除零），
    // 单看它会误判成溢出；viewportSize 由布局写入，是「已经量过」的可靠信号
    val overflows by remember {
        derivedStateOf { scrollState.viewportSize > 0 && scrollState.maxValue > 0 }
    }
    // 轻推只做一次（每次进入本页一次）：重复推会变成打扰
    var peeked by remember { mutableStateOf(false) }
    // 点标题 → 玻璃卡看完整标题（只对溢出标题有意义，短标题已有全文就不弹）
    var showFullTitle by remember { mutableStateOf(false) }
    val fullTitleLabel = stringResource(com.ilyskyo.blancall.R.string.reader_title_show_full)
    val density = LocalDensity.current
    // 行高被压成 1em 后字形的上下缘会溢出文字行框；滚动容器按行框裁切，
    // 所以给字形留出 0.125em 的上下余量（1em × 1.25 = 右侧两行的高度，不改变顶栏高度）
    val inkRoom = with(density) { (fontSize * TITLE_INK_ROOM_EM).toDp() }

    // 换文章 / 标题改短后回到开头，避免带着上一篇文章的偏移
    LaunchedEffect(text) { scrollState.scrollTo(0) }

    // 溢出时轻推一下，告诉用户这一行可以拖；用户已经开始拖就不抢手势
    LaunchedEffect(overflows) {
        if (overflows && !peeked && !Motion.reduced) {
            peeked = true
            delay(TITLE_PEEK_DELAY_MS)
            val target = with(density) {
                TITLE_PEEK_DISTANCE.roundToPx()
            }.coerceAtMost(scrollState.maxValue)
            if (target > 0 && !scrollState.isScrollInProgress) {
                scrollState.animateScrollTo(target, Motion.reveal())
                scrollState.animateScrollTo(0, Motion.reveal())
            }
        }
    }

    Box(
        modifier = modifier.then(
            if (!overflows) Modifier
            else Modifier
                // DstIn 需要独立图层：否则渐隐会作用到图层外的兄弟内容上
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    val fade = TITLE_FADE_WIDTH.toPx()
                    // 只有「这一侧还有被藏住的内容」才渐隐；两端到底时两边都是实的
                    if (scrollState.canScrollForward) {
                        drawRect(
                            brush = Brush.horizontalGradient(
                                0f to Color.Black,
                                1f to Color.Transparent,
                                startX = size.width - fade,
                                endX = size.width
                            ),
                            topLeft = Offset(size.width - fade, 0f),
                            size = Size(fade, size.height),
                            blendMode = BlendMode.DstIn
                        )
                    }
                    if (scrollState.canScrollBackward) {
                        drawRect(
                            brush = Brush.horizontalGradient(
                                0f to Color.Transparent,
                                1f to Color.Black,
                                startX = 0f,
                                endX = fade
                            ),
                            topLeft = Offset.Zero,
                            size = Size(fade, size.height),
                            blendMode = BlendMode.DstIn
                        )
                    }
                }
        )
    ) {
        // overscrollEffect = null：标题是文本不是列表，不要 Android 12+ 的拉伸回弹
        Row(
            modifier = Modifier.horizontalScroll(scrollState, overscrollEffect = null),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = fontSize,
                    lineHeight = fontSize
                ),
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
                modifier = Modifier
                    .padding(vertical = inkRoom)
                    // 点击区 = 字形 + 上下余量（正好是顶栏高度），不会把顶栏撑高。
                    // 横拖超过 touch slop 会自动取消点击/长按。
                    .pointerInput(text, overflows) {
                        detectTapGestures(
                            onTap = { if (overflows) showFullTitle = true },
                            onLongPress = { onLongPress() }
                        )
                    }
                    .semantics {
                        if (overflows) {
                            onClick(label = fullTitleLabel) {
                                showFullTitle = true
                                true
                            }
                        }
                        onLongClick(label = longPressLabel) {
                            onLongPress()
                            true
                        }
                    }
            )
        }
        // 补充入口：点标题在玻璃卡里看完整标题（长标题在卡内换行，可滚动）
        if (overflows) {
            GlassDropdownMenu(
                expanded = showFullTitle,
                onDismissRequest = { showFullTitle = false }
            ) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                )
            }
        }
    }
}

/** 标题切口渐隐宽度：约半个 30sp 汉字，能读出「还有内容」但不吃掉正文字形。 */
private val TITLE_FADE_WIDTH = 16.dp

/** 标题字形的上下余量（相对字号）：0.125em × 2 + 1em = 1.25em = 右侧两行的高度。 */
private const val TITLE_INK_ROOM_EM = 0.125f

/** 溢出标题的首次轻推：10dp、进页 600ms 后（hero 转场已结束）。 */
private val TITLE_PEEK_DISTANCE = 10.dp
private const val TITLE_PEEK_DELAY_MS = 600L

/**
 * 顶栏右侧的作者 + 字数两行。
 *
 * 作者为空时仍画一个透明空格占位：这是「标题字号 = 两行高度」的测量前提，
 * 省掉它会让标题在填写作者前小一号、保存作者后又突然变大。
 * 这里同时接管长按（点一下也可以）打开字数详情，是顶栏上唯一能容纳这个入口的位置。
 */
@Composable
private fun ReaderHeaderMeta(
    author: String,
    countText: String,
    onMeasured: (Int) -> Unit,
    onOpenStats: () -> Unit,
) {
    val authorText = author.trim()
    val hasAuthor = authorText.isNotEmpty()
    val interaction = remember { MutableInteractionSource() }
    val openLabel = stringResource(com.ilyskyo.blancall.R.string.text_stats_open)
    val confirmHaptic = rememberHaptic(HapticTier.Confirm)
    Column(
        modifier = Modifier
            .onGloballyPositioned { onMeasured(it.size.height) }
            .pressFeedback(interaction, PressTier.Plain)
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                onClickLabel = openLabel,
                onLongClickLabel = openLabel,
                onClick = onOpenStats,
                onLongClick = {
                    confirmHaptic()
                    onOpenStats()
                }
            )
            .padding(horizontal = 4.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            // 透明空格只负责撑住行高；读屏不该把「空白作者」念出来
            text = if (hasAuthor) authorText else " ",
            style = MaterialTheme.typography.labelMedium,
            color = if (hasAuthor) MaterialTheme.colorScheme.onSurfaceVariant else Color.Transparent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = if (hasAuthor) Modifier else Modifier.clearAndSetSemantics {}
        )
        Text(
            text = countText,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

/** 字数详情弹窗：Word 式的一屏统计，主计数与顶栏使用同一个 [TextStatistics] 口径。 */
@Composable
private fun TextStatsDialog(
    articleTitle: String,
    stats: TextStatistics.Stats,
    onDismiss: () -> Unit,
) {
    BlancallAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(com.ilyskyo.blancall.R.string.text_stats_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    // 大字号/小屏时让内容自己滚，而不是把弹窗撑出屏幕
                    .heightIn(max = 400.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = pluralStringResource(
                        stats.unit.countPluralRes(),
                        stats.primaryCount,
                        stats.primaryCount
                    ),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = articleTitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                StatsRow(stringResource(com.ilyskyo.blancall.R.string.text_stats_chars_with_spaces), stats.charsWithSpaces)
                StatsRow(stringResource(com.ilyskyo.blancall.R.string.text_stats_chars_no_spaces), stats.charsNoSpaces)
                StatsRow(stringResource(com.ilyskyo.blancall.R.string.text_stats_punctuation), stats.punctuation)
                StatsRow(stringResource(com.ilyskyo.blancall.R.string.text_stats_spaces), stats.spaces)
                StatsRow(stringResource(com.ilyskyo.blancall.R.string.text_stats_paragraphs), stats.paragraphs)
                if (stats.digits > 0) {
                    StatsRow(stringResource(com.ilyskyo.blancall.R.string.text_stats_digits), stats.digits)
                }
                if (stats.han > 0 && stats.unit != TextStatistics.CountUnit.HAN) {
                    StatsRow(stringResource(com.ilyskyo.blancall.R.string.text_stats_han), stats.han)
                }
                if (stats.kana > 0) {
                    StatsRow(stringResource(com.ilyskyo.blancall.R.string.text_stats_kana), stats.kana)
                }
                if (stats.hangul > 0) {
                    StatsRow(stringResource(com.ilyskyo.blancall.R.string.text_stats_hangul), stats.hangul)
                }
                if (stats.letters > 0) {
                    StatsRow(stringResource(com.ilyskyo.blancall.R.string.text_stats_letters), stats.letters)
                }
                if (stats.nonCjkWords > 0 && stats.unit != TextStatistics.CountUnit.WORD) {
                    StatsRow(stringResource(com.ilyskyo.blancall.R.string.text_stats_words), stats.nonCjkWords)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(com.ilyskyo.blancall.R.string.close))
            }
        },
        textBottomSpacing = 12.dp
    )
}

@Composable
private fun StatsRow(label: String, value: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value.toString(),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

/** 主计数单位 → 本地化的数量词；四个单位各有一条 plurals，俄语的量档由资源自己管。 */
private fun TextStatistics.CountUnit.countPluralRes(): Int = when (this) {
    TextStatistics.CountUnit.HAN -> com.ilyskyo.blancall.R.plurals.text_count_han
    TextStatistics.CountUnit.KANA -> com.ilyskyo.blancall.R.plurals.text_count_kana
    TextStatistics.CountUnit.WORD -> com.ilyskyo.blancall.R.plurals.text_count_word
    TextStatistics.CountUnit.CHARACTER -> com.ilyskyo.blancall.R.plurals.text_count_char
}

// ── 阅读页玻璃操作栏几何（量字号与真实布局共用同一组常量，避免两边各写一份后漂移）──
private val ActionBarHPadding = 6.dp
private val ActionBarItemSpacing = 2.dp
private val ActionItemHPadding = 4.dp
private val ActionCompactMinWidth = 52.dp
private const val ActionLabelMinSp = 8f

/**
 * 玻璃操作栏内的单个操作项：透明底、无涟漪克制反馈，字号由整排统一给定。
 * @param emphasized true 时文字用主色（「开始练习」主 CTA）。
 */
@Composable
private fun GlassActionItem(
    text: String,
    fontSize: TextUnit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    emphasized: Boolean = false,
    onClick: () -> Unit
) {
    val contentColor = if (emphasized) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val pillSrc = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            // 顶端玻璃胶囊：涟漪换成统一的缩放＋亮度（Container 档），
            // clip 仍在 clickable 之前 —— 指示层要跟着圆角裁，否则角上冒直角灰块。
            .pressFeedback(pillSrc, PressTier.Container)
            .clip(SmoothRoundedCornerShape(18.dp))
            .clickable(
                interactionSource = pillSrc,
                indication = null,
                enabled = enabled,
                onClick = onClick
            )
            .padding(horizontal = ActionItemHPadding, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            Text(
                text = text,
                maxLines = 1,
                overflow = TextOverflow.Clip,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = fontSize),
            )
        }
    }
}

/**
 * 操作栏的统一字号：各标签槽宽相同但文字长短不一，
 * 逐个自适应会让长标签单独缩小，一排里出现两三种字号。
 * 这里按真实槽宽量出「所有标签都能单行放下」的最大字号，整排共用；
 * 下限 [ActionLabelMinSp]，超出时由 TextOverflow.Clip 兜底（正常字号与屏幕宽度下不会触到）。
 *
 * @param weightedLabels 参与 weight 均分的标签，槽宽相同
 * @param compactLabel 固定小胶囊（AI），不参与均分
 * @param rowWidth 操作栏 Row 的总宽（含 Row 自身左右内边距）
 */
@Composable
private fun rememberActionLabelSize(
    weightedLabels: List<String>,
    compactLabel: String?,
    rowWidth: Dp,
): TextUnit {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val baseStyle = MaterialTheme.typography.labelLarge
    return remember(weightedLabels, compactLabel, rowWidth, baseStyle, measurer, density) {
        val itemCount = weightedLabels.size + if (compactLabel != null) 1 else 0
        val compactSpace = if (compactLabel != null) ActionCompactMinWidth else 0.dp
        // 与 Row/GlassActionItem 的真实几何一致：扣掉 Row 内边距、项间距、AI 固定宽度后按权重均分
        val weightedSlot = (
            rowWidth - ActionBarHPadding * 2 - ActionBarItemSpacing * (itemCount - 1) - compactSpace
        ) / weightedLabels.size.coerceAtLeast(1)
        val slots = buildList {
            weightedLabels.forEach { add(it to (weightedSlot - ActionItemHPadding * 2)) }
            if (compactLabel != null) {
                add(compactLabel to (ActionCompactMinWidth - ActionItemHPadding * 2))
            }
        }
        var size = baseStyle.fontSize
        while (size.value > ActionLabelMinSp) {
            val style = baseStyle.copy(fontSize = size)
            val fits = slots.all { (text, available) ->
                val availablePx = with(density) { available.coerceAtLeast(1.dp).toPx() }
                measurer.measure(
                    text = AnnotatedString(text),
                    style = style,
                    maxLines = 1,
                    softWrap = false,
                ).size.width <= availablePx
            }
            if (fits) break
            size = (size.value - 0.5f).sp
        }
        size
    }
}

// ────────────────────────────────────────────────
// 计划状态条（文章详情页）
// ────────────────────────────────────────────────

/**
 * 状态条要展示的最小事实集。
 *
 * [hasPractice] 与 [inPlan] 必须分开：练过的文章自动算在计划里，只看 [inPlan]
 * 无法区分「还没开始」和「练过几次」这两种完全不同的文案。
 */
private data class ArticlePlanState(
    val practiceCount: Int,
    val accuracy: Float?,
    val inPlan: Boolean,
    val due: Long,
    val hasPractice: Boolean,
)

/**
 * 一行计划状态：左边「练了多少 / 练得怎么样」，右边「什么时候该再练」。
 *
 * 刻意不做成卡片：正文卡片已经是一块面，上面再叠一块面会抢正文的视觉重量。
 * 这一行只需要「扫一眼」，所以用 labelMedium + 低对比色；唯一的强调留给逾期（error 色）
 * 和「加入计划」（accent 文字 + 细描边）。
 */
@Composable
private fun ArticlePlanBar(
    plan: ArticlePlanState,
    onEnroll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 到期文案只要日级精度：进页面时取一次，不为它挂一个每秒重组的时间源
    val now = remember { System.currentTimeMillis() }
    val leftText = if (plan.hasPractice) {
        val base = pluralStringResource(
            com.ilyskyo.blancall.R.plurals.plan_bar_practices, plan.practiceCount, plan.practiceCount
        )
        val rate = plan.accuracy
        if (rate != null) {
            base + " · " + stringResource(
                com.ilyskyo.blancall.R.string.plan_bar_accuracy, (rate * 100f).roundToInt()
            )
        } else {
            base
        }
    } else {
        stringResource(com.ilyskyo.blancall.R.string.plan_bar_not_started)
    }
    val dueText = planDueLabel(plan, now)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = leftText,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            // 左侧让出空间：右侧的到期文案/加入按钮永远完整可见，长数字只省略左侧
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(12.dp))
        if (dueText == null) {
            PlanEnrollChip(onClick = onEnroll)
        } else {
            Text(
                text = dueText,
                style = MaterialTheme.typography.labelMedium,
                color = planDueColor(plan.due, now),
                maxLines = 1
            )
        }
    }
}

/** 到期文案；返回 null 表示「还没进计划」，由调用方换成加入按钮 */
@Composable
private fun planDueLabel(plan: ArticlePlanState, now: Long): String? {
    if (!plan.inPlan && !plan.hasPractice) return null
    // 没练过：这是计划开始时间，不是下一次复习
    val isNew = !plan.hasPractice
    return when (StudyFlow.phase(plan.due, false, now)) {
        StudyFlow.Phase.OVERDUE -> stringResource(
            if (isNew) com.ilyskyo.blancall.R.string.plan_bar_start_overdue
            else com.ilyskyo.blancall.R.string.plan_bar_overdue
        )
        StudyFlow.Phase.TODAY -> stringResource(
            if (isNew) com.ilyskyo.blancall.R.string.plan_bar_start_today
            else com.ilyskyo.blancall.R.string.plan_bar_due_today
        )
        StudyFlow.Phase.TOMORROW -> stringResource(
            if (isNew) com.ilyskyo.blancall.R.string.plan_bar_start_tomorrow
            else com.ilyskyo.blancall.R.string.plan_bar_due_tomorrow
        )
        else -> {
            // THIS_WEEK / LATER（PAUSED 在传 false 时不会出现，落到这里也无害）
            val days = ceil((plan.due - now).toDouble() / StudyFlow.MILLIS_PER_DAY)
                .toInt().coerceAtLeast(2)
            if (isNew) {
                pluralStringResource(
                    com.ilyskyo.blancall.R.plurals.plan_bar_start_days, days, days
                )
            } else {
                pluralStringResource(
                    com.ilyskyo.blancall.R.plurals.plan_bar_due_days, days, days
                )
            }
        }
    }
}

@Composable
private fun planDueColor(due: Long, now: Long): Color =
    when (StudyFlow.phase(due, false, now)) {
        StudyFlow.Phase.OVERDUE -> MaterialTheme.colorScheme.error
        StudyFlow.Phase.TODAY -> MaterialTheme.colorScheme.onSurface
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

/**
 * 「加入计划」：详情页唯一「不练习也能进计划」的入口。
 *
 * 用细描边胶囊而不是实心按钮 —— 本页的主 CTA 是底部那颗「开始练习」，
 * 这里再放一颗实心按钮会和它抢注意力。
 */
@Composable
private fun PlanEnrollChip(onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier = Modifier
            .clip(shape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            // 项目统一手感：关掉 Material 涟漪，走 pressFeedback 的缩放反馈
            .pressClick { onClick() }
            .padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(com.ilyskyo.blancall.R.string.plan_bar_enroll),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )
    }
}
/**
 * 长按段落后的卡片类型选择：三张磨砂玻璃卡浮在模糊的阅读内容上。
 *
 * 面板本身透明（containerColor = Transparent），磨砂感来自卡片的半透明 surface
 * 叠在「整页已高斯模糊」的内容上；不再用整块不透明的 sheet 盖住正文。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReaderCardActionChooser(
    onDismiss: () -> Unit,
    onCustomCloze: () -> Unit,
    onCustomQa: () -> Unit,
    onSentenceCard: () -> Unit,
) {
    GlassModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color.Transparent,
        scrimColor = Color.Black.copy(alpha = 0.24f),
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(top = 18.dp, bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                stringResource(com.ilyskyo.blancall.R.string.card_action_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground,
            )
            ReaderCardActionOption(
                icon = AppIconKind.Stylus,
                title = stringResource(com.ilyskyo.blancall.R.string.custom_cloze),
                onClick = onCustomCloze,
            )
            ReaderCardActionOption(
                icon = AppIconKind.School,
                title = stringResource(com.ilyskyo.blancall.R.string.card_action_qa),
                onClick = onCustomQa,
            )
            ReaderCardActionOption(
                icon = AppIconKind.Library,
                title = stringResource(com.ilyskyo.blancall.R.string.card_kind_sentence),
                onClick = onSentenceCard,
            )
        }
    }
}

@Composable
private fun ReaderCardActionOption(
    icon: AppIconKind,
    title: String,
    onClick: () -> Unit,
) {
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = SmoothRoundedCornerShape(18.dp),
        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.66f),
        backdrop = false,
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                AppIcon(
                    kind = icon,
                    modifier = Modifier.size(22.dp),
                    tint = MaterialTheme.colorScheme.primary,
                    contentDescription = null,
                )
            }
            Spacer(Modifier.width(14.dp))
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            AppIcon(
                kind = AppIconKind.ChevronRight,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                contentDescription = null,
            )
        }
    }
}
