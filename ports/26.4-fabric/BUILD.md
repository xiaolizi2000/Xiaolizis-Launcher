# Minecraft 26.4 Fabric offline compile

Run `.\build-offline.ps1 -NoCopy` from this directory. The script compiles
against the locally cached Fabric API 0.166.2+26.3 as a stand-in because the
26.4 dependency is unavailable locally. This validates compilation only; it
does not prove runtime compatibility with Fabric API 26.4.

Artifact:

- `build\xiaolizi-practical-mod-1.4.1-mc26.4-fabric.jar`
