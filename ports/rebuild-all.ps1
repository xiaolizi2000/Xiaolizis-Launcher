# Xiaolizi's Practical Mod 1.4.1 —— 一键重建
#
# 用法（在 ports 目录里）：
#   pwsh -File rebuild-all.ps1
#   pwsh -File rebuild-all.ps1 -Only 26.3-fabric,1.21.11-neoforge
#   pwsh -File rebuild-all.ps1 -McHome "D:\.minecraft"

param(
    [string]$McHome = (Join-Path $env:APPDATA '.minecraft'),
    [string[]]$Only = @(),
    [string]$OutDir,
    [switch]$KeepBuild
)

$ErrorActionPreference = 'Stop'
$ports = $PSScriptRoot
if (-not $OutDir) { $OutDir = Join-Path $ports 'dist' }
New-Item -ItemType Directory -Force -Path $OutDir | Out-Null

$jdk = @{
    17 = 'C:\Program Files\Java\jdk-17'
    21 = 'C:\Program Files\Java\jdk-21.0.11'
    25 = 'C:\Program Files\Java\jdk-25.0.5.0.2'
}

$fabric = @(
    @{ Name = '1.20.1-fabric';  Jdk = 21 },
    @{ Name = '1.20.4-fabric';  Jdk = 21 },
    @{ Name = '1.21.1-fabric';  Jdk = 21 },
    @{ Name = '1.21.11-fabric'; Jdk = 21 },
    @{ Name = '26.1-fabric';    Jdk = 25 },
    @{ Name = '26.2-fabric';    Jdk = 25 },
    @{ Name = '26.2.1-fabric';  Jdk = 25 },
    @{ Name = '26.3-fabric';    Jdk = 25 }
)

# NeoForge：脚本名 + 显式参数（默认值对 26.1 / 26.2.1 不一定正确，这里写死）
$neoforge = @(
    @{ Name = '26.1-neoforge';   Script = 'build-nf.ps1';         Args = @('-VanillaVersion','26.1','-NeoForgeVersion','26.1.2.130','-OutName','xiaolizi-practical-mod-1.4.1-mc26.1.jar') },
    @{ Name = '26.2-neoforge';   Script = 'build-nf.ps1';         Args = @('-VanillaVersion','26.2','-NeoForgeVersion','26.2.0.95','-OutName','xiaolizi-practical-mod-1.4.1-mc26.2.jar') },
    @{ Name = '26.2.1-neoforge'; Script = 'build-nf.ps1';         Args = @('-VanillaVersion','26.2','-NeoForgeVersion','26.2.0.95','-OutName','xiaolizi-practical-mod-1.4.1-mc26.2.1.jar') },
    @{ Name = '26.3-neoforge';   Script = 'build.ps1';            Args = @('-Version','26.3-NeoForge_26.3.0.103') },
    @{ Name = '1.21.11-neoforge'; Script = 'build-nf-1.21.11.ps1'; Args = @('-OutName','xiaolizi-practical-mod-1.4.1-mc1.21.11-neoforge.jar') }
)

function Test-Selected([string]$name) {
    if ($Only.Count -eq 0) { return $true }
    return ($Only -contains $name)
}

$ok = @(); $bad = @()

foreach ($p in $fabric) {
    if (-not (Test-Selected $p.Name)) { continue }
    $dir = Join-Path $ports $p.Name
    Write-Host "== $($p.Name) (JDK $($p.Jdk))" -ForegroundColor Cyan
    $env:JAVA_HOME = $jdk[$p.Jdk]
    Push-Location $dir
    try {
        # --no-daemon + 限堆：本机页面文件小、常驻 Minecraft 时，默认守护进程会 mmap 失败（errno=1455）
        $out = & (Join-Path $dir 'gradlew.bat') build --no-daemon --console=plain '-Dorg.gradle.jvmargs=-Xmx1536m -XX:MaxMetaspaceSize=512m' 2>&1
        $code = $LASTEXITCODE
        $out | Out-File -FilePath (Join-Path $ports "build-$($p.Name).log") -Encoding utf8
        $out | Select-Object -Last 6 | ForEach-Object { "   $_" }
        if ($code -ne 0) { throw "gradlew 退出码 $code（详见 build-$($p.Name).log）" }
        $jar = Get-ChildItem -LiteralPath (Join-Path $dir 'build\libs') -Filter '*.jar' |
               Where-Object { $_.Name -notlike '*sources*' } | Select-Object -First 1
        if (-not $jar) { throw '没找到产物 jar' }
        Copy-Item -LiteralPath $jar.FullName -Destination (Join-Path $OutDir "Companion-1.4.1-mc$($p.Name.Replace('-fabric',''))-fabric.jar") -Force
        $ok += $p.Name
    } catch {
        Write-Host "   失败：$($_.Exception.Message)" -ForegroundColor Red
        $bad += $p.Name
    } finally {
        Pop-Location
    }
}

foreach ($p in $neoforge) {
    if (-not (Test-Selected $p.Name)) { continue }
    $dir = Join-Path $ports $p.Name
    Write-Host "== $($p.Name) (NeoForge 离线)" -ForegroundColor Cyan
    $env:JAVA_HOME = $jdk[25]
    Push-Location $dir
    try {
        $script = Join-Path $dir $p.Script
        $argv = @('-File', $script, '-McHome', $McHome) + $p.Args
        if ($p.Script -eq 'build-nf-1.21.11.ps1') {
            # 需要一个 1.21.11 命名映射 jar：先跑 1.21.11-fabric 的 Gradle 构建即可生成
            $merged = Get-ChildItem -LiteralPath (Join-Path $env:USERPROFILE '.gradle\caches\fabric-loom\minecraftMaven\net\minecraft\minecraft-merged') -Recurse -Filter '*.jar' -ErrorAction SilentlyContinue |
                      Where-Object { $_.FullName -match '1\.21\.11' -and $_.Name -notlike '*sources*' } | Select-Object -First 1
            if (-not $merged) { throw '缺少 1.21.11 命名映射 jar，请先构建 1.21.11-fabric' }
            $argv += @('-MinecraftJar', $merged.FullName)
        }
        & pwsh @argv 2>&1 | Select-Object -Last 4 | ForEach-Object { "   $_" }
        if ($LASTEXITCODE -ne 0) { throw "脚本退出码 $LASTEXITCODE" }
        $name = if ($p.Name -eq '26.3-neoforge') { 'xiaolizi-practical-mod-1.4.1-mc26.3.jar' } else { $p.Args[1] }
        $jar = Get-ChildItem -LiteralPath $dir -Recurse -Filter $name -File -ErrorAction SilentlyContinue | Select-Object -First 1
        if (-not $jar) { $jar = Get-ChildItem -LiteralPath $dir -Recurse -Filter '*.jar' -File -ErrorAction SilentlyContinue |
                        Where-Object { $_.Name -like 'xiaolizi-companion*' } | Select-Object -First 1 }
        if (-not $jar) { throw "没找到产物 jar（期望 $name）" }
        Copy-Item -LiteralPath $jar.FullName -Destination (Join-Path $OutDir "Companion-1.4.1-mc$($p.Name.Replace('-neoforge',''))-neoforge.jar") -Force
        $ok += $p.Name
    } catch {
        Write-Host "   失败：$($_.Exception.Message)" -ForegroundColor Red
        $bad += $p.Name
    } finally {
        Pop-Location
    }
}

Write-Host ''
Write-Host "成功 $($ok.Count)：$($ok -join ', ')"
if ($bad.Count) {
    Write-Host "失败 $($bad.Count)：$($bad -join ', ')" -ForegroundColor Red
}
Write-Host "产物目录：$OutDir"

if (-not $KeepBuild) {
    Add-Type -AssemblyName Microsoft.VisualBasic
    $cleaned = 0
    foreach ($name in ($fabric + $neoforge | ForEach-Object { $_.Name })) {
        if ($ok -notcontains $name) { continue }
        foreach ($sub in @('build', '.gradle', '_nf_classes', '_nf_cache_local')) {
            $d = Join-Path (Join-Path $ports $name) $sub
            if (Test-Path -LiteralPath $d) {
                [Microsoft.VisualBasic.FileIO.FileSystem]::DeleteDirectory($d, 'OnlyErrorDialogs', 'SendToRecycleBin')
                $cleaned++
            }
        }
    }
    Write-Host "已清掉 $cleaned 个中间目录（进回收站，可还原）" -ForegroundColor DarkGray
}

if ($bad.Count) { exit 1 }
