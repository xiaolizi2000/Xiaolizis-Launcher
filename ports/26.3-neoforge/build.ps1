# Xiaolizi's Practical Mod —— 离线构建脚本
#
# 不依赖 Gradle / 不联网：直接把本机已装好的 Minecraft 26.3 + NeoForge 的 jar
# 当成编译 classpath，用 javac 编译、jar 打包，产物自动丢进工程根的 mods/。
#
# 用法（在 mods_src 目录里）：
#   pwsh -File build.ps1
#   pwsh -File build.ps1 -Version 26.3-NeoForge_26.3.0.103 -McHome "D:\.minecraft"

param(
    [string]$McHome  = (Join-Path $env:APPDATA '.minecraft'),
    [string]$Version = '26.3-NeoForge_26.3.0.103',
    [switch]$NoCopy
)

$ErrorActionPreference = 'Stop'

$here        = $PSScriptRoot
$projectRoot = Split-Path -Parent $here
$verDir      = Join-Path $McHome "versions\$Version"
$verJar      = Join-Path $verDir "$Version.jar"
$verJson     = Join-Path $verDir "$Version.json"

if (-not (Test-Path -LiteralPath $verJar))  { throw "找不到游戏 jar：$verJar" }
if (-not (Test-Path -LiteralPath $verJson)) { throw "找不到版本 json：$verJson" }

# ---------------------------------------------------------------- JDK
$javac = $null
$javaHome = if ($env:JAVA_HOME) { $env:JAVA_HOME } else { $null }
$candidates = @('C:\Program Files\Java\jdk-25.0.5.0.2\bin\javac.exe')
if ($javaHome) { $candidates += (Join-Path $javaHome 'bin\javac.exe'); $candidates += (Join-Path $javaHome 'bin\javac') }
foreach ($candidate in $candidates) {
    if ($candidate -and (Test-Path -LiteralPath $candidate)) { $javac = $candidate; break }
}
if (-not $javac) {
    $cmd = Get-Command javac -ErrorAction SilentlyContinue
    if ($cmd) { $javac = $cmd.Source }
}
if (-not $javac) { throw '找不到 javac，需要 JDK 25（游戏本体就是 Java 25 编的）' }
$jarName = if ([System.IO.Path]::DirectorySeparatorChar -eq '\') { 'jar.exe' } else { 'jar' }
$jarTool = Join-Path (Split-Path -Parent $javac) $jarName
if (-not (Test-Path -LiteralPath $jarTool)) { throw "找不到 jar 工具：$jarTool" }
Write-Host "[build] javac = $javac"

# ---------------------------------------------------------------- classpath
$cp = New-Object System.Collections.Generic.List[string]
$cp.Add($verJar)

$json = Get-Content -LiteralPath $verJson -Raw | ConvertFrom-Json
foreach ($lib in $json.libraries) {
    $rel = $null
    if ($lib.downloads -and $lib.downloads.artifact -and $lib.downloads.artifact.path) {
        $rel = $lib.downloads.artifact.path
    }
    if ($rel) {
        $p = Join-Path $McHome ('libraries\' + ($rel -replace '/', '\'))
        if (Test-Path -LiteralPath $p) { $cp.Add($p) }
    }
}

# NeoForge 本体不在 libraries 列表里（启动器把它拼进版本 jar 的边上），单独补
$nfJar = Join-Path $McHome "libraries\net\neoforged\neoforge\$($Version.Split('_')[-1])\neoforge-$($Version.Split('_')[-1])-universal.jar"
if (Test-Path -LiteralPath $nfJar) { $cp.Add($nfJar) } else { Write-Host "[build] 警告：没找到 $nfJar" }

# 本地依赖（JLayer：mp3 解码；JCodec：MP4 视频解码）
$libDir = Join-Path $here 'libs'
$libJars = @()
if (Test-Path -LiteralPath $libDir) {
    $libJars = Get-ChildItem -LiteralPath $libDir -Filter *.jar | ForEach-Object { $_.FullName }
    foreach ($lj in $libJars) { $cp.Add($lj) }
}

Write-Host "[build] classpath 条目 = $($cp.Count)"

# ---------------------------------------------------------------- 编译
$classes = Join-Path $here 'build\classes'
if (Test-Path -LiteralPath $classes) {
    try { [System.IO.Directory]::Delete($classes, $true) }
    catch { Remove-Item -LiteralPath $classes -Recurse -Force -ErrorAction SilentlyContinue }
}
New-Item -ItemType Directory -Force -Path $classes | Out-Null

$sources = Get-ChildItem -LiteralPath @((Join-Path $here 'src\main\java'), (Join-Path $here '..\nf-26x-shared\src\main\java')) -Recurse -Filter *.java |
           ForEach-Object { $_.FullName }
Write-Host "[build] 源文件 $($sources.Count) 个"

# classpath 太长（>32k）会超出 Windows 命令行上限，走 @argfile
$argsFile = Join-Path $here 'build\javac-args.txt'
$head = @('-encoding', 'UTF-8', '-proc:none', '-nowarn', '-Xmaxerrs', '4000',
          '-d', ('"' + ($classes -replace '\\', '/') + '"'),
          '-cp', ('"' + (($cp -join ';') -replace '\\', '/') + '"'))
$body = foreach ($s in $sources) { '"' + ($s -replace '\\', '/') + '"' }
$utf8NoBom = New-Object System.Text.UTF8Encoding -ArgumentList $false
[System.IO.File]::WriteAllText($argsFile, ($head + $body), $utf8NoBom)
$outLog = Join-Path $here 'build\javac-out.log'
$errLog = Join-Path $here 'build\javac-err.log'
$proc = Start-Process -FilePath $javac -ArgumentList @(('"@' + $argsFile + '"')) -Wait -NoNewWindow -PassThru `
        -RedirectStandardOutput $outLog -RedirectStandardError $errLog
if ($null -ne $proc.ExitCode -and $proc.ExitCode -ne 0) {
    Get-Content -LiteralPath $errLog | Select-String 'error:|错误:' | Select-Object -First 15 | ForEach-Object { Write-Host $_.Line }
    throw "javac 失败（退出码 $($proc.ExitCode)），诊断见 $errLog"
}

# ---------------------------------------------------------------- 资源 + 打包
Copy-Item -Path @((Join-Path $here 'src\main\resources\*'), (Join-Path $here '..\nf-26x-shared\src\main\resources\*')) -Destination $classes -Recurse -Force

# 把本地依赖的类摊进产物，运行时不缺类
foreach ($lj in $libJars) {
    $package = if ([System.IO.Path]::GetFileName($lj).StartsWith('jlayer-')) {
        'javazoom'
    } elseif ([System.IO.Path]::GetFileName($lj).StartsWith('jcodec')) {
        'org'
    } else {
        $null
    }
    if ($package) {
        & $jarTool --extract --file $lj -C $classes $package
        if ($LASTEXITCODE -ne 0) { throw "无法将本地依赖打包进模组：$lj" }
    }
}

$outJar = Join-Path $here 'build\xiaolizi-practical-mod-1.4.1-mc26.3.jar'
if (Test-Path -LiteralPath $outJar) { Remove-Item -LiteralPath $outJar -Force }
& $jarTool --create --file $outJar -C $classes .
if ($LASTEXITCODE -ne 0) { throw "jar 打包失败（退出码 $LASTEXITCODE）" }
Write-Host "[build] 产物：$outJar"

# ---------------------------------------------------------------- 投放
if (-not $NoCopy) {
    $modsDir = Join-Path $projectRoot 'mods'
    if (-not (Test-Path -LiteralPath $modsDir)) { New-Item -ItemType Directory -Force -Path $modsDir | Out-Null }
    $target = Join-Path $modsDir ([System.IO.Path]::GetFileName($outJar))
    Copy-Item -LiteralPath $outJar -Destination $target -Force
    Write-Host "[build] 已复制到：$target"
}


