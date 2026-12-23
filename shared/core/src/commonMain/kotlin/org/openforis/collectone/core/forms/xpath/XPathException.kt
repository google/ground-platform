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
package org.openforis.collectone.core.forms.xpath

/** Base exception for all XPath parsing and evaluation errors. */
public open class XPathException(message: String, cause: Throwable? = null) :
  RuntimeException(message, cause)

/** Thrown when an XPath expression has invalid lexical or grammatical syntax. */
public class XPathSyntaxException(message: String, public val position: Int? = null) :
  XPathException(if (position != null) "$message (at position $position)" else message)

/** Thrown when an error occurs during runtime evaluation of a compiled XPath expression. */
public class XPathEvaluationException(message: String, cause: Throwable? = null) :
  XPathException(message, cause)
