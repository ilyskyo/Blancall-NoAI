# 收录（vendored）AndroidLiquidGlassView 的记录

- 上游仓库：https://github.com/QmDeve/AndroidLiquidGlassView（公开）
- 收录版本：**tag `v1.0.5`**，commit `28ab7121f4f03fc78ba05a914fa3a6d59eb2c80a`（2026-05-31）
- 许可证：MIT（`LICENSE` 全文见仓库根 `THIRD-PARTY-LICENSES` 第 1 条；每个源码文件顶部也带上游 MIT 头）
- 收录原因：冷启动一次性 NPE，根因在上游源码里，而库的发布节奏不由我们控制。
  拿进来自己维护 = 能当场修、能在设备证伪、上游更新时手动 diff 即可（只 8 个文件）。

## 为什么不用 Maven 坐标而要搬源码

崩溃栈（2026-10-07 11:47:18，冷启动后首次拉起）：

```
java.lang.NullPointerException: Attempt to invoke virtual method
  'android.content.res.Resources android.view.View.getResources()' on a null object reference
    at com.qmdeve.liquidglass.impl.LiquidGlassimpl.<init>(LiquidGlassimpl.java:79)
    at com.qmdeve.liquidglass.LiquidGlass.init(LiquidGlass.java:105)
    at com.qmdeve.liquidglass.widget.LiquidGlassView.ensureGlass(LiquidGlassView.java:409)
    at ... LiquidGlassView.lambda$rebuild$... / android.os.Handler.dispatchMessage
```

`ensureGlass()` 是 `post()` 出去的延迟任务。`BottomNavBar` 里两个 `LiquidGlassView`
一个是玻璃条、一个是滑块，都在创建后才 `bind(source)`；如果这一帧之间 View 被
detach（冷启动首帧的组合顺序正好会造成），`customSource` 与 `getParent()` 同时为 null，
上游那句 `if (source == null && getParent() instanceof ViewGroup) return;` 不成立，
于是带着 null 采样源去 `new LiquidGlassimpl(this, null, config)`，
构造函数第 79 行 `target.getResources()` 直接空指针。

## 收录了哪些文件

`app/src/main/java/` 下 7 个 Java + `app/src/main/res/raw/` 下 1 个 AGSL，
包名沿用上游（`com.qmdeve.liquidglass.*`），这样以后对上游做 diff 是逐字对齐的：

| 文件 | 上游字节数 | 本项目改动 |
| --- | --- | --- |
| `com/qmdeve/liquidglass/Config.java` | 5169 | 无 |
| `com/qmdeve/liquidglass/LiquidGlass.java` | 5536 | 改动 2、7 |
| `com/qmdeve/liquidglass/impl/Impl.java` | 1635 | 无 |
| `com/qmdeve/liquidglass/impl/LiquidGlassimpl.java` | 10580 | 改动 3、4、6、7 |
| `com/qmdeve/liquidglass/util/LiquidTracker.java` | 6296 | 改动 5 |
| `com/qmdeve/liquidglass/util/Utils.java` | 2649 | 无 |
| `com/qmdeve/liquidglass/widget/LiquidGlassView.java` | 15208 | 改动 1、7、8 |
| `res/raw/liquidglass_effect.agsl` | 6471 | 无 |

上游的 `core/src/main/AndroidManifest.xml` 只声明库自己的 namespace，收录进 app 模块后
不需要它，故未搬。`demo/` 目录也不搬。

## 逐条改动（都以 `// Blancall：` 注释就地标注）

1. **`LiquidGlassView.ensureGlass()`：`if (source == null && getParent() instanceof ViewGroup)`
   → `if (source == null)`**。上游原条件只挡「有父 ViewGroup」这一种待绑源情形；
   已 detach（父为 null）时反而放行 null。改后两种「还没源」的情况都不放行 —— 语义是收紧，
   不是放宽：真正拿到源靠随后的 `bind(source)`。
2. **`LiquidGlass.init()`：构造 impl 的条件补 `&& target != null`**。同一处崩溃的第二道闸，
   保证无论从哪条路径进来都不可能拿 null 源建 impl（`record()` / `applyRenderEffect()`
   也全都直接解引用 `target`）。
3. **`LiquidGlassimpl`：`import com.qmdeve.liquidglass.R` → `import com.ilyskyo.blancall.R`**。
   AAR 时代 `R` 是库自己的；源码并入 app 模块后资源由 app 生成 `R`，不改包名就找不到符号。
   两版 `namespace` 都是 `com.ilyskyo.blancall`（`applicationId` 才区分 `.noai`），
   所以这一行在 Pro 与 NoAI 里完全一致。
4. **`LiquidGlassimpl.loadAgsl()`：删掉 `@Language("AGSL")` 及其 import**。
   那只是 IntelliJ 的字符串注入提示，来自 `org.jetbrains:annotations`，
   没有它功能不减，也就不必为一句提示新增一个依赖。
5. **`LiquidTracker`：`Math.clamp(...)` → 文件内自带的 `clamp(float, float, float)`**。
   `java.lang.Math.clamp` 是 Java 21 才有的，Android 静态库（本机 android-36.1 stubs 已核）不含，
   我们 `sourceCompatibility 17 / minSdk 26` 编不过。语义等价：`max(min, min(max, v))`。
6. **`LiquidGlassimpl.record()：开头补 `if (!host.isShown()) return;`**。上游在窗口级
   `onPreDraw` 里无条件重录采样源，而 `onPreDraw` 与 View 可见性无关 —— 于是「玻璃淡出到
   alpha 0」或「设置里关掉液态玻璃」的场合，仍每帧把整屏采样源 `target.draw()` 进
   RenderNode 一遍（底栏两颗、侧栏两颗、阅读模式两颗，各自一遍全屏）。Compose 侧不能把
   `AndroidView` 移出组合树（detach 态 PreDraw 崩，见改动 1/2 的来由），只能置 INVISIBLE，
   所以由这里按 `host.isShown()` 短路。`host` 是 `LiquidGlass` 自己（`LiquidGlass.init()`
   传 `this`），`isShown()` 沿父链取可见性，父级 `LiquidGlassView` 隐藏时即为 false。
   配套改动在 `ui/common/BottomNavBar.kt`：淡出播完再把宿主置 INVISIBLE，观感不变。
7. **静态采样源模式（`setSourceStatic(boolean)` / `invalidateSource()`，默认关闭）**。
   上游 `LiquidGlassimpl.onPreDraw()` 每帧无条件 `record()`：把采样源整块重录进 RenderNode，
   节点每帧变脏，带 RenderEffect（模糊 + AGSL 折射）的图层随之每帧重跑。对「采样源是自绘
   静态光斑」的弹窗（`LiquidGlassPopupBackdrop`）来说这是纯浪费——弹出动画期间窗口每帧绘，
   面板却在每帧重新模糊一遍，120Hz 真机直接掉帧。打开开关后只有 `recordDirty` 时才重录
   （重绑 / 尺寸变化 / 显式 `invalidateSource()`）；`onPreDraw` 仍保留参数变更检查与
   `applyRenderEffect()`，主题换色照常生效。`record()` 改为返回 boolean（跳过录制时不写脏标记）。
   未调用 `setSourceStatic(true)` 的调用点（底栏、页面玻璃条、阅读模式等采样真实页面内容的
   场景）行为与上游逐字一致。
8. **`LiquidGlassView.updateConfig()`：配置值全部没变时直接 return，不再 `glass.post(updateParameters)`**。
   原先每个 setter 都排一次 `updateParameters → onPreDraw → applyRenderEffect`（重建
   RenderEffect 链），一次 `applyGlassThemeTint` 连调 4 个 setter 就是 4 次；外层每次重组都会
   重跑。值没变就跳过，语义等价（幂等 setter）。

依赖侧：`app/build.gradle.kts` 去掉 `com.qmdeve.liquidglass:core:1.0.5`，补上
`androidx.dynamicanimation:dynamicanimation:1.1.0`（`LiquidTracker` 的弹簧动画用）。
上游另一个依赖 `androidx.annotation` 本项目本来就通过 core-ktx 等间接拿到，
按仓库既有做法不重复声明。

## 以后怎么跟上游同步

```bash
B=https://raw.githubusercontent.com/QmDeve/AndroidLiquidGlassView/<新tag>/core/src/main
for f in Config.java LiquidGlass.java impl/Impl.java impl/LiquidGlassimpl.java \
         util/LiquidTracker.java util/Utils.java widget/LiquidGlassView.java; do
  curl -sSL --ssl-no-revoke -o "drop/$f" "$B/java/com/qmdeve/liquidglass/$f"
done
curl -sSL --ssl-no-revoke -o drop/liquidglass_effect.agsl "$B/res/raw/liquidglass_effect.agsl"
diff -ru drop app/src/main/java/com/qmdeve/liquidglass   # 期望只看到上面 6 条改动
```

拿到 diff 后逐条把 `// Blancall：` 的改动重新贴回去，别整目录覆盖 ——
那会把修复静默吃掉，下次冷启动照崩。
