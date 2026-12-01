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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.domain.model.InviteLinks
import org.openforis.collectone.v2.core.forms.ui.BadgeTone
import org.openforis.collectone.v2.core.forms.ui.TonalBadge
import org.openforis.collectone.v2.core.forms.ui.appMonospaceFontFamily
import org.openforis.collectone.v2.core.forms.ui.controls.TextButton
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.surveyeditor_people_copied
import org.openforis.collectone.v2.web.resources.surveyeditor_people_copy_link
import org.openforis.collectone.v2.web.resources.surveyeditor_people_invited
import org.openforis.collectone.v2.web.resources.surveyeditor_people_new_link
import org.openforis.collectone.v2.web.resources.surveyeditor_people_open_as_invitee

/**
 * One row in "People with access". Joined people show their cached full name and photo; pending
 * invitees show their email plus their invite link and actions.
 */
@Composable
fun PersonRow(
  displayName: String,
  email: String,
  photoUrl: String?,
  detail: String,
  pending: Boolean = false,
  pendingLabel: String = stringResource(Res.string.surveyeditor_people_invited),
  footer: (@Composable () -> Unit)? = null,
  actions: @Composable () -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
    verticalAlignment = Alignment.Top,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    ProfileAvatar(
      nameOrEmail = displayName,
      photoUrl = photoUrl,
      pending = pending,
      modifier = Modifier.padding(top = 4.dp),
    )
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          displayName,
          style = MaterialTheme.typography.bodyLarge,
          fontWeight = if (pending) FontWeight.Normal else FontWeight.Medium,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f, fill = false),
        )
        if (pending) TonalBadge(text = pendingLabel, tone = BadgeTone.PRIMARY)
      }
      val secondary = if (displayName == email) detail else "$email • $detail"
      Text(
        secondary,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      footer?.invoke()
    }
    Row(verticalAlignment = Alignment.CenterVertically) { actions() }
  }
}

/** Invite link of a pending collaborator, with copy / new link / simulated acceptance. */
@Composable
fun PendingInviteLinkRow(
  token: String,
  onResetLink: (() -> Unit)? = null,
  onOpenAsInvitee: (() -> Unit)? = null,
) {
  // LocalClipboard has no commonMain ClipEntry factory yet.
  @Suppress("DEPRECATION") val clipboard = LocalClipboardManager.current
  var copied by remember(token) { mutableStateOf(false) }
  val url = InviteLinks.url(token)
  Column(modifier = Modifier.padding(top = 4.dp)) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Icon(
        Icons.Outlined.Link,
        contentDescription = null,
        modifier = Modifier.size(16.dp),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        url,
        style = MaterialTheme.typography.labelSmall,
        fontFamily = appMonospaceFontFamily(),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(0.dp)) {
      val padding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
      TextButton(
        onClick = {
          clipboard.setText(AnnotatedString(url))
          copied = true
        },
        contentPadding = padding,
      ) {
        Text(
          stringResource(
            if (copied) Res.string.surveyeditor_people_copied
            else Res.string.surveyeditor_people_copy_link
          ),
          style = MaterialTheme.typography.labelMedium,
        )
      }
      if (onResetLink != null) {
        TextButton(onClick = onResetLink, contentPadding = padding) {
          Text(
            stringResource(Res.string.surveyeditor_people_new_link),
            style = MaterialTheme.typography.labelMedium,
          )
        }
      }
      if (onOpenAsInvitee != null) {
        TextButton(onClick = onOpenAsInvitee, contentPadding = padding) {
          Text(
            stringResource(Res.string.surveyeditor_people_open_as_invitee),
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
          )
        }
      }
    }
  }
}
