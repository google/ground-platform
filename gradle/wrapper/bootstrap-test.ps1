# Copyright 2026 The Collect One Authors.
#
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy of the License at
#
#     https://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
# See the License for the specific language governing permissions and
# limitations under the License.

# Run with Windows PowerShell 5.1:
# powershell -NoProfile -ExecutionPolicy Bypass -File gradle/wrapper/bootstrap-test.ps1
# Optional fixture: -VerifiedJar <path to the pinned wrapper jar> exercises success offline.
param([string]$VerifiedJar)
$ErrorActionPreference = 'Stop'
$repo = Split-Path (Split-Path $PSScriptRoot -Parent) -Parent
$source = Get-Content -LiteralPath (Join-Path $PSScriptRoot 'bootstrap.ps1') -Raw
$posix = Get-Content -LiteralPath (Join-Path $repo 'gradlew') -Raw
foreach ($pin in @('https://raw.githubusercontent.com/gradle/gradle/v8.12.1/gradle/wrapper/gradle-wrapper.jar',
    '2db75c40782f5e8ba1fc278a5574bab070adccb2d21ca5a6e5ed840888448046')) {
    if (-not $source.Contains($pin) -or -not $posix.Contains($pin)) { throw 'Wrapper pins differ' }
}
$scratch = Join-Path ([IO.Path]::GetTempPath()) ('wrapper test ' + [guid]::NewGuid())
New-Item -ItemType Directory -Path $scratch | Out-Null
$script = Join-Path $scratch 'bootstrap.ps1'
$jar = Join-Path $scratch 'gradle-wrapper.jar'
Copy-Item -LiteralPath (Join-Path $PSScriptRoot 'bootstrap.ps1') -Destination $script
$testState = @{requests = 0; mode = 'corrupt'}

function Invoke-WebRequest {
    param($Uri, $OutFile, [switch]$UseBasicParsing)
    $testState.requests++
    if ($testState.mode -eq 'valid') {
        Copy-Item -LiteralPath $VerifiedJar -Destination $OutFile
    } else {
        [IO.File]::WriteAllText($OutFile, 'incomplete download')
        if ($testState.mode -eq 'network') { throw 'connection interrupted' }
    }
}
function Assert-CleanFailure($mode, $message) {
    $testState.mode = $mode
    $failure = $null
    try { & $script } catch { $failure = $_.Exception.Message }
    if (-not $failure -or $failure -notlike "*$message*") { throw "Unexpected failure: $failure" }
    if (Test-Path -LiteralPath $jar) { throw 'Failed download was installed' }
    if (Get-ChildItem -LiteralPath $scratch -Filter '*.tmp') { throw 'Temporary download leaked' }
    Write-Output "PASS: $mode download rejected and cleaned up"
}
try {
    Assert-CleanFailure 'corrupt' 'checksum mismatch'
    Assert-CleanFailure 'network' 'Failed to download'
    if ($VerifiedJar) {
        $testState.mode = 'valid'
        & $script
        if ((Get-FileHash -LiteralPath $jar).Hash -ne (Get-FileHash -LiteralPath $VerifiedJar).Hash) {
            throw 'Installed jar differs from fixture'
        }
        Write-Output 'PASS: verified download installed in a path containing spaces'
    } else {
        [IO.File]::WriteAllText($jar, 'existing jar')
    }
    $before = $testState.requests
    & $script
    if ($testState.requests -ne $before) { throw 'Existing jar caused a download' }
    Write-Output 'PASS: existing jar reused without network'
    Write-Output 'PASS: POSIX and Windows pins agree'
    # Exercise the batch entry point: a bootstrap failure must stop before Java.
    $batchRoot = Join-Path $scratch 'batch'
    $wrapperDir = Join-Path $batchRoot 'gradle/wrapper'
    $javaDir = Join-Path $batchRoot 'bin'
    New-Item -ItemType Directory -Path $wrapperDir, $javaDir | Out-Null
    Copy-Item -LiteralPath (Join-Path $repo 'gradlew.bat') -Destination $batchRoot
    [IO.File]::WriteAllText((Join-Path $javaDir 'java.exe'), 'must never execute')
    [IO.File]::WriteAllText((Join-Path $wrapperDir 'bootstrap.ps1'), 'exit 7')
    $previousJavaHome = $env:JAVA_HOME
    try {
        $env:JAVA_HOME = $batchRoot
        & (Join-Path $batchRoot 'gradlew.bat') help
        if ($LASTEXITCODE -ne 7) { throw "Batch lost bootstrap exit code: $LASTEXITCODE" }
    } finally {
        $env:JAVA_HOME = $previousJavaHome
    }
    Write-Output 'PASS: batch propagates bootstrap failure without launching Java'
} finally {
    # Remove only files created by this test, never a repository wrapper or cache.
    $resolved = [IO.Path]::GetFullPath($scratch)
    if ($resolved.StartsWith([IO.Path]::GetFullPath([IO.Path]::GetTempPath())) -and
        (Split-Path $resolved -Leaf).StartsWith('wrapper test ')) {
        Remove-Item -LiteralPath $resolved -Recurse -Force
    }
}
