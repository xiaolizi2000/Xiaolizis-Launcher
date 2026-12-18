# 26.1 Fabric

源：与 `ports/26.3-fabric` 一致（132 个 `.java`，含 `fabric` 子包适配层），其中 13 个文件按 26.1 的 GLFW / 旧 API 做了降级，其余 119 个文件与 26.3 字节一致。

构建：`.\gradlew.bat build --offline`（loom 1.17.21、fabric_loader 0.20.1、fabric_api 0.145.1+26.1、minecraft 26.1、JDK 25），产物 `build/libs/xiaolizi-practical-mod-1.4.1.jar`。

## 本轮改动

- `build.gradle` 的 `jar` 块改为 `from(zipTree(...))`：jcodec / jlayer 平铺进 jar 根，不再放 `META-INF/jars`。Fabric 只把带 `fabric.mod.json` 的嵌套包挂进 classpath，旧写法实机会 `ClassNotFoundException: org.jcodec.common.io.SeekableByteChannel`。
- `fabric.mod.json`：删掉 `jars` 段（原因同上），description 由「Fabric 26.3 移植版」改为「Fabric 26.1 移植版」。

## 13 个降级文件（26.1 无对应 API）

`LevelRendererEntityCullMixin`、`NoHurtBlinkMixin`、`ChatArchive`、`CheatTools`（`setPermanentlyInvulnerable` → `abilities.invulnerable`）、`ImeFix`（SDL → 旧窗口 API）、`ImeGate`（`mc.gui.screen()` → `mc.screen`）、`InputFeedback`、`NavHud`、`PaperDoll`、`SalvageScreen`、`ThirstSystem`、`TitleBackground`（`getPixelBytes` → `NativeImage.setPixel`）、`XiaoliziCompanion`（`InputConstants.Type.KEYBOARD` → `KEYSYM`、`isKeyDown(int)` → `isKeyDown(Window,int)`、`mc.gui.hud` → `mc.gui`）。

## 与 NeoForge 26.3 的差异

- 26.x Fabric 源码已经包含剪辑室、浏览器、尸体、眨眼、回放、下载器、AI 对话、全局私信、时钟等模块；与 NeoForge 的主要差别在 Fabric 事件桥和少数无等价 API，不是上述模块整体缺失。
- Fabric 不派发 NeoForge 的默认物品组件修改事件；`ItemStackMaxStackSizeMixin` 已改为在 `ItemStack.getMaxStackSize` 读取 `stack.limit` 配置，对耐久物品和原生不可堆叠物品不做覆盖。
- `KeyboardHandler.keyPress` mixin 已把无屏幕时的按键输入转为兼容事件，补齐游戏内热键/音乐快捷键路径；屏幕输入仍由 Fabric 屏幕 API 处理。
- Fabric 实体渲染器使用 `EntityRendererRegistry` 注册；眨眼图层改用 `LivingEntityRenderLayerRegistrationCallback`，不再通过会返回 `null` 的 NeoForge 层注册兼容桩。
- NeoForge Sodium 配置界面 API 没有在 Fabric 端移植；装备自动替换由服务端玩家 tick 快照适配，没有使用 NeoForge 的 `LivingEquipmentChangeEvent`。

## 验证状态

clean build 通过，新增堆叠上限 mixin 已编译并进入 mixin 配置。`org/jcodec` / `javazoom` 已平铺，`META-INF/jars` 残留 0。**未实机启动**，mixin 注入行为待客户端验证。
