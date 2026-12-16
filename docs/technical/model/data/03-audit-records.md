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

# Audit Records and Provenance

Open Foris Collect One maintains two levels of server-side audit tracking across two
proto files:

1.  **`AuditInfo`** (`shared/protos/common/audit_info.proto`, package
    `openforis.collectone.v1.common`): Resource-level creation and modification
    timestamps and actor UIDs embedded on `SurveyDef`, `EntityRecord`,
    `SubmissionRecord`, and library entries (`ConceptDef`, `FormTemplateDef`,
    `PurposePackDef`).
2.  **`AuditRecord`** (`shared/protos/data/audit_record.proto`, package
    `openforis.collectone.v1.data`): Platform-wide append-only audit log entries
    recording mutations (`AUDIT_ACTION_CREATE`, `AUDIT_ACTION_UPDATE`, `AUDIT_ACTION_SOFT_DELETE`, `AUDIT_ACTION_RESTORE`, `AUDIT_ACTION_PUBLISH`)
    along with attribute-level before-and-after snapshots (`FieldDelta`).

## Schema Definitions

```protobuf
// shared/protos/common/audit_info.proto (openforis.collectone.v1.common)
message AuditInfo {
  string created_by = 1;
  google.protobuf.Timestamp create_time = 2;
  string last_modified_by = 3;
  google.protobuf.Timestamp last_modify_time = 4;
}

// shared/protos/data/audit_record.proto (openforis.collectone.v1.data)
message FieldDelta {
  string old_value = 1;
  string new_value = 2;
}

message AuditRecord {
  string audit_id = 1;
  string survey_id = 2;
  string target_type = 3;
  string target_id = 4;
  google.protobuf.Timestamp timestamp = 5;
  string actor_id = 6;
  openforis.collectone.v1.survey.Role actor_role = 7;

  enum AuditAction {
    AUDIT_ACTION_UNSPECIFIED = 0;
    CREATE = 1;
    UPDATE = 2;
    SOFT_DELETE = 3;
    RESTORE = 4;
    PUBLISH = 5;
  }
  AuditAction action = 8;

  map<string, FieldDelta> field_deltas = 9;
  string client_platform = 10;
  string client_version = 11;
  google.protobuf.Timestamp commit_timestamp = 12;
}
```

## Queries, Mutation Logs, and Client Session Audits

*   **Querying audit records**: `DataService.ListAuditRecords`
    (`shared/protos/data/audit_queries.proto`) lists `AuditRecord` entries in query or
    delta sync mode scoped by optional `survey_id` and `target_id`.
*   **Upload queue & idempotency watermarks**: `shared/protos/data/mutation_log.proto`
    defines `MutationLogRecord` (queried via `DataService.ListMutationLogs` for the
    unified Uploads queue) and `AppliedMutationWatermark` (returned by
    `DataService.GetAppliedMutations` per client install and mutation scope to confirm
    applied offline mutations).
*   **Client-side question telemetry**: Question-level interaction timing and location
    breadcrumbs recorded while filling out a form are modeled separately in ProtoForms;
    see [Client Audit Logs](../forms/17-client-audit-logs.md).

## Example: `AuditRecord` for a Submission Edit

```textproto
audit_id: "aud-99887766-5544-3322-1100"
survey_id: "550e8400-e29b-41d4-a716-446655440000"
target_type: "SUBMISSION"
target_id: "uuid:5b9cf8d1-106f-4004-844f-c072d76762ed"
timestamp { seconds: 1789352000 }
actor_id: "uid_987654321"
actor_role: ROLE_SURVEY_ORGANIZER
action: UPDATE
field_deltas {
  key: "shade_tree_count"
  value {
    old_value: "28"
    new_value: "30"
  }
}
client_platform: "WEB_CONSOLE"
client_version: "2.4.0"
```
