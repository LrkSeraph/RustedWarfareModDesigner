# Workspace UI 设计（IDE 外壳）

> 关联：[文件类型](./FileTypes.md)、[拖放](./DragAndDrop.md)、[导航](./Navigation.md)、[架构](./Architecture.md)、[主题](./Theme.md)

## 1. 总布局

```text
┌──────────────────────────────────────────────────────────────────────┐
│  App icon  RustedWarfare Mod Designer    File  Help        project  │ 44dp
├───────────────────┬──────────────────────────────────────────────────┤
│                   │  tank.json × │ README.md × │ mod-info.txt ×      │ 38dp
│  Project Files    ├──────────────────────────────────────────────────┤
│                   │                                                  │
│  ▾ units          │   ┌──────────────────────┬─────────────────────┐  │
│    ▸ tanks        │   │                      │ Units Editor        │  │
│      tank.json    │   │   Unit Preview       │  [Add Section]      │  │
│  ▸ images         │   │   (placeholder)      │  [core]             │  │
│  ▸ audio          │   │                      │   name    tank      │  │
│  mod-info.txt     │   │                      │   maxHp   400       │  │
│  README.md        │   └──────────────────────┴─────────────────────┘  │
│                   │                                                  │
├───────────────────┴──────────────────────────────────────────────────┤
│ project path · 131 units · Saved 16:59                               │ 24dp
└──────────────────────────────────────────────────────────────────────┘
```

- 左侧文件树：默认占窗口宽度 **27%**，可用鼠标拖拽分隔条在 **18%–45%** 之间调整。
- 右侧文档区：占剩余宽度。
- 文档区顶：IDE 式标签页。
- 单位文档：文档区内部左右各半，左侧预览、右侧单位编辑器。
- 非单位文档：编辑页占满文档区。
- 无文档：文档区显示双击打开提示。

文件树宽度按 `maxWidth * treeFraction` 计算；默认 `Dimens.FileTreeDefaultFraction = 0.27f`，拖动时以像素增量更新比例并夹在 `FileTreeMinFraction`/`FileTreeMaxFraction` 内。分隔条宽 `Dimens.SplitHandleWidth`，hover/拖动时变为 2dp 主色线并显示左右调整光标；比例只在当前窗口会话内保留。

## 2. 菜单栏

顶部是 IDE 风格的**一排菜单**，不是系统原生菜单栏：

```text
File
├── Open Project…            Ctrl+O
├── ────────────────
├── Save                     Ctrl+S
├── ────────────────
├── Import (.rwmod)…
├── Export (.rwmod)…
├── ────────────────
├── Close Project
└── Exit

Help
└── About
```

实现：

- 左侧 App 图标 + 应用名；中间 `File`、`Help` 文本按钮；右侧当前工程标题/保存状态。
- 点击菜单按钮展开 MD3 `DropdownMenu`；点击外部关闭。
- `File > Import/Export` 打开对应对话框，不在主线程执行 IO。
- `Exit` 关闭窗口前尝试 flush 保存。
- 菜单项支持 enabled 状态（未加载工程时禁用 Save/Export/Close）。
- 快捷键由 `WorkspaceStage`/`Window` 的 `onPreviewKeyEvent` 处理；菜单文本右侧显示快捷键提示。

## 3. 文件树（默认 27%，可拖拽）

- 标题栏：“工程文件” + 刷新按钮；新建单位/文件夹在右键菜单。
- 根节点显示工程名；子节点按“目录在前、名称不区分大小写”排序。
- 隐藏：`.git`、`.idea`、`.gradle`、`build`、`*.removed`、隐藏文件。
- 行高 26dp；缩进 12dp/层；chevron 8dp；图标 16dp；名称 `bodySmall`。
- 选中行使用 `secondaryContainer`；hover 使用 `surfaceContainerHighest`。
- 目录点击展开/折叠；文件单击选中、双击打开。
- 滚动条使用桌面 `VerticalScrollbar`。
- 空工程显示“还没有文件”提示。
- 右侧分隔条支持 `draggable(Horizontal)`；拖动结束不持久化，重开窗口回到 27%。

### 外部拖放

- 使用 Compose Desktop 的 `Modifier.dragAndDropTarget` + `DragData.FilesList`；桌面端由 AWT DropTarget 接收系统文件管理器拖放。该 API 仍标注 Experimental，升级 Compose Multiplatform 时需要回归。
- Intro：拖入工程文件夹直接打开；其他类型给出错误提示。
- Workspace 不再全局接收文件；避免与编辑器资源拖放、导入对话框冲突。
- 导入 `.rwmod`：通过 `File > Import` 打开对话框，在对话框内拖入 `.rwmod`；仅接受 `.rwmod`，其他文件就地报错。
- 编辑器：拖入图片/音频时复制到工程的 `images/`/`audio/`，扩展名不符合时用 Snackbar 说明；同名资源自动追加后缀。
- 编辑器悬停时显示半透明遮罩与“松开以添加图片或音频”；对话框内拖放区高亮边框。
- 文件树：使用独立的 `rememberFileTreeDropTarget`，不与编辑器/ Intro/导入对话框共用 target。
  - 整树空区（标题、空白、根节点文字）是 `null` 目标：ini → `units/`，图片 → `images/`，音频 → `audio/`；悬停时在树内显示局部提示，不覆盖文档区。
  - 每个树行是独立 target：目录行落到该目录，文件行落到父目录；悬停行用 `primaryContainer` 高亮。只要拖放里包含支持的类型，行就接管放下事件，即使该目录不能接收 ini 也会明确提示，而不是悄悄回退到空区默认目录。
  - 接受 `.ini`、图片、音频。ini 通过 `UnitsIniToJsonConverter` 转成 JSON IR，在目标目录写同名 `.json`；重名追加 `-2`，重复 UUID 自动换新身份。
  - ini 只能落在 `units/` 或子目录；拖到其他目录时拒绝并提示。图片/音频保留悬停目录。
  - 同一次拖放中的不支持文件、非法文件名、转换失败逐项报告，不阻塞其他文件。
- 文件树内节点拖拽移动、标签拖拽排序不在当前范围。

### 右键菜单

在行上右键（`PointerButton.Secondary`）弹出 `DropdownMenu`，锚点跟随行内坐标：

| 菜单项 | 文件 | 目录 | 说明 |
|---|---|---|---|
| Open | ✓ | | 打开文档 |
| New Unit | | `units/**` | 在目录下新建单位 |
| New Folder | | ✓ | 新建子目录 |
| Rename | ✓ | ✓ | 重命名 |
| Delete | ✓ | ✓ | 移动到 `.removed` |
| Refresh | ✓ | ✓ | 重新扫描 |
| Copy Path | ✓ | ✓ | 复制相对路径 |

- 破坏性操作（Delete）先弹确认。
- 重命名/新建使用 MD3 文本输入对话框。
- 模型更新后树自动派生；当前打开文档路径同步更新/关闭。

## 4. 标签页（文档区顶部）

- 横向可滚动；每个标签显示文件图标、文件名、dirty 圆点、关闭按钮。
- 激活标签使用 `primaryContainer` 背景、`onPrimaryContainer` 文本；非激活透明。
- 标签高度 36dp，顶部圆角 8dp；标签之间 2dp 间隔。
- 关闭按钮 hover 时才明显；中键关闭（后续）。
- dirty 状态：保存后圆点消失；关闭 dirty 单位/文本/mod-info 页时询问“保存/丢弃/取消”。
- 标签过多时左右滚动按钮（`ScrollableRow`/`LazyRow` + scroll state）。
- 标签右键菜单（后续）：Close、Close Others、Close All、Copy Path。

## 5. 空文档区

文档区无打开文档时：

- 居中大图标（`TouchApp` / `Description`）。
- 主文案：“双击左侧文件打开”。
- 可选的快捷入口按钮：“打开 mod-info.txt”“打开 README.md”（若存在）。
- 不重复解释“哪些文件会以标签页打开”。
- 背景 `surface`，不要大色块。

## 6. 单位编辑页

单位标签激活时，文档区分为左右两栏。

### 6.1 文档区左半：Unit Preview

- 顶部：“单位预览”、帧数与 `帧宽×帧高`、加载指示。
- 中间：`Canvas` 合成预渲染地图/草地水面 + 单位；滚轮缩放整个场景（0.5×–4×，地图与单位同步），单位基础比例 4×；水下单位带青色遮罩。
- 底部控制：
  - 模式：静止 / 移动 / 攻击 / 旋转；攻击时只有能打当前目标的炮塔转向并开火；播放/暂停。
  - 换地形种子（仅程序化回退时）、场景缩放。
  - 阴影和特效始终开启；控件只显示当前单位确实具备的项：不可移动时不显示“移动”，不可攻击时不显示“攻击”；能力清单本身不展示。
- 无法渲染时显示具体原因（缺 `[graphics] image` / 贴图找不到）。
- 渲染细节、函数签名、线程模型与能力报告见 [UnitPreview.md](./UnitPreview.md)。

### 6.2 文档区右半：Units Editor

- 工具条：
  - 只显示单位名称（回退 “Units Editor”），不显示 JSON 路径；
  - `Add Section` 主按钮。
- Section 卡片（`OutlinedCard`/`Card`）：
  - 头部：section 名称（等宽字体）、属性数、`Add Property` 图标按钮、删除 section 图标按钮；
  - 属性行：key 输入框（权重 2）、value 输入框（权重 3）、删除；
  - lint 消息在该属性行下方展开为一行文字，不再放置行尾感叹号；
  - 空 section：提示“暂无属性”。
- 属性输入框使用 `CompactTextField`：高 32 dp、无浮动标签、1 dp 边框、聚焦变主色；比 Material `OutlinedTextField` 的 56 dp 更紧凑。
- 值不符合 schema 类型、图片/音频不可达或属性超出目标版本时：值框边框变 `error`，行下方显示具体消息；section 头部不再显示警告计数。
- key 输入框不因 value 的 lint 标红。
- 目标版本只取主线；属性 patch 版本只出现在消息中，例如“`allowCaptureWhenNeutralByAI` 需要 1.15p9 或更高版本；当前目标为 1.14”。
- 新增 section 对话框：
  - 类型下拉（从 `ModUnitSectionKind` 排除 COMMENT/UNKNOWN）；
  - 可重复类型的额外名称参数；
  - 预检重复单例/重复名称，错误就地显示。
- 新增属性：插入空白行并请求焦点（后续）。
- 删除 section/property：立即执行；提供 Snackbar 撤销（后续）。
- 编辑防抖保存，状态栏显示 Saving/Saved/Error。
- lint 只提示、不阻塞保存/导出；枚举、LogicBoolean、跨引用与版本检查尚未实现，见 [Property-Linter](../ModCore/Property-Linter.md)。

## 7. 其他文档页

- `ModInfoEditorPage`：MD3 表单，顶部 Save 按钮；标签与目标版本使用同一组 `OutlinedTextField` 样式对齐；目标版本只显示 1.13–1.16 主线；依赖字段仅 1.16 可见。
- `TextEditorPage`：全高文本域，等宽字体，行号（后续）；dirty + Ctrl+S。
- `ImagePreviewPage`：棋盘背景 + 居中图片 + 尺寸信息。
- `UnsupportedEditorPage`：图标 + 文件信息 + 说明。

## 8. 状态栏（底部 24dp）

左：工程路径（可截断，hover 显示完整）。
中：单位数量、当前文档类型。
右：保存状态（Saving… / Saved HH:mm / Save failed）、MD3 小圆点。

## 9. 视觉规范（MD3）

主题 token 的完整定义与种子色见 [Theme.md](./Theme.md)。

- 色彩：页面 `surface`，chrome `surfaceContainer`，树/标签条 `surfaceContainerLow`，选中 `secondaryContainer`，主操作/激活标签 `primary`/`primaryContainer`，错误 `error`/`errorContainer`。
- 形状：`MaterialTheme.shapes.extraSmall/small/medium/large/extraLarge`；IDE 标签用 `TabShape`，圆点用 `PillShape`。
- 间距：4 dp 栅格；外壳/面板优先使用 `Dimens.Space*`、`Dimens.PanePadding`、`Dimens.PaneHeaderHeight`。
- 字体：标题 `titleMedium/titleSmall`，区域标题 `labelLarge`，正文 `bodyMedium`，代码/路径/键值用 `MaterialTheme.codeTextStyle`。
- 图标：Material Icons Extended，18–20dp。
- 动效：`MotionScheme.standard()`；标签/树展开保持轻量，不使用大面积弹性动画。
- 禁止：`androidx.compose.material.*`、页面内颜色/圆角/字体族字面量、原生 Swing 组件嵌入主界面（文件选择器除外）。

## 10. 桌面窗口行为

- 初始窗口 1440×810，可缩放；最小尺寸 1024×640（后续）。
- 关闭窗口：有 dirty 内容时提示；无 dirty 时 flush 后退出。
- `Esc` 不退出应用；由对话框/菜单消费。
- 文件选择使用 `JFileChooser`（Swing），在 `Dispatchers.Swing` 调用。

## 11. 当前范围与后续

当前已覆盖：

- Stage/路由/启动恢复；
- IDE 外壳、菜单、文件树（含右键）、标签页、空态；
- 单位编辑器（add/remove section/property）、实时预览（静止/移动/攻击、默认队伍色、地图/草地水面、阴影、炮塔、水下遮罩、特效）；
- `mod-info`/文本/图片页面；
- 导入/导出/About 对话框；
- 增量保存、dirty 提示、主题层；
- 文件树分隔条可拖拽、外部文件夹/`.rwmod` 拖放、文件树 ini/图片/音频拖放与 ini→JSON IR；
- 属性编辑器 32 dp 紧凑行、标量/资源 lint、就地警告；
- 中英文资源拆分与专有名词策略。

后续：

- 标签拖拽排序、文件树内节点拖拽移动；
- 单位预览二期（腿部 IK、贴花、自定义特效、golden image 回归）；
- 枚举/LogicBoolean/跨引用 lint；
- 语法高亮、行号、查找替换；
- 右键更多操作（复制/粘贴/多选）；
- 撤销/重做；
- UI 测试 v2 与截图回归。
