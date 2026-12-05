# UI 设计索引

> 桌面端使用 Compose Multiplatform + Material 3。
> 关联：[项目现状](../../status.md) · [架构](./Architecture.md) · [主题](./Theme.md) · [Workspace UI](./WorkspaceUI.md)

## 1. 文档

| 文档 | 内容 |
|---|---|
| [Architecture](./Architecture.md) | 分层、包结构、MVVM/Session 分工、数据流、线程 |
| [Theme](./Theme.md) | Material 3 种子色机制、灰/绿色板、字体、形状、动效 |
| [Navigation](./Navigation.md) | Stage 路由、启动恢复、打开/关闭工程 |
| [WorkspaceUI](./WorkspaceUI.md) | IDE 外壳、菜单、文件树、标签页、单位编辑页 |
| [UnitPreview](./UnitPreview.md) | 单位渲染、资源包、字段筛选、动画/攻击特效、地图背景、能力报告 |
| [MapPreview](./MapPreview.md) | 原版 TMX 预渲染、Big Island 场景、陆地/空中/水面锚点与打包 |
| [FileTypes](./FileTypes.md) | 文件分类、文档 key、编辑页面映射 |
| [DragAndDrop](./DragAndDrop.md) | 各投放区职责、文件树落点策略、ini→JSON IR |
| [MemoryModel](./MemoryModel.md) | 对象图、生命周期、dirty/保存、缓存与性能 |
| [I18n](./I18n.md) | 资源文件划分、命名、专有名词、复数与格式参数 |
| [Property-Linter](../ModCore/Property-Linter.md) | 字段类型、颜色/价格、图片/音频可达性、目标版本 |

## 2. 页面范围

- **Splash**：启动期恢复上一次工程；品牌标记是一行 “Powered by DeepSeek”。
- **Intro**：打开工程、新建工程、最近工程列表、失效标记；副标题只保留一行；可拖入工程文件夹打开。
- **Workspace 外壳**：
  - 顶部 File / Help 菜单、应用标识、工程标题、保存状态；
  - 左侧文件树默认 27%，可拖拽分隔条在 18%–45% 间调整（展开/折叠、选中、双击、右键菜单、刷新）；
  - 右侧文档区（IDE 式标签页、关闭、dirty 圆点、空态）；
  - 底部状态栏（路径、单位数、当前文档、保存状态）。
  - 导入 `.rwmod` 只在对话框中接收拖放；编辑器中可拖入图片/音频；文件树可拖入 ini/图片/音频并把 ini 转成 JSON IR。
- **单位页**：文档区左右各半；左侧实时单位预览（原版地图/回退草地水面、默认队伍色、阴影、炮塔、动画、移动/攻击模式、bomber 起落、水下遮罩、按 `canAttack` 索敌、场景缩放），只显示当前单位可用的控件；右侧 Units Editor；属性编辑器顶部只显示单位名称，属性行使用 32 dp 紧凑输入框并就地显示类型/资源 lint。
- **其他文档页**：`mod-info.txt` 表单、README/文本、图片、音频/二进制占位。
- **对话框**：新建工程、导入/导出 `.rwmod`、重命名、删除确认、新建单位/文件夹、未保存关闭、About。

## 3. 主题

- 全部页面使用 `androidx.compose.material3`，无 Material 2 页面。
- 主题入口 `ui/theme/Theme.kt`；色板、字体、形状、间距均为共享 token。
- 种子色：绿 `#097109`，灰 `#545454` / `#595959` / `#747474`；明暗两套完整角色。
- 默认浅色，暂不跟随系统；`RWMD_THEME=dark` 可显式覆盖。
- 品牌强调：`RwmdBrandColors` 只服务 “Powered by DeepSeek” 标记，不参与 Material 语义色；标记为一行小圆点 + 渐变字，无轨道/下划线。
- 页面禁止颜色、圆角、字体族字面量；代码字体统一走 `MaterialTheme.codeTextStyle`。
- 详细机制与角色表见 [Theme.md](./Theme.md)。

## 4. 截图

截图位于 `docs/design/UI/screenshots/`，使用当前主题重新生成：

| 截图 | 内容 |
|---|---|
| [intro.png](./screenshots/intro.png) | Intro：打开/新建工程、最近工程 |
| [workspace-empty.png](./screenshots/workspace-empty.png) | Workspace：文件树 + 空文档区 |
| [unit-editor.png](./screenshots/unit-editor.png) | 单位页：实时预览 + Units Editor |
| [unit-preview.png](./screenshots/unit-preview.png) | 单位预览：Big Island 岸线地图、默认队伍色、炮塔与阴影 |
| [map-big-island.png](./screenshots/map-big-island.png) | 预渲染地图全图缩略图与岸线区域 |
| [unit-preview-attack.png](./screenshots/unit-preview-attack.png) | 单位预览：小车身目标替身、枪口/弹道/命中特效 |
| [unit-preview-move.png](./screenshots/unit-preview-move.png) | 单位预览：移动姿态与静止地图 |
| [unit-preview-bomber.png](./screenshots/unit-preview-bomber.png) | bomber：空中锚点，静止落地、移动升空，阴影留在地面 |
| [unit-preview-zoom.png](./screenshots/unit-preview-zoom.png) | 滚轮缩放整个场景，单位、炮塔与地图同步放大/缩小 |
| [unit-preview-water.png](./screenshots/unit-preview-water.png) | 海军单位：水面锚点，仅对地炮塔瞄准/开火，对空/对潜炮塔待机 |
| [unit-preview-underwater.png](./screenshots/unit-preview-underwater.png) | 潜艇：水下锚点 + 下潜高度 + 青色遮罩，阴影减弱 |
| [unit-editor-lint.png](./screenshots/unit-editor-lint.png) | 单位页：类型 lint 在属性行下方展开 |
| [add-section.png](./screenshots/add-section.png) | 添加 section 对话框 |
| [mod-info.png](./screenshots/mod-info.png) | `mod-info.txt` 表单（1.16，依赖字段可见） |
| [mod-info-target.png](./screenshots/mod-info-target.png) | 目标版本仅 1.13–1.16；1.14 时依赖字段隐藏 |
| [import-rwmod.png](./screenshots/import-rwmod.png) | 导入 `.rwmod` 对话框，支持拖放 |
| [file-menu.png](./screenshots/file-menu.png) | File 菜单 |

![Intro](./screenshots/intro.png)

![Workspace](./screenshots/workspace-empty.png)

![Unit editor](./screenshots/unit-editor.png)

![Unit preview](./screenshots/unit-preview.png)

![Unit preview attack](./screenshots/unit-preview-attack.png)

![Unit preview water](./screenshots/unit-preview-water.png)

![Unit preview underwater](./screenshots/unit-preview-underwater.png)

## 5. 代码入口

- `composeApp/.../App.kt`：`AppTheme`、启动态、NavigationRoot。
- `composeApp/.../navigation/NavigationRoot.kt`：Stage 返回栈。
- `composeApp/.../viewmodel/ProjectSession.kt`：唯一工程会话与保存。
- `composeApp/.../ui/stages/WorkspaceStage.kt`：IDE 外壳。
- `composeApp/.../ui/editors/EditorHost.kt`：文档类型 → 编辑页面。
- `composeApp/.../ui/theme/Theme.kt`：主题装配。

## 6. 后续方向

单位预览二期（腿部 IK、贴花、自定义特效、golden image）、撤销/重做、文本编辑器的行号/查找/高亮、标签排序、文件树内节点拖拽移动、枚举/跨引用 lint、Compose UI Test v2 与截图回归。完整列表见 [roadmap](../../roadmap.md)。
