# 1.21.1 Fabric 端口状态

产物：xiaolizi-practical-mod-1.4.1-mc1.21.1-fabric.jar（3454097 B）
（同时复制到 ports\dist 与 ports\mods；源码保留在 src\main\java 与 src\main\resources，构建产物已删）

## 编译状态
- gradlew build --offline BUILD SUCCESSFUL，0 错误。
- 模块范围与 26.3 对齐：闹钟/计时器、AI 对话、下载器、私信、剪辑室（Studio）、浏览器（Chrome/Lite/CDP）、回放、地图、口渴、性能优化、中文指令、音乐等全部在内。

## 本版本适配方式
以 1.21.1 自身 API 为准：GuiGraphics 旧形态（drawString/renderItem + PoseStack），用 GuiGraphicsExtractor 适配器 + 输入事件 shim 承接 26.x 界面代码。

## 已知限制（照实记录，未实机验证）
- 无网络（maven.fabricmc.net 不通），没有 runClient 实机跑过；只能保证编译与打包正确。
- 26.x 专属架构模块未移植（CorpseEntity/CorpseSystem/GearStackSystem/BlinkEditorScreen/BlinkStyle/SuperExtreme），旧版没有实体存档 ValueInput/ValueOutput、数据组件、PlayerSkin 等对应 API。
- Sodium 设置嵌入未移植（旧版无对应 sodium API）。
- 眨眼图层依赖 EntityRenderersEvent.AddLayers，Fabric 侧返回 null，图层挂不上（有判空，不会崩）。

## 2026-12-13 已修复的可移植行为
- **原版音乐曲名**：补回 `VanillaMusic.title()` 对 1.21.1 `currentMusic` / `SoundInstance#getLocation()` 的反射适配，不再固定为空键；可用时从语言键解析曲名。
- **Ctrl/Shift 状态**：已通过屏幕 API 获取，继续作为组合键快捷键的兜底。

## 尚未移植的 26.3 专属模块（有具体 API 原因）
- 尸体实体、尸体渲染与存档：缺少 26.3 的实体数据读写/渲染栈类型，不能仅改类名移植。
- GearStack 装备替换：26.3 依赖 `LivingEquipmentChangeEvent` 的具体 Fabric 接线；1.21.1 没有等价公开事件，保留未启用。
- 眨眼、头像骨骼、玩家动画、极限渲染：依赖 26.3 的 `AvatarRenderState`、`SubmitNodeCollector`、新版级别提取器及实体分层事件；旧版 API 不匹配。
- Sodium 配置页：旧版运行时没有 Sodium 配置集成 API。