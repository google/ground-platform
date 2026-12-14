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
package org.openforis.collectone.app.domain.importer

import org.openforis.collectone.core.forms.model.FormDefinition
import org.openforis.collectone.core.forms.serialization.TextProtoSerializer

/**
 * Imports the form whose `FormDef` textproto is [formTextProto], with ID [formId] (defaults to the
 * definition's own ID). `null` when the definition has no content to import.
 */
internal fun importFormTextProto(formTextProto: String, formId: String = ""): ImportedForm? =
  FormImport.fromFormDefinition(
    FormDefinition(TextProtoSerializer.deserializeFormDef(formTextProto)),
    formId,
  )
