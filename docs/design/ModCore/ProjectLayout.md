# ModCore 模组工程布局与打包规范（v2）

> 所属设计：[`README.md`](./README.md)
> JSON IR：[`JSON-IR.md`](./JSON-IR.md)
> 现有模组导入：[`ExistingModImport.md`](./ExistingModImport.md)

## 1. 范围

本文定义设计器“模组工程”的磁盘布局，以及打包为 `.rwmod` 时输出什么：

- 单位 JSON 可以放在 `units/` 下任意深度的子目录；
- 图片、音频等资源保持扁平目录；
- 工程根目录可以有一个 `README.md`，打包时原样附带；
- 工程以 JSON IR 作为单位的唯一持久化形态，导出 `.rwmod` 时才转回 `.ini`。

JSON IR v2 只描述单位内容，不保存文件路径；路径由工程/导入器决定。

## 2. 工程目录

```text
project/
├── mod-info.txt
├── README.md                    # 可选，附属工程文档
├── units/
│   ├── tank.json                # 工程单位（JSON IR）
│   ├── a/
│   │   └── b/
│   │       └── tank.json
│   └── ...
├── images/                      # 扁平资源
│   ├── body.png
│   └── body-<sha256>.png
├── audio/                       # 扁平资源
│   └── shoot.ogg
├── templates/...                # 模板保持相对路径
└── all-units.template
```

规则：

- `units/`、`images/`、`audio/` 总是存在（即使为空）。
- `units/` 下的目录树是工程结构的一部分，不能被“全部扁平化”覆盖。
- 图片、音频不跟随单位树；它们仍然统一放在 `images/`、`audio/`，引用使用 `ROOT:images/...`、`ROOT:audio/...`。
- `.template` 和 `all-units.template` 保留原相对路径，不进入 `units/` 树。
- 根目录 `README.md` 是可选的附属文档，不属于单位或游戏资源。
- `.ini` 不是工程的持久化单位格式；只有导入来源和最终 `.rwmod` 包使用 `.ini`。

## 3. 单位树

### 3.1 导入映射

来源 `units/` 下的子树直接映射到工程 `units/`：

| 来源路径 | 工程路径 |
|---|---|
| `units/tank.ini` | `units/tank.json` |
| `units/a/tank.ini` | `units/a/tank.json` |
| `units/a/b/tank.ini` | `units/a/b/tank.json` |
| `common/base.ini` | `units/common/base.json` |
| `tank.ini` | `units/tank.json` |

- 来源路径的第一个 `units` 目录只剥离一次，因此不会出现 `units/units/...`。
- 来源不在 `units/` 下的 ini，保留其相对目录并放到工程 `units/` 下。
- 每一级目录名和文件名都独立做安全字符替换；不把目录名合并进文件名。
- 目录层级用于组织单位，不改变 JSON IR；单位身份仍由根 `uuid` 决定。

### 3.2 路径冲突

冲突按“工程内完整输出路径（忽略大小写）”分组，而不是按 basename：

1. 如果多个来源 ini 映射到同一个 `<tree>/<stem>`，组内每个文件的 stem 都追加 `-<sha256>`。
2. 如果组内内容完全相同，它们得到同一个输出路径，只写一份，并产生 `I005` 警告。
3. 不同目录下的同名文件不算冲突。例如 `units/a/tank.ini` 与 `units/b/tank.ini` 分别输出到 `units/a/tank.json`、`units/b/tank.json`。
4. 只有大小写差异的路径（例如 `units/a/tank.ini` 与 `units/a/TANK.ini`）也视为冲突，避免 Windows 等大小写不敏感文件系统覆盖。

### 3.3 `copyFrom`

单位 JSON 中的 `copyFrom` 文件引用必须指向导出后的树形 INI 位置：

```text
来源：units/a/foo.ini  copyFrom: ROOT:units/common/base.ini
输出：units/a/foo.json  copyFrom: ROOT:units/common/base.ini
导出：units/a/foo.ini  copyFrom: ROOT:units/common/base.ini
```

如果 `foo.ini` 因路径冲突被重命名，引用也会使用带哈希的 canonical stem。JSON → INI 导出必须把单位写到同一个 `units/<tree>/<stem>.ini`，引用才能继续解析。

## 4. 工程模型与 IO

工程模型是不可变快照：

```kotlin
data class ModProject(
    val info: ModInfo,
    val entries: Map<ProjectPath, ProjectEntry>, // 路径只在这里出现
    val emptyDirectories: Set<ProjectPath> = emptySet(),
)

sealed interface ProjectEntry {
    data class Unit(val id: UnitId, val document: UnitDocument) : ProjectEntry
    data class UnloadedUnit(val issue: ProjectIssue) : ProjectEntry
    data object File : ProjectEntry
}
```

- `entries` 是树、导出、重命名、删除的唯一来源；`units`、`unitById`、`files`、`directories` 都是派生值。
- 单位身份是 `UnitId`，路径只是 key；重命名单位不改变身份，也不需要迁移已打开的标签页。
- 无法解析的单位变成 `ProjectEntry.UnloadedUnit`，仍在树中可见。
- `emptyDirectories` 保留没有文件、无法从路径派生的空目录。
- 工程根路径不属于 `ModProject`；它由 JVM IO 层和 GUI 会话持有，因此模型可放在 `commonMain`。

### 4.1 JVM IO API

| API | 行为 |
|---|---|
| `ProjectLoader.load(root)` | 扫描工程、解析 `mod-info.txt` 与 `units/**/*.json`；返回 `LoadedProject(root, project, issues)` |
| `ProjectWriter.writeUnit(path, unit)` | 单文件原子写单位 JSON |
| `ProjectWriter.writeModInfo(info)` | 单文件原子写 `mod-info.txt` |
| `ProjectWriter.writeText(path, text)` | 单文件原子写文本 |
| `ProjectWriter.move/backup/createDirectory` | 文件操作，失败不改内存模型 |
| `ProjectExporter.export(project, target)` | 单位转 `.ini`、写 `mod-info`、README 与资源；失败不留半成品 |
| `ProjectStorage` | 路径解析、UTF-8 读写、临时文件 + `ATOMIC_MOVE` |

规则：

- 加载对每个失败单位生成诊断（`P004` 路径非法、`P005` JSON 解码失败、`P006` 路径重复、`P007` UUID 重复、`P009` 读取失败），并把该路径变成 `UnloadedUnit`，不静默丢弃。
- 只加载 `.json`；发现遗留 `.ini` 且没有 JSON 单位时给出一次 `P008` 警告。遗留工程需通过 `ExistingModImporter` 迁移。
- 保存是**按文件增量**的：GUI 会话只写 dirty 的单位/`mod-info`/文本，不再全量重写工程。
- 重命名单位只改变 `entries` 的 key；JSON 内容与 UUID 不变，不需要重写 JSON。
- 删除文件/目录先移动到 `.removed` 备份，成功后才从模型移除。
- 工程路径由 `ProjectPath` 类型保证：相对、`/` 分隔、拒绝绝对路径、盘符与 `..` 跳出；每个 segment 还拒绝 Windows 非法字符、结尾 `.`/空格与 `CON`/`NUL`/`COM1` 等设备名。
- 路径比较与冲突检测一律忽略大小写，写入磁盘时保留模型中的大小写；仅大小写重命名在 Windows 上通过临时文件完成。

## 5. `README.md`

### 5.1 工程侧

- 工程根目录的 `README.md` 是可选附属文档，读取时大小写不敏感。
- 它在 `entries` 中是普通 `ProjectEntry.File`；导出时以规范名 `README.md` 写到归档根部。
- 只有根目录的 README 参与附属文档逻辑；子目录 README 作为普通资源打包。

### 5.2 导入侧

- 来源根目录的 README（大小写不敏感）导入为工程根 `README.md`，不受 `copyOtherFiles` 影响。
- 多个仅大小写不同的根 README 只复制第一个，产生 `I014` 警告。
- 子目录 README 不提升到根目录。

## 6. 打包内容

`ProjectExporter` 输出：

- `mod-info.txt`（由 `ModInfoCodec` 从 `project.info` 重新编码）；
- 可选的根 `README.md`（规范名）；
- `units/**/*.ini`（由 `UnitDocument` 逐个转换，保留树形路径）；
- `entries` 中除 `units/`、`mod-info.txt`、根 README 之外的资源文件，保持相对路径。

排除规则：

- `units/` 下的 `.json` 不进入包；只写转换后的 `.ini`。
- 根 `mod-info.txt` 和根 README 由专门逻辑写入，不重复打包。
- 任何 `.rwmod`/`.zip` 文件不进入包，避免把正在写出的归档自身读入。
- 隐藏文件/目录（以 `.` 开头）、`build/`、`node_modules/`、`out/`、`*.removed` 不进入工程索引，也不打包。
- 大小写不敏感的重复 entry 直接报错。

失败策略：

- 任一单位转换失败时整体导出失败，目标不会留下半成品包。
- 存在 `UnloadedUnit` 时导出失败并列出路径；先修复或删除损坏单位。
- 摘要/entry 重复/路径非法时失败。

## 7. 诊断

| Code | 严重性 | 含义 |
|---|---|---|
| `P001` | ERROR | 工程目录不存在或不是目录 |
| `P002` | ERROR | `mod-info.txt` 解析失败 |
| `P003` | WARNING | 缺少 `mod-info.txt` |
| `P004` | ERROR | 工程路径非法 |
| `P005` | ERROR | 单位 JSON 解码失败 |
| `P006` | ERROR | 路径重复（忽略大小写） |
| `P007` | ERROR | 单位 UUID 重复 |
| `P008` | WARNING | 遗留 `.ini` 单位，未加载 |
| `P009` | ERROR | 单位文件读取失败 |
| `P010` | ERROR | 重命名目标冲突 |
| `P011` | ERROR | 对未加载单位执行文档替换 |
| `P012` | ERROR | 非法工程命令 |
| `P013` | ERROR | 重命名会改变单位/普通文件类型或让单位离开 `units/` |

JSON 结构/必要字段诊断见 [`JSON-Linter.md`](./JSON-Linter.md)；导入器诊断见 [`ExistingModImport.md`](./ExistingModImport.md)。

## 8. 已知限制

- 不自动迁移遗留 `.ini` 工程；需要先运行导入器。
- 外部文件改动需要显式 Refresh；dirty 文件刷新时要求先保存。
- 空目录由 `emptyDirectories` 显式保留，但外部新建的空目录也要 Refresh 才进入模型。
- `mod-info.txt` 的注释/空行仍不保留；未知键会保留到 `extras` 并回写。
- 不做字段类型、LogicBoolean、枚举、版本兼容、跨引用与资源存在性校验。
- 打包不展开 `.template`/`copyFrom`，只保证路径和引用可被游戏解析。

## 9. 构建

`ModCore` 已改为 Kotlin Multiplatform（当前 `jvm()` target）：

```bash
./gradlew :ModCore:jvmTest
./gradlew :composeApp:desktopTest
./gradlew build
```

`commonMain` 不依赖 `java.io`/`java.nio`；IO、归档、导入器位于 `jvmMain`。
