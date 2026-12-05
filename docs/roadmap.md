# 路线图

> 只记录尚未完成、仍影响后续开发的工作。当前实现与限制见 [status.md](./status.md)。

## 1. 数据与校验

- 扩展字段 schema：LogicBoolean 语法、枚举值；版本检查已覆盖精确 key 的主线目标，patch 级门槛仍待细化。
- 校验跨引用：`copyFrom`、`turret.projectile`、`canBuild.name`、`effectOnDeath`。
- 资源引用的大小写精确校验、尺寸/编码检查；当前只检查工程内可达性。
- 展开并缓存 `copyFrom`、`@copyFromSection`、`@define`、`${...}` 与 `all-units.template`。
- 为 v2 之后的破坏性 wire 变更设计版本迁移策略；当前只接受 `formatVersion = 2`。

## 2. 编辑器

- 单位预览二期：腿部 IK、贴花、`@copyFromSection`、自定义 `CUSTOM:` 特效、方向帧状态机、golden image 回归。
- 地图二期：多图选择/缩略图、`Items`/装饰层、动态水面、地图锚点微调。
- 撤销/重做：基于稳定 `SectionId`/`PropertyId` 与不可变快照历史。
- 外部文件监听与增量 Refresh；有未保存内容时先提示。
- 文本编辑器：行号、查找替换、语法高亮。
- 标签拖拽排序、中键关闭；文件树内节点拖拽移动。
- 批量编辑/多选、右键更多操作。

## 3. 工程与打包

- 遗留 `.ini` 工程的一键迁移入口（内部仍通过 `ExistingModImporter`）。
- 模板展开后的打包检查；当前只保证路径与引用可被游戏解析。
- 大工程性能：persistent collections、增量树、后台扫描。
- 更完整的导入诊断与可操作修复建议。

## 4. 质量与平台

- Compose UI Test v2：路由、编辑器、对话框、主题快照。
- 截图回归：Intro、Workspace、单位页、`mod-info`、对话框。
- 深色/浅色/高对比度检查；当前默认浅色、不跟随系统，`RWMD_THEME=dark` 可显式覆盖。
- i18n 增加更多 locale、RTL 与截图文案回归。
- `composeApp` 源集拆分：`ui-model` / `ui` / platform data。
- 逐步支持更多 KMP 目标；桌面端仍以 JDK 21 为基线。
