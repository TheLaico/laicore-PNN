# Reconstruye todo el pipeline del Frailejón IA:
#   modelo + texturas -> rig + animaciones -> .blend + .glb -> verificación -> previews
param(
    [string]$Blender = "C:\Program Files\Blender Foundation\Blender 5.3\blender.exe"
)
$ErrorActionPreference = "Continue"   # Blender escribe avisos en stderr; se comprueba $LASTEXITCODE
$dir = Join-Path $PSScriptRoot "blender"

& $Blender -b --factory-startup -P (Join-Path $dir "frailejon_rig.py")
if ($LASTEXITCODE -ne 0) { throw "Falló frailejon_rig.py" }
& $Blender -b --factory-startup -P (Join-Path $dir "frailejon_verify.py")
if ($LASTEXITCODE -ne 0) { throw "Falló frailejon_verify.py" }
& $Blender -b --factory-startup -P (Join-Path $dir "frailejon_clipcheck.py")
if ($LASTEXITCODE -ne 0) { throw "Falló frailejon_clipcheck.py" }
& $Blender -b --factory-startup -P (Join-Path $dir "frailejon_preview.py")
if ($LASTEXITCODE -ne 0) { throw "Falló frailejon_preview.py" }
Write-Host "Listo. Ver exports\metrics.json y previews\"
