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
package org.openforis.collectone.v2.app.ui.datacollection.form

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.app.resources.Res
import org.openforis.collectone.v2.app.resources.app_cancel
import org.openforis.collectone.v2.app.resources.app_consent_accept
import org.openforis.collectone.v2.app.resources.app_consent_identity_hidden_body
import org.openforis.collectone.v2.app.resources.app_consent_identity_hidden_title
import org.openforis.collectone.v2.app.resources.app_consent_organizer_terms
import org.openforis.collectone.v2.app.resources.app_consent_protect_privacy_body
import org.openforis.collectone.v2.app.resources.app_consent_protect_privacy_title
import org.openforis.collectone.v2.app.resources.app_consent_public_intro
import org.openforis.collectone.v2.app.resources.app_consent_public_title
import org.openforis.collectone.v2.app.resources.app_consent_title
import org.openforis.collectone.v2.app.resources.app_consent_what_is_public_body
import org.openforis.collectone.v2.app.resources.app_consent_what_is_public_title
import org.openforis.collectone.v2.app.ui.datacollection.DataCollectionActions
import org.openforis.collectone.v2.app.ui.datacollection.DataCollectionUiState
import org.openforis.collectone.v2.core.forms.ui.AlertDialogOverlay
import org.openforis.collectone.v2.core.forms.ui.AlertDialogOverlayDefaultMaxWidth
import org.openforis.collectone.v2.core.forms.ui.controls.Button
import org.openforis.collectone.v2.core.forms.ui.controls.OutlinedButton
import org.openforis.collectone.v2.core.forms.ui.controls.Surface

/**
 * Just-in-time informed consent dialog shown once per survey when a participant starts collecting
 * data in a **Public data** survey or a survey with custom organizer consent terms.
 *
 * @param maxWidth the widest the dialog gets. Hosts pass a larger value so the dialog uses the room
 *   there is (all of a phone's width but its margins) and its buttons fit without wrapping.
 */
@Composable
fun CollectorConsentModalDialog(
  uiState: DataCollectionUiState,
  actions: DataCollectionActions,
  maxWidth: Dp = AlertDialogOverlayDefaultMaxWidth,
) {
  val prompt = uiState.survey.pendingCollectorConsent ?: return

  AlertDialogOverlay(
    onDismissRequest = { actions.dismissCollectorConsent() },
    maxWidth = maxWidth,
    icon = {
      Icon(
        imageVector = if (prompt.isPublicData) Icons.Outlined.Public else Icons.Outlined.Shield,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
      )
    },
    title = {
      Text(
        text =
          if (prompt.isPublicData) {
            stringResource(Res.string.app_consent_public_title)
          } else {
            stringResource(Res.string.app_consent_title)
          },
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (prompt.isPublicData) {
          Text(
            text = stringResource(Res.string.app_consent_public_intro, prompt.surveyTitle),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          ConsentBulletItem(
            title = stringResource(Res.string.app_consent_what_is_public_title),
            body = stringResource(Res.string.app_consent_what_is_public_body),
          )
          ConsentBulletItem(
            title = stringResource(Res.string.app_consent_identity_hidden_title),
            body = stringResource(Res.string.app_consent_identity_hidden_body),
          )
          ConsentBulletItem(
            title = stringResource(Res.string.app_consent_protect_privacy_title),
            body = stringResource(Res.string.app_consent_protect_privacy_body),
          )
        }
        if (prompt.customConsentText.isNotBlank()) {
          OrganizerConsentTerms(prompt.customConsentText)
        }
      }
    },
    confirmButton = {
      Button(onClick = { actions.acceptCollectorConsent() }) {
        Text(
          text = stringResource(Res.string.app_consent_accept),
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          softWrap = false,
        )
      }
    },
    dismissButton = {
      OutlinedButton(onClick = { actions.dismissCollectorConsent() }) {
        Text(stringResource(Res.string.app_cancel))
      }
    },
  )
}

/** The survey organizer's own consent terms, set apart from the standard notice. */
@Composable
private fun OrganizerConsentTerms(text: String) {
  Surface(
    shape = MaterialTheme.shapes.small,
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text(
        text = stringResource(Res.string.app_consent_organizer_terms),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun ConsentBulletItem(title: String, body: String) {
  Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Text(
      text = "• $title",
      style = MaterialTheme.typography.labelMedium,
      fontWeight = FontWeight.Bold,
      color = MaterialTheme.colorScheme.onSurface,
    )
    Text(
      text = body,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.padding(start = 10.dp),
    )
  }
}
