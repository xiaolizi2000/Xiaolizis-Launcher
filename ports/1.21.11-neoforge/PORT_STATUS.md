# 1.21.11 NeoForge 端口状态

## 结论

能构建、能出 jar，0 编译错误。当前 96 个 Java 源文件；已在 1.21.11 API 内移植闹钟/计时器、下载器与运行期语言工具，26.3 专属的复杂渲染模块仍未移植。

## 本轮修掉的真实缺陷（之前 2000 error 的真正来源）

1. `javac @argfile` 把反斜杠当转义符：classpath 里 `C:\Users\...` 被吃成 `C:Users\...`，于是所有 `package ... does not exist`。修复：classpath 与 `-d` 全转正斜杠。修完 2000 → 464。
2. 曾把所有 FML 版本递归加入 classpath，导致 Java 25（major 69）的 `loader-12.0.12` 与 Java 21（major 65）目标冲突。修复：fancymodloader 仅选 NeoForge 21.11 配套的 2.0.17，其它 NeoForge support libraries 仍按目录收集。
3. 缺 deobf Minecraft jar。改用 loom 缓存里的 mojmap 合并包（`-MinecraftJar` 传入）：
   `%USERPROFILE%\.gradle\caches\fabric-loom\minecraftMaven\net\minecraft\minecraft-merged\1.21.11-loom.mappings.1_21_11.layered+hash.2198-v2\minecraft-merged-1.21.11-loom.mappings.1_21_11.layered+hash.2198-v2.jar`
   `minecraft-client-patched` 只有 26.3.0.103，`neoform` 只有 1.20.4 / 1.21.1，maven 不通，这是本机唯一可用的 1.21.11 mojmap 包。
4. 历史 jar 是 Java 25 字节码（major 69），1.21.11 运行时是 Java 21（major 65），实机会 `UnsupportedClassVersionError`。脚本已加 `--release 21`，产物现在是 major 65。
5. `pack.mcmeta` 的 `pack_format` 原为 15（1.20 时代），1.21.11 资源格式是 75，不改会整包资源被跳过（语言、纹理全不生效）。
6. `ChainMiner` 用 26.3 的 `BreakBlockEvent`，1.21.11 改 `BlockEvent.BreakEvent`；`ScreenEvent.KeyPressed.Pre.getKey()` → `getKeyCode()`；`InputEvent.Key` 取键码用 `getKeyEvent().key()`。
7. 删掉 `compat/SodiumConfigIntegration.java`（依赖 26.3 才有的 sodium 配置 API）。
8. 修正 1.21.11 NeoForge API：`@Mod` 不带 `dist` 参数，使用 `FMLEnvironment.dist`，以 `ModContainer.addConfig(new ModConfig(...))` 注册客户端配置；该版本不接受旧式 config-screen extension point 注册。

## 源码来源

`ports\1.21.11-fabric\src\main\java\com` 包（91 个 java，去掉 `fabric` 子包），即 1.21.11 的 NeoForge 源码；fabric 工程里另外 38 个 `net/neoforged/**` 是给 loom 用的桩，NeoForge 端不需要。

## 产物

`xiaolizi-practical-mod-1.4.1-mc1.21.11.jar` — 2,603,532 B，1253 条目，1114 class，含 jcodec/javazoom 平铺、`optimizecore.mixins.json`、zh_cn/en_us 语言、`META-INF/neoforge.mods.toml`（minecraft `[1.21.11,)`、neoforge `[21.11.0,)`）。

## 本轮移植的 26.3 候选模块（可编译、已接线）
- `I18n`：复用原版语言表，提供运行期界面文本翻译。
- `ClockTools`：闹钟/倒计时持久化、真实时间 tick、到点提示；通过 `/xl clock alarm|timer|reset` 接入。右下角 ClockToast 因依赖 26.3 的 `GuiGraphicsExtractor` 与主题辅助 API，已明确不移植，未保留部分代码。
- `Downloader`：HTTP Range 分段下载、失败重试、SHA-256 校验、后台任务与完成通知；通过 `/xl download <url>` 接入。

## 未同步的 26.3 模块（其余模块）

- 需 26.3 新渲染/提取架构（在 1.21.11 要重写）：`BlinkLayer` `BlinkStyle` `BlinkEditorScreen` `NoHurtBlinkMixin` `PlayerAnimationClient` `CorpseEntity` `CorpseRenderer` `CorpseSystem` `LevelRendererEntityCullMixin` `NoHurtBobMixin` `AvatarCapeWaveMixin` `StudioRenderer`
- 可移植、尚未做：`FontMixin` `GuiTextMixin` `SdlKeys` `ClockScreen` `TitleClock` `DownloaderScreen` `GlobalDm` `GlobalDmScreen` `GearStackSystem` `ModuleDock` `GuidePage` `BackButton` `MusicLyrics` `QolExtras` `SuperExtreme` `ReplayRecorder` `ReplayScreen` `ReplayPathScreen` `StudioAudio` `StudioExporter` `StudioFfmpeg` `StudioMedia` `StudioPlayback` `StudioProject` `StudioScreen` `AiChat` `AiSettingsScreen` `CdpBrowser` `ChromeBrowserScreen` `LiteBrowserScreen`
- 不可移植：`SodiumConfigIntegration`（1.21.11 无该 sodium 配置 API）

## 未实机

本机没有 NeoForge 21.11.48 的可运行客户端配置（`minecraft-client-patched` 缺 21.11.48，`maven.neoforged.net` 不通），只做了静态核验：class 版本、toml 版本区间、mixin 配置与类、资源格式、jcodec/jlayer 打包。

## 重建

```powershell
cd ports\1.21.11-neoforge
.\build-nf-1.21.11.ps1 -MinecraftJar "<loom 缓存里的 1.21.11 mojmap jar>"
```
