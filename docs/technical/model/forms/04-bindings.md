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

# Bindings and Field Rules

A `FieldBinding` message specifies the validation rules, data types,
calculations, and behavior associated with a field in the primary record. A
binding connects a field path in the record with its operational logic and
(optionally) its presentation in the [View](05-body.md).

The following snippet illustrates `FieldBinding` definitions in Protocol Buffer
text format:

```textproto
bindings {
  field_path: "intro_banner"
  type: TYPE_STRING
  read_only_expression: "true()"
}
bindings {
  field_path: "text_fields/short_note"
  type: TYPE_STRING
}
bindings {
  field_path: "text_fields/detailed_notes"
  type: TYPE_STRING
}
bindings {
  field_path: "numeric_fields/quantity"
  type: TYPE_INT32
  constraint_expression: ". < 100"
  constraint_message: "Quantity must be under 100"
}
bindings {
  field_path: "numeric_fields/measurement"
  type: TYPE_DOUBLE
  constraint_expression: ". > 1.50 and . < 9.50"
  constraint_message: "Measurement must fall between 1.50 and 9.50"
}
bindings {
  field_path: "schedule/appointment_date"
  type: TYPE_DATE
  constraint_expression: ". >= today()"
  constraint_message: "Appointment date cannot be in the past"
}
bindings {
  field_path: "schedule/appointment_time"
  type: TYPE_TIME
}
bindings {
  field_path: "schedule/timestamp"
  type: TYPE_DATETIME
}
bindings {
  field_path: "choices/category"
  type: TYPE_SELECT_MULTIPLE
  constraint_expression: "not(selected(., 'opt_a') and selected(., 'opt_b'))"
  constraint_message: "Options A and B are mutually exclusive"
}
bindings {
  field_path: "geo/station_point"
  type: TYPE_GEOPOINT
  constraint_expression: "selected-at(., 3) <= 5.0 and distance(., /data/target_plot) <= 15.0"
  constraint_message: "GPS precision must be within 5 meters and 15 meters of the plot"
}
bindings {
  field_path: "geo/route_path"
  type: TYPE_GEOTRACE
}
bindings {
  field_path: "geo/parcel_boundary"
  type: TYPE_GEOSHAPE
}
bindings {
  field_path: "media/photo_attachment"
  type: TYPE_BINARY
  max_pixels: 1024
}
bindings {
  field_path: "media/voice_memo"
  type: TYPE_BINARY
}
bindings {
  field_path: "media/clip_video"
  type: TYPE_BINARY
}
bindings {
  field_path: "media/scanned_code"
  type: TYPE_STRING
}
bindings {
  field_path: "display/confirm_ack"
  type: TYPE_STRING
  required_expression: "true()"
}
```

## Field Binding Attributes

The following fields are supported on `FieldBinding`:

| Field | Type | Description |
| ----- | ---- | ----------- |
| `field_path` | `string` | Relative or absolute path to the field within the record schema (e.g., `"given_name"`, `"member/name"`, `"/household/member/age"`). [required] |
| `type` | `DataType` | Assigned field data type. See [Data Types](#data-types). |
| `read_only` | `bool` | Whether user input is disabled. Defaults to `false`. |
| `read_only_expression` | `string` | Boolean expression evaluated at run time, in addition to `read_only`, to disable user input. |
| `relevant_expression` | `string` | Relevancy (skip logic) boolean expression. When `false`, the field/group is hidden and omitted from submission. |
| `calculate_expression` | `string` | Expression to automatically compute the value of the field. |
| `constraint_expression` | `string` | Validation expression evaluating acceptable inputs. Evaluated only when the field is non-empty. |
| `required_expression` | `string` | Boolean expression indicating whether a non-empty value is required. Defaults to `false`. |
| `constraint_message` | `string` | Custom localized or literal error message when the constraint evaluates to `false`. |
| `required_message` | `string` | Custom localized or literal error message when the required check fails. |
| `sms_tag` | `string` | Short alphanumeric tag identifying this field in compact SMS representations (see [Compact Representation](14-compact-representation.md)). |
| `entity_saveto` | `string` | Target Entity property name when publishing to an Entity Dataset (see [Entities](18-entities.md)). |
| `max_pixels` | `int32` | Maximum long-edge pixel resolution for image attachments; images are resized proportionally on capture. |
| `preload` | `PreloadType` | Preloader provider type for automated metadata extraction. See [Preload Attributes](#preload-attributes). |
| `preload_param` | `string` | Parameter passed to the preloader (e.g., `"start"`, `"end"`, `"deviceid"`, `"username"`). |
| `custom_extensions` | `repeated google.protobuf.Any` | Typed extension messages for proprietary, vendor, or experimental binding attributes (currently dropped by client codecs; see [Experimental Features](13-experimental.md)). |
| `foreign_attributes` | `repeated ForeignAttribute` | Unmodeled `<bind>` attributes (foreign-namespace attributes such as `collectone:concept` and unprefixed unknown attributes such as `saveIncomplete`), kept for round-trip fidelity. See [Foreign Attributes](#foreign-attributes). |
| `id` | `string` | Stable identifier for sparse mutation addressing (defaults to `field_path` when unset). |

## Foreign Attributes

`FieldBinding.foreign_attributes` (field 17) preserves every unmodeled attribute
on `<bind>` so another tool's extensions (and Collect One's own
`collectone:concept`, see
[Concepts](../library/01-concepts.md#xforms-and-xlsform-serialization)) survive
XForms → ProtoForms → XForms. The same `repeated ForeignAttribute
foreign_attributes` mechanism is also modeled on `ModelDef` (field 12),
`ControlDef` (field 15), `GroupDef` (field 6), and `RepeatDef` (field 8). Each
`ForeignAttribute` records `namespace_uri` (field 1), `qualified_name` as
written (field 2, e.g., `collectone:concept`), `value` (field 3), and a stable
`id` for sparse mutation addressing (field 4, defaulting to `qualified_name`
when unset).

*   **Modeled attributes and namespaces are not foreign**: modeled unprefixed
    attributes consumed by typed fields (such as `nodeset`, `type`, `relevant`,
    `calculate`, `constraint`, and `required` on `<bind>`), namespace
    declarations (`xmlns`, `xmlns:*`), and attributes in the modeled XForms
    namespaces (XForms, XHTML, `jr`, `odk`, `orx`, `entities`, `ev`, and `xsd`)
    are handled by the typed schema (or owned by the XForms surface) and do not
    appear in `foreign_attributes`.
*   **Unprefixed unknown attributes**: unprefixed attributes that ProtoForms
    does not model as typed fields (for example, `saveIncomplete` on `<bind>` or
    `rows` on `<input>`) **are** preserved in `foreign_attributes` with an empty
    `namespace_uri` and re-emitted as written.
*   **Namespace resolution**: prefixes resolve against the `xmlns:<prefix>`
    declarations in scope on the element (on the element itself or any
    ancestor). A prefix without a declaration is kept with an empty
    `namespace_uri` and re-emitted as written.
*   **Serialization**: foreign attributes are written after the modeled ones, in
    their original order, and each distinct prefix → URI pair is declared once
    on the root `<h:html>` element. If a prefix is already bound to a different
    URI, the first binding wins and the later one is renamed to `<prefix>2`,
    `<prefix>3`, and so on; the attribute's namespace and value are unchanged.

```xml
<h:html xmlns="http://www.w3.org/2002/xforms" xmlns:collectone="http://openforis.org/collect-one/xforms" ...>
  ...
  <bind nodeset="/data/commodity" type="string" collectone:concept="eudr.commodity@1"/>
```

```textproto
bindings {
  field_path: "commodity"
  type: TYPE_STRING
  foreign_attributes {
    namespace_uri: "http://openforis.org/collect-one/xforms"
    qualified_name: "collectone:concept"
    value: "eudr.commodity@1"
  }
}
```

### Web hint (`collectone:webHint`)

A hint can tell data collectors to do something that is only possible in the
field (e.g., "Walk or draw the plot boundary."). `collectone:webHint` on the
question's `<bind>` gives the wording of that hint for web presentations:

```xml
<bind nodeset="/data/boundary" type="geoshape" collectone:webHint="Draw the plot boundary."/>
...
<input ref="/data/boundary"><hint>Walk or draw the plot boundary.</hint></input>
```

*   **Where it shows**: the mobile app always shows the `<hint>`. The web
    console's form runner and KML balloon forms show the web hint instead when
    the question has one. Other XForms tools ignore the attribute and show the
    `<hint>`.
*   **Language**: the value is plain text in the form's default language, with
    no translations and no `<output>` interpolation. When the hint is shown in
    a translation that reads differently from the default-language hint, the
    translated hint is shown and the web hint is not used.
*   **Authoring**: the Form editor keeps the attribute through import and export
    but has no field for it. Changing a question's default-language hint in the
    editor removes its web hint.
*   **XLSForm**: a `bind::collectone:webHint` column, like any other foreign
    attribute.

## Data Types

ProtoForms defines strongly typed representations in `DataType`
(`shared/protos/forms/types.proto`; `DATA_TYPE_UNSPECIFIED = 0` is the proto3
zero value):

| ProtoForms `DataType` | Protocol Buffer Representation | Description |
| --------------------- | ------------------------------ | ----------- |
| `TYPE_STRING` | `string` (`TypedValue.string_value`) | UTF-8 encoded text (XForms `type="barcode"` also maps to `TYPE_STRING` on import). |
| `TYPE_INT32` | `int32` (`TypedValue.int32_value`) | 32-bit signed integer. |
| `TYPE_INT64` | `int64` (`TypedValue.int64_value`) | 64-bit signed integer. |
| `TYPE_DOUBLE` | `double` (`TypedValue.double_value`) | Double-precision 64-bit floating point number. |
| `TYPE_BOOLEAN` | `bool` (`TypedValue.bool_value`) | Native boolean (`true` / `false`). |
| `TYPE_DATE` | `google.type.Date` (`TypedValue.date_value`) | Calendar date (year, month, day) without timezone. |
| `TYPE_TIME` | `google.type.TimeOfDay` (`TypedValue.time_value`) | Time of day (hours, minutes, seconds, nanos). |
| `TYPE_DATETIME` | `google.protobuf.Timestamp` (`TypedValue.timestamp_value`) | Point in time as a UTC instant (seconds and nanos since Unix epoch; no timezone offset field). |
| `TYPE_GEOPOINT` | `GeoPoint` (`TypedValue.geopoint_value`) | Latitude, longitude, optional altitude (meters), and optional accuracy (meters). |
| `TYPE_GEOTRACE` | `GeoTrace` (`TypedValue.geotrace_value`) | Sequence of 2 or more `GeoPoint`s forming an open polyline. |
| `TYPE_GEOSHAPE` | `GeoShape` (`TypedValue.geoshape_value`) | Closed polygon of 3 or more `GeoPoint`s where the first point equals the last point. |
| `TYPE_BINARY` | `bytes` (`TypedValue.binary_value`) | Binary media payload or UTF-8 attachment filename/URI bytes (image, audio, video, document). |
| `TYPE_MESSAGE` | `RecordNode` (`FieldValue.node_value` / `repeat_value`) | Nested structured group or repeat item message. |
| `TYPE_SELECT_ONE` | `string` (`TypedValue.string_value`) | Single choice selection from a discrete list of options. |
| `TYPE_SELECT_MULTIPLE` | `TypedValueList` (`FieldValue.list_value`) | Multiple choice selection from a discrete list of options. |

External application intents are not represented as a `DataType`; instead, they
are configured via `IntentConfig` on `ControlDef.intent` or `GroupDef.intent`.

## XPath Expressions and Path Addressing

ProtoForms evaluates XPath expressions against the typed record hierarchy and
secondary instances.

### Path Resolution

Field paths address scalar and composite nodes within the primary record or a
secondary lookup table. Engines evaluate both absolute paths (rooted at the top
level of the record) and relative paths (resolved against the active evaluation
context node). The shorthand steps `.` (current context node) and `..`
(enclosing parent message) can appear anywhere in a path expression:

*   `.` — Current field or group node
*   `..` — Enclosing parent group or repeat node
*   `/` — Root record container
*   `field_name` — Direct child field
*   `/household/member/given_name` — Rooted absolute path
*   `../sibling_field` — Sibling field relative to parent
*   `./nested_group/value` — Explicit relative path

### Operators and Type Coercion

ProtoForms supports the full set of standard XPath 1.0 operators:

*   **Union**: `|`
*   **Logical**: `and`, `or` (the lexer also accepts `&&` and `||` as aliases)
*   **Arithmetic**: `+`, `-`, `*`, `div`, `mod`
*   **Comparison**: `=`, `!=`, `<`, `<=`, `>`, `>=`

Because ProtoForms stores fields in native Protocol Buffer types (`int32`,
`double`, `bool`, `Date`, `Timestamp`), arithmetic and comparisons execute
natively without string-coercion ambiguity. Date and timestamp values can also
be converted to numeric epoch days via [`number()`](#number-functions) for
arithmetic comparisons.

### Predicates and Axes

Bracketed filter predicates (`[expr]`) narrow node-sets according to boolean or
positional criteria. Path traversal supports nine XPath axes:

*   `self` (`.`): Current context node
*   `parent` (`..`): Enclosing message/repeat node
*   `child`: Immediate member fields of a message or repeat
*   `descendant`: All nested descendants below the context node
*   `descendant-or-self` (including `//`): The context node and all of its
    descendants
*   `ancestor`: All enclosing ancestor nodes up to the instance root
*   `ancestor-or-self`: The context node and all of its ancestors
*   `following-sibling`: Sibling nodes following the context node
*   `preceding-sibling`: Sibling nodes preceding the context node

## Expression Function Reference

In legacy XML-based form engines, every field value was stored as a raw string,
leading to subtle bugs (for example, `boolean("false")` evaluating to `true`).
ProtoForms expressions operate directly on strongly typed Protocol Buffer values
while providing full compatibility with standard XPath and XForms functions.

In the function signatures below:

*   `arg?` indicates an optional parameter.
*   `arg*` indicates zero or more repeated parameters.
*   `arg+` indicates one or more repeated parameters.
*   `A | B` indicates alternative accepted parameter types.

### String Functions

| Function | Return Type | Behavior |
| -------- | ----------- | -------- |
| `string(* arg?)` | `string` | Converts `arg` (or the current context node when omitted) to its canonical UTF-8 text representation. |
| `concat(string\|node-set arg*)` | `string` | Concatenates all provided strings and node-set text values into a single string. |
| `join(string sep, node-set nodes*)` | `string` | Concatenates node values separated by the delimiter string `sep`. |
| `substr(string val, number start, number end?)` | `string` | Extracts a substring starting at 0-based index `start` up to (but excluding) `end` (negative indices offset from string length). |
| `substring(string val, number start, number length?)` | `string` | XPath 1.0 1-based substring starting at `start` for `length` characters (or through the end of `val` if `length` is omitted). |
| `substring-before(string target, string prefix)` | `string` | Returns the portion of `target` preceding the first occurrence of `prefix`. |
| `substring-after(string target, string suffix)` | `string` | Returns the portion of `target` following the first occurrence of `suffix`. |
| `translate(string src, string from_chars, string to_chars)` | `string` | Replaces characters in `src` found in `from_chars` with corresponding characters from `to_chars`. |
| `string-length(string arg?)` | `number` | Returns the character length of `arg` (or of the current context node when `arg` is omitted). |
| `normalize-space(string arg?)` | `string` | Trims leading/trailing whitespace and collapses internal whitespace runs to a single space (defaults to context node when omitted). |
| `contains(string text, string pattern)` | `boolean` | Evaluates to `true` if `text` contains the substring `pattern`. |
| `starts-with(string text, string prefix)` | `boolean` | Evaluates to `true` if `text` begins with `prefix`. |
| `ends-with(string text, string suffix)` | `boolean` | Evaluates to `true` if `text` ends with `suffix`. |
| `uuid(number len?)` | `string` | Generates an RFC 4122 v4 UUID when called without arguments, or a random alphanumeric token of `len` characters. |
| `digest(string payload, string algo, string encode?)` | `string` | Computes a cryptographic digest (`MD5`, `SHA-1`, `SHA-256`, `SHA-384`, `SHA-512`) formatted as `hex` or `base64` (defaults to `"hex"`; pass `"base64"` explicitly for ODK XForms spec default encoding). |
| `pulldata(string instance_id, string return_field, string key_field, string key_val)` | `string` | Looks up a row in secondary instance `instance_id` where `key_field == key_val` and returns `return_field`. |
| `base64-decode(base64Binary input)` | `string` | Decodes a Base64-encoded binary sequence into its UTF-8 string representation. |

### Boolean Functions

| Function | Return Type | Behavior |
| -------- | ----------- | -------- |
| `if(boolean cond, * when_true, * when_false)` | `*` | Evaluates `cond`; returns `when_true` if true, or `when_false` otherwise (preserving typed values). |
| `coalesce(* arg+)` | `*` | Evaluates one or more arguments lazily left-to-right and returns the first non-empty value (preserving its typed value), or `""` if all arguments are empty. |
| `once(* expr)` | `*` | Evaluates and assigns `expr` only when the target field is currently empty; otherwise retains the existing value. |
| `true()` | `boolean` | Returns boolean constant `true`. |
| `false()` | `boolean` | Returns boolean constant `false`. |
| `boolean(* arg)` | `boolean` | Coerces `arg` to a boolean value according to XPath truthiness rules. |
| `boolean-from-string(string arg)` | `boolean` | Returns `true` strictly when `arg` is `"true"` or `"1"`; returns `false` for all other inputs. |
| `not(boolean arg)` | `boolean` | Negates the boolean value of `arg`. |
| `regex(string target, string pattern)` | `boolean` | Returns `true` if `target` matches the regular expression `pattern`. |
| `checklist(number min, number max, string val*)` | `boolean` | Verifies that the count of truthy answers lies between `min` and `max` inclusive (`-1` disables a bound). |
| `weighted-checklist(number min, number max, [string val, number weight]*)` | `boolean` | Computes the sum of weights for all truthy `val` arguments and checks that the total lies within `[min, max]`. |

### Number Functions

| Function | Return Type | Behavior |
| -------- | ----------- | -------- |
| `number(* arg?)` | `number` | Converts `arg` (or the current context node when omitted) to a numeric value; dates and timestamps convert to fractional days since the Unix epoch (1970-01-01 UTC). |
| `random()` | `number` | Returns a pseudo-random floating-point number in `[0.0, 1.0)`. |
| `int(number arg)` | `number` | Truncates the fractional portion of `arg` toward zero to yield an integer. |
| `floor(number arg)` | `number` | Returns the largest integer value less than or equal to `arg`. |
| `ceiling(number arg)` | `number` | Returns the smallest integer value greater than or equal to `arg`. |
| `sum(node-set nodes)` | `number` | Sums numeric values across `nodes`, skipping empty or missing nodes. |
| `max(node-set nodes*)` | `number` | Returns the maximum numeric value across all provided nodes (`NaN` if empty or any non-empty value is non-numeric). |
| `min(node-set nodes*)` | `number` | Returns the minimum numeric value across all provided nodes (`NaN` if empty or any non-empty value is non-numeric). |
| `round(number val, number places?)` | `number` | Rounds `val` to the specified number of decimal `places` (defaults to `0`). |
| `pow(number base, number exp)` | `number` | Raises `base` to the power of `exp`. |
| `log(number arg)` | `number` | Natural logarithm (ln) of `arg`. |
| `log10(number arg)` | `number` | Base-10 logarithm of `arg`. |
| `abs(number arg)` | `number` | Absolute value of `arg`. |
| `sin(number arg)` | `number` | Sine of `arg` (in radians). |
| `cos(number arg)` | `number` | Cosine of `arg` (in radians). |
| `tan(number arg)` | `number` | Tangent of `arg` (in radians). |
| `asin(number arg)` | `number` | Arc sine of `arg` in radians. |
| `acos(number arg)` | `number` | Arc cosine of `arg` in radians. |
| `atan(number arg)` | `number` | Arc tangent of `arg` in radians. |
| `atan2(number y, number x)` | `number` | Two-argument arc tangent of `y / x` in radians. |
| `sqrt(number arg)` | `number` | Principal square root of `arg`. |
| `exp(number arg)` | `number` | Natural exponential `e^arg`. |
| `exp10(number arg)` | `number` | Base-10 exponential `10^arg`. |
| `pi()` | `number` | Mathematical constant π ≈ 3.141592653589793. |

### Node-set Functions

| Function | Return Type | Behavior |
| -------- | ----------- | -------- |
| `count(node-set nodes)` | `number` | Total number of elements in `nodes`. |
| `count-non-empty(node-set nodes)` | `number` | Number of elements in `nodes` that contain a non-empty value. |
| `position(node target?)` | `number` | Returns the 1-based repeat index of the current context node, or of the single node `target` among its identically named siblings. |
| `last()` | `number` | Returns the context size (number of nodes in the current evaluation context). |
| `instance(string id)` | `node-set` | Resolves the root of secondary instance `id`. Absolute paths inside predicates continue to resolve against the primary record. |
| `current()` | `node-set` | Returns the active question's evaluation context node when referenced inside an `instance(...)` filter predicate. |
| `randomize(node-set nodes, number seed?)` | `node-set` | Randomly permutes `nodes` via the inside-out Fisher-Yates shuffle. Passing `seed` produces a deterministic permutation using a Park-Miller PRNG (non-numeric seeds hash via SHA-256 to a 64-bit signed big-endian integer). |

### Date and Time Functions

| Function | Return Type | Behavior |
| -------- | ----------- | -------- |
| `today()` | `date` (`google.type.Date`) | Current local calendar date (formats as `YYYY-MM-DD` when coerced to string). |
| `now()` | `dateTime` (`google.protobuf.Timestamp`) | Current UTC instant (formats as ISO 8601 UTC `Z` when coerced to string). |
| `format-date(date\|dateTime val, string pattern)` | `string` | Alias of `format-date-time`. Formats `val` using pattern tokens: `%Y` (4-digit year), `%y` (2-digit year), `%m` (0-padded month), `%n` (numeric month), `%b` (English short month `Jan`–`Dec`), `%d` (0-padded day), `%e` (numeric day), `%a` (English short weekday `Sun`–`Sat`), `%H` (24-hr 0-padded hour), `%h` (24-hr hour), `%M` (0-padded minute), `%S` (0-padded second), `%3` (0-padded milliseconds), and `%%` (literal `%`). |
| `format-date-time(date\|dateTime val, string pattern)` | `string` | Alias of `format-date`, supporting the same date and time pattern tokens (`%Y`, `%y`, `%m`, `%n`, `%b`, `%d`, `%e`, `%a`, `%H`, `%h`, `%M`, `%S`, `%3`, `%%`). |
| `date(* val)` | `date` (`google.type.Date`) | Converts a numeric epoch day count or date string into a calendar date (returns `""` on unparsable input or `NaN`). |
| `date-time(* val)` | `dateTime` (`google.protobuf.Timestamp`) | Converts a calendar date, timestamp string, or numeric epoch day count into a UTC timestamp (returns `""` on unparsable input or `NaN`). |
| `decimal-date-time(dateTime val)` | `number` | Converts a timestamp to fractional days elapsed since `1970-01-01T00:00:00Z`. |
| `decimal-time(time val)` | `number` | Converts a time-of-day value to a fractional day in `[0.0, 1.0)` (for example, `12:00` maps to `0.5`). |

### Select, Translation, Repeat, and Geographic Functions

| Function | Return Type | Behavior |
| -------- | ----------- | -------- |
| `selected(string list, string choice)` | `boolean` | Returns `true` if `choice` appears as a token in space-delimited `list`. |
| `selected-at(string list, number idx)` | `string` | Returns the token at 0-based index `idx` in space-delimited `list` (or `""` if out of bounds). |
| `count-selected(node target)` | `number` | Computes the count of selected choice tokens stored in `target`. |
| `jr:choice-name(string choice_val, string\|node field_path)` | `string` | Resolves the localized display label for choice token `choice_val` on question `field_path` (also accepts reversed `(node target, string choice_val)` order; falls back to `choice_val` if unresolved). |
| `jr:itext(string key)` | `string` | Looks up the localized string for `key` in the active language dictionary. |
| `indexed-repeat(node-set target, node-set repeat1, number idx1, ...)` | `node-set` | Selects a specific repeat iteration across any number of nesting levels (any odd argument count ≥ 3, e.g., `repeat1[idx1]/target`). |
| `area(node-set\|geoshape shape)` | `number` | Computes the enclosed surface area in square meters for a polygon `shape`. |
| `distance(node-set\|geoshape\|geotrace path)` / `distance(geopoint p1, geopoint p2, ...)` | `number` | Computes the total geodesic length or perimeter in meters across the coordinates of `path`, or between two or more `geopoint` arguments (`0.0` if any point argument is empty). |
| `geofence(geopoint pt, geoshape polygon)` | `boolean` | Evaluates point-in-polygon inclusion using ray-casting (`true` if `pt` lies inside `polygon`). |
| `intersects(geoshape\|geotrace geom)` | `boolean` | Returns `true` if any segments of `geom` cross or self-intersect. |

## Record Metadata

This section covers submission-level metadata attached to each captured record
instance. Form-level attributes (`form_id`, `version`, etc.) are documented in
[Instances and Data Model](03-instances.md#instances-and-data-model).

In ProtoForms, record metadata is represented as a structured `RecordMetadata`
message (`shared/protos/forms/record_instance.proto`):

```protobuf
message RecordMetadata {
  // Globally unique submission record UUID (RFC 4122 v4), typically prefixed
  // with "uuid:".
  string instance_id = 1;

  // Timestamp when the form entry session was started on the client.
  google.protobuf.Timestamp start_time = 2;

  // Timestamp when the form entry was completed and finalized.
  google.protobuf.Timestamp end_time = 3;

  // Date representing the day the form was completed.
  google.type.Date today = 4;

  // Unique hardware identifier, Android ID, or install UUID of the client
  // device.
  string device_id = 5;

  // International Mobile Subscriber Identity (IMSI) of the client SIM.
  // Note: Highly restricted or unavailable on modern mobile OSs (e.g., Android 10+, iOS).
  string subscriber_id = 6;

  // SIM card serial number (ICCID) of the client device.
  // Note: Highly restricted or unavailable on modern mobile OSs (e.g., Android 10+, iOS).
  string sim_serial = 7;

  // Phone number of the client device.
  // Note: Restricted or unavailable on modern mobile OSs without explicit user consent/permissions.
  string phone_number = 8;

  // Relative filename or URI pointing to the attached audit log file (e.g.,
  // "audit.csv").
  string audit_file_uri = 9;

  // Audit logging telemetry configuration governing background sensor
  // recording.
  AuditConfig audit_config = 10;
}
```

### Preload Attributes

Preloaders populate metadata fields according to predetermined system hooks via
`FieldBinding.preload` (`PreloadType`) and `FieldBinding.preload_param`:

| `PreloadType` | `preload_param` | Value Populated | Trigger Event |
| ------------- | --------------- | --------------- | ------------- |
| `PRELOAD_UID` | *(none)* | `uuid:...` | `EVENT_INSTANCE_FIRST_LOAD` |
| `PRELOAD_TIMESTAMP` | `"start"` (or empty) | Form start timestamp (`Timestamp`) | `EVENT_INSTANCE_FIRST_LOAD` |
| `PRELOAD_TIMESTAMP` | `"end"` | Form completion timestamp (`Timestamp`) | First load / Finalize |
| `PRELOAD_DATE` | `"today"` | Date of form entry (`google.type.Date`) | `EVENT_INSTANCE_FIRST_LOAD` |
| `PRELOAD_TIME` | *(none)* | Current local time of day (`google.type.TimeOfDay`) | `EVENT_INSTANCE_FIRST_LOAD` |
| `PRELOAD_PROPERTY` | `"deviceid"` | Unique device install ID | `EVENT_INSTANCE_FIRST_LOAD` |
| `PRELOAD_PROPERTY` | `"email"` | User email address | `EVENT_INSTANCE_FIRST_LOAD` |
| `PRELOAD_PROPERTY` | `"username"` | Authenticated username | `EVENT_INSTANCE_FIRST_LOAD` |
| `PRELOAD_PROPERTY` | `"phonenumber"` | Device phone number | `EVENT_INSTANCE_FIRST_LOAD` |
| `PRELOAD_PROPERTY` | `"simserial"` | SIM card serial number (ICCID) | `EVENT_INSTANCE_FIRST_LOAD` |
| `PRELOAD_PROPERTY` | `"subscriberid"` | SIM subscriber ID (IMSI) | `EVENT_INSTANCE_FIRST_LOAD` |
| `PRELOAD_CONTEXT` | *(context key)* | Session context parameter provided by the launching application or workflow | `EVENT_INSTANCE_FIRST_LOAD` |

### Audit Configuration

Client audit logging configuration is typed via `AuditConfig`
(`shared/protos/forms/audit_log.proto`):

```protobuf
message AuditConfig {
  // Whether client audit logging is enabled for this form session.
  bool enabled = 1;

  // Minimum time interval in seconds between background GPS location fixes.
  // Lower intervals increase location precision at the cost of higher battery
  // usage.
  int32 location_min_interval_seconds = 2;

  // Maximum acceptable age in seconds for cached GPS readings before requesting
  // a fresh location fix from the hardware sensor.
  int32 location_max_age_seconds = 3;

  // Desired location provider accuracy profile (e.g., "high_accuracy",
  // "balanced", "low_power", "no_power").
  string location_priority = 4;

  // When true, all question edits record old_value and new_value snapshots
  // in the audit trail.
  bool track_changes = 5;

  // Optional comma-separated reason codes or UI prompt instructions required
  // from the enumerator when editing previously answered questions.
  string track_changes_reasons = 6;
}
```

*   `enabled`: Enables client audit telemetry for the form session.
*   `location_min_interval_seconds`: Minimum time interval in seconds between
    background location samples.
*   `location_max_age_seconds`: Maximum acceptable cache age in seconds for
    location readings.
*   `location_priority`: Location tracking accuracy profile string (e.g.,
    `"high_accuracy"`, `"balanced"`, `"low_power"`, `"no_power"`).
*   `track_changes`: When `true`, answer edits record `old_value` and
    `new_value` in the audit trail.
*   `track_changes_reasons`: Optional comma-separated reason codes or prompt
    instructions required when editing previously answered questions (see
    [Client Audit Logs](17-client-audit-logs.md)).
