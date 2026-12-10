// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.ui.settings


import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.border
import com.ilyskyo.blancall.ui.theme.SmoothRoundedCornerShape
import com.ilyskyo.blancall.ui.theme.isBlancallDark
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.ilyskyo.blancall.ui.common.AdaptiveChipRow
import com.ilyskyo.blancall.ui.common.AppIcon

import com.ilyskyo.blancall.ui.common.AnimatedOverlayPresence
import com.ilyskyo.blancall.ui.common.AppIconKind
import com.ilyskyo.blancall.ui.common.BlancallAlertDialog
import com.ilyskyo.blancall.ui.common.HapticTier
import com.ilyskyo.blancall.ui.common.rememberHaptic
import com.ilyskyo.blancall.ui.common.GlassButton
import com.ilyskyo.blancall.ui.common.GlassCard
import com.ilyskyo.blancall.ui.common.GlassSwitch
import com.ilyskyo.blancall.ui.common.Motion
import com.ilyskyo.blancall.ui.common.MotionFade
import com.ilyskyo.blancall.ui.common.SymbolKey
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.launch
import com.ilyskyo.blancall.MainActivity
import com.ilyskyo.blancall.R

import com.ilyskyo.blancall.data.backup.BackupManager
import com.ilyskyo.blancall.notification.NotificationHelper
import com.ilyskyo.blancall.notification.ReminderNotifications
import com.ilyskyo.blancall.notification.ReminderPlan
import com.ilyskyo.blancall.notification.ReminderSchedule
import com.ilyskyo.blancall.notification.ReminderWorker
import com.ilyskyo.blancall.ui.common.PressTier
import com.ilyskyo.blancall.ui.common.pressClick
import com.ilyskyo.blancall.ui.theme.AppPrefs
import com.ilyskyo.blancall.ui.theme.ReminderFrequency
import com.ilyskyo.blancall.ui.theme.ReminderPrefs
import com.ilyskyo.blancall.ui.theme.AppearanceSnapshot
import com.ilyskyo.blancall.ui.theme.AppearanceStore
import com.ilyskyo.blancall.ui.common.GlassModalBottomSheet
import com.ilyskyo.blancall.ui.tag.TagColorPicker
import androidx.compose.ui.graphics.toArgb
import kotlin.math.abs
import kotlin.math.roundToInt
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.util.Date
import java.util.Locale

/**
 * 练习记录体积预算：超过就在设置页给一句「建议导出备份」。
 *
 * 为什么是 20 MB：`records.json` 是全量常驻内存的 JSONL，审计估 1 万条约 15–25 MB，
 * 到那个量级时冷启动解析已经开始可感。这里只在用户看得见的地方点出来 ——
 * **不做静默淘汰**：删掉的是用户自己练出来的履历，只能由用户自己决定。
 */
internal const val RECORDS_SIZE_BUDGET_BYTES = 20L * 1024 * 1024

/**
 * 文件大小的人类可读写法（B/KB/MB/GB，一位小数）。
 * 用 [Locale.US] 固定小数点，避免在逗号做小数分隔符的语言里出现「1,5 MB」这种和别处不一致的写法。
 */
internal fun formatFileSize(bytes: Long): String = when {
    bytes >= 1L shl 30 -> String.format(Locale.US, "%.1f GB", bytes.toDouble() / (1L shl 30))
    bytes >= 1L shl 20 -> String.format(Locale.US, "%.1f MB", bytes.toDouble() / (1L shl 20))
    bytes >= 1L shl 10 -> String.format(Locale.US, "%.1f KB", bytes.toDouble() / (1L shl 10))
    else -> "$bytes B"
}

/**
 * 备份错误 → 本地化展示文案。
 *
 * Toast 在协程里弹（`backupScope.launch`），取不到 @Composable 上下文，所以用
 * `Context.getString` 而不是 `stringResource`；数据层只给错误类型
 * （[BackupManager.BackupError]），文案归属这条线不断（键 `backup_err_*`）。
 */
internal fun backupErrorMessage(context: Context, e: Throwable): String = when (e) {
    is BackupManager.BackupError.NotABackup -> context.getString(R.string.backup_err_not_backup)
    is BackupManager.BackupError.CorruptManifest -> context.getString(R.string.backup_err_corrupt)
    is BackupManager.BackupError.UnsupportedVersion -> context.getString(R.string.backup_err_version)
    is BackupManager.BackupError.Incomplete -> context.getString(R.string.backup_err_incomplete, e.entryName)
    is BackupManager.BackupError.TooLarge -> context.getString(R.string.backup_err_too_large)
    is BackupManager.BackupError.UnsafeEntry -> context.getString(R.string.backup_err_unsafe, e.entryName)
    is BackupManager.BackupError.EmptyData -> context.getString(R.string.backup_err_empty)
    is BackupManager.BackupError.NothingToExport -> context.getString(R.string.backup_err_nothing)
    is BackupManager.BackupError.CannotWrite -> context.getString(R.string.backup_err_cannot_write)
    is BackupManager.BackupError.CannotRead -> context.getString(R.string.backup_err_cannot_read)
    else -> context.getString(R.string.backup_err_unknown)
}

/**
 * 自定义主题色面板：色环取色（复用标签取色器，颜色数学全在 ColorOps 里）。
 *
 * 取色即生效 —— 拖动色环时整页颜色会跟着「溶」过去（BlancallTheme 的 140ms 过渡），
 * 不需要「应用」按钮，所以底部只有一个「完成」用来收起面板。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CustomAccentSheet(
    appearance: AppearanceSnapshot,
    onDismiss: () -> Unit,
) {
    // 拖动期间只改内存，离开组合这一下才落盘 —— 滑掉面板、点完成、返回键都走这里
    DisposableEffect(Unit) { onDispose { AppearanceStore.flush() } }
    GlassModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            Text(stringResource(com.ilyskyo.blancall.R.string.theme_color_custom),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(12.dp))
            // 色环拖动同样是每帧回调 → 只改内存，面板关闭时统一落盘
            TagColorPicker(
                color = if (appearance.useCustomAccent) appearance.customArgb
                else appearance.accentPreset().primaryLight.toArgb(),
                previewName = "Aa",
                onColorChange = { c ->
                    AppearanceStore.preview {
                        it.copy(customArgb = c or (0xFF shl 24), useCustomAccent = true)
                    }
                }
            )
            Spacer(Modifier.height(16.dp))
            GlassButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(com.ilyskyo.blancall.R.string.done),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

/**
 * 符号栏预设池：自定义面板里可勾选的候选字符。
 *
 * 三族混排（中文标点 / 英文标点 / 理科常用），因为用户实际会同时需要它们：
 * 语文默写要「，。？」、英语听写要 `' -`、理科填空要「↑↓⇌Δ°」。这里只是**候选**，
 * 真正上栏的是勾中的那些 —— 条数不设上限：面板下方那行是横滑的（见 HandwritingPanel）。
 *
 * 刻意不放空格：符号栏是「一键一个字符」，空格会让人误以为能在面板里分词。
 */
private val SYMBOL_PRESETS: List<Char> = listOf(
    // 中文标点
    '，', '。', '、', '？', '！', '：', '；', '…', '《', '》', '（', '）', '·', '—',
    // 英文标点（半角：英文空本就该用半角）
    ',', '.', '?', '!', ';', ':', '\'', '-', '/', '(',
    // 理科常用（化学方程式 / 数学关系）
    '↑', '↓', '⇌', 'Δ', '°', '×', '÷', '√', '±', '≈', '≤', '≥',
)

/**
 * 从一段输入里取出**第一个**可用作符号的字符（判据见 `AppPrefs.isSymbolChar`）。
 *
 * 取第一个而不是要求「整段必须合法」：手机输入法一次会上屏一串（联想词、粘贴整句），
 * 严格要求长度为 1 的话用户点候选词就什么也进不去，看着像输入框坏了。
 * 遇到汉字、字母就跳过，遇到第一个符号即停；一个符号都没有则返回 null（框保持空）。
 */
internal fun sanitizeSymbolInput(raw: String): Char? = raw.firstOrNull { AppPrefs.isSymbolChar(it) }

/**
 * 把「勾中的预设」与「自输的补充字符」合成一条符号串。
 *
 * 顺序规则：先按 [presets] 的固定顺序列出勾中项，再接自输字符。
 * 为什么不用点击顺序：勾选顺序没有语义，而固定顺序保证「加了又删、删了又加」之后
 * 符号栏不会悄悄换位 —— 位置稳定才谈得上肌肉记忆。
 *
 * 去重与空白过滤统一由 `AppPrefs.normalizeSymbols` 在写回时执行，这里只负责
 * 自输字符不与预设重复。
 */
internal fun composeSymbols(presets: List<Char>, selected: Set<Char>, custom: String): String {
    val out = StringBuilder()
    for (ch in presets) if (ch in selected) out.append(ch)
    for (ch in custom) {
        if (ch.isWhitespace() || ch.isHighSurrogate() || ch.isLowSurrogate()) continue
        if (out.indexOf(ch.toString()) >= 0) continue
        out.append(ch)
    }
    return out.toString()
}

/**
 * 符号栏内容编辑面板（设置 → 手写 → 符号栏内容）。
 *
 * 中文 / 英文各一套 —— 中文空的符号（，。？！）和英文空的符号（, . ? !）本就不是一回事，
 * 用一套会必然错一半。顶部两个 chip 切换当前编辑哪一套。
 *
 * 改动**立即写入** AppPrefs，没有「保存」：与自定义主题色同一套心智 —— 改完点完成收起，
 * 不想要就恢复默认。手写板在练习页、不在这张面板后面，所以即时生效不会让人看不到结果。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun HandwritingSymbolSheet(onDismiss: () -> Unit) {
    val cjk by AppPrefs.handwritingSymbolsCjkFlow.collectAsState()
    val latin by AppPrefs.handwritingSymbolsLatinFlow.collectAsState()
    var editLatin by remember { mutableStateOf(false) }

    val raw = if (editLatin) latin else cjk
    val chosen = raw.toSet()
    // 自输补充 = 当前集合里不在预设池的那些字符
    val custom = raw.filter { it !in SYMBOL_PRESETS }
    val write: (String) -> Unit = { v ->
        if (editLatin) AppPrefs.handwritingSymbolsLatin = v
        else AppPrefs.handwritingSymbolsCjk = v
    }
    // 输入框里那**一个**待添加的字符（还没上栏）。切到另一套就清空：
    // 给中文打的「，」不该跟着跳到英文那套里。
    var pending by remember(editLatin) { mutableStateOf("") }
    val pendingChar = sanitizeSymbolInput(pending)
    // 已在栏上就不给点：点了也是原地不动，不如让按钮明说"没得加"
    val canAdd = pendingChar != null && pendingChar !in chosen
    val addPending: () -> Unit = {
        val ch = sanitizeSymbolInput(pending)
        if (ch != null && ch !in chosen) {
            write(composeSymbols(SYMBOL_PRESETS, chosen, custom + ch))
        }
        pending = ""
    }

    GlassModalBottomSheet(onDismissRequest = onDismiss) {
        // ⚠️ 不要再套 Modifier.verticalScroll：GlassModalBottomSheet 的 contentScrollable
        // 默认 true，已经给内容加了滚动。再叠一层，内层会拿到无限高约束 →
        // 运行期直接崩「Vertically scrollable component was measured with an infinity
        // maximum height constraints」（真机复现：一点「符号栏内容」应用就退出）。
        Column(
            Modifier
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(
                stringResource(com.ilyskyo.blancall.R.string.handwriting_symbols_sheet_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(12.dp))

            // ── 编辑哪一套 ──
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    stringResource(com.ilyskyo.blancall.R.string.handwriting_symbols_cjk) to false,
                    stringResource(com.ilyskyo.blancall.R.string.handwriting_symbols_latin) to true,
                ).forEach { (label, isLatin) ->
                    val active = editLatin == isLatin
                    AssistChip(
                        onClick = { editLatin = isLatin },
                        label = { Text(label, style = MaterialTheme.typography.labelLarge) },
                        shape = SmoothRoundedCornerShape(8.dp),
                        // 选中态加 1dp 主色描边：浅色主题下 primaryContainer（淡紫）与
                        // surfaceVariant（浅灰）亮度太接近，只靠填色分不出「现在在编哪一套」。
                        // 与底栏选中胶囊同一套语言（填色 + 描边）。
                        border = if (active) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = if (active) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant,
                            labelColor = if (active) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                }
            }
            Spacer(Modifier.height(14.dp))

            // ── 预设勾选 ──
            // 一枚键一个固定方寸（42dp 超椭圆），不再用 AssistChip ——
            // chip 的宽由字符撑开、高由 M3 定死，一排里 `…` 和 `≤` 会一大一小。
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SYMBOL_PRESETS.forEach { ch ->
                    val on = ch in chosen
                    SymbolKey(
                        char = ch,
                        onClick = {
                            val next = if (on) raw.filter { it != ch } else raw + ch
                            write(next.toString())
                        },
                        selected = on,
                        selectable = true,
                        size = 42.dp,
                        corner = 13.dp,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))

            // ── 自输补充 ──
            // 标签左、用量右：右上角永远是「这一栏一共几个」，不是「补充了几个」。
            // 没有上限可报了（旧版是「12 / 12」），因此这里只说总数。
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(com.ilyskyo.blancall.R.string.handwriting_symbols_add),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    stringResource(
                        com.ilyskyo.blancall.R.string.handwriting_symbols_total,
                        raw.length
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(6.dp))

            // 输入框 + 添加：一次只收一个符号。
            // 旧版把输入框当成「整条补充串」在用 —— 粘一段汉字进去也能存，
            // 存完符号栏里躺着一排汉字。现在输入框只装一个待添加的字符，
            // 由「添加」按钮确认后才上栏（用户原话：输入完没有添加按钮，没法确认）。
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicTextField(
                    value = pending,
                    // 过滤发生在输入的第一时间：汉字/字母/整段文字进不来，框里只会出现一个符号
                    onValueChange = { input ->
                        pending = sanitizeSymbolInput(input)?.toString().orEmpty()
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { addPending() }),
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.weight(1f)
                ) { inner ->
                    // 自绘容器：M3 OutlinedTextField 的 14dp 圆角与整页不一致，
                    // 且它自带 56dp 最小高度，会让面板底部多出一段空白。
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .clip(SmoothRoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (pending.isEmpty()) {
                            Text(
                                stringResource(com.ilyskyo.blancall.R.string.handwriting_symbols_add_hint),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                            )
                        }
                        inner()
                    }
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier
                        .height(46.dp)
                        // 宽度随文字走但不小于 72dp：中文「添加」两个字够用，
                        // 俄文「Добавить」也不至于被裁成「Добав」
                        .widthIn(min = 72.dp)
                        .clip(SmoothRoundedCornerShape(12.dp))
                        .background(
                            if (canAdd) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceVariant
                        )
                        .pressClick(tier = PressTier.Container, enabled = canAdd, onClick = addPending)
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        stringResource(com.ilyskyo.blancall.R.string.handwriting_symbols_add_action),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (canAdd) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    )
                }
            }

            // 已添加的自输字符：同款格子，点一下即移除 ——
            // 「加了没法撤」是上一版的另一个缺口（只能恢复默认，把预设也一起清了）。
            if (custom.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    stringResource(com.ilyskyo.blancall.R.string.handwriting_symbols_added),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    custom.forEach { ch ->
                        SymbolKey(
                            char = ch,
                            onClick = { write(raw.filter { it != ch }.toString()) },
                            selected = true,
                            selectable = true,
                            size = 42.dp,
                            corner = 13.dp,
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            // 限制写在这里而不是弹窗报错：用户读到它的时机正好是"准备打汉字"的那一刻
            Text(
                stringResource(com.ilyskyo.blancall.R.string.handwriting_symbols_only_cjk_latin),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
            )
            Spacer(Modifier.height(16.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = {
                        write(
                            if (editLatin) AppPrefs.DEFAULT_SYMBOLS_LATIN
                            else AppPrefs.DEFAULT_SYMBOLS_CJK
                        )
                    }
                ) {
                    Text(stringResource(com.ilyskyo.blancall.R.string.handwriting_symbols_reset))
                }
                Spacer(Modifier.weight(1f))
                GlassButton(onClick = onDismiss) {
                    Text(
                        stringResource(com.ilyskyo.blancall.R.string.done),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

/**
 * 触感强度的四个可选项：`value` 存进偏好（与 ui.common.HapticLevel 的字符串一一对应），
 * `label` 上屏。顺序就是屏幕上从左到右 —— 「关」放最后，避免手滑点掉全部反馈。
 */
// 顶层数据表不是组合上下文，所以存 @StringRes，由渲染处解出来（与底栏 tab 同一做法）
internal val hapticLevelChoices = listOf(
    "light" to com.ilyskyo.blancall.R.string.haptic_weak,
    "standard" to com.ilyskyo.blancall.R.string.haptic_standard,
    "strong" to com.ilyskyo.blancall.R.string.haptic_strong,
    "off" to com.ilyskyo.blancall.R.string.haptic_off,
)

/**
 * 正文分区标题该不该出现。
 *
 * 判据只有一条：**组名与入口名是不是同一个词**。相同就没必要在页内再写一遍
 * （标题栏已经写着「外观」），不同就必须写 —— 合并入口里
 * 「内容与数据」下面的「内容管理 / 数据 / 扩展」三段全靠这几个小标题分家。
 * 展开态（entry == null）一律显示，与原布局逐字一致。
 */
@Composable
internal fun sectionTitleVisible(group: SettingsGroup, entry: SettingsEntry?): Boolean =
    sectionTitleVisible(settingsGroupTitle(group), entry)

@Composable
internal fun sectionTitleVisible(groupTitle: String, entry: SettingsEntry?): Boolean =
    entry == null || groupTitle != settingsEntryTitle(entry)

/**
 * 设置分区标题。
 *
 * 只在「1 级」写标题：完整布局与紧凑布局的顶层，标题把分区串成目录；进了 2 级页之后，
 * 标题栏已经写着同一个分区名，正文里再写一遍等于同一句话说两次。
 * 判定由调用点传 [visible]，组件本身不猜 —— 这条规则将来要改也只改一处，不会散在各分区里。
 */
@Composable
internal fun SettingsSectionTitle(titleRes: Int, visible: Boolean) {
    SettingsSectionTitle(stringResource(titleRes), visible)
}

@Composable
internal fun SettingsSectionTitle(text: String, visible: Boolean) {
    if (!visible) return
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary
    )
}

/**
 * 单选项行。
 *
 * 选中态不是「整行铺底的矩形」，而是一块**内缩的圆角高亮**：
 * 距卡片左右各 8dp（卡片自身的 4dp 内边距 + 本行的 4dp）、
 * 上下各 6dp（卡片 4dp + 本行 2dp），圆角 10dp。
 * 旧实现直接吃 [Surface] 默认的 RectangleShape，直角块一路顶到卡片描边，
 * 又比分隔线（左右各内缩 16dp）宽出一截，看着像一块贴错位置的色块。
 *
 * 三个容易踩的点：
 * - 行内水平 padding 由 16dp 收到 12dp，正好抵消行级的 4dp 缩进 ——
 *   文字左缘仍与卡片里其它行（界面语言、开关行都是 20dp）严格对齐。
 * - 右侧勾图钉**常驻 20dp 占位**，只用透明度/缩放表达选中：否则勾出现时
 *   会把 weight(1f) 的文字区挤窄，description 的换行点一变、行高就跳。
 * - 未选中底色用 Transparent 而非 surface：GlassCard 的底本来就与 surface 同色，
 *   铺一层不透明色只会在圆角处多出一圈色差。
 * - 文字不随选中换色：内缩色块 + 勾已经说清「这一项是选中的」，
 *   再把标题染成主色会让整行读起来像强调/链接，也会和右侧「当前值用主色」的摘要行撞语义。
 */
@Composable
internal fun OptionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    description: String? = null
) {
    // 深色底更吃颜色，选中块的浓度要比浅色高一档才看得出边界
    val highlight = MaterialTheme.colorScheme.primary.copy(
        alpha = if (isBlancallDark()) 0.18f else 0.10f
    )
    // 选中块与勾图共用同一条淡入时长：两者是同一个动作（「这一项现在是选中的」），
    // 色块硬切、勾渐显会让它们读起来像两个事件。
    val rowColor by animateColorAsState(
        targetValue = if (selected) highlight else Color.Transparent,
        animationSpec = MotionFade.color(MotionFade.enter),
        label = "optionHighlight"
    )
    val checkPresence by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = MotionFade.alpha(MotionFade.enter),
        label = "optionCheck"
    )
    Surface(
        onClick = onClick,
        color = rowColor,
        shape = SmoothRoundedCornerShape(10.dp),
        modifier = Modifier
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .fillMaxWidth()
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 12.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface)
                if (description != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(description,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.width(12.dp))
            Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
                AppIcon(
                    kind = AppIconKind.Check,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .size(20.dp)
                        .alpha(checkPresence)
                        .scale(0.82f + 0.18f * checkPresence)
                )
            }
        }
    }
}

/**
 * 选项之间的细分隔线。[faded] 为真时淡出但保留 1dp 占位（不参与布局变化）。
 *
 * 选中块自己有完整的圆角边界，线压在上头会显得脏；同时它比线宽 8dp，
 * 两者并存时右端会露出「线在块里断掉」的错觉。所以选中项上下相邻的线一律淡出。
 */
@Composable
internal fun OptionDivider(faded: Boolean) {
    val lineAlpha by animateFloatAsState(
        targetValue = if (faded) 0f else 0.3f,
        animationSpec = MotionFade.alpha(MotionFade.enter),
        label = "optionDivider"
    )
    HorizontalDivider(
        Modifier.padding(horizontal = 16.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = lineAlpha)
    )
}

// ========== 学习时长 / 学习提醒设置 ==========

/**
 * 每日学习时长（分钟）。
 *
 * 它只喂首页「今日计划」，与通知里的「今天还差几次」（dailyPracticeGoal）是两个目标。
 * 放在复习计划卡片里、且不随提醒开关消失：关掉提醒的人仍然有每日计划要设置。
 */
@Composable
internal fun StudyDurationSettings() {
    val goalMinutes by ReminderPrefs.goalMinutesFlow.collectAsState()
    var showCustomMinutesDialog by remember { mutableStateOf(false) }
    var customMinutesInput by remember { mutableStateOf("") }

    Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text(stringResource(com.ilyskyo.blancall.R.string.daily_goal), style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(6.dp))
        // 当前值可能恰是放不下的那个预设：保它可见，否则整行会像“没选中”
        val durationPresets = listOf(5, 10, 20)
        AdaptiveChipRow(
            modifier = Modifier.fillMaxWidth(),
            spacing = 8.dp,
            alwaysTrailing = 1,
            keepIndices = if (goalMinutes in durationPresets) {
                setOf(durationPresets.indexOf(goalMinutes))
            } else {
                emptySet()
            },
        ) {
            durationPresets.forEach { mins ->
                FilterChip(
                    selected = goalMinutes == mins,
                    onClick = { ReminderPrefs.goalMinutes = mins },
                    label = { AdaptiveChipLabel(stringResource(com.ilyskyo.blancall.R.string.minutes_unit, mins)) },
                    shape = SmoothRoundedCornerShape(8.dp)
                )
            }
            FilterChip(
                selected = goalMinutes !in listOf(5, 10, 20),
                onClick = {
                    customMinutesInput = if (goalMinutes in listOf(5, 10, 20)) "" else goalMinutes.toString()
                    showCustomMinutesDialog = true
                },
                label = {
                    AdaptiveChipLabel(
                        if (goalMinutes in listOf(5, 10, 20)) stringResource(com.ilyskyo.blancall.R.string.custom)
                        else stringResource(com.ilyskyo.blancall.R.string.minutes_unit, goalMinutes)
                    )
                },
                shape = SmoothRoundedCornerShape(8.dp)
            )
        }
    }

    AnimatedOverlayPresence(visible = showCustomMinutesDialog) {
        BlancallAlertDialog(
            onDismissRequest = { showCustomMinutesDialog = false },
            title = { Text(stringResource(com.ilyskyo.blancall.R.string.custom_daily_goal_title)) },
            text = {
                OutlinedTextField(
                    value = customMinutesInput,
                    onValueChange = { input ->
                        customMinutesInput = input.filter { it.isDigit() }.take(4)
                    },
                    label = { Text(stringResource(com.ilyskyo.blancall.R.string.minutes_field_label)) },
                    suffix = { Text(stringResource(com.ilyskyo.blancall.R.string.minutes_word)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
            },
            confirmButton = {
                TextButton(
                    enabled = customMinutesInput.toIntOrNull() != null,
                    onClick = {
                        customMinutesInput.toIntOrNull()?.let { ReminderPrefs.goalMinutes = it.coerceIn(1, 1440) }
                        showCustomMinutesDialog = false
                    }
                ) { Text(stringResource(com.ilyskyo.blancall.R.string.ok)) }
            },
            dismissButton = {
                TextButton(onClick = { showCustomMinutesDialog = false }) {
                    Text(stringResource(com.ilyskyo.blancall.R.string.cancel))
                }
            }
        )
    }
}

private fun openReminderNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    runCatching { context.startActivity(intent) }
}

/** 权限 / 渠道被系统关掉时的提示行：文案 + 一个直接去系统设置的出口。 */
@Composable
private fun ReminderStatusRow(text: String, action: String, onAction: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f))
            .padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onErrorContainer
        )
        TextButton(onClick = onAction) {
            Text(action, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun QuietHourRow(labelRes: Int, minutes: Int, onClick: () -> Unit) {
    val context = LocalContext.current
    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            Modifier
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(stringResource(labelRes), style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface)
            Text(
                NotificationHelper.formatTimeOfDay(context, minutes),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReminderSettingsCard() {
    val context = LocalContext.current
    val locale = context.resources.configuration.locales[0]
    val enabled by ReminderPrefs.enabledFlow.collectAsState()
    val hour by ReminderPrefs.hourFlow.collectAsState()
    val minute by ReminderPrefs.minuteFlow.collectAsState()
    val frequency by ReminderPrefs.frequencyFlow.collectAsState()
    val reminderDays by ReminderPrefs.reminderDaysFlow.collectAsState()
    val quietEnabled by ReminderPrefs.quietHoursEnabledFlow.collectAsState()
    val quietStart by ReminderPrefs.quietStartMinutesFlow.collectAsState()
    val quietEnd by ReminderPrefs.quietEndMinutesFlow.collectAsState()
    val dailyGoal by ReminderPrefs.dailyPracticeGoalFlow.collectAsState()

    var showTimePicker by remember { mutableStateOf(false) }
    var showQuietStartPicker by remember { mutableStateOf(false) }
    var showQuietEndPicker by remember { mutableStateOf(false) }
    var showCustomGoalDialog by remember { mutableStateOf(false) }
    var customGoalInput by remember { mutableStateOf("") }

    // 系统通知可能在本页之外被改（权限弹窗 / 系统设置 / 通知渠道被关），
    // 每次回到前台重读一次，否则开关会一直显示过期的「已开启」
    var notificationStatus by remember { mutableStateOf(ReminderNotifications.status(context)) }
    val lifecycleOwner = context as? LifecycleOwner
    DisposableEffect(lifecycleOwner) {
        val owner = lifecycleOwner ?: return@DisposableEffect onDispose { }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notificationStatus = ReminderNotifications.status(context)
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }

    val nextAt = ReminderSchedule.nextAt(LocalDateTime.now(), hour, minute, reminderDays)
    val nextAtText = NotificationHelper.formatReminderTime(context, nextAt)
    val reminderInQuietHours = quietEnabled &&
        ReminderPlan.isQuietMinute(hour * 60 + minute, quietStart, quietEnd)

    fun reschedule() {
        // WorkManager 未初始化等异常不应崩设置页；下一次回前台还有补调度兜底
        runCatching { ReminderWorker.scheduleNext(context) }
    }

    GlassCard(
        backdrop = false,
        modifier = Modifier.fillMaxWidth(),
        shape = SmoothRoundedCornerShape(14.dp)
    ) {
        Column(Modifier.padding(4.dp)) {
            // ── 开关行 ──
            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(com.ilyskyo.blancall.R.string.reminder_enable), style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        when {
                            !enabled -> stringResource(com.ilyskyo.blancall.R.string.reminder_off_state)
                            !notificationStatus.notificationsEnabled ->
                                stringResource(com.ilyskyo.blancall.R.string.reminder_on_blocked)
                            notificationStatus.channelsBlocked ->
                                stringResource(com.ilyskyo.blancall.R.string.reminder_on_channel_blocked)
                            else -> stringResource(com.ilyskyo.blancall.R.string.reminder_on_at, nextAtText)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (enabled && !notificationStatus.allGood) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
                GlassSwitch(
                    checked = enabled,
                    onCheckedChange = { newEnabled ->
                        ReminderPrefs.enabled = newEnabled
                        if (newEnabled) {
                            // 先排期，再请求权限。旧实现只在「权限已授予」的分支里补排，
                            // 权限恰好被拒时队列里连 Worker 都没有 —— 界面显示「已开启 · 下次 20:00」，
                            // 当天却一声不响，用户开完就锁屏根本不会回来触发 onResume 兜底。
                            runCatching { ReminderWorker.scheduleNext(context) }
                            (context as? MainActivity)?.requestNotificationPermissionIfNeeded()
                        } else {
                            runCatching { ReminderWorker.cancel(context) }
                        }
                        notificationStatus = ReminderNotifications.status(context)
                    }
                )
            }

            // ── 展开设置（仅开启时显示）──
            AnimatedVisibility(
                visible = enabled,
                enter = fadeIn(MotionFade.alpha(MotionFade.enter)) +
                    expandVertically(Motion.contentSize()),
                exit = fadeOut(MotionFade.alpha(MotionFade.exit)) +
                    shrinkVertically(Motion.contentSize())
            ) {
                Column {
                    HorizontalDivider(
                        Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                    )

                    // 提醒时间
                    Surface(
                        onClick = { showTimePicker = true },
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            Modifier.padding(horizontal = 16.dp, vertical = 12.dp).fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(stringResource(com.ilyskyo.blancall.R.string.reminder_time), style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    NotificationHelper.formatTimeOfDay(context, hour * 60 + minute),
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("▸", style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }

                    // 提醒时间落在免打扰窗口里时，当天会被 Worker 静默跳过；
                    // 以前没有任何地方告诉用户，现在把因果关系直接写在时间下面
                    if (reminderInQuietHours) {
                        Text(
                            stringResource(com.ilyskyo.blancall.R.string.reminder_time_in_quiet_hours),
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    HorizontalDivider(
                        Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                    )

                    // 提醒频率与提醒日
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Text(stringResource(com.ilyskyo.blancall.R.string.reminder_frequency), style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface)
                        Spacer(Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ReminderFrequency.entries.forEach { freq ->
                                FilterChip(
                                    selected = frequency == freq,
                                    onClick = {
                                        ReminderPrefs.frequency = freq
                                        reschedule()
                                    },
                                    label = { Text(stringResource(freq.labelRes), style = MaterialTheme.typography.labelSmall) },
                                    shape = SmoothRoundedCornerShape(8.dp)
                                )
                            }
                        }

                        if (frequency == ReminderFrequency.CUSTOM) {
                            Spacer(Modifier.height(12.dp))
                            Text(stringResource(com.ilyskyo.blancall.R.string.reminder_days), style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface)
                            Spacer(Modifier.height(6.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                DayOfWeek.values().forEach { day ->
                                    val selected = day in reminderDays
                                    FilterChip(
                                        selected = selected,
                                        onClick = {
                                            val newDays = if (selected) reminderDays - day else reminderDays + day
                                            if (newDays.isEmpty()) {
                                                // 空集合会让提醒彻底静默；宁可拦下这次取消
                                                Toast.makeText(
                                                    context,
                                                    com.ilyskyo.blancall.R.string.reminder_keep_one_day,
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            } else {
                                                ReminderPrefs.frequency = ReminderFrequency.CUSTOM
                                                ReminderPrefs.reminderDays = newDays
                                                reschedule()
                                            }
                                        },
                                        label = {
                                            Text(
                                                ReminderSchedule.shortDayName(day, locale),
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        },
                                        shape = SmoothRoundedCornerShape(8.dp)
                                    )
                                }
                            }
                        } else if (frequency != ReminderFrequency.DAILY) {
                            // 预设档以前只写「每周 3 天」，用户看不出是哪三天
                            Spacer(Modifier.height(8.dp))
                            Text(
                                ReminderSchedule.formatDays(reminderDays, locale),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    HorizontalDivider(
                        Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                    )

                    // 每日练习次数目标：通知里的「今天还差 N 次」按它计算。
                    // 与上面的「每日学习时长」是两个目标，分开放在各自语义正确的位置。
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Text(stringResource(com.ilyskyo.blancall.R.string.custom_goal_label), style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface)
                        Text(stringResource(com.ilyskyo.blancall.R.string.reminder_daily_goal_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(1, 3, 5, 10).forEach { g ->
                                FilterChip(
                                    selected = dailyGoal == g,
                                    onClick = { ReminderPrefs.dailyPracticeGoal = g },
                                    label = {
                                        AdaptiveChipLabel(
                                            stringResource(com.ilyskyo.blancall.R.string.goal_count_chip, g)
                                        )
                                    },
                                    shape = SmoothRoundedCornerShape(8.dp)
                                )
                            }
                            FilterChip(
                                selected = dailyGoal !in listOf(1, 3, 5, 10),
                                onClick = {
                                    customGoalInput = if (dailyGoal in listOf(1, 3, 5, 10)) "" else dailyGoal.toString()
                                    showCustomGoalDialog = true
                                },
                                label = {
                                    AdaptiveChipLabel(
                                        if (dailyGoal in listOf(1, 3, 5, 10)) {
                                            stringResource(com.ilyskyo.blancall.R.string.custom)
                                        } else {
                                            stringResource(com.ilyskyo.blancall.R.string.goal_count_chip, dailyGoal)
                                        }
                                    )
                                },
                                shape = SmoothRoundedCornerShape(8.dp)
                            )
                        }
                    }

                    HorizontalDivider(
                        Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                    )

                    // 免打扰时段
                    Column(Modifier.padding(vertical = 8.dp)) {
                        Row(
                            Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(com.ilyskyo.blancall.R.string.reminder_quiet_hours),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface)
                                Text(
                                    if (quietEnabled) {
                                        "${NotificationHelper.formatTimeOfDay(context, quietStart)} – " +
                                            NotificationHelper.formatTimeOfDay(context, quietEnd)
                                    } else {
                                        stringResource(com.ilyskyo.blancall.R.string.reminder_off_state)
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            GlassSwitch(
                                checked = quietEnabled,
                                onCheckedChange = {
                                    ReminderPrefs.quietHoursEnabled = it
                                    reschedule()
                                }
                            )
                        }
                        AnimatedVisibility(
                            visible = quietEnabled,
                            enter = fadeIn(MotionFade.alpha(MotionFade.enter)) +
                                expandVertically(Motion.contentSize()),
                            exit = fadeOut(MotionFade.alpha(MotionFade.exit)) +
                                shrinkVertically(Motion.contentSize())
                        ) {
                            Column {
                                Spacer(Modifier.height(4.dp))
                                QuietHourRow(com.ilyskyo.blancall.R.string.date_range_start, quietStart) {
                                    showQuietStartPicker = true
                                }
                                QuietHourRow(com.ilyskyo.blancall.R.string.date_range_end, quietEnd) {
                                    showQuietEndPicker = true
                                }
                                if (quietStart == quietEnd) {
                                    Text(
                                        stringResource(com.ilyskyo.blancall.R.string.reminder_quiet_same),
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(
                        Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                    )

                    // 系统通知状态：权限被拒 / 渠道被关时给出明确出口，
                    // 不再让开关在「系统已拦截」的情况下继续显示「已开启」
                    if (!notificationStatus.notificationsEnabled) {
                        ReminderStatusRow(
                            text = stringResource(com.ilyskyo.blancall.R.string.reminder_notifications_off),
                            action = stringResource(com.ilyskyo.blancall.R.string.reminder_open_settings),
                            onAction = { openReminderNotificationSettings(context) }
                        )
                    } else if (notificationStatus.channelsBlocked) {
                        ReminderStatusRow(
                            text = stringResource(com.ilyskyo.blancall.R.string.reminder_channels_some_off),
                            action = stringResource(com.ilyskyo.blancall.R.string.reminder_open_settings),
                            onAction = { openReminderNotificationSettings(context) }
                        )
                    }

                    Surface(
                        onClick = { openReminderNotificationSettings(context) },
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            Modifier.padding(horizontal = 16.dp, vertical = 12.dp).fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(stringResource(com.ilyskyo.blancall.R.string.reminder_system_notification_settings),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface)
                            Text("▸", style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    HorizontalDivider(
                        Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                    )

                    Surface(
                        onClick = {
                            val posted = NotificationHelper.showTest(context, nextAtText)
                            val message = when {
                                posted -> com.ilyskyo.blancall.R.string.reminder_test_sent
                                !notificationStatus.notificationsEnabled ->
                                    com.ilyskyo.blancall.R.string.notification_permission_required
                                // 系统通知开着却发不出去，只剩「提醒渠道被关」这一种可能
                                else -> com.ilyskyo.blancall.R.string.reminder_channels_some_off
                            }
                            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                        },
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            Modifier.padding(horizontal = 16.dp, vertical = 12.dp).fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(stringResource(com.ilyskyo.blancall.R.string.reminder_test_notification),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface)
                            Text("▸", style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    Text(
                        stringResource(com.ilyskyo.blancall.R.string.reminder_schedule_note),
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 12.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    // ── 提醒时间 ──
    AnimatedOverlayPresence(visible = showTimePicker) {
        TimePickerDialog(
            title = stringResource(com.ilyskyo.blancall.R.string.set_reminder_time),
            currentHour = hour,
            currentMinute = minute,
            onConfirm = { h, m ->
                ReminderPrefs.hour = h
                ReminderPrefs.minute = m
                showTimePicker = false
                reschedule()
            },
            onDismiss = { showTimePicker = false }
        )
    }

    // ── 免打扰起止：与提醒时间共用同一套分钟级选择器 ──
    AnimatedOverlayPresence(visible = showQuietStartPicker) {
        TimePickerDialog(
            title = stringResource(com.ilyskyo.blancall.R.string.reminder_quiet_hours),
            currentHour = quietStart / 60,
            currentMinute = quietStart % 60,
            onConfirm = { h, m ->
                ReminderPrefs.quietStartMinutes = h * 60 + m
                showQuietStartPicker = false
                reschedule()
            },
            onDismiss = { showQuietStartPicker = false }
        )
    }
    AnimatedOverlayPresence(visible = showQuietEndPicker) {
        TimePickerDialog(
            title = stringResource(com.ilyskyo.blancall.R.string.reminder_quiet_hours),
            currentHour = quietEnd / 60,
            currentMinute = quietEnd % 60,
            onConfirm = { h, m ->
                ReminderPrefs.quietEndMinutes = h * 60 + m
                showQuietEndPicker = false
                reschedule()
            },
            onDismiss = { showQuietEndPicker = false }
        )
    }

    // ── 自定义每日练习次数 ──
    AnimatedOverlayPresence(visible = showCustomGoalDialog) {
        BlancallAlertDialog(
            onDismissRequest = { showCustomGoalDialog = false },
            title = { Text(stringResource(com.ilyskyo.blancall.R.string.custom_goal_title)) },
            text = {
                OutlinedTextField(
                    value = customGoalInput,
                    onValueChange = { input ->
                        customGoalInput = input.filter { it.isDigit() }.take(3)
                    },
                    label = { Text(stringResource(com.ilyskyo.blancall.R.string.custom_goal_label)) },
                    suffix = { Text(stringResource(com.ilyskyo.blancall.R.string.goal_times_unit)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
            },
            confirmButton = {
                TextButton(
                    enabled = customGoalInput.toIntOrNull() != null,
                    onClick = {
                        customGoalInput.toIntOrNull()?.let {
                            ReminderPrefs.dailyPracticeGoal = it.coerceAtLeast(1)
                        }
                        showCustomGoalDialog = false
                    }
                ) { Text(stringResource(com.ilyskyo.blancall.R.string.ok)) }
            },
            dismissButton = {
                TextButton(onClick = { showCustomGoalDialog = false }) {
                    Text(stringResource(com.ilyskyo.blancall.R.string.cancel))
                }
            }
        )
    }
}

// ========== 简易时间选择弹窗 ==========

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TimePickerDialog(
    title: String,
    currentHour: Int,
    currentMinute: Int,
    onConfirm: (hour: Int, minute: Int) -> Unit,
    onDismiss: () -> Unit
) {
    // 以 currentHour/currentMinute 为 key，避免外部时间变化时输入框仍显示旧值
    var hourText by remember(currentHour) { mutableStateOf(currentHour.toString().padStart(2, '0')) }
    var minuteText by remember(currentMinute) { mutableStateOf(currentMinute.toString().padStart(2, '0')) }

    BlancallAlertDialog(
        onDismissRequest = onDismiss,
        shape = SmoothRoundedCornerShape(20.dp),
        title = { Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                // 手动输入区域
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(com.ilyskyo.blancall.R.string.hours_unit), style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(4.dp))
                        OutlinedTextField(
                            value = hourText,
                            onValueChange = { v ->
                                if (v.length <= 2 && v.all { it.isDigit() }) {
                                    hourText = v
                                }
                            },
                            modifier = Modifier.width(80.dp),
                            singleLine = true,
                            placeholder = { Text("0-23", style = MaterialTheme.typography.bodySmall) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            textStyle = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                            shape = SmoothRoundedCornerShape(10.dp)
                        )
                    }
                    Text(" : ", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(com.ilyskyo.blancall.R.string.minutes_short), style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(4.dp))
                        OutlinedTextField(
                            value = minuteText,
                            onValueChange = { v ->
                                if (v.length <= 2 && v.all { it.isDigit() }) {
                                    minuteText = v
                                }
                            },
                            modifier = Modifier.width(80.dp),
                            singleLine = true,
                            placeholder = { Text("0-59", style = MaterialTheme.typography.bodySmall) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            textStyle = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                            shape = SmoothRoundedCornerShape(10.dp)
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                // 快速预设（FlowRow 自动换行，避免挤压叠压）
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        stringResource(com.ilyskyo.blancall.R.string.preset_8am) to Pair(8, 0),
                        stringResource(com.ilyskyo.blancall.R.string.preset_1230pm) to Pair(12, 30),
                        stringResource(com.ilyskyo.blancall.R.string.preset_6pm) to Pair(18, 0),
                        stringResource(com.ilyskyo.blancall.R.string.preset_8pm) to Pair(20, 0),
                        stringResource(com.ilyskyo.blancall.R.string.preset_9pm) to Pair(21, 0)
                    ).forEach { (label, time) ->
                        val h = hourText.toIntOrNull() ?: -1
                        val m = minuteText.toIntOrNull() ?: -1
                        val isActive = h == time.first && m == time.second
                        AssistChip(
                            onClick = {
                                hourText = time.first.toString().padStart(2, '0')
                                minuteText = time.second.toString().padStart(2, '0')
                            },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                            shape = SmoothRoundedCornerShape(8.dp),
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = if (isActive)
                                    MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceVariant
                            )
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val h = (hourText.toIntOrNull() ?: currentHour).coerceIn(0, 23)
                    val m = (minuteText.toIntOrNull() ?: currentMinute).coerceIn(0, 59)
                    onConfirm(h, m)
                },
                shape = SmoothRoundedCornerShape(10.dp)
            ) { Text(stringResource(com.ilyskyo.blancall.R.string.ok)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(com.ilyskyo.blancall.R.string.cancel)) }
        }
    )
}

/**
 * 自适应单行文字：放不下时自动缩小字号，保证永远排在同一行（不换行）。
 * 用于选项卡/FilterChip 的 label，避免不同设备/字号下文字被挤成两行。
 */
@Composable
internal fun AdaptiveChipLabel(text: String) {
    val style = MaterialTheme.typography.labelSmall
    var fontSize by remember(text) { mutableStateOf(style.fontSize) }
    Text(
        text = text,
        maxLines = 1,
        overflow = TextOverflow.Clip,
        style = style.copy(fontSize = fontSize),
        onTextLayout = { result ->
            // 溢出时逐步缩小字号（下限 8sp），直到能单行放下
            if (result.hasVisualOverflow && fontSize.value > 11f) {
                fontSize = (fontSize.value - 0.5f).sp
            }
        }
    )
}

// ========== 赞赏区：会话级隐藏状态 / 赞赏码保存 ==========

/**
 * 设置页的**会话级**界面状态（只存在于内存，不随任何偏好落盘）。
 *
 * 赞赏区「隐藏该区域」按用户要求只对本次运行生效：藏起来之后本次使用不再出现，
 * 软件重新启动就自动恢复。所以它不能写进 AppPrefs（那会变成永久隐藏），也不能用
 * `remember`（离开设置页再回来就会被重新组合出来，与「本次使用」的承诺不符）。
 * 复位时机见 `MainActivity.onCreate`：只有真正重新启动（savedInstanceState == null）
 * 才清；系统因配置变化（主题、深色模式等）重建 Activity 时不清，免得刚藏好又冒出来。
 */
internal object SettingsSessionState {
    /** 赞赏区是否在本次运行中被隐藏 */
    var donationHidden by mutableStateOf(false)
}

/** 微信包名 */
private const val WECHAT_PACKAGE = "com.tencent.mm"

/**
 * 跳转微信。相册里的赞赏码要靠微信「扫一扫 → 从相册选取」才用得上，这里只负责把微信拉起来
 * —— 不硬编码「扫一扫」页的组件名（各版本组件名并不稳定，匹配不上会直接抛 ActivityNotFound，
 * 比停在微信首页更糟）。未安装微信时给一句提示，而不是静默失败。
 */
internal fun launchWeChat(context: Context) {
    val intent = context.packageManager.getLaunchIntentForPackage(WECHAT_PACKAGE)
    if (intent == null) {
        Toast.makeText(context, R.string.donation_wechat_missing, Toast.LENGTH_SHORT).show()
        return
    }
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }.onFailure {
        Toast.makeText(context, R.string.donation_wechat_missing, Toast.LENGTH_SHORT).show()
    }
}

/**
 * 把赞赏码写进系统相册的 `Pictures/Blancall/`，成功返回给用户看的目录名，失败返回 null。
 *
 * Android 10+ 走 MediaStore：`IS_PENDING` 两段写（写完才对外可见，半张图不会进相册），无需任何权限；
 * Android 9 及以下没有 RELATIVE_PATH，只能直接写公共目录，因此需要 WRITE_EXTERNAL_STORAGE
 * （清单里已按 maxSdkVersion=28 声明，界面在调用前申请）。
 */
internal fun saveDonationQrToGallery(context: Context): String? {
    val bitmap = BitmapFactory.decodeResource(context.resources, R.drawable.appreciation_qr) ?: return null
    val fileName = "blancall_donation_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}.png"
    val shownDir = "${Environment.DIRECTORY_PICTURES}/Blancall"
    return try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, shownDir)
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
            val out = resolver.openOutputStream(uri) ?: return null
            out.use {
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) return null
            }
            // 写入完成才解除 pending，此时这张图才会出现在相册里
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } else {
            @Suppress("DEPRECATION")
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                "Blancall"
            )
            if (!dir.exists() && !dir.mkdirs()) return null
            val file = File(dir, fileName)
            FileOutputStream(file).use { out ->
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) return null
            }
            // 10 以下写公共目录不会被媒体库自动收录，得主动通知扫描
            @Suppress("DEPRECATION")
            MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), arrayOf("image/png"), null)
        }
        shownDir
    } catch (e: Exception) {
        // 日志串保持 ASCII：中文串字面量在 cjk-baseline.tsv 里是只减不增的棘轮，这条不是界面文案
        Log.w(TAG_DONATION, "donation image save to gallery failed", e)
        null
    } finally {
        bitmap.recycle()
    }
}

private const val TAG_DONATION = "DonationQr"

/**
 * 界面字号：无极滑杆 + 5% 刻度吸附。
 *
 * 拖动期间**只动本地值**（滑杆位置与百分比），松手才把字号写进 [AppearanceStore]。
 * 字号挂在整棵主题上，拖动时每帧上报会让全树按帧重组 —— 手感就是滑块发涩、跟不上手指。
 */
@Composable
internal fun FontScaleSlider(current: Float) {
    var value by remember { mutableFloatStateOf(current) }
    var dragging by remember { mutableStateOf(false) }
    val stopHaptic = rememberHaptic(HapticTier.Toggle)
    var lastStop by remember { mutableStateOf(false) }

    // 外部变化（恢复备份 / 重新进入设置页）同步到滑杆；拖动期间不抢
    LaunchedEffect(current) {
        if (!dragging && abs(current - value) > 0.0005f) value = current
    }

    Column {
        Row(
            Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(com.ilyskyo.blancall.R.string.ui_font_scale),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface)
                Text(stringResource(com.ilyskyo.blancall.R.string.ui_font_scale_desc),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 16.dp))
            }
            Text("${(value * 100).roundToInt()}%",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary)
        }
        Slider(
            value = value,
            onValueChange = { raw ->
                dragging = true
                // 拖动中保留连续值（只在刻度附近吸附），否则 1% 一档会一跳十几像素
                val dragged = AppearanceStore.dragUiFontScale(raw)
                value = dragged
                val atStop = AppearanceStore.isFontScaleStop(dragged)
                if (atStop && !lastStop) stopHaptic()
                lastStop = atStop
            },
            onValueChangeFinished = {
                dragging = false
                lastStop = false
                // 松手再规整到 1%，存下的是干净值
                val settled = AppearanceStore.snapUiFontScale(value)
                value = settled
                AppearanceStore.preview { it.copy(uiFontScale = settled) }
                AppearanceStore.flush()
            },
            valueRange = AppearanceStore.MIN_SCALE..AppearanceStore.MAX_SCALE,
            // 不设 steps：连续滑动；刻度吸附由 snapUiFontScale 完成
            modifier = Modifier.padding(horizontal = 16.dp)
        )
    }
}


/** 设置页入口统一去重：快速双击不再把同一目的页压两层。 */
internal fun androidx.navigation.NavController.navigateOnce(route: String) {
    navigate(route) { launchSingleTop = true }
}
