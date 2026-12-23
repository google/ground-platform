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

# Experimental Features

> **Note:** Some features described in this document are not in the current build; they are held out and tracked in #2768.


Tooling authors and runtime engines sometimes experiment with custom
capabilities prior to formal standardization. In ProtoForms, such capabilities
should be defined through standard Protocol Buffer extensibility mechanisms
rather than ad-hoc string prefixes:

1.  **Protobuf Custom Options**: Because ProtoForms uses `syntax = "proto3"`,
    proto2 message extension ranges are not available. Schema-level vendor or
    experimental metadata in downstream `.proto` definitions should use
    [proto3 custom options](https://protobuf.dev/programming-guides/proto3/#customoptions)
    extending `google.protobuf.*Options`.
2.  **Experimental Field Naming**: If experimental fields are introduced into
    draft `.proto` files, they must use the `experimental_` prefix (e.g.
    `experimental_offline_biometrics`).
3.  **`google.protobuf.Struct` Custom Metadata**: `FormDef`, `ModelDef`,
    `ControlDef`, and `FieldBinding` include a `google.protobuf.Struct
    custom_extensions` field to carry arbitrary JSON-like data, keyed by
    extension name, without modifying the core schema. *(Implementation note:
    a `Struct` needs no type registry, unlike `google.protobuf.Any`, so
    `ProtoJsonSerializer` and `TextProtoSerializer` read and write
    `custom_extensions`; ProtoJSON writes it as a plain JSON object.
    For XML-level extensions that must round-trip through XForms, use
    `ForeignAttribute` via `foreign_attributes` on `ModelDef`, `FieldBinding`, `ControlDef`,
    `GroupDef`, and `RepeatDef`, or `RawXmlElement` via
    `ViewComponent.raw_element`.)*
4.  **Graduation to Core**: Once an experimental feature has demonstrated
    interoperability and stability across at least two independent
    implementations, it can be proposed for inclusion as a core field in
    `openforis.collectone.v1.forms` or a subsequent major version.
