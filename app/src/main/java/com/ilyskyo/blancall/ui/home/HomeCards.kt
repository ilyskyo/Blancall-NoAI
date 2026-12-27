// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.ui.home


import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import com.ilyskyo.blancall.ui.theme.SmoothRoundedCornerShape
import com.ilyskyo.blancall.ui.theme.isBlancallDark
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.animation.core.Animatable
import com.ilyskyo.blancall.ui.common.PressTier
import com.ilyskyo.blancall.ui.common.pressFeedback
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.acos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.tan
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ilyskyo.blancall.data.model.Article
import com.ilyskyo.blancall.data.repository.CustomClozeStore
import com.ilyskyo.blancall.data.repository.HomeLayoutStore
import com.ilyskyo.blancall.data.repository.MaskConfigStore
import com.ilyskyo.blancall.ui.common.AppIcon
import com.ilyskyo.blancall.ui.common.AppIconKind
import com.ilyskyo.blancall.ui.common.GLASS_ALPHA_DARK
import com.ilyskyo.blancall.ui.common.GLASS_ALPHA_LIGHT
import com.ilyskyo.blancall.ui.common.GlassButton
import com.ilyskyo.blancall.ui.common.GlassCard
import com.ilyskyo.blancall.ui.common.DonationInviteRow
import com.ilyskyo.blancall.ui.common.GlassModalBottomSheet
import com.ilyskyo.blancall.ui.common.pressClick

/**
 * 首页搜索栏：磨砂玻璃质感，点击进入搜索页；右侧为设置入口。
 * 常驻显示，不随下拉折叠。
 */
@Composable
internal fun HomeSearchBar(
    onSearch: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = isBlancallDark()
    val bgAlpha = if (isDark) GLASS_ALPHA_DARK else GLASS_ALPHA_LIGHT
    val container = MaterialTheme.colorScheme.surface.copy(alpha = bgAlpha)
    val shape = SmoothRoundedCornerShape(14.dp)

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 搜索框占位：点击进入独立搜索页
        Box(
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .clip(shape)
                .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), shape)
                .background(container)
                .pressClick { onSearch() },
            contentAlignment = Alignment.CenterStart
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppIcon(
                    kind = AppIconKind.SearchHint,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.width(4.dp))
                // 提示字：紧贴搜索符号（点击整框进入搜索页）
                Text(
                    text = stringResource(com.ilyskyo.blancall.R.string.search),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        // 设置按钮：正方形 48dp（与搜索框同高，且满足图标按钮 48dp 触控口径）。
        // 首页不再有「添加」键——添加卡片由画布「＋」卡片承接。
        // 同上：semantics {} 里不能调 stringResource，先取好
        val settingsLabel = stringResource(com.ilyskyo.blancall.R.string.settings)
        GlassButton(
            onClick = { onSettings() },
            modifier = Modifier
                .size(48.dp)
                .semantics { contentDescription = settingsLabel },
            contentPadding = PaddingValues(0.dp)
        ) {
            SettingsGearIcon(color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}


/**
 * 自绘设置齿轮图标（22dp、圆角直齿轮）：
 * - 8 齿，齿顶/齿根直边，每个转角用二次贝塞尔倒圆——保留原有圆角齿轮的形，
 *   和文件夹 / 导入导出 / 对话气泡同一套圆角几何语言；
 * - 整枚字形缩到 18.4/24（齿顶 8.4 / 齿根 6.4 / 中心孔 3.1，描边 1.6），
 *   与左邻搜索图标（约 17.5/24）体量相当，不再压过搜索栏；
 * - 颜色走 onSurfaceVariant，与搜索图标、底栏未选中图标同一档灰度。
 */
@Composable
internal fun SettingsGearIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(22.dp)) {
        val sc = size.minDimension / 24f          // 24 单位设计网格 → dp
        val c = center
        val teeth = 8
        val period = 360f / teeth
        val tipRadius = 8.4f * sc
        val rootRadius = 6.4f * sc
        val tipHalf = 8.5f                        // 齿顶平段半角
        val rootHalf = 13.5f                      // 齿根平段半角
        val fillet = 0.75f * sc                    // 转角倒圆半径

        // 1) 齿轮控制点：每个齿 4 个角（齿顶左右、齿根左右），按顺时针排成闭环
        val verts = ArrayList<Offset>(teeth * 4)
        for (k in 0 until teeth) {
            val base = k * period
            listOf(
                (base - tipHalf) to tipRadius,
                (base + tipHalf) to tipRadius,
                (base + rootHalf) to rootRadius,
                (base + period - rootHalf) to rootRadius
            ).forEach { (deg, r) ->
                val rad = Math.toRadians((deg - 90f).toDouble())
                verts.add(
                    Offset(
                        c.x + (r * cos(rad)).toFloat(),
                        c.y + (r * sin(rad)).toFloat()
                    )
                )
            }
        }

        // 2) 每个转角沿两条邻边各收 d = r / tan(内角/2)，再用顶点作控制点倒圆
        val path = Path()
        val n = verts.size
        for (i in 0 until n) {
            val prev = verts[(i - 1 + n) % n]
            val v = verts[i]
            val next = verts[(i + 1) % n]
            val toPrev = prev - v
            val toNext = next - v
            val lp = hypot(toPrev.x, toPrev.y)
            val ln = hypot(toNext.x, toNext.y)
            if (lp < 1e-4f || ln < 1e-4f) continue
            val ux1 = toPrev.x / lp
            val uy1 = toPrev.y / lp
            val ux2 = toNext.x / ln
            val uy2 = toNext.y / ln
            val angle = acos((ux1 * ux2 + uy1 * uy2).coerceIn(-1f, 1f))
            val tanHalf = tan(angle / 2f)
            val d = if (tanHalf > 1e-3f) {
                min(fillet / tanHalf, min(lp, ln) * 0.45f)
            } else {
                min(lp, ln) * 0.45f
            }
            val ax = v.x + ux1 * d
            val ay = v.y + uy1 * d
            val bx = v.x + ux2 * d
            val by = v.y + uy2 * d
            if (i == 0) path.moveTo(ax, ay) else path.lineTo(ax, ay)
            path.quadraticTo(v.x, v.y, bx, by)
        }
        path.close()
        val stroke = Stroke(
            width = 1.6f * sc,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
        drawPath(path, color = color, style = stroke)
        drawCircle(color = color, radius = 3.1f * sc, center = c, style = stroke)
    }
}

/**
 * 首页全局统计聚合结果（供 remember 解构使用）。
 */
internal data class HomeStats(
    val totalPractices: Int,
    val totalCorrect: Int,
    val totalBlanks: Int,
    val overallRate: Float
)

// ── 首页卡片系统辅助 ──

/**
 * 「添加卡片」底部面板：沿用阅读设置面板（ReadingSettingsSheet）的原生底部弹出样式。
 *
 * - [sheetState] 由 [HomeScreen] 外提，程序化收起 / 再次展开的动画行为与阅读设置一致；
 * - 面板高度不超过屏幕 55%，条目多时在面板内部滚动；
 * - 命名 / 类型说明 + 右侧「添加」动作，排版对齐阅读设置面板的行风格。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeAddCardSheet(
    sheetState: SheetState,
    systemAddable: List<Triple<HomeLayoutStore.CardType, String, String>>,
    customAddable: List<HomeLayoutStore.Card>,
    onDismiss: () -> Unit,
    onAddSystem: (HomeLayoutStore.CardType) -> Unit,
    onAddCustom: (HomeLayoutStore.Card) -> Unit,
) {
    // 面板内容区最大高度：不超过屏幕大半，超出部分内部滚动
    val maxPanelHeight = with(LocalDensity.current) {
        LocalWindowInfo.current.containerSize.height.toDp()
    } * 0.55f
    GlassModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        // 抓手用 GlassModalBottomSheet 的全局默认短横线，不再各面板自绘。
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 24.dp, bottom = 36.dp)
        ) {
            Text(
                stringResource(com.ilyskyo.blancall.R.string.add_card),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(14.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxPanelHeight)
                    .verticalScroll(rememberScrollState())
            ) {
                systemAddable.forEach { (type, label, desc) ->
                    HomeAddCardRow(label = label, desc = desc) { onAddSystem(type) }
                }
                if (customAddable.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        stringResource(com.ilyskyo.blancall.R.string.custom_config_group),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    customAddable.forEach { c ->
                        HomeAddCardRow(
                            label = c.title.ifBlank {
                                stringResource(com.ilyskyo.blancall.R.string.custom_config_group)
                            },
                            desc = if (c.type == HomeLayoutStore.CardType.CUSTOM_CLOZE) {
                                stringResource(com.ilyskyo.blancall.R.string.custom_cloze)
                            } else {
                                stringResource(com.ilyskyo.blancall.R.string.custom_mask)
                            }
                        ) { onAddCustom(c) }
                    }
                }
            }
        }
    }
}

/**
 * 「选择文章」面板：把某一篇文章单独添加为首页卡片。
 * 与「添加卡片」同一套原生底部弹出样式（拖拽手柄 + 标题 + 内部滚动列表）；
 * 已添加过的文章显示「已添加」且不可再点。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeArticlePickerSheet(
    sheetState: SheetState,
    articles: List<Article>,
    isAdded: (Article) -> Boolean,
    onDismiss: () -> Unit,
    onPick: (Article) -> Unit,
) {
    val maxPanelHeight = with(LocalDensity.current) {
        LocalWindowInfo.current.containerSize.height.toDp()
    } * 0.55f
    GlassModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        // 抓手用 GlassModalBottomSheet 的全局默认短横线，不再各面板自绘。
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 24.dp, bottom = 36.dp)
        ) {
            Text(
                stringResource(com.ilyskyo.blancall.R.string.select_article_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(com.ilyskyo.blancall.R.string.select_article_desc),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(14.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxPanelHeight)
                    .verticalScroll(rememberScrollState())
            ) {
                if (articles.isEmpty()) {
                    Text(
                        stringResource(com.ilyskyo.blancall.R.string.no_articles_import_first),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    articles.forEach { a ->
                        val added = isAdded(a)
                        HomeArticlePickRow(
                            title = a.title,
                            subtitle = buildString {
                                if (a.author.isNotBlank()) append(a.author.trim()).append(" · ")
                                append(
                                    pluralStringResource(
                                        com.ilyskyo.blancall.R.plurals.char_count, a.content.length, a.content.length
                                    )
                                )
                            },
                            added = added,
                        ) { if (!added) onPick(a) }
                    }
                }
            }
        }
    }
}

/** 「选择文章」面板里的一行：标题 + 副信息 + 右侧「添加 / 已添加」 */
@Composable
private fun HomeArticlePickRow(
    title: String,
    subtitle: String,
    added: Boolean,
    onClick: () -> Unit,
) {
    val rowSrc = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // 整行宽的条目**只压暗、不缩放**（PressTier.Plain）：一整行缩 3% 会同时离开
            // 左右两侧边距，读起来像布局错位。涟漪关掉，焦点/悬停由 pressFeedback 补回。
            .pressFeedback(rowSrc, PressTier.Plain)
            .clip(SmoothRoundedCornerShape(12.dp))
            .clickable(
                interactionSource = rowSrc,
                indication = null,
                enabled = !added,
                onClick = onClick
            )
            .padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            if (added) stringResource(com.ilyskyo.blancall.R.string.added_action)
            else stringResource(com.ilyskyo.blancall.R.string.add_action),
            style = MaterialTheme.typography.labelMedium,
            color = if (added) {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
            } else {
                MaterialTheme.colorScheme.primary
            },
            maxLines = 1
        )
    }
}

/** 「添加卡片」面板里的一行可选项：名称 + 类型说明 + 右侧「添加」动作 */
@Composable
private fun HomeAddCardRow(label: String, desc: String, onClick: () -> Unit) {
    val rowSrc = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // 与上方「加入学习」行同一档：整行宽只压暗，不缩放；涟漪换成 pressFeedback。
            .pressFeedback(rowSrc, PressTier.Plain)
            .clip(SmoothRoundedCornerShape(12.dp))
            .clickable(interactionSource = rowSrc, indication = null, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                desc,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            stringResource(com.ilyskyo.blancall.R.string.add_action),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1
        )
    }
}

/** 「管理最近文章」面板里的一行：标题 + 副信息 + 右侧「移除」（仅首页隐藏，不删文章） */
@Composable
internal fun ManageArticleRow(title: String, subtitle: String, onRemove: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(10.dp))
        TextButton(onClick = onRemove) {
            Text(
                stringResource(com.ilyskyo.blancall.R.string.remove_action),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}

/**
 * 反查挖空配置所属文章（编辑入口）。
 * 卡片自带 articleId 时按双键精确命中（不跨文章、不串篇）；旧卡（无 articleId）退化为全库扫描兼容。
 * 读盘语义（含主文件损坏回读 .bak）统一收敛到 [CustomClozeStore]，与卡片反查/添加面板保持一致。
 */
internal fun findClozeConfigArticle(filesDir: java.io.File, articleId: Long, configId: Long): Long? =
    runCatching { CustomClozeStore.getInstance(filesDir).findArticleIdByConfigId(configId, articleId) }.getOrNull()

/** 反查遮挡配置所属文章（与 [findClozeConfigArticle] 同语义） */
internal fun findMaskConfigArticle(filesDir: java.io.File, articleId: Long, configId: Long): Long? =
    runCatching { MaskConfigStore.getInstance(filesDir).findArticleIdByConfigId(configId, articleId) }.getOrNull()

/**
 * 收集「尚未加入画布」的自定义挖空 / 遮挡卡片（供添加卡片弹窗使用）。
 *
 * 卡片 id 与 articleId 均带上所属文章：不同文章的同 configId 配置可同时添加且互不串篇；
 * [validArticleIds] 过滤掉已删除文章的孤儿配置。旧格式卡片 id（无 articleId）仍视为已加入，避免重复添加。
 */
internal fun collectAddableCustomCards(
    filesDir: java.io.File,
    taken: Set<String>,
    validArticleIds: Set<Long>
): List<HomeLayoutStore.Card> {
    val out = mutableListOf<HomeLayoutStore.Card>()
    // 自定义挖空
    runCatching {
        CustomClozeStore.getInstance(filesDir).listAll().forEach { (aid, cfg) ->
            if (aid !in validArticleIds) return@forEach
            val id = HomeLayoutStore.clozeCardId(aid, cfg.id)
            if (id in taken || "cloze:${cfg.id}" in taken) return@forEach
            out += HomeLayoutStore.Card(
                id = id,
                type = HomeLayoutStore.CardType.CUSTOM_CLOZE,
                refId = cfg.id,
                articleId = aid,
                colSpan = 1,
                rowSpan = 1,
                title = cfg.name
            )
        }
    }
    // 自定义遮挡
    runCatching {
        MaskConfigStore.getInstance(filesDir).listAll().forEach { (aid, cfg) ->
            if (aid !in validArticleIds) return@forEach
            val id = HomeLayoutStore.maskCardId(aid, cfg.id)
            if (id in taken || "mask:${cfg.id}" in taken) return@forEach
            out += HomeLayoutStore.Card(
                id = id,
                type = HomeLayoutStore.CardType.CUSTOM_MASK,
                refId = cfg.id,
                articleId = aid,
                colSpan = 1,
                rowSpan = 1,
                title = cfg.name
            )
        }
    }
    return out
}

// ── 首页悬浮层（底部导航栏之上）──

/** 悬浮元素的安全底距 = 导航栏高(64dp) + 栏底距(14dp) + 间距(12dp)，再叠加 navigationBarsPadding() */
internal val FLOATING_BOTTOM_PADDING = 90.dp

/** 底栏收起后「完成」按钮的贴底底距；与 [FLOATING_BOTTOM_PADDING] 之差即按钮的避让行程 */
internal val DONE_BUTTON_DOCKED_BOTTOM = 16.dp

/** 学习数据弹窗自动收起延时（点详情 / 关闭可提前） */
internal const val STATS_POPUP_AUTO_DISMISS_MS = 6000L

/** 下拉揭示区最大行程：滚到顶再继续下拉这么多即到顶（跟手 + 阻尼渐重）。 */
internal val HOME_PULL_MAX = 140.dp

/**
 * 下拉揭示的「到位」判定点：拉满行程的这一成才给一次 Threshold 触感。
 * 太早响等于没意义（还没拉开就报到位），太晚（=1f）在窄屏上几乎碰不到。
 */
internal const val HOME_PULL_HAPTIC_FRACTION = 0.55f

/**
 * 下拉位移「跟手积累」是否允许：**仅限用户拖拽（手指按住）**。
 *
 * 松手后的惯性帧（fling）不得再扩大位移——惯性帧会把品牌区继续往外拽、并抢占
 * （取消）松手回弹动画（Animatable 互斥锁），惯性结束又无收尾回调 ⇒ 品牌区停在
 * 露出态不再自动收回（真机 bug）。回归测试见 HomePullTest。
 */
internal fun shouldAccumulateHomePull(source: NestedScrollSource): Boolean =
    source == NestedScrollSource.Drag

/**
 * 松手时是否把这次下拉当成「刷新」：与到位触感同一条线（[HOME_PULL_HAPTIC_FRACTION]）。
 * 手先感到「到位」，松手才刷新；没到线的下拉只露出品牌区再回弹，不触发刷新。
 */
internal fun shouldTriggerHomeRefresh(offsetFraction: Float): Boolean =
    offsetFraction >= HOME_PULL_HAPTIC_FRACTION

/**
 * 「学习数据」悬浮弹窗：仅当用户**刚做完一次练习**且首页没有学习数据卡片时弹出。
 * 固定悬浮于底部导航栏之上（见 [FLOATING_BOTTOM_PADDING]），不随内容滚动。
 */
@Composable
internal fun StatsPopupCard(
    practices: Int,
    rate: Float,
    blanks: Int,
    onViewDetails: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    GlassCard(
        modifier = modifier,
        shape = SmoothRoundedCornerShape(22.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        onClick = onViewDetails,
    ) {
        Column(
            modifier = Modifier.padding(start = 18.dp, end = 12.dp, top = 10.dp, bottom = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(8.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(com.ilyskyo.blancall.R.string.study_data),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.weight(1f))
                val dismissSrc = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        // 小圆钮用 Icon 档（收得最多才看得见），涟漪关掉
                        .pressFeedback(dismissSrc, PressTier.Icon)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        .clickable(
                            interactionSource = dismissSrc,
                            indication = null,
                            onClick = onDismiss
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    AppIcon(
                        kind = AppIconKind.Close,
                        modifier = Modifier.size(15.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        contentDescription = stringResource(com.ilyskyo.blancall.R.string.close)
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth().padding(end = 6.dp)) {
                StatMetric(
                    "$practices",
                    stringResource(com.ilyskyo.blancall.R.string.stat_total_practices),
                    MaterialTheme.colorScheme.primary,
                    Modifier.weight(1f)
                )
                StatMetric(
                    "${(rate * 100).toInt()}%",
                    stringResource(com.ilyskyo.blancall.R.string.stat_accuracy),
                    MaterialTheme.colorScheme.primary,
                    Modifier.weight(1f)
                )
                StatMetric(
                    "$blanks",
                    stringResource(com.ilyskyo.blancall.R.string.total_blanks),
                    MaterialTheme.colorScheme.primary,
                    Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = onViewDetails,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 6.dp)
                    .height(44.dp),
                shape = SmoothRoundedCornerShape(14.dp)
            ) {
                Text(stringResource(com.ilyskyo.blancall.R.string.view_details), style = MaterialTheme.typography.labelLarge)
            }
            // 练习后弹层的赞赏入口（形态与门控见 ui/common/DonationInvite.kt）。
            // 本卡外层 GlassCard 带整卡 onClick（点卡进详情），这个入口自己带 clickable，
            // 命中测试优先内层 —— 点它是开赞赏弹层，不会误进详情。
            // 已知代价：本弹层 6 秒自动收起，这一行能停留的时间很短；闸门一周才放行一次，
            // 所以三处位置里它命中率最低，属于「顺便」而不是主力。
            DonationInviteRow(slot = "home_popup", modifier = Modifier.padding(end = 6.dp))
        }
    }
}

/** 弹窗内的单个数值指标：大号数字 + 小字说明 */
@Composable
private fun StatMetric(value: String, label: String, accent: Color, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            value,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            color = accent,
            maxLines = 1,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            maxLines = 1,
        )
    }
}
