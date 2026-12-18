# 26.4 Fabric 状态

- 基线：整份 `26.3-fabric` 源码（179 个 java）平移到本端口，再按 26.4 客户端/渲染 API 改造，内容与 26.3 保持一致（含剪辑室、内置浏览器、尸体、AI 对话、闹钟/计时器、下载器、眨眼、纸娃娃等全部模块）。
- 入口：`com.xiaolizi.companion.fabric.XiaoliziCompanionFabric`；事件桥 `FabricEventBridge`（tick、界面渲染/按键/鼠标、HUD、连接、聊天、命令、服务端 tick、方块交互、重生/退出）。
- 构建方式（离线，不走 Gradle）：`.\build-offline.ps1`，javac 直编 + jar，产物 `build\xiaolizi-practical-mod-1.4.1-mc26.4-fabric.jar`，并自动复制到端口根与 `ports\mods`。
- 26.4 改造要点：
  - `DynamicTexture` 已被删除 → 新增 `XlTexture`（`TextureProvider` + `TextureHandle` 包装），动态贴图全部走 `TextureResources.from2DImage`。
  - `Screen.extractRenderState(GuiGraphicsExtractor)` / `extractBackground(...)` 改为单参签名，鼠标坐标改从 `g.mouseX()/mouseY()/partialTicks()` 取（涉及 31 个界面类）。
  - 指令树：`ClientPacketListener.getCommands()` 已删除 → 新增 `CommandTree`（反射 `commandSuggestions().dispatcher` / 服务端 `suggestionBox()`）。
  - 实体渲染器注册：26.4 原版 `EntityRenderers.register` 已移除 → 兼容层改用 fabric-api `EntityRendererRegistry`。
  - `SimpleSoundInstance.forUI` 只剩 `(Holder<SoundEvent>[, float, float])`，三处音效改三参；`Mth.clamp(float,float,float)` 删除、`AbstractWidget.visible` 转 protected、`RenderPipelines.GUI_TEXTURED` → `GuiPipeline.TEXTURED`、`getUncachedNoiseBiome`/`getBaseHeight` 改名，均已处理。
  - Fabric `ModifyDefaultComponentsEvent` 无实际派发；已加 `ItemStackMaxStackSizeMixin` 按配置返回普通可堆叠物品上限，不覆盖耐久物品与不可堆叠物品。该 mixin 已由 26.4 离线构建编译。
  - `KeyboardHandler.keyPress` mixin 将无界面时的输入转发给兼容事件总线；尸体渲染器走 `EntityRendererRegistry`，玩家眨眼层走 Fabric `LivingEntityRenderLayerRegistrationCallback`。
  - Fabric 端用服务端玩家 tick 装备快照适配耐久耗尽后的同款自动替换。
- 编译状态：最新离线构建成功，产物 4,667,028 B，含按键、堆叠和渲染层适配。
- 未验证（重要，不算能玩）：尚未进 26.4 客户端实机跑过。且本端口编译时用 `fabric-api 0.166.2+26.3` 的模块包当替身（`0.166.2+26.4` 与 loom 的 26.4 产物本地缺失、`maven.fabricmc.net` 不通），运行时对 26.4 版 fabric-api 的兼容性未证实。
- 未覆盖：`RenderGuiLayerEvent` 类经验条偏移的运行时校验、NeoForge 配置界面扩展点。
