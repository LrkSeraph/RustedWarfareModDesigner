# 文档索引

> 先读 [项目现状](./status.md)；这里只保留当前有效的设计与参考文档。

## 1. 项目

| 文档 | 内容 |
|---|---|
| [status.md](./status.md) | 当前能力、分层、测试规模、已知限制 |
| [roadmap.md](./roadmap.md) | 尚未完成、仍影响后续开发的工作 |
| [README.md](../README.md#构建与测试) | 项目概览、构建与测试命令 |

## 2. 数据层

| 文档 | 内容 |
|---|---|
| [ModCore/README.md](./design/ModCore/README.md) | 设计决策、代码结构、数据流 |
| [DataModel.md](./design/ModCore/DataModel.md) | 不可变工程模型、身份/路径、会话与保存 |
| [JSON-IR.md](./design/ModCore/JSON-IR.md) | 单位 JSON v2 的字段、约束、诊断与版本策略 |
| [ProjectLayout.md](./design/ModCore/ProjectLayout.md) | 工程目录、树形 `units/`、资源、打包与 IO |
| [Converters.md](./design/ModCore/Converters.md) | INI ↔ JSON 转换、错误码、往返契约 |
| [ExistingModImport.md](./design/ModCore/ExistingModImport.md) | 现有模组扫描、树形输出、SHA-256 命名、引用改写 |
| [JSON-Linter.md](./design/ModCore/JSON-Linter.md) | 必要结构、片段/继承豁免、诊断码 |
| [Property-Linter.md](./design/ModCore/Property-Linter.md) | 字段类型、颜色/价格、图片/音频可达性、UI 诊断 |
| [RenderFields.md](./design/ModCore/RenderFields.md) | 哪些 section/字段影响单位渲染、渲染指纹与缓存 key |

## 3. 桌面 UI

| 文档 | 内容 |
|---|---|
| [UI/README.md](./design/UI/README.md) | 页面范围、截图、代码入口、后续方向 |
| [Architecture.md](./design/UI/Architecture.md) | 分层、包结构、状态模型、数据流、线程 |
| [Theme.md](./design/UI/Theme.md) | Material 3 种子色机制、色板、字体、形状、动效与使用规则 |
| [Navigation.md](./design/UI/Navigation.md) | Stage 路由、启动恢复、打开/关闭工程 |
| [WorkspaceUI.md](./design/UI/WorkspaceUI.md) | IDE 外壳、菜单、文件树、标签页、单位页 |
| [UnitPreview.md](./design/UI/UnitPreview.md) | 单位渲染、资源 zip、字段筛选、动画/攻击特效、水下遮罩、能力报告 |
| [MapPreview.md](./design/UI/MapPreview.md) | 原版 TMX 预渲染、Big Island 场景、陆地/空中/水面锚点与打包 |
| [FileTypes.md](./design/UI/FileTypes.md) | 文件分类、文档 key、编辑页面映射 |
| [DragAndDrop.md](./design/UI/DragAndDrop.md) | 各投放区职责、文件树落点策略、ini→JSON IR |
| [MemoryModel.md](./design/UI/MemoryModel.md) | 对象图、生命周期、dirty/保存、缓存与性能 |
| [I18n.md](./design/UI/I18n.md) | 资源文件划分、命名、专有名词、复数与格式参数 |

## 4. 游戏格式参考

| 文档/目录 | 内容 |
|---|---|
| [Mod/RustedWarfare-Mod-Structure.md](./Mod/RustedWarfare-Mod-Structure.md) | Rusted Warfare 模组与单位格式参考 |
| [Mod/RustedWarfareModdingReference.yaml](./Mod/RustedWarfareModdingReference.yaml) | 字段/区段参考数据 |
| [Mod/units/](./Mod/units/) | 131 个单位的样例语料（导入、转换、lint 的回归来源） |
