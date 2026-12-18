# 26.2.1 Fabric compatibility build status

- Runtime target: Minecraft 26.2, Fabric Loader 0.20.1, Fabric API 0.161.1+26.2, Java 25.
- This directory is a 26.2 alias; there is no separate 26.2.1 runtime configured.
- Source: 181 Java files.
- Build: `.\gradlew.bat build` succeeds.
- Resources: assets use the `assets/<namespace>/...` layout; no NeoForge metadata is included.
- Feature behavior: `ItemStackMaxStackSizeMixin` applies the configured stack limit to ordinary stackable items without changing damageable or native unstackable items. Broken-equipment replacement uses a server-player tick snapshot instead of NeoForge's `LivingEquipmentChangeEvent`.
- `KeyboardInputMixin` forwards no-screen keyboard events through the compatibility event bus so in-world hotkeys and music shortcuts are connected.
- Fabric entity renderers now register through `EntityRendererRegistry`; blink layers use `LivingEntityRenderLayerRegistrationCallback` rather than the non-functional NeoForge layer-event stub.
- Runtime: built successfully, but not tested in a Minecraft client.
