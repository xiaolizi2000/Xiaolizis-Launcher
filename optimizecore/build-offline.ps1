# OptimizeCore —— 离线构建脚本（不联网、不用 Gradle）
#
# 直接用本机已装好的 Minecraft 26.3 + NeoForge 26.3.0.103 的 jar 当 classpath，
# javac 编译、jar 打包，产物丢到工程根的 mods/。
#
# 用法（在本目录）：
#   pwsh -File build-offline.ps1

param(
    [string]$McHome  = (Join-Path $env:APPDATA '.minecraft'),
    [string]$Version = '26.3-NeoForge_26.3.0.103',
    [string]$ModVersion = '1.1.0',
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

$javac = 'C:\Program Files\Java\jdk-25.0.5.0.2\bin\javac.exe'
if (-not (Test-Path -LiteralPath $javac)) {
    $cmd = Get-Command javac -ErrorAction SilentlyContinue
    if (-not $cmd) { throw '找不到 javac，需要 JDK 25' }
    $javac = $cmd.Source
}
$jarTool = Join-Path (Split-Path -Parent $javac) 'jar.exe'
Write-Host "[optimizecore] javac = $javac"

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
$nfVer = $Version.Split('_')[-1]
$nfJar = Join-Path $McHome "libraries\net\neoforged\neoforge\$nfVer\neoforge-$nfVer-universal.jar"
if (Test-Path -LiteralPath $nfJar) { $cp.Add($nfJar) } else { throw "找不到 NeoForge：$nfJar" }

# Mixin 与 ASM：编译 @Mixin 注解需要
foreach ($pattern in @('org\spongepowered\mixin\*', 'org\ow2\asm\*')) {
    $dir = Join-Path $McHome "libraries\$pattern"
    Get-ChildItem -Path $dir -Recurse -Filter *.jar -ErrorAction SilentlyContinue |
        Where-Object { $_.Name -notmatch 'sources|javadoc' } |
        ForEach-Object { $cp.Add($_.FullName) }
}
Write-Host "[optimizecore] classpath 条目 = $($cp.Count)"

# ---------------------------------------------------------------- 编译
$classes = Join-Path $here 'build\classes'
if (Test-Path -LiteralPath $classes) { Remove-Item -LiteralPath $classes -Recurse -Force }
New-Item -ItemType Directory -Force -Path $classes | Out-Null

$sources = Get-ChildItem -LiteralPath (Join-Path $here 'src\main\java') -Recurse -Filter *.java |
           ForEach-Object { $_.FullName }
Write-Host "[optimizecore] 源文件 $($sources.Count) 个"

& $javac -encoding UTF-8 -proc:none -nowarn -d $classes -cp ($cp -join ';') $sources
if ($LASTEXITCODE -ne 0) { throw "javac 失败（退出码 $LASTEXITCODE）" }

# ---------------------------------------------------------------- 资源（替换 Gradle 占位符）
$resDir = Join-Path $here 'src\main\resources'
Copy-Item -Path (Join-Path $resDir '*') -Destination $classes -Recurse -Force

$toml = Get-Content -LiteralPath (Join-Path $classes 'META-INF\neoforge.mods.toml') -Raw
$toml = $toml.Replace('${mod_id}', 'optimizecore').
             Replace('${mod_name}', 'OptimizeCore').
             Replace('${mod_version}', $ModVersion).
             Replace('${mod_authors}', 'Xiaolizi').
             Replace('${mod_license}', 'MIT').
             Replace('${minecraft_version}', '26.3').
             Replace('${neoforge_loader_range}', '[4,)').
             Replace('${minecraft_range}', '[26.3,26.4)')
Set-Content -LiteralPath (Join-Path $classes 'META-INF\neoforge.mods.toml') -Value $toml -Encoding UTF8 -NoNewline

# ---------------------------------------------------------------- 打包
$outJar = Join-Path $here "build\optimizecore-$ModVersion-mc26.3.jar"
if (Test-Path -LiteralPath $outJar) { Remove-Item -LiteralPath $outJar -Force }
& $jarTool --create --file $outJar -C $classes .
if ($LASTEXITCODE -ne 0) { throw 'jar 打包失败' }
Write-Host "[optimizecore] 产物：$outJar"

if (-not $NoCopy) {
    $modsDir = Join-Path $projectRoot 'mods'
    if (-not (Test-Path -LiteralPath $modsDir)) { New-Item -ItemType Directory -Force -Path $modsDir | Out-Null }
    Copy-Item -LiteralPath $outJar -Destination (Join-Path $modsDir ([System.IO.Path]::GetFileName($outJar))) -Force
    Write-Host "[optimizecore] 已复制到 mods\"
}
