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

# URIs

Throughout ProtoForms, URIs refer to media, external tables, and virtual state
within a client's sandboxed environment. ProtoForms retains the `jr://`
(JavaRosa / XForms compatible) URI prefix to address these sandboxed assets.

## File Endpoints

File endpoint URIs point to packaged or synchronized assets on the local device
or runtime sandbox, or embed self-contained choice images inline:

| URI Format | Description |
| ---------- | ----------- |
| `jr://images/<asset_path>.png` | Image resource (PNG, JPEG, GIF, SVG, WebP). |
| `data:<mimeType>;base64,<base64>` | Inline base64 data URI used by Collect One for self-contained user-authored choice images stored in a form's choice secondary instance. |
| `jr://audio/<asset_path>.mp3` | Audio clip or voice prompt (MP3, AAC, OGG, WAV). |
| `jr://video/<asset_path>.mp4` | Video resource (MP4, WebM). |
| `jr://file-csv/<asset_path>.csv` | Delimited CSV table resource. |
| `jr://file/<asset_path>.geojson` or `jr://file-geojson/<asset_path>.geojson` | GeoJSON feature collection for spatial queries. |
| `jr://file/<asset_path>.xml` | Legacy XML resource (supported for backward compatibility). |

In hosted, database-backed survey runtimes (such as Collect One), dataset URIs
like `jr://file-csv/<id>.csv` and `jr://file-geojson/<id>.geojson` act as
logical serialization bindings for XForms round-tripping; at runtime,
expressions referencing `instance('<id>')` resolve through the
`SecondaryInstanceProvider` SPI against the form's lookup datasets without
reading static files from disk. *(Implementation note: `shared/core` currently
provides `InMemorySecondaryInstanceProvider`; a local SQLite / IndexedDB
provider backed by `EntityDatasetDef` / `EntityRecord` is planned and not yet
wired into client runners.)*

## Virtual Endpoints

Virtual endpoints represent dynamic or computed data structures maintained by
the form runtime rather than static files on disk:

| URI Format | Description |
| ---------- | ----------- |
| `jr://instance/last-saved` | Resolves to the most recently finalized or saved record instance for this form. Commonly referenced in initial calculations or `EVENT_TYPE_INSTANCE_FIRST_LOAD` actions to auto-fill repetitive fields across consecutive form entries. |

*(Implementation note: `FormEngine` supports evaluating
`instance('last-saved')/data/...` when the caller supplies a `"last-saved"`
table in `SecondaryInstanceProvider`, though client form runners do not yet
automatically inject the prior saved submission.)*
