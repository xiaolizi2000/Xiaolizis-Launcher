# Xiaolizi 精简版启动器

这是独立于主启动器的简版源码，只保留 Minecraft 文件补全、游戏启动和 API 地址配置/连通性测试。

## 功能

- 输入 Minecraft 版本、离线用户名和最大内存，点击“补全文件并启动”。
- 检查 Minecraft 版本清单与版本 JSON 更新；通过 ETag/Last-Modified 请求减少重复传输，只在 JSON 内容变化时替换本地文件。
- 校验客户端、依赖库和资源文件的 SHA-1，并只下载缺失或校验失败的文件。
- 可配置游戏目录、Java 路径和并发下载数。
- API 设置允许调整 Minecraft 清单、资源下载、Fabric、Forge、NeoForge 和 Modrinth 地址，并逐项进行连通性测试。
- API 地址保存在 `shortened.properties`；游戏文件默认使用 `%APPDATA%\.minecraft`。

此简版使用离线身份，不提供 Microsoft 登录或正版令牌认证。仅用于你拥有权限的 Minecraft 游戏文件。

## 编译和启动

需要安装 JDK 11 或更新版本；实际启动 Minecraft 时仍需选用该 Minecraft 版本要求的 Java（例如较新版本可能需要 Java 21）。双击 `run.bat` 会编译并启动；也可以先单独运行 `build.bat`。

依赖 Gson 2.15.0，随本目录的 `lib` 文件夹提供。
