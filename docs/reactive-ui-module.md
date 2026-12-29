# Vastsea MTR 独立响应式 UI 模块设计

> 目标：在 `vastsea-mtr` 中新增一个**完全独立、默认零影响**的车载 LCD / UI 模块，直接承载 `jcm-js-debugger` 中验证过的 `.ui` 声明式语法，通过 **Java 原生渲染 + 纯函数响应式 + 两层去重 + 局部上传** 降低 LCD 稳态帧时间，同时独立优化 OBJ 首次加载尖峰。
>
> **核心原则**：不侵入 JCM、不 fork JCM、不破坏现有 JS 载具。未声明新 UI 的车辆沿用原有路径，验证其行为与性能回归。

---

## 零、实测驱动的优化重点

使用原始多入口的 VER3000 八节编组进行实机消融测试时，完整车辆 16.26 ms/frame，关闭 LCD 11.50 ms，关闭全部车辆 JS 11.44 ms，隐藏车体 8.47 ms。LCD 增量约 4.76 ms，车体约 2.98 ms，其他 JS 差异接近噪声。纹理上传调用约占渲染线程 3.98 ms/frame；完整 LCD 纹理为 2726×240 RGBA，原始样本约 614 MiB/s。模型创建累计 3.49–5.19 秒，关闭全部 JS 独立启动仍需 3.75 秒。

原资源包重复回调问题已由作者修复；后续以修正后的单入口资源包建立新基线，不将旧版重复上传计入迁移收益。

| 优先级 | 优化重点 | 路径与验收 |
|---|---|---|
| P0 | 降低 LCD 上传频率与字节量 | 数据变化才重绘，静态画面不持续上传，动画设刷新上限；同内容共享纹理；测每秒上传次数、字节数、渲染线程时间 |
| P0 | 消除大型 OBJ 首次加载尖峰 | 独立改进 MTR 的源模型解析缓存、跨车型共享不可变几何、后台解析及有预算的主线程提交；测 cab/shared 的解析次数、P99/Max 和内存 |
| P1 | Java 原生 UI 编译和渲染 | 将状态驱动、缓存和调度集中到一个受控运行时；在旧 JS 路径建立最低成本的响应式对照后，验证 Java 迁移的额外收益 |
| P2 | 脏矩形、GPU 静态元素和更多布局 | 由全量低频渲染的基准决定，逐步增加复杂度 |

继续优化现有 TypeScript → JS 编译器的范围是兼容性修复、数据变化检测及上传抑制基准。新功能集中在 Java 编译与渲染核心，避免为两种运行时重复实现完整响应式系统。OBJ 优化、DH 渲染兼容性作为独立任务验证，避免 UI 迁移掩盖模型瓶颈。

## 一、设计目标与边界

### 目标
1. **零侵入兼容**：现有使用 JCM JavaScript 的车辆继续由 `Vastsea-JCM` 正常运行，不修改 JCM 源码。
2. **原生高性能**：将 `.ui` 编译为 Java 侧受控 IR，直接由 Java 渲染器管理生命周期、缓存和纹理上传，绕过 Rhino 解释执行与 LiveConnect 反射开销。
3. **两层自动去重**：
   - **定义级去重**：按规范化 IR 内容哈希去重（跨文件、跨资源包共享）；
   - **结果级去重**：按定义、资源版本、尺寸和实际依赖值缓存渲染结果，同列车多节车厢及同线路列车共享贴图。
4. **纯函数响应式**：借鉴 SolidJS 思想（编译期依赖分析 + `static` / `props` / `signal`，无虚拟 DOM），仅在输入变化时重绘受影响区域。
5. **严格沙箱安全**：表达式求值器仅允许受控子集（算术、字符串、比较、三元、属性读取、受限数组操作），禁止任意 Java 类 / 反射 / IO。

### 非目标
- 不替代 JCM 的任意 JS 逻辑脚本（如复杂机械动画、声音脚本、自定义状态机）。
- 不引入 HTML/CSS 排版引擎或 React/VDOM 运行时。
- 不修改 `CustomResourcesSchema` 等生成代码；直接在 `CustomResourceLoader` 中读取 `mtr_custom_resources.json` 的新增可选字段 `vehicleUis`（与 JCM 扩展 `vehicleScripts` 的方式一致，旧版 MTR / JCM 会自动忽略未知字段）。

---

## 二、资源包接入方式（复用 `mtr_custom_resources.json`）

### 新增可选顶层字段 `vehicleUis`
与 JCM 在 `assets/mtr/mtr_custom_resources.json` 中扩展 `vehicleScripts` 的方式一致，直接在同一个清单文件中新增可选顶层字段 `vehicleUis`，作者只需维护一份资源清单：

```json
{
  "vehicles": [ ... ],
  "vehicleUis": [
    {
      "vehicleId": "my_metro_car_a",
      "texSize": [1600, 400],
      "ui": "my_pack:ui/door_lcd.ui",
      "slots": [
        {
          "name": "door_left",
          "texArea": [0, 0, 1600, 400],
          "pos": [[[0.0, 2.1, -3.0], [0.0, 1.7, -3.0], [0.0, 1.7, -1.4], [0.0, 2.1, -1.4]]],
          "offsets": [[0.0, 0.0, 0.0]]
        }
      ]
    }
  ]
}
```

- **向后兼容**：`CustomResourcesSchema.updateData()` 只读取 `vehicles` / `signs` / `rails` / `objects` / `lifts`，不会因为存在未知顶层键 `vehicleUis` 而报错；因此不改生成代码、不影响旧版 MTR 与 JCM。
- **单入口、双格式**：外部只提供一个 `ui` 资源标识。指向 `.ui` 时由 Java 编译器直接编译并自动使用内部 IR 缓存；指向 `.ir.json` 时加载预编译 IR，例如 `"ui": "my_pack:ui/door_lcd.ir.json"`。两者任选其一，无需同时提供源码和中间代码。IR 必须自包含组件定义和表达式结构，校验版本、结构及需要运行时解析的资源引用；外部 IR 无效时隔离该 UI 并给出诊断，不要求作者额外附带源码。
- **可选刷新设置**：`refresh`、`refresh.maxFps`、`refresh.cullDistance` 均可省略或独立指定；例如 `"refresh": {"maxFps": 10}` 仅覆盖刷新上限，剔除距离仍由系统判断。缺省算法见第四章。
- **挂载规则**：按 `vehicleId` 绑定；同一辆车可以同时保留原有模型/声音，仅将 LCD 渲染迁移到本模块。
- **注意避免重复声明**：同一块 LCD 若已迁移到 `vehicleUis`，请从该车的 JCM `vehicleScripts` 中移除对应屏幕绘制，否则两套系统会叠加渲染。

---

## 三、模块包结构设计

遵循已恢复的 MTR Mapping 架构，公共源码放在 `mtr/fabric/src/main/java/org/mtr/mod/ui/`（Forge 通过既有构建流程复用），对外仅暴露一个门面类 `VehicleUiSystem`。

```text
org.mtr.mod.ui/
├── VehicleUiSystem.java          # 唯一对外门面：reload / clear / renderCar / flushUploadBudget
├── spec/
│   ├── UiManifest.java           # vehicleUis 清单解析模型
│   ├── UiSlot.java               # 显示槽位几何与 texArea
│   ├── UiComponentIr.java        # 编译后组件 IR（含 contentHash、static 标记、依赖表）
│   ├── UiNode.java               # 节点树：Group / Rect / String / Image / Polygon / Row / Column / Grid / If / For
│   └── UiExpr.java               # 受控表达式 AST（字面量、变量/字段读取、算术、比较、三元）
├── compiler/
│   ├── UiParser.java             # .ui XML 壳 + 表达式解析器
│   ├── UiCompiler.java           # 解析结果 → 规范化 IR
│   ├── UiIrCache.java            # 版本化、内容寻址的编译产物缓存
│   ├── UiDependencyAnalyzer.java # 静态分析：识别 static 子树、props 依赖与 signal 依赖
│   └── UiDeduplicator.java       # 基于规范化 IR 的 SHA-256 组件级去重池
├── runtime/
│   ├── UiSnapshot.java           # 从 VehicleExtension 拍平的不可变轻量数据快照
│   ├── UiSignal.java             # 受控动态信号（time、cyclePhase、doorOpen、nextIndex 等）
│   ├── UiEvaluator.java          # 无反射、受控作用域的纯函数求值器
│   └── UiCacheKey.java           # 定义、资源版本、尺寸、依赖值
└── render/
    ├── UiResourceCache.java      # 全局只读 Font / BufferedImage 缓存
    ├── UiTexturePool.java        # 跨车厢 / 跨列车共享的离屏贴图与 GPU 纹理池
    ├── UiRenderer.java           # IR → AWT Graphics2D 绘制（含 static 底图与脏矩形重绘）
    └── UiRenderScheduler.java    # 视距剔除 + 帧预算队列（Frame Budgeting）+ 局部上传
```

---

## 四、核心机制详解

### 1. 不可变数据快照（替代直接暴露可变 `vehicle`）
避免将大而可变、带方法调用的 `VehicleExtension` 直接传给 UI 表达式。按数据版本与可见性按需拍平为轻量的不可变快照 `UiSnapshot`：

- `route`: `{ id, name, zh, en, color, terminal, nextIndex, stationCount }`
- `stations`: 不可变站点列表摘要
- `status`: `{ speed, doorLeftOpen, doorRightOpen, atStation, direction }`
- `car`: `{ index, count, reversed }`

这样 `props` 对比可以退化为极廉价的字段相等 / 哈希比较。

### 2. 三层更新分级（Static / Props / Signal）
| 层级 | 判断依据 | 更新策略 |
| :--- | :--- | :--- |
| **`static`** | 编译期判定不引用任何 `props` 或 `signal` | 首次可见时光栅化；资源、尺寸及相关布局变化时失效 |
| **`props` 纯组件** | 仅依赖显式输入参数 | 仅在实际依赖值变化时重新求值与绘制，结果按实际依赖值和渲染环境缓存并可跨车厢复用 |
| **`signal` 动态节点** | 依赖 `time` / 脉冲 / 滚动偏移 / 切页等信号 | 仅标脏依赖该 `signal` 的子树，按包围盒做局部重绘 + 局部 `upload()` |

### 3. 两层自动去重
1. **定义级去重（`reload()` 阶段）**：
   规范化 IR（去掉源文件名与注释，统一常量顺序）后计算 SHA-256。不同资源包或不同车型引用相同组件结构时，内存中只保留一份 `UiComponentIr`。
2. **结果级去重（运行阶段）**：
   `UiTexturePool` 按 (definitionHash, resourceGeneration, width, height, dependencyValues, renderSettings) 索引 GPU 纹理。哈希命中后核实实际键值相等。同一列车的 8 节车厢只有内容与渲染环境相同才共享一份纹理。动态信号更新已有纹理；相同离散动画相位可共享，禁止把连续时间值作为无界缓存键。按 CPU/native/GPU 字节数分别限额，使用引用计数和空闲淘汰，世界退出与 reload 释放资源。

### 4. 帧预算与视距剔除（消除加载瞬间卡顿）
- **自动刷新频率**：未指定 `maxFps` 时，根据实际依赖决定更新周期。静态内容仅初始化；站点、线路、门状态等离散数据变化触发更新；页码、时钟只在可见值变化时更新；滚动、闪烁等连续信号按动画需求和屏幕投影尺寸调度。首版以动画 10 Hz 上限作为可调的基准，远处小屏可继续降频。全局帧预算允许进一步延后，确保最新状态合并并公平调度。显式 `maxFps` 为上限，仍然跳过无变化的帧。
- **自动视距剔除**：未指定 `cullDistance` 时，按槽位实际世界尺寸、摄像机投影尺寸、视锥及车辆详细渲染可见性判断。屏幕过小或车辆交由 DH 远景 LOD 时停止分配、更新及上传；近处可见时恢复最新状态。投影阈值采用可配置全局默认值并使用滞回，避免在边界重复创建。显式距离为额外上限，槽位仍受可见性与帧预算约束。
- **惰性创建**：只有车厢首次进入渲染距离时才将初始化任务放入 `UiRenderScheduler`。
- **帧预算分摊**：分别限制 CPU 光栅化任务、渲染线程提交时间和上传字节；允许大纹理分块或单个超预算任务取得进展，避免饥饿。后台任务仅接触不可变快照及 CPU 数据，GPU 操作由渲染线程完成；资源版本变化时丢弃过期结果。

### 5. 局部脏矩形上传
依托 `Group` / `Row` / `Column` 在布局阶段已算出的包围盒，使用新旧包围盒并集，清除旧像素并按绘制顺序重合成相交元素；布局变动时扩大脏区，只对相关区域重绘并用 `glTexSubImage2D` 局部上传，避免整张 `1600×400` 画布每帧全量拷贝。

---

## 五、对 `vastsea-mtr` 现有代码的最小侵入接入点

优先通过以下三个入口集成，根据实际 Mapping API、线程和生命周期验证调整：

1. **`CustomResourceLoader.reload()`**
   - 在读取 `mtr_custom_resources.json` 的同一回调中，将已解析的 `JsonObject` 直接交给 `VehicleUiSystem.loadFromManifest(jsonObject)`（只额外读取可选顶层字段 `vehicleUis`），**无需再多扫一遍资源包，也无需修改 `CustomResourcesSchema`**。
   - 在 `reload()` 开头清理缓存时，调用 `VehicleUiSystem.clear()`。
2. **`RenderVehicles`（车厢渲染入口）**
   - 在车厢模型绘制完毕、已知变换矩阵处调用：
     ```java
     VehicleUiSystem.renderCarIfPresent(vehicleResource.getId(), vehicle, storedMatrixTransformations, carIndex);
     ```
   - 若该 `vehicleId` 未在 `VehicleUiSystem` 注册，仅做一次哈希表查询即直接 `return`，避免对现有 JS / 普通车辆创建快照或贴图。
3. **帧调度与清理钩子**
   - 在每帧渲染循环合适位置调用 `VehicleUiSystem.flushUploadBudget()` 执行有预算的异步/分帧纹理上传；
   - 资源重载或断开世界时调用 `VehicleUiSystem.clear()` 释放 GPU 纹理与缓存。

> 与现有架构风格完全一致：可以参考仓库内 `DistantHorizonsCompat`、`GpuObjCompat`、`LodModelCache` 的隔离挂载方式。

---

## 六、编译器与中间代码缓存

### Java 原生编译器是游戏端唯一编译入口

现有 `jcm-js-debugger/src/uiCompiler.ts` 采用 Acorn 解析嵌入 JS，其 `Instruction` 实际是 JS 源码字符串和样式指令。直接搬运这层 IR 无法得到安全、可分析的 Java 表达式。保留已有 XML/类 JSX 语法、Import/If/For、Row/Column/Grid、编辑器高亮/格式化与旧版 JCM 后端；参考现有解析树、测试用例和布局语义，在 Java 侧建立一套规范 AST → 类型检查/依赖分析 → IR 的编译器。游戏加载资源包不需要 Node、Rhino 或其他 JS 引擎。

```text
.ui 源码 + 组件依赖
    → Java Parser / 表达式 AST
    → 类型及依赖分析、常量折叠
    → 版本化 UI IR（节点、布局、表达式操作码、依赖表）
    → Java evaluator / Graphics2D / GPU 提交
```

表达式库预研采用可替换评估接口。EvalEx 具备数组、结构、数值及纯函数扩展，且无外部运行时依赖，但 BigDecimal 与 JS 语义有差异；CEL 提供类型检查和受控语义，需测其 Java 依赖体积；JEXL 有权限和特性控制，需要严格限定对象读取与函数。先用真实线路图语法覆盖、依赖提取、沙箱负例、编译/求值基准和最终 JAR 增量判断是否采用。参考 [EvalEx](https://github.com/ezylang/EvalEx)、[CEL Java](https://github.com/cel-expr/cel-java) 和 [JEXL](https://commons.apache.org/proper/commons-jexl/)。若库无法输出可验证 AST 或与 DSL 的表达式语义不兼容，采用小型 Pratt 解析器及受控操作码。V1 不执行任意 JS 或 Java 方法。

工具链采用同一 Java 编译及渲染核心：VS Code 插件通过 CLI 或常驻 Java 预览进程请求诊断、IR 和渲染结果，现有 TS 编译器继续生成旧 JCM 的 JS。用一组共享语法规范、golden fixtures 和诊断测试保证双后端的声明式子集一致。原有任意 Java/JS 表达式必须显式迁移到受控纯函数和快照字段。

### 中间代码缓存（推荐，按成本分级）

新增可选磁盘缓存，优先保存经过验证的、与世界状态无关的结构化 IR。V1 可使用紧凑 JSON，通过现有 Gson 实现；后续测出反序列化成为瓶颈才引入二进制。缓存不包含 JVM 字节码、运行时对象、GPU ID、字体像素或车辆状态。

| 层级 | 键及失效 | 用途 |
|---|---|---|
| 编译内存缓存 | 编译器/IR/DSL 版本、规范化源及传递 Import 内容哈希、资源解析身份 | 同一 reload 内复用 AST/IR |
| 磁盘 IR 缓存 | 完整编译输入指纹（含所有 Import 的最终资源标识、内容、编译选项及编译器版本） | 重启和资源重载跳过重复解析、依赖分析 |
| 资源包预编译 IR | IR 内容、编译器与格式版本；校验结构及运行时资源引用 | 作者可使用 Java CLI 编译，独立发布单个 IR，无需源码 |
| 像素/纹理缓存 | 定义、资源世代、尺寸、实际依赖值及渲染配置 | 减少稳态光栅化和上传；只在会话内保留 |

所有外部/磁盘 IR 都经过 schema、节点深度、循环次数、画布像素、操作码和引用边界校验。未知版本或损坏的内部缓存当作 miss；外部 IR 无效时隔离该 UI；临时文件写入后原子替换，限制文件大小、总字节数和淘汰策略。缓存清理、资源覆盖和编译器升级不得改变最终渲染结果；源码及依赖可读时重新编译。只将影响编译的资源纳入 IR 指纹，纹理/字体像素内容变化由渲染资源世代独立处理。首版先实现内存编译复用并记录冷/热编译耗时，再启用磁盘层；用 500 KiB 压缩 JAR 增量作为初始体积预算。磁盘 IR 缓存主要帮助资源重载，不能解决 OBJ 加载或持续纹理上传。

OBJ 另设源模型缓存，优先内存内容去重并验证解析线程安全；如果实际重启仍有明显 CPU 解析尖峰，再评估版本化几何中间缓存（模型资源内容、解析器版本、UV/法线处理等选项）。其生命周期与 UI IR 不同。

## 七、分阶段落地计划

1. **Phase 0 — 修正后基线与最小优化对照**：重复回调已修复。以单入口 VER3000 验证 LCD 变化检测、10 Hz 刷新预算、按需上传和资源生命周期；记录与原生路径共享的基准。OBJ 解析独立优化；DH + JCM 专用渲染器 shader 初始化缺陷已修复。
2. **Phase 1 — Java 原生闭环**：确定 DSL 子集、表达式库选型、类型、IR 版本；实现 Java 源码编译、验证及完整画布渲染、接入资源清单和车厢槽位。至少迁移一个 VER3000 页面，和旧 JS 像素比对。
3. **Phase 2 — 优化关键路径**：实际依赖分析、按变化重绘、离散动画刷新、跨车厢共享纹理、可见性、CPU/GPU 帧预算和有界缓存；测上传字节及帧时间是否接近 no-LCD 基线。先全量低频上传，必要时增加局部上传。
4. **Phase 3 — 编译缓存和工具链**：内存编译复用、磁盘 IR 缓存的冷/热对照、版本与依赖失效验证；Java CLI 供预编译，VS Code 原生预览复用相同核心，并保留 TS→JS 兼容出口。
5. **Phase 4 — 按实测扩展**：脏矩形、静态 GPU 元素、更多布局与动画；确认收益后再考虑紧凑二进制 IR。

---

## 八、验证与基准建议

迁移前后以修正后的八节编组、同一视角、相同 DH/GPU 实例化设置反复对照；包含停车、运行、进站及资源重载。分别比较原始修正版 JS、限频/变化检测 JS、Java 全量、Java 响应式、no-LCD。
- **首次进入视距帧耗时（P99 / Max）**：验证帧预算与惰性创建是否消除尖峰；
- **稳态每秒 `upload()` 次数与像素总量**：验证 `static`、`props` 缓存与局部上传效果；
- **显存与贴图数量**：验证多车厢共享池（理想情况下 8 节车同内容仅占 1 份纹理）；
- **现有 JS 车辆回归测试**：确认未配置 `vehicleUis` 的车辆渲染与行为与改前完全一致。

- **编译缓存**：冷编译、内存命中、磁盘命中耗时与占用；修改 Import、资源覆盖、版本变化、损坏缓存后结果一致。
- **模型加载**：每个源 OBJ 解析次数、首次可见 P99/Max、堆及显存；与 LCD 基准分别记录。
