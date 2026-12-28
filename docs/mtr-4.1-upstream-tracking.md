# MTR 官方 4.1 新特性追踪

更新日期：2026-12-28。Vastsea MTR 基线为 MTR 4.0.5、Minecraft 1.20.1 Forge，官方 4.1 最新公开测试版为 4.1.0-beta.2（Minecraft 1.21.1 / 1.21.4，Fabric / NeoForge）。

回移难度与优先级为初步工程评估，尚未逐项移植验证。P0 为优先处理的稳定性或性能改进，P1 为近期功能，P2 为后续功能，P3 为待上游成熟的功能。

## 按模块及开发批次排序

第一、第二批为已指定的实施顺序。第三批起为暂定排序，可按依赖与后续需求调整。优先级保留原评估，实际实施以批次为准。

### 第一批 · 地图模块

| 新特性         | 功能说明及上游状态         | 官方版本 | 回移难度 | 优先级 | 上游来源                                                                                                  | Vastsea 状态         |
|----------------|----------------------------|----------|----------|--------|-----------------------------------------------------------------------------------------------------------|----------------------|
| 仪表板地图缓存 | 持久化已探索区域的地图数据 | Beta 1   | 中       | P1     | [Commit](https://github.com/Minecraft-Transit-Railway/Minecraft-Transit-Railway/commit/5d7a13db8704)      | 已实现，待游戏内验证 |
| 地图地形阴影   | 增强地图地形层次感         | Beta 1   | 中       | P2     | [官方演示](https://www.youtube.com/watch?v=_aNQhpswOSU)                                                   | 已实现，待游戏内验证 |
| 在线地图国际化 | 支持繁体中文及语言切换     | Beta 1   | 低       | P2     | [Core commit](https://github.com/Minecraft-Transit-Railway/Transport-Simulation-Core/commit/8b5a34a495c1) | 已实现，待游戏内验证 |

第一批实现说明：Forge 1.20.1 仪表板检测到 JourneyMap 或 Xaero’s World Map 时，复用其地图纹理和缓存加载，停止 MTR 自身的地形采样与缓存写入。同时安装时优先 JourneyMap。外部地图适配仍待仪表板实测。未安装这些地图模组时，俯视图在使用时采样已加载区块，缓存按存档或服务器及维度隔离，写入 `config/mtr-dashboard-map/`。历史区块可在俯视图重新显示，当前高度模式仍实时渲染。地形阴影按相邻区块高度差计算。在线地图新增英文及繁体中文切换，并保存语言偏好。

### 第二批 · GUI 模块

| 新特性     | 功能说明及上游状态                         | 官方版本 | 回移难度 | 优先级 | 上游来源                                                                                             | Vastsea 状态         |
|------------|--------------------------------------------|----------|----------|--------|------------------------------------------------------------------------------------------------------|----------------------|
| 全新 GUI   | 重新设计线路、车站、站台、车辆段等配置界面 | Beta 1   | 高       | P2     | [Commit](https://github.com/Minecraft-Transit-Railway/Minecraft-Transit-Railway/commit/6d333ecf081d) | 已实现，待游戏内验证 |
| 车辆选择器 | 增加分类及筛选能力，便于管理大型资源包     | Beta 1   | 中       | P1     | [Commit](https://github.com/Minecraft-Transit-Railway/Minecraft-Transit-Railway/commit/1279790aaade) | 已实现，待游戏内验证 |

GUI 回移说明：Forge 1.20.1 已引入 Elementa 714 和 UniversalCraft 436，并在原仪表板入口默认启用新版库存式窗口、物品图标页签、滚动表单、HSV 颜色选择器及数值输入组件。线路、车站、站台、车辆段和停车线配置使用 Elementa；车辆选择器使用新版式深色三栏布局与 Elementa 滚动列表。保留简体中文及资源包标签筛选、编组操作和已有数据包协议。

验证范围：Forge 1.20.1 客户端使用临时数据完成全部六类页面、车站配色及出入口、车辆段发车计划和停车线手动驾驶页的渲染冒烟测试，并验证了输入和页签操作。真实存档中配置保存、联机同步和长期运行仍需验证。

### 第二批 · 铁路指示牌模块

| 新特性         | 功能说明及上游状态                   | 官方版本 | 回移难度 | 优先级 | 上游来源                                                                                             | Vastsea 状态 |
|----------------|--------------------------------------|----------|----------|--------|------------------------------------------------------------------------------------------------------|--------------|
| 复合铁路指示牌 | 同一块指示牌可设置不同线路及站台信息 | Beta 1   | 中       | P1     | [Commit](https://github.com/Minecraft-Transit-Railway/Minecraft-Transit-Railway/commit/31db9a5f2c14) | 待实现       |

### 第三批 · PIDS 模块

| 新特性    | 功能说明及上游状态                   | 官方版本 | 回移难度 | 优先级 | 上游来源                                                                                  | Vastsea 状态 |
|-----------|--------------------------------------|----------|----------|--------|-------------------------------------------------------------------------------------------|--------------|
| PIDS 染色 | 使用染料修改乘客资讯显示屏的文字颜色 | Beta 2   | 低       | P1     | [#1426](https://github.com/Minecraft-Transit-Railway/Minecraft-Transit-Railway/pull/1426) | 待实现       |

### 第四批 · 铁路指示牌纹理模块

| 新特性           | 功能说明及上游状态                   | 官方版本 | 回移难度 | 优先级 | 上游来源                                                | Vastsea 状态 |
|------------------|--------------------------------------|----------|----------|--------|---------------------------------------------------------|--------------|
| 自定义指示牌纹理 | 资源包可定制线路标识、站台编号的样式 | Beta 1   | 中       | P2     | [官方演示](https://www.youtube.com/watch?v=_aNQhpswOSU) | 待实现       |

### 第五批 · 信号与运行控制模块

| 新特性             | 功能说明及上游状态                       | 官方版本   | 回移难度 | 优先级 | 上游来源                                                                                                  | Vastsea 状态 |
|--------------------|------------------------------------------|------------|----------|--------|-----------------------------------------------------------------------------------------------------------|--------------|
| 普通及高级信号系统 | 提供单区段与前方额外区段两种闭塞判断模式 | Beta 2     | 中       | P0     | [Core commit](https://github.com/Minecraft-Transit-Railway/Transport-Simulation-Core/commit/02bfc2473314) | 待实现       |
| 拥堵追赶控制       | 改善车辆拥堵后的运行控制                 | 未正式发布 | 中       | P1     | [Core #35](https://github.com/Minecraft-Transit-Railway/Transport-Simulation-Core/pull/35)                | 待实现       |
| 即时发车堵塞修复   | 改善即时发车模式下的线路堵塞问题         | 未正式发布 | 中       | P1     | [Core #37](https://github.com/Minecraft-Transit-Railway/Transport-Simulation-Core/pull/37)                | 待实现       |

### 第六批 · 模拟核心性能模块

| 新特性           | 功能说明及上游状态                           | 官方版本   | 回移难度 | 优先级 | 上游来源                                                                                   | Vastsea 状态 |
|------------------|----------------------------------------------|------------|----------|--------|--------------------------------------------------------------------------------------------|--------------|
| 模拟核心热点优化 | 优化服务端车辆模拟的热点路径                 | 未正式发布 | 中       | P0     | [Core #33](https://github.com/Minecraft-Transit-Railway/Transport-Simulation-Core/pull/33) | 待实现       |
| 循环时间计算优化 | 修复 `circularClamp` 导致的潜在 TPS 性能问题 | 未正式发布 | 低       | P0     | [Core #34](https://github.com/Minecraft-Transit-Railway/Transport-Simulation-Core/pull/34) | 待实现       |

### 第七批 · 车辆同步模块

| 新特性           | 功能说明及上游状态                       | 官方版本   | 回移难度 | 优先级 | 上游来源                                                                                             | Vastsea 状态 |
|------------------|------------------------------------------|------------|----------|--------|------------------------------------------------------------------------------------------------------|--------------|
| 车辆同步平滑化   | 减少客户端接收服务端同步时车辆位置的突变 | Beta 2     | 中       | P0     | [Commit](https://github.com/Minecraft-Transit-Railway/Minecraft-Transit-Railway/commit/386d24c8c0c2) | 待实现       |
| 车辆位置跳变修复 | Beta 2 发布后的进一步修复                | 未正式发布 | 中       | P0     | [Commit](https://github.com/Minecraft-Transit-Railway/Minecraft-Transit-Railway/commit/f05d99efab6f) | 待实现       |

### 第八批 · 轨道与车辆姿态模块

| 新特性           | 功能说明及上游状态               | 官方版本 | 回移难度 | 优先级 | 上游来源                                                                                                  | Vastsea 状态 |
|------------------|----------------------------------|----------|----------|--------|-----------------------------------------------------------------------------------------------------------|--------------|
| 轨道超高（Cant） | 支持设置轨道多个控制点的横向倾角 | Beta 1   | 高       | P1     | [Core commit](https://github.com/Minecraft-Transit-Railway/Transport-Simulation-Core/commit/41c3eb116942) | 待实现       |
| 车辆倾斜         | 车辆随轨道超高产生侧倾           | Beta 1   | 高       | P1     | [Commit](https://github.com/Minecraft-Transit-Railway/Minecraft-Transit-Railway/commit/90271460ef30)      | 待实现       |

### 第九批 · 音效模块

| 新特性             | 功能说明及上游状态                          | 官方版本 | 回移难度 | 优先级 | 上游来源                                                                                  | Vastsea 状态 |
|--------------------|---------------------------------------------|----------|----------|--------|-------------------------------------------------------------------------------------------|--------------|
| 自定义运行音效索引 | 支持配置轨道运行音效索引，增强 BVE 音效控制 | Beta 2   | 中       | P1     | [#1444](https://github.com/Minecraft-Transit-Railway/Minecraft-Transit-Railway/pull/1444) | 待实现       |

### 第十批 · 施工工具模块

| 新特性         | 功能说明及上游状态                         | 官方版本 | 回移难度 | 优先级 | 上游来源                                                                                  | Vastsea 状态 |
|----------------|--------------------------------------------|----------|----------|--------|-------------------------------------------------------------------------------------------|--------------|
| 多节点桥隧生成 | 允许桥梁、隧道生成器沿多个轨道节点连续施工 | Beta 2   | 中       | P1     | [#1445](https://github.com/Minecraft-Transit-Railway/Minecraft-Transit-Railway/pull/1445) | 待实现       |

### 第十一批 · 乘客与城市模拟模块

| 新特性         | 功能说明及上游状态                              | 官方版本   | 回移难度 | 优先级 | 上游来源                                                                                             | Vastsea 状态 |
|----------------|-------------------------------------------------|------------|----------|--------|------------------------------------------------------------------------------------------------------|--------------|
| AI 乘客模拟    | 模拟核心已合入相关逻辑，游戏端渲染仍在开发      | 未正式发布 | 很高     | P3     | [Core #30](https://github.com/Minecraft-Transit-Railway/Transport-Simulation-Core/pull/30)           | 待实现       |
| 住宅与地标系统 | 已实现相关数据及仪表板入口，Beta 2 暂时隐藏入口 | 未正式发布 | 高       | P3     | [Commit](https://github.com/Minecraft-Transit-Railway/Minecraft-Transit-Railway/commit/9d7a5ddf0959) | 待实现       |

## 底层架构变化

| 改动                   | 对 Vastsea MTR 的影响                                                 |
|------------------------|-----------------------------------------------------------------------|
| Stonecutter 多版本构建 | 官方采用新的多版本构建体系，回移时需要适配现有 Gradle monorepo        |
| Mojang 官方映射        | Java 类、方法及 Minecraft API 存在映射差异                            |
| NeoForge 支持          | 需要将相关 API 适配至 Forge 1.20.1                                    |
| Elementa UI 库         | 已接入 Elementa 714、UniversalCraft 436，并复用现有私有 Kotlin 运行库 |
| OBJ 与渲染管线重构     | 与 Vastsea 已实现的 GPU 实例化、Distant Horizons 远景渲染存在潜在冲突 |

## 追踪入口

- [MTR 4.1 开发提交（stonecutter）](https://github.com/Minecraft-Transit-Railway/Minecraft-Transit-Railway/commits/stonecutter/)
- [Transport Simulation Core 开发提交](https://github.com/Minecraft-Transit-Railway/Transport-Simulation-Core/commits/master/)
- [官方 Modrinth 发布记录](https://modrinth.com/mod/minecraft-transit-railway/versions)
- [官方 Beta 1 特性演示](https://www.youtube.com/watch?v=_aNQhpswOSU)
- [MC 百科中文更新日志](https://www.mcmod.cn/class/version/2157.html)
- [Vastsea 性能优化报告](performance-report.md)
