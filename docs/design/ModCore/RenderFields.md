# 单位渲染字段筛选

> 源：`ModCore/.../preview/UnitRenderFields.kt`、`docs/Mod/RustedWarfareModdingReference.yaml`
> 关联：[单位预览](../UI/UnitPreview.md) · [数据模型](./DataModel.md) · [属性 Linter](./Property-Linter.md)

## 1. 为什么要筛选

单位 JSON 保留 ini 的全部 section/key，因为编辑、lint 和导出都需要无损往返。但预览只关心其中一部分：`price`、`maxHp`、AI、`action_*`、`canBuild_*`、音效、能量消耗等字段不会改变一个像素。

`UnitRenderFields` 把这件事变成显式规则，解决两个问题：

1. **重建成本**：编辑价格/生命值时不重新解码贴图、不重建 `UnitVisual`；
2. **字段审计**：新增游戏字段时，能明确它属于渲染、运动、布局还是纯数据，避免“预览没变但不知道为什么”。

## 2. Section 分类

| 分类 | 匹配 | 是否参与预览 |
|---|---|---|
| `CORE` | `[core]` | 只取 `name`、`globalScale`、`radius`、`displayRadius`、`shieldRenderRadius`、`copyFrom` |
| `GRAPHICS` | `[graphics]` | 是；未知 key 默认按视觉字段处理 |
| `ATTACK` | `[attack]` | 是；只取攻击能力、瞄准、射速、默认炮塔参数 |
| `MOVEMENT` | `[movement]` | 是；取地形类型、高度、速度、转向、落地 |
| `TURRET` | `[turret_*]` | 是 |
| `PROJECTILE` | `[projectile_*]` | 是；只取视觉/弹道字段 |
| `PART` | `[arm_*]`、`[leg_*]` | 是；当前只画 `image_end`/`image_foot` 子集 |
| `EFFECT` | `[effect_*]` | 是；自定义特效模板（尚未全部绘制） |
| `ANIMATION` | `[animation_*]` | 是 |
| `DECAL` | `[decal_*]` | 是；当前不绘制，但字段会触发重建 |
| `NON_RENDER` | `canBuild_*`、`ai`、`action_*`、`hiddenAction_*`、`attachment_*`、`placementRule_*`、`resource_*`、`comment_*` | 否 |
| `UNKNOWN` | 其它 | 否 |

## 3. 字段影响级别

| 级别 | 含义 | 例子 |
|---|---|---|
| `VISUAL` | 直接改变像素 | `image`、`image_turret`、`image_back`、`teamColoringMode`、`image_shield`、`shoot_flame`、`frame_width` |
| `LAYOUT` | 改变位置/尺寸/挂接 | `x`、`y`、`barrelY`、`yAxisScaling`、`attachedTo`、`radius` |
| `MOTION` | 改变动画/运动/瞄准 | `moveSpeed`、`targetHeight`、`idleSpin`、`recoilOffset`、`shootDelay`、`isFixedFiring` |
| `NONE` | 不影响预览 | `price`、`maxHp`、`shoot_sound`、`energyUsage`、伤害/护甲、`ai_*` |

`NONE` 的 key 不进入渲染指纹，也不会触发预览重建。

## 4. 各 section 的筛选细节

### `[graphics]`

- 收录：`image*`、`frame_*`、`total_frames`、`default_frame`、`scale*`、`imageScale`、`image_offset*`、`shadow*`、`teamColor*`、`rotate_with_direction`、`lock_*`、`drawLayer`、`animation_*`、`movementEffect*`、`dustEffect`、`splastEffect`、`repairEffect*`、`reclaimEffect*`、`image_back*`、`isVisible`。
- 排除：`icon_*`、`show*Bar`、`showSelectionIndicator`、`showRangeUIGuide`、`isVisibleToEnemies`、`whenBeingBuiltMakeTransparentTill`、`disableLowHp*`、`displayLocaleKey`、`displayText`、`displayDescription`。
- 未知 key 默认 `VISUAL`，这样新版本新增的贴图字段仍会刷新预览。

### `[attack]`

- 收录：`canAttack*`、`maxAttackRange`、`shootDelay`、`turretSize`、`turretTurnSpeed`、`turretRotateWithBody`、`isFixedFiring`、`isMelee`、`attackMovement`、`aimOffsetSpread`、`turretMultiTargeting`、目标过滤和攻击条件。
- 排除：`shootDamageMultiplier`、`dieOnAttack`、`meleeEngangementDistance`、tag 列表、`showRangeUIGuide`。

### `[movement]`

- 收录：`movementType`、`targetHeight*`、`landOnGround`、`startingHeightOffset`、`heightChangeRate`、`moveSpeed`、`moveAccelerationSpeed`、`moveDecelerationSpeed`、`reverseSpeedPercentage`、`maxTurnSpeed`、`turnAcceleration`、`moveSliding*`、`fallingAcceleration*`、`slowDeathFall`。
- 排除：`joinsGroupFormations`、`ignoreMoveOrders`。

### `[turret_*]`

- 收录：位置/尺寸（`x`、`y`、`height`、`barrelX/Y`、`size`、`yAxisScaling`、`attachedTo`）、贴图（`image`、`image_applyTeamColors`、`image_drawOffset*`、`chargeEffectImage`、`shoot_flame`、`shoot_light`）、瞄准/开火（`turnSpeed*`、`idleDir*`、`idleSpin`、`idleSweep*`、`warmup*`、`recoil*`、`projectile`、`altProjectile`、`canShoot`、`canAttack*`）、`copyFrom`、`slave`、`invisible`。
- 排除：音效、能量/资源消耗、反导拦截字段、tag 过滤、`showRangeUIGuide`、`unload...`、`onShoot_triggerActions`。

### `[projectile_*]`

- 收录：`life`、`speed`、`targetSpeed*`、`instant*`、`frame`、`drawType`、`drawSize`、`image`、`color`、`teamColorRatio*`、`trailEffect*`、`explodeEffect*`、`effectOnCreate`、`light*`、`laserEffect`、`lightingEffect`、`beamImage*`、`ballistic*`、`gravity`、`turnSpeed`、`wobble*`、`sweep*`、`moveWithParent`、`invisible`、`drawUnderUnits`。
- 排除：伤害/护甲/护盾倍率、`friendlyFire`、音效、tag、生成子单位/子投射物、传送、拦截、重定向搜索、`push*`、雾相关、`delayedStartTimer`。

### `[arm_*]` / `[leg_*]`

- 收录：位置、`image_end`、`image_foot`、`image_leg`、`image_middle`、`image_end_shadow`、`image_foot_shadow`、`image_end_teamColors`、`drawOverBody`、`drawUnderAllUnits`、`draw_foot_on_top`、`drawDirOffset`、`spinRate`、`alpha`、`hidden`、IK 参数。
- 排除：`drawLegWhenZoomedOut`、`drawFootWhenZoomedOut`（性能开关）。
- 当前只绘制 `image_end`（旋翼/门/涡轮）以及 `image_foot` 的一部分静态位置；腿部 IK 仍未实现。

### `[effect_*]`

- 收录：贴图/帧、`scale*`、`alpha`、`color`、`teamColorRatio`、偏移/速度、`dir*`、`physics*`、`atmospheric`、`attachedToUnit`、`drawUnderUnits`、`fade*`、`life*`、`alsoEmitEffects*`、`trail*`、`imageShadow`、`shadow`。
- 排除：`alsoPlaySound`、`showInFog`、`createWhenOffscreen`、`createWhenZoomedOut`、`priority`、`spawnChance`。

### `[animation_*]`

全部 `VISUAL`。当前采样 `start`/`end`/`speed`/`pingPong`/`scale_start`/`scale_end` 和 `onActions`；`body_*`、`arm*_*`、`leg*_*`、`effect_*` 关键帧尚未展开。

### `[decal_*]`

全部 `VISUAL`。当前不绘制贴花；字段变化仍会让预览重建，避免以后接入时复用旧场景。

## 5. 渲染指纹

`UnitRenderFields.fingerprint(document)` 使用 FNV-1a 64 位：

```text
for section in document.sections:
    skip NON_RENDER / UNKNOWN
    feed("[" + section.name + "]")
    for property in section.properties:
        skip impact == NONE
        feed(property.key); feed(property.value.trim())
```

细节：

- section 顺序和 key 大小写都参与哈希：炮塔按 ini 顺序绘制，大小写错误本身就会让 builder 找不到字段；
- 非渲染 section/key 完全不参与，所以编辑价格、AI、音效不会改变指纹；
- 结果写入 `UnitVisual.renderFingerprint`，并进入 `UnitRenderCapabilities` 的报告；
- `UnitPreviewPane` 用指纹作为 `LaunchedEffect` key；`UnitPreviewRepository` 用 `(项目根, 路径, 指纹)` 做 32 项场景缓存。

## 6. 本轮新增消费的字段

| 字段 | 用途 |
|---|---|
| `[graphics] image_back` | 分层建筑/工厂的下半层，画在车体之前 |
| `[graphics] image_back_always_use_full_image` | 后层使用整图而不是帧条裁剪 |
| `[graphics] image_shadow_frames` | 控制阴影是否跟随车体帧；`AUTO_ANIMATED` 默认开启 |
| `[graphics] lock_leg_rotation_with_main_turret` | 手臂/腿的旋转基准改为主炮塔角 |
| `[graphics] animation_TYPE_scale_start/end` | 旧式动画的缩放插值 |
| `[animation_*] onActions` | 按 `move`/`attack`/`idle` 选择动画 |
| `[attack] projectile` / `shoot_flame` / `shoot_light` | 无 `[turret_*]` 时的默认炮塔武器 |
| `[attack] turretSize` / `turretTurnSpeed` | 炮塔的默认炮管长度/转速 |
| `[attack] isFixedFiring` | 攻击时车体转向目标、炮塔不再独立瞄准 |
| `[attack] turretRotateWithBody` | 为 false 时炮塔角度不继承车体旋转 |
| `[attack] isMelee` | 无投射物/枪口时在目标处播放命中冲击 |
| `[turret_*] idleSpin` / `idleSweep*` | 待机时导弹舱/雷达持续旋转或摆动 |
| `[turret_*] chargeEffectImage` + `warmup` | 开火前的充能光效 |

## 7. 仍未绘制

- 腿部 IK、`image_leg`/`image_foot` 的步态；
- `[decal_*]` 全部图层（shadow/beforeBody/afterBody/onTop/beforeUI）；
- `CUSTOM:` 自定义特效模板、`alsoEmitEffects` 链、拖尾序列；
- 方向帧状态机 `animation_direction_*`；
- `[animation_*]` 的 body/arm/leg/effect 关键帧；
- `beamImage*` 自定义光束贴图、`drawUnderUnits` 完整分层；
- 死亡/残骸动画、护盾命中、低血量火焰/烟雾。

这些字段已被识别或保留在模型里，后续接入时不需要重新做 section 分类。

## 8. 验证

```bash
./gradlew :ModCore:jvmTest
./gradlew :composeApp:desktopTest
./gradlew :ModCore:unitVisualReport -Punit=/path/to/units
```

测试覆盖：

- `UnitRenderFieldsTest`：非渲染编辑不改指纹；视觉/运动编辑改指纹；炮塔顺序参与指纹；section 分类。
- `UnitPreviewTest`：`image_back`、`isFixedFiring`、攻击级默认武器、`idleSpin`、旧式缩放、地图锚点判断、指纹忽略价格。
- `UnitKitSmokeTest`：真实 kit 的 tank/helicopter/nuke_launcher/bug_fly/heavy_sub 能构建。
