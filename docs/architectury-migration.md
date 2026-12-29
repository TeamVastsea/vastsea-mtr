# Vastsea MTR Architectury 迁移方案

## 目标和范围

固定 Minecraft 1.20.1，正式支持 Forge 47.x 和 Fabric 两种加载器，使用 Java 17 和 Mojang 官方映射。以当前 Vastsea MTR 4.0.5 派生版本为行为基线，保留时刻表、车辆同步、GUI、GPU 实例化、Distant Horizons、meshoptimizer 等已有功能。

采用 Architectury Plugin、Architectury Loom 和 Architectury API 9.2.14。前两者负责公共源码编译、平台开发环境、重映射和发布产物，API 负责通用注册、事件、网络及加载器差异。1.20.1 固定版本无需引入 Stonecutter。

API 9.2.14 有对应的 [Forge 和 Fabric 发行版](https://modrinth.com/mod/architectury-api/changelog?g=1.20.1)。构建插件版本须以 [官方 1.20.1 Forge-Fabric Mixin 模板](https://github.com/architectury/architectury-templates/releases) 为起点实测并锁定。当前根 wrapper 使用 Gradle 9.9.4，不能预设旧版 Loom、Shadow 及现有 Gradle 组合兼容。第一阶段验证工具链后确定固定版本，必要时让 MTR 子构建使用独立的兼容 wrapper，保持根构建和核心开发可用。游戏运行和发布字节码仍以 Java 17 为目标。

## 目标模块结构

```text
vastsea-mtr/
├── transport-simulation-core/   # 纯 Java 模拟、数据、HTTP 与时刻表
├── mtr/
│   ├── common/                 # 游戏公共逻辑、资源、通用 Mixin
│   ├── fabric/                 # Fabric 入口及平台专用集成
│   ├── forge/                  # Forge 入口及平台专用集成
│   ├── meshoptimizer-native/   # JNI 与原生库
│   └── website/                # 游戏配套 Web 前端
└── docs/
```

common 以 Minecraft 1.20.1 官方 Mojmap、Architectury API、模拟核心和共享第三方库为基础，生成器与资源处理任务直接放在 common。Forge/Fabric 模块依赖公共模块；框架覆盖不到的加载器调用集中在对应平台，优先使用已有的原生 API、Mixin 或少量功能专用的 `@ExpectPlatform` 方法。

将现有 `fabric/src/main/java/org/mtr/mod`、`legacy`、共享资产和数据迁入 common，取消 Forge 的源码复制机制。平台入口、模组元数据、客户端可选依赖、加载器特有的访问控制保留在平台模块。每个平台生成自己的发布 JAR，按模组元数据要求安装对应的 Architectury API，Fabric 还需要所声明的 Fabric API 依赖。

## 模拟核心是否保留独立

建议保留在同一 monorepo 中，继续作为独立的纯 Java Gradle 构建及可测试库。现有 186 个受 Git 跟踪的核心主源码 Java 文件中，没有发现 Minecraft、Forge、Fabric 或 Minecraft-Mappings 的直接引用。模拟、运行图、路径计算、车站和车辆数据、HTTP 服务本身可以独立测试和复用，所有游戏事件、方块、实体和渲染留在 MTR 的 common 或平台模块。

真正需要解决的是核心源码与实际打包版本的脱节。当前 `mtr/build.gradle` 依赖随附的 Transport-Simulation-Core JAR，再通过 prepareTimetableCore 将 8 个替换类和新时刻表包复制编译，同时替换重定位的依赖名称及 Math.clamp。独立核心源码的 Java toolchain 是 21，Minecraft 1.20.1 的运行目标为 Java 17；部分 API 需要回移。

单独安排核心构建收敛，有如下步骤。

1. 从随附 4.0 核心 JAR 提取 ABI 清单，核对导入源码基线、schema 生成类、方法签名和数据格式，找出与游戏实际使用版本之间的差异。
2. 选定与 4.0 ABI 兼容的 Java 17 源码基线，合入现有时刻表和同步修复。替换 Java 21 专用 API，校验数值边界行为，确保所有随游戏加载的代码及运行依赖支持 17。
3. 在纯 Java 模块中构建运行库并公开明确的 Gradle artifact。使用 composite build 的显式依赖替换或等价的项目依赖，让两端消费同一个源码产物。
4. 统一依赖重定位策略，核对 Fastutil、Gson、Netty 等依赖及公开类型的 ABI，检查类重复和类加载行为。
5. 完成核心测试、旧存档读取及游戏集成验证后，删除二进制核心补丁复制、Forge devLibrary 中对应的排重补丁和旧随附 JAR 依赖。

核心收敛可以与平台迁移分别评审和验证。Architectury 迁移期间先延续已验证的核心 ABI，避免同一批次同时改变游戏接口、存档模型和模拟算法。

## 现状与自动化潜力

当前 Git 跟踪源码抽样统计（排除编译生成及 Forge 复制的公共源码）。

| 范围 | 数量 |
| --- | ---: |
| Fabric 主目录 Java 文件 | 389 |
| 其中引用 `org.mtr.mapping` 的文件 | 325 |
| 上述文件中 `.data` 文本出现次数 | 808 |
| Forge 全部源码目录 Java 文件 | 8 |
| 核心主源码 Java 文件 | 186 |

808 次包含其他业务字段，统计值不能直接当成可删除的包装访问次数。另有翻译生成器、访问控制和 Mixin 生成逻辑的映射依赖，原 buildSrc 已删除并迁入 common。

| 现有实现 | 迁移目标 | 方法 |
| --- | --- | --- |
| `holder.BlockPos`、`Identifier`、`Vector3d` | 原生 BlockPos、ResourceLocation、Vec3 | 根据类全名与已确认的函数签名批量改写 |
| `holder.World`、`ServerPlayerEntity`、`MinecraftClient` | Level、ServerPlayer、Minecraft | 批量改写类型与简单调用，审查空值和客户端边界 |
| `new Holder(native)`、`.data`、`cast/isInstance` | 原生值、转换和 instanceof | 使用有类型信息的 AST 变换 |
| `Identifier`、`TextHelper`、`Text` | ResourceLocation、Component、MutableComponent | 批量改写明确的一对一调用 |
| `BlockExtension`、`BlockEntityExtension` 等 | 原生基类及 override | 按基类建立迁移模板，逐类检查回调语义 |
| `Registry`、`RegistryClient` | Architectury DeferredRegister、RegistrySupplier 等 | 重构注册阶段、生命周期和类型 |
| `EventRegistry` | Architectury events | 对照 9.2.14 实现，审查事件时序和取消行为 |
| `PacketHandler`、`PacketBufferSender/Receiver` | Architectury NetworkManager、FriendlyByteBuf | 保留数据编码并重新验证收发线程和协议 |
| `GraphicsHolder`、GUI/渲染适配 | Mojmap GuiGraphics、PoseStack、现有 UniversalCraft | 分系统迁移，验证矩阵、坐标、批处理和资源生命周期 |
| 访问放宽、Mixin、注解处理 | Common Mixin、access widener 及 Forge access transformer | 对照 1.20.1 原生方法描述符验证 |

Architectury 不负责理解和转换 Minecraft-Mappings 的 Java 包装语义。推荐通过一次性迁移工具批量处理机械性变更，再集中修改编译器和测试发现的特殊调用。

### 自动化执行方式

- 使用当前仓库的 1.20.1 映射 JAR，通过 javap 提取包装类型、构造器、方法和底层类型，结合官方映射建立可核对的转换表。
- 优先使用解析 Java 语法的 AST 工具（例如 JavaParser 或 OpenRewrite），按符号、参数类型、方法签名变换 import、声明和调用。仅对明确全名或模板生成文本使用字符串替换。
- 转换器先在具有代表性的方块、实体、网络、GUI 和渲染代码上 dry-run，输出差异及统计，再按包应用；保留无法确定语义的调用并列出待处理项。
- 检查转换的幂等性和 import 冲突，避免全局删除 `.data`、盲目替换构造器或改写自定义业务类。修改生成器和模板后重新生成，减少人工编辑生成文件。
- 每个批次用编译诊断、搜索残余引用、单元测试和游戏验证确认结果。把已确认规则加入工具，复用到后续批次。

Token 消耗会集中在设计规则、理解复杂调用、修复编译和判断行为差异。机械性脚本在本地执行，通常无需让模型输出全部数千行 diff。现阶段没有转换规则命中率实测，无法给出可靠的自动转换百分比或 token 总数。试迁移后记录规则覆盖率、人工修复量和编译诊断数量，再据此估算后续工作量。

## 已执行迁移与剩余工作

| 阶段 | 工作内容 | 完成条件 |
| --- | --- | --- |
| 0 基线 | 保存已知可用 Forge 构建、当前可用 Fabric 构建状态及测试存档；整理混合依赖、附属模组和平台功能差异 | 记录两端实际运行/构建结果和关键功能清单 |
| 1 工具链试验 | 在隔离迁移分支验证 1.20.1 官方模板、Gradle/Loom/Shadow、Java 17、Mojmap、Architectury API 和 Mixin；验证 UniversalCraft 的重映射及一个共享注册和数据包 | 两端空白或最小功能模组编译、开发客户端及专用服务端启动，发布 JAR 可加载 |
| 2 公共模块 | 建立 common，将共享源码、资源、生成任务迁入；先以过渡依赖支持机迁，建立两端打包及测试流程 | 公共源码只维护一份，平台构建不再复制源码，原资源与模组 ID 正常 |
| 3 原生类型迁移 | 建映射转换器，按工具、数据、物品、方块、实体等依赖关系迁移基础类型与包装层 | 批次编译检查，公共 API 的包装类型逐步消除 |
| 4 Architectury API | 迁移注册、生命周期、事件、命令、网络、客户端注册；校验事件及收发方向 | 两端关键注册项存在，可创建存档、加载旧存档、联机通信 |
| 5 渲染与集成 | 迁移 GraphicsHolder、渲染 Mixin、屏幕及客制化功能；复用现有 Elementa/UniversalCraft；将 DH、地图集成、JNI 的公共部分共享，补足平台入口 | 两端 GUI、车轨渲染和原生库可用，有无可选模组均能启动，完成主要性能回归 |
| 6 清理与发布 | 移除 Minecraft-Mappings JAR、旧多版本参数和遗留源码复制；更新 CI、文档、附属模组兼容方案 | 发布 JAR 不含旧包装类，两端完整构建和运行验证通过 |

## 实施状态

截至 2026-12-29，Minecraft 1.20.1 的 Architectury common、Forge 和 Fabric 模块已完成主要迁移。共享屏幕、输入控件、地图组件和渲染管线使用 Minecraft 原生类型；Forge 与 Fabric 各自通过 Architectury Loom 打包。Minecraft-Mappings JAR 和源码引用已移除，模拟核心的兼容类由独立 Java 17 任务编译后打入两个平台包。

Fabric Loader 0.20.1 客户端已加载测试单人存档，打开原生配置界面和线路仪表盘，并正常保存退出。Forge 客户端也完成相同流程，另外在装有 Distant Horizons 3.4.2-dev、Xaero's Minimap 26.4.2 和 Xaero's World Map 1.45.0 的本地测试配置中启动并完成世界保存。Fabric 保留公共 GUI、车辆、轨道与仪表盘地图渲染。第三方地图模组接入、地图磁盘缓存的世界标识和网页时刻表编辑期间的防自动暂停逻辑已迁入 common，两端共用初始化。Fabric 的 Xaero / JourneyMap 联动和本次共享后的运行行为仍需游戏内验证。

六平台 meshoptimizer 原生库打包由发布工作流检查，常规本机构建只打入当前平台资源。CI 同时生成 Forge 和 Fabric 发布 JAR。

本次 common 收敛已执行 `./gradlew --offline :mtr:common:test :mtr:fabric:build :mtr:forge:build`，21 项测试通过。双端发布 JAR 已检查共享集成类、车辆缓冲 Mixin refmap、平台元数据和 macOS arm64 原生库资源。DH API 保持 compileOnly，发布包及内嵌依赖中均无旧 Mapping 类、临时 MigrationSmokeProbe 或随包 DH API。Fabric 包未包含 Forge 事件适配类。

## 关键风险与验收

- **附属模组 ABI**：JCM 及其他扩展可能依赖旧 `org.mtr.mapping` 类型、公开方法签名和 Mixin 目标。迁移后的 JAR 已移除这些包装类，现有附属模组二进制兼容性尚未验证，需要按具体附属模组单独确认。
- **存档与联机**：保留现有注册 ID、NBT 字段、资源包格式、配置文件、时刻表 JSON。测试旧存档备份的加载、修改、保存与重启。尽可能维持原网络协议并验证 packet ID、编码、接收线程和权限检查。若无法兼容旧客户端，明确版本协商和升级要求。
- **客户端与服务端**：确保专用服务端不会加载客户端渲染类型。客户端模型、按键、HUD、屏幕、资源重载、渲染回调和 Shader 需单独验证。
- **可选模组集成**的公共部分已迁入 common，包含 Distant Horizons 的车辆/轨道 LOD、原生 GL 绘制和距离雾实现，复用现有的车辆缓冲 Mixin。Forge 保留客户端初始化、帧开始和 AFTER_PARTICLES 渲染事件适配。Fabric 暂未提供 DH 事件适配，DH 集成仍只在 Forge 启用。Xaero / JourneyMap 接入通过 common 中的反射实现共享，Forge 既有运行记录覆盖 DH 与 Xaero，Fabric 地图模组联动尚未实测。六种 OS/CPU 原生库由发布 CI 检查，本地双端构建不能替代该矩阵。
- **性能和资源泄漏**：以当前版本为基线，对列车和铁路密集场景测 FPS、帧时间、服务器 TPS/MSPT、实例渲染、远景 LOD、内存及频繁资源重载。确保 GPU 缓冲和 JNI 生命周期保持正确。
- **发布构建**：双端执行干净构建，验证 mixin refmap、平台元数据、依赖、Java class 版本和重映射产物。独立核心测试命令仍可使用；CI 为两个加载器分别构建、验证和上传。
- **运行矩阵**：Fabric 和 Forge 客户端均已在单人世界中实测。专用服务端、同端多人联机及跨加载器联机尚未实测。跨加载器连接依赖注册、握手及网络协议兼容，需要单独验证。

以独立、可编译或可复现验证的目标做提交。迁移期间并行保留稳定发布线，阶段性记录已转换包及编译和游戏验证结果。完成全部阶段后再合并为正式迁移版本。

## 决策总结

- 固定 1.20.1，采用 Architectury API 作为加载器公共 API，Mojmap 作为代码命名规范。
- 使用真实 common 模块和 Forge、Fabric 两个平台模块。
- 保留纯 Java Transport Simulation Core 独立边界，在 monorepo 内实现源码构建收敛。
- 优先以 AST 和映射表自动重写机械性变更，结合编译器反馈做复杂语义迁移。
- 原生渲染、附属模组兼容、时刻表与模拟核心行为通过实际运行验收。

参考资料：[Architectury API 项目](https://github.com/architectury/architectury-api)、[Architectury Loom](https://github.com/architectury/architectury-loom)、[Architectury 官方模板](https://github.com/architectury/architectury-templates)、[Minecraft-Mappings](https://github.com/Minecraft-Transit-Railway/Minecraft-Mappings)。
