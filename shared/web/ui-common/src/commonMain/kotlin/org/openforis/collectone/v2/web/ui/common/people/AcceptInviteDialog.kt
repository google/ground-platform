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
package org.openforis.collectone.v2.web.ui.common.people

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.domain.model.InviteLinks
import org.openforis.collectone.v2.app.domain.model.editor.Collaborator
import org.openforis.collectone.v2.app.ui.text.labelRes
import org.openforis.collectone.v2.core.forms.ui.controls.Button
import org.openforis.collectone.v2.core.forms.ui.controls.TextButton
import org.openforis.collectone.v2.core.forms.ui.controls.clickable
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.surveyeditor_cancel
import org.openforis.collectone.v2.web.resources.surveyeditor_people_accept_invite
import org.openforis.collectone.v2.web.resources.surveyeditor_people_accept_invite_note
import org.openforis.collectone.v2.web.resources.surveyeditor_people_accept_invite_preview
import org.openforis.collectone.v2.web.resources.surveyeditor_people_full_name
import org.openforis.collectone.v2.web.resources.surveyeditor_people_join_title
import org.openforis.collectone.v2.web.resources.surveyeditor_people_profile_photo
import org.openforis.collectone.v2.web.resources.surveyeditor_people_sharing_page
import org.openforis.collectone.v2.web.resources.surveyeditor_people_signed_in_as
import org.openforis.collectone.v2.web.ui.text.EditorText
import org.openforis.collectone.v2.web.ui.text.resolve

/**
 * Simulates what the invitee sees after opening their invite link and signing in: they confirm the
 * name and photo from their account, which Collect One caches on their ACL entry.
 */
@Composable
fun AcceptInviteDialog(
  surveyTitle: String,
  invitee: Collaborator,
  onAccept: (displayName: String, photoUrl: String?) -> StringResource?,
  onDismiss: () -> Unit,
) {
  AcceptInviteDialogContent(
    title = surveyTitle,
    inviteeEmail = invitee.email,
    roleLabel = stringResource(invitee.role.labelRes),
    peopleListName = stringResource(Res.string.surveyeditor_people_sharing_page),
    onAccept = { name, photo -> onAccept(name, photo)?.let { EditorText.Resource(it) } },
    onDismiss = onDismiss,
  )
}

/**
 * [AcceptInviteDialog] for any invite: joining [title] (a survey or an organization) as
 * [inviteeEmail] with [roleLabel]. [peopleListName] names the list where organizers will see the
 * cached name and photo.
 */
@Composable
fun AcceptInviteDialog(
  title: String,
  inviteeEmail: String,
  roleLabel: String,
  peopleListName: String,
  onAccept: (displayName: String, photoUrl: String?) -> String?,
  onDismiss: () -> Unit,
) {
  AcceptInviteDialogContent(
    title = title,
    inviteeEmail = inviteeEmail,
    roleLabel = roleLabel,
    peopleListName = peopleListName,
    onAccept = { name, photo -> onAccept(name, photo)?.let { EditorText.Verbatim(it) } },
    onDismiss = onDismiss,
  )
}

/** [AcceptInviteDialog] content; [onAccept] returns why the invite can't be accepted, or `null`. */
@Composable
private fun AcceptInviteDialogContent(
  title: String,
  inviteeEmail: String,
  roleLabel: String,
  peopleListName: String,
  onAccept: (displayName: String, photoUrl: String?) -> EditorText?,
  onDismiss: () -> Unit,
) {
  var name by remember(inviteeEmail) { mutableStateOf(InviteLinks.suggestedName(inviteeEmail)) }
  var photo by
    remember(inviteeEmail) {
      mutableStateOf<String?>(AVATAR_SCHEME + inviteeEmail.hashCode().mod(PortraitCount))
    }
  var error by remember { mutableStateOf<EditorText?>(null) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(Res.string.surveyeditor_people_join_title, title)) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(
          stringResource(Res.string.surveyeditor_people_accept_invite_preview, inviteeEmail),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          ProfileAvatar(nameOrEmail = name.ifBlank { inviteeEmail }, photoUrl = photo, size = 56.dp)
          Column {
            Text(
              name.ifBlank { inviteeEmail },
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Medium,
            )
            Text(
              stringResource(Res.string.surveyeditor_people_signed_in_as, inviteeEmail, roleLabel),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        OutlinedTextField(
          value = name,
          onValueChange = {
            name = it
            error = null
          },
          label = { Text(stringResource(Res.string.surveyeditor_people_full_name)) },
          singleLine = true,
          isError = error != null,
          supportingText = error?.let { { Text(it.resolve()) } },
          modifier = Modifier.fillMaxWidth(),
        )
        Text(
          stringResource(Res.string.surveyeditor_people_profile_photo),
          style = MaterialTheme.typography.labelLarge,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          (0 until PortraitCount).forEach { i ->
            val url = AVATAR_SCHEME + i
            PhotoChoice(selected = photo == url, onClick = { photo = url }) {
              ProfileAvatar(nameOrEmail = name, photoUrl = url, size = 36.dp)
            }
          }
          PhotoChoice(selected = photo == null, onClick = { photo = null }) {
            ProfileAvatar(
              nameOrEmail = name.ifBlank { inviteeEmail },
              photoUrl = null,
              size = 36.dp,
            )
          }
        }
        Text(
          stringResource(Res.string.surveyeditor_people_accept_invite_note, peopleListName),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          error = onAccept(name, photo)
          if (error == null) onDismiss()
        }
      ) {
        Text(stringResource(Res.string.surveyeditor_people_accept_invite))
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text(stringResource(Res.string.surveyeditor_cancel)) }
    },
  )
}

@Composable
private fun PhotoChoice(selected: Boolean, onClick: () -> Unit, content: @Composable () -> Unit) {
  val ring = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
  Box(
    modifier =
      Modifier.clip(CircleShape)
        .border(2.5.dp, ring, CircleShape)
        .clickable(onClick = onClick)
        .padding(3.dp)
  ) {
    content()
  }
}
