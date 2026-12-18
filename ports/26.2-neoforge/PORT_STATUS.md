# 26.2 NeoForge

源：同步 26.3 NeoForge 的模块与资源；主入口现已接入 26.3 的模块注册、按键、聊天、HUD、屏幕和 tick 事件。

构建：`.\build-nf.ps1`（默认 `-VanillaVersion 26.2`、`-NeoForgeVersion 26.2.0.95`），产物 `build\xiaolizi-practical-mod-1.4.1-mc26.2.jar`。

## 26.2 API 适配与剩余差异

- 已适配入口 API：`InputConstants.Type.KEYSYM`、带窗口参数的 `InputConstants.isKeyDown`、两参数 `ServerPlayer.drop`、`ScreenEvent.KeyPressed.Pre.getKeyCode()`。
- 功能模块源码已包含尸体实体、眨眼图层、剪辑室、全局私信、下载器、模块坞及浏览器；入口现已接入相应注册和事件。
- 26.2.1 目录以 26.2 运行时及同一适配源码构建，不代表独立运行时兼容。

## 已启用 mixin

`optimizecore.mixins.json`（含 AvatarCapeWaveMixin）、`xiaolizicompanion.mixins.json`（FontMixin / GuiTextMixin）。目标 `Font.width(String)`、`GuiGraphicsExtractor.text/centeredText/textWithBackdrop` 在 26.2 均已核对存在。

## 验证状态

编译通过（0 error），jar 中包含并核对入口及尸体、眨眼、全局私信、下载器类。**未在 26.2 NeoForge 客户端实机启动**，功能和 mixin 运行时行为待验证。
