param(
    [string]$McHome = (Join-Path $env:APPDATA '.minecraft'),
    [string]$NeoForgeUniversal = "$env:TEMP\xl-264\neoforge-26.4.0.19-beta-universal.jar",
    [string]$McVersion = '26.4',
    [switch]$NoCopy
)

if (-not (Test-Path -LiteralPath $NeoForgeUniversal)) {
    $cached = Join-Path (Split-Path -Parent $PSScriptRoot) '_nf_cache\neoforge-26.4.0.19-beta-universal.jar'
    if (Test-Path -LiteralPath $cached) { $NeoForgeUniversal = $cached }
}

# 26.4 NeoForge 离线构建：用本机已装好的 26.4 原版 + NeoForge universal 当 classpath，
# 不跑 Gradle、不联网。
$ErrorActionPreference = 'Stop'
$here = $PSScriptRoot
$projectRoot = Split-Path -Parent $here

$javac = 'C:\Program Files\Java\jdk-25.0.5.0.2\bin\javac.exe'
$jarTool = Join-Path (Split-Path -Parent $javac) 'jar.exe'
if (-not (Test-Path -LiteralPath $javac)) { throw "找不到 javac：$javac" }

$verJar = Join-Path $McHome "versions\$McVersion\$McVersion.jar"
$verJson = Join-Path $McHome "versions\$McVersion\$McVersion.json"
if (-not (Test-Path -LiteralPath $verJar)) { throw "找不到 $verJar" }
if (-not (Test-Path -LiteralPath $NeoForgeUniversal)) { throw "找不到 NeoForge universal jar：$NeoForgeUniversal" }

$cp = New-Object System.Collections.Generic.List[string]
$cp.Add($verJar)

# 原版库
$json = Get-Content -LiteralPath $verJson -Raw | ConvertFrom-Json
foreach ($lib in $json.libraries) {
    if ($lib.downloads -and $lib.downloads.artifact -and $lib.downloads.artifact.path) {
        $p = Join-Path $McHome ('libraries\' + ($lib.downloads.artifact.path -replace '/', '\'))
        if (Test-Path -LiteralPath $p) { $cp.Add($p) }
    }
}

# NeoForge 本体 + 它依赖的加载器组件
$cp.Add($NeoForgeUniversal)
$wanted = @('bus', 'coremods', 'fancymodloader', 'accesstransformers', 'JarJarFileSystems',
            'JarJarMetadata', 'JarJarSelector', 'installertools', 'mergetool', 'srgutils',
            'javadoctor', 'securejarhandler')
foreach ($l in (Get-ChildItem (Join-Path $McHome 'libraries\net\neoforged') -Recurse -Filter *.jar -ErrorAction SilentlyContinue)) {
    $n = $l.FullName
    foreach ($w in $wanted) { if ($n -match "\\net\\neoforged\\$w\\") { $cp.Add($n); break } }
}

# Mixin（NeoForge 走它自己的 loader，编译期用 sponge-mixin 即可）
$sponge = Get-ChildItem (Join-Path $McHome 'libraries\net\fabricmc\sponge-mixin') -Recurse -Filter 'sponge-mixin-0.17.5*.jar' -ErrorAction SilentlyContinue |
          Select-Object -First 1
if ($sponge) { $cp.Add($sponge.FullName) }

# 本地依赖（JLayer/JCodec）
$libDir = Join-Path $here 'libs'
$libJars = @()
if (Test-Path -LiteralPath $libDir) {
    $libJars = Get-ChildItem -LiteralPath $libDir -Filter *.jar | ForEach-Object { $_.FullName }
    foreach ($lj in $libJars) { $cp.Add($lj) }
}

Write-Host "[build] classpath 条目 = $($cp.Count)"

# ---------------------------------------------------------------- 编译
$classes = Join-Path $here 'build\classes'
if (Test-Path -LiteralPath $classes) { Remove-Item -LiteralPath $classes -Recurse -Force -ErrorAction SilentlyContinue }
New-Item -ItemType Directory -Force -Path $classes | Out-Null

$sources = Get-ChildItem -LiteralPath @((Join-Path $here 'src\main\java'), (Join-Path $here '..\nf-26x-shared\src\main\java')) -Recurse -Filter *.java | ForEach-Object { $_.FullName }
Write-Host "[build] 源文件 $($sources.Count) 个"

# javac 命令行太长且路径带空格：走 @argfile，并用 Start-Process 重定向输出。
# javac 的 @file 里反斜杠仍是转义符，所以路径统一换成正斜杠。
function ToSlash([string]$p) { return $p -replace '\\', '/' }

$argFile = Join-Path $env:TEMP 'xl-264-javac.args'
$lines = @(
    '-encoding', 'UTF-8',
    '-proc:none',
    '-nowarn',
    '-d', ('"' + (ToSlash $classes) + '"'),
    '-cp', ('"' + (ToSlash ($cp -join ';')) + '"')
)
$lines += $sources | ForEach-Object { '"' + (ToSlash $_) + '"' }
$utf8NoBom = New-Object System.Text.UTF8Encoding -ArgumentList $false
[System.IO.File]::WriteAllText($argFile, ($lines -join "`r`n"), $utf8NoBom)

$log = Join-Path $here 'build\javac.log'
$p = Start-Process -FilePath $javac -ArgumentList "@$argFile" -Wait -NoNewWindow -PassThru `
     -RedirectStandardOutput $log -RedirectStandardError (Join-Path $here 'build\javac.err.log')
if ($p.ExitCode -ne 0) {
    Get-Content $log -Tail 40 -ErrorAction SilentlyContinue | Write-Host
    throw "javac 失败（退出码 $($p.ExitCode)）"
}

# ---------------------------------------------------------------- 资源 + 打包
Copy-Item -Path @((Join-Path $here 'src\main\resources\*'), (Join-Path $here '..\nf-26x-shared\src\main\resources\*')) -Destination $classes -Recurse -Force

foreach ($lj in $libJars) {
    $package = if ([System.IO.Path]::GetFileName($lj).StartsWith('jlayer-')) { 'javazoom' }
               elseif ([System.IO.Path]::GetFileName($lj).StartsWith('jcodec')) { 'org' }
               else { $null }
    if ($package) {
        & $jarTool --extract --file $lj -C $classes $package
        if ($LASTEXITCODE -ne 0) { throw "无法把本地依赖摊进产物：$lj" }
    }
}

$outJar = Join-Path $here 'build\xiaolizi-practical-mod-1.4.1-mc26.4.jar'
if (Test-Path -LiteralPath $outJar) { Remove-Item -LiteralPath $outJar -Force }
& $jarTool --create --file $outJar -C $classes .
if ($LASTEXITCODE -ne 0) { throw "jar 打包失败" }
Write-Host "[build] 产物：$outJar （$([math]::Round((Get-Item $outJar).Length/1MB,2)) MB）"

if (-not $NoCopy) {
    $modsDir = Join-Path $projectRoot 'mods'
    if (-not (Test-Path -LiteralPath $modsDir)) { New-Item -ItemType Directory -Force -Path $modsDir | Out-Null }
    Copy-Item -LiteralPath $outJar -Destination (Join-Path $modsDir ([System.IO.Path]::GetFileName($outJar))) -Force
    Write-Host "[build] 已复制到 mods/"
}
