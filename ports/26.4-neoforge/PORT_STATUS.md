# 26.4 NeoForge 状态

- 基线：`26.3-neoforge` 全量源码（138 个 java），按 26.4 客户端/渲染 API 逐处改造，功能与 26.3 保持一致。
- 入口：`com.xiaolizi.companion.XiaoliziCompanion`（mod 总线）+ `xiaolizicompanion.mixins.json` / `optimizecore.mixins.json`。
- 构建方式（离线，不走 Gradle）：`.\build-offline.ps1`，javac 直编 + jar，产物 `build\xiaolizi-practical-mod-1.4.1-mc26.4.jar`，并自动复制到端口根与 `ports\mods`。
- 26.4 改造要点：
  - `DynamicTexture` 删除 → `XlTexture`（`TextureProvider`/`TextureHandle`），6 处动态贴图（浏览器帧、音乐封面、剪辑室预览与缩略图、标题背景、种子预览、大地图缓存）全部改写。
  - `Screen.extractRenderState(GuiGraphicsExtractor)` 单参签名、鼠标坐标取自 `g`；`RenderGuiEvent`→`RenderHudEvent`、`RenderGuiLayerEvent`→`RenderHudLayerEvent`、`VanillaGuiLayers`→`VanillaHudLayers`。
  - 实体渲染器：`EntityRenderersEvent.RegisterRenderers` 被删 → `DependentDeferredRegister.createEntityRenderers(MODID)` 注册尸体渲染器。
  - 指令树：`getCommands()` 删除 → `CommandTree` 反射取 dispatcher；指令自检改为遍历根节点。
  - `SimpleSoundInstance.forUI(Holder<SoundEvent>[,float,float])`、`Mth.clamp(=null)`、`isHoveredOrFocused`、`RenderPipelines.GUI_TEXTURED`、`getUncachedBiome`、`getFirstFreeHeight` 等漂移全部处理。
- 音序器：`Sequencer` / `SequencerScreen` 已随 26.3 同步进来，工具箱第 17 项入口。本端口的两处差异已处理：`extractRenderState` 用单参 `GuiGraphicsExtractor`、鼠标坐标取 `g.mouseX()/g.mouseY()`；`SimpleSoundInstance.forUI` 只剩 1 参和 3 参重载，改调 `forUI(sound, pitch, 1.0f)`。
- 编译器来源：NeoForge 26.4.0.19-beta universal 由 `bmclapi2.bangbang93.com/maven/...` 取回，已存 `ports\_nf_cache\neoforge-26.4.0.19-beta-universal.jar`，`build-offline.ps1` 找不到 `%TEMP%` 那份时会自动用它。
- 编译状态：最新离线构建 javac 0 错误，产物 4,618,468 字节。客户端实机运行时验证仍未完成。
- 未验证（重要，不算能玩）：尚未进 26.4 客户端实机跑过；`XlTexture` 依赖 `TextureManager.getTexture(id)` 懒创建、`CommandTree` 依赖反射字段，二者均为运行时假设。
