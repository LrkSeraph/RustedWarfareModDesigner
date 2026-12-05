# ModCore 数据模型

> 关联：[JSON IR](./JSON-IR.md)、[工程布局](./ProjectLayout.md)、[UI 架构](../UI/Architecture.md)、[内存模型](../UI/MemoryModel.md)

## 1. 核心原则

> **一个不可变 `ModProject` 快照 + 一个 `ProjectSession` 会话状态；树、标签、标题、类型、脏状态全部派生。**

- `entries` 是工程内容的唯一索引；路径只出现一次。
- `UnitId` 是单位身份；路径是位置，不是身份。
- 单位/`mod-info`/文本各只有一份权威内容；不再维护 per-page drafts 或 `originalText`。
- 所有写入经命令层产生新快照；UI 不直接改模型。

## 2. 分层

```text
ModCore (KMP)
├── commonMain
│   ├── model/      ModProject, ProjectEntry, UnitDocument, ModInfo,
│   │               UnitId, ProjectPath, ProjectIssue, ProjectFileKind
│   ├── wire/       UnitJsonCodec, ModInfoCodec
│   ├── edit/       ProjectEditor, UnitDocumentEditor
│   ├── convert/    INI <-> JSON IR
│   └── lint/       ModUnitJsonLinter
└── jvmMain
    ├── io/         ProjectLoader, ProjectWriter, ProjectExporter, ProjectStorage
    ├── archive/    ModArchive（zip / 目录）
    └── importer/   ExistingModImporter
```

`commonMain` 不允许出现 `java.io`、`java.nio`、`java.util.zip`、`java.util.Locale`。GUI 只依赖纯模型与 `ProjectSession`。

## 3. 类型

### 3.1 身份与路径

```kotlin
@JvmInline
value class UnitId(val value: String) // UUID，非空，单位身份

@JvmInline
value class ProjectPath private constructor(val value: String) {
    // 规范化、'/'-分隔、相对路径；拒绝绝对路径、盘符、'..' 跳出、
    // Windows 保留名/结尾点或空格
    companion object {
        fun parse(raw: String): ProjectPath?
        fun require(raw: String): ProjectPath
    }
}
```

- `UnitId` 是单位身份；重命名/移动文件不改变它。
- `ProjectPath` 是工程相对路径，**包含** `units/` 前缀，例如 `units/a/tank.json`。
- 每个 segment 按 Windows 可移植规则校验：非法字符、结尾 `.`/空格、`CON`/`NUL`/`COM1` 等设备名都会被拒绝；大小写冲突由 `ProjectBuilder`/`ProjectEditor` 按不敏感比较处理。
- `DocumentKey.Unit(UnitId)` 是单位标签键；`DocumentKey.File(ProjectPath)` 是文本/资源键。

### 3.2 工程

```kotlin
data class ModProject(
    val info: ModInfo,
    val entries: Map<ProjectPath, ProjectEntry>,
    val emptyDirectories: Set<ProjectPath> = emptySet(),
) {
    val units: List<UnitAtPath>
    val unitById: Map<UnitId, UnitAtPath>
    val files: List<ProjectPath>
    val directories: Set<ProjectPath>
}

sealed interface ProjectEntry {
    data class Unit(val id: UnitId, val document: UnitDocument) : ProjectEntry
    data class UnloadedUnit(val issue: ProjectIssue) : ProjectEntry
    data object File : ProjectEntry
}

data class UnitAtPath(val path: ProjectPath, val unit: ProjectEntry.Unit)
```

- `entries` 是树、导出、重命名、删除的唯一来源。
- `ProjectEntry` 不存重复的 kind；类型由 `ProjectFileClassifier` 从路径派生。
- `UnloadedUnit` 让“磁盘上有、模型里没有”的文件可见；可打开原始文本。
- `emptyDirectories` 只记录没有文件、无法从路径派生的空目录。
- 工程根路径不属于 `ModProject`；由 `ProjectSession` / IO 层持有。

### 3.3 单位内容

```kotlin
data class UnitDocument(
    val sections: List<UnitSection>,
    val extras: Map<String, JsonElement> = emptyMap(),
)

data class UnitSection(
    val id: SectionId,
    val name: String,
    val properties: List<UnitProperty>,
    val extras: Map<String, JsonElement> = emptyMap(),
)

data class UnitProperty(
    val id: PropertyId,
    val key: String,
    val value: String,
    val extras: Map<String, JsonElement> = emptyMap(),
)
```

- `UnitDocument` 不保存 `format`、`formatVersion`、`uuid`；格式版本由 codec 负责，身份由 `ProjectEntry.Unit.id` 负责。
- `sections` / `properties` 是有序 `List`，允许重复 section 名、重复 key、未知值；值保持原始字符串。
- `SectionId` / `PropertyId` 是**会话内稳定 ID**，不写盘；加载时生成，插入/删除/重排时保持。
- 重复 section 名/key 不能作为身份，因此节点 ID 是必要的。
- `withoutBlankProperties()` 在保存前移除 key 与 value 都为空的属性行。

### 3.4 ModInfo

```kotlin
data class ModInfo(
    val title: String = "",
    val description: String = "",
    val minVersion: ModVersion = ModVersion.All,
    val tags: List<String> = emptyList(),
    val thumbnail: String = "",
    val music: MusicInfo? = null,
    val id: String = "",
    val requiredMods: List<String> = emptyList(),
    val requiredModsMessage: String = "",
    val extras: List<IniEntry> = emptyList(),
) {
    data class MusicInfo(val sourceFolder: String = "", val playMusic: Boolean = false)
}

data class IniEntry(val section: String, val key: String, val value: String)
```

- 全部 `val` + `List`，不可变。
- `minVersion` 保留精确 wire 值（可含 patch）；`targetVersion` 派生为主线 `TargetVersion`，供编辑器与 lint 使用。
- `All` / 无 `minVersion` 在编辑器中按最新主线 1.16 处理，但不会自动改写 wire 值。
- `mod-info.txt` 的未知键保留到 `extras`，保存时回到对应 section 末尾。
- 注释与空行不保留。

## 4. 磁盘 JSON

```json
{
  "formatVersion": 2,
  "uuid": "fea1f6df-1bda-45a1-9666-66b2e3555a31",
  "sections": [
    { "name": "core", "properties": [{ "key": "name", "value": "tank" }] }
  ]
}
```

- 当前只接受 `formatVersion = 2`；其他值报 `L007`，成为 `UnloadedUnit`。
- 根/区段/属性允许未知字段；codec 放入对应 `extras` 并生成 `L005`，不静默丢弃。
- 文件路径不属于 JSON；`uuid` 是内容身份，由 codec 读出为 `UnitId`。
- `UnitJsonCodec.encode(id, document)` 写出 `formatVersion`、`uuid`、`sections` 与 `extras`。
- 未知字段诊断 `L005`；缺失/类型错误 `L000`/`L006`；版本不支持 `L007`。
- 完整规范见 [JSON-IR.md](./JSON-IR.md)。

## 5. 会话与同步

```kotlin
sealed interface DocumentKey {
    data class Unit(val id: UnitId) : DocumentKey
    data class File(val path: ProjectPath) : DocumentKey
}

data class WorkspaceState(
    val project: ModProject,
    val open: List<DocumentKey>,
    val active: DocumentKey?,
    val selectedPath: ProjectPath?,
    val textBuffers: Map<ProjectPath, String>,
    val revisions: Map<DocumentKey, Revision>,
    val save: SaveState,
    val issues: List<ProjectIssue>,
)

data class Revision(val current: Long, val saved: Long) {
    val dirty: Boolean get() = current != saved
}
```

- 单位/`mod-info` 内容只存在于 `project`；文本只存在于 `textBuffers`。
- 标签页只存 `DocumentKey`；标题、类型、脏点全部派生。
- 编辑经 `ProjectEditor.apply(project, command)` 生成新快照；编辑器不再持有全量 drafts。
- 每次编辑 `Revision.current++`；保存捕获 revision，成功后 `saved = max(saved, captured)`。保存期间的新编辑仍然 dirty。
- 单位重命名只改 `entries` 的 key；`DocumentKey.Unit` 不变，标签页/编辑状态零迁移。文本/资源重命名迁移 `DocumentKey.File` 与文本缓冲 key。

## 6. 保存规则

- 只写 dirty key 对应的文件：
  - Unit → `ProjectWriter.writeUnit(path, entry)`；
  - `mod-info` → `ProjectWriter.writeModInfo(info)`；
  - 文本 → `ProjectWriter.writeText(path, text)`。
- 同目录临时文件 + `ATOMIC_MOVE`；失败保留 dirty。
- 单位保存前执行 `withoutBlankProperties()`；不把空 key 写入 JSON/INI。
- 删除先移动到 `.removed` 备份，成功后才从模型移除。
- 导出前转换全部单位；存在 `UnloadedUnit` 或转换失败时整体失败，不留下半成品包。

## 7. 不变量

1. `entries` 的 key 唯一；单位 `UnitId` 在工程内唯一。
2. 每个 `units/**/*.json` 要么是 `Unit`，要么是 `UnloadedUnit`；不会从索引中消失。
3. `Unit` 的路径以 `units/` 开头；普通文件不能通过重命名变成单位。
4. `mod-info.txt` 在工程根使用规范名；未知键保留。
5. 所有磁盘写入按文件原子完成；内存快照只在磁盘操作成功后替换。
6. UI 不直接读写文件、不维护第二份文档内容。
