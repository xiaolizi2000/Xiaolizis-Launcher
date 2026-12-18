# OptimizeCore 26.3 Fabric —— 离线构建脚本
#
# 不依赖 Gradle / 不联网：用本机 Minecraft 26.3 jar 和 Fabric Loader 作为编译依赖，
# javac 编译、jar 打包。26.3 是未混淆版本，产物可直接作为 Fabric 模组使用。
#
# 用法（在本目录）：
#   pwsh -File build-fabric.ps1
#   pwsh -File build-fabric.ps1 -McHome "D:\.minecraft"

param(
    [string]$McHome  = (Join-Path $env:APPDATA '.minecraft'),
    [string]$Version = '26.3',
    [string]$FabricLoader = '0.20.1',
    [string]$MixinVersion = '0.17.5+mixin.0.8.7'
)

$ErrorActionPreference = 'Stop'

$here        = $PSScriptRoot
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
if (-not $javac) { throw '找不到 javac，需要 JDK 25' }
$jarTool = Join-Path (Split-Path -Parent $javac) 'jar.exe'
if (-not (Test-Path -LiteralPath $jarTool)) { throw "找不到 jar 工具：$jarTool" }
Write-Host "[build] javac = $javac"

# ---------------------------------------------------------------- classpath
$cp = New-Object System.Collections.Generic.List[string]
$cp.Add($verJar)

$json = Get-Content -LiteralPath $verJson -Raw | ConvertFrom-Json
foreach ($lib in $json.libraries) {
    if ($lib.downloads -and $lib.downloads.artifact -and $lib.downloads.artifact.path) {
        $p = Join-Path $McHome ('libraries\' + ($lib.downloads.artifact.path -replace '/', '\'))
        if (Test-Path -LiteralPath $p) { $cp.Add($p) }
    }
}

# Fabric Loader / Mixin
$fabricLoaderJar = Join-Path $McHome "libraries\net\fabricmc\fabric-loader\$FabricLoader\fabric-loader-$FabricLoader.jar"
$mixinJar = Join-Path $McHome "libraries\net\fabricmc\sponge-mixin\$MixinVersion\sponge-mixin-$MixinVersion.jar"
if (-not (Test-Path -LiteralPath $fabricLoaderJar)) { throw "找不到 Fabric Loader：$fabricLoaderJar" }
if (-not (Test-Path -LiteralPath $mixinJar)) { throw "找不到 Mixin：$mixinJar" }
$cp.Add($fabricLoaderJar)
$cp.Add($mixinJar)

Write-Host "[build] classpath 条目 = $($cp.Count)"

# ---------------------------------------------------------------- 编译
$classes = Join-Path $here 'build\classes'
if (Test-Path -LiteralPath $classes) {
    try { [System.IO.Directory]::Delete($classes, $true) }
    catch { Remove-Item -LiteralPath $classes -Recurse -Force -ErrorAction SilentlyContinue }
}
New-Item -ItemType Directory -Force -Path $classes | Out-Null

$sources = Get-ChildItem -LiteralPath (Join-Path $here 'src\main\java') -Recurse -Filter *.java |
           ForEach-Object { $_.FullName }
Write-Host "[build] 源文件 $($sources.Count) 个"

& $javac -encoding UTF-8 -proc:none -nowarn -d $classes -cp ($cp -join ';') $sources
if ($LASTEXITCODE -ne 0) { throw "javac 失败（退出码 $LASTEXITCODE）" }

# ---------------------------------------------------------------- 资源 + 打包
Copy-Item -Path (Join-Path $here 'src\main\resources\*') -Destination $classes -Recurse -Force

$outDir = Join-Path $here 'build\libs'
New-Item -ItemType Directory -Force -Path $outDir | Out-Null
$outJar = Join-Path $outDir 'optimizecore-fabric-1.1.0-mc26.3.jar'
if (Test-Path -LiteralPath $outJar) { Remove-Item -LiteralPath $outJar -Force }
& $jarTool --create --file $outJar -C $classes .
if ($LASTEXITCODE -ne 0) { throw "jar 打包失败（退出码 $LASTEXITCODE）" }
Write-Host "[build] 产物：$outJar"
