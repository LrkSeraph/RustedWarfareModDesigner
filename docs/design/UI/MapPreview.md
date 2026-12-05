# 地图预渲染与单位锚点

> 状态：已实现离线 TMX 渲染、Big Island (2p) 场景预渲染、陆地/空中/水面/水下锚点校验，并接入单位预览。
> 关联：[单位预览](./UnitPreview.md) · [渲染字段](../ModCore/RenderFields.md) · [项目现状](../../status.md)

## 1. 目标

单位预览原本使用程序化草地/水面。它稳定，但和游戏里的地形没有关系，也无法回答“这个单位放在地图上是什么样”。

本方案做三件事：

1. 从 `base.apk` 直接读取原版 `.tmx` 与 `assets/tilesets/**`，离线渲染真实地形；
2. 选一张小型原版地图，裁出一块同时包含草地、水面和岸线的场景；
3. 在瓦片网格上验证并导出陆地、空中、水面、水下四类锚点，运行时按单位 `movementType` 选锚点。

不引入地图编辑器、寻路、战争迷雾或动态水面。

## 2. 选图

选用 **`[p2]Big Island (2p)`**：

| 项 | 值 |
|---|---|
| 类型 | 2 人遭遇战 |
| 尺寸 | 180×180 瓦片，20 px/瓦片，3600×3600 px |
| 地面层 | `Ground`，32400 个瓦片 |
| 引用 tileset | 33 个（terrain + ridges + units + misc） |
| 场景裁剪 | 1200×1200 px，从 (865, 1075) 开始 |
| 打包 PNG | 约 399 KiB |
| 锚点 | 陆地 (75,88)、空中 (74,85)、水面 (71,80)、水下 (71,80) |

![Big Island overview](./screenshots/map-big-island.png)

选择理由：

- 2 人图，规模小，但地形元素完整：草地、沙地、河流/海湾、岸线过渡；
- 所选区域在 60×60 瓦片内同时有干净的 7×7 草地、7×7 水面和一条明显的岸线；
- 只打包裁剪区域，不打包 3600² 全图，运行时内存约 5.8 MB，解码快；
- 全图仍可由工具按需重新渲染，PNG 与 JSON 是确定性产物。

## 3. 离线渲染管线

```text
base.apk
  ├─ assets/maps/skirmish/[p2]Big Island (2p).tmx
  └─ assets/tilesets/{terrain,ridges,bitmaps}/*
        │
        ▼
tools/render_map.py
  ├─ TMX 解析：地图尺寸、tileset 列表、Ground 层
  ├─ TSX 解析：外部 tileset、image/margin/spacing/tile properties
  ├─ base64 + gzip 解码 GID 数组；屏蔽翻转位
  ├─ 按 GID 区间找 tileset，按列/行切图
  ├─ 只合成 Ground 层（Items/Units/set 是玩法数据/编辑层）
  ├─ 分类瓦片：water / blocked / grass / deep
  ├─ 搜索岸线并验证锚点
  └─ 输出 terrain.png + map.json
        │
        ▼
tools/package_unit_kit.py
  └─ maps/big-island/{terrain.png,map.json} 写入 unit-kit.zip
        │
        ▼
UnitKit → MapScene → drawMapScene
```

### 3.1 TMX/TSX 路径解析

游戏 APK 的 tileset 路径和 TMX 内的 `source` 不是简单的相对路径：

- 外部 tileset `terrain/Long Grass.tsx` 解析到 `assets/tilesets/terrain/Long Grass.tsx`；
- TSX 内 `bitmaps/longgrass.png` 解析到 `assets/tilesets/bitmaps/longgrass.png`（以 tileset 根为基准，而不是 TSX 目录）；
- 地图内嵌 tileset 的 `terrain/bitmaps/mountain.png` 需要 basename 回退到 `assets/tilesets/bitmaps/mountain.png`；
- `internet/.../misc.png` 也通过 basename 回退。

工具对每个候选路径做存在性检查，最后才按 basename 在 `assets/tilesets/bitmaps/` 内查找，并报告解析到的实际 APK 路径。

### 3.2 瓦片分类

| 集合 | 判定 | 用途 |
|---|---|---|
| `water` | tile property `water`，或 tileset 名含 `water` | 水面单位锚点 |
| `blocked` | `cliff`/`cliff-soft`/`tree`/`trees`/`large-rock`/`small-rock`/`rock`，或 Mountain 山体 | 陆地锚点避让 |
| `grass` | Long Grass / Dirt / Sand / Snow / Ice / Stone 且非水 | 陆地锚点评分 |
| `deep` | tileset 名含 `Deep Water`/`deepwater` | 水下锚点优先 |

`Ground` 层是最终地形；`set` 层是编辑器/作者层，不参与渲染；`Items`/`Units` 是预放置资源与单位，不进入背景。

### 3.3 锚点搜索

在离地图边缘至少 7 瓦片的位置遍历：

1. 陆地候选：7×7 区域内全部 `walkable`（非水、非阻挡），记录离最近清水面的距离；
2. 岸线水面候选：以陆地候选为中心，半径 4–9 瓦片内找 3×3 全水的点（只用于确定岸线方向与构图）；
3. 评分：地图中心度 + 草地权重 + 到水面距离接近 3 瓦片；
4. 空中锚点：陆地→水面方向 55% 处，让镜头同时看到两种地表；
5. 舰船水面锚点：单独搜索 7×7 全水的点，优先靠近岸线场景；这样战列舰不会压在草地上；
6. 水下锚点：在附近水面中选 `deep` 优先、离水面锚点最近且 7×7 全水的点；
7. 校验：陆地 7×7、水面 7×7、水下必须是水、所有锚点距裁剪边缘 ≥64 px，失败直接退出。

最终 `map.json` 中的锚点坐标是**相对于裁剪图的像素坐标**，`tileX/tileY` 保留源地图坐标用于溯源。

陆地锚点额外带 `cameraX/cameraY`：镜头朝岸线偏移 2 瓦片，而单位仍站在锚点上；运行时把单位屏幕原点按 `(anchor - camera)` 反向偏移，既保留合法站位，又让岸线进入画面。水面/水下/空中锚点的 camera 与锚点一致。

## 4. 运行时

### 4.1 资源与加载

- `package_unit_kit.py` 只收集 `maps/**/terrain.png` 与 `maps/**/map.json`，不打包 `anchors.png`/`overview.png` 调试图；
- `UnitKit` 解包 zip；`UnitAssetStore` 按大小写不敏感路径加载 `maps/big-island/terrain.png`；
- `UnitPreviewRepository.loadMap(projectRoot)` 解析 `MapManifest`，构造 `MapScene`；缺失或损坏时返回 null；
- 地图与工程无关，换工程不会换图；工程单位仍按 `projectRoot` 解析。

### 4.2 渲染

```kotlin
fun DrawScope.drawMapScene(
    scene: MapScene,
    size: Size,
    anchor: MapAnchor,
    zoom: Float,
    unitScale: Float,
)
```

- 地图 PNG 是 1:1 源像素（20 px 瓦片）；
- 绘制时按 `unitScale * zoom` 放大。默认 `unitScale=4`，`zoom=0.75`，地图与单位都是 3 倍屏幕像素；
- 这样坦克约 2.4 瓦片宽（游戏内比例），同时视口能看到约 8.7 瓦片，足以露出岸线；
- 滚轮缩放**整个场景**：地图、单位、炮塔和特效同步放大/缩小；
- 使用最近邻采样，和单位贴图一致；
- 地形裁剪始终以锚点为中心，并 clamp 在 PNG 边界内。

### 4.3 锚点选择

| 单位 | `movementType`/状态 | 锚点 |
|---|---|---|
| 地面/建筑 | LAND、NONE、OVER_CLIFF | `land` |
| 飞机/悬浮 | AIR、HOVER | `air` |
| 舰船/潜艇（水面） | WATER 且 `targetHeight >= 0` | `water` |
| 潜艇（水下） | WATER 且 `targetHeight < 0` | `underwater`（缺失回退 water） |

`MapScene.anchor(kind)` 做回退：水下→水面→陆地，空中→陆地，水面→陆地，陆地→水面。即使地图只验证了一两种地表，单位也能显示。

### 4.4 回退

`UnitPreviewPane` 优先使用 `MapScene`；如果 kit 没有地图资源、JSON 解码失败或锚点为空，自动回退到原来的 `buildTerrainMap` 程序化草地/水面。回退路径保留换种子按钮；地图路径隐藏该按钮。

## 5. 生成与打包

```bash
# 1) 预渲染地图（默认就是 Big Island）
python3 tools/render_map.py \
  --apk base.apk \
  --out tools/maps/big-island \
  --debug --overview

# 2) 重新打包运行时 kit
python3 tools/package_unit_kit.py \
  --tar rw_unit_preview_kit_v1.15.tar \
  --apk base.apk \
  --out composeApp/src/commonMain/composeResources/files/unit-kit.zip

# 3) 测试
./gradlew :ModCore:jvmTest
./gradlew :composeApp:desktopTest
```

`--debug` 输出 `anchors.png`（锚点十字与标签），`--overview` 输出 800×800 全图缩略图。两者都不进 kit。

换地图：把 `--map` 指向 APK 内另一个 `.tmx`，`--out` 指向新目录；工具会自动选择锚点并校验。运行时 `UnitPreviewRepository.MAP_DIR` 目前固定为 `maps/big-island`，增加第二张图时需要把地图 id 放进配置。

## 6. 验证

- `MapResourceTest`：从打包后的 `unit-kit.zip` 加载 `MapScene`，检查地图名、1200×1200、陆地/水面/空中锚点；
- `MapSceneTest`：解析 `map.json`，检查裁剪坐标与锚点回退；
- `UnitPreviewTest`：`movementType` → `MapAnchorKind` 的四类映射；
- `render_map.py` 自身在写文件前校验 5×5 陆地、3×3 水面、边缘距离；
- 截图：`unit-preview.png`（陆地）、`unit-preview-bomber.png`（空中）、`unit-preview-water.png`（水面）、`unit-preview-underwater.png`（水下）。

## 7. 限制

- 只渲染 `Ground` 层；预放置单位、资源、装饰物和 `set` 层不进入背景；
- 水面是静态贴图，没有游戏内的波浪动画/折射；
- 锚点是“可渲染位置”，不是完整寻路结果；大地图/建筑仍可能跨到岸线；
- 只验证一张地图；没有地图列表、缩略图选择或地图编辑器；
- 需要 `base.apk` 才能重新生成地图资源；运行时只依赖打包后的 PNG/JSON；
- 地图资源来自原版 APK，仅用于设计器预览。
