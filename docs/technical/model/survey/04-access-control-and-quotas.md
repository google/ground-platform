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

# Access Control Lists and Quotas

Access control lists (`SurveyAcl`) and resource quotas (`QuotaLimits`) are
defined as standalone resources in `acl.proto` so permissions and capacity tiers
can be managed independently of the `SurveyDef` schema.

## Roles (`Role`) and Collaborators (`SurveyAcl`)

All users are identified by immutable unique user IDs (e.g., Firebase Auth UIDs)
rather than email addresses. Each collaborator is assigned a `Role`:

| Role | Permissions |
| :--- | :--- |
| `ROLE_VIEWER` | Read-only access enabling map navigation, entity inspection, and submission viewing while hiding/disabling collection and editing actions. |
| `ROLE_DATA_COLLECTOR` | Field data collector or desk photo-interpreter authorized to collect submissions and register ad-hoc geospatial entities. |
| `ROLE_SURVEY_ORGANIZER` | Project supervisor/manager authorized to edit forms, manage ACLs, publish schemas, review conflicts, and export data. |

```protobuf
message CachedProfile {
  string display_name = 1;
  string avatar_url = 2;
  google.protobuf.Timestamp cached_on = 3;
}

message AclEntry {
  string id = 7;

  string user_id = 1;
  Role role = 2;
  enum InvitationStatus {
    INVITATION_STATUS_UNSPECIFIED = 0;
    INVITATION_STATUS_PENDING = 1;
    INVITATION_STATUS_ACCEPTED = 2;
  }
  InvitationStatus invitation_status = 3;
  string email = 4;
  string invite_token = 5;
  CachedProfile profile = 6;
  int32 sort_order = 8;
}

message SurveyAcl {
  string survey_id = 1;
  repeated AclEntry entries = 2;
  SharingPolicy sharing_policy = 3;
  PeerDataVisibility peer_data_visibility = 4;
  string owner_id = 5;
  CachedProfile owner_profile = 6;
  bool collector_consent_required = 7;
  string collector_consent_text = 8;
  bool care_sovereignty_applied = 9;
  repeated string quarantined_user_ids = 10;
  google.protobuf.Timestamp commit_timestamp = 11;
  int64 record_version = 12;
  Role default_role = 13;
}
```

In addition to explicit `entries`, `SurveyAcl` holds the survey's `owner_id` and cached
`owner_profile`, general access rules (`sharing_policy`, `peer_data_visibility`, and
`default_role`), data-governance flags (`collector_consent_required`,
`collector_consent_text`, `care_sovereignty_applied`), QA/QC contributor quarantine
(`quarantined_user_ids`), and sync metadata (`commit_timestamp`, `record_version`).
`default_role` governs what signed-in users granted access through `SHARING_POLICY_ORGANIZATION`,
`SHARING_POLICY_ANYONE_WITH_LINK`, or `SHARING_POLICY_PUBLIC` sharing can do (`ROLE_VIEWER` or `ROLE_DATA_COLLECTOR`;
`ROLE_UNSPECIFIED` defaults to `ROLE_VIEWER`, and `ROLE_SURVEY_ORGANIZER` is never allowed).

## Example: `SurveyAcl`

```textproto
survey_id: "550e8400-e29b-41d4-a716-446655440000"
entries {
  user_id: "uid_987654321"
  role: ROLE_SURVEY_ORGANIZER
  invitation_status: INVITATION_STATUS_ACCEPTED
}
entries {
  user_id: "uid_112233445"
  role: ROLE_DATA_COLLECTOR
  invitation_status: INVITATION_STATUS_ACCEPTED
}
entries {
  user_id: "uid_556677889"
  role: ROLE_VIEWER
  invitation_status: INVITATION_STATUS_PENDING
}
```

## General Access (`SharingPolicy`), Data Visibility (`PeerDataVisibility`), and Organizations

Beyond the explicit ACL, `SurveyAcl.sharing_policy`, `SurveyAcl.default_role`, and
`SurveyAcl.peer_data_visibility` govern who can open a survey, what role general access
grants, and what data participants can see:

| Policy | Who can open the survey (with `default_role`: `ROLE_VIEWER` by default, or `ROLE_DATA_COLLECTOR`) |
| :--- | :--- |
| `SHARING_POLICY_RESTRICTED` | Only the owner and accepted ACL entries (`default_role` does not apply). |
| `SHARING_POLICY_ORGANIZATION` | Additionally every active member of the survey's organization. Invalid when `organization_id` is empty. |
| `SHARING_POLICY_ANYONE_WITH_LINK` | Any signed-in user with a link or QR code (unlisted). |
| `SHARING_POLICY_PUBLIC` | Any signed-in user; the survey is listed in the public directory. |

To avoid conflating open participation with public data visibility, the Survey
editor's **General access** card presents two Google Groups-style stepped
permission sliders across four constant-width audience columns (**Contributors &
organizers**, **Invited people**, **Anyone in your organization**, and
**Anyone** — with **Anyone in your organization** hidden on personal surveys),
plus a **Who can find this survey** dropdown when the survey is open to **Anyone**:

*   **Who can view data**:
    *   Across all sharing policies, contributor identities (names and email
        addresses) on submissions are visible **only to survey organizers** (and
        to each contributor on their own submissions). Non-organizer
        participants see `"Participant (identity hidden)"` on other
        contributors' submissions. The same server-side rule hides
        `collector_name` and `collector_email` (including
        `geometry_polygons[].collector_name`), `MutationLogRecord.actor_name`,
        email addresses in `audit_info`, the device identifier in a
        submission's metadata (`device_id`), the record of the contributor's session (the record's
        `audit_log` and the `audit_file_uri` reference to an attached audit
        file), and the submission's `raw_payload`. The server preserves the
        stored values of hidden fields when such a caller updates a submission,
        and `ListSubmissions` rejects `filter` or `order_by` on
        `collector_name` or `collector_email` with `PERMISSION_DENIED`; see
        "Contributor identity privacy across all tiers" in
        [terminology.md](../../../product/terminology.md#anyone-access-who-can-view-data-vs-who-can-collect-data)
        for every field it covers.
    *   **Contributors & organizers** (`PEER_DATA_VISIBILITY_OWN_ONLY`): Data
        collectors only see their own submissions. Survey organizers can view
        all submissions and contributor identities.
    *   **Invited people** (`PEER_DATA_VISIBILITY_ALL` + `SHARING_POLICY_RESTRICTED`): People
        added to the ACL can view all map features, answers, and photos. Only
        survey organizers can view contributor identities.
    *   **Anyone in your organization** (`PEER_DATA_VISIBILITY_ALL` +
        `SHARING_POLICY_ORGANIZATION`): Active members of the survey's organization can view
        all map features, answers, and photos. Only survey organizers can view
        contributor identities. The hint below the slider names the specific
        organization.
    *   **Anyone** (`PEER_DATA_VISIBILITY_ALL` + `SHARING_POLICY_PUBLIC` or `SHARING_POLICY_ANYONE_WITH_LINK`):
        Anyone can view all map features, answers, and photos. Only survey
        organizers can view contributor identities. Participants must accept a
        just-in-time informed consent notice before collecting data, and forms
        display a persistent public-data reminder banner.
*   **Who can collect data**:
    *   **Invited people** (`SHARING_POLICY_RESTRICTED`): Only people added to the ACL (and
        survey organizers) can open the survey and collect data.
    *   **Anyone in your organization** (`SHARING_POLICY_ORGANIZATION`): Members of the
        survey's organization can open the survey with `default_role`
        (`ROLE_DATA_COLLECTOR` by default, or `ROLE_VIEWER`); managers of the
        organization can also edit the survey.
    *   **Anyone** (`SHARING_POLICY_PUBLIC` by default, or `SHARING_POLICY_ANYONE_WITH_LINK` when unlisted):
        Anyone signed in can open the survey with `default_role`
        (`ROLE_DATA_COLLECTOR` by default, or `ROLE_VIEWER`). Expanding **Who can collect
        data** to **Anyone** defaults **Who can view data** to **Contributors &
        organizers** (*Private submissions*) so organizers must explicitly slide
        **Who can view data** to **Anyone** to make collected data public.
*   **Who can find this survey** (dropdown shown when open to **Anyone**):
    *   **Public (listed in the survey directory)** (`SHARING_POLICY_PUBLIC`): The survey is
        listed in the survey directory so anyone can find and open it, or use
        the direct link and QR code.
    *   **Unlisted (only people with a link or QR code)** (`SHARING_POLICY_ANYONE_WITH_LINK`):
        Only people who have the direct link or scan the QR code can find and
        open the survey. Both modes share identical data visibility, contributor
        identity hiding, and informed consent behavior.

### Share Links and QR Codes

The survey editor's **Share link & QR code** card shows one link, the survey's
page in the web console that serves the editor (`<console>/surveys/<surveyId>`),
and a QR code of that link. What the link opens depends on the device:

*   **Desktop browsers** open the survey in the web console.
*   **Android and iOS devices** are sent to `open-survey.html` before the
    console loads (`survey-link-redirect.js`). That page opens the survey in
    the Collect One app for the platform through the `collectone` URL scheme
    both apps register (`collectone://surveys/<surveyId>`,
    `SurveyAccess.appSurveyUrl`):
    *   On Android it opens the app right away, with an `intent://` link whose
        fallback returns to the page when the app isn't installed.
    *   On iOS the user taps **Open in Collect One**, because Safari shows an
        error when a page opens a URL scheme that no installed app handles.
    *   The page also offers the app builds staged with the deployment, when
        there are any, and **Continue in the browser instead**, which opens
        the survey in the mobile web app (`<mobile web>/?survey=<surveyId>`)
        where one is configured (`MOBILE_WEB_URL`).

The mobile hosts hand the link to `SurveyLinks`, and `MobileApp` opens the
survey once the user is signed in and has accepted the Terms of Service: a
survey they already have opens in the Main Survey; any other survey is looked
up on Download survey, which finds it only if its sharing settings let them in.

The `collectone` scheme opens only an installed app. Opening the app straight
from `https` links (Android App Links and iOS Universal Links) and linking to
the app stores need a published app and a domain that vouches for it, and
aren't set up.

A survey may optionally belong to an **Organization** (`organization.proto`),
the counterpart of a Collect Earth Online institution. Organizations layer on
top of per-survey ACLs rather than replacing them:

*   The survey keeps its `owner_id` and ACL. The owner is always a
    `ROLE_SURVEY_ORGANIZER`.
*   Every active `ORGANIZATION_ROLE_MANAGER` of the organization has `ROLE_SURVEY_ORGANIZER` access to
    every survey in it (edit forms, manage sharing, export data). They are not
    copied into the ACL; clients show them as inherited, read-only entries.
*   `ORGANIZATION_ROLE_MEMBER`s see the organization's surveys in their survey list, can open the
    ones shared with `SHARING_POLICY_ORGANIZATION` policy with `SurveyAcl.default_role`
    (`ROLE_DATA_COLLECTOR` by default, or `ROLE_VIEWER`), and can create new surveys in
    the organization (becoming their owner).
*   Memberships are `MEMBERSHIP_STATUS_INVITED` (a Manager sent an invite link), `MEMBERSHIP_STATUS_REQUESTED` (the
    person asked to join a listed organization), or `MEMBERSHIP_STATUS_ACTIVE`. Only `MEMBERSHIP_STATUS_ACTIVE`
    memberships grant access.
*   There is no organization owner. The last Manager cannot be demoted or
    removed. Deleting an organization clears `organization_id` on its surveys,
    which become personal surveys of their owners; no survey data is deleted.
*   **Organization creation policy** (`OrganizationCreationPolicy` on the
    synthetic `"All users"` organization, enforced by
    `AccessControl.canCreateOrganization`): controls who may create new
    organizations on the deployment — `ORGANIZATION_CREATION_POLICY_ADMINS_ONLY` (platform administrators
    only), `ORGANIZATION_CREATION_POLICY_SPONSORED_USERS` (platform administrators and active members of a
    Sponsored-tier organization, or anyone when the global default tier is
    Sponsored), or `ORGANIZATION_CREATION_POLICY_ANYONE` (any signed-in user; default when unspecified).
*   Besides its name, description, website, and logo, an organization's profile
    optionally records its kind (`organization_type`: government agency,
    cooperative, IPLC organization, NGO, company, research institution, or
    other) and the country it's based in (`country_code`, an ISO 3166-1
    alpha-2 code such as `KE`). Both are informational only and grant no
    access. The synthetic "All users" organization leaves them unset.
*   `exclude_from_platform_aggregates` opts the organization out of
    platform-wide impact aggregation: its surveys are kept out of global,
    country, and grid cell aggregates and organization-suggested indicators,
    while its own dashboards are unaffected (see
    [Impact Aggregation](../../backend/impact-aggregation.md)).

A signed-in person's effective role in a survey (`AccessControl.surveyRole`) is
the strongest of:

*   **Platform administrator** (deployment administrator or active `ORGANIZATION_ROLE_MANAGER` of
    the synthetic `"All users"` organization) → `OWNER` (`ROLE_SURVEY_ORGANIZER` on
    every survey).
*   **Survey owner** → `OWNER` (`ROLE_SURVEY_ORGANIZER`).
*   **Accepted ACL entry** → the entry's `Role`.
*   **Active organization `ORGANIZATION_ROLE_MANAGER`** → `ROLE_SURVEY_ORGANIZER`.
*   **Active organization `ORGANIZATION_ROLE_MEMBER`** under `SHARING_POLICY_ORGANIZATION` policy →
    `SurveyAcl.default_role` (`ROLE_VIEWER` when `ROLE_UNSPECIFIED`, or
    `ROLE_DATA_COLLECTOR`).
*   **Any signed-in user** under `SHARING_POLICY_ANYONE_WITH_LINK` or `SHARING_POLICY_PUBLIC` policy →
    `SurveyAcl.default_role` (`ROLE_VIEWER` when `ROLE_UNSPECIFIED`, or
    `ROLE_DATA_COLLECTOR`).

For links that cannot carry credentials (the KML documents Google Earth fetches
and the entity status shown in its balloons), `SHARING_POLICY_PUBLIC` and `SHARING_POLICY_ANYONE_WITH_LINK`
surveys additionally allow unauthenticated read-only `ROLE_VIEWER` access
(`Access.linkReadRole`); every other read requires a signed-in caller.

## Submission Media

The photos, video, audio, and files of a submission are kept in media storage,
not in the submission's record, and move between clients and the storage
through short-lived signed URLs that the server hands out
(`PrepareMediaUpload`, `GetMediaDownloadUrl`). A signed URL allows one method
on one object for 15 minutes, to whoever holds it, so the server decides who
gets one:

*   **Media belongs to a submission.** The object of a file is named
    `surveys/<survey ID>/submissions/<submission ID>/<SHA-256 of its bytes>`,
    so its name alone says which submission's rules apply. The same bytes
    uploaded for two submissions are two objects. Sharing one object between
    submissions would let anyone who learns a file's hash claim the file for a
    submission of their own and then read it.
*   **Upload** needs a `ROLE_DATA_COLLECTOR` who may change the submission: its
    creator, or a survey organizer. Media may arrive before the server holds
    its submission (a device uploads on its own schedule), so an upload for a
    submission the server doesn't hold yet is accepted from any data collector
    of the survey. An upload URL is only issued for the object of the named
    submission, so a caller can replace the stored bytes of a file only where
    it could change the submission.
*   **Download** follows `GetSubmission`: the caller must be able to view the
    survey, the survey must not be in Trash, and the submission must exist,
    not be deleted, and be one the caller sees (under
    `PEER_DATA_VISIBILITY_OWN_ONLY`, below organizer, only the caller's own).
    Media uploaded ahead of its submission is therefore readable by no one
    until the submission arrives.
*   **The audit file** of the collector's session follows the contributor
    identity rule above: only survey organizers and the submission's creator
    get it. The server recognizes it by the submission's `audit_file_uri`
    (in `metadata` or the record's metadata) holding the object's SHA-256 or
    URI; a reference that is only a file name can't be told from an answer's
    media. The media of a submission whose answers are a `raw_payload` is
    limited the same way, since such callers don't get the payload either.
*   **An object not named after a submission** is not media: nobody can
    download it, and no upload creates or replaces one.
*   **Every refused download looks the same**: `NOT_FOUND`, whether the URI
    isn't media of the survey, the object isn't stored, or the caller may not
    read its submission. A caller without a role on the survey gets
    `PERMISSION_DENIED`, as from every other RPC of the survey.

Although `SubmissionRecord.media_attachments` (field 31) records metadata for
attached media files (file name, MIME type, SHA-256 hash, dimensions, and
duration), the server does not currently verify that uploaded bytes match the
declared SHA-256 or require a requested object's hash to appear in
`media_attachments`.

## Tiered Resource Quotas (`QuotaTier` and `QuotaLimits`)

Open Foris Collect One enforces administrative and operational field collection
limits across two baseline tiers (`QUOTA_TIER_BASIC` for community usage, `QUOTA_TIER_SPONSORED` for
verified partner institutions), with hierarchical overrides configured via
`QuotaLimits`:

*   **Override cascade**: effective limits are resolved field-by-field in order
    **Survey (`SurveyDef.quota_limits`) → Organization
    (`Organization.quota_limits`) → Global (`"All users"`
    `Organization.quota_limits`) → Tier baseline** (any positive integer
    overrides lower layers).
*   **Effective tier**: resolved in order Survey tier → Organization tier →
    `QUOTA_TIER_SPONSORED` when the survey belongs to an organization → Global tier →
    `QUOTA_TIER_BASIC` baseline. Surveys inside an organization therefore default to the
    `QUOTA_TIER_SPONSORED` tier unless overridden.

| Quota Limit | Basic Tier | Sponsored Tier |
| :--- | :---: | :---: |
| `max_surveys_per_owner` | 5 | 100 |
| `max_forms_per_survey` | 5 | 10 |
| `max_questions_per_form` | 10 | 50 |
| `max_photo_questions_per_form` | 1 | 10 |
| `max_predefined_entities` | 1,000 | 10,000 |
| `max_acl_users` | 10 | 50 |
| `max_surveys_per_user` | 5 | 100 |
| `max_adhoc_entities_per_user` | 100 | 200 |
| `max_submissions_per_entity_per_user` | 10 | 50 |
| `max_generated_entities` | 10,000 | 100,000 |
| `max_area_vertices` | 5,000 | 50,000 |

### Surveys per Owner, Deleted Surveys, and Administrators

*   **`max_surveys_per_owner`** counts the surveys a person owns, whether the
    survey names them by user ID or by email. Surveys in Trash (`trash_time`
    set, which is what deleting a survey does) and purged surveys don't count,
    so deleting a survey frees its owner's slot right away.
*   Anyone with `ROLE_SURVEY_ORGANIZER` access (the owner, an accepted organizer on
    the ACL, a Manager of the survey's organization, or a platform
    administrator) can delete a survey from **Survey details** > **Danger
    zone**, in any lifecycle state, including closed and archived.
*   **Platform administrators** (named by the deployment, or active Managers
    of the synthetic "All users" organization) can create any number of
    surveys: `max_surveys_per_owner` doesn't apply to them. Every other quota
    still applies to the surveys they create.

### Generated Entities and Polygon Vertices

*   **`max_generated_entities`** caps the plots a sample design may generate
    into one dataset (see
    [Generated Datasets](02-entity-datasets.md#generated-datasets-sample-designs)).
    Generated plots are counted separately from `max_predefined_entities`, so
    a CEO-scale design (100,000 plots) fits the Sponsored tier. The server
    enforces it when generated plots are published.
*   **`max_area_vertices`** caps the total vertex count across an entire
    geometry (all polygons and rings combined, not per ring): survey area
    boundaries (`SurveyArea.boundary`), inline dataset rows
    (`DataTableRow.geometry`, checked with `GeometryProtos.vertexCount` on
    survey writes), and polygon entity geometries (`EntityRecord.geometry`,
    checked with `GeometryProtos.polygonVertexCount`, including closing
    vertices, on data mutations). It replaces the former fixed 50-vertex
    guardrail on entity polygons, which was a schema rule; as a per-tier quota
    it lets organizers upload country boundaries while keeping hand-drawn field
    geometries small on the Basic tier. Both Basic and Sponsored defaults are
    implemented and enforced server-side.
