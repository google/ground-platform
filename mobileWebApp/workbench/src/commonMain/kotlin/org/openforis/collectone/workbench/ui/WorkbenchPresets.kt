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

import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.ui.WorkbenchExampleForm

/**
 * Form definition the workbench starts from (the `All field types` example form). A developer
 * tooling input, not survey data: survey forms live in the LocalStore.
 */
val DEFAULT_WORKBENCH_FORM_DEF: FormDef
  get() = WorkbenchExampleForm.ALL_FIELD_TYPES.formDefinition.proto
