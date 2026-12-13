/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.core.mutation

import org.openforis.collectone.proto.survey.AclEntry
import org.openforis.collectone.proto.survey.PeerDataVisibility
import org.openforis.collectone.proto.survey.Role
import org.openforis.collectone.proto.survey.SharingPolicy
import org.openforis.collectone.proto.survey.SurveyAcl

/** Applies the deletes and merges of a survey's access control list. */
public object SurveyAclMutations {
  /**
   * Clears what [delete] marks on [acl]. An entry mask with only its key removes the person; one
   * that also sets a role, invite token, or profile clears just those.
   */
  // Flat field-by-field delete mask mirroring SurveyAcl; guarded by ProtoFieldCoverageTest.
  @Suppress("CyclomaticComplexMethod")
  public fun applyAclDelete(acl: SurveyAcl, delete: SurveyAcl): SurveyAcl {
    var a = acl
    if (delete.sharing_policy != SharingPolicy.SHARING_POLICY_UNSPECIFIED) {
      a = a.copy(sharing_policy = SharingPolicy.SHARING_POLICY_UNSPECIFIED)
    }
    if (delete.peer_data_visibility != PeerDataVisibility.PEER_DATA_VISIBILITY_UNSPECIFIED) {
      a = a.copy(peer_data_visibility = PeerDataVisibility.PEER_DATA_VISIBILITY_UNSPECIFIED)
    }
    if (delete.owner_id.isNotEmpty()) a = a.copy(owner_id = "")
    if (delete.owner_profile != null) a = a.copy(owner_profile = null)
    if (delete.collector_consent_required) a = a.copy(collector_consent_required = false)
    if (delete.collector_consent_text.isNotEmpty()) a = a.copy(collector_consent_text = "")
    if (delete.care_sovereignty_applied) a = a.copy(care_sovereignty_applied = false)
    if (delete.quarantined_user_ids.isNotEmpty()) a = a.copy(quarantined_user_ids = emptyList())
    if (delete.default_role != Role.ROLE_UNSPECIFIED) {
      a = a.copy(default_role = Role.ROLE_UNSPECIFIED)
    }
    if (delete.entries.isNotEmpty()) {
      a =
        a.copy(
          entries =
            a.entries.applyKeyedDelete(
              deleteItems = delete.entries,
              keyOf = MutationKeys::aclEntryKey,
              isLeaf = {
                it.role == Role.ROLE_UNSPECIFIED &&
                  it.invitation_status == AclEntry.InvitationStatus.INVITATION_STATUS_UNSPECIFIED &&
                  it.invite_token.isEmpty() &&
                  it.profile == null
              },
              applyBranchDelete = { b, d ->
                var e = b
                if (d.role != Role.ROLE_UNSPECIFIED) e = e.copy(role = Role.ROLE_UNSPECIFIED)
                if (d.invite_token.isNotEmpty()) e = e.copy(invite_token = "")
                if (d.profile != null) e = e.copy(profile = null)
                e
              },
            )
        )
    }
    return a
  }

  /**
   * Merges [upsert] onto [base]. Entries merge field by field, so an upsert that only changes a
   * role keeps the stored invite token and profile; `default_role` accepts only
   * [SurveyMutations.SHARING_ROLES].
   */
  // Flat field-by-field upsert merge mirroring SurveyAcl; guarded by ProtoFieldCoverageTest.
  @Suppress("CyclomaticComplexMethod")
  public fun mergeAcl(base: SurveyAcl, upsert: SurveyAcl): SurveyAcl {
    var a = base
    if (upsert.survey_id.isNotEmpty()) a = a.copy(survey_id = upsert.survey_id)
    if (upsert.sharing_policy != SharingPolicy.SHARING_POLICY_UNSPECIFIED) {
      a = a.copy(sharing_policy = upsert.sharing_policy)
    }
    if (upsert.peer_data_visibility != PeerDataVisibility.PEER_DATA_VISIBILITY_UNSPECIFIED) {
      a = a.copy(peer_data_visibility = upsert.peer_data_visibility)
    }
    if (upsert.owner_id.isNotEmpty()) a = a.copy(owner_id = upsert.owner_id)
    if (upsert.owner_profile != null) a = a.copy(owner_profile = upsert.owner_profile)
    if (upsert.collector_consent_required) a = a.copy(collector_consent_required = true)
    if (upsert.collector_consent_text.isNotEmpty()) {
      a = a.copy(collector_consent_text = upsert.collector_consent_text)
    }
    if (upsert.care_sovereignty_applied) a = a.copy(care_sovereignty_applied = true)
    if (upsert.quarantined_user_ids.isNotEmpty()) {
      a = a.copy(quarantined_user_ids = upsert.quarantined_user_ids)
    }
    if (upsert.default_role in SurveyMutations.SHARING_ROLES) {
      a = a.copy(default_role = upsert.default_role)
    }
    if (upsert.entries.isNotEmpty()) {
      a =
        a.copy(
          entries =
            a.entries.mergeKeyedUpsert(
              upsertItems = upsert.entries,
              keyOf = MutationKeys::aclEntryKey,
              mergeItem = { b, u ->
                b.copy(
                  user_id = u.user_id.ifBlank { b.user_id },
                  email = u.email.ifBlank { b.email },
                  role = if (u.role != Role.ROLE_UNSPECIFIED) u.role else b.role,
                  invitation_status =
                    if (
                      u.invitation_status != AclEntry.InvitationStatus.INVITATION_STATUS_UNSPECIFIED
                    ) {
                      u.invitation_status
                    } else {
                      b.invitation_status
                    },
                  invite_token = u.invite_token.ifBlank { b.invite_token },
                  profile = u.profile ?: b.profile,
                  id = u.id.ifBlank { b.id },
                  sort_order = if (u.sort_order != 0) u.sort_order else b.sort_order,
                )
              },
              orderOf = { it.sort_order },
            )
        )
    }
    return a
  }
}
