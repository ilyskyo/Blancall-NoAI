// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.ui.common

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 设计令牌棘轮守卫：裸圆角 / 裸 ARGB 色 / 裸字号只许减少，不许增加。
 *
 * ## 为什么需要它
 * 2026-12-14 全面美观性分析发现：超椭圆已占 323 处，但裸 `RoundedCornerShape(` 仍有 31 处；
 * 主题外硬编码 `Color(0x…)` 81 处；裸 `fontSize = n.sp` 33 处。设计语言靠 review 守不住 ——
 * 一次「先写个 20dp 回头再收」就会重新长出来。
 *
 * ## 计数口径
 * 扫 `src/main/java/com/ilyskyo/blancall/ui`，排除 `ui/theme`（令牌定义处）与 `ui/ai`
 * （Pro 独有 AI 域，两版源码树不同）：
 * - rounded：`RoundedCornerShape(` 且前缀不是 Smooth（超椭圆不算债）；
 * - hex：`Color(0x`；
 * - fontSize：`fontSize = <数字>.sp`。
 *
 * ## 基线为什么按版本分文件
 * 与 `cjk-baseline.tsv` 同一套理由：Pro 的共享文件里有 AI 段，天然多出几处；
 * 基线放工程根（`../design-token-baseline.tsv`），两版的测试文件才能逐字节一致。
 * 抽取一处就把对应数字下调，清完写 0 —— 不会自动删检查。
 */
class DesignTokenCensusTest {

    private val uiRoot = File("src/main/java/com/ilyskyo/blancall/ui")
    private val baselineFile = File("../design-token-baseline.tsv")

    private val checks = listOf(
        Check("rounded", "裸 RoundedCornerShape（改用 SmoothRoundedCornerShape / Dimens 令牌）") { text ->
            Regex("""(?<!Smooth)RoundedCornerShape\(""").findAll(text).count()
        },
        Check("hex", "硬编码 Color(0x…)（改用 colorScheme / Macaron / 主题令牌）") { text ->
            Regex("""Color\(0x""").findAll(text).count()
        },
        Check("fontSize", "裸 fontSize（改用 MaterialTheme.typography）") { text ->
            Regex("""fontSize\s*=\s*\d+(?:\.\d+)?\.sp""").findAll(text).count()
        },
    )

    @Test
    fun `基线文件必须存在且覆盖三类令牌`() {
        assertTrue(
            "找不到 ${baselineFile.absolutePath} —— 棘轮守卫没有基线就没有意义",
            baselineFile.isFile
        )
        val keys = baseline().keys
        checks.forEach {
            assertTrue("基线缺少 ${it.key} 行（TSV：key<TAB>数字）", it.key in keys)
        }
    }

    @Test
    fun `设计令牌债务只许减少不许增加`() {
        val baseline = baseline()
        val actual = countAll()
        val problems = mutableListOf<String>()
        for (check in checks) {
            val allowed = baseline.getValue(check.key)
            val found = actual.getValue(check.key)
            if (found.total > allowed) {
                problems += "${check.label}：从 $allowed 涨到 ${found.total}\n" +
                    found.perFile.entries.sortedByDescending { it.value }
                        .filter { it.value > 0 }
                        .joinToString("\n") { "  ${it.key} × ${it.value}" }
            }
        }
        assertTrue("设计令牌债务变多（棘轮只许往下）：\n" + problems.joinToString("\n\n"), problems.isEmpty())
    }

    private data class Check(val key: String, val label: String, val count: (String) -> Int)

    private data class Tally(val total: Int, val perFile: Map<String, Int>)

    private fun baseline(): Map<String, Int> =
        baselineFile.readLines()
            .mapNotNull { line ->
                val t = line.trim()
                if (t.isEmpty() || t.startsWith("#")) return@mapNotNull null
                val parts = t.split('\t')
                if (parts.size != 2) return@mapNotNull null
                parts[1].trim().toIntOrNull()?.let { parts[0].trim() to it }
            }
            .toMap()

    private fun countAll(): Map<String, Tally> {
        val files = uiRoot.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filterNot { f ->
                val rel = f.relativeTo(uiRoot).invariantSeparatorsPath
                rel.startsWith("theme/") || rel.startsWith("ai/")
            }
            .toList()
        return checks.associate { check ->
            val perFile = files.mapNotNull { f ->
                val n = check.count(f.readText())
                if (n > 0) f.relativeTo(uiRoot).invariantSeparatorsPath to n else null
            }.toMap()
            check.key to Tally(perFile.values.sum(), perFile)
        }
    }
}
