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

# Future Roadmap

> **Note:** Some features described in this document are not in the current build; they are held out and tracked in #2768.


The ProtoForms specification is designed to bridge mobile data collection with
modern distributed cloud infrastructure. Key areas of ongoing development and
future standardization include:

1.  **gRPC Streaming Submission Protocol**: Bi-directional streaming for
    real-time field data synchronization, selective chunked media upload with
    resume capability, and push notifications for updated server-side entity
    lists.
2.  **Common Expression Language (CEL)**: Introducing CEL as a standardized,
    fast, type-safe alternative expression engine alongside XPath, allowing
    expressions to operate directly on in-memory protobuf objects without string
    conversion.
3.  **Direct XLSForm Spreadsheet Converters**: Bidirectional **XForms XML ↔
    ProtoForms** conversion (`FormDef` and `RecordInstance`) is already
    implemented in `XFormsXmlSerializer` alongside Form editor import/export.
    Direct **XLSForm (`.xlsx`) ↔ ProtoForms** spreadsheet conversion without an
    intermediate XForms compilation step remains future work.
4.  **Direct BigQuery & Columnar Ingestion**: Zero-ETL streaming of ProtoForms
    binary submissions directly into analytical warehouses (e.g. BigQuery,
    ClickHouse) preserving schema types and repeated structures without JSON
    flattening.
5.  **Multi-Target Form Engine (Shipped via Kotlin Multiplatform)**: An earlier
    proposal considered building a separate C++/Rust ProtoForms runtime compiled
    to WebAssembly. This has been superseded by Collect One's single pure
    **Kotlin Multiplatform** (`:shared:core` `commonMain`) ProtoForms engine
    (`FormEngine`, `XPathEngine`, `XFormsXmlSerializer`), which already compiles
    from one codebase to JVM (Android, Server, Desktop), iOS (`iosArm64`,
    `iosSimulatorArm64`, `iosX64`), JavaScript, and WebAssembly (`wasmJs`).
