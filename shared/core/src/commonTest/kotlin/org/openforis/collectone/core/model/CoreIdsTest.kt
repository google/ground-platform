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
package org.openforis.collectone.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.core.forms.model.FormDefinition
import org.openforis.collectone.proto.forms.FormDef

class CoreIdsTest {
  @Test
  fun formIdBasicsAndFactories() {
    val empty = FormId("")
    assertTrue(empty.isEmpty)
    assertTrue(empty.isBlank)
    assertEquals("", empty.toString())

    val blank = FormId("   ")
    assertFalse(blank.isEmpty)
    assertTrue(blank.isBlank)

    val a = FormId("form-a")
    val a2 = FormId("form-a")
    val b = FormId("form-b")
    assertEquals(a, a2)
    assertEquals(a.hashCode(), a2.hashCode())
    assertNotEquals(a, b)
    assertTrue(a < b)
    assertEquals("form-a", a.toString())

    assertEquals(FormId("tree-survey"), FormId.parseOrNull("  tree-survey  "))
    assertNull(FormId.parseOrNull(null))
    assertNull(FormId.parseOrNull(""))
    assertNull(FormId.parseOrNull("   "))

    assertEquals(FormId("tree-survey"), FormId.requireNonBlank(" tree-survey "))
    assertFailsWith<IllegalArgumentException> { FormId.requireNonBlank("") }
    assertFailsWith<IllegalArgumentException> { FormId.requireNonBlank("   ") }

    val formDefinition = FormDefinition(FormDef(form_id = "plot_form"))
    assertEquals(FormId("plot_form"), formDefinition.formId)
  }

  @Test
  fun surveyIdBasicsFactoriesAndUuidGeneration() {
    val empty = SurveyId("")
    assertTrue(empty.isEmpty)
    assertTrue(empty.isBlank)
    assertFalse(empty.isUuid)

    val generated = SurveyId.generate()
    assertTrue(generated.isUuid)
    assertFalse(generated.isBlank)
    assertEquals(generated.value, generated.toString())

    assertEquals(SurveyId("s-1"), SurveyId.parseOrNull(" s-1 "))
    assertNull(SurveyId.parseOrNull(null))
    assertNull(SurveyId.parseOrNull("   "))

    assertEquals(SurveyId("s-1"), SurveyId.requireNonBlank(" s-1 "))
    assertFailsWith<IllegalArgumentException> { SurveyId.requireNonBlank(" ") }

    assertTrue(SurveyId("a") < SurveyId("b"))
    assertEquals(SurveyId("s-1"), SurveyId("s-1"))
  }

  @Test
  fun entityIdBasicsFactoriesAndUuidGeneration() {
    val empty = EntityId("")
    assertTrue(empty.isEmpty)
    assertTrue(empty.isBlank)
    assertFalse(empty.isUuid)

    val generated = EntityId.generate()
    assertTrue(generated.isUuid)
    assertEquals(generated.value, generated.toString())

    assertEquals(EntityId("e-1"), EntityId.parseOrNull(" e-1 "))
    assertNull(EntityId.parseOrNull(null))
    assertNull(EntityId.parseOrNull(""))

    assertEquals(EntityId("e-1"), EntityId.requireNonBlank(" e-1 "))
    assertFailsWith<IllegalArgumentException> { EntityId.requireNonBlank("") }

    assertTrue(EntityId("a") < EntityId("b"))
    assertEquals(EntityId("e-1"), EntityId("e-1"))
  }

  @Test
  fun submissionIdBasicsFactoriesAndUuidGeneration() {
    val empty = SubmissionId("")
    assertTrue(empty.isEmpty)
    assertTrue(empty.isBlank)
    assertFalse(empty.isUuid)

    val generated = SubmissionId.generate()
    assertTrue(generated.isUuid)
    assertEquals(generated.value, generated.toString())

    assertEquals(SubmissionId("sub-1"), SubmissionId.parseOrNull(" sub-1 "))
    assertNull(SubmissionId.parseOrNull(null))
    assertNull(SubmissionId.parseOrNull("   "))

    assertEquals(SubmissionId("sub-1"), SubmissionId.requireNonBlank(" sub-1 "))
    assertFailsWith<IllegalArgumentException> { SubmissionId.requireNonBlank("   ") }

    assertTrue(SubmissionId("a") < SubmissionId("b"))
    assertEquals(SubmissionId("sub-1"), SubmissionId("sub-1"))
  }
}
