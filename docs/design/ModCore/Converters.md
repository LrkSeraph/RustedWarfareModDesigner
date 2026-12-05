# ModCore 双向 Converter 规范

> 所属设计：[`README.md`](./README.md)
> JSON IR：[`JSON-IR.md`](./JSON-IR.md)
> Linter：[`JSON-Linter.md`](./JSON-Linter.md)
> 转换器：`ModCore/src/commonMain/kotlin/lrk/lib/mod_core/convert/`；单位类型为 `DecodedUnit(id, document)`。

## 1. 目标

实现两个职责单一、方向相反的转换器：

| 转换器 | 输入 | 输出 |
|---|---|---|
| `UnitsIniToJsonConverter` | units `.ini` 文本 | `DecodedUnit` |
| `JsonToUnitsIniConverter` | `DecodedUnit` | units `.ini` 文本 |

设计原则：

1. **不自动 lint**：转换器只做语法转换；完整性校验由 `ModUnitJsonLinter` 单独完成。
2. **不按白名单过滤**：JSON → INI 输出所有区段/属性，未知内容原样写回。
3. **不排序、不去重**：保持 JSON 中的区段顺序、属性顺序、重复键。
4. **失败不产出半成品**：只要存在结构错误，就返回 `Failure`，不返回部分 JSON/INI。
5. **无状态、可测试**：不读写文件、不依赖全局配置；文件/编码处理由调用方负责。缺失 `uuid` 时的生成是唯一非确定性来源，实现允许注入 UUID provider。
6. **内容损失仅限注释与易变元数据**：注释、`[comment_*]`、易变元数据（如 `date`）不进入 IR；其余内容不得丢失。

## 2. 数据流

```text
units .ini
    │
    │ UnitsIniToJsonConverter
    ▼
DecodedUnit ──────► ModUnitJsonLinter（独立、可选、非破坏性）
    │
    │ JsonToUnitsIniConverter
    ▼
units .ini
```

- 导入和导出都可以独立调用。
- Linter 不是转换管线的一环；UI 可以在编辑时随时调用。
- `ModProject` 负责文件/项目层编排，不直接拼 INI 字符串。

## 3. 公共结果模型

```kotlin
enum class ConversionSeverity { ERROR, WARNING }

data class ConversionIssue(
    val code: String,
    val severity: ConversionSeverity,
    val message: String,
    val line: Int? = null,      // INI 输入：1-based 行号
    val path: String? = null    // JSON 输入：JSON Pointer
)

data class ConversionReport(
    val commentLinesDropped: Int = 0,
    val commentSectionsDropped: Int = 0,
    val metadataSectionsSeen: Int = 0,
    val uuidGenerated: Boolean = false,
    val warnings: List<ConversionIssue> = emptyList()
)

sealed interface ConversionResult<out T> {
    data class Success<T>(
        val value: T,
        val report: ConversionReport = ConversionReport()
    ) : ConversionResult<T>

    data class Failure(
        val issues: List<ConversionIssue>
    ) : ConversionResult<Nothing>
}
```

约定：

- `Failure.issues` 只包含 `ERROR`；`Success.report.warnings` 包含 `WARNING`。
- 不使用异常表达“输入不合法”；只有真正的程序错误（如 OOM）才抛出。
- `line` 与 `path` 至少有一个可用于定位；不要只返回一句字符串。

## 4. `UnitsIniToJsonConverter`：INI → JSON

### 4.1 API

```kotlin
object UnitsIniToJsonConverter {
    fun convert(
        ini: String,
        uuidProvider: () -> String = { UUID.randomUUID().toString() }
    ): ConversionResult<DecodedUnit>
}
```

`uuidProvider` 仅在没有可用 `[comment_metadata] uuid` 时调用；测试可注入固定值，使转换结果确定。若实现选择不带该参数，测试时应忽略/替换生成的 `uuid` 再比较。

当前只接受 `String`；文件读取、编码探测、路径 API 留到后续。

### 4.2 解析算法

按行处理，行号从 1 开始：

1. 如果输入以 UTF-8 BOM 开头，去掉 BOM。
2. 按 `\r\n`、`\n`、`\r` 切分为行。
3. 对每一行：
   1. `trimmed = line.trim()`。
   2. `trimmed` 为空：跳过。
   3. 如果当前处于**注释跳过模式**或**元数据模式**：
      - `trimmed` 以 `[` 开头且以 `]` 结尾：按区段头处理，结束当前模式。
      - 否则：按注释文本处理。注释跳过模式直接忽略；元数据模式尝试提取 `uuid`，不满足属性行格式的内容忽略。
   4. 普通模式：
      - `trimmed` 以 `#` 或 `;` 开头：整行注释，计数并跳过。
      - `trimmed` 以 `[` 开头：进入区段头处理；不以 `]` 结尾 → `C001`。
      - 否则：进入属性行处理。

#### 区段头

- 普通模式下，任何 `trimmed` 以 `[` 开头的行都进入区段头处理；注释/元数据模式下，只有同时以 `]` 结尾的行才进入。
- 合法形式：`trimmed` 以 `[` 开头且以 `]` 结尾。
- 普通模式下的不合法：
  - 没有以 `]` 结尾（例如 `[core`、`[core] # note`）→ `C001 MALFORMED_SECTION_HEADER`；不支持行内区段注释。
- 注释/元数据模式下，未闭合的 `[` 行按注释文本忽略，不报错。
- 取 `inner = trimmed.substring(1, trimmed.length - 1).trim()`。
- `inner` 为空 → `C005 EMPTY_SECTION_NAME`。
- `inner` 含 `[`、`]`、CR、LF → `C006 INVALID_SECTION_NAME`。
- 先结束当前区段/模式，再按 `inner` 决定新模式：

| `inner` | 模式 | 行为 |
|---|---|---|
| 精确 `comment_metadata` | 元数据模式 | 只提取 `uuid`，其余行忽略 |
| 以 `comment_` 开头 | 注释跳过模式 | 丢弃该区段及后续内容，直到下一个区段头 |
| 其他 | 普通模式 | 新建 `UnitSection(name = inner)`，后续属性写入 |

注意：

- `comment_` 判断先于其他前缀；`[comment_action_old]` 是注释区段。
- 注释跳过模式在遇到下一行“以 `[` 开头且以 `]` 结尾”的区段头时结束；如果注释文本里出现完整的 `[xxx]` 行，会被当作新区段头。这是 INI 文本格式的固有限制，文档中明确；未闭合的 `[xxx` 行按注释文本忽略。
- `[comment_metadata]` 也是注释区段，但额外提取 `uuid`；其内部不符合 `key: value` 的行直接忽略，不报错。

#### 属性行

- 注释跳过模式：整行忽略。
- 元数据模式：
  - 尝试按属性行解析；如果无分隔符，忽略（当作注释文本）。
  - 如果键为 `uuid`，记录值；其他键忽略。
  - `uuid` 出现多次（包括空值）：最后一个非空值生效；只要出现次数大于 1，就产生 `C012 DUPLICATE_METADATA_UUID` 警告。
  - 存在 `uuid` 键但所有值都为空：视为未提供，产生 `C013 EMPTY_METADATA_UUID` 警告，后续生成。
- 普通模式：
  - 没有当前区段 → `C002 PROPERTY_OUTSIDE_SECTION`。
  - 找第一个 `:` 和第一个 `=`，取出现位置更早的那个作为分隔符；都不存在 → `C003 MALFORMED_PROPERTY_LINE`。
  - `key = 分隔符前.trim()`；`value = 分隔符后.trim()`。
  - `key` 为空 → `C004 EMPTY_PROPERTY_KEY`。
  - 追加 `UnitProperty(key, value)`。
  - 允许重复键、空值、值内包含 `:`/`=`/`,`/`#`/`${...}`/`%{...}`。

#### UUID

- 优先使用 `[comment_metadata]` 中最后一个非空 `uuid`。
- 没有可用 `uuid` 时生成 UUID v4，并在报告中标记 `uuidGenerated = true`。
- 不校验 UUID 字符串格式；原样保存。
- 元数据区段出现次数计入 `metadataSectionsSeen`。

### 4.3 错误处理

- 收集所有可发现的错误，不遇到第一个错误就停；但最终只要存在错误，就返回 `Failure`，**不返回部分 JSON**。
- 错误不阻止继续扫描后续行，以便一次报告多个问题。
- 注释区段中的任意文本（包括未闭合的 `[` 行）不产生错误；但完整的 `[name]` 行仍会被当作区段头。
- 空输入是合法的语法输入：返回 `sections = []` 的 JSON，由 linter 决定是否缺少必要区段。

### 4.4 报告

`ConversionReport` 统计：

- `commentLinesDropped`：整行 `#`/`;` 注释数量。
- `commentSectionsDropped`：`[comment_*]` 区段数量（不含 `comment_metadata`）。
- `metadataSectionsSeen`：`[comment_metadata]` 出现次数。
- `uuidGenerated`：是否生成 UUID。
- `warnings`：`C012`、`C013` 等非致命问题。

### 4.5 示例

输入：

```ini
[core]
name: scout
price: 700, gold=5
@memory fish:unit
@memory bullets:number[]

[graphics]
image: base.png

[attack]
canAttack: true
canAttackFlyingUnits: true
canAttackLandUnits: true
canAttackUnderwaterUnits: false

[movement]
movementType: LAND

[comment_metadata]
uuid: fea1f6df-1bda-45a1-9666-66b2e3555a31
```

输出（省略格式化缩进）：

```json
{
  "formatVersion": 2,
  "uuid": "fea1f6df-1bda-45a1-9666-66b2e3555a31",
  "sections": [
    { "name": "core", "properties": [
      { "key": "name", "value": "scout" },
      { "key": "price", "value": "700, gold=5" },
      { "key": "@memory fish", "value": "unit" },
      { "key": "@memory bullets", "value": "number[]" }
    ] },
    { "name": "graphics", "properties": [
      { "key": "image", "value": "base.png" }
    ] },
    { "name": "attack", "properties": [
      { "key": "canAttack", "value": "true" },
      { "key": "canAttackFlyingUnits", "value": "true" },
      { "key": "canAttackLandUnits", "value": "true" },
      { "key": "canAttackUnderwaterUnits", "value": "false" }
    ] },
    { "name": "movement", "properties": [
      { "key": "movementType", "value": "LAND" }
    ] }
  ]
}
```

注意：

- `[comment_metadata]` 不在 `sections` 中，`uuid` 提升到根。
- `price` 仍是字符串，不拆成 `["700", "gold=5"]`。
- `@memory fish:unit` 按第一个 `:` 切分：键是 `@memory fish`，值是 `unit`；`@memory bullets:number[]` 同理。转换器不做 `@memory` 特殊语义。导出时统一为 `@memory fish: unit`，这是分隔符后空格的规范化，键和值不变。

## 5. `JsonToUnitsIniConverter`：JSON → INI

### 5.1 API

```kotlin
object JsonToUnitsIniConverter {
    fun convert(unit: DecodedUnit): ConversionResult<String>
}
```

### 5.2 校验

输出前先按 §5.3 做最小规范化（trim），再按下表验证“可表示性”；收集所有错误，存在错误则返回 `Failure`，不输出部分文本。

| 检查 | 错误码 |
|---|---|
| `uuid` 去除首尾空白后非空 | `C010 MISSING_UUID` |
| 区段 `name` 非空 | `C005 EMPTY_SECTION_NAME` |
| 区段 `name` 不含 `[`、`]`、CR、LF | `C006 INVALID_SECTION_NAME` |
| 区段 `name` 不以 `comment_` 开头 | `C014 COMMENT_SECTION_NOT_SUPPORTED` |
| 属性 `key` 非空 | `C004 EMPTY_PROPERTY_KEY` |
| 属性 `key` 不含 `:`、`=`、CR、LF | `C007 INVALID_PROPERTY_KEY` |
| 属性 `key` 不以 `#`、`;`、`[` 开头 | `C007 INVALID_PROPERTY_KEY` |
| 属性 `value` 不含 CR、LF | `C008 VALUE_CONTAINS_NEWLINE` |
| `uuid` 不含 CR、LF | `C008 VALUE_CONTAINS_NEWLINE` |

说明：

- 属性键以 `#`/`;` 开头时，导出的行会被重新解析为注释；以 `[` 开头时会被当成区段头。因此必须在导出前拒绝，否则往返会丢内容。
- 区段名以 `comment_` 开头时，导出后会被重新解析为注释并丢弃；因此规范 JSON 不允许包含注释区段。注释只存在于导入侧；`JsonToUnitsIniConverter` 生成的 `[comment_metadata]` 是唯一例外，且由转换器自己写出，不属于 `sections`。
- `uuid` 作为 `[comment_metadata]` 的值写出，必须单行。

### 5.3 规范化

为兼容手工编辑的 JSON，转换器在输出前先做最小规范化，并产生 `C015 WHITESPACE_NORMALIZED` 警告；规范化在 §5.2 校验之前执行：

- `uuid.trim()`
- `section.name.trim()`
- `property.key.trim()`
- `property.value.trim()`（空字符串仍是空字符串）

这只影响首尾空白，不改变内部字符。规范 JSON 本身应已满足这些不变量，因此对规范 JSON 不会产生警告。

### 5.4 输出格式

按 JSON 中的顺序输出：

```ini
[core]
name: scout
price: 700, gold=5
@memory fish: unit
@memory bullets: number[]

[graphics]
image: base.png

[comment_metadata]
uuid: fea1f6df-1bda-45a1-9666-66b2e3555a31
```

规则：

1. 区段头：`[name]`，不缩进。
2. 属性：`key: value`；值为空时输出 `key:`。
3. 每个区段之后一个空行。
4. 元数据区段统一放在所有单位区段之后：
   ```ini
   [comment_metadata]
   uuid: <uuid>
   ```
5. 不输出 `date`。
6. 不排序、不去重、不按字段白名单过滤。
7. 输出以 LF 结尾；无 BOM。
8. 如果 `sections` 为空，仍然输出元数据区段（linter 会报告缺少必要区段）。

### 5.5 错误处理

- 先全量校验，再输出；任何 `ERROR` 都返回 `Failure`，不返回部分字符串。
- 警告不阻塞输出；`Success.report.warnings` 中返回。
- 转换器不调用 linter；缺少必要区段/属性仍可导出。

## 6. 错误码

| Code | Severity | 方向 | 含义 |
|---|---|---|---|
| `C001` | ERROR | INI → JSON | 区段头格式错误（缺 `]` 或 `]` 后有文本） |
| `C002` | ERROR | INI → JSON | 属性行出现在任何区段之前 |
| `C003` | ERROR | INI → JSON | 属性行没有 `:` 或 `=` |
| `C004` | ERROR | 双向 | 属性键为空 |
| `C005` | ERROR | 双向 | 区段名为空 |
| `C006` | ERROR | 双向 | 区段名含 `[`、`]` 或换行 |
| `C007` | ERROR | JSON → INI | 属性键含 `:`/`=`/换行，或以 `#`/`;`/`[` 开头 |
| `C008` | ERROR | JSON → INI | 属性值或 `uuid` 含换行 |
| `C010` | ERROR | JSON → INI | 缺少非空 `uuid` |
| `C012` | WARNING | INI → JSON | 多个 `[comment_metadata] uuid`；最后一个非空值生效 |
| `C013` | WARNING | INI → JSON | 元数据中的 `uuid` 为空；生成新 UUID |
| `C014` | ERROR | JSON → INI | JSON 中包含 `comment_*` 区段 |
| `C015` | WARNING | JSON → INI | 首尾空白被规范化 |
| `C016` | ERROR | 预留 | 输入不是合法 UTF-8（后续 Path/ByteArray API） |

## 7. 往返契约

为便于书写，下面用 `I2J` 表示 `UnitsIniToJsonConverter.convert`，用 `J2I` 表示 `JsonToUnitsIniConverter.convert`。所有等式都只在每一步返回 `Success` 时比较其 `value`；任一步返回 `Failure` 时契约不适用。

### 7.1 JSON → INI → JSON

对**规范 JSON**（见 [`JSON-IR.md`](./JSON-IR.md) §7）：

```text
J2I(unit) 为 Success 时：
  I2J(J2I(unit).value) 也为 Success，且其 value 与 unit 深度相等
```

即：

- `formatVersion`、`uuid` 不变；
- `sections` 的数量、顺序、名称不变；
- 每个区段的 `properties` 数量、顺序、键、值不变；
- 重复键仍在原位置；
- 不新增/删除区段（元数据区段在导入时被提升回 `uuid`，不进入 `sections`）。

前提：

- JSON 不含 `comment_*` 区段；
- 名称/键/值满足可表示性约束；
- 值为规范形式（无首尾空白、无换行）。

### 7.2 INI → JSON → INI

对任意可解析的 INI：

```text
I2J(ini) 为 Success 时：
  J2I(I2J(ini).value) 也为 Success，且其 value 等于 规范化(ini)
```

其中 `规范化(ini)` 的规则是：

- 删除整行 `#`/`;` 注释；
- 删除 `[comment_*]` 区段（`comment_metadata` 的 `uuid` 保留并移到文件末尾）；
- 忽略输入空行和缩进；输出区段之间一个空行；
- 分隔符统一为 `:`，冒号后一个空格；
- 键、值、区段名去除首尾空白；
- 区段顺序、属性顺序、重复键保持不变；
- 未知区段/属性原样保留；
- 输出 LF、无 BOM、以 LF 结尾；
- 如果原 INI 没有 `[comment_metadata]`，输出会新增一个只含 `uuid` 的元数据区段。

差异仅限：

- 注释和 `date` 等易变元数据；
- 格式规范化（空行、缩进、分隔符、首尾空白、行尾、BOM）；
- 元数据区段的位置和存在性。

不允许的差异：

- 丢失任何非注释区段；
- 丢失任何属性键/值；
- 改变顺序；
- 合并重复键；
- 改写值内部的逗号、`=`、`${...}`、`%{...}`、`#RRGGBB` 等。

## 8. 边界案例

| 输入/场景 | 行为 |
|---|---|
| `[comment_test]` 内含任意文本、空行、无冒号的行 | 整段跳过；不报错 |
| `[comment_action_old]` | 按注释区段跳过，不按 `action_` 解析 |
| 注释文本中出现 `[action_real]` | 该行会被当作新区段头，结束注释模式 |
| 注释文本中出现未闭合的 `[TODO` | 按注释文本忽略，不报错 |
| 值以 `#` 开头（颜色） | 保留；只有整行以 `#` 开头才是注释 |
| 值以 `;` 开头 | 保留；只有整行以 `;` 开头才是注释 |
| 值包含 `:`、`=`、`,` | 保留；只在第一个分隔符处切分 |
| 空值 `key:` | 保留为空字符串 |
| 键含内部空格（`@define newMoveSpeed`） | 保留 |
| 同一区段重复键 | 保留，不去重 |
| 同一名称重复区段 | 保留，不合并 |
| 未知区段/属性 | 保留，原样输出 |
| CRLF/BOM 输入 | 接受并规范化 |
| 属性行没有分隔符（非注释区段） | `C003`，整个转换失败 |
| 区段头 `[core] # note` | `C001`，整个转换失败 |
| JSON 中 `comment_*` 区段 | `C014`，整个转换失败 |
| JSON 属性键以 `#`/`;`/`[` 开头 | `C007`，整个转换失败 |

## 9. 测试计划

### 9.1 语料回归

对 `docs/Mod/units` 下当前 131 个 `.ini`：

1. 每个文件都能成功 `UnitsIniToJsonConverter.convert`。
2. 用独立扫描器统计非注释区段/属性，和 JSON 中的数量、顺序、键、值一致。
3. 每个 JSON 再 `JsonToUnitsIniConverter.convert`，再导入；由于语料没有 `[comment_metadata] uuid`，首次导入会生成 UUID，比较时应注入固定 `uuidProvider` 或忽略 `uuid` 后比较其余字段。
4. 注释区段含任意文本的文件（如 `combat_engineer`）不报错；另用合成 fixture 覆盖 `[comment_metadata] uuid`。
5. 含空值、颜色、动态表达式、`@define` 的文件值不被改写；`@memory` 的分隔符行为用合成样例覆盖。

### 9.2 合成边界

- 重复键、重复区段；
- `[comment_metadata]` 缺失、重复、空 `uuid`；
- `=` 分隔符、CRLF、BOM；
- 未知区段/属性；
- 非法区段头、非法属性行；
- 注释区段中包含未闭合的 `[TODO` 行；
- JSON 中的非法名称/键/值；
- JSON 中 `comment_*` 区段；
- 首尾空白边界：`name=" core"`、`key=" #tech"`、`key="  "`、`name="  "` 必须先 trim 再校验，分别得到 C007/C004/C005，而不是导出成注释/空键/空区段。

### 9.3 契约测试

- 规范 JSON → INI → JSON：深度相等。
- INI → JSON → INI：与 `规范化(ini)` 文本相等。
- 转换失败时：`Failure.issues` 非空，且没有部分输出。
- 警告（`C012`/`C013`/`C015`）不阻塞成功结果。

### 9.4 执行方式

在仓库根目录执行：

```bash
./gradlew :ModCore:jvmTest
```

`ConverterTest` 覆盖 INI→JSON 顺序/重复/原始值、UUID 生成、属性越界失败、JSON→INI 元数据与非法 key。

## 10. 非目标

- 注释保留/回写；
- 文件路径、编码探测、流式处理；
- `mod-info.txt` 转换；
- 模板/`copyFrom`/`all-units.template` 展开；
- 字段类型、版本、跨引用校验；
- 与 UI 的直接集成（由 `ProjectSession`/`ProjectEntry` 负责）。
