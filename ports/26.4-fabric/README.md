# Xiaolizi's Practical Mod · MC 26.4 / Fabric

本目录是 **26.4** 的独立工程（端口 `26.4-fabric`），内容与 26.3 NeoForge 基线一致，单独构建、单独出包。

上一级 [多版本总览](../README.md) ｜ 仓库 <https://github.com/xiaolizi2000/Xiaolizi-s-Practical-Mod>

## 本端口信息

| 项 | 值 |
| --- | --- |
| Minecraft | `26.4` |
| 加载器 | Fabric Loader 0.20.1 |
| 依赖 | Fabric API 0.166.2+26.4 |
| Java | 25 |
| 归档名 | `xiaolizi-practical-mod-1.4.1-mc26.4-fabric.jar` |

## 构建

离线脚本：直接用本机 26.4 原版 + Fabric API 依赖编译，不跑 Gradle。

```powershell
cd ports/26.4-fabric
.\build-offline.ps1
```

产物：`build/xiaolizi-practical-mod-1.4.1-mc26.4-fabric.jar`，归档到 `../dist/xiaolizi-practical-mod-1.4.1-mc26.4-fabric.jar`。

> 需要本机 `.minecraft\versions\26.4` 存在；也可用 `.\gradlew build`（需联网）。

## 公共源码

本端口 `src` 只保留与其它 26.x Fabric 端口不同的文件；122 个 Java 与 52 个资源与其它四个端口逐字节一致，已移入 `../fabric-shared`，由 `build.gradle` 的 `sourceSets` 编入（`26.4-fabric` 由 `build-offline.ps1` 编入）。规则见 [fabric-shared/README](../fabric-shared/README.md)。

改了公共文件后要重编，并对比新旧 jar 条目清单确认没漏类。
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
- 默认走 `build-offline.ps1`，不需要 Gradle 缓存；改用 `gradlew build` 时首次需联网拉依赖。

## 许可

MIT。反馈：<https://github.com/xiaolizi2000/Xiaolizi-s-Practical-Mod/issues>


