# 1.20.1 Fabric 端口状态

产物：`ports\dist\xiaolizi-practical-mod-1.4.1-mc1.20.1-fabric.jar`（约 3.35 MB）。
源码在 `1.20.1-fabric\src` 与共享池 `fabric-120x-shared\src`。

## 编译状态
`gradlew build --offline` 通过，无错误。

## 本版本适配方式
与 1.20.4 同路线。额外差异：`mouseScrolled` 是 3 参数（带 delta）、没有 `blitSprite`（适配器退回整图 `blit`）、
I18n 走 `LiteralContents`、`ResourceLocation` 只能用 `new`、`PlayerRenderer` 在 `entity.player` 包下、
`AbstractClientPlayer` 用 `getSkinTextureLocation()`。

## 2026-12-18 实机验证与模块补齐
- 实机启动通过（Fabric Loader 0.20.1 + fabric-api 0.92.13，Java 25 运行，主界面正常，无 mixin 注入失败）。
- 已落地 26.x 独有模块：SuperExtreme（超高速）、CorpseEntity / CorpseSystem / CorpseRenderer（遗体）、
  BlinkStyle / BlinkLayer / BlinkEditorScreen（眨眼与眼睑编辑）、GearStackSystem 与 ItemStackStackMixin（shared，装备堆叠与堆叠上限）、
  PlayerAnimationClient（渲染接线：眨眼层、遗体渲染器、物品染色）。
- 工具箱补齐到 18 项：新增视频剪辑、录像回放、AI 对话、游戏下载、闹钟与计时器、超高速、眼睑编辑。
- 物品模型补 `models\item\*.json`（套原版药水瓶两层），客户端染色走 Fabric `ColorProviderRegistry`。
- 设置页新增「超高速」开关（索引 35）。
- 自检：环境变量 `XL_SELFTEST=1` 时标题屏反射构造全部界面，日志 `[xl-selftest] 结果 31 通过 / 0 失败`。

## 仍未完成（勿宣称可用）
- 眨眼贴图与遗体躺姿只确认注册成功，没有画面级视觉确认。
- 音序器（SequencerScreen）尚未移植到 1.20.x。
- SuperExtreme 对第三方模组配置文件的改写未实测。
- `BlockEntityCullMixin`（`method_3555`）与 `NoHurtBobMixin`（`method_3198`）在 1.20.1 找不到注入点，仅告警，优化不生效。

## 2026-12-18 mixin 注入点修复（重要）
- FontMixin / GuiTextMixin / BlockEntityCullMixin / ParticleEngineMixin 原来写的是 intermediary 名却没加 `remap = false`，
  运行时被当成映射名二次查找，注入全部落空（中文宽度修正、方块实体距离剔除、粒子距离剔除一直没生效）。
- 现已统一为 intermediary 描述符 + `remap = false`，实机确认注入成功、无 Mixin apply 失败。
- NoHurtBobMixin 在 1.20.1/1.20.4 的 GameRenderer 里没有对应方法，已从 mixin 配置移除并删除源文件（受伤镜头取消在这两个版本没有等价注入点）。
- 复测结果：两端口均 31 个界面构造通过、0 失败，无 Mixin apply 失败、无模型缺失。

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
