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

// The geometry types of shared/map (LatLng, LngLatBounds, Geometry) in pure Kotlin, so the domain
// layer can use them without Compose. Only Compose's stability annotations come along.
plugins {
  id("collectone.kmp.android")
  id("collectone.detekt")
  id("collectone.kover")
}

kotlin {
  iosArm64()
  iosSimulatorArm64()

  sourceSets {
    val commonMain by getting {
      dependencies { api(libs.androidx.compose.runtime.annotation) }
    }
    val commonTest by getting { dependencies { implementation(kotlin("test")) } }
    val jvmTest by getting { dependencies { implementation(kotlin("test-junit5")) } }
  }
}

android { namespace = "org.openforis.collectone.map.geometry" }
