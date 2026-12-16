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

import org.openforis.collectone.proto.forms.ControlDef
import org.openforis.collectone.proto.forms.ControlType
import org.openforis.collectone.proto.forms.DataType
import org.openforis.collectone.proto.forms.FieldBinding
import org.openforis.collectone.proto.forms.FieldDefinition
import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.proto.forms.LabelDef
import org.openforis.collectone.proto.forms.ModelDef
import org.openforis.collectone.proto.forms.PrimaryInstance
import org.openforis.collectone.proto.forms.RecordSchema
import org.openforis.collectone.proto.forms.ViewComponent
import org.openforis.collectone.proto.forms.ViewDef

/**
 * Default form definition the workbench starts from when no survey form is active. A developer
 * tooling input, not survey data: survey forms live in the LocalStore.
 */
val DEFAULT_WORKBENCH_FORM_DEF: FormDef =
  FormDef(
    form_id = "workbench_default",
    title = "Workbench Default Form",
    version = "1",
    model =
      ModelDef(
        primary_instance =
          PrimaryInstance(
            record_schema =
              RecordSchema(
                name = "data",
                title = "Workbench Default Form",
                fields = listOf(FieldDefinition(name = "notes", type = DataType.DATA_TYPE_STRING)),
              )
          ),
        bindings =
          listOf(FieldBinding(field_path = "/data/notes", type = DataType.DATA_TYPE_STRING)),
      ),
    view =
      ViewDef(
        components =
          listOf(
            ViewComponent(
              control =
                ControlDef(
                  field_ref = "/data/notes",
                  type = ControlType.CONTROL_TYPE_INPUT,
                  label = LabelDef(text = "Notes"),
                )
            )
          )
      ),
  )
