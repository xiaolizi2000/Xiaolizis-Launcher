param(
    [string]$McHome = (Join-Path $env:APPDATA '.minecraft'),
    [string]$VanillaVersion = '26.2',
    [string]$NeoForgeVersion = '26.2.0.95',
    [string]$UniversalJar,
    [string]$OutName = 'xiaolizi-practical-mod-1.4.1-mc26.2.1.jar'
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
if (-not (Test-Path -LiteralPath $javac)) { throw "找不到 javac：$javac（需要 JDK 25）" }

$cp = New-Object System.Collections.Generic.List[string]
$cp.Add($verJar)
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
foreach ($sub in @("net\neoforged\fancymodloader","net\neoforged\bus","net\fabricmc\sponge-mixin","io\github\llamalad7","net\neoforged\coremods","net\neoforged\mergetool","cpw\mods","net\minecraftforge","org\spongepowered")) {
    $d = Join-Path $McHome "libraries\$sub"
    if (Test-Path -LiteralPath $d) { Get-ChildItem -LiteralPath $d -Recurse -Filter *.jar | ForEach-Object { $cp.Add($_.FullName) } }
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

$sources = Get-ChildItem -LiteralPath @((Join-Path $here 'src\main\java'), (Join-Path $here '..\nf-26x-shared\src\main\java')) -Recurse -Filter *.java | ForEach-Object { $_.FullName }
$argFile = Join-Path $here 'build\javac.args'
$sb = New-Object System.Text.StringBuilder
[void]$sb.AppendLine('-encoding')
[void]$sb.AppendLine('UTF-8')
[void]$sb.AppendLine('-proc:none')
[void]$sb.AppendLine('-nowarn')
[void]$sb.AppendLine('-d')
[void]$sb.AppendLine('"' + ($classes -replace '\\', '/') + '"')
[void]$sb.AppendLine('-cp')
[void]$sb.AppendLine('"' + (($cp -join ';') -replace '\\', '/') + '"')
foreach ($source in $sources) {
    [void]$sb.AppendLine('"' + ($source -replace '\\', '/') + '"')
}
$utf8NoBom = New-Object System.Text.UTF8Encoding -ArgumentList $false
[System.IO.File]::WriteAllText($argFile, $sb.ToString(), $utf8NoBom)

Write-Host "[build] $VanillaVersion / NeoForge $NeoForgeVersion，源文件 $($sources.Count) 个，classpath $($cp.Count) 项（argfile）"
& $javac "@$argFile"
if ($LASTEXITCODE -ne 0) { throw "javac 失败（退出码 $LASTEXITCODE）" }

Copy-Item -Path @((Join-Path $here 'src\main\resources\*'), (Join-Path $here '..\nf-26x-shared\src\main\resources\*')) -Destination $classes -Recurse -Force
foreach ($lj in $libJars) {
    $package = if ([System.IO.Path]::GetFileName($lj).StartsWith('jlayer-')) { 'javazoom' } elseif ([System.IO.Path]::GetFileName($lj).StartsWith('jcodec')) { 'org' } else { $null }
    if ($package) { & $jarTool --extract --file $lj -C $classes $package }
}

$outJar = Join-Path $here "build\$OutName"
if (Test-Path -LiteralPath $outJar) { Remove-Item -LiteralPath $outJar -Force }
& $jarTool --create --file $outJar -C $classes .
Write-Host "[build] 产物：$outJar"
