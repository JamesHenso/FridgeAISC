# Compare F06 UI: baseline (left) | v1 (right), side by side.
Add-Type -AssemblyName System.Drawing

$uiDir = $PSScriptRoot
$outDir = Join-Path $uiDir 'compare'
New-Item -ItemType Directory -Force $outDir | Out-Null

$pairs = @(
    @{ Name = 'content_all'; Base = 'baseline\content_all.png'; New = 'v1\content_all.png' }
    @{ Name = 'content_shared'; Base = 'baseline\content_shared.png'; New = 'v1\content_shared.png' }
    @{ Name = 'empty'; Base = 'baseline\empty.png'; New = 'v1\empty.png' }
    @{ Name = 'loading'; Base = 'baseline\loading.png'; New = 'v1\loading.png' }
    @{ Name = 'error'; Base = 'baseline\error.png'; New = 'v1\error.png' }
)

$font = New-Object System.Drawing.Font('Segoe UI', 28, [System.Drawing.FontStyle]::Bold)
$brushText = [System.Drawing.Brushes]::Black
$brushBg = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::White)

foreach ($p in $pairs) {
    $basePath = Join-Path $uiDir $p.Base
    $newPath = Join-Path $uiDir $p.New
    if (-not (Test-Path $basePath) -or -not (Test-Path $newPath)) {
        Write-Warning "Missing input for $($p.Name)"
        continue
    }
    $imgBase = [System.Drawing.Image]::FromFile($basePath)
    $imgNew = [System.Drawing.Image]::FromFile($newPath)
    $w = $imgBase.Width + $imgNew.Width + 16
    $h = [Math]::Max($imgBase.Height, $imgNew.Height) + 64
    $canvas = New-Object System.Drawing.Bitmap($w, $h)
    $g = [System.Drawing.Graphics]::FromImage($canvas)
    $g.Clear([System.Drawing.Color]::White)
    $g.DrawString('Baseline', $font, $brushText, 8, 8)
    $g.DrawString('v1', $font, $brushText, ($imgBase.Width + 16), 8)
    $g.DrawImage($imgBase, 0, 64)
    $g.DrawImage($imgNew, ($imgBase.Width + 16), 64)
    $outPath = Join-Path $outDir ($p.Name + '.png')
    $canvas.Save($outPath, [System.Drawing.Imaging.ImageFormat]::Png)
    $g.Dispose(); $canvas.Dispose(); $imgBase.Dispose(); $imgNew.Dispose()
    Write-Output "Wrote $outPath"
}
$font.Dispose(); $brushBg.Dispose()
