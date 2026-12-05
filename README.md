# RustedWarfareModDesigner

铁锈战争（Rusted Warfare）模组设计器。单位以 JSON IR 持久化，导入/导出 `.rwmod` 时在边界转换为 `.ini`；桌面端使用 Compose Multiplatform + Material 3。

A desktop mod designer for Rusted Warfare, built with Kotlin Multiplatform and Compose Multiplatform.

> 当前状态、能力边界与已知限制见 [docs/status.md](docs/status.md)；后续计划见 [docs/roadmap.md](docs/roadmap.md)。

![Unit preview](docs/design/UI/screenshots/unit-preview.png)

## 功能

- 打开/新建工程，自动恢复上一次工程；IDE 式文件树、标签页、菜单与状态栏。
- 单位 JSON 的 section/property 编辑，属性类型、图片/音频可达性与目标版本 lint。
- 单位实时预览：原版 Big Island 岸线地图、队伍色、阴影、后景、炮塔/旋翼、动画、移动/攻击、水下遮罩、场景缩放；只有渲染字段变化才重建场景。
- `mod-info.txt`、README/文本、图片预览与音频/二进制占位页。
- `.rwmod` 导入/导出；编辑器与文件树支持拖入 ini/图片/音频，ini 自动转换为 JSON IR。
- 统一的 Material 3 明暗主题与中英文资源。
- Linux/macOS/Windows 桌面端同一套代码，工程内路径统一使用 `/`。

## 技术栈

| 层 | 技术 |
|---|---|
| 核心库 | Kotlin Multiplatform 2.5.0、kotlinx.serialization 1.10.0 |
| 桌面 UI | Compose Multiplatform 1.13.0、Material 3 1.5.0、Navigation 3 1.2.0 |
| 构建 | Gradle 9.6.0、JDK 21 |

版本坐标以 [`gradle/libs.versions.toml`](gradle/libs.versions.toml) 为准。

## 快速开始

### 获取代码

```bash
git clone https://github.com/LrkSeraph/RustedWarfareModDesigner.git
cd RustedWarfareModDesigner
```

### 预构建包

Linux x64 的 app-image 压缩包发布在 [Releases](https://github.com/LrkSeraph/RustedWarfareModDesigner/releases)。解压后运行 `./run.sh` 或 `./bin/lrk.app.rw.mod.designer`，无需单独安装 JDK。

### 环境要求

- JDK 21（仅从源码构建时需要）
- Linux、macOS 或 Windows 桌面环境

### 构建、测试与运行

在仓库根目录执行：

```bash
./gradlew :ModCore:jvmTest       # 核心库测试
./gradlew :composeApp:desktopTest # 桌面端测试
./gradlew build                   # 完整构建
./gradlew :composeApp:run         # 启动设计器
```

Windows（CMD/PowerShell）：

```bat
gradlew.bat :ModCore:jvmTest
gradlew.bat :composeApp:desktopTest
gradlew.bat build
gradlew.bat :composeApp:run
```

`ModCore` 通过 `jvmToolchain(21)` 固定 JDK 版本；依赖坐标以 `gradle/libs.versions.toml` 为准。如果全局 Gradle 缓存不可写，可把 `GRADLE_USER_HOME` 指向一个可写目录。

### 第一次使用

1. 启动后进入 Intro，选择“打开”已有工程或“创建”新工程。
2. 也可以把一个 `.rwmod` 拖入导入对话框，或在文件树/编辑器中拖入 ini、图片、音频。
3. 双击单位文件打开预览与 Units Editor；修改后按 `Ctrl+S` 保存。

## 目录结构

```text
.
├── ModCore/          KMP 核心库：模型、JSON codec、命令、转换器、linter
├── composeApp/       Compose Multiplatform 桌面端：data / viewmodel / ui
├── tools/            地图预渲染、单位 kit 打包、schema 生成脚本
├── docs/             设计文档、截图与 Rusted Warfare 格式参考
│   ├── design/       ModCore 与 UI 设计文档
│   └── Mod/          格式参考、131 个单位样例语料
├── gradle/           版本目录与 Gradle wrapper
├── build.gradle.kts
├── settings.gradle.kts
└── gradle.properties
```

## 设计文档

- [项目现状](docs/status.md)
- [路线图](docs/roadmap.md)
- [文档索引](docs/README.md)
- [ModCore 设计](docs/design/ModCore/README.md)
  - [数据模型](docs/design/ModCore/DataModel.md)
  - [属性 Linter](docs/design/ModCore/Property-Linter.md)
  - [渲染字段](docs/design/ModCore/RenderFields.md)
- [UI 设计索引](docs/design/UI/README.md)
  - [架构](docs/design/UI/Architecture.md)
  - [主题](docs/design/UI/Theme.md)
  - [Workspace UI](docs/design/UI/WorkspaceUI.md)
  - [单位预览](docs/design/UI/UnitPreview.md)
  - [地图预渲染](docs/design/UI/MapPreview.md)
  - [导航与 Stage](docs/design/UI/Navigation.md)
  - [文件类型](docs/design/UI/FileTypes.md)
  - [内存模型](docs/design/UI/MemoryModel.md)
  - [i18n 资源](docs/design/UI/I18n.md)

## 已知限制

- 字段 lint 覆盖标量类型、图片/音频可达性与目标版本；不做枚举、LogicBoolean 与跨引用校验。
- 单位预览尚未实现腿部 IK、贴花、`@copyFromSection`、自定义特效与 golden image 回归。
- 撤销/重做、外部文件监听、标签拖拽排序尚未实现。
- 暂不自动迁移遗留 `.ini` 工程；单个 `.ini` 可拖入文件树转换。

完整清单见 [docs/status.md](docs/status.md)。

## 贡献

欢迎提交 Issue 和 Pull Request。提交前请：

1. 运行 `./gradlew :ModCore:jvmTest :composeApp:desktopTest`。
2. 涉及设计变更时同步更新 `docs/` 下对应文档。
3. 保持现有的分层与 Material 3 约束，不引入硬编码文案或页面级颜色。

## 许可证

源代码与文档采用 [MIT License](LICENSE)。

`docs/Mod/` 下的样例单位、`tools/maps/`、`tools/water/` 与 `composeApp/src/commonMain/composeResources/files/unit-kit.zip` 来自 Rusted Warfare 游戏资源，**不适用 MIT 许可证**，相关权利归游戏作者所有；详见 [NOTICE](NOTICE)。本项目与 Rusted Warfare 官方无隶属关系。
