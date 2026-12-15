<!--
  Copyright 2026 The Collect One Authors.

  Licensed under the Apache License, Version 2.0 (the "License");
  you may not use this file except in compliance with the License.
  You may obtain a copy of the License at

      https://www.apache.org/licenses/LICENSE-2.0

  Unless required by applicable law or agreed to in writing, software
  distributed under the License is distributed on an "AS IS" BASIS,
  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
  See the License for the specific language governing permissions and
  limitations under the License.
-->

# Collect One Build Logic (`buildLogic/`)

`buildLogic/` is a Gradle composite build (`includeBuild("buildLogic")`) that
centralizes shared Gradle convention plugins, static-analysis configuration, and
repository hygiene scripts. Modules apply these conventions and read plugin and
library versions from [`../gradle/libs.versions.toml`](../gradle/libs.versions.toml)
rather than duplicating build configuration.

## Convention Plugins (`src/main/kotlin/org/openforis/collectone/buildlogic/`)

| Plugin ID | Implementation | Purpose |
| :--- | :--- | :--- |
| `collectone.kmp.library` | `KmpLibraryConventionPlugin` | Shared KMP library defaults (JVM, WasmJS, compiler options, and test tasks) |
| `collectone.kmp.android` | `KmpAndroidConventionPlugin` | Android target configuration and opt-in iOS targets (`-Pcollectone.ios=true`) |
| `collectone.kmp.compose` | `KmpComposeConventionPlugin` | Compose Multiplatform setup (disables `Res` generation by default so only dedicated `*:resources` modules emit `Res`) |
| `collectone.wasm.app` | `WasmAppConventionPlugin` | Kotlin/Wasm browser host bundling, dev server config, `wasm-opt` wrapping, and inline source maps |
| `collectone.android.app` | `AndroidAppConventionPlugin` | Android application SDK levels, packaging, and release signing verification |
| `collectone.jvm.server` | `JvmServerConventionPlugin` | Kotlin/JVM server configuration (JDK 21 toolchain and distribution packaging) |
| `collectone.detekt` | `DetektConventionPlugin` | Static analysis wired to `detekt.yml` and per-module `detekt-baseline.xml` files |
| `collectone.kover` | `KoverConventionPlugin` | JVM test coverage reports and thresholds (`jvmTests` Kover variant) |
| `collectone.module.graph` | `ModuleGraphConventionPlugin` | Emits the resolved Gradle project dependency graph checked by `ModuleGraphTest` |

Supporting build helpers in the same package include `LocalSettings.kt`
(precedence for `-P`, environment variables, and `local.properties`),
`ProjectConfig.kt` (distinct Maven groups for identically named submodules),
`ProtoSchemaDescriptorsFactory.kt` (Wire schema handler), `ReleaseSigningCheck.kt`,
and `WasmSourceMaps.kt`.

## Static Analysis Configuration

-   **`detekt.yml`**: Shared `detekt` rule set applied across Kotlin modules.
-   **`detekt-baseline-counts.txt`**: Shrink-only baseline ceiling per module,
    enforced in CI by `buildLogic/scripts/detekt-baseline-guard.sh`.

## Repository Scripts (`scripts/`)

Run these scripts from the repository root:

| Script | Purpose | Common Usage |
| :--- | :--- | :--- |
| [`buildLogic/scripts/ktfmt.sh`](scripts/ktfmt.sh) | Format/verify Kotlin (`.kt`) and Gradle (`.kts`) files with pinned `ktfmt` (Google style) | `bash buildLogic/scripts/ktfmt.sh --fix` / `--check` |
| [`buildLogic/scripts/buf-format.sh`](scripts/buf-format.sh) | Format/verify `.proto` schemas under `shared/protos/` with pinned `buf` | `bash buildLogic/scripts/buf-format.sh --fix` / `--check` |
| [`buildLogic/scripts/license-check.sh`](scripts/license-check.sh) | Verify Apache 2.0 license headers across source, build, schema, script, and doc files | `bash buildLogic/scripts/license-check.sh --check` |
| [`buildLogic/scripts/detekt-baseline-guard.sh`](scripts/detekt-baseline-guard.sh) | Fail if any module's `detekt-baseline.xml` grew beyond `detekt-baseline-counts.txt` | `bash buildLogic/scripts/detekt-baseline-guard.sh --check` / `--update` |
| [`buildLogic/scripts/no-non-null-assert-check.sh`](scripts/no-non-null-assert-check.sh) | Reject `!!` operators in production Kotlin source sets | `bash buildLogic/scripts/no-non-null-assert-check.sh --check` |
| [`buildLogic/scripts/wasm-opt-wrapper.sh`](scripts/wasm-opt-wrapper.sh) | Wrapper around Binaryen `wasm-opt` invoked by `WasmAppConventionPlugin` (CPU capping, `flock` serialization, and `-PWASM_OPT=none`) | Invoked automatically by Gradle |
