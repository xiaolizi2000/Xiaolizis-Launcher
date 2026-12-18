Add-Type -AssemblyName System.Drawing

function New-IcoFromPng {
    param([string]$PngPath, [string]$IcoPath, [int[]]$Sizes = @(16, 24, 32, 48, 64, 128, 256))

    $src = [System.Drawing.Image]::FromFile($PngPath)
    $entries = New-Object System.Collections.ArrayList

    foreach ($s in $Sizes) {
        $bmp = New-Object System.Drawing.Bitmap($s, $s, [System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
        $g = [System.Drawing.Graphics]::FromImage($bmp)
        $g.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
        $g.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::HighQuality
        $g.PixelOffsetMode = [System.Drawing.Drawing2D.PixelOffsetMode]::HighQuality
        $g.Clear([System.Drawing.Color]::Transparent)
        $g.DrawImage($src, 0, 0, $s, $s)
        $g.Dispose()

        # 32bpp BGRA 像素，自下而上写入（DIB 约定）
        $ms = New-Object System.IO.MemoryStream
        $ms.Write([BitConverter]::GetBytes([int]40), 0, 4)          # biSize
        $ms.Write([BitConverter]::GetBytes([int]$s), 0, 4)          # biWidth
        $ms.Write([BitConverter]::GetBytes([int]($s * 2)), 0, 4)    # biHeight（含掩码）
        $ms.Write([BitConverter]::GetBytes([int16]1), 0, 2)         # biPlanes
        $ms.Write([BitConverter]::GetBytes([int16]32), 0, 2)        # biBitCount
        $ms.Write([BitConverter]::GetBytes([int]0), 0, 4)           # BI_RGB
        $ms.Write([BitConverter]::GetBytes([int]($s * $s * 4)), 0, 4) # 图像数据大小
        $ms.Write([BitConverter]::GetBytes([int]0), 0, 4)           # biXPelsPerMeter
        $ms.Write([BitConverter]::GetBytes([int]0), 0, 4)           # biYPelsPerMeter
        $ms.Write([BitConverter]::GetBytes([int]0), 0, 4)           # biClrUsed
        $ms.Write([BitConverter]::GetBytes([int]0), 0, 4)           # biClrImportant

        for ($y = $s - 1; $y -ge 0; $y--) {
            for ($x = 0; $x -lt $s; $x++) {
                $c = $bmp.GetPixel($x, $y)
                $ms.WriteByte($c.B); $ms.WriteByte($c.G); $ms.WriteByte($c.R); $ms.WriteByte($c.A)
            }
        }
        # AND 掩码：每行按 4 字节对齐
        $maskRow = [math]::Ceiling($s / 32) * 4
        for ($y = $s - 1; $y -ge 0; $y--) {
            $rowBytes = New-Object byte[] $maskRow
            for ($x = 0; $x -lt $s; $x++) {
                if ($bmp.GetPixel($x, $y).A -eq 0) {
                    $rowBytes[[math]::Floor($x / 8)] = $rowBytes[[math]::Floor($x / 8)] -bor (0x80 -shr ($x % 8))
                }
            }
            $ms.Write($rowBytes, 0, $maskRow)
        }
        $bmp.Dispose()

        [void]$entries.Add([pscustomobject]@{ Size = $s; Data = $ms.ToArray() })
    }
    $src.Dispose()

    # 写 ICO 容器
    $out = New-Object System.IO.MemoryStream
    $w = { param($v, $n) $bytes = switch ($n) { 2 { [BitConverter]::GetBytes([int16]$v) } 4 { [BitConverter]::GetBytes([int]$v) } }; $out.Write($bytes, 0, $bytes.Length) }
    & $w 0 2; & $w 1 2; & $w $entries.Count 2
    $offset = 6 + 16 * $entries.Count
    foreach ($e in $entries) {
        $dim = if ($e.Size -ge 256) { 0 } else { $e.Size }
        $out.WriteByte($dim); $out.WriteByte($dim); $out.WriteByte(0); $out.WriteByte(0)
        & $w 1 2; & $w 32 2
        & $w $e.Data.Length 4
        & $w $offset 4
        $offset += $e.Data.Length
    }
    foreach ($e in $entries) { $out.Write($e.Data, 0, $e.Data.Length) }
    [IO.File]::WriteAllBytes($IcoPath, $out.ToArray())
    $out.Dispose()
}

$root = 'C:\Users\Administrator\Desktop\Xiaolizis Launcher v1.4.1'
New-IcoFromPng -PngPath (Join-Path $root 'launcher.png') -IcoPath (Join-Path $root 'launcher.ico')
$b = [IO.File]::ReadAllBytes((Join-Path $root 'launcher.ico'))[0..5]
"新 ico 头部: " + (($b | ForEach-Object { $_.ToString('X2') }) -join ' ') + "（应为 00 00 01 00 ...）"
"大小: $((Get-Item (Join-Path $root 'launcher.ico')).Length) 字节"