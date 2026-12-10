// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * AppRoutes 的「可执行文档」一致性守卫。
 *
 * AppRoutes 里除了常量与 builder，还有三张手写映射（静态路由表、模板表、模板参数表）。
 * 新增/改名时最容易只改一处：代码能编译、导航也能跑，但守卫测试拿不到新路由的元数据，
 * 或者 `navArgument` 与模板参数悄悄错位。这里直接解析源码里的 `const val`，
 * 把「源码事实」与「映射表」逐项对账。
 */
class AppRoutesMetadataTest {

    private val routesFile = File("src/main/java/com/ilyskyo/blancall/ui/navigation/AppRoutes.kt")

    @Test
    fun `常量值与元数据表逐字节一致`() {
        assertTrue("找不到 ${routesFile.absolutePath}", routesFile.isFile)
        val consts = parseStringConstants(routesFile.readText())

        AppRoutes.patternValues.forEach { (name, value) ->
            assertEquals("AppRoutes.$name 的源码常量与 patternValues 不一致", consts[name], value)
        }
        AppRoutes.staticRouteValues.forEach { (name, value) ->
            assertEquals("AppRoutes.$name 的源码常量与 staticRouteValues 不一致", consts[name], value)
        }
    }

    @Test
    fun `新增常量必须登记到元数据表`() {
        val consts = parseStringConstants(routesFile.readText())
        val known = AppRoutes.patternValues.keys + AppRoutes.staticRouteValues.keys
        // 引导模板与基础页标识不是可导航常量，不要求进静态/模板表
        val exempt = consts.keys.filter { it.endsWith("_TEMPLATE") || it.endsWith("_BASE") }.toSet()
        val unregistered = consts.keys - known - exempt
        assertTrue(
            "以下常量没登记到 staticRouteValues / patternValues：$unregistered\n" +
                "新增路由时请同步 metadata，否则导航守卫无法校验注册完整性。",
            unregistered.isEmpty()
        )
    }

    @Test
    fun `模板参数与 patternArgs 完全一致`() {
        assertEquals(
            "patternValues 与 patternArgs 的键集合必须一致",
            AppRoutes.patternValues.keys,
            AppRoutes.patternArgs.keys,
        )
        AppRoutes.patternValues.forEach { (name, pattern) ->
            val actual = ARG.findAll(pattern).map { it.groupValues[1] }.toList()
            assertEquals(
                "$name 的模板参数（顺序敏感）与 patternArgs 不一致",
                AppRoutes.patternArgs[name],
                actual,
            )
        }
    }

    @Test
    fun `Args 常量覆盖所有模板参数且无冗余`() {
        val declared = ARGS_CONST.findAll(routesFile.readText())
            .map { it.groupValues[1] }
            .toSet()
        val used = AppRoutes.patternArgs.values.flatten().toSet()
        assertEquals("AppRoutes.Args 的常量集合必须与模板参数集合完全一致", declared, used)
    }

    /** `const val NAME = "..."`（可跨行用 `+` 拼接）→ 名字与拼接后的值。 */
    private fun parseStringConstants(text: String): Map<String, String> =
        CONST.findAll(text).associate { match ->
            val name = match.groupValues[1]
            val value = QUOTED.findAll(match.groupValues[2])
                .joinToString(separator = "") { it.groupValues[1] }
            name to value
        }

    private companion object {
        // 允许 `=` 后换行（长模板会把首个字符串放到下一行），但值必须由字符串/`+` 组成
        val CONST = Regex(
            "(?m)^    const val ([A-Z][A-Z0-9_]*) =\\s*(\"[^\"]*\"(?:\\s*\\+\\s*\"[^\"]*\")*)"
        )
        val QUOTED = Regex("\"([^\"]*)\"")
        val ARG = Regex("\\{(\\w+)\\}")
        val ARGS_CONST = Regex("(?m)^        const val \\w+ = \"([^\"]+)\"")
    }
}
