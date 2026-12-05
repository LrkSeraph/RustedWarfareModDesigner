# ModCore 现有模组导入规范（v2）

> 所属设计：[`README.md`](./README.md)
> JSON IR：[`JSON-IR.md`](./JSON-IR.md)
> 转换器：[`Converters.md`](./Converters.md)
> 实现：`ExistingModImporter` + 透明目录/`.rwmod` 读写后端。导入输出可直接被 JSON 工程层加载与打包；工程布局见 [`ProjectLayout.md`](./ProjectLayout.md)。

## 1. 目标

把来源结构不可控的现有 Rusted Warfare 模组，整理成设计器可以稳定使用的项目布局：

1. 递归扫描模组目录或 `.rwmod` zip 中的 `.ini`，全部解析为 JSON IR，并按来源目录树存放到 `units/<tree>/`。
2. 图片与音频集中存放到 `images/`、`audio/`（保持扁平），并改写 ini/template/mod-info 中的资源引用。
3. 重名/同路径文件使用内容 SHA-256 后缀，避免覆盖；相同内容只保留一份。
4. 根目录 `README.md` 作为附属工程文档原样复制，即使关闭 `copyOtherFiles`。
5. 不修改来源；目标（目录或 `.rwmod`）在成功前保持不存在，失败不留下半成品。

“混乱结构”包括但不限于：

- `.ini` 扁平放在根目录，或散落在任意子目录；
- 图片与 `.ini` 混在同一目录；
- 资源用相对路径、`ROOT:`、兼容的 `CORE:` 或 `SHADOW:` 前缀；
- 不同目录里的文件同名，或来源本身已经有树形 `units/`；
- `mod-info.txt` 缺失；
- `.template` / `all-units.template` 与单位 ini 混放。

## 2. 输出布局

```text
target/
├── mod-info.txt              # 复制；改写 thumbnail / sourceFolder
├── README.md                 # 可选；根 README 原样复制
├── units/
│   ├── <stem>.json           # 来源根目录的 ini
│   ├── <tree>/<stem>.json    # 来源 units/ 或其他目录树
│   └── <tree>/<stem>-<sha256>.json  # 仅当输出路径冲突时
├── images/
│   ├── <name>.<ext>
│   └── <name>-<sha256>.<ext>
├── audio/
│   ├── <name>.<ext>
│   └── <name>-<sha256>.<ext>
├── all-units.template        # 保持在根目录
├── templates/...             # 其余 .template 保持相对路径
└── ...                       # 其他文件保持相对路径
```

- `units/`、`images/`、`audio/` 总是创建，即使为空。
- 单位 JSON 保留来源目录树：`units/a/tank.ini` → `units/a/tank.json`，`common/base.ini` → `units/common/base.json`。
- 来源路径的第一个 `units/` 只剥离一次，避免出现 `units/units/...`。
- 图片与音频保持扁平，不复制来源目录结构；引用统一为 `ROOT:images/...`、`ROOT:audio/...`。
- JSON 文件的内容格式见 [`JSON-IR.md`](./JSON-IR.md)；路径不属于 JSON schema。
- 来源 `.ini` 不复制到目标；JSON 是设计器侧的持久化形态。
- `.template` 和其他非单位文件保留相对路径，避免破坏 `all-units.template`、着色器、字体等游戏侧资源。
- 导入输出是 `ProjectLoader.load` 的合法输入：`units/**/*.json` 直接加载，`images/`/`audio/`/模板由工程打包原样输出。
- 根 `README.md` 是附属文档，不属于单位/资源；子目录 README 仍按普通文件处理。
- 空目录不会单独创建；目录树由文件路径隐式保留。

## 3. 输入/输出容器

模组输入是标准 zip 压缩包，扩展名为 `.rwmod`；同时也支持普通目录，便于测试和本地编辑。

| 端点 | 支持形式 | 检测 |
|---|---|---|
| 输入 | 目录树 | `Files.isDirectory` |
| 输入 | `.rwmod` zip | 扩展名 `.rwmod`（忽略大小写） |
| 输出 | 目录树 | 目标不以 `.rwmod` 结尾 |
| 输出 | 归一化 `.rwmod` zip | 目标以 `.rwmod` 结尾 |

透明读写后端位于 `ModCore/src/jvmMain/kotlin/lrk/lib/mod_core/archive/`：

- `ModArchives.openReader(path)`：目录返回 `DirectoryArchiveReader`，`.rwmod` 返回 `ZipArchiveReader`。
- `ModArchives.openWriter(path)`：目录返回 `DirectoryArchiveWriter`，`.rwmod` 返回 `ZipArchiveWriter`。
- 导入器只依赖 `ModArchiveReader` / `ModArchiveWriter` 接口，不区分目录与 zip。
- zip 读取使用 `ZipFile` 随机访问，不把整个压缩包解压到临时目录；zip 写入使用 `ZipOutputStream`。
- 所有 entry 路径统一规范化为 `/` 分隔的相对路径；绝对路径、盘符、`..` 跳出根目录的 entry 会被拒绝。
- zip 中的目录 entry 会被忽略（目录由文件路径隐式建立）；重复规范化路径的 entry 会报错。
- 输出 `.rwmod` 包含 `units/`（含子目录 entry）、`images/`、`audio/` 目录 entry，以及 `mod-info.txt`、可选的根 `README.md`、模板和其他文件。

目标为 `.rwmod` 时，导入器先在目标父目录写临时 `.rwmod`，成功后原子移动；目标文件已存在则拒绝。目标为目录时，先写 staging 目录，成功后原子移动；目标已存在且非空则拒绝。

## 4. 递归扫描

目录来源使用 `Files.walk(source)`，zip 来源使用 `ZipFile` 的 entry 列表；两者都不跟随符号链接。

- 目录来源的符号链接记录 `I011` 警告并跳过。
- zip 来源没有符号链接语义，按普通 entry 读取。
- `.rwmod` 或目录中的 entry 路径都会经过安全规范化。

| 类型 | 判定 | 处理 |
|---|---|---|
| INI | 扩展名忽略大小写为 `ini` | 解析为 JSON |
| 图片 | 扩展名在 `imageExtensions` 中（默认 png/jpg/jpeg/webp/bmp） | 复制到 `images/` |
| 音频 | 扩展名在 `audioExtensions` 中（默认 ogg/wav/mp3） | 复制到 `audio/` |
| 模板 | 扩展名为 `template` | 保留相对路径，并改写资源引用 |
| 根 mod-info | 根目录下的 `mod-info.txt`（忽略大小写） | 改写后写到根目录 |
| 根 README | 根目录下的 `README.md`（忽略大小写） | 原样写到根目录的规范名 `README.md`；不受 `copyOtherFiles` 影响 |
| 其他 | 其余普通文件 | 按 `copyOtherFiles` 决定是否原样复制 |

- 目标不能等于来源，不能位于来源内部，也不能是来源的祖先。
- 来源中的嵌套 `mod-info.txt` / `README.md` 不当作根附属文档，按普通文件处理。
- 根目录 `mod-info.txt` 与 `README.md` 只在路径没有 `/` 时识别。
- 多个仅大小写不同的根 README 变体只复制第一个，并记录 `I014` 警告。

## 5. 命名与冲突

### 5.1 SHA-256

- 使用文件原始字节的 SHA-256，输出 64 位小写十六进制。
- INI 的哈希基于原始 `.ini` 字节（包含注释），不是规范化后的 JSON。
- 图片/音频的哈希基于二进制内容。

### 5.2 冲突规则

单位按“工程内完整输出路径（忽略大小写）”分组；图片/音频按“扁平后的 basename（忽略大小写）”分组。

| 分组大小 | 输出路径 |
|---:|---|
| 1 | 保留原 tree/stem 或 basename |
| >1 | 单位：在文件名 stem 后追加 `-<sha256>`，目录不变；资源：在扩展名前追加 |

示例：

```text
units/a/tank.ini        -> units/a/tank.json
units/b/tank.ini        -> units/b/tank.json
units/a/tank.ini + units/A/TANK.ini -> <同一忽略大小写路径>/<stem>-<sha256>.json
common/base.ini         -> units/common/base.json
art/a/body.png          -> images/body-<sha256-a>.png
art/b/body.png          -> images/body-<sha256-b>.png
audio/a/shoot.ogg       -> audio/shoot-<sha256-a>.ogg
```

说明：

- 不同目录下的同名单位不再冲突，树结构本身就是区分。
- 冲突组内 **所有** 文件都加后缀，而不是只给后出现的文件加；这样结果不依赖遍历顺序。
- 如果冲突组内两个文件内容完全相同，它们得到同一个输出名，只写一份，并记录 `I005`/`I006` 警告。
- 大小写不同的同路径文件也视为冲突；输出扩展名统一小写，避免 Windows 大小写不敏感文件系统上再次冲突。
- 单例路径冲突（例如两个不同目录名/文件名经安全字符替换后相同）同样按输出路径分组兜底。

## 6. 资源引用的解析

### 6.1 可识别的引用键

图片键（精确或模式）：

- `image`, `image_back`, `image_shield`, `image_wreak`, `image_turret`, `image_leg`,
  `image_foot`, `image_end`, `image_shadow`, `imageShadow`, `image_end_shadow`,
  `image_foot_shadow`, `image_middle`；
- `iconImage`, `iconExtraImage`, `icon_zoomed_out`, `icon_build`；
- `chargeEffectImage`；
- `beamImage`, `beamImageStart`, `beamImageEnd`, `beamImageStartRotated`,
  `beamImageEndRotated`；
- 以 `image_` 开头、以 `Image` 结尾，或同时以 `icon` 开头、`Image` 结尾的动态键。

音频键：

- `shoot_sound`；
- `soundOnAttackOrder`, `soundOnMoveOrder`, `soundOnNewSelection`, `soundOnDeath`；
- `playSoundAtUnit`, `playSoundGlobally`, `playSoundToPlayer`,
  `playSoundToPlayerOnQueue`, `alsoPlaySound`；
- 以 `soundOn` / `playSound` 开头的动态键。

不把 `hitSound` 当音频路径：它是布尔值。

### 6.2 前缀

| 前缀 | 处理 |
|---|---|
| `ROOT:` | 相对模组根解析；输出统一规范为 `ROOT:` |
| `CORE:` | 兼容前缀，按 `ROOT:` 处理 |
| `SHARED:` | 游戏内置资源，保持原样 |
| `CUSTOM:` | 同 ini 内的 effect 引用，保持原样 |
| `SHADOW:` | 图片修饰前缀；去掉后解析，输出时保留 `SHADOW:` |
| `NONE` / `AUTO` / `AUTO_ANIMATED` | 保持原样 |

### 6.3 候选路径

对相对路径（没有 `ROOT:`/`CORE:`）：

1. 当前 `.ini` / `.template` 所在目录 + 相对路径；
2. 模组根目录 + 相对路径；
3. 如果仍找不到，且整个模组中该 basename 唯一，则使用该唯一文件。

对 `ROOT:` / `CORE:`：只尝试模组根目录。所有候选都必须规范化后仍位于模组根内；`..` 跳出根目录、绝对路径、Windows 盘符路径一律不解析。

解析失败时：

- 如果值看起来像资源路径（带图片/音频扩展名或包含 `/`），记录 `I007`；
- 否则视为内置名称（如 `tank_firing`、`NONE`、`AUTO`），静默保留。

### 6.4 改写结果

- 图片：`ROOT:images/<newName>`；有 `SHADOW:` 时输出 `SHADOW:ROOT:images/<newName>`。
- 音频：`ROOT:audio/<newName>`。
- 音频列表按逗号拆分，逐个解析，再用 `, ` 连接；只有至少一个元素被改写时才替换原值。
- 音频音量后缀（例如 `meow.wav:0.5`）会保留，输出 `ROOT:audio/meow.wav:0.5`。
- 值内部的 `:`、`=`、`,`、`${...}`、`%{...}` 不做解释，只有识别为资源列表的音频字段才按逗号拆分。

## 7. `copyFrom` 与模板

### 7.1 单位 JSON 中的 `copyFrom`

`copyFrom` 是按文件引用的列表，逐项处理：

- 以 `.ini` 结尾：解析到来源 ini，改写为 `ROOT:units/<tree>/<canonical-stem>.ini`；
- 以 `.template` 结尾：解析到来源模板，改写为 `ROOT:<template-relative-path>`；
- 数字、区段名等非文件引用保持原样；
- 解析失败记录 `I009`，保留原值。

这里的 `<tree>/<canonical-stem>` 与 JSON 文件路径一致：没有冲突时保留来源树与原 stem，有冲突时 stem 带 SHA-256 后缀。将来 JSON → INI 导出时，单位文件应使用同一个 tree/canonical stem，`copyFrom` 才能继续指向正确文件。

### 7.2 `.template` 文件

- `.template` 文件不转 JSON，保留原相对路径。
- 逐行改写图片/音频键与 `copyFrom` 文件引用；注释、空行、未知键、`@define` 等保持原样。
- `all-units.template` 保持在模组根目录。

### 7.3 `mod-info.txt`

- 根 `[mod] thumbnail` 按图片引用解析并改写；
- `[music] sourceFolder` 在存在音频导入时改为 `audio`（因为所有音频已集中到 `audio/`）；
- 其他行、注释、未知字段保持不变；
- 缺少 `mod-info.txt` 时生成最小文件并记录 `I010`。

## 8. API

```kotlin
object ExistingModImporter {
    fun importMod(
        source: java.nio.file.Path,
        target: java.nio.file.Path,
        options: ImportOptions = ImportOptions()
    ): ExistingModImportResult
}

data class ImportOptions(
    val imageExtensions: Set<String> = setOf("png", "jpg", "jpeg", "webp", "bmp"),
    val audioExtensions: Set<String> = setOf("ogg", "wav", "mp3"),
    val copyOtherFiles: Boolean = true,
    val rewriteResourceReferences: Boolean = true,
    val uuidProvider: () -> String = { UUID.randomUUID().toString() }
)
```

`ExistingModImportResult`：

| 字段 | 说明 |
|---|---|
| `success` | 没有 `ERROR` 时为 true |
| `target` | 目标绝对路径 |
| `units` | 每个来源 ini 的 `ImportedUnit`（source、output、sha256、renamed、uuidGenerated、JSON） |
| `assets` | 每个来源图片/音频的 `ImportedAsset` |
| `copiedFiles` | 复制的模板 / mod-info / README / 其他文件相对路径（不含 units、images、audio） |
| `issues` | `ImportIssue` 列表，含 code/severity/message/source/line |

- `source` 可以是目录或 `.rwmod` 文件；`target` 可以是目录，或以 `.rwmod` 结尾的 zip 文件。
- `ImportedUnit.source` / `ImportedAsset.source` / `ImportIssue.source` 是归一化后的归档内路径，例如 `units/a/tank.ini`；不包含 `.rwmod` 文件名前缀。
- `uuidProvider` 只对缺少可用 `[comment_metadata] uuid` 的 ini 调用；测试应注入固定值或计数器。
- `rewriteResourceReferences = false` 时，单位 JSON、模板、mod-info 都不改写；README 始终按字节原样复制；文件仍然会被移动，调用方需自行处理引用。

## 9. 错误与原子性

| Code | Severity | 含义 |
|---|---|---|
| `I001` | ERROR | 来源不存在、不是目录，或不是可读的 `.rwmod` zip |
| `I002` | ERROR | 目标非法、位于来源内、已存在且非空/已存在归档、或父目录不存在 |
| `I003` | ERROR | 扫描/读写/提交阶段的 I/O 错误 |
| `I004` | ERROR | ini 不是合法 UTF-8 |
| `I005` | WARNING | 多个 ini 映射到同一个 JSON 输出路径；相同内容只写一次 |
| `I006` | WARNING | 多个资源映射到同一个输出；相同内容只写一次 |
| `I007` | WARNING | 资源引用无法解析 |
| `I009` | WARNING | `copyFrom` 文件引用无法解析 |
| `I010` | WARNING | 缺少 mod-info，已生成最小文件 |
| `I011` | WARNING | 跳过符号链接 |
| `I012` | WARNING | 其他文件的目标路径已被占用，跳过 |
| `I013` | WARNING | 模板/mod-info 不是合法 UTF-8，按字节复制 |
| `I014` | WARNING | 根目录存在多个 README.md 变体；只复制第一个 |

原子性：

1. 先完成扫描与全部 ini 解析；任何 ini 错误都不创建目标。
2. 目录目标：在目标父目录下创建临时 staging 目录；`.rwmod` 目标：创建临时 `.rwmod` 文件。
3. 所有输出通过 `ModArchiveWriter` 写入 staging。
4. 最后把 staging 原子移动为 `target`；目录目标已存在且为空时先删除空目录。
5. 失败时删除 staging（目录或临时 zip），不留下半成品。

## 10. 已知限制

- 不展开 `copyFrom` / `@copyFromSection` / `all-units.template`，只改写文件引用。
- 不校验导入后单位是否完整；linter 是独立阶段。
- 不解析动态值、effect 引用、`SHARED:`/`CUSTOM:` 资源。
- 不处理引用同一文件但写成不同路径且 basename 不唯一的歧义情况；此时保留原值并警告。
- 音频统一平铺到 `audio/`，会丢失原音乐目录层次；`sourceFolder` 因此改为 `audio`。
- 图片/音频扩展名集合可通过 `ImportOptions` 调整；默认只覆盖 Rusted Warfare 常用格式。
- 不复制来源 `.ini`，也不保留注释；注释丢失边界见 [`JSON-IR.md`](./JSON-IR.md)。
- 导入器本身是独立 API；其输出已由 `ModProject` 加载，并已接入 Compose UI 的工程打开/编辑流程。
- 导入器的 `.rwmod` 目标是归一化项目归档（含 JSON），不是可直接给游戏加载的 INI 模组；游戏侧包由 `ModProject.exportToZipOutputStream` 从 JSON 工程导出。
- 本导入器只识别 `.ini` 单位。把归一化 `.rwmod` 再次交给本导入器时不会读取其中的 `units/**/*.json`，项目重开应由 JSON 项目加载器负责。
- zip 内加密 entry、损坏 entry、重复规范化路径会失败；不做“修复压缩包”的尝试。
- Windows 不支持的 entry 名（`CON`/`NUL`/`COM1` 等设备名、结尾 `.`/空格、非法字符）按不安全路径拒绝，避免在 Windows 上写到一半才失败。
- 不自动剥离 zip 的顶层包装目录；`.rwmod` 应把 `mod-info.txt`、`units/` 等放在归档根。

## 11. 测试

`ModCore/src/jvmTest/kotlin/lrk/lib/mod_core/ExistingModImporterTest.kt` 覆盖：

- 嵌套/散落 ini 的递归扫描与 `units/<tree>/*.json` 树形存放；
- 不同目录同名单位不冲突、同路径大小写冲突时全部加 SHA-256；
- 根 `README.md` 在 `copyOtherFiles = false` 时仍复制；
- ini / 图片 / 音频重名时的 SHA-256 后缀；
- 相对路径、`ROOT:`、`CORE:`、`SHADOW:` 引用；
- 音频列表与音量后缀；
- `copyFrom` 的 `.ini` 与 `.template` 改写；
- `all-units.template`、普通 `.template`、`mod-info.txt` 的引用改写；
- 其他文件保留；
- 非空目标拒绝、解析失败不创建目标、缺失 mod-info 生成；
- `.rwmod` 输入导入到目录、`.rwmod` 输入导入到 `.rwmod` 输出；
- zip 路径穿越 entry 被拒绝。

另对 `docs/Mod/units` 语料（目录和 `.rwmod` 两种输入）做过人工冒烟：131 个 ini、277 个来源图片，去重后 272 个图片，0 个错误、7 个警告（5 个相同内容图片去重 `I006`、1 个来源缺失 `top.png` 的 `I007`、1 个缺少 `mod-info.txt` 的 `I010`）；`units/` 下保留来源目录层级，131 个 JSON 可递归找回。

工程层测试位于 `ModCore/src/jvmTest`：`ProjectIoTest` 覆盖加载/损坏单位/重复 UUID/单文件写/备份/导出/未加载单位；`ExistingModImporterTest` 覆盖目录导入、UUID 生成与非空目标。使用 `:ModCore:jvmTest` 运行。
