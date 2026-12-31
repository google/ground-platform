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

$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
# Keep these pins in sync with gradlew; bootstrap-test.ps1 checks parity.
$wrapperUrl = 'https://raw.githubusercontent.com/gradle/gradle/v8.12.1/gradle/wrapper/gradle-wrapper.jar'
$wrapperSha256 = '2db75c40782f5e8ba1fc278a5574bab070adccb2d21ca5a6e5ed840888448046'
$destination = Join-Path $PSScriptRoot 'gradle-wrapper.jar'
if (Test-Path -LiteralPath $destination -PathType Leaf) { return }
if (Test-Path -LiteralPath $destination) { throw 'gradle-wrapper.jar is not a file' }

function Get-WrapperHash([string]$path) {
    $sha256 = [Security.Cryptography.SHA256]::Create()
    $stream = $null
    try {
        $stream = [IO.File]::OpenRead($path)
        return [BitConverter]::ToString($sha256.ComputeHash($stream)).Replace('-', '').ToLowerInvariant()
    } finally {
        if ($null -ne $stream) { $stream.Dispose() }
        $sha256.Dispose()
    }
}

# Download beside the destination, then publish only a verified, complete jar.
$temporary = Join-Path $PSScriptRoot ('gradle-wrapper.' + [guid]::NewGuid() + '.tmp')
$previousProtocol = [Net.ServicePointManager]::SecurityProtocol
try {
    # Preserve system defaults; older hosts may otherwise offer only TLS 1.0.
    if ([int]$previousProtocol -ne 0) {
        [Net.ServicePointManager]::SecurityProtocol = $previousProtocol -bor [Net.SecurityProtocolType]::Tls12
    }
    try {
        Invoke-WebRequest -UseBasicParsing -Uri $wrapperUrl -OutFile $temporary -TimeoutSec 60
    } catch {
        throw "Failed to download gradle-wrapper.jar: $($_.Exception.Message)"
    }
    $actual = Get-WrapperHash $temporary
    if ($actual -ne $wrapperSha256) {
        throw "gradle-wrapper.jar checksum mismatch (expected $wrapperSha256, got $actual)"
    }
    try {
        # Do not replace a jar that another invocation may already be using.
        Move-Item -LiteralPath $temporary -Destination $destination -ErrorAction Stop
    } catch {
        if (-not (Test-Path -LiteralPath $destination -PathType Leaf) -or
            (Get-WrapperHash $destination) -ne $wrapperSha256) {
            throw
        }
    }
} finally {
    [Net.ServicePointManager]::SecurityProtocol = $previousProtocol
    if (Test-Path -LiteralPath $temporary) {
        Remove-Item -LiteralPath $temporary -Force -ErrorAction SilentlyContinue
    }
}
