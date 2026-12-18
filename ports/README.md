# Xiaolizi's Practical Mod

Xiaolizi's Practical Mod 是一款 Minecraft **客户端**模组，提供游戏内工具箱、RPG 风格标题界面、本地/在线音乐与歌词、小地图与导航、中文指令、生存辅助、尸体与纸娃娃、游戏内下载器、剪辑室、大模型对话等模块。

| 项目 | 信息 |
| --- | --- |
| 显示名 | `Xiaolizi's Practical Mod` |
| 模组 ID | `xiaolizicompanion`（保持不变，兼容老存档与老配置） |
| 版本 | `1.4.1` |
| 加载器 | Fabric / NeoForge，按 Minecraft 版本分别打包 |
| 运行端 | 客户端（`client`） |
| Java | 21 编译；1.20.x 端口使用 17 |
| 授权 | MIT |

源码仓库：<https://github.com/xiaolizi2000/Xiaolizi-s-Practical-Mod>

## 支持矩阵

每个目录都是独立工程，可单独构建。

| Minecraft | Fabric | NeoForge | 构建方式 | 产物 |
| --- | --- | --- | --- | --- |
| 1.20.1 | `1.20.1-fabric` | — | `gradlew build` | `xiaolizi-practical-mod-1.4.1-mc1.20.1-fabric.jar` |
| 1.20.4 | `1.20.4-fabric` | — | `gradlew build` | `xiaolizi-practical-mod-1.4.1-mc1.20.4-fabric.jar` |
| 1.21.1 | `1.21.1-fabric` | `1.21.1-neoforge` | `gradlew build` / `build-nf-1.21.1.ps1` | `...-mc1.21.1-fabric.jar` / `...-mc1.21.1.jar` |
| 1.21.11 | `1.21.11-fabric` | `1.21.11-neoforge` | `gradlew build` / `build-nf-1.21.11.ps1` | `...-mc1.21.11-fabric.jar` / `...-mc1.21.11.jar` |
| 26.1 | `26.1-fabric` | `26.1-neoforge` | `gradlew build` / `build-nf.ps1 -NoCopy` | `...-mc26.1-fabric.jar` / `...-mc26.1.jar` |
| 26.2 | `26.2-fabric` | `26.2-neoforge` | `gradlew build` / `build-nf.ps1 -NoCopy` | `...-mc26.2-fabric.jar` / `...-mc26.2.jar` |
| 26.2.1 | `26.2.1-fabric` | `26.2.1-neoforge` | `gradlew build` / `build-nf2.ps1 -NoCopy` | `...-mc26.2.1-fabric.jar` / `...-mc26.2.1.jar` |
| 26.3 | `26.3-fabric` | `26.3-neoforge` | `gradlew build` / `build.ps1 -NoCopy` | `...-mc26.3-fabric.jar` / `...-mc26.3.jar` |
| 26.4 | `26.4-fabric` | `26.4-neoforge` | `build-offline.ps1` | `...-mc26.4-fabric.jar` / `...-mc26.4.jar` |

`26.3-neoforge` 是内容基线，其余端口以它为参照对齐；改功能时先在基线改，再向下游端口同步。

五个共享池按「同组端口逐字节一致」划分：`fabric-shared`、`fabric-120x-shared`、`fabric-121x-shared`、`nf-26x-shared`、`nf-121x-shared`。改某池里的文件等于同时改整组端口，改完必须重编并对比 jar 条目清单。

## 目录结构

```text
ports/
├── dist/                 # 全部已构建产物（16 个 jar）
├── <mc>-<loader>/       # 16 个独立工程（同组一致的文件已抽出，只放差异）
├── fabric-shared/        # 26.x Fabric 公共源码（122 java + 52 资源）
├── fabric-120x-shared/   # 1.20.1 / 1.20.4 Fabric 公共源码（141 + 24）
├── fabric-121x-shared/   # 1.21.1 / 1.21.11 Fabric 公共源码（101 + 22）
├── nf-26x-shared/        # 26.x NeoForge 公共源码（80 + 52）
├── nf-121x-shared/       # 1.21.1 / 1.21.11 NeoForge 公共源码（39 + 21）
├── _nf_cache/            # NeoForge 编译基座（重新构建时需要，勿删）
├── neoforge-bridge/      # NeoForge → Fabric 兼容层源码
└── mods_src/             # （上一级目录）26.3 NeoForge 原始工程，只对照不改动
```

`dist/` 之外的 jar 都可能被构建脚本重新生成；归档时把各端口 `build/` 下的 jar 复制到 `dist/` 即可。

## 构建

环境：JDK 25（`JAVA_HOME` 指向 JDK 25，编译目标 `--release 21`；1.20.x 端口为 17）。首次构建需要联网拉取 Gradle、Loom 与依赖；仓库里没有保留各端口的 `.gradle/` 缓存。

Fabric 端口：

```powershell
cd ports/26.3-fabric
.\gradlew build          # 加 --offline 可复用本地缓存
```

NeoForge 端口（自写脚本，直接调用 `javac`，不依赖 Gradle）：

| 端口 | 命令 |
| --- | --- |
| `1.21.1-neoforge` | `.\build-nf-1.21.1.ps1` |
| `1.21.11-neoforge` | `.\build-nf-1.21.11.ps1 -MinecraftJar <...>\_nf_cache\minecraft-merged-clean-1.21.11.jar` |
| `26.1` / `26.2` | `.\build-nf.ps1 -NoCopy` |
| `26.2.1` | `.\build-nf2.ps1 -NoCopy` |
| `26.3` | `.\build.ps1 -NoCopy` |
| `26.4` | `.\build-offline.ps1` |

注意事项：

- `1.21.11-neoforge` 必须显式传 `-MinecraftJar` 指向 `_nf_cache/minecraft-merged-clean-1.21.11.jar`，否则会拿原版混淆包编译并报出成百上千个错误。该 jar 由 `_nf_cache/tools/StripFabric.java`（ASM 摘除 Fabric 接口）从 Loom 的 named 合并包生成。
- NeoForge 端口的编译期依赖来自 `_nf_cache`（各版本 universal jar，以及 `cp-1.21.11/` 下的 Fabric 模块 jar，仅编译用、不会打进产物）。
- 1.20.4 / 1.21.1 / 1.21.11 Fabric 端口的 mixin 用 intermediary 名 + `remap=false`（这三个工程的 mixin 注解处理器找不到映射），属于已知取舍。

## 安装

1. 安装对应 Minecraft 版本与加载器。
2. 把对应 jar 放进该实例的 `mods/` 目录。
3. 用对应加载器启动游戏。

首次启动后配置文件位于 `config/xiaolizi-companion.properties`，地图缓存位于 `config/xiaolizi-map-cache`。

## 功能概览

- **工具箱与界面**：`F7` 工具箱、`F10` 模组设置（分区布局）、`F8` 联机面板、`F9` 信息面板；毛玻璃面板、圆角、主题与启动器同步，`F1` 可隐藏除桌面歌词外的 GUI。
- **标题界面**：左侧 RPG 布局、自定义图片/MP4 背景、徽章信息、右上角时钟。
- **小地图与导航**：`M` 编辑视图，笔迹/地点/缩放/PNG 导出，已探索地形按瓦片缓存到 `config/xiaolizi-map-cache`（导出改用原版地图像素仍在处理中）。
- **音乐与歌词**：默认目录 `xiaolizi/music`，支持 MP3 + 同名 LRC、回退原版音乐、无本地曲目时播放线上热门、仿网易云桌面歌词、断点续播与封面联网缓存。
- **中文指令**：聊天栏输入中文即执行，词典驱动、支持 Tab 补全，全部文案走 `lang/*.json` 本地化键名。
- **生存与 RPG**：连锁采集、口渴系统、物品堆叠上限扩展、尸体（`CorpseEntity`）、纸娃娃、眨眼与披风微动画、目标栏。
- **工具**：游戏内多线程下载器（SHA-256 校验、失败重试）、剪辑室（FFmpeg 外挂、素材导入）、聊天记录、大模型对话（`#` 触发）。闹钟与计时器仍在开发中。
- **性能**：方块实体距离剔除、粒子距离剔除与每 tick 预算、自适应降载。

## 状态说明

- 16 个端口当前全部编译通过（0 编译错误），产物已归档到 `dist/`。
- 实机验证尚未覆盖全部版本：标题界面、输入事件转发（`InputEvent` / `RenderGuiLayerEvent`）、眨眼图层在部分 Fabric 端口仍待实机确认，相关模块已做判空，不会崩溃但可能静默不生效。
- 部分功能受单人世界/服务器权限限制；模组不会自动为服务器授权。

## 许可

MIT，版权信息与 Mod 元数据见各端口 `src/main/resources`。

问题反馈：<https://github.com/xiaolizi2000/Xiaolizi-s-Practical-Mod/issues>
