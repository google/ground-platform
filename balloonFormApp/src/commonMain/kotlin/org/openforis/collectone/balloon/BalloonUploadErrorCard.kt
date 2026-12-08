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
package org.openforis.collectone.balloon

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.openforis.collectone.ui.controls.Button
import org.openforis.collectone.ui.controls.OutlinedButton
import org.openforis.collectone.ui.controls.Surface

@Composable
internal fun BalloonUploadErrorCard(
  config: BalloonConfig,
  failed: FailedBalloonSubmission,
  isSubmitting: Boolean,
  onRetry: () -> Unit,
  onSwitchAccount: () -> Unit,
  onBackToForm: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier =
      modifier
        .testTag("balloon_upload_error_card")
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 10.dp, vertical = 10.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    BalloonUploadErrorBanner(message = failed.message)

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      OutlinedButton(
        onClick = onBackToForm,
        enabled = !isSubmitting,
        modifier = Modifier.weight(1f).heightIn(min = 32.dp).testTag("balloon_back_to_form_button"),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
      ) {
        Text("Back to form")
      }
      Button(
        onClick = onRetry,
        enabled = !isSubmitting,
        modifier =
          Modifier.weight(1.3f).heightIn(min = 32.dp).testTag("balloon_retry_upload_button"),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
      ) {
        Icon(
          imageVector = Icons.Outlined.Refresh,
          contentDescription = null,
          modifier = Modifier.size(14.dp),
        )
        Spacer(Modifier.width(5.dp))
        Text("Retry upload")
      }
    }

    if (config.canSyncWithViewerAuth) {
      OutlinedButton(
        onClick = onSwitchAccount,
        enabled = !isSubmitting,
        modifier =
          Modifier.fillMaxWidth().heightIn(min = 32.dp).testTag("balloon_switch_account_button"),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
          contentDescription = null,
          modifier = Modifier.size(14.dp),
        )
        Spacer(Modifier.width(5.dp))
        Text("Sign in with a different Collect One account")
      }
    }
  }
}

@Composable
private fun BalloonUploadErrorBanner(message: String) {
  Surface(
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.errorContainer,
    contentColor = MaterialTheme.colorScheme.onErrorContainer,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(10.dp),
      verticalAlignment = Alignment.Top,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Icon(
        imageVector = Icons.Outlined.CloudOff,
        contentDescription = null,
        modifier = Modifier.size(18.dp),
      )
      Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
          text = "Couldn't sync submission to Collect One",
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
        )
        Text(text = message, style = MaterialTheme.typography.bodySmall)
      }
    }
  }
}
