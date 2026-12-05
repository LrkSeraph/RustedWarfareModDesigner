# UI 架构：MVVM + ProjectSession + Compose Multiplatform

> 关联：[主题](./Theme.md)、[导航](./Navigation.md)、[文件类型](./FileTypes.md)、[内存模型](./MemoryModel.md)、[数据模型 v2](../ModCore/DataModel.md)

## 1. 设计目标

1. 启动默认打开上一次工程；没有可用工程时进入 IntroStage。
2. 打开工程后是 IDE 外壳：左侧文件树默认 27%、可拖拽调整，上方菜单，右侧文档区。
3. 单位页：文档区左右各半，左侧预览（占位），右侧 Units Editor。
4. 文件树、标签页、标题、类型、脏状态全部从**一个工程快照**派生。
5. 全部页面使用 Material 3；颜色、字体、形状、动效集中在 `ui/theme`。
6. Model/ViewModel 不直接依赖 `java.io`/Swing；IO 经 Repository 边界。
7. 先保证 Stage/路由/页面可达，再迭代页面细节。

## 2. 模块与依赖方向

```text
RustedWarfareModDesigner/
├── ModCore/        KMP：commonMain 纯模型/编解码/edit/lint，
│                   jvmMain 工程 IO/归档/导入器
└── composeApp/     KMP，当前唯一 target 为 jvm("desktop")
```

```text
composeApp:View（Compose + Material3）
        │ 观察 StateFlow / 调用意图
composeApp:ProjectSession（唯一 WorkspaceState + 命令）
        │ 依赖接口
composeApp:Data（ProjectRepository / FilePicker / RecentProjectStore）
        │ 使用
ModCore commonMain（模型/codec/classifier/edit）
ModCore jvmMain（ProjectLoader/Writer/Exporter/Importer）
```

- View 不直接读文件、不调用 `File`/`JFileChooser`、不自己维护文档副本。
- `ProjectSession` 不持有 Composable；所有状态是 `StateFlow<WorkspaceState>`。
- Repository 不持有 ViewModel；JVM 实现内部 `withContext(Dispatchers.IO)`。
- `ModCore.commonMain` 可整体迁移到其他 KMP 目标。

## 3. 包结构

```text
designer/
├── App.kt                         # 主题、启动态、导航壳
├── main.kt                        # Desktop Window + 键盘入口
├── di/AppServices.kt              # 手写组合根
├── navigation/                    # AppRoute / Nav3 / Startup
├── model/
│   ├── DocumentKey.kt             # Unit(UnitId) | File(ProjectPath)
│   ├── DocumentTab.kt             # 派生 tab 描述
│   ├── FileNode.kt                # 派生文件树节点
│   ├── ProjectTreeBuilder.kt      # ModProject -> FileNode
│   └── NewProjectRequest.kt
├── data/
│   ├── ProjectRepository.kt       # 加载/增量写/移动/备份/导入导出
│   ├── LocalProjectRepository.kt  # ModCore IO 实现
│   ├── RecentProjectStore.kt
│   └── FilePicker.kt
├── viewmodel/
│   ├── WorkspaceState.kt          # 唯一会话状态 + Revision
│   ├── ProjectSession.kt          # 命令、保存队列、文档/路径迁移
│   ├── WorkspaceViewModel.kt      # 生命周期适配 + Snackbar + 关闭确认
│   └── IntroViewModel.kt
└── ui/
    ├── theme/                     # Color / Type / Shape / Dimens / Theme
    ├── stages/                    # Intro / Workspace / Splash
    ├── components/                # 菜单、树、标签条、状态栏、对话框
    └── editors/                   # Unit / ModInfo / Text / Image / Unsupported
```

## 4. 状态模型

```kotlin
data class WorkspaceState(
    val root: Path,
    val project: ModProject,
    val open: List<DocumentKey>,
    val active: DocumentKey?,
    val selectedPath: ProjectPath?,
    val expandedPaths: Set<ProjectPath>,
    val textBuffers: Map<ProjectPath, String>,
    val revisions: Map<DocumentKey, Revision>,
    val loading: Boolean,
    val loadError: String?,
    val issues: List<ProjectIssue>,
    val save: SaveState,
    val busy: Boolean,
)
```

- **单位内容**只在 `project.entries`。
- **文本内容**只在 `textBuffers`；`mod-info` 内容只在 `project.info`。
- **标签页**只存 `DocumentKey`；`tabs()`、`activeTab()`、标题、kind、脏点都派生。
- **文件树**由 `ProjectTreeBuilder.build(project)` 派生。
- `Revision(current, saved)` 判断 dirty；不存在第二份 `originalText`。

### 4.1 主题层

`AppTheme` 是所有页面的唯一主题入口，向 `MaterialTheme` 一次性提供：

- `ColorScheme`：灰/绿种子生成的 light/dark 完整角色；
- `Typography`：15 个 Material 3 字体角色；
- `Shapes`：4/8/12/16/28 dp 形状梯度；
- `MotionScheme.standard()`：桌面工具型动效。

页面通过 `MaterialTheme.colorScheme`、`MaterialTheme.typography`、`MaterialTheme.shapes` 和 `ui/theme/Dimens.kt` 读取 token。代码字体使用 `MaterialTheme.codeTextStyle` / `codeBodyTextStyle`。详细规则见 [Theme.md](./Theme.md)。

## 5. 职责

| 对象 | 职责 |
|---|---|
| `ProjectSession` | 加载、打开/关闭文档、编辑命令、重命名/删除、增量保存、revision |
| `WorkspaceViewModel` | 生命周期、Snackbar、dirty tab 关闭确认、进程退出 flush |
| `IntroViewModel` | 最近工程、打开校验、新建工程 |
| `ProjectRepository` | 工程加载/增量写/移动/备份/导入导出 |
| `ProjectEditor` | 纯命令 reducer，验证并生成新 `ModProject` |
| `UnitDocumentEditor` | section/property 增删改，保持稳定节点 ID |
| `ProjectFileClassifier` | 唯一的文件类型/索引/打包规则 |
| `ProjectTreeBuilder` | 从 `entries` 派生树，unloaded 单位可见 |

约定：

1. ViewModel/Session 暴露只读状态和意图方法；View 不修改模型。
2. 编辑器只接收当前文档和回调；不再创建 per-page 全量 drafts。
3. 跨文档协调由 `ProjectSession` 完成。
4. 平台交互（文件选择器）经 `FilePicker` 接口。

## 6. 数据流

打开工程：

```text
resolveStartup -> RecentProjectStore.lastProjectPath -> validate
WorkspaceRoute entry -> WorkspaceViewModel -> ProjectSession.load()
  -> ProjectRepository.load -> ProjectLoader
  -> LoadedProject(project, issues)
  -> WorkspaceState(project, ...)
  -> ProjectTreeBuilder / tabs 派生
```

打开文件：

```text
FileTreePane 双击
  -> ProjectSession.openDocument(path)
  -> ProjectFileClassifier.classify(path)
  -> UNIT_JSON: project.unitAt(path) -> DocumentKey.Unit(id)
  -> MOD_INFO: DocumentKey.File(path)（内容来自 project.info）
  -> README/TEXT: DocumentKey.File(path) + 按需读 textBuffers
  -> IMAGE/AUDIO/BINARY: DocumentKey.File(path)
  -> EditorHost 根据 key/kind 渲染
```

编辑单位：

```text
UnitEditorPage 输入
  -> UnitDocumentEditor.setPropertyValue(document, ...)
  -> ProjectSession.editUnit(id) { document }
  -> ProjectEditor.ReplaceUnitDocument -> 新 ModProject
  -> revision.current++ -> 700ms 防抖
  -> ProjectWriter.writeUnit(path, entry) 原子写
  -> revision.saved = 捕获的 revision
```

重命名：

```text
ProjectSession.renamePath(from, to)
  -> ProjectEditor.RenamePath 预检（单位不能离开 units/，普通文件不能变成单位）
  -> ProjectStorage.move（失败则不改模型）
  -> project.entries 改 key
  -> DocumentKey.File 路径前缀迁移；DocumentKey.Unit 不变
```

关闭工程：

```text
File > Close / 窗口关闭
  -> ProjectSession.flush()（取消防抖，保存所有 dirty）
  -> Nav3 清空并进入 Intro / 进程退出
```

## 7. 依赖注入

```kotlin
class AppServices private constructor(
    val repository: ProjectRepository,
    val picker: FilePicker,
    val recentProjects: RecentProjectStore,
) {
    companion object {
        fun create(): AppServices = AppServices(
            repository = LocalProjectRepository(),
            picker = SwingFilePicker(),
            recentProjects = RecentProjectStore(),
        )
    }
}
```

`AppServices.create()` 在 `remember` 中创建一次；Nav3 entry 内 `viewModel` 捕获它。测试可替换 fake repository/picker。

## 8. 线程与错误

| 工作 | 调度器 |
|---|---|
| 工程加载、写文件、导入导出 | `Dispatchers.IO`（Repository 内部） |
| 状态更新、Snackbar、对话框 | `viewModelScope`（Main） |
| JFileChooser | `Dispatchers.Swing` |
| 图像解码 | `Dispatchers.IO`/`Default` |

- Service 返回 `Result`/带 issues 的结果，不把异常抛到 UI 线程。
- 加载诊断显示在 Snackbar；`P001` 进入 Workspace 错误页。
- 保存失败保留 dirty，状态栏显示 `Save failed`。
- 导出失败不产生半成品；存在未加载单位时列出路径。

## 9. 可测试性

- `ProjectFileClassifier`：路径 → `ProjectFileKind`、索引/打包规则。
- `ProjectTreeBuilder`：`ModProject` → 树、unloaded 节点。
- `ProjectSession`：fake repository 验证打开、编辑、重命名、删除、revision 保存。
- ModCore：`ProjectPath`、codec、命令、IO/导入器。
- UI 测试：Compose UI Test v2（后续）。
