/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.core.forms.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import org.openforis.collectone.core.forms.model.ComponentState
import org.openforis.collectone.core.forms.model.FinalizationResult
import org.openforis.collectone.core.forms.model.ValidationErrorKind
import org.openforis.collectone.proto.forms.ControlDef
import org.openforis.collectone.proto.forms.ControlType
import org.openforis.collectone.proto.forms.DataType
import org.openforis.collectone.proto.forms.FieldBinding
import org.openforis.collectone.proto.forms.FieldDefinition
import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.proto.forms.ItemsetDef
import org.openforis.collectone.proto.forms.LanguageTranslation
import org.openforis.collectone.proto.forms.LocalizedString
import org.openforis.collectone.proto.forms.MediaRef
import org.openforis.collectone.proto.forms.ModelDef
import org.openforis.collectone.proto.forms.PrimaryInstance
import org.openforis.collectone.proto.forms.RangeConfig
import org.openforis.collectone.proto.forms.RecordSchema
import org.openforis.collectone.proto.forms.SecondaryInstance
import org.openforis.collectone.proto.forms.TranslationCatalog
import org.openforis.collectone.proto.forms.ViewComponent
import org.openforis.collectone.proto.forms.ViewDef

class FormEngineValidationTest {

  @Test
  fun validation_emptyRequiredField_reportsRequiredMessage() {
    val session = FormSession(respondentValidationForm)

    // `age` is empty too, but an empty value does not violate its constraint.
    assertFalse(session.state.isValid)
    assertEquals(1, session.state.validationErrors.size)
    assertEquals(ValidationErrorKind.REQUIRED_MISSING, session.state.validationErrors.first().kind)
    assertEquals("Respondent name is mandatory", session.state.validationErrors.first().message)
  }

  @Test
  fun validation_constraintViolated_reportsConstraintMessage() {
    val session = FormSession(respondentValidationForm)

    session.updateString("name", "Amina")
    session.updateInt("age", 14)

    assertFalse(session.state.isValid)
    assertEquals(
      listOf(ValidationErrorKind.CONSTRAINT_VIOLATED to "Age must be at least 18"),
      session.state.validationErrors.map { it.kind to it.message },
    )
  }

  @Test
  fun validation_rangeValueOutOfBounds_reportsRangeError() {
    val session = FormSession(respondentValidationForm)

    session.updateString("name", "Amina")
    session.updateDouble("score", 15.0)

    assertFalse(session.state.isValid)
    assertEquals(
      listOf(ValidationErrorKind.RANGE_OUT_OF_BOUNDS),
      session.state.validationErrors.map { it.kind },
    )
  }

  @Test
  fun finalize_invalidForm_returnsValidationFailure() {
    val session = FormSession(respondentValidationForm)

    session.updateString("name", "Amina")
    session.updateInt("age", 14)

    assertIs<FinalizationResult.ValidationFailure>(session.finalize())
  }

  @Test
  fun finalize_validForm_succeedsWithEndTime() {
    val session = FormSession(respondentValidationForm)
    session.updateString("name", "Amina")
    session.updateInt("age", 28)
    session.updateDouble("score", 8.0)

    val success = session.finalize()

    assertIs<FinalizationResult.Success>(success)
    assertNotNull(success.recordInstance.metadata?.end_time)
  }

  private val respondentValidationForm: FormDef =
    FormDef(
      form_id = "validation_test",
      model =
        ModelDef(
          primary_instance =
            PrimaryInstance(
              record_schema =
                RecordSchema(
                  name = "data",
                  fields =
                    listOf(
                      FieldDefinition(name = "name", type = DataType.DATA_TYPE_STRING),
                      FieldDefinition(name = "age", type = DataType.DATA_TYPE_INT32),
                      FieldDefinition(name = "score", type = DataType.DATA_TYPE_DOUBLE),
                    ),
                )
            ),
          bindings =
            listOf(
              FieldBinding(
                field_path = "name",
                type = DataType.DATA_TYPE_STRING,
                required_expression = "true()",
                required_message = "Respondent name is mandatory",
              ),
              FieldBinding(
                field_path = "age",
                type = DataType.DATA_TYPE_INT32,
                constraint_expression = ". >= 18 and . <= 120",
                constraint_message = "Age must be at least 18",
              ),
              FieldBinding(field_path = "score", type = DataType.DATA_TYPE_DOUBLE),
            ),
        ),
      view =
        ViewDef(
          components =
            listOf(
              ViewComponent(
                control =
                  ControlDef(
                    field_ref = "score",
                    type = ControlType.CONTROL_TYPE_RANGE,
                    range_config = RangeConfig(start = 0.0, end = 10.0, step = 1.0),
                  )
              )
            )
        ),
    )

  @Test
  fun requiredMessage_fromConventionItext_isReported() {
    val session = FormSession(itextMessagesForm)

    assertEquals("Age is mandatory", session.state.validationErrors.first().message)
  }

  @Test
  fun constraintMessage_fromConventionItext_isReported() {
    val session = FormSession(itextMessagesForm)

    session.updateInt("age", 12)

    assertEquals("Must be 18 or older", session.state.validationErrors.first().message)
  }

  @Test
  fun choiceLabel_fromItext_resolvesEveryItextForm() {
    val session = FormSession(itextMessagesForm)

    val speciesControl = session.state.rootComponents[1] as ComponentState.ControlState
    val oakLabel = speciesControl.options.first { it.value == "oak" }.label
    assertEquals("White Oak", oakLabel.text)
    assertEquals("Oak", oakLabel.shortText)
    assertEquals("Look for rounded lobes", oakLabel.guidanceText)
    assertEquals("jr://images/oak.png", oakLabel.media?.image_uri)
  }

  private val itextMessagesForm: FormDef =
    FormDef(
      form_id = "itext_msg_form",
      default_language = "English",
      model =
        ModelDef(
          primary_instance =
            PrimaryInstance(
              record_schema =
                RecordSchema(
                  name = "data",
                  fields =
                    listOf(
                      FieldDefinition(name = "age", type = DataType.DATA_TYPE_INT32),
                      FieldDefinition(name = "species", type = DataType.DATA_TYPE_SELECT_ONE),
                    ),
                )
            ),
          secondary_instances =
            listOf(
              SecondaryInstance(
                id = "trees",
                rows =
                  listOf(
                    org.openforis.collectone.core.forms.model.secondaryInstanceRow(
                      "name" to "oak",
                      "itextId" to "oak_id",
                    ),
                    org.openforis.collectone.core.forms.model.secondaryInstanceRow(
                      "name" to "pine",
                      "itextId" to "pine_id",
                    ),
                  ),
              )
            ),
          bindings =
            listOf(
              FieldBinding(
                field_path = "age",
                type = DataType.DATA_TYPE_INT32,
                required_expression = "true()",
                constraint_expression = ". >= 18",
              ),
              FieldBinding(field_path = "species", type = DataType.DATA_TYPE_SELECT_ONE),
            ),
          translations =
            TranslationCatalog(
              languages =
                listOf(
                  LanguageTranslation(
                    language = "English",
                    is_default = true,
                    strings =
                      mapOf(
                        "/data/age:jr:requiredMsg" to LocalizedString(value_ = "Age is mandatory"),
                        "/data/age:jr:constraintMsg" to
                          LocalizedString(value_ = "Must be 18 or older"),
                        "oak_id" to
                          LocalizedString(
                            value_ = "White Oak",
                            short_value = "Oak",
                            guidance_value = "Look for rounded lobes",
                            media = MediaRef(image_uri = "jr://images/oak.png"),
                          ),
                        "pine_id" to LocalizedString(value_ = "Eastern Pine"),
                      ),
                  )
                )
            ),
        ),
      view =
        ViewDef(
          components =
            listOf(
              ViewComponent(
                control = ControlDef(field_ref = "age", type = ControlType.CONTROL_TYPE_INPUT)
              ),
              ViewComponent(
                control =
                  ControlDef(
                    field_ref = "species",
                    type = ControlType.CONTROL_TYPE_SELECT_ONE,
                    itemset =
                      ItemsetDef(
                        instance_id = "trees",
                        value_ref = "name",
                        label_ref = "itextId",
                      ),
                  )
              ),
            )
        ),
    )
}
