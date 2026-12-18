# 移植顺序与差异

原版参考：`../mods_src`（26.3 NeoForge，不改）。

## 第一批：26.3 Fabric

- 目标：Fabric Loader 0.20.1、Fabric API 0.166.2+26.3、Java 25、Loom 1.17。
- 做法：保留原代码结构，新增 Fabric 入口、Fabric 事件桥、配置兼容层；只改 `ports/26.3-fabric`。
- 先过编译，再做标题界面、HUD、按键、音乐、小地图、口渴、联机的实机验证。

## 第二批：26.2.1 / 26.2 / 26.1

- 这三个版本和 26.3 的 API 最接近，优先做。
- 每个版本先复制 26.3 Fabric 的适配层，再按该版本 Fabric API / NeoForge API 修事件名和注册表。
- NeoForge 侧只复制必要的兼容层，不反向改 26.3 原版。

## 第三批：1.21.11 / 1.21.1

- 主要差异：`Identifier` / `ResourceLocation`、渲染提取器、物品组件、按键分类、HUD 事件。
- Java 21；NeoForge 版本分别是 21.11.x / 21.1.x。
- 物品、配方、药水效果需要按 1.21 的数据格式重做。

## 第四批：1.20.4 / 1.20.1

- 差异最大：Java 17、`ResourceLocation`、`GuiGraphics`、无数据组件、旧版注册与网络 API。
- 1.20.1 的 NeoForge 与 Forge 关系特殊，需要单独确认事件基类。
- 物品、配方、药水、附件、HUD 都要重写，不能只改 import。

## 结论

16 个目标不是简单改版本号；每一列都要单独编译和实机验证。源码副本已经按目录分开，后续按上面的顺序推进，避免把 26.3 NeoForge 原版改坏。
