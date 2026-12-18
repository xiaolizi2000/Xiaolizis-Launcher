# Xiaolizi's NeoForge Bridge

给 Fabric 用的「NeoForge 运行库」：装上它，再把 **NeoForge 版** 的 `xiaolizi-practical-mod-1.4.1-mc26.3.jar` 交给它加载，就能在 Fabric 上跑同一个模组，不用再单独维护一份 Fabric 源码。

## 它做了什么

1. 提供 `net.neoforged.**` 的兼容类（事件总线、配置、注册表、附件、客户端事件……），名字与签名对齐真实 NeoForge 26.3。
2. `fabric.mod.json` 的 `jars` 字段把 NeoForge 版 jar 作为嵌套 jar 打包进来。
3. 入口 `com.xiaolizi.bridge.NeoForgeBridge` 用反射执行 NeoForge 版主类的构造器
   `XiaoliziCompanion(IEventBus, ModContainer)`，等效于 FML 启动模组。
4. `BridgeEvents` 把 Fabric 回调翻译成 NeoForge 事件；Fabric 没有等价钩子或需要包住原版代码的，用 mixin 补：
   - 装备槽变化 → `Mixin LivingEntity#setItemSlot`
   - 玩家附件容器 → `Mixin Player`
   - 改默认堆叠上限 → `Mixin Item#getDefaultMaxStackSize`
   - 键盘 / 鼠标原始输入 → `Mixin KeyboardHandler#keyPress`、`Mixin MouseHandler#onButton`
   - 攻击 / 使用物品 → `Mixin Minecraft#startAttack|startUseItem`
   - HUD 经验等级图层 → `Mixin Hud#extractHotbarAndDecorations`（包住 `ContextualBar#extractExperienceLevel`）
   - 玩家渲染器图层 → `Mixin EntityRenderers#createAvatarRenderers`，把真实 `AvatarRenderer` 交给 `AddLayers`

## 构建

```powershell
cd ports\neoforge-bridge
.\build.ps1              # 跑 gradle 构建，再把 NeoForge 版 jar 塞进去
.\build.ps1 -SkipGradle  # 只重新打包
```

产物：`build\dist\xiaolizi-neoforge-bridge-1.0-mc26.3.jar`（约 6.5 MB，内嵌 `xiaolizi-practical-mod-1.4.1-mc26.3.jar`）

## 已验证到哪一步

- `gradlew --offline build` 通过。
- **源码级全量验签**：拿 `26.3-neoforge` 的 137 个源文件、只依赖 bridge 的类去编译，0 错误。
- **字节码级验签**：扫内嵌 jar 的 1193 个 class，引用的 `net.neoforged.*` 符号缺失 0，引用的 `net.minecraft.*` 符号缺失 0。
  后者同时说明：本机 Fabric 26.3 用的是 mojmap 名字，NeoForge 版 jar 不需要再重映射。

## 还没做的 / 已知缺口

- 没有实机跑过：本机 `.minecraft\versions` 里没有 Fabric 26.3 配置文件，`maven.fabricmc.net` 也不通，装不了客户端。
- 输入事件口径：`InputEvent.Key` 只在「没有界面」时发（与 NeoForge 一致，界面里的按键走 `ScreenEvent`）；`MouseButton` 的 `Post`、`MouseScrollingEvent`、`InteractionKeyMappingTriggered` 的原始 `KeyMapping` 参数还没转发。
- `RenderGuiLayerEvent` 只转发 `minecraft:experience_level` 这一层（模组只对它反应）；其它图层原版没有按名字分发的入口。
- `EntityRenderersEvent.AddLayers` 现在能拿到真实渲染器，但注入点在 `createAvatarRenderers`，原版为「玩家」和「假人」各建一份，两边都会收到事件。
- 只对成员级调用做了类型存在性校验；个别未被调用的接口方法（如 `IConfigSpec#acceptConfig`）只是占位实现。
- 一个 MC 大版本一份 bridge：26.4、1.21.x 需要各自对齐 NeoForge 的 API 面。
