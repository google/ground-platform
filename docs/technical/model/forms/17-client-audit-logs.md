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

# Client Audit Logs

## Introduction

This specification defines the audit log telemetry recorded by ProtoForms
clients when `AuditConfig` is enabled in `RecordMetadata`. Audit logs track
data collector interactions, question timing, edits, and location breadcrumbs for
quality assurance and verification.

> **Implementation status:** The `AuditConfig`, `AuditEvent`, and `AuditLog`
> protobuf schemas, ProtoJSON/textproto codecs, submission sync mutations, and
> contributor privacy redaction are implemented. Client-side telemetry
> recording, `AuditConfig` XForms XML serialization, and CSV export are not yet
> implemented.

## Audit Log Protobuf Schema

In ProtoForms, audit trails are represented natively as structured `AuditLog`
protocol buffers (`shared/protos/forms/audit_log.proto`):

```protobuf
syntax = "proto3";

package openforis.collectone.v1.forms;

import "google/protobuf/timestamp.proto";
import "shared/protos/forms/types.proto";

message AuditEvent {
  // Event identifier (e.g. "form start", "form exit", "question", "group",
  // "form save", "form finalize").
  string event = 1;

  // Dot- or slash-separated field path of the active question or group (e.g.
  // "household.person[0].age").
  string field_path = 2;

  // Timestamp when interaction with this question/group began or focus was
  // gained.
  google.protobuf.Timestamp start_time = 3;

  // Timestamp when interaction concluded or focus moved to another question.
  google.protobuf.Timestamp end_time = 4;

  // Geospatial coordinate recorded during this event, if location tracking is
  // active.
  GeoPoint location = 5;

  // Value before edit, recorded if track_changes is enabled in AuditConfig.
  string old_value = 6;

  // Value after edit, recorded if track_changes is enabled in AuditConfig.
  string new_value = 7;
}

message AuditLog {
  // Chronological list of recorded audit telemetry events.
  repeated AuditEvent events = 1;
}
```

## CSV Export Format

For compatibility with tabular analysis tools and legacy workflows, clients can
export `AuditLog` messages to CSV according to the following conventions:

-   **Encoding**: UTF-8
-   **Delimiter**: Comma (`,`) with Unix line endings (`\n`)
-   **Quoting**: Fields containing commas, quotes, or newlines are enclosed in
    double quotes (`"`) with embedded quotes escaped as `""`.

### Header Columns

| Column Name | Protobuf Field | Description |
| ----------- | -------------- | ----------- |
| `event` | `AuditEvent.event` | Standard event name (e.g., `form start`, `question`, `group`). |
| `node` | `AuditEvent.field_path` | Dot- or slash-separated field path within the record. |
| `start` | `AuditEvent.start_time` | Milliseconds since Unix epoch UTC. |
| `end` | `AuditEvent.end_time` | Milliseconds since Unix epoch UTC. |
| `latitude` | `AuditEvent.location.latitude` | Latitude in decimal degrees (when location tracking enabled). |
| `longitude` | `AuditEvent.location.longitude` | Longitude in decimal degrees (when location tracking enabled). |
| `accuracy` | `AuditEvent.location.accuracy_meters` | Estimated accuracy in meters (when location tracking enabled). |
| `old-value` | `AuditEvent.old_value` | Field value at start of interaction (when change tracking enabled). |
| `new-value` | `AuditEvent.new_value` | Field value at end of interaction (when change tracking enabled). |
