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
package org.openforis.collectone.web.ui.formeditor

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.app.data.seed.FormEditorSamples
import org.openforis.collectone.app.domain.exporter.xforms.EditorXFormsGenerator
import org.openforis.collectone.app.domain.model.editor.EditorForm
import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.app.domain.model.editor.GeometryCapture
import org.openforis.collectone.app.domain.model.editor.MediaSource
import org.openforis.collectone.app.domain.model.editor.RelevanceOperator
import org.openforis.collectone.app.domain.model.hasGeometry
import org.openforis.collectone.app.domain.validation.FormEditorValidator
import org.openforis.collectone.proto.forms.ControlType
import org.openforis.collectone.proto.forms.DataType
import org.openforis.collectone.ui.FormWizardStep
import org.openforis.collectone.web.ui.surveyeditor.formEditorViewModel
import org.openforis.collectone.web.ui.surveyeditor.ui

class FormEditorGeometryAndMediaTest {

  @Test
  fun geometry_lineAndPolygonBindToGeotraceAndGeoshape() {
    val form =
      EditorForm(
        "f",
        "F",
        listOf(
          geometryQuestion("pt", EditorQuestionType.LOCATION),
          geometryQuestion("ln", EditorQuestionType.LINE),
          geometryQuestion("pg", EditorQuestionType.POLYGON),
        ),
      )
    val formDef = EditorXFormsGenerator.compile(form).proto
    assertEquals(DataType.DATA_TYPE_GEOPOINT, formDef.binding("pt").type)
    assertEquals(DataType.DATA_TYPE_GEOTRACE, formDef.binding("ln").type)
    assertEquals(DataType.DATA_TYPE_GEOSHAPE, formDef.binding("pg").type)
    // GPS only is the default and adds no appearance, so existing output is unchanged.
    assertTrue(formDef.controls().all { it.appearance.isEmpty() })
    assertTrue(
      EditorQuestionType.entries.filter { it.isGeometry }.all { it.bindType.startsWith("geo") }
    )
    assertTrue(form.hasGeometry)
    assertEquals("pt", form.primaryGeometryQuestion?.key)
  }

  @Test
  fun geometry_isGeometryDrivesHasGeometryAndRelevanceOperators() {
    val lineOnly =
      EditorForm("f", "F", listOf(q("a"), geometryQuestion("ln", EditorQuestionType.LINE)))
    assertTrue(lineOnly.hasGeometry)
    assertEquals("ln", lineOnly.primaryGeometryQuestion?.key)
    assertFalse(EditorForm("f", "F", listOf(q("a"))).hasGeometry)
    EditorQuestionType.entries
      .filter { it.isGeometry }
      .forEach {
        assertEquals(listOf(RelevanceOperator.IS_ANSWERED), RelevanceOperator.availableFor(it))
      }
  }

  @Test
  fun geometry_gpsOrMapCaptureEmitsPlacementMapAppearance() {
    val form =
      EditorForm(
        "f",
        "F",
        listOf(
          geometryQuestion("pt", EditorQuestionType.LOCATION, GeometryCapture.GPS_OR_MAP),
          geometryQuestion("pg", EditorQuestionType.POLYGON, GeometryCapture.GPS_OR_MAP),
        ),
      )
    val formDef = EditorXFormsGenerator.compile(form).proto
    assertEquals("placement-map", formDef.control("pt").appearance)
    assertEquals("placement-map", formDef.control("pg").appearance)
    // Capture is ignored for non-geometry types.
    val text = q("a").copy(capture = GeometryCapture.GPS_OR_MAP)
    val textForm = EditorXFormsGenerator.compile(EditorForm("f", "F", listOf(text))).proto
    assertEquals("", textForm.control("a").appearance)
    assertNull(EditorXFormsGenerator.bodyAppearance(text))
  }

  @Test
  fun geometry_withoutGpsLockIsValidWhenAvailableOnWeb() {
    val mobileOnly =
      EditorForm(
        "f",
        "F",
        listOf(
          q("a"),
          geometryQuestion("pt", EditorQuestionType.LOCATION),
          geometryQuestion("ln", EditorQuestionType.LINE),
          geometryQuestion("pg", EditorQuestionType.POLYGON),
        ),
      )
    assertTrue(FormEditorValidator.validate(mobileOnly).isEmpty())
  }

  @Test
  fun state_captureToggleRoundTrips() {
    val state = formEditorViewModel(FormEditorSamples.shadeTreeVisit())
    val geometryKey = assertNotNull(state.ui.form.primaryGeometryQuestion).key
    assertTrue(state.ui.issues.isEmpty())

    state.questions.updateCapture(geometryKey, GeometryCapture.GPS_OR_MAP)
    assertTrue(state.ui.issues.isEmpty())
    assertEquals(GeometryCapture.GPS_OR_MAP, state.ui.form.find(geometryKey)?.capture)
    val geometryName = assertNotNull(state.ui.form.find(geometryKey)).name
    assertEquals("placement-map", state.ui.compiledForm().control(geometryName).appearance)

    state.questions.updateCapture(geometryKey, GeometryCapture.GPS_ONLY)
    assertTrue(state.ui.issues.isEmpty())
  }

  @Test
  fun state_changeTypeBetweenGeometryTypesKeepsGeometryMapping() {
    val state = formEditorViewModel(FormEditorSamples.shadeTreeVisit())
    val key = assertNotNull(state.ui.form.primaryGeometryQuestion).key
    state.questions.changeType(key, EditorQuestionType.POLYGON)
    assertEquals(EditorQuestionType.POLYGON, state.ui.form.find(key)?.type)
    assertEquals(key, state.ui.form.primaryGeometryQuestion?.key)
    val name = assertNotNull(state.ui.form.find(key)).name
    assertEquals(DataType.DATA_TYPE_GEOSHAPE, state.ui.compiledForm().binding(name).type)
  }

  @Test
  fun media_photoBindsToBinaryUpload() {
    val form = EditorForm("f", "F", listOf(mediaQuestion("ph", EditorQuestionType.PHOTO)))
    val formDef = EditorXFormsGenerator.compile(form).proto
    assertEquals(DataType.DATA_TYPE_BINARY, formDef.binding("ph").type)
    val upload = formDef.control("ph")
    assertEquals(ControlType.CONTROL_TYPE_UPLOAD, upload.type)
    assertEquals("image/*", upload.media_type)
    // Capture or upload is the ODK default and adds no appearance, so existing output is unchanged.
    assertEquals("", upload.appearance)
    assertEquals(
      setOf(EditorQuestionType.PHOTO),
      EditorQuestionType.entries.filter { it.isMedia }.toSet(),
    )
    assertTrue(EditorQuestionType.entries.filter { it.isMedia }.all { it.bindType == "binary" })
  }

  @Test
  fun media_captureOnlyEmitsNewAppearance() {
    val form =
      EditorForm(
        "f",
        "F",
        listOf(
          mediaQuestion("ph", EditorQuestionType.PHOTO, MediaSource.CAPTURE_ONLY),
          mediaQuestion("up", EditorQuestionType.PHOTO),
        ),
      )
    val formDef = EditorXFormsGenerator.compile(form).proto
    assertEquals("new", formDef.control("ph").appearance)
    assertEquals("image/*", formDef.control("ph").media_type)
    assertEquals("", formDef.control("up").appearance)
    assertEquals("image/*", formDef.control("up").media_type)
    // Media source is ignored for non-media types.
    val text = q("a").copy(mediaSource = MediaSource.CAPTURE_ONLY)
    assertNull(EditorXFormsGenerator.bodyAppearance(text))
    val textForm = EditorXFormsGenerator.compile(EditorForm("f", "F", listOf(text))).proto
    assertEquals("", textForm.control("a").appearance)
  }

  @Test
  fun media_captureOnlyPhotoRendersInPreview() {
    val state =
      formEditorViewModel(
        EditorForm(
          "f",
          "F",
          listOf(q("a"), mediaQuestion("ph", EditorQuestionType.PHOTO, MediaSource.CAPTURE_ONLY)),
        )
      )
    assertTrue(state.ui.issues.isEmpty())
    state.preview.startPreview()
    val controller = assertNotNull(state.preview.previewController.value)
    val path = assertNotNull(state.ui.pathOf("ph"))
    assertTrue(
      controller.steps.filterIsInstance<FormWizardStep.QuestionStep>().any { it.stepKey == path }
    )
  }

  @Test
  fun state_changeTypeAwayFromMediaResetsMediaSource() {
    val state =
      formEditorViewModel(
        EditorForm("f", "F", listOf(mediaQuestion("m", EditorQuestionType.PHOTO)))
      )
    state.questions.updateMediaSource("m", MediaSource.CAPTURE_ONLY)
    assertEquals("new", state.ui.compiledForm().control("m").appearance)

    state.questions.changeType("m", EditorQuestionType.TEXT)
    assertEquals(MediaSource.CAPTURE_OR_UPLOAD, state.ui.form.find("m")?.mediaSource)
    assertEquals("", state.ui.compiledForm().control("m").appearance)
  }
}
