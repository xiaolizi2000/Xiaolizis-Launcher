# nf-26x-shared

26.1 / 26.2 / 26.2.1 / 26.3 / 26.4 NeoForge 的公共源码（80 个 Java + 52 个资源）。

## 规则

- 只有**同组端口逐字节完全一致**的文件才放这里；任一端口改了其中某个文件，就把该文件移回该端口自己的 src（或让该端口保留副本、公共目录不动），同一路径不能同时出现在两处 —— 会被编进同一个 source set，重复类直接编译失败。
- 改这里的文件等于同时改整组端口，改完必须重编，并用 jar tf 对比新旧产物的条目清单确认没漏类。

## 接入

Fabric 组由各端口 uild.gradle 的 sourceSets { main { java { srcDirs = [...] } } } 编入；NeoForge 组由构建脚本里的 Get-ChildItem -LiteralPath @(..., ..\nf-26x-shared\src\main\java) 与 Copy-Item -Path @(..., ..\nf-26x-shared\src\main\resources\*) 编入。

2026-12-13 首次抽出后，整组端口全部重编，产物条目与抽出前完全一致。
