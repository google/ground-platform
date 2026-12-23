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

# Submission Records

> **Note:** Some features described in this document are not in the current build; they are held out and tracked in #2768.


`SubmissionRecord` (defined in `submission_record.proto`) represents a
finalized, versioned form submission transaction in Open Foris Collect One. It links a form
submission to its parent `SurveyDef`, specific `FormDef` version, and optional
target `EntityRecord`.

## Payload Variants (`oneof payload`)

To support reflection-free runtime inspection as well as opaque transport,
`SubmissionRecord` defines a `oneof payload` supporting two representations:

1.  **`openforis.collectone.v1.forms.RecordInstance record`**: A code-generated
    hierarchical data tree (`RecordNode`, `FieldValue`, `TypedValue`) that
    mobile, web, and server runtimes can traverse without protobuf reflection.
2.  **`bytes raw_payload`**: Serialized protobuf primary record bytes.

```protobuf
enum ReviewStatus {
  REVIEW_STATUS_UNSPECIFIED = 0;
  REVIEW_STATUS_PENDING = 1;
  REVIEW_STATUS_APPROVED = 2;
  REVIEW_STATUS_FLAGGED = 3;
  REVIEW_STATUS_REJECTED = 4;
}

message SubmissionFieldEntryDef {
  string question_name = 1;
  string question_label = 2;
  string answer_value = 3;
}

message SubmissionMediaDef {
  string file_name = 1;
  string mime_type = 2;
  string sha256_hash = 3;
  int64 duration_millis = 4;
  int32 width_px = 5;
  int32 height_px = 6;
}

message SubmissionGeometryPolygonDef {
  string id = 1;
  string submission_id = 2;
  string entity_id = 3;
  string layer_id = 4;
  string form_id = 5;
  string form_title = 6;
  string field_path = 7;
  string question_label = 8;
  string short_map_badge = 9;
  string collector_name = 10;
  reserved 11;  // timestamp_label
  double area_hectares = 12;
  int32 vertex_count = 13;
  reserved 14 to 17;  // normalized_x, normalized_y, width_fraction, height_fraction
  google.type.Color color = 18;
  openforis.collectone.v1.common.Geometry geometry = 19;
}

message SubmissionRecord {
  string submission_id = 1;
  string survey_id = 2;
  string form_id = 3;
  string form_version = 4;
  string entity_id = 5;
  int64 revision = 6;
  openforis.collectone.v1.forms.RecordMetadata metadata = 7;

  oneof payload {
    openforis.collectone.v1.forms.RecordInstance record = 8;
    bytes raw_payload = 9;
  }

  openforis.collectone.v1.common.AuditInfo audit_info = 11;
  bool is_deleted = 12;
  google.protobuf.Timestamp commit_timestamp = 13;
  ReviewStatus review_status = 14;
  bool is_quarantined = 15;
  string entity_label = 16;
  string form_title = 17;
  string collector_name = 18;
  string collector_email = 19;
  reserved 20;  // timestamp_label
  string target_type_label = 21;
  SyncStatus sync_status = 22;  // Defined in entity_record.proto.
  reserved 23 to 25;  // coordinates_label, normalized_x, normalized_y
  repeated SubmissionFieldEntryDef field_entries = 26;
  repeated SubmissionGeometryPolygonDef geometry_polygons = 27;
  google.protobuf.Timestamp client_updated_at = 28;
  google.protobuf.Timestamp server_updated_at = 29;
  openforis.collectone.v1.forms.GeoPoint location = 30;
  repeated SubmissionMediaDef media_attachments = 31;
}
```

## QA/QC Review, Media Attachments, and Denormalized Fields

*   **Review & Quarantine (`review_status = 14`, `is_quarantined = 15`)**:
    Organizers assign QA/QC status (`PENDING`, `APPROVED`, `FLAGGED`, `REJECTED`) and
    may quarantine a submission (or contributor via `SurveyAcl.quarantined_user_ids`)
    so it is excluded from consensus rollups and exports.
*   **Denormalized Preview & Sync Fields (`16–22`, `26–27`)**: `entity_label`,
    `form_title`, `collector_name`, `collector_email`, `target_type_label`,
    `sync_status`, `field_entries` (`SubmissionFieldEntryDef`), and
    `geometry_polygons` (`SubmissionGeometryPolygonDef`, carrying canonical
    `openforis.collectone.v1.common.Geometry` overlays captured inside the form)
    accelerate list cards, map rendering, and offline previews.
*   **Collector Location (`location = 30`)**: The collector's WGS 84 GPS fix
    (`openforis.collectone.v1.forms.GeoPoint` with optional `altitude_meters` and
    `accuracy_meters`) when recording the submission, or unset when unavailable (such
    as on web).
*   **Media Attachments (`media_attachments = 31`)**: `SubmissionMediaDef` lists
    attached photos, video, audio, or files (`file_name`, `mime_type`, `sha256_hash`,
    `duration_millis`, `width_px`, `height_px`). Binary bytes themselves are stored in
    object storage and transferred via `PrepareMediaUpload` / `GetMediaDownloadUrl`.
*   **Contributor Identity Privacy**: When serving submissions to callers below
    `ROLE_SURVEY_ORGANIZER`, the server redacts other contributors' identifying fields
    (`collector_name`, `collector_email`, `geometry_polygons[].collector_name`,
    device/SIM/phone fields and `audit_file_uri` in `metadata`, `record.audit_log`,
    `raw_payload`, and email addresses in `audit_info`) and preserves the stored values
    on edits. See
    [Access Control Lists and Quotas](../survey/04-access-control-and-quotas.md#general-access-sharingpolicy-data-visibility-peerdatavisibility-and-organizations).

## Update Times

A submission records when it was last updated twice, once per clock:

| Field | Set by | Meaning |
| :--- | :--- | :--- |
| `client_updated_at` | The client, on every save | When the collector saved the submission, in the device clock |
| `server_updated_at` | The server, on every accepted `SubmissionMutation` | When the server accepted the last change, in the server clock |
| `commit_timestamp` | The store, on every write | Sync bookkeeping, not stored in the record (see [Sync Engine](../../sync-engine.md)) |

`server_updated_at` is server-owned: the server overwrites whatever a client
sends, and upsert merges ignore it.

Clients show a submission's time as `client_updated_at`, because that is when
the work happened even if the upload came hours later, and fall back to
`server_updated_at`. Rows written before either field existed have neither;
clients fall back to their `commit_timestamp`, and show no time when that is
missing too. The text is the UTC minute (`2026-09-24 08:15 UTC`), formatted on
the client by `formatSubmissionTime` in `:shared:app:domain`.

The display label these times replace, `timestamp_label` (field 20, and field
11 of `SubmissionGeometryPolygonDef`), is reserved: proto3 skips it in rows
that still carry it.

## Example: `SubmissionRecord` Embedding `RecordInstance`

```textproto
submission_id: "uuid:5b9cf8d1-106f-4004-844f-c072d76762ed"
survey_id: "550e8400-e29b-41d4-a716-446655440000"
form_id: "plot_registration"
form_version: "2026091401"
entity_id: "ent-plot-7721"
revision: 1
metadata {
  instance_id: "uuid:5b9cf8d1-106f-4004-844f-c072d76762ed"
  start_time { seconds: 1789351000 }
  end_time { seconds: 1789351420 }
  device_id: "android-install-99182"
}
record {
  form_id: "plot_registration"
  form_version: "2026091401"
  data {
    fields {
      key: "farmer_id"
      value { scalar_value { string_value: "FRM-00412" } }
    }
    fields {
      key: "shade_tree_count"
      value { scalar_value { int32_value: 28 } }
    }
  }
}
audit_info {
  created_by: "uid_112233445"
  create_time { seconds: 1789351425 }
}
is_deleted: false
```
