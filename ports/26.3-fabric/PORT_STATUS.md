# 26.3 Fabric 端口状态（2026-12-13）

- 源码：`src/main/java/com` 共 142 个 java（= 26.3 NeoForge 全量模块，含剪辑室 Studio、CDP 浏览器、尸体、眨眼、回放、闹钟/计时器、AI 对话、下载器、私信）
- NeoForge 桩：`net/neoforged/**`（含 EntityRenderersEvent / LivingDeathEvent / LivingEquipmentChangeEvent / ModifyDefaultComponentsEvent，RegisterEvent 支持 ENTITY_TYPE）
- 事件接线：FabricEventBridge 已 post ClientTick / Screen* / ClientChat / ClientPlayerNetwork / RenderGui / RegisterClientCommands / ServerTick / UseBlock / BlockBreak / Respawn / Logout / **EntityRenderersEvent.RegisterRenderers** / **LivingDeathEvent** / RegisterKeyMappingsEvent / RegisterEvent(ITEM, MOB_EFFECT, ENTITY_TYPE, ATTACHMENT_TYPES)；玩家眨眼层另用 Fabric 原生层注册回调。
- 资源：`assets` 61 文件（含 21 个 lang json：zh_cn/zh_tw/zh_hk/en_us/ja_jp/ko_kr/ru_ru/es_es/fr_fr/it_it + ui_ 前缀），`data` 10 文件；已删掉误留的 `META-INF/neoforge.mods.toml`
- 产物：`xiaolizi-practical-mod-1.4.1-mc26.3-fabric.jar`（本轮重建 5,150,856 B，含键盘、堆叠与 Fabric 渲染层适配）
- 构建：`.\gradlew.bat build --offline` 0 错误
- 堆叠上限：Fabric 不触发 NeoForge 的 ModifyDefaultComponentsEvent；已添加 `ItemStack.getMaxStackSize` mixin，为普通可堆叠物品读取配置上限，保留耐久物品和原本不可堆叠物品的限制。装备自动替换以服务端玩家 tick 快照适配。
- 实体渲染：尸体渲染器经 Fabric `EntityRendererRegistry` 注册；玩家眨眼图层用 `LivingEntityRenderLayerRegistrationCallback` 挂接，替代先前取不到 renderer 的 NeoForge `AddLayers` 桩。
- 全局按键：新增 `KeyboardHandler.keyPress` mixin，将无界面时的键盘输入转为兼容事件，接通游戏内按键映射和音乐快捷键；有界面时仍由原屏幕输入桥处理，避免聊天界面抢键。
- 未验证：本机无 Fabric 26.3 客户端，**没有实机跑过**；尸体实体和眨眼图层的新注册路径、堆叠 mixin、键盘 mixin 均尚未客户端验证。
- Sodium 配置页集成（SodiumConfigIntegration）未包含：依赖里没有 sodium API
