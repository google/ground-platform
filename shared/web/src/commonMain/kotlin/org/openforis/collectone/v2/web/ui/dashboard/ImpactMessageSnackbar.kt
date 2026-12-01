/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.v2.web.ui.dashboard

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.v2.core.forms.ui.controls.TextButton
import org.openforis.collectone.v2.web.resources.Res
import org.openforis.collectone.v2.web.resources.web_dismiss

/**
 * Snackbar confirming an impact summary download, shared by the Impact views: shows [message], if
 * any, until [onDismiss] is clicked or a few seconds have passed.
 */
@Composable
internal fun ImpactMessageSnackbar(
  message: String?,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  if (message == null) return
  LaunchedEffect(message) {
    kotlinx.coroutines.delay(4_000)
    onDismiss()
  }
  Snackbar(
    modifier = modifier.padding(16.dp),
    action = {
      TextButton(onClick = onDismiss) {
        Text(stringResource(Res.string.web_dismiss))
      }
    },
  ) {
    Text(message)
  }
}
