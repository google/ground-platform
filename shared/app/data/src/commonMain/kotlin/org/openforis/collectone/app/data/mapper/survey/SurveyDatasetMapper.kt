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
package org.openforis.collectone.app.data.mapper.survey

import org.openforis.collectone.app.data.mapper.GeometryMapper
import org.openforis.collectone.app.data.mapper.LegacyEntityGeometry
import org.openforis.collectone.app.data.mapper.parseIsoToInstant
import org.openforis.collectone.app.data.mapper.toKotlinInstant
import org.openforis.collectone.app.domain.model.LayerSourceType
import org.openforis.collectone.app.domain.model.MapLayerItem
import org.openforis.collectone.app.domain.model.editor.AllocationMode
import org.openforis.collectone.app.domain.model.editor.DatasetKind
import org.openforis.collectone.app.domain.model.editor.EntityDataset
import org.openforis.collectone.app.domain.model.editor.EntityProperty
import org.openforis.collectone.app.domain.model.editor.EntityRow
import org.openforis.collectone.app.domain.model.editor.GenerationRecord
import org.openforis.collectone.app.domain.model.editor.LayerStyle
import org.openforis.collectone.app.domain.model.editor.PlotShapeOption
import org.openforis.collectone.app.domain.model.editor.PropertyType
import org.openforis.collectone.app.domain.model.editor.SampleAreaSource
import org.openforis.collectone.app.domain.model.editor.SampleDesignConfig
import org.openforis.collectone.app.domain.model.editor.SampleMethod
import org.openforis.collectone.app.domain.model.editor.SubPlotMode
import org.openforis.collectone.app.domain.model.editor.SurveyArea
import org.openforis.collectone.app.domain.model.editor.derivation.SamplePlotDatasets
import org.openforis.collectone.app.domain.model.editor.isoUtc
import org.openforis.collectone.app.domain.model.editor.parseHexColor
import org.openforis.collectone.app.domain.model.formatHexColorCss
import org.openforis.collectone.app.domain.model.library.ConceptLink
import org.openforis.collectone.core.proto.ProtoColors.toArgb
import org.openforis.collectone.core.proto.ProtoColors.toProtoColor
import org.openforis.collectone.core.sampling.Allocation
import org.openforis.collectone.core.sampling.PlotLayout
import org.openforis.collectone.core.sampling.PlotShape
import org.openforis.collectone.core.sampling.SAMPLING_ENGINE_VERSION
import org.openforis.collectone.core.sampling.SamplingDesignProtos
import org.openforis.collectone.core.sampling.SubPlotLayout
import org.openforis.collectone.map.GeometryType
import org.openforis.collectone.map.LatLng
import org.openforis.collectone.proto.common.ConceptRef
import org.openforis.collectone.proto.forms.DataType
import org.openforis.collectone.proto.survey.DataTableRow
import org.openforis.collectone.proto.survey.EntityDatasetDef
import org.openforis.collectone.proto.survey.EntityPropertyDefinition
import org.openforis.collectone.proto.survey.EntityType
import org.openforis.collectone.proto.survey.FormGeometrySource
import org.openforis.collectone.proto.survey.GeometryStyle
import org.openforis.collectone.proto.survey.LayerDef
import org.openforis.collectone.proto.survey.SamplingDesign
import org.openforis.collectone.proto.survey.SurveyArea as SurveyAreaProto

/**
 * Maps a survey's map layers, survey area, and entity datasets (data tables and map layers) between
 * the domain models the survey editor works on and their `SurveyDef` messages.
 */
internal object SurveyDatasetMapper {
  /**
   * `LayerDef.source` is a oneof, so a layer keeps one source. The map only draws map features
   * (entities; see `docs/product/xforms-integration.md`), so a layer's dataset takes precedence
   * over the Form geometry question it may also name, which is then dropped.
   */
  fun mapLayerToProto(layer: MapLayerItem): LayerDef {
    val datasetId = layer.datasetId?.takeIf { it.isNotBlank() }
    return LayerDef(
      id = layer.id,
      label = layer.label,
      visible_by_default = layer.isVisible,
      default_style =
        GeometryStyle(
          color = (OPAQUE or (layer.colorArgb and RGB_MASK)).toProtoColor(),
          icon = layer.iconName.orEmpty(),
        ),
      entity_dataset_id = datasetId,
      form_geometry =
        layer.formId?.let { formId ->
          layer.fieldPath
            ?.takeIf { datasetId == null }
            ?.let { fieldPath -> FormGeometrySource(form_id = formId, field_path = fieldPath) }
        },
      geometry_type = GeometryMapper.typeToProto(layer.geometryType),
      singular_item_label = layer.singularNoun,
      plural_item_label = layer.pluralNoun,
      form_title = layer.formTitle.orEmpty(),
    )
  }

  fun mapLayerFromProto(proto: LayerDef): MapLayerItem =
    MapLayerItem(
      id = proto.id,
      label = proto.label,
      colorArgb = proto.default_style?.color?.toArgb() ?: DEFAULT_LAYER_COLOR_ARGB,
      geometryType =
        GeometryMapper.typeFromProto(proto.geometry_type) ?: LegacyEntityGeometry.typeOf(proto),
      isVisible = proto.visible_by_default,
      sourceType = LayerSourceType.ENTITY_DATASET,
      formId = proto.form_geometry?.form_id?.takeIf { it.isNotBlank() },
      formTitle = proto.form_title.takeIf { it.isNotBlank() },
      fieldPath = proto.form_geometry?.field_path?.takeIf { it.isNotBlank() },
      singularNoun = proto.singular_item_label.takeUnless { it == LEGACY_SINGULAR_NOUN }.orEmpty(),
      pluralNoun = proto.plural_item_label.takeUnless { it == LEGACY_PLURAL_NOUN }.orEmpty(),
      datasetId = proto.entity_dataset_id?.takeIf { it.isNotBlank() },
      iconName = proto.default_style?.icon?.takeIf { it.isNotBlank() },
    )

  /**
   * The English nouns earlier clients stored for a layer whose author gave none. They read as
   * blank, so the UI names the features generically in the user's language.
   */
  const val LEGACY_SINGULAR_NOUN = "location"
  const val LEGACY_PLURAL_NOUN = "locations"

  fun surveyAreaToProto(area: SurveyArea): SurveyAreaProto =
    SurveyAreaProto(
      name = area.name,
      boundary = SurveyGeometryMapper.areaBoundaryToProto(area.parts),
      area_source = SurveyAreaSourceMapper.toProto(area.source),
      center = SurveyGeometryMapper.areaCenterToProto(area.center),
      zoom = area.zoom,
    )

  fun surveyAreaFromProto(proto: SurveyAreaProto): SurveyArea {
    val parts = SurveyGeometryMapper.areaParts(proto)
    val center = SurveyGeometryMapper.areaCenter(proto) ?: LatLng(0.0, 0.0)
    return SurveyArea(
      name = proto.name,
      parts = parts,
      center = center,
      zoom = if (proto.zoom > 0.0) proto.zoom else 12.0,
      source = SurveyAreaSourceMapper.fromProto(proto),
    )
  }

  /** The color of a layer whose style sets none. */
  private const val DEFAULT_LAYER_COLOR_ARGB = 0xFF2E7D32L
  private const val OPAQUE = 0xFF000000L
  private const val RGB_MASK = 0xFFFFFFL

  fun entityDatasetToProto(ds: EntityDataset): EntityDatasetDef =
    EntityDatasetDef(
      id = ds.id,
      display_name = ds.displayName,
      description = ds.description,
      type =
        when (ds.kind) {
          DatasetKind.DATA_TABLE -> EntityType.ENTITY_TYPE_TABULAR
          DatasetKind.MAP_LAYER -> EntityType.ENTITY_TYPE_GEOSPATIAL
        },
      key_property = ds.keyProperty,
      label_property = ds.labelProperty,
      field_creation_enabled = ds.fieldCreationEnabled,
      properties =
        ds.properties.map { p ->
          EntityPropertyDefinition(
            name = p.name,
            label = p.label,
            required = p.required,
            type =
              when (p.type) {
                PropertyType.TEXT -> DataType.DATA_TYPE_STRING
                PropertyType.INTEGER -> DataType.DATA_TYPE_INT32
                PropertyType.DECIMAL -> DataType.DATA_TYPE_DOUBLE
                PropertyType.BOOLEAN -> DataType.DATA_TYPE_BOOLEAN
                PropertyType.DATE -> DataType.DATA_TYPE_DATE
                PropertyType.MEDIA -> DataType.DATA_TYPE_BINARY
              },
            concept_ref =
              p.conceptLink?.let { link ->
                ConceptRef(concept_id = link.conceptId, version = link.version)
              },
          )
        },
      geometry_type =
        when (ds.geometryType) {
          GeometryType.POINT -> DataType.DATA_TYPE_GEOPOINT
          GeometryType.LINE_STRING -> DataType.DATA_TYPE_GEOTRACE
          GeometryType.POLYGON -> DataType.DATA_TYPE_GEOSHAPE
        },
      sampling =
        ds.generator?.let { gen ->
          val strataRef =
            (gen.areaSource as? SampleAreaSource.StrataLayer)?.let { s ->
              SamplingDesign.StrataLayerRef(
                entity_dataset_id = s.datasetKey,
                stratum_property = s.stratumProperty,
              )
            }
          SamplingDesignProtos.toProto(gen.toSampleDesign(), strataRef)
            .copy(
              generated_at = gen.lastRun?.generatedAt?.let(::parseIsoToInstant),
              input_hash = gen.lastRun?.inputHash.orEmpty(),
              feature_count = (gen.lastRun?.featureCount ?: ds.rows.size).toLong(),
            )
        },
      editor_key = ds.key,
      linked_form_key = ds.linkedFormKey.orEmpty(),
      default_style =
        GeometryStyle(
          color = parseHexColor(ds.style.colorHex)?.toProtoColor(),
          icon = ds.style.iconName.orEmpty(),
          stroke_width = ds.style.strokeWidth,
          fill_opacity = ds.style.fillOpacity,
        ),
      visible_by_default = ds.style.visibleByDefault,
      rows =
        ds.rows.map { r ->
          DataTableRow(
            row_key = r.key,
            values = r.values,
            geometry = SurveyGeometryMapper.rowGeometryToProto(ds.geometryType, r.geometry),
          )
        },
    )

  fun entityDatasetFromProto(proto: EntityDatasetDef): EntityDataset {
    val generator = proto.sampling?.let { sampleDesignConfigFromProto(it, proto.rows.size) }
    val raw =
      EntityDataset(
        key = proto.editor_key.ifBlank { proto.id },
        kind =
          when (proto.type) {
            EntityType.ENTITY_TYPE_TABULAR -> DatasetKind.DATA_TABLE
            else -> DatasetKind.MAP_LAYER
          },
        id = proto.id,
        displayName = proto.display_name,
        description = proto.description,
        geometryType =
          when (proto.geometry_type) {
            DataType.DATA_TYPE_GEOTRACE -> GeometryType.LINE_STRING
            DataType.DATA_TYPE_GEOSHAPE -> GeometryType.POLYGON
            else -> GeometryType.POINT
          },
        keyProperty = proto.key_property,
        labelProperty = proto.label_property,
        fieldCreationEnabled = proto.field_creation_enabled,
        linkedFormKey = proto.linked_form_key.takeIf { it.isNotBlank() },
        properties =
          proto.properties.map { p ->
            EntityProperty(
              name = p.name,
              label = p.label,
              type =
                when (p.type) {
                  DataType.DATA_TYPE_INT32,
                  DataType.DATA_TYPE_INT64 -> PropertyType.INTEGER
                  DataType.DATA_TYPE_DOUBLE -> PropertyType.DECIMAL
                  DataType.DATA_TYPE_BOOLEAN -> PropertyType.BOOLEAN
                  DataType.DATA_TYPE_DATE -> PropertyType.DATE
                  DataType.DATA_TYPE_BINARY -> PropertyType.MEDIA
                  else -> PropertyType.TEXT
                },
              required = p.required,
              conceptLink =
                p.concept_ref
                  ?.takeIf { it.concept_id.isNotBlank() }
                  ?.let { ConceptLink(it.concept_id, it.version) },
            )
          },
        rows =
          proto.rows.map { r ->
            EntityRow(
              key = r.row_key,
              values = r.values,
              geometry = SurveyGeometryMapper.rowVertices(r),
            )
          },
        style =
          proto.default_style?.let { s ->
            val defaults = LayerStyle()
            LayerStyle(
              colorHex = s.color?.let { formatHexColorCss(it.toArgb()) } ?: defaults.colorHex,
              strokeWidth = s.stroke_width ?: defaults.strokeWidth,
              fillOpacity = s.fill_opacity ?: defaults.fillOpacity,
              visibleByDefault = proto.visible_by_default,
              iconName = s.icon.takeIf { it.isNotBlank() },
            )
          } ?: LayerStyle(),
        generator = generator,
      )
    return SamplePlotDatasets.normalizeSamplePlotDataset(raw)
  }

  private fun sampleDesignConfigFromProto(
    proto: SamplingDesign,
    rowCount: Int,
  ): SampleDesignConfig? {
    val design = SamplingDesignProtos.fromProto(proto) ?: return null
    val defaults = SampleDesignConfig()
    val areaSource =
      proto.strata_layer
        ?.takeIf { it.entity_dataset_id.isNotBlank() }
        ?.let { SampleAreaSource.StrataLayer(it.entity_dataset_id, it.stratum_property) }
        ?: SampleAreaSource.SurveyArea
    val subPlotGrid = design.subPlot as? SubPlotLayout.Grid
    val subPlotRandom = design.subPlot as? SubPlotLayout.Random
    val base =
      defaults.copy(
        areaSource = areaSource,
        plotShape = mapPlotShape(design.plotShape),
        plotSizeM = if (design.plotSizeM > 0.0) design.plotSizeM else defaults.plotSizeM,
        subPlot = mapSubPlotMode(design.subPlot),
        subPlotGridN = subPlotGrid?.n ?: defaults.subPlotGridN,
        subPlotSpacingM = subPlotGrid?.spacingM ?: defaults.subPlotSpacingM,
        subPlotRandomCount = subPlotRandom?.count ?: defaults.subPlotRandomCount,
        shuffle = design.shuffle,
        seed = design.seed,
        lastRun = generationRecordFromProto(proto, rowCount),
      )
    return applyPlotLayout(base, defaults, design.layout)
  }

  private fun mapPlotShape(shape: PlotShape): PlotShapeOption =
    when (shape) {
      PlotShape.SQUARE -> PlotShapeOption.SQUARE
      PlotShape.CIRCLE -> PlotShapeOption.CIRCLE
      PlotShape.POINT -> PlotShapeOption.POINT
    }

  private fun mapSubPlotMode(subPlot: SubPlotLayout): SubPlotMode =
    when (subPlot) {
      SubPlotLayout.None -> SubPlotMode.NONE
      SubPlotLayout.Center -> SubPlotMode.CENTER
      is SubPlotLayout.Grid -> SubPlotMode.GRID
      is SubPlotLayout.Random -> SubPlotMode.RANDOM
    }

  private fun generationRecordFromProto(
    proto: SamplingDesign,
    rowCount: Int,
  ): GenerationRecord? {
    val hasRecord =
      proto.generated_at != null || proto.input_hash.isNotBlank() || proto.feature_count > 0L
    if (!hasRecord) return null
    return GenerationRecord(
      generatedAt = proto.generated_at?.let { isoUtc(it.toKotlinInstant()) }.orEmpty(),
      inputHash = proto.input_hash,
      featureCount = if (proto.feature_count > 0L) proto.feature_count.toInt() else rowCount,
      engineVersion =
        if (proto.engine_version > 0) proto.engine_version else SAMPLING_ENGINE_VERSION,
    )
  }

  private fun applyPlotLayout(
    base: SampleDesignConfig,
    defaults: SampleDesignConfig,
    layout: PlotLayout,
  ): SampleDesignConfig =
    when (layout) {
      is PlotLayout.SystematicGrid ->
        base.copy(
          method = SampleMethod.SYSTEMATIC_GRID,
          gridSpacingM = if (layout.spacingM > 0.0) layout.spacingM else defaults.gridSpacingM,
        )
      is PlotLayout.SimpleRandom ->
        base.copy(
          method = SampleMethod.SIMPLE_RANDOM,
          count = layout.count,
          minDistanceM = layout.minDistanceM,
        )
      is PlotLayout.StratifiedRandom ->
        base.copy(
          method = SampleMethod.STRATIFIED_RANDOM,
          count = layout.totalCount,
          minDistanceM = layout.minDistanceM,
          allocation =
            when (layout.allocation) {
              Allocation.Equal -> AllocationMode.EQUAL
              Allocation.Proportional -> AllocationMode.PROPORTIONAL
              is Allocation.Custom -> AllocationMode.CUSTOM
            },
          customCounts = (layout.allocation as? Allocation.Custom)?.countsByStratum.orEmpty(),
        )
      is PlotLayout.Cluster ->
        base.copy(
          method = SampleMethod.CLUSTER,
          clusterCount = layout.clusterCount,
          plotsPerSide = layout.plotsPerSide,
          clusterSpacingM = layout.plotSpacingM,
          minDistanceM = layout.minDistanceM,
        )
    }
}
