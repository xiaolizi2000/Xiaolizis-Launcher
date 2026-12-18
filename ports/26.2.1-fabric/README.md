# Xiaolizi's Practical Mod · MC 26.2 / Fabric

本目录是 **26.2** 的独立工程（端口 `26.2.1-fabric`），内容与 26.3 NeoForge 基线一致，单独构建、单独出包。

上一级 [多版本总览](../README.md) ｜ 仓库 <https://github.com/xiaolizi2000/Xiaolizi-s-Practical-Mod>

## 本端口信息

| 项 | 值 |
| --- | --- |
| Minecraft | `26.2` |
| 加载器 | Fabric Loader 0.20.1 |
| 依赖 | Fabric API 0.161.1+26.2 |
| Java | 25 |
| 归档名 | `xiaolizi-practical-mod-1.4.1-mc26.2.1-fabric.jar` |

## 构建

Gradle（`gradlew build`），产物在 `build/libs/`。

```powershell
cd ports/26.2.1-fabric
.\gradlew build
```

产物：`build/libs/xiaolizi-practical-mod-1.4.1.jar`，归档到 `../dist/xiaolizi-practical-mod-1.4.1-mc26.2.1-fabric.jar`。

> 注意：官方版本清单里没有 26.2.1，`gradle.properties` 实际指向 26.2 依赖，产物只是按 26.2.1 命名归档。要么删掉这个端口，要么等真有 26.2.1 再改版本号重编。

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
- 首次构建需联网拉 Gradle/Loom 依赖；仓库未保留 `.gradle` 缓存。

## 许可

MIT。反馈：<https://github.com/xiaolizi2000/Xiaolizi-s-Practical-Mod/issues>

