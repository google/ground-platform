<!--
  Copyright 2026 The Collect One Authors.

  Licensed under the Apache License, Version 2.0 (the 'License');
  you may not use this file except in compliance with the License.
  You may obtain a copy of the License at

      https://www.apache.org/licenses/LICENSE-2.0

  Unless required by applicable law or agreed to in writing, software
  distributed under the License is distributed on an 'AS IS' BASIS,
  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
  See the License for the specific language governing permissions and
  limitations under the License.
-->

# XForms Protobuf Serializer (`xforms-proto-serializer`)

A Kotlin Multiplatform (KMP) library
(`:shared:core`) that serializes and
deserializes [XForms](https://getodk.github.io/xforms-spec/) XML documents
(`FormDef` form definitions and `RecordInstance` submission instances) to and
from the **ProtoForms** protocol buffer model (generated with
[Square Wire](https://square.github.io/wire/)).


## Overview

The library bridges XForms XML and strongly-typed Protocol Buffer
representations defined in the `openforis.collectone.v1.forms` schema:

-   **Form Definitions (`FormDef`)**: Converts `<h:html>` XForms
    documents—including `<model>` (`<instance>`, `<bind>`, `<itext>`
    translations, secondary `<instance>` choice datasets) and `<body>` UI
    controls (`<input>`, `<select1>`, `<select>`, `<range>`, `<rank>`,
    `<upload>`, `<trigger>`, `<group>`, `<repeat>`)—to and from
    `openforis.collectone.v1.forms.FormDef` messages.
-   **Submission Instances (`RecordInstance`)**: Converts `<data id="...">` XML
    submission payloads—supporting nested groups, repeats, strongly-typed scalar
    values, coordinates/geometries, select lists, and metadata—to and from
    `openforis.collectone.v1.forms.RecordInstance` messages.

### Foreign-Namespace Attributes

`<bind>` attributes in namespaces ProtoForms doesn't model (another tool's
extension, or Collect One's `collectone:concept`) are preserved as
`FieldBinding.foreign_attributes` (namespace URI, qualified name as written,
value) instead of being dropped. Unprefixed attributes, `xmlns` declarations,
and the XForms, XHTML, `jr`, `odk`, `orx`, `entities`, `ev`, and `xsd`
namespaces are modeled and never preserved this way. On serialization, foreign
attributes follow the modeled ones and each distinct prefix → URI pair is
declared once on `<h:html>`; a prefix already bound to a different URI is
renamed to `<prefix>2`, `<prefix>3`, and so on. The namespace URI constants
(including `COLLECT_ONE_XFORMS_NAMESPACE`) live in `XFormsNamespaces.kt`. See
`docs/technical/model/forms/04-bindings.md` ("Foreign Attributes").


### Package Layout

The entry points (`XFormsXmlSerializer`, `ProtoJsonSerializer`,
`TextProtoSerializer`) are in this package. Their parts are in subpackages:
`xforms/` (the form definition and record instance XML parsers and builders),
`json/` (the Proto3 JSON codec and the record encoder and decoders),
`textproto/` (the text format codec), and `xml/` (the XML reader and writer).

## Supported Targets

This library is written in pure Kotlin (`commonMain`) with zero
platform-specific XML dependencies, supporting the following Kotlin
Multiplatform targets:

Target     | Source Set   | Description
:--------- | :----------- | :-------------------------
**JVM**    | `jvmMain`    | Android, Server & Desktop
**JS**     | `jsMain`     | Browser & Node.js (IR)
**WasmJS** | `wasmJsMain` | WebAssembly (Browser/Node)
**iOS**    | `iosMain`    | Apple iOS (Arm64 & X64)


## Usage

All serialization and deserialization entry points are available on the
`XFormsXmlSerializer` singleton object in package
`org.openforis.collectone.v2.core.forms.serialization`.

### Form Definitions (`FormDef`)

Deserialize an XForms `<h:html>` XML document into a `FormDef` protobuf
object and serialize it back to XML:

```kotlin
import org.openforis.collectone.v2.core.forms.serialization.XFormsXmlSerializer
import openforis.collectone.v1.forms.FormDef

val xformsXmlString = """
  <h:html xmlns="http://www.w3.org/2002/xforms"
          xmlns:h="http://www.w3.org/1999/xhtml"
          xmlns:jr="http://openrosa.org/javarosa">
    <h:head>
      <h:title>Tree Survey</h:title>
      <model>
        <instance>
          <data id="tree_survey" version="1">
            <species/>
            <height_m/>
          </data>
        </instance>
        <bind nodeset="/data/species" type="string" required="true()"/>
        <bind nodeset="/data/height_m" type="decimal"/>
      </model>
    </h:head>
    <h:body>
      <input ref="/data/species">
        <label>Tree Species</label>
      </input>
      <input ref="/data/height_m">
        <label>Height (meters)</label>
      </input>
    </h:body>
  </h:html>
""".trimIndent()

// Deserialize XForms XML string -> FormDef proto
val formDef: FormDef = XFormsXmlSerializer.deserializeFormDef(xformsXmlString)

// Inspect the deserialized protobuf model
println("Form Title: ${formDef.title}")
println("Form ID: ${formDef.instanceId}")
println("Controls count: ${formDef.body.controls.size}")

// Serialize FormDef proto -> XForms XML string
val serializedFormXml: String = XFormsXmlSerializer.serialize(
  formDef = formDef,
  prettyPrint = true,
)
```

### Submission Instances (`RecordInstance`)

Deserialize an XForms `<data>` submission XML string into a `RecordInstance`
protobuf object and serialize it back to XML:

```kotlin
import org.openforis.collectone.v2.core.forms.serialization.XFormsXmlSerializer
import openforis.collectone.v1.forms.RecordInstance

val submissionXmlString = """
  <data id="tree_survey" version="1">
    <meta>
      <instanceID>uuid:8f7e6d5c-4b3a-2109-8765-4321fedcba98</instanceID>
    </meta>
    <species>Quercus robur</species>
    <height_m>18.5</height_m>
  </data>
""".trimIndent()

// Deserialize submission XML string -> RecordInstance proto
// Optionally pass `formDef` or `schema` to guide exact field type resolution:
val recordInstance: RecordInstance = XFormsXmlSerializer.deserializeRecordInstance(
  xml = submissionXmlString,
  formDef = formDef, // optional
)

// Serialize RecordInstance proto -> XForms submission XML string
val serializedSubmissionXml: String = XFormsXmlSerializer.serialize(
  record = recordInstance,
  prettyPrint = true,
)
```


## Building and Running Tests

### Java Environment Requirement

Run Gradle from the repository root: the repository is a single Gradle build
with one `./gradlew`. Gradle runs on **Java 21**, pinned in the root build's
`gradle/gradle-daemon-jvm.properties`. Gradle uses an installed JDK 21 if it
finds one and downloads one otherwise; `./gradlew` itself only needs a JDK on
the `PATH` (or `JAVA_HOME`) to start. To change the version for the whole
build, run `./gradlew updateDaemonJvm --jvm-version=<version>`.

### Run JVM Unit and Round-Trip Tests

To execute all JVM unit tests and data-driven XForms round-trip tests:

```bash
./gradlew :shared:core:jvmTest
```

### Run Multiplatform Checks and Compilations

To run the JVM tests and verify compilation of the JS and WasmJS targets:

```bash
./gradlew :shared:core:jvmTest :shared:core:compileKotlinJs :shared:core:compileKotlinWasmJs
```
