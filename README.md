# Vastsea MTR

面向 Minecraft 1.20.1 Forge 和 Fabric 的 MTR 仓库，公共功能通过 Architectury common 模块共享。

| 目录 | 导入来源 | 基线 |
| --- | --- | --- |
| `mtr/` | `Minecraft-Transit-Railway/Minecraft-Transit-Railway` | `739dba4488fd`（4.0.5） |
| `transport-simulation-core/` | `Minecraft-Transit-Railway/Transport-Simulation-Core` | `ecde7247f420`（待与随附核心 JAR 核对） |

## 加载器支持与功能差异

安装对应加载器的 MTR JAR 和 Architectury API 9.2.14 至 9.x。Fabric 端还需要 Fabric API。

- 时刻表、车辆与轨道、配置界面、仪表盘和地图磁盘缓存使用 common 中的公共实现。
- **Forge 专用功能**包括 Distant Horizons 远景列车、远景轨道和对应的车辆距离雾处理。渲染主体已共享到 common，目前由 Forge 的渲染事件适配启用，Fabric 端暂未接入。
- Xaero World Map / JourneyMap 仪表盘地图接入已由 common 共享，Fabric 端的地图模组联动仍待游戏内验证。

## 时刻表

铁路车辆段的「发车计划」页面可以打开时刻表编辑器，并预选车辆段所使用的线路。线路按照交路名称中第一个 `||` 前的名称分组，也支持没有分隔符的路线名称。玩家可以扩展选择范围，编辑运行图与车辆运用表并保存正式任务。发车计划切换到时刻表时自动启用，切换至游戏时间或现实时间时自动停用。修改正式运行图后，使用车辆段的「刷新路径」按钮应用新版本。

铁路仪表盘的「打开时刻表编辑器」会在游戏内显示路线选择界面，确认后打开网页。管理员命令 `/mtr timetable` 也会打开相同的游戏内路线选择界面。时刻表与系统地图使用同一个 MTR 网页服务端口，路径为 `/timetable/`。独立服务器需要允许玩家浏览器访问 MTR 配置的网页端口，反向代理场景可以在服务端设置 `-Dmtr.timetable.url=https://rail.example.com`。原时刻表扩展存档 `data/mtr_timetable_tasks.json` 保存在世界目录下。

## 附属模组兼容性

已有的 Joban Client Mod（JCM）兼容补丁面向 Forge 1.20.1，文件名带 `-r2` 的 `Vastsea-JCM` 用于替换官方 JCM JAR。该补丁与本次 Architectury 迁移版本的二进制兼容性仍待验证。 [兼容包下载](https://github.com/TeamVastsea/vastsea-mtr/releases)

### Distant Horizons

Forge 1.20.1 客户端可选安装 Distant Horizons，接入使用最新的 DH API 7.4.0，并兼容同一 7.x 主版本的更新版。当前推荐 DH 3.5.0。请开启 DH 的 LOD 渲染，并将 DH 视距设得比原版视距更远。Windows 和 Linux 还需开启 **Generic Rendering**（`enableGenericRendering`）。macOS 使用 DH 的原生 OpenGL 渲染，保持 **Generic Rendering** 关闭。 [Distant Horizons 3.5.0 下载](https://modrinth.com/mod/distanthorizons/version/RGAfD4UQ)

原版视距之外，MTR 从资源包加载出的外部部件生成并缓存三档车厢低模，沿用车厢的位置插值和资源包配色。自定义轨道从样式模型取截面，默认平面轨道使用程序生成的钢轨和道床。各档按原始轨道曲线生成，紧弯和变坡处自动加密，显示档位随距离和 DH 的水平质量、最大水平分辨率变化。远景铁路和列车视距取 DH 设置与 64 区块中的较小值。联机时，MTR 客户端通过现有同步协议请求远景数据，服务端无需安装 DH。

MTR 设置中的 **Distant Horizons** 页面显示远景轨道和列车缓存的内存估算与磁盘占用。目前这部分缓存只保存在内存，磁盘占用显示为 0 B。关闭远景渲染会自动清除缓存。手动清除后，离开设置页会按需重建缓存。

其他依赖或附属模组也可能存在兼容问题。欢迎提交 Issue，并附上 MTR、Forge 和相关模组的版本、复现步骤和游戏日志。 [提交 Issue](https://github.com/TeamVastsea/vastsea-mtr/issues/new)

## 构建 monorepo

安装 JDK 21、JDK 17 和 Node.js 20。在仓库根目录使用统一的 Gradle wrapper。两个子构建通过 composite build 直接链接，按项目路径运行任务。

```sh
./gradlew :transport-simulation-core:build
./gradlew :mtr:common:test :mtr:fabric:build :mtr:forge:build -PminecraftVersion=1.20.1
```

完整的 Forge 1.20.1 和网站构建流程（包括生成文件和 npm 构建）运行 `./build-forge.sh`。MTR 产物位于 `mtr/build/release/`。

开发构建会复用当前平台的 meshoptimizer 原生库，缓存按源码哈希保存在 Gradle 用户目录的 `caches/mtr-meshoptimizer/` 下。

正式发布使用 GitHub Actions 的 **MTR Forge and Fabric release build** 工作流。它在 Windows、Linux、macOS 的 x86_64 和 ARM64 环境编译并验证原生库，再将六个平台的库打包进各自的 Forge 和 Fabric JAR。构建完成后下载对应的 `MTR-forge-universal` 或 `MTR-fabric-universal` artifact。已有完整原生资源目录时，也可本地构建 Forge 发布包。

```sh
./build-forge.sh --release /path/to/native-resources
```

发布模式会检查所有原生库和许可证是否齐全，并验证最终 JAR。

MTR 和模拟核心通过 Git subtree 导入。4.0.x 的修复从上游 MTR 的维护分支选择性同步。4.1 的功能从 `stonecutter` 按项回移。
