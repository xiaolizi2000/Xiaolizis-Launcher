# 26.1 NeoForge

源：同步 26.3 NeoForge 的模块与资源；主入口现已接入 26.3 的模块注册、按键、聊天、HUD、屏幕和 tick 事件。

构建：`.\build-nf.ps1`（默认 `-VanillaVersion 26.1`、`-NeoForgeVersion 26.1.2.130`），产物 `build\xiaolizi-practical-mod-1.4.1-mc26.1.jar`。

## 26.1 API 适配与剩余差异

- 已适配入口 API：`InputConstants.Type.KEYSYM`、带窗口参数的 `InputConstants.isKeyDown`、两参数 `ServerPlayer.drop`、`ScreenEvent.KeyPressed.Pre.getKeyCode()`、`mc.options.hideGui`、`mc.screen` 和 `mc.gui.getChat().addClientSystemMessage()`。
- 26.1 设置按钮保留可点击入口；未使用 26.3 才有的按钮 tooltip builder API。
- 功能模块源码已包含尸体实体、眨眼图层、剪辑室、全局私信、下载器、模块坞及浏览器；入口现已接入相应注册和事件。

## 已启用 mixin

`optimizecore.mixins.json`（含 AvatarCapeWaveMixin）、`xiaolizicompanion.mixins.json`（FontMixin / GuiTextMixin，目标 `Font.width(String)` 与 `GuiGraphicsExtractor.text/centeredText/textWithBackdrop` 在 26.1 均存在）。

## 验证状态

编译通过（0 error），jar 中包含并核对入口及尸体、眨眼、全局私信、下载器类。**未在 26.1 客户端实机启动**，功能和 mixin 运行时行为待验证。
