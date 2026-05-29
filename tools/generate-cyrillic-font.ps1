# =============================================================================
# Cyrillic font extender for Towns
# =============================================================================
# Generates an extended bitmap font (cantarell_17_full.png + .fnt) that adds
# Cyrillic glyphs (U+0401, U+0451, U+0410..U+044F) to the original 256x256
# Latin atlas. The output is a 256x512 atlas: original glyphs occupy the top
# half (pixel-perfect copy), Cyrillic glyphs are rendered into the bottom
# half using a Windows TTF font (default: Arial).
#
# Requires the engine patch that reads scaleW/scaleH from the .fnt header
# (UtilFont.parseCommon).
#
# Usage:
#   pwsh tools\generate-cyrillic-font.ps1                          # Arial (installed)
#   pwsh tools\generate-cyrillic-font.ps1 -FontFamily 'Segoe UI'
#   pwsh tools\generate-cyrillic-font.ps1 -FontFile path\to\Cantarell.ttf
#
# If neither -FontFile nor an installed -FontFamily is specified, the script
# auto-downloads the official Cantarell TTF from the GNOME GitLab mirror so
# Cyrillic glyphs match the Latin atlas style.
# =============================================================================

[CmdletBinding()]
param(
    [string]$BaseName   = 'cantarell_17',
    [string]$FontFamily = '',
    [string]$FontFile   = '',
    [int]   $FontSize   = 16
)

$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing

# --- Resolve font: file > installed family > auto-download Cantarell --------
if (-not $FontFile -and -not $FontFamily) {
    $cacheDir = Join-Path $PSScriptRoot '.fontcache'
    if (-not (Test-Path $cacheDir)) { New-Item -ItemType Directory -Path $cacheDir | Out-Null }
    $FontFile = Join-Path $cacheDir 'Cantarell-Regular.ttf'
    if (-not (Test-Path $FontFile)) {
        $url = 'https://raw.githubusercontent.com/google/fonts/main/ofl/cantarell/Cantarell-Regular.ttf'
        Write-Host "Downloading Cantarell font: $url" -ForegroundColor DarkGray
        try {
            Invoke-WebRequest -Uri $url -OutFile $FontFile -UseBasicParsing -UserAgent 'Mozilla/5.0 towns-font-tool'
        } catch {
            Write-Warning "Download failed ($_). Falling back to Arial."
            $FontFile = ''
            $FontFamily = 'Arial'
        }
    }
}
if (-not $FontFamily -and -not $FontFile) { $FontFamily = 'Arial' }

$repoRoot = Split-Path $PSScriptRoot -Parent
$srcPng   = Join-Path $repoRoot "src\data\graphics\$BaseName.png"
$srcFnt   = Join-Path $repoRoot "src\data\fonts\$BaseName.fnt"
$outPng   = Join-Path $repoRoot "src\data\graphics\${BaseName}_full.png"
$outFnt   = Join-Path $repoRoot "src\data\fonts\${BaseName}_full.fnt"

if (-not (Test-Path $srcPng)) { throw "Source PNG not found: $srcPng" }
if (-not (Test-Path $srcFnt)) { throw "Source FNT not found: $srcFnt" }

Write-Host "Source PNG: $srcPng" -ForegroundColor DarkGray
Write-Host "Source FNT: $srcFnt" -ForegroundColor DarkGray

# --- Load original PNG -------------------------------------------------------
$orig = [System.Drawing.Image]::FromFile($srcPng)
if ($orig.Width -ne 256 -or $orig.Height -ne 256) {
    $orig.Dispose()
    throw "Expected 256x256 source PNG, got $($orig.Width)x$($orig.Height)"
}

# --- Build new 256x512 atlas -------------------------------------------------
$newW = 256
$newH = 512
$bmp  = New-Object System.Drawing.Bitmap $newW, $newH, ([System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
$g    = [System.Drawing.Graphics]::FromImage($bmp)
$g.Clear([System.Drawing.Color]::Transparent)
$g.DrawImage($orig, 0, 0, 256, 256)
$orig.Dispose()

$g.TextRenderingHint = [System.Drawing.Text.TextRenderingHint]::AntiAlias
$g.SmoothingMode     = [System.Drawing.Drawing2D.SmoothingMode]::HighQuality

if ($FontFile) {
    if (-not (Test-Path $FontFile)) { throw "Font file not found: $FontFile" }
    $pfc = New-Object System.Drawing.Text.PrivateFontCollection
    $pfc.AddFontFile($FontFile)
    $family = $pfc.Families[0]
    $FontFamily = $family.Name
    $font = New-Object System.Drawing.Font $family, $FontSize, ([System.Drawing.FontStyle]::Regular), ([System.Drawing.GraphicsUnit]::Pixel)
    Write-Host "Font:       $FontFamily $FontSize px (from $FontFile)" -ForegroundColor DarkGray
} else {
    $font  = New-Object System.Drawing.Font $FontFamily, $FontSize, ([System.Drawing.FontStyle]::Regular), ([System.Drawing.GraphicsUnit]::Pixel)
    Write-Host "Font:       $FontFamily $FontSize px" -ForegroundColor DarkGray
}
$brush = [System.Drawing.Brushes]::White

# Compute the chosen font's ascent in pixels at the requested size. We need
# this so the new glyphs sit on the SAME baseline as the original Latin atlas
# (whose `base` value is 17 in the .fnt header).
$emHeight    = $font.FontFamily.GetEmHeight([System.Drawing.FontStyle]::Regular)
$cellAscent  = $font.FontFamily.GetCellAscent([System.Drawing.FontStyle]::Regular)
$ascentPx    = [int][Math]::Round($FontSize * $cellAscent / $emHeight)
Write-Host "Ascent: $ascentPx px (base=17, baselineDelta=$($ascentPx - 17))" -ForegroundColor DarkGray

# --- Cyrillic glyph IDs ------------------------------------------------------
$ids = @(0x0401, 0x0451)            # Ё ё
$ids += @(0x0410..0x044F)            # А..я

# --- Pack glyphs left-to-right, wrapping at width ---------------------------
$pad     = 1
$rowH    = 22
$startY  = 260                       # 4 px gap below the original 256 region
$x       = $pad
$y       = $startY

# Original font baseline: 17px from the top of the line box.
$base = 17

$newCharLines = New-Object System.Collections.Generic.List[string]

foreach ($id in $ids) {
    $s = [string][char]$id

    # Tight bounds via GraphicsPath
    $path = New-Object System.Drawing.Drawing2D.GraphicsPath
    $fmt  = [System.Drawing.StringFormat]::GenericTypographic
    $path.AddString(
        $s, $font.FontFamily, [int]$font.Style, $font.Size,
        ([System.Drawing.PointF]::new(0, 0)), $fmt)
    $bounds = $path.GetBounds()
    $path.Dispose()

    $w = [int][Math]::Ceiling($bounds.Width)  + 1
    $h = [int][Math]::Ceiling($bounds.Height) + 1
    if ($w -lt 1) { $w = 1 }
    if ($h -lt 1) { $h = 1 }

    if (($x + $w + $pad) -gt $newW) {
        $x = $pad
        $y += $rowH
    }
    if (($y + $h + $pad) -gt $newH) {
        $g.Dispose(); $bmp.Dispose(); $font.Dispose()
        throw "Atlas full at glyph U+$([Convert]::ToString($id,16)). Increase texture height."
    }

    # Render the glyph; offset draw origin so the bounds box lands at (x, y)
    $g.DrawString($s, $font, $brush, ($x - $bounds.X), ($y - $bounds.Y))

    $xoffset  = 0
    # Place the glyph so its baseline matches the Latin atlas baseline (17).
    # bounds.Y is the offset from the layout origin (top of EM box) to the
    # top of the actual rendered pixels. The baseline sits at $ascentPx
    # below the EM top, so to line our baseline up with the Latin base=17,
    # the glyph top should land at: base - ascent + bounds.Y from the line top.
    $yoffset  = $base - $ascentPx + [int][Math]::Floor($bounds.Y)
    if ($yoffset -lt 0) { $yoffset = 0 }
    $xadvance = $w + 1

    $line = "char id={0,-4} x={1,-3} y={2,-3} width={3,-3} height={4,-3} xoffset={5,-3} yoffset={6,-3} xadvance={7,-3} page=0  chnl=15" -f `
            $id, $x, $y, $w, $h, $xoffset, $yoffset, $xadvance
    $newCharLines.Add($line) | Out-Null

    $x += $w + $pad
}

$g.Dispose()
$font.Dispose()

# --- Save new PNG ------------------------------------------------------------
$bmp.Save($outPng, [System.Drawing.Imaging.ImageFormat]::Png)
$bmp.Dispose()

# --- Build new .fnt ----------------------------------------------------------
$origLines = Get-Content $srcFnt
$newLines  = New-Object System.Collections.Generic.List[string]
foreach ($line in $origLines) {
    if ($line -match '^common\s') {
        $line = $line -replace 'scaleH=\d+', "scaleH=$newH"
    } elseif ($line -match '^chars\s+count=(\d+)') {
        $newCount = [int]$Matches[1] + $newCharLines.Count
        $line = "chars count=$newCount"
    }
    $newLines.Add($line) | Out-Null
}
foreach ($l in $newCharLines) { $newLines.Add($l) | Out-Null }

[System.IO.File]::WriteAllLines($outFnt, $newLines)

Write-Host ""
Write-Host "Generated:" -ForegroundColor Green
Write-Host "  $outPng (${newW}x${newH})"
Write-Host "  $outFnt (+$($newCharLines.Count) Cyrillic glyphs)"
Write-Host ""
Write-Host "To activate, edit src\graphics.ini:" -ForegroundColor Yellow
Write-Host "  TILESET_FONT_FILE = ${BaseName}_full.png"
Write-Host "  FONT_FILE = data/fonts/${BaseName}_full.fnt"
