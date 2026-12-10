// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.ui.navigation

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 导航路由守卫：所有导航目标都必须走 [AppRoutes]，且必须已在 `AppNavigation.kt` 注册。
 *
 * 为什么需要它：导航是字符串协议，编译器完全不校验。漏注册有两种表现：
 * ① 点击无反应（运行时 `IllegalArgumentException: navigation destination ... not found`）；
 * ② 发布包被 R8 裁剪/入口缺失时，线上才炸 —— 历史版本真实踩过 `onboarding`/`search` 缺失。
 *
 * 本测试同时充当「棘轮」：一旦有人又写回 `navigate("...")` 裸字符串，立刻变红，
 * 把新增路由逼回 `AppRoutes` 这一处登记，避免刚做完的收敛又被稀释。
 */
class NavigationRouteGuardTest {

    private val root = File("src/main/java/com/ilyskyo/blancall")
    private val navFile = File(root, "ui/navigation/AppNavigation.kt")
    private val routesFile = File(root, "ui/navigation/AppRoutes.kt")

    @Test
    fun `所有写死的导航目标都必须在导航图里注册`() {
        assertTrue("找不到 ${navFile.absolutePath}", navFile.isFile)

        // 注册可能拆在 AppNavigation / AppSecondaryGraph 等多个文件里，统一扫描整个源码树
        val registered = buildSet {
            root.walkTopDown()
                .filter { it.isFile && it.extension == "kt" }
                .forEach { file ->
                    COMPOSABLE.findAll(file.readText()).forEach { match ->
                        val constant = match.groupValues[1]
                        val literal = match.groupValues[2]
                        val route = if (literal.isNotBlank()) {
                            literal
                        } else {
                            AppRoutes.patternValues[constant] ?: AppRoutes.staticRouteValues[constant]
                        }
                        if (route != null) add(baseOf(route))
                    }
                }
        }

        val missing = mutableListOf<String>()
        val unknown = mutableListOf<String>()
        root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .forEach { file ->
                val text = file.readText()
                NAV_CALL.findAll(text).forEach { match ->
                    val name = match.groupValues[1]
                    val base = AppRoutes.builderBaseRoutes[name]
                        ?: AppRoutes.staticRouteValues[name]?.let { baseOf(it) }
                    if (base == null) {
                        unknown += "${file.relativeTo(root).path} → AppRoutes.$name"
                    } else if (base !in registered) {
                        missing += "${file.relativeTo(root).path} → $base（AppRoutes.$name）"
                    }
                }
            }

        assertTrue(
            "以下导航目标没有在 AppNavigation.kt 注册：\n" + missing.joinToString("\n") +
                "\n如果是新页面，请补 composable(AppRoutes.XXX_PATTERN)；如果是改名，请同步 AppRoutes。",
            missing.isEmpty()
        )
        assertTrue(
            "以下 AppRoutes 成员没有被导航守卫识别（新增 builder/常量后需同步 metadata）：\n" +
                unknown.joinToString("\n"),
            unknown.isEmpty()
        )
    }

    @Test
    fun `导航调用不得再写裸字符串`() {
        assertTrue("找不到 ${routesFile.absolutePath}", routesFile.isFile)
        val offenders = mutableListOf<String>()
        root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" && it != routesFile }
            .forEach { file ->
                val text = file.readText()
                RAW_NAV_CALL.findAll(text).forEach { match ->
                    offenders += "${file.relativeTo(root).path}: ${match.value.trim().take(100)}"
                }
            }
        assertTrue(
            "导航目标必须使用 AppRoutes（不要写裸字符串）：\n" + offenders.joinToString("\n"),
            offenders.isEmpty()
        )
    }

    @Test
    fun `导航参数必须使用 Args 常量`() {
        val offenders = mutableListOf<String>()
        root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .forEach { file ->
                val text = file.readText()
                RAW_ARG_CALL.findAll(text).forEach { match ->
                    offenders += "${file.relativeTo(root).path}: ${match.value.trim().take(100)}"
                }
            }
        assertTrue(
            "导航参数名必须使用 AppRoutes.Args（模板、navArgument、读取三处共用）：\n" +
                offenders.joinToString("\n"),
            offenders.isEmpty()
        )
    }

    /**
     * 取路由的字面量基础页：`"practice/${'$'}{id}?mode=..."` → `practice`。
     * 先截断模板变量，再截断查询串，最后去掉尾部 `/`。
     */
    private fun baseOf(raw: String): String =
        raw.substringBefore('$')
            .substringBefore('?')
            .substringBefore('#')
            .substringBefore('/')
            .trimEnd('/')

    private companion object {
        /** `composable(AppRoutes.HOME)` / `composable(route = AppRoutes.READER_PATTERN)` / 字面量。 */
        // 允许 composable( 与首个参数之间夹注释（reader 注册处就有一段说明）
        val COMPOSABLE = Regex(
            "composable\\((?:\\s|//[^\\n]*\\n)*?(?:route\\s*=\\s*)?" +
                "(?:AppRoutes\\.([A-Za-z_][A-Za-z0-9_]*)|\\\"([^\\\"]*)\\\")"
        )

        /** 任何直接传给导航函数的裸字符串首参（跨行也算）。 */
        val RAW_NAV_CALL = Regex(
            "(?:navigate(?:ToTab|Once|Reveal)?|popUpTo)\\(\\s*\\\"[^\\\"]*\\\"",
            RegexOption.DOT_MATCHES_ALL
        )

        /** `navArgument("articleId")` / `arguments?.getLong("articleId")` 这类裸参数名。 */
        val RAW_ARG_CALL = Regex(
            "(?:navArgument|\\.arguments\\?\\.get(?:Long|Int|Boolean|String))\\(\\s*\\\"[^\\\"]*\\\"",
            RegexOption.DOT_MATCHES_ALL
        )

        /** `navigate(AppRoutes.xxx(...))` / `navigateToTab(AppRoutes.HOME)`。 */
        val NAV_CALL = Regex(
            "navigate(?:ToTab|Once|Reveal)?\\(\\s*AppRoutes\\.([A-Za-z_][A-Za-z0-9_]*)"
        )
    }
}
