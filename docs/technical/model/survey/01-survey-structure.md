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

# Survey Structure

> **Note:** Some features described in this document are not in the current build; they are held out and tracked in #2768.


The top-level `SurveyDef` message (defined in `survey_def.proto`) is the root
organizational container in Open Foris Collect One. It encapsulates one or more ProtoForms
form definitions (`openforis.collectone.v1.forms.FormDef`), lookup tables, and map
configurations. Sharing policies and collaborator permissions are stored separately on
`SurveyAcl` (`acl.proto`; fields 9 and 10 on `SurveyDef` are reserved) and summarized on
`SurveyOverview`.

## Lifecycle States (`SurveyState`)

A survey transitions through four authoring/collection lifecycle states, plus a server-only
tombstone marker:

| State                    | Description                                                                                     |
| ------------------------ | ----------------------------------------------------------------------------------------------- |
| `SURVEY_STATE_DRAFT`     | Staged in draft mode for creation, refinement, and testing without affecting operations.        |
| `SURVEY_STATE_PUBLISHED` | Published release active for mobile synchronization and field/desk data collection.             |
| `SURVEY_STATE_CLOSED`    | Closed survey: collection ended; submissions and entities are read-only.                        |
| `SURVEY_STATE_ARCHIVED`  | Retired survey no longer active for new field data collection.                                  |
| `SURVEY_STATE_DELETED`   | Server-only tombstone marker on `SurveyOverview.state` indicating the survey was trashed or purged, or that the caller lost access. Clients never set `SURVEY_STATE_DELETED`; they move surveys to Trash via `SurveyDef.trash_time` (independent of `state`), which purges automatically after 30 days. |

## Sharing Policies (`SharingPolicy`) and Visibility (`PeerDataVisibility`)

Survey organizers control general access via `SurveyAcl.sharing_policy` and
`SurveyAcl.default_role`, and data collector peer visibility via
`SurveyAcl.peer_data_visibility` (all defined in `survey/acl.proto` and summarized on
`SurveyOverview`; see [Access Control Lists and Quotas](04-access-control-and-quotas.md)):

*   **`SharingPolicy`**:
    *   `SHARING_POLICY_RESTRICTED`: Only the owner and users explicitly invited in `SurveyAcl` can access
        the survey.
    *   `ORGANIZATION`: Every active member of the survey's organization
        (`SurveyDef.organization_id`) can access the survey with `SurveyAcl.default_role`
        (`ROLE_VIEWER` when unset, or `ROLE_DATA_COLLECTOR`). Invalid for personal surveys.
    *   `SHARING_POLICY_ANYONE_WITH_LINK`: Anyone signed in with the survey link or QR code can
        open the survey with `SurveyAcl.default_role` (`ROLE_VIEWER` when unset, or
        `ROLE_DATA_COLLECTOR`).
    *   `SHARING_POLICY_PUBLIC`: Discoverable in the public directory; any signed-in user can access the
        survey with `SurveyAcl.default_role` (`ROLE_VIEWER` when unset, or `ROLE_DATA_COLLECTOR`).
*   **`PeerDataVisibility`**:
    *   `PEER_DATA_VISIBILITY_ALL`: Field collectors can view entities and submissions collected by
        all peers on the map to coordinate coverage and avoid duplicate
        registrations.
    *   `PEER_DATA_VISIBILITY_OWN_ONLY`: Field collectors can only view their own collected
        submissions and entities to preserve respondent confidentiality.

## Form Launch & Multilingual Collect Data Button Configuration (`FormLaunchConfig`)

While XForms (`FormDef`) defines a single static `<h:title>` and has no
native concept of a data-collection launch button, Open Foris Collect One layers
survey-specific form entry points, platform availability, and multilingual
collect data button labels onto `SurveyDef` via `FormLaunchConfig` (in
`survey/form_launch_config.proto`) and `SurveyDef.translations`:

```protobuf
message FormAvailability {
  // Whether the form can be opened and submitted in the Web Console.
  bool web = 1;

  // Whether the form can be opened and submitted in the mobile app.
  bool mobile = 2;
}

message FormLaunchConfig {
  // Target form identifier (`FormDef.form_id`).
  string form_id = 1;

  // Multilingual label for the collect data button used to start collecting data
  // (e.g., "Register Plot", "Record Harvest"). References `SurveyDef.translations`
  // via `LabelDef.text_id`, or falls back to `LabelDef.text` / `FormDef.title`.
  openforis.collectone.v1.forms.LabelDef collect_data_button_label = 2;

  // Optional Material Symbols or vector icon identifier for the collect data button.
  string collect_data_button_icon = 3;

  // Optional: Binds this collect data button to the bottom sheet of entities in the specified
  // Entity Dataset (`EntityDatasetDef.id`), pre-linking new submissions.
  string target_entity_dataset_id = 4;

  // Platforms where the form can be opened. Unset means all platforms.
  FormAvailability availability = 5;

  // Human-readable form title, description, and version for catalog/list previews.
  string title = 6;
  string description = 7;
  string version = 8;

  // Human-readable display name of `target_entity_dataset_id`. Denormalized
  // from EntityDatasetDef.display_name and populated during survey publication.
  string target_dataset_name = 9;

  // Number of questions in the form.
  int32 question_count = 10;

  // Whether collecting this form requires selecting or creating an entity.
  bool requires_entity = 11;

  // Stable editor key (e.g., "f1") when authored in the Survey Editor.
  string editor_key = 12;

  // Display order of this launch action within the survey or entity detail
  // card (0-based).
  int32 sort_order = 13;

  // Singular noun for features of `target_entity_dataset_id` (e.g., "Coffee Parcel").
  string target_type_noun = 14;

  // Whether "Open in Google Earth" is enabled for this form when web data
  // collection is enabled.
  bool open_in_google_earth = 15;
}
```

`survey/form_launch_config.proto` also defines two survey-level companion messages held on
`SurveyDef`:

*   **`FormTemplateOrigin`** (`SurveyDef.form_template_origins = 39`): Records the
    `form_id`, library `template_id`, `template_version`, and whether the form was
    `modified` after being copied from a template.
*   **`FormConceptLinks`** (`SurveyDef.form_concept_links = 21`): Authoritative map per
    `form_id` from field path (e.g., `"/data/commodity"`) to
    `openforis.collectone.v1.common.ConceptRef` (see
    [Concepts and the Dictionary](../library/01-concepts.md)).

## Additional `SurveyDef` Fields

Beyond its core identity (`survey_id`, `title`, `description`, `organization_id`,
`owner_id`, `state`, `version`), forms, entity datasets, map configuration, languages, and
`common.AuditInfo` (fields 1–15; fields 9 and 10 are reserved), `SurveyDef` carries fields
16–39:

| Field(s) | Purpose |
| :--- | :--- |
| `custom_extensions = 16` | Extension data as a `google.protobuf.Struct`, keyed by extension name (reserved for future/vendor extensions). |
| `translations = 17`, `form_launch_configs = 18` | Survey-level multilingual catalog and per-form collect data buttons. |
| `purpose_ids = 19`, `program_ids = 20`, `other_purpose = 33` | Selected Purpose Packs, reporting programs/frameworks, and free-text description when `"other"` is chosen. |
| `form_concept_links = 21`, `form_template_origins = 39` | Authoritative dictionary concept links per form and internal template-origin provenance. |
| `outcome = 22`, `closed_at = 24` | Organizer's `SurveyOutcome` ("What happened with this data?") and close/archive timestamp (`25` reserved). |
| `commit_timestamp = 23`, `saved_revision_number = 26`, `record_version = 36` | Server commit timestamp (display only), sequential saved-revision counter (collector releases), and monotonic record version shared across saved revision, working copy, and ACL for sync comparison. |
| `location_label = 27`, `is_downloaded = 30`, `thumbnail_theme = 31`, `entity_count = 32` | Catalog summary metadata and offline default flag (`28` and `29` reserved). |
| `primary_form_id = 34`, `xforms_xml_by_form_id = 35` | Default runner form ID and serialized XForms XML per form ID for round-trip fidelity across gRPC. |
| `trash_time = 37` | Server-stamped Trash timestamp (30-day retention before automatic purge); unset when not trashed. |
| `quota_limits = 38` | Optional per-survey `QuotaLimits` overriding organization and platform defaults. |

## Survey Catalog Overviews (`SurveyOverview` and `SurveyThumbnailFeature`)

To list surveys and render catalog cards without transferring full `FormDef` schemas,
lookup tables, or working copies, `SurveyService.ListSurveyOverviews`,
`BatchGetSurveyOverviews`, and `SearchPublicSurveys` return lightweight `SurveyOverview`
records (`survey_def.proto`). Each overview copies core identity, lifecycle `state`
(including the server-only `SURVEY_STATE_DELETED` tombstone), `version`, `saved_revision_number`,
`survey_area`, `outcome`, `closed_at`, `has_working_copy`, access summary fields from
`SurveyAcl` (`sharing_policy`, `peer_data_visibility`, `collector_consent_required`,
`collector_consent_text`, `default_role`), `record_version`, `trash_time`, `quota_limits`,
and up to 150 `SurveyThumbnailFeature` items (`entity_id`, `common.Geometry geometry`,
`google.type.Color color`) for rendering map feature thumbnails before the full survey is downloaded.

## Complete `SurveyDef` Example

Below is an example of a complete `SurveyDef` in Protocol Buffer text format
(`textproto`). Access rules (`sharing_policy`, `peer_data_visibility`, `default_role`, and
collaborator entries) are stored in a companion `SurveyAcl` (see
[Access Control Lists and Quotas](04-access-control-and-quotas.md)):

```textproto
survey_id: "550e8400-e29b-41d4-a716-446655440000"
title: "Western Kenya Agroforestry & Shade Tree Census"
description: "Field census of smallholder agroforestry plots and shade tree survival."
organization_id: "org-kenya-forestry-01"
owner_id: "uid_987654321"
state: SURVEY_STATE_PUBLISHED
version: "2026091401"
default_language: "en"
supported_languages: "en"
supported_languages: "sw"

translations {
  languages {
    language: "en"
    is_default: true
    strings {
      key: "register_plot_button"
      value { value: "Register New Plot" }
    }
  }
  languages {
    language: "sw"
    strings {
      key: "register_plot_button"
      value { value: "Sajili Shamba Jipya" }
    }
  }
}

forms {
  form_id: "plot_registration"
  title: "Plot Registration"
  version: "2026091401"
  model {
    primary_instance {
      record_schema {
        name: "plot"
        fields { name: "farmer_id" type: DATA_TYPE_STRING }
        fields { name: "boundary" type: DATA_TYPE_GEOSHAPE }
      }
    }
  }
}

form_launch_configs {
  form_id: "plot_registration"
  collect_data_button_label {
    text_id: "register_plot_button"
    text: "Register New Plot"
  }
  collect_data_button_icon: "add_location_alt"
}

entity_datasets {
  id: "cooperatives"
  display_name: "Farmer Cooperatives"
  type: ENTITY_TYPE_TABULAR
  key_property: "coop_id"
  label_property: "coop_name"
}

map_config {
  initial_center { longitude: 34.7519 latitude: -0.2827 }
  initial_zoom: 12.5
}

audit_info {
  created_by: "uid_987654321"
  create_time { seconds: 1789344000 }
}
```
