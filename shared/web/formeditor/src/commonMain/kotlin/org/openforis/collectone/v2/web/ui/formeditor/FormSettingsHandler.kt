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
package org.openforis.collectone.v2.web.ui.formeditor

import org.openforis.collectone.v2.app.domain.model.FormAvailability
import org.openforis.collectone.v2.app.domain.model.editor.FormPreviewTarget

/** The Form's own settings: title, button label, and where collectors can open it. */
internal class FormSettingsHandler(private val session: FormEditorSession) : FormSettingsActions {
  override fun updateTitle(title: String) = session.mutateForm { it.copy(title = title) }

  override fun updateCtaLabel(ctaLabel: String) = session.mutateForm {
    it.copy(ctaLabel = ctaLabel)
  }

  override fun updateAvailability(availability: FormAvailability) = session.mutateForm {
    val next = it.copy(availability = availability)
    next.copy(
      openInGoogleEarth =
        next.openInGoogleEarth && !session.isTemplate && next.canOpenInGoogleEarth(session.datasets)
    )
  }

  override fun updateOpenInGoogleEarth(enabled: Boolean) = session.mutateForm {
    it.copy(
      openInGoogleEarth =
        enabled && !session.isTemplate && it.canOpenInGoogleEarth(session.datasets)
    )
  }

  override fun enableOnPreviewTarget() {
    updateAvailability(
      when (session.state.value.previewTarget) {
        FormPreviewTarget.MOBILE -> session.form.availability.withMobile(true)
        FormPreviewTarget.WEB -> session.form.availability.withWeb(true)
      }
    )
  }
}
