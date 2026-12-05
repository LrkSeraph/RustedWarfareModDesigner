# Drag and Drop 设计

> 关联：[Workspace UI](./WorkspaceUI.md) · [文件类型](./FileTypes.md) · [现有模组导入](../ModCore/ExistingModImport.md) · [INI 转换](../ModCore/Converters.md)

## 1. 现状总览

工程里有多处外部文件拖放，彼此职责不同：

| 投放区 | 接收内容 | 行为 | 实现 |
|---|---|---|---|
| Intro | 工程文件夹 | 校验后打开工程 | `IntroStage` + `rememberFileDropTarget` |
| 编辑器文档区 | 图片、音频 | 复制到扁平的 `images/`、`audio/` | `EditorHost` + `rememberFileDropTarget` |
| `.rwmod` 导入对话框 | 单个 `.rwmod` | 填入对话框路径 | `ImportRwmodDialog` + `rememberFileDropTarget` |
| 文件树 | `.ini`、图片、音频 | 按悬停目录落盘；ini 转 JSON IR | `FileTreePane` + `rememberFileTreeDropTarget` |

约束：

- Workspace 自身不做全局文件接收，避免文件树、编辑器和导入对话框争抢事件。
- 文件树使用独立 target，不复用编辑器的回调；编辑器保持“扁平 `images/`/`audio/`”的既有行为。
- 文件树内拖拽移动（项目内节点移动）仍不在当前范围；这里只处理从系统文件管理器拖入的外部文件。

## 2. 文件树实现

### 2.1 两个层次

- **整树空区**：标题、根节点文字、列表下方空白等 `targetDirectory = null`。按类型自动路由：ini → `units/`，图片 → `images/`，音频 → `audio/`。悬停时在文件树内显示局部半透明提示，不覆盖文档区。
- **每个可见行**：目录行落到该目录，文件行落到父目录。行内悬停用 `primaryContainer` 高亮。
- 只要拖放里包含支持的类型，行就注册为 target 并接管放下事件；即使该目录不能接收 ini，也会在放下后明确拒绝，而不是把事件漏给整树空区、悄悄落到 `units/`。
- 不支持的扩展名、文件夹、`.rwmod` 不会点亮文件树。

### 2.2 落点策略

| 文件类型 | 空区（null） | `units/` 或子目录 | 其他目录 |
|---|---|---|---|
| `.ini` | `units/` | 该目录 | 拒绝（`WRONG_DIRECTORY`） |
| 图片 | `images/` | 该目录 | 该目录 |
| 音频 | `audio/` | 该目录 | 该目录 |

- 根目录文件行（如 `mod-info.txt`）的父目录是工程根，按空区规则自动路由。
- 一次拖放可以混合多种类型，逐个文件处理；单个文件失败不阻塞其余文件。
- 文件名沿用 `ProjectSession.sanitizeName` 的规则；同名资源/单位自动追加 `-2`、`-3`。
- 空区自动路由会把图片放到 `images/`、音频放到 `audio/`；ini 里的引用必须写成
  `ROOT:images/<name>` / `ROOT:audio/<name>`。若希望继续用 `image: <name>` 这种同目录写法，
  请把图片拖到该单位文件行上（落到 ini 同目录），不要用空区自动路由。

### 2.3 INI → JSON IR

1. 以 UTF-8 读取源 `.ini`（支持 BOM 与 CRLF，由转换器规范化）。
2. `UnitsIniToJsonConverter.convert` 做语法级转换，得到 `UnitId` + `UnitDocument`；`[comment_*]` 按既有约定丢弃。
3. 目标文件名把 `.ini` 换成 `.json`，只在 `units/**` 下创建；路径冲突追加序号。
4. 若源里的 UUID 与工程已有单位冲突，生成新的 `UnitId`，不覆盖现有单位。
5. `repository.writeUnit` 写出 v2 JSON，随后 `ProjectCommand.AddUnit` 更新不可变模型；失败时模型不变，并报告具体错误。
6. 成功后选中新文件并展开目标目录，不自动打开标签页；用户可继续拖入多个单位。

转换是语法级的：不展开 `copyFrom`、`@copyFromSection`、`@define`、`${...}` 或模板；与 `ExistingModImporter` 的行为一致。

### 2.4 结果与提示

`ResourceImportResult` 区分：

- `added`：按原样复制的图片/音频；
- `converted`：由 ini 生成并写入 JSON IR 的单位；
- `rejected`：`UNSUPPORTED`、`INVALID_NAME`、`COPY_FAILED`、`CONVERSION_FAILED`、`WRONG_DIRECTORY`。

`ProjectSession` 不生成用户文案；`WorkspaceStage` 用中英文资源把结果映射成 Snackbar。编辑器和文件树共用同一套结果映射，但“不支持类型”的提示文案分开，因为编辑器不接收 ini。

## 3. 测试

- `FileDropPolicyTest`：扩展名分类、空区/目录落点、ini 目录限制、行目录推导。
- `ProjectSessionTest`：ini 转换写入、悬停目录、空区路由、非 `units/` 拒绝、转换失败、重复 UUID/路径后缀。
- `UnitAssetStoreTest` / `ProjectResourceIndex`：预览与 lint 都只接受 ini 同目录或 `ROOT:` 精确路径，不把 `images/` 当作隐式搜索目录。
- `ConverterTest`：INI ↔ JSON 的既有转换契约。

## 4. 当前限制与后续

- 不递归导入文件夹，不在文件树接收 `.rwmod`（仍走导入对话框）。
- 不做拖拽源，不支持项目内节点移动、标签排序。
- 没有撤销/重做；批量拖放逐项报告，不提供整批确认。
- 编辑器仍只接收图片/音频；如需统一，可后续把编辑器也接到 `importDroppedFiles`，但要先确定它是否应尊重文档所在目录。
