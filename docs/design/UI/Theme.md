# Material 3 主题层

> 代码：`composeApp/src/desktopMain/kotlin/lrk/app/rw/mod/designer/ui/theme/`
> 入口：[`Theme.kt`](../../../composeApp/src/desktopMain/kotlin/lrk/app/rw/mod/designer/ui/theme/Theme.kt)
> 相关：[UI 架构](./Architecture.md) · [Workspace UI](./WorkspaceUI.md)

## 1. 为什么是“种子 + 静态色板”

Material 3 的颜色系统从种子色生成 **5 组色调调色板**（primary、secondary、tertiary、neutral、neutral-variant），再按语义角色取不同 tone：

- [Material 3 – Color system](https://m3.material.io/styles/color/system/overview)
- [Material 3 – How the system works](https://m3.material.io/styles/color/system/how-the-system-works)
- [Material Theme Builder](https://m3.material.io/theme-builder)

Android 12+ 的 `dynamicLightColorScheme()` 会从壁纸取种子；Compose Multiplatform 桌面端没有等价的系统动态色 API。因此本项目采用 Material 官方推荐的跨平台做法：

1. 用 [Material Color Utilities](https://github.com/material-foundation/material-color-utilities) 从种子生成 light/dark 两套完整 `ColorScheme` 角色；
2. 把生成结果作为静态色板提交到 `Color.kt`；
3. 用 `MaterialTheme(colorScheme = ..., typography = ..., shapes = ..., motionScheme = ...)` 一次性提供给全部页面。

这样不依赖 Android 动态色，也不会在桌面端出现“部分组件仍是 Material 基线紫色”的混色。

## 2. 种子与角色映射

| 角色 | 种子 | 用途 |
|---|---|---|
| primary | `#097109` 绿 | 主操作、选中标签、链接、进度、品牌强调 |
| secondary | `#545454` 深灰 | 次级操作、树选中、次级容器 |
| tertiary | `#747474` 中灰 | 需要与 secondary 区分的第三层级 |
| neutral | `#595959` 灰 | 背景、surface、surface container、正文 |
| neutral-variant | `#747474` 灰 | outline、outline variant、较弱的表面层级 |
| error | M3 默认红 | 错误、破坏性操作；保持语义可辨识 |

生成参数：

```text
Material Color Utilities 0.4.0
DynamicScheme(variant = TONAL_SPOT, contrastLevel = 0, isDark = false/true)
primaryPalette        = TonalPalette.fromHct(Hct.fromInt(0xFF097109))
secondaryPalette      = TonalPalette.fromHct(Hct.fromInt(0xFF545454))
tertiaryPalette       = TonalPalette.fromHct(Hct.fromInt(0xFF747474))
neutralPalette        = TonalPalette.fromHct(Hct.fromInt(0xFF595959))
neutralVariantPalette = TonalPalette.fromHct(Hct.fromInt(0xFF747474))
errorPalette          = TonalPalette.fromInt(0xFFB3261E)
```

生成的关键角色（完整列表见 `Color.kt`）：

| 角色 | Light | Dark |
|---|---|---|
| primary | `#036E05` | `#7DDC6C` |
| onPrimary | `#FFFFFF` | `#003A01` |
| primaryContainer | `#99F985` | `#005302` |
| onPrimaryContainer | `#005302` | `#99F985` |
| secondary | `#5E5E5E` | `#C8C6C6` |
| secondaryContainer | `#E4E2E2` | `#474747` |
| background / surface | `#FBF9F8` | `#131314` |
| surfaceContainer | `#EFEDED` | `#1F2020` |
| outline | `#777777` | `#919090` |
| error | `#B4271F` | `#FFB4AA` |

灰种子带来低色度的表面与次级层级，绿色只出现在主操作/选中态，形成“工业灰 + 绿色信号”的视觉语言。

## 3. 主题层组成

| 文件 | 职责 |
|---|---|
| `Color.kt` | 种子、明暗两套生成角色、DeepSeek 品牌强调色；不包含页面逻辑 |
| `Type.kt` | 15 个 Material 3 字体角色；正文无衬线，代码用等宽 |
| `Shape.kt` | 4/8/12/16/28 dp 形状梯度；标签专用 `TabShape`、圆点 `PillShape` |
| `Dimens.kt` | 4 dp 栅格间距、IDE 外壳高度、树行高、面板内边距 |
| `Theme.kt` | 组装 `ColorScheme`、`Typography`、`Shapes`、`MotionScheme.standard()`；提供代码字体访问器 |

### 3.1 字体

- `RwmdTypography` 显式声明全部 15 个角色，不依赖组件默认回退。
- 正文/标题使用平台无衬线字体；不内置字体文件，避免安装包与授权负担。
- 路径、UUID、section 名、属性键值、原始文本统一使用：
  - `MaterialTheme.codeTextStyle`（`bodySmall` + monospace）
  - `MaterialTheme.codeBodyTextStyle`（`bodyMedium` + monospace）

### 3.2 形状

```kotlin
MaterialTheme.shapes.extraSmall // 4 dp：输入框、菜单项
MaterialTheme.shapes.small      // 8 dp：徽标、紧凑容器
MaterialTheme.shapes.medium     // 12 dp：卡片、面板
MaterialTheme.shapes.large      // 16 dp：大图标容器
MaterialTheme.shapes.extraLarge // 28 dp：对话框
TabShape                        // 仅顶部圆角的 IDE 标签
PillShape                       // 状态点、圆形标记
```

### 3.3 品牌强调

`RwmdBrandColors` 只用于 Intro/启动页的 “Powered by DeepSeek” 标记，不参与任何 Material 语义角色：

- 浅色：`#3B55D9` 蓝、`#007D99` 青；深色：`#AFC0FF` 蓝、`#7AE7FF` 青。
- 组件根据当前 `surface` 亮度选择变体，保证文字对比度。
- 视觉：6 dp 小圆点 + 一行 “Powered by DeepSeek”，`DeepSeek` 使用静态蓝→青渐变。
- 动效只有小圆点的 2.2s 呼吸透明度；没有轨道、粒子、光晕、扫光下划线或布局抖动。
- 装饰性动画无输入、无布局变化，不影响编辑器操作。

### 3.4 动效

使用 `MotionScheme.standard()`：常规的桌面工具型交互，避免 Material Expressive 的弹性动画影响编辑器操作。品牌标记内部的装饰动画独立于 `MotionScheme`，不改变页面转场。

### 3.5 明暗

`AppTheme(darkTheme = false)`：

- 默认使用浅色色板；系统明暗自动跟随暂时关闭，避免桌面环境主题影响编辑器对比度；
- 明暗两套色板都来自同一组种子；
- 截图/测试仍可用 `RWMD_THEME=dark` 显式切到深色；不设置时固定浅色。

## 4. 使用规则

1. **页面只读主题**：颜色用 `MaterialTheme.colorScheme.*`，字体用 `MaterialTheme.typography.*` 或代码字体访问器，形状用 `MaterialTheme.shapes.*`。
2. **不写颜色字面量**：`Color(0x...)` 只能出现在 `ui/theme/Color.kt`；`Color.Transparent` 仅用于“无背景”的透明态。
3. **不写圆角字面量**：需要新形状时先扩展 `Shape.kt`，不要在页面里 `RoundedCornerShape(...)`。
4. **不写字体族**：代码/等宽内容统一走 `codeTextStyle` / `codeBodyTextStyle`。
5. **间距用 token**：外壳与面板优先用 `Dimens.Space*`、`Dimens.PanePadding`、`Dimens.PaneHeaderHeight`。
6. **语义优先**：错误用 `error`/`errorContainer`；破坏性按钮必须同时使用 `errorContainer` + `onErrorContainer`，不能把错误文字色放在主色按钮上。
7. **状态色**：保存成功用 `primary`；失败用 `error`；未加载/损坏单位用 `error`；选中行用 `secondaryContainer`。
8. **品牌色**：`RwmdBrandColors` 不是 M3 语义色，只允许出现在 “Powered by DeepSeek” 组件中；不要用它画按钮、选中态或状态点。
9. **无障碍**：新增角色组合时检查对比度；不要用低对比度的 `outline` 充当正文。

## 5. 重新生成色板

种子变化时，按以下步骤更新，而不是在页面里打补丁：

1. 安装官方 `@material/material-color-utilities`（0.4.0 或更新版本）。
2. 用上面的 `DynamicScheme` 参数分别为 `isDark = false` / `true` 生成角色。
3. 把 ARGB 写成 `Color(0xAARRGGBB)`，更新 `Color.kt` 的 `RwmdLightColors` / `RwmdDarkColors`。
4. 保持角色名与 `MaterialTheme` 的 `ColorScheme` 字段一致；新增角色时同步 `Theme.kt`。
5. 运行 `:composeApp:desktopTest` 与截图检查，确认明暗两套都通过对比度与可读性检查。
