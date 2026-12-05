# Editor 属性 Linter

> 代码：`ModCore/src/commonMain/kotlin/lrk/lib/mod_core/lint/`
> 结构 lint：[JSON-Linter.md](./JSON-Linter.md)
> 数据模型：[DataModel.md](./DataModel.md) · [JSON-IR.md](./JSON-IR.md)
> UI：[WorkspaceUI.md](../UI/WorkspaceUI.md)

## 1. 定位

结构 linter 回答“这份 JSON 是否像一个可加载的单位”；Editor 属性 linter 回答三个更窄的问题：

1. 已知标量属性是否符合模组参考表中的类型？
2. 图片/音频引用是否能在当前工程里找到？
3. 已知属性的引入版本是否超过工程的目标主线版本？

它不阻塞保存，不修改文档，不做自动修复。所有问题以稳定的 code + 原始值返回，由 UI 本地化为短提示。

## 2. 分层

| 层 | 输入 | 职责 | 现状 |
|---|---|---|---|
| Decode | JSON 文本 | 字段形状、`formatVersion`、未知字段保留 | 已实现 |
| Structural | `DecodedUnit` | 必要 section/property、INI 可表示性 | 已实现（`ModUnitJsonLinter`） |
| Semantic | `UnitDocument` + schema | 标量类型、颜色、价格 | 已实现（本文件） |
| Resource | `UnitDocument` + 工程路径 | 图片/音频可达性 | 已实现（本文件） |
| Version | `UnitDocument` + schema + target | 引入版本 vs. 主线目标 | 已实现（保守） |
| Cross-reference | 工程模型 | `copyFrom`、turret → projectile、`canBuild.name` | 规划中 |

语义与资源检查在 `ProjectSession` 之外执行：编辑器只把当前文档和工程路径集合传入纯函数，不产生新的持久状态。

## 3. Schema 来源

参考表：`docs/Mod/RustedWarfareModdingReference.yaml`（Rusted Warfare 1.16 社区表）。

生成器：`tools/generate_unit_schema.py`

```bash
python3 tools/generate_unit_schema.py
```

生成 `UnitPropertySchema.kt`（563 个类型 key + 437 个版本 key），提交到仓库；正常构建不依赖 PyYAML。

保守规则：

- 只取 `unit_ini` 的标量类型；`image`、`sound`、`enum`、`ref`、`tags`、`customPrice`、`price(s)`、`int / bool`、`int / string` 等混合/列表/引用类型一律跳过。
- `int` + `float` 的冲突收敛为 `NUMBER`；其他类型冲突跳过。
- 参考表自相矛盾或示例明显是枚举/布尔的 key 放入 `EXCLUDE_KEYS`：`copyFrom`、`drawType`、`animateFramePingPong`、`energyNeedsToRechargeToFull`、`frameIndexRandom`、`landOnGround`。
- 少数实际项目里稳定的类型放入 `OVERRIDES`，例如 `life`、`directDamage`、`areaDamage`、`maxHp`、`price`。
- 资源字段不进入类型表，由 key 模式识别。
- `version_added` 单独生成 `addedIn`：只接受 `1.13`、`1.13.3`、`1.15p9` 这类精确值；范围、`depr.`、问号或缺失版本的 key 一律跳过。
- 同一 key 多次出现且任一次没有版本号时视为“旧/未知”，不产生版本警告。

原则是“宁可少报，不可误报”：未知 key、未知 section、未知类型全部静默。

## 4. 类型规则

| 类型 | 接受 | 拒绝示例 |
|---|---|---|
| `INT` | `42`、`-1`、`+3` | `4.2`、`abc` |
| `NUMBER` | `42`、`4.2`、`.5`、`1e3`、`3s`、`250ms` | `fast` |
| `BOOL` | `true` / `false`（大小写不敏感） | `yes`、`1` |
| `COLOR` | `#RGB`、`#RGBA`、`#RRGGBB`、`#AARRGGBB`、`0xAARRGGBB` | `red` |
| `PRICE` | `500`、`500, gold=5`、`credits=1000, ammo=5`、`supplyCap = -10` | `500 gold` |

统一豁免：

- 空值不报（编辑中的临时状态）。
- `IGNORE` 不报（部分数值字段用它表示“不修改”）。
- 含表达式标记 `$ % { } ( ) [ ] < > = ? | & ! ~ ^`、`self.`、行首 `if ` 的值不报。
- 含 `,` 的 INT/NUMBER/BOOL/COLOR 不报（可能是列表）。
- 含 `/`、`*` 或 ` + ` / ` - ` / ` * ` / ` / ` 的值不报（可能是算式）。
- 价格里的 `=` 是合法的“资源=数量”，不按表达式处理。

这些豁免是刻意放宽的：Rusted Warfare 的值可以是 `700, gold=5`、`if self.ammo(lessThan=1)`、`${newMoveSpeed}`、`%{...}`、`#FFEEEE00` 等；linter 只抓明显的拼写/类型错误。

## 5. 资源可达性

识别方式：

- 图片：`ResourceKeys.isImageKey`，覆盖 `image*`、`*Image`、`icon*Image` 与已知列表。
- 音频：`ResourceKeys.isAudioKey`，覆盖 `shoot_sound`、`soundOn*`、`playSound*`、`alsoPlaySound`。
- 若 key 已在类型表中（如 `image_offsetX`），先做类型检查，不当作资源。

解析顺序（`ProjectResourceIndex`）：

1. `SHADOW:` 前缀去掉。
2. `SHARED:` / `CUSTOM:` / `CORE:` 跳过：引擎或游戏内置资源，不在工程里。
3. `AUTO`、`AUTO:*`、`AUTO_ANIMATED`、`NONE` 跳过。
4. `ROOT:` 去掉后只在工程根解析；普通引用只在单位文件所在目录解析。
5. **图片不做任何搜索回退**：不试工程根，不试 `images/<basename>`，不猜扩展名，也不接受唯一 basename。引擎只认这四个锚点；写成 `image: body.png` 时文件必须在单位 ini 同目录，文件在 `images/` 时必须写 `ROOT:images/body.png`。
6. 路径大小写不敏感匹配；绝对路径、盘符路径与 `..` 段视为不可达。
7. 都失败 → `RESOURCE_IMAGE` / `RESOURCE_AUDIO`。

音频的 `:0.5` 音量后缀先剥离；没有扩展名也没有 `/` 的裸名字视为引擎内置音效，跳过（例如 `shoot_sound: large_gun_fire1`）。音频不在渲染管线内，仍保留单位目录/工程根/扩展名/唯一 basename 的宽松查找，避免引擎音频目录约定产生误报。

图片值必须“看起来像资源”才检查：含 `ROOT:`/`CORE:`/`SHARED:`/`CUSTOM:`/`SHADOW:`/`AUTO`/`NONE`、含 `/` 或 `\`、或以图片扩展名结尾。`image_back_always_use_full_image: true` 这类布尔开关不会被误判为资源。

## 6. 目标版本

编辑器只提供四条主线：`1.13`、`1.14`、`1.15`、`1.16`（`TargetVersion`）。`mod-info.txt` 的 `minVersion` 仍保留 patch 精度；`ModInfo.targetVersion` 负责映射。

- 同一主线内的 patch 视为兼容：目标 `1.15` 接受 `1.15p9`。
- 属性属于更高主线时报告 `PROPERTY_VERSION`，消息中保留原始 patch，例如“需要 1.15p9，当前目标 1.14”。
- `All` / 无 `minVersion` 在 lint 中按最新主线 `1.16` 处理，避免对未知目标产生误报。
- 版本检查只覆盖 `addedIn` 中存在的精确 key；模板 key（`{TYPE}`、`{NUM}`、`{LANG}`）和未记录版本的自定义 key 保持静默。

## 7. 诊断模型

```kotlin
enum class UnitLintCode {
    TYPE_INT, TYPE_NUMBER, TYPE_BOOL, TYPE_COLOR, TYPE_PRICE,
    RESOURCE_IMAGE, RESOURCE_AUDIO, PROPERTY_VERSION,
}

data class UnitLintDiagnostic(
    val code: UnitLintCode,
    val propertyId: PropertyId,
    val sectionIndex: Int,
    val key: String,
    val value: String,
    val severity: UnitLintSeverity = WARNING,
    val requiredVersion: String? = null,
)

data class UnitLintResult(val diagnostics: List<UnitLintDiagnostic>) {
    val issueCount: Int
    fun byProperty(): Map<PropertyId, List<UnitLintDiagnostic>>
}

object UnitPropertyLinter {
    fun lint(
        document: UnitDocument,
        unitPath: ProjectPath,
        resources: ProjectResourceIndex,
        targetVersion: TargetVersion = TargetVersion.DEFAULT,
    ): UnitLintResult
}
```

- 所有当前诊断都是 `WARNING`：不阻塞保存，也不阻止导出。
- `ERROR` 预留给将来的跨引用/版本破坏性检查。
- `propertyId`、`sectionIndex` 足以定位到编辑器中的行；`value` 用于本地化消息，`requiredVersion` 用于版本消息。
- 同一属性可同时有版本与类型诊断；诊断顺序与 section/property 顺序一致。

## 8. UI 呈现

- 属性值输入框使用 `CompactTextField`（32 dp），值不合法时边框变 `error`；key 输入框不标红。
- 具体消息直接展开在该属性行下方，使用 `labelSmall` + `error`，不再放行尾感叹号。
- section 头部只保留属性计数，不再显示警告图标/数量，避免重复噪声。
- 不弹全局错误条，不自动滚动，不阻塞输入。
- 提示文案在 `values/editor.xml` / `values-zh/editor.xml` 的 `lint_*`；版本消息包含 key、所需版本、当前目标。
- 每次文档变化重算；schema 是 Map，资源索引按工程路径集合缓存；`TargetVersion` 变化也触发重算。

## 9. 测试与验证

- `UnitPropertyLinterTest` 覆盖：正确/错误标量、表达式豁免、价格、颜色、相对/ROOT 图片、`images/` 不被当作默认搜索路径、唯一 basename 不再兜底、内置音效、音量后缀、缺失图片/音频、`image_offsetX` 不被当资源、未知 key 静默、版本超出目标、同主线 patch 兼容、版本与类型诊断共存。
- `TargetVersionTest` 覆盖主线枚举、patch 映射、`All` 回退与依赖字段门槛。
- 对一份本地一次性语料（131 个可解码单位）做过探针：修正误报后只剩 1 条真实问题——`units/mechs_small/mechs_small_common.json` 的 `image: top.png` 在工程中不存在。
- 探针不进入仓库；回归用例使用构造文档，避免依赖本地语料。

## 10. 已知限制

- 不做枚举值校验（`movementType`、`displayType`、`teamColoringMode` 等）。
- 不做 LogicBoolean 语法校验；含表达式标记即放行。
- 不做 `copyFrom`、`turret.projectile`、`canBuild.name`、`effectOnDeath` 等跨引用。
- 版本检查只针对参考表中精确记录 `version_added` 的 key；模板 key、范围版本（如 `1.13.3 - 1.15p9`）与未记录版本的自定义 key 不检查。
- 同一主线内的 patch 不区分：目标 `1.13` 接受 `1.13.3`。
- 不做自动修复/quick fix。
- 资源只检查“工程内可达”，不校验图片尺寸、格式或音频编码。
- 大小写不敏感匹配会让 Linux 上的大小写错误漏报；这是为了兼容 Windows 来源的模组。

## 11. 后续阶段

1. 枚举/布尔表达式的结构化校验（先用参考表的 `enum` 值生成白名单）。
2. 跨引用：`copyFrom`、turret → projectile、action → unit/turret。
3. Quick fix：把缺失图片引用改为 `ROOT:images/...` 或移到 ini 同目录、把 `1/0` 改为 `true/false`。
4. 在状态栏汇总当前文档的 warning 数；点击打开问题列表。
5. 资源索引增量更新，避免大工程每次编辑重建 basename 表。
6. 更细的 patch 门槛：当同一主线内的 patch 也会影响属性可用性时，引入显式 patch 选择或按 `minVersion` 精确比较。
