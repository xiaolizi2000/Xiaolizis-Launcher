# Companion 多版本构建状态（2026-12-07）

本目录保持每个「版本 + 加载器」一份独立源码，26.3 NeoForge 原工程 `..\mods_src` 全程未修改。

> **2026-12-08 清理**：所有 `build/`、`.gradle/`、`dist/*.jar`、`build.log` 已删到回收站，目录里只剩源码、依赖 jar 与构建脚本。重建见 `REBUILD.md`，或直接 `pwsh -File rebuild-all.ps1`（14 个工程均已带 Gradle Wrapper）。

## 已适配版本（产物已清理，可随时重建）

| 版本 | 加载器 | 源码目录 | 重建后产物路径 |
| --- | --- | --- | --- |
| 26.3 | Fabric | `26.3-fabric` | `build/libs/xiaolizi-practical-mod-1.4.1.jar` + sources |
| 26.2 | Fabric | `26.2-fabric`、`26.2.1-fabric` | `build/libs/xiaolizi-practical-mod-1.4.1.jar` + sources |
| 26.1 | Fabric | `26.1-fabric` | `build/libs/xiaolizi-practical-mod-1.4.1.jar` + sources |
| 1.21.11 | Fabric | `1.21.11-fabric` | `build/libs/xiaolizi-practical-mod-1.4.1.jar` + sources |
| 1.21.1 | Fabric | `1.21.1-fabric` | `build/libs/xiaolizi-practical-mod-1.4.1.jar` + sources |
| 1.20.4 | Fabric | `1.20.4-fabric` | `build/libs/xiaolizi-practical-mod-1.4.1.jar` + sources |
| 1.20.1 | Fabric | `1.20.1-fabric` | `build/libs/xiaolizi-practical-mod-1.4.1.jar` + sources |
| 26.3 | NeoForge | `26.3-neoforge` | `build/xiaolizi-practical-mod-1.4.1-mc26.3.jar` |
| 26.2 | NeoForge | `26.2-neoforge` | `build/xiaolizi-practical-mod-1.4.1-mc26.2.jar` |
| 26.1 | NeoForge | `26.1-neoforge` | `build/xiaolizi-practical-mod-1.4.1-mc26.1.jar` |
| 26.2.1 | NeoForge | `26.2.1-neoforge` | 以 26.2 构建产物作为别名 |
| 1.21.11 | NeoForge | `1.21.11-neoforge` | `build/xiaolizi-practical-mod-1.4.1-mc1.21.11.jar` |

> 26.2.1 没有独立的 Minecraft / NeoForge / Fabric API 运行时，26.2.1 两个目录均以 26.2 编译。

## 源码已就位、构建未通过

| 版本 | 加载器 | 状态 |
| --- | --- | --- |
| 1.20.4 | NeoForge | 原始源码快照；本机只有 NeoForge 20.4.253 universal，缺 1.20.4 对应的 FML 1.x loader，javac 无法解析 `@Mod` / `ModContainer`/`IEventBus`，未产出 jar |
| 1.20.1 | NeoForge | 原始源码快照；缺 NeoForge 20.1.x 及 FML 1.x 依赖，未产出 jar |

## 构建入口

- Fabric：各目录内 `gradle.properties` 已写死版本、Fabric API 与 Java 版本，直接 `.\gradlew.bat build`（Wrapper 已随目录提供，Gradle 9.6.1，分发包走 `repo.huaweicloud.com` 镜像）。1.20.1 使用 Loom 1.11.1，其余 1.17.21。
- NeoForge 26.x：各目录内 `build-nf.ps1`，用本机 `26.1` / `26.2` / `26.3` 客户端 jar + 对应 NeoForge universal 离线编译。
- 1.21.11 NeoForge：`1.21.11-neoforge\build-nf-1.21.11.ps1 -MinecraftJar <1.21.11 命名映射 jar>`；用 NeoForge 21.11.48 universal + FML 2.0.17，Java 21。
- 26.3 NeoForge 原工程：`..\mods_src\build.ps1`，未改动。

## 各版本已处理的关键 API 差异

- 1.21.1 Fabric：旧 `mouseClicked(double,double,int)` / `keyPressed(int,int,int)` / `charTyped(char,int)`、`HudRenderCallback`、`ResourceLocation`、`UseAnim`、`GraphicsStatus`、`PoseStack`、`blit` 11 参、逐瓦片 `DynamicTexture` 地图、`LogoRenderer(true)`、`ChatScreen("")`。
- 1.20.4 Fabric：`MapId`→`int`、`AttributeModifier(UUID,...)`、`isSameItemSameTags`、`ServerData(String,String,boolean)`、`ConnectScreen.startConnecting` 去 null、`ServerPlayConnectionEvents.DISCONNECT`、`WorldOpenFlows.checkForBackupAndLoad`、去掉 `menuBackgroundBlurriness`。
- 1.20.1 Fabric：`mouseScrolled(double,double,double)`、`renderBackground(GuiGraphics)`、`blitSprite`→`blit`、`loadLevel(null,name)`、`ServerPlayer(server,level,profile)`、删除 `ChunkTrackingView`、`SpriteIconButton`→`Button`、反射设置控件高度。
- 1.21.11 NeoForge：`@Mod` 去 `dist`、`FMLEnvironment.dist`、`container.addConfig(new ModConfig(...))`、`displayClientMessage`、`GuiGraphics.drawString`、`BlockEvent.BreakEvent`、移除 26.3 的 `GuiGraphicsExtractor` / `CameraRenderState` / `NoHurtBobMixin`。

## 2026-12-13 源码核查修复

- 26.1 / 26.2 / 26.2.1 / 26.3 Fabric：把误放在 `assets/assets/` 的资源合并到正确资源根目录；合并语言 JSON 时保留两侧键值。
- 26.x NeoForge：清理 26.1 / 26.2 / 26.2.1 重复的 TOML 表；26.2.1 NeoForge 元数据改为匹配其实际使用的 26.2 运行时。
- NeoForge 构建脚本：为受 Windows PowerShell 默认编码影响的脚本补上 UTF-8 BOM，Javac 参数文件写成无 BOM UTF-8；26.2.1 改用参数文件避免 Windows 命令行长度超限。26.1 / 26.2 / 26.2.1 三个 NeoForge 工程均重新构建成功。
- Fabric：移除残留的 NeoForge 元数据文件；修正多版本西班牙语、意大利语、俄语 IME 翻译中损坏的占位符。
- 验证：4 个受影响的 Fabric 工程 `build` 成功；资源 JSON 全部可解析，IME 占位符一致，构建 jar 中资源路径正确。

## 2026-12-13 26.x NeoForge 功能接线

- 26.1、26.2、26.2.1 NeoForge 主入口同步接入 26.3 的模块注册、按键、聊天、HUD、屏幕及 tick 集成，并适配各目标版本的键盘输入、屏幕按键、背包掉落和 HUD/聊天 API。
- 26.1、26.2、26.2.1 NeoForge 分别重新构建成功；jar 中核对入口、尸体、眨眼、全局私信和下载器等类。
- 26.2.1 仍是 26.2 运行时兼容别名，不代表存在独立的 26.2.1 NeoForge 运行时。
- 尚未完成客户端实机验证；编译成功不等于游戏内功能已确认，也不代表所有端口已达到功能等价。
- 1.21.11 NeoForge：过滤不兼容的 FML 12.0.12 Java 25 字节码，只使用配套的 FML 2.0.17；修复 1.21.11 的 `@Mod`、dist 与配置注册 API，移植持久闹钟/倒计时、下载器及运行期语言工具。当前 96 个源文件，重建成功；仍缺大量 26.3 专属模块，尚未达到功能等价。
- 1.21.1 NeoForge：新增持久时钟/计时器和 HTTP(S) 下载命令；当前 95 个源文件，使用缓存 NeoForge 21.1.232 全量重建成功。两端口均未进行客户端实机测试。
- Fabric 1.20.1、1.20.4、1.21.1、1.21.11：串行重跑均成功；并行首次执行曾因 Loom 共享缓存锁发生映射读取错误，串行重试通过。
- Fabric 26.1、26.2、26.2.1、26.3 及上述四个旧版本：以 `clean build --rerun-tasks --no-build-cache` 强制从源码重建，8 个端口全部成功；不存在仅依赖旧 Gradle 编译缓存的假通过。
- Fabric 26.1、26.2、26.2.1、26.3、26.4：新增 Fabric 原生 `ItemStack.getMaxStackSize` mixin，解决原先 `ModifyDefaultComponentsEvent` 兼容桩为空导致的普通物品堆叠上限配置无效问题；保留耐久物品和原生不可堆叠物品的上限。上述 26.1、26.2、26.2.1、26.3 执行 clean build 成功，26.4 离线构建成功。客户端运行时效果仍待验证。
- Fabric 26.1、26.2、26.2.1、26.3、26.4：新增按目标版本 `KeyEvent` / 当前屏幕 API 适配的 `KeyboardHandler.keyPress` 桥，接通无界面时的游戏内按键映射和音乐快捷键；五个端口均已分别构建通过，运行时行为待实机验证。
- Fabric 26.x：尸体实体渲染注册统一切到 Fabric `EntityRendererRegistry`；玩家眨眼渲染层改用 Fabric `LivingEntityRenderLayerRegistrationCallback`，修复旧兼容桩取不到 AvatarRenderer 导致眨眼层始终不生效的问题。五个端口构建通过，客户端仍待实机确认。
- Fabric 26.x：在服务器玩家 tick 中比较装备快照，补上耐久耗尽后从背包自动更换同款装备，替代 Fabric 不提供的 NeoForge `LivingEquipmentChangeEvent`。五个端口 clean/offline build 成功；自动替换边界行为仍需实机验证。
