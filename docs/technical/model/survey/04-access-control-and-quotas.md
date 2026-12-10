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

| Role               | Permissions                                            |
| ------------------ | ------------------------------------------------------ |
| `VIEWER`           | Read-only access enabling map navigation, entity       |
:                    : inspection, and submission viewing while               :
:                    : hiding/disabling collection and editing actions.       :
| `DATA_COLLECTOR`   | Field data collector or desk photo-interpreter authorized to collect submissions and |
:                    : register ad-hoc geospatial entities.                   :
| `SURVEY_ORGANIZER` | Project supervisor/manager authorized to edit forms,   |
:                    : manage ACLs, publish schemas, review conflicts, and    :
:                    : export data.                                           :

```protobuf
message AclEntry {
  string user_id = 1;
  Role role = 2;
  enum InvitationStatus {
    INVITATION_STATUS_UNSPECIFIED = 0;
    PENDING = 1;
    ACCEPTED = 2;
  }
  InvitationStatus invitation_status = 3;
  string email = 4;
  string invite_token = 5;
  CachedProfile profile = 6;
  string id = 7;
  int32 sort_order = 8;
}

message SurveyAcl {
  string survey_id = 1;
  repeated AclEntry entries = 2;
}
```

## Example: `SurveyAcl`

```textproto
survey_id: "550e8400-e29b-41d4-a716-446655440000"
entries {
  user_id: "uid_987654321"
  role: SURVEY_ORGANIZER
  invitation_status: ACCEPTED
}
entries {
  user_id: "uid_112233445"
  role: DATA_COLLECTOR
  invitation_status: ACCEPTED
}
entries {
  user_id: "uid_556677889"
  role: VIEWER
  invitation_status: PENDING
}
```

## General Access (`SharingPolicy`), Data Visibility (`PeerDataVisibility`), and Organizations

Beyond the explicit ACL, `SurveyAcl.sharing_policy` and
`SurveyAcl.peer_data_visibility` govern who can open a survey and what data
participants can see:

| Policy             | Who can open the survey and collect data                  |
| ------------------ | --------------------------------------------------------- |
| `RESTRICTED`       | Only the owner and accepted ACL entries.                  |
| `ORGANIZATION`     | Additionally every active member of the survey's          |
:                    : organization. Invalid when `organization_id` is empty.    :
| `ANYONE_WITH_LINK` | Anyone with a link or QR code (unlisted).                 |
| `PUBLIC`           | Anyone; the survey is listed in the directory.            |

To avoid conflating open participation with public data visibility, the Survey
editor's **General access** card presents two Google Groups-style stepped
permission sliders across four constant-width audience columns (**Contributors &
organizers**, **Invited people**, **Anyone in your organization**, and
**Anyone**), plus a **Hide from survey directory** option when the survey is
open to **Anyone**:

*   **Who can view data**:
    *   Across all sharing policies, contributor identities (names and email
        addresses) on submissions are visible **only to survey organizers** (and
        to each contributor on their own submissions). Non-organizer
        participants see `"Participant (identity hidden)"` on other
        contributors' submissions. The same rule hides the device identifiers
        in a submission's metadata (`device_id`, `subscriber_id`, `sim_serial`,
        `phone_number`), the record of the contributor's session (the record's
        `audit_log` and the `audit_file_uri` reference to an attached audit
        file), and the submission's `raw_payload`, and the server keeps the
        stored values of the hidden fields when such a caller changes the
        submission; see "Contributor identity privacy across all tiers" in
        `docs/product/terminology.md` for every field it covers.
    *   **Contributors & organizers** (`PeerDataVisibility.OWN_ONLY`): Data
        collectors only see their own submissions. Survey organizers can view
        all submissions and contributor identities.
    *   **Invited people** (`PeerDataVisibility.ALL` + `RESTRICTED`): People
        added to the ACL can view all map features, answers, and photos. Only
        survey organizers can view contributor identities.
    *   **Anyone in your organization** (`PeerDataVisibility.ALL` +
        `ORGANIZATION`): Active members of the survey's organization can view
        all map features, answers, and photos. Only survey organizers can view
        contributor identities. The hint below the slider names the specific
        organization.
    *   **Anyone** (`PeerDataVisibility.ALL` + `PUBLIC` or `ANYONE_WITH_LINK`):
        Anyone can view all map features, answers, and photos. Only survey
        organizers can view contributor identities. Participants must accept a
        just-in-time informed consent notice before collecting data, and forms
        display a persistent public-data reminder banner.
*   **Who can collect data**:
    *   **Invited people** (`RESTRICTED`): Only people added to the ACL (and
        survey organizers) can open the survey and collect data.
    *   **Anyone in your organization** (`ORGANIZATION`): Members of the
        survey's organization can open the survey and collect data; managers of
        the organization can also edit the survey.
    *   **Anyone** (`PUBLIC` by default, or `ANYONE_WITH_LINK` when hidden from
        the directory): Anyone can open the survey and submit data. Expanding
        **Who can collect data** to **Anyone** defaults **Who can view data** to
        **Contributors & organizers** (*Private submissions*) so organizers must
        explicitly slide **Who can view data** to **Anyone** to make collected
        data public.
*   **Hide from survey directory** (shown when open to **Anyone**):
    *   **Unchecked** (`PUBLIC`): The survey is listed in the survey directory
        so anyone can find and access it.
    *   **Checked** (`ANYONE_WITH_LINK`): Users need a link or QR code to access
        the survey. Both modes share identical data visibility, contributor
        identity hiding, and informed consent behavior.

A survey may optionally belong to an **Organization** (`organization.proto`),
the counterpart of a Collect Earth Online institution. Organizations layer on
top of per-survey ACLs rather than replacing them:

*   The survey keeps its `owner_id` and ACL. The owner is always a
    `SURVEY_ORGANIZER`.
*   Every active `MANAGER` of the organization has `SURVEY_ORGANIZER` access to
    every survey in it (edit forms, manage sharing, export data). They are not
    copied into the ACL; clients show them as inherited, read-only entries.
*   `MEMBER`s see the organization's surveys in their survey list, can open the
    ones shared with `ORGANIZATION` policy as `DATA_COLLECTOR`s, and can create
    new surveys in the organization (becoming their owner).
*   Memberships are `INVITED` (a Manager sent an invite link), `REQUESTED` (the
    person asked to join a listed organization), or `ACTIVE`. Only `ACTIVE`
    memberships grant access.
*   There is no organization owner. The last Manager cannot be demoted or
    removed. Deleting an organization clears `organization_id` on its surveys,
    which become personal surveys of their owners; no survey data is deleted.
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

A person's effective role in a survey is the strongest of: owner →
`SURVEY_ORGANIZER`; accepted ACL role; organization Manager →
`SURVEY_ORGANIZER`; organization member under `ORGANIZATION` policy →
`DATA_COLLECTOR`; anyone under `ANYONE_WITH_LINK` / `PUBLIC` →
`DATA_COLLECTOR`.

## Tiered Resource Quotas (`QuotaTier` and `QuotaLimits`)

Open Foris Collect One enforces administrative and operational field collection limits
across two tiers (`BASIC` for community usage, `SPONSORED` for verified partner
institutions):

Quota Limit                           | Basic Tier | Sponsored Tier
------------------------------------- | ---------- | --------------
`max_surveys_per_owner`               | 5          | 100
`max_forms_per_survey`                | 5          | 10
`max_questions_per_form`              | 10         | 50
`max_photo_questions_per_form`        | 1          | 10
`max_predefined_entities`             | 1,000      | 10,000
`max_acl_users`                       | 10         | 50
`max_surveys_per_user`                | 5          | 100
`max_adhoc_entities_per_user`         | 100        | 200
`max_submissions_per_entity_per_user` | 10         | 50
`max_generated_entities`              | 10,000     | 100,000
`max_area_vertices`                   | 5,000      | 50,000

### Surveys per Owner, Deleted Surveys, and Administrators

*   **`max_surveys_per_owner`** counts the surveys a person owns, whether the
    survey names them by user ID or by email. Surveys in Trash (`trash_time`
    set, which is what deleting a survey does) and purged surveys don't count,
    so deleting a survey frees its owner's slot right away.
*   Anyone with `SURVEY_ORGANIZER` access (the owner, an accepted organizer on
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
*   **`max_area_vertices`** caps the vertices of each polygon ring: survey area
    boundaries (`SurveyArea.boundary`) and polygon entity geometries
    (`EntityRecord.geometry`). It replaces the former fixed 50-vertex guardrail on
    entity polygons, which was a schema rule; as a per-tier quota it lets
    organizers upload country boundaries while keeping hand-drawn field
    geometries small on the Basic tier.

The Basic tier values for these two quotas are proposed defaults.
