# Xiaolizi's Practical Mod · MC 1.21.11 / NeoForge

本目录是 **1.21.11** 的独立工程（端口 `1.21.11-neoforge`），内容与 26.3 NeoForge 基线一致，单独构建、单独出包。

上一级 [多版本总览](../README.md) ｜ 仓库 <https://github.com/xiaolizi2000/Xiaolizi-s-Practical-Mod>

## 本端口信息

| 项 | 值 |
| --- | --- |
| Minecraft | `1.21.11` |
| 加载器 | NeoForge 21.11.48 |
| 依赖 | — |
| Java | 21 |
| 归档名 | `xiaolizi-practical-mod-1.4.1-mc1.21.11.jar` |

## 构建

自写脚本直接调 `javac`，不依赖 Gradle。

```powershell
cd ports/1.21.11-neoforge
.\build-nf-1.21.11.ps1 -MinecraftJar ..\_nf_cache\minecraft-merged-clean-1.21.11.jar
```

产物：`build/xiaolizi-practical-mod-1.4.1-mc1.21.11.jar`，归档到 `../dist/xiaolizi-practical-mod-1.4.1-mc1.21.11.jar`。

> 必须显式传 `-MinecraftJar` 指向 `_nf_cache\minecraft-merged-clean-1.21.11.jar`（已用 ASM 摘掉 Fabric 接口的 mojmap 基座）；不传会用原版混淆包编译并报上千个错误。`_nf_cache\cp-1.21.11` 是编译期专用依赖，不会打进产物。

## 公共源码

本端口 `src` 只保留与同组端口不同的文件；完全相同的文件在 `../nf-121x-shared`，由构建配置一并编入，规则见 [nf-121x-shared/README](../nf-121x-shared/README.md)。

## 安装

1. 安装对应 Minecraft 版本与加载器。
2. 把上面列出的 jar 放进该实例的 `mods/` 目录，只放这一个即可。
3. 用该加载器启动游戏；首次启动会生成 `config/xiaolizi-companion.properties`。

本模组只应装在客户端。部分功能受单人世界或服务器权限限制，安装本模组不会自动给服务器授权。

## 内容

功能清单与多版本总览见上一级 [README](../README.md)。本端口与 26.3 NeoForge 基线保持同一套模块：工具箱与设置分区、RPG 标题界面、小地图与导航、音乐与歌词、中文指令、连锁采集、口渴、物品堆叠、尸体、纸娃娃、游戏内下载器、剪辑室、聊天记录、大模型对话。

## 已知限制

- 构建验证：编译 0 错误，产物已归档到 `../dist/`。
- 实机验证：未在本端口进游戏跑过；输入事件转发（`InputEvent` / `RenderGuiLayerEvent`）与眨眼图层若实机上不生效，属于待修项，模组侧有判空，不会崩。
- 本端口用自写 `javac` 脚本，不依赖 Gradle 与 `.gradle` 缓存；但 `_nf_cache` 内的 universal jar / 清理基座必须保留，否则无法重编。

## 许可

MIT。反馈：<https://github.com/xiaolizi2000/Xiaolizi-s-Practical-Mod/issues>


