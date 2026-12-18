param(
    [switch]$SkipGradle,
    [string]$ModJar = "",
    [switch]$CopyToMods
)

$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot
$version = '1.0'
$mc = '26.3'

if (-not $SkipGradle) {
    & (Join-Path $root 'gradlew.bat') --offline -q build
    if ($LASTEXITCODE -ne 0) { throw "bridge 构建失败" }
}

$bridge = Join-Path $root "build\libs\xiaolizi-neoforge-bridge-$version.jar"
if (-not (Test-Path $bridge)) { throw "找不到 $bridge" }

if (-not $ModJar) {
    $ModJar = Join-Path $root "..\26.3-neoforge\build\xiaolizi-practical-mod-1.4.1-mc$mc.jar"
}
if (-not (Test-Path $ModJar)) { throw "找不到 NeoForge 版 jar：$ModJar" }
$ModJar = (Resolve-Path $ModJar).Path

$dist = Join-Path $root 'build\dist'
New-Item -ItemType Directory -Force -Path $dist | Out-Null
$out = Join-Path $dist "xiaolizi-neoforge-bridge-$version-mc$mc.jar"
if (Test-Path $out) { Remove-Item $out -Force }

Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem

# ---- 合并打包：把 NeoForge 版 jar 与内置库的类平铺进桥 jar 根目录 ----
# 不做嵌套 jar：Fabric 的嵌套 jar 不会进 Knot 的 mixin/类查找路径，
# 模组自带的 mixin 配置和类会 ClassNotFoundException。
$mergeSources = @($ModJar)
foreach ($lib in @('jlayer-1.0.1.4.jar', 'jcodec-0.2.5.jar', 'jcodec-javase-0.2.5.jar')) {
    $p = Join-Path $root "libs\$lib"
    if (Test-Path $p) { $mergeSources += $p }
}

# 模组根目录自带的 mixin 配置已在 resources 里，跳过以免重复
$skipNames = @('optimizecore.mixins.json', 'xiaolizicompanion.mixins.json', 'fabric.mod.json', 'pack.mcmeta')

$outZip = [System.IO.Compression.ZipFile]::Open($out, [System.IO.Compression.ZipArchiveMode]::Create)
$seen = @{}
try {
    $baseZip = [System.IO.Compression.ZipFile]::OpenRead($bridge)
    try {
        foreach ($e in $baseZip.Entries) {
            $ne = $outZip.CreateEntry($e.FullName, [System.IO.Compression.CompressionLevel]::Optimal)
            if ($e.Length -gt 0) {
                $s = $e.Open(); $t = $ne.Open()
                $s.CopyTo($t); $t.Dispose(); $s.Dispose()
            }
        }
    } finally { $baseZip.Dispose() }

    foreach ($src in $mergeSources) {
        $sz = [System.IO.Compression.ZipFile]::OpenRead($src)
        try {
            foreach ($e in $sz.Entries) {
                if ($e.FullName -like 'META-INF/*') { continue }
                if ($e.FullName.EndsWith('/')) { continue }
                if ($skipNames -contains $e.FullName) { continue }
                if ($seen.ContainsKey($e.FullName)) { continue }
                $seen[$e.FullName] = $true
                $ne = $outZip.CreateEntry($e.FullName, [System.IO.Compression.CompressionLevel]::Optimal)
                $s = $e.Open(); $t = $ne.Open()
                $s.CopyTo($t); $t.Dispose(); $s.Dispose()
            }
        } finally { $sz.Dispose() }
    }
} finally { $outZip.Dispose() }

# ---- 去掉 fabric.mod.json 里的 jars 段（已平铺）----
$zip = [System.IO.Compression.ZipFile]::Open($out, [System.IO.Compression.ZipArchiveMode]::Update)
try {
    $entry = $zip.GetEntry('fabric.mod.json')
    $reader = New-Object System.IO.StreamReader($entry.Open())
    $json = $reader.ReadToEnd(); $reader.Close()
    $json = [regex]::Replace($json, '(?s)"jars"\s*:\s*\[.*?\],', '')
    $entry.Delete()
    $ne = $zip.CreateEntry('fabric.mod.json')
    $w = New-Object System.IO.StreamWriter($ne.Open()); $w.Write($json); $w.Dispose()
} finally {
    $zip.Dispose()
}

"产物: $out"
"大小: {0:N0} B" -f (Get-Item $out).Length
"平铺: $($mergeSources.Count) 个源 jar"

if ($CopyToMods) {
    $mods = Join-Path $root '..\mods'
    if (Test-Path $mods) {
        Copy-Item $out $mods -Force
        "已复制到 $mods"
    }
}

