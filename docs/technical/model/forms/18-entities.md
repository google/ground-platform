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

# Entities

ProtoForms provides first-class support for **Entities** and **Datasets** (also
known as Entity Lists). An Entity represents a stateful, uniquely-identified
real-world subject (e.g. a patient, clinic, water point, tree, or asset) that
forms can query, create, update, or synchronize offline.

## Glossary

-   **Entity**: A uniquely-identified domain record that forms can query,
    create, or update.
-   **Dataset**: A collection of Entities sharing the same schema.
-   **Entity Property**: A named attribute belonging to an Entity.
-   **Create / Update Conditions**: Boolean expressions (`create_condition` and
    `update_condition` on `EntityDeclaration`) determining whether a submission
    creates a new entity, updates an existing entity, or both.
-   **Offline Entity Sync**: Distributed optimistic concurrency using
    `base_version`, `trunk_version`, and `branch_id`.

## Entity Declaration Schema

Entities are declared using `EntityDeclaration` messages in `ModelDef.entities`
(`shared/protos/forms/model_def.proto`):

```protobuf
syntax = "proto3";

package openforis.collectone.v1.forms;

// Offline synchronization and optimistic concurrency metadata for an entity.
message EntitySyncMetadata {
  // Expression evaluating to the base server version number of the entity
  // being updated.
  string base_version_expression = 1;

  // Expression evaluating to the trunk version: the server version number of
  // the entity that this offline branch of updates started from.
  string trunk_version_expression = 2;

  // Expression evaluating to the local branch ID for offline entity updates.
  string branch_id_expression = 3;
}

// Mapping between a form field and a property in an Entity Dataset.
message EntityPropertyMapping {
  // Stable identifier for sparse mutation addressing (defaults to
  // `entity_property` when unset).
  string id = 3;

  // Destination property name in the Entity Dataset.
  string entity_property = 1;

  // Source field path in the form primary instance.
  string source_field_path = 2;
}

// Configuration declaring how a form submission creates or updates an entity
// in a persistent server-side or offline Entity Dataset.
message EntityDeclaration {
  // Stable identifier for sparse mutation addressing (defaults to `dataset`
  // when unset).
  string id = 8;

  // Name of the target Entity Dataset (e.g., "trees", "households").
  string dataset = 1;

  // Expression evaluating to the globally unique UUID of the entity being
  // created or updated.
  string entity_id_expression = 2;

  // Expression evaluating to the human-readable label of the entity.
  string label_expression = 3;

  // Boolean expression determining whether a new entity should be created upon
  // submission.
  string create_condition = 4;

  // Boolean expression determining whether an existing entity should be updated
  // upon submission.
  string update_condition = 5;

  // Offline optimistic locking and multi-branch synchronization metadata.
  EntitySyncMetadata sync_metadata = 6;

  // Explicit mappings transferring form fields to entity dataset properties.
  repeated EntityPropertyMapping property_mappings = 7;
}
```

Alternatively, field bindings in `ModelDef.bindings` can specify `entity_saveto`
directly (excerpt from `FieldBinding` in `shared/protos/forms/field_binding.proto`):

```protobuf
message FieldBinding {
  string field_path = 1;
  DataType type = 2;
  bool read_only = 3;
  string relevant_expression = 4;
  string calculate_expression = 5;
  string constraint_expression = 6;
  string required_expression = 7;
  string constraint_message = 8;
  string required_message = 9;
  string sms_tag = 10;
  string entity_saveto = 11;
  // ...
}
```

## Example: Entity Creation Form

The following definition creates a new entity in the `clinics` dataset whenever
a facility registration form is completed:

```textproto
form_id: "clinic_registration"
version: "2026090901"
title: "Clinic Registration"

model {
  primary_instance {
    record_schema {
      name: "clinic_registration"
      fields { name: "coordinates" type: DATA_TYPE_GEOPOINT }
      fields { name: "facility_name" type: DATA_TYPE_STRING }
      fields { name: "clinic_id" type: DATA_TYPE_STRING }
    }
  }

  # Generate UUID upon form creation
  actions {
    events: [EVENT_TYPE_INSTANCE_FIRST_LOAD]
    type: ACTION_TYPE_SET_VALUE
    target_field: "clinic_id"
    value_expression: "uuid()"
  }

  # Map field values to entity properties
  bindings { field_path: "coordinates" entity_saveto: "geometry" }
  bindings { field_path: "facility_name" entity_saveto: "facility_name" }

  # Declare entity creation
  entities {
    dataset: "clinics"
    entity_id_expression: "clinic_id"
    label_expression: "facility_name"
    create_condition: "true()"
  }
}
```

## Example: Entity Update Form (Offline-Capable)

Forms updating existing entities bind to a secondary dataset instance and supply
offline branching metadata:

```textproto
form_id: "clinic_capacity_update"
version: "2026090902"
title: "Clinic Bed Capacity Update"

model {
  primary_instance {
    record_schema {
      name: "clinic_capacity_update"
      fields { name: "target_clinic" type: DATA_TYPE_STRING }
      fields { name: "bed_count" type: DATA_TYPE_INT32 }
    }
  }

  # Secondary instance containing existing clinics dataset
  secondary_instances {
    id: "clinics"
    uri: "jr://file-csv/clinics.csv"
  }

  bindings {
    field_path: "bed_count"
    entity_saveto: "bed_count"
  }

  entities {
    dataset: "clinics"
    entity_id_expression: "target_clinic"
    label_expression: "concat(bed_count, ' beds - ', instance('clinics')/root/item[name = /clinic_capacity_update/target_clinic]/facility_name)"
    update_condition: "true()"
    sync_metadata {
      base_version_expression: "instance('clinics')/root/item[name = /clinic_capacity_update/target_clinic]/__version"
      trunk_version_expression: "instance('clinics')/root/item[name = /clinic_capacity_update/target_clinic]/__trunkVersion"
      branch_id_expression: "instance('clinics')/root/item[name = /clinic_capacity_update/target_clinic]/__branchId"
    }
  }
}
```

## Referencing Existing Entities

Entity datasets are bound via `secondary_instances`:

-   **Hosted / Database-Backed Runtimes (e.g., Collect One)**:
    `SecondaryInstance.id` binds directly to the survey's managed Entity Dataset
    (`EntityDatasetDef`). The client runtime resolves `instance('<dataset>')`
    against local indexed `EntityRecord` rows (which natively include reserved
    system properties `entity_id` / `name` / `__id`, `label`, `revision` /
    `__version`, `geometry`, and custom typed properties).
-   **File-Based XForms Runtimes**: Backends serialize the dataset as a
    CSV attachment (`jr://file-csv/<dataset>.csv`) with `name` (UUID), `label`,
    `__version`, and `geometry` (for geospatial datasets) columns, or as a
    GeoJSON attachment (`jr://file-geojson/<dataset>.geojson`).

## Entities in Repeats and Groups

In the current ProtoForms schema (`model_def.proto` and `view_def.proto`),
`EntityDeclaration` is modeled only at the top level via `ModelDef.entities`;
`RepeatDef` does not carry an `entities` field. Top-level declarations can
reference fields inside non-repeated groups via slash-separated paths (for
example, `group_name/field_name`). Creating or updating multiple entities from
within a repeating container is not yet modeled in `RepeatDef` or evaluated by
the entity runtime.
