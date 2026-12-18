# Xiaolizi's Launcher

Xiaolizi's Launcher是一个使用 Java Swing 编写的轻量级 Minecraft 启动器，支持离线启动、原版版本下载、Mod 加载器安装以及资源下载。

界面和日志均支持中文；启动器会读取并管理本地 `.minecraft` 目录中的游戏版本。


## 功能

- 扫描并启动本地 Minecraft 版本
- 离线模式启动，并为玩家名生成离线 UUID
- 使用 authlib-injector 登录 Yggdrasil 认证服务器，并显示已登录玩家的皮肤头像
- 下载原版 Minecraft 的核心文件、依赖库和资源文件
- 安装 Fabric、Forge 和 NeoForge
- 搜索并下载 Mod、光影和材质包（通过 Modrinth API）
- 导出并导入 MOD 整合包标识符，按目标 Minecraft 版本和加载器筛选兼容 MOD
- 在全局设置中下载并启动 Terracotta（陶瓦联机）
- 使用 `res` 中对应的 Minecraft 版本与 Mod 加载器图标
- 支持自定义直链下载到任意目录
- 配置自定义游戏目录、Java 路径、最大内存和下载线程数
- 扫描系统中的常见 Java 安装
- 支持添加自定义环境变量，以及一键注入 Mesa3D 软渲染参数
- 提取原生库并传递游戏所需的 JVM/Game 参数
- 在界面中实时显示启动、下载和游戏运行日志
- 记录启动器界面操作、加载器安装和游戏启动结果，并支持导出启动器日志

## 环境要求

- Windows 10 或 Windows 11
- JDK（用于编译和运行启动器）
- Minecraft 对应版本所需的 Java：
  - Minecraft 1.20.5及以上：推荐 Java 21
  - Minecraft 1.18 至 1.20.4：推荐 Java 17
  - Minecraft 1.16.5及以下：通常使用 Java 8
- 网络连接（下载游戏、加载器或资源时需要）

项目已包含运行所需的第三方库：

- `lib/flatlaf-3.4.1.jar`
- `lib/gson-2.15.0.jar`

## 快速开始

1. 安装与目标 Minecraft 版本兼容的 JDK。
2. 在项目根目录中双击运行 `run.bat`。
3. 启动器会自动编译 `src` 下的源代码并运行。
4. 在主界面中填写离线名称、选择或下载游戏版本，并设置最大内存。
5. 点击“启动游戏”。

也可以手动编译和运行：

```bat
javac -encoding UTF-8 -cp "lib/*" -d bin src\*.java
java -cp "bin;lib/*" MinimalLauncher
```

> 请在项目根目录执行以上命令。`run.bat` 会把启动目录切换到项目所在目录，因此相对路径（如 `launcher.properties`）可以正常使用。

## 使用说明

### 下载与启动版本

在主界面顶部选择版本后可直接启动。如果本地没有目标版本，可打开“工具箱”中的“下载原版”，输入版本号（例如 `1.21.1`）进行下载。

启动器会从 Minecraft 官方清单获取版本信息，并补齐：

- 客户端 JAR
- Library 依赖
- Assets 资源
- 平台原生库

版本清单保存在游戏目录的 `version_manifest.json` 中，并通过 ETag/Last-Modified 条件请求检查更新；版本清单和版本详情 JSON 只有检测到内容变化时才会替换。Mod 加载器版本清单保存在游戏目录下的 `cache/xiaolizi/metadata`，有缓存时先显示缓存列表，再后台检查更新。`res` 目录中的图标用于原版版本类型以及 Fabric、Forge、NeoForge、OptiFine、Cleanroom 等加载器的列表显示。

游戏退出后，启动器会在日志区显示退出状态。

### 安装 Mod 加载器

在主界面选择一个原版或已有版本，然后打开“工具箱”中的“安装 Mod 加载器”：

- Fabric：直接生成对应的加载器版本配置
- Forge：下载并运行官方 Installer
- NeoForge：查询匹配版本并运行官方 Installer

安装完成后，可在主界面的版本列表中重新选择加载器版本。

### 下载资源

工具箱的“资源中心”可以按当前选中的 Minecraft 版本搜索：

- Mod
- 光影
- 材质包

搜索结果来自 Modrinth。下载目录分别为：

- `<游戏目录>/mods`
- `<游戏目录>/shaderpacks`
- `<游戏目录>/resourcepacks`

“自定义直链下载”可将任意文件下载到指定目录。

### 设置

设置窗口可以配置：

- 游戏目录：留空时默认使用 `%APPDATA%\.minecraft`
- Java 路径：可手动选择或通过自动扫描识别
- 最大内存：例如 `2G`、`4G`、`16G`
- 下载线程数：支持 8、16、32 或 64
- 环境变量：按 `变量名 = 变量值` 的形式添加
- Terracotta（陶瓦联机）：从官方 GitHub Releases 下载或更新并启动 Windows 客户端

配置保存在项目根目录的 `launcher.properties` 中。

启动器活动日志默认保存到 `<游戏目录>/logs/xiaolizi-launcher.log`，日志区可实时查看；点击底部“导出日志”可另存为文件。日志记录按钮与页面操作、版本选择、下载/加载器安装进度和结果、游戏启动信息及异常；不会记录文本框输入内容，认证密码与访问令牌会过滤或保持在内存中。

### authlib-injector 账户

点击主界面玩家名称旁的头像，可使用兼容 Yggdrasil 的 HTTPS 认证服务器登录。登录窗口提供 LittleSkin 服务器预设（`https://littleskin.cn/api/yggdrasil`），也可输入其他认证服务器地址。启动器会验证服务器元数据、下载并校验 authlib-injector 的 SHA-256，然后用该账户启动所选 Minecraft 版本。登录后会尝试从认证服务器获取玩家皮肤并显示头像；无法取得皮肤时仍可正常登录和启动。

认证服务器地址和用户名会保存在 `launcher.properties`；密码和访问令牌只在本次启动器进程中使用，不会写入配置文件。退出账户后可切回离线模式。正版 Microsoft 账户登录目前尚未实现。

## 配置示例

```properties
username=Xiaolizi6767
versionId=1.21.1
maxMemory=4G
gameDir=
javaPath=C\\:\\Program Files\\Java\\jdk-21\\bin\\javaw.exe
downloadThreads=16
env.LIBGL_ALWAYS_SOFTWARE=true
```

## 插件与构建

核心加载器安装逻辑位于 `src/LauncherAPI.java`，独立插件源码位于 `plugins_src`。

运行 `build_plugin.bat` 可编译 Fabric、Forge 和 NeoForge 插件，并生成 `plugins/LoaderPlugins.jar`。启动器按钮使用统一的圆角样式、悬停反馈和轻量点击缩放动画；动画只在交互时运行，不影响下载或游戏启动流程。

全局设置可在中文和英文界面之间切换。中文界面优先使用 `res` 中的 MiSans 字体；含 emoji 的按钮、标签页和文件列表使用系统逻辑字体回退，以保留 Windows emoji 字形。按钮提供平滑悬停、按压回弹和点击波纹动画。启动按钮旁的版本菜单可启动当前版本的服务器、打开 Minecraft 游戏内设置（`options.txt`）或打开独立的版本设置。服务器文件保存至 `.minecraft/servers/<Minecraft版本>/server.jar`；首次启动服务器前会明确提示并按用户请求写入 `eula=true`，版本列表会标记已安装服务端的版本。

日志界面包含“欢迎”和“日志”两个标签，启动后默认显示 `res/welcome.html` 欢迎页；顶部“欢迎/Home”按钮可随时返回，欢迎页按钮可切换到日志。该资源会随 Windows、macOS 和 Linux 构建一起打包。

右上角的“工具与日志”按钮可切换日志区和集成工具面板。现代浏览器使用 SWT 原生网页内核，支持现代 JavaScript、网站登录、前进/后退和原生缓存，并使用半透明毛玻璃风格工具栏。Windows 需要 WebView2 Evergreen Runtime，且运行时与 Java/SWT 架构须匹配；启动失败时会显示错误详情并记录 Java 架构和 SWT 平台到启动器日志，也可改用系统浏览器。macOS 使用系统 WebKit，Linux 需要 GTK3 与 WebKitGTK。游戏设置面板按当前选择的版本读写 `options.txt`，支持全屏、垂直同步、字幕、视角摇晃、自动跳跃、渲染/模拟距离、帧率、界面缩放、视野、画面品质、云、粒子、实体阴影、亮度和部分音量。版本设置可单独指定该版本使用的 Java 可执行文件和最大内存；留空时使用全局设置。

玩家资料中心支持离线用户、自定义外置登录、离线皮肤和披风设置。皮肤展开图编辑器支持像素绘制、取色、橡皮擦、撤销、缩放和 PNG 导出；编辑时可同步查看 3D 效果。3D 视口支持拖动旋转、滚轮缩放及右键/中键平移。模型预览优先读取 `res/Steve.obj` 和 `res/Alex.obj` 的真实 Blockbench 模型，并使用皮肤及披风纹理渲染。还能读取当前 `.minecraft/versions` 中已下载版本的 Steve、Alex、Noor、Sunny、Ari、Zuri、Makena、Kai、Efe 默认皮肤。离线皮肤和披风通过启动时的本地 Yggdrasil 会话提供，不修改原版 JAR；不选择皮肤时仍为普通离线模式。

原版版本清单、版本元数据、客户端、库和资源文件优先从 BMCLAPI 获取；镜像失败时回退 Mojang 官方源。客户端、库和资源文件分别使用 BMCLAPI 的 `/version/<id>/client`、`/maven/...`、`/assets/<hash前缀>/<hash>` 镜像路径。

“游戏目录”页面可浏览 `.minecraft` 文件和文件夹，并预览、编辑不超过 2 MB 的 UTF-8 文本文件；保存操作限制在游戏目录内。

右上角的“工具与日志”按钮可切换日志区和集成工具面板。工具面板包含原版下载、加载器安装、增强资源中心、Minecraft 网站/世界地图查询和自定义下载。

设置中可配置下载缓存文件夹；下载文件时会优先按文件名在缓存目录及其子目录中查找并复制，避免重复下载。

### Terracotta 联机

在“全局设置”的“陶瓦联机 / Terracotta”区域可下载、更新或启动 Terracotta。启动器优先从 [Gitee 国内发行镜像](https://gitee.com/burningtnt/Terracotta/releases) 获取 Windows 发行包；镜像下载失败时回退到 GitHub 官方发行版。Terracotta 是独立项目，相关许可与项目信息见其项目发行页面。

### MOD 整合包迁移

在工具箱的“MOD 整合包”页可直接把当前选中版本中的 MOD 迁移到另一个已安装加载器的版本，也可选择任意含 MOD JAR 的文件夹导出/导入标识符文件。文件夹预览会读取模组元数据并显示 JAR 内的图标（如果存在）。迁移会读取源版本 MOD 标识符，并从 Modrinth 选择同时兼容目标 Minecraft 版本与加载器的文件；例如从 NeoForge 迁移到 Fabric 时，会重新下载可用的 Fabric 版 Sodium、Iris，而不会复制源 JAR。不兼容、无法解析或只有本地哈希的 MOD 会在结果中列出并跳过。若目标目录已有同名 JAR，新文件会使用不冲突的名称。成功导入的版本使用独立游戏目录，避免 MOD、设置和存档与其他版本混用。

运行 `build_exe.bat` 可编译启动器、插件并生成：

- 独立的 Windows 应用：`dist/XiaoliziLauncher/XiaoliziLauncher.exe`
- MSI 安装程序：`dist/installer/XiaoliziLauncher-1.4.1.msi`

安装程序会提供开始菜单项、桌面快捷方式，并允许用户选择安装目录。应用和安装程序均使用自定义绿色像素风图标。该版本包含 Java 运行时及 FlatLaf、Gson、对应平台的 SWT 网页内核依赖，无需单独安装 JDK/JRE；系统 WebView/WebKitGTK 运行时按操作系统提供。

Windows 使用 `run.bat` / `build_exe.bat`；macOS 和 Linux 可使用 `sh run.sh` / `sh build.sh`。构建脚本会从 Maven Central 下载对应操作系统和 CPU 架构的 SWT 平台包。Linux 还需安装 GTK3 和 WebKitGTK 开发/运行库。

项目目录结构：

```text
.
├── src/                 # 启动器核心源码
├── lib/                 # FlatLaf 与 Gson 依赖
├── bin/                 # 编译后的启动器类文件
├── plugins_src/         # 加载器插件源码
├── plugins/             # 编译后的插件 JAR
├── run.bat              # 编译并启动启动器
├── build_plugin.bat     # 编译加载器插件
└── launcher.properties  # 用户配置
```

## 常见问题

### 找不到版本

确认版本号是否正确，并检查网络连接。可先在工具箱中下载对应的原版版本，再安装 Mod 加载器。

### 启动游戏后黑屏或崩溃

请在“设置”中：

1. 选择与 Minecraft 版本匹配的 Java。
2. 调整最大内存，避免超过可用物理内存。
3. 单击“一键注入 Mesa3D”启用软渲染参数。

### 资源下载失败

检查网络、代理或防火墙设置，并确认 Modrinth 当前可访问。下载时会保留目标目录并将结果写入日志。

## 免责声明


此启动器使用离线玩家身份，不包含微软账户登录或正版令牌支持。请自行确保你拥有并遵守相关游戏资源和 Mod 的许可证及使用条款“EULA”。

## 许可证

本项目使用 MIT License，详见 [LICENSE](LICENSE)。