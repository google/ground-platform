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
package org.openforis.collectone.web.ui.text

import androidx.compose.runtime.Composable
import org.jetbrains.compose.resources.StringResource
import org.openforis.collectone.app.ui.text.UiText

/**
 * Resolves this text in the current app language. Arguments that are themselves a [StringResource]
 * or an [EditorText] (e.g. an enum label) are resolved first.
 */
@Composable fun EditorText.resolve(): String = toUiText().resolve()

private fun EditorText.toUiText(): UiText =
  when (this) {
    is EditorText.Resource -> UiText.Resource(res, args.map(::toUiTextArg))
    is EditorText.Plural -> UiText.Plural(res, quantity, args.map(::toUiTextArg))
    is EditorText.Verbatim -> UiText.Plain(text)
    is EditorText.Localized -> text
  }

private fun toUiTextArg(arg: Any): Any = if (arg is EditorText) arg.toUiText() else arg
