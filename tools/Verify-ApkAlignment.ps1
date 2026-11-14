param(
    [Parameter(Mandatory=$true)][string]$Apk,
    [Parameter(Mandatory=$true)][string]$Sdk
)
$ErrorActionPreference = 'Stop'
$apkPath = (Resolve-Path -LiteralPath $Apk).Path
$ndk = Join-Path $Sdk 'ndk/27.2.12479018/toolchains/llvm/prebuilt/windows-x86_64/bin/llvm-readelf.exe'
$zipalign = Join-Path $Sdk 'build-tools/35.0.0/zipalign.exe'
$temporaryDirectory = Join-Path ([IO.Path]::GetTempPath()) ('404boom-align-' + [guid]::NewGuid())
New-Item -ItemType Directory -Path $temporaryDirectory | Out-Null
Add-Type -AssemblyName System.IO.Compression.FileSystem
$archive = [IO.Compression.ZipFile]::OpenRead($apkPath)
$results = @()
try {
    foreach ($entry in $archive.Entries) {
        if ($entry.FullName -notmatch '^lib/(arm64-v8a|x86_64)/.+\.so$') { continue }
        $library = Join-Path $temporaryDirectory ($entry.FullName -replace '/', '_')
        [IO.Compression.ZipFileExtensions]::ExtractToFile($entry, $library, $true)
        $headers = @(& $ndk -lW $library)
        if ($LASTEXITCODE -ne 0) { throw "ELF inspection failed: $($entry.FullName)" }
        $segments = @($headers | Where-Object { $_ -match '^\s*LOAD\s+' })
        if ($segments.Count -eq 0) { throw "No LOAD segments: $($entry.FullName)" }
        foreach ($segment in $segments) {
            $alignment = ($segment.Trim() -split '\s+')[-1]
            if ([Convert]::ToInt64($alignment, 16) -lt 16384) { throw "LOAD alignment below 16 KB: $($entry.FullName) $alignment" }
        }
        $results += [pscustomobject]@{library=$entry.FullName; loadSegments=$segments.Count; aligned16Kb=$true}
    }
    if ($results.Count -eq 0) { throw 'No 64-bit native libraries found in APK' }
    & $zipalign -c -P 16 4 $apkPath
    if ($LASTEXITCODE -ne 0) { throw 'APK ZIP alignment failed' }
    $results | ConvertTo-Json
} finally {
    $archive.Dispose()
    # Remove only the exact files created above; do not recursively remove a computed directory.
    Get-ChildItem -LiteralPath $temporaryDirectory -File | Remove-Item
    Remove-Item -LiteralPath $temporaryDirectory
}
