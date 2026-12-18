param(
    [string]$MinecraftJar = 'C:\Users\Administrator\.gradle\caches\fabric-loom\minecraftMaven\net\minecraft\minecraft-merged\1.21.1-loom.mappings.1_21_1.layered+hash.2198-v2\minecraft-merged-1.21.1-loom.mappings.1_21_1.layered+hash.2198-v2.jar',
    [string]$UniversalJar = 'C:\Users\Administrator\.mcreator\gradle\caches\modules-2\files-2.1\net.neoforged\neoforge\21.1.232\6784d4ece52919fe0920fe8b3d5925e72f4ecf9d\neoforge-21.1.232-universal.jar',
    [string]$McCreatorCache = 'C:\Users\Administrator\.mcreator\gradle\caches',
    [string]$VanillaVersion = '1.21.1',
    [string]$NeoForgeVersion = '21.1.232',
    [string]$OutName = 'xiaolizi-practical-mod-1.4.1-mc1.21.1.jar'
)

$ErrorActionPreference = 'Stop'
$here = $PSScriptRoot

$javaHome = if ($env:JAVA_HOME) { $env:JAVA_HOME } else { 'C:\Program Files\Java\jdk-25.0.5.0.2' }
$javac = Join-Path $javaHome 'bin\javac.exe'
$jarTool = Join-Path $javaHome 'bin\jar.exe'

if (-not (Test-Path -LiteralPath $MinecraftJar)) { throw "找不到 1.21.1 的 mojmap jar：$MinecraftJar" }
if (-not (Test-Path -LiteralPath $UniversalJar)) { throw "找不到 NeoForge universal：$UniversalJar" }

$cp = New-Object System.Collections.Generic.List[string]
$cp.Add($MinecraftJar)
$cp.Add($UniversalJar)

# NeoForge 21.1.232 的依赖（fancymodloader / bus / accesstransformers / srgutils / JarJar / mixin 等）
if (Test-Path -LiteralPath $McCreatorCache) {
    Get-ChildItem -LiteralPath $McCreatorCache -Recurse -Filter *.jar -ErrorAction SilentlyContinue |
        Where-Object { $_.FullName -notmatch 'forge_gradle' -and $_.Name -notmatch '-sources|-javadoc' } |
        ForEach-Object { $cp.Add($_.FullName) }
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
Write-Host "[build] MC $VanillaVersion / NeoForge $NeoForgeVersion，源文件 $($sources.Count) 个，classpath $($cp.Count) 项"

$argsFile = Join-Path $here 'build\javac-args.txt'
# javac @argfile 会把反斜杠当转义符，路径必须全部转成正斜杠，否则 classpath 被吃掉
$head = @('-encoding', 'UTF-8', '-proc:none', '-nowarn', '-Xmaxerrs', '4000', '--release', '21', '-d', ('"' + ($classes -replace '\\','/') + '"'), '-cp', ('"' + (($cp -join ';') -replace '\\','/') + '"'))
$body = foreach ($s in $sources) { '"' + ($s -replace '\\', '/') + '"' }
$utf8NoBom = New-Object System.Text.UTF8Encoding -ArgumentList $false
[System.IO.File]::WriteAllText($argsFile, ($head + $body), $utf8NoBom)
$outLog = Join-Path $here 'build\javac-out.log'
$errLog = Join-Path $here 'build\javac-err.log'
$proc = Start-Process -FilePath $javac -ArgumentList @(('"@' + $argsFile + '"'), '-J-Duser.language=en', '-J-Duser.country=US') -Wait -NoNewWindow -PassThru -RedirectStandardOutput $outLog -RedirectStandardError $errLog
if ($proc.ExitCode -ne 0) { throw "javac 失败（退出码 $($proc.ExitCode)），诊断见 $errLog" }

Copy-Item -Path @((Join-Path $here 'src\main\resources\*'), (Join-Path $here '..\nf-121x-shared\src\main\resources\*')) -Destination $classes -Recurse -Force
foreach ($lj in $libJars) {
    $package = if ([System.IO.Path]::GetFileName($lj).StartsWith('jlayer-')) { 'javazoom' } elseif ([System.IO.Path]::GetFileName($lj).StartsWith('jcodec')) { 'org' } else { $null }
    if ($package) { Push-Location $classes; try { & $jarTool --extract --file $lj $package } finally { Pop-Location } }
}

$outJar = Join-Path $here "build\$OutName"
if (Test-Path -LiteralPath $outJar) { Remove-Item -LiteralPath $outJar -Force }
& $jarTool --create --file $outJar -C $classes .
Write-Host "[build] 产物：$outJar"
