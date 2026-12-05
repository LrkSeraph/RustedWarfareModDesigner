# 导航与 Stage 规划

> 关联：[架构](./Architecture.md)、[主题](./Theme.md)、[Workspace UI](./WorkspaceUI.md)

## 1. Stage 模型

应用只有两个 Stage，它们就是导航目的地：

| Stage | 路由键 | 入口条件 | 退出方式 |
|---|---|---|---|
| IntroStage | `IntroRoute` | 启动时没有可恢复工程；关闭工程 | 打开/新建工程 → WorkspaceStage |
| WorkspaceStage | `WorkspaceRoute(projectPath)` | 打开工程、新建工程、导入 `.rwmod` 完成 | File > Close Project、打开另一个工程 |

文件标签页**不是** Stage，也不进入返回栈。它们属于 WorkspaceStage 内部的文档状态。

```text
┌─────────────── AppRoot ───────────────┐
│  resolveStartup()                     │
│    ├─ no last project ─▶ IntroRoute   │
│    └─ last project ok ─▶ WorkspaceRoute│
│                                       │
│  NavDisplay(backStack)                │
│    IntroRoute      → IntroStage       │
│    WorkspaceRoute  → WorkspaceStage   │
└───────────────────────────────────────┘
```

## 2. 路由定义

```kotlin
@Serializable
sealed interface AppRoute : NavKey {
    val path: String
}

@Serializable
data object IntroRoute : AppRoute {
    override val path: String get() = "/intro"
}

@Serializable
data class WorkspaceRoute(val projectPath: String) : AppRoute {
    override val path: String get() =
        "/workspace?project=${urlEncode(projectPath)}"
}
```

- `path` 不参与序列化，只用于日志、窗口标题、未来深链/恢复调试。
- 路由只携带 **工程路径**，不携带 `ModProject`、ViewModel 或文件内容。
- 打开工程后由 WorkspaceViewModel 从仓库重新加载数据，保证单一数据源。

## 3. Nav3 返回栈

```kotlin
val config = SavedStateConfiguration {
    serializersModule = SerializersModule {
        polymorphic(NavKey::class) {
            subclass(IntroRoute::class, IntroRoute.serializer())
            subclass(WorkspaceRoute::class, WorkspaceRoute.serializer())
        }
    }
}

val backStack = rememberNavBackStack(config, startRoute)

NavDisplay(
    backStack = backStack,
    onBack = { if (backStack.size > 1) backStack.removeLastOrNull() },
    entryDecorators = listOf(
        rememberSaveableStateHolderNavEntryDecorator(),
        rememberViewModelStoreNavEntryDecorator(),
    ),
    entryProvider = entryProvider {
        entry<IntroRoute> { IntroStage(...) }
        entry<WorkspaceRoute> { route -> WorkspaceStage(route.projectPath, ...) }
    },
)
```

要点：

1. `rememberNavBackStack` 在桌面配置变化时保存返回栈。
2. `entryDecorators` 必须显式提供，否则 entry 内的 `viewModel { ... }` 会挂到错误的 store。
3. `onBack` 只处理真正的 Stage 回退；Workspace 内部 Esc 先由对话框/焦点处理。
4. 打开/关闭/切换工程使用“替换根栈”语义，而不是无限压栈：

```kotlin
fun showWorkspace(path: String) {
    backStack.clear()
    backStack.add(WorkspaceRoute(path))
}

fun showIntro() {
    backStack.clear()
    backStack.add(IntroRoute)
}
```

这样避免用户按返回键回到已关闭工程的 Workspace，也避免同一工程多个 ViewModel 实例。

## 4. 启动流程

```text
main()
  → AppConfig.initialize()
  → App()
      → AppServices.create()
      → LaunchedEffect: resolveStartup()
          recentProjects.lastProjectPath()
          repository.isUsableProject(path)
          ├─ true  → startRoute = WorkspaceRoute(path)
          └─ false → startRoute = IntroRoute（可带“上次工程不可用”提示）
      → NavigationRoot(startRoute)
```

- 启动检查必须在 IO 线程完成；等待期间显示 `SplashStage`（品牌 + 进度）。
- “上一次的工程”由 `RecentProjectStore` 持久化：
  - `last_project`：上一次成功打开的工程路径；
  - `projects_list`：最近工程列表（JSON）。
- 路径存在但 `mod-info.txt`/`units` 缺失时视为不可恢复，进入 IntroStage 并提示，而不是白屏。
- 首次启动没有任何工程 → IntroStage。

## 5. 打开 / 新建 / 导入后的跳转

| 动作 | 流程 | 结果路由 |
|---|---|---|
| Open Project | 目录选择器 → 校验 → 记住工程 | `WorkspaceRoute(path)` |
| Create Project | 表单 → 创建目录与 `mod-info.txt` → 记住 | `WorkspaceRoute(path)` |
| Import `.rwmod` | 选择源 + 目标 → ExistingModImporter → 加载工程 → 记住 | `WorkspaceRoute(target)` |
| Close Project | flush 保存 → 清栈 | `IntroRoute` |
| Open another project（Workspace 内） | 选目录 → flush 当前 → 清栈 | 新 `WorkspaceRoute` |
| Last project invalid | 启动检查失败 | `IntroRoute` + 提示 |

## 6. Workspace 内部“页面”

Workspace 的右侧是文档区。切换文档**不调用导航**：

| 状态 | UI |
|---|---|
| 无打开的文档 | `EmptyDocumentPane`：提示双击左侧文件打开 |
| 激活文档是单位 | 左半预览占位 + 右半单位编辑器 |
| 激活文档是 `mod-info.txt` | `ModInfoEditorPage` |
| 激活文档是 `README.md` / 文本 / 模板 | `TextEditorPage` |
| 激活文档是图片 | `ImagePreviewPage` |
| 未知/二进制 | `UnsupportedEditorPage` |

标签页状态：

```kotlin
sealed interface DocumentKey {
    data class Unit(val id: UnitId) : DocumentKey
    data class File(val path: ProjectPath) : DocumentKey
}

// 派生，不单独存储：
data class DocumentTab(
    val key: DocumentKey,
    val title: String,
    val kind: ProjectFileKind,
    val dirty: Boolean,
)
```

关闭激活标签页时激活相邻标签页；关闭最后一个标签页回到 `EmptyDocumentPane`，而不是退出 Workspace。

## 7. 菜单与快捷键的路由职责

- 菜单动作统一进入 `WorkspaceViewModel` 的意图方法，不直接操作 `NavController`/返回栈。
- `WorkspaceStage` 接收 `onOpenProject(path)`、`onCloseProject()` 两个回调，由 `NavigationRoot` 负责改栈。
- 快捷键（桌面）：
  - `Ctrl/Cmd + S`：保存当前工程；
  - `Ctrl/Cmd + W`：关闭当前标签页；
  - `Ctrl/Cmd + O`：打开工程；
  - `Esc`：关闭当前对话框/菜单；不退出应用。

## 8. 错误与不可达路径

- `WorkspaceRoute` 的 `projectPath` 为空 → 直接回 Intro 并提示。
- 加载失败（P001/P002/P005）：Workspace 仍可显示错误态页，提供“返回工程列表 / 重试”。
- 打开不存在的最近工程：Intro 列表标记缺失，点击时提示并允许移除。
- 路由序列化失败：捕获并回落到 `IntroRoute`，记录日志，不让应用崩溃。

## 9. 测试计划

纯逻辑测试（无需 Compose）：

1. `AppRoute.path` 对含空格/中文/斜杠路径的编码稳定。
2. `resolveStartup`：
   - 无 last project → Intro；
   - 有 last project 且目录可读 → Workspace；
   - 路径不存在/不是目录 → Intro + reason。
3. 返回栈辅助函数：
   - `showWorkspace` 后栈只有 Workspace；
   - `showIntro` 后栈只有 Intro；
   - `onBack` 在单 entry 栈不改变状态。
4. `ProjectFileClassifier` 对每个页面类型的分类。

UI 测试在页面稳定后补充：打开文件 → 标签出现 → EditorHost 渲染正确页面。
