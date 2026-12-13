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

# Collect One Core Runtime Library (`shared/core`)

`:shared:core` is the pure Kotlin Multiplatform (KMP) domain
and form runtime library for Collect One. It has **no UI or Compose
dependencies** and compiles to **Android/JVM (`jvm`)**, **iOS (`iosArm64`,
`iosSimulatorArm64`, `iosX64`)**, **WebAssembly (`wasmJs`)**, and **JavaScript
(`js`)**.

## Key Packages

-   **[`org.openforis.collectone.core.forms.serialization`](src/commonMain/kotlin/org/openforis/collectone/core/forms/serialization/README.md)**:
    Bidirectional lossless conversion between XForms XML (`<h:html>` and
    `<data>`), `openforis.collectone.v1.forms` Protocol Buffer messages (`FormDef`,
    `RecordInstance`), Protocol Buffer Text Format (`textproto`), and Canonical
    Proto3 JSON (`ProtoJsonSerializer`).
-   **[`org.openforis.collectone.core.forms.xpath`](src/commonMain/kotlin/org/openforis/collectone/core/forms/xpath/README.md)**:
    Full XPath 1.0 + XForms AST lexer, parser, dependency analyzer, and
    evaluator operating directly against `RecordInstance` and `FormDef` models.
-   **[`org.openforis.collectone.core.forms.engine`](src/commonMain/kotlin/org/openforis/collectone/core/forms/engine/README.md)**
    & **`org.openforis.collectone.core.forms.model`**: Immutable runtime state
    models (`FormState`, `ComponentState`) and the 5-stage reactive evaluation
    pipeline (`FormEngine`, `FormSession`, `CompiledForm`) supporting dynamic
    repeats, calculations, relevance, constraints, cascading `itemset`s,
    multilingual translations, and XForms Entities.
-   **[`org.openforis.collectone.core.geo.geoid`](src/commonMain/kotlin/org/openforis/collectone/core/geo/geoid/README.md)**,
    **`geo.s2`**, & **`geo.io`**: Offline, bit-exact computation of AgStack
    Asset Registry GeoIDs (SHA-256 of S2 cell tokens via a pure-Kotlin S2 port)
    and geospatial I/O (GeoJSON, WKT, KML generation).
-   **[`org.openforis.collectone.core.impact`](src/commonMain/kotlin/org/openforis/collectone/core/impact/README.md)**:
    Impact attribution, deduplication, and aggregation helpers.
-   **Supporting packages**: `access` (role and sharing-policy evaluation),
    `forms.media` & `forms.temporal` (media attachment references and ISO
    date/time parsing), `ids` (UUIDv4/UUIDv5 generation), `library`
    (`LibraryTextProtoSerializer` and library merging), `model` & `proto`
    (proto helpers), `mutation` (sparse proto patch/merge functions shared by
    client and server), `sampling` (systematic/random plot and sub-plot
    sampling), `sync` (sync-token codecs and rebasing helpers), and `version`
    (semantic client version checks).

## Building and Running Tests

From the repository root:

```bash
# Run JVM unit and round-trip tests
./gradlew :shared:core:jvmTest

# Compile and verify JS and WasmJS targets
./gradlew :shared:core:compileKotlinJs :shared:core:compileKotlinWasmJs
```
