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

# Structure

> **Note:** Some features described in this document are not in the current build; they are held out and tracked in #2768.


A ProtoForms definition is organized around a root `FormDef` message containing
form-level metadata (`form_id`, `title`, `version`, `default_language`,
`custom_extensions`, and `sort_order`) alongside two principal sub-messages:

*   **`model`** (`ModelDef`):
    *   **`primary_instance`**: Defines the typed record schema and default
        values captured by the form.
    *   **`secondary_instances`**: Static or external lookup datasets for choice
        options and cascading selects.
    *   **`bindings`**: Rules for individual fields including *data type,
        required conditions, relevancy (skip logic), validation constraints,
        calculations, preloads,* and metadata mappings.
    *   **`translations`**: Multi-lingual text and media dictionaries.
    *   **`actions`**: Automated lifecycle event triggers (e.g. setting
        timestamps or geopoints on form load).
    *   **`entities`**: Declarations for creating or updating dataset entities
        upon submission.
    *   **`metadata`**: Standard form metadata header configuration, preloads,
        and audit parameters.
    *   **`submission`**: Submission endpoint and transmission policies.
    *   **`custom_extensions`**: Typed `google.protobuf.Any` extension payloads
        (currently dropped by client codecs; see
        [Introduction](00-introduction.md#round-trip-compatibility-and-metadata-preservation)).
    *   **`xforms_version`** and **`entities_version`**: Optional non-default
        ODK XForms and ODK Entities specification version strings from
        `<model>`.
    *   **`foreign_attributes`**: Unmodeled attributes on `<model>`, preserved
        for XForms round-trip fidelity.
*   **`view`** (`ViewDef`):
    *   Contains the display hierarchy of `ViewComponent` entries—interactive
        controls (*inputs, selects, ranges, uploads, triggers, rankings*),
        groups, repeats, and verbatim `raw_element` (`RawXmlElement`) blocks
        for unmodeled XML body elements.

```mermaid
graph TD
  FormDef["FormDef (Root Form Definition)"]

  subgraph ModelDef["model (ModelDef)"]
    PrimaryInstance["primary_instance (PrimaryInstance)"]
    RecordSchema["record_schema (RecordSchema)"]
    DefaultValues["default_values (RecordNode)"]
    SecondaryInstances["secondary_instances (SecondaryInstance[])"]
    FieldBindings["bindings (FieldBinding[])"]
    Translations["translations (TranslationCatalog)"]
    Actions["actions (ActionDef[])"]
    Entities["entities (EntityDeclaration[])"]
    Metadata["metadata (RecordMetadata)"]
    Submission["submission (SubmissionConfig)"]

    PrimaryInstance --> RecordSchema
    PrimaryInstance --> DefaultValues
  end

  subgraph ViewDef["view (ViewDef)"]
    ViewComponents["components (ViewComponent[])"]
    ControlDef["control (ControlDef)"]
    GroupDef["group (GroupDef)"]
    RepeatDef["repeat (RepeatDef)"]
    RawXmlElement["raw_element (RawXmlElement)"]

    ViewComponents --> ControlDef
    ViewComponents --> GroupDef
    ViewComponents --> RepeatDef
    ViewComponents --> RawXmlElement
    GroupDef -.->|"nested components"| ViewComponents
    RepeatDef -.->|"nested components"| ViewComponents
  end

  subgraph Runtime["Runtime Submission Output"]
    RecordInstance["RecordInstance (Submission Payload)"]
    RecordData["data (RecordNode)"]
    AuditLog["audit_log (AuditLog)"]

    RecordInstance --> RecordData
    RecordInstance --> AuditLog
  end

  FormDef --> ModelDef
  FormDef --> ViewDef

  ControlDef -.->|"field_ref"| FieldBindings
  FieldBindings -.->|"field_path"| RecordSchema
  ControlDef -.->|"itemset"| SecondaryInstances
  ControlDef -.->|"label.text_id"| Translations
  FormDef ==>|"collects & validates"| RecordInstance
```

The following `textproto` snippet illustrates a complete ProtoForms definition
for a sample survey ("Survey Form"):

```textproto
# ProtoForms Form Definition (Text Format)

form_id: "survey_form"
title: "Survey Form"
version: "2025010101"

model {
  primary_instance {
    record_schema {
      fields {
        name: "given_name"
        type: TYPE_STRING
      }
      fields {
        name: "family_name"
        type: TYPE_STRING
      }
      fields {
        name: "years_active"
        type: TYPE_INT32
      }
      fields {
        name: "meta"
        type: TYPE_MESSAGE
        fields {
          name: "instanceID"
          type: TYPE_STRING
        }
        fields {
          name: "instanceName"
          type: TYPE_STRING
        }
      }
    }
  }

  bindings {
    field_path: "given_name"
    type: TYPE_STRING
    required_expression: "true()"
  }
  bindings {
    field_path: "family_name"
    type: TYPE_STRING
  }
  bindings {
    field_path: "years_active"
    type: TYPE_INT32
  }
  bindings {
    field_path: "meta/instanceID"
    type: TYPE_STRING
    preload: PRELOAD_UID
  }
  bindings {
    field_path: "meta/instanceName"
    type: TYPE_STRING
    read_only: true
    calculate_expression: "concat(given_name, ' ', family_name)"
  }
}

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

Within this unified schema:

*   The form title, identifier (`form_id`), `version`, `default_language`,
    `custom_extensions`, and `sort_order` are first-class fields on `FormDef`.
    Repeated collection items across `FormDef` and `RecordInstance`
    (`FieldDefinition`, `SecondaryInstance`, `FieldBinding`,
    `ForeignAttribute`, `ActionDef`, `EntityDeclaration`,
    `EntityPropertyMapping`, `ViewComponent`, `ChoiceItem`, `OutputFragment`,
    and `RecordNode`) carry a stable `id` (and `sort_order` on ordered items)
    so sparse `delete` and `upsert` proto mutations can address individual
    items deterministically without replacing entire lists.
    `LanguageTranslation` has no `id` field and is instead keyed by `language`
    (with `sort_order` for display ordering).
*   External applications and intents are declared with typed `intent`
    (`IntentConfig`) fields on `ControlDef` and `GroupDef`.
*   Multi-lingual dictionaries are encapsulated inside `model.translations` (see
    [Translations](09-translations.md)).
