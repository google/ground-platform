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
package org.openforis.collectone.v2.web.ui.organization

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.domain.model.MembershipStatus
import org.openforis.collectone.v2.app.domain.model.Organization
import org.openforis.collectone.v2.app.domain.model.OrganizationRole
import org.openforis.collectone.v2.app.ui.text.descriptionRes
import org.openforis.collectone.v2.app.ui.text.labelRes
import org.openforis.collectone.v2.core.forms.ui.controls.Button
import org.openforis.collectone.v2.core.forms.ui.controls.ElevatedCard
import org.openforis.collectone.v2.core.forms.ui.controls.IconButton
import org.openforis.collectone.v2.core.forms.ui.controls.OutlinedButton
import org.openforis.collectone.v2.core.forms.ui.controls.TextButton
import org.openforis.collectone.v2.web.domain.model.canChangeMember
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.org_approve
import org.openforis.collectone.v2.web.resources.org_cancel
import org.openforis.collectone.v2.web.resources.org_decline
import org.openforis.collectone.v2.web.resources.org_error_enter_name
import org.openforis.collectone.v2.web.resources.org_field_role
import org.openforis.collectone.v2.web.resources.org_invite
import org.openforis.collectone.v2.web.resources.org_invite_label
import org.openforis.collectone.v2.web.resources.org_leave
import org.openforis.collectone.v2.web.resources.org_leave_body
import org.openforis.collectone.v2.web.resources.org_leave_organization
import org.openforis.collectone.v2.web.resources.org_leave_title
import org.openforis.collectone.v2.web.resources.org_member_you
import org.openforis.collectone.v2.web.resources.org_members_admins_help
import org.openforis.collectone.v2.web.resources.org_members_asked_to_join
import org.openforis.collectone.v2.web.resources.org_members_invite_pending
import org.openforis.collectone.v2.web.resources.org_members_invited_title
import org.openforis.collectone.v2.web.resources.org_members_manager_help
import org.openforis.collectone.v2.web.resources.org_members_page_name
import org.openforis.collectone.v2.web.resources.org_members_requested
import org.openforis.collectone.v2.web.resources.org_members_requests_body
import org.openforis.collectone.v2.web.resources.org_members_requests_title
import org.openforis.collectone.v2.web.resources.org_platform_admins
import org.openforis.collectone.v2.web.resources.org_remove_member
import org.openforis.collectone.v2.web.resources.org_revoke_invite
import org.openforis.collectone.v2.web.resources.org_tab_members
import org.openforis.collectone.v2.web.ui.common.DropdownSelector
import org.openforis.collectone.v2.web.ui.common.SectionLabel
import org.openforis.collectone.v2.web.ui.common.people.AcceptInviteDialog
import org.openforis.collectone.v2.web.ui.common.people.PendingInviteLinkRow
import org.openforis.collectone.v2.web.ui.common.people.PersonRow
import org.openforis.collectone.v2.web.ui.text.OrganizationMessage

@Composable
internal fun MembersPane(
  uiState: OrganizationUiState,
  actions: OrganizationMembershipActions,
  organization: Organization,
  isManager: Boolean,
) {
  val email = uiState.signedInUserEmail
  val view = uiState.membersView(organization)
  var acceptingEmail by remember { mutableStateOf<String?>(null) }
  var leaving by remember { mutableStateOf(false) }
  val enterNameError = stringResource(Res.string.org_error_enter_name)

  organization
    .member(acceptingEmail.orEmpty())
    ?.takeIf { it.status == MembershipStatus.INVITED }
    ?.let { invitee ->
      AcceptInviteDialog(
        title = organization.name,
        inviteeEmail = invitee.email,
        roleLabel = stringResource(invitee.role.labelRes),
        peopleListName = stringResource(Res.string.org_members_page_name),
        onAccept = { name, photo ->
          // The only refusal is a blank name (InviteOrganizationMemberUseCase.acceptError).
          actions.acceptInvite(organization.id, invitee.email, name, photo)?.let {
            (it as? OrganizationMessage.Text)?.text ?: enterNameError
          }
        },
        onDismiss = { acceptingEmail = null },
      )
    }
  if (leaving) {
    AlertDialog(
      onDismissRequest = { leaving = false },
      title = { Text(stringResource(Res.string.org_leave_title, organization.name)) },
      text = { Text(stringResource(Res.string.org_leave_body)) },
      confirmButton = {
        Button(
          onClick = {
            leaving = false
            actions.removeMember(organization.id, email)
          },
          colors =
            ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.error,
              contentColor = MaterialTheme.colorScheme.onError,
            ),
        ) {
          Text(stringResource(Res.string.org_leave))
        }
      },
      dismissButton = {
        TextButton(onClick = { leaving = false }) { Text(stringResource(Res.string.org_cancel)) }
      },
    )
  }

  Column(
    modifier = Modifier.widthIn(max = OrganizationPaneMaxWidth),
    verticalArrangement = Arrangement.spacedBy(20.dp),
  ) {
    if (isManager && view.requests.isNotEmpty()) {
      MembersCard(stringResource(Res.string.org_members_requests_title)) {
        Text(
          stringResource(Res.string.org_members_requests_body, organization.name),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        view.requests.forEach { person ->
          key(person.email) {
            PersonRow(
              displayName = person.displayName,
              email = person.email,
              photoUrl = person.profile?.photoUrl,
              detail = stringResource(Res.string.org_members_asked_to_join),
              pending = true,
              pendingLabel = stringResource(Res.string.org_members_requested),
            ) {
              OutlinedButton(onClick = { actions.removeMember(organization.id, person.email) }) {
                Text(stringResource(Res.string.org_decline))
              }
              Spacer(Modifier.width(8.dp))
              Button(onClick = { actions.approveRequest(organization.id, person.email) }) {
                Icon(Icons.Outlined.Check, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(Res.string.org_approve))
              }
            }
          }
        }
      }
    }

    MembersCard(
      if (organization.isSynthetic) stringResource(Res.string.org_platform_admins)
      else stringResource(Res.string.org_tab_members)
    ) {
      if (isManager) InviteMemberRow(actions, organization)
      if (organization.isSynthetic) {
        Text(
          stringResource(Res.string.org_members_admins_help),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      view.active.forEach { person ->
        key(person.email) {
          val isSelf = uiState.isSelf(person.email)
          val canChange = uiState.canChangeMember(organization, person)
          PersonRow(
            displayName =
              if (isSelf) stringResource(Res.string.org_member_you, person.displayName)
              else person.displayName,
            email = person.email,
            photoUrl = person.profile?.photoUrl,
            detail =
              if (person.role == OrganizationRole.MANAGER)
                stringResource(OrganizationRole.MANAGER.descriptionRes)
              else stringResource(OrganizationRole.MEMBER.descriptionRes),
          ) {
            if (isManager) {
              Box(modifier = Modifier.width(170.dp)) {
                DropdownSelector(
                  label = stringResource(Res.string.org_field_role),
                  selectedText = stringResource(person.role.labelRes),
                  options =
                    if (organization.isSynthetic) listOf(OrganizationRole.MANAGER)
                    else OrganizationRole.entries,
                  optionText = { stringResource(it.labelRes) },
                  onSelect = { actions.setMemberRole(organization.id, person.email, it) },
                )
              }
              if (!isSelf) {
                IconButton(
                  onClick = { actions.removeMember(organization.id, person.email) },
                  enabled = canChange,
                ) {
                  Icon(
                    Icons.Outlined.Close,
                    contentDescription =
                      stringResource(Res.string.org_remove_member, person.displayName),
                  )
                }
              }
            } else {
              Text(
                stringResource(person.role.labelRes),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 10.dp, end = 12.dp),
              )
            }
          }
        }
      }
      if (isManager) {
        Text(
          stringResource(Res.string.org_members_manager_help),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    if (isManager && view.invited.isNotEmpty()) {
      MembersCard(stringResource(Res.string.org_members_invited_title)) {
        view.invited.forEach { person ->
          key(person.email) {
            PersonRow(
              displayName = person.displayName,
              email = person.email,
              photoUrl = person.profile?.photoUrl,
              pending = true,
              detail =
                stringResource(
                  Res.string.org_members_invite_pending,
                  stringResource(person.role.labelRes),
                ),
              footer =
                person.inviteToken?.let { token ->
                  {
                    PendingInviteLinkRow(
                      token = token,
                      onResetLink = { actions.resetInviteLink(organization.id, person.email) },
                      onOpenAsInvitee = { acceptingEmail = person.email },
                    )
                  }
                },
            ) {
              IconButton(onClick = { actions.removeMember(organization.id, person.email) }) {
                Icon(
                  Icons.Outlined.Close,
                  contentDescription = stringResource(Res.string.org_revoke_invite, person.email),
                )
              }
            }
          }
        }
      }
    }

    if (organization.isMember(email)) {
      TextButton(
        onClick = { leaving = true },
        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
      ) {
        Text(stringResource(Res.string.org_leave_organization))
      }
    }
  }
}

@Composable
private fun MembersCard(title: String, content: @Composable () -> Unit) {
  ElevatedCard(
    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
  ) {
    Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      SectionLabel(title)
      content()
    }
  }
}

@Composable
private fun InviteMemberRow(actions: OrganizationMembershipActions, organization: Organization) {
  // Everyone is implicitly a member of "All users", so only Managers are invited to it.
  val roles =
    if (organization.isSynthetic) listOf(OrganizationRole.MANAGER) else OrganizationRole.entries
  var email by remember { mutableStateOf("") }
  var role by remember(organization.id) { mutableStateOf(roles.first()) }
  var error by remember { mutableStateOf<OrganizationMessage?>(null) }
  Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
    OutlinedTextField(
      value = email,
      onValueChange = {
        email = it
        error = null
      },
      label = { Text(stringResource(Res.string.org_invite_label)) },
      singleLine = true,
      isError = error != null,
      supportingText = error?.let { { Text(it.asString()) } },
      modifier = Modifier.weight(1f),
    )
    Box(modifier = Modifier.width(170.dp).padding(top = 6.dp)) {
      DropdownSelector(
        label = stringResource(Res.string.org_field_role),
        selectedText = stringResource(role.labelRes),
        options = roles,
        optionText = { stringResource(it.labelRes) },
        onSelect = { role = it },
      )
    }
    Button(
      onClick = {
        error = actions.inviteMember(organization.id, email, role)
        if (error == null) email = ""
      },
      enabled = email.isNotBlank(),
      modifier = Modifier.padding(top = 10.dp),
    ) {
      Icon(Icons.Outlined.PersonAdd, contentDescription = null)
      Spacer(Modifier.width(6.dp))
      Text(stringResource(Res.string.org_invite))
    }
  }
}

// ---------------------------------------------------------------------------------------------
// Details
// ---------------------------------------------------------------------------------------------
