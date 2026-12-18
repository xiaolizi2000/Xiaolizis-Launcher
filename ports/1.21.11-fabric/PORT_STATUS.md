# 1.21.11 Fabric 绔彛鐘舵€?
浜х墿锛歺iaolizi-practical-mod-1.4.1-mc1.21.11-fabric.jar锛?454287 B锛?锛堝悓鏃跺鍒跺埌 ports\dist 涓?ports\mods锛涙簮鐮佷繚鐣欏湪 src\main\java 涓?src\main\resources锛屾瀯寤轰骇鐗╁凡鍒狅級

## 缂栬瘧鐘舵€?- gradlew build --offline BUILD SUCCESSFUL锛? 閿欒銆?
## 瀹炴満楠岃瘉锛?026-12-13锛屾湰鏈虹湡瀹炲鎴风 1.21.11 + Fabric Loader 0.20.1 + Fabric API 0.141.7锛?- 棣栨瀹炴満鍚姩鍗冲穿婧冿紝鎶撳埌 3 涓湡闂骞跺凡淇細
  1. `DrinkableWaterBottle` / `HydrationPotionItem` 鏋勯€?`Item.Properties()` 娌¤皟 `setId(ResourceKey)`锛?.21.11 鐨?Item 鏋勯€犲嚱鏁颁細 `Objects.requireNonNull("Item id not set")` 鐩存帴鎶涘紓甯?鈫?宸茶ˉ `setId(itemKey)`銆?  2. `KeyboardInputMixin` / `MouseInputMixin` 鐢?1.21.1 鐨?`(long,int,int,int,int)` 绛惧悕娉ㄥ叆 `method_1466` / `method_1601`锛岃€?1.21.11 杩欎袱涓柟娉曞凡鏀规垚 `(long, KeyEvent, int)` / `(long, MouseButtonInfo, int)`锛孧ixin 鎻忚堪绗︿笉鍖归厤瀵艰嚧鍚姩宕╂簝 鈫?鏀规敞鍏?GLFW 鍥炶皟 lambda `method_22676(long,int,int,int,int)` / `method_22684(long,int,int,int,long?)`锛屼粛杞彂 InputEvent锛屾寜閿?鐐瑰嚮鍙嶉淇濈暀銆?  3. `NoHurtFlashMixin` 鐨?`getOverlayCoords` 鍦?1.21.11 宸叉妸绗竴涓弬鏁版崲鎴?`LivingEntityRenderState` 鈫?鍚屾鏀圭鍚嶏紙`method_23622`锛夈€?- 淇畬鍚庣浜屾瀹炴満鍚姩锛氳繘鍏ユ爣棰樼晫闈㈡甯革紝鐜荤拑闈㈡澘銆佷晶鏍忓浘鏍囥€佺豢鑹蹭富鑹层€乻plash 璺熼殢鏍囬銆丮ods/璁剧疆鎸夐挳鍧囧湪锛屾湭宕╂簝锛堟埅鍥捐瀵硅瘽锛夈€?- 璇存槑锛?.21.11 鐨?mixin 鍚嶇О鏄犲皠琛ㄦ槸銆宭ayered銆嶅舰鎬侊紝`@Inject` 鐢ㄥ彲璇诲悕锛堝 `keyPress`锛変細鍦ㄧ紪璇戞湡鎶?鈥淯nable to locate obfuscation mapping鈥濓紝鎵€浠ユ湰绔彛涓€寰嬬敤 `remap = false` + intermediary 鍚嶏紙`method_xxx`锛夈€?
## 宸茬煡闄愬埗锛堢収瀹炶褰曪級
- 鏍囬鐣岄潰绗笁鏂规寜閽紙濡?ModMenu 鐨?Accessibility 鍏ュ彛锛夋枃瀛椾細鍜岀幓鐠冮潰鏉块噷鐨勪唬鐞嗘寜閽噸鍙狅紝灞炰簬甯冨眬鏈鐩栫殑鏂版寜閽紝鏈鐞嗐€?- 26.x 涓撳睘鏋舵瀯妯″潡鏈Щ妞嶏紙CorpseEntity/CorpseSystem/GearStackSystem/BlinkEditorScreen/BlinkStyle/SuperExtreme 鍙?4 涓?26.3 娓叉煋鏈?mixin锛欰vatarCapeWave/LevelRendererEntityCull/NoHurtBlink/NoHurtBob锛屽彟鏈?PlayerAnimationClient銆丼odiumConfigIntegration銆丗ontMixin銆丟uiTextMixin 鍏?16 涓枃浠讹級鈥斺€旇繖浜涗緷璧?26.3 鐨?AvatarRenderer/AvatarRenderState/SubmitNodeCollector/LevelExtractor/GraphicsPreset 绛夊彧鍦ㄦ柊鐗堝瓨鍦ㄧ殑 API锛岄渶瑕侀噸鍐欒€屼笉鏄敼鍚嶃€?- 鐪ㄧ溂鍥惧眰渚濊禆 EntityRenderersEvent.AddLayers锛孎abric 渚ц繑鍥?null锛屽浘灞傛寕涓嶄笂锛堟湁鍒ょ┖锛屼笉浼氬穿锛夈€?## 1.21.11 涓撻」濡ュ崗
- Clicks.ctrlHeld()/shiftHeld() 鏆傝繑鍥?false锛堣鐗堟湰娌℃湁 Screen.hasControlDown/isShiftDown锛孖nputConstants.isKeyDown 褰㈡€佷篃鍙樹簡锛夛紝Ctrl/Shift 缁勫悎鐐瑰嚮鍦ㄨ繖涓€鐗堥€€鍖栵紱shift 鍒ゆ柇鍙敤浜嬩欢閲岀殑 modifiers锛坰hiftHeldEv锛夈€?- VanillaMusic 鐨勩€屾鍦ㄦ挱鏀剧殑鍘熺増鏇插悕銆嶅彇涓嶅埌 SoundInstance#getLocation锛宬ey 缃┖锛岃繖涓€鐗堜笉鍥炴樉鍘熺増鏇插悕銆?- 鍏ㄥ睆 blit 缁熶竴鏀硅蛋 GuiGraphicsExtractor 閫傞厤鍣紝1.21.11 鍘熺敓 blit 閲嶈浇鐨?UV 绫诲瀷涓庢棫鐗堜笉鍚屻€?
## 2026-12-13 已修复的可移植行为
- 修正了真实 GLFW 修饰键状态，Ctrl/Shift 快捷键不再固定为 false。
- 修正了原版音乐当前曲目读取，使用 1.21.11 确实存在的公开 `MusicManager#getCurrentMusicTranslationKey()` API。

## 尚未移植的 26.3 专属模块（有具体 API 原因）
- 尸体实体、尸体渲染与存档：缺少 26.3 的实体数据读写/渲染栈类型，不能仅改类名移植。
- GearStack 装备替换：26.3 依赖 `LivingEquipmentChangeEvent` 的具体 Fabric 接线；1.21.11 没有等价公开事件，保留未启用。
- 眨眼、头像骨骼、玩家动画、极限渲染：依赖 26.3 的 `AvatarRenderState`、`SubmitNodeCollector`、新版级别提取器及实体分层事件；旧版 API 不匹配。
- Sodium 配置页：旧版运行时没有 Sodium 配置集成 API。