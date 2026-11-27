# Vastsea MTR

面向 Minecraft 1.20.1 Forge 的 MTR 仓库。

| 目录 | 导入来源 | 基线 |
| --- | --- | --- |
| `mtr/` | `Minecraft-Transit-Railway/Minecraft-Transit-Railway` | `739dba4488fd`（4.0.5） |
| `transport-simulation-core/` | `Minecraft-Transit-Railway/Transport-Simulation-Core` | `ecde7247f420`（待与随附核心 JAR 核对） |

## 构建 Forge 1.20.1 基线

安装 JDK 21、JDK 17 和 Node.js 20。在仓库根目录以 JDK 21 运行下列命令。

```sh
./build-forge.sh
```

主模组使用 `mtr/libs/` 随附的模拟核心。MTR 产物位于 `mtr/build/release/`。

MTR 和模拟核心通过 Git subtree 导入。4.0.x 的修复从上游 MTR 的维护分支选择性同步。4.1 的功能从 `stonecutter` 按项回移。
