param([ValidateRange(1024,65535)][int]$Port = 8080)
$ErrorActionPreference = 'Stop'
$path = Join-Path $PSScriptRoot '../.env'
function New-DemoSecret {
    $bytes = New-Object byte[] 32
    $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
    try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
    return [Convert]::ToBase64String($bytes)
}
# CreateNew refuses to overwrite existing credentials.
$stream = [IO.File]::Open($path, [IO.FileMode]::CreateNew)
try {
    $data = "DB_PASSWORD=$(New-DemoSecret)`nJWT_SECRET=$(New-DemoSecret)`nAPP_PORT=$Port`nDEMO_ENABLED=true`n"
    $bytes = [Text.Encoding]::ASCII.GetBytes($data)
    $stream.Write($bytes, 0, $bytes.Length)
} finally {
    $stream.Dispose()
}
Write-Host "Created .env for http://127.0.0.1:$Port"
