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

# Events and Actions

The client runtime emits events during form initialization, record loading,
value edits, and repeat creation. Declarative actions subscribe to these events,
enabling automated timestamps, location capture, and dynamic default assignment.

## Events

The following event types are defined in `openforis.collectone.v1.forms.EventType`:

| Event Enum | String Identifier | Description |
| ---------- | ----------------- | ----------- |
| `EVENT_TYPE_INSTANCE_FIRST_LOAD` | `odk-instance-first-load` | Emitted once when a blank record instance is first initialized. |
| `EVENT_TYPE_INSTANCE_LOAD` | `odk-instance-load` | Emitted whenever a record instance is opened or resumed from storage. |
| `EVENT_TYPE_VALUE_CHANGED` | `xforms-value-changed` | Emitted whenever the answer of the bound field is modified. |
| `EVENT_TYPE_REPEAT_INSERT` | `odk-new-repeat` | Emitted whenever a new repeat iteration is appended to a repeated group. |

```protobuf
enum EventType {
  EVENT_TYPE_UNSPECIFIED = 0;
  EVENT_TYPE_INSTANCE_FIRST_LOAD = 1;
  EVENT_TYPE_INSTANCE_LOAD = 2;
  EVENT_TYPE_VALUE_CHANGED = 3;
  EVENT_REPEAT_INSERT = 4;
}
```

## Actions

Actions specify operations to execute when triggered by one or more events. In
ProtoForms, actions are modeled as strongly typed `ActionDef` messages
(`shared/protos/forms/model_def.proto`):

```protobuf
// Automated operations executed when a lifecycle event fires.
enum ActionType {
  // Unspecified action type.
  ACTION_TYPE_UNSPECIFIED = 0;

  // Evaluates an expression or literal value and assigns it to the target
  // field.
  ACTION_TYPE_SET_VALUE = 1;

  // Requests an asynchronous GPS location fix from the client hardware sensor
  // and stores the resulting GeoPoint in the target field.
  ACTION_TYPE_SET_GEOPOINT = 2;
}

// Declarative rule executing an action in response to a form lifecycle event.
message ActionDef {
  // Stable identifier for sparse mutation addressing.
  string id = 6;

  // Lifecycle event(s) that trigger this action.
  repeated EventType events = 1;

  // Type of operation to execute.
  ActionType type = 2;

  // Path to the destination field where the action result will be written.
  string target_field = 3;

  oneof value_source {
    // Expression evaluated dynamically to compute the value assigned to
    // target_field.
    string value_expression = 4;

    // Static literal constant assigned to target_field when value_expression is
    // not used.
    TypedValue literal_value = 5;
  }

  // Execution/declaration order of this action (0-based).
  int32 sort_order = 7;
}
```

Actions are attached to three containers depending on their triggering event:

*   **`ModelDef.actions`**: Startup events (`EVENT_TYPE_INSTANCE_FIRST_LOAD`,
    `EVENT_TYPE_INSTANCE_LOAD`) and form-level `EVENT_TYPE_REPEAT_INSERT` actions.
*   **`ControlDef.actions`**: Field-level edit events (`EVENT_TYPE_VALUE_CHANGED`).
    The runtime collects `EVENT_TYPE_VALUE_CHANGED` actions exclusively from
    `ControlDef.actions`.
*   **`RepeatDef.actions`**: Repeat insertion events (`EVENT_TYPE_REPEAT_INSERT`)
    scoped to a specific repeat block.

## The `EVENT_TYPE_REPEAT_INSERT` Event

The `EVENT_TYPE_REPEAT_INSERT` event fires whenever a new repeat iteration is
appended to a repeated message field, prior to recalculating dependent
expressions and validation rules.

The snippet below assigns a calculated default value and coordinates to newly
added repeat items based on a preceding field:

```textproto
# Model definition with fields
model {
  primary_instance {
    record_schema {
      fields { name: "my_age" type: DATA_TYPE_INT32 }
      fields {
        name: "person"
        type: DATA_TYPE_MESSAGE
        is_repeated: true
        fields { name: "age" type: DATA_TYPE_INT32 }
        fields { name: "location" type: DATA_TYPE_GEOPOINT }
      }
    }
  }
}

# View definition with repeat and nested actions
view {
  components {
    control {
      field_ref: "my_age"
      type: CONTROL_TYPE_INPUT
      label { text: "Your age" }
    }
  }
  components {
    repeat {
      field_ref: "person"
      actions {
        events: [EVENT_REPEAT_INSERT]
        type: ACTION_TYPE_SET_VALUE
        target_field: "person/age"
        value_expression: "/data/my_age + 2"
      }
      actions {
        events: [EVENT_REPEAT_INSERT]
        type: ACTION_TYPE_SET_GEOPOINT
        target_field: "person/location"
      }
      components {
        control {
          field_ref: "person/age"
          type: CONTROL_TYPE_INPUT
          label { text: "Person's age" }
        }
      }
    }
  }
}
```

## Setting Dynamic Values on Form Load

Initialization actions can capture timestamps or current GPS location when the
form is opened:

```textproto
model {
  actions {
    events: [EVENT_TYPE_INSTANCE_FIRST_LOAD]
    type: ACTION_TYPE_SET_VALUE
    target_field: "start_time"
    value_expression: "now()"
  }
  actions {
    events: [EVENT_TYPE_INSTANCE_FIRST_LOAD]
    type: ACTION_TYPE_SET_GEOPOINT
    target_field: "initial_location"
  }
}
```

## Setting Values on Value Change

To update audit or dependent fields when a specific input changes:

```textproto
view {
  components {
    control {
      field_ref: "my_text"
      type: CONTROL_TYPE_INPUT
      label { text: "Enter note" }
      actions {
        events: [EVENT_TYPE_VALUE_CHANGED]
        type: ACTION_TYPE_SET_VALUE
        target_field: "my_text_changed"
        literal_value { string_value: "Value changed!" }
      }
      actions {
        events: [EVENT_TYPE_VALUE_CHANGED]
        type: ACTION_TYPE_SET_GEOPOINT
        target_field: "my_current_location"
      }
    }
  }
}
```
