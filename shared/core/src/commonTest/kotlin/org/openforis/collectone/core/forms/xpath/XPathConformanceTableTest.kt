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

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue
import org.openforis.collectone.core.forms.model.secondaryInstanceRow
import org.openforis.collectone.core.forms.xpath.functions.XPathFunctionRegistry
import org.openforis.collectone.core.forms.xpath.model.XPathValue
import org.openforis.collectone.proto.forms.GeoPoint
import org.openforis.collectone.proto.forms.SecondaryInstance

private const val FIXED_CLOCK_EPOCH_MILLIS = 1789603200000L // 2026-09-17T00:00:00Z (day 20713)
private const val FIXED_EPOCH_DAY = 20713.0

private sealed interface ExpectedResult {
  data class Bool(val value: Boolean) : ExpectedResult

  data class Str(val value: String) : ExpectedResult

  data class Num(val value: Double, val tolerance: Double = 1e-6) : ExpectedResult

  data object NaN : ExpectedResult

  data class Check(val description: String, val predicate: (XPathValue) -> Boolean) : ExpectedResult
}

private data class ConformanceRow(
  val functionName: String?,
  val specRef: String,
  val expression: String,
  val expected: ExpectedResult,
  val contextPath: String? = null,
  val divergenceNote: String? = null,
)

private fun fnRow(
  fn: String,
  spec: String,
  expr: String,
  expected: ExpectedResult,
  contextPath: String? = null,
  divergence: String? = null,
) = ConformanceRow(fn, spec, expr, expected, contextPath, divergence)

private fun opRow(
  spec: String,
  expr: String,
  expected: ExpectedResult,
  contextPath: String? = null,
  divergence: String? = null,
) = ConformanceRow(null, spec, expr, expected, contextPath, divergence)

private val CONTROL_FLOW_ROWS =
  listOf(
    fnRow(
      "if",
      "ODK XForms §6.1",
      "if(true(), 'yes', unknown_lazy_branch())",
      ExpectedResult.Str("yes"),
    ),
    fnRow(
      "if",
      "ODK XForms §6.1",
      "if(false(), unknown_lazy_branch(), 42)",
      ExpectedResult.Num(42.0),
    ),
    fnRow(
      "once",
      "ODK XForms §6.1",
      "once('fallback')",
      ExpectedResult.Str("Ada"),
      contextPath = "/survey/name",
    ),
    fnRow(
      "once",
      "ODK XForms §6.1",
      "once('fallback')",
      ExpectedResult.Str("fallback"),
      contextPath = "/survey/blank",
    ),
    fnRow(
      "coalesce",
      "ODK XForms §6.1",
      "coalesce(/survey/blank, '', 'third')",
      ExpectedResult.Str("third"),
      divergence = "Accepts 1+ args lazily; spec defines 2-arg coalesce(a, b).",
    ),
    fnRow("coalesce", "ODK XForms §6.1", "coalesce('only')", ExpectedResult.Str("only")),
    fnRow(
      "indexed-repeat",
      "ODK XForms §6.4",
      "indexed-repeat(/survey/item/label, /survey/item, 2)",
      ExpectedResult.Str("second"),
    ),
  )

private val STRING_ROWS =
  listOf(
    fnRow("string", "XPath 1.0 §4.2", "string(123)", ExpectedResult.Str("123")),
    fnRow(
      "string",
      "XPath 1.0 §4.2",
      "string()",
      ExpectedResult.Str("Ada"),
      contextPath = "/survey/name",
    ),
    fnRow(
      "concat",
      "XPath 1.0 §4.2 / ODK XForms §6.2",
      "concat(/survey/item/code)",
      ExpectedResult.Str("AB"),
      divergence = "JavaRosa: accepts 0+ args and flattens all nodes in a node-set.",
    ),
    fnRow("concat", "ODK XForms §6.2", "concat()", ExpectedResult.Str("")),
    fnRow(
      "join",
      "ODK XForms §6.2",
      "join('-', /survey/item/code)",
      ExpectedResult.Str("A-B-"),
      divergence = "Includes empty-string nodes in document order.",
    ),
    fnRow("substr", "ODK XForms §6.2", "substr('abcdef', 1, 4)", ExpectedResult.Str("bcd")),
    fnRow("substr", "ODK XForms §6.2", "substr('abcdef', -2)", ExpectedResult.Str("ef")),
    fnRow("substring", "XPath 1.0 §4.2", "substring('12345', 2, 3)", ExpectedResult.Str("234")),
    fnRow(
      "substring",
      "XPath 1.0 §4.2",
      "substring('12345', 2.5, 2)",
      ExpectedResult.Str("23"),
      divergence = "Uses kotlin.math.round (half-to-even) instead of half-toward-+Infinity.",
    ),
    fnRow(
      "substring-before",
      "XPath 1.0 §4.2",
      "substring-before('1999/04/01', '/')",
      ExpectedResult.Str("1999"),
    ),
    fnRow(
      "substring-after",
      "XPath 1.0 §4.2",
      "substring-after('1999/04/01', '/')",
      ExpectedResult.Str("04/01"),
    ),
    fnRow(
      "translate",
      "XPath 1.0 §4.2",
      "translate('bar', 'abc', 'ABC')",
      ExpectedResult.Str("BAr"),
    ),
    fnRow(
      "translate",
      "XPath 1.0 §4.2",
      "translate('--aaa--', 'abc-', 'ABC')",
      ExpectedResult.Str("AAA"),
    ),
    fnRow("string-length", "XPath 1.0 §4.2", "string-length('hello')", ExpectedResult.Num(5.0)),
    fnRow(
      "string-length",
      "XPath 1.0 §4.2",
      "string-length('\uD83D\uDE00')",
      ExpectedResult.Num(2.0),
      divergence = "JavaRosa JVM behavior: counts UTF-16 code units rather than code points.",
    ),
    fnRow(
      "normalize-space",
      "XPath 1.0 §4.2",
      "normalize-space('  a\t\nb  ')",
      ExpectedResult.Str("a b"),
    ),
    fnRow(
      "contains",
      "XPath 1.0 §4.2",
      "contains('collect-one', 'lect')",
      ExpectedResult.Bool(true),
    ),
    fnRow(
      "starts-with",
      "XPath 1.0 §4.2",
      "starts-with('collect-one', 'col')",
      ExpectedResult.Bool(true),
    ),
    fnRow(
      "ends-with",
      "ODK XForms §6.2",
      "ends-with('collect-one', 'one')",
      ExpectedResult.Bool(true),
    ),
  )

private val CRYPTO_AND_LOOKUP_ROWS =
  listOf(
    fnRow(
      "uuid",
      "ODK XForms §6.7",
      "uuid()",
      ExpectedResult.Check("RFC 4122 v4 UUID") { v ->
        Regex("^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$")
          .matches(v.toXPathString())
      },
    ),
    fnRow(
      "uuid",
      "ODK XForms §6.7",
      "uuid(8)",
      ExpectedResult.Check("8-char token") { it.toXPathString().length == 8 },
    ),
    fnRow(
      "digest",
      "ODK XForms §6.7",
      "digest('abc', 'SHA-256')",
      ExpectedResult.Str("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"),
      divergence = "Defaults optional encoding to 'hex' instead of spec default 'base64'.",
    ),
    fnRow(
      "digest",
      "ODK XForms §6.7",
      "digest('abc', 'SHA-256', 'base64')",
      ExpectedResult.Str("ungWv48Bz+pBQUDeXa4iI7ADYaOWF3qctBD/YfIAFa0="),
    ),
    fnRow(
      "base64-decode",
      "ODK XForms §6.7",
      "base64-decode('aGVsbG8=')",
      ExpectedResult.Str("hello"),
    ),
    fnRow(
      "base64-decode",
      "ODK XForms §6.7",
      "base64-decode('not!valid!')",
      ExpectedResult.Str(""),
      divergence = "Returns empty string on malformed Base64 instead of failing evaluation.",
    ),
    fnRow(
      "pulldata",
      "ODK XForms §6.8",
      "pulldata('cities', 'name', 'code', 'ZRH')",
      ExpectedResult.Str("Zurich"),
    ),
    fnRow("jr:itext", "ODK XForms §6.8", "jr:itext('greeting')", ExpectedResult.Str("Hello")),
    fnRow(
      "jr:choice-name",
      "ODK XForms §6.8",
      "jr:choice-name('cocoa', '/survey/crops')",
      ExpectedResult.Str("Cacao"),
    ),
    fnRow(
      "jr:choice-name",
      "ODK XForms §6.8",
      "jr:choice-name('unknown', '/survey/crops')",
      ExpectedResult.Str("unknown"),
      divergence = "Falls back to choice value instead of empty string when label is absent.",
    ),
  )

private val BOOLEAN_ROWS =
  listOf(
    fnRow("true", "XPath 1.0 §4.3", "true()", ExpectedResult.Bool(true)),
    fnRow("false", "XPath 1.0 §4.3", "false()", ExpectedResult.Bool(false)),
    fnRow("boolean", "XPath 1.0 §4.3", "boolean(1)", ExpectedResult.Bool(true)),
    fnRow(
      "boolean",
      "XPath 1.0 §4.3",
      "boolean(/survey/flag_false)",
      ExpectedResult.Bool(false),
      divergence = "ProtoForms typed Bool(false) leaf node coerces to false under toBoolean().",
    ),
    fnRow(
      "boolean-from-string",
      "ODK XForms §6.1",
      "boolean-from-string(' true ')",
      ExpectedResult.Bool(true),
      divergence = "Trims surrounding whitespace before comparing to 'true' or '1'.",
    ),
    fnRow(
      "boolean-from-string",
      "ODK XForms §6.1",
      "boolean-from-string('0')",
      ExpectedResult.Bool(false),
    ),
    fnRow("not", "XPath 1.0 §4.3", "not(false())", ExpectedResult.Bool(true)),
    fnRow(
      "regex",
      "ODK XForms §6.2",
      "regex('abc-123-xyz', '[0-9]{3}')",
      ExpectedResult.Bool(true),
      divergence = "Unanchored substring match (JavaRosa Matcher.find / Enketo RegExp.test).",
    ),
    fnRow(
      "regex",
      "ODK XForms §6.2",
      "regex('abc', '[unclosed')",
      ExpectedResult.Bool(false),
      divergence = "Invalid regex pattern returns false instead of throwing.",
    ),
    fnRow(
      "checklist",
      "ODK XForms §6.1",
      "checklist(1, 2, true(), false(), true())",
      ExpectedResult.Bool(true),
    ),
    fnRow(
      "weighted-checklist",
      "ODK XForms §6.1",
      "weighted-checklist(3, 5, true(), 2, true(), 2, false(), 10)",
      ExpectedResult.Bool(true),
    ),
  )

private val NUMERIC_ROWS =
  listOf(
    fnRow("number", "XPath 1.0 §4.4", "number('42.5')", ExpectedResult.Num(42.5)),
    fnRow(
      "number",
      "XPath 1.0 §4.4 / ODK XForms §6.5",
      "number('2026-09-17')",
      ExpectedResult.Num(FIXED_EPOCH_DAY),
      divergence = "Parses ISO-8601 date strings into epoch days for temporal math.",
    ),
    fnRow(
      "random",
      "ODK XForms §6.3",
      "random()",
      ExpectedResult.Check("in [0.0, 1.0)") { it.toNumber() >= 0.0 && it.toNumber() < 1.0 },
    ),
    fnRow("int", "ODK XForms §6.3", "int(-2.9)", ExpectedResult.Num(-2.0)),
    fnRow("floor", "XPath 1.0 §4.4", "floor(-1.1)", ExpectedResult.Num(-2.0)),
    fnRow("ceiling", "XPath 1.0 §4.4", "ceiling(1.1)", ExpectedResult.Num(2.0)),
    fnRow(
      "sum",
      "XPath 1.0 §4.4 / JavaRosa",
      "sum(/survey/item/score)",
      ExpectedResult.Num(30.0),
      divergence = "JavaRosa: skips empty nodes instead of yielding NaN.",
    ),
    fnRow("max", "ODK XForms §6.3", "max(/survey/item/score)", ExpectedResult.Num(20.0)),
    fnRow("max", "ODK XForms §6.3", "max()", ExpectedResult.NaN),
    fnRow("min", "ODK XForms §6.3", "min(/survey/item/score)", ExpectedResult.Num(10.0)),
    fnRow("min", "ODK XForms §6.3", "min()", ExpectedResult.NaN),
    fnRow("round", "XPath 1.0 §4.4", "round(-1.5)", ExpectedResult.Num(-1.0)),
    fnRow("round", "ODK XForms §6.3", "round(3.14159, 2)", ExpectedResult.Num(3.14)),
    fnRow("pow", "ODK XForms §6.3", "pow(2, 5)", ExpectedResult.Num(32.0)),
    fnRow("log", "ODK XForms §6.3", "log(1)", ExpectedResult.Num(0.0)),
    fnRow("log10", "ODK XForms §6.3", "log10(1000)", ExpectedResult.Num(3.0)),
    fnRow("abs", "ODK XForms §6.3", "abs(-7.5)", ExpectedResult.Num(7.5)),
    fnRow("sin", "ODK XForms §6.3", "sin(0)", ExpectedResult.Num(0.0)),
    fnRow("cos", "ODK XForms §6.3", "cos(0)", ExpectedResult.Num(1.0)),
    fnRow("tan", "ODK XForms §6.3", "tan(0)", ExpectedResult.Num(0.0)),
    fnRow("asin", "ODK XForms §6.3", "asin(1)", ExpectedResult.Num(PI / 2.0)),
    fnRow("acos", "ODK XForms §6.3", "acos(1)", ExpectedResult.Num(0.0)),
    fnRow("atan", "ODK XForms §6.3", "atan(1)", ExpectedResult.Num(PI / 4.0)),
    fnRow("atan2", "ODK XForms §6.3", "atan2(1, 1)", ExpectedResult.Num(PI / 4.0)),
    fnRow("sqrt", "ODK XForms §6.3", "sqrt(81)", ExpectedResult.Num(9.0)),
    fnRow("exp", "ODK XForms §6.3", "exp(1)", ExpectedResult.Num(exp(1.0))),
    fnRow("exp10", "ODK XForms §6.3", "exp10(3)", ExpectedResult.Num(1000.0)),
    fnRow("pi", "ODK XForms §6.3", "pi()", ExpectedResult.Num(PI)),
  )

private val NODESET_DATE_SELECT_GEO_ROWS =
  listOf(
    fnRow("count", "XPath 1.0 §4.1", "count(/survey/item)", ExpectedResult.Num(3.0)),
    fnRow(
      "count-non-empty",
      "ODK XForms §6.4",
      "count-non-empty(/survey/item/score)",
      ExpectedResult.Num(2.0),
    ),
    fnRow(
      "position",
      "XPath 1.0 §4.1",
      "/survey/item[position() = 2]/label",
      ExpectedResult.Str("second"),
    ),
    fnRow(
      "position",
      "ODK XForms §6.4",
      "position(..)",
      ExpectedResult.Num(2.0),
      contextPath = "/survey/item[2]/label",
    ),
    fnRow("last", "XPath 1.0 §4.1", "/survey/item[last()]/label", ExpectedResult.Str("third")),
    fnRow(
      "instance",
      "ODK XForms §6.4",
      "instance('cities')/root/item[code='GVA']/name",
      ExpectedResult.Str("Geneva"),
    ),
    fnRow(
      "current",
      "ODK XForms §6.4",
      "instance('cities')/root/item[code = current()]/name",
      ExpectedResult.Str("Zurich"),
      contextPath = "/survey/city_code",
    ),
    fnRow(
      "randomize",
      "ODK XForms §6.4",
      "count(randomize(/survey/item, 7))",
      ExpectedResult.Num(3.0),
    ),
    fnRow("today", "ODK XForms §6.5", "today()", ExpectedResult.Str("2026-09-17")),
    fnRow(
      "now",
      "ODK XForms §6.5",
      "format-date-time(now(), '%Y-%m-%dT%H:%M:%S')",
      ExpectedResult.Str("2026-09-17T00:00:00"),
    ),
    fnRow("date", "ODK XForms §6.5", "date('2026-09-17')", ExpectedResult.Str("2026-09-17")),
    fnRow(
      "date",
      "ODK XForms §6.5",
      "date('not-a-date')",
      ExpectedResult.Str(""),
      divergence = "Returns empty string on unparsable input instead of throwing.",
    ),
    fnRow(
      "date-time",
      "ODK XForms §6.5",
      "decimal-date-time(date-time('2026-09-17T12:00:00Z'))",
      ExpectedResult.Num(FIXED_EPOCH_DAY + 0.5),
    ),
    fnRow(
      "decimal-date-time",
      "ODK XForms §6.5",
      "decimal-date-time('2026-09-17T06:00:00Z')",
      ExpectedResult.Num(FIXED_EPOCH_DAY + 0.25),
    ),
    fnRow("decimal-time", "ODK XForms §6.5", "decimal-time('12:00:00')", ExpectedResult.Num(0.5)),
    fnRow(
      "format-date",
      "ODK XForms §6.5",
      "format-date('2026-09-17', '%Y/%m/%d')",
      ExpectedResult.Str("2026/09/17"),
    ),
    fnRow(
      "format-date-time",
      "ODK XForms §6.5",
      "format-date-time('2026-09-17T08:30:00Z', '%H:%M')",
      ExpectedResult.Str("08:30"),
    ),
    fnRow(
      "selected",
      "ODK XForms §6.2",
      "selected(/survey/crops, 'cocoa')",
      ExpectedResult.Bool(true),
    ),
    fnRow(
      "selected",
      "ODK XForms §6.2",
      "selected('', '')",
      ExpectedResult.Bool(true),
      divergence = "String split of empty string produces [''], matching JavaRosa split behavior.",
    ),
    fnRow(
      "selected-at",
      "ODK XForms §6.2",
      "selected-at(/survey/crops, 0)",
      ExpectedResult.Str("coffee"),
    ),
    fnRow(
      "count-selected",
      "ODK XForms §6.2",
      "count-selected(/survey/crops)",
      ExpectedResult.Num(2.0),
    ),
    fnRow(
      "area",
      "ODK XForms §6.6",
      "area(/survey/square)",
      ExpectedResult.Check("positive area (~1.24e10 m^2)") {
        it.toNumber() > 1.2e10 && it.toNumber() < 1.3e10
      },
    ),
    fnRow(
      "distance",
      "ODK XForms §6.6",
      "distance(/survey/pt_a, /survey/pt_b)",
      ExpectedResult.Num(111_319.49, tolerance = 1.0),
      divergence = "Extended beyond 1-arg path form to also accept 2+ point arguments.",
    ),
    fnRow(
      "geofence",
      "Collect One ext",
      "geofence(/survey/pt_in, /survey/square)",
      ExpectedResult.Bool(true),
    ),
    fnRow(
      "intersects",
      "Collect One ext",
      "intersects(/survey/square)",
      ExpectedResult.Bool(false),
    ),
  )

private val OPERATOR_AND_COERCION_ROWS =
  listOf(
    opRow("XPath 1.0 §3.5", "10 div 4", ExpectedResult.Num(2.5)),
    opRow("XPath 1.0 §3.5", "-5 mod 2", ExpectedResult.Num(-1.0)),
    opRow("XPath 1.0 §3.5", "0 div 0", ExpectedResult.NaN),
    opRow(
      "XPath 1.0 §3.4",
      "/survey/flag_false = true()",
      ExpectedResult.Bool(true),
      divergence =
        "Follows strict XPath §3.4 node-set existence when comparing node-set to boolean.",
    ),
    opRow(
      "ODK XForms / JavaRosa",
      "/survey/flag_false = 'false'",
      ExpectedResult.Bool(true),
      divergence =
        "Typed boolean compared to string compares lexically instead of coercing string to boolean.",
    ),
    opRow("XPath 1.0 §3.3", "count(/survey/item[1] | /survey/item[1])", ExpectedResult.Num(1.0)),
    opRow(
      "XPath 1.0 §2.4",
      "preceding-sibling::item[1]/label",
      ExpectedResult.Str("second"),
      contextPath = "/survey/item[3]",
    ),
  )

private val ALL_CONFORMANCE_ROWS: List<ConformanceRow> =
  CONTROL_FLOW_ROWS +
    STRING_ROWS +
    CRYPTO_AND_LOOKUP_ROWS +
    BOOLEAN_ROWS +
    NUMERIC_ROWS +
    NODESET_DATE_SELECT_GEO_ROWS +
    OPERATOR_AND_COERCION_ROWS

/**
 * Spec-indexed conformance table test for every registered W3C XPath 1.0, ODK XForms, and Collect
 * One extension function, plus compile-time function name and arity validation.
 */
class XPathConformanceTableTest {

  private fun buildContext(contextPath: String? = null): EvaluationContext {
    val record =
      buildRecordInstance(formId = "survey") {
        string("name", "Ada")
        string("blank", "")
        bool("flag_false", false)
        string("city_code", "ZRH")
        multiSelect("crops", "coffee", "cocoa")
        geopoint("pt_a", 0.0, 0.0)
        geopoint("pt_b", 0.0, 1.0)
        geopoint("pt_in", 0.5, 0.5)
        geoshape(
          "square",
          GeoPoint(latitude = 0.0, longitude = 0.0),
          GeoPoint(latitude = 0.0, longitude = 1.0),
          GeoPoint(latitude = 1.0, longitude = 1.0),
          GeoPoint(latitude = 1.0, longitude = 0.0),
          GeoPoint(latitude = 0.0, longitude = 0.0),
        )
        repeat("item") {
          item {
            string("label", "first")
            string("code", "A")
            int32("score", 10)
          }
          item {
            string("label", "second")
            string("code", "B")
            int32("score", 20)
          }
          item {
            string("label", "third")
            string("code", "")
            string("score", "")
          }
        }
      }
    val formDef =
      buildTestFormDef(
        formId = "survey",
        secondaryInstances =
          listOf(
            SecondaryInstance(
              id = "cities",
              rows =
                listOf(
                  secondaryInstanceRow("code" to "ZRH", "name" to "Zurich"),
                  secondaryInstanceRow("code" to "GVA", "name" to "Geneva"),
                ),
            )
          ),
        translations = mapOf("English" to mapOf("greeting" to "Hello", "cocoa_lbl" to "Cacao")),
        choicesByFieldRef =
          mapOf("/survey/crops" to listOf("coffee" to "Coffee", "cocoa" to "itext:cocoa_lbl")),
      )
    return EvaluationContext.fromRecordInstance(
      recordInstance = record,
      formDef = formDef,
      contextPath = contextPath,
      activeLanguage = "English",
      clockEpochMillis = { FIXED_CLOCK_EPOCH_MILLIS },
      utcOffsetMillis = { 0L },
      randomSeed = 12345L,
    )
  }

  @Test
  fun conformanceTable_coversEveryRegisteredFunction() {
    val covered = ALL_CONFORMANCE_ROWS.mapNotNull { it.functionName }.toSet()
    assertEquals(XPathFunctionRegistry.registeredFunctionNames, covered)
  }

  @Test
  fun conformanceTable_allRowsEvaluateAsSpecified() {
    for (row in ALL_CONFORMANCE_ROWS) {
      val ctx = buildContext(row.contextPath)
      val actual = XPathEngine.evaluate(row.expression, ctx)
      val label = "${row.specRef} [${row.expression}]"
      when (val exp = row.expected) {
        is ExpectedResult.Bool -> assertEquals(exp.value, actual.toBoolean(), label)
        is ExpectedResult.Str -> assertEquals(exp.value, actual.toXPathString(), label)
        is ExpectedResult.Num -> {
          val diff = abs(actual.toNumber() - exp.value)
          assertTrue(
            diff <= exp.tolerance,
            "$label: expected ${exp.value}, got ${actual.toNumber()}",
          )
        }
        ExpectedResult.NaN ->
          assertTrue(actual.toNumber().isNaN(), "$label: expected NaN, got $actual")
        is ExpectedResult.Check ->
          assertTrue(exp.predicate(actual), "$label: failed '${exp.description}' for $actual")
      }
    }
  }

  @Test
  fun validator_acceptsAllConformanceExpressionsExceptIntentionalLazyStub() {
    for (row in ALL_CONFORMANCE_ROWS) {
      if (row.expression.contains("unknown_lazy_branch")) continue
      val issues = XPathEngine.compile(row.expression).validateFunctions()
      assertEquals(emptyList(), issues, "Unexpected issues for [${row.expression}]")
    }
  }

  @Test
  fun validator_reportsUnknownFunctionsAcrossAstPositions() {
    val expr =
      "outer_custom(1) + /survey/item[pred_custom(.)]/score + instance('cities')[filt_custom()]"
    val issues = XPathEngine.compile(expr).validateFunctions()
    assertEquals(
      listOf(
        XPathFunctionIssue.UnknownFunction("outer_custom", 1),
        XPathFunctionIssue.UnknownFunction("pred_custom", 1),
        XPathFunctionIssue.UnknownFunction("filt_custom", 0),
      ),
      issues,
    )
  }

  @Test
  fun validator_reportsInvalidArityAndMatchesRuntimeFailures() {
    val badCalls =
      listOf(
        "true(1)" to "0",
        "not()" to "1",
        "not(1, 2)" to "1",
        "substring('abc')" to "2..3",
        "substring('abc', 1, 2, 3)" to "2..3",
        "join()" to "at least 1",
        "coalesce()" to "at least 1",
        "if(true(), 1)" to "3",
        "once()" to "1",
        "indexed-repeat(/survey/item, /survey/item)" to "odd count >= 3",
        "indexed-repeat(/survey/item, /survey/item, 1, /survey/item)" to "odd count >= 3",
      )
    val ctx = buildContext()
    for ((expr, expectedArity) in badCalls) {
      val compiled = XPathEngine.compile(expr)
      val issues = compiled.validateFunctions()
      assertEquals(1, issues.size, "Expected 1 arity issue for [$expr], got $issues")
      val issue = assertIs<XPathFunctionIssue.InvalidArity>(issues.single())
      assertEquals(expectedArity, issue.expected, "Arity message for [$expr]")
      assertFailsWith<XPathEvaluationException>("Runtime should reject [$expr]") {
        compiled.evaluate(ctx)
      }
    }
  }
}
