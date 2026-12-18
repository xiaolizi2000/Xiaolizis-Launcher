# Modrinth 批量上传脚本（Xiaolizi's Practical Mod 1.4.1）
# 用法：
#   $env:MODRINTH_TOKEN = 'mrp_xxx'          # 在 https://modrinth.com/settings/personal-access-tokens 生成
#   .\modrinth-publish.ps1 -Project 'your-project-slug-or-id'
# 可选：
#   -Include2621        一并上传 26.2.1 两个包（Modrinth 无 26.2.1，会登记为 26.2）
#   -Only '26.3'        只传某个 MC 版本
#   -SkipExisting       已存在同 version_number 的版本时跳过

param(
    [Parameter(Mandatory = $true)][string]$Project,
    [string]$Token = $env:MODRINTH_TOKEN,
    [switch]$Include2621,
    [string]$Only,
    [switch]$SkipExisting
)

$ErrorActionPreference = 'Stop'
$dist = Join-Path $PSScriptRoot 'dist'
if (-not (Test-Path $dist)) { $dist = Join-Path 'C:\Users\Administrator\Desktop\Xiaolizis Launcher v1.4.1\ports' 'dist' }
if (-not $Token) { throw '缺少 Token：请设置 $env:MODRINTH_TOKEN' }
if (-not (Test-Path $dist)) { throw "找不到 dist 目录：$dist" }

$api = 'https://api.modrinth.com/v2'
$ua = 'xiaolizi2000/Xiaolizi-s-Practical-Mod/1.4.1 (github.com/xiaolizi2000)'
$headers = @{ Authorization = $Token; 'User-Agent' = $ua }

$changelogPath = Join-Path (Split-Path $dist -Parent) 'Changelog v1.4.1.md'
$changelog = if (Test-Path $changelogPath) { Get-Content -LiteralPath $changelogPath -Raw } else { '见 GitHub Release v1.4.1' }
# Modrinth 正文上限 5000 字符，超出截断
if ($changelog.Length -gt 4800) { $changelog = $changelog.Substring(0, 4800) + "`n`n（完整变更见 GitHub Release）" }

function Convert-Jar([string]$name) {
    if ($name -notmatch '^xiaolizi-practical-mod-1\.4\.1-mc(\d+\.\d+(?:\.\d+)?)(-fabric)?\.jar$') { return $null }
    $mc = $matches[1]
    $loader = if ($matches[2]) { 'fabric' } else { 'neoforge' }
    return [pscustomobject]@{ File = $name; Mc = $mc; Loader = $loader; Loaders = @($loader) }
}

$list = Get-ChildItem $dist -Filter *.jar | Sort-Object Name | ForEach-Object { Convert-Jar $_.Name } | Where-Object { $_ }
$list = $list | Where-Object { $_.Mc -ne '26.2.1' -or $Include2621 }
if ($Only) { $list = $list | Where-Object { $_.Mc -eq $Only } }
"待上传 $($list.Count) 个版本条目"

$existing = @()
if ($SkipExisting) {
    try {
        $existing = (Invoke-RestMethod "$api/project/$Project/version" -Headers $headers).version_number
        "已存在版本 $($existing.Count) 条"
    } catch { "读取已有版本失败：$($_.Exception.Message)" }
}

$ok = 0; $fail = @()
foreach ($v in $list) {
    $verNum = "1.4.1-$($v.Mc)-$($v.Loader)"
    $displayName = "Xiaolizi's Practical Mod 1.4.1 · MC $($v.Mc) · $($v.Loader)"
    if ($SkipExisting -and $existing -contains $verNum) { "跳过已存在：$verNum"; continue }

    $gv = if ($v.Mc -eq '26.2.1') { '26.2' } else { $v.Mc }
    $payload = @{
        name            = $displayName
        version_number  = $verNum
        changelog       = $changelog
        dependencies    = @()
        game_versions   = @($gv)
        version_type    = 'release'
        loaders         = @($v.Loader)
        featured        = $false
        status          = 'listed'
        project_id      = $Project
        file_parts      = @('file')
        primary_file    = 'file'
    } | ConvertTo-Json -Depth 6 -Compress
    $tmp = Join-Path $env:TEMP "mr-$($v.File).json"
    [IO.File]::WriteAllText($tmp, $payload, (New-Object Text.UTF8Encoding($false)))

    $jar = Join-Path $dist $v.File
    $mb = [math]::Round((Get-Item $jar).Length / 1MB, 2)
    $sw = [Diagnostics.Stopwatch]::StartNew()
    Write-Host ("上传 {0}（{1} MB）…" -f $v.File, $mb) -NoNewline
    $out = curl.exe -sS --ssl-no-revoke --retry 3 --retry-delay 5 --max-time 1800 `
        -X POST "$api/version" `
        -H "Authorization: $Token" -H "User-Agent: $ua" `
        -F "data=@$tmp;type=application/json" `
        -F "file=@$jar;type=application/java-archive" 2>&1
    $sw.Stop()
    Remove-Item $tmp -Force -ErrorAction SilentlyContinue

    if ($LASTEXITCODE -eq 0 -and ($out -match '"id"')) {
        $sec = [math]::Round($sw.Elapsed.TotalSeconds, 1)
        $rate = if ($sec -gt 0) { [math]::Round($mb / $sec * 1024, 0) } else { 0 }
        Write-Host ("  成功  {0}s  {1} KB/s" -f $sec, $rate)
        $ok++
    } else {
        Write-Host "  失败"
        Write-Host ("  " + ($out -join ' '))
        $fail += $v.File
    }
}

"完成：成功 $ok / 共 $($list.Count)"
if ($fail.Count -gt 0) { "失败文件：`n" + ($fail -join "`n") }
