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
param([string]$VerifiedJar, [switch]$PinsOnly)
$ErrorActionPreference = 'Stop'
$repo = Split-Path (Split-Path $PSScriptRoot -Parent) -Parent
$source = Get-Content -LiteralPath (Join-Path $PSScriptRoot 'bootstrap.ps1') -Raw
$posix = Get-Content -LiteralPath (Join-Path $repo 'gradlew') -Raw
$expectedUrl = [regex]::Match($source, '\$wrapperUrl = ''([^'']+)''').Groups[1].Value
$expectedHash = [regex]::Match($source, '\$wrapperSha256 = ''([a-f0-9]{64})''').Groups[1].Value
foreach ($pin in @(@($expectedUrl, 'WRAPPER_URL="([^"]+)"'),
    @($expectedHash, 'WRAPPER_SHA256="([^"]+)"'))) {
    if (-not $pin[0] -or $pin[0] -cne [regex]::Match($posix, $pin[1]).Groups[1].Value) {
        throw 'Wrapper pins differ'
    }
}
Write-Output 'PASS: POSIX and Windows pins agree'
if ($PinsOnly) { return }
$scratch = Join-Path ([IO.Path]::GetTempPath()) ('wrapper test ' + [guid]::NewGuid())
New-Item -ItemType Directory -Path $scratch | Out-Null
$script = Join-Path $scratch 'bootstrap.ps1'
$jar = Join-Path $scratch 'gradle-wrapper.jar'
Copy-Item -LiteralPath (Join-Path $PSScriptRoot 'bootstrap.ps1') -Destination $script
$testState = @{requests = 0; mode = 'corrupt'}

function Invoke-WebRequest {
    param($Uri, $OutFile, [switch]$UseBasicParsing, $TimeoutSec)
    if ($Uri -ne $expectedUrl -or -not $UseBasicParsing -or $TimeoutSec -ne 60) {
        throw 'Unexpected download arguments'
    }
    $protocol = [Net.ServicePointManager]::SecurityProtocol
    if ([int]$protocol -ne 0 -and -not ($protocol -band [Net.SecurityProtocolType]::Tls12)) {
        throw 'TLS 1.2 was not enabled'
    }
    $testState.requests++
    if ($testState.mode -in @('valid', 'race', 'invalid-race')) {
        Copy-Item -LiteralPath $VerifiedJar -Destination $OutFile
    } else {
        [IO.File]::WriteAllText($OutFile, 'incomplete download')
        if ($testState.mode -eq 'network') { throw 'connection interrupted' }
    }
}
function Move-Item {
    param($LiteralPath, $Destination, $ErrorAction)
    if ($testState.mode -eq 'race') {
        Copy-Item -LiteralPath $VerifiedJar -Destination $Destination
        throw 'Another process installed and locked the jar'
    }
    if ($testState.mode -eq 'invalid-race') {
        [IO.File]::WriteAllText($Destination, 'invalid competing jar')
        throw 'Another process installed an invalid jar'
    }
    Microsoft.PowerShell.Management\Move-Item -LiteralPath $LiteralPath -Destination $Destination -ErrorAction $ErrorAction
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
    $previousProtocol = [Net.ServicePointManager]::SecurityProtocol
    try {
        [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls
        Assert-CleanFailure 'corrupt' 'checksum mismatch'
        if ([Net.ServicePointManager]::SecurityProtocol -ne [Net.SecurityProtocolType]::Tls) {
            throw 'TLS settings were not restored'
        }
    } finally {
        [Net.ServicePointManager]::SecurityProtocol = $previousProtocol
    }
    if ($VerifiedJar) {
        $testState.mode = 'valid'
        & $script
        if ([Convert]::ToBase64String([IO.File]::ReadAllBytes($jar)) -ne
            [Convert]::ToBase64String([IO.File]::ReadAllBytes($VerifiedJar))) {
            throw 'Installed jar differs from fixture'
        }
        Write-Output 'PASS: verified download installed in a path containing spaces'
        Remove-Item -LiteralPath $jar
        $testState.mode = 'race'
        & $script
        if (-not (Test-Path -LiteralPath $jar -PathType Leaf)) { throw 'Race lost the jar' }
        if (Get-ChildItem -LiteralPath $scratch -Filter '*.tmp') { throw 'Race leaked a download' }
        Write-Output 'PASS: valid concurrent install accepted'
        Remove-Item -LiteralPath $jar
        $testState.mode = 'invalid-race'
        $failure = $null
        try { & $script } catch { $failure = $_.Exception.Message }
        if ($failure -notlike '*invalid jar*') { throw "Invalid race was not rejected: $failure" }
        if (Get-ChildItem -LiteralPath $scratch -Filter '*.tmp') { throw 'Race leaked a download' }
        Remove-Item -LiteralPath $jar
        $testState.mode = 'valid'
        & $script
        Write-Output 'PASS: invalid concurrent install rejected'
    } else {
        [IO.File]::WriteAllText($jar, 'existing jar')
    }
    $before = $testState.requests
    & $script
    if ($testState.requests -ne $before) { throw 'Existing jar caused a download' }
    Write-Output 'PASS: existing jar reused without network'

    # Exercise the batch entry point: a bootstrap failure must stop before Java.
    $batchRoot = Join-Path $scratch 'batch'
    $wrapperDir = Join-Path $batchRoot 'gradle/wrapper'
    $javaDir = Join-Path $batchRoot 'bin'
    New-Item -ItemType Directory -Path $wrapperDir, $javaDir | Out-Null
    Copy-Item -LiteralPath (Join-Path $repo 'gradlew.bat') -Destination $batchRoot
    [IO.File]::WriteAllText((Join-Path $javaDir 'java.exe'), 'must never execute')
    $previousJavaHome = $env:JAVA_HOME
    $previousModulePath = $env:PSModulePath
    try {
        $env:JAVA_HOME = $batchRoot
        $env:PSModulePath = Join-Path $scratch 'unavailable modules'
        [IO.File]::WriteAllText((Join-Path $batchRoot 'powershell.exe'), 'must never execute')
        Push-Location -LiteralPath $batchRoot
        try {
            foreach ($case in @(@('Get-Command Get-FileHash -ErrorAction Stop | Out-Null; exit 7', 7),
                @('throw "bootstrap failed"', 1), @('exit -1', -1), @('exit 0', 1))) {
                [IO.File]::WriteAllText((Join-Path $wrapperDir 'bootstrap.ps1'), $case[0])
                & (Join-Path $batchRoot 'gradlew.bat') help
                if ($LASTEXITCODE -ne $case[1]) { throw "Batch lost bootstrap exit code: $LASTEXITCODE" }
            }
            $batchJar = Join-Path $wrapperDir 'gradle-wrapper.jar'
            New-Item -ItemType Directory -Path $batchJar | Out-Null
            [IO.File]::WriteAllText((Join-Path $wrapperDir 'bootstrap.ps1'), 'exit 7')
            & (Join-Path $batchRoot 'gradlew.bat') help
            if ($LASTEXITCODE -ne 7) { throw 'Directory was accepted as a wrapper jar' }
        } finally {
            Pop-Location
        }
        if ($env:PSModulePath -ne (Join-Path $scratch 'unavailable modules')) {
            throw 'Batch changed the caller module path'
        }
    } finally {
        $env:JAVA_HOME = $previousJavaHome
        $env:PSModulePath = $previousModulePath
    }
    Write-Output 'PASS: batch propagates bootstrap failure without launching Java'
} finally {
    # Remove only files created by this test, never a repository wrapper or cache.
    $resolved = [IO.Path]::GetFullPath($scratch)
    if ($resolved.StartsWith([IO.Path]::GetFullPath([IO.Path]::GetTempPath())) -and
        (Split-Path $resolved -Leaf).StartsWith('wrapper test ')) {
        Remove-Item -LiteralPath $resolved -Recurse -Force -ErrorAction SilentlyContinue
    }
}
