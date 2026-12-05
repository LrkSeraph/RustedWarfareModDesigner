# 文件类型与编辑页面

> 关联：[架构](./Architecture.md)、[Workspace UI](./WorkspaceUI.md)、[主题](./Theme.md)、[数据模型 v2](../ModCore/DataModel.md)

## 1. 目标

工程目录里有多类文件：

| 路径/扩展名 | 内容 | 编辑方式 |
|---|---|---|
| `units/**/*.json` | 单位 JSON IR | 专用 Units Editor（section/property） |
| `mod-info.txt` | 模组元信息 INI | 专用表单编辑器 |
| `README.md` | 工程说明 | 文本编辑器 |
| `*.template`、`all-units.template` | 模板文本 | 文本编辑器 |
| `*.txt`/`*.md`/`*.ini`/`*.json`/`*.yaml` 等 | 普通文本 | 文本编辑器 |
| `images/**`、图片扩展名 | 图片资源 | 图片预览 |
| `audio/**`、音频扩展名 | 音频资源 | 占位/不支持预览 |
| 其他二进制 | 未知 | 不支持页面（路径与大小） |

分类集中在 ModCore 的 `ProjectFileClassifier`，树、编辑器、导入器、打包共用，避免四处散落扩展名判断。

## 2. ProjectFileKind

```kotlin
enum class ProjectFileKind {
    UNIT_JSON, MOD_INFO, README, TEXT, IMAGE, AUDIO, BINARY;
    val isText: Boolean
        get() = this == TEXT || this == README || this == MOD_INFO
}
```

规则：

- `units/**/*.json` → `UNIT_JSON`（大小写不敏感）；
- 工程根 `mod-info.txt` / `README.md` 才是 `MOD_INFO` / `README`；`units/README.md` 是普通文本；
- 文本/图片/音频扩展名集中定义；
- 路径使用 `ProjectPath`（工程相对、`/` 分隔），并按 Windows 可移植文件名规则校验。

## 3. 分类与索引

```kotlin
object ProjectFileClassifier {
    fun classify(path: ProjectPath): ProjectFileKind
    fun shouldIndex(path: ProjectPath): Boolean  // 树/模型
    fun shouldPackage(path: ProjectPath): Boolean // 打包，额外排除 .rwmod/.zip
    fun isText(path: ProjectPath): Boolean
    fun isModInfo(path: ProjectPath): Boolean
    fun isRootReadme(path: ProjectPath): Boolean
}
```

`shouldIndex` 排除：

- 以 `.` 开头的隐藏文件/目录；
- `build/`、`node_modules/`、`out/`；
- `*.removed` 备份。

## 4. 文档键与 EditorHost

```kotlin
sealed interface DocumentKey {
    data class Unit(val id: UnitId) : DocumentKey
    data class File(val path: ProjectPath) : DocumentKey
}
```

- 单位标签页用 `UnitId`，重命名单位不重建 tab；
- 文本/图片/`mod-info` 用路径。

`EditorHost` 只依赖 `DocumentKey` 与 `ProjectFileKind`：

```kotlin
when (active) {
    is DocumentKey.Unit -> UnitPreviewPane + UnitEditorPage
    is DocumentKey.File -> when (classifier.classify(path)) {
        MOD_INFO -> ModInfoEditorPage
        README, TEXT, UNIT_JSON -> TextEditorPage
        IMAGE -> ImagePreviewPage
        AUDIO, BINARY -> UnsupportedEditorPage
    }
}
```

若 `ProjectEntry.UnloadedUnit`，即使 kind 是 `UNIT_JSON` 也用 `TextEditorPage` 打开原始文本，并提示修复后刷新。

## 5. 新增文件类型

1. 在 `ProjectFileKind` 增加枚举值（仅当语义确实不同）。
2. 在 `ProjectFileClassifier` 增加路径规则/扩展名集合。
3. 新建 `ui/editors/XxxEditorPage.kt`，输入是当前文档 + 意图回调，不直接读文件。
4. 在 `EditorHost` 增加分支。
5. 如需新缓冲，在 `WorkspaceState`/`ProjectSession` 增加对应内容与 revision；不要建立第二份长期副本。
6. 补充分类与 Session 测试。

## 6. 各编辑页面

### 6.1 UnitEditorPage

- 输入：`UnitAtPath`（id + path + `UnitDocument`）+ `onDocumentChange`。
- 布局：工具条（单位名、路径、Add Section）；section 卡片列表。
- 每个 section：名称、属性数、添加属性、删除 section；
- 属性行：key、value、删除；行 key 使用 `PropertyId`，section key 使用 `SectionId`。
- lint 消息显示在属性行下方，不再使用行尾警告图标；值框边框仍标 `error`。
- 操作经 `UnitDocumentEditor` 生成新文档，再交给 `ProjectSession.editUnit`。
- 编辑期间允许保留空白属性行；保存时 `UnitDocument.withoutBlankProperties()` 清理完全空白的 key/value 行，避免写出非法 INI。
- 700ms 防抖保存；`Ctrl+S` 立即保存。

### 6.2 UnitPreviewPane

占位页面，显示：

- 单位名、UUID、路径、section/property 数量；
- `core` 的 radius/mass/price/maxHp；
- “预览尚未实现”。

后续可接图片合成、炮塔位置、动画帧。

### 6.3 ModInfoEditorPage

- 输入：`ModInfo`（不可变）+ `onChange` + `onSave`。
- 字段：title、description、tags、target version、id；依赖字段按目标版本显示。
- Target version 只列出主线 `1.13`/`1.14`/`1.15`/`1.16`，不显示 `All` 或 patch 版本。
- 导入的 `minVersion` 若是 patch 版本（如 `v1.15p9`），编辑器映射到 `1.15`；重新选择同一主线不会改写 patch 值。
- `requiredMods` / `requiredModsMessage` 从 1.16 起才显示；低于 1.16 时隐藏，已有值仍保留在模型中。
- 未知键保留在 `ModInfo.extras` 并原样写回。
- 标签/依赖列表使用逗号分隔的本地 view state，避免输入中间态被吃掉。

### 6.4 TextEditorPage

- 输入：`text`、`onChange`、`onSave`、`dirty`、`title`。
- 全高文本域；UTF-8；dirty 圆点来自 Session revision。
- 关闭前询问保存/丢弃/取消。
- 当前不做语法高亮/行号。

### 6.5 ImagePreviewPage

- 读取字节，Skia 解码为 `ImageBitmap`；失败显示错误。
- 不缓存整工程图片，离开页面即释放。

### 6.6 UnsupportedEditorPage

- 显示路径、大小、扩展名；不把二进制当文本编辑。

## 7. 文件树图标

| 类型 | 图标 |
|---|---|
| 目录 | `Folder` / `FolderOpen` |
| UNIT_JSON | `PrecisionManufacturing` |
| MOD_INFO | `Settings` |
| README/TEXT | `Description` |
| IMAGE | `Image` |
| AUDIO | `AudioFile` |
| BINARY | `InsertDriveFile` |
| UnloadedUnit | 同 UNIT_JSON，可加警告色 |

## 8. 双击与右键

- 双击文件 → `openDocument(path)`；双击目录 → 展开/折叠。
- 右键文件/目录：Open / New Unit / New Folder / Rename / Delete / Refresh / Copy Path。
- 菜单项按节点类型启用；Delete 先确认，移动到 `.removed`。
- New Unit 只在目录下可用；路径经 `ProjectPath`/分类器校验。

## 9. 拖放资源

- 编辑器区域接受图片/音频文件拖入；其他扩展名不复制，只用 Snackbar 提示。
- 图片复制到 `images/`，音频复制到 `audio/`，保持扁平布局；同名文件自动加 `-2`、`-3` 后缀。
- 文件树使用独立 target，接受 ini/图片/音频：
  - 拖到目录行时落到该目录，拖到文件行时落到父目录；拖到空区时按类型路由到 `units/`、`images/`、`audio/`。
  - `.ini` 先经 `UnitsIniToJsonConverter` 转成 JSON IR，再按 `units/**` 路径写入；文件名去掉 `.ini` 换成 `.json`，重名追加 `-2`，重复 UUID 自动生成新身份。
  - ini 只能落在 `units/` 或子目录；图片/音频保留悬停目录。非法文件名、转换失败、目录不合法逐项在 Snackbar 报告。
- 复制/转换成功后立即写入工程索引，树、lint 资源索引和标签页无需 Refresh。
- `.rwmod` 的拖放只在导入对话框内处理，不会在 Workspace 全局自动触发导入。

## 10. 编码与安全

- 路径统一 `ProjectPath`；拒绝绝对路径、盘符、`..` 跳出、非法字符。
- 文本 UTF-8；保留原始换行。
- 删除单位：磁盘备份后从 `entries` 移除，并关闭 Unit tab。
- 重命名：单位只改 key；文本/资源迁移 `DocumentKey.File` 与文本缓冲。
- 保存使用原子写；失败保留 dirty。

## 11. 测试清单

- 分类：根 mod-info/README、units `*.json`、大小写扩展名、未知扩展名。
- 索引：隐藏文件、`build/`、`.removed` 排除。
- 派生树：units 优先、空目录、unloaded 节点。
- Session：打开单位/文本、重命名单位保持 tab、删除关闭 tab、revision 保存。
