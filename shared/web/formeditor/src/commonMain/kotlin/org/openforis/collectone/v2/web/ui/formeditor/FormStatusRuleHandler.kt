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
package org.openforis.collectone.v2.web.ui.formeditor

import org.openforis.collectone.v2.app.domain.model.editor.EditorStatusBadge
import org.openforis.collectone.v2.app.domain.model.editor.EditorStatusRule
import org.openforis.collectone.v2.app.domain.model.editor.addingRule
import org.openforis.collectone.v2.app.domain.model.editor.defaultStatusRule
import org.openforis.collectone.v2.app.domain.model.editor.movingRule
import org.openforis.collectone.v2.app.domain.model.editor.withDefaultBadge
import org.openforis.collectone.v2.app.domain.model.editor.withEnabled
import org.openforis.collectone.v2.app.domain.model.editor.withRuleAt
import org.openforis.collectone.v2.app.domain.model.editor.withStatus
import org.openforis.collectone.v2.app.domain.model.editor.withoutRuleAt

/**
 * [StatusRuleActions] of the Form editor: the status markers a Form that updates features sets on
 * them, applied to the Form of [session].
 */
internal class FormStatusRuleHandler(private val session: FormDraftSession) : StatusRuleActions {
  override fun setStatusEnabled(enabled: Boolean) = session.mutateForm { form ->
    form.withStatus { it.withEnabled(enabled) }
  }

  /** Appends the Form's default status rule, ahead of a last rule that matches everything. */
  override fun addStatusRule() {
    val newRule = session.form.defaultStatusRule(session.datasets)
    session.mutateForm { form -> form.withStatus { it.addingRule(newRule) } }
  }

  override fun updateStatusRule(index: Int, transform: (EditorStatusRule) -> EditorStatusRule) =
    session.mutateForm { form ->
      form.withStatus { it.withRuleAt(index, transform) }
    }

  override fun removeStatusRule(index: Int) = session.mutateForm { form ->
    form.withStatus { it.withoutRuleAt(index) }
  }

  override fun moveStatusRule(index: Int, delta: Int) = session.mutateForm { form ->
    form.withStatus { it.movingRule(index, delta) }
  }

  override fun updateDefaultStatusBadge(transform: (EditorStatusBadge) -> EditorStatusBadge) =
    session.mutateForm { form ->
      form.withStatus { it.withDefaultBadge(transform) }
    }
}
