# MTR 配置文件字段说明

MTR 的配置文件位于游戏或服务器运行目录下的 `config/mtr.json`。游戏内 MTR 设置界面会按 Minecraft 当前语言显示，手动编辑 JSON 时请使用下列原始字段名。

## 客户端（`client`）

| 字段 | 中文说明 |
| --- | --- |
| `chatAnnouncements` | 在聊天栏显示下一站消息 |
| `textToSpeechAnnouncements` | 启用下一站语音报站 |
| `hideTranslucentParts` | 隐藏车辆半透明部件 |
| `languageDisplay` | 指示牌语言显示。可选 `NORMAL`（默认）、`CJK_ONLY`（仅中日韩文字）、`NON_CJK_ONLY`（仅非中日韩文字） |
| `vehicleOscillationMultiplier` | 车辆摇晃效果强度，1.0 为默认强度 |
| `dynamicTextureResolution` | 动态纹理分辨率档位，数值越大纹理分辨率越高 |
| `defaultRail3D` | 以 3D 模型渲染默认轨道 |
| `enableGpuObjInstancing` | 为兼容的 OBJ 轨道启用 GPU 实例化 |
| `enableGpuObjVehicleInstancing` | 为 OBJ 车辆启用 GPU 实例化（实验性） |
| `enableDistantHorizonsRendering` | 安装 Distant Horizons 时渲染远景轨道和列车 |
| `useMTRFont` | 使用 MTR 自定义字体 |
| `disableShadowsForShaders` | 使用光影时禁用阴影 |
| `preloadResourcePattern` | 预加载资源 ID 的匹配正则表达式 |
| `betaWarningVersion` | 已确认测试版提示的版本记录 |

## 服务端（`server`）

| 字段 | 中文说明 |
| --- | --- |
| `webserverPort` | 在线交通地图的 Web 服务端口。默认 8888，设为 0 或负数可关闭该服务 |
| `useThreadedSimulation` | 启用独立线程运行交通模拟 |
| `useThreadedFileLoading` | 启用多线程文件加载 |
| `forceShutDownStrayThreads` | 专用服务器关闭时强制清理残留线程 |
