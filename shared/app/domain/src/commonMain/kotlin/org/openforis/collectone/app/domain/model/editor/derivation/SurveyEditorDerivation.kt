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
package org.openforis.collectone.app.domain.model.editor.derivation

import openforis.collectone.v1.survey.FormConceptLinks
import org.openforis.collectone.app.domain.exporter.toEditorDataset
import org.openforis.collectone.app.domain.importer.FormImport
import org.openforis.collectone.app.domain.importer.ImportedForm
import org.openforis.collectone.app.domain.model.CachedProfile
import org.openforis.collectone.app.domain.model.EntityShape
import org.openforis.collectone.app.domain.model.FormPreviewItem
import org.openforis.collectone.app.domain.model.GeospatialEntityItem
import org.openforis.collectone.app.domain.model.MapLayerItem
import org.openforis.collectone.app.domain.model.SurveyMapAnchor
import org.openforis.collectone.app.domain.model.SurveyPreviewItem
import org.openforis.collectone.app.domain.model.editor.Collaborator
import org.openforis.collectone.app.domain.model.editor.DatasetKind
import org.openforis.collectone.app.domain.model.editor.EditorForm
import org.openforis.collectone.app.domain.model.editor.EditorQuestion
import org.openforis.collectone.app.domain.model.editor.EditorQuestionType
import org.openforis.collectone.app.domain.model.editor.EditorSaveTo
import org.openforis.collectone.app.domain.model.editor.EntityDataset
import org.openforis.collectone.app.domain.model.editor.EntityIdSource
import org.openforis.collectone.app.domain.model.editor.EntityProperty
import org.openforis.collectone.app.domain.model.editor.EntityRow
import org.openforis.collectone.app.domain.model.editor.FormConceptLinkSync
import org.openforis.collectone.app.domain.model.editor.FormDatasetLinks
import org.openforis.collectone.app.domain.model.editor.LayerStyle
import org.openforis.collectone.app.domain.model.editor.PropertyType
import org.openforis.collectone.app.domain.model.editor.SamplePlotProperties
import org.openforis.collectone.app.domain.model.editor.SaveToMode
import org.openforis.collectone.app.domain.model.editor.SaveToRules
import org.openforis.collectone.app.domain.model.editor.SurveyArea
import org.openforis.collectone.app.domain.model.editor.SurveyEditorDraft
import org.openforis.collectone.app.domain.model.editor.SurveyEditorForm
import org.openforis.collectone.app.domain.model.editor.TemplateOrigin
import org.openforis.collectone.app.domain.model.editor.dataset
import org.openforis.collectone.app.domain.model.editor.form
import org.openforis.collectone.app.domain.model.editor.structure.uniqueName
import org.openforis.collectone.app.domain.model.editor.toLatLng
import org.openforis.collectone.app.domain.model.formatHexColorCss
import org.openforis.collectone.core.forms.model.FormDefinition
import org.openforis.collectone.map.GeometryType

/**
 * Builds the Survey editor's draft of a survey from the survey's runtime data (its Forms, Map
 * layers, and map features), so the editor always shows what collectors see, even for surveys that
 * were never edited. The inverse, [SurveyEditorProjection], publishes a draft back to the runtime
 * data.
 *
 * Correspondence used in both directions:
 * - A Form's key and ID are the runtime [FormPreviewItem.id]; its questions come from the Form's
 *   XForms via [FormImport].
 * - A Map layer's key is the runtime [MapLayerItem.id] and its dataset ID the layer's
 *   [MapLayerItem.datasetId]. Its properties are the union of the layer's entity property keys,
 *   named by [propertyName], plus [ID_PROPERTY] and [LABEL_PROPERTY] for the entity's ID and label.
 * - A row's key is the runtime [GeospatialEntityItem.id]; its geometry is the feature's drawn shape
 *   ([EntityShape]).
 *
 * Data tables, sharing people, the survey area, sample designs, and question details the XForms
 * can't carry only exist in the stored draft, which is why a saved draft is kept alongside the
 * runtime data and [refresh]ed from it rather than re-derived.
 */
object SurveyEditorDerivation {
  /** Dataset property holding each feature's ID (the ODK Entities `name`). */
  const val ID_PROPERTY = "id"

  /** Dataset property holding each feature's label (the ODK Entities `label`). */
  const val LABEL_PROPERTY = "label"

  /**
   * Entity property keys that describe how a feature is drawn or its workflow marker rather than
   * collected data; they stay on the runtime feature and aren't shown as dataset columns.
   */
  val PRESENTATION_KEYS: Set<String> = setOf("marker-symbol", "marker-color", "stroke", "fill")

  /**
   * Entity property keys that never become dataset columns: the [PRESENTATION_KEYS] and the
   * feature's geometry (written by a Form's `saveto="geometry"`), which the editor shows as the
   * row's geometry rather than as a property.
   */
  val NON_PROPERTY_KEYS: Set<String> = PRESENTATION_KEYS + SaveToRules.GEOMETRY_PROPERTY

  /**
   * Derives the editor draft of [surveyId] from its runtime data. [formDefinition] returns the
   * [FormDefinition] of a Form (or `null` when it has none, in which case a placeholder Form is
   * created so the Form is never dropped).
   */
  fun derive(
    surveyId: String,
    survey: SurveyPreviewItem?,
    forms: List<FormPreviewItem>,
    formDefinition: (FormPreviewItem) -> FormDefinition?,
    mapLayers: List<MapLayerItem>,
    entities: List<GeospatialEntityItem>,
    conceptLinks: List<FormConceptLinks> = emptyList(),
    purposeIds: List<String> = emptyList(),
    programIds: List<String> = emptyList(),
    templateOrigins: List<openforis.collectone.v1.survey.FormTemplateOrigin> = emptyList(),
    collaborators: List<Collaborator> = emptyList(),
    ownerProfile: CachedProfile? = null,
  ): SurveyEditorDraft {
    val anchor = SurveyMapAnchor.forSurvey(surveyId)
    val datasets =
      mapLayers
        .map { layer -> deriveDataset(layer, entities.filter { it.layerId == layer.id }) }
        .toMutableList()
    val editorForms = forms.map { form ->
      val imported =
        formDefinition(form)?.let {
          FormImport.fromFormDefinition(it, form.id, form.title, form.availability)
        } ?: placeholder(form)
      val key = form.id
      // The Form list is the source of truth for the title and custom button label; the XML may
      // carry an older title. The survey-level concept links are authoritative over
      // `collectone:concept`
      // attributes.
      var editor =
        FormConceptLinkSync.applyLinks(
          imported.form.copy(
            title = form.title.ifBlank { imported.form.title },
            ctaLabel = form.ctaLabel.takeIf { it != form.title }.orEmpty(),
            openInGoogleEarth = form.openInGoogleEarth && form.availability.includesWeb,
          ),
          conceptLinks.firstOrNull { it.form_id == form.id },
        )
      editor = editor.copy(templateOrigin = TemplateOrigin.fromProto(templateOrigins, form.id))
      val targetId = form.targetDatasetId.ifBlank { null }
      val target = datasets.indexOfFirst { it.id == targetId }.takeIf { it >= 0 }
      if (targetId != null && form.requiresEntity) {
        editor = editor.copy(saveTo = updateSaveTo(editor, imported, key, datasets, targetId))
        // Properties the Form writes but no map feature carries yet are part of the layer schema.
        if (target != null) {
          datasets[target] = withMappedProperties(datasets[target], editor)
        }
      } else {
        editor = editor.copy(saveTo = editor.saveTo.copy(mode = SaveToMode.CREATE))
        val linkIndex =
          target ?: datasets.indexOfFirst { it.id == imported.createDatasetId }.takeIf { it >= 0 }
        if (linkIndex != null && datasets[linkIndex].linkedFormKey == null) {
          val existing = datasets[linkIndex]
          val existingNames = existing.properties.map { it.name }.toSet()
          val missingFormProps =
            FormDatasetLinks.formProperties(editor, existing.kind)
              .filter { it.name !in existingNames }
              .map { it.copy(required = false) }
          val linked =
            existing.copy(linkedFormKey = key, properties = existing.properties + missingFormProps)
          datasets[linkIndex] = withPublishedLabel(linked, editor, imported.createLabelExpression)
        }
      }
      val catalog = datasets.map { it.toEditorDataset(key) }
      editor =
        editor.copy(
          openInGoogleEarth = form.openInGoogleEarth && editor.canOpenInGoogleEarth(catalog)
        )
      SurveyEditorForm(key, editor)
    }
    val blank = SurveyEditorDraft.blank(surveyId)
    return SurveyEditorDraft.forSurvey(
      surveyId = surveyId,
      stored =
        blank.copy(
          details =
            blank.details.copy(
              surveyArea =
                survey?.surveyArea
                  ?: if (survey?.isDraft == true || survey?.location == "No survey area yet") null
                  else defaultSurveyArea(survey, anchor),
              imagerySourceIds = survey?.imagerySourceIds.orEmpty(),
              purposeIds = purposeIds,
              programIds = programIds,
            ),
          forms = editorForms,
          datasets = datasets.toList(),
          sharing =
            blank.sharing.copy(
              collaborators = collaborators,
              ownerProfile = ownerProfile,
            ),
        ),
      survey = survey,
    )
  }

  /**
   * [dataset], which [form] adds features to, labeled by the question the published Form labels new
   * features with ([labelExpression]). The published Form is the only place that choice is kept for
   * a Map layer, so without this the label picked by the organizer would be lost on reload. A
   * dataset with a label of its own (sample plots), or a Form labeling by something other than one
   * of its questions, is left as it is.
   */
  private fun withPublishedLabel(
    dataset: EntityDataset,
    form: EditorForm,
    labelExpression: String?,
  ): EntityDataset {
    if (labelExpression == null || dataset.labelProperty != LABEL_PROPERTY) return dataset
    val question =
      form.questions.firstOrNull { form.instancePath(it) == labelExpression } ?: return dataset
    if (dataset.properties.none { it.name == question.name }) return dataset
    return dataset.copy(
      labelProperty = question.name,
      properties = dataset.properties.filterNot { it.name == LABEL_PROPERTY },
    )
  }

  /** Default survey area derived from [anchor] for surveys without a survey area of their own. */
  fun defaultSurveyArea(survey: SurveyPreviewItem?, anchor: SurveyMapAnchor): SurveyArea {
    val nw = anchor.toLatLng(0.0, 0.0)
    val ne = anchor.toLatLng(1.0, 0.0)
    val se = anchor.toLatLng(1.0, 1.0)
    val sw = anchor.toLatLng(0.0, 1.0)
    return SurveyArea(
      name = survey?.location?.takeIf { it.isNotBlank() } ?: anchor.label,
      center = anchor.center,
      zoom = anchor.zoom,
      parts = listOf(listOf(nw, ne, se, sw)),
    )
  }

  /**
   * Brings the Map layer rows of a stored [draft] up to date with the runtime map features: rows
   * are added for features created since the draft was saved (for example by submissions), removed
   * for features that no longer exist, and their property values refreshed. Row keys and the
   * geometry drawn in the editor are kept.
   */
  fun refresh(
    draft: SurveyEditorDraft,
    surveyId: String,
    mapLayers: List<MapLayerItem>,
    entities: List<GeospatialEntityItem>,
  ): SurveyEditorDraft {
    val datasets =
      draft.datasets.map { dataset ->
        if (dataset.kind != DatasetKind.MAP_LAYER) return@map dataset
        val layer =
          RuntimeEntityRows.runtimeLayerFor(dataset, mapLayers)
            ?: return@map SamplePlotDatasets.normalizeSamplePlotDataset(dataset)
        val layerEntities = entities.filter { it.layerId == layer.id }
        refreshDataset(dataset, surveyId, layerEntities)
      }
    return draft.copy(datasets = datasets)
  }

  /**
   * Refreshes a single Map layer [dataset] against its runtime [layerEntities], normalizing sample
   * plot schemas and avoiding duplicate key/label columns.
   */
  fun refreshDataset(
    dataset: EntityDataset,
    surveyId: String,
    layerEntities: List<GeospatialEntityItem>,
  ): EntityDataset {
    val normalized = SamplePlotDatasets.normalizeSamplePlotDataset(dataset, layerEntities)
    val declared = normalized.properties
    val runtimeKeys = RuntimeEntityRows.runtimeKeysFor(normalized, layerEntities)
    val discovered =
      layerEntities
        .flatMap { it.properties.keys }
        .distinct()
        .filterNot {
          it in NON_PROPERTY_KEYS ||
            it in runtimeKeys.values ||
            it == normalized.keyProperty ||
            it == normalized.labelProperty ||
            RuntimeEntityRows.propertyName(it) == normalized.keyProperty ||
            RuntimeEntityRows.propertyName(it) == normalized.labelProperty ||
            (normalized.keyProperty != ID_PROPERTY && it == ID_PROPERTY)
        }
    val taken = declared.map { it.name }.toMutableSet()
    val newProperties = discovered.map { key ->
      val name = uniqueName(RuntimeEntityRows.propertyName(key), taken)
      EntityProperty(
        name,
        key,
        RuntimeEntityRows.inferType(layerEntities.mapNotNull { it.properties[key] }),
      )
    }
    val properties = declared + newProperties
    val updated = normalized.copy(properties = properties)
    val keys = runtimeKeys + newProperties.associate { it.name to it.label }
    val previousByEntityId =
      updated.rows.associateBy { RuntimeEntityRows.entityIdOf(updated, it, surveyId) }
    val rows = layerEntities.map { entity ->
      val previous = previousByEntityId[entity.id]
      val preservedKey =
        previous?.key?.takeIf { !previous.values[updated.keyProperty].isNullOrBlank() }
      val values = RuntimeEntityRows.rowValues(updated, entity, keys)
      val keyVal = values[updated.keyProperty]?.takeIf { it.isNotBlank() }
      val defaultRowKey =
        if (
          updated.keyProperty == SamplePlotProperties.PLOT_ID &&
            keyVal != null &&
            keyVal != entity.id
        ) {
          "${updated.key}-$keyVal"
        } else {
          entity.id
        }
      EntityRow(
        key = preservedKey ?: defaultRowKey,
        values = values,
        geometry = previous?.geometry ?: RuntimeEntityRows.rowGeometry(entity),
      )
    }
    return updated.copy(rows = rows)
  }

  /** The editor's Map layer for a runtime [layer] and its map features. */
  fun deriveDataset(
    layer: MapLayerItem,
    entities: List<GeospatialEntityItem>,
  ): EntityDataset {
    val geometryType = layer.geometryType ?: GeometryType.POINT
    if (SamplePlotDatasets.isSamplePlotEntities(entities)) {
      return SamplePlotDatasets.deriveSamplePlotDataset(layer, entities, geometryType)
    }
    val keys =
      entities
        .flatMap { it.properties.keys }
        .distinct()
        .filterNot { it in NON_PROPERTY_KEYS || it == ID_PROPERTY }
    val taken = mutableSetOf(ID_PROPERTY, LABEL_PROPERTY)
    val properties =
      listOf(
        EntityProperty(ID_PROPERTY, "ID", PropertyType.TEXT, required = true),
        EntityProperty(LABEL_PROPERTY, "Label", PropertyType.TEXT),
      ) +
        keys.map { key ->
          val name = uniqueName(RuntimeEntityRows.propertyName(key), taken)
          EntityProperty(
            name,
            key,
            RuntimeEntityRows.inferType(entities.mapNotNull { it.properties[key] }),
          )
        }
    val dataset =
      EntityDataset(
        key = layer.id,
        kind = DatasetKind.MAP_LAYER,
        id = layer.datasetId ?: layer.id,
        displayName = layer.label,
        geometryType = geometryType,
        keyProperty = ID_PROPERTY,
        labelProperty = LABEL_PROPERTY,
        properties = properties,
        style =
          LayerStyle(
            colorHex = formatHexColorCss(layer.colorHex),
            visibleByDefault = layer.isVisible,
            iconName = layer.iconName,
          ),
      )
    val runtimeKeys = properties.drop(2).associate { it.name to it.label }
    return dataset.copy(
      rows =
        entities.map { entity ->
          EntityRow(
            key = entity.id,
            values = RuntimeEntityRows.rowValues(dataset, entity, runtimeKeys),
            geometry = RuntimeEntityRows.rowGeometry(entity),
          )
        }
    )
  }

  internal fun uniqueName(base: String, taken: MutableSet<String>): String {
    var name = base
    var n = 2
    while (name in taken) name = "${base}_${n++}"
    taken += name
    return name
  }

  private fun placeholder(form: FormPreviewItem): ImportedForm =
    ImportedForm(
      form =
        EditorForm(
          formId = form.id,
          title = form.title,
          questions =
            listOf(
              EditorQuestion(
                key = "q1",
                name = "unavailable",
                type = EditorQuestionType.NOTE,
                label =
                  "This Form's XForms definition couldn't be read. Its questions aren't shown.",
              )
            ),
          availability = form.availability,
          ctaLabel = form.ctaLabel.takeIf { it != form.title }.orEmpty(),
          openInGoogleEarth = form.openInGoogleEarth && form.availability.includesWeb,
        ),
      notes = listOf("The XForms of \"${form.title}\" couldn't be parsed."),
    )

  /** Adds properties that [form]'s save-to mappings write but [dataset] does not declare. */
  fun withMappedProperties(dataset: EntityDataset, form: EditorForm): EntityDataset {
    val known = dataset.properties.map { it.name }.toSet()
    val questions = form.questions.associateBy { it.key }
    val missing =
      form.saveTo.mappings
        .mapNotNull { mapping ->
          val property = mapping.property ?: return@mapNotNull null
          if (property in known || property == "geometry") return@mapNotNull null
          val question = questions[mapping.questionKey]
          EntityProperty(
            name = property,
            label = question?.label?.ifBlank { null } ?: property,
            type =
              when (question?.type) {
                EditorQuestionType.NUMBER ->
                  if (question.decimalPlaces <= 0) PropertyType.INTEGER else PropertyType.DECIMAL
                EditorQuestionType.DATE -> PropertyType.DATE
                else -> PropertyType.TEXT
              },
          )
        }
        .distinctBy { it.name }
    return if (missing.isEmpty()) dataset
    else dataset.copy(properties = dataset.properties + missing)
  }

  /** Save-to logic of a Form that updates a feature of dataset [targetId]. */
  fun updateSaveTo(
    form: EditorForm,
    imported: ImportedForm,
    formKey: String,
    datasets: List<EntityDataset>,
    targetId: String,
  ): EditorSaveTo {
    val dataset = datasets.firstOrNull { it.id == targetId }
    val target = dataset?.toEditorDataset(formKey)
    var saveTo = form.saveTo.copy(mode = SaveToMode.UPDATE, targetDatasetId = targetId)
    if (saveTo.idSource == EntityIdSource.QUESTION) {
      saveTo =
        saveTo.copy(
          idMatchProperty =
            when (imported.idMatchColumn) {
              "name" -> dataset?.keyProperty
              "label" -> dataset?.labelProperty
              else -> imported.idMatchColumn
            }
        )
    }
    if (saveTo.mappings.none { it.property != null } && target != null) {
      saveTo =
        saveTo.copy(
          mappings =
            SaveToRules.autoMap(form, target, skipKey = saveTo.idQuestionKey).filter {
              it.property != null
            }
        )
    }
    if (saveTo.mappings.none { it.property != null } && !saveTo.status.enabled) {
      // Nothing to copy into the feature: the Form only marks it as surveyed.
      saveTo = saveTo.copy(status = saveTo.status.copy(enabled = true))
    }
    return saveTo
  }
}
