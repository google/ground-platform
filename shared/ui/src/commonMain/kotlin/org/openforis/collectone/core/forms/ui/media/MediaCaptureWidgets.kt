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
package org.openforis.collectone.core.forms.ui.media

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.core.forms.media.MediaCapture
import org.openforis.collectone.core.forms.media.MediaCaptureKind
import org.openforis.collectone.core.forms.media.MediaCaptureSpec
import org.openforis.collectone.core.forms.model.ComponentState
import org.openforis.collectone.core.forms.ui.FormRunnerViewModel
import org.openforis.collectone.core.forms.ui.FormUiText
import org.openforis.collectone.core.forms.ui.LocalMediaCaptureHandler
import org.openforis.collectone.core.forms.ui.MediaCaptureRequest
import org.openforis.collectone.core.forms.ui.MediaCaptureResult
import org.openforis.collectone.core.forms.ui.MediaCaptureSource
import org.openforis.collectone.core.forms.ui.controls.Button
import org.openforis.collectone.core.forms.ui.controls.OutlinedButton
import org.openforis.collectone.core.forms.ui.controls.OutlinedCard
import org.openforis.collectone.core.forms.ui.controls.TextButton
import org.openforis.collectone.core.forms.ui.resolve
import org.openforis.collectone.core.forms.ui.resources.Res
import org.openforis.collectone.core.forms.ui.resources.forms_media_choose_file
import org.openforis.collectone.core.forms.ui.resources.forms_media_choose_from_device
import org.openforis.collectone.core.forms.ui.resources.forms_media_file_unavailable_capture
import org.openforis.collectone.core.forms.ui.resources.forms_media_file_unavailable_choose
import org.openforis.collectone.core.forms.ui.resources.forms_media_remove
import org.openforis.collectone.core.forms.ui.resources.forms_media_replace_file
import org.openforis.collectone.core.forms.ui.resources.forms_media_upload

/**
 * Photo, video, and audio capture question (`<upload>` bound to a `binary` field).
 *
 * Capture itself is delegated to the host's [LocalMediaCaptureHandler]; this widget renders the
 * question's constraints, the capture / choose-file actions, and a preview of the current answer.
 *
 * Only a restriction is called out: with the ODK `new` appearance
 * ([MediaCaptureSpec.requireNewCapture]) the card has a **Capture only** chip, offers only live
 * capture (and only live retakes), and shows an error when the host can't capture. Otherwise there
 * is no chip: the primary capture action and the secondary "Choose from device" upload already show
 * both sources. The same widget serves the mobile runner and the compact web layout.
 */
@Composable
internal fun MediaCaptureWidget(
  control: ComponentState.ControlState,
  controller: FormRunnerViewModel,
) {
  val spec =
    control.mediaCapture
      ?: MediaCapture.resolveSpec(control.controlDef, control.fieldState.binding)
      ?: return
  val handler = LocalMediaCaptureHandler.current
  val colors = MaterialTheme.colorScheme
  val path = control.canonicalPath
  val fileName = MediaCapture.attachmentFileName(control.fieldState.value)
  // The field value changes whenever the attachment does, so keying on it keeps this in sync.
  val attachment = remember(path, fileName) { fileName?.let { controller.attachmentFor(path) } }
  var errorMessage by remember(path) { mutableStateOf<FormUiText?>(null) }
  var isCapturing by remember(path) { mutableStateOf(false) }

  val launch: (MediaCaptureSource) -> Unit = { source ->
    errorMessage = null
    isCapturing = true
    launchMediaCapture(
      handler = handler,
      controller = controller,
      path = path,
      spec = spec,
      source = source,
      onComplete = { error ->
        isCapturing = false
        if (error != null) errorMessage = error
      },
    )
  }

  // "Capture only" (ODK `new` appearance) locks the question to live camera / microphone capture;
  // otherwise collectors may capture or upload an existing file. Generic file questions only pick.
  val captureOnly = isCaptureOnly(spec)
  val canCapture =
    spec.kind != MediaCaptureKind.FILE && handler.supports(spec.kind, MediaCaptureSource.CAPTURE)
  val canPick =
    !captureOnly &&
      spec.allowsExistingFile &&
      handler.supports(spec.kind, MediaCaptureSource.EXISTING_FILE)

  OutlinedCard(
    modifier = Modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.medium,
    colors = CardDefaults.outlinedCardColors(containerColor = colors.surfaceContainerLow),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      MediaCaptureCardContent(
        spec = spec,
        attachment = attachment,
        fileName = fileName,
        captureOnly = captureOnly,
        canCapture = canCapture,
        canPick = canPick,
        isCapturing = isCapturing,
        handlerDisplayName = handler.displayName,
        errorMessage = errorMessage,
        onLaunch = launch,
        onRemove = {
          errorMessage = null
          controller.removeMedia(path)
        },
      )
    }
  }
}

@Composable
private fun MediaCaptureCardContent(
  spec: MediaCaptureSpec,
  attachment: org.openforis.collectone.core.forms.media.MediaAttachment?,
  fileName: String?,
  captureOnly: Boolean,
  canCapture: Boolean,
  canPick: Boolean,
  isCapturing: Boolean,
  handlerDisplayName: String,
  errorMessage: FormUiText?,
  onLaunch: (MediaCaptureSource) -> Unit,
  onRemove: () -> Unit,
) {
  MediaCaptureHeader(spec)
  when {
    attachment != null -> MediaAttachmentPreview(attachment)
    fileName != null -> MediaUnavailableNotice(fileName = fileName, canCapture = canCapture)
    else -> Unit
  }
  if (fileName == null) {
    MediaEmptyCaptureActions(
      spec = spec,
      captureOnly = captureOnly,
      canCapture = canCapture,
      canPick = canPick,
      isCapturing = isCapturing,
      handlerDisplayName = handlerDisplayName,
      onLaunch = onLaunch,
    )
  } else {
    MediaAttachedActions(
      spec = spec,
      canCapture = canCapture,
      canPick = canPick,
      isCapturing = isCapturing,
      onLaunch = onLaunch,
      onRemove = onRemove,
    )
  }
  errorMessage?.let { message ->
    Text(
      text = message.resolve(),
      style =
        MaterialTheme.typography.bodySmall.copy(
          color = MaterialTheme.colorScheme.error,
          fontWeight = FontWeight.SemiBold,
        ),
    )
  }
}

@Composable
private fun MediaUnavailableNotice(fileName: String, canCapture: Boolean) {
  Text(
    text =
      stringResource(
        if (canCapture) Res.string.forms_media_file_unavailable_capture
        else Res.string.forms_media_file_unavailable_choose,
        fileName,
      ),
    style =
      MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
  )
}

@Composable
private fun MediaEmptyCaptureActions(
  spec: MediaCaptureSpec,
  captureOnly: Boolean,
  canCapture: Boolean,
  canPick: Boolean,
  isCapturing: Boolean,
  handlerDisplayName: String,
  onLaunch: (MediaCaptureSource) -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  if (canCapture) {
    Button(
      onClick = { onLaunch(MediaCaptureSource.CAPTURE) },
      enabled = !isCapturing,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Icon(mediaKindIcon(spec.kind), contentDescription = null, Modifier.size(18.dp))
      Spacer(Modifier.width(8.dp))
      Text(
        stringResource(captureActionLabel(spec.kind)),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
  if (canPick) {
    val pickLabel =
      stringResource(
        if (canCapture) Res.string.forms_media_choose_from_device
        else Res.string.forms_media_choose_file
      )
    if (canCapture) {
      OutlinedButton(
        onClick = { onLaunch(MediaCaptureSource.EXISTING_FILE) },
        enabled = !isCapturing,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(pickLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
    } else {
      Button(
        onClick = { onLaunch(MediaCaptureSource.EXISTING_FILE) },
        enabled = !isCapturing,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Icon(mediaKindIcon(spec.kind), contentDescription = null, Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(pickLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
    }
  }
  if (!canCapture && !canPick) {
    Text(
      text = stringResource(captureUnavailableMessage(spec.kind, captureOnly)),
      style = MaterialTheme.typography.bodySmall.copy(color = colors.error),
    )
  }
  Text(
    text = handlerDisplayName,
    style = MaterialTheme.typography.labelSmall.copy(color = colors.onSurfaceVariant),
  )
}

@Composable
private fun MediaAttachedActions(
  spec: MediaCaptureSpec,
  canCapture: Boolean,
  canPick: Boolean,
  isCapturing: Boolean,
  onLaunch: (MediaCaptureSource) -> Unit,
  onRemove: () -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    // Capture-only questions may only be retaken live; never offer a file replace there.
    val retakeSource =
      when {
        canCapture -> MediaCaptureSource.CAPTURE
        canPick -> MediaCaptureSource.EXISTING_FILE
        else -> null
      }
    if (retakeSource != null) {
      OutlinedButton(
        onClick = { onLaunch(retakeSource) },
        enabled = !isCapturing,
        modifier = Modifier.weight(1f),
      ) {
        Text(
          stringResource(
            if (retakeSource == MediaCaptureSource.CAPTURE) retakeActionLabel(spec.kind)
            else Res.string.forms_media_replace_file
          ),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
    if (canCapture && canPick) {
      TextButton(
        onClick = { onLaunch(MediaCaptureSource.EXISTING_FILE) },
        enabled = !isCapturing,
      ) {
        Text(stringResource(Res.string.forms_media_upload), maxLines = 1)
      }
    }
    TextButton(onClick = onRemove, enabled = !isCapturing) {
      Text(stringResource(Res.string.forms_media_remove), maxLines = 1)
    }
  }
}

private fun launchMediaCapture(
  handler: org.openforis.collectone.core.forms.ui.MediaCaptureHandler,
  controller: FormRunnerViewModel,
  path: String,
  spec: MediaCaptureSpec,
  source: MediaCaptureSource,
  onComplete: (FormUiText?) -> Unit,
) {
  val request =
    MediaCaptureRequest(
      fieldPath = path,
      spec = spec,
      source = source,
      suggestedFileName =
        MediaCapture.generateFileName(
          fieldPath = path,
          mimeType = defaultMimeTypeFor(spec.kind),
          epochMillis = controller.session.environment.clockEpochMillis(),
        ),
    )
  handler.launch(request) { result ->
    val error =
      when (result) {
        is MediaCaptureResult.Captured -> controller.attachMedia(path, result.attachment)
        is MediaCaptureResult.Cancelled -> null
        is MediaCaptureResult.Failed ->
          result.localizedMessage ?: FormUiText.Verbatim(result.message)
      }
    onComplete(error)
  }
}

private fun defaultMimeTypeFor(kind: MediaCaptureKind): String =
  when (kind) {
    MediaCaptureKind.PHOTO -> "image/jpeg"
    MediaCaptureKind.VIDEO -> "video/mp4"
    MediaCaptureKind.AUDIO -> "audio/mp4"
    MediaCaptureKind.FILE -> "application/octet-stream"
  }
