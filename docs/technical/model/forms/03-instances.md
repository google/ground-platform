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

# Instances and Data Model

A form model specifies a single **primary instance** alongside zero or more
**secondary instances**. The primary instance defines the typed schema and
default state for submission records produced by the form, whereas secondary
instances supply read-only reference tables for choice lists, lookups, and
cascading filters.

## Primary Instance

The *primary instance* defines the schema, field hierarchy, and default values
of the record using `RecordSchema` and `RecordNode` within `PrimaryInstance`. To
ensure clients and servers never need to rely on Protocol Buffer reflection or
per-form code generation, all submitted form data is represented by the standard
code-generated `openforis.collectone.v1.forms.RecordInstance` message.

The following example shows a primary instance definition alongside its
populated `RecordInstance` payload:

```textproto
# Schema and Default Values inside FormDef.model.primary_instance

primary_instance {
  record_schema {
    name: "household"
    fields {
      name: "member"
      type: TYPE_MESSAGE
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
    }
  }
  default_values {
    fields {
      key: "member"
      value {
        node_value {
          fields {
            key: "years_active"
            value {
              scalar_value {
                int32_value: 1
              }
            }
          }
        }
      }
    }
  }
}
```

When a user completes and submits the form, the client runtime serializes the
captured answers into a `openforis.collectone.v1.forms.RecordInstance` message:

```textproto
form_id: "household"
form_version: "2026091301"
metadata {
  instance_id: "uuid:f81d4fae-7dec-11d0-a765-00a0c91e6bf6"
}
data {
  fields {
    key: "member"
    value {
      node_value {
        fields {
          key: "given_name"
          value { scalar_value { string_value: "Ada" } }
        }
        fields {
          key: "family_name"
          value { scalar_value { string_value: "Lovelace" } }
        }
        fields {
          key: "years_active"
          value { scalar_value { int32_value: 12 } }
        }
      }
    }
  }
}
```

Any value specified in `default_values` acts as the initial default value. When
rendered, the corresponding form control displays this default value to the
user. Default values for binary media fields hold
[file endpoint URIs](11-uri.md#file-endpoints).

### Form-Level Attributes

In legacy XForms, attributes on the primary instance root node served multiple
purposes. In ProtoForms, form identity fields live directly on `FormDef`, while
compact SMS representation settings live on `RecordSchema`
(`FormDef.model.primary_instance.record_schema`):

| Field | Message | Description |
| ----- | ------- | ----------- |
| `form_id` | `FormDef` | Unique ID identifying the form definition on the server. [required] |
| `version` | `FormDef` | Form version string (e.g., `"2024090101"`), used for tracking revisions and submissions. |
| `sms_prefix` | `RecordSchema` | Optional string prefix included in compact text representations (e.g., SMS). |
| `sms_delimiter` | `RecordSchema` | Character separating field tags and values in compact text encoding (defaults to `" "`). |

### Metadata

Standard record metadata is stored in `RecordMetadata` (on `ModelDef.metadata`
and `RecordInstance.metadata`):

*   `instance_id`: Globally unique identifier (UUID, typically prefixed with
    `"uuid:"`) for this submission record.
*   `start_time`: Timestamp when the form entry session started.
*   `end_time`: Timestamp when the form entry was completed and finalized.
*   `today`: Calendar date (`google.type.Date`) when the form was completed.
*   `device_id`: Unique device or install identifier.
*   `subscriber_id`: SIM subscriber ID (IMSI), when available.
*   `sim_serial`: SIM card serial number (ICCID), when available.
*   `phone_number`: Client device phone number, when available.
*   `audit_file_uri`: Relative filename or URI referencing the attached audit
    log file (e.g., `"audit.csv"`).
*   `audit_config`: Telemetry configuration (`AuditConfig`) governing client
    audit logging (recorded events live in `RecordInstance.audit_log`; see
    [Client Audit Logs](17-client-audit-logs.md)).

In XForms forms that define `meta/instanceName`, it is modeled as a regular
calculated `FieldBinding` inside `ModelDef.bindings` rather than a dedicated
`RecordMetadata` field. Entity create/update rules are declared in
`ModelDef.entities` (see [Entities](18-entities.md)).


## Secondary Instances

Secondary instances supply immutable lookup tables accessible from XPath
expressions via `instance('id')` (for example,
`instance('regions')/root/item[country='ca']`).

### Internal Secondary Instances

An internal secondary instance is embedded directly within
`FormDef.model.secondary_instances`. Each `SecondaryInstance` stores structured
inline `rows` (`repeated RecordNode`, where each row holds `fields` mapping
column names to `FieldValue` entries) along with optional `root_name` (defaults
to `"root"`), `item_name` (defaults to `"item"`), and `sort_order` fields. Row
values may reference [translated strings](09-translations.md) or
[media](10-media.md) identifiers.

The snippet below defines two embedded lookup tables (`regions` and `districts`)
in Protocol Buffer text format:

```textproto
secondary_instances {
  id: "regions"
  rows {
    fields { key: "code" value { scalar_value { string_value: "on" } } }
    fields { key: "country" value { scalar_value { string_value: "ca" } } }
    fields { key: "text_id" value { scalar_value { string_value: "static_instance-regions-0" } } }
  }
  rows {
    fields { key: "code" value { scalar_value { string_value: "qc" } } }
    fields { key: "country" value { scalar_value { string_value: "ca" } } }
    fields { key: "text_id" value { scalar_value { string_value: "static_instance-regions-1" } } }
  }
  rows {
    fields { key: "code" value { scalar_value { string_value: "by" } } }
    fields { key: "country" value { scalar_value { string_value: "de" } } }
    fields { key: "text_id" value { scalar_value { string_value: "static_instance-regions-2" } } }
  }
  rows {
    fields { key: "code" value { scalar_value { string_value: "sn" } } }
    fields { key: "country" value { scalar_value { string_value: "de" } } }
    fields { key: "text_id" value { scalar_value { string_value: "static_instance-regions-3" } } }
  }
}

secondary_instances {
  id: "districts"
  rows {
    fields { key: "code" value { scalar_value { string_value: "ottawa" } } }
    fields { key: "region" value { scalar_value { string_value: "on" } } }
    fields { key: "country" value { scalar_value { string_value: "ca" } } }
  }
  rows {
    fields { key: "code" value { scalar_value { string_value: "montreal" } } }
    fields { key: "region" value { scalar_value { string_value: "qc" } } }
    fields { key: "country" value { scalar_value { string_value: "ca" } } }
  }
  rows {
    fields { key: "code" value { scalar_value { string_value: "munich" } } }
    fields { key: "region" value { scalar_value { string_value: "by" } } }
    fields { key: "country" value { scalar_value { string_value: "de" } } }
  }
  rows {
    fields { key: "code" value { scalar_value { string_value: "leipzig" } } }
    fields { key: "region" value { scalar_value { string_value: "sn" } } }
    fields { key: "country" value { scalar_value { string_value: "de" } } }
  }
}
```

### External Secondary Instances

An external secondary instance references an out-of-band dataset via `uri`:

```textproto
secondary_instances {
  id: "countries"
  uri: "jr://file-csv/countries.csv"
}
```

Supported external formats include:

1.  **CSV files** (`jr://file-csv/...`).
2.  **GeoJSON files** (`jr://file/...` or `jr://file-geojson/...` with
    `.geojson` extension).
3.  **XML files** (`jr://file/...` with `.xml` extension, for legacy XForms
    compatibility).

#### Hosted Entity Datasets and Database-Backed Runtimes

In hosted, database-backed survey platforms (such as Collect One), secondary
instances are **not stored as static CSV or GeoJSON files**. Instead, external
datasets are managed at the survey level as structured **Entity Datasets**
(`EntityDatasetDef` populated with versioned `EntityRecord` rows).

*   **Implicit Runtime Binding**: When evaluating XPath expressions such as
    `instance('stations')/root/item[code='CH-ZRH']/station_name` or
    `pulldata('stations', 'station_name', 'code', 'CH-ZRH')`, the form engine
    resolves `SecondaryInstance.id` (`"stations"`) through the
    `SecondaryInstanceProvider` SPI (which supports indexed equality pushdown
    via `lookupByEquality`) without materializing a CSV file on disk.
    *Implementation note:* `shared/core` currently ships
    `InMemorySecondaryInstanceProvider`; a local SQLite / IndexedDB entity
    provider is planned and not yet wired into client runners.
*   **XForms / XLSForm Round-Tripping**: The `uri` field (e.g.,
    `jr://file-csv/stations.csv`) acts as a logical binding and serialization
    descriptor. When importing an XLSForm (`select_one_from_file stations.csv`),
    the platform ingests the attachment into a managed Data table
    (`EntityDatasetDef`); when exporting to XForms, the platform emits
    `<instance id="stations" src="jr://file-csv/stations.csv"/>` and
    dynamically serializes the Data table records into a companion CSV or
    GeoJSON attachment.

#### CSV Secondary Instances

External CSV datasets are referenced via the `jr://file-csv/` URI prefix:

```textproto
secondary_instances {
  id: "stations"
  uri: "jr://file-csv/stations.csv"
}
```

Processors parse CSV files with comma, semicolon, or tab delimiters into
structured rows where each column header becomes a field name. For example:

```csv
code,station_name,elevation_m,location
CH-ZRH,Zurich Central,408,47.3779 8.5402 408 0
CH-GVA,Geneva Cornavin,375,46.2102 6.1424 375 0
```

This CSV document maps directly to the following structured dataset:

```textproto
rows {
  fields { key: "code" value { scalar_value { string_value: "CH-ZRH" } } }
  fields { key: "station_name" value { scalar_value { string_value: "Zurich Central" } } }
  fields { key: "elevation_m" value { scalar_value { string_value: "408" } } }
  fields { key: "location" value { scalar_value { string_value: "47.3779 8.5402 408 0" } } }
}
rows {
  fields { key: "code" value { scalar_value { string_value: "CH-GVA" } } }
  fields { key: "station_name" value { scalar_value { string_value: "Geneva Cornavin" } } }
  fields { key: "elevation_m" value { scalar_value { string_value: "375" } } }
  fields { key: "location" value { scalar_value { string_value: "46.2102 6.1424 375 0" } } }
}
```

#### GeoJSON Secondary Instances

GeoJSON feature collections are referenced using `jr://file/` or
`jr://file-geojson/` URIs ending in `.geojson`:

```textproto
secondary_instances {
  id: "parcels"
  uri: "jr://file/parcels.geojson"
}
```

GeoJSON `Feature` entries are parsed into structured rows with their primitive
`properties` (and top-level `id`, if not already in `properties`) stored as
`string_value` fields. Feature `geometry` values (`Point`, `LineString`, and
`Polygon` outer ring) are formatted as ODK coordinate strings (`lat lon alt 0`,
with `; `-separated vertices for lines and polygons) and stored under the
`"geometry"` key in `TypedValue.string_value`, matching ODK XForms GeoJSON
secondary instance semantics so geographic XPath functions can consume them
directly.
