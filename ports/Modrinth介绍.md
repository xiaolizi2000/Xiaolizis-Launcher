# Xiaolizi's Practical Mod

**Summary**

A client-side quality-of-life mod for Minecraft Java Edition: redesigned title screen, in-game music with lyrics, minimap, Chinese command input, corpses, chain mining and more.

## Overview

Xiaolizi's Practical Mod is a client-side enhancement mod for Minecraft Java Edition. It collects the small, repetitive tasks of everyday play — checking the map, managing music, reading back chat, downloading a file, setting up a scene for a clip — into one in-game toolkit, and adds a layer of interface polish on top of vanilla without changing how the game itself plays.

The mod runs entirely on the client. It does not register blocks, items or entities on the server and does not require a server-side counterpart, so it is safe to use on servers you do not control.

| | |
| --- | --- |
| Mod ID | `xiaolizicompanion` |
| Version | 1.4.1 |
| Environment | Client only |
| Loaders | Fabric, NeoForge |
| Minecraft | 1.20.1, 1.20.4, 1.21.1, 1.21.11, 26.1, 26.2, 26.3, 26.4 |
| License | MIT |
| Source | <https://github.com/xiaolizi2000/Xiaolizi-s-Practical-Mod> |

## Features

### Interface

- Reorganized title screen with a left-aligned layout and support for a custom image or MP4 background.
- Consistent frosted-glass panel styling with a theme shared across the whole mod.
- Input feedback: key presses, mouse click ripples and a brief marker when an entity is hit.
- Paper doll that mirrors the player's pose, skin and equipment, drawn only in-game and never on top of other GUIs.
- Periodic blinking and a cape that responds to movement.

### Music and lyrics

- Reads `xiaolizi/music` under the game directory by default, with MP3 plus matching LRC support and an optional subfolder scan.
- Lowers vanilla music volume while local music is playing, falls back to vanilla tracks when the library is empty, and can play online tracks when no local files exist.
- Desktop-style lyric overlay: current line enlarged, next line dimmed, long lines wrapped.
- Cover art from local images or embedded MP3 art with an online fallback; playback position is remembered across sessions.

### Minimap and navigation

- Corner minimap with an editing view (`M`): freehand strokes, waypoints, undo, zoom and PNG export.
- Terrain is sampled only from already-loaded client chunks — the mod never force-loads chunks to draw the map.
- Explored terrain is cached as 64×64 block tiles in `config/xiaolizi-map-cache`, with per-directory count and size limits.

### Chat and input

- Chat history with paging, saving and export, including timestamp, player and message.
- IME candidate panel rendered above the vanilla candidate bar.
- Chinese command input: type a Chinese command in chat and it is mapped to the corresponding vanilla command, with tab completion. Arguments are forwarded unchanged in vanilla format.

### Survival and RPG

- Chain mining: activates on a keypress and breaks matching blocks in a configurable area (3×3×3 by default).
- Thirst system: thirst drains at roughly 5/7 the rate of hunger, applies a debuff when low and is refilled by standing in water.
- Stack size extension: items and equipment can stack above 64.
- Corpses: a death leaves a corpse entity holding part of the inventory, with a time-limited loot interface.
- Objectives panel on the right side of the screen.

### Tools

- In-game multithreaded downloader with background progress, retries, automatic naming and SHA-256 verification.
- In-game editing room for imported video, image and audio assets, with optional external FFmpeg integration.
- `#`-triggered AI chat: ask questions, or let the model send game commands.

### Performance

- Distance-based culling for block entities and particles, plus a per-tick particle budget.
- Adaptive quality scaling based on frame rate, restored gradually once the frame rate stabilises.

## Default keybinds

| Key | Action |
| --- | --- |
| `F7` | Toolkit |
| `F8` | Multiplayer panel |
| `F9` | Xiaolizi info panel |
| `F10` | Mod settings |
| `M` | Minimap editor |
| `End` | Play / pause local music |
| `` ` `` | Toggle chain mining |
| `G` | Log the block you are looking at |
| `J` | Chat history |
| Numpad `1`–`9` | Play a library track |
| Numpad `0`, `←`, `↓` | Previous track |
| Numpad `.`, `→`, `↑` | Next track |

All keybinds can be changed under Options → Controls → Key Binds, in the "Xiaolizi's Companion" category.

## Installation

1. Install the matching Minecraft version and mod loader (Fabric or NeoForge).
2. Drop the jar for your version into the instance's `mods` folder.
3. Launch the game. Configuration is created at `config/xiaolizi-companion.properties` on first run.

Client-side installation only. Some features depend on singleplayer or server permissions; installing the mod does not grant any server-side rights.

## Compatibility

- The mod does not modify the vanilla jar or replace vanilla assets.
- Keybinds are grouped under a single category to avoid conflicts; if a GUI-heavy mod overlaps the interface, layout and keybinds can be adjusted in settings.

## Development builds

Source for every supported version lives in `ports/` in the repository. Ports are built from a single baseline (26.3 NeoForge) and share their common code through per-version-group source pools, so a fix lands in all versions that need it. If a build for your exact combination is missing, open an issue with the Minecraft version and loader.

## License

MIT. Issues and suggestions: <https://github.com/xiaolizi2000/Xiaolizi-s-Practical-Mod/issues>
