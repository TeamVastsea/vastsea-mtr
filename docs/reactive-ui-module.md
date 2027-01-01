# Vastsea MTR UI 编写文档

Vastsea MTR 的原生 UI 使用 `.mtrui` 文件描述车载 LCD。页面由 XML 风格的组件树和 CEL 表达式组成，使用列车、线路、车站及时间数据驱动文字、图形和布局。游戏与 VS Code 预览共用 Java 编译器和渲染器。

## 1. 快速开始

创建如下资源包结构。资源 ID `my_pack:ui/door_lcd.mtrui` 对应 `assets/my_pack/ui/door_lcd.mtrui`。

```text
my-train/
├── pack.mcmeta
└── assets/
    ├── mtr/
    │   └── mtr_custom_resources.json
    └── my_pack/
        ├── ui/
        │   └── door_lcd.mtrui
        ├── fonts/
        └── textures/
```

例如，在 1600 × 400 的画布上绘制一条线路颜色带、线路名称及下一站，线路名称每 3 秒在两种语言之间切换。

```xml
<UI params="route: Route, clock: Clock">
    <Rect color="#f2f4f7" />
    <Rect size="1600 12" color={route.color} />
    <Let name="names" value={route.name.variants} />
    <Let name="en: Boolean" value={names.size() > 1 && clock.seconds % 6 >= 3} />
    <String position="40 90" fontSize="36" color="#18221c">{en ? names[1] : names[0]}</String>
    <Let name="next" value={route.nextStation.variants} />
    <String position="40 260" fontSize="80" color="#18221c" maxWidth="1520">
        {en && next.size() > 1 ? next[1] : next[0]}
    </String>
</UI>
```

在资源包的 `assets/mtr/mtr_custom_resources.json` 中加入 `vehicleUis`。第 7 节说明如何将画布绑定到车内实际屏幕。编写时可以先在 VS Code 中预览，无需启动游戏。

## 2. VS Code 编写和预览

先构建包含 UI 运行时的 Vastsea MTR JAR。编辑器后端需要 Java 17 或更新版本。扩展源码位于 `tools/mtrui-vscode/`，在 Vastsea MTR 仓库执行以下命令生成并安装 VSIX。

```sh
python3 tools/mtrui-vscode/package.py .build/vehicle-ui/mtrui-0.2.4.vsix
code --install-extension .build/vehicle-ui/mtrui-0.2.4.vsix
```

在资源包根目录创建 `.vscode/settings.json`，将 `jarPath` 替换为本机实际构建的 JAR 路径。

```json
{
  "mtrui.jarPath": "/path/to/fabric-4.0.5.jar",
  "mtrui.assetsRoot": "assets",
  "mtrui.entry": "my_pack:ui/door_lcd.mtrui",
  "mtrui.previewWidth": 1600,
  "mtrui.previewHeight": 400
}
```

打开任意 `.mtrui` 文件，执行 **MTR UI: Open Live Preview**。画布支持创建、复制、拖动、删除画板及缩放平移。每个画板可独立设置：

- **Page resource** — 显示的页面资源 ID。
- **Width / Height** — 实际 LCD 像素尺寸。
- **Snapshot JSON** — 用于预览的模拟数据文件，默认使用内置双语八站样例。
- **Train state** — 行驶、到站、左侧开门、右侧开门或双侧开门。
- **Playback** — 独立时间轴和播放控制，可检查轮播、滚动、闪烁效果。

源码和导入组件的未保存编辑会自动刷新预览。编译诊断出现在 VS Code 的 Problems 面板。画板布局保存在工作区，重新打开时恢复。可配置 `mtrui.artboardsPath` 为 JSON 数组文件，用于初始化新工作区的画板，每项可包含 `name`、`entry`、`width`、`height`、`x`、`y`、`snapshotPath`、`scenario` 和 `time`（秒）。

| 可选工作区设置 | 用途 |
|---|---|
| `mtrui.javaPath` | Java 可执行文件，默认 `java` |
| `mtrui.fallbackAssets` | 额外的 assets 目录或资源包 ZIP 数组 |
| `mtrui.snapshotPath` | 新画板的默认 JSON 快照 |
| `mtrui.entry` | 默认根页面，编辑导入组件时仍预览根页面 |
| `mtrui.sourceRoots` | 将独立源码模块映射到资源 ID 前缀 |

若 LCD 源码单独位于项目根目录下的 `ver-mainlcd/`，可设置 `"mtrui.sourceRoots": {"my_pack:ui/": "ver-mainlcd"}`。这样 `ver-mainlcd/door_lcd.mtrui` 在预览中对应 `my_pack:ui/door_lcd.mtrui`。打包时需将模块源码放入 ZIP 中标准的 `assets/my_pack/ui/` 目录，游戏按资源 ID 读取文件。

## 3. 基本语法和组件

### 根节点、属性与插值

每个文件包含一个 `<UI>` 根节点，`params` 声明组件接受的只读输入，以逗号分隔。游戏入口使用第 6 节的内置输入，子组件可声明自己的参数。

静态属性使用引号，例如 `size="300 80"`；动态属性直接使用 `{CEL 表达式}`，例如 `color={route.color}`。文本节点支持混合插值：

```xml
<UI params="route: Route">
    <String color="white">下一站 {route.nextStation.variants[0]}</String>
</UI>
```

CEL 表达式中的比较运算符可以直接写成 `<`、`>`、`<=`、`>=`，例如 `test={clock.seconds >= 5}`。普通 XML 文本或静态属性中的特殊字符使用 XML 实体（如 `&lt;`、`&amp;`）。注释使用 `<!-- 注释 -->`。

### 组件导入

可以在不同页面中重复使用相同的组件。例如 `badge.mtrui`：

```xml
<UI params="label: String, background: Color">
    <Rect size="60 60" color={background} radius="6" />
    <String position="30 43" fontSize="36" color="white" align="center" maxWidth="52">{label}</String>
</UI>
```

在主页面中导入并传入参数：

```xml
<UI params="route: Route">
    <Import name="Badge" source="./badge.mtrui" />
    <Badge position="20 20" label="ZY" background={route.color} />
</UI>
```

`Import` 的名称以大写字母开头，在文件中唯一。导入路径可以是相对当前组件的路径或者完整资源 ID，例如 `other_pack:ui/badge.mtrui`。组件调用必须提供其声明的参数，支持静态类型检查和父级坐标偏移。导入关系不得循环。

### 派生值、条件和循环

`Let` 声明派生值，对后续同级节点及其后代可见，支持显式类型标注。修改输入时，运行时重新计算受影响的表达式。

```xml
<UI params="status: Status, clock: Clock">
    <Let name="blink: Boolean" value={clock.millis / 500 % 2 == 0} />
    <If test={status.doorsOpen && blink}>
        <Rect size="300 80" color="#ff9900" />
        <String position="20 52" fontSize="32" color="white">车门开启</String>
    </If>
</UI>
```

`For` 对列表逐项展开，`each` 为元素名，`index` 为可选的从 0 开始的索引。条件表达式只绘制为真的分支；条件为假时也不会占据 Row / Column 的布局位置。

```xml
<UI params="stations: List<Station>, route: Route">
    <Row position="20 20" size="1000 100" itemSize="120" gap="8">
        <For each="station" index="i" of={stations}>
            <Rect size="120 8" color={i == route.nextIndex ? route.color : '#aaaaaa'} />
        </For>
    </Row>
</UI>
```

## 4. 坐标、绘制和布局参考

画布采用像素坐标，左上角为原点，X 向右，Y 向下。后声明的绘制节点覆盖前面的内容。容器和组件中的坐标均相对于其父节点。数值位置和尺寸计算后四舍五入到像素。

所有绘制、容器和组件节点通用 `position`（默认 `0 0`）与 `size`。静态值写作 `position="20 40"`、`size="300 80"`，动态值可用 CEL 列表，例如 `position={[x, y]}`。也可用四值 `position="20 40 300 80"` 同时指定位置和尺寸；尺寸未指定时继承父容器可用尺寸。

| 节点 | 属性及用途 |
|---|---|
| `Rect` | `color`、`radius`（圆角半径，默认 0）；填充矩形 |
| `String` | `color`、`fontSize`（默认 16）、`font`、`align`、`maxWidth`；绘制单行文本 |
| `Polygon` | `points`（CEL 二维坐标列表）、`color`；绘制多边形，点坐标相对于节点位置 |
| `Image` | `source`；按指定尺寸绘制资源包图片，支持 `sourceArea` 裁切、`sourceSize` 逻辑贴图尺寸及 `slice` 九宫格 |
| `Group` | `position`、`size`、`rotate`；相对定位及旋转子节点 |
| `Row` | `gap`（默认 0）、`itemSize`（默认 100）；从左至右依次布局 |
| `Column` | `gap`（默认 0）、`itemSize`（默认 30）；从上至下依次布局 |
| `Clip` | `position`、`size`；裁剪超出区域的子节点 |

- 颜色使用 `#RRGGBB`、`white` 或 `black`。
- `String.position` 的 Y 坐标是文字基线，X 坐标根据 `align`（`left`、`center`、`right`）确定水平对齐点。
- `maxWidth` 大于 0 时，超宽文本水平压缩到目标宽度。长文本也可放入 Clip 并动态改变位置实现滚动。
- `font` 和 `Image.source` 为静态资源路径，可采用完整资源 ID 或相对于组件的路径。例如 `font="my_pack:fonts/oswald.ttf"`、`source="./icon.png"`。
- `Image.sourceArea` 为贴图中的 `x y width height`，`sourceSize` 可指定逻辑贴图宽高（例如 `256 256`），兼容高分辨率资源包。可选 `slice="边框宽度 中间行高度"` 保留四角并拉伸其余区域。
- `rotate` 单位为度，以容器左上角为旋转原点。
- Row 与 Column 的 `itemSize` 是主轴默认子元素尺寸。子元素可用 `size` 显式覆盖，`gap` 仅作为子节点间距。

例如，滚动一段超宽文字：

```xml
<UI params="clock: Clock">
    <Rect size="500 80" color="#18221c" />
    <Clip position="20 10" size="460 60">
        <String position={[460 - clock.millis / 20 % 800, 42]} color="white" fontSize="36">
            Welcome aboard
        </String>
    </Clip>
</UI>
```

## 5. CEL 表达式及类型

表达式遵循 CEL（Common Expression Language）语法，可访问只读参数、局部变量以及 CEL 官方函数与扩展。字符串使用单引号或双引号，列表从 0 开始索引，三元表达式写为 `condition ? a : b`。

| 类型 | 用法 |
|---|---|
| `Boolean` | `true`、`false` |
| `Int`、`Long` | 索引、数量、ID、整秒等整数 |
| `Double` | 小数，例如布局比例 |
| `String` | 字符串 |
| `Color` | 颜色字符串 |
| `List<T>` | 只读列表，例如 `List<Station>` |
| `T?` | 可空类型，例如 `String?` |

整数运算与浮点运算有区别，必要时使用 `double(value)` 或 `int(value)`。例如 `5 / 2` 得到整数，`5.0 / 2.0` 得到浮点数。表达式中不能直接对缺失值进行字段访问或数值运算，应先检查，例如 `eta != null ? string(eta) : '?'`。

常用函数和宏：

| 示例 | 结果 |
|---|---|
| `names.size()` | 列表长度 |
| `name.startsWith('S')` | 前缀判断 |
| `name.split('|')` | 按字面分隔符分段 |
| `stations.map(s, s.name.variants[0])` | 映射列表 |
| `stations.filter(s, s.interchanges.size() > 0)` | 筛选换乘站 |
| `allRoutes.filterText(['name.raw'], ['Airport Express'], ['City '])` | 按一个或多个文本字段路径进行精确值或前缀筛选，忽略字段首尾空白，保留原记录顺序。避免大型列表的 CEL 逐项计算开销。 |
| `math.greatest(1, count)` | 取最大值 |
| `math.least(5, count)` | 取最小值 |
| `regex.extractAll('Line 12', '[0-9]+')` | 提取数字片段 |

组件可在根节点内部通过 `Type` 定义自己的只读记录：

```xml
<UI params="route: Route">
    <Type name="LabelData" fields="text: String, count: Int" />
    <Let name="label: LabelData" value={{'text': route.name.variants[0], 'count': route.stationCount}} />
    <String>{label.text} × {label.count}</String>
</UI>
```

运行时使用 CEL 标准函数、宏及内置扩展。UI 表达式不能调用 Java 类、文件系统或网络接口，也不能修改车辆状态。

## 6. 游戏内数据输入

车辆与站台 UI 可声明额外的 `allRoutes: List<RouteInfo>` 参数，以读取当前世界的全网路线列表。每项包含 `id`、`name`（Translatable）、`number`、`color`、`hidden`。列表复用已有仪表盘数据请求与更新，仅在页面使用该参数时获取。资源包可使用 `<Let>` 加上 CEL 的列表表达式处理路线，依赖未变化时运行时复用计算结果。离线预览快照需提供 `allRoutes` 数组。

入口在 `params` 中声明需要的字段即可使用。未使用的输入无需声明。以下是当前内置记录类型及字段。

### Route

| 字段 | 类型 | 说明 |
|---|---|---|
| `route.id` | Long | 当前路线的内部 ID |
| `route.name` | Translatable | 路线名称 |
| `route.color` | Color | 路线颜色 |
| `route.terminal` | Translatable | 当前路线终点 |
| `route.currentStation` | Translatable | 当前站名 |
| `route.nextStation` | Translatable | 下一站名 |
| `route.stationCount` | Int | 当前路线的站台条目数量 |
| `route.nextIndex` | Int | 当前目标站索引，从 0 开始；到站时为本站索引，未知为 -1 |
| `route.etas` | List<Long?> | 与路线站点顺序对应的预计到站分钟数；不可用为 null |
| `route.interchanges` | List<Interchange> | 车辆当前可用的换乘记录 |
| `route.exits` | List<Exit> | 当前目标车站的出口信息 |

### Station、Interchange、Exit

| 记录 | 字段及类型 |
|---|---|
| `stations: List<Station>` | 当前路线按行驶顺序排列的站点列表，按站台条目组织 |
| `Station` | `id: Long`、`name: Translatable`、`interchanges: List<Interchange>` |
| `Interchange` | `name: Translatable`、`color: Color`、`station: Translatable` |
| `Exit` | `name: Translatable`、`destinations: List<Translatable>` |

通过索引读取站点前检查 `route.nextIndex >= 0 && route.nextIndex < stations.size()`。无线路或数据尚未准备时，站点、换乘、ETA 和出口列表可能为空。

### Status、Car、Vehicle、Clock

| 字段 | 类型 | 说明 |
|---|---|---|
| `status.atStation` | Boolean | 当前处于到站状态 |
| `status.onRoute` | Boolean | 是否在运营路线中 |
| `status.doorsOpen` | Boolean | 车门已开启或正在开启 |
| `status.doorLeftOpen` / `status.doorRightOpen` | Boolean | 左 / 右侧门状态 |
| `status.speed` | Double | 当前速度，米/秒 |
| `status.direction` | Int | 车辆方向，1 或 -1 |
| `status.stationMillis` | Long | 到站后累计毫秒数，离站归零 |
| `car.index` | Int | 车厢索引，从 0 开始 |
| `car.count` | Int | 编组车厢数量 |
| `car.reversed` | Boolean | 是否反向 |
| `vehicle.status` / `vehicle.car` | Status / Car | 上述两个记录的组合 |
| `clock.seconds` | Long | 运行时的整秒时间，可用取模控制轮播 |
| `clock.millis` | Long | 运行时的毫秒时间，可用于连续动画 |

预览时间轴提供模拟时间。游戏内时钟是持续运行的时间，若要按到站后的时间计算动画，使用 `status.stationMillis`。

### 多语言与路线号码

线路、车站等名称使用 `Translatable`。例如 `中央綫|Chung Yang Line||ZY`：

| 字段 | 含义 |
|---|---|
| `raw: String` | 原始完整字符串 |
| `variants: List<String>` | 双竖线之前按单竖线拆分后的名称列表，保留顺序及空段 |
| `description: String?` | 首个双竖线之后的内容，无分隔符时为 null |

语言顺序由资源内容决定，显示英文时要处理只有一种名称的情况。

```xml
<Let name="title" value={en && route.name.variants.size() > 1 ? route.name.variants[1] : route.name.variants[0]} />
<String>{title}</String>
```

换乘信息的 `Interchange.name.description` 携带路线编辑器中的**路线号码**，例如 `ZY`、`2`、`S1`。中英文徽标使用同一编号，名称另行按语言切换。

```xml
<String position="15 23" font="my_pack:fonts/oswald.ttf" fontSize="23" color="white" align="center" maxWidth="25">
    {transfer.name.description != null && transfer.name.description != '' ? transfer.name.description : '?'}
</String>
```

请将字体路径指向资源包内实际提供的字体。全线路图需要支持路线号码传输的服务端版本。

## 7. 将 UI 挂载到车辆

使用 `assets/mtr/mtr_custom_resources.json` 的 `vehicleUis` 数组。每项将一个页面生成的纹理绑定到指定车厢类型的一个或多个屏幕位置。

```json
{
  "vehicleUis": [
    {
      "vehicleId": "my_metro_car_a",
      "ui": "my_pack:ui/door_lcd.mtrui",
      "texSize": [1600, 400],
      "modelYOffset": 0,
      "slots": [
        {
          "name": "door_left",
          "texArea": [0, 0, 1600, 400],
          "pos": [[[1.1, 2.1, -0.8], [1.1, 1.7, -0.8], [1.1, 1.7, 0.8], [1.1, 2.1, 0.8]]],
          "offsets": [[0, 0, -6], [0, 0, 0], [0, 0, 6]]
        }
      ],
      "refresh": { "maxFps": 30 }
    }
  ]
}
```

| 字段 | 说明 |
|---|---|
| `vehicleId` | 对应 vehicles 中的车辆 ID |
| `ui` | 页面资源 ID，支持 .mtrui 或预编译 .ir.json |
| `texSize` | 纹理宽、高，单位 px。每边 1–4096，乘积最多 4,194,304 |
| `modelYOffset` | 各槽位统一沿车身 Y 轴偏移，单位米，默认 0；迁移 JCM DisplayHelper 坐标时使用 1 以还原高度补偿 |
| `slots` | 一个页面纹理的全部屏幕槽位 |
| `name` | 可读的槽位名称 |
| `texArea` | 纹理采样区域 `[x, y, width, height]`，单位 px |
| `pos` | 四边形列表，每个四边形依次使用左上、左下、右下、右上四个三维坐标，单位米，+Y 向上 |
| `offsets` | 重复位置偏移列表，每项为 `[x, y, z]`，单位米；缺省为零偏移 |
| `refresh.maxFps` | 最大刷新频率，1–60，默认 30 |
| `refresh.cullDistance` | 可选的最大可见距离，单位米；缺省由可见性判断 |

一个页面可以包含多个屏幕区域，例如 VER3000 将左右屏幕组合为 2726 × 240 纹理，两侧槽位分别采样 `[0, 0, 1363, 240]` 与 `[1363, 0, 1363, 240]`。也可以为同一 vehicleId 配置多个独立页面。

在游戏中启用资源包并确认屏幕方向、位置及 UV 区域。若从 JCM 迁移，要同步移除原脚本的对应 LCD 绘制回调，保留车辆其他功能代码，确保同一屏幕只由一套渲染系统绘制。

## 8. 构建、检查与分发

普通资源包将 .mtrui 源码与字体、图片放入标准 assets 路径即可，游戏资源重载时自动编译并缓存。修改源文件后重新加载资源包。

也可以独立分发包含所有导入组件的预编译 IR。在资源包根目录执行以下命令，输出文件必须是新文件。

```sh
java -cp /path/to/mod.jar org.mtr.mod.ui.UiCompiler assets my_pack:ui/door_lcd.mtrui assets/my_pack/ui/door_lcd.ir.json
```

随后将清单中的 `ui` 改为 `my_pack:ui/door_lcd.ir.json`。字体和图片仍需包含在资源包中。IR 与编译器及表达式环境版本相关，升级运行时后需重新生成不兼容的 IR。

### 命令行预览

`UiTool` 接收 JSON 请求，`action` 支持 `check`、`preview` 和 `benchmark`。例如使用一个现成的 `my_pack:ui/clock.mtrui`（仅声明 `clock: Clock`）：

```json
{
  "action": "preview",
  "assets": "assets",
  "entry": "my_pack:ui/clock.mtrui",
  "width": 800,
  "height": 200,
  "snapshot": {
    "clock": {"seconds": 5, "millis": 5000}
  },
  "output": "preview.png"
}
```

保存为 `request.json` 并运行：

```sh
java -Djava.awt.headless=true -cp /path/to/mod.jar org.mtr.mod.ui.UiTool request.json
```

预览快照必须包含入口声明的所有输入，记录类型使用与第 6 节相同的字段。可参考编辑器内置快照（`tools/mtrui-vscode/test-fixtures/demo.json`）。`fallbackAssets` 可指定额外资产目录或 ZIP。省略 `output` 时返回 Base64 PNG；使用 `check` 时无需尺寸和快照，仅验证编译。基准还可指定 `rounds`、`frames`、`stepMillis`，用于测量编译及光栅化。

## 9. 编写性能友好的页面

- 默认最大刷新频率为 30 FPS，仅在依赖变化导致实际画面改变时重绘。无需为静态内容设置刷新计时器。
- 语言轮播和整秒闪烁优先使用 `clock.seconds`；连续位置动画使用 `clock.millis`。远处、尺寸过小或不可见的屏幕自动降低更新频率或停止更新。
- 相同内容的屏幕可共享纹理。局部变化可使用局部光栅化和纹理上传，大面积变化自动回退全量更新。
- 使用 If 限制可见内容、Clip 限制滚动区域，并尽量使循环规模与实际线路站数相符。单个循环最大 1024 项，画布尺寸及表达式数量也受运行时限制。
- 明确处理空列表、可空 ETA、无线路、到站、不同语言长度及缺失字体或资源。

扩展的播放最大 30 FPS，复用编译计划与字体资源；若画面无变化则继续显示上一帧。实际游戏帧率还取决于屏幕可见性和渲染预算。性能实测记录见 `docs/ui-p2-benchmark.md`。

示例资源位于 `docs/examples/vehicle-lcd/`（SP1900）和 `docs/examples/ver3000-lcd/`（VER3000），可用来比较车门状态、双语轮播、线路图、换乘徽标和到站页面。

## 10. 站台门 UI

PSD / APG 支持使用刷子设置显示样式和方向。刷子优先连接同朝向且相邻的未连接玻璃，无可连接的边时打开设置界面。Shift + 刷子保留门锁及玻璃连接操作。

资源包通过 `assets/mtr/mtr_custom_resources.json` 的 `platformDoorUis` 注册样式。每项有唯一的命名空间 ID、可读名称、可选的 `maxFps`（默认 30，范围 1–60）以及 `variants` 对象。未指定的 variant 使用内置默认样式。资源包移除后，已保存的样式 ID 保留，并自动回退默认显示。

| Variant | 显示位置 |
|---|---|
| `psd_arrow` | 全高站台门终点方向指示 |
| `psd_route` | 全高站台门线路图 |
| `apg_arrow` | 半高站台门终点方向指示 |
| `apg_route` | 半高站台门线路图 |
| `apg_station_name` | 半高站台门背面站名 |
| `color_strip` | 两种站台门的线路色带 |

页面 ID 可以是 `.mtrui` 或预编译 `.ir.json`。内置页面位于 `mtr:ui/platform_door/`。

### 可用数据

在根组件中声明 `<UI params="platform: PlatformDisplay, clock: Clock">`，其中 clock 可选。画布尺寸由门组实际宽高比和游戏动态纹理分辨率决定。

| 字段 | 类型及用途 |
|---|---|
| `id`, `number` | Long 站台 ID、String 站台号码 |
| `variant` | String，当前显示区域 |
| `width`, `height` | Int，画布像素尺寸 |
| `transparent` | Boolean，PSD 默认透明背景 |
| `name`, `destination` | Translatable，站名及终点方向文字 |
| `namePrimary`, `nameSecondary` | String，按语言设置拆分的站名 |
| `destinationPrimary`, `destinationSecondary` | String，按语言设置拆分的终点文字 |
| `arrowLeft`, `arrowRight`, `terminating` | Boolean |
| `direction` | Int，0 无、1 左、2 右/线路图翻转、3 双向 |
| `colors` | List&lt;Color&gt;，线路颜色 |
| `routes` | List&lt;PlatformRoute&gt;，每条路线含 name、color、destination、stations、currentIndex |
| `segments`, `nodes` | 内置分支线路图的绘制几何与站点布局 |
| `fontSize`, `labelWidth` | Int，线路图标签建议字号与宽度 |

默认设置界面自身也是 `.mtrui`。新的 `Hit` 节点具有 `position`、`size`、`action`，点击时由游戏内宿主处理指定动作，显示页面中的 Hit 不会产生画面或执行任何代码。

设置页复用 `mtr:ui/gui/inventory_panel.mtrui` 和 `mtr:ui/gui/button.mtrui` 中的 Minecraft 库存与按钮皮肤。游戏内的 GUI 宿主支持 `String native="true"`，将对应文字作为顶层标签交给 Minecraft 字体渲染器；离线预览仍使用 `font` 指定的字体。
