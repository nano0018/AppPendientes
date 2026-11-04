#Requires -Version 7.4
<#
.SYNOPSIS
  Cifra el JSON de pendientes para publicarlo con un enlace público de OneDrive.

.DESCRIPTION
  Cifrado híbrido: una clave AES-256-GCM aleatoria cifra el JSON y esa clave va envuelta con
  RSA-OAEP-SHA256 usando publica.pem. Solo la app, que tiene privada.pem, puede leerlo.
  Este PC solo necesita la clave pública: puede cifrar, pero no descifrar.

  Salida (pendientes.enc.json):
    {"v":1,"alg":"RSA-OAEP-256+A256GCM","ek":"<b64>","iv":"<b64>","ct":"<b64 de cifrado||tag>"}

  Si -Out apunta siempre al mismo archivo dentro de la carpeta de OneDrive, el enlace compartido
  no cambia y la app recibe la versión nueva en la siguiente sincronización.

.EXAMPLE
  pwsh -File scripts\Protect-Pendientes.ps1 -In .\pendientes.json -Out "$env:OneDrive\Pendientes\pendientes.enc.json"

.EXAMPLE
  # Copiaste el JSON que te dio Claude al portapapeles:
  pwsh -File scripts\Protect-Pendientes.ps1 -FromClipboard -Out "$env:OneDrive\Pendientes\pendientes.enc.json"
#>
[CmdletBinding(DefaultParameterSetName = 'Archivo')]
param(
    [Parameter(Mandatory, ParameterSetName = 'Archivo', Position = 0)][string]$In,
    [Parameter(Mandatory, ParameterSetName = 'Portapapeles')][switch]$FromClipboard,
    [string]$Out,
    [string]$PublicKey = (Join-Path $HOME 'PendientesKeys\publica.pem')
)
$ErrorActionPreference = 'Stop'

if ($FromClipboard) {
    $json = Get-Clipboard -Raw
    if (-not $Out) { $Out = Join-Path (Get-Location) 'pendientes.enc.json' }
} else {
    $json = Get-Content -LiteralPath $In -Raw -Encoding utf8
    if (-not $Out) { $Out = [IO.Path]::ChangeExtension((Resolve-Path -LiteralPath $In).Path, '.enc.json') }
}
if ([string]::IsNullOrWhiteSpace($json)) { throw 'El contenido a cifrar está vacío.' }

# Quitar cercas de Markdown si se pegó la respuesta de Claude tal cual (```json ... ```).
$json = ($json.Trim() -replace '^```(?:json)?\s*', '' -replace '\s*```$', '').Trim()

# Validación mínima antes de cifrar: JSON válido con pendientes con id y title.
try { $doc = $json | ConvertFrom-Json -Depth 20 -NoEnumerate } catch { throw "El contenido no es JSON válido: $($_.Exception.Message)" }
$lista = if ($doc -is [array]) { $doc } else { $doc.pendientes }
if ($null -eq $lista) { throw 'Falta la lista "pendientes".' }
$sinId = @($lista | Where-Object { -not $_.id -or -not $_.title })
if ($sinId.Count -gt 0) { throw "$($sinId.Count) pendiente(s) sin 'id' o 'title'." }
$repetidos = @($lista | Group-Object id | Where-Object Count -gt 1 | ForEach-Object Name)
if ($repetidos.Count -gt 0) { Write-Warning "ids repetidos (se usará el primero): $($repetidos -join ', ')" }

if (-not (Test-Path -LiteralPath $PublicKey)) {
    throw "No se encontró la clave pública en '$PublicKey'. Ejecuta primero scripts\New-PendientesKeys.ps1 o indica -PublicKey."
}

$plain = [Text.Encoding]::UTF8.GetBytes($json)
$key = [byte[]]::new(32)
$iv = [byte[]]::new(12)
$tag = [byte[]]::new(16)
$ct = [byte[]]::new($plain.Length)
[Security.Cryptography.RandomNumberGenerator]::Fill($key)
[Security.Cryptography.RandomNumberGenerator]::Fill($iv)

$aes = [Security.Cryptography.AesGcm]::new($key, 16)
$rsa = [Security.Cryptography.RSA]::Create()
try {
    $aes.Encrypt($iv, $plain, $ct, $tag)
    $rsa.ImportFromPem((Get-Content -LiteralPath $PublicKey -Raw))
    $ek = $rsa.Encrypt($key, [Security.Cryptography.RSAEncryptionPadding]::OaepSHA256)
} finally {
    $aes.Dispose(); $rsa.Dispose()
    [Array]::Clear($key, 0, $key.Length)
}

$sobre = [ordered]@{
    v   = 1
    alg = 'RSA-OAEP-256+A256GCM'
    ek  = [Convert]::ToBase64String($ek)
    iv  = [Convert]::ToBase64String($iv)
    ct  = [Convert]::ToBase64String($ct + $tag)
}
$dir = Split-Path -Parent $Out
if ($dir) { New-Item -ItemType Directory -Force -Path $dir | Out-Null }
$sobre | ConvertTo-Json -Compress | Set-Content -LiteralPath $Out -Encoding utf8NoBOM -NoNewline

Write-Host "Cifrado: $($lista.Count) pendientes → $Out" -ForegroundColor Green
