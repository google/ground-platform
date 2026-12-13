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
package org.openforis.collectone.core.forms.model

import org.openforis.collectone.proto.forms.ControlDef
import org.openforis.collectone.proto.forms.FormDef
import org.openforis.collectone.proto.forms.GroupDef
import org.openforis.collectone.proto.forms.RepeatDef
import org.openforis.collectone.proto.forms.ViewComponent
import org.openforis.collectone.proto.forms.ViewDef

/**
 * Visitor for depth-first traversal of a [FormDef] / [ViewDef] [ViewComponent] tree in document
 * order.
 */
public interface FormComponentVisitor {
  /** Called when a leaf [ControlDef] is encountered. */
  public fun onControl(control: ControlDef) {}

  /** Called before descending into a [GroupDef]'s child components. */
  public fun onGroupEnter(group: GroupDef) {}

  /** Called after descending into a [GroupDef]'s child components. */
  public fun onGroupExit(group: GroupDef) {}

  /** Called before descending into a [RepeatDef]'s child components. */
  public fun onRepeatEnter(repeat: RepeatDef) {}

  /** Called after descending into a [RepeatDef]'s child components. */
  public fun onRepeatExit(repeat: RepeatDef) {}
}

/** Walks all [ViewComponent]s in this [FormDef]'s view tree in document order using [visitor]. */
public fun FormDef.walkComponents(visitor: FormComponentVisitor) {
  view?.walkComponents(visitor)
}

/** Walks all [ViewComponent]s in this [ViewDef] in document order using [visitor]. */
public fun ViewDef.walkComponents(visitor: FormComponentVisitor) {
  components.walkComponents(visitor)
}

/** Walks this list of [ViewComponent]s and their descendants in document order using [visitor]. */
public fun List<ViewComponent>.walkComponents(visitor: FormComponentVisitor) {
  for (component in this) {
    when {
      component.control != null -> visitor.onControl(component.control)
      component.group != null -> {
        visitor.onGroupEnter(component.group)
        component.group.components.walkComponents(visitor)
        visitor.onGroupExit(component.group)
      }
      component.repeat != null -> {
        visitor.onRepeatEnter(component.repeat)
        component.repeat.components.walkComponents(visitor)
        visitor.onRepeatExit(component.repeat)
      }
    }
  }
}

/**
 * Walks all [ViewComponent]s in this [FormDef]'s view tree in pre-order (document order), invoking
 * the matching callback for each control, group, or repeat.
 */
public fun FormDef.walkComponents(
  onControl: (ControlDef) -> Unit = {},
  onGroup: (GroupDef) -> Unit = {},
  onRepeat: (RepeatDef) -> Unit = {},
) {
  view?.components?.walkComponents(onControl = onControl, onGroup = onGroup, onRepeat = onRepeat)
}

/**
 * Walks this list of [ViewComponent]s and their descendants in pre-order (document order), invoking
 * the matching callback for each control, group, or repeat.
 */
public fun List<ViewComponent>.walkComponents(
  onControl: (ControlDef) -> Unit = {},
  onGroup: (GroupDef) -> Unit = {},
  onRepeat: (RepeatDef) -> Unit = {},
) {
  for (component in this) {
    when {
      component.control != null -> onControl(component.control)
      component.group != null -> {
        onGroup(component.group)
        component.group.components.walkComponents(
          onControl = onControl,
          onGroup = onGroup,
          onRepeat = onRepeat,
        )
      }
      component.repeat != null -> {
        onRepeat(component.repeat)
        component.repeat.components.walkComponents(
          onControl = onControl,
          onGroup = onGroup,
          onRepeat = onRepeat,
        )
      }
    }
  }
}

/**
 * Walks all [ViewComponent]s in this [FormDef]'s view tree in pre-order, threading an immutable
 * context value of type [C] from each [GroupDef] / [RepeatDef] to its children.
 */
public fun <C> FormDef.walkComponentsWithContext(
  initialContext: C,
  onControl: (ControlDef, C) -> Unit = { _, _ -> },
  onGroup: (GroupDef, C) -> C = { _, ctx -> ctx },
  onRepeat: (RepeatDef, C) -> C = { _, ctx -> ctx },
) {
  view
    ?.components
    ?.walkComponentsWithContext(
      initialContext = initialContext,
      onControl = onControl,
      onGroup = onGroup,
      onRepeat = onRepeat,
    )
}

/**
 * Walks this list of [ViewComponent]s and their descendants in pre-order, threading an immutable
 * context value of type [C] from each [GroupDef] / [RepeatDef] to its children.
 */
public fun <C> List<ViewComponent>.walkComponentsWithContext(
  initialContext: C,
  onControl: (ControlDef, C) -> Unit = { _, _ -> },
  onGroup: (GroupDef, C) -> C = { _, ctx -> ctx },
  onRepeat: (RepeatDef, C) -> C = { _, ctx -> ctx },
) {
  for (component in this) {
    when {
      component.control != null -> onControl(component.control, initialContext)
      component.group != null -> {
        val childContext = onGroup(component.group, initialContext)
        component.group.components.walkComponentsWithContext(
          initialContext = childContext,
          onControl = onControl,
          onGroup = onGroup,
          onRepeat = onRepeat,
        )
      }
      component.repeat != null -> {
        val childContext = onRepeat(component.repeat, initialContext)
        component.repeat.components.walkComponentsWithContext(
          initialContext = childContext,
          onControl = onControl,
          onGroup = onGroup,
          onRepeat = onRepeat,
        )
      }
    }
  }
}

/** Returns all [ControlDef]s in this [FormDef]'s view tree in document order. */
public fun FormDef.allControls(): List<ControlDef> = buildList {
  walkComponents(onControl = ::add)
}

/** Returns all [ControlDef]s in this list of [ViewComponent]s and their descendants in order. */
public fun List<ViewComponent>.allControls(): List<ControlDef> = buildList {
  walkComponents(onControl = ::add)
}
