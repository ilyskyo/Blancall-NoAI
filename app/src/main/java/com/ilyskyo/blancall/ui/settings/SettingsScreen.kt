// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.ui.settings

import com.ilyskyo.blancall.ui.navigation.AppRoutes

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.border
import com.ilyskyo.blancall.ui.theme.SmoothRoundedCornerShape
import com.ilyskyo.blancall.ui.theme.isBlancallDark
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import androidx.core.content.ContextCompat
import com.ilyskyo.blancall.R
import com.ilyskyo.blancall.algorithm.ReviewTemplate
import com.ilyskyo.blancall.data.backup.BackupManager
import com.ilyskyo.blancall.data.repository.RecordRepository
import com.ilyskyo.blancall.data.model.PracticeRecord
import com.ilyskyo.blancall.data.backup.LearningDataReloader
import com.ilyskyo.blancall.ui.common.AppIcon
import com.ilyskyo.blancall.ui.common.AppLocale

import com.ilyskyo.blancall.ui.common.AnimatedOverlayPresence
import com.ilyskyo.blancall.ui.common.AppIconKind
import com.ilyskyo.blancall.ui.common.BackButton
import com.ilyskyo.blancall.ui.common.BlancallAlertDialog
import com.ilyskyo.blancall.ui.common.GlassDropdownMenu
import com.ilyskyo.blancall.ui.common.GlassMenuItem
import com.ilyskyo.blancall.ui.common.HapticTier
import com.ilyskyo.blancall.ui.common.rememberHaptic
import com.ilyskyo.blancall.ui.common.GlassButton
import com.ilyskyo.blancall.ui.common.GlassCard
import com.ilyskyo.blancall.ui.common.GlassSwitch
import com.ilyskyo.blancall.ui.common.Motion
import com.ilyskyo.blancall.ui.common.MotionFade
import com.ilyskyo.blancall.ui.common.LocalIsLargeScreen
import com.ilyskyo.blancall.ui.common.MarkdownText
import com.ilyskyo.blancall.ui.common.PressTier
import com.ilyskyo.blancall.ui.common.pressClick
import com.ilyskyo.blancall.ui.theme.AccentPresets
import com.ilyskyo.blancall.ui.theme.AppPrefs
import com.ilyskyo.blancall.ui.theme.ThemeManager
import com.ilyskyo.blancall.ui.theme.ThemeMode
import com.ilyskyo.blancall.ui.theme.AppearanceSnapshot
import com.ilyskyo.blancall.ui.theme.AppearanceStore
import com.ilyskyo.blancall.ui.common.GlassModalBottomSheet
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.window.DialogProperties
import com.ilyskyo.blancall.ui.common.rememberConfirmHaptic
import kotlinx.coroutines.delay
import com.ilyskyo.blancall.ui.common.TopBarTitle
import com.ilyskyo.blancall.ui.common.appOutlinedTextFieldColors

/**
 * 语言名用固定字形渲染。
 *
 * 为什么不能只靠 localeList：部分 OEM 的字体栈不消费 Paint.textLocales（HyperOS 实测），
 * 汉字字形由应用配置语言选中的字体族决定 —— 日语界面下「繁體中文」会变成日文字形，
 * 每次切换界面语言都会跟着变。这里给每个语言名指定固定的内置子集字体，
 * 不受界面语言与系统字体影响。「跟随系统」不是语言名、而是随界面本地化的文案，
 * 保持继承界面语言。
 */
private fun localeNameStyle(choice: AppLocale, base: TextStyle): TextStyle =
    if (choice == AppLocale.FollowSystem) base
    else base.copy(fontFamily = FontFamily(Font(languageLabelFontRes(choice))))

/**
 * 设置页当前该呈现哪一种形态 —— 下面那个 AnimatedContent 的 targetState。
 *
 * 三态合一：紧凑顶层 / 完整布局 / 某个入口的二级页。带 entryId 而不是枚举，
 * 与 rememberSaveable 那份状态同源，转屏重建后两处不会各说各话。
 *
 * 注意存的是**入口**（[SettingsEntry]）而不是分区（[SettingsGroup]）：
 * 一级目录行是入口，一个入口可能展开两三个分区（见 SettingsEntry.groups）。
 */
/**
 * 备份导入闸门（进程级）。
 *
 * 导入是整库替换 + 全量重载，要跑几秒到十几秒。原先确认后弹窗立刻消失、界面毫无变化，
 * 用户会以为没点上，再点一次 —— 两条 NonCancellable 协程并发写同一个 filesDir，
 * 这是真会把学习数据写坏的路径。
 *
 * 状态放文件级而不是 remember：离开设置页再回来，闸门必须还锁着；
 * 同时它必须是 Compose State —— 旧页面销毁后，新页面的进度框要能跟着协程结束一起消失。
 */
private object BackupImportGate {
    var running by mutableStateOf(false)
}

private data class SettingsScreenKey(val compact: Boolean, val entryId: String?)

/**
 * 切换回执：只记刚切到哪一种布局。
 *
 * 不再承担「撤销」职责 —— 回执只告诉用户刚才发生了什么，一句「已切换到 xx 布局」即可。
 */
private data class SettingsSwapReceipt(val compact: Boolean)

/** 形态切换时新内容的垂直行程：18dp 够读出方向，又不至于读成「翻页」。 */
private val SETTINGS_SWAP_EDGE = 18.dp

/**
 * 新内容起手的纵向缩放。
 *
 * 2026-11-18 由 0.985 收到 0.99：容器是 `weight(1f)` 撑满的固定高度，缩放会让整块向内收 ——
 * 600dp 宽下 0.985 是四边各让 4.5dp、700dp 高时底部收 5dp，慢放能看见最后一屏上移再回位。
 * 0.99 的收幅减半，「正在长出来」的重量几乎不变，边缘抖动减半。
 */
private const val SETTINGS_SWAP_SCALE = 0.99f

/** 超过这个系统字号就禁用缩放：字形被纵向压 1%，在 28sp 标题上就是能看见的「被挤了一下」。 */
private const val SETTINGS_SWAP_SCALE_MAX_FONT = 1.15f

/** 转场锁：这段时间内再长按不改目标态（三棵树叠着 = 糊）。 */
private const val SETTINGS_SWAP_LOCK_MS = 260L

/** 回执停留 3.2s。它只是「刚才那一下是我干的」，不是要用户读的通知。 */
private const val SETTINGS_RECEIPT_MS = 3200L

/**
 * 逐块展开的步长。
 *
 * 2026-12-18 由 30ms + 封顶 4 档（120ms）改为 24ms、不封顶：旧写法把第 5 组之后的
 * **全部 11 个分区块**在同一帧（120ms）一起点亮，那一下要同时组合/测量十余个卡片，
 * 掉帧到肉眼可见（紧凑→完整时的「掉帧卡顿」）；改成每块各自错开 24ms（> 60Hz 一帧
 * 16.7ms，每帧最多只上一块），16 组最晚 360ms 开始、约 590ms 收尾。
 */
private const val SETTINGS_REVEAL_STEP_MS = 24L

/** 逐块展开最晚结束的时刻：最后一档 360 + 单块约 230 + 余量后清标志。 */
private const val SETTINGS_REVEAL_TOTAL_MS = 700L

/**
 * 分区块之间的**额外**间距（Column 的 spacedBy）。
 *
 * 每个 SettingsGroupBlock 尾部还有 8dp 内衬，实际块间节奏 = 12 + 8 = 20dp；
 * 改这里之前先数一眼块尾内衬，别只改一半。
 */
private val SETTINGS_BLOCK_GAP = 12.dp

/** 长按热区在标题文字左右各留的余量。 */
private val SETTINGS_HOT_PAD = 8.dp

/** 标题换字时那 2dp 上移。 */
private val SETTINGS_TITLE_RISE = 2.dp

/** 预热进度走到这里就浮出目标态名（约 175ms，比 500ms 的阈值早得多 —— 它是预告）。 */
private const val SETTINGS_AIM_THRESHOLD = 0.35f

/** 预热细线的粗细。 */
private val SETTINGS_ARM_LINE = 2.dp

/** 锚定时往上留的余量：分区标题不要正好贴着顶边。 */
private val SETTINGS_ANCHOR_PAD = 12.dp

/**
 * 设置页两种形态之间的转场。
 *
 * 四条纪律，缺一条就会读成「页换了」而不是「东西展开了」：
 * 1. **进场比退场慢一档**（200/230 对 120）：旧内容先撤，新内容再铺开，中间没有两屏文字互糊。
 * 2. **位移与显影同拍**：[Motion.swapSlide] 与 [Motion.reveal] 是同一条弹簧（约 230ms），
 *    淡入 200 收在同一个尾巴上。旧版位移 120、淡入 220，慢放是「先落位、后显影」。
 * 3. **方向随目标翻转**：旧内容朝「新内容来的反方向」撤走 —— 展开时向上、收起时向下。
 *    旧版恒为向上，收起时两棵树同向，读不出「收起来」。
 * 4. **顶栏不动**：返回键与标题是整段转场里唯一的静止参照物。
 */
private fun AnimatedContentTransitionScope<SettingsScreenKey>.settingsSwapTransition(
    edgePx: Int,
    fontScale: Float,
    enterDropPx: Int = 0,
): ContentTransform {
    val toExpanded = !targetState.compact
    // 展开：新内容从上方落下来；收回：新内容从下方升上来
    // enterDropPx > 0：紧凑态的一次性提示卡此刻还挂在搜索框上方（首次切到完整布局）。
    // 新树不再从顶边上方 18dp 落下，而是从旧搜索框所在的高度起步，随提示卡退场一起
    // 上移到位 —— 否则同一个搜索框会在交叉淡出里从卡片下方瞬间换到顶部（「向上一跳」）。
    val enterOffset = if (toExpanded) (if (enterDropPx > 0) enterDropPx else -edgePx) else edgePx
    val enter = fadeIn(MotionFade.alpha(MotionFade.swapEnter)) +
        slideInVertically(Motion.swapSlide()) { enterOffset } +
        scaleIn(
            initialScale = if (fontScale <= SETTINGS_SWAP_SCALE_MAX_FONT) SETTINGS_SWAP_SCALE else 1f,
            animationSpec = Motion.reveal(),
            // 展开时原点在顶边（内容自顶向下长出来），收回时在底边（自底向上收回去）
            transformOrigin = if (toExpanded) TransformOrigin(0.5f, 0f) else TransformOrigin(0.5f, 1f),
        )
    val exit = fadeOut(MotionFade.alpha(MotionFade.exit)) +
        slideOutVertically(Motion.itemSlide()) {
            // 旧内容朝「新内容来的反方向」撤：展开时向上让位，收起时向下沉走
            if (toExpanded) -edgePx / 2 else edgePx / 2
        }
    return enter togetherWith exit
}

/**
 * 顶栏标题换字（设置 ↔ 某个入口名）。
 *
 * 旧版是硬切：内容 220ms 慢慢显影，标题却在一帧里换了字，两处节奏打架。
 * 这里 120ms 淡入 + 2dp 上移，与内容的首拍对齐，但不参与整块转场 —— 标题是参照物。
 */
private fun AnimatedContentTransitionScope<String>.settingsTitleTransition(
    risePx: Int,
): ContentTransform {
    val enter = fadeIn(MotionFade.alpha(MotionFade.exit)) +
        slideInVertically(Motion.itemSlide()) { risePx }
    val exit = fadeOut(MotionFade.alpha(MotionFade.exit)) +
        slideOutVertically(Motion.itemSlide()) { -risePx }
    // 两段标题宽度不同，裁剪会在换字瞬间切掉长标题的字头
    return (enter togetherWith exit).using(SizeTransform(clip = false))
}

/**
 * 一个设置分区块（分区标题 + 卡片 + 尾距）作为整体进出。
 *
 * 为什么要包一层而不是继续让它们当 Column 的直接子项：
 * 只有成为一个节点，才能让「这一块」自己从 0 高度长出来 —— 那正是
 * 用户 2026-11-18 要的「每个设置项都丝滑地收起、展开」。
 *
 * `revealDelayMs == null` 时完全不参与展开（锚点之上的块、以及不是布局切换的场合）：
 * 它们若也从 0 高度长出来，锚点那一块会被推着往下漂。
 *
 * 顺带承担锚点登记：块的 y = 分区标题的 y，`positionInParent()` 就是滚动内容坐标
 * （滚动位移作用在父 Column 的 placement 上，不影响子项相对父的坐标）。
 */
@Composable
private fun SettingsGroupBlock(
    group: SettingsGroup,
    showSection: (SettingsGroup) -> Boolean,
    revealDelay: (SettingsGroup) -> SettingsReveal?,
    sectionTops: MutableMap<SettingsGroup, Int>?,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!showSection(group)) return
    val positioner = if (sectionTops == null) Modifier else Modifier.onGloballyPositioned { coords ->
        sectionTops[group] = coords.positionInParent().y.roundToInt()
    }
    val reveal = revealDelay(group)
    if (reveal == null) {
        Column(
            modifier = Modifier.fillMaxWidth().then(positioner),
            verticalArrangement = Arrangement.spacedBy(SETTINGS_BLOCK_GAP),
            content = content,
        )
        return
    }
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(reveal) {
        if (reveal.delayMs > 0) delay(reveal.delayMs)
        shown = true
    }
    AnimatedVisibility(
        visible = shown,
        modifier = positioner,
        // 高度走 Motion.contentSize()（NoBouncy 弹簧，减动效下坍缩成 snap）：
        // 子项按最终尺寸测量一次，只有外层报出来的高度在长 —— 每帧不会重排十几行文字。
        // 不能长高的场合（新树的滚动位置非 0）只做错峰淡入，见 growThisTree。
        enter = (if (reveal.grow) {
            expandVertically(Motion.contentSize(), expandFrom = Alignment.Top)
        } else {
            EnterTransition.None
        }) + fadeIn(MotionFade.alpha(MotionFade.swapEnter)),
        exit = (if (reveal.grow) {
            shrinkVertically(Motion.contentSize(), shrinkTowards = Alignment.Top)
        } else {
            ExitTransition.None
        }) + fadeOut(MotionFade.alpha(MotionFade.exit)),
        label = "settingsGroup",
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SETTINGS_BLOCK_GAP),
            content = content,
        )
    }
}

@Composable
fun SettingsScreen(navController: NavController) {
    val themeMode by ThemeManager.themeMode.collectAsState()
    // 首页副标题编辑弹窗（首页品牌栏收起时也可从这里修改）
    var showSubtitleDialog by remember { mutableStateOf(false) }
    val homeSubtitle by AppPrefs.subtitleFlow.collectAsState()

    // ── 学习数据一键备份/恢复 ──
    val backupContext = LocalContext.current
    val backupResources = LocalResources.current
    val backupScope = rememberCoroutineScope()
    // 待确认的导入文件（选定后先弹覆盖确认，确认才落盘）
    var pendingImportUri by remember { mutableStateOf<Uri?>(null) }
    // 导入成功后的重启提示；非空即弹窗
    var backupRestartMessage by remember { mutableStateOf<String?>(null) }
    // ── 练习记录体积可见性（审计 2.2-15）──
    // records.json 是无界追加的学习档案：用户看不到它有多大，也就无从判断该不该归档。
    // 这里只做「可见性 + 超预算提示」，不做任何静默淘汰 —— 删用户的学习记录必须由用户自己发起。
    val recordsFile = remember { File(backupContext.filesDir, "records.json") }
    // null = 还没有记录文件（新装/刚清过）：这时不该显示「当前 0 B」，
    // 那会被读成「有记录但很小」，而事实是「还没有记录」。
    var recordsSizeBytes by remember { mutableStateOf<Long?>(null) }
    // 刷新触发器必须是**数据版本**，不能借某条 UI 文案当 key：早先挂在 backupRestartMessage 上，
    // 语义是错位的（改文案会触发重算、数据变了不一定触发），而且练完一轮回到设置页时体积根本不更新。
    // 导入备份会整体替换文件，所以导入成功时 +1 就够覆盖真正的变化。
    var recordsVersion by remember { mutableIntStateOf(0) }
    LaunchedEffect(recordsVersion) {
        recordsSizeBytes = withContext(Dispatchers.IO) {
            if (recordsFile.exists()) recordsFile.length() else null
        }
    }

    // ── 赞赏区（会话级隐藏 + 保存赞赏码）──
    val donationContext = LocalContext.current
    var showDonationMenu by remember { mutableStateOf(false) }
    // 保存完成后的结果目录；非空即弹「保存成功」弹窗
    var donationSavedDir by remember { mutableStateOf<String?>(null) }
    // 保存动作的触发计数：权限回调与直接保存都汇到这一条路径，避免两处逻辑分叉
    var donationSaveTrigger by remember { mutableIntStateOf(0) }
    val donationSavePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) donationSaveTrigger++
        else Toast.makeText(
            donationContext, R.string.donation_save_failed, Toast.LENGTH_SHORT
        ).show()
    }
    LaunchedEffect(donationSaveTrigger) {
        if (donationSaveTrigger == 0) return@LaunchedEffect
        val dir = withContext(Dispatchers.IO) { saveDonationQrToGallery(donationContext) }
        if (dir != null) donationSavedDir = dir
        else Toast.makeText(
            donationContext, R.string.donation_save_failed, Toast.LENGTH_SHORT
        ).show()
    }
    // 发起保存。Android 9 及以下写公共相册需要存储权限，先申请；Android 10+ 走 MediaStore 无需权限。
    val startSaveDonationQr: () -> Unit = {
        val needsPermission = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(
                donationContext, Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) != PackageManager.PERMISSION_GRANTED
        if (needsPermission) {
            donationSavePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            donationSaveTrigger++
        }
    }

    // ── 备份导出：先勾选要带走的数据类别，再让用户选文件 ──
    // 页面一打开就统计体积会白读一遍全库，所以只在面板打开时（IO 线程）算，算完再展示。
    var backupPickerVisible by remember { mutableStateOf(false) }
    // 体积统计读盘中的门闩：未就绪时面板显示加载态，而不是「没有可备份的数据」
    var backupStatsLoading by remember { mutableStateOf(false) }
    var backupSelection by remember { mutableStateOf<Set<BackupManager.Group>>(emptySet()) }
    var pendingBackupGroups by remember { mutableStateOf<Set<BackupManager.Group>>(emptySet()) }
    var backupSelectionInitialized by remember { mutableStateOf(false) }
    val backupStats by produceState(
        initialValue = emptyList<BackupManager.GroupStat>(),
        key1 = backupPickerVisible,
    ) {
        if (!backupPickerVisible) return@produceState
        backupStatsLoading = true
        value = withContext(Dispatchers.IO) { BackupManager.stats(backupContext.filesDir) }
        backupStatsLoading = false
    }
    LaunchedEffect(backupPickerVisible, backupStats) {
        if (backupPickerVisible && !backupSelectionInitialized && backupStats.isNotEmpty()) {
            // 默认勾选「有数据且非隐私类」的类目：AI 历史体积大且含全文对话，默认不带
            backupSelection = backupStats
                .filter { it.files > 0 && it.group in BackupManager.Group.defaultSelection() }
                .mapTo(mutableSetOf()) { it.group }
            backupSelectionInitialized = true
        }
    }
    LaunchedEffect(backupPickerVisible) {
        // 面板每次关闭都复位，下次打开重新按默认勾选（而不是沿用上次的临时选择）
        if (!backupPickerVisible) backupSelectionInitialized = false
    }

    val backupExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            backupScope.launch {
                val failure = withContext(Dispatchers.IO) {
                    runCatching {
                        backupContext.contentResolver.openOutputStream(uri)?.use { out ->
                            BackupManager.exportZip(
                                backupContext.filesDir, out, pendingBackupGroups,
                            )
                        } ?: throw BackupManager.BackupError.CannotWrite()
                    }.exceptionOrNull()
                }
                Toast.makeText(
                    backupContext,
                    if (failure == null) backupResources.getString(R.string.backup_export_done)
                    else backupResources.getString(
                        R.string.backup_export_failed, backupErrorMessage(backupContext, failure)
                    ),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }
    if (backupPickerVisible) {
        BackupPickerSheet(
            stats = backupStats,
            loading = backupStatsLoading,
            selected = backupSelection,
            onToggle = { g ->
                backupSelection = if (g in backupSelection) backupSelection - g else backupSelection + g
            },
            onSelectAll = {
                backupSelection = backupStats.filter { it.files > 0 }
                    .mapTo(mutableSetOf()) { it.group }
            },
            onClearAll = { backupSelection = emptySet() },
            onExport = {
                pendingBackupGroups = backupSelection
                backupPickerVisible = false
                backupScope.launch {
                    // 等 sheet 退场一帧再拉起系统文件选择器：同帧创建另一个窗口时，
                    // 部分 ROM 会把 chooser 顶掉（项目里已有同类踩坑记录）
                    kotlinx.coroutines.delay(90)
                    val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.getDefault()).format(Date())
                    backupExportLauncher.launch("blancall_backup_$stamp.zip")
                }
            },
            onDismissRequest = { backupPickerVisible = false },
        )
    }

    // ── 「导出并归档旧记录」（审计 2.2-15）：确认 → 选文件 → 导出成功后才裁剪 ──
    // 两步之间任何一步失败都不删数据：宁可归档不成，不可静默淘汰用户履历。
    val archiveRecordRepo = remember { RecordRepository.getInstance(recordsFile.absolutePath) }
    var archiveDialogVisible by remember { mutableStateOf(false) }
    var archiveCandidateCount by remember { mutableIntStateOf(0) }
    var pendingArchive by remember { mutableStateOf<List<PracticeRecord>?>(null) }
    val recordsArchiveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val toArchive = pendingArchive
        pendingArchive = null
        if (uri == null || toArchive == null) return@rememberLauncherForActivityResult
        backupScope.launch {
            val failure = withContext(Dispatchers.IO) {
                runCatching {
                    backupContext.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(archiveRecordRepo.archiveJson(toArchive).toByteArray(Charsets.UTF_8))
                    } ?: throw BackupManager.BackupError.CannotWrite()
                    // 导出成功后才裁剪；上面任何一步失败都会走 catch，一条都不删
                    archiveRecordRepo.removeByIds(toArchive.map { it.id }.toSet())
                }.exceptionOrNull()
            }
            if (failure == null) {
                recordsVersion++
                Toast.makeText(
                    backupContext,
                    backupResources.getString(com.ilyskyo.blancall.R.string.data_archive_done, toArchive.size),
                    Toast.LENGTH_LONG
                ).show()
            } else {
                Toast.makeText(
                    backupContext,
                    backupResources.getString(com.ilyskyo.blancall.R.string.data_archive_failed),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    val backupImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pendingImportUri = uri
        }
    }

    // ── 布局双态（渐进式披露）──
    // 紧凑 = 1 级概览 + 通用 2 级详情页；完整 = 现有分区原样平铺（逐字保留，老用户的安全区）。
    // 双态的意义：展开态承担「原位保护」（NN/g Spatial Memory 要求常用区在原位留副本），
    // 收起态承担「两级结构 + 搜索」（Android 官方对 15+ 项设置的要求），两者不冲突。
    val compactLayout by AppPrefs.settingsCompactFlow.collectAsState()
    val layoutHintSeen by AppPrefs.settingsLayoutHintSeenFlow.collectAsState()
    // 当前打开的是哪一个入口；null = 1 级（概览 / 完整布局）。完整布局下恒为 null。
    // 存 id 而不是枚举本身：rememberSaveable 只认可序列化类型，转屏 / 分屏重建后
    // 才还能停在原来那一页（平板上分屏拖动分隔线会反复重建 Activity）。
    var activeEntryId by rememberSaveable { mutableStateOf<String?>(null) }
    val activeEntry = activeEntryId?.let { id ->
        SettingsEntry.entries.firstOrNull { it.name == id }
    }
    // 搜索词提到页面这一级：进出二级页时概览整体离开组合，留在概览内部会丢 ——
    // 返回后搜索框空着、列表却还是筛选后的样子，用户得重输一遍（Baymard 点过的失效模式）。
    // 两种布局共用同一个词：切换布局时用户的查询意图不该被清掉，
    // 只是同一句话在紧凑布局筛入口、在完整布局筛分区（见 matchingGroups）。
    var settingsQuery by rememberSaveable { mutableStateOf("") }
    // 两种形态各记各的滚动位置：切过去还能回到自己上次停的地方（空间记忆），
    // 也不会因为另一种形态更短而被夹到顶部去。
    // 走 rememberSaveable：转屏 / 分屏拖分隔线会反复重建 Activity，普通 remember 每次都归零。
    val overviewScroll = rememberSaveable(saver = ScrollState.Saver) { ScrollState(0) }
    // 完整态里每个分区标题相对滚动内容顶部的 y（px）。只放内存、**不做 State**：
    // 每次布局都会写一遍，做成 State 等于让整页跟着布局重组。
    val sectionTops = remember { HashMap<SettingsGroup, Int>() }
    // 切到完整态时把锚点当**初值**交给新的 ScrollState —— 初值在首帧之前就生效，
    // 所以不会出现「先落到顶部、下一帧再跳下去」。generation 换了才重建。
    var expandedAnchor by remember { mutableIntStateOf(0) }
    var expandedGeneration by remember { mutableIntStateOf(0) }
    val expandedScroll = rememberSaveable(expandedGeneration, saver = ScrollState.Saver) {
        ScrollState(expandedAnchor)
    }
    // 每个入口都从顶部进入：remember(activeEntry) 换入口即新建状态，天然回到 0 且不闪一帧
    val detailScroll = remember(activeEntry) { ScrollState(0) }

    // 转场锁：260ms 内再长按不改目标态。否则 AnimatedContent 会把中间态当成起点，
    // 三棵树同时在场 —— 不是崩，是糊。
    var swapLocked by remember { mutableStateOf(false) }
    // 提示卡的「已看过」标记不能和切换同一帧写：退场中的紧凑树还在读 layoutHintSeen，
    // 一翻面提示卡就在那棵还没淡完的旧树里塌高度（shrinkVertically），把旧树上的
    // 搜索框一路顶上去 —— 2026-12-18「紧凑→完整时搜索框向上一跳」的来源。
    // 等转场锁松开、旧树已离场之后再落盘；下次回到紧凑布局提示照常不再出现。
    var markHintPending by remember { mutableStateOf(false) }
    LaunchedEffect(swapLocked) {
        if (swapLocked) {
            delay(SETTINGS_SWAP_LOCK_MS)
            swapLocked = false
            if (markHintPending) {
                markHintPending = false
                AppPrefs.markSettingsLayoutHintSeen()
            }
        }
    }
    // 回执：只有「刚切过」才存在，到点自己走。
    var receipt by remember { mutableStateOf<SettingsSwapReceipt?>(null) }
    LaunchedEffect(receipt, swapLocked) {
        if (receipt == null || swapLocked) return@LaunchedEffect
        delay(SETTINGS_RECEIPT_MS)
        receipt = null
    }
    // 「这一次切换」要不要让每个设置块依次展开。只在布局切换的那一次为真：
    // 首次进设置页、转屏重建都不该把展开放一遍。
    var revealPending by remember { mutableStateOf(false) }
    // 切换那一刻概览是不是停在顶部（1 = 停在顶部）。存快照，而不是让组合直接读
    // ScrollState.value：那是个 State，在组合里读等于让整页跟着每一帧滚动重组。
    var overviewWasAtTop by remember { mutableIntStateOf(1) }
    // 这次切到完整态时锚在哪一组：锚点之上的块不参与高度展开，否则它们会把锚点推下去
    var anchorOrdinalAtSwitch by remember { mutableIntStateOf(0) }
    // 切到完整态时注入的初始滚动位置。非 0 时**不能让块从 0 高度长出来**：
    // ScrollState 会在内容变矮时把 value 夹到 maxValue，锚点会被夹到 0 并永远丢失。
    var anchorScrollAtSwitch by remember { mutableIntStateOf(0) }
    // 两处 dp → px 的换算：锚点余量与标题换字的上移都要在 switchLayout / 标题区之前算好
    val anchorPadPx = with(LocalDensity.current) { SETTINGS_ANCHOR_PAD.roundToPx() }
    val titleRisePx = with(LocalDensity.current) { SETTINGS_TITLE_RISE.roundToPx() }
    val blockGapPx = with(LocalDensity.current) { SETTINGS_BLOCK_GAP.roundToPx() }
    // 概览一次性提示卡的高度（一级概览里它垫在搜索框上方）：首次紧凑→完整时用来把
    // 新树的入场起点对齐到旧搜索框的位置，避免搜索框在转场里「向上一跳」。
    var hintCardHeightPx by remember { mutableIntStateOf(0) }
    var hintEnterDropPx by remember { mutableIntStateOf(0) }

    // 切换只改状态：转场交给下面那个 AnimatedContent（见 settingsSwapTransition）。
    // anchor 是调用方指定的落点入口（二级页长按 = 当前入口）；null 时按概览视口顶部那一行算。
    val switchLayout: (Boolean, SettingsEntry?) -> Unit = { toCompact, anchorEntry ->
        if (toCompact != compactLayout && !swapLocked) {
            // 概览此刻停在哪儿：紧凑行要不要从 0 高度长出来，取决于新树会不会恢复到一个
            // 非零滚动位置 —— 会的话，上方那几行一长高，视口里的内容就会被推着漂。
            val atTop = overviewScroll.value == 0
            overviewWasAtTop = if (atTop) 1 else 0
            // 首次切到完整布局时提示卡还压着搜索框：新树从卡片下方起步（没有量到高度就退回默认位移）
            hintEnterDropPx = if (!toCompact && !layoutHintSeen && hintCardHeightPx > 0) {
                hintCardHeightPx + blockGapPx
            } else {
                0
            }
            if (!toCompact) {
                // 锚定：二级页长按 → 当前入口的第一组；概览里长按 → 从顶部开始。
                //
                // 概览这一路**不能**沿用「第一组的 y」当锚点（2026-12-18）：完整布局顶部
                // 加了搜索栏之后，外观分区的 y 里多出 52dp 搜索框 + 12dp 间距，锚点因此变成
                // 52dp —— 切过去的第一帧就把搜索框滚出画面上沿，还让 anchorScrollAtSwitch
                // 非 0、关掉了逐块展开。概览本身就在顶部，这里固定落 0；二级页仍按入口
                // 第一组的高度锚定，保持从二级页返回原位的空间连续性。
                val anchorGroup = anchorEntry?.groups?.firstOrNull()
                anchorOrdinalAtSwitch = anchorGroup?.ordinal
                    ?: SettingsEntry.entries.firstOrNull()?.groups?.firstOrNull()?.ordinal ?: 0
                expandedAnchor = if (anchorGroup == null) {
                    0
                } else {
                    sectionTops[anchorGroup]?.let { (it - anchorPadPx).coerceAtLeast(0) } ?: 0
                }
                expandedGeneration++
                anchorScrollAtSwitch = expandedAnchor
            }
            // 回执记的是**切换前**的形态，浮层据此说明刚切到了哪一种布局
            receipt = SettingsSwapReceipt(compact = compactLayout)
            activeEntryId = null
            AppPrefs.settingsCompact = toCompact
            // 用户 2026-11-14：「长按过一次，再长按回来之后，这个提示就应该自动消失」。
            // 「学会了」的判据是**真的切换过**，不是点过 ×；所以标记写在这里，
            // 而不是只挂在 onDismissHint 上 —— 否则每次切回概览都要再看一遍同一句提示。
            // 写入时机延到转场结束（见 markHintPending）：切换当帧写会让退场中的紧凑树塌提示卡。
            if (!layoutHintSeen) markHintPending = true
            revealPending = true
            swapLocked = true
        }
    }
    // 二级页里的系统返回键先回 1 级，不能直接退出设置页（Baymard：子页返回「2 steps back」是头号翻车）
    BackHandler(enabled = activeEntry != null) { activeEntryId = null }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                // 设置页内容视口直达屏幕底边：不再让位系统导航条、不预留底部 padding
                .padding(start = 20.dp, end = 20.dp, top = 12.dp)
        ) {
        // 顶部返回按钮 + 标题
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BackButton(onClick = {
                if (activeEntry != null) activeEntryId = null else navController.popBackStack()
            })
            Spacer(Modifier.width(12.dp))
            // ── 标题区 = 长按热区 ──
            // 只留长按这一个入口是用户 2026-11-13 的决定（撤掉胶囊与双击）；
            // 读屏用户走 semantics 上的 onLongClick 动作，不必真的按住不放。
            //
            // 热区只覆盖「标题文字 + 左右各 8dp」（2026-11-18 修订）：旧版 `weight(1f)` 铺满
            // 整行剩余宽度（约 240dp），而误触几乎都来自拇指停在标题右侧那片空白里 ——
            // 面积降一个量级，视觉上一个像素都没变。
            val titleText = activeEntry?.let { settingsEntryTitle(it) }
                ?: stringResource(com.ilyskyo.blancall.R.string.settings)
            // 目标态名：既是长按的预告（200ms 后浮出），也是读屏的动作标签
            val toggleLabel = stringResource(
                if (compactLayout) com.ilyskyo.blancall.R.string.settings_layout_full
                else com.ilyskyo.blancall.R.string.settings_layout_compact
            )
            val layoutStateDescription = stringResource(
                if (compactLayout) com.ilyskyo.blancall.R.string.settings_layout_state_compact
                else com.ilyskyo.blancall.R.string.settings_layout_state_full,
                if (compactLayout) SettingsEntry.entries.size else SettingsGroup.entries.size,
            )
            // 预热进度：由**动画时钟**推，不由 pointer 事件推 ——
            // 手指按住不动时一个事件都不会来，靠 positionChange 推的进度会僵在原地。
            var pressing by remember { mutableStateOf(false) }
            val arm = remember { Animatable(0f) }
            val longPressMs = LocalViewConfiguration.current.longPressTimeoutMillis
            val confirmHaptic = rememberConfirmHaptic()
            val lockedHaptic = rememberHaptic(HapticTier.Toggle)
            val lockedNow by rememberUpdatedState(swapLocked)
            LaunchedEffect(pressing) {
                if (pressing) arm.animateTo(1f, MotionFade.armSweep(longPressMs.toInt()))
                else arm.animateTo(0f, MotionFade.armRelax())
            }
            // 200ms 起浮出目标态名。derivedStateOf 只在跨过阈值那一下重组一次，
            // 不会让整块标题跟着每一帧进度重组。
            val aimVisible by remember {
                derivedStateOf { pressing && arm.value >= SETTINGS_AIM_THRESHOLD }
            }
            // 细线：底槽 6%、走满的那一段 14%。两个都极淡，是为了不跟标题抢第一眼
            val armColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.14f)
            val trackColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.06f)
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    // 热区向外多留 8dp，视觉位置不能跟着挪：先往左挪同样的量再吃 padding，
                    // 标题左缘仍与下方内容对齐（那 8dp 落在 BackButton 与标题之间的 12dp 空档里）
                    .offset(x = -SETTINGS_HOT_PAD)
                    // 先手势后 padding：触摸区要把那 8dp 也算进去
                    .pointerInput(compactLayout, activeEntry) {
                        awaitEachGesture {
                            val down = awaitFirstDown(
                                requireUnconsumed = false, pass = PointerEventPass.Initial,
                            )
                            val slop = viewConfiguration.touchSlop
                            var drift = Offset.Zero
                            pressing = true
                            // 观察而不消费：Main pass 是子→父，内层先消费就分不清
                            // 「超时」与「被取消」（HomeCardCanvas 踩过同一个坑）
                            val interrupted = withTimeoutOrNull(
                                viewConfiguration.longPressTimeoutMillis
                            ) {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) break
                                    drift += change.positionChange()
                                    // 累计位移超 slop 即取消：正常长按的手抖不该被吃掉
                                    if (drift.getDistance() > slop) break
                                }
                            }
                            pressing = false
                            if (interrupted == null) {
                                // 时间到，且全程按住、没滑出 slop
                                if (lockedNow) {
                                    // 转场锁里的第二次长按：只给一次轻触觉，不改目标态。
                                    // 改了会让 AnimatedContent 以中间态为起点，三棵树叠着糊。
                                    lockedHaptic()
                                } else {
                                    // 唯一的提交确认，必须硬
                                    confirmHaptic()
                                    switchLayout(!compactLayout, activeEntry)
                                }
                                // 达标后吃掉剩余事件直到抬手：否则抬手会被下面的可点元素接走
                                //（旧版「长按进编辑后点完成又跳详情」同源）
                                down.consume()
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    event.changes.forEach { it.consume() }
                                    if (event.changes.all { !it.pressed }) break
                                }
                            }
                            // 未达标（抬手 / 滑出 slop）什么都不用做：pressing=false 已经把线退回
                        }
                    }
                    .semantics(mergeDescendants = true) {
                        onLongClick(label = toggleLabel) {
                            switchLayout(!compactLayout, activeEntry)
                            return@onLongClick true
                        }
                        // 读屏用户切完立刻知道自己在哪一态，不必靠数行数
                        stateDescription = layoutStateDescription
                    }
                    .padding(horizontal = SETTINGS_HOT_PAD),
                contentAlignment = Alignment.CenterStart
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AnimatedContent(
                        targetState = titleText,
                        transitionSpec = { settingsTitleTransition(titleRisePx) },
                        label = "settingsTitle",
                        contentAlignment = Alignment.CenterStart,
                    ) { title ->
                        TopBarTitle(
                            text = title,
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            // 预热细线画字形正下方：走长度而不是走亮度，不透明度压在 14%，
                            // 它只是「还要按多久」的读数，不该抢标题。字重字号一律不动 ——
                            // 改字重会触发文字重排，标题会跳一下。
                            modifier = Modifier.drawWithContent {
                                drawContent()
                                if (pressing || arm.value > 0f) {
                                    val lineH = SETTINGS_ARM_LINE.toPx()
                                    val top = size.height - lineH
                                    if (pressing) {
                                        drawRect(
                                            color = trackColor,
                                            topLeft = Offset(0f, top),
                                            size = Size(size.width, lineH),
                                        )
                                    }
                                    drawRect(
                                        color = armColor,
                                        topLeft = Offset(0f, top),
                                        size = Size(size.width * arm.value, lineH),
                                    )
                                }
                            },
                        )
                    }
                    // 预告：目标态名。它是提示，不是按钮 —— 不描边、不填色、不进焦点
                    AnimatedVisibility(
                        visible = aimVisible,
                        enter = fadeIn(MotionFade.alpha(MotionFade.exit)) +
                            slideInHorizontally(Motion.itemSlide()) { it / 4 },
                        exit = fadeOut(MotionFade.alpha(MotionFade.exit)) +
                            slideOutHorizontally(Motion.itemSlide()) { it / 4 },
                    ) {
                        Text(
                            text = toggleLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                            modifier = Modifier.padding(start = 10.dp),
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(24.dp))

        // ── 形态切换的转场 ──
        // 用户 2026-11-14：「长按切换两种布局时……要那种非常丝滑的收起和展开的效果」；
        // 2026-11-18 追加：「每个设置项都丝滑地收起、展开」。
        // 旧实现是 StateSwap 的纯交叉淡出（180/120）：两棵树在同一位置叠着溶开，
        // 一屏 6 行目录与一屏 13 张卡片的文字会糊在一起，读起来是「闪了一下」而不是「展开」。
        //
        // 现在的编排（仍然**保留双树同时在场**，绝不退回单树换形态 —— 那会抓到空白帧，
        // 见 StateSwap 的 KDoc）：
        //   整块  = 淡入 200 + 从 18dp 外落下（与 scaleIn 同一条 230ms 弹簧）+ 0.99 倍铺开
        //   块内  = 每个分区块 / 入口行按 index 错峰 30ms 依次「展开」（高度 + 淡入）
        //   退场  = 淡出 120 + 反向撤走 9dp（方向随目标翻转，比进场快一档）
        val swapEdgePx = with(LocalDensity.current) { SETTINGS_SWAP_EDGE.toPx().toInt() }
        val fontScale = LocalDensity.current.fontScale
        AnimatedContent(
            targetState = SettingsScreenKey(compact = compactLayout, entryId = activeEntryId),
            transitionSpec = { settingsSwapTransition(swapEdgePx, fontScale, hintEnterDropPx) },
            label = "settingsLayout",
            modifier = Modifier.weight(1f)
        ) { key ->
            val keyEntry = key.entryId?.let { id ->
                SettingsEntry.entries.firstOrNull { it.name == id }
            }
            // 二级页只渲染这个入口含的分区；完整布局照旧全部平铺
            // 完整布局顶层带搜索（2026-11-21）：输入了词就只留命中的分区，
            // 命中判据与紧凑布局那份搜索索引同源（matchingGroups）。
            val filteringFull = !key.compact && key.entryId == null && settingsQuery.isNotBlank()
            val matchedGroups: Set<SettingsGroup>? =
                if (filteringFull) matchingGroups(settingsQuery) else null
            val showSection: (SettingsGroup) -> Boolean = { group ->
                (!key.compact || keyEntry?.groups?.contains(group) == true) &&
                    (matchedGroups == null || group in matchedGroups)
            }
            // 这一棵树要不要走「逐块展开」：**在它第一次组合时定格**。
            // 用 remember(key) 而不是直接读 revealPending —— 后者在 600ms 后会被清掉，
            // 直接读会让已经开始的展开在半途被换成静态树（动画硬切一刀）。
            val animateThisTree = remember(key) { revealPending }
            LaunchedEffect(key) {
                if (animateThisTree) {
                    delay(SETTINGS_REVEAL_TOTAL_MS)
                    revealPending = false
                }
            }
            // 登场顺序 = 分区在枚举里的次序。锚点之上的块不参与「高度展开」：
            // 它们若从 0 高度长出来，锚点那一块会被推着往下漂 —— 那是比不动更糟的一种动。
            // 用切换时记下的锚点序：切换后 activeEntryId 已清空，这里已经拿不到入口了
            val anchorOrder = remember(key) { anchorOrdinalAtSwitch }
            // 这一棵树能不能让块「长高」：只有新树的滚动位置为 0 时才行。
            // 否则 ScrollState 会把恢复的偏移夹到当前内容高度（内容从 0 长起来的头几帧尤其矮），
            // 锚点一旦被夹到 0 就再也回不来 —— 那种场合只做错峰淡入，不动高度。
            val growThisTree = remember(key) {
                if (key.compact) overviewWasAtTop == 1 else anchorScrollAtSwitch == 0
            }
            val groupRevealDelay: (SettingsGroup) -> SettingsReveal? = { group ->
                if (!animateThisTree) null
                else SettingsReveal(
                    // 不封顶：每组都必须有自己的一帧（见 SETTINGS_REVEAL_STEP_MS 的注释）
                    delayMs = (group.ordinal - anchorOrder).coerceAtLeast(0) * SETTINGS_REVEAL_STEP_MS,
                    grow = growThisTree,
                )
            }
            // 只有完整态登记分区 y：二级页里同一个分区会在另一个滚动容器里被量一次，
            // 那份坐标会覆盖掉完整态的锚点，切过去就落到错误位置。
            val topsSink: MutableMap<SettingsGroup, Int>? = if (key.compact) null else sectionTops
            val entryRevealDelay: (SettingsEntry) -> SettingsReveal? = { entry ->
                if (!animateThisTree) null
                else SettingsReveal(
                    delayMs = entry.ordinal * SETTINGS_REVEAL_STEP_MS,
                    grow = growThisTree,
                )
            }
            // 正文里要不要再写分区标题：**只有组名与入口名一字不差时才省**（见 sectionTitleVisible）。
            // 旧规则是「二级页一律隐藏分区标题」，合并入口后会导致「内容与数据」页里
            // 三段（内容管理 / 数据 / 扩展）没有小标题，读起来是一整块 —— 必须按组判。

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(
                        when {
                            key.entryId != null -> detailScroll
                            key.compact -> overviewScroll
                            else -> expandedScroll
                        }
                    ),
                verticalArrangement = Arrangement.spacedBy(SETTINGS_BLOCK_GAP)
            ) {
                // 1 级概览（只在紧凑布局的顶层出现；完整布局与二级页都直接摊开各自的分区）
                if (key.compact && key.entryId == null) {
                    SettingsCompactOverview(
                        query = settingsQuery,
                        onQueryChange = { settingsQuery = it },
                        hintVisible = !layoutHintSeen,
                        onDismissHint = { AppPrefs.markSettingsLayoutHintSeen() },
                        onOpenEntry = { entry ->
                            // 转场中的旧树不接点击：否则会打开一个「已经不存在的入口」
                            if (!swapLocked) activeEntryId = entry.name
                        },
                        revealDelay = entryRevealDelay,
                        onHintHeight = { hintCardHeightPx = it },
                    )
                }

                // 完整布局的顶部搜索栏（2026-11-21 用户：两种布局都要有）。
                // 与紧凑布局同一枚自绘控件、同一个搜索词，只是落点不同：
                // 这里不跳页，直接把没命中的分区藏掉 —— 一屏 13 个分区，长了眼睛也不好找。
                if (!key.compact && key.entryId == null) {
                    SettingsSearchField(
                        query = settingsQuery,
                        onQueryChange = { settingsQuery = it },
                    )
                    if (filteringFull && matchedGroups.isNullOrEmpty()) {
                        Text(
                            stringResource(R.string.settings_search_empty),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 28.dp),
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                SettingsGroupBlock(SettingsGroup.APPEARANCE, showSection, groupRevealDelay, topsSink) {
                    // ── 外观 ──
                    SettingsSectionTitle(R.string.appearance, visible = sectionTitleVisible(SettingsGroup.APPEARANCE, keyEntry))

                    GlassCard(
                        backdrop = false,
                        modifier = Modifier.fillMaxWidth(),
                        shape = SmoothRoundedCornerShape(14.dp)
                    ) {
                        Column(Modifier.padding(4.dp)) {
                            // 浅色米黄底色开关（深色模式始终纯黑，不受此开关影响）
                            val lightBeige by AppPrefs.lightBeigeBackgroundFlow.collectAsState()

                            // 主题模式：固定 3 行列表（与米黄底色开关无关）
                            OptionRow(
                                label = stringResource(com.ilyskyo.blancall.R.string.theme_light),
                                selected = themeMode == ThemeMode.LIGHT,
                                onClick = { ThemeManager.setThemeMode(ThemeMode.LIGHT) }
                            )
                            OptionDivider(
                                faded = themeMode == ThemeMode.LIGHT || themeMode == ThemeMode.DARK
                            )
                            OptionRow(
                                label = stringResource(com.ilyskyo.blancall.R.string.theme_dark),
                                selected = themeMode == ThemeMode.DARK,
                                onClick = { ThemeManager.setThemeMode(ThemeMode.DARK) }
                            )
                            OptionDivider(
                                faded = themeMode == ThemeMode.DARK || themeMode == ThemeMode.SYSTEM
                            )
                            OptionRow(
                                label = stringResource(com.ilyskyo.blancall.R.string.theme_system),
                                selected = themeMode == ThemeMode.SYSTEM,
                                onClick = { ThemeManager.setThemeMode(ThemeMode.SYSTEM) }
                            )

                            HorizontalDivider(Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                            // ── 界面语言 ──
                            // 语言名用各自语言的写法（见 AppLocale 注释）：切换入口若跟着当前语言走，
                            // 换错一次就找不到回来的那一项。「跟随系统」是模式不是语言，跟着界面走。
                            // 13 以上走框架 LocaleManager，13 以下走本地 tag + attachBaseContext 注入，
                            // 两条通道都能切，所以不按版本设门。
                            // 七个选项不再整列摊在设置页里（那会占掉大半屏）：
                            // 点这一行就地弹出选项卡，选完立刻收起。
                            val localeContext = LocalContext.current
                            val currentLocale = AppLocale.current(localeContext)
                            // 语言字形是标题的「第五个字」：尺寸与间隙都按 sp 换算，
                            // 跟随系统字号一起缩放，否则大字号下会缩成一个小点。
                            val localeDensity = LocalDensity.current
                            val languageGlyphSize = with(localeDensity) { 18.sp.toDp() }
                            val languageGlyphWidth = languageGlyphSize * 28f / 24f
                            val languageGlyphGap = with(localeDensity) { 1.5.sp.toDp() }
                            // 字形视框中「文」的墨迹重心偏高约 0.8sp，与汉字正文视觉居中对齐时微微下沉
                            val languageGlyphDrop = with(localeDensity) { 0.8.sp.toDp() }
                            var showLocaleMenu by remember { mutableStateOf(false) }
                            val localeLabel: @Composable (AppLocale) -> String = { choice: AppLocale ->
                                if (choice == AppLocale.FollowSystem)
                                    stringResource(com.ilyskyo.blancall.R.string.theme_system) else choice.nativeName
                            }
                            Box {
                                Surface(
                                    onClick = { showLocaleMenu = true },
                                    color = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        Modifier.padding(horizontal = 16.dp, vertical = 14.dp).fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            // 「文A」字形紧跟标题，当成第五个字：认语言入口靠图形不靠汉字，
                                            // 换成看不懂的语言时也能一眼找到这一行。
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(stringResource(com.ilyskyo.blancall.R.string.ui_language),
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    color = MaterialTheme.colorScheme.onSurface)
                                                Spacer(Modifier.width(languageGlyphGap))
                                                AppIcon(
                                                    kind = AppIconKind.Language,
                                                    modifier = Modifier
                                                        .height(languageGlyphSize)
                                                        .width(languageGlyphWidth)
                                                        .offset(y = languageGlyphDrop),
                                                    tint = MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                            Spacer(Modifier.height(2.dp))
                                            Text(stringResource(com.ilyskyo.blancall.R.string.ui_language_desc),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(end = 16.dp))
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(localeLabel(currentLocale),
                                                style = localeNameStyle(currentLocale, MaterialTheme.typography.labelMedium),
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                }
                                GlassDropdownMenu(
                                    expanded = showLocaleMenu,
                                    onDismissRequest = { showLocaleMenu = false }
                                ) {
                                    AppLocale.entries.forEach { choice ->
                                        val picked = currentLocale == choice
                                        GlassMenuItem(
                                            onClick = {
                                                showLocaleMenu = false
                                                // 13+ 由框架重建，13 以下由 AppLocale.apply 自己 recreate
                                                AppLocale.apply(localeContext, choice)
                                            },
                                            label = {
                                                Text(localeLabel(choice),
                                                    style = localeNameStyle(choice, MaterialTheme.typography.bodyMedium),
                                                    color = MaterialTheme.colorScheme.onSurface)
                                            },
                                            trailing = {
                                                if (picked) AppIcon(
                                                    kind = AppIconKind.Check,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        )
                                    }
                                }
                            }

                            HorizontalDivider(Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                            Row(
                                Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(stringResource(com.ilyskyo.blancall.R.string.beige_background), style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface)
                                    Text(stringResource(com.ilyskyo.blancall.R.string.beige_background_desc),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(end = 16.dp))
                                }
                                GlassSwitch(
                                    checked = lightBeige,
                                    onCheckedChange = { AppPrefs.lightBeigeBackgroundEnabled = it }
                                )
                            }

                            // 页面灰色底（默认关 = 与卡片同色，即旧版观感）；开启后底色深一档、卡片靠面差立起来。
                            // 存储语义仍是 flatBackground=true 表示「同色」，这里只把开关的极性倒过来：
                            // 用户理解的是「打开=灰底」，不是「关掉同色」。
                            val flatBackground by AppearanceStore.state.collectAsState()
                            HorizontalDivider(Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                            Row(
                                Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(stringResource(com.ilyskyo.blancall.R.string.flat_background),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface)
                                    Text(stringResource(com.ilyskyo.blancall.R.string.flat_background_desc),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(end = 16.dp))
                                }
                                GlassSwitch(
                                    checked = !flatBackground.flatBackground,
                                    onCheckedChange = { on ->
                                        AppearanceStore.update { it.copy(flatBackground = !on) }
                                    }
                                )
                            }

                            HorizontalDivider(Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                            // ── 界面字体（标题/正文族）──
                            // 内置霞鹜文楷与阅读页共用同一份 ttf，不额外增包体；
                            // 「系统衬线」在某些国产 ROM 上会退化成黑体，选内置楷体可绕开机型差异。
                            val appearance by AppearanceStore.state.collectAsState()
                            var showFontMenu by remember { mutableStateOf(false) }
                            val fontLabelRes = when (appearance.uiFont) {
                                AppearanceSnapshot.FONT_SANS -> com.ilyskyo.blancall.R.string.ui_font_sans
                                AppearanceSnapshot.FONT_XWWK -> com.ilyskyo.blancall.R.string.ui_font_xwwk
                                else -> com.ilyskyo.blancall.R.string.ui_font_serif
                            }
                            Box {
                                Surface(
                                    onClick = { showFontMenu = true },
                                    color = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        Modifier.padding(horizontal = 16.dp, vertical = 14.dp).fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(stringResource(com.ilyskyo.blancall.R.string.ui_font),
                                                style = MaterialTheme.typography.bodyLarge,
                                                color = MaterialTheme.colorScheme.onSurface)
                                            Text(stringResource(com.ilyskyo.blancall.R.string.ui_font_desc),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(end = 16.dp))
                                        }
                                        Text(stringResource(fontLabelRes),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary)
                                    }
                                }
                                GlassDropdownMenu(
                                    expanded = showFontMenu,
                                    onDismissRequest = { showFontMenu = false }
                                ) {
                                    listOf(
                                        AppearanceSnapshot.FONT_SERIF to com.ilyskyo.blancall.R.string.ui_font_serif,
                                        AppearanceSnapshot.FONT_SANS to com.ilyskyo.blancall.R.string.ui_font_sans,
                                        AppearanceSnapshot.FONT_XWWK to com.ilyskyo.blancall.R.string.ui_font_xwwk,
                                    ).forEach { (value, labelRes) ->
                                        val picked = appearance.uiFont == value
                                        GlassMenuItem(
                                            onClick = {
                                                showFontMenu = false
                                                AppearanceStore.update { it.copy(uiFont = value) }
                                            },
                                            label = {
                                                Text(stringResource(labelRes),
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurface)
                                            },
                                            trailing = {
                                                if (picked) AppIcon(
                                                    kind = AppIconKind.Check,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        )
                                    }
                                }
                            }

                            HorizontalDivider(Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                            // ── 界面字号 ──
                            FontScaleSlider(current = appearance.uiFontScale)

                            HorizontalDivider(Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                            // ── 玻璃染色（液态玻璃是否吸取主题色）──
                            Row(
                                Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(stringResource(com.ilyskyo.blancall.R.string.glass_tint),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface)
                                    Text(stringResource(com.ilyskyo.blancall.R.string.glass_tint_desc),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(end = 16.dp))
                                }
                                GlassSwitch(
                                    checked = appearance.glassTint,
                                    onCheckedChange = { v -> AppearanceStore.update { it.copy(glassTint = v) } }
                                )
                            }

                            HorizontalDivider(Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                            // ── 导航栏液态玻璃开关（关闭后底部导航栏回退纯色底）──
                            val navGlass by AppPrefs.navLiquidGlassFlow.collectAsState()
                            Row(
                                Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(stringResource(com.ilyskyo.blancall.R.string.nav_glass), style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface)
                                    Text(stringResource(com.ilyskyo.blancall.R.string.nav_glass_desc),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(end = 16.dp))
                                }
                                GlassSwitch(
                                    checked = navGlass,
                                    onCheckedChange = { AppPrefs.navLiquidGlassEnabled = it }
                                )
                            }

                            HorizontalDivider(Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                            // ── 触感强度（本 app 自己的四档）──
                            // 不去镜像系统的全局触感开关：直振本来就是为绕开「定制 ROM 把触感
                            // 弱化到无感」而写的（见 ui/common/Haptics.kt），镜像开关等于把那个
                            // 老问题重新请回来。想关，就用这里的「关」。
                            val hapticLevel by AppPrefs.hapticLevelFlow.collectAsState()
                            var showHapticMenu by remember { mutableStateOf(false) }
                            // 存进偏好的是字符串档名；认不出来时按「标准」显示，不给空标签
                            val hapticLabelRes = hapticLevelChoices
                                .firstOrNull { it.first == hapticLevel }?.second
                                ?: hapticLevelChoices[1].second
                            Box {
                                Surface(
                                    onClick = { showHapticMenu = true },
                                    color = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        Modifier.padding(horizontal = 16.dp, vertical = 14.dp).fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(stringResource(com.ilyskyo.blancall.R.string.haptic_strength), style = MaterialTheme.typography.bodyLarge,
                                                color = MaterialTheme.colorScheme.onSurface)
                                            Spacer(Modifier.height(2.dp))
                                            Text(stringResource(com.ilyskyo.blancall.R.string.haptic_strength_desc),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(end = 16.dp))
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(stringResource(hapticLabelRes),
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                }
                                GlassDropdownMenu(
                                    expanded = showHapticMenu,
                                    onDismissRequest = { showHapticMenu = false }
                                ) {
                                    hapticLevelChoices.forEach { (value, labelId) ->
                                        val picked = hapticLevel == value
                                        GlassMenuItem(
                                            onClick = {
                                                showHapticMenu = false
                                                AppPrefs.setHapticLevel(value)
                                            },
                                            label = {
                                                Text(stringResource(labelId),
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurface)
                                            },
                                            trailing = {
                                                if (picked) AppIcon(
                                                    kind = AppIconKind.Check,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        )
                                    }
                                }
                            }

                            HorizontalDivider(Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                            // ── 首页副标题（点击编辑；首页品牌栏收起时也能从这里修改）──
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .pressClick { showSubtitleDialog = true }
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(stringResource(com.ilyskyo.blancall.R.string.home_subtitle), style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface)
                                    Text(stringResource(com.ilyskyo.blancall.R.string.home_subtitle_desc),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(end = 16.dp))
                                }
                                Text(stringResource(com.ilyskyo.blancall.R.string.edit), style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary)
                            }

                            // 内置素材库已移至下方「素材库」分组
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                }

                SettingsGroupBlock(SettingsGroup.THEME_COLOR, showSection, groupRevealDelay, topsSink) {
                    // ── 主题色 ──
                    SettingsSectionTitle(R.string.theme_color, visible = sectionTitleVisible(SettingsGroup.THEME_COLOR, keyEntry))

                    GlassCard(
                        backdrop = false,
                        modifier = Modifier.fillMaxWidth(),
                        shape = SmoothRoundedCornerShape(14.dp)
                    ) {
                        val appearance by AppearanceStore.state.collectAsState()
                        val isDark = isBlancallDark()
                        var showCustomPicker by remember { mutableStateOf(false) }
                        val accentIndex = appearance.accentIndex
                        // 6 颗 40dp + 5×8dp = 280dp。可用宽度 = 屏宽 − 页面 40 − 卡片 32 = 288dp（360dp 机型），
                        // 留 8dp 余量。旧版 44dp + 12dp = 324dp 在 360dp 屏溢出 36dp，居中排列 ⇒ 首尾各被裁 18dp。
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // 根据系统深色模式选择 primaryDark/primaryLight，保证深色下对比度
                            AccentPresets.forEachIndexed { index, preset ->
                                val isSelected = !appearance.useCustomAccent && index == accentIndex
                                val accentColor = if (isDark) preset.primaryDark else preset.primaryLight
                                Surface(
                                    onClick = { AppearanceStore.setAccentIndex(index) },
                                    shape = RoundedCornerShape(50),
                                    color = if (isSelected) accentColor.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surface,
                                    modifier = Modifier.size(40.dp),
                                    border = if (isSelected)
                                        BorderStroke(2.5.dp, accentColor)
                                    else
                                        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Surface(
                                            modifier = Modifier.size(22.dp),
                                            shape = RoundedCornerShape(50),
                                            color = accentColor,
                                            content = {}
                                        )
                                        if (isSelected) {
                                            AppIcon(
                                                kind = AppIconKind.Check,
                                                tint = accentColor,
                                                modifier = Modifier.size(13.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        HorizontalDivider(Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))

                        // ── 自定义主题色（色环自由取色）──
                        Surface(
                            onClick = { showCustomPicker = true },
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                Modifier.padding(horizontal = 16.dp, vertical = 14.dp).fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(stringResource(com.ilyskyo.blancall.R.string.theme_color_custom),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface)
                                    Text(stringResource(com.ilyskyo.blancall.R.string.theme_color_custom_desc),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(end = 16.dp))
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    val dot = if (appearance.useCustomAccent) Color(appearance.customArgb)
                                    else MaterialTheme.colorScheme.outlineVariant
                                    Box(
                                        Modifier
                                            .size(20.dp)
                                            .clip(RoundedCornerShape(50))
                                            .background(dot)
                                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(50))
                                    )
                                    if (appearance.useCustomAccent) {
                                        Spacer(Modifier.width(8.dp))
                                        AppIcon(
                                            kind = AppIconKind.Check,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // ── 跟随系统取色（Android 12+ 动态取色）──
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            HorizontalDivider(Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                            Row(
                                Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(stringResource(com.ilyskyo.blancall.R.string.material_you),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface)
                                    Text(stringResource(com.ilyskyo.blancall.R.string.material_you_desc),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(end = 16.dp))
                                }
                                GlassSwitch(
                                    checked = appearance.materialYou,
                                    onCheckedChange = { v -> AppearanceStore.update { it.copy(materialYou = v) } }
                                )
                            }
                        }

                        if (showCustomPicker) {
                            // 单独抽一层：GlassModalBottomSheet 的签名里带 SheetState（实验性 M3 API），
                            // 调用点必须 OptIn —— 把 OptIn 关在这个小组件里，别污染整个设置页。
                            CustomAccentSheet(
                                appearance = appearance,
                                onDismiss = { showCustomPicker = false }
                            )
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                }

                SettingsGroupBlock(SettingsGroup.READING, showSection, groupRevealDelay, topsSink) {
                    // ── 阅读设置 ──
                    // 这些项以前只能进「阅读模式」才改得到（2026-11-21 用户要求搬进来）。
                    // 这里写的是**全局默认值**：单篇改过就以那篇的存档为准，
                    // 卡片末尾那行「让所有文章改用这里的设置」负责把默认值推给已有存档。
                    SettingsSectionTitle(
                        R.string.reading_settings_title,
                        visible = sectionTitleVisible(SettingsGroup.READING, keyEntry),
                    )
                    ReadingDefaultsCard()
                    Spacer(Modifier.height(8.dp))
                }

                SettingsGroupBlock(SettingsGroup.KNOWLEDGE_CARD, showSection, groupRevealDelay, topsSink) {
                    // ── 句子卡片 ──
                    // 首页「每日一句」的记忆方式：遮挡回忆 / 新句也遮挡 / 点按翻页动画。
                    SettingsSectionTitle(
                        R.string.knowledge_card_settings_title,
                        visible = sectionTitleVisible(SettingsGroup.KNOWLEDGE_CARD, keyEntry),
                    )
                    KnowledgeCardSettingsCard()
                    Spacer(Modifier.height(8.dp))
                }

                SettingsGroupBlock(SettingsGroup.PRACTICE, showSection, groupRevealDelay, topsSink) {
                    // ── 练习 ──
                    // 提示三项原先藏在练习页的 ⋮ 菜单里，手写/返回提醒只在作答现场出现。
                    SettingsSectionTitle(
                        R.string.settings_practice_title,
                        visible = sectionTitleVisible(SettingsGroup.PRACTICE, keyEntry),
                    )
                    PracticeSettingsCard()
                    Spacer(Modifier.height(8.dp))
                }

                SettingsGroupBlock(SettingsGroup.HANDWRITING, showSection, groupRevealDelay, topsSink) {
                    // ── 手写 ──
                    // 手写识别本身的行为：符号栏与低相似度是否直接上屏。
                    SettingsSectionTitle(
                        R.string.handwriting_settings_title,
                        visible = sectionTitleVisible(SettingsGroup.HANDWRITING, keyEntry),
                    )
                    HandwritingSettingsCard()
                    Spacer(Modifier.height(8.dp))
                }

                SettingsGroupBlock(SettingsGroup.WRONG_INK, showSection, groupRevealDelay, topsSink) {
                    // ── 错题墨迹 ──
                    // 学习统计里回看答错空的手写笔迹：保留与清理。
                    SettingsSectionTitle(
                        R.string.wrong_ink_settings_title,
                        visible = sectionTitleVisible(SettingsGroup.WRONG_INK, keyEntry),
                    )
                    WrongInkSettingsCard()
                    Spacer(Modifier.height(8.dp))
                }

                SettingsGroupBlock(SettingsGroup.REVIEW, showSection, groupRevealDelay, topsSink) {
                    // ── 复习 ──
                    SettingsSectionTitle(R.string.memory_plan, visible = sectionTitleVisible(SettingsGroup.REVIEW, keyEntry))

                    GlassCard(
                        backdrop = false,
                        modifier = Modifier.fillMaxWidth(),
                        shape = SmoothRoundedCornerShape(14.dp)
                    ) {
                        val templateId by AppPrefs.reviewTemplateFlow.collectAsState()
                        val templates = listOf(ReviewTemplate.SPRINT, ReviewTemplate.STANDARD, ReviewTemplate.DEEP)
                        Column(Modifier.padding(4.dp)) {
                            templates.forEachIndexed { idx, template ->
                                val isSelected = template.id == templateId
                                OptionRow(
                                    // B2-1/S3：计划名按 id 取资源（name 字段已从算法层移除）
                                    label = when (template.id) {
                                        "sprint" -> stringResource(com.ilyskyo.blancall.R.string.plan_name_sprint)
                                        "deep" -> stringResource(com.ilyskyo.blancall.R.string.plan_name_deep)
                                        else -> stringResource(com.ilyskyo.blancall.R.string.plan_name_standard)
                                    },
                                    description = when (template.id) {
                                        "sprint" -> stringResource(com.ilyskyo.blancall.R.string.plan_aggressive)
                                        "deep" -> stringResource(com.ilyskyo.blancall.R.string.plan_relaxed)
                                        else -> stringResource(com.ilyskyo.blancall.R.string.plan_balanced)
                                    },
                                    selected = isSelected,
                                    onClick = { AppPrefs.reviewTemplateId = template.id }
                                )
                                if (idx < templates.size - 1) {
                                    OptionDivider(
                                        faded = isSelected || templates[idx + 1].id == templateId
                                    )
                                }
                            }
                            // 「每天学多久」是首页今日计划的输入，不属于提醒；
                            // 放在这里而不是提醒卡片的折叠区，关掉提醒后设置仍然可见。
                            HorizontalDivider(
                                Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                            )
                            StudyDurationSettings()
                            // 考试日期与「卡片上显示目标进度」原先只在首页今日计划面板里能改，
                            // 和上面两行同属「计划怎么摆」，放在同一张卡里
                            PlanDateSettings()
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                }

                SettingsGroupBlock(SettingsGroup.REMINDER, showSection, groupRevealDelay, topsSink) {
                    // ── 学习提醒 ──
                    SettingsSectionTitle(R.string.study_reminder, visible = sectionTitleVisible(SettingsGroup.REMINDER, keyEntry))

                    ReminderSettingsCard()

                    Spacer(Modifier.height(8.dp))
                }

                SettingsGroupBlock(SettingsGroup.HELP, showSection, groupRevealDelay, topsSink) {
                    // ── 帮助 ──
                    SettingsSectionTitle(R.string.help_section, visible = sectionTitleVisible(SettingsGroup.HELP, keyEntry))

                    GlassCard(
                        backdrop = false,
                        modifier = Modifier.fillMaxWidth(),
                        shape = SmoothRoundedCornerShape(14.dp)
                    ) {
                        Surface(
                            onClick = { navController.navigateOnce(AppRoutes.GUIDE) },
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                Modifier.padding(horizontal = 16.dp, vertical = 14.dp).fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    AppIcon(
                                        AppIconKind.School,
                                        modifier = Modifier.size(20.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text(stringResource(com.ilyskyo.blancall.R.string.guided_tour), style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface)
                                }
                                AppIcon(
                                    AppIconKind.ChevronRight,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        HorizontalDivider(
                            Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                        )
                        Surface(
                            // 一次性引导看过后就再也不会弹了，必须有出口能重来 ——
                            // 否则用户误关一次，等于永久失去「长按可以做什么」这条信息
                            onClick = { AppPrefs.resetCoachMarks() },
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                Modifier.padding(horizontal = 16.dp, vertical = 14.dp).fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    AppIcon(
                                        kind = AppIconKind.Refresh,
                                        modifier = Modifier.size(20.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            stringResource(com.ilyskyo.blancall.R.string.coach_reset),
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            stringResource(com.ilyskyo.blancall.R.string.coach_reset_desc),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                        HorizontalDivider(
                            Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                        )
                        Surface(
                            onClick = { navController.navigateOnce(AppRoutes.HELP) },
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                Modifier.padding(horizontal = 16.dp, vertical = 14.dp).fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    AppIcon(
                                        AppIconKind.Library,
                                        modifier = Modifier.size(20.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text(stringResource(com.ilyskyo.blancall.R.string.help_about), style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface)
                                }
                                AppIcon(
                                    AppIconKind.ChevronRight,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                }

                SettingsGroupBlock(SettingsGroup.CONTENT, showSection, groupRevealDelay, topsSink) {
                    // ── 内容管理 ──
                    SettingsSectionTitle(R.string.content_management, visible = sectionTitleVisible(SettingsGroup.CONTENT, keyEntry))

                    GlassCard(
                        backdrop = false,
                        modifier = Modifier.fillMaxWidth(),
                        shape = SmoothRoundedCornerShape(14.dp)
                    ) {
                        Surface(
                            onClick = { navController.navigateOnce(AppRoutes.tagManager()) },
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                Modifier.padding(horizontal = 16.dp, vertical = 14.dp).fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    AppIcon(
                                        kind = AppIconKind.Tag,
                                        modifier = Modifier.size(20.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column {
                                        Text(stringResource(com.ilyskyo.blancall.R.string.article_tags), style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurface)
                                        Text(stringResource(com.ilyskyo.blancall.R.string.article_tags_desc),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                AppIcon(
                                    AppIconKind.ChevronRight,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        HorizontalDivider(
                            Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                        )

                        // 导入大小限制：开关只影响新导入的文件，不改动已入库文章
                        val importLimitEnabled by AppPrefs.importSizeLimitEnabledFlow.collectAsState()
                        Row(
                            Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(com.ilyskyo.blancall.R.string.import_limit_toggle),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface)
                                Text(stringResource(com.ilyskyo.blancall.R.string.import_limit_desc),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(end = 16.dp))
                            }
                            GlassSwitch(
                                checked = importLimitEnabled,
                                onCheckedChange = { AppPrefs.importSizeLimitEnabled = it }
                            )
                        }

                        HorizontalDivider(
                            Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                        )

                        // 段落首行缩进开关（导入时给未缩进段落补两格；关闭后不再新增缩进）
                        val autoIndentEnabled by AppPrefs.autoIndentEnabledFlow.collectAsState()
                        Row(
                            Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(com.ilyskyo.blancall.R.string.indent_first_line), style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface)
                                Text(stringResource(com.ilyskyo.blancall.R.string.indent_first_line_desc),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(end = 16.dp))
                            }
                            GlassSwitch(
                                checked = autoIndentEnabled,
                                onCheckedChange = { AppPrefs.autoIndentEnabled = it }
                            )
                        }

                        HorizontalDivider(
                            Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                        )

                        // 内容包：用户自己的 zip（txt/md + 清单），可浏览、可一键全文导入
                        Row(
                            Modifier.padding(horizontal = 16.dp, vertical = 10.dp).fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    stringResource(com.ilyskyo.blancall.R.string.content_pack_title),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    stringResource(com.ilyskyo.blancall.R.string.content_pack_settings_desc),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(end = 16.dp)
                                )
                            }
                            GlassButton(
                                onClick = { navController.navigateOnce(AppRoutes.CONTENT_PACKS) },
                                modifier = Modifier.heightIn(min = 34.dp)
                            ) {
                                Text(
                                    stringResource(com.ilyskyo.blancall.R.string.import_action),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                }

                SettingsGroupBlock(SettingsGroup.MATERIAL_LIBRARY, showSection, groupRevealDelay, topsSink) {
                    // ── 素材库 ──
                    // 内置书库与 PDF 查看方式：PDF 预览只作用于素材库里的 PDF，不属于阅读模式。
                    SettingsSectionTitle(
                        R.string.material_library_settings_title,
                        visible = sectionTitleVisible(SettingsGroup.MATERIAL_LIBRARY, keyEntry),
                    )
                    MaterialLibrarySettingsCard()
                    Spacer(Modifier.height(8.dp))
                }

                SettingsGroupBlock(SettingsGroup.DATA, showSection, groupRevealDelay, topsSink) {
                    // ── 数据（学习数据整机备份，换机/重装可一键迁移） ──
                    SettingsSectionTitle(R.string.data_section, visible = sectionTitleVisible(SettingsGroup.DATA, keyEntry))

                    GlassCard(
                        backdrop = false,
                        modifier = Modifier.fillMaxWidth(),
                        shape = SmoothRoundedCornerShape(14.dp)
                    ) {
                        Column(Modifier.padding(4.dp)) {
                            // 体积可见性：只报数 + 超预算时给一句提示，不做任何删除动作。
                            // 没有记录文件时整行连同分隔线一起不出现 —— 显示「当前 0 B」会被读成
                            // 「有记录但很小」，而事实是「还没有记录」。
                            recordsSizeBytes?.let { size ->
                                Row(
                                    Modifier.padding(horizontal = 16.dp, vertical = 10.dp).fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(stringResource(com.ilyskyo.blancall.R.string.data_records_size_title),
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurface)
                                        Text(
                                            stringResource(com.ilyskyo.blancall.R.string.data_records_size_value,
                                                formatFileSize(size)),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(end = 16.dp)
                                        )
                                        if (size >= RECORDS_SIZE_BUDGET_BYTES) {
                                            Spacer(Modifier.height(2.dp))
                                            Text(stringResource(com.ilyskyo.blancall.R.string.data_records_size_warn),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.tertiary,
                                                modifier = Modifier.padding(end = 16.dp))
                                        }
                                    }
                                    // 归档出口（审计 2.2-15）：只在记录多到能归档时才做动作；
                                    // 数量不足时按钮仍在（教用户有这个能力），点击给一句「暂无需归档」
                                    TextButton(onClick = {
                                        backupScope.launch {
                                            val total = withContext(Dispatchers.IO) {
                                                archiveRecordRepo.awaitLoaded()
                                                archiveRecordRepo.records.value.size
                                            }
                                            archiveCandidateCount =
                                                (total - RecordRepository.ARCHIVE_KEEP_RECENT).coerceAtLeast(0)
                                            if (archiveCandidateCount <= 0) {
                                                Toast.makeText(
                                                    backupContext,
                                                    backupResources.getString(com.ilyskyo.blancall.R.string.data_archive_none),
                                                    Toast.LENGTH_LONG
                                                ).show()
                                            } else {
                                                archiveDialogVisible = true
                                            }
                                        }
                                    }) {
                                        Text(stringResource(com.ilyskyo.blancall.R.string.data_archive_action))
                                    }
                                }

                                HorizontalDivider(
                                    Modifier.padding(horizontal = 16.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                                )
                            }

                            Row(
                                Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(stringResource(com.ilyskyo.blancall.R.string.export_backup), style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface)
                                    Text(stringResource(com.ilyskyo.blancall.R.string.export_backup_desc),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(end = 16.dp))
                                }
                                TextButton(onClick = {
                                    // 先选类别，再选文件：见页面顶部的 BackupPickerSheet
                                    backupStatsLoading = true
                                    backupPickerVisible = true
                                }) { Text(stringResource(com.ilyskyo.blancall.R.string.export_action)) }
                            }

                            HorizontalDivider(
                                Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                            )

                            Row(
                                Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(stringResource(com.ilyskyo.blancall.R.string.import_backup), style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface)
                                    Text(stringResource(com.ilyskyo.blancall.R.string.import_backup_desc),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(end = 16.dp))
                                }
                                TextButton(onClick = {
                                    // 放开 MIME 过滤：部分文件管理器返回的备份类型不固定，
                                    // 内容合法性由导入时的备份清单校验兜底
                                    backupImportLauncher.launch(arrayOf("*/*"))
                                }) { Text(stringResource(com.ilyskyo.blancall.R.string.import_action)) }
                            }

                            HorizontalDivider(
                                Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                            )

                            // 数据互换：人类可读 JSON 导出 + CSV 回灌
                            Row(
                                Modifier.padding(horizontal = 16.dp, vertical = 10.dp).fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        stringResource(com.ilyskyo.blancall.R.string.interchange_title),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        stringResource(com.ilyskyo.blancall.R.string.interchange_settings_desc),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(end = 16.dp)
                                    )
                                }
                                GlassButton(
                                    onClick = { navController.navigateOnce(AppRoutes.DATA_INTERCHANGE) },
                                    modifier = Modifier.heightIn(min = 34.dp)
                                ) {
                                    Text(
                                        stringResource(com.ilyskyo.blancall.R.string.open),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                }

                SettingsGroupBlock(SettingsGroup.ABOUT, showSection, groupRevealDelay, topsSink) {
                    // ── 关于 ──
                    SettingsSectionTitle(R.string.about_section, visible = sectionTitleVisible(SettingsGroup.ABOUT, keyEntry))

                    GlassCard(
                        backdrop = false,
                        modifier = Modifier.fillMaxWidth(),
                        shape = SmoothRoundedCornerShape(14.dp)
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            Text("Blancall", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface)
                            Spacer(Modifier.height(2.dp))
                            Text("Fill the blank, recall the knowledge.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.height(6.dp))
                            Text(stringResource(com.ilyskyo.blancall.R.string.app_tagline),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(6.dp))
                            Text(stringResource(com.ilyskyo.blancall.R.string.app_features_line),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f))
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                }

                SettingsGroupBlock(SettingsGroup.DONATION, showSection, groupRevealDelay, topsSink) {
                    // ── 赞赏区 ──
                    // 整块可被「隐藏该区域」收起。隐藏态是**会话级**的（SettingsSessionState，
                    // 只在内存里，不落盘）：本次使用不再出现，软件重新启动后自动恢复。
                    if (!SettingsSessionState.donationHidden) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            // 二级页里标题栏已经写着「支持 Blancall」，这一行只留右侧动作按钮；
                            // 单子项时 SpaceBetween 会把按钮推到左边，所以按是否显示标题切排列
                            horizontalArrangement =
                                if (sectionTitleVisible(SettingsGroup.DONATION, keyEntry)) Arrangement.SpaceBetween
                                else Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (sectionTitleVisible(SettingsGroup.DONATION, keyEntry)) {
                                Text(stringResource(com.ilyskyo.blancall.R.string.donation_heading), style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary)
                            }
                            // 圆圈按钮：右边缘与下方卡片的右边框对齐，提示这一行可以点
                            Box {
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .border(
                                            1.dp,
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                                            CircleShape
                                        )
                                        .pressClick(tier = PressTier.Icon) { showDonationMenu = true },
                                    contentAlignment = Alignment.Center
                                ) {
                                    AppIcon(
                                        kind = AppIconKind.MoreVert,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp),
                                        contentDescription = stringResource(com.ilyskyo.blancall.R.string.more)
                                    )
                                }
                                GlassDropdownMenu(
                                    expanded = showDonationMenu,
                                    onDismissRequest = { showDonationMenu = false }
                                ) {
                                    GlassMenuItem(
                                        onClick = {
                                            showDonationMenu = false
                                            SettingsSessionState.donationHidden = true
                                            // 入口页里还有「帮助」「关于」两段，藏掉赞赏不会留下空白页，
                                            // 所以不退出二级页（旧版只有一个赞赏分区时才需要退）
                                        },
                                        label = {
                                            Column {
                                                Text(stringResource(com.ilyskyo.blancall.R.string.donation_hide),
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurface)
                                                Spacer(Modifier.height(2.dp))
                                                Text(stringResource(com.ilyskyo.blancall.R.string.donation_hide_hint),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                    )
                                    GlassMenuItem(
                                        onClick = {
                                            showDonationMenu = false
                                            startSaveDonationQr()
                                        },
                                        label = {
                                            Text(stringResource(com.ilyskyo.blancall.R.string.donation_save_qr),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurface)
                                        }
                                    )
                                }
                            }
                        }

                        GlassCard(
                            backdrop = false,
                            modifier = Modifier.fillMaxWidth(),
                            shape = SmoothRoundedCornerShape(14.dp)
                        ) {
                            val qrSide = if (LocalIsLargeScreen) 200.dp else 168.dp
                            Column(
                                modifier = Modifier.padding(20.dp).fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(stringResource(com.ilyskyo.blancall.R.string.donation_statement),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center)
                                Spacer(Modifier.height(6.dp))
                                Text(stringResource(com.ilyskyo.blancall.R.string.donation_invite),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                                    textAlign = TextAlign.Center)
                                Spacer(Modifier.height(16.dp))
                                // 二维码必须「白底黑码」才能被相机识别：这里的 Color.White 是刚性要求，
                                // 不要换成 colorScheme.surface 或半透明白，深色模式下会掉对比度导致扫不出。
                                // clip 必须写在 background 之前，否则圆角不生效（background(shape) 只画底、不裁内容）。
                                Box(
                                    modifier = Modifier
                                        .size(qrSide)
                                        .clip(SmoothRoundedCornerShape(14.dp))
                                        .background(Color.White)
                                ) {
                                    Image(
                                        painter = painterResource(id = R.drawable.appreciation_qr_card),
                                        contentDescription = stringResource(com.ilyskyo.blancall.R.string.donation_qr),
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Fit
                                    )
                                }
                            }
                        }
                    }

                    // ── 赞赏码保存完成弹窗 ──
                    AnimatedOverlayPresence(target = donationSavedDir) { dir ->
                        BlancallAlertDialog(
                            onDismissRequest = { donationSavedDir = null },
                            title = {
                                Text(stringResource(com.ilyskyo.blancall.R.string.donation_saved_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface)
                            },
                            text = {
                                Text(stringResource(com.ilyskyo.blancall.R.string.donation_saved_body, dir),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            },
                            confirmButton = {
                                TextButton(onClick = {
                                    donationSavedDir = null
                                    launchWeChat(donationContext)
                                }) { Text(stringResource(com.ilyskyo.blancall.R.string.donation_open_wechat)) }
                            },
                            dismissButton = {
                                TextButton(onClick = { donationSavedDir = null }) {
                                    Text(stringResource(com.ilyskyo.blancall.R.string.done))
                                }
                            }
                        )
                    }
                }

                // 版本号与隐私政策都要用 context（隐私那一段要读 assets/PRIVACY.md），
                // 两段分属两个渲染门、不再共享作用域，所以在门的上一层取一次
                val context = LocalContext.current

                if (showSection(SettingsGroup.ABOUT)) {
                    // ── 版本号 ──
                    val versionName = remember {
                        runCatching {
                            @Suppress("DEPRECATION")
                            context.packageManager.getPackageInfo(context.packageName, 0).versionName
                        }.getOrNull() ?: ""
                    }
                    Spacer(Modifier.height(24.dp))
                    Text(
                        "Blancall v$versionName",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center
                    )
                }

                if (showSection(SettingsGroup.ABOUT)) {
                    // ── 隐私政策入口（可随时再次查看）──
                    var showLegalDialog by remember { mutableStateOf(false) }
                    var privacyText by remember { mutableStateOf("") }
                    LaunchedEffect(Unit) {
                        privacyText = withContext(Dispatchers.IO) {
                            runCatching {
                                context.assets.open("PRIVACY.md").bufferedReader().use { it.readText() }
                            }.getOrDefault("")
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text(
                            stringResource(com.ilyskyo.blancall.R.string.privacy_policy),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .pressClick {
                                    showLegalDialog = true
                                }
                                .padding(top = 6.dp, bottom = 8.dp)
                        )
                    }

                    if (showLegalDialog) {
                        BlancallAlertDialog(
                            onDismissRequest = { showLegalDialog = false },
                            shape = SmoothRoundedCornerShape(28.dp),
                            containerColor = MaterialTheme.colorScheme.surface,
                            title = {
                                Column(Modifier.padding(top = 4.dp)) {
                                    Text(stringResource(com.ilyskyo.blancall.R.string.privacy_policy),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface)
                                    Spacer(Modifier.height(2.dp))
                                    Text(stringResource(com.ilyskyo.blancall.R.string.privacy_dialog_subtitle),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            },
                            text = {
                                Column {
                                    Spacer(Modifier.height(8.dp))
                                    // 圆角卡片容器内滚动查看（assets/PRIVACY.md）
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(SmoothRoundedCornerShape(16.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                                            .heightIn(max = 420.dp)
                                            .verticalScroll(rememberScrollState())
                                            .padding(horizontal = 14.dp, vertical = 10.dp)
                                    ) {
                                        MarkdownText(text = privacyText)
                                    }
                                }
                            },
                            confirmButton = {
                                TextButton(onClick = { showLegalDialog = false }) {
                                    Text(stringResource(com.ilyskyo.blancall.R.string.close), color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        )
                    }
                }
            }
        }
    }
    // ── 切换回执（浮层，不参与布局高度）──
    // 只回答「刚才那一下是我干的」：一句「已切换到 xx 布局」。
    // 不遮内容、不抢焦点：贴底浮着，3.2s 自己走。
    //
    // 文案要留住一帧：visible 变 false 的那一帧 receipt 已经置空，
    // 直接读会闪成空串（与 AnimatedOverlayPresence 同一个理由）。
    var receiptShown by remember { mutableStateOf<SettingsSwapReceipt?>(null) }
    if (receipt != null) receiptShown = receipt
    val receiptVisible = receipt != null && !swapLocked
    val receiptText = stringResource(
        if (receiptShown?.compact == true) com.ilyskyo.blancall.R.string.settings_layout_switched_full
        else com.ilyskyo.blancall.R.string.settings_layout_switched_compact
    )
    AnimatedVisibility(
        visible = receiptVisible,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            // 回执要让人读得清：设置页滚动视口故意直达屏幕底，但瞬态回执不能被系统导航键压住
            .navigationBarsPadding()
            .padding(horizontal = 4.dp, vertical = 12.dp),
        enter = fadeIn(MotionFade.alpha(MotionFade.enter)) +
            slideInVertically(Motion.itemSlide()) { it / 2 },
        exit = fadeOut(MotionFade.alpha(MotionFade.exit)) +
            slideOutVertically(Motion.itemSlide()) { it / 2 },
        label = "settingsReceipt",
    ) {
        // 深色下不能用 inverseSurface（浅米白浮条压在纯黑上太亮）：换成抬一档的深面 + 细描边。
        val receiptDark = isBlancallDark()
        val receiptShape = SmoothRoundedCornerShape(14.dp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(receiptShape)
                .background(
                    if (receiptDark) MaterialTheme.colorScheme.surfaceContainerHigh
                    else MaterialTheme.colorScheme.inverseSurface
                )
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (receiptDark) 0.5f else 0f),
                    receiptShape
                )
                .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            Text(
                text = receiptText,
                style = MaterialTheme.typography.bodySmall,
                color = if (receiptDark) MaterialTheme.colorScheme.onSurface
                        else MaterialTheme.colorScheme.inverseOnSurface,
                maxLines = 2,
                modifier = Modifier
                    .fillMaxWidth()
                    // 读屏用户切完也听得到「刚才做了什么」，不必靠摸回执条
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }

    }

    // ── 首页副标题编辑弹窗 ──
    AnimatedOverlayPresence(visible = showSubtitleDialog) {
        var editText by remember(homeSubtitle) { mutableStateOf(homeSubtitle) }
        BlancallAlertDialog(
            onDismissRequest = { showSubtitleDialog = false },
            title = { Text(stringResource(com.ilyskyo.blancall.R.string.edit_home_subtitle)) },
            text = {
                Column {
                    OutlinedTextField(
                        colors = appOutlinedTextFieldColors(),
                        value = editText,
                        // 默认副标题 38 字 > 旧 30 字限制，编辑会被拦截；取消限制
                        onValueChange = { editText = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text(stringResource(com.ilyskyo.blancall.R.string.custom_subtitle)) },
                        shape = SmoothRoundedCornerShape(12.dp)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        // 直接保存（允许清空：清空即移除副标题）
                        AppPrefs.subtitle = editText
                        showSubtitleDialog = false
                    },
                    shape = SmoothRoundedCornerShape(14.dp)
                ) { Text(stringResource(com.ilyskyo.blancall.R.string.save)) }
            },
            dismissButton = {
                TextButton(onClick = { showSubtitleDialog = false }) { Text(stringResource(com.ilyskyo.blancall.R.string.cancel)) }
            }
        )
    }

    // ── 归档确认弹窗：确认后才导出并裁剪 ──
    AnimatedOverlayPresence(visible = archiveDialogVisible) {
        BlancallAlertDialog(
            onDismissRequest = { archiveDialogVisible = false },
            title = { Text(stringResource(com.ilyskyo.blancall.R.string.data_archive_confirm_title)) },
            text = {
                Text(
                    stringResource(
                        com.ilyskyo.blancall.R.string.data_archive_confirm_body,
                        archiveCandidateCount, RecordRepository.ARCHIVE_KEEP_RECENT
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        archiveDialogVisible = false
                        backupScope.launch {
                            val olds = withContext(Dispatchers.IO) {
                                archiveRecordRepo.oldestRecords(archiveCandidateCount)
                            }
                            if (olds.isEmpty()) return@launch
                            pendingArchive = olds
                            val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.getDefault()).format(Date())
                            recordsArchiveLauncher.launch("blancall_records_archive_$stamp.json")
                        }
                    },
                    shape = SmoothRoundedCornerShape(14.dp)
                ) { Text(stringResource(com.ilyskyo.blancall.R.string.data_archive_action)) }
            },
            dismissButton = {
                TextButton(onClick = { archiveDialogVisible = false }) {
                    Text(stringResource(com.ilyskyo.blancall.R.string.cancel))
                }
            }
        )
    }

    // ── 导入备份确认弹窗：确认后才覆盖当前学习数据 ──
    AnimatedOverlayPresence(target = pendingImportUri) { importUri ->
        BlancallAlertDialog(
            onDismissRequest = { pendingImportUri = null },
            title = { Text(stringResource(com.ilyskyo.blancall.R.string.import_backup_title)) },
            text = {
                Text(stringResource(com.ilyskyo.blancall.R.string.import_backup_warning))
            },
            confirmButton = {
                Button(
                    onClick = importClick@{
                        if (BackupImportGate.running) return@importClick
                        pendingImportUri = null
                        BackupImportGate.running = true
                        // 导入是破坏性整库替换 + 全量重载：不能被「离开设置页/旋转屏幕」取消，
                        // 否则文件已换、内存未重载，下一次任意保存会把恢复的数据覆盖回旧库。
                        // NonCancellable 让这次 job 不受 rememberCoroutineScope 生命周期影响。
                        val importJob = backupScope.launch(NonCancellable) {
                            val result = withContext(Dispatchers.IO) {
                                runCatching {
                                    val temp = File(backupContext.cacheDir, "backup_import.zip")
                                    try {
                                        backupContext.contentResolver.openInputStream(importUri)?.use { input ->
                                            temp.outputStream().use { output ->
                                                val buffer = ByteArray(8192)
                                                var total = 0L
                                                while (true) {
                                                    val read = input.read(buffer)
                                                    if (read < 0) break
                                                    total += read
                                                    if (total > BackupManager.MAX_TOTAL_BYTES) {
                                                        throw BackupManager.BackupError.TooLarge(null)
                                                    }
                                                    output.write(buffer, 0, read)
                                                }
                                            }
                                        } ?: throw BackupManager.BackupError.CannotRead()
                                        BackupManager.restoreZip(temp, backupContext.filesDir)
                                    } finally {
                                        temp.delete()
                                    }
                                }
                            }
                            result.onSuccess {
                                recordsVersion++   // 文件被整体替换 → 让体积那一行重算
                                // 全量重载各 Store 的内存镜像（B1-3）：漏一个就会在下次写盘时
                                // 用旧内存覆盖刚恢复的数据 —— 清单完整性由 LearningDataReloaderTest 钉死
                                val reloadFailures = withContext(Dispatchers.IO) {
                                    LearningDataReloader.reloadAll(backupContext)
                                }
                                val doneText = when {
                                    it.removed > 0 -> backupResources.getString(
                                        R.string.backup_restore_done_cleaned, it.restored, it.removed
                                    )
                                    // 部分类目备份：说清楚是「几类」而不是「整库」
                                    it.groups > 0 -> backupResources.getQuantityString(
                                        R.plurals.backup_restore_groups,
                                        it.restored,
                                        it.restored,
                                        it.groups,
                                    )
                                    else -> backupResources.getString(R.string.backup_restore_done, it.restored)
                                }
                                backupRestartMessage = doneText +
                                    backupResources.getString(R.string.backup_restore_applied_hint) +
                                    if (reloadFailures > 0) {
                                        // 个别 Store 重载失败：数据已在盘上、重启后必然生效 —— 如实说明
                                        backupResources.getString(
                                            R.string.backup_restore_reload_failed, reloadFailures
                                        )
                                    } else ""
                            }.onFailure {
                                Toast.makeText(
                                    backupContext,
                                    backupResources.getString(
                                        R.string.backup_import_failed,
                                        backupErrorMessage(backupContext, it)
                                    ),
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                        // 成功、失败、重载抛异常 —— 任何一条路径结束都要开闸，
                        // 否则用户被永久锁在「正在恢复」里。invokeOnCompletion 覆盖全部路径。
                        importJob.invokeOnCompletion { BackupImportGate.running = false }
                    },
                    shape = SmoothRoundedCornerShape(14.dp)
                ) { Text(stringResource(com.ilyskyo.blancall.R.string.import_action)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingImportUri = null }) { Text(stringResource(com.ilyskyo.blancall.R.string.cancel)) }
            }
        )
    }

    // ── 导入进行中：不可关闭的进度框 ──
    // 闸门只是兜底；真正要消灭的是「点了没反应」的错觉 —— 整库替换 + 全量重载
    // 期间必须让用户看见正在发生什么，否则他会重开导入流程再点一次。
    AnimatedOverlayPresence(target = if (BackupImportGate.running) Unit else null) {
        BlancallAlertDialog(
            onDismissRequest = { /* 不可取消：NonCancellable 协程已经在写盘 */ },
            title = { Text(stringResource(com.ilyskyo.blancall.R.string.backup_importing_title)) },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(stringResource(com.ilyskyo.blancall.R.string.backup_importing_body))
                }
            },
            properties = DialogProperties(
                dismissOnBackPress = false,
                dismissOnClickOutside = false
            )
        )
    }

    // ── 导入成功提示：各 Store 已全量重载（B1-3），无需重启 ──
    AnimatedOverlayPresence(target = backupRestartMessage) { message ->
        BlancallAlertDialog(
            onDismissRequest = { backupRestartMessage = null },
            title = { Text(stringResource(com.ilyskyo.blancall.R.string.import_success)) },
            text = { Text(message) },
            confirmButton = {
                Button(
                    onClick = { backupRestartMessage = null },
                    shape = SmoothRoundedCornerShape(14.dp)
                ) { Text(stringResource(com.ilyskyo.blancall.R.string.done)) }
            }
        )
    }
}

