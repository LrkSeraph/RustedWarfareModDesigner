# Rusted Warfare Mod Structure

> Based on the **Rusted Warfare Unit Modding Reference v1.16** — the definitive community modding reference for Rusted Warfare (an RTS game by Luke Stanway / Corroding Games).

This document describes the architecture and layout of Rusted Warfare mods. For a complete, searchable field-by-field reference with types, descriptions, and examples, see:

> **[`./RustedWarfareModdingReference.yaml`](./RustedWarfareModdingReference.yaml)** — the full reference reformatted as structured YAML for programmatic and AI consumption.

---

## 1. Mod Folder Layout

A Rusted Warfare mod consists of these kinds of files:

| File | Purpose | Required? |
|---|---|---|
| `*.ini` (any name) | Unit definition files — one per unit or shared across units | Yes |
| `mod-info.txt` | Mod metadata (title, description, tags, version, dependencies) | No, but recommended |
| `all-units.template` | Applied automatically to **every** `.ini` unit in the mod | No |
| `*.template` | Shared sections included via `copyFrom:` | No |
| Image assets (`.png`) | Unit sprites, turrets, icons, shadows, effects | For graphics |

### Example Mod Tree

```
MyCustomMod/
├── mod-info.txt
├── all-units.template
├── units/
│   ├── unit_lightTank.ini
│   └── unit_heavyTank.ini
├── templates/
│   ├── commonStats.template
│   └── deathEffects.template
├── images/
│   ├── lightTank.png
│   ├── heavyTank.png
│   ├── gun.png
│   └── shadow.png
└── audio/
    ├── fire.ogg
    └── explosion.ogg
```

---

## 2. The Unit `.ini` File Structure

Each `.ini` file contains **sections** denoted by `[sectionName]`. Every section has keys with values. The file is a plain-text key-value format.

### 2.1 Required Minimum Unit

A unit **must** have these keys in `[core]`, `[graphics]`, `[attack]`, and `[movement]` or the game will error:

```ini
[core]
name: myUnitName
maxHp: 200
price: 500
mass: 50
radius: 16

[graphics]
image: body.png

[attack]
canAttack: true
canAttackFlyingUnits: true
canAttackLandUnits:   true
canAttackUnderwaterUnits: false

[movement]
movementType: LAND
```

### 2.2 Section Types

There are two kinds of sections:

**Singletons** — only one allowed per unit:
- `[core]` — identity, HP, resources, death, transport, factory
- `[graphics]` — sprites, shadows, turret images, animations
- `[attack]` — global attack permissions
- `[movement]` — speed, acceleration, movement type (LAND/AIR/WATER/HOVER/etc.)
- `[ai]` — AI behavior hints

**Multiples** — can have many, distinguished by name (`_NAME` or `_#`):
- `[canBuild_NAME]` — build queues
- `[turret_NAME]` — turrets (max 30)
- `[projectile_NAME]` — projectiles
- `[action_NAME]` / `[hiddenAction_NAME]` — actions with wide-ranging effects
- `[effect_NAME]` — visual effects
- `[animation_NAME]` — body/leg/arm animations
- `[attachment_NAME]` — compound-unit slots
- `[placementRule_NAME]` — building placement constraints
- `[decal_NAME]` — 2.5D graphics stacks (v1.15p9+)
- `[leg_#]` / `[arm_#]` — movable cosmetic limbs (numbers only)
- `[global_resource_NAME]` — team-shared custom resources
- `[resource_NAME]` — unit-local custom resources
- `[template_NAME]` — reusable section templates
- `[comment_NAME]` — notes (has no effect)

---

## 3. Key Sections in Detail

### 3.1 `[core]` — Core Properties

The central section defining a unit's fundamental attributes.

**Required keys:** `name`, `maxHp`, `price`, `mass`, `radius`

**Key areas:**
- **Identity:** `name`, `altNames`, `class`, `techLevel`, `tags`, `displayText`, `displayDescription`
- **Stats:** `maxHp`, `maxShield`, `shieldRegen`, `energyMax`, `energyRegen`, `selfRegenRate`, `armour`
- **Resources & Economy:** `price`, `streamingCost`, `generation_credits` / `generation_resources`, `borrowResourcesWhileAlive`
- **UI:** `showInEditor`, `displayRadius`, `isUnselectable`, `showOnMinimap`
- **Building:** `isBuilding`, `footprint`, `selfBuildRate`, `placeOnlyOnResPool`
- **Transport:** `maxTransportingUnits`, `transportSlotsNeeded`, `transportUnitsKillOnDeath`
- **Harvester:** `canReclaimResources`, `resourceRate`
- **Death:** `nukeOnDeath`, `unitsSpawnedOnDeath`, `effectOnDeath`, `explodeOnDeath`, `hideScorchMark`
- **Memory (v1.15+):** `defineUnitMemory`, `updateUnitMemory`, `@memory` syntax — custom per-unit storage (boolean, float, string, unit, and arrays)

### 3.2 `[graphics]` — Visual Representation

**Required keys:** `image`

**Key areas:**
- **Image:** `image`, `image_back`, `image_wreak`, `image_shield`, `teamColoringMode`
- **Offset & Scale:** `image_offsetX`, `image_offsetY`, `imageScale`, `scaleImagesTo`
- **Turrets:** `image_turret`, `teamColorsOnTurret`, `scaleTurretImagesTo`
- **Shadow:** `image_shadow` (supports `AUTO` / `AUTO_ANIMATED`), `shadowOffsetX/Y`
- **Animation frames:** `total_frames`, `frame_width`, `frame_height`, `animation_direction_units`
- **Effects:** `dustEffect`, `splastEffect`, `movementEffect`, `repairEffect`
- **UI bars:** `showHealthBar`, `showEnergyBar`, `showShieldBar`, `showTransportBar`, `showShotDelayBar`
- **Draw order:** `drawLayer` (options: `wreaks`, `underwater`, `bottom`, `ground`, `ground2`, `experimentals`, `air`, `top`)

### 3.3 `[attack]` — Attack Permissions

Global attack settings for the unit; per-turret overrides are available.

**Required keys:** `canAttack`, `canAttackFlyingUnits`, `canAttackLandUnits`, `canAttackUnderwaterUnits`

**Key fields:**
- `maxAttackRange`, `shootDelay`
- `isMelee`, `meleeEngangementDistance`
- `turretMultiTargeting` — each turret fires at a different target
- `isFixedFiring` — must aim body at target
- `turretRotateWithBody`
- `aimOffsetSpread` — shot inaccuracy
- `canOnlyAttackUnitsWithTags` / `canOnlyAttackUnitsWithoutTags`
- `shootDelayMultiplier`, `shootDamageMultiplier` (v1.15, dynamic)

### 3.4 `[movement]` — Movement

**Required keys:** `movementType`

**Movement types:** `NONE`, `LAND`, `AIR`, `WATER`, `HOVER`, `BUILDING`, `OVER_CLIFF`, `OVER_CLIFF_WATER`

**Key fields:**
- `moveSpeed`, `moveAccelerationSpeed`, `moveDecelerationSpeed`
- `reverseSpeedPercentage`
- `maxTurnSpeed`, `turnAcceleration`
- `targetHeight`, `targetHeightDrift`, `startingHeightOffset`
- `landOnGround` (for air units)
- `moveSlidingMode`, `moveIgnoringBody`
- `fallingAcceleration`, `heightChangeRate` (v1.14)

### 3.5 `[turret_NAME]` — Turrets

Turrets fire projectiles. A unit can have up to 30 turrets.

**Required keys:** `x`, `y` (position on the unit sprite)

**Key fields:**
- `projectile` — links to a `[projectile_NAME]`
- `altProjectile` + `altProjectileCondition` — conditional ammo
- `size`, `turnSpeed`, `turnSpeedAcceleration`, `idleDir`
- `delay` (overrides global `shootDelay`), `warmup`, `warmupNoReset`
- `energyUsage`, `resourceUsage` — ammo types
- `limitingAngle`, `limitingRange`, `limitingMinRange`
- `attachedTo`, `slave` — turret linking
- `interceptProjectiles_withTags` — anti-nuke / point-defense
- `laserDefenceEnergyUse`
- `shoot_sound`, `shoot_flame`, `shoot_light`, `recoilOffset`
- `chargeEffectImage`, `warmupStartEffect`
- `onShoot_triggerActions`, `onShoot_playAnimation`, `onShoot_freezeBodyMovementFor`

### 3.6 `[projectile_NAME]` — Projectiles

Define how weapons inflict damage and behave in flight.

**Required keys:** `directDamage` or `areaDamage`, `life`

**Key areas:**
- **Damage:** `directDamage`, `areaDamage`, `areaRadius`, `areaDamageNoFalloff`, `buildingDamageMultiplier`, `shieldDamageMultiplier`, `hullDamageMultiplier`, `armourIgnoreAmount`
- **Damage mutators (v1.13.3):** `mutatorX_ifUnitWithTags`, `mutatorX_directDamageMultiplier`, `mutatorX_changedExplodeEffect`
- **Flight:** `speed`, `targetSpeed`, `ballistic`, `ballistic_height`, `gravity`, `instant`, `turnSpeed`, `wobbleAmplitude`
- **Targeting:** `targetGround`, `targetGroundSpread`, `disableLeadTargeting`, `retargetingInFlight`, `autoTargetingOnDeadTarget`
- **Spawning:** `spawnUnit`, `spawnProjectilesOnExplode`, `spawnProjectilesOnCreate`, `spawnProjectilesOnEndOfLife`
- **Graphics:** `drawType` (0/1/2 for built-in frames), `image`, `frame`, `color`, `trailEffect`, `laserEffect`, `lightingEffect`, `beamImage`, `explodeEffect`
- **Special:** `nukeWeapon`, `convertHitToSourceTeam`, `teleportSource`, `flameWeapon`, `friendlyFire`, `tags`
- **Physics:** `pushForce`, `pushVelocity`, `instantReuseLast` (beam weapons)

### 3.7 `[action_NAME]` / `[hiddenAction_NAME]` — Actions

Actions are the most versatile system. They can trigger almost any behavior.

**Categories of action outcomes:**
- **Conversion:** `convertTo`, `convertTo_keepCurrentFields`
- **Resources:** `addResources`, `addResourcesWithLogic`, `setResourcesWithLogic`, `takeResources*`
- **Spawning:** `spawnUnits`, `produceUnits`, `spawnEffects`
- **Firing:** `fireTurretXAtGround`, `fireTurretXAtGround_withProjectile`, `fireTurretXAtGround_count`
- **Transport:** `addUnitsIntoTransport`, `startUnloadingTransport`, `forceUnloadTransportNow`
- **Waypoints:** `addWaypoint_type` (move/attack/guard/etc.), `addWaypoint_target_nearestUnit_tagged`, `clearAllWaypoints`
- **Attachment:** `attachments_addNewUnits`, `attachments_deleteNumUnits`, `disconnectFromParent`
- **Stats:** `setUnitStats` (dynamic: `maxHp`, `moveSpeed`, `shootDelayMultiplier`, etc.), `resetUnitStats`
- **Memory:** `setUnitMemory`, `updateUnitMemory`, `shrinkArrays`
- **Tags:** `temporarilyAddTags`, `addGlobalTeamTags`, `removeGlobalTeamTags`
- **Team:** `switchToNeutralTeam`, `switchToAggressiveTeam`, `switchToTeam`
- **Messages:** `showMessageToPlayer`, `showQuickWarLogToPlayer`, `showMessageToAllPlayers`
- **Chaining:** `alsoTriggerAction`, `alsoQueueAction`, `otherwiseTriggerAction`
- **Cooldown:** `addActionCooldownTime`, `addAllActionCooldownsTime`, `clearAllActionCooldowns`
- **Position:** `offsetSelfAbsolute`, `teleportTo`
- **Sound:** `playSoundAtUnit`, `playSoundGlobally`, `playSoundToPlayer`

**Triggers (auto-execution without queue):**
- `autoTrigger` (LogicBoolean) — checked on a timer
- `autoTriggerOnEvent` — fired on specific events: `created`, `completeAndActive`, `destroyed`, `killedAnyUnit`, `tookDamage`, `queueItemAdded`, `newMessage`, `teleported`, `teamChanged`, and many more
- `autoTriggerCheckRate` — `everyFrame`, `every4Frames`, `every8Frames`

**UI options:**
- `text`, `description` (support dynamic `%{}` values), `iconImage`
- `pos` (order in UI), `displayType` (none/rally/upgrade/queueUnit/action/infoOnly)
- `isActive`, `isVisible`, `isLocked` — all LogicBoolean
- `price`, `buildSpeed`, `canPlayerCancel`, `allowMultipleInQueue`
- `ai_isHighPriority`, `ai_isDisabled`

### 3.8 `[animation_NAME]` — Animations

Keyframe-based animation system for body, legs, and arms.

**Trigger conditions:** `onActions` — `move`, `attack`, `idle`, `underConstruction`, `queuedUnits`, `repair`

**Keyframes (timeline-based):**
- `body_[time]: {frame: N, scale: F}`
- `leg#[_time]: {dir: D}`
- `arm#[_time]: {x: X, dir: D}`
- `effect_[time]: {name: EFFECT_REF, x: X, y: Y}`

**Blending:** `blendIn`, `blendOut`, `pingPong`
**Direction overrides:** `direction_units`, `direction_strideX/Y`, `direction_starting`

### 3.9 `[effect_NAME]` — Visual Effects

Purely cosmetic, spawned and removed after a lifetime.

**Key fields:**
- `life`, `lifeRandom` — duration
- `image`, `stripIndex` (built-in sets), `color`, `alpha`, `teamColorRatio`
- `scaleTo`, `scaleFrom`, `fadeInTime`, `fadeOut`
- Movement: `attachedToUnit`, `physics`, `physicsGravity`, `atmospheric`
- Offsets: `xOffsetRelative`, `yOffsetRelative`, `xSpeedRelative`, `hOffset`, `dirSpeed`
- `alsoEmitEffects`, `alsoPlaySound`, `spawnChance`
- `createWhenOffscreen`, `createWhenZoomedOut`, `showInFog`
- `total_frames`, `animateFrameStart/End/Speed`, `animateFrameLooping`, `animateFramePingPong`

### 3.10 `[decal_NAME]` — Decals (v1.15p9+)

Advanced graphics system for 2.5D rendering using image stacks.

**Key features:**
- `image` (single) or `imageStack` (voxel-style layers)
- `layer`: `shadow` → `beforeBody` → `afterBody` → `onTop` → `beforeUI` → `inactive`
- `teamColors`, `alpha` (LogicNumber), `isVisible` (LogicBoolean)
- `imageScale`, `imageScaleX/Y` (dynamic values)
- `stack_hOffset`, `stack_frameOffset`, `stack_indexCount`, `stack_drawInReverseOrder`
- Conditional visibility: `onlyWhenSelectedByOwnPlayer`, `onlyTeam`, `onlyWhileActive`, `onlyWithZoomLevelOrMore`
- Marker positioning: `basePosition`, `basePositionFromLegEnd`, `basePositionFromTurret`
- `drawLineTo` — waypoint line rendering
- `onlyOnBodyFrameOf` — frame-specific decals

### 3.11 `[leg_#]` / `[arm_#]` — Limbs

Cosmetic moving parts (numbers only, not names).

**Key fields:**
- `x`, `y`, `attach_x`, `attach_y` — positioning
- `rotateSpeed`, `moveSpeed`, `heightSpeed` — movement
- `holdDisMin`, `holdDisMax`, `hardLimit` — step range
- `image_leg`, `image_foot`, `image_end` — per-part sprites
- `dust_effect`, `drawOverBody`, `spinRate`

### 3.12 `[attachment_NAME]` — Attachments

Slots for stacking units onto a base unit to form compound vehicles.

**Key fields:**
- `x`, `y`, `height` — slot position
- `onCreateSpawnUnitOf` — auto-spawn an attached unit
- `canAttack`, `canBeAttackedAndDamaged`
- `deattachIfWantingToMove`, `lockLegMovement`
- `keepAliveWhenParentDies`, `setDrawLayerOnTop/Bottom`
- `redirectDamageToParent`, `redirectDamageToParent_shieldOnly` (v1.14)
- `addTransportedUnits` — used for transport passenger visual slots

### 3.13 `[canBuild_NAME]` — Build Queues

Defines what the unit can build.

**Key fields:**
- `name` — unit identifier(s) to build, `setRally` for rally point button
- `pos` — UI order
- `price` — override
- `isVisible`, `isLocked`, `isLockedAlt`, `isLockedAlt2` — LogicBoolean controls
- `isLockedMessage` — shown to player
- `addResources` — bonus on build
- `forceNano` — build as building

### 3.14 `[ai]` — AI Behavior

**Key fields:**
- `useAsBuilder`, `useAsTransport`, `useAsHarvester`
- `disableUse` — prevent AI from using
- `aiTags`, `ai_upgradePriority`
- `maxGlobal`, `maxEachBase`, `buildPriority`
- `upgradedFrom` — preserve base counts on upgrade
- `notPassivelyTargetedByOtherUnits`, `lowPriorityTargetForOtherUnits`

### 3.15 `[placementRule_NAME]` — Placement Rules (v1.14)

Constrains where buildings can be placed.

**Key fields:**
- `anyRuleInGroup` — group OR logic
- `searchTags`, `searchTeam`, `searchDistance`, `searchOffsetX/Y`
- `minCount`, `maxCount`
- `excludeIncompleteBuildings`, `excludeNonBuildings`
- `blocksPlacement`, `cannotPlaceMessage`

### 3.16 Resources: `[global_resource_NAME]` / `[resource_NAME]`

**Global resource** — team-shared (like credits), appears in HUD:
- `displayName`, `displayNameShort`, `displayColor`
- `hidden`, `priority`, `iconImage`
- `displayPos`, `displayWhenZero`, `displayDigitGrouping`

**Local resource** — per-unit (like ammo):
- `displayName`, `hidden`
- `equivalentGlobalResourceForAI` — links local to global for AI harvesting

**Usable resources in prices:** `credits`, `energy`, `hp`, `shield`, `ammo`, `setFlag` (0-31), any custom resource name.

---

## 4. Advanced Systems

### 4.1 LogicBoolean System

Many fields accept `LogicBoolean` — a mini-expression language:

```ini
autoTrigger: if self.isInWater and self.energy >= 1
isLocked: if numberOfUnitsInTeam(withTag="factory", lessThan=2)
isVisible: if not self.overWater()
```

**Operators:** `and`, `or`, `not`, `<`, `>`, `<=`, `>=`, `==`, `!=`
**Arithmetic:** `+`, `-`, `*`, `/`, `%`
**Functions:** `select(bool, A, B)`, `distanceBetween(u1, u2)`, `int(x)`, `rnd(min, max)`, `min/max`, `sqrt`, `sin/cos`, `str`, `length`, `substring`, `abs` (v1.16)

### 4.2 Unit References

Actions and logic can reference units dynamically:

| Reference | Meaning |
|---|---|
| `self` | The unit itself |
| `parent` | Transport or attachment parent |
| `attacking` | Current attack target |
| `lastDamagedBy` | Last attacker |
| `thisActionTarget` | Target of the current action |
| `eventSource` | Unit that triggered the event |
| `customTarget1` / `customTarget2` | Configurable references |
| `nearestUnit(...)` | Search for nearest matching unit |
| `transporting(slot=N)` | Passenger in slot |
| `attachment(slot=N)` | Attached unit |

### 4.3 Marker System (v1.15)

Markers are lightweight positional references:

- `getAsMarker()` — snapshot unit position as marker
- `getOffsetAbsolute(x, y, height)` — absolute offset marker
- `getOffsetRelative(x, y, height, dirOffset)` — relative offset marker
- `createMarker(x, y, height, teamId, dir)` — manual marker creation

### 4.4 Unit Memory (v1.15+)

Custom per-unit storage that persists and can be read/written:

```ini
[core]
defineUnitMemory: boolean nukeActive, float experience, unit nextTarget, string customText
@memory fish:unit
@memory bullets:number[]
```

Set via `[action] setUnitMemory:` and read via `memory.NAME` (self) or `readUnitMemory(name, type)` (any unit).

### 4.5 Template System

- `[template_NAME]` — reusable section templates, included via `copyFrom:`
- `@copyFromSection` — pull keys from another section into current
- `@define X: value` — local variable (resolved at load time)
- `@global X: value` — global variable across sections
- `${variable}` — static template variable substitution
- `${section.key}` — reference another section's key at load time
- `%{expression}` — **dynamic** runtime expression (updates every frame, limited to certain fields)
- `all-units.template` — root-level file applied to all `.ini` files

### 4.6 Spawn Parameter Syntax

When spawning units or projectiles, parameters can be appended in parentheses:

```ini
spawnUnits: tank*5(neutralTeam=true, offsetRandomX=20, offsetRandomY=20)
spawnProjectilesOnExplode: shrapnel(offsetDir=90, spawnChance=0.5)
```

Common parameters: `neutralTeam`, `spawnChance`, `maxSpawnLimit`, `offsetX/Y`, `offsetRandomX/Y`, `offsetDir`, `offsetHeight`, `gridAlign`, `skipIfOverlapping`, `addResources`, `recursionLimit`

---

## 5. `mod-info.txt` Format

```ini
[mod]
title: My Custom Mod
description: Adds new tanks and turrets to the game
tags: units, balance, pvp
minVersion: 1.15p9
thumbnail: assets/images/thumb.png
id: my_custom_mod                 # v1.16
requiredMods: base_expansion      # v1.16
requiredModsMessage: Needs base expansion

[music]
sourceFolder: assets/audio/music
whenUsingUnitsFromThisMod_playExclusively: true
```

---

## 6. `all-units.template`

Placed at the mod root, this file is applied to every `.ini` unit automatically:

```ini
[core]
explodeTypeOnDeath: large
energyMax: 20

[action_spawnedInitialize]
autoTriggerOnEvent: created
playSoundAtUnit: ROOT:audio/spawnSound.ogg
```

Ideal for global defaults when switching an entire mod to new mechanics (e.g., streaming costs).

---

## 7. Version Compatibility

| Feature | Minimum Version |
|---|---|
| Core modding (ini, turrets, projectiles) | 1.0 |
| Actions, effects | 1.13 |
| Templates, comments, global resources | 1.13.3 |
| Placement rules, animations | 1.14 |
| Unit memory, markers, logic expressions | 1.15 |
| Decals, 2.5D image stacks | 1.15p9 |
| Array memory, `alsoTriggerActionRepeat`, `forceTransportTargetNow` | 1.15p11 |
| `abs()`, `coalesce()`, `vec2`/`vec3`, `id` in mod-info.txt | 1.16 |

Always set `minVersion` in `mod-info.txt` to your lowest required version.

---

## 8. Key Patterns & Best Practices

1. **Use `all-units.template`** for global changes across your mod.
2. **Use `strictLevel: 1`** in `all-units.template` to catch duplicate key errors.
3. **Template files** (`.template`) reduce repetition — define common turret/projectile/effect blocks once.
4. **`autoTriggerCheckRate: every8Frames`** in `all-units.template` can significantly improve performance on mods with complex auto-triggers.
5. **`copyFrom:`** chains multiple template/ini files together for modular unit definitions.
6. **Tags** (`tags:` in `[core]`) are the primary way to classify units for attack restrictions, transport rules, and logic conditions.
7. **Unit memory** (`defineUnitMemory` + `setUnitMemory`) replaces the old flag-based system for complex per-unit state.
8. **Markers** (`getAsMarker()`) are vastly cheaper than unit references for positional logic.

---

## 9. Common Recipes (from Practice)

### 9.1 Image Asset Paths

All image paths in a mod are **relative to the mod root** (where `mod-info.txt` lives), and must use the `ROOT:` prefix:

```
ConversionMod/
├── mod-info.txt                      ← mod root
├── units/
│   └── unit_myTank.ini
└── images/
    └── myTank.png                    ← asset file
```

```ini
[graphics]
image:        ROOT:images/myTank.png
image_turret: ROOT:images/myTank_turret.png
image_wreak:  ROOT:images/myTank_dead.png
```

Built-in shared assets use the `SHARED:` prefix (no `ROOT:` needed):
```ini
image: SHARED:blank.png       # built-in blank texture
explodeEffect: CUSTOM:myFlash # custom effect in same ini
```

### 9.2 Mod Compatibility First

| Practice | Why |
|---|---|
| Use `ROOT:` prefix for assets | Correct resolution regardless of installation path |
| Use `CUSTOM:` prefix for effects | Avoid name collisions with other mods |
| Use `SHARED:` for built-in assets | No need to redistribute game assets |
| Avoid `overrideAndReplace` for new unit types | Preserves original units for other mods to use |
| Set `id:` in `mod-info.txt` (v1.16+) | Enables clean dependency tracking |

---

*For the complete reference with every field, type, example, and version note, see:*

> **[`./RustedWarfareModdingReference.yaml`](./RustedWarfareModdingReference.yaml)**
