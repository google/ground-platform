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

# Server: Cloud Spanner Schema

Authors: [Gino Miceli](https://github.com/gino-m) \
Status: Implemented (partial — live on Cloud Spanner; see [Status](#status)) \
Last modified: 2026-12-13

## Summary

This document specifies the Cloud Spanner schema backing the user data service
([schema.sql](../../../server/src/main/resources/spanner/schema.sql), applied by
[SpannerSchema.kt](../../../server/src/main/kotlin/org/openforis/collectone/server/data/SpannerSchema.kt)),
along with planned second-stage tables and query indexes tracked under
[Implementation Plan](#implementation-plan). Each synced record is
stored in a typed `PROTO` column. Every column Spanner keys, filters, or sorts
on is a `STORED` generated column derived from that proto. Primary keys are
client-generated UUIDs stored in the native `UUID` type, and surveys are the
main interleaving root. A commit-timestamp column on every synced table, plus
`(scope…, CommitTs, Id)` interleaved indexes, turns delta mode into cheap range
scans. Sync tokens are anchored on Spanner **read timestamps**, which keeps them
gap-free. Replays are detected with one `client_seq` watermark per client and
scope; no mutation log is stored.

This design builds on [sync-engine.md](../sync-engine.md),
[data_service.proto](../../../shared/protos/data/data_service.proto),
[survey_service.proto](../../../shared/protos/survey/survey_service.proto),
[organization_service.proto](../../../shared/protos/survey/organization_service.proto),
[library_service.proto](../../../shared/protos/library/library_service.proto),
[service/](../../../server/src/main/kotlin/org/openforis/collectone/server/service/),
[SyncLists.kt](../../../server/src/main/kotlin/org/openforis/collectone/server/data/SyncLists.kt).

## Decisions

| Topic                        | Decision                                                                                                                                                                                                                                                                                                                                                                                                                                                                |
| :--------------------------- | :---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Auth identity                | **Firebase Auth**. `UserId` is the Firebase `uid`.                                                                                                                                                                                                                                                                                                                                                                                                                      |
| Environment                  | **Cloud Spanner in staging/production; Spanner emulator for local development and tests.** The schema is region-agnostic. Staging runs on real Cloud Spanner; Cloud Run still deploys with `--max-instances 1` until remaining in-process state moves out of the server (see [Operational Notes](#operational-notes)). |
| Survey deletion              | **No hard deletes.** Deleting moves a survey to **Trash** (`trash_time`). It can be restored for 30 days, then it's purged automatically.                                                                                                                                                                                   |
| Record storage               | **`PROTO` columns** with generated columns.                                                                                                                                                                                                                                                                                   |
| Replay detection             | **Watermark only**: `ClientMutationWatermarks`. No mutation log, no `AppliedMutations`.                                                                                                                                                                                                                                       |
| Share links                  | **The link is the survey URL**, `https://<host>/surveys/<survey_id>`, which opens in any browser (and on mobile browsers redirects via `/open-survey.html?survey=<survey_id>` to the `collectone://surveys/<survey_id>` custom URL scheme / Android `intent://` URI). No separate link token or header: under `SHARING_POLICY_ANYONE_WITH_LINK`, knowing the survey's UUID is the link. |
| IDs                          | **Every record ID is a UUID**: surveys, organizations (the global one has the reserved ID `00000000-0000-4000-8000-000000000001`), entities, submissions, impact events, and feedback reports. Clients generate v4 (or v5) IDs offline; the server currently accepts any RFC 4122 8-4-4-4-12 UUID. Dataset, form, and library entry IDs stay human-readable keys inside their survey or library, because XLSForm/ODK reference datasets and forms by name and library IDs are namespaced (`eudr.commodity`, `org.<organizationId>.<name>`). |
| Tombstones                   | **Permanent.** Deleted records keep a minimal row (keys, revision, `is_deleted`, `CommitTs`); their payload is pruned. Sync tokens never expire because tombstones are gone.                                                                                                                                                  |
| Upload watermarks            | **One-year TTL since last write.** Mobile installs keep `client_id` in `ClientSyncState`; the web console currently uses `InMemoryLocalStore` and creates a fresh `client_id` in memory per page load (not persisted in `localStorage`).                                                                                       |
| Failed uploads               | **Retry** in Uploads, or tap a failed record to open its detail view (where **View/Download PDF** is available); no data export.                                                                                                                                                                                              |
| Orgs and libraries on mobile | **Libraries are not synced on mobile; organizations still sync** (`organizations` scope persisted in `ClientSyncState`), supplying organization settings such as imagery sources.                                                                                                                                             |
| Sharing role                 | **`SurveyAcl.default_role`** (`ROLE_VIEWER` / `ROLE_DATA_COLLECTOR`, default `ROLE_VIEWER`) for everyone with access through `sharing_policy`.                                                                                                                                                                                               |
| Accounts                     | **Signed-in Firebase accounts required** for every RPC, including public and link surveys; no anonymous users. Email/password sign-up is enabled for participants without Google accounts.                                                                                                                                                                                                                                                                              |
| ACL ownership                | **Only organizers add or remove ACL entries.** `SHARING_POLICY_PUBLIC` and `SHARING_POLICY_ANYONE_WITH_LINK` grant access by policy, checked on every request, and never create ACL rows.                                                                                                                                                                                                                                                                                                             |
| Mobile sync scope            | **Explicit Download, per-survey scope.** Only downloaded surveys sync, each in full (definition, entities, submissions); no area or dataset sub-scopes. The survey list syncs only while its page is open.                                                                                                                                                                                                                                                              |
| Mobile push notifications    | **Stateless two-topic FCM tickles (`survey_<id>_def`, `survey_<id>_entities`).** Mobile clients subscribe/unsubscribe directly via FCM when downloading or removing a survey. The server publishes data-only tickles after Spanner commits; no device tokens or subscription tables are stored in Spanner. |

## Requirements From the Existing Contract

| Requirement (already specified)                                                                                     | What the schema must provide                                                                                                                     |
| :------------------------------------------------------------------------------------------------------------------ | :----------------------------------------------------------------------------------------------------------------------------------------------- |
| Client-defined IDs (`SurveyDef.survey_id` "RFC 4122 v4", entity/submission/event IDs created offline)               | `UUID` key columns, server-side validation, and existence checks inside the write transaction                                                    |
| Delta mode: every record in scope changed after `(commit_ts, id)`, in commit order, tombstones included             | A commit-timestamp column per synced row, plus an index led by scope fields and then `(CommitTs, Id)`                                            |
| Query mode: every page reads the same pinned snapshot                                                               | Planned: stale reads at a pinned read timestamp (`TimestampBound.ofReadTimestamp(R)`). Currently uses strong read-only transactions with the first page's snapshot timestamp carried in the keyset page token |
| Tombstones for deleted records; lost access detected                                                                | Permanent tombstone rows with pruned payloads, per-user `AccessEpoch` for list tokens, and `BatchGetSurveyOverviews` for downloaded surveys                                                                   |
| Each mutation applied at most once; highest applied `client_seq` per `(client_id, scope)` for `GetAppliedMutations` | One `ClientMutationWatermarks` row per client and scope, updated in the same transaction as the mutation                                                                                                      |
| Strictly increasing versions (`revision`, `version`, `record_version`)                                              | Proto fields incremented inside each read-write transaction                                                                                                                                                   |
| Last-writer-wins field patches using the shared `org.openforis.collectone.core.mutation` functions                     | Read the proto, apply the patches, write it back, all in one read-write transaction (no patch logic in SQL)                                                                                                   |
| `FAILED_PRECONDITION` when a token can't be served                                                                  | Data epoch, per-user `Users.AccessEpoch`, and caller visibility keys carried in tokens; tombstones are permanent, so tokens never expire                                                                      |
| Stateless, any instance serves any request (Cloud Run)                                                              | Mutation correctness is stateless in Spanner; Cloud Run still runs `--max-instances 1` until remaining in-process state moves out of the server                                                               |

## Key Design Decisions

### Client-Generated UUID Keys

Every record that clients can create offline is keyed by an ID the client chose.
This makes retried creates idempotent for free, but the server must not trust
those IDs blindly.

- **Native `UUID` type.** Keys are stored as 16-byte `UUID` values instead of
  `STRING(36)`. Spanner accepts the canonical text form as input. This matters
  most in survey-scoped indexes, which repeat `SurveyId` plus `EntityId` or
  `SubmissionId` in every entry. Protos keep IDs as strings, and the server
  converts at the storage boundary.
- **UUID format and version hygiene.** Clients generate random **v4** UUIDs for
  offline creates and deterministic **v5** UUIDs for external-key imports and
  seeds (so re-imports are idempotent and top-level keys stay distributed across
  splits). Currently, both the server (`UUID.fromString` in `SpannerRows.kt`)
  and clients (`RecordIds.isUuid`) accept any RFC 4122-shaped 8-4-4-4-12 UUID
  regardless of version — malformed non-UUIDs fail writes with
  `INVALID_ARGUMENT` (and read as absent), while rejecting time-ordered UUID
  versions (v1, v6, v7) is not yet enforced.
- **ID casing.** Spanner normalizes its `UUID` key columns, while
  `SpannerDataReader` decodes the stored `Record` proto directly without
  rewriting ID strings from the key column. Normalizing incoming IDs to
  lowercase canonical text on write/read remains a planned tightening so string
  equality never depends on client formatting.
- **Survey-scoped uniqueness.** Entities and submissions are keyed
  `(SurveyId, EntityId)` and `(SurveyId, SubmissionId)`, so a client ID only
  needs to be unique within its survey. Top-level IDs (`SurveyId`,
  `OrganizationId`, `EventId`, `FeedbackId`) need global uniqueness, which v4
  provides in practice.
- **Server-generated IDs stay server-side.** `AuditId` is server-generated.
  Revision numbers are server-assigned.
- **Invite tokens are client-generated.** The organizer's or manager's client
  generates an invite token from its platform's secure random source when it
  adds the invitation (`InviteLinks.newToken`), and sends it in the ACL entry
  or organization member of a `MutateSurvey` / `MutateOrganization` call. The
  server stores the token as sent and emails the invite link. A token alone
  grants nothing: `AcceptSurveyInvite` and `JoinOrganization` also require the
  caller's verified email to be the one the invitation was sent to (see
  "Verified emails only").

#### Create vs. Update Authorization

A client-chosen ID never decides on its own whether a write is a create. Every
`Mutate*` transaction reads the target rows first:

| Target row                          | Operation                                      | Rule                                                                                                                                                                                                                                                                                                                        |
| :---------------------------------- | :--------------------------------------------- | :-------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Absent                              | Patch or upsert                                | **Create**. Requires create permission on the parent: survey write access for entities and submissions, quota checks for surveys and organizations. The server sets `created_by` from the authenticated caller.                                                                                                             |
| Present, same parent                | Patch                                          | **Update**. Requires the caller's role on the existing record (organizer for surveys; for data, see `DataMutationPermissionChecks.kt`: organizers may edit or delete any record, whereas below organizer — even under `PEER_DATA_VISIBILITY_ALL` — collectors can only modify or delete their own submissions, can only delete their own field-created entities, and can only apply properties-only patches such as status/marker/`save_to` updates to predefined entities; under `PEER_DATA_VISIBILITY_OWN_ONLY`, collectors also cannot edit other collectors' field-created entities). |
| Present, same parent                | Upsert with `base_revision`/`base_version` = 0 | **Same as any write: permission decides.** `0` means unconditional, so a caller allowed to write the record replaces it. With random v4 IDs, a create landing on an existing row is a retry (already stopped by the watermark) or a deliberate v5 re-import. A non-zero, stale base still fails with `FAILED_PRECONDITION`. |
| Present under another survey or org | Any                                            | Impossible for survey-scoped tables, because the key includes `SurveyId`. Top-level `MutateSurvey`/`MutateOrganization` on an ID the caller can't access returns `PERMISSION_DENIED` (or `NOT_FOUND`, so existence isn't leaked).                                                                                           |

The ID fields inside the proto (`Record.entity_id`, `SavedDef.survey_id`, …) are
always overwritten from the key on write, so the key and the payload can't
disagree.

### PROTO Columns With Generated Columns

Each record's canonical proto is stored in a typed column (for example,
`Record openforis.collectone.v1.data.EntityRecord`) registered in a `PROTO BUNDLE`.

- **Generated columns instead of app-maintained copies.** Indexed and filtered
  fields are declared as `STORED` generated columns, such as
  `DatasetId STRING(128) AS (Record.dataset_id) STORED`, and then indexed. They
  can't drift from the proto, and the app writes only the key, the proto, and a
  few non-derivable columns: `CommitTs`, `AclCommitTs`, `DeletedAt`, `PurgedAt`,
  `Position`, `SearchText`, and `AccessEpoch` (with S2 cell IDs planned).
- **Wire encoding with `Value.protoMessage`.** Domain records are encoded and
  decoded with Wire (`com.squareup.wire`), written through Spanner's Mutation
  API with `Value.protoMessage(ByteArray.copyFrom(adapter.encode(message)), type)`,
  and read back directly with `rs.getBytes("Record")` (no SQL `CAST(...)`).
  `protobuf-java` is still used at build time (`protoIncludes`) and in
  `SpannerSchema.kt` to parse `descriptors.pb` (`FileDescriptorSet` /
  `DescriptorProto`) when computing the proto bundle closure.
- **Bundle updates and transitive expansion.** `ALTER PROTO BUNDLE` has no DDL
  fee and runs online without downtime on real Cloud Spanner. It's needed only
  when SQL must see new fields or new message types; rows written with newer
  fields still round-trip unchanged. `server/build.gradle.kts` adds a
  `protoc --descriptor_set_out` step next to Wire, packaging `shared/protos`
  along with both `google/protobuf/*.proto` and `google/type/*.proto` into
  `spanner/descriptors.pb`. At DDL time, `SpannerSchema.expandProtoBundle`
  rewrites `CREATE PROTO BUNDLE` to include the full transitive closure of every
  referenced message and enum (excluding synthetic protobuf `map_entry`
  messages), which real Cloud Spanner requires even though the local emulator
  does not. On the local emulator, `SpannerSchema.apply` drops and recreates the
  in-memory database when the proto bundle changes, because the emulator breaks
  existing generated columns on `ALTER PROTO BUNDLE`.
- **Real cost lives elsewhere.** Adding a new `STORED` generated column
  backfills every existing row, the same as adding any new column. Fields used
  in index keys can't change type incompatibly.
- **Server-owned and split fields aren't stored inside the parent proto.**
  `commit_timestamp` is cleared before writing and restored from `CommitTs` (or
  `AclCommitTs`) on read, so the stored proto never disagrees with Spanner;
  `Organization.members` and `SurveyAcl.entries` are cleared because they live
  in `OrganizationMembers` and `SurveyAclEntries`. Legacy presentation-only
  fields (`coordinates_label`, `normalized_x`, `normalized_y`) were removed
  (`reserved`) from `EntityRecord` altogether. Other fields (`color`,
  `singular_type_label`, `target_type_label`, `sync_status`,
  `area_hectares`) are currently stored as written rather than stripped.

### Interleaving Roots

- **`Surveys` is top-level, not interleaved under `Organizations`.** Surveys can
  be personal and can move between organizations (soft-deleting an organization
  with `upsert.is_deleted = true` is designed to allow unlinking its surveys to
  personal, though automatic unlinking is not yet implemented), and interleaved
  parent keys are immutable.
- **Survey-scoped data is interleaved in `Surveys`:** ACL entries, revisions,
  working copy, entities, plot locks (`PlotLocks`), submissions, audit records,
  and (planned) media metadata.
- **Org-scoped data is interleaved in `Organizations`:** members, library, and
  library concepts.
- **Client- and event-keyed global tables stay top-level** and rely on random
  UUIDs for distribution: `ImpactEvents`, `FeedbackReports`, and
  `ClientMutationWatermarks`.

### Gap-Free Sync Tokens on Spanner

- **The final `next_sync_token` is anchored on the read timestamp** of the
  transaction that served the page (`ReadOnlyTransaction.getReadTimestamp()`),
  encoded as `(R, *)`. A strong read at `R` waits for every transaction with a
  commit timestamp ≤ `R`, so nothing can later commit at or below `R`. Never use
  the server's wall clock: a slow in-flight commit could land behind it and be
  skipped forever.
- **Positions inside a delta** stay `(CommitTs, Id)` of the last delivered row,
  as in `SyncLists` today.
- **GoogleSQL has no row-value comparison**, so the doc's
  `(commit_ts, id) > (…)` becomes:
  ```sql
  WHERE SurveyId = @surveyId
    AND (CommitTs > @ts OR (CommitTs = @ts AND EntityId > @id))
  ORDER BY CommitTs, EntityId
  LIMIT @pageSize
  ```
- **Query-mode page tokens** carry the first page's snapshot timestamp `R` and
  the keyset cursor. Currently, `SpannerDataStore.read()` always opens a strong
  `client.readOnlyTransaction()` and applies keyset paging against the current
  read. Reading subsequent pages at a pinned stale timestamp
  (`TimestampBound.ofReadTimestamp(R)`, returning `FAILED_PRECONDITION` when
  older than `version_retention_period`) is planned for later.
- **Token contents:** NUL-separated `{format, scopeKey, position, dataEpoch,
  accessEpoch?}` fields (`v1\0S\0…` for sync tokens, `v1\0Q\0…` for query page
  tokens), Base64URL-encoded in `SyncLists`. Tokens are currently **not**
  HMAC-signed; adding HMAC signing to prevent client-forged positions is
  planned.

### Commit Timestamps

- Every synced table has
  `CommitTs TIMESTAMP NOT NULL OPTIONS (allow_commit_timestamp = true)`, written
  with `PENDING_COMMIT_TIMESTAMP()`. `Mutate*` responses return
  `CommitResponse.getCommitTimestamp()`.
- Rows written in the same transaction share a `CommitTs`, and the `Id`
  tie-break orders them.
- Every delta index is led by `SurveyId`, `OrganizationId`, or `UserId`, so
  commit-timestamp ordering doesn't create hotspots.

### Replay Detection Without a Mutation Log

Patches are applied directly to the protos in the canonical tables, and the
mutations themselves are never stored. What is stored is enough to recognize a
replay. A stale retry is not harmless: A sets `title = X`, A's response is lost,
B sets `title = Y`, A retries, and `X` would overwrite `Y`. Replays would also
bump revisions for nothing and duplicate audit records.

- **Watermark only.**
  `ClientMutationWatermarks(ClientId, Scope) → MaxClientSeq, CommitTs`. The
  client already sends mutations in `client_seq` order with at most one batch in
  flight per target, so a mutation with `client_seq ≤ MaxClientSeq` is a replay.
  The server skips it, reports `duplicate = true`, and returns the target's
  current state.
- **Same transaction.** The watermark row is read and advanced in the
  transaction that applies the batch, so the patch and the acknowledgment commit
  together. Mutations rejected with `INVALID_ARGUMENT`, `PERMISSION_DENIED`, or
  `NOT_FOUND` throw inside `store.write { … }`, rolling back the transaction, so
  they do **not** advance `ClientMutationWatermarks`.
- **Serves `GetAppliedMutations`** directly, as a prefix scan on `ClientId`
  (filtered to scopes where the caller is permitted to send mutations).
- **Bounded growth.** Mobile installs keep their `client_id` in
  `ClientSyncState`; the web console currently uses `InMemoryLocalStore` (no
  `localStorage` persistence for `client_id`), so each web page load creates a
  new `client_id` in memory. `ClientId` is stored as `STRING(64)` and covers
  five scopes (`surveys/<id>`, `surveys/<id>/data`, `organizations/<id>`,
  `libraries/<id>`, and `feedback`). Rows are tiny (about 100 bytes) and expire
  a year after their last write, so abandoned installs and sessions clean up
  after themselves.
- **Requirement on clients**, already in the sync spec: never reorder or resend
  an older `client_seq` after a newer one for the same scope has been
  acknowledged.
- **Impact events** need no watermark: `ImpactEvents` is keyed by the client's
  `EventId` and currently written with insert-or-update (upsert) in
  `SpannerRows.impactEventRow` (overwriting on duplicate `EventId` and bumping
  `CommitTs`; switching to insert-or-ignore is optional).

### Tombstones and Retention

- **Row-level soft deletes.** `MutateData`'s "hard delete" shrinks the proto to
  a minimal tombstone (keys, `is_deleted = true`, bumped `revision`), sets
  `DeletedAt`, and bumps `CommitTs`.
- **Permanent tombstones.** Tombstones are never removed. A tombstone is about
  100 bytes plus its delta-index entry, so even millions cost little. The
  deleted record's payload (properties, geometry, answers, media references) is
  pruned when the tombstone is written.
- **No tombstone horizon.** Every token can always be served, so a device that's
  been offline for months catches up with a delta instead of a full sync.
  `FAILED_PRECONDITION` is reserved for epoch changes (data reset, access
  changes, `PeerDataVisibility` flips).

### Mobile Sync Model: Explicit Downloads

On mobile, users explicitly **Download** a survey, and only downloaded surveys
sync. The survey list stays fresh only while the list page is open. Together
this splits mobile sync into two independent parts:

| Part                      | Lifetime                                                                       | RPCs                                                                                                                          | Tokens                                                                                                                    |
| :------------------------ | :----------------------------------------------------------------------------- | :---------------------------------------------------------------------------------------------------------------------------- | :------------------------------------------------------------------------------------------------------------------------ |
| **Survey list** (catalog) | Only while the list page is visible, on mobile and web                         | `ListSurveyOverviews`: query mode on open, then delta polling every ~10–60 s until the page closes                            | On mobile (`downloadedSurveysOnly = true`), `ClientSyncState.sync_tokens.surveys` is persisted as `""` and each open starts fresh; non-downloaded-only sessions still persist `sync_tokens.surveys` (mobile also continues syncing `organizations` and skips only `libraries`). |
| **Downloaded surveys**    | From Download until Remove download; FCM topic tickles (`survey_<id>_def`, `survey_<id>_entities`) plus foreground/reconnect catch-up sweeps | `GetSurvey`, `ListEntities`, `ListSubmissions` (scoped by `survey_id`), plus `BatchGetSurveyOverviews` for survey-level state | Persisted per survey (`entities_by_survey`, `submissions_by_survey`)                                                      |

**Download:** In one flow, the client fetches the saved revision with
`GetSurvey`, runs full syncs for `ListEntities` and `ListSubmissions`, stores
the bases and tokens, adds the survey to its downloaded set, and subscribes to
the `survey_<survey_id>_def` and `survey_<survey_id>_entities` FCM topics.
Remove download unsubscribes from both FCM topics and drops the survey's bases
and tokens after its outbox has drained (or after the user confirms discarding
pending edits).

**FCM topic notifications (no Spanner tables):**

- **`survey_<survey_id>_def`:** Published after commit when a survey's saved
  definition, lifecycle state, trash/restore/purge status, or ACL/sharing rules
  change (`MutateSurvey` when `!working_copy` or when saving a new revision or
  updating ACLs, `AcceptSurveyInvite`, and the trash purge job). Working-copy
  autosaves do not publish to this topic. Payload:
  `{"survey_id": "<uuid>", "scope": "def", "record_version": "<n>"}`.
  On receipt, mobile checks whether its stored `surveyBase(survey_id)` already
  has `record_version >= n`; if not, it calls
  `BatchGetSurveyOverviews([survey_id])` and (when `version` / `record_version`
  advanced) `GetSurvey(survey_id)`, without touching `ListEntities` or
  `ListSubmissions`.
- **`survey_<survey_id>_entities`:** Published (debounced over a short window,
  e.g. 2 s per survey) after `MutateData` commits entity creations, updates, or
  deletes, or after `AcquirePlotLock` / `ReleasePlotLock` modifies a plot lock.
  Payload: `{"survey_id": "<uuid>", "scope": "entities", "commit_ts": "<ms>"}`.
  On receipt, mobile runs `ListEntities` in delta mode for `survey_id` only.
- **Zero schema impact:** Because topic membership is managed between the mobile
  client and FCM directly from `ClientSyncState.downloaded_survey_ids`, Cloud
  Spanner stores no device tokens or topic subscriptions.

**Survey-level state for downloaded surveys:** A downloaded survey needs to
learn about a new saved revision, lost access, or trash even when the survey
list page isn't open. **`BatchGetSurveyOverviews(survey_ids)`** is polled
together with the data scopes:

- **Stateless point reads** on `Surveys` by primary key: at most 100 per request
  (`MAX_BATCH_SURVEY_IDS`), with no token.
- **One result per ID**: the caller's `SurveyOverview`, or a status. `NOT_FOUND`
  means no row exists in `Surveys`; `PERMISSION_DENIED` means lost access;
  `trash_time` set means trashed; and a purged survey returns an `overview`
  tombstone with `state == SURVEY_STATE_DELETED` (empty `title`, unset
  `trash_time`), because purged rows remain permanently in `Surveys`.
- **Client reactions:**
  - A higher `record_version` triggers `GetSurvey` and re-downloads the
    definition.
  - `trash_time` set removes the survey from the list and drops its local data
    once pending uploads have drained.
  - `PERMISSION_DENIED`, `NOT_FOUND`, or `state == SURVEY_STATE_DELETED` marks
    the survey unavailable. Unsent edits stay in Uploads, where the user can
    **Retry** (it succeeds if access comes back) or tap the record to open its
    detail view (where **View/Download PDF** is available), so field data is
    never silently discarded.
- **Fallback:** `ListEntities` and `ListSubmissions` return `PERMISSION_DENIED`
  when the caller lost access (including non-owners of a purged survey whose ACL
  was deleted on purge) and `FAILED_PRECONDITION` when the survey is trashed or
  purged (for callers who still pass the role check, such as owners,
  organization managers, or administrators), so a client that skips the batch
  call still finds out. (They do not return `NOT_FOUND` for purged surveys.)

**Effects on the backend:**

- **Load scales with downloaded surveys per active device**, not with each
  user's catalog. Background sweeps touch only a few interleaved index ranges
  per downloaded survey.
- **Catalog tokens are short-lived.** They never outlive a page visit, and
  re-running the query is cheap. That allows the simpler access-change handling
  below.

### Access Changes

Because catalog and organization-list tokens are short-lived and re-querying is
cheap, a change to one user's own access invalidates that user's tokens instead
of producing fine-grained lost-access tombstones. This avoids per-user fan-out
and soft-deleted ACL and membership rows.

| Change                                                                                                            | How clients find out                                                                                                                                                                                                                                                                                     |
| :---------------------------------------------------------------------------------------------------------------- | :------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| A user's ACL entry granted, changed, or revoked; org membership joined, changed, or left; invite bound at sign-in | The same transaction bumps `Users.AccessEpoch` for that user. `ListSurveyOverviews`, `ListOrganizations`, `ListLibraries`, `ListImpactEvents`, `ListAuditRecords`, and `ListMutationLogs` tokens carry it, so a mismatch returns `FAILED_PRECONDITION` and the client re-runs the query. ACL and member rows are hard-deleted on revoke. |
| Survey `sharing_policy` change (affects many users)                                                               | The survey row's `AclCommitTs` bumps (reflected in `SurveyOverview.commit_timestamp`), so the survey appears in each open list's delta. Access is re-evaluated per caller, producing either an overview or a tombstone.                                                                                  |
| Survey trashed, restored, or purged                                                                               | Same as a survey row change for the list. Downloaded copies find out through `BatchGetSurveyOverviews`.                                                                                                                                                                                                  |
| `PeerDataVisibility` flip (`PEER_DATA_VISIBILITY_OWN_ONLY` ↔ `PEER_DATA_VISIBILITY_ALL`) or role change affecting contributor-identity visibility           | Entity and submission tokens carry the caller's effective visibility key (`"all"` vs `"own:<userId>"`, and for submissions also `"all:own-identities:<userId>"` when other collectors' identities are redacted). Any visibility or redaction change mismatches the token and returns `FAILED_PRECONDITION`, triggering a full sync without needing a `Surveys.DataAccessEpoch` column. |
| User loses a downloaded survey                                                                                    | `BatchGetSurveyOverviews` returns `PERMISSION_DENIED`. Data scopes also return `PERMISSION_DENIED`.                                                                                                                                                                                                      |

The list delta is a union of bounded scans over the caller's accessible surveys:
`SurveysByOrganization` for the caller's organizations (via `MembersByUser` and
`MembersByEmail`), `SurveysByOwner`, `SurveysByOwnerEmail`, and survey rows
reached through `AclByUser` and `AclByEmail`, merged in `(CommitTs, SurveyId)`
order (administrators scan all `Surveys`). Quotas (5 or 100 surveys per owner)
keep it small.

### Authentication (Firebase Auth)

- **Verification:** A gRPC `ServerInterceptor` (`Authenticator.interceptor()`,
  in `server/.../auth/Authentication.kt`) verifies the Firebase ID token
  (`Authorization: Bearer …`) on every gRPC and gRPC-Web call using
  `com.google.auth.oauth2.TokenVerifier` (`google-auth-library`) against
  Google's published X.509 certificates
  (`https://www.googleapis.com/robot/v1/metadata/x509/securetoken@system.gserviceaccount.com`),
  without the Firebase Admin SDK. The token's
  `uid` becomes `UserId`. In `AUTH_MODE=firebase`, request fields such as
  `AcquirePlotLockRequest.user_id` and `AcceptSurveyInviteRequest.user_id` are
  ignored in favor of the token.
- **Passlist (`PASSLIST`), administrators (`ADMIN_EMAILS`), and `dev` mode:**
  Deployments can restrict sign-in to verified email addresses or domain
  wildcards via `PASSLIST` (`EmailPasslist`); accounts not on the passlist
  receive `PERMISSION_DENIED`. Platform administrators include verified emails
  in `ADMIN_EMAILS` (who can always sign in even when a passlist is configured),
  active `ORGANIZATION_ROLE_MANAGER`s of the `"All users"` organization
  (`ALL_USERS_ORGANIZATION_ID`), and signed-in callers in `AUTH_MODE=dev` unless
  `x-dev-role: user` is sent. In `AUTH_MODE=dev` without an `Authorization`
  header or `x-dev-user-id`, the server falls back to a default sample organizer
  (`Caller.isDefault`), where request `user_id`/`email` fields still apply so
  local test clients keep working.
- **Organization creation policy:** `Access.canCreateOrganization` enforces the
  platform `OrganizationCreationPolicy` (`ORGANIZATION_CREATION_POLICY_ANYONE`, `ORGANIZATION_CREATION_POLICY_SPONSORED_USERS`,
  `ORGANIZATION_CREATION_POLICY_ADMINS_ONLY`) stored on the `"All users"` organization.
- **First sign-in:** The server upserts `Users`, then binds pending invites.
  Using `AclByEmail` and `MembersByEmail`, it sets `UserId` on
  `SurveyAclEntries` and `OrganizationMembers` rows matching the token's email,
  and bumps `Users.AccessEpoch`.
- **Verified emails only:** Invites bind only when the token has
  `email_verified = true`. Otherwise anyone could claim an invite by registering
  the invitee's address with an unverified provider.
  `JoinOrganization` requires a verified email too, with or without an invite
  token, and takes the joiner's email and user ID from the token rather than
  the request. A join request never replaces a membership the caller already
  has (`MEMBERSHIP_STATUS_INVITED`, `MEMBERSHIP_STATUS_REQUESTED`, or `MEMBERSHIP_STATUS_ACTIVE`): the row stays as stored and the
  call returns the caller's view of the organization.
  `AcceptSurveyInvite` accepts a pending ACL entry only when the caller's
  verified email is the entry's email, and stores the token's `uid` on it; a
  caller with another or an unverified email gets `PERMISSION_DENIED`, as for a
  token that matches no entry. An entry without an email can't be accepted.
  An entry that is already accepted stays as stored. The survey's record
  version increases, and its `_def` topic is notified, only when an entry is
  accepted.
- **Invite tokens are for those who manage invites:** `GetOrganization`,
  `ListOrganizations`, `SearchOrganizations`, and `JoinOrganization` return an
  organization as the caller may see it. Managers and administrators get every
  member with the `invite_token` of pending invites. Other active members get
  every member with the `invite_token` of everyone else blanked. Everyone else
  gets only their own membership, including their own `invite_token`.
- **Signed-in accounts required:** Every RPC requires a non-anonymous Firebase
  user (`firebase.sign_in_provider != "anonymous"`); otherwise it returns
  `UNAUTHENTICATED`. This includes `SHARING_POLICY_PUBLIC` and `SHARING_POLICY_ANYONE_WITH_LINK` surveys, so
  contributions are tied to an account that can be rate-limited or blocked to
  fight spam. Participants without a Google account sign up with Firebase
  email/password authentication.

### Survey Trash Lifecycle

Surveys are never hard-deleted by a user action. Deleting moves a survey to
Trash. It stays restorable for 30 days and is then purged by a background job.

```mermaid
stateDiagram-v2
    [*] --> Live: Draft / Published / Closed / Archived
    Live --> Trashed: upsert.trash_time
    Trashed --> Live: delete.trash_time (within 30 d)
    Trashed --> Purged: purge job (trash_time + 30 d)
```

**Proto contract** (`survey_service.proto`, `survey_def.proto`):

- Move a survey to Trash with `SurveyMutation.upsert.trash_time` and restore it
  with `SurveyMutation.delete.trash_time` (clearing `trash_time`).
- `SurveyDef.trash_time` and `SurveyOverview.trash_time`
  (`google.protobuf.Timestamp`; unset means not trashed). Trash is independent
  of lifecycle state, so a survey restores to `SURVEY_STATE_DRAFT`, `SURVEY_STATE_PUBLISHED`, `SURVEY_STATE_CLOSED`, or
  `SURVEY_STATE_ARCHIVED` exactly as it was.
- `SURVEY_STATE_DELETED` is a **server-only tombstone marker**. Overview
  deltas use `state == SURVEY_STATE_DELETED` for tombstones (trashed surveys, purged surveys,
  and lost access). Clients cannot set it through `upsert`.

**Behavior while trashed:**

- **Everyone, organizers included:** the survey disappears from the list. Query
  mode excludes trashed surveys, and delta mode emits a tombstone
  (`state == SURVEY_STATE_DELETED`). A **Deleted** list filter can come later: a query-only
  `ListSurveyOverviews` filter, visible to organizers, that lists trashed
  surveys with `trash_time` and offers Restore.
- **Downloaded copies:** `BatchGetSurveyOverviews` reports `trash_time`, and the
  survey disappears from the device's list. Its local data is removed **after
  its outbox drains**. `MutateData` is still accepted for trashed surveys, so
  field data recorded before the trash reaches the server and survives a
  restore. `GetSurvey`, `ListEntities`, `ListSubmissions`, and
  `GetMediaDownloadUrl` return `FAILED_PRECONDITION` (`GetEntity`,
  `GetSubmission`, and `GetSurveyAcl` do not currently check `trash_time`).
- **Data is untouched**, so restore is a single write that clears `trash_time`
  and bumps `record_version`.

**Purge:**

- Currently, an in-process daily task (`TrashPurgeJob`) calls
  `CollectOneBackend.purgeTrashedSurveys(now − 30 d)`:
  - Scans surveys in memory (`tx.surveys()`), because `TrashedAt` and
    `SurveysByTrashTime` are not yet in `schema.sql`.
  - Deletes child rows (`SurveyWorkingCopies`, `SurveyRevisions`,
    `SurveyAclEntries`, `PlotLocks`, `Entities`, `Submissions`, `AuditRecords`)
    inside a normal read-write transaction using
    `Mutation.delete(child, KeySet.prefixRange(Key.of(id)))` (not Partitioned
    DML), and does **not** yet delete media objects from GCS.
  - Rewrites the `Surveys` row as a minimal tombstone (`state = SURVEY_STATE_DELETED`,
    `record_version + 1`, definition cleared, `AclRules = NULL`,
    `AclCommitTs = NULL`, `PurgedAt = PENDING_COMMIT_TIMESTAMP()`) and publishes
    a `survey_<id>_def` FCM tickle.
- **Planned for scale:** add `Surveys.TrashedAt` and `SurveysByTrashTime`, move
  purge to an external scheduled job (Cloud Scheduler / Cloud Run job), switch
  large child-row deletes to Partitioned DML, and delete associated GCS media
  objects.
- The tombstone row is **permanent**, like record tombstones, so stale downloads
  always get a definite answer (`BatchGetSurveyOverviews` returns an `overview`
  with `state == SURVEY_STATE_DELETED`).
- Audit records are purged with the survey. If compliance later needs them to
  outlive it, move `AuditRecords` to a top-level table keyed by a random
  `AuditId`.

### Sharing Policies and Access

**Only survey organizers add or remove people on the ACL.** `SharingPolicy`
grants access **in addition to** the ACL and never writes ACL rows. Every
request computes access from the policy, so changing the policy takes effect on
each user's next request without any per-user writes.

| Policy             | Who has access (besides owner and ACL entries)                         | Server-side record of the user |
| :----------------- | :--------------------------------------------------------------------- | :----------------------------- |
| `SHARING_POLICY_RESTRICTED`       | No one else                                                            | None needed                    |
| `SHARING_POLICY_ORGANIZATION`     | Members of the survey's organization                                   | `OrganizationMembers`          |
| `SHARING_POLICY_ANYONE_WITH_LINK` | Any signed-in user who knows the survey's ID (from its URL or QR code) | **None**                       |
| `SHARING_POLICY_PUBLIC`           | Any signed-in user                                                     | **None**                       |

Access always needs a signed-in user, with one exception for links that can't
carry credentials (see "Links That Cannot Carry Credentials" below).

**Access check** (`AccessControl.surveyRole`, shared by every survey-scoped RPC
and by `BatchGetSurveyOverviews` for each ID):

```text
role(user, survey) =
  OWNER                  if user is a platform admin (ADMIN_EMAILS, active MANAGER of ALL_USERS_ORGANIZATION_ID, or dev admin)
  OWNER                  if survey.OwnerId == user or acl.owner_id matches user (by userId or verified email)
  else max(
    entry.role           if SurveyAclEntries has an accepted entry (invitation_status != INVITATION_STATUS_PENDING) matching user (userId or verified email),
    ROLE_SURVEY_ORGANIZER     if survey.OrganizationId is set and user is an ACTIVE MANAGER of survey.OrganizationId,
    defaultRole          if SharingPolicy == ORGANIZATION and user is an ACTIVE member of survey.OrganizationId,
    defaultRole          if SharingPolicy == SHARING_POLICY_PUBLIC,
    defaultRole          if SharingPolicy == SHARING_POLICY_ANYONE_WITH_LINK,   -- the caller knows the survey ID
    NONE)
```

where `defaultRole` is `SurveyAcl.default_role` (`ROLE_VIEWER` or `ROLE_DATA_COLLECTOR`,
defaulting to `ROLE_VIEWER` when unspecified). Below `ROLE_SURVEY_ORGANIZER`,
`ContributorIdentities` also redacts other collectors' identity fields on
submissions and mutation logs.

**How link and public users fit the download model:**

- **Discovery:** The share link and QR code are a plain URL,
  `https://<host>/surveys/<survey_id>`. In a browser it opens the web app's
  survey page (sign in, preview, Download prompts to install the app). On a
  mobile browser, `survey-link-redirect.js` redirects to
  `/open-survey.html?survey=<survey_id>`, which launches the installed app via
  the `collectone://surveys/<survey_id>` custom URL scheme (or Android
  `intent://surveys/<survey_id>#Intent;scheme=collectone;…`). Public surveys are
  also found through the directory RPC `SearchPublicSurveys`, the survey
  counterpart of `SearchOrganizations`, backed by `SurveysSearch` on title and
  description filtered to `SHARING_POLICY_PUBLIC`.
- **Download:** The user previews the survey and taps Download. The survey
  becomes part of the device's downloaded set, which is client state; nothing is
  written on the server.
- **Ongoing sync:** Nothing extra. The downloaded survey's ID is all a client
  needs, and every survey-scoped request already carries `survey_id`.
- **Why no separate link token:** A token would have to reach every API call,
  either as a header or as a new field on every survey-scoped request. A v4 UUID
  is 122 random bits, as unguessable as a token. This matches Google Drive,
  where the file URL is the link.
- **Trade-off: no "reset link".** Without a token, a leaked link can't be
  rotated; the organizer switches the policy to `SHARING_POLICY_RESTRICTED` (or `SHARING_POLICY_ORGANIZATION`)
  instead. Anyone removed from the ACL while link sharing is on keeps access
  through the link, also as in Drive. If rotation turns out to matter, add a
  token as a URL parameter plus a `link_token` request field later; nothing else
  in the schema changes.
- **Not in the server-side list:** Link and public surveys don't appear in
  `ListSurveyOverviews`, which lists surveys from ownership, ACL entries, and
  organization policy. On mobile, the list page shows them from the device's
  downloaded set.

**Consequences:**

- **Revocation is immediate and write-free.** Tightening the policy (for example
  `SHARING_POLICY_PUBLIC` → `SHARING_POLICY_RESTRICTED`) makes link and public users' next calls return
  `PERMISSION_DENIED`, and `BatchGetSurveyOverviews` reports lost access. Data
  they already uploaded stays in the survey.
- **The ACL limit (`max_acl_users`, 10/50) only covers people the organizer
  added**, so public surveys aren't limited by it.
- **No server-side participant list.** The server knows link and public
  collectors only through `created_by` on their records.
  `PeerDataVisibility = PEER_DATA_VISIBILITY_OWN_ONLY` and the create-vs-update rule work unchanged,
  because both use `CreatedBy`. A per-collector `max_surveys_per_user` quota
  can't be enforced for policy-based access; per-survey and per-user write rate
  limits replace it if abuse becomes a concern.
- **Default sharing role (`SurveyAcl.default_role`):** **`SurveyAcl.default_role`**
  (field 13 of `SurveyAcl`, `Role`, limited to `ROLE_VIEWER` or `ROLE_DATA_COLLECTOR`)
  pairs with `sharing_policy`: the policy says **who** gets access beyond the
  ACL, and the role says **what they can do**.
  - Applies to all three non-restricted policies: `SHARING_POLICY_ORGANIZATION`,
    `SHARING_POLICY_ANYONE_WITH_LINK`, and `SHARING_POLICY_PUBLIC`.
  - `ROLE_UNSPECIFIED` reads as `ROLE_VIEWER` (least privilege). `ROLE_SURVEY_ORGANIZER` is rejected
    with `INVALID_ARGUMENT`, because organizers must be named on the ACL.
  - Set through `SurveyMutation.acl_upsert.default_role` and exposed on
    `SurveyOverview.default_role`, so clients can hide collection UI for
    view-only surveys.
  - Suggested UI copy: "Anyone with the link can: **View** / **Collect data**".

#### Links That Cannot Carry Credentials

Every RPC needs a signed-in caller, and the role above is computed for that
caller. One kind of request can't name a caller: Google Earth fetches a survey's
KML (`GET /kml/surveys/<survey_id>.kml`) and its balloons read a feature's live
status (`GET /balloon/state/<survey_id>/<entity_id>`) without credentials. For
these two reads only, the sharing policy decides what a request without a caller
gets:

| Policy             | Without credentials        | With a caller's credentials     |
| :----------------- | :------------------------- | :------------------------------ |
| `SHARING_POLICY_RESTRICTED`       | Refused                    | Served if `role ≥ ROLE_VIEWER`       |
| `SHARING_POLICY_ORGANIZATION`     | Refused                    | Served if `role ≥ ROLE_VIEWER`       |
| `SHARING_POLICY_ANYONE_WITH_LINK` | Served, read as a `ROLE_VIEWER` | Served with the caller's role   |
| `SHARING_POLICY_PUBLIC`           | Served, read as a `ROLE_VIEWER` | Served with the caller's role   |

-   **Why link and public only:** those policies already give access to anyone
    who has the survey's ID, and the ID is in the KML URL. Reading without an
    account adds nothing for a holder of the link except skipping sign-in. A
    deployment that limits who can sign in (a passlist) should note that these
    two reads aren't covered by that limit.
-   **Refusals don't reveal existence:** a refused request gets the same
    `NOT_FOUND` as a survey that doesn't exist. A survey in Trash (or purged) is
    refused the same way for everyone.
-   **Lifecycle state doesn't change the rule:** draft, published, closed, and
    archived surveys are read with the same role, as `GetSurvey` serves a
    viewer the saved definition in any state. Only organizers get the unsaved
    working copy's datasets.
-   **Entities follow `PeerDataVisibility`:** under `PEER_DATA_VISIBILITY_OWN_ONLY`, a reader below
    organizer sees only the entities it created, as in `GetEntity` and
    `ListEntities`, so a request without a caller sees none.
-   **Nothing is written without a caller.** Balloon form drafts need a caller
    with `role ≥ ROLE_DATA_COLLECTOR` and are kept per user; submissions go through
    `MutateData` as always.

The check is `AccessControl.readableWithoutSignIn` (shared with the clients,
which offer "Open in Google Earth" only for these policies) and the server's
`Access.linkReadRole`, evaluated in the same read as the data it guards.

### Sync Scope: Per Survey

**Delta sync is scoped to the whole survey.** `ListEntities` and
`ListSubmissions` sync by `survey_id` only. Clients already key their tokens
this way (`ClientSyncState.sync_tokens.entities_by_survey` and
`submissions_by_survey`).

**Why area-based sync isn't needed:** The proto declares `s2_cell_tokens` as a
scope field, meant for collectors working in one district of a very large
survey. Quotas cap surveys well below the size where that matters:

- 1,000 (Basic) or 10,000 (Sponsored) predefined entities per survey
  (`max_predefined_entities`);
- 10,000 (Basic) or 100,000 (Sponsored) generated sample plots per survey
  (`max_generated_entities`);
- 100 (Basic) or 200 (Sponsored) field-created entities per user
  (`max_adhoc_entities_per_user`).

Even 10,000 polygons with properties is in the tens of MB, which fits
comfortably on a phone and syncs once at Download; after that only deltas move.
Area scopes would also create the "ghost entity" problem: an entity that moves
out of the area never gets an update or removal.

**Query-only contract (implemented):** Fields that used to be optional delta
scopes are **query-only** filters, rejected in delta mode like other query-only
fields:

- `ListEntitiesRequest.s2_cell_tokens` and `dataset_id`;
- `ListSubmissionsRequest.form_id` and `entity_id`.

The web console still uses them in query mode for map viewports, data tables,
and "submissions for this feature", and keeps the visible rows fresh by polling
the survey-wide delta (as [sync-engine.md](../sync-engine.md) already describes
for large surveys).

**Schema effect:** One delta index per synced table (`EntitiesDelta`,
`SubmissionsDelta`, both live in `schema.sql`). The planned per-dataset,
per-form, and per-entity indexes are plain query indexes without `CommitTs`.

**If surveys ever outgrow a device** (for example, raised quotas for national
inventories), add area scopes back with out-of-scope tombstones: scan the survey
delta and send changed rows outside the area as ID-only tombstones. No schema
change would be needed.

### Contention

- **Don't denormalize live counters onto `Surveys`** (`entity_count`, or an
  offline package size). Otherwise every `MutateData` writes the survey row,
  which serializes all data writes for that survey and churns its overview.
  Compute counters asynchronously (periodic job or change stream) or on read.
- A `MutateData` batch locks only the rows it touches plus one watermark row,
  which is private to the client.

## Schema (GoogleSQL DDL)

`UUID` keys are client-generated unless noted. Generated columns are read-only
to the app.

### Live Schema (`schema.sql`)

This section matches
[`server/src/main/resources/spanner/schema.sql`](../../../server/src/main/resources/spanner/schema.sql)
as deployed by `SpannerSchema.apply`. At DDL time,
`SpannerSchema.expandProtoBundle` rewrites `CREATE PROTO BUNDLE` to include the
full transitive closure of all referenced messages and enums (such as
`openforis.collectone.v1.library.LibraryStatus`, nested messages/enums, and
`google.protobuf.*` / `google.type.*`, excluding synthetic protobuf `map_entry`
messages).

```sql
CREATE PROTO BUNDLE (
  openforis.collectone.v1.common.AuditInfo,
  openforis.collectone.v1.data.AuditRecord,
  openforis.collectone.v1.data.EntityRecord,
  openforis.collectone.v1.data.ImpactEvent,
  openforis.collectone.v1.data.ImpactEventType,
  openforis.collectone.v1.data.PlotLock,
  openforis.collectone.v1.data.ReviewStatus,
  openforis.collectone.v1.data.SubmissionRecord,
  openforis.collectone.v1.feedback.FeedbackCategory,
  openforis.collectone.v1.feedback.FeedbackReport,
  openforis.collectone.v1.forms.DataType,
  openforis.collectone.v1.library.ConceptDef,
  openforis.collectone.v1.library.OrganizationLibraryRecord,
  openforis.collectone.v1.survey.AclEntry,
  openforis.collectone.v1.survey.CachedProfile,
  openforis.collectone.v1.survey.MembershipStatus,
  openforis.collectone.v1.survey.Organization,
  openforis.collectone.v1.survey.OrganizationMember,
  openforis.collectone.v1.survey.OrganizationRole,
  openforis.collectone.v1.survey.PeerDataVisibility,
  openforis.collectone.v1.survey.Role,
  openforis.collectone.v1.survey.SharingPolicy,
  openforis.collectone.v1.survey.SurveyAcl,
  openforis.collectone.v1.survey.SurveyDef,
  openforis.collectone.v1.survey.SurveyState
);

-- Deployment-wide metadata. DataEpoch rotates when the data is reset.
-- Mobile version policy columns back ClientVersionService and ClientVersionInterceptor.
CREATE TABLE ServiceMetadata (
  Singleton                 BOOL NOT NULL,
  DataEpoch                 STRING(36) NOT NULL,   -- server-generated UUID text
  LatestMobileVersion       STRING(64),
  MinRequiredMobileVersion  STRING(64),
  MobileUpdateUrl           STRING(512),
) PRIMARY KEY (Singleton);

-- Signed-in users. AccessEpoch increases when the user's ACL entries or memberships change.
CREATE TABLE Users (
  UserId           STRING(128) NOT NULL,       -- auth subject (not client-chosen)
  EmailNormalized  STRING(320),                -- NULL for providers without an email
  EmailVerified    BOOL NOT NULL,
  Profile          openforis.collectone.v1.survey.CachedProfile,
  AccessEpoch      INT64 NOT NULL,             -- bumped when this user's ACL entries or memberships change
  CreateTime       TIMESTAMP NOT NULL,
  CommitTs         TIMESTAMP NOT NULL OPTIONS (allow_commit_timestamp = true),
) PRIMARY KEY (UserId);
CREATE NULL_FILTERED INDEX UsersByEmail ON Users(EmailNormalized);  -- not unique: re-created accounts can share an email

-- Organizations ---------------------------------------------------------------

CREATE TABLE Organizations (
  OrganizationId   UUID NOT NULL,
  Record           openforis.collectone.v1.survey.Organization NOT NULL,   -- members stripped
  Name             STRING(MAX) AS (Record.name) STORED,
  Listed           BOOL AS (Record.listed) STORED,
  IsDeleted        BOOL AS (Record.is_deleted) STORED,
  SearchTokens     TOKENLIST AS (TOKENIZE_SUBSTRING(CONCAT(IFNULL(Record.name, ''), ' ', IFNULL(Record.description, '')))) HIDDEN,
  CommitTs         TIMESTAMP NOT NULL OPTIONS (allow_commit_timestamp = true),
) PRIMARY KEY (OrganizationId);
-- SearchOrganizations: case-insensitive substring search on name and description.
CREATE SEARCH INDEX OrganizationsSearch ON Organizations(SearchTokens)
  STORING (Listed, IsDeleted);

CREATE TABLE OrganizationMembers (
  OrganizationId   UUID NOT NULL,
  EmailNormalized  STRING(320) NOT NULL,       -- lowercased email, falling back to user_id when email is empty
  Record           openforis.collectone.v1.survey.OrganizationMember NOT NULL,
  UserId           STRING(128) AS (NULLIF(Record.user_id, '')) STORED,   -- NULL until invite redeemed
  Role             openforis.collectone.v1.survey.OrganizationRole AS (Record.role) STORED,
  Status           openforis.collectone.v1.survey.MembershipStatus AS (Record.status) STORED,
  InviteToken      STRING(64) AS (NULLIF(Record.invite_token, '')) STORED,  -- generated by the inviter's client
  CommitTs         TIMESTAMP NOT NULL OPTIONS (allow_commit_timestamp = true),
) PRIMARY KEY (OrganizationId, EmailNormalized),
  INTERLEAVE IN PARENT Organizations ON DELETE CASCADE;
CREATE NULL_FILTERED INDEX MembersByUser ON OrganizationMembers(UserId) STORING (Status, Role);
CREATE INDEX MembersByEmail ON OrganizationMembers(EmailNormalized);          -- bind invites at sign-in
CREATE UNIQUE NULL_FILTERED INDEX MembersByInvite ON OrganizationMembers(InviteToken);

-- One row per organization, plus the global library under the reserved system organization.
CREATE TABLE OrganizationLibraries (
  OrganizationId   UUID NOT NULL,
  Record           openforis.collectone.v1.library.OrganizationLibraryRecord NOT NULL,
  CommitTs         TIMESTAMP NOT NULL OPTIONS (allow_commit_timestamp = true),
) PRIMARY KEY (OrganizationId),
  INTERLEAVE IN PARENT Organizations ON DELETE CASCADE;

-- Fanned out from each library's bundle in the same transaction, for SearchConcepts.
-- Position is the concept's index in its bundle, so resolved order matches the bundle order.
CREATE TABLE LibraryConcepts (
  OrganizationId   UUID NOT NULL,
  ConceptId        STRING(256) NOT NULL,       -- namespaced library ID, e.g. org.<uuid>.cherry_kg
  Concept          openforis.collectone.v1.library.ConceptDef NOT NULL,
  Position         INT64 NOT NULL,
  DataType         openforis.collectone.v1.forms.DataType AS (Concept.data_type) STORED,
  SearchText       STRING(MAX) NOT NULL,       -- concept.id + localized concept.label values (app-built)
  SearchTokens     TOKENLIST AS (TOKENIZE_SUBSTRING(SearchText)) HIDDEN,
) PRIMARY KEY (OrganizationId, ConceptId),
  INTERLEAVE IN PARENT OrganizationLibraries ON DELETE CASCADE;
CREATE SEARCH INDEX LibraryConceptsSearch ON LibraryConcepts(SearchTokens) STORING (DataType);

-- Surveys ---------------------------------------------------------------------

CREATE TABLE Surveys (
  SurveyId             UUID NOT NULL,
  SavedDef             openforis.collectone.v1.survey.SurveyDef NOT NULL,   -- saved head, patchable in place
  AclRules             openforis.collectone.v1.survey.SurveyAcl,            -- entries stripped; NULL on purged tombstones
  -- When AclRules last changed; sharing changes don't restamp the survey definition.
  AclCommitTs          TIMESTAMP OPTIONS (allow_commit_timestamp = true),
  OrganizationId       UUID AS (CAST(NULLIF(SavedDef.organization_id, '') AS UUID)) STORED,  -- NULL = personal
  OwnerId              STRING(MAX) AS (SavedDef.owner_id) STORED,
  OwnerEmail           STRING(320) AS (LOWER(AclRules.owner_id)) STORED,
  State                openforis.collectone.v1.survey.SurveyState AS (SavedDef.state) STORED,
  SharingPolicy        openforis.collectone.v1.survey.SharingPolicy AS (AclRules.sharing_policy) STORED,
  PeerDataVisibility   openforis.collectone.v1.survey.PeerDataVisibility AS (AclRules.peer_data_visibility) STORED,
  PurgedAt             TIMESTAMP OPTIONS (allow_commit_timestamp = true),  -- set by purge job; row is a tombstone
  SearchTokens         TOKENLIST AS (TOKENIZE_SUBSTRING(CONCAT(IFNULL(SavedDef.title, ''), ' ', IFNULL(SavedDef.description, '')))) HIDDEN,
  CommitTs             TIMESTAMP NOT NULL OPTIONS (allow_commit_timestamp = true),
) PRIMARY KEY (SurveyId);
-- SearchPublicSurveys: case-insensitive substring search on title and description.
CREATE SEARCH INDEX SurveysSearch ON Surveys(SearchTokens) STORING (SharingPolicy, State);
CREATE NULL_FILTERED INDEX SurveysByOrganization ON Surveys(OrganizationId, CommitTs)
  STORING (SharingPolicy, State, OwnerId);
-- A caller's own surveys, for survey lists and the per-owner survey quota.
CREATE INDEX SurveysByOwner ON Surveys(OwnerId);
CREATE NULL_FILTERED INDEX SurveysByOwnerEmail ON Surveys(OwnerEmail);

-- 0..1 row; autosave rewrites only this row, not Surveys.SavedDef.
CREATE TABLE SurveyWorkingCopies (
  SurveyId   UUID NOT NULL,
  Def        openforis.collectone.v1.survey.SurveyDef NOT NULL,
  CommitTs   TIMESTAMP NOT NULL OPTIONS (allow_commit_timestamp = true),
) PRIMARY KEY (SurveyId),
  INTERLEAVE IN PARENT Surveys ON DELETE CASCADE;

-- Immutable snapshot appended on save_working_copy. Serves GetSurvey(saved_version)
-- and interpreting old submissions by form_version.
CREATE TABLE SurveyRevisions (
  SurveyId        UUID NOT NULL,
  RevisionNumber  INT64 NOT NULL,             -- server-assigned
  Def             openforis.collectone.v1.survey.SurveyDef NOT NULL,
  Version         STRING(64) AS (Def.version) STORED,
  CommitTs        TIMESTAMP NOT NULL OPTIONS (allow_commit_timestamp = true),
) PRIMARY KEY (SurveyId, RevisionNumber DESC),
  INTERLEAVE IN PARENT Surveys ON DELETE CASCADE;

CREATE TABLE SurveyAclEntries (
  SurveyId          UUID NOT NULL,
  EmailNormalized   STRING(320) NOT NULL,     -- lowercased email, falling back to user_id when email is empty
  Record            openforis.collectone.v1.survey.AclEntry NOT NULL,
  UserId            STRING(128) AS (NULLIF(Record.user_id, '')) STORED,   -- Firebase uid; set when the invite binds
  Role              openforis.collectone.v1.survey.Role AS (Record.role) STORED,
  InviteToken       STRING(64) AS (NULLIF(Record.invite_token, '')) STORED,
  CommitTs          TIMESTAMP NOT NULL OPTIONS (allow_commit_timestamp = true),
) PRIMARY KEY (SurveyId, EmailNormalized),
  INTERLEAVE IN PARENT Surveys ON DELETE CASCADE;
CREATE NULL_FILTERED INDEX AclByUser ON SurveyAclEntries(UserId) STORING (Role);
CREATE INDEX AclByEmail ON SurveyAclEntries(EmailNormalized);
CREATE UNIQUE NULL_FILTERED INDEX AclByInvite ON SurveyAclEntries(InviteToken);

-- Entities (map features) and plot locks --------------------------------------

CREATE TABLE Entities (
  SurveyId        UUID NOT NULL,
  EntityId        UUID NOT NULL,
  Record          openforis.collectone.v1.data.EntityRecord NOT NULL,   -- incl. revision, active_lock
  DatasetId       STRING(128) AS (Record.dataset_id) STORED,   -- ODK entity list name
  IsDeleted       BOOL AS (Record.is_deleted) STORED,
  CreatedBy       STRING(128) AS (Record.audit_info.created_by) STORED,   -- PEER_DATA_VISIBILITY_OWN_ONLY filtering
  Label           STRING(MAX) AS (Record.label) STORED,
  CommitTs        TIMESTAMP NOT NULL OPTIONS (allow_commit_timestamp = true),
  DeletedAt       TIMESTAMP OPTIONS (allow_commit_timestamp = true),
) PRIMARY KEY (SurveyId, EntityId),
  INTERLEAVE IN PARENT Surveys ON DELETE CASCADE;
CREATE INDEX EntitiesDelta ON Entities(SurveyId, CommitTs, EntityId), INTERLEAVE IN Surveys;

-- Active plot locks acquired via AcquirePlotLock / released via ReleasePlotLock.
-- Also mirrored into Entities.Record.active_lock so locks sync to clients.
CREATE TABLE PlotLocks (
  SurveyId        UUID NOT NULL,
  EntityId        UUID NOT NULL,
  Lock            openforis.collectone.v1.data.PlotLock NOT NULL,
) PRIMARY KEY (SurveyId, EntityId),
  INTERLEAVE IN PARENT Surveys ON DELETE CASCADE;

-- Submissions -----------------------------------------------------------------

CREATE TABLE Submissions (
  SurveyId         UUID NOT NULL,
  SubmissionId     UUID NOT NULL,
  Record           openforis.collectone.v1.data.SubmissionRecord NOT NULL,   -- media referenced by URI
  FormId           STRING(128) AS (Record.form_id) STORED,
  IsDeleted        BOOL AS (Record.is_deleted) STORED,
  CreatedBy        STRING(128) AS (Record.audit_info.created_by) STORED,
  ReviewStatus     openforis.collectone.v1.data.ReviewStatus AS (Record.review_status) STORED,
  CommitTs         TIMESTAMP NOT NULL OPTIONS (allow_commit_timestamp = true),
  DeletedAt        TIMESTAMP OPTIONS (allow_commit_timestamp = true),
) PRIMARY KEY (SurveyId, SubmissionId),
  INTERLEAVE IN PARENT Surveys ON DELETE CASCADE;
CREATE INDEX SubmissionsDelta ON Submissions(SurveyId, CommitTs, SubmissionId), INTERLEAVE IN Surveys;

-- Audit, impact, watermarks, feedback -----------------------------------------

-- Table exists and is read by ListAuditRecords / cleared by purgeSurvey,
-- but mutations do not currently write AuditRecords rows.
CREATE TABLE AuditRecords (
  SurveyId    UUID NOT NULL,
  CommitTs    TIMESTAMP NOT NULL OPTIONS (allow_commit_timestamp = true),
  AuditId     UUID NOT NULL,                   -- server-generated
  Record      openforis.collectone.v1.data.AuditRecord NOT NULL,
  TargetId    STRING(64) AS (Record.target_id) STORED,
) PRIMARY KEY (SurveyId, CommitTs, AuditId),
  INTERLEAVE IN PARENT Surveys ON DELETE CASCADE;

-- Written with insert-or-update (upsert) on EventId.
CREATE TABLE ImpactEvents (
  EventId          UUID NOT NULL,
  Record           openforis.collectone.v1.data.ImpactEvent NOT NULL,
  SurveyId         STRING(36) AS (NULLIF(Record.survey_id, '')) STORED,
  OrganizationId   STRING(36) AS (NULLIF(Record.organization_id, '')) STORED,
  Type             openforis.collectone.v1.data.ImpactEventType AS (Record.type) STORED,
  CommitTs         TIMESTAMP NOT NULL OPTIONS (allow_commit_timestamp = true),
) PRIMARY KEY (EventId);
CREATE NULL_FILTERED INDEX ImpactBySurvey ON ImpactEvents(SurveyId, CommitTs, EventId);

-- Replay detection: the highest applied client_seq per client and scope.
CREATE TABLE ClientMutationWatermarks (
  ClientId     STRING(64) NOT NULL,           -- per install / web page load
  Scope        STRING(128) NOT NULL,          -- "surveys/<id>", "surveys/<id>/data", "organizations/<id>", "libraries/<id>", "feedback"
  MaxClientSeq INT64 NOT NULL,
  CommitTs     TIMESTAMP NOT NULL OPTIONS (allow_commit_timestamp = true),
) PRIMARY KEY (ClientId, Scope),
  ROW DELETION POLICY (OLDER_THAN(CommitTs, INTERVAL 365 DAY));

-- In-app feedback reports submitted by users via FeedbackService.
CREATE TABLE FeedbackReports (
  FeedbackId      UUID NOT NULL,
  Record          openforis.collectone.v1.feedback.FeedbackReport NOT NULL,
  Category        openforis.collectone.v1.feedback.FeedbackCategory AS (Record.category) STORED,
  UiElementId     STRING(256) AS (Record.ui_element_id) STORED,
  ReporterUserId  STRING(128) AS (Record.reporter_user_id) STORED,
  CommitTs        TIMESTAMP NOT NULL OPTIONS (allow_commit_timestamp = true),
) PRIMARY KEY (FeedbackId);
CREATE INDEX FeedbackByCommitTs ON FeedbackReports(CommitTs DESC, FeedbackId);
```

### Planned Schema Additions (Not Yet in `schema.sql`)

The following tables, columns, and secondary indexes are part of the target
second-stage design and are **not yet created** in `schema.sql`:

```sql
-- Planned / not yet created in schema.sql: add to CREATE PROTO BUNDLE when ImpactAggregates ships.
-- openforis.collectone.v1.data.ImpactAggregate

-- Planned / not yet created in schema.sql: trash-time index for the purge job.
-- ALTER TABLE Surveys ADD COLUMN TrashedAt TIMESTAMP;
-- CREATE NULL_FILTERED INDEX SurveysByTrashTime ON Surveys(TrashedAt);

-- Planned / not yet created in schema.sql: S2 cell columns and query/cluster indexes on Entities.
-- ALTER TABLE Entities ADD COLUMN S2CellId INT64;
-- ALTER TABLE Entities ADD COLUMN S2CellL10 INT64;
-- ALTER TABLE Entities ADD COLUMN S2CellL14 INT64;
-- CREATE INDEX EntitiesByDataset  ON Entities(SurveyId, DatasetId, EntityId), INTERLEAVE IN Surveys;
-- CREATE INDEX EntitiesBySpace    ON Entities(SurveyId, DatasetId, S2CellId) STORING (IsDeleted), INTERLEAVE IN Surveys;
-- CREATE INDEX EntitiesClusterL10 ON Entities(SurveyId, DatasetId, S2CellL10) STORING (IsDeleted), INTERLEAVE IN Surveys;
-- CREATE INDEX EntitiesClusterL14 ON Entities(SurveyId, DatasetId, S2CellL14) STORING (IsDeleted), INTERLEAVE IN Surveys;
-- CREATE INDEX EntitiesByLabel    ON Entities(SurveyId, DatasetId, Label, EntityId), INTERLEAVE IN Surveys;

-- Planned / not yet created in schema.sql: secondary query columns and indexes on Submissions.
-- ALTER TABLE Submissions ADD COLUMN EntityId UUID AS (CAST(NULLIF(Record.entity_id, '') AS UUID)) STORED;
-- ALTER TABLE Submissions ADD COLUMN CollectorEmail STRING(320) AS (NULLIF(Record.collector_email, '')) STORED;
-- CREATE INDEX SubmissionsByForm      ON Submissions(SurveyId, FormId, SubmissionId), INTERLEAVE IN Surveys;
-- CREATE NULL_FILTERED INDEX SubmissionsByEntity
--                                     ON Submissions(SurveyId, EntityId, SubmissionId), INTERLEAVE IN Surveys;
-- CREATE INDEX SubmissionsByCollector ON Submissions(SurveyId, CollectorEmail, SubmissionId), INTERLEAVE IN Surveys;
-- CREATE INDEX SubmissionsByReview    ON Submissions(SurveyId, ReviewStatus, SubmissionId), INTERLEAVE IN Surveys;

-- Planned / not yet created in schema.sql: secondary indexes on AuditRecords and ImpactEvents.
-- CREATE INDEX AuditByTarget ON AuditRecords(SurveyId, TargetId, CommitTs, AuditId), INTERLEAVE IN Surveys;
-- CREATE NULL_FILTERED INDEX ImpactByOrg ON ImpactEvents(OrganizationId, CommitTs, EventId);

-- Planned / not yet created in schema.sql: content-addressed media metadata in GCS.
-- Today the server reads upload state directly from storage, naming each object after its
-- submission (`surveys/<survey>/submissions/<submission>/<sha256>`), which decides who may
-- download it (see "Submission Media" in
-- docs/technical/model/survey/04-access-control-and-quotas.md). This table needs the
-- submission in its key before it is created.
CREATE TABLE MediaObjects (
  SurveyId     UUID NOT NULL,
  Sha256       BYTES(32) NOT NULL,
  MimeType     STRING(128) NOT NULL,
  ByteSize     INT64 NOT NULL,
  GcsUri       STRING(MAX) NOT NULL,
  Uploaded     BOOL NOT NULL,
  CreateTime   TIMESTAMP NOT NULL,
) PRIMARY KEY (SurveyId, Sha256),
  INTERLEAVE IN PARENT Surveys ON DELETE CASCADE;

-- Planned / not yet created in schema.sql: written by the scheduled impact aggregation job
-- and published atomically by flipping CurrentRunId.
CREATE TABLE ImpactAggregateRuns (
  ScopeType    INT64 NOT NULL,                -- ImpactAggregate.ScopeType
  ScopeId      STRING(64) NOT NULL,           -- survey/org UUID text, ISO code, S2 token, or ''
  CurrentRunId UUID NOT NULL,                 -- server-generated
  ComputedAt   TIMESTAMP NOT NULL,
) PRIMARY KEY (ScopeType, ScopeId);
CREATE TABLE ImpactAggregates (
  ScopeType  INT64 NOT NULL,
  ScopeId    STRING(64) NOT NULL,
  RunId      UUID NOT NULL,
  RowIndex   INT64 NOT NULL,
  Record     openforis.collectone.v1.data.ImpactAggregate NOT NULL,
) PRIMARY KEY (ScopeType, ScopeId, RunId, RowIndex),
  INTERLEAVE IN PARENT ImpactAggregateRuns ON DELETE CASCADE;
```

Note also that `Organizations.DeletedAt`, `LibraryConcepts.Status`, and
`Surveys.{SavedVersion, RecordVersion, HasWorkingCopy, DataAccessEpoch}` from
the initial draft were intentionally omitted from `schema.sql` (working-copy
presence is read from `SurveyWorkingCopies`, and effective visibility keys in
tokens replace `DataAccessEpoch`). For the media authorization rules mentioned
above, see "Submission Media" in
[04-access-control-and-quotas.md](../model/survey/04-access-control-and-quotas.md).

## RPC → Access Pattern Map

| RPC                                                                               | Transaction                                                 | Reads and writes                                                                                                                                                                                                                                   |
| :-------------------------------------------------------------------------------- | :---------------------------------------------------------- | :------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `GetEntity` / `GetSubmission`                                                     | Strong read-only                                            | Primary-key lookup on `Entities` / `Submissions` with `dataVisibility` (`PEER_DATA_VISIBILITY_OWN_ONLY` filter; contributor-identity redaction on `GetSubmission`)                                                                                                      |
| `ListEntities` / `ListSubmissions` (delta)                                        | Strong read-only; last page's token uses its read timestamp | `EntitiesDelta` / `SubmissionsDelta` range scan (survey scope only); `CreatedBy` post-filter for `PEER_DATA_VISIBILITY_OWN_ONLY`; contributor-identity redaction on submissions                                                                                         |
| `ListEntities` / `ListSubmissions` (query)                                        | Strong read-only (pinned stale reads planned)               | Narrows on `DatasetId` / `FormId` and `IsDeleted` in SQL, then filters, sorts, and pages in memory (`entitiesByIds` primary-key `ctx.read` when `entity_ids` is set; planned S2/label/form/entity indexes will push more filtering to SQL)         |
| `ListEntityClusters`                                                              | Strong read-only access check                               | Currently throws `UnsupportedOperationException` (`UNIMPLEMENTED`; planned `GROUP BY S2CellL10/L14` once S2 columns and cluster indexes exist)                                                                                                     |
| `MutateData`                                                                      | Read-write                                                  | Read watermark and target rows → authorize create vs. update (`DataMutationPermissionChecks`) → apply `shared/core` patches → write `Entities`/`Submissions` and watermark (does not write `AuditRecords`); post-commit triggers `DebouncedSurveyTopicNotifier` (`survey_<id>_entities`), `WhispEntityEnricher`, and `AgStackEntityRegistrar` |
| `AcquirePlotLock` / `ReleasePlotLock`                                             | Read-write                                                  | Read/write dedicated `PlotLocks` table and mirror/clear `Entities.Record.active_lock` (bumping `revision`); post-commit publishes `survey_<id>_entities` tickle                                                                                    |
| `PrepareMediaUpload` / `GetMediaDownloadUrl`                                      | Strong read-only                                            | Check survey role (`ROLE_DATA_COLLECTOR` / `ROLE_VIEWER`), `checkNotTrashed` (on download), and submission ownership/visibility/contributor-identity rules (`SubmissionMedia.kt`), then issue signed URLs via `MediaStore` (GCS or local; no `MediaObjects` table yet) |
| `ListSurveyOverviews`                                                             | Strong read-only (`Users.AccessEpoch` checked)              | Union of `SurveysByOwner`, `SurveysByOwnerEmail`, `AclByUser`, `AclByEmail`, and `MembersByUser`/`MembersByEmail` → `SurveysByOrganization` (admins read all `Surveys`); reads `SurveyWorkingCopies` and `Entities` (for `has_working_copy`, `entity_count`, `thumbnail_features`) and pages in memory |
| `BatchGetSurveyOverviews`                                                         | Strong read-only                                            | Point reads on `Surveys` by key (up to 100 IDs) + caller access check → returns `SurveyOverview` (with `state == SURVEY_STATE_DELETED` for purged tombstones) or `NOT_FOUND` (no row) / `PERMISSION_DENIED` per ID                                  |
| `GetSurvey` / `GetSurveyAcl`                                                      | Strong read-only                                            | `GetSurvey` reads `Surveys.SavedDef`, `SurveyWorkingCopies`, or `SurveyRevisions` by `Version` (rejecting trashed surveys) plus role-filtered `AclRules` / `SurveyAclEntries`; `GetSurveyAcl` reads role-filtered `AclRules` / `SurveyAclEntries`  |
| `MutateSurvey`                                                                    | Read-write                                                  | Watermark + `Surveys` (+ `SurveyWorkingCopies`, `SurveyAclEntries`); bumps `Users.AccessEpoch` on ACL changes; `save_working_copy` appends to `SurveyRevisions`; bumps `record_version`; post-commit publishes `survey_<id>_def` (for non-working-copy writes) and invite emails |
| `AcceptSurveyInvite`                                                              | Read-write                                                  | Verifies caller's verified email matches pending `SurveyAclEntries` row, binds `user_id` and marks `INVITATION_STATUS_ACCEPTED`, bumps `record_version` and `Users.AccessEpoch`, publishes `survey_<id>_def`                                                         |
| `GetOrganization` / `ListOrganizations`                                           | Strong read-only                                            | `GetOrganization` reads `Organizations` + `OrganizationMembers` filtered by `Access.viewOf`; `ListOrganizations` checks `Users.AccessEpoch` → `MembersByUser` / `MembersByEmail` → `Organizations`, filtered and paged in memory                   |
| `MutateOrganization` / `JoinOrganization`                                         | Read-write                                                  | `MutateOrganization` checks management / `OrganizationCreationPolicy`, watermark, writes `Organizations` + `OrganizationMembers`, bumps `Users.AccessEpoch`, sends invite emails; `JoinOrganization` verifies email, joins via invite or request, updates `OrganizationMembers` and `Users.AccessEpoch` |
| `GetLibrary` / `GetResolvedLibrary` / `ListLibraries` / `MutateLibrary`           | Strong read-only / read-write                               | Reads `OrganizationLibraries` (merging `ALL_USERS_ORGANIZATION_ID` + org library for `GetResolvedLibrary`; `ListLibraries` checks `Users.AccessEpoch`); `MutateLibrary` rewrites `OrganizationLibraries`, fans out `LibraryConcepts`, and updates the watermark |
| `SearchOrganizations` / `SearchConcepts` / `SearchPublicSurveys`                  | Strong read-only                                            | `SEARCH_SUBSTRING(SearchTokens, @q)` on `OrganizationsSearch` / `LibraryConceptsSearch` / `SurveysSearch`, followed by exact in-memory filtering and sorting                                                                                       |
| `RecordImpactEvents` / `ListImpactEvents` / `GetImpactAggregates` / `ListAuditRecords` | Read-write upsert / strong read-only                   | `RecordImpactEvents` upserts `ImpactEvents`; `ListImpactEvents` and `ListAuditRecords` check `Users.AccessEpoch` and filter in memory (admins/organizers/managers); `GetImpactAggregates` is a temporary live `METRIC_FEATURES`-only stub reading `Surveys` and `Entities` |
| `SyncService.SyncChanges`                                                         | Delegates per scope                                         | `ListBackedSyncService` dispatches each cursor to its `List*` handler, sharing the same tokens, transactions, and access checks                                                                                                                    |
| `FeedbackService` (`SubmitFeedback`, `PrepareFeedbackMediaUpload`, `ListFeedback`, `UpdateFeedbackReview`) | Read-write / strong read-only | `SubmitFeedback` writes `FeedbackReports` + `ClientMutationWatermarks` (`"feedback"` scope); `PrepareFeedbackMediaUpload` issues signed URLs under `feedback/<sha256>` in `MediaStore`; `ListFeedback` (`FeedbackByCommitTs` order) and `UpdateFeedbackReview` are admin-only |
| `ClientVersionService` (`GetClientVersionPolicy`, `UpdateClientVersionPolicy`)    | Strong read-only / read-write                               | Reads/writes mobile version policy columns on `ServiceMetadata` (admin-only writes) and refreshes the in-process cache used by `ClientVersionInterceptor`                                                                                          |
| `GeoDataService` (`GetOverlayTileUrl`, `GetPlotStatistics`, `GetPlotTimeSeries`, `GetSceneTileUrl`) | Strong read-only (outside EE calls) | Checks `ROLE_VIEWER` access on `Surveys` and resolves imagery sources (`Organizations`) or plot geometry (`Entities`), then calls Earth Engine outside the Spanner transaction                                                                          |
| `GetAppliedMutations`                                                             | Strong read-only                                            | `ClientMutationWatermarks` prefix scan on `ClientId`, filtered to scopes where the caller may send mutations                                                                                                                                       |
| `ListPlaces`, `ListMutationLogs`                                                  | n/a (bundled seed)                                          | Served from the bundled `UserDataSeed` rather than Spanner (`ListMutationLogs` checks `ROLE_VIEWER` access and `Users.AccessEpoch`, redacting actor names via `ContributorIdentities`; client map search separately calls Mapbox geocoding)             |

## Operational Notes

- **Limits:** 10 MiB per cell (watch `SurveyDef` with translations and
  `xforms_xml_by_form_id`) and 80k mutations per commit. No per-request record
  cap (such as 500 records) is currently enforced in `DataServiceImpl.MutateData`;
  adding one is a recommended safeguard if client batch sizes grow.

- **Survey purge:** Only the trash purge job removes survey data. Today
  `SpannerDataWriter.purgeSurvey` deletes child rows inside a normal read-write
  transaction with `Mutation.delete(child, KeySet.prefixRange(Key.of(id)))` and
  does not delete GCS media objects (see
  [Survey Trash Lifecycle](#survey-trash-lifecycle)); Partitioned DML and GCS
  media cleanup are planned for larger surveys. No user-facing RPC hard-deletes.

- **Organization delete:** Neither `OrganizationServiceImpl` nor a background
  job currently unlinks or re-parents an organization's surveys to personal when
  `is_deleted = true`; a batched background job remains planned.

- **Staging / production vs. local emulator:**
  - **Staging runs on real Cloud Spanner** behind `SpannerDataStore`, while
    local development and tests run against the Cloud Spanner emulator.
  - **`InMemoryDataStore`** lives in production code (`server/src/main/kotlin/.../data/`)
    — not just tests — because **`StagedOverlayDataStore`** wraps it around live
    Spanner for staged `--no-traffic` Cloud Run revisions
    (`SEED_AREA_BACKFILL_ENABLED=false`). Missing sample surveys and
    organizations from `UserDataSeed` are served and mutated in memory without
    writing to the shared live Spanner database.
  - **Startup seed syncing:** On normal startup (`syncSeedMutations = true`),
    `spannerStore` calls `reset()` if `ServiceMetadata.DataEpoch` is unset;
    otherwise it incrementally runs `syncGlobalLibraryFromSeed()`,
    `syncMissingOrganizationsFromSeed()`, and `syncMissingSurveysFromSeed()`,
    followed by `SeedSurveyAreaBackfill`, without wiping user data.
  - **Single-instance Cloud Run (`--max-instances 1`):** Mutation correctness is
    already stateless across instances (replay checks, versions, and quotas run
    inside Spanner read-write transactions), but staging still deploys with
    `--max-instances 1` because several pieces of state remain in-process
    (`TrashPurgeJob`, `SseBroadcaster`, `BalloonAuthStore`, `BalloonDraftStore`,
    `DebouncedSurveyTopicNotifier`, and `ClientVersionServiceImpl`'s policy
    cache). Moving those out of the server process is required before scaling
    beyond one instance.
  - **Spanner sizing and `version_retention_period`:** Regional Cloud Spanner
    deployment; once pinned-snapshot query reads
    (`TimestampBound.ofReadTimestamp(R)`) are enabled, configure
    `version_retention_period` (e.g., ~1 day) so long paging sessions survive.

- **Change streams (planned):** On `Entities`, `Submissions`, and `Surveys`,
  feeding BigQuery export, the impact aggregation job, and async counters.

- **Emulator notes (local dev and tests):**

  - The emulator keeps data in memory, so a restart wipes it. Rotate `DataEpoch`
    on startup so old tokens fail cleanly.

  - When the proto bundle changes against an existing emulator database,
    `SpannerSchema.apply` drops and recreates the database (since the emulator
    breaks existing generated columns on `ALTER PROTO BUNDLE`).

  - It allows only one read-write transaction at a time, so concurrency and
    contention behavior can't be tested on it.

  - Feature support (checked):

    | Feature                                                  | Emulator                                                                                    | Impact                                                                                                           |
    | :------------------------------------------------------- | :------------------------------------------------------------------------------------------ | :--------------------------------------------------------------------------------------------------------------- |
    | `PROTO` columns and `CREATE`/`ALTER`/`DROP PROTO BUNDLE` | Supported (bundle changes break generated columns on existing DBs)                          | `SpannerSchema.apply` recreates the emulator DB when the bundle changes; real Cloud Spanner runs `ALTER` online  |
    | Native `UUID` type                                       | Supported                                                                                   | None                                                                                                             |
    | Search indexes                                           | Partial: Create and drop only; `ALTER SEARCH INDEX` and some options unsupported or ignored | Change a search index by dropping and recreating it in a migration. Rank and quality tests need a real instance. |
    | Row deletion policies (TTL)                              | Not supported: Accepted in DDL, never executed                                              | See "TTL is best-effort garbage collection" below                                                                |

- **TTL is best-effort garbage collection.** Production Spanner also deletes
  expired rows lazily (typically within about 72 hours), so correctness never
  depends on rows disappearing:

  - **Record and survey tombstones are permanent**, so they have no deletion
    policy at all.
  - **Expired watermark rows** that linger only make replay detection stricter,
    which is harmless.
  - **Purged-survey tombstone rows** stay in `Surveys` permanently and keep
    reporting `state == SURVEY_STATE_DELETED` in `BatchGetSurveyOverviews`.
  - **`RetentionSweeper` (planned / not implemented):** A hypothetical optional
    emulator dev task to delete expired `ClientMutationWatermarks` rows with
    Partitioned DML does not exist in the codebase today.

- **Seed and fixtures:** Sample record IDs are deterministic version 5 UUIDs
  derived from the former readable IDs, and the global organization uses the
  reserved `ALL_USERS_ORGANIZATION_ID` from `shared/core`. Clients create new
  records with `RecordIds.newId()`.

## Implementation Plan

- **Storage seam (done):** Split `CollectOneBackend` into RPC handling plus a
  `CollectOneStore` interface, with `SpannerDataStore` as the production store
  and `InMemoryDataStore` used for tests and `StagedOverlayDataStore`.
- **Proto changes (done):** `upsert.trash_time` and `delete.trash_time` move
  surveys to Trash and restore them; `trash_time` on `SurveyDef`/`SurveyOverview`;
  `SURVEY_STATE_DELETED` narrowed to a server-only tombstone marker;
  `SurveyAcl.default_role` and `SurveyOverview.default_role`;
  `BatchGetSurveyOverviews` and `SearchPublicSurveys`; query-only
  `s2_cell_tokens`/`dataset_id` (entities) and `form_id`/`entity_id`
  (submissions); `AcceptSurveyInvite` restricted to organizer-created verified
  email invites; [sync-engine.md](../sync-engine.md) ("Survey Downloads &
  Working Copies", "Foreground Polling") updated. (`ClientSyncState.sync_tokens.surveys`
  still exists in the proto and is persisted as `""` on mobile.)
- **Auth (done):** gRPC `ServerInterceptor` (`Authenticator.interceptor()`)
  verifying Firebase ID tokens with `google-auth-library` `TokenVerifier`,
  `PASSLIST` (`EmailPasslist`), `ADMIN_EMAILS`, `Users` upsert, binding invites
  to verified emails, `OrganizationCreationPolicy`, and `ContributorIdentities`.
- **ID hygiene (partial):** Shared `RecordIds` UUID helpers and seed/fixture
  migration to deterministic v5 UUIDs + `ALL_USERS_ORGANIZATION_ID`
  (`00000000-0000-4000-8000-000000000001`) are done. Strict UUID v4/v5 version
  rejection and lowercase normalization on decode remain planned.
- **Schema and build (done):** `protoc` descriptor-set generation (including
  `google/protobuf/*` and `google/type/*`), `SpannerSchema` additive DDL apply
  with transitive `expandProtoBundle`, emulator-backed tests, incremental
  startup seed syncing, and `StagedOverlayDataStore`.
- **Spanner sync primitives (partial):** `SyncLists` read-timestamp delta
  tokens, `Users.AccessEpoch`, and caller visibility keys are done; pinned stale
  reads (`TimestampBound.ofReadTimestamp(R)`) and HMAC token signing remain
  planned.
- **Data plane (partial):** `Entities`, `PlotLocks`, `Submissions`, `MutateData`
  with create-vs-update authorization, watermarks, post-commit
  `WhispEntityEnricher` / `AgStackEntityRegistrar` / FCM tickles, and
  `FeedbackReports` are done. Writing `AuditRecords` from mutations, S2 columns
  + `ListEntityClusters`, `MediaObjects`, and secondary query indexes remain
  planned.
- **Control plane (done):** Surveys (revisions, working copy, ACL,
  `AclCommitTs`, `OwnerEmail`), organizations, libraries (`LibraryConcepts` with
  `Position`), substring search, and `ServiceMetadata` mobile client version
  policy (`ClientVersionService`).
- **Access-change deltas (done):** `Users.AccessEpoch` in list tokens and
  effective visibility keys (including contributor-identity visibility) in
  entity/submission tokens (replacing `Surveys.DataAccessEpoch`).
- **Trash purge job (partial):** Daily in-process `TrashPurgeJob` is live;
  moving it to an external scheduled job, adding `Surveys.TrashedAt` /
  `SurveysByTrashTime`, Partitioned DML deletes, and GCS media cleanup remain
  planned.
- **Deploy & scale-out (partial):** Cloud Spanner is live in staging on Cloud
  Run; lifting `--max-instances 1` remains planned pending migration of
  in-process state (`TrashPurgeJob`, `SseBroadcaster`, `BalloonAuthStore`,
  `BalloonDraftStore`, `DebouncedSurveyTopicNotifier`, `ClientVersionServiceImpl`
  cache).

### Status

Cloud Spanner is **live in staging** (`SpannerDataStore`), with
`InMemoryDataStore` serving both unit tests and `StagedOverlayDataStore` (for
`--no-traffic` Cloud Run staging revisions sharing the live database). The
implemented schema in
[`server/src/main/resources/spanner/schema.sql`](../../../server/src/main/resources/spanner/schema.sql)
includes all core tables plus `PlotLocks`, `FeedbackReports`
(`FeedbackByCommitTs`), `ServiceMetadata` mobile version policy columns,
`Surveys.AclCommitTs`, `Surveys.OwnerEmail` (`SurveysByOwnerEmail`), and
`LibraryConcepts.Position`, along with startup seed syncing
(`syncGlobalLibraryFromSeed`, `syncMissingOrganizationsFromSeed`,
`syncMissingSurveysFromSeed`, `SeedSurveyAreaBackfill`) and post-commit entity
hooks (`WhispEntityEnricher`, `AgStackEntityRegistrar`,
`DebouncedSurveyTopicNotifier`).

Key differences between the live implementation and the full target design, to
be closed in later stages:

- **Query indexes, S2 clustering, and second-stage tables:** Delta-mode
  `ListEntities` and `ListSubmissions` read through `EntitiesDelta` and
  `SubmissionsDelta`, and query mode narrows by `DatasetId` / `FormId` and
  `IsDeleted` in SQL (`entitiesByIds` uses primary-key reads). Query-mode
  sorting/paging, `ListLibraries`, `ListImpactEvents`, and `ListAuditRecords`
  still process collections in memory; `ListEntityClusters` is unimplemented;
  and `MediaObjects`, `ImpactAggregateRuns`, `ImpactAggregates`, S2 columns on
  `Entities`, secondary query indexes, `AuditByTarget`, `ImpactByOrg`, and
  `Surveys.TrashedAt` / `SurveysByTrashTime` are not yet created in `schema.sql`.
- **Survey and organization lists:** `ListSurveyOverviews` and
  `ListOrganizations` read only the caller's candidates: owned surveys
  (`SurveysByOwner`, plus `SurveysByOwnerEmail` on `AclRules.owner_id`), surveys
  reached through `AclByUser` and `AclByEmail`, and the surveys of the caller's
  organizations (`MembersByUser` / `MembersByEmail`, then
  `SurveysByOrganization`), then page in memory. Administrators read every
  survey and organization. A survey purged while the caller had access only
  through its ACL leaves an open list without a tombstone, which the next fresh
  query corrects. The per-owner survey quota counts through `SurveysByOwner` /
  `SurveysByOwnerEmail`; the daily trash purge still scans all surveys in
  memory, uses regular transaction prefix deletes, and does not delete GCS
  media.
- **Schema upgrades:** `SpannerSchema.apply` transitively expands
  `CREATE PROTO BUNDLE` (`expandProtoBundle`) and applies additive upgrades (new
  bundled proto types, updated proto descriptors, new tables, columns, and
  indexes) rather than running numbered migration files. It doesn't alter
  existing columns or indexes, and recreates local emulator databases when the
  proto bundle changes.
- **Search indexes:** Search indexes use `TOKENIZE_SUBSTRING` and
  `SEARCH_SUBSTRING` (substring rather than full-text matching), as candidates
  the backend filters with exact matching so both stores return identical
  results. `LibraryConcepts` stores each concept's bundle `Position` so resolved
  order matches `GetResolvedLibrary`, and builds `SearchText` from `concept.id`
  and localized `concept.label` values.
- **Authentication and authorization:** Firebase ID token verification runs in a
  gRPC `ServerInterceptor` using `google-auth-library` `TokenVerifier`
  (`AUTH_MODE=firebase` or `dev`), with `PASSLIST` (`EmailPasslist`),
  `ADMIN_EMAILS`, `OrganizationCreationPolicy`, `Users` upsert, verified-email
  invite binding, `Users.AccessEpoch` across list tokens, per-caller
  authorization (`DataMutationPermissionChecks`), and contributor-identity
  redaction (`ContributorIdentities`). Platform administrators include verified
  emails in `ADMIN_EMAILS`, active `ORGANIZATION_ROLE_MANAGER`s of `ALL_USERS_ORGANIZATION_ID`,
  and signed-in callers in `AUTH_MODE=dev` unless `x-dev-role: user`.
  `UsersByEmail` isn't unique, since providers without an email and re-created
  accounts can share one.
- **Effective visibility keys instead of `Surveys.DataAccessEpoch`:** There is
  no `Surveys.DataAccessEpoch` column. Entity tokens carry the caller's
  effective visibility (`"all"` vs `"own:<userId>"`), and submission tokens also
  encode contributor-identity visibility (`"all:own-identities:<userId>"` vs
  `"all"`), so a `PeerDataVisibility` flip, a role change affecting visibility
  or contributor-identity redaction, or another account's token fails with
  `FAILED_PRECONDITION` without writing an epoch — while organizers' tokens
  survive flips that don't change what they see.
- **Remaining operational/hardening items:** Writing `AuditRecords` from
  mutations, pinned stale query reads (`TimestampBound.ofReadTimestamp(R)`),
  HMAC-signed sync tokens, strict UUID v4/v5 version validation, org-delete
  survey unlinking, and moving in-process state out of the server to remove
  Cloud Run `--max-instances 1`.

## Open Questions

- None currently. New questions are added here as implementation proceeds.
