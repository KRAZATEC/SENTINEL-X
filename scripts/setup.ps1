$ErrorActionPreference = 'Stop'
Set-Location "$PSScriptRoot/.."
if (Test-Path .env) { throw 'Existing .env preserved. Check its values against .env.example.' }
$rng = [Security.Cryptography.RandomNumberGenerator]::Create()
try {
    $lines = foreach ($line in Get-Content .env.example) {
        if ($line.EndsWith('=')) {
            $bytes = New-Object byte[] 32
            $rng.GetBytes($bytes)
            $line + [BitConverter]::ToString($bytes).Replace('-', '').ToLowerInvariant()
        } else { $line }
    }
    $lines | Out-File .env -Encoding ascii -NoClobber
} finally { $rng.Dispose() }
