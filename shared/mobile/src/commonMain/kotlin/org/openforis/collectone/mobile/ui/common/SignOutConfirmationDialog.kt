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
package org.openforis.collectone.mobile.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.core.forms.ui.AlertDialogOverlay
import org.openforis.collectone.core.forms.ui.controls.Button
import org.openforis.collectone.core.forms.ui.controls.OutlinedButton
import org.openforis.collectone.core.forms.ui.controls.Surface
import org.openforis.collectone.mobile.resources.Res
import org.openforis.collectone.mobile.resources.mobile_cancel
import org.openforis.collectone.mobile.resources.mobile_sign_out
import org.openforis.collectone.mobile.resources.mobile_sign_out_anyway
import org.openforis.collectone.mobile.resources.mobile_sign_out_continue
import org.openforis.collectone.mobile.resources.mobile_sign_out_data_loss_warning
import org.openforis.collectone.mobile.resources.mobile_sign_out_dialog_title
import org.openforis.collectone.mobile.resources.mobile_sign_out_offline_confirm_body
import org.openforis.collectone.mobile.resources.mobile_sign_out_offline_confirm_title
import org.openforis.collectone.mobile.resources.mobile_sign_out_warning_body

/** Test tag of the data loss warning in [SignOutConfirmationDialog]. */
const val SIGN_OUT_DATA_LOSS_WARNING_TAG = "sign-out-data-loss-warning"

/** Steps of the mobile sign-out confirmation flow. */
enum class SignOutConfirmationStep {
  NONE,
  WARNING,
  OFFLINE_SECOND_CONFIRM,
}

/**
 * Confirmation dialog shown before signing out of the mobile app. Warns prominently, at every step,
 * that the data downloaded to the device and the form submissions not yet synced will be lost (the
 * local store is cleared on sign-out). Also warns that signing back in requires an internet
 * connection and that signing out while offline may lock the user out of the app; when [isOnline]
 * is false, asks a second time to be sure.
 */
@Composable
fun SignOutConfirmationDialog(
  step: SignOutConfirmationStep,
  isOnline: Boolean,
  onStepChange: (SignOutConfirmationStep) -> Unit,
  onConfirmSignOut: () -> Unit,
) {
  if (step == SignOutConfirmationStep.NONE) return

  val isSecondConfirm = step == SignOutConfirmationStep.OFFLINE_SECOND_CONFIRM
  val icon = if (isSecondConfirm) Icons.Outlined.CloudOff else Icons.AutoMirrored.Outlined.Logout
  val title =
    if (isSecondConfirm) {
      stringResource(Res.string.mobile_sign_out_offline_confirm_title)
    } else {
      stringResource(Res.string.mobile_sign_out_dialog_title)
    }
  val body =
    if (isSecondConfirm) {
      stringResource(Res.string.mobile_sign_out_offline_confirm_body)
    } else {
      stringResource(Res.string.mobile_sign_out_warning_body)
    }
  val confirmLabel =
    when {
      isSecondConfirm -> stringResource(Res.string.mobile_sign_out_anyway)
      !isOnline -> stringResource(Res.string.mobile_sign_out_continue)
      else -> stringResource(Res.string.mobile_sign_out)
    }

  AlertDialogOverlay(
    onDismissRequest = { onStepChange(SignOutConfirmationStep.NONE) },
    icon = {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.error,
      )
    },
    title = {
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        DataLossWarning()
        Text(
          text = body,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (!isOnline && !isSecondConfirm) {
            onStepChange(SignOutConfirmationStep.OFFLINE_SECOND_CONFIRM)
          } else {
            onStepChange(SignOutConfirmationStep.NONE)
            onConfirmSignOut()
          }
        },
        colors =
          ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onError,
          ),
      ) {
        Text(confirmLabel, fontWeight = FontWeight.Bold)
      }
    },
    dismissButton = {
      OutlinedButton(onClick = { onStepChange(SignOutConfirmationStep.NONE) }) {
        Text(stringResource(Res.string.mobile_cancel))
      }
    },
  )
}

/** Warns, ahead of the dialog's other text, that signing out deletes the data on the device. */
@Composable
private fun DataLossWarning() {
  Surface(
    modifier = Modifier.fillMaxWidth().testTag(SIGN_OUT_DATA_LOSS_WARNING_TAG),
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.errorContainer,
    contentColor = MaterialTheme.colorScheme.onErrorContainer,
  ) {
    Row(
      modifier = Modifier.padding(12.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(imageVector = Icons.Outlined.Warning, contentDescription = null)
      Text(
        text = stringResource(Res.string.mobile_sign_out_data_loss_warning),
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Bold,
      )
    }
  }
}
