/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openforis.collectone.core.mutation

import com.squareup.wire.AnyMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import okio.ByteString.Companion.encodeUtf8
import org.openforis.collectone.proto.forms.ActionDef
import org.openforis.collectone.proto.forms.ActionType
import org.openforis.collectone.proto.forms.AuditConfig
import org.openforis.collectone.proto.forms.ChoiceItem
import org.openforis.collectone.proto.forms.ControlDef
import org.openforis.collectone.proto.forms.ControlType
import org.openforis.collectone.proto.forms.DataType
import org.openforis.collectone.proto.forms.EntityDeclaration
import org.openforis.collectone.proto.forms.EntityPropertyMapping
import org.openforis.collectone.proto.forms.EventType
import org.openforis.collectone.proto.forms.FieldBinding
import org.openforis.collectone.proto.forms.FieldDefinition
import org.openforis.collectone.proto.forms.ForeignAttribute
import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.proto.forms.GeoConfig
import org.openforis.collectone.proto.forms.GroupDef
import org.openforis.collectone.proto.forms.IntentConfig
import org.openforis.collectone.proto.forms.ItemsetDef
import org.openforis.collectone.proto.forms.LabelDef
import org.openforis.collectone.proto.forms.LanguageTranslation
import org.openforis.collectone.proto.forms.LocalizedString
import org.openforis.collectone.proto.forms.ModelDef
import org.openforis.collectone.proto.forms.PreloadType
import org.openforis.collectone.proto.forms.PrimaryInstance
import org.openforis.collectone.proto.forms.RangeConfig
import org.openforis.collectone.proto.forms.RecordNode
import org.openforis.collectone.proto.forms.RecordSchema
import org.openforis.collectone.proto.forms.RepeatDef
import org.openforis.collectone.proto.forms.SecondaryInstance
import org.openforis.collectone.proto.forms.SubmissionConfig
import org.openforis.collectone.proto.forms.TranslationCatalog
import org.openforis.collectone.proto.forms.ViewComponent
import org.openforis.collectone.proto.forms.ViewDef

private fun ext(tag: String) =
  AnyMessage(typeUrl = "type.googleapis.com/example.$tag", value = tag.encodeUtf8())

private fun str(value: String) = LocalizedString(value_ = value)

private fun choice(value: String, label: String, id: String = "", sortOrder: Int = 0) =
  ChoiceItem(id = id, value_ = value, label = LabelDef(text = label), sort_order = sortOrder)

private fun ctrl(
  ref: String,
  id: String = "",
  sortOrder: Int = 0,
  type: ControlType = ControlType.CONTROL_INPUT,
  label: String? = null,
) =
  ViewComponent(
    id = id,
    sort_order = sortOrder,
    control = ControlDef(field_ref = ref, type = type, label = label?.let { LabelDef(text = it) }),
  )

private fun leafCtrl(ref: String) = ViewComponent(control = ControlDef(field_ref = ref))

private fun viewForm(vararg components: ViewComponent) =
  FormDef(view = ViewDef(components = components.toList()))

private fun modelForm(model: ModelDef) = FormDef(form_id = "f1", model = model)

private fun deleteModel(base: FormDef, del: ModelDef) =
  requireNotNull(FormDefMutations.applyFormDelete(base, FormDef(model = del)).model)

private fun deleteView(base: FormDef, vararg del: ViewComponent) =
  FormDefMutations.applyFormDelete(base, viewForm(*del)).view?.components.orEmpty()

private fun mergeView(base: FormDef, vararg up: ViewComponent) =
  FormDefMutations.mergeForm(base, viewForm(*up)).view?.components.orEmpty()

/** Unit tests for [FormDefMutations] across form scalars, model, view, and translation trees. */
class FormDefMutationsTest {

  @Test
  fun emptyMasks_areNoOps() {
    val base =
      FormDef(
        form_id = "f1",
        title = "Plot Visit",
        version = "1",
        default_language = "en",
        sort_order = 3,
        model = ModelDef(actions = listOf(ActionDef(id = "a1"))),
        view = ViewDef(components = listOf(ctrl("q1"))),
      )

    assertEquals(base, FormDefMutations.applyFormDelete(base, FormDef()))
    assertEquals(base, FormDefMutations.mergeForm(base, FormDef()))
  }

  @Test
  fun mergeForm_updatesSetScalarsAndExtensions_preservesUnset() {
    val base =
      FormDef(
        form_id = "f1",
        title = "Initial",
        version = "1",
        default_language = "en",
        sort_order = 4,
        custom_extensions = listOf(ext("old")),
      )

    assertEquals(
      base.copy(title = "Renamed"),
      FormDefMutations.mergeForm(base, FormDef(title = "Renamed")),
    )

    val full =
      FormDefMutations.mergeForm(
        base,
        FormDef(
          form_id = "f2",
          title = "Updated",
          version = "2",
          default_language = "fr",
          sort_order = 9,
          custom_extensions = listOf(ext("new")),
          model = ModelDef(submission = SubmissionConfig(method = "POST")),
          view = ViewDef(components = listOf(ctrl("q1"))),
        ),
      )

    assertEquals("f2", full.form_id)
    assertEquals("Updated", full.title)
    assertEquals("2", full.version)
    assertEquals("fr", full.default_language)
    assertEquals(9, full.sort_order)
    assertEquals(listOf(ext("new")), full.custom_extensions)
    assertEquals(SubmissionConfig(method = "POST"), full.model?.submission)
    assertEquals(listOf("q1"), full.view?.components?.map { it.control?.field_ref })
  }

  @Test
  fun applyFormDelete_clearsScalarsWholeSubtreesAndKeepsNulls() {
    val base =
      FormDef(
        form_id = "f1",
        title = "Plot",
        version = "2",
        default_language = "es",
        model = ModelDef(actions = listOf(ActionDef(id = "a1"))),
        view = ViewDef(components = listOf(ctrl("q1"))),
      )

    val clearedScalars =
      FormDefMutations.applyFormDelete(base, FormDef(title = "_", default_language = "_"))
    assertEquals("", clearedScalars.title)
    assertEquals("2", clearedScalars.version)
    assertEquals("", clearedScalars.default_language)
    assertEquals(base.model, clearedScalars.model)

    val clearedTrees =
      FormDefMutations.applyFormDelete(
        base,
        FormDef(version = "_", model = ModelDef(), view = ViewDef()),
      )
    assertEquals("", clearedTrees.version)
    assertNull(clearedTrees.model)
    assertNull(clearedTrees.view)

    val onNull =
      FormDefMutations.applyFormDelete(
        FormDef(form_id = "f1"),
        FormDef(
          model = ModelDef(primary_instance = PrimaryInstance()),
          view = ViewDef(listOf(leafCtrl("q1"))),
        ),
      )
    assertNull(onNull.model)
    assertNull(onNull.view)
  }

  @Test
  fun applyModelDelete_primaryInstanceWholeSchemaAndNestedFields() {
    val tree =
      FieldDefinition(
        name = "tree",
        id = "grp-tree",
        fields =
          listOf(
            FieldDefinition(name = "species", id = "f-species", type = DataType.TYPE_STRING),
            FieldDefinition(name = "dbh", type = DataType.TYPE_INT32),
          ),
      )
    val base =
      modelForm(
        ModelDef(
          primary_instance =
            PrimaryInstance(
              record_schema =
                RecordSchema(
                  name = "data",
                  fields = listOf(FieldDefinition(name = "plot_id"), tree),
                ),
              default_values = RecordNode(id = "defaults"),
            )
        )
      )

    val branchMask =
      PrimaryInstance(
        record_schema =
          RecordSchema(
            fields =
              listOf(
                FieldDefinition(name = "plot_id"),
                FieldDefinition(
                  id = "grp-tree",
                  fields = listOf(FieldDefinition(id = "f-species")),
                ),
              )
          ),
        default_values = RecordNode(),
      )
    val pi =
      requireNotNull(deleteModel(base, ModelDef(primary_instance = branchMask)).primary_instance)
    assertNull(pi.default_values)
    assertEquals(listOf("tree"), pi.record_schema?.fields?.map { it.name })
    assertEquals(listOf("dbh"), pi.record_schema?.fields?.single()?.fields?.map { it.name })

    val clearedSchema =
      deleteModel(
        base,
        ModelDef(primary_instance = PrimaryInstance(record_schema = RecordSchema())),
      )
    assertNull(clearedSchema.primary_instance?.record_schema)
    assertEquals(RecordNode(id = "defaults"), clearedSchema.primary_instance?.default_values)

    assertNull(deleteModel(base, ModelDef(primary_instance = PrimaryInstance())).primary_instance)
  }

  @Test
  fun applyModelDelete_secondaryInstancesLeafRemovesAndBranchPreserves() {
    val s1 = SecondaryInstance(id = "cities", uri = "jr://file-csv/cities.csv")
    val s2 = SecondaryInstance(id = "trees", uri = "jr://file-csv/trees.csv")
    val base = modelForm(ModelDef(secondary_instances = listOf(s1, s2)))

    val del =
      ModelDef(
        secondary_instances =
          listOf(SecondaryInstance(id = "cities"), SecondaryInstance(id = "trees", uri = "branch"))
      )
    assertEquals(listOf(s2), deleteModel(base, del).secondary_instances)
  }

  @Test
  fun applyModelDelete_bindingLeafAndBranchClearsAllAttributesAndForeignAttrs() {
    val full =
      FieldBinding(
        id = "b1",
        field_path = "/data/photo",
        type = DataType.TYPE_BINARY,
        read_only = true,
        relevant_expression = "true()",
        calculate_expression = "1+1",
        constraint_expression = ". > 0",
        required_expression = "true()",
        constraint_message = "bad",
        required_message = "needed",
        sms_tag = "ph",
        entity_saveto = "photo_prop",
        max_pixels = 1024,
        preload = PreloadType.PRELOAD_TIMESTAMP,
        preload_param = "start",
        read_only_expression = "false()",
        foreign_attributes =
          listOf(
            ForeignAttribute(id = "fa1", qualified_name = "c:one", value_ = "1"),
            ForeignAttribute(qualified_name = "c:two", value_ = "2"),
            ForeignAttribute(qualified_name = "c:keep", value_ = "3"),
          ),
      )
    val base =
      modelForm(
        ModelDef(bindings = listOf(full, FieldBinding(field_path = "/data/drop", read_only = true)))
      )
    val branch =
      FieldBinding(
        id = "b1",
        read_only = true,
        relevant_expression = "_",
        calculate_expression = "_",
        constraint_expression = "_",
        required_expression = "_",
        constraint_message = "_",
        required_message = "_",
        sms_tag = "_",
        entity_saveto = "_",
        max_pixels = 1,
        preload = PreloadType.PRELOAD_DATE,
        preload_param = "_",
        read_only_expression = "_",
        foreign_attributes =
          listOf(ForeignAttribute(id = "fa1"), ForeignAttribute(qualified_name = "c:two")),
      )

    val remaining =
      deleteModel(
          base,
          ModelDef(bindings = listOf(branch, FieldBinding(field_path = "/data/drop"))),
        )
        .bindings
        .single()
    assertEquals(
      FieldBinding(
        id = "b1",
        field_path = "/data/photo",
        type = DataType.TYPE_BINARY,
        foreign_attributes = listOf(ForeignAttribute(qualified_name = "c:keep", value_ = "3")),
      ),
      remaining,
    )
  }

  @Test
  fun applyModelDelete_actionsEntitiesAuditConfigSubmissionAndTranslations() {
    val aKeep = ActionDef(type = ActionType.ACTION_SET_VALUE, target_field = "/data/keep")
    val eTrees =
      EntityDeclaration(
        dataset = "trees",
        property_mappings =
          listOf(
            EntityPropertyMapping(
              id = "pm1",
              entity_property = "species",
              source_field_path = "/sp",
            ),
            EntityPropertyMapping(entity_property = "height", source_field_path = "/h"),
            EntityPropertyMapping(entity_property = "keep", source_field_path = "/k"),
          ),
      )
    val base =
      modelForm(
        ModelDef(
          actions =
            listOf(
              ActionDef(id = "a1", type = ActionType.ACTION_SET_VALUE, target_field = "/x"),
              ActionDef(type = ActionType.ACTION_SET_GEOPOINT, target_field = "/loc"),
              aKeep,
            ),
          entities = listOf(EntityDeclaration(id = "e1", dataset = "plots"), eTrees),
          audit_config = AuditConfig(enabled = true),
          submission = SubmissionConfig(action_url = "https://example.org/submit"),
          translations = TranslationCatalog(listOf(LanguageTranslation(language = "en"))),
        )
      )

    val model =
      deleteModel(
        base,
        ModelDef(
          actions =
            listOf(
              ActionDef(id = "a1"),
              ActionDef(type = ActionType.ACTION_SET_GEOPOINT, target_field = "/loc"),
            ),
          entities =
            listOf(
              EntityDeclaration(id = "e1", dataset = "plots"),
              EntityDeclaration(
                dataset = "trees",
                property_mappings =
                  listOf(
                    EntityPropertyMapping(id = "pm1"),
                    EntityPropertyMapping(entity_property = "height"),
                  ),
              ),
            ),
          audit_config = AuditConfig(),
          submission = SubmissionConfig(),
          translations = TranslationCatalog(),
        ),
      )

    assertEquals(listOf(aKeep), model.actions)
    assertEquals(
      listOf("keep"),
      model.entities.single().property_mappings.map { it.entity_property },
    )
    assertNull(model.audit_config)
    assertNull(model.submission)
    assertNull(model.translations)
  }

  @Test
  fun mergeModel_replacesScalarsAndSortsKeyedListsBySortOrder() {
    val base =
      modelForm(
        ModelDef(
          primary_instance = PrimaryInstance(message_type_name = "old.Msg"),
          secondary_instances =
            listOf(
              SecondaryInstance(id = "b", uri = "old-b", sort_order = 20),
              SecondaryInstance(id = "a", sort_order = 10),
            ),
          actions =
            listOf(ActionDef(id = "act2", sort_order = 2), ActionDef(id = "act1", sort_order = 1)),
          entities =
            listOf(EntityDeclaration(id = "e1", dataset = "trees", create_condition = "true()")),
          audit_config = AuditConfig(location_priority = "low"),
          submission = SubmissionConfig(method = "GET"),
          custom_extensions = listOf(ext("old")),
        )
      )
    val up =
      ModelDef(
        primary_instance = PrimaryInstance(message_type_name = "new.Msg"),
        secondary_instances =
          listOf(
            SecondaryInstance(id = "b", uri = "new-b", sort_order = 5),
            SecondaryInstance(id = "c", sort_order = 15),
          ),
        actions =
          listOf(
            ActionDef(id = "act3", sort_order = 0),
            ActionDef(id = "act2", target_field = "/b2", sort_order = 3),
          ),
        entities = listOf(EntityDeclaration(id = "e1", dataset = "trees")),
        translations = TranslationCatalog(listOf(LanguageTranslation(language = "en"))),
        audit_config = AuditConfig(location_priority = "high"),
        submission = SubmissionConfig(method = "POST"),
        custom_extensions = listOf(ext("new")),
      )

    val model = requireNotNull(FormDefMutations.mergeForm(base, FormDef(model = up)).model)
    assertEquals("new.Msg", model.primary_instance?.message_type_name)
    assertEquals(listOf("b", "a", "c"), model.secondary_instances.map { it.id })
    assertEquals("new-b", model.secondary_instances.first().uri)
    assertEquals(listOf("act3", "act1", "act2"), model.actions.map { it.id })
    assertEquals("/b2", model.actions.last().target_field)
    assertEquals("", model.entities.single().create_condition)
    assertEquals(listOf("en"), model.translations?.languages?.map { it.language })
    assertEquals("high", model.audit_config?.location_priority)
    assertEquals("POST", model.submission?.method)
    assertEquals(listOf(ext("new")), model.custom_extensions)
  }
}

/** Unit tests for [FormDefMutations] view component and translation catalog masks. */
class FormDefViewMutationsTest {

  @Test
  fun applyViewDelete_leafRemovesControlGroupRepeatAndEmptyComponent() {
    val base =
      viewForm(
        ctrl("q1"),
        ViewComponent(id = "g1", group = GroupDef(field_ref = "grp")),
        ViewComponent(repeat = RepeatDef(field_ref = "rep")),
        ViewComponent(id = "empty1"),
        ctrl("keep"),
      )

    val remaining =
      deleteView(
        base,
        leafCtrl("q1"),
        ViewComponent(id = "g1", group = GroupDef(field_ref = "grp")),
        ViewComponent(repeat = RepeatDef(field_ref = "rep")),
        ViewComponent(id = "empty1"),
        leafCtrl("missing"),
      )
    assertEquals(listOf("keep"), remaining.map { it.control?.field_ref })
  }

  @Test
  fun applyViewDelete_controlBranchClearsTargetedFieldsAndKeyedChoices() {
    val base =
      viewForm(
        ViewComponent(
          control =
            ControlDef(
              field_ref = "species",
              type = ControlType.CONTROL_SELECT_ONE,
              label = LabelDef(text = "Species"),
              hint = LabelDef(text = "Pick"),
              appearance = "minimal",
              choices =
                listOf(
                  choice("oak", "Oak", id = "c1"),
                  choice("pine", "Pine"),
                  choice("fir", "Fir"),
                ),
              itemset = ItemsetDef(instance_id = "trees"),
              range_config = RangeConfig(start = 0.0, end = 10.0),
              geo_config = GeoConfig(accuracy_threshold_meters = 5.0),
              media_type = "image/*",
            )
        )
      )
    val del =
      ViewComponent(
        control =
          ControlDef(
            field_ref = "species",
            label = LabelDef(),
            hint = LabelDef(),
            appearance = "_",
            choices = listOf(ChoiceItem(id = "c1"), ChoiceItem(value_ = "pine")),
            itemset = ItemsetDef(),
            range_config = RangeConfig(),
            geo_config = GeoConfig(),
          )
      )

    val updated = requireNotNull(deleteView(base, del).single().control)
    assertEquals(ControlType.CONTROL_SELECT_ONE, updated.type)
    assertNull(updated.label)
    assertNull(updated.hint)
    assertEquals("", updated.appearance)
    assertEquals(listOf("fir"), updated.choices.map { it.value_ })
    assertNull(updated.itemset)
    assertNull(updated.range_config)
    assertNull(updated.geo_config)
    assertEquals("image/*", updated.media_type)
  }

  @Test
  fun applyViewDelete_recursesNestedGroupAndRepeat_ignoresKindMismatch() {
    val rep =
      ViewComponent(
        repeat = RepeatDef(field_ref = "trees", components = listOf(ctrl("sp"), ctrl("dbh")))
      )
    val grp =
      ViewComponent(group = GroupDef(field_ref = "plot", components = listOf(ctrl("name"), rep)))
    val mismatched = ctrl("solo", id = "same-id", label = "Keep")
    val delGrp =
      ViewComponent(
        group =
          GroupDef(
            field_ref = "plot",
            components =
              listOf(
                ViewComponent(
                  repeat = RepeatDef(field_ref = "trees", components = listOf(leafCtrl("dbh")))
                )
              ),
          )
      )
    val delMismatch =
      ViewComponent(id = "same-id", group = GroupDef(field_ref = "solo", appearance = "field-list"))

    val result = deleteView(viewForm(grp, mismatched), delGrp, delMismatch)
    val updatedRepeat = result[0].group?.components?.get(1)?.repeat
    assertEquals(listOf("sp"), updatedRepeat?.components?.map { it.control?.field_ref })
    assertEquals(mismatched, result[1])
  }

  @Test
  fun mergeView_mergesAllControlFieldsAndSortsChoicesBySortOrder() {
    val base =
      viewForm(
        ViewComponent(
          id = "ctrl-1",
          sort_order = 2,
          control =
            ControlDef(
              field_ref = "old_ref",
              type = ControlType.CONTROL_SELECT_ONE,
              label = LabelDef(text = "Old"),
              choices = listOf(choice("b", "B", sortOrder = 20), choice("a", "A", sortOrder = 10)),
            ),
        )
      )
    val action =
      ActionDef(events = listOf(EventType.EVENT_VALUE_CHANGED), target_field = "/derived")
    val intent = IntentConfig(intent_uri = "example.intent.MEASURE")
    val up =
      ViewComponent(
        id = "ctrl-1",
        control =
          ControlDef(
            field_ref = "new_ref",
            type = ControlType.CONTROL_SELECT_MULTIPLE,
            hint = LabelDef(text = "Hint"),
            appearance = "quick",
            choices = listOf(choice("b", "B2", sortOrder = 5), choice("c", "C", sortOrder = 15)),
            itemset = ItemsetDef(instance_id = "items", value_ref = "id"),
            range_config = RangeConfig(start = 1.0, end = 5.0, step = 1.0),
            media_type = "audio/*",
            intent = intent,
            actions = listOf(action),
            geo_config = GeoConfig(warning_threshold_meters = 15.0),
            parent_question_key = "region",
          ),
      )

    val comp = mergeView(base, up).single()
    assertEquals("ctrl-1", comp.id)
    assertEquals(2, comp.sort_order)
    val c = requireNotNull(comp.control)
    assertEquals("new_ref", c.field_ref)
    assertEquals(ControlType.CONTROL_SELECT_MULTIPLE, c.type)
    assertEquals("Old", c.label?.text)
    assertEquals("Hint", c.hint?.text)
    assertEquals("quick", c.appearance)
    assertEquals(listOf("b", "a", "c"), c.choices.map { it.value_ })
    assertEquals("B2", c.choices.first().label?.text)
    assertEquals("items", c.itemset?.instance_id)
    assertEquals(5.0, c.range_config?.end)
    assertEquals("audio/*", c.media_type)
    assertEquals(intent, c.intent)
    assertEquals(listOf(action), c.actions)
    assertEquals(15.0, c.geo_config?.warning_threshold_meters)
    assertEquals("region", c.parent_question_key)
  }

  @Test
  fun mergeView_mergesGroupsAndRepeatsWithStickyNoAddRemove() {
    val gBase =
      ViewComponent(
        id = "g1",
        group =
          GroupDef(
            field_ref = "grp",
            label = LabelDef(text = "G"),
            components = listOf(ctrl("c1")),
          ),
      )
    val rBase =
      ViewComponent(
        id = "r1",
        repeat =
          RepeatDef(
            field_ref = "rep",
            label = LabelDef(text = "R"),
            components = listOf(ctrl("rc1")),
          ),
      )
    val rAction = ActionDef(events = listOf(EventType.EVENT_REPEAT_INSERT), target_field = "/i")
    val gUp =
      ViewComponent(
        id = "g1",
        group =
          GroupDef(
            appearance = "field-list",
            intent = IntentConfig("example.G"),
            components = listOf(ctrl("c2")),
          ),
      )
    val rUp =
      ViewComponent(
        id = "r1",
        repeat =
          RepeatDef(
            appearance = "table-list",
            count_expression = "3",
            no_add_remove = true,
            components = listOf(ctrl("rc2")),
            actions = listOf(rAction),
          ),
      )

    val merged = mergeView(viewForm(gBase, rBase), gUp, rUp)
    val grp = requireNotNull(merged[0].group)
    assertEquals("grp", grp.field_ref)
    assertEquals("G", grp.label?.text)
    assertEquals("field-list", grp.appearance)
    assertEquals("example.G", grp.intent?.intent_uri)
    assertEquals(listOf("c1", "c2"), grp.components.map { it.control?.field_ref })

    val rep = requireNotNull(merged[1].repeat)
    assertEquals("table-list", rep.appearance)
    assertEquals("3", rep.count_expression)
    assertTrue(rep.no_add_remove)
    assertEquals(listOf("rc1", "rc2"), rep.components.map { it.control?.field_ref })
    assertEquals(listOf(rAction), rep.actions)

    val afterEmpty =
      mergeView(viewForm(*merged.toTypedArray()), ViewComponent(id = "r1", repeat = RepeatDef()))
    assertTrue(requireNotNull(afterEmpty[1].repeat).no_add_remove)
  }

  @Test
  fun mergeView_replacesMismatchedKindAndHandlesSortOrder() {
    val swapped =
      mergeView(
          viewForm(ctrl("swap", id = "s1", sortOrder = 3)),
          ViewComponent(id = "s1", group = GroupDef(field_ref = "swap")),
        )
        .single()
    assertEquals("s1", swapped.id)
    assertEquals(3, swapped.sort_order)
    assertNull(swapped.control)
    assertEquals("swap", swapped.group?.field_ref)

    val unsorted = mergeView(viewForm(ctrl("z"), ctrl("a")), ctrl("m"))
    assertEquals(listOf("z", "a", "m"), unsorted.map { it.control?.field_ref })

    val sorted =
      mergeView(
        viewForm(*unsorted.toTypedArray()),
        ctrl("z", sortOrder = 30),
        ctrl("a", sortOrder = 10),
        ctrl("m", sortOrder = 20),
      )
    assertEquals(listOf("a", "m", "z"), sorted.map { it.control?.field_ref })
  }

  @Test
  fun translationCatalog_mergeAndDeleteLeafAndBranchAndSortOrder() {
    val base =
      TranslationCatalog(
        listOf(
          LanguageTranslation(
            language = "en",
            is_default = true,
            sort_order = 2,
            strings = mapOf("t" to str("T"), "h" to str("H")),
          ),
          LanguageTranslation(language = "fr", sort_order = 1, strings = mapOf("t" to str("Fr"))),
        )
      )
    val merged =
      FormDefMutations.mergeTranslationCatalog(
        base,
        TranslationCatalog(
          listOf(
            LanguageTranslation(language = "en", strings = mapOf("n" to str("N"))),
            LanguageTranslation(
              language = "es",
              is_default = true,
              sort_order = 3,
              strings = mapOf("t" to str("Es")),
            ),
          )
        ),
      )

    assertEquals(listOf("fr", "en", "es"), merged.languages.map { it.language })
    val enMerged = merged.languages.single { it.language == "en" }
    assertTrue(enMerged.is_default)
    assertEquals(2, enMerged.sort_order)
    assertEquals(setOf("t", "h", "n"), enMerged.strings.keys)

    val deleted =
      FormDefMutations.applyTranslationCatalogDelete(
        merged,
        TranslationCatalog(
          listOf(
            LanguageTranslation(language = "fr"),
            LanguageTranslation(
              language = "en",
              is_default = true,
              strings = mapOf("h" to LocalizedString()),
            ),
            LanguageTranslation(language = "unknown"),
          )
        ),
      )

    assertEquals(listOf("en", "es"), deleted.languages.map { it.language })
    val enAfter = deleted.languages.single { it.language == "en" }
    assertFalse(enAfter.is_default)
    assertEquals(setOf("t", "n"), enAfter.strings.keys)
  }

  @Test
  fun mergeAndDelete_areIdempotent_andDuplicateUpsertKeysFoldSequentially() {
    val base =
      FormDef(
        form_id = "f1",
        title = "Plot",
        view = ViewDef(listOf(ctrl("q1", label = "One"), ctrl("q2"))),
      )
    val upsert =
      FormDef(
        title = "Plot v2",
        view =
          ViewDef(
            listOf(
              ViewComponent(control = ControlDef(field_ref = "q1", appearance = "multiline")),
              ViewComponent(control = ControlDef(field_ref = "q1", hint = LabelDef(text = "H"))),
            )
          ),
      )

    val once = FormDefMutations.mergeForm(base, upsert)
    assertEquals(once, FormDefMutations.mergeForm(once, upsert))
    val q1 = requireNotNull(once.view?.components?.first()?.control)
    assertEquals("One", q1.label?.text)
    assertEquals("multiline", q1.appearance)
    assertEquals("H", q1.hint?.text)

    val del = FormDef(title = "_", view = ViewDef(listOf(leafCtrl("q2"))))
    val delOnce = FormDefMutations.applyFormDelete(once, del)
    assertEquals(delOnce, FormDefMutations.applyFormDelete(delOnce, del))
    assertEquals(listOf("q1"), delOnce.view?.components?.map { it.control?.field_ref })
  }
}
