# Vastsea MTR 性能优化报告

整理日期：2026-12-28。依据 2026-12-27 的性能研究总结、后续 GPU 实例化与 Distant Horizons 配置说明，以及当前仓库提交和实现。目标平台为 Minecraft 1.20.1 Forge，MTR 基线为 4.0.5。

## 已实现的优化

| 优化                      | 状态                       | 实现方式                                           | 主要收益                                   |
|---------------------------|----------------------------|----------------------------------------------------|--------------------------------------------|
| OBJ 轨道 GPU 实例化       | 已合入，实验性，可独立关闭 | 静态网格与材质分批，实例缓冲区保存矩阵、颜色和光照 | 减少大量重复轨道的绘制调用                 |
| OBJ 车辆 GPU 实例化       | 已合入，实验性，可独立关闭 | 复用静态 OBJ 网格，批量绘制支持实例化的部件        | 减少重复车辆模型的绘制调用                 |
| Distant Horizons 远景渲染 | 已合入，可独立关闭         | 运行时生成并缓存三级车辆、轨道 LOD                 | 降低远处交通设施的几何复杂度，扩大可见范围 |

仓库目前没有已提交的 FPS 对比、帧时间表或硬件基准测试报告。上述收益来自代码机制分析，具体提升幅度仍需实测。

## OBJ GPU 实例化

### 提交记录

- `ec66f40`：引入 GPU 实例化基础设施。
- `75f373c`：为 OBJ 轨道添加 GPU 实例化（#2）。
- `a9cef19`：为 OBJ 车辆添加 GPU 实例化（#3）。
- `f054980`：避免车辆实例化在阴影通道重复检查。

GPU 实例化按材质和静态网格分批，将矩阵、颜色及光照写入实例缓冲区，使用 instanced draw 一次绘制多个实例。不能实例化的材质、透明模型、条件部件及不支持实例化的显卡路径使用原有渲染流程。

### 实验性开关

| 功能           | 配置字段                         | 关闭后的渲染路径                          |
|----------------|----------------------------------|-------------------------------------------|
| OBJ 轨道实例化 | `enableGpuObjInstancing`         | 普通轨道渲染                              |
| OBJ 车辆实例化 | `enableGpuObjVehicleInstancing`  | 普通车辆渲染                              |
| DH 远景渲染    | `enableDistantHorizonsRendering` | 原版视距范围内的 MTR 渲染，并清除远景缓存 |

三个开关互相独立。两个 GPU 实例化按钮在优化渲染器可用时启用。

相关代码：[GpuObjRenderer.java](../mtr/fabric/src/main/java/org/mtr/mod/render/GpuObjRenderer.java)、[RailResource.java](../mtr/fabric/src/main/java/org/mtr/mod/resource/RailResource.java)、[VehicleResource.java](../mtr/fabric/src/main/java/org/mtr/mod/resource/VehicleResource.java)、[ConfigScreen.java](../mtr/fabric/src/main/java/org/mtr/mod/screen/ConfigScreen.java)。

### 测量能力

[GpuObjDebugStats.java](../mtr/fabric/src/main/java/org/mtr/mod/render/GpuObjDebugStats.java) 提供实例数量、批次数、回退原因、上传耗时、绘制耗时和渲染失败等统计。这些指标可用于评估绘制调用与帧时间的变化。

## Distant Horizons 远景渲染

### 当前实现

- 远景渲染及设置页已在 `4d8a803` 合入，后续 `794223d` 将项目整合为 Gradle monorepo 并完成 DH API 升级。当前 README 推荐 DH 3.5.0，使用 API 7.4.0 并兼容同一 7.x 主版本的更新版。
- [LodMesh.java](../mtr/fabric/src/main/java/org/mtr/mod/render/LodMesh.java) 使用独立 JNI 封装的 meshoptimizer 1.3 逐级减面，三个级别分别以原始三角形数量的 65%、30%、10% 为目标。UV、材质边界与误差限制可能使实际面数高于目标。车辆按屏幕投影尺寸切换并设置滞回阈值，望远镜放大时优先使用高精度级别。
- [DynamicVehicleModel.java](../mtr/fabric/src/main/java/org/mtr/mod/render/DynamicVehicleModel.java) 与 `BlockbenchElement`、`GroupTransformations`、`ModelPropertiesPart` 提取 OBJ、MQO 和 Blockbench 模型的原始几何、法线、UV 与材质，使用关闭状态的门和原始纹理。远景车厢沿用位置插值，独立转向架按车体位置近似布置。
- [LodModelCache.java](../mtr/fabric/src/main/java/org/mtr/mod/render/LodModelCache.java) 缓存轨道、车辆、源模型部件和异步生成的简化索引，估算缓存内存。设置页支持查看内存、磁盘占用及手动清理，目前缓存仅保存在内存，磁盘占用为 0 B。
- [DistantHorizonsClient.java](../mtr/forge/src/distantHorizons/java/org/mtr/compat/DistantHorizonsClient.java) 将轨道按 16 方块切段，并根据弯道误差递归细分，随距离及 DH 质量切换 LOD。远景距离取 DH 设置与 64 区块中的较小值。
- DH 原生 OpenGL 路径使用 [DistantHorizonsMeshRenderer.java](../mtr/forge/src/distantHorizons/java/org/mtr/compat/DistantHorizonsMeshRenderer.java) 共享各级顶点数据与索引缓存，通过 GPU 实例化绘制原始纹理、材质及光照。轨道和不支持纹理网格的 Generic Rendering 路径使用盒子。
- Forge 1.20.1 优先复用预编译 meshoptimizer JNI 库。首次缺少当前平台的预编译库时使用 CMake、C++ 编译器和 JDK 17 构建，产物按 JNI 源码哈希缓存于 Gradle 用户目录的 `caches/mtr-meshoptimizer/`，后续启动及项目 clean 后均可复用，保持 Minecraft 自带 LWJGL 版本。可通过 `-PmeshOptimizerCmakeExecutable=<路径>` 指定 CMake。发布多平台包时可使用 `-PmeshOptimizerNativesDirectory=<资源目录>` 合并其他平台生成的 `natives/meshoptimizer/<平台>-<架构>/` 目录，包含动态库与许可证。 正式发布由 `.github/workflows/mtr-forge-release.yml` 并行构建 Windows、Linux、macOS 各自的 x86_64 与 ARM64 库，执行 JNI 测试后统一打包。使用 `./build-forge.sh --release <资源目录>` 验证六个平台资源及最终 JAR。
- Forge Mods 列表中的 MTR Config 按钮打开已有的模组配置界面。
- [RenderVehicles.java](../mtr/fabric/src/main/java/org/mtr/mod/render/RenderVehicles.java) 在 DH 接管远处列车时跳过常规车厢绘制。接近常规视距前 224 方块开始准备车体、转向架及 GPU 缓存，并在视距前 128 方块开始准备 LOD；区块已加载时可提前最多 16 方块切到精细模型，采用 32 方块的退出边界。只有精细模型就绪才停止请求 LOD，交接帧根据实际渲染归属避免重复绘制，并绕过过期的异步遮挡判定。
- Forge 1.20.1 的精细车辆在 `AFTER_PARTICLES` 阶段使用世界视角矩阵绘制，避开 DH 对原版画面的渐隐合成。macOS 开发存档已确认精细列车恢复显示且边缘衔接正常。
- [InitClient.java](../mtr/fabric/src/main/java/org/mtr/mod/InitClient.java) 扩展同步半径，加入 500 ms 防抖及移动 16 方块后的请求逻辑。服务端无需安装 DH。

### 性能影响分析

| 维度 | 收益与成本 |
| --- | --- |
| GPU | 远处车辆和轨道采用少量几何体，降低完整模型绘制成本。DH 本身仍需绘制远景，MTR 远景几何也有额外绘制成本。macOS 路径每帧计算可见盒子数量、分配直接缓冲区、上传实例数据并绘制，密集线路下需观察驱动及 GPU 开销。 |
| CPU | 首次访问资源时需提取包围盒、生成三级低模、切分轨道和细分曲线，可能产生短暂卡顿。运行过程中需更新可见轨道段及远景车厢。 |
| 内存 | 缓存包含源包围盒、三级车辆模型、轨道分段和 DH 渲染组，内存随资源复杂度及远景范围增大。设置页为 MTR 缓存估算值，DH 内部内存、native buffer 和显存需要独立测量。 |
| 联机与服务端 | 扩大同步范围可能增加密集线路的响应大小、服务端扫描与序列化成本，以及客户端网络同步压力。 |

DH 通过逐级简化 LOD 扩大视距。较高视距可能增加 RAM、显存及处理负载。出现卡顿时可根据官方说明调整 CPU 预设、绘制分辨率、LOD 水平质量、垂直质量及视距。[Distant Horizons 官方网站](https://www.distanthorizons.io/index.html)

### 待验证事项

- 在关闭 DH 远景渲染、清除缓存后重新启用，确认无需重新进入世界或手动重载资源即可恢复。早期代码评审中发现源模型部件未收集时可能影响重新启用，需在当前版本复测。
- macOS 自定义 OpenGL 路径在大量轨道和列车同时可见时，测量逐帧实例数据上传、帧时间、内存和显存压力。
- 分别测试轨道实例化、车辆实例化及 DH 远景渲染的独立开关及组合，记录 FPS、帧时间、实例数、批次数、回退原因与上传/绘制耗时。
- 在相同场景、视距、硬件和资源包条件下比较各开关开启与关闭状态，联机环境同时记录 TPS、网络吞吐和同步延迟。

## 后续优化跟踪

上游 MTR 4.1 的模拟核心热点优化、循环时间计算修复、车辆同步平滑化等改动见 [MTR 4.1 新特性追踪](mtr-4.1-upstream-tracking.md)。
