#Requires -Version 7.4
<#
.SYNOPSIS
  Genera (una sola vez) el par de claves RSA para cifrar el archivo de pendientes.

.DESCRIPTION
  - publica.pem  → se queda en el PC del trabajo; con ella Protect-Pendientes.ps1 cifra.
  - privada.pem  → se importa en la app (Ajustes → Clave privada) en el celular y en el PC.
                   Después de importarla, guárdala fuera de OneDrive (p. ej. un gestor de
                   contraseñas) y bórrala de esta carpeta. Nunca la subas a OneDrive.

.EXAMPLE
  pwsh -File scripts\New-PendientesKeys.ps1
  pwsh -File scripts\New-PendientesKeys.ps1 -OutDir C:\Claves -Force
#>
[CmdletBinding()]
param(
    [string]$OutDir = (Join-Path $HOME 'PendientesKeys'),
    [ValidateSet(3072, 4096)][int]$Bits = 3072,
    [switch]$Force
)
$ErrorActionPreference = 'Stop'

$pubPath = Join-Path $OutDir 'publica.pem'
$privPath = Join-Path $OutDir 'privada.pem'
if (-not $Force -and ((Test-Path $pubPath) -or (Test-Path $privPath))) {
    throw "Ya existen claves en '$OutDir'. Si generas otras, la app deberá importar la nueva privada. Usa -Force para reemplazarlas."
}
New-Item -ItemType Directory -Force -Path $OutDir | Out-Null

$rsa = [System.Security.Cryptography.RSA]::Create($Bits)
try {
    Set-Content -Path $pubPath -Value $rsa.ExportSubjectPublicKeyInfoPem() -Encoding utf8NoBOM -NoNewline
    Set-Content -Path $privPath -Value $rsa.ExportPkcs8PrivateKeyPem() -Encoding utf8NoBOM -NoNewline
} finally {
    $rsa.Dispose()
}

Write-Host "Claves RSA-$Bits generadas en $OutDir" -ForegroundColor Green
Write-Host "  publica.pem : déjala aquí; la usa Protect-Pendientes.ps1"
Write-Host "  privada.pem : impórtala en la app (Ajustes → Clave privada) y luego guárdala en un lugar seguro y bórrala de aquí." -ForegroundColor Yellow
