# 单位预览渲染

> 状态：已接入静态/移动/攻击预览、真实地图背景、字段级渲染筛选与离线报告。
> 资源来自 `rw_unit_preview_kit_v1.15.tar`；地图与水面贴图来自 `base.apk`，构建时重打包为 `composeResources/files/unit-kit.zip`。
> 关联：[WorkspaceUI](./WorkspaceUI.md) · [地图预渲染](./MapPreview.md) · [渲染字段](../ModCore/RenderFields.md) · [项目现状](../../status.md)

## 1. 范围

当前预览回答三个问题：

1. 这个单位**长什么样**（车体、阴影、炮塔、旋翼/门、护盾、残骸、队伍色、帧动画、分层后景）；
2. 它**怎么动**（移动姿态、攻击循环、枪口火光、弹道、命中爆炸、移动尘土、bomber 类起飞/落地、潜艇水下遮罩、炮塔待机旋转/充能）；
3. 它**放在地图上是什么样**（原版 Big Island 岸线场景，按陆地/空中/水面/水下选择锚点）。

哪些模式可用由 `UnitRenderCapabilities` 在内部决定，**不把能力清单显示给用户**；需要离线检查时用 `unitVisualReport`。阴影和特效**始终开启**，不提供开关。

不做：地图编辑器、真实寻路、腿部 IK、贴花、`@copyFromSection`、后处理法线、音频、游戏逻辑。

## 2. 资源包

### 2.1 打包

```bash
python3 tools/package_unit_kit.py \
  --tar ../rw_unit_preview_kit_v1.15.tar \
  --apk ../base.apk \
  --out composeApp/src/commonMain/composeResources/files/unit-kit.zip
```

- 从 kit tar 收录 `units/`、`effects/`、`background/`、`shaders/`；
- 从 APK 收录 `background/shallowwater.png`；
- 从 `tools/maps/big-island/` 收录 `maps/big-island/{terrain.png,map.json}`；
- 排除 docs/tools/examples、`INVENTORY.json`、地图调试图；zip 使用固定时间戳，内容稳定；
- 根目录 `manifest.json` 记录 kit 版本、文件数、roots 与 maps 列表。

### 2.2 运行时

- Compose resources 把 zip 打进应用；`UnitKit` 首次预览时解到临时目录（zip-slip 校验、条目数固定）。
- `UnitAssetStore` 负责 token → 文件，严格按引擎的四个锚点：
  - `SHARED:` → kit 的 `units/shared/`
  - `CORE:` → kit 的 `units/`
  - `ROOT:` → 工程根（预览 kit 内置单位时是 kit 的 `units/`）
  - 默认 → 仅单位 ini 所在目录
- 不做工程根、`images/<basename>`、kit `units/` 或唯一 basename 回退；也不猜扩展名。
  例如 `image: body.png` 只接受 `units/<单位目录>/body.png`，`image: ROOT:body.png`
  只接受工程根的 `body.png`；文件在 `ROOT:images/body.png` 时必须写完整路径。
- 绝对路径、盘符路径与 `..` 段被拒绝；所有路径做大小写不敏感逐段回退；解码结果按绝对路径缓存。
- 工程图片只读，不复制、不改写。

## 2.1 渲染后端

- 不是自写软件光栅器：Compose `Canvas` → Skia → OpenGL / Metal / DirectX。Linux 默认走 OpenGL；截图环境可设 `SKIKO_RENDER_API=SOFTWARE` 强制软件光栅。
- 只有队伍色是 CPU 逐像素转换，按 `(路径, 队伍, 模式)` 缓存；其余合成、缩放、旋转、混合由 Skia 完成。
- 粒子不是每帧分配的对象：攻击效果按 `time` 确定性采样，暂停/拖动时间轴不会漂移。

## 3. 分层与数据流

```text
UnitDocument ──copyFrom 展开──▶ UnitVisualBuilder ──▶ UnitVisual（不可变）
        │                                            │
        └─ UnitRenderFields.fingerprint ─────────────┤（编辑期跳过非渲染变更/场景缓存）
                                                     │
MapManifest ──▶ MapScene ──▶ drawMapScene ───────────┤
TerrainTextures ──▶ buildTerrainMap ──▶ TerrainMap ──┤（地图缺失时的回退）
                                                     ▼
TeamTintCache ───────────────────────────────▶ UnitRenderer.drawUnit / effects
```

| 层 | 位置 | 职责 |
|---|---|---|
| 字段筛选 | `ModCore/preview/UnitRenderFields.kt` | section/key 分类、渲染指纹、缓存 key |
| 能力检查 | `ModCore/preview/UnitRenderCapabilities.kt` | 身体/帧/炮塔/移动/攻击/特效/动画/腿/护盾/残骸 |
| 场景构建 | `composeApp/.../ui/preview/UnitVisual.kt` | ini key → 渲染字段；预计算帧矩形；`copyFrom` 合并后的模型 |
| 资源 | `UnitKit.kt` / `UnitAssetStore.kt` | zip 解包、token 解析、PNG 解码、缓存、地图加载 |
| 队伍色 | `TeamColor.kt` | 引擎公式的 CPU 实现 + 变体缓存 |
| 合成 | `UnitRenderer.kt` / `UnitEffects.kt` | 阴影 → 后景 → 车体 → 炮塔 → 部件 → 充能 → 遮罩 → 护盾 → 特效 |
| 地图 | `MapScene.kt` | 预渲染地图 crop、锚点回退、按比例绘制 |
| 地形回退 | `Terrain.kt` | 2048×2048 程序化草地/水面 + 中心 crop |
| 页面 | `UnitPreviewPane.kt` | 模式/场景缩放/播放/地图锚点状态与 Canvas |

`UnitVisual` 是纯数据 + `ImageBitmap` 句柄；渲染器不读文件、不访问 ViewModel、不持有协程。页面只把 `UnitDocument`、`projectRoot` 传进来。

## 4. 函数签名

```kotlin
@Composable
fun UnitPreviewPane(
    unit: UnitAtPath,
    projectRoot: Path,
    modifier: Modifier = Modifier,
)

class UnitVisualBuilder(private val reader: VisualAssetReader) {
    fun build(document: UnitDocument, unitPath: ProjectPath): UnitVisual
}

object UnitRenderer {
    fun computePose(visual: UnitVisual, options: UnitRenderOptions, viewport: Size): UnitPose
    fun DrawScope.drawUnit(
        visual: UnitVisual,
        options: UnitRenderOptions,
        pose: UnitPose,
        viewport: Size,
        tintCache: TeamTintCache,
    )
}

fun DrawScope.drawMapScene(
    scene: MapScene,
    size: Size,
    anchor: MapAnchor,
    zoom: Float,
    unitScale: Float,
)

data class UnitRenderOptions(
    val mode: PreviewMode,
    val teamIndex: Int,
    val timeSeconds: Float,
    val bodyAngle: Float,
    val turretAngle: Float?,
    val zoom: Float,        // 场景缩放（地图/地形与单位一起）
    val unitScale: Float,   // 单位基础比例；实际为 unitScale × zoom
    val targetKind: AttackTargetKind,
    val showDebug: Boolean,
)
```

- **通信方式**：页面状态（模式/场景缩放/时间）单向进入 `UnitRenderOptions`；渲染器只读，不回写。文档变化时页面用 `UnitRenderFields.fingerprint` 去重，只有渲染字段变化才 debounce 160 ms 重建 `UnitVisual`。
- **线程**：zip 解包、PNG 解码、`copyFrom` 读取、场景构建在 `Dispatchers.IO`；程序化大地图在 `Dispatchers.Default`；`DrawScope` 合成在 UI 线程；队伍色变体在首次需要时按像素生成并缓存（界面不提供队伍选择器，默认 1 队）。
- **工作模式**：`STATIC` 固定角度；`MOVE` 沿椭圆路径运动，速度受 `moveSpeed` 影响；`ATTACK` 固定车体、可攻击目标的炮塔各自转向目标、按 `shootDelay` 采样开火循环。
- **缩放**：滚轮缩放**整个场景**（地图/地形、单位、炮塔、特效一起缩放）。`unitScale` 是 4× 基础比例，实际屏幕比例是 `unitScale × zoom`；有真实地图时默认 `zoom = 0.75`，程序化地形回退时默认 1×。
- `RWMD_OPEN_UNIT=units/...json` 是截图/调试钩子，工程加载后自动打开该单位。

## 5. 合成规则

按参考实现，并补充本轮字段：

1. 阴影（`image_shadow: AUTO` 用车身剪影 + 50% alpha；`SHADOW:` 先加载再剪影；`image_shadow_frames` 控制是否跟帧，`AUTO_ANIMATED` 默认跟帧）；
2. `image_back` 后景/下半层（画在车体之前；`image_back_always_use_full_image` 时用整图）；
3. `drawOverBody=false` 的旋翼/门；
4. 车体（`frameW/H`、`image_offsetX/Y/H`、`imageScale`/`scaleImagesTo`、`+90°`）；
5. 炮塔（ini 出现顺序；`attachedTo` 继承位置；后坐力；`image_drawOffset`）；
6. `drawOverBody=true` 的部件；
7. 炮塔充能（`chargeEffectImage` + `warmup`，攻击模式）；
8. 水下遮罩（仅水下单位，位于部件之后、护盾之前，覆盖车体/后景/炮塔/旋翼）；
9. 护盾；
10. 特效（枪口、弹道、爆炸、尘土）；目标位置放一个蓝色队伍的静态替身。

坐标细节：

- 贴图朝上，逻辑角度 `0° = 东`，绘制角 `angle + 90°`；
- 锚点是贴图中心，不是左上角；
- 炮塔局部 `(x=侧向, y=前向)` 按车体角旋转，`yAxisScaling` 只缩放 y；
- `image_offsetH` 从 y 中减去；
- 空中/悬浮单位用 `movement.targetHeight` 抬高车体，阴影留在地面；飞行时按 `targetHeightDrift` 做缓慢正弦浮动（周期约 2.6 s）。
  - `movement.landOnGround: true` / `onlyIdle` 表示“静止时落地、移动/攻击时起飞”（bomber、bug_fly）。`STATIC` 高度为 0，`MOVE`/`ATTACK` 使用 `targetHeight`；`false` 或缺省则始终在空中。
  - bomber 没有写 `targetHeight`，预览按 `max(16, 帧高 × 0.55)` 推一个可见高度。
- `lock_leg_rotation_with_main_turret` 时，手臂/腿的旋转基准用主炮塔角；
- `isFixedFiring` 时，攻击模式让车体转向目标，炮塔保持相对车体的 idle 角，不再独立瞄准；
- `turretRotateWithBody: false` 时，待机/移动中的炮塔角度不继承车体旋转（仍随车体移动位置）；
- `isMelee` 且没有投射物/枪口特效时，攻击循环在目标处播放命中冲击；
- `[attack]` 的 `projectile`/`shoot_flame`/`shoot_light` 作为无 `[turret_*]` 时的默认炮塔武器；`turretSize`/`turretTurnSpeed` 作为默认值；
- `idleSpin`/`idleSweep*` 在待机/移动时持续旋转或摆动炮塔。

队伍色：

- 预览 UI 已移除队伍选择器，固定使用 1 队；渲染规则保留；
- `pureGreen` 默认；`hueShift`、`hueAdd`、`disabled`；
- 0 队用原图；
- 公式是 `lightness + team * greenness`，不是 HSV 替换；灰度像素不染色；
- 变体按 `(路径, 队伍, 模式)` 缓存。

## 6. 动画与特效

- 帧动画：`speed` 是 tick/帧（60 tick/s），不是 fps；支持 `pingPong`、旧式 `animation_*_start/end/speed/scale_*` 与新式 `[animation_*]`。
- 新式 `onActions` 优先于 section 名：`move`/`attack`/`idle` 选择对应动画；没有匹配时回退到 `moving`/`attack`/`idle`。
- `STATIC` 用 `idle`；`MOVE` 用 `moving`；`ATTACK` 优先 `attack`，否则 `idle`。
- 空中/悬浮单位叠加独立的上下浮动相位；每个单位用路径哈希错开，避免整场同步。
- 攻击循环是**确定性采样**，不维护粒子世界：`t = time % shootDelay`，据此算后坐、枪口、弹道、命中、爆炸。暂停/拖动时间轴时不会漂移。
- **多炮塔索敌**：每个炮塔按自己的 `canShoot` 和 `canAttackLandUnits` / `canAttackFlyingUnits` / `canAttackUnderwaterUnits` 判断是否能打当前目标；未写时继承 `[attack]` 的同名开关，`copyFrom` 的炮塔段会继承父段。能打的炮塔从自身位置计算到目标的角度并转向、开火；不能打的炮塔保持 idle 角/待机旋转，不产生后坐/枪口/弹道。
- **多炮塔特效**：所有可攻击目标且带 `projectile` / `shoot_flame` / `shoot_light` 的炮塔都独立计算炮口位置、后坐、枪口光、弹道与命中；共享目标点，但各自有飞行时间。
- 攻击目标：目标点放一个蓝色队伍的静态小车身替身，面向攻击者，命中特效落在它身上；替身按陆地单位处理。
- 弹道取 `[turret_N] projectile` 对应的 `[projectile_N]` 的 `frame`/`speed`/`drawSize`；命中距离由 `maxAttackRange` 与视口共同约束。
- `[projectile_N] instant: true` 不画飞行弹道：开火瞬间在目标处生成命中特效；若同时有 `laserEffect`、`color` 或炮塔 `shoot_light`，从炮口到目标画一条带辉光的瞬时光束。
- 目标替身从 kit 的 `units/scout/scout.ini` 读取，和普通单位共用同一个 `UnitVisual` / `drawUnit`；kit 没有收录原版 Builder 的小车身贴图。
- 特效图集：`light_50`、`flame`、`explode_big`、`projectiles`、`dust`、`smoke_black`、`shockwave`。
- 未实现：`CUSTOM:` 自定义特效模板、拖尾序列、`drawUnderUnits` 完整分层、护盾命中、死亡/残骸动画、腿部 IK、贴花。

## 7. 地图与地形

### 7.1 真实地图（默认）

- 离线工具 `tools/render_map.py` 从 `base.apk` 渲染 `[p2]Big Island (2p)` 的 Ground 层；
- 裁剪 1200×1200 px 岸线场景，导出 `terrain.png` + `map.json`；
- 锚点：陆地、空中、水面、水下；运行时按 `movementType` 选择；
- 绘制时地图与单位一起按 `unitScale × zoom` 放大；滚轮缩放整个场景；
- 详细算法、坐标与打包见 [MapPreview.md](./MapPreview.md)。

### 7.2 程序化回退

kit 缺少地图或 JSON 解析失败时：

- 启动/换种子时在 `Dispatchers.Default` 生成一张 **2048×2048** 草地/水面图，缓存为 `TerrainMap`；
- `movementType: WATER` 使用游戏 `shallowwater.png` 20×20 贴图平铺并提亮；其它单位使用草地；
- 预览 Canvas 显示地图中心 crop；滚轮按 `unitScale × zoom` 缩放整个场景，单位不再固定 4×；
- 换种子按钮重新生成，只改变草地/水面分布。

### 7.3 水下单位

- `movementType: WATER` 且 `targetHeight < 0` 判定为水下；负高度直接作用在车体 y 上；
- 阴影留在水面且降低到 28% alpha；
- 水下单位叠加青色剪影遮罩：只对车体/后景/炮塔/旋翼的 alpha 区域染色，不覆盖周围水面；透明度随时间轻微脉动；
- 潜艇/水下形态使用 `targetHeightDrift` 做低速上下浮动。

## 8. 字段筛选、能力与性能

- `UnitRenderFields` 把 section/key 分为 `VISUAL`/`LAYOUT`/`MOTION`/`NONE`，并生成 FNV-1a 64 位渲染指纹；
- 编辑价格、AI、音效等字段不会重建 `UnitVisual`；炮塔顺序、key 大小写、渲染值变化会重建；
- `UnitPreviewRepository` 用 `(项目根, 路径, 指纹)` 缓存最近 32 个场景；`UnitAssetStore` 缓存解码后的贴图；`TeamTintCache` 缓存队伍色变体；
- `UnitVisual` 预计算所有帧矩形，渲染循环不再为每帧分配 `IntArray`；
- 动画时间只在 `Canvas` 的 draw scope 中读取，帧循环只使画布失效，不会每帧重组整个预览面板；
- 编辑页不再显示能力清单；`UnitRenderCapabilities` 决定预览控件是否可用；贴图缺失时显示“不可渲染”原因。

离线工具：

```bash
./gradlew :ModCore:unitVisualReport -Punit=/path/to/unit.ini
./gradlew :ModCore:unitVisualReport -Punit=/path/to/units -Pjson=true
```

输出正文、帧数、炮塔、移动、攻击、动画、特效触发、渲染字段数/指纹与 issues；目录模式输出表格并统计可渲染比例。

## 9. 验证

- ModCore：`UnitRenderFieldsTest` 覆盖分类/指纹；`UnitRenderCapabilitiesTest` 覆盖移动/炮塔/特效/腿/不可渲染；`ResourceReferenceTest` 覆盖四个锚点、`SHADOW:`、非法/绝对路径；`UnitPropertyLinterTest` 覆盖严格图片可达性。
- composeApp：`UnitPreviewTest` 覆盖帧尺寸/缩放/炮塔/弹道/攻击与移动姿态、bomber 落地/起飞、炮塔 `canAttack` 过滤与 `copyFrom`、`image_back`、`isFixedFiring`、攻击级默认武器、`idleSpin`、旧式缩放、水面/水下、地图锚点判断、指纹；`UnitAssetStoreTest` 覆盖 ini 同目录 / `ROOT:` / `SHARED:` / `CORE:`、无 `images/` 回退、大小写与路径穿越；`MapSceneTest` 校验 manifest 与锚点回退；`MapResourceTest` 从 kit 加载地图；`UnitKitSmokeTest` 构建真实 kit 代表单位；`TeamColorTest`；`UnitKitResourceTest` 校验 zip 条目。
- 构建：`./gradlew build`。
- 截图：`unit-preview.png`、`unit-preview-attack.png`、`unit-preview-move.png`、`unit-preview-bomber.png`、`unit-preview-zoom.png`、`unit-preview-water.png`、`unit-preview-underwater.png`。

## 10. 已知限制

- 不展开 `@copyFromSection`；模组单位若只靠段级继承补 `image`，预览仍会报告不可渲染。
- `copyFrom` 支持文件级合并与 `[turret_N] copyFrom` 段级合并；父文件中的相对图片路径按子文件目录解析，跨目录模板可能缺图。
- 场景缓存以当前单位文档的渲染指纹为 key；父文件（`copyFrom`）内容变化不会自动失效，需要重新打开单位或刷新。
- 不做腿部 IK、贴花、方向帧状态机、护盾动画、自定义特效模板。
- `image_back` 已绘制，但没有独立的团队色/偏移开关；默认跟车体。
- 空中单位阴影不随 `targetHeight` 缩小/变淡，只留在地面。
- kit 未收录原版 Builder 的单位贴图，攻击目标使用 `scout` 小车身替身。
- 队伍色 CPU 生成是同步的；首次生成大贴图可能有一帧卡顿。
- 真实地图只验证了 Big Island 一张图；地图裁剪固定在 `maps/big-island`。
- 程序化回退地图 2048×2048 约占 16 MB；换种子会重建一次。
- `landOnGround` 的“落地/起飞”是模式级切换，没有逐帧起落动画。
- 地图是静态贴图，没有波浪动画、雾、资源点或预放置单位。
- 与游戏内像素级对齐未做 golden image 回归；以几何自检、kit 示例与地图锚点校验为准。
