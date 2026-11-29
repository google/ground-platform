/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.v2.web.domain.model

/** Imagery that a plot time series is computed from. */
enum class TimeSeriesSource {
  /** Landsat 4-9 (30 m, 1982 onward): reflectance bands, spectral indices, and NDFI. */
  LANDSAT,

  /** Sentinel-2 (10-20 m, 2017 onward), cloud-masked: spectral indices. */
  SENTINEL_2,

  /** Sentinel-1 C-band SAR (10 m, 2014 onward): VV and VH backscatter and their ratios. */
  SENTINEL_1,
}

/** Band combination a scene is drawn with. */
enum class SceneStretch {
  /** Red, green, blue. */
  TRUE_COLOR,

  /** SWIR1, NIR, red: vegetation green, bare soil and clearings magenta. */
  SWIR_NIR_RED,

  /** NIR, SWIR1, red: vegetation orange to red. */
  NIR_SWIR_RED,

  /** VV, VH, and their ratio, for SAR scenes. */
  SAR_VV_VH_RATIO,
}
