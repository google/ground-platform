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
package org.openforis.collectone.map

/**
 * Computes the ops that turn a native map showing [old] into one showing [new]; `null` means an
 * empty, freshly created map.
 *
 * Ops are ordered so each is valid when applied in sequence: layers are removed before their
 * sources, and sources and icons exist before layers that use them. [MapContent.markers] are not
 * included because [AppMap] renders them in Compose.
 */
fun diffMapContent(old: MapContent?, new: MapContent): List<MapOp> {
  if (old == null || old.basemap != new.basemap) return fullBuild(new)
  if (old == new) return emptyList()

  val oldLayers = old.layers.associateBy { it.id }
  val newLayers = new.layers.associateBy { it.id }
  // Layers that moved to another source are treated as removed and re-added.
  val kept =
    new.layers.mapNotNull { layer ->
      if (oldLayers[layer.id]?.sourceId == layer.sourceId) layer.id else null
    }
  val keptSet = kept.toSet()
  val reorder = old.layers.map { it.id }.filter { it in keptSet } != kept

  return buildList {
    // Remove layers first, top to bottom.
    val removedLayers = if (reorder) old.layers else old.layers.filter { it.id !in keptSet }
    removedLayers.asReversed().forEach { add(MapOp.RemoveLayer(it.id)) }

    diffSourceRemovals(old.sources, new.sources)
    diffIcons(old.icons, new.icons)
    diffSourceAdditionsAndUpdates(old.sources, new.sources)
    diffLayerUpdates(oldLayers, new.layers, newLayers, kept, keptSet, reorder)

    if (old.userLocation != new.userLocation) add(MapOp.SetUserLocation(new.userLocation))
  }
}

private fun MutableList<MapOp>.diffSourceRemovals(
  oldSources: List<GeoJsonSource>,
  newSources: List<GeoJsonSource>,
) {
  val newIds = newSources.mapTo(mutableSetOf()) { it.id }
  oldSources.filter { it.id !in newIds }.forEach { add(MapOp.RemoveSource(it.id)) }
}

private fun MutableList<MapOp>.diffSourceAdditionsAndUpdates(
  oldSources: List<GeoJsonSource>,
  newSources: List<GeoJsonSource>,
) {
  val oldById = oldSources.associateBy { it.id }
  newSources.forEach { source ->
    val previous = oldById[source.id]
    when {
      previous == null -> add(MapOp.AddSource(source))
      previous != source -> add(MapOp.SetSourceData(source))
    }
  }
}

private fun MutableList<MapOp>.diffIcons(oldIcons: List<MapIcon>, newIcons: List<MapIcon>) {
  val oldById = oldIcons.associateBy { it.id }
  val newById = newIcons.associateBy { it.id }
  oldIcons.filter { newById[it.id] != it }.forEach { add(MapOp.RemoveIcon(it.id)) }
  newIcons.filter { oldById[it.id] != it }.forEach { add(MapOp.AddIcon(it)) }
}

private fun MutableList<MapOp>.diffLayerUpdates(
  oldLayers: Map<String, MapLayer>,
  newLayerList: List<MapLayer>,
  newLayers: Map<String, MapLayer>,
  kept: List<String>,
  keptSet: Set<String>,
  reorder: Boolean,
) {
  if (reorder) {
    newLayerList.forEach { add(MapOp.AddLayer(it, beforeLayerId = null)) }
    return
  }
  kept
    .filter { oldLayers[it] != newLayers[it] }
    .forEach { add(MapOp.UpdateLayer(newLayers.getValue(it))) }
  // Insert new layers top-down so each one's upper neighbour already exists.
  val ids = newLayerList.map { it.id }
  for (i in ids.indices.reversed()) {
    val id = ids[i]
    if (id !in keptSet) {
      add(MapOp.AddLayer(newLayers.getValue(id), beforeLayerId = ids.getOrNull(i + 1)))
    }
  }
}

private fun fullBuild(content: MapContent): List<MapOp> = buildList {
  add(MapOp.SetBasemap(content.basemap))
  content.icons.forEach { add(MapOp.AddIcon(it)) }
  content.sources.forEach { add(MapOp.AddSource(it)) }
  content.layers.forEach { add(MapOp.AddLayer(it, beforeLayerId = null)) }
  content.userLocation?.let { add(MapOp.SetUserLocation(it)) }
}
