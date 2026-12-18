# OptimizeCore 26.3 Fabric

这是 `OptimizeCore` 的 **Minecraft 26.3 / Fabric** 源码副本。原始 NeoForge 源码没有被修改，本目录只替换加载器层与 tick 入口。

| 项目 | 信息 |
| --- | --- |
| 模组 ID | `optimizecore` |
| 版本 | `1.1.0` |
| Minecraft | `26.3` |
| Fabric Loader | `0.20.1` |
| Java | `25` |
| 许可 | MIT |

## 与 NeoForge 版的差异

- 入口改为 `net.fabricmc.api.ModInitializer`，不再使用 `@Mod`。
- 配置目录改用 `FabricLoader.getInstance().getConfigDir()`。
- 服务端 tick 由 `MinecraftServerMixin` 注入 `tickServer`，客户端 tick 由 `MinecraftClientMixin` 注入 `tick`，不依赖 Fabric API。
- 元数据由 `neoforge.mods.toml` 改为 `fabric.mod.json`。
- 其余优化逻辑、配置字段和 Mixin 目标保持不变。

## 构建

需要 JDK 25，以及本机已安装的 Minecraft 26.3 和 Fabric Loader 0.20.1。

```powershell
cd "C:\Users\Administrator\Desktop\Xiaolizis Launcher v1.4.1\ports\OptimizeCore\26.3-fabric"
pwsh -NoProfile -File .\build-fabric.ps1
```

产物：

```text
build/libs/optimizecore-fabric-1.1.0-mc26.3.jar
```

## 安装

1. 安装 Minecraft 26.3 和 Fabric Loader 0.20.1。
2. 将 jar 放入实例的 `mods` 目录。
3. 不需要额外安装 Fabric API。

## 配置

首次启动会生成 `config/optimizecore.json`，字段与 NeoForge 版一致。

## 许可

本项目使用 [MIT License](LICENSE)。
