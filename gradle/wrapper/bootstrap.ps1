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
# Keep these pins in sync with gradlew; bootstrap-test.ps1 checks parity.
$wrapperUrl = 'https://raw.githubusercontent.com/gradle/gradle/v8.12.1/gradle/wrapper/gradle-wrapper.jar'
$wrapperSha256 = '2db75c40782f5e8ba1fc278a5574bab070adccb2d21ca5a6e5ed840888448046'
$destination = Join-Path $PSScriptRoot 'gradle-wrapper.jar'
if (Test-Path -LiteralPath $destination) { return }

# Download beside the destination, then publish only a verified, complete jar.
$temporary = Join-Path $PSScriptRoot ('gradle-wrapper.' + [guid]::NewGuid() + '.tmp')
try {
    try {
        Invoke-WebRequest -UseBasicParsing -Uri $wrapperUrl -OutFile $temporary
    } catch {
        throw "Failed to download gradle-wrapper.jar: $($_.Exception.Message)"
    }
    # Use .NET directly: Get-FileHash may be unavailable in the batch-launched
    # Windows PowerShell process. The wrapper is small enough to read at once.
    $sha256 = [Security.Cryptography.SHA256]::Create()
    try {
        $actual = [BitConverter]::ToString($sha256.ComputeHash([IO.File]::ReadAllBytes($temporary))).Replace('-', '').ToLowerInvariant()
    } finally {
        $sha256.Dispose()
    }
    if ($actual -ne $wrapperSha256) {
        throw "gradle-wrapper.jar checksum mismatch (expected $wrapperSha256, got $actual)"
    }
    Move-Item -LiteralPath $temporary -Destination $destination -Force
} finally {
    if (Test-Path -LiteralPath $temporary) {
        Remove-Item -LiteralPath $temporary -Force
    }
}
