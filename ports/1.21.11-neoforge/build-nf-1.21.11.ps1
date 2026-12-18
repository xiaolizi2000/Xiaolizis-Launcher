param(
    [string]$McHome = (Join-Path $env:APPDATA '.minecraft'),
    [string]$VanillaVersion = '1.21.11',
    [string]$NeoForgeVersion = '21.11.48',
    [string]$UniversalJar,
    [string]$MinecraftJar,
    [string]$OutName = 'xiaolizi-practical-mod-1.4.1-mc1.21.11.jar'
)

$ErrorActionPreference = 'Stop'
$here = $PSScriptRoot
$verDir = Join-Path $McHome "versions\$VanillaVersion"
$verJar = Join-Path $verDir "$VanillaVersion.jar"
$verJson = Join-Path $verDir "$VanillaVersion.json"
if (-not (Test-Path -LiteralPath $verJar)) { throw "找不到游戏 jar：$verJar" }
if (-not (Test-Path -LiteralPath $verJson)) { throw "找不到版本 json：$verJson" }

$javaHome = if ($env:JAVA_HOME) { $env:JAVA_HOME } else { 'C:\Program Files\Java\jdk-25.0.5.0.2' }
$javac = Join-Path $javaHome 'bin\javac.exe'
$jarTool = Join-Path $javaHome 'bin\jar.exe'

$cp = New-Object System.Collections.Generic.List[string]
# 1.21.11 的原版 jar 是混淆名，直接编译会全是 "package net.minecraft.* does not exist"。
# 优先用 _nf_cache 里预先 remap 好的 merged-clean 包。
if (-not $MinecraftJar) {
    $mergedClean = Join-Path (Split-Path -Parent $here) "_nf_cache\minecraft-merged-clean-$VanillaVersion.jar"
    if (Test-Path -LiteralPath $mergedClean) { $MinecraftJar = $mergedClean }
}
if ($MinecraftJar) { $cp.Add($MinecraftJar) } else { $cp.Add($verJar) }
$json = Get-Content -LiteralPath $verJson -Raw | ConvertFrom-Json
foreach ($lib in $json.libraries) {
    $rel = $null
    if ($lib.downloads -and $lib.downloads.artifact -and $lib.downloads.artifact.path) { $rel = $lib.downloads.artifact.path }
    if ($rel) {
        $lp = Join-Path $McHome ('libraries\' + ($rel -replace '/', '\'))
        if (Test-Path -LiteralPath $lp) { $cp.Add($lp) }
    }
}
if (-not $UniversalJar) {
    $UniversalJar = Join-Path (Split-Path -Parent $here) "_nf_cache\neoforge-$NeoForgeVersion-universal.jar"
}
if (-not (Test-Path -LiteralPath $UniversalJar)) { throw "找不到 NeoForge universal：$UniversalJar" }
$cp.Add($UniversalJar)
foreach ($sub in @("net\neoforged\fancymodloader","net\neoforged\bus","net\fabricmc\sponge-mixin","io\github\llamalad7","net\neoforged\coremods","net\neoforged\mergetool","cpw\mods","net\minecraftforge","org\spongepowered","com\electronwill","net\neoforged\accesstransformers","net\neoforged\srgutils")) {
    $d = Join-Path $McHome "libraries\$sub"
    if (Test-Path -LiteralPath $d) {
        $jars = Get-ChildItem -LiteralPath $d -Recurse -Filter *.jar
        if ($sub -eq "net\neoforged\fancymodloader") {
            # Use the FML generation paired with NeoForge 21.11; newer cached loaders
            # target a later Java release and cannot be loaded by --release 21.
            $jars = $jars | Where-Object { $_.Directory.Name -eq '10.0.36' }
        }
        $jars | ForEach-Object { $cp.Add($_.FullName) }
    }
}

# 1.21.11 没有可用的纯 mojmap 合并包，只能借用 fabric loom 的 named 包编译，
# 而那个包里的 MC 类被注入了 fabric api 的接口（Item implements FabricItem 之类），
# 编译时需要这些接口在 classpath 上，否则 javac 报 "cannot access FabricItem"。
# 这里只加进 classpath，不打包进产物。
$fabricApiDir = Join-Path (Split-Path -Parent $here) '_nf_cache\cp-1.21.11'
if (Test-Path -LiteralPath $fabricApiDir) {
    Get-ChildItem -LiteralPath $fabricApiDir -Filter *.jar | ForEach-Object { $cp.Add($_.FullName) }
}

$libDir = Join-Path $here 'libs'
$libJars = @()
if (Test-Path -LiteralPath $libDir) {
    $libJars = Get-ChildItem -LiteralPath $libDir -Filter *.jar | ForEach-Object { $_.FullName }
    foreach ($lj in $libJars) { $cp.Add($lj) }
}

$classes = Join-Path $here 'build\classes'
if (Test-Path -LiteralPath $classes) { Remove-Item -LiteralPath $classes -Recurse -Force -ErrorAction SilentlyContinue }
New-Item -ItemType Directory -Force -Path $classes | Out-Null

$sources = Get-ChildItem -LiteralPath @((Join-Path $here 'src\main\java'), (Join-Path $here '..\nf-121x-shared\src\main\java')) -Recurse -Filter *.java | ForEach-Object { $_.FullName }
Write-Host "[build] $VanillaVersion / NeoForge $NeoForgeVersion，源文件 $($sources.Count) 个，classpath $($cp.Count) 项"
$cp | Where-Object { $_ -match 'fancymodloader|loader' } | ForEach-Object { Write-Host "  cp: $_" }
$argsFile = Join-Path $env:TEMP 'xl1211-javac-args.txt'
# javac @argfile 会把反斜杠当转义符，路径必须全部转成正斜杠，否则 classpath 被吃掉
$head = @('-encoding', 'UTF-8', '-proc:none', '-nowarn', '-Xmaxerrs', '4000', '--release', '21', '-d', ('"' + ($classes -replace '\\','/') + '"'), '-cp', ('"' + (($cp -join ';') -replace '\\','/') + '"'))
$body = foreach ($s in $sources) { '"' + ($s -replace '\\', '/') + '"' }
$utf8NoBom = New-Object System.Text.UTF8Encoding -ArgumentList $false
[System.IO.File]::WriteAllText($argsFile, ($head + $body), $utf8NoBom)
$outLog = Join-Path $here 'build\javac-out.log'
$errLog = Join-Path $here 'build\javac-err.log'
$proc = Start-Process -FilePath $javac -ArgumentList @(('"@' + $argsFile + '"'), '-J-Duser.language=en', '-J-Duser.country=US') -Wait -NoNewWindow -PassThru -RedirectStandardOutput $outLog -RedirectStandardError $errLog
if ($null -ne $proc.ExitCode -and $proc.ExitCode -ne 0) { throw "javac 失败（退出码 $($proc.ExitCode)），诊断见 $errLog" }
if ((Get-Content -LiteralPath $errLog -Raw) -match '(?m)^\S+\.java:\d+: (error|错误)') { throw "javac 编译错误，诊断见 $errLog" }

Copy-Item -Path @((Join-Path $here 'src\main\resources\*'), (Join-Path $here '..\nf-121x-shared\src\main\resources\*')) -Destination $classes -Recurse -Force
foreach ($lj in $libJars) {
    $package = if ([System.IO.Path]::GetFileName($lj).StartsWith('jlayer-')) { 'javazoom' } elseif ([System.IO.Path]::GetFileName($lj).StartsWith('jcodec')) { 'org' } else { $null }
    if ($package) { Push-Location $classes; try { & $jarTool --extract --file $lj $package } finally { Pop-Location } }
}

$outJar = Join-Path $here "build\$OutName"
if (Test-Path -LiteralPath $outJar) { Remove-Item -LiteralPath $outJar -Force }
& $jarTool --create --file $outJar -C $classes .
Write-Host "[build] 产物：$outJar"
