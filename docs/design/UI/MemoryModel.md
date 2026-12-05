# 内存模型与管理

> 关联：[架构](./Architecture.md)、[导航](./Navigation.md)、[文件类型](./FileTypes.md)、[数据模型 v2](../ModCore/DataModel.md)

## 1. 对象图

```text
AppServices（进程级单例，随窗口创建一次）
├── LocalProjectRepository     无状态，持有 ProjectLoader/Writer/Exporter
├── SwingFilePicker            无状态
└── RecentProjectStore         AppConfig 的轻量视图

NavigationRoot
└── backStack: SnapshotStateList<AppRoute>   1~2 个 Stage
    └── WorkspaceRoute entry
        └── WorkspaceViewModel（ViewModelStore 生命周期）
            └── ProjectSession
                └── MutableStateFlow<WorkspaceState>
                    ├── ModProject（不可变工程快照）
                    │   ├── info: ModInfo（不可变）
                    │   └── entries: Map<ProjectPath, ProjectEntry>
                    │       ├── Unit(UnitId, UnitDocument)
                    │       ├── UnloadedUnit(ProjectIssue)
                    │       └── File
                    ├── open/active: List<DocumentKey>
                    ├── textBuffers: Map<ProjectPath, String>
                    ├── revisions: Map<DocumentKey, Revision>
                    └── expandedPaths: Set<ProjectPath>
```

派生、不存储：

- `WorkspaceState.tabs()`：标签页标题/kind/脏点；
- `WorkspaceState.tree()`：`ProjectTreeBuilder.build(project)`；
- `WorkspaceState.activeTab()`；
- `state.project.units/unitById/files/directories`：由 `entries` 派生。

## 2. 唯一真相与副本

### 2.1 单位

- `WorkspaceState.project.entries` 是唯一单位真相。
- 单位身份是 `UnitId`；路径只是 `entries` 的 key。
- 标签页存 `DocumentKey.Unit(id)`，不复制单位内容。
- 单位编辑器不维护 drafts；每次编辑经 `UnitDocumentEditor` 生成新 `UnitDocument`，再由 `ProjectEditor` 提交回 `project`。
- 重命名单位只改 key；标签页、编辑状态、revision 不迁移。

### 2.2 文本/ModInfo

- 文本文件内容只在 `textBuffers`；按需从磁盘读入，关闭标签页即移除。
- `mod-info.txt` 内容只在 `project.info`；表单直接编辑该不可变对象。
- 不再维护 `originalText` 全量副本：dirty 由 `Revision` 判断。

### 2.3 文件树

- 不保存磁盘 `File`/字节/`ImageBitmap`。
- 每次由 `entries` + `emptyDirectories` 派生轻量 `FileNode`。
- `UnloadedUnit` 在树中显示为普通节点并带 unloaded 标记；打开时读取原始文本。

### 2.4 图片

- 只在 `ImagePreviewPage` 组合期间读取字节并解码。
- 离开页面后 `produceState` 释放引用。
- 后续单位预览需要 LRU（建议 64MB）并按工程关闭清空。

## 3. 生命周期

| 对象 | 创建 | 销毁 |
|---|---|---|
| `AppServices` | `App()` 首次组合 | 进程结束 |
| 导航返回栈 | 启动完成 | 窗口关闭 |
| `IntroViewModel` | Intro entry | Intro entry 离开 |
| `WorkspaceViewModel` / `ProjectSession` | Workspace entry | Workspace entry 离开 |
| `WorkspaceState` | 每次命令 | 被新快照替换，前一快照由 GC 回收 |
| `ModProject` | `ProjectSession.load()` | Workspace 清理 |
| 文本缓冲 | 打开文本时 | 关闭标签页/工程 |
| 图片 `ImageBitmap` | 页面进入 | 页面离开 |

关闭/切换工程：

1. `ProjectSession.flush()`：取消防抖，保存所有 dirty；
2. Nav3 清空并添加新路由；
3. 前一个 entry 的 ViewModelStore 清理；
4. `ProjectSession`、`WorkspaceState`、`ModProject` 不再被引用，可回收。

## 4. Dirty 与保存

### 4.1 Revision

```kotlin
data class Revision(val current: Long = 0, val saved: Long = 0) {
    val dirty get() = current != saved
}
```

- 每次编辑 `current++`。
- 保存捕获 `captured = current`；成功后 `saved = max(saved, captured)`。
- 保存期间的新编辑使 `current > saved`，保持 dirty。

### 4.2 单位/ModInfo/文本

- 单位与 mod-info：编辑后 700ms 防抖保存，`Ctrl+S` 立即保存。
- 文本：同样防抖；关闭标签页 dirty 时弹窗。
- 只写 dirty key 对应文件：
  - Unit → `ProjectWriter.writeUnit(path, entry)`；
  - mod-info → `ProjectWriter.writeModInfo(info)`；
  - 文本 → `ProjectWriter.writeText(path, text)`。
- 写失败：`SaveState.Failed`，`saved` 不变，dirty 保持。

### 4.3 状态栏

- `Saving…` / `Saved HH:mm:ss` / `Save failed`；
- 单位/文本标签 dirty 圆点来自 `state.isDirty(key)`。

## 5. 线程与并发

- Compose 状态只在主线程写；`ProjectSession` 使用 `viewModelScope`（Main）。
- Repository 内部 `withContext(Dispatchers.IO)`。
- 保存串行化：`saveMutex` + 防抖 job；保存快照的 revision 用于比较。
- 加载完成前禁用编辑入口。
- 文件移动/备份在 IO 完成后才替换内存快照；失败不改模型。

## 6. 内存规模

目标工程：100–200 单位、数百资源。

- 131 个单位 JSON 约数 MB；
- 文件树元数据 < 1 MB；
- 单个文本通常 < 1 MB；
- 图片只在预览时解码，同一时刻一张。

守住：

1. 不把图片解码进全局内存；
2. 不为每个标签页复制单位文档；
3. 不在 `FileNode` 中缓存内容；
4. 关闭工程时释放 `WorkspaceState`/文本/图片。

## 7. 已知性能限制

| 限制 | 影响 | 优化 |
|---|---|---|
| 每次命令复制 `entries` Map | 大工程单位编辑有 O(n) 拷贝 | 可换 persistent collections |
| 文件树全量重建 | 万级文件时慢 | 增量树/后台扫描 |
| 单位编辑器全量组合 | 大单位滚动卡顿 | LazyColumn + 稳定 key 已具备 |
| 文本全量读入 | 超大文件占内存 | 视口读取/编辑器组件 |
| 无撤销栈 | 误删不可恢复 | 稳定节点 ID + 快照历史 |

## 8. 泄漏检查清单

- [ ] Session/ViewModel 不持有 Window/Composable。
- [ ] 防抖 job 在 ViewModel 清理时取消。
- [ ] 文件选择器回调绑定协程作用域。
- [ ] 图片解码任务在页面离开时取消。
- [ ] 关闭工程后 `ModProject` 无强引用。
- [ ] 关闭标签页时移除 `textBuffers`/`revisions`。
- [ ] 树节点不持有 `File`/流。
