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
package org.openforis.collectone.app.ui.onboarding

import androidx.compose.runtime.Composable
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.openforis.collectone.app.resources.Res
import org.openforis.collectone.app.resources.app_terms_of_service_body

private val ParagraphBreak = Regex("\\n\\s*\\n")

/**
 * Translatable string resource holding the Terms of Service shown by the mobile app and the web
 * console after signing in.
 */
val TermsOfServiceBodyRes: StringResource = Res.string.app_terms_of_service_body

/** Splits a loaded Terms of Service string on blank lines into non-empty paragraphs. */
fun splitTermsOfServiceParagraphs(body: String): List<String> =
  body.split(ParagraphBreak).map(String::trim).filter(String::isNotEmpty)

/** Resolves the Terms of Service resource for the active locale into paragraphs. */
@Composable
fun termsOfServiceParagraphs(): List<String> =
  splitTermsOfServiceParagraphs(stringResource(TermsOfServiceBodyRes))
