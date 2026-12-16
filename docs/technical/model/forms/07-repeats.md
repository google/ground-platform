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

# Repeats

Repeats represent sections or question sequences that can be collected multiple
times in a form.

In ProtoForms, repeats are modeled without per-form code generation or protobuf
reflection. In the schema (`RecordSchema`), a repeat is declared as a
`FieldDefinition` with `type: DATA_TYPE_MESSAGE` and `is_repeated: true`. At runtime,
its collected entries are stored in `RecordInstance.data` inside a `RecordNode`
under `FieldValue.repeat_value` (`RecordNodeList`):

```textproto
# Populated repeat entries inside RecordInstance.data
data {
  fields {
    key: "person"
    value {
      repeat_value {
        nodes {
          fields {
            key: "name"
            value { scalar_value { string_value: "Ada" } }
          }
          fields {
            key: "relationship"
            value { scalar_value { string_value: "head" } }
          }
        }
        nodes {
          fields {
            key: "name"
            value { scalar_value { string_value: "Grace" } }
          }
          fields {
            key: "relationship"
            value { scalar_value { string_value: "spouse" } }
          }
        }
      }
    }
  }
}
```

In the `view` definition, a repeat is configured with a `RepeatDef` component:

```textproto
# FormDef excerpt

model {
  primary_instance {
    record_schema {
      fields {
        name: "person"
        type: DATA_TYPE_MESSAGE
        is_repeated: true
        fields {
          name: "name"
          type: DATA_TYPE_STRING
        }
        fields {
          name: "relationship"
          type: DATA_TYPE_STRING
        }
      }
    }
  }
}

view {
  components {
    repeat {
      field_ref: "person"
      label {
        text: "Person"
      }
      components {
        control {
          field_ref: "name"
          type: CONTROL_INPUT
          label {
            text: "Enter name"
          }
        }
      }
      components {
        control {
          field_ref: "relationship"
          type: CONTROL_INPUT
          label {
            text: "Enter relationship"
          }
        }
      }
    }
  }
}
```

When rendered compactly in mobile navigation (e.g., collapsed repeat lists),
clients display the label of the repeat followed by the index or summary label
of the item.

## Creation and Removal of Repeats

By default, users can freely add or remove repeat instances in the UI. Form
engines support several controls:

1.  **Disable User Addition/Removal**: Set `no_add_remove: true` on `RepeatDef`
    to prevent users from adding or deleting instances manually.
2.  **Dynamic Repeat Count**: Set `count_expression` on `RepeatDef` (e.g.,
    `count_expression: "/data/hh_size"`). The form engine dynamically resizes the list
    of repeats to match the evaluated integer value.
3.  **Pre-populated Repeats**: The form definition can include initial default
    repeat instances in `primary_instance.default_values` using
    `FieldValue.repeat_value` (`RecordNodeList`).

```textproto
view {
  components {
    repeat {
      field_ref: "person"
      label {
        text: "Person"
      }
      count_expression: "hh_size"
      no_add_remove: true
      components {
        control {
          field_ref: "name"
          type: CONTROL_INPUT
          label {
            text: "Enter name"
          }
        }
      }
      components {
        control {
          field_ref: "relationship"
          type: CONTROL_INPUT
          label {
            text: "Enter relationship"
          }
        }
      }
    }
  }
}
```

## Default Values and Templates

Initial pre-populated repeat instances are declared in
`primary_instance.default_values` using `repeat_value` (`RecordNodeList`):

```textproto
primary_instance {
  record_schema {
    fields {
      name: "person"
      type: DATA_TYPE_MESSAGE
      is_repeated: true
      fields {
        name: "name"
        type: DATA_TYPE_STRING
      }
      fields {
        name: "relationship"
        type: DATA_TYPE_STRING
      }
    }
  }
  default_values {
    fields {
      key: "person"
      value {
        repeat_value {
          nodes {
            fields {
              key: "relationship"
              value { scalar_value { string_value: "spouse" } }
            }
          }
        }
      }
    }
  }
}
```

`FieldDefinition` does not carry a per-field `default_value`; when a user or
`count_expression` adds a new repeat instance at runtime, the engine initializes
its child fields blank according to `record_schema`. To assign static or
calculated initial values whenever a new repeat instance is inserted, attach
`ActionDef` rules triggered by `EVENT_TYPE_REPEAT_INSERT` (see
[Events and Actions](08-events.md#events-and-actions)).

## Conditional Repeats and References Within an Entry

A `relevant_expression` binding on the repeat node applies to every entry: when it is
`false`, all entries and their questions are non-relevant and excluded from the
submission. Display logic inside a repeat that depends on another question of
the same repeat refers to it relatively, so each entry tests its own answer (the
bind's context node is the node it binds, and this is what pyxform writes for
`${name}` inside a repeat):

```textproto
bindings {
  field_path: "trees"
  relevant_expression: "/data/has_trees = 'yes'"
}
bindings {
  field_path: "trees/tree_notes"
  relevant_expression: "../tree_kind = 'yes'"
}
```

Display logic outside a repeat can't depend on a question inside it, because
each entry has its own answer; the Form editor doesn't offer such questions and
reports existing references.
