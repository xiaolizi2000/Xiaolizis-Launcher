# 1.20.4 Fabric 端口状态

产物：`ports\dist\xiaolizi-practical-mod-1.4.1-mc1.20.4-fabric.jar`（约 3.35 MB）。
源码在 `1.20.4-fabric\src` 与共享池 `fabric-120x-shared\src`。

## 编译状态
`gradlew build --offline` 通过，无错误。

## 本版本适配方式
与 1.20.1 同路线（GuiGraphics 旧形态 + ResourceLocation + com.mojang.blaze3d.platform 常量）。
差异：`ItemStack.getMaxStackSize / isSameItemSameTags`，`containsPointInScissor` 由适配器自行记录裁剪区，
皮肤走 `getSkin().texture()` / `DefaultPlayerSkin.get(uuid).texture()`（1.20.1 是 `getSkinTextureLocation()` / `getDefaultSkin(uuid)`）。

## 2026-12-18 实机验证与模块补齐
- 实机启动通过（Fabric Loader 0.20.1 + fabric-api 0.97.3，Java 25 运行，主界面正常）。
- 已落地 26.x 独有模块：SuperExtreme（超高速）、CorpseEntity/CorpseSystem/CorpseRenderer（遗体）、
  BlinkStyle/BlinkLayer/BlinkEditorScreen（眨眼与眼睑编辑）、GearStackSystem + ItemStackStackMixin（装备堆叠，shared）、
  PlayerAnimationClient（渲染接线）。
- 工具箱补齐到 18 项：视频剪辑、录像回放、AI 对话、游戏下载、闹钟与计时器、超高速、眼睑编辑。
- 物品模型补 models/item/*.json（套原版药水瓶），客户端染色走 ColorProviderRegistry。
- 自检：环境变量 `XL_SELFTEST=1` 时标题屏反射构造全部界面，日志 `[xl-selftest] 结果 31 通过 / 0 失败`。

## 2026-12-18 标题屏模块坞（在线音乐入口）修复
- 1.20.x 主类从来没有调用 `ModuleDock.render` / `ModuleDock.click`，标题屏那排模块图标（含「在线音乐」）
  根本没画出来、点了也没反应 —— 这是「没有线上音乐」的直接原因。
- 现在 `ScreenEvent.Render.Post` 的 TitleScreen 分支里补上 `ModuleDock.render(new GuiGraphicsExtractor(...))`，
  `ScreenEvent.MouseButtonPressed.Pre` 里补上右键 `ModuleDock.click(...)`，与 26.3 的接线一致。
- `ModuleDock.drawPattern` 的图标颜色取的是主题纯 RGB（alpha=0），直接丢给 `fill` 整块透明；
  已补 `0xFF000000`。26.3 侧同一份代码存在同样问题，一并修了。
- 模块坞整体改到窗口右下角，避开左下角的版权行与「MOJANG STUDIOS」署名。
- 实机验证：`[xl-selftest] 结果 31 通过 / 0 失败`，并新增 `模块坞 在线音乐 hit=true 界面=OnlineMusicScreen`
  （按格子坐标真点一次，确认能打开在线音乐界面）。
- 左键、右键都能点图标（原先只认右键，左键点上去像没反应——「设置没了」就是这个原因）。
- 自检扩展为同时点「设置」：`模块坞 设置 hit=true 界面=CompanionSettingsScreen`。

## 仍未完成（勿宣称可用）
- 眨眼贴图与遗体躺姿只确认注册成功，没有画面级视觉确认。
- 音序器（SequencerScreen）尚未移植到 1.20.x。
- SuperExtreme 对第三方模组配置文件的改写未实测。
- 在线音乐仍是单源（网易云）旧实现：没有酷狗兜底、没有热榜、没有账号登录，界面也比 26.3 简洁。

## 2026-12-18 mixin 注入点修复（重要）
- FontMixin / GuiTextMixin / BlockEntityCullMixin / ParticleEngineMixin 原来写的是 intermediary 名却没加 `remap = false`，
  运行时被当成映射名二次查找，注入全部落空（中文宽度修正、方块实体距离剔除、粒子距离剔除一直没生效）。
- 现已统一为 intermediary 描述符 + `remap = false`，实机确认注入成功、无 Mixin apply 失败。
- NoHurtBobMixin 在 1.20.1/1.20.4 的 GameRenderer 里没有对应方法，已从 mixin 配置移除并删除源文件。
