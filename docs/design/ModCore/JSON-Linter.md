# ModCore JSON Linter 规范

> 所属设计：[`README.md`](./README.md)
> JSON IR：[`JSON-IR.md`](./JSON-IR.md)
> 属性类型与资源检查：[`Property-Linter.md`](./Property-Linter.md)
> 代码：`ModCore/src/commonMain/kotlin/lrk/lib/mod_core/lint/`

## 1. 职责

回答一个问题：**这份 JSON 是否具备一个独立可加载单位所必需的最小结构？**

不负责字段类型、版本兼容、跨引用或资源存在性；这些由可选的 [Property-Linter](./Property-Linter.md) 在编辑器侧完成。

硬性要求：

1. 只检查必要的 section/property，不做完整字段白名单。
2. 不修改输入：不删除、不重排、不截断、不补默认值。
3. 不抛异常；所有问题以诊断列表返回。
4. 不自动修复。
5. 诊断带稳定 code、severity、JSON 路径和可读消息。

## 2. 非目标

- 属性值类型（int/float/bool/color/LogicBoolean/表达式）——见 [Property-Linter](./Property-Linter.md)。
- `movementType`、`displayType`、`teamColoringMode` 等枚举。
- `minVersion`/`maxVersion` 兼容性。
- `copyFrom`、`turret.projectile`、`canBuild.name`、`effectOnDeath` 等跨引用。
- 图片/音效/资源存在性——见 [Property-Linter](./Property-Linter.md)。
- `strictLevel` 语义与重复键语义。
- 模板展开后的完整性。
- UUID 字符串格式。
- 未知区段/未知属性提示（默认静默）。

## 3. API 与结果

```kotlin
object ModUnitJsonLinter {
    fun lint(unit: DecodedUnit): JsonLintResult
    fun lint(jsonText: String): JsonLintResult
}
```

`lint(jsonText)` 先经 `UnitJsonCodec.decode`；解码失败时把 `L000`/`L006`/`L007` 等作为 ERROR 返回；解码成功时把 `L005` 等未知字段诊断作为 WARNING 合并。

```kotlin
enum class JsonLintSeverity { ERROR, WARNING, INFO }
enum class JsonLintState { OK, WARN, ERROR }

data class JsonLintDiagnostic(
    val code: String,
    val severity: JsonLintSeverity,
    val path: String,
    val message: String,
)

data class JsonLintResult(val diagnostics: List<JsonLintDiagnostic>) {
    val state: JsonLintState
}
```

- `ERROR`：不满足独立单位的最小结构。
- `WARNING`：编辑中的临时状态或空必要值，不阻塞保存。
- `INFO`：当前不使用。
- 诊断按“根 → 区段顺序”稳定输出。

路径采用 JSON Pointer：

| 位置 | path |
|---|---|
| 根 | `/` |
| `uuid` | `/uuid` |
| `formatVersion` | `/formatVersion` |
| `sections` | `/sections` |
| 第 i 个区段 | `/sections/{i}` |
| 第 j 个属性 | `/sections/{i}/properties/{j}` |

缺失属性定位到区段路径，属性名写在 `message`；缺失区段定位到 `/sections`。

## 4. 结构检查

| Code | Severity | 条件 |
|---|---|---|
| `L000` | ERROR | JSON 无法解析或字段类型错误（解码层） |
| `L003` | ERROR | `uuid` 为空或只含空白 |
| `L004` | ERROR | `uuid` 含 CR/LF |
| `L005` | WARNING | JSON 对象包含未知字段；保留到 `extras` |
| `L006` | ERROR | 缺少必填字段（解码层） |
| `L007` | ERROR | 不支持的 `formatVersion`（解码层） |
| `L010` | ERROR | 区段 `name` 为空 |
| `L011` | ERROR | 区段 `name` 含 `[`/`]`/CR/LF，或有首尾空白 |
| `L012` | ERROR | 多例区段的 `name` 等于前缀，如 `turret_` |
| `L013` | ERROR | 单例区段（`core`/`graphics`/`attack`/`movement`/`ai`）重复 |
| `L014` | ERROR | 区段 `name` 以 `comment_` 开头 |
| `L030` | ERROR | 属性 `key` 为空 |
| `L031` | ERROR | 属性 `key` 含 `:`/`=`/CR/LF、以 `#`/`;`/`[` 开头，或有首尾空白 |
| `L032` | ERROR | 属性 `value` 含 CR/LF |

`L011`/`L031`/`L032` 是可表示性检查，防止导出的 INI 无法再被解析；不是业务语义校验。区段名/属性名大小写敏感。

## 5. 必要结构

### 5.1 必要区段

独立单位必须包含 `[core]`、`[graphics]`、`[attack]`、`[movement]`；缺失报 `L020`。重复由 `L013` 报告。

### 5.2 必要属性

| 区段 | 必要属性 |
|---|---|
| `core` | `name`、`maxHp`、`price`、`mass`、`radius` |
| `graphics` | `image` |
| `attack` | `canAttack`、`canAttackFlyingUnits`、`canAttackLandUnits`、`canAttackUnderwaterUnits` |
| `movement` | `movementType` |
| `turret_*` | `x`、`y` |
| `projectile_*` | `life`，以及 `directDamage` / `areaDamage` 至少一个 |

- 缺失 → `L021` ERROR。
- 存在但所有同名值都为空 → `L022` WARNING。
- `projectile_*` 的伤害组全部缺失 → `L023` ERROR；全部为空 → `L022` WARNING。
- 属性名精确匹配，大小写敏感。

## 6. 片段与继承豁免

### 6.1 `dont_load: true`

`[core]` 中存在 `dont_load` 且值 trim 后等于 `true`（大小写不敏感）时，视为片段：

- 跳过 `L020`~`L023`；
- 仍执行 `L010`~`L014`、`L030`~`L032` 结构检查。

### 6.2 `copyFrom` / `@copyFromSection`

- 如果某个区段包含精确键 `copyFrom` 或 `@copyFromSection`：
  - 跳过该区段的 `L021`/`L022`/`L023`；
  - 仍执行结构检查。
- 如果**整个单位任意区段**包含上述键，跳过 `L020`：继承可能补上缺失区段。
- `@copyFrom_skipThisSection` 不是继承标记，不触发豁免。
- 不使用子串匹配；`mycopyFromX` 不豁免。

这是有意的“宁可少报，不可误报”：声明继承时不作完整性断言，但结构问题仍报告。

## 7. 明确不报错

| 内容 | 行为 |
|---|---|
| 未知区段名 | 保留，静默 |
| 已知区段中的未知属性 | 保留，静默 |
| 任意字符串值（颜色、表达式、空值） | 保留，静默 |
| 同一区段重复键 | 保留，静默 |
| 重复的多例区段 | 保留，静默 |
| `@define`/`@global`/`@memory` 等特殊键 | 当普通属性，静默 |
| 非标准 UUID 字符串 | 保留，静默 |

注释区段是唯一例外：规范 JSON 不应包含 `comment_*`，出现时报 `L014`；导入阶段已丢弃。

## 8. 非破坏性

Linter 不修改 `unit`/`sections`/`properties`/`uuid`。禁止：

- 删除/重排区段或属性；
- 合并重复键；
- 把未知区段改成 `unknown`；
- 为空属性补默认值；
- 自动添加必要区段/属性。

调用方显式调用 `lint`；加载/保存/导出不会隐式 lint。编辑器侧的属性 linter 同样只在 UI 内计算，不写回文档，见 [Property-Linter](./Property-Linter.md)。
