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
package org.openforis.collectone.android

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.w3c.dom.Element

class AndroidManifestProviderTest {
  @Test
  fun declaredProviders_haveUniqueComponentNamesAndAuthorities() {
    val providers = parseProviders()
    assertTrue(providers.size >= 2, "Expected media capture and reports providers")

    val names = providers.map { it.getAttributeNS(ANDROID_NS, "name") }
    assertEquals(
      names.distinct(),
      names,
      "Each <provider> must have a distinct android:name to avoid runtime provider collisions: $names",
    )

    val authorities = providers.map { it.getAttributeNS(ANDROID_NS, "authorities") }
    assertEquals(
      authorities.distinct(),
      authorities,
      "Each <provider> must declare a unique android:authorities: $authorities",
    )
  }

  @Test
  fun pdfReportsProvider_usesDedicatedFileProviderSubclass() {
    val reportsProvider =
      parseProviders().singleOrNull {
        it.getAttributeNS(ANDROID_NS, "authorities") == "\${applicationId}.reports"
      }
    assertNotNull(reportsProvider, "Missing .reports FileProvider in AndroidManifest.xml")
    assertEquals(".PdfReportFileProvider", reportsProvider.getAttributeNS(ANDROID_NS, "name"))
    assertEquals("false", reportsProvider.getAttributeNS(ANDROID_NS, "exported"))
    assertEquals("true", reportsProvider.getAttributeNS(ANDROID_NS, "grantUriPermissions"))
  }

  @Test
  fun application_optsOutOfBackupAndDeviceTransfer() {
    val application = parseElements("application").single()
    assertEquals("false", application.getAttributeNS(ANDROID_NS, "allowBackup"))
    assertEquals("false", application.getAttributeNS(ANDROID_NS, "fullBackupContent"))
    assertEquals(
      "@xml/data_extraction_rules",
      application.getAttributeNS(ANDROID_NS, "dataExtractionRules"),
    )
  }

  @Test
  fun mainActivity_opensSurveyLinks_inTheRunningActivity() {
    // collectone://surveys/<id>, which open-survey.html in the web console sends phones to.
    val surveyLinks =
      parseElements("data").singleOrNull { it.getAttributeNS(ANDROID_NS, "scheme") == "collectone" }
    assertNotNull(surveyLinks, "Missing the survey link <data> in AndroidManifest.xml")
    assertEquals("surveys", surveyLinks.getAttributeNS(ANDROID_NS, "host"))

    val filter = surveyLinks.parentNode as Element
    assertEquals("intent-filter", filter.tagName)
    val activity = filter.parentNode as Element
    assertEquals("activity", activity.tagName)
    assertEquals(".MainActivity", activity.getAttributeNS(ANDROID_NS, "name"))
    assertEquals(
      listOf("android.intent.action.VIEW"),
      children(filter, "action").map { it.getAttributeNS(ANDROID_NS, "name") },
    )
    // BROWSABLE lets a web page open the link; DEFAULT lets an implicit intent resolve to it.
    assertEquals(
      setOf("android.intent.category.DEFAULT", "android.intent.category.BROWSABLE"),
      children(filter, "category").map { it.getAttributeNS(ANDROID_NS, "name") }.toSet(),
    )
    // Without singleTop, a link opened while the app runs would start a second activity.
    assertEquals("singleTop", activity.getAttributeNS(ANDROID_NS, "launchMode"))
  }

  private fun children(parent: Element, tagName: String): List<Element> {
    val nodes = parent.getElementsByTagName(tagName)
    return List(nodes.length) { i -> nodes.item(i) as Element }
  }

  private fun parseProviders(): List<Element> = parseElements("provider")

  private fun parseElements(tagName: String): List<Element> {
    val manifest = File("src/androidMain/AndroidManifest.xml")
    assertTrue(manifest.isFile, "Expected AndroidManifest.xml at ${manifest.absolutePath}")
    val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
    val doc = factory.newDocumentBuilder().parse(manifest)
    val nodes = doc.getElementsByTagName(tagName)
    return List(nodes.length) { i -> nodes.item(i) as Element }
  }

  private companion object {
    const val ANDROID_NS = "http://schemas.android.com/apk/res/android"
  }
}
