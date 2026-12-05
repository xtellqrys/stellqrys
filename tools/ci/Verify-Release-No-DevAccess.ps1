[CmdletBinding()]
param(
    [string]$ReleaseExecutable = 'src-tauri\target\release\htr-launcher.exe',
    [string]$FrontendDirectory = 'dist'
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

$forbidden = @(
    'HTR_DEV_SKIP_ACCESS',
    'DEV: access check skipped',
    'dev_access_skip_enabled',
    'warn_dev_access_skipped',
    '__HTR_DEV_VISUAL_CHECK__',
    'visualMockInvoke',
    'browserVisualMocks'
)
$paths = @()
if (Test-Path $ReleaseExecutable) {
    $paths += (Resolve-Path $ReleaseExecutable).Path
}
if (Test-Path $FrontendDirectory) {
    $paths += Get-ChildItem $FrontendDirectory -Recurse -File |
        Select-Object -ExpandProperty FullName
}

if ($paths.Count -eq 0) {
    throw 'No release executable or frontend bundle was found to inspect.'
}

$failures = @()
foreach ($path in $paths) {
    $bytes = [System.IO.File]::ReadAllBytes($path)
    foreach ($needle in $forbidden) {
        $needleBytes = [System.Text.Encoding]::UTF8.GetBytes($needle)
        for ($index = 0; $index -le $bytes.Length - $needleBytes.Length; $index += 1) {
            $matched = $true
            for ($offset = 0; $offset -lt $needleBytes.Length; $offset += 1) {
                if ($bytes[$index + $offset] -ne $needleBytes[$offset]) {
                    $matched = $false
                    break
                }
            }
            if ($matched) {
                $failures += "${path}: $needle"
                break
            }
        }
    }
}

if ($failures.Count -gt 0) {
    $failures | ForEach-Object { Write-Error $_ }
    throw 'Development access bypass markers were found in a release artifact.'
}

Write-Host "Verified $($paths.Count) release artifact file(s); no development access bypass markers found."
