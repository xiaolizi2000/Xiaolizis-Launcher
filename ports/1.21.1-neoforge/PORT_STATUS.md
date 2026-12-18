# 1.21.1 NeoForge 端口状态

已存在的旧产物：`xiaolizi-practical-mod-1.4.1-mc1.21.1.jar`（2,598,919 B）。
本次重建产物：`build\xiaolizi-practical-mod-1.4.1-mc1.21.1.jar`（2,633,059 B，1261 条目 / 1121 class，major 65 = Java 21）。
副本：`ports\mods\xiaolizi-practical-mod-1.4.1-mc1.21.1.jar`（未随本次更新）。
源码：`src\main\java` 97 个 java

## 构建环境

本机没有 1.21.1 的 NeoForge 安装，但 MCreator 的 Gradle 缓存里有完整的一套：

- `neoforge-21.1.232-universal.jar`（3,542,450 B）`…\.mcreator\gradle\caches\modules-2\files-2.1\net.neoforged\neoforge\21.1.232\…`
- `loader-4.0.42.jar`、`bus-8.0.5.jar`、accesstransformers / srgutils / JarJar / sponge-mixin 等（同缓存）
- 1.21.1 的 mojmap 合并包：`…\.gradle\caches\fabric-loom\minecraftMaven\net\minecraft\minecraft-merged\1.21.1-loom.mappings.1_21_1.layered+hash.2198-v2\…jar`（29,999,087 B）

`maven.neoforged.net` 与 `bmclapi2` 都超时不可达，所以完全用本地缓存离线编译。

## 源码来源与策略

26.3 的 138 个源是 26.x API 写的（`GuiGraphicsExtractor`、`Identifier`、`InputEvent.Key.getKeyEvent()`、`keyPressed(KeyEvent)` 等），在 1.21.1 上要改的地方比 1.21.11 多得多（光 `keyPressed` 旧签名就有 13 处）。1.21.11 那版的做法（26.3 → 机械替换）在 1.21.1 不划算。

本端口改用 **1.21.1 自己的适配源码**为基底：`ports\1.21.1-fabric\src\main\java\com`（95 源，去掉 `companion\fabric` 桥接层后 91 源，0 处 `net.fabricmc` 引用），功能集与 1.21.1 Fabric 端口一致。

## 本次为 NeoForge 21.1 做的 7 处 API 修正

| 文件 | 问题 | 修正 |
|---|---|---|
| `ChainMiner.java` | `event.level.block.BreakBlockEvent`（26.x 新包）不存在 | 改为 `net.neoforged.neoforge.event.level.BlockEvent.BreakEvent` |
| `XiaoliziCompanion.java` | `client.event.lifecycle.ClientStoppingEvent` 不存在 | 改为 `net.neoforged.neoforge.event.GameShuttingDownEvent` |
| `XiaoliziCompanion.java` | `ScreenEvent.KeyPressed.Pre.getKey()` | `getKeyCode()` |
| `InputFeedback.java` | 界面按键取 `getKey()` | `getKeyCode()`（`InputEvent.Key` 仍用 `getKey()`） |
| `OptimizeCore.java` | `FMLEnvironment.getDist()` 不存在 | `FMLEnvironment.dist`（public static final 字段） |
| `ThirstSystem.java` | `.serialize(Codec.INT.fieldOf("thirst"))` 传了 `MapCodec` | `.serialize(Codec.INT)` |
| `optimizecore/mixin` 四个类 | 注入目标是 Fabric intermediary 名（`method_6023` / `method_23622` / `method_3058` / `method_48579`），NeoForge 运行时是 official 名，会静默失效 | 全部换成 mojmap 名：`serverAiStep` / `getOverlayCoords` / `add` / `renderWidget`（均已 javap 核过在 1.21.1 唯一匹配，`require = 0` 保留） |

## 打包配置

- `META-INF\neoforge.mods.toml`：`minecraft [1.21.1,1.21.2)`、`neoforge [21.1.0,)`、license MIT、`[[mixins]] config = "optimizecore.mixins.json"`
- `pack.mcmeta`：`pack_format 34` + `supported_formats [34,34]`（1.21.1 的 resource_major）
- jlayer / jcodec 平铺进 jar（`javazoom` 81 + `org/jcodec` 989 条目），不靠嵌套包

## 2026-12-13 26.3 功能精选移植

- 从同版本 Fabric 源单独移植下载器后台和时钟状态模块；没有复制 Fabric 入口或桥接层。
- `/xl download <http(s)-url>` 在 `xiaolizi-downloads` 目录后台下载；`/xl download_status` 查看任务，`/xl download_cancel` 取消。支持分段下载、失败重试和自动命名；后台 API 支持可选 SHA-256 校验，但当前命令界面尚未开放校验值输入。
- `/xl clock status` 查看状态；`/xl clock alarm set <hour> <minute>` 设置每日闹钟，`alarm on|off` 控制开关；`timer set <seconds>` 开始 10 秒至 6 小时倒计时，另有 `timer start|pause|reset`。设置保存于 `config\xiaolizi-clock.json`，到点用原版标题/聊天提示和提示音提醒。
- 本次构建成功：95 个 Java 源，jar 2,626,039 B（1259 条目 / 1119 class）；新增类字节码 major 65（Java 21）。未进行客户端实机验证。
- `build-nf-1.21.1.ps1` 将 javac 参数文件写入工程 `build` 目录，避免使用系统临时目录。

## 2026-12-13 便携模块追加

- 移植并接入同版本 Fabric 的 `QolExtras`：低耐久装备提醒（`qol.dura`，默认 10%，设为 0 关闭）、死亡坐标可点击复制（`qol.deathcoords`，默认开启）、`/xl copycoords` 和 `/xlstack [radius]`（搜索半径 2–24，默认 8，快速将背包物品补入附近已有堆叠）。`/xlstack` 与死亡事件依赖 NeoForge 服务端命令/事件，客户端单人整合服可用；多人服需服务器也加载此模组。
- 移植 `TitleClock` 并接入标题屏渲染；右上角显示日期与本地时间，日期样式随原版选定语言调整。
- 离线重建通过：97 个 Java 源，jar 2,633,059 B（1261 条目 / 1121 class）；新增类 major 65（Java 21）。未进行实机验证。
- 未纳入 `GlobalDm`：其实现会连接公共 MQTT 中转 `broker.emqx.io`（TLS/明文端口），属于额外的外部网络与隐私行为，本轮不在未单独确认服务行为的情况下接入。其余 AiChat、Studio、Replay、浏览器等不属于本次便携小模块范围；浏览器端还依赖较新的 26.x 界面/输入 API。

## 与 26.3 的剩余差距

26.3-NeoForge 中其余 26.x 模块仍未纳入，包括 AiChat、Studio 剪辑室、尸体系统、眨眼编辑器、录像回放、全局私信、GearStack、ModuleDock 等。CdpBrowser / ChromeBrowserScreen / LiteBrowserScreen 依赖 26.x 浏览器栈，同样未纳入。

## 未验证

**没有任何实机运行记录。** 本机 `.minecraft\versions` 里没有 1.21.1，也没有 1.21.1 的 NeoForge 安装，起不了客户端。当前只完成：编译通过（0 error）、字节码版本核验（major 65）、资源/元数据核验、mixin 目标方法在 1.21.1 中唯一存在。

## 重建

```powershell
cd ports\1.21.1-neoforge
.\build-nf-1.21.1.ps1
```

脚本默认参数已指向上面那套本地缓存；产物在 `build\xiaolizi-practical-mod-1.4.1-mc1.21.1.jar`。注意 classpath 里要排除 `*-sources.jar` 和 MCreator 的 `forge_gradle` 目录（那里有非 zip 的占位文件，javac 会报 `zip END header not found`）。
