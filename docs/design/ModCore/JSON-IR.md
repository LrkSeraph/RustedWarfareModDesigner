# ModCore JSON IR 规范

> 所属设计：[README.md](./README.md) · [DataModel.md](./DataModel.md)
> 代码：`ModCore/src/commonMain/kotlin/lrk/lib/mod_core/{model,wire}/`

## 1. 目的与保证

JSON IR 是单位 `.ini` 在设计器内部的规范中间表示，服务于导入、GUI 编辑、lint、增量保存和导出。

核心保证：

1. **内容保留**：除注释外，不丢失区段、键、值。
2. **顺序保留**：区段顺序、属性顺序原样保留。
3. **重复保留**：同一区段的重复键、重复区段不合并。
4. **未知保留**：未知区段、未知属性、未知值原样保留。
5. **值不解释**：值始终是字符串，不拆逗号、不转数字/布尔、不解析表达式。
6. **未知 JSON 字段保留**：不认识的根/区段/属性字段进入 `extras` 并产生 `L005`，而不是丢弃或拒绝整个文件。

唯一允许的内容损失是注释与易变元数据（`date`、`comment_*` 区段）。

## 2. 磁盘格式

```json
{
  "formatVersion": 2,
  "uuid": "fea1f6df-1bda-45a1-9666-66b2e3555a31",
  "sections": [
    {
      "name": "core",
      "properties": [
        { "key": "name", "value": "tank" },
        { "key": "price", "value": "700, gold=5" }
      ]
    },
    {
      "name": "turret_1",
      "properties": [
        { "key": "x", "value": "0" },
        { "key": "y", "value": "0" }
      ]
    }
  ]
}
```

### 2.1 顶层

| 字段 | 类型 | 必填 | 说明 |
|---|---|---:|---|
| `formatVersion` | integer | 是 | 当前为 `2`；其他值报 `L007` |
| `uuid` | string | 是 | 单位身份；非空；不校验 UUID 字符串格式 |
| `sections` | array | 是 | 有序区段数组，可以为空 |

- 顶层没有 `format` 字段：文件位于 `units/` 下且 schema 由 `formatVersion` 标识。
- 顶层未知字段保留在 `UnitDocument.extras`，并产生 `L005`。
- 文件使用 UTF-8、无 BOM、推荐 2 空格缩进；缩进不影响语义。
- 不支持的 `formatVersion` 使该单位成为 `UnloadedUnit`。

### 2.2 区段

| 字段 | 类型 | 必填 | 说明 |
|---|---|---:|---|
| `name` | string | 是 | 方括号内的原始名称，如 `core`、`turret_1`、`future_section` |
| `properties` | array | 是 | 有序属性数组，可以为空 |

- `name` 非空、无首尾空白、不含 `[`、`]`、CR/LF；不得以 `comment_` 开头。
- 不保存派生的 `type`/`argument`；需要时由 `ModUnitSectionKind.classify(name)` 计算。
- 同名区段允许重复；由 linter 判断是否合法。
- 区段未知字段保留在 `UnitSection.extras`。

### 2.3 属性

| 字段 | 类型 | 必填 | 说明 |
|---|---|---:|---|
| `key` | string | 是 | 分隔符前的键，去除首尾空白，保留内部空格 |
| `value` | string | 是 | 分隔符后的原始值，去除首尾空白，允许空字符串 |

- `key` 非空，不含 `:`、`=`、CR/LF，不以 `#`、`;`、`[` 开头。
- `value` 允许 `:`、`=`、逗号、`#`、制表符、`${...}`、`%{...}`。
- 属性未知字段保留在 `UnitProperty.extras`。

## 3. 运行时模型

```kotlin
data class UnitDocument(
    val sections: List<UnitSection>,
    val extras: Map<String, JsonElement> = emptyMap(),
)

data class UnitSection(
    val id: SectionId,                 // 会话内稳定 ID，不写盘
    val name: String,
    val properties: List<UnitProperty>,
    val extras: Map<String, JsonElement> = emptyMap(),
)

data class UnitProperty(
    val id: PropertyId,                // 会话内稳定 ID，不写盘
    val key: String,
    val value: String,
    val extras: Map<String, JsonElement> = emptyMap(),
)

data class DecodedUnit(val id: UnitId, val document: UnitDocument)
```

- `UnitDocument` 不包含 `uuid`、`formatVersion`：身份在 `DecodedUnit.id`/`ProjectEntry.Unit.id`，版本由 codec 处理。
- `SectionId`/`PropertyId` 用于 Compose 列表 key、焦点保持、精确 diff 和后续撤销/重做；加载时生成，编辑时保持，不持久化。
- 重复区段名/重复 key 不能作为身份，因此节点 ID 是必要的。

## 4. 路径与身份

- JSON 只描述内容，不包含文件路径。
- 单位身份是根 `uuid`；移动/重命名 JSON 文件不改变身份。
- 工程路径是类型化的 `ProjectPath`，包含 `units/` 前缀，例如 `units/a/tank.json`。
- `copyFrom` 引用导出后的 INI 路径，例如 `ROOT:units/a/tank.ini`，与 JSON 树位置一致。

## 5. 编解码 API

```kotlin
object UnitJsonCodec {
    const val FORMAT_VERSION = 2
    fun encode(id: UnitId, document: UnitDocument): String
    fun decode(text: String): UnitDecodeResult
}

sealed interface UnitDecodeResult {
    data class Success(val unit: DecodedUnit, val issues: List<UnitJsonIssue>) : UnitDecodeResult
    data class Failure(val issues: List<UnitJsonIssue>) : UnitDecodeResult
}
```

- 未知字段 → `Success` + `L005` 诊断，字段保留。
- 缺失必填字段 → `Failure` `L006`。
- 类型错误 → `Failure` `L000`。
- 不支持的 `formatVersion` → `Failure` `L007`。
- 解码成功后由 `ProjectLoader` 决定是否把 `Failure` 变成 `ProjectEntry.UnloadedUnit`。

## 6. 诊断码

| Code | 级别 | 含义 |
|---|---|---|
| `L000` | ERROR | JSON 结构/类型错误 |
| `L003` | ERROR | `uuid` 为空 |
| `L004` | ERROR | `uuid` 含 CR/LF |
| `L005` | WARNING | 未知字段，已保留 |
| `L006` | ERROR | 缺少必填字段 |
| `L007` | ERROR | 不支持的 `formatVersion` |
| `L010`/`L011` | ERROR | 区段名为空/不可表示 |
| `L012` | ERROR | 多例区段缺少名称后缀 |
| `L013` | ERROR | 单例区段重复 |
| `L014` | ERROR | 出现 `comment_*` 区段 |
| `L020` | ERROR | 缺少必要区段 |
| `L021` | ERROR | 缺少必要属性 |
| `L022` | WARNING | 必要属性为空 |
| `L023` | ERROR | projectile 缺少伤害字段 |
| `L030`/`L031`/`L032` | ERROR | 属性 key/value 不可表示 |

## 7. 有损边界

允许规范化：空行、缩进、`:`/`=` 分隔符、行尾、BOM、首尾空格。

不允许改变：区段名、属性键、属性值（除首尾 trim）、区段/属性顺序、重复项。

唯一丢失：整行注释、`[comment_*]` 区段、`[comment_metadata]` 中除 `uuid` 以外的内容，以及未保留的 `date`。

## 8. 版本策略

- 当前 `formatVersion = 2`；只接受该版本。
- 未来破坏性 wire 变更提升 `formatVersion`，并在 `UnitJsonCodec` 中决定读取/拒绝策略。
- 内部 Kotlin API 允许继续破坏；磁盘格式版本与代码版本解耦。
