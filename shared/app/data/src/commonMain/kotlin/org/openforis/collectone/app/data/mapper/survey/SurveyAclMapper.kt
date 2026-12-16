/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the License
 * is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express
 * or implied. See the License for the specific language governing permissions and limitations under
 * the License.
 */
package org.openforis.collectone.app.data.mapper.survey

import org.openforis.collectone.app.data.mapper.formatInstantDateOrIso
import org.openforis.collectone.app.data.mapper.parseIsoToInstant
import org.openforis.collectone.app.domain.model.CachedProfile
import org.openforis.collectone.app.domain.model.InvitationStatus
import org.openforis.collectone.app.domain.model.editor.Collaborator
import org.openforis.collectone.app.domain.model.editor.CollaboratorRole
import org.openforis.collectone.app.domain.model.editor.PeerDataVisibility
import org.openforis.collectone.app.domain.model.editor.SharingPolicy
import org.openforis.collectone.proto.survey.AclEntry
import org.openforis.collectone.proto.survey.CachedProfile as CachedProfileProto
import org.openforis.collectone.proto.survey.PeerDataVisibility as PeerDataVisibilityProto
import org.openforis.collectone.proto.survey.Role
import org.openforis.collectone.proto.survey.SharingPolicy as SharingPolicyProto

/**
 * Maps a survey's sharing settings (collaborators, roles, sharing policy, and peer data visibility)
 * between domain models and `SurveyAcl`. Unset or unknown proto values decode to `RESTRICTED`,
 * `DATA_COLLECTOR`, `PENDING`, and `ALL`, so an ACL written by an older or newer client still maps
 * to a valid setting.
 */
internal object SurveyAclMapper {
  fun collaboratorRoleToProto(role: CollaboratorRole?): Role =
    when (role) {
      CollaboratorRole.VIEWER -> Role.ROLE_VIEWER
      CollaboratorRole.DATA_COLLECTOR -> Role.ROLE_DATA_COLLECTOR
      CollaboratorRole.SURVEY_ORGANIZER -> Role.ROLE_SURVEY_ORGANIZER
      null -> Role.ROLE_DATA_COLLECTOR
    }

  fun collaboratorRoleFromProto(protoRole: Role?): CollaboratorRole =
    when (protoRole) {
      Role.ROLE_VIEWER -> CollaboratorRole.VIEWER
      Role.ROLE_SURVEY_ORGANIZER -> CollaboratorRole.SURVEY_ORGANIZER
      else -> CollaboratorRole.DATA_COLLECTOR
    }

  /**
   * The role of a `default_role` field: `VIEWER` unless it names `DATA_COLLECTOR`, like
   * `AccessControl.effectiveSharingRole`.
   */
  fun sharingRoleFromProto(protoRole: Role?): CollaboratorRole =
    if (protoRole == Role.ROLE_DATA_COLLECTOR) CollaboratorRole.DATA_COLLECTOR
    else CollaboratorRole.VIEWER

  fun collaboratorToProto(c: Collaborator): AclEntry =
    AclEntry(
      user_id = c.userId.orEmpty(),
      email = c.email,
      role = collaboratorRoleToProto(c.role),
      invitation_status =
        when (c.status) {
          InvitationStatus.PENDING -> AclEntry.InvitationStatus.INVITATION_STATUS_PENDING
          InvitationStatus.ACCEPTED -> AclEntry.InvitationStatus.INVITATION_STATUS_ACCEPTED
        },
      invite_token = c.inviteToken.orEmpty(),
      profile = c.profile?.let(::cachedProfileToProto),
    )

  fun collaboratorFromProto(proto: AclEntry): Collaborator =
    Collaborator(
      email = proto.email,
      role = collaboratorRoleFromProto(proto.role),
      status =
        when (proto.invitation_status) {
          AclEntry.InvitationStatus.INVITATION_STATUS_ACCEPTED -> InvitationStatus.ACCEPTED
          else -> InvitationStatus.PENDING
        },
      inviteToken = proto.invite_token.takeIf { it.isNotBlank() },
      userId = proto.user_id.takeIf { it.isNotBlank() },
      profile = proto.profile?.let(::cachedProfileFromProto),
    )

  fun cachedProfileToProto(profile: CachedProfile): CachedProfileProto =
    CachedProfileProto(
      display_name = profile.displayName,
      avatar_url = profile.photoUrl.orEmpty(),
      cached_on = parseIsoToInstant(profile.cachedOn),
    )

  fun cachedProfileFromProto(proto: CachedProfileProto): CachedProfile =
    CachedProfile(
      displayName = proto.display_name,
      photoUrl = proto.avatar_url.takeIf { it.isNotBlank() },
      cachedOn = formatInstantDateOrIso(proto.cached_on),
    )

  fun sharingPolicyToProto(policy: SharingPolicy): SharingPolicyProto =
    when (policy) {
      SharingPolicy.RESTRICTED -> SharingPolicyProto.SHARING_POLICY_RESTRICTED
      SharingPolicy.ANYONE_WITH_LINK -> SharingPolicyProto.SHARING_POLICY_ANYONE_WITH_LINK
      SharingPolicy.PUBLIC -> SharingPolicyProto.SHARING_POLICY_PUBLIC
    }

  fun sharingPolicyFromProto(proto: SharingPolicyProto): SharingPolicy =
    when (proto) {
      SharingPolicyProto.SHARING_POLICY_ANYONE_WITH_LINK -> SharingPolicy.ANYONE_WITH_LINK
      SharingPolicyProto.SHARING_POLICY_PUBLIC -> SharingPolicy.PUBLIC
      else -> SharingPolicy.RESTRICTED
    }

  fun peerDataVisibilityToProto(v: PeerDataVisibility): PeerDataVisibilityProto =
    when (v) {
      PeerDataVisibility.ALL -> PeerDataVisibilityProto.PEER_DATA_VISIBILITY_ALL
      PeerDataVisibility.OWN_ONLY -> PeerDataVisibilityProto.PEER_DATA_VISIBILITY_OWN_ONLY
    }

  fun peerDataVisibilityFromProto(proto: PeerDataVisibilityProto): PeerDataVisibility =
    when (proto) {
      PeerDataVisibilityProto.PEER_DATA_VISIBILITY_OWN_ONLY -> PeerDataVisibility.OWN_ONLY
      else -> PeerDataVisibility.ALL
    }
}
