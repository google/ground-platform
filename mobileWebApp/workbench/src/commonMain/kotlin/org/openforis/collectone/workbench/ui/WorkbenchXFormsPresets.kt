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
package org.openforis.collectone.workbench.ui

import org.openforis.collectone.core.forms.serialization.XFormsXmlSerializer
import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.ui.WorkbenchExampleForm

// XForms presets and parsing helpers for the XForms workbench panel. These are developer tooling
// inputs, not survey data: survey forms live in the LocalStore.

/** Default XForms XML loaded into the workbench (the `All field types` example form). */
val DEFAULT_WORKBENCH_XFORMS_XML: String = WorkbenchExampleForm.ALL_FIELD_TYPES.xformsXml

/**
 * [DEFAULT_WORKBENCH_XFORMS_XML] parsed, or null if it doesn't parse. Parsed once, on first use,
 * because every new workbench UI state starts from it; the value never changes after that.
 */
val DEFAULT_WORKBENCH_FORM_DEF: FormDef? by lazy {
  try {
    XFormsXmlSerializer.deserializeFormDef(DEFAULT_WORKBENCH_XFORMS_XML)
  } catch (_: Exception) {
    null
  }
}
