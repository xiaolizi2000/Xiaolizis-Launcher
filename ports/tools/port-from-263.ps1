<#
  把 26.3 NeoForge 基线里的类搬到旧硬盘（1.21.11 / 1.21.1 NeoForge）。

  用法：
    .\port-from-263.ps1 -Target 1.21.11-neoforge -Files ClockScreen.java,ClockToast.java

  做的事：
    1. 先在 26.3-neoforge\src 找文件，找不到再去 nf-26x-shared\src 找；
    2. 按旧端口的 API 差异做机械替换（包名、Identifier、setScreenAndShow 等）；
    3. 写到目标端口的 src\main\java 下同名相对路径。
#>
param(
    [Parameter(Mandatory = $true)][string]$Target,
    [Parameter(Mandatory = $true)][string[]]$Files
)

$ErrorActionPreference = 'Stop'
$ports = Split-Path -Parent $PSScriptRoot
$targetRoot = Join-Path $ports $Target

$searchRoots = @(
    (Join-Path $ports '26.3-neoforge\src\main\java'),
    (Join-Path $ports 'nf-26x-shared\src\main\java')
)

foreach ($name in $Files) {
    $src = $null
    $rel = $null
    foreach ($root in $searchRoots) {
        $hit = Get-ChildItem -LiteralPath $root -Recurse -Filter $name -ErrorAction SilentlyContinue | Select-Object -First 1
        if ($hit) {
            $src = $hit.FullName
            $rel = $hit.FullName.Substring($root.Length + 1)
            break
        }
    }
    if (-not $src) { Write-Host "  [skip] $name 在基线里没找到"; continue }

    $text = Get-Content -LiteralPath $src -Raw

    # —— 26.x → 1.21.x 机械替换 ——
    # 1) 26.x 的 GuiGraphicsExtractor 在旧端口由 compat 垫片提供
    $text = $text.Replace('net.minecraft.client.gui.GuiGraphicsExtractor', 'com.xiaolizi.companion.compat.GuiGraphicsExtractor')
    # 2) 26.x 把 ResourceLocation 改名为 Identifier
    $text = $text.Replace('net.minecraft.resources.Identifier', 'net.minecraft.resources.ResourceLocation')
    $text = [regex]::Replace($text, '(?<![\w.])Identifier(?=[\s.(;,)])', 'ResourceLocation')
    # 3) 26.x 的 setScreenAndShow 在 1.21.x 是 setScreen
    $text = $text.Replace('setScreenAndShow(', 'setScreen(')

    $dstPath = Join-Path (Join-Path $targetRoot 'src\main\java') $rel
    $dstDir = Split-Path -Parent $dstPath
    if (-not (Test-Path -LiteralPath $dstDir)) { New-Item -ItemType Directory -Force -Path $dstDir | Out-Null }
    Set-Content -LiteralPath $dstPath -Value $text -NoNewline -Encoding utf8
    Write-Host "  [ok] $name -> $Target"
}
