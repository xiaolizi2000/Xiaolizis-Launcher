# 26.2.1 NeoForge compatibility alias

This port uses the Minecraft 26.2 runtime and NeoForge 26.2.0.95; there is no independent 26.2.1 runtime in this workspace.

The entry point is synchronized with the 26.3 NeoForge feature integration and adapted to the 26.2 API (`KEYSYM`, window-aware key checks, two-argument player drop, and `getKeyCode()` for screen key events). The source includes the 26.3-era modules and hooks for corpse entities, blink layers, studio, global messages, downloader, module dock, and browser.

Build with `.\build-nf.ps1` (defaults to Minecraft 26.2 and NeoForge 26.2.0.95). The jar compiles successfully and contains the integrated entry point and feature classes. Client launch and in-game behavior have not been verified.
