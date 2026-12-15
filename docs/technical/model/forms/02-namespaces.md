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

# Packages and Extensions

> **Note:** Some features described in this document are not in the current build; they are held out and tracked in #2768.


In Protocol Buffers, package declarations and typed imports replace XML
namespaces to prevent naming collisions and manage modularity.

## Package Structure

The core ProtoForms schema is defined in the `openforis.collectone.v1.forms` package
and organized into modular protocol buffer files corresponding to each top-level
entity:

*   `form_def.proto`: Defines `FormDef` (the root form definition message). Its
    nested structures are in files of their own: the schema and bindings in
    `field_binding.proto`, translations in `translation.proto`, the model and
    its actions in `model_def.proto` (`ModelDef`), and the UI presentation in
    `view_def.proto` (`ViewDef`, `ControlDef`, etc.).
*   `record_instance.proto`: Defines `RecordInstance` (the root submission
    record message), `RecordMetadata`, and the reflection-free hierarchical data
    nodes (`RecordNode`, `RecordNodeList`, `FieldValue`, `TypedValueList`).
*   `audit_log.proto`: Defines `AuditLog`, `AuditEvent`, and `AuditConfig` for
    data collector interaction telemetry and location breadcrumbs.
*   `types.proto`: Defines shared primitive data types (`DataType`), geospatial
    geometries (`GeoPoint`, `GeoTrace`, `GeoShape`), and literal value
    containers (`TypedValue`).

```protobuf
syntax = "proto3";

package openforis.collectone.v1.forms;
```

Standard types are imported from canonical protobuf repositories rather than
ad-hoc schema URLs:

*   `google/protobuf/any.proto` for typed extension payloads (`custom_extensions`).
*   `google/protobuf/timestamp.proto` for UTC timestamps and date-times.
*   `google/type/date.proto` for calendar dates.
*   `google/type/timeofday.proto` for time values without dates.

## Unification of Legacy Namespaces

In legacy XML XForms, multiple namespaces were required due to historical
evolution (`http://openrosa.org/javarosa` with prefix `jr:`,
`http://openrosa.org/xforms` with prefix `orx:`,
`http://www.opendatakit.org/xforms` with prefix `odk:`,
`http://www.opendatakit.org/xforms/entities` with prefix `entities:`, and
`http://www.w3.org/2001/xml-events` with prefix `ev:`).

In ProtoForms, these concepts are first-class, strongly typed fields within the
unified schema:

| Legacy XML Attribute / Element | Legacy Namespace Prefix | ProtoForms Message & Field |
| ------------------------------ | ----------------------- | -------------------------- |
| `orx:version` | `orx` | `FormDef.version` |
| `orx:meta/instanceID` | `orx` | `RecordMetadata.instance_id` (and `FieldBinding` with `field_path: "meta/instanceID"`) |
| `jr:preload` | `jr` | `FieldBinding.preload` (`PreloadType`) |
| `jr:preloadParams` | `jr` | `FieldBinding.preload_param` |
| `jr:constraintMsg` | `jr` | `FieldBinding.constraint_message` |
| `jr:requiredMsg` | `jr` | `FieldBinding.required_message` |
| `jr:prefix`, `jr:delimiter`, `jr:smsTag` | `jr` | `RecordSchema.sms_prefix`, `RecordSchema.sms_delimiter`, `FieldBinding.sms_tag` |
| `jr:count` | `jr` | `RepeatDef.count_expression` |
| `jr:noAddRemove` | `jr` | `RepeatDef.no_add_remove` |
| `orx:max-pixels` | `orx` | `FieldBinding.max_pixels` |
| `orx:auto-send` | `orx` | `SubmissionConfig.auto_send` |
| `orx:auto-delete` | `orx` | `SubmissionConfig.auto_delete` |
| `odk:client-editable` | `odk` | `SubmissionConfig.client_editable` |
| `odk:xforms-version` | `odk` | `ModelDef.xforms_version` |
| `odk:rank` | `odk` | `ControlDef.type = CONTROL_RANK` |
| `odk:tick-interval` | `odk` | `RangeConfig.tick_interval` |
| `odk:setgeopoint` | `odk` | `ActionDef` (`type = ACTION_SET_GEOPOINT`) |
| `entities:entities-version` | `entities` | `ModelDef.entities_version` |
| `entities:saveto` | `entities` | `FieldBinding.entity_saveto` |
| `ev:event` | `ev` | `ActionDef.events` |

## Custom Options and Extension Ranges

All ProtoForms schemas use `syntax = "proto3"`, which does not support proto2
message extension ranges (`extensions ...`). For proprietary or third-party
features, ProtoForms instead supports two proto3 mechanisms:

*   **[Protocol Buffer Custom Options](https://protobuf.dev/programming-guides/proto3/#customoptions)**:
    Schema-level annotations defined by extending `google.protobuf.*Options` in
    downstream `.proto` files.
*   **Typed `custom_extensions` (`repeated google.protobuf.Any`)**: Extension
    payload fields declared on `FormDef`, `ModelDef`, `FieldBinding`, and
    `ControlDef` (note: current client codecs drop `custom_extensions` because
    `Any` requires a type registry; see
    [Experimental Features](13-experimental.md)).

## Foreign Namespaces

Unmodeled attributes in any non-XForms XML namespace (another tool's extension,
or Collect One's own `http://openforis.org/collect-one/xforms` namespace with
prefix `collectone:`) as well as unprefixed unknown attributes (such as
`saveIncomplete` or `rows`, stored with an empty `namespace_uri`) are not
dropped: they are preserved as `repeated ForeignAttribute foreign_attributes` on
`ModelDef`, `FieldBinding`, `ControlDef`, `GroupDef`, and `RepeatDef`, and
foreign namespaces are re-declared on the root element on serialization.
Unmodeled elements inside `<h:body>` (or nested groups/repeats) are preserved
verbatim in `ViewComponent.raw_element` (`RawXmlElement`). See
[Foreign Attributes](04-bindings.md#foreign-attributes). Collect One always
writes the `collectone:` namespace; on import it also accepts the legacy Ground
namespace (`http://groundplatform.org/xforms`, prefix `ground:`) so forms
exported by Ground keep working.
