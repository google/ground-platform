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
import org.openforis.collectone.app.domain.model.FormAvailability
import org.openforis.collectone.app.domain.model.editor.EditorForm
import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.app.domain.model.editor.GeometryCapture
import org.openforis.collectone.app.domain.model.editor.MediaSource
import org.openforis.collectone.app.domain.model.editor.RelevanceOperator
import org.openforis.collectone.app.domain.model.hasGeometry
import org.openforis.collectone.app.domain.validation.FormEditorValidator
import org.openforis.collectone.core.forms.serialization.XFormsXmlSerializer
import org.openforis.collectone.core.forms.ui.compact.CompactFormItem
import org.openforis.collectone.core.forms.ui.compact.buildCompactFormItems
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
    val xml = EditorXFormsGenerator.toXml(form)
    assertTrue("""nodeset="/data/pt" type="geopoint"""" in xml)
    assertTrue("""nodeset="/data/ln" type="geotrace"""" in xml)
    assertTrue("""nodeset="/data/pg" type="geoshape"""" in xml)
    // GPS only is the default and adds no appearance, so existing output is unchanged.
    assertFalse("placement-map" in xml)
    assertTrue(
      EditorQuestionType.entries.filter { it.isGeometry }.all { it.bindType.startsWith("geo") }
    )
    assertTrue(form.hasGeometry)
    assertEquals("pt", form.primaryGeometryQuestion?.key)
    // The generated XForms load in the form engine.
    XFormsXmlSerializer.deserializeFormDef(xml)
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
    val xml = EditorXFormsGenerator.toXml(form)
    assertTrue("""<input ref="/data/pt" appearance="placement-map">""" in xml)
    assertTrue("""<input ref="/data/pg" appearance="placement-map">""" in xml)
    XFormsXmlSerializer.deserializeFormDef(xml)
    // Capture is ignored for non-geometry types.
    val text = q("a").copy(capture = GeometryCapture.GPS_OR_MAP)
    assertFalse("placement-map" in EditorXFormsGenerator.toXml(EditorForm("f", "F", listOf(text))))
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

    val onWeb = mobileOnly.copy(availability = FormAvailability.BOTH)
    assertTrue(FormEditorValidator.validate(onWeb).isEmpty())

    val webOnly = mobileOnly.copy(availability = FormAvailability.WEB)
    assertTrue(FormEditorValidator.validate(webOnly).isEmpty())
  }

  @Test
  fun state_captureToggleRoundTripsWithoutWebError() {
    val state = formEditorViewModel(FormEditorSamples.shadeTreeVisit())
    val geometryKey = assertNotNull(state.ui.form.primaryGeometryQuestion).key
    assertTrue(state.ui.issues.isEmpty())

    state.editor.updateAvailability(state.ui.form.availability.withWeb(true))
    assertTrue(state.ui.issues.isEmpty())

    state.questions.updateCapture(geometryKey, GeometryCapture.GPS_OR_MAP)
    assertTrue(state.ui.issues.isEmpty())
    assertEquals(GeometryCapture.GPS_OR_MAP, state.ui.form.find(geometryKey)?.capture)
    assertTrue("placement-map" in state.ui.xformsXml)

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
    assertTrue("geoshape" in state.ui.xformsXml)
  }

  @Test
  fun media_photoVideoAndAudioBindToBinaryUploads() {
    val form =
      EditorForm(
        "f",
        "F",
        listOf(
          mediaQuestion("ph", EditorQuestionType.PHOTO),
          mediaQuestion("vd", EditorQuestionType.VIDEO),
          mediaQuestion("au", EditorQuestionType.AUDIO),
        ),
      )
    val xml = EditorXFormsGenerator.toXml(form)
    assertTrue("""nodeset="/data/ph" type="binary"""" in xml)
    assertTrue("""nodeset="/data/vd" type="binary"""" in xml)
    assertTrue("""nodeset="/data/au" type="binary"""" in xml)
    assertTrue("""<upload ref="/data/ph" mediatype="image/*">""" in xml)
    assertTrue("""<upload ref="/data/vd" mediatype="video/*">""" in xml)
    assertTrue("""<upload ref="/data/au" mediatype="audio/*">""" in xml)
    // Capture or upload is the ODK default and adds no appearance, so existing output is unchanged.
    assertFalse("appearance" in xml)
    assertEquals(
      setOf(EditorQuestionType.PHOTO, EditorQuestionType.VIDEO, EditorQuestionType.AUDIO),
      EditorQuestionType.entries.filter { it.isMedia }.toSet(),
    )
    assertTrue(EditorQuestionType.entries.filter { it.isMedia }.all { it.bindType == "binary" })
    XFormsXmlSerializer.deserializeFormDef(xml)
  }

  @Test
  fun media_captureOnlyEmitsNewAppearance() {
    val form =
      EditorForm(
        "f",
        "F",
        listOf(
          mediaQuestion("ph", EditorQuestionType.PHOTO, MediaSource.CAPTURE_ONLY),
          mediaQuestion("vd", EditorQuestionType.VIDEO, MediaSource.CAPTURE_ONLY),
          mediaQuestion("au", EditorQuestionType.AUDIO),
        ),
      )
    val xml = EditorXFormsGenerator.toXml(form)
    assertTrue("""<upload ref="/data/ph" appearance="new" mediatype="image/*">""" in xml)
    assertTrue("""<upload ref="/data/vd" appearance="new" mediatype="video/*">""" in xml)
    assertTrue("""<upload ref="/data/au" mediatype="audio/*">""" in xml)
    XFormsXmlSerializer.deserializeFormDef(xml)
    // Media source is ignored for non-media types.
    val text = q("a").copy(mediaSource = MediaSource.CAPTURE_ONLY)
    assertNull(EditorXFormsGenerator.bodyAppearance(text))
    assertFalse("appearance" in EditorXFormsGenerator.toXml(EditorForm("f", "F", listOf(text))))
  }

  @Test
  fun media_captureOnlyVideoRendersInPreview() {
    val state =
      formEditorViewModel(
        EditorForm(
          "f",
          "F",
          listOf(q("a"), mediaQuestion("vd", EditorQuestionType.VIDEO, MediaSource.CAPTURE_ONLY)),
        )
      )
    assertTrue(state.ui.issues.isEmpty())
    state.preview.startPreview()
    val controller = assertNotNull(state.preview.previewController.value)
    val path = assertNotNull(state.ui.pathOf("vd"))
    assertTrue(
      buildCompactFormItems(controller.steps).filterIsInstance<CompactFormItem.Question>().any {
        it.step.stepKey == path
      }
    )
  }

  @Test
  fun state_changeTypeKeepsMediaSourceOnlyBetweenMediaTypes() {
    val state =
      formEditorViewModel(
        EditorForm("f", "F", listOf(mediaQuestion("m", EditorQuestionType.PHOTO)))
      )
    state.questions.updateMediaSource("m", MediaSource.CAPTURE_ONLY)
    assertTrue("""appearance="new"""" in state.ui.xformsXml)

    state.questions.changeType("m", EditorQuestionType.VIDEO)
    assertEquals(MediaSource.CAPTURE_ONLY, state.ui.form.find("m")?.mediaSource)
    assertTrue("""mediatype="video/*"""" in state.ui.xformsXml)
    assertTrue("""appearance="new"""" in state.ui.xformsXml)

    state.questions.changeType("m", EditorQuestionType.TEXT)
    assertEquals(MediaSource.CAPTURE_OR_UPLOAD, state.ui.form.find("m")?.mediaSource)
    assertFalse("appearance" in state.ui.xformsXml)
  }
}
