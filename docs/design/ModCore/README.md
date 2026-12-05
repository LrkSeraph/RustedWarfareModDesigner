# ModCore 设计

> 所属工程：[项目现状](../../status.md)
> 构建：[README.md](../../../README.md#构建与测试)
> 数据模型：[DataModel.md](./DataModel.md) · JSON：[JSON-IR.md](./JSON-IR.md) · 布局：[ProjectLayout.md](./ProjectLayout.md) · 渲染字段：[RenderFields.md](./RenderFields.md)

ModCore 是 KMP 核心库：单位以 JSON IR 持久化，导入/导出 `.rwmod` 时在边界转换为 `.ini`；GUI 只依赖纯模型与命令层。

## 1. 分层

```text
ModCore/src/
├── commonMain/kotlin/lrk/lib/mod_core/
│   ├── model/          ModProject, ProjectEntry, UnitDocument, ModInfo,
│   │                   ProjectPath, UnitId, ProjectIssue, ProjectFileKind
│   ├── wire/           UnitJsonCodec, ModInfoCodec, DecodedUnit, UnitJsonFactory
│   ├── edit/           ProjectEditor, UnitDocumentEditor
│   ├── file/           ProjectFileClassifier
│   ├── convert/        ConversionResult, INI <-> JSON
│   ├── lint/           JsonLintResult, ModUnitJsonLinter, UnitPropertyLinter
│   ├── preview/        UnitRenderCapabilities, UnitRenderInspector,
│   │                   UnitRenderFields, UnitDocumentMerger
│   └── util/           Uuids
├── jvmMain/kotlin/lrk/lib/mod_core/
│   ├── io/             ProjectLoader, ProjectWriter, ProjectExporter, ProjectStorage
│   ├── archive/        ModArchive
│   └── importer/       ExistingModImporter, ImportModels, ResourceReferences
├── commonTest/         模型、codec、editor、converter、linter 纯测试
└── jvmTest/            工程 IO、导入器、导出集成测试
```

`commonMain` 不依赖 `java.io`、`java.nio`、`java.util.zip`、`java.util.Locale`。所有文件与归档操作都在 `jvmMain`。

## 2. 数据流

```text
现有模组目录 / .rwmod
        │ ExistingModImporter
        ▼
工程目录
├── mod-info.txt
├── README.md
├── units/<tree>/<stem>.json     ← JSON IR v2
├── images/  audio/
└── templates/ ...
        │ ProjectLoader（全量索引）
        ▼
ProjectSession（唯一 WorkspaceState）
        │ ProjectEditor / UnitDocumentEditor
        ▼
ProjectWriter（单文件原子写）
ProjectExporter（JSON → INI + 资源）
        ▼
.rwmod
```

## 3. 设计决策

### D1. JSON 属性值一律是字符串

不把 `"700"` 变成数字，不把 `"true"` 变成布尔，不按逗号拆数组。值可能是 `700, gold=5`、`if self.ammo(lessThan=1)`、`#FFEEEE00`、`${newMoveSpeed}`、`%{...}` 或空字符串。类型解释由 linter/UI 按字段 schema 临时做，不写回 IR。

### D2. 区段和属性使用有序数组

```json
{
  "name": "core",
  "properties": [
    { "key": "price", "value": "700, gold=5" },
    { "key": "price", "value": "800, gold=5" }
  ]
}
```

JSON object 不保证重复键，且工具可能静默覆盖；数组能保留重复键和顺序。区段顺序、属性顺序是用户可见的写作结构。

### D3. 只存原始区段名

`turret_1`、`action_upgrade_2`、`future_section` 都作为原始 `name` 保存。运行时由 `ModUnitSectionKind.classify(name)` 推导单例/多例/未知；不保存派生的 `type`/`argument`，避免双写不一致。

### D4. 注释丢弃，`uuid` 提升

- 整行 `#`/`;` 注释丢弃；
- `[comment_*]` 区段丢弃；
- `[comment_metadata]` 的 `uuid` 提升到 JSON 根；
- 导出时只生成 `[comment_metadata] uuid: ...`，不生成易变的 `date`。

`uuid` 是应用身份，不能因为写在注释区段里而丢失。

### D5. Linter 非破坏性

不按白名单拒绝未知内容，不删除/重排/截断字段；只报告必要结构、单例重复、名称不可表示等问题。返回诊断，不抛异常、不自动修复。

### D6. 转换器不自动 lint

`UnitsIniToJsonConverter` 与 `JsonToUnitsIniConverter` 只做语法转换。编辑中的单位可能暂时不完整，片段/模板本来就不满足完整单位要求；是否 lint 由调用方决定。

### D7. 允许格式规范化，不允许内容截断

有损仅限注释与易变元数据（如 `date`）。空行、缩进、`=`/`:` 分隔符、行尾、BOM、属性首尾空格可以规范化；区段、键、值本身不得丢失或改写（值只做首尾 trim）。

### D8. `uuid` 必填

INI 导入优先使用 `[comment_metadata] uuid`；缺失则生成 UUID v4 并在报告中标记。JSON → INI 总是写出 `[comment_metadata] uuid`。不校验 UUID 字符串格式，保留原始身份。

### D9. wire 版本只接受 2

```json
{ "formatVersion": 2, "uuid": "...", "sections": [] }
```

- 当前只接受 `formatVersion = 2`；其他值报 `L007`，该单位进入 `UnloadedUnit`。
- 顶层没有 `format` 字段。
- 未知根/区段/属性字段保留在 `extras` 并产生 `L005`，不静默丢弃。
- 缺失必填字段报 `L006`，类型错误报 `L000`。
- 未来破坏性 wire 变更继续提升 `formatVersion`。

### D10. 节点 ID 不写盘

`SectionId`/`PropertyId` 只是会话内稳定 ID，用于 Compose 列表 key、焦点、diff 和撤销基础；不进入 JSON。字段类型与图片/音频可达性由 [Property-Linter](./Property-Linter.md) 在编辑器侧检查；LogicBoolean、枚举、跨引用仍留给后续。

## 4. 当前行为

- `ProjectLoader` 扫描工程并解析 `mod-info.txt` 与 `units/**/*.json`；失败单位变成 `UnloadedUnit`，仍在树中可见。
- `ProjectWriter` 按文件原子写；`ProjectExporter` 先把所有单位转 INI，再写 zip；存在 `UnloadedUnit` 时整体失败。
- `ProjectEditor` 纯 reducer 验证并生成新 `ModProject`；`UnitDocumentEditor` 保持节点 ID。
- `ProjectFileClassifier` 是树、导入器、打包共用的唯一分类规则。
- `ProjectSession` 负责 revision、dirty、增量保存与路径迁移；详见 [DataModel.md](./DataModel.md)。

## 5. 文档导航

1. [DataModel.md](./DataModel.md)
2. [JSON-IR.md](./JSON-IR.md)
3. [ProjectLayout.md](./ProjectLayout.md)
4. [Converters.md](./Converters.md)
5. [ExistingModImport.md](./ExistingModImport.md)
6. [JSON-Linter.md](./JSON-Linter.md)
7. [Property-Linter.md](./Property-Linter.md)
