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
package org.openforis.collectone.web.ui.surveyeditor

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.openforis.collectone.app.data.seed.SurveyEditorSamples
import org.openforis.collectone.app.domain.exporter.publishedFormXml
import org.openforis.collectone.app.domain.model.FormAvailability
import org.openforis.collectone.app.domain.model.MapThumbnailTheme
import org.openforis.collectone.app.domain.model.SurveyPreviewItem
import org.openforis.collectone.app.domain.model.editor.DatasetKind
import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.app.domain.model.editor.SaveToMode
import org.openforis.collectone.app.domain.model.editor.SharingPolicy
import org.openforis.collectone.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.app.domain.model.editor.SurveyEditorForm
import org.openforis.collectone.app.domain.model.hasGeometry
import org.openforis.collectone.map.GeometryType
import org.openforis.collectone.web.domain.model.editor.SurveyEditorSection
import org.openforis.collectone.web.ui.surveyeditor.addform.FormImportPreview

class SurveyEditorPublishingAndLinkingTest {

  @Test
  fun newState_hasNoUnpublishedChanges() {
    val state = surveyEditorViewModel()
    assertFalse(state.ui.hasUnpublishedChanges)
  }

  @Test
  fun edit_marksDraftChanged_andPublishClearsIt() {
    val state = surveyEditorViewModel()
    state.updateDetails { it.copy(title = "Renamed survey") }
    assertTrue(state.ui.hasUnpublishedChanges)

    state.publish()
    assertFalse(state.ui.hasUnpublishedChanges)
    assertEquals("Renamed survey", state.ui.details.title)
  }

  @Test
  fun canPublish_requiresChanges() {
    val state = surveyEditorViewModel()
    assertEquals(0, state.ui.issueCount)
    assertFalse(state.ui.canPublish)

    state.updateDetails { it.copy(title = "Renamed survey") }
    assertTrue(state.ui.canPublish)
  }

  @Test
  fun formIssue_blocksPublish_untilFixed() {
    val state = surveyEditorViewModel()
    val editor = state.formEditor(state.ui.forms.first().key)
    val question = editor.ui.form.questions.first()

    editor.questions.updateQuestion(question.key) { it.copy(label = "") }
    assertTrue(state.ui.hasUnpublishedChanges)
    assertEquals(1, state.ui.issueCount)
    assertFalse(state.ui.canPublish)

    editor.questions.updateQuestion(question.key) { it.copy(label = "Fixed label") }
    assertEquals(0, state.ui.issueCount)
    assertTrue(state.ui.canPublish)
  }

  @Test
  fun datasetIssue_blocksPublish() {
    val state = surveyEditorViewModel()
    val dataset = state.ui.datasets.first()

    state.updateDataset(dataset.key) { it.copy(displayName = "") }
    assertTrue(state.ui.hasUnpublishedChanges)
    assertTrue(state.ui.issueCount > 0)
    assertFalse(state.ui.canPublish)
  }

  @Test
  fun revertingAnEdit_leavesNoUnpublishedChanges() {
    val state = surveyEditorViewModel()
    state.addForm()
    assertTrue(state.ui.hasUnpublishedChanges)

    val added = state.ui.selectedForm!!
    state.deleteForm(added.key)
    state.deleteDataset(state.ui.datasets.first { it.displayName == added.form.title }.key)
    assertFalse(state.ui.hasUnpublishedChanges)
  }

  @Test
  fun discardChanges_restoresPublishedSurvey() {
    val published = SurveyEditorSamples.draft()
    val state = surveyEditorViewModel(published)
    state.updateDetails { it.copy(title = "Renamed survey") }
    state.addForm()
    val addedFormSection = state.ui.session.section

    state.discardChanges()

    assertFalse(state.ui.hasUnpublishedChanges)
    assertEquals(published.details, state.ui.details)
    assertEquals(published.forms.map { it.key }, state.ui.forms.map { it.key })
    assertEquals(published.datasets, state.ui.datasets)
    assertNotEquals(addedFormSection, state.ui.session.section)
    assertEquals(SurveyEditorSection.Details, state.ui.session.section)
  }

  @Test
  fun discardChanges_afterPublish_keepsPublishedEdits() {
    val state = surveyEditorViewModel()
    state.updateDetails { it.copy(title = "Published title") }
    state.publish()
    state.updateDetails { it.copy(title = "Unpublished title") }

    state.discardChanges()

    assertEquals("Published title", state.ui.details.title)
    assertFalse(state.ui.hasUnpublishedChanges)
  }

  @Test
  fun linkedDatasetKind_followsFormGeometry() {
    val state = surveyEditorViewModel()
    state.addForm()
    val entry = state.ui.selectedForm!!
    state.formEditor(entry.key).questions.addQuestion(EditorQuestionType.LOCATION)
    state.syncDatasetsLinkedToForm(entry.key)
    assertEquals(
      DatasetKind.MAP_LAYER,
      state.ui.datasets.first { it.linkedFormKey == entry.key }.kind,
    )
  }

  @Test
  fun createDatasetForForm_defaultsKindFromGeometry() {
    val state = surveyEditorViewModel()
    val withLocation = state.ui.forms.first { state.formEditor(it.key).ui.form.hasGeometry }
    state.createDatasetForForm(withLocation.key)
    assertEquals(DatasetKind.MAP_LAYER, state.ui.selectedDataset?.kind)
  }

  @Test
  fun linkedLayerGeometryType_followsPrimaryGeometryQuestionType() {
    val state = surveyEditorViewModel()
    state.addForm()
    val entry = state.ui.selectedForm!!
    state.formEditor(entry.key).questions.addQuestion(EditorQuestionType.POLYGON)
    state.syncDatasetsLinkedToForm(entry.key)
    val linked = state.ui.datasets.first { it.linkedFormKey == entry.key }
    assertEquals(DatasetKind.MAP_LAYER, linked.kind)
    assertEquals(GeometryType.POLYGON, linked.geometryType)

    // A new layer created for the form takes the same kind; a line form makes a line layer.
    state.createDatasetForForm(entry.key)
    assertEquals(GeometryType.POLYGON, state.ui.selectedDataset?.geometryType)
    val polygonKey = state.formEditor(entry.key).ui.form.primaryGeometryQuestion!!.key
    state.formEditor(entry.key).questions.changeType(polygonKey, EditorQuestionType.LINE)
    state.syncDatasetsLinkedToForm(entry.key)
    assertTrue(
      state.ui.datasets
        .filter { it.linkedFormKey == entry.key }
        .all { it.geometryType == GeometryType.LINE_STRING }
    )
  }

  @Test
  fun createFormForDataset_geometryQuestionMatchesLayerKind() {
    val state = surveyEditorViewModel()
    val polygons = state.ui.mapLayers.first { it.geometryType == GeometryType.POLYGON }
    state.createFormForDataset(polygons.key)
    val form = state.formEditor(state.ui.selectedForm!!.key).ui.form
    assertEquals(EditorQuestionType.POLYGON, form.primaryGeometryQuestion?.type)
  }

  @Test
  fun createFormForDataset_withOpenFalse_linksDatasetWithoutLeavingCurrentForm() {
    val state = surveyEditorViewModel()
    val currentFormKey = state.ui.forms.first().key
    state.select(SurveyEditorSection.Form(currentFormKey))
    val unlinkedTable = state.ui.dataTables.first { it.linkedFormKey == null }

    state.createFormForDataset(unlinkedTable.key, open = false)

    assertEquals(SurveyEditorSection.Form(currentFormKey), state.ui.session.section)
    val updatedTable = state.ui.datasets.first { it.key == unlinkedTable.key }
    assertNotNull(updatedTable.linkedFormKey)
    val catalogEntry = state.ui.datasetCatalog(currentFormKey).first { it.key == unlinkedTable.key }
    assertTrue(catalogEntry.hasCreationForm)
    assertNotNull(catalogEntry.linkedFormTitle)
  }

  @Test
  fun canPublish_allowsGpsOnlyGeometryOnWeb() {
    val state = surveyEditorViewModel()
    val entry = state.ui.forms.first { state.formEditor(it.key).ui.form.hasGeometry }
    state.publish()
    state
      .formEditor(entry.key)
      .editor
      .updateAvailability(state.formEditor(entry.key).ui.form.availability.withWeb(true))
    assertTrue(state.formEditor(entry.key).ui.issues.isEmpty())
    assertTrue(state.ui.hasUnpublishedChanges)
    assertTrue(state.ui.canPublish)
  }

  @Test
  fun setFormSaveToMode_update_deletesEmptyLinkedDataset() {
    val state = surveyEditorViewModel()
    state.addForm()
    val entry = state.ui.selectedForm!!
    val linked = state.ui.datasets.first { it.linkedFormKey == entry.key }

    state.setFormSaveToMode(entry.key, SaveToMode.UPDATE)

    assertTrue(state.ui.datasets.none { it.key == linked.key })
    val saveTo = state.formEditor(entry.key).ui.form.saveTo
    assertEquals(SaveToMode.UPDATE, saveTo.mode)
    assertEquals("coffee_parcels", saveTo.targetDatasetId)
    assertEquals(SurveyEditorSection.Form(entry.key), state.ui.session.section)
  }

  @Test
  fun setFormSaveToMode_update_unlinksDatasetWithFeatures() {
    val state = surveyEditorViewModel()
    state.addForm()
    val entry = state.ui.selectedForm!!
    val linked = state.ui.datasets.first { it.linkedFormKey == entry.key }
    state.addRow(linked.key)

    state.setFormSaveToMode(entry.key, SaveToMode.UPDATE)

    val kept = state.ui.datasets.first { it.key == linked.key }
    assertNull(kept.linkedFormKey)
    assertNotEquals(kept.id, state.formEditor(entry.key).ui.form.saveTo.targetDatasetId)
  }

  @Test
  fun setFormSaveToMode_create_relinksNewDatasetWithoutLeavingForm() {
    val state = surveyEditorViewModel()
    state.addForm()
    val entry = state.ui.selectedForm!!
    state.setFormSaveToMode(entry.key, SaveToMode.UPDATE)
    assertTrue(state.ui.datasets.none { it.linkedFormKey == entry.key })

    state.setFormSaveToMode(entry.key, SaveToMode.CREATE)

    assertEquals(SaveToMode.CREATE, state.formEditor(entry.key).ui.form.saveTo.mode)
    assertEquals(1, state.ui.datasets.count { it.linkedFormKey == entry.key })
    assertEquals(SurveyEditorSection.Form(entry.key), state.ui.session.section)
  }

  @Test
  fun setFormSaveToMode_create_and_deleteDataset_clearOpenInGoogleEarthWithUndo() {
    val state = surveyEditorViewModel()
    state.addForm()
    val entry = state.ui.selectedForm!!
    val formEditor = state.formEditor(entry.key)
    formEditor.editor.updateAvailability(FormAvailability.BOTH)
    state.setFormSaveToMode(entry.key, SaveToMode.UPDATE)
    formEditor.editor.updateOpenInGoogleEarth(true)
    assertTrue(formEditor.ui.form.openInGoogleEarth)

    // Switching back to CREATE clears openInGoogleEarth; Form editor undo restores both.
    state.setFormSaveToMode(entry.key, SaveToMode.CREATE)
    assertFalse(formEditor.ui.form.openInGoogleEarth)
    formEditor.editor.undo()
    assertEquals(SaveToMode.UPDATE, formEditor.ui.form.saveTo.mode)
    assertTrue(formEditor.ui.form.openInGoogleEarth)

    // Deleting the targeted Map layer also clears openInGoogleEarth.
    val targetId = formEditor.ui.form.saveTo.targetDatasetId
    val targetLayer = state.ui.datasets.first { it.id == targetId }
    state.deleteDataset(targetLayer.key)
    assertFalse(formEditor.ui.form.openInGoogleEarth)
  }

  @Test
  fun renamingTargetDatasetAndProperty_keepsUpdateFormPointedAtIt() {
    val state = surveyEditorViewModel()
    state.addForm()
    val entry = state.ui.selectedForm!!
    state.formEditor(entry.key).questions.addQuestion(EditorQuestionType.TEXT)
    val question = state.formEditor(entry.key).ui.form.questions.last()
    state.setFormSaveToMode(entry.key, SaveToMode.UPDATE)
    state.formEditor(entry.key).saveTo.setMapping(question.key, "status")
    val parcels = state.ui.datasets.first { it.id == "coffee_parcels" }
    assertEquals(listOf(entry.key), state.ui.formsUpdating(parcels).map { it.key })

    state.updateDataset(parcels.key) { it.copy(id = "parcels") }
    assertEquals("parcels", state.formEditor(entry.key).ui.form.saveTo.targetDatasetId)

    val statusIndex = parcels.properties.indexOfFirst { it.name == "status" }
    state.updateProperty(
      parcels.key,
      statusIndex,
      parcels.properties[statusIndex].copy(name = "state"),
    )
    assertEquals("state", state.formEditor(entry.key).ui.form.saveTo.propertyFor(question.key))
  }

  @Test
  fun publishedFormXml_includesSaveToLogic() {
    val state = surveyEditorViewModel()
    state.addForm()
    val entry = state.ui.selectedForm!!
    val createXml =
      state.ui.survey.draft.publishedFormXml(
        SurveyEditorForm(entry.key, state.formEditor(entry.key).ui.form)
      )
    assertTrue(createXml.contains("create=\"1\""))

    state.setFormSaveToMode(entry.key, SaveToMode.UPDATE)
    val updateXml =
      state.ui.survey.draft.publishedFormXml(
        SurveyEditorForm(entry.key, state.formEditor(entry.key).ui.form)
      )
    assertTrue(updateXml.contains("update=\"1\""))
    assertTrue(updateXml.contains("<instance id=\"coffee_parcels\""))
    assertTrue(updateXml.contains("<item>"))
  }

  // Organizations -----------------------------------------------------------------------------

  @Test
  fun organizationPolicy_withoutOrganization_isAnIssueThatBlocksPublishing() {
    val state = surveyEditorViewModel()
    state.setOrganization(null)
    state.updateSharing { it.copy(policy = SharingPolicy.ORGANIZATION) }

    assertEquals(1, state.ui.sharingIssues.size)
    assertEquals(1, state.ui.issueCount)
    assertTrue(state.ui.hasUnpublishedChanges)
    assertFalse(state.ui.canPublish)

    state.setOrganization("org-1")
    assertEquals(emptyList(), state.ui.sharingIssues)
    assertTrue(state.ui.canPublish)
  }

  @Test
  fun clearingOrganization_downgradesOrganizationPolicy_andExplainsWhy() {
    val state = surveyEditorViewModel()
    state.updateSharing { it.copy(policy = SharingPolicy.ORGANIZATION) }
    assertNull(state.ui.session.organizationNotice)

    state.setOrganization("")

    assertNull(state.ui.details.organizationId)
    assertEquals(SharingPolicy.RESTRICTED, state.ui.sharing.policy)
    assertNotNull(state.ui.session.organizationNotice)
    state.dismissOrganizationNotice()
    assertNull(state.ui.session.organizationNotice)
  }

  @Test
  fun clearingOrganization_keepsOtherPolicies() {
    val state = surveyEditorViewModel()
    state.updateSharing { it.copy(policy = SharingPolicy.PUBLIC) }
    state.setOrganization(null)
    assertEquals(SharingPolicy.PUBLIC, state.ui.sharing.policy)
    assertNull(state.ui.session.organizationNotice)
  }

  @Test
  fun discardChanges_restoresOrganizationAndClearsNotice() {
    val state = surveyEditorViewModel()
    val original = state.ui.details.organizationId
    state.updateSharing { it.copy(policy = SharingPolicy.ORGANIZATION) }
    state.setOrganization(null)
    state.discardChanges()
    assertEquals(original, state.ui.details.organizationId)
    assertEquals(SharingPolicy.RESTRICTED, state.ui.sharing.policy)
    assertNull(state.ui.session.organizationNotice)
    assertFalse(state.ui.hasUnpublishedChanges)
  }

  @Test
  fun forSurvey_copiesOwnerFromSurveyListOnlyWhenDraftHasNone() {
    val survey =
      SurveyPreviewItem(
        id = "s1",
        title = "Survey",
        description = "",
        location = "",
        isDownloaded = false,
        thumbnailTheme = MapThumbnailTheme.entries.first(),
        entityCount = 0,
        ownerEmail = "list.owner@example.org",
        organizationId = "org-1",
      )
    val blank = SurveyEditorDraft.forSurvey("s1", stored = null, survey = survey)
    assertEquals("list.owner@example.org", blank.sharing.ownerEmail)
    assertEquals("org-1", blank.details.organizationId)

    val stored = SurveyEditorSamples.draft()
    val kept = SurveyEditorDraft.forSurvey("s1", stored = stored, survey = survey)
    assertEquals(stored.sharing.ownerEmail, kept.sharing.ownerEmail)
  }

  @Test
  fun organizationSharedSample_isValidAndOpenToTheOrganization() {
    val draft = SurveyEditorSamples.organizationSharedDraft()
    val state = surveyEditorViewModel(draft)
    assertEquals(SharingPolicy.ORGANIZATION, state.ui.sharing.policy)
    assertNotNull(state.ui.details.organizationId)
    assertEquals(0, state.ui.issueCount)
  }

  // Form import -------------------------------------------------------------------------------

  @Test
  fun importForm_createMode_createsLinkedMapLayerAndSelectsForm() {
    val state = surveyEditorViewModel()
    val initialForms = state.ui.forms.size
    val initialLayers = state.ui.mapLayers.size
    val xml =
      """
      <?xml version="1.0"?>
      <h:html xmlns="http://www.w3.org/2002/xforms"
              xmlns:h="http://www.w3.org/1999/xhtml"
              xmlns:jr="http://openrosa.org/javarosa">
        <h:head>
          <h:title>Water source check</h:title>
          <model>
            <instance>
              <data id="water_source_check">
                <source_name/>
                <source_location/>
                <flow_lpm/>
              </data>
            </instance>
            <bind nodeset="/data/source_name" type="string" required="true()"/>
            <bind nodeset="/data/source_location" type="geopoint"/>
            <bind nodeset="/data/flow_lpm" type="decimal"/>
          </model>
        </h:head>
        <h:body>
          <input ref="/data/source_name"><label>Source name</label></input>
          <input ref="/data/source_location"><label>Source location</label></input>
          <input ref="/data/flow_lpm"><label>Flow rate (L/min)</label></input>
        </h:body>
      </h:html>
      """
        .trimIndent()

    val preview = FormImportPreview.of("water_source_check.xml", xml)
    val imported = assertNotNull(preview.imported)
    val formKey = state.importForm(imported)

    assertEquals(initialForms + 1, state.ui.forms.size)
    assertEquals(initialLayers + 1, state.ui.mapLayers.size)
    assertEquals(SurveyEditorSection.Form(formKey), state.ui.session.section)
    val form = state.formEditor(formKey).ui.form
    assertEquals("Water source check", form.title)
    assertEquals("water_source_check", form.formId)
    assertEquals(3, form.questions.size)
    val linkedLayer = assertNotNull(state.ui.mapLayers.firstOrNull { it.linkedFormKey == formKey })
    assertEquals("Water source check", linkedLayer.displayName)
    assertTrue(linkedLayer.properties.any { it.name == "source_name" })
    assertTrue(linkedLayer.properties.any { it.name == "flow_lpm" })
    assertEquals(0, state.ui.issueCount)
    assertTrue(state.ui.canPublish)
  }

  @Test
  fun importForm_updateMode_linksToTargetDatasetAndDeduplicatesTitleAndId() {
    val state = surveyEditorViewModel()
    val existingKey = state.ui.forms.first().key
    state.setFormSaveToMode(existingKey, SaveToMode.UPDATE)
    val existingUpdateEntry = state.ui.forms.first { it.key == existingKey }
    val xml = state.ui.survey.draft.publishedFormXml(existingUpdateEntry)

    val preview = FormImportPreview.of("parcel_check.xml", xml)
    val imported = assertNotNull(preview.imported)
    val formKey = state.importForm(imported)

    val form = state.formEditor(formKey).ui.form
    assertNotEquals(existingUpdateEntry.form.title, form.title)
    assertNotEquals(existingUpdateEntry.form.formId, form.formId)
    assertEquals(SaveToMode.UPDATE, form.saveTo.mode)
    assertEquals("coffee_parcels", form.saveTo.targetDatasetId)
    assertEquals(SurveyEditorSection.Form(formKey), state.ui.session.section)
    assertEquals(0, state.ui.issueCount)
    assertTrue(state.ui.canPublish)
  }

  @Test
  fun formImportPreview_rejectsInvalidOrEmptyXml() {
    assertNull(FormImportPreview.of("bad.xml", "not xml at all").imported)
    assertNull(FormImportPreview.of("kml.xml", "<kml><Document/></kml>").imported)
    val emptyXForm =
      """
      <h:html xmlns="http://www.w3.org/2002/xforms" xmlns:h="http://www.w3.org/1999/xhtml">
        <h:head><h:title>Empty</h:title><model><instance><data id="empty"/></model></h:head>
        <h:body/>
      </h:html>
      """
        .trimIndent()
    assertNull(FormImportPreview.of("empty.xml", emptyXForm).imported)
  }

  @Test
  fun formEditor_updateCollectDataButtonLabelUpdatesDraft() {
    val state = surveyEditorViewModel()
    val formKey = state.ui.forms.first().key
    val formEditor = state.formEditor(formKey)

    formEditor.editor.updateCollectDataButtonLabel("Start shade tree audit")
    assertTrue(state.ui.hasUnpublishedChanges)
    assertEquals(
      "Start shade tree audit",
      state.ui.forms.first { it.key == formKey }.form.effectiveCollectDataButtonLabel,
    )
  }
}
