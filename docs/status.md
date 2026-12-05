# 项目现状

> 更新：2026-12-05
> 构建：[README.md](../README.md#构建与测试)
> 文档索引：[docs/README.md](./README.md)
> 设计：[ModCore](./design/ModCore/README.md) · [UI](./design/UI/README.md) · [主题](./design/UI/Theme.md)

## 1. 定位

Rusted Warfare 模组设计器：以 JSON IR 编辑单位，导入/导出 `.rwmod` 时在边界转换为 `.ini`。工程由 `ModCore`（KMP 核心库）和 `composeApp`（Compose Multiplatform 桌面端）组成。

当前能力：

- 打开/新建工程，自动恢复上一次工程；
- IDE 式文件树、标签页、菜单与状态栏；
- 单位 JSON 的 section/property 编辑，32 dp 紧凑属性行；
- 属性类型（整数/数字/布尔/颜色/价格）、图片/音频可达性与目标版本 lint；图片可达性严格按引擎锚点（ini 同目录或 `ROOT:` 精确路径），不把 `images/` 当隐式搜索目录；
- `mod-info.txt` 表单：目标版本只取 1.13–1.16 主线，依赖字段仅 1.16 显示；
- 文本编辑、图片预览、音频/二进制占位；编辑器内拖入图片/音频；文件树独立接收 ini/图片/音频拖放，ini 自动转换为 JSON IR；
- 单位实时预览：原版 Big Island 岸线地图（按 `movementType` 选择陆地/空中/水面/水下锚点，地图缺失时回退预渲染草地/水面）、默认队伍色、阴影、`image_back` 后景、炮塔/旋翼、动画、移动/攻击模式、空中单位上下浮动、bomber 落地/起飞、水下遮罩、滚轮缩放整个场景（地图、单位与特效同步）、小车身目标替身、按 `canAttack` 过滤的多炮塔索敌、炮塔待机旋转/充能、`isFixedFiring`、instant 光束；
- 渲染字段筛选与指纹：只有 `UnitRenderFields` 判定为视觉/布局/运动的 section/key 才触发场景重建，价格/AI/音效编辑不刷新预览；`UnitPreviewRepository` 缓存 32 个场景；
- `.rwmod` 导入（对话框内拖放）与导出；
- 按文件增量、原子保存；损坏单位可见、可编辑原始文本；
- 统一的 Material 3 主题：灰/绿种子色、完整明暗色板、15 级字体、形状与动效；默认浅色，暂不跟随系统；
- 中英文资源按区域拆分，产品名/`section` 等专有名词不翻译；
- Linux/macOS/Windows 桌面端：模型内 `/` 路径与原生路径互转，Windows 保留名/结尾点空格/大小写冲突/仅大小写重命名均按 Windows 文件系统规则处理；构建提供标准 Gradle wrapper（`gradlew` / `gradlew.bat`）。

## 2. 分层

```text
ModCore
├── commonMain  纯模型、JSON codec、命令、分类器、转换器、linter
└── jvmMain     工程 IO、归档、现有模组导入器

composeApp
├── data        Repository / FilePicker / RecentProjectStore
├── viewmodel   ProjectSession / WorkspaceState / ViewModel
└── ui          theme / stages / components / editors
```

`commonMain` 不依赖 `java.io`、`java.nio`、`java.util.zip`。工程 IO 与 Swing 文件选择器只在 JVM/桌面层出现。

## 3. 数据模型

工程是不可变快照：

```kotlin
data class ModProject(
    val info: ModInfo,
    val entries: Map<ProjectPath, ProjectEntry>,
    val emptyDirectories: Set<ProjectPath>,
)

sealed interface ProjectEntry {
    data class Unit(val id: UnitId, val document: UnitDocument) : ProjectEntry
    data class UnloadedUnit(val issue: ProjectIssue) : ProjectEntry
    data object File : ProjectEntry
}
```

- `UnitId` 是单位身份，路径只是 `entries` 的 key；重命名不改变身份。
- `entries` 同时覆盖单位、资源、文本、`mod-info` 与 README；树、导出、删除共用它。
- section/property 保持顺序、重复键和原始字符串；未知 JSON 字段进入 `extras` 并保留。
- 磁盘 JSON 只接受 `formatVersion = 2`；其他版本成为 `UnloadedUnit`，不静默改写。
- 详细规范：[DataModel.md](./design/ModCore/DataModel.md)、[JSON-IR.md](./design/ModCore/JSON-IR.md)。

## 4. 保存与会话

- `ProjectSession` 持有唯一 `WorkspaceState`；单位/`mod-info`/文本各自只有一份权威内容。
- 每个文档有 `Revision(current, saved)`；`dirty = current != saved`。
- 保存只写 dirty 文件，使用同目录临时文件 + `ATOMIC_MOVE`；保存期间的新编辑保持 dirty。
- 删除先移动到 `.removed`，成功后才更新模型。
- 保存时清理完全空白的属性行；加载时损坏单位仍进入树并可编辑原始文本。
- 关闭窗口时在 IO 协程中 flush 待保存内容，再回到 EDT 退出；不会在 EDT 上 `runBlocking` 与自动保存互锁，动画播放中也能正常关闭。
- 拖入编辑器的图片/音频复制到 `images/`/`audio/`；拖入文件树的文件按悬停目录落盘，空区按类型路由到 `units/`、`images/`、`audio/`，ini 先转换再写入 JSON IR；更新工程索引并用 Snackbar 报告。`.rwmod` 只在导入对话框内接收拖放。

## 5. UI 与主题

- 全部页面使用 `androidx.compose.material3`；无 Material 2 页面。
- 主题入口：`composeApp/.../ui/theme/Theme.kt`。
- 种子色：绿 `#097109`，灰 `#545454` / `#595959` / `#747474`。
- 静态色板由官方 Material Color Utilities 生成，明暗两套角色都完整；字体、形状、动效集中在主题层。
- 颜色与角色的映射、生成方式和 UI 使用规则见 [Theme.md](./design/UI/Theme.md)。
- 文案规范、资源文件划分与专有名词策略见 [I18n.md](./design/UI/I18n.md)。

## 6. 构建与测试

```bash
./gradlew :ModCore:jvmTest
./gradlew :composeApp:desktopTest
./gradlew build
./gradlew :composeApp:run
```

当前测试规模：**87 个 ModCore 测试**、**71 个 composeApp 桌面测试**。

测试类覆盖：

| 范围 | 测试 |
|---|---|
| 路径/模型 | `ProjectPathTest`、`FileNameRulesTest`、`PathNamingTest`、`ProjectTreeBuilderTest` |
| JSON/codec | `UnitJsonCodecTest`、`ModInfoCodecTest` |
| 命令 | `ProjectEditorTest`、`UnitDocumentEditorTest` |
| 转换/lint | `ConverterTest`、`ModUnitJsonLinterTest`、`UnitPropertyLinterTest`、`TargetVersionTest`、`UnitRenderCapabilitiesTest`、`ResourceReferenceTest` |
| IO/导入 | `ProjectIoTest`、`ExistingModImporterTest`、`LocalProjectRepositoryTest` |
| 会话/路由/资源 | `ProjectSessionTest`、`WorkspaceSessionRegistryTest`、`AppRouteTest`、`ProjectFileClassifierTest`、`FileDropPolicyTest`、`I18nResourcesTest`、`PathInputTest` |
| 预览 | `UnitPreviewTest`、`UnitAssetStoreTest`、`MapSceneTest`、`MapResourceTest`、`UnitKitSmokeTest`、`TeamColorTest`、`UnitKitResourceTest` |
| 渲染字段 | `UnitRenderFieldsTest` |

## 7. 已知限制

- 字段 lint 覆盖标量类型、图片/音频可达性与目标版本；版本检查只对参考表中有精确 `version_added` 的 key 生效，且同一主线内不区分 patch；不做枚举、LogicBoolean、跨引用校验。
- 预览和图片 lint 共用“ini 同目录 / `ROOT:` / `SHARED:` / `CORE:`”四个锚点，不搜索工程根、`images/` 或唯一 basename；文件在 `images/` 时必须写 `ROOT:images/...`。
- 资源匹配大小写不敏感，Linux 上的大小写错误可能漏报；不校验图片尺寸/格式/音频编码。
- 工程文件名按 Windows 可移植规则校验：拒绝 `<>:"/\|?*`、结尾 `.`/空格与 `CON`/`PRN`/`AUX`/`NUL`/`COM1–9`/`LPT1–9`；Linux 上含这些名字的旧工程会显示路径非法，而不是带到 Windows 后才失败。
- Windows 仅大小写重命名会经过临时文件；若目标文件被其他进程占用，仍会报告失败。
- 音频不在渲染管线内，lint 仍保留较宽松的单位目录/工程根/basename 查找，可能漏报非标准音频路径。
- 不展开 `copyFrom` / `@copyFromSection` / `@define` / `${...}` / 模板。
- ViewModel/Snackbar/启动错误文案仍有硬编码中文，尚未全部走 i18n 资源。
- 外部文件改动需要显式 Refresh；有未保存内容时先保存。
- `mod-info.txt` 的注释与空行不保留；未知键保留并回写。
- 不自动迁移遗留 `.ini` 工程；可把单个 `.ini` 拖入文件树转换，整工程迁移仍使用 `.rwmod` 导入或目录导入入口。
- 单位预览已可渲染车体/后景/炮塔/旋翼/阴影/移动/攻击，但未实现腿部 IK、贴花、`@copyFromSection`、自定义特效模板与 golden image 回归；kit 未收录原版 Builder 贴图，攻击目标用 `scout` 小车身替身；`landOnGround` 起落为模式级切换，没有逐帧过渡动画；地图只验证 Big Island 一张图且只渲染 Ground 层，水面是静态贴图；程序化草地/水面保留为回退；水下遮罩仍是近似，没有真实折射、浮力或水面交互。
- 主题默认浅色，系统明暗自动跟随暂时关闭；`RWMD_THEME=dark` 仍可显式覆盖。
- `mod-info` 的目标版本只提供主线；导入的 patch `minVersion` 会映射到主线，重新选择同一主线不会丢失 patch，但无法在 UI 中直接选择 patch。
- 低于 1.16 时依赖字段隐藏；若导入文件已带依赖值，模型仍保留但界面上不可见。
- 打包不包含单位 JSON；导出时转换为 `.ini`。
- 撤销/重做、外部文件监听、标签拖拽排序、文件树内节点拖拽移动尚未实现；文件树外部拖入只处理 ini/图片/音频，不递归导入文件夹或 `.rwmod`，ini 拖到非 `units/` 目录会被拒绝。

## 8. 下一步

只保留仍对未来开发有意义的方向：

1. 枚举、LogicBoolean lint；更细的 patch 级版本门槛。
2. 跨引用（`copyFrom`、turret → projectile、`canBuild.name`）。
3. 模板/`copyFrom` 展开与缓存。
4. 单位预览二期：腿部 IK、贴花、自定义特效、方向帧、golden image。
5. 地图二期：多图选择、地图锚点缩略图、Items/装饰层、动态水面。
6. 撤销/重做（稳定节点 ID 已具备）。
7. 标签排序、文件树内节点拖拽移动、文本编辑器的行号/查找/高亮。
8. Compose UI Test v2 与截图回归。
9. `composeApp` 源集进一步拆分为 `ui-model` / `ui` / platform data。

路线图见 [roadmap.md](./roadmap.md)。
