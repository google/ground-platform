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
package org.openforis.collectone.v2.core.forms.serialization

import openforis.collectone.v1.forms.ChoiceItem
import openforis.collectone.v1.forms.ControlDef
import openforis.collectone.v1.forms.ControlType
import openforis.collectone.v1.forms.GeoConfig
import openforis.collectone.v1.forms.GroupDef
import openforis.collectone.v1.forms.IntentConfig
import openforis.collectone.v1.forms.ItemsetDef
import openforis.collectone.v1.forms.LabelDef
import openforis.collectone.v1.forms.OutputFragment
import openforis.collectone.v1.forms.RangeConfig
import openforis.collectone.v1.forms.RepeatDef
import openforis.collectone.v1.forms.ViewComponent
import openforis.collectone.v1.forms.ViewDef
import org.openforis.collectone.v2.core.forms.serialization.xml.XmlElement
import org.openforis.collectone.v2.core.forms.serialization.xml.XmlText

/**
 * Parses the `<h:body>` of an XForms document into the view tree: groups, repeats, controls, their
 * labels, and itemsets.
 */
internal object XFormsBodyParser {
  internal fun parseViewDef(
    bodyEl: XmlElement,
    rootName: String,
    bindIdToNodeset: Map<String, String>,
    repeatPaths: MutableSet<String>,
    selectOnePaths: MutableSet<String>,
    selectMultiplePaths: MutableSet<String>,
  ): ViewDef {
    val components =
      parseViewComponents(
        containerEl = bodyEl,
        rootName = rootName,
        enclosingPath = "",
        bindIdToNodeset = bindIdToNodeset,
        repeatPaths = repeatPaths,
        selectOnePaths = selectOnePaths,
        selectMultiplePaths = selectMultiplePaths,
      )
    return ViewDef(components = components)
  }

  private fun parseViewComponents(
    containerEl: XmlElement,
    rootName: String,
    enclosingPath: String,
    bindIdToNodeset: Map<String, String>,
    repeatPaths: MutableSet<String>,
    selectOnePaths: MutableSet<String>,
    selectMultiplePaths: MutableSet<String>,
  ): List<ViewComponent> = buildList {
    for (child in containerEl.childElements) {
      when (child.localName) {
        "group" -> {
          // Check if this is a wrapper group around a single <repeat> (standard XForms repeat
          // idiom)
          val directRepeat = child.firstChildNamed("repeat")
          val nonLabelChildren =
            child.childElements.filter { it.localName != "label" && it.localName != "hint" }
          if (
            directRepeat != null &&
              nonLabelChildren.size == 1 &&
              nonLabelChildren.first() === directRepeat
          ) {
            val groupLabel = child.firstChildNamed("label")?.let { parseLabelDef(it) }
            val wrapperRef =
              child.attr("ref")
                ?: child.attr("nodeset")
                ?: child.attr("bind")?.let { bindIdToNodeset[it] }
                ?: ""
            val repeatDef =
              parseRepeatDef(
                repeatEl = directRepeat,
                wrapperLabel = groupLabel,
                wrapperAppearance = child.attr("appearance") ?: "",
                wrapperRef = wrapperRef,
                rootName = rootName,
                enclosingPath = enclosingPath,
                bindIdToNodeset = bindIdToNodeset,
                repeatPaths = repeatPaths,
                selectOnePaths = selectOnePaths,
                selectMultiplePaths = selectMultiplePaths,
              )
            add(ViewComponent(repeat = repeatDef))
          } else {
            val groupDef =
              parseGroupDef(
                groupEl = child,
                rootName = rootName,
                enclosingPath = enclosingPath,
                bindIdToNodeset = bindIdToNodeset,
                repeatPaths = repeatPaths,
                selectOnePaths = selectOnePaths,
                selectMultiplePaths = selectMultiplePaths,
              )
            add(ViewComponent(group = groupDef))
          }
        }
        "repeat" -> {
          val repeatDef =
            parseRepeatDef(
              repeatEl = child,
              wrapperLabel = null,
              wrapperAppearance = "",
              wrapperRef = "",
              rootName = rootName,
              enclosingPath = enclosingPath,
              bindIdToNodeset = bindIdToNodeset,
              repeatPaths = repeatPaths,
              selectOnePaths = selectOnePaths,
              selectMultiplePaths = selectMultiplePaths,
            )
          add(ViewComponent(repeat = repeatDef))
        }
        "input",
        "select1",
        "select",
        "rank",
        "range",
        "upload",
        "trigger" -> {
          val controlDef =
            parseControlDef(
              controlEl = child,
              rootName = rootName,
              enclosingPath = enclosingPath,
              bindIdToNodeset = bindIdToNodeset,
              selectOnePaths = selectOnePaths,
              selectMultiplePaths = selectMultiplePaths,
            )
          add(ViewComponent(control = controlDef))
        }
      }
    }
  }

  private fun parseGroupDef(
    groupEl: XmlElement,
    rootName: String,
    enclosingPath: String,
    bindIdToNodeset: Map<String, String>,
    repeatPaths: MutableSet<String>,
    selectOnePaths: MutableSet<String>,
    selectMultiplePaths: MutableSet<String>,
  ): GroupDef {
    val rawRef =
      groupEl.attr("ref")
        ?: groupEl.attr("nodeset")
        ?: groupEl.attr("bind")?.let { bindIdToNodeset[it] }
        ?: ""
    val fullPath = XFormsParseRules.resolveNodeFullPath(rawRef, rootName, enclosingPath)
    val relativeRef = XFormsParseRules.relativizePath(fullPath, enclosingPath)
    val nextEnclosingPath = if (fullPath.isNotEmpty()) fullPath else enclosingPath

    val label = groupEl.firstChildNamed("label")?.let { parseLabelDef(it) }
    val appearance = groupEl.attr("appearance") ?: ""
    val intentStr = groupEl.attr("intent") ?: ""
    val intentConfig = if (intentStr.isNotEmpty()) parseIntentString(intentStr) else null

    val children =
      parseViewComponents(
        containerEl = groupEl,
        rootName = rootName,
        enclosingPath = nextEnclosingPath,
        bindIdToNodeset = bindIdToNodeset,
        repeatPaths = repeatPaths,
        selectOnePaths = selectOnePaths,
        selectMultiplePaths = selectMultiplePaths,
      )

    return GroupDef(
      field_ref = relativeRef,
      label = label,
      appearance = appearance,
      intent = intentConfig,
      components = children,
    )
  }

  private fun parseRepeatDef(
    repeatEl: XmlElement,
    wrapperLabel: LabelDef?,
    wrapperAppearance: String,
    wrapperRef: String,
    rootName: String,
    enclosingPath: String,
    bindIdToNodeset: Map<String, String>,
    repeatPaths: MutableSet<String>,
    selectOnePaths: MutableSet<String>,
    selectMultiplePaths: MutableSet<String>,
  ): RepeatDef {
    val rawNodeset =
      repeatEl.attr("nodeset")
        ?: repeatEl.attr("ref")
        ?: repeatEl.attr("bind")?.let { bindIdToNodeset[it] }
        ?: wrapperRef
    val fullPath = XFormsParseRules.resolveNodeFullPath(rawNodeset, rootName, enclosingPath)
    if (fullPath.isNotEmpty()) {
      repeatPaths.add(fullPath)
    }
    val relativeRef = XFormsParseRules.relativizePath(fullPath, enclosingPath)
    val nextEnclosingPath = if (fullPath.isNotEmpty()) fullPath else enclosingPath

    val label = repeatEl.firstChildNamed("label")?.let { parseLabelDef(it) } ?: wrapperLabel
    val appearance = repeatEl.attr("appearance") ?: wrapperAppearance
    val countExpr = repeatEl.attr("count") ?: repeatEl.attr("jr:count") ?: ""
    val noAddRemove =
      XFormsParseRules.parseBoolExpr(
        repeatEl.attr("noAddRemove") ?: repeatEl.attr("jr:noAddRemove")
      )

    val actions =
      repeatEl.childElements
        .filter { it.localName == "setvalue" || it.localName == "setgeopoint" }
        .map {
          XFormsModelParser.parseActionDef(
            actionEl = it,
            rootName = rootName,
            enclosingPath = nextEnclosingPath,
            bindIdToNodeset = bindIdToNodeset,
          )
        }

    val children =
      parseViewComponents(
        containerEl = repeatEl,
        rootName = rootName,
        enclosingPath = nextEnclosingPath,
        bindIdToNodeset = bindIdToNodeset,
        repeatPaths = repeatPaths,
        selectOnePaths = selectOnePaths,
        selectMultiplePaths = selectMultiplePaths,
      )

    return RepeatDef(
      field_ref = relativeRef,
      label = label,
      appearance = appearance,
      count_expression = countExpr,
      no_add_remove = noAddRemove,
      components = children,
      actions = actions,
    )
  }

  private fun parseControlDef(
    controlEl: XmlElement,
    rootName: String,
    enclosingPath: String,
    bindIdToNodeset: Map<String, String>,
    selectOnePaths: MutableSet<String>,
    selectMultiplePaths: MutableSet<String>,
  ): ControlDef {
    val rawRef =
      controlEl.attr("ref")
        ?: controlEl.attr("nodeset")
        ?: controlEl.attr("bind")?.let { bindIdToNodeset[it] }
        ?: ""
    val fullPath = XFormsParseRules.resolveNodeFullPath(rawRef, rootName, enclosingPath)
    val relativeRef = XFormsParseRules.relativizePath(fullPath, enclosingPath)

    val controlType =
      when (controlEl.localName) {
        "input" -> ControlType.CONTROL_INPUT
        "select1" -> {
          if (fullPath.isNotEmpty()) selectOnePaths.add(fullPath)
          ControlType.CONTROL_SELECT_ONE
        }
        "select" -> {
          if (fullPath.isNotEmpty()) selectMultiplePaths.add(fullPath)
          ControlType.CONTROL_SELECT_MULTIPLE
        }
        "rank" -> {
          if (fullPath.isNotEmpty()) selectMultiplePaths.add(fullPath)
          ControlType.CONTROL_RANK
        }
        "range" -> ControlType.CONTROL_RANGE
        "upload" -> ControlType.CONTROL_UPLOAD
        "trigger" -> ControlType.CONTROL_TRIGGER
        else -> ControlType.CONTROL_TYPE_UNSPECIFIED
      }

    val label = controlEl.firstChildNamed("label")?.let { parseLabelDef(it) }
    val hint = controlEl.firstChildNamed("hint")?.let { parseLabelDef(it) }
    val appearance = controlEl.attr("appearance") ?: ""
    val mediaType = controlEl.attr("mediatype") ?: ""

    // Choices (<item>)
    val choices =
      controlEl.childrenNamed("item").map { itemEl ->
        val itemLabel = itemEl.firstChildNamed("label")?.let { parseLabelDef(it) }
        val itemVal = itemEl.firstChildNamed("value")?.textContent?.trim() ?: ""
        ChoiceItem(value_ = itemVal, label = itemLabel)
      }

    // Dynamic Itemset (<itemset>)
    val itemsetEl = controlEl.firstChildNamed("itemset")
    val itemset = itemsetEl?.let { parseItemsetDef(it) }

    // Range configuration
    val rangeConfig =
      if (controlType == ControlType.CONTROL_RANGE) {
        RangeConfig(
          start = controlEl.attr("start")?.toDoubleOrNull() ?: 0.0,
          end = controlEl.attr("end")?.toDoubleOrNull() ?: 0.0,
          step = controlEl.attr("step")?.toDoubleOrNull() ?: 0.0,
          tick_interval =
            (controlEl.attr("tick-interval") ?: controlEl.attr("odk:tick-interval"))
              ?.toDoubleOrNull() ?: 0.0,
        )
      } else {
        null
      }

    // Geo configuration
    val accThresh = controlEl.attr("accuracyThreshold")?.toDoubleOrNull()
    val warnThresh = controlEl.attr("unacceptableAccuracyThreshold")?.toDoubleOrNull()
    val allowMock = controlEl.attr("allowMockAccuracy")
    val geoConfig =
      if (accThresh != null || warnThresh != null || allowMock != null) {
        GeoConfig(
          accuracy_threshold_meters = accThresh ?: 0.0,
          warning_threshold_meters = warnThresh ?: 0.0,
          allow_mock_accuracy = XFormsParseRules.parseBoolAttr(allowMock),
        )
      } else {
        null
      }

    // Intent configuration
    val intentStr = controlEl.attr("intent") ?: ""
    val intentConfig = if (intentStr.isNotEmpty()) parseIntentString(intentStr) else null

    // Control-level nested actions
    val actions =
      controlEl.childElements
        .filter { it.localName == "setvalue" || it.localName == "setgeopoint" }
        .map {
          XFormsModelParser.parseActionDef(
            actionEl = it,
            rootName = rootName,
            enclosingPath = enclosingPath,
            bindIdToNodeset = bindIdToNodeset,
          )
        }

    return ControlDef(
      field_ref = relativeRef,
      type = controlType,
      label = label,
      hint = hint,
      appearance = appearance,
      choices = choices,
      itemset = itemset,
      range_config = rangeConfig,
      media_type = mediaType,
      intent = intentConfig,
      actions = actions,
      geo_config = geoConfig,
    )
  }

  private fun parseLabelDef(labelEl: XmlElement): LabelDef {
    val refAttr = labelEl.attr("ref") ?: ""
    val textId =
      if (refAttr.startsWith("jr:itext(")) {
        refAttr.substringAfter("jr:itext(").substringBeforeLast(")").trim('\'', '"', ' ')
      } else {
        ""
      }

    val outputs = mutableListOf<OutputFragment>()
    val textBuilder = StringBuilder()

    for (child in labelEl.children) {
      when (child) {
        is XmlText -> textBuilder.append(child.text)
        is XmlElement -> {
          if (child.localName == "output") {
            val rawExpr = child.attr("value") ?: ""
            val placeholder = "{${outputs.size}}"
            textBuilder.append(placeholder)
            outputs.add(OutputFragment(placeholder_id = placeholder, value_expression = rawExpr))
          } else {
            textBuilder.append(child.textContent)
          }
        }
      }
    }

    return LabelDef(text = textBuilder.toString().trim(), text_id = textId, outputs = outputs)
  }

  private fun parseItemsetDef(itemsetEl: XmlElement): ItemsetDef {
    val rawNodeset = itemsetEl.attr("nodeset") ?: ""
    val isRandomize = rawNodeset.startsWith("randomize(") && rawNodeset.endsWith(")")
    val unwrapped =
      if (isRandomize) {
        rawNodeset.substring(10, rawNodeset.length - 1).trim()
      } else {
        rawNodeset
      }
    val commaIdx = if (isRandomize) findTopLevelComma(unwrapped) else -1
    val nodeset = if (commaIdx != -1) unwrapped.substring(0, commaIdx).trim() else unwrapped
    val seedExpr = if (commaIdx != -1) unwrapped.substring(commaIdx + 1).trim() else ""

    val instanceId = extractInstanceId(nodeset)
    val nodesetPath = extractInstanceNodesetPath(nodeset)
    val bracketStart = nodeset.indexOf('[')
    val bracketEnd = nodeset.lastIndexOf(']')
    val filter =
      if (bracketStart != -1 && bracketEnd > bracketStart) {
        nodeset.substring(bracketStart + 1, bracketEnd).trim()
      } else {
        ""
      }

    val valueRef = itemsetEl.firstChildNamed("value")?.attr("ref") ?: ""
    val labelRef = itemsetEl.firstChildNamed("label")?.attr("ref") ?: ""

    return ItemsetDef(
      instance_id = instanceId,
      nodeset_filter = filter,
      value_ref = valueRef,
      label_ref = labelRef,
      randomize = isRandomize,
      random_seed_expression = seedExpr,
      nodeset_path = nodesetPath,
    )
  }

  private fun extractInstanceId(nodeset: String): String {
    val instStart = nodeset.indexOf("instance(")
    if (instStart == -1) return ""
    val quoteStart = nodeset.indexOfAny(charArrayOf('\'', '"'), instStart + 9)
    if (quoteStart == -1) return ""
    val quoteChar = nodeset[quoteStart]
    val quoteEnd = nodeset.indexOf(quoteChar, quoteStart + 1)
    if (quoteEnd == -1) return ""
    return nodeset.substring(quoteStart + 1, quoteEnd)
  }

  private fun extractInstanceNodesetPath(nodeset: String): String {
    val instStart = nodeset.indexOf("instance(")
    if (instStart == -1) return ""
    val closeParen = nodeset.indexOf(')', instStart + 9)
    if (closeParen == -1) return ""
    val afterInstance = nodeset.substring(closeParen + 1).trim()
    val bracketStart = afterInstance.indexOf('[')
    val rawPath =
      if (bracketStart != -1) {
        afterInstance.substring(0, bracketStart).trim()
      } else {
        afterInstance
      }
    val cleaned = rawPath.removePrefix("/").removeSuffix("/")
    return if (cleaned == "root/item" || cleaned.isEmpty()) "" else cleaned
  }

  private fun findTopLevelComma(input: String): Int {
    var bracketDepth = 0
    var parenDepth = 0
    var inQuote: Char? = null
    for (i in input.indices) {
      val c = input[i]
      if (inQuote != null) {
        if (c == inQuote) inQuote = null
      } else {
        when (c) {
          '\'',
          '"' -> inQuote = c
          '[' -> bracketDepth++
          ']' -> bracketDepth--
          '(' -> parenDepth++
          ')' -> parenDepth--
          ',' -> if (bracketDepth == 0 && parenDepth == 0) return i
        }
      }
    }
    return -1
  }

  private fun parseIntentString(intentStr: String): IntentConfig {
    val parenStart = intentStr.indexOf('(')
    val parenEnd = intentStr.lastIndexOf(')')
    if (parenStart == -1 || parenEnd <= parenStart) {
      return IntentConfig(intent_uri = intentStr.trim())
    }
    val uri = intentStr.substring(0, parenStart).trim()
    val paramsPart = intentStr.substring(parenStart + 1, parenEnd)
    val params = buildMap {
      for (pair in paramsPart.split(',')) {
        val eqIdx = pair.indexOf('=')
        if (eqIdx != -1) {
          put(pair.substring(0, eqIdx).trim(), pair.substring(eqIdx + 1).trim())
        }
      }
    }
    return IntentConfig(intent_uri = uri, parameters = params)
  }
}
