# RustedWarfareModDesigner

铁锈战争（Rusted Warfare）模组设计器。单位以 JSON IR 持久化，导入/导出 `.rwmod` 时在边界转换为 `.ini`；桌面端使用 Compose Multiplatform + Material 3。

![Unit preview](docs/design/UI/screenshots/unit-preview.png)

## 功能

- 打开/新建工程，自动恢复上一次工程；IDE 式文件树、标签页、菜单与状态栏。
- 单位 JSON 的 section/property 编辑，属性类型、图片/音频可达性与目标版本 lint。
- 单位实时预览：原版 Big Island 岸线地图、队伍色、阴影、后景、炮塔/旋翼、动画、移动/攻击、水下遮罩、场景缩放；只有渲染字段变化才重建场景。
- `mod-info.txt`、README/文本、图片预览与音频/二进制占位页。
- `.rwmod` 导入/导出；编辑器与文件树支持拖入 ini/图片/音频，ini 自动转换为 JSON IR。
- 统一的 Material 3 明暗主题与中英文资源。
- Linux/macOS/Windows 桌面端同一套代码，工程内路径统一使用 `/`。

## 目录结构

```text
.
├── ModCore/          KMP 核心库：模型、JSON codec、命令、转换器、linter
├── composeApp/       Compose Multiplatform 桌面端：data / viewmodel / ui
├── tools/            地图预渲染、单位 kit 打包、schema 生成脚本
├── docs/             设计文档、截图与 Rusted Warfare 格式参考
├── gradle/           版本目录与 Gradle wrapper
├── build.gradle.kts
├── settings.gradle.kts
└── gradle.properties
```

## 构建与测试

需要 JDK 21。在仓库根目录执行：

```bash
./gradlew :ModCore:jvmTest
./gradlew :composeApp:desktopTest
./gradlew build
./gradlew :composeApp:run
```

Windows（CMD/PowerShell）：

```bat
gradlew.bat :ModCore:jvmTest
gradlew.bat :composeApp:desktopTest
gradlew.bat build
gradlew.bat :composeApp:run
```

`ModCore` 通过 `jvmToolchain(21)` 固定 JDK 版本；依赖坐标以 `gradle/libs.versions.toml` 为准。如果全局 Gradle 缓存不可写，可把 `GRADLE_USER_HOME` 指向一个可写目录。

## 文档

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

## 推送到 GitHub

仓库已初始化，`main` 为默认分支。创建 GitHub 空仓库后执行：

```bash
git remote add origin git@github.com:<你的用户名>/RustedWarfareModDesigner.git
git push -u origin main
```

也可以使用 HTTPS：`https://github.com/<你的用户名>/RustedWarfareModDesigner.git`。

## 第三方资源

`docs/Mod/` 下的样例单位、`tools/` 下的地图素材与 `composeApp/.../unit-kit.zip` 来自 Rusted Warfare 游戏资源，仅用于格式研究、导入回归与预览渲染；相关权利归游戏作者所有。本项目与 Rusted Warfare 官方无隶属关系。
