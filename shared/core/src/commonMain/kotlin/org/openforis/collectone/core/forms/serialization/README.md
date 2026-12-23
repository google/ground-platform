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

# ProtoForms Serializers

A Kotlin Multiplatform (KMP) library (`:shared:core`) that serializes and
deserializes the **ProtoForms** protocol buffer model (`FormDef` form
definitions and `RecordInstance` submission instances, generated with
[Square Wire](https://square.github.io/wire/)) to and from ProtoJSON and
Protocol Buffer Text Format.


## Overview

-   **`ProtoJsonSerializer`**: Proto3 JSON, used for storage and the sample
    seed.
-   **`TextProtoSerializer`**: Protocol Buffer Text Format (`textproto`), used
    for sample forms, test fixtures, and goldens.

Fields are mapped from the schema generated out of the `.proto` files, so new
fields need no code here; `FormCodecRules` lists where the formats depart from
the plain proto3 mapping.

### Package Layout

The entry points (`ProtoJsonSerializer`, `TextProtoSerializer`) are in this
package. Their parts are in subpackages: `json/` (the Proto3 JSON codec and the
record encoder and decoders) and `textproto/` (the text format codec).

## Supported Targets

This library is written in pure Kotlin (`commonMain`), supporting the
following Kotlin Multiplatform targets:

Target     | Source Set   | Description
:--------- | :----------- | :-------------------------
**JVM**    | `jvmMain`    | Android, Server & Desktop
**JS**     | `jsMain`     | Browser & Node.js (IR)
**WasmJS** | `wasmJsMain` | WebAssembly (Browser/Node)
**iOS**    | `iosMain`    | Apple iOS (Arm64 & X64)


## Usage

```kotlin
import org.openforis.collectone.core.forms.serialization.ProtoJsonSerializer
import org.openforis.collectone.core.forms.serialization.TextProtoSerializer

val formDef: FormDef = TextProtoSerializer.deserializeFormDef(formTextProto)
val json: String = ProtoJsonSerializer.serializeFormDef(formDef)
val record: RecordInstance = TextProtoSerializer.deserializeRecordInstance(recordTextProto)
```


## Building and Running Tests

### Java Environment Requirement

Run Gradle from the repository root: the repository is a single Gradle build
with one `./gradlew`. Gradle runs on **Java 21**, pinned in the root build's
`gradle/gradle-daemon-jvm.properties`. Gradle uses an installed JDK 21 if it
finds one and downloads one otherwise; `./gradlew` itself only needs a JDK on
the `PATH` (or `JAVA_HOME`) to start. To change the version for the whole
build, run `./gradlew updateDaemonJvm --jvm-version=<version>`.

### Run JVM Unit and Golden Tests

To execute all JVM unit tests and serialization golden tests:

```bash
./gradlew :shared:core:jvmTest
```

### Run Multiplatform Checks and Compilations

To run the JVM tests and verify compilation of the JS and WasmJS targets:

```bash
./gradlew :shared:core:jvmTest :shared:core:compileKotlinJs :shared:core:compileKotlinWasmJs
```
