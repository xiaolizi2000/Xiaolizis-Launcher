# Xiaolizi's Practical Mod 1.4.1 — 重新构建说明

工程里**不保留任何构建产物**（`build/`、`.gradle/`、`dist/*.jar`、`build.log` 已全部清空到回收站）。留下的是源码、依赖 jar、构建脚本和 Gradle Wrapper，拿到这份文件的人可以自行再构建一次。

## 前置条件

- **JDK**：只装需要的即可，但一次全构建要三个
  - 1.20.x → JDK 17
  - 1.21.x → JDK 21
  - 26.x → JDK 25
- **Gradle**：不需要单独安装。自动构建列表中的工程带有 `gradlew.bat` / `gradlew` / `gradle/wrapper`，版本固定 9.6.1，分发包地址指向华为云镜像 `https://repo.huaweicloud.com/gradle/gradle-9.6.1-bin.zip`（官方 `services.gradle.org` 在国内基本连不上，已换成镜像）。
- **联网**：Fabric 侧首次构建要拉 Minecraft、Fabric API、Loom 插件，已配好 bmclapi2 / hanbings 镜像；NeoForge 侧走离线路数，不联网。
- **不要删这些目录**：各工程的 `libs/`（jlayer、jcodec 三个 jar 是硬依赖）、`ports/_nf_cache/`（NeoForge universal jar，离线编译必需）。

## 一键全构建

```powershell
pwsh -File rebuild-all.ps1                       # 全部 13 个
pwsh -File rebuild-all.ps1 -Only 26.3-fabric,1.21.11-neoforge
pwsh -File rebuild-all.ps1 -McHome "D:\.minecraft"
```

产物统一落到 `ports\dist\`，命名 `Companion-1.4.1-mc<版本>-<加载器>.jar`。

## 各工程单独构建

### Fabric（8 个，自动构建列表）

在各工程目录里：

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-21.0.11'   # 按上表换 17 / 21 / 25
.\gradlew.bat build
```

产物：`build\libs\xiaolizi-practical-mod-1.4.1.jar`，另外会附一个 `xiaolizi-practical-mod-1.4.1-sources.jar`。

| 工程 | MC | Fabric API | JDK |
|---|---|---|---|
| 1.20.1-fabric | 1.20.1 | 0.92.2+1.20.1 | 17 |
| 1.20.4-fabric | 1.20.4 | 0.97.3+1.20.4 | 17 |
| 1.21.1-fabric | 1.21.1 | 0.116.19+1.21.1 | 21 |
| 1.21.11-fabric | 1.21.11 | 0.141.7+1.21.11 | 21 |
| 26.1-fabric | 26.1 | 0.145.1+26.1 | 25 |
| 26.2-fabric / 26.2.1-fabric | 26.2 | 0.161.1+26.2 | 25 |
| 26.3-fabric | 26.3 | 0.166.2+26.3 | 25 |

版本号都写在各自 `gradle.properties` 里（`minecraft_version` / `fabric_api_version` / `loom_version`），改版本只改这处。1.20.1 用的是 **Loom 1.11.1**（1.17.21 在 1.20.1 上配置阶段会 NPE），其余是 1.17.21。

`26.4-fabric` 不在这 13 个自动构建目标中；其 `build-offline.ps1` 用 26.3 Fabric API 作编译期替身，只能验证编译，不能证明 26.4 运行时兼容。

### NeoForge 26.x（4 个，离线 javac 编译）

不需要 Gradle，直接用本机已装好的 Minecraft + `_nf_cache` 里的 universal jar 当 classpath：

```powershell
pwsh -File build-nf.ps1 -VanillaVersion 26.2 -NeoForgeVersion 26.2.0.95 -OutName xiaolizi-practical-mod-1.4.1-mc26.2.jar
```

| 工程 | 命令要点 | universal jar |
|---|---|---|
| 26.1-neoforge | `-VanillaVersion 26.1 -NeoForgeVersion 26.1.2.130` | `_nf_cache\neoforge-26.1.2.130-universal.jar` |
| 26.2-neoforge | `-VanillaVersion 26.2 -NeoForgeVersion 26.2.0.95` | `_nf_cache\neoforge-26.2.0.95-universal.jar` |
| 26.2.1-neoforge | `-VanillaVersion 26.2 -NeoForgeVersion 26.2.0.95 -OutName ...mc26.2.1.jar` | 同上（本机没有 26.2.1 客户端版本，沿用 26.2） |
| 26.3-neoforge | `pwsh -File build.ps1 -Version 26.3-NeoForge_26.3.0.103` | 直接读已装整合包，产物进工程根 `mods\` |

脚本里的 `-McHome` 默认 `%APPDATA%\.minecraft`，装到别处就显式传。JDK 走 `JAVA_HOME`，缺省回退 `C:\Program Files\Java\jdk-25.0.5.0.2`。

### NeoForge 1.21.11（1 个）

NeoForge 21.11.48 的 universal 里不含重命名后的游戏类，必须额外给一个 **1.21.11 命名映射 jar**（Loom 生成的那种）：

```powershell
pwsh -File build-nf-1.21.11.ps1 -MinecraftJar "<loom 缓存里的 minecraft-merged 1.21.11 jar>"
```

拿这个 jar 的最省事办法：先构建一次 `1.21.11-fabric`（`.\gradlew.bat build`），Loom 会把命名映射 jar 落到
`%USERPROFILE%\.gradle\caches\fabric-loom\minecraftMaven\net\minecraft\minecraft-merged\1.21.11-*`，把里面唯一的 `.jar` 传给 `-MinecraftJar` 即可。

## 已知限制

- **NeoForge 1.20.1 / 1.20.4 没有端口工程**：本机只有 NeoForge 20.4.253 的 universal/client，缺 FML 1.x loader（`maven.neoforged.net`、hanbings、huaweicloud、bmclapi2 上的 1.0.28–1.0.31 全部 404 或超时），`@Mod` / `ModContainer` / `IEventBus` 解析不了，不做假 jar。
- 26.x NeoForge 工程的 `neoforge.mods.toml` 按目标版本设置依赖范围；`26.2.1-neoforge` 是 26.2 运行时别名，依赖范围为 `[26.2.0,26.3.0)`。26.1 / 26.2 / 26.2.1 的重复 TOML 表已清理。`license = "All Rights Reserved"` 保持原样，不应仅为移植而擅自改许可证。
- Fabric 工程不应携带 `META-INF/neoforge.mods.toml`；已从仍残留该文件的 Fabric 端口移除。
- 1.20.1-fabric、1.20.4-fabric 是拿 1.21.1 工程改版本重建的，旧源码快照留在各自 `src_原始快照\`，仅为对照，不参与编译。
- `gradle wrapper` 任务会去校验 distributionUrl，官方地址不通时会直接 `BUILD FAILED`，别改回 `services.gradle.org`。
