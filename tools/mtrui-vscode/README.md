# MTR UI for VS Code

为 `.mtrui` 文件提供 XML/CEL 混合语法高亮、Java 编译器类型诊断与多画板实时 LCD 预览。预览和游戏共用 `UiCompiler` / `UiPage`，不需要 Rhino 或 JavaScript 替代渲染器。

## 安装

构建 MTR 后，在仓库根目录执行：

```sh
python3 tools/mtrui-vscode/package.py .build/vehicle-ui/mtrui-0.2.4.vsix
code --install-extension .build/vehicle-ui/mtrui-0.2.4.vsix
```

也可在 VS Code 中使用 **Developer: Install Extension from Location...** 选择本目录。Java 需要 17 或更新版本。

## 多画板预览

1. 打开资源包 `assets` 或配置的源码模块目录中的 `.mtrui` 文件，运行 **MTR UI: Open Live Preview**。
2. 点击 **Artboard** 新建画板，或选中画板后点击 **Duplicate** 图标复制。
3. 左侧列表选择画板，右侧 **Properties** 编辑名称、位置、像素尺寸、页面资源 ID、JSON 快照、列车状态和独立时间轴。页面和快照也可以使用文件选择按钮指定。
4. 拖动画板排列，滚轮缩放，Space + 拖动平移，**Fit** 将所有画板置于视野中。修改源码与未保存的导入组件会自动刷新各画板。
5. 每个资源包的画板布局和属性保存到 VS Code 工作区状态，重新打开预览可恢复。项目可用 `mtrui.artboardsPath` 指定初始画板 JSON 数组（每项可包含 `name`、`entry`、`width`、`height`、`x`、`y`、`snapshotPath`、`scenario`、`time`）。初始画板仅在该资源包没有已保存布局时加载。

例如，可以复制一张门屏，分别设置 **In service**、**Left doors open** 和 **Right doors open**，并用不同时间查看中英文轮播。每个画板可以独立播放，最大 30 FPS，播放器以实际经过的时间采样，渲染忙时跳过中间帧；画面无变化时复用上一帧。预览页可位于当前资源包的 assets 目录，或由 `mtrui.sourceRoots` 映射独立源码模块（例如 `{"vastsea_ver3000:ui/": "ver-mainlcd"}`）。映射后的页面继续使用同一资源 ID，未保存的编辑、导入解析和诊断均适用。字体等依赖可以来自额外资源包。

| 快捷键 | 操作 |
|---|---|
| A | 新建画板 |
| V / H | 选择 / 平移 |
| F | 适应所有画板 |
| Ctrl/Cmd + D | 复制选中画板 |
| Delete | 删除选中画板 |

默认输入是扩展随附的双语八站样例。可在单个画板指定自己的 JSON 快照，或配置 `mtrui.snapshotPath`；快照文件或组件变更都会触发预览。资源包相关配置可写入工作区设置：

```json
{
  "mtrui.jarPath": "mtr/fabric/build/libs/fabric-4.0.5.jar",
  "mtrui.assetsRoot": "docs/examples/vehicle-lcd/assets",
  "mtrui.previewWidth": 1200,
  "mtrui.previewHeight": 300
}
```

VER3000 示例需要从原始资源包取得字体。可将该 ZIP 添加到 `mtrui.fallbackAssets`，将画板大小设为 2726 × 240。通过 `mtrui.entry` 指定根页面时，编辑导入的子组件同样刷新根页面预览。

扩展会在一个 Java 进程内复用编译缓存。编译错误在 Problems 面板显示；带表达式位置的 CEL 错误会标记相应范围。

## 命令行

同一个 Java 后端也可直接运行：

```sh
java -Djava.awt.headless=true -cp /path/to/mod.jar org.mtr.mod.ui.UiTool request.json
```

请求支持 `check`、`preview` 和 `benchmark`，字段为 `action`、`assets`、`entry`、`fallbackAssets`，预览/绘制基准另需 `width`、`height`、`snapshot`。基准可指定 `rounds`、`frames`、`stepMillis`。预览可传 `output` PNG 路径，否则返回 Base64 PNG。

连续编辑以 `serve` 参数启动 JSON Lines 服务，每行一个请求，结果返回相同的 `id`。
