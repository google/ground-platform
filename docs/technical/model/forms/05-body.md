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

# Form Controls and View

> **Note:** Some features described in this document are not in the current build; they are held out and tracked in #2768.


The `view` (`ViewDef`) message defines how questions and groups are rendered in
the client UI, specifying widget types, appearance styles, labels, hints, and
selection choices.

```textproto
view {
  components {
    control {
      field_ref: "given_name"
      type: CONTROL_INPUT
      label {
        text: "Enter given name:"
      }
    }
  }
  components {
    control {
      field_ref: "family_name"
      type: CONTROL_INPUT
      label {
        text: "Enter family name:"
      }
    }
  }
  components {
    control {
      field_ref: "years_active"
      type: CONTROL_INPUT
      label {
        text: "Years active:"
      }
    }
  }
}
```

## Form Controls

The `ControlType` enum specifies the interactive widget used to gather input:

| `ControlType` | Description |
| ------------- | ----------- |
| `CONTROL_INPUT` | Text, integer, decimal, date, time, and geo entry fields. |
| `CONTROL_SELECT_ONE` | Single-select choice list (radio buttons, dropdown, quick select). |
| `CONTROL_SELECT_MULTIPLE` | Multi-select choice list (checkboxes). |
| `CONTROL_UPLOAD` | Media attachment capture (image, audio, video, file). |
| `CONTROL_TRIGGER` | Confirmation button or checkbox (records `"OK"` when confirmed). |
| `CONTROL_RANGE` | Numeric slider widget with bounds (`start`, `end`, `step`). |
| `CONTROL_RANK` | Ordered ranking widget for sorting choices. |

## UI Container Elements

UI components are organized recursively via `ViewComponent` (which also carries
`id` and `sort_order` for sparse mutations and ordering):

| Element | Message | Description |
| ------- | ------- | ----------- |
| `control` | `ControlDef` | Individual input widget tied to a `field_ref`. |
| `group` | `GroupDef` | Visual container grouping related controls or sub-groups (see [Groups](06-groups.md)). |
| `repeat` | `RepeatDef` | Dynamic repeating section (see [Repeats](07-repeats.md)). |
| `raw_element` | `RawXmlElement` | Unmodeled XML body element (e.g., W3C XForms `<secret>` or a third-party widget) preserved verbatim for XForms round-trip fidelity. |

## Control Fields

Within each `ControlDef`:

| Field | Type | Description |
| ----- | ---- | ----------- |
| `field_ref` | `string` | Target field path within the record schema. |
| `type` | `ControlType` | Widget type (`CONTROL_INPUT`, `CONTROL_SELECT_ONE`, etc.). |
| `label` | `LabelDef` | Primary prompt text, translation `text_id`, and dynamic `outputs`. |
| `hint` | `LabelDef` | Secondary guidance text, translation `text_id`, and dynamic `outputs`. |
| `appearance` | `string` | Space-separated widget styling cues (e.g., `"quick"`, `"likert"`, `"multiline"`). |
| `choices` | `repeated ChoiceItem` | Inline list of choices for selection or ranking. |
| `itemset` | `ItemsetDef` | Dynamic selection choices populated via a [Secondary Instance](03-instances.md#secondary-instances). |
| `range_config` | `RangeConfig` | Bounds and tick configuration for `CONTROL_RANGE` controls. |
| `media_type` | `string` | Accepted MIME media type filter for `CONTROL_UPLOAD` controls (e.g., `"image/*"`, `"audio/*"`, `"application/pdf"`). |
| `intent` | `IntentConfig` | External application intent launch configuration. |
| `actions` | `repeated ActionDef` | Lifecycle actions triggered by UI interactions on this control (e.g., `EVENT_VALUE_CHANGED`). |
| `custom_extensions` | `repeated google.protobuf.Any` | Typed extension payloads for custom widget configurations (currently dropped by client codecs; see [Experimental Features](13-experimental.md)). |
| `geo_config` | `GeoConfig` | Auto-acceptance accuracy thresholds, warning threshold, and mock location settings for geospatial questions. |
| `parent_question_key` | `string` | Optional parent question data name whose selection controls this question's choice options (cascading select). |
| `foreign_attributes` | `repeated ForeignAttribute` | Unmodeled attributes on this control element (both foreign-namespace and unprefixed unknown attributes such as `rows`), preserved for XForms round-trip fidelity. |

The following snippet illustrates a group containing a ranking widget populated
from a dynamic itemset:

```textproto
components {
  group {
    field_ref: "region"
    label {
      text: "Stations"
    }
    components {
      control {
        field_ref: "region/stations"
        type: CONTROL_RANK
        label {
          text: "Order stations by priority"
        }
        hint {
          text: "Arrange stations in {region_code} from highest to lowest priority."
          outputs {
            placeholder_id: "{region_code}"
            value_expression: "/data/region/code"
          }
        }
        itemset {
          instance_id: "stations"
          nodeset_filter: "region = /data/region/code"
          value_ref: "code"
          label_ref: "station_name"
          randomize: true
        }
      }
    }
  }
}
```

`ItemsetDef` also supports `random_seed_expression` for deterministic
randomization and `nodeset_path` when a secondary instance uses a custom XML
element hierarchy instead of the default `root/item`.

### Cascading Selects

A cascading select lists only the choices allowed by an earlier choice question's
answer (for example, regions filtered by country). The Form editor stores the
link in two places:

*   `ControlDef.parent_question_key` names the parent question's data name.
*   Each choice's `parent_value` (the `parent_value` column of the question's
    choice instance) names the parent choice it belongs to. A choice without a
    parent value is listed under every parent answer.

The published itemset filters on both, so any XForms runtime lists the right
rows:

```xpath
instance('region')/root/item[string-length(parent_value) = 0 or selected(/data/country, parent_value)]
```

`selected()` makes a select-multiple parent list the choices of every selected
parent value, and dataset-backed choice lists match on `parent_value`, a column
named after the parent question, or `parent`. A parent in the child's own repeat
is addressed as `current()/../country`, so each repeat instance filters on its
own answer.

When the parent answer changes, the mobile and web runners clear (or, for
select-multiple children, trim) child answers the new parent answer no longer
allows, and cascade to grandchildren. XLSForm `choice_filter` cascades without
a `parent_question_key` are pruned the same way against the engine's filtered
itemset rows. On import, `<column> = <parent>` and
`selected(<parent>, <column>)` itemset predicates become editor cascades.

### Range Configuration

For `CONTROL_RANGE` controls, `RangeConfig` defines the slider behavior:

```protobuf
message RangeConfig {
  // Minimum bound of the range (inclusive).
  double start = 1;

  // Maximum bound of the range (inclusive).
  double end = 2;

  // Increment step size between selectable values.
  double step = 3;

  // Visual tick mark interval along the slider track.
  double tick_interval = 4;
}
```

### Geospatial Configuration

For geospatial capture controls (`GEOPOINT`, `GEOTRACE`, `GEOSHAPE`),
`GeoConfig` defines sensor auto-acceptance accuracy, UI uncertainty warning
thresholds, and mock provider settings corresponding to XForms attributes:

```protobuf
message GeoConfig {
  // Target horizontal accuracy threshold in meters for auto-acceptance
  // (XForms `accuracyThreshold` attribute, XLSForm `capture-accuracy` / `body::accuracyThreshold`).
  double accuracy_threshold_meters = 1;

  // Horizontal accuracy threshold in meters above which the UI displays an
  // uncertainty warning (XForms `unacceptableAccuracyThreshold` attribute, XLSForm
  // `warning-accuracy` / `body::unacceptableAccuracyThreshold`).
  double warning_threshold_meters = 2;

  // Whether mock location provider readings are accepted (XLSForm
  // `allow-mock-accuracy=true`).
  bool allow_mock_accuracy = 3;
}
```

```textproto
components {
  control {
    field_ref: "plot/boundary_point"
    type: CONTROL_INPUT
    label {
      text: "Record parcel boundary vertex"
    }
    geo_config {
      accuracy_threshold_meters: 5.0
      warning_threshold_meters: 20.0
      allow_mock_accuracy: false
    }
  }
}
```

#### Enforcing Hard Constraints, Proximity, and Hardware GPS

While `GeoConfig` governs the interactive client capture dialog (auto-acceptance
and warnings), hard validation gates and proximity rules are enforced using
standard XForms bindings and appearances:

*   **Hard GPS Accuracy Guardrail**: Configured in
    `FieldBinding.constraint_expression` using the XPath `selected-at()`
    function: `selected-at(., 3) <= 5.0` (with a user-friendly
    `constraint_message`).
*   **Proximity Guardrail**: Configured in `FieldBinding.constraint_expression`
    using the XForms XPath `distance()` function: `distance(.,
    /data/target_entity_location) <= 15.0`.
*   **Hardware GPS Requirement**: Controlled via `ControlDef.appearance` across
    `TYPE_GEOPOINT`, `TYPE_GEOTRACE`, and `TYPE_GEOSHAPE`. Omitting a pannable
    map appearance (`placement-map`, `map`, `maps`, or `walk-or-draw`) forces
    the client to use hardware GNSS sensor readings exclusively (requiring live
    GPS fixes for points and walked GNSS tracking for lines/polygons), disabling
    manual map reticle and vertex placement.

## Appearances

The visual styling and layout of form controls, groups, and repeats are
customized using the space-separated `appearance` string. All appearance tokens
are preserved verbatim on `ControlDef.appearance`, `GroupDef.appearance`, and
`RepeatDef.appearance` across XForms XML, ProtoJSON, and textproto round trips.

In the current Compose UI, the following appearance keywords have dedicated
runtime behavior:

*   **Selection**: `quick`, `likert`, `add-entity`
*   **Groups & layout**: `field-list`
*   **Text input**: `multiline`
*   **Geospatial**: `placement-map`, `map`, `maps`, `walk-or-draw`
*   **Media capture**: `new`, `new-front`, `selfie`

Other standard XLSForm appearance keywords (such as `compact`, `minimal`,
`table-list`, `bearing`, and `image-map`) round-trip cleanly in the model but do
not yet have dedicated UI widget implementations. External application launches
are modeled explicitly through `IntentConfig` (`ControlDef.intent` /
`GroupDef.intent`) rather than `ex:` appearance strings.
