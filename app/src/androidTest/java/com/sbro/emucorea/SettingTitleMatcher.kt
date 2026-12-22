// SPDX-FileCopyrightText: 2026 SBRO
// SPDX-License-Identifier: GPL-2.0-or-later
package com.sbro.emucorea

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performTouchInput

/**
 * A setting's row by its title. `TitleWithHelp` puts the help dot into the same text, after a
 * no-break space, so an exact text match finds only the rows without help.
 */
fun hasSettingTitle(title: String) = SemanticsMatcher("Setting title is '$title'") { node ->
    node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == title || it.text.startsWith("$title\u00A0") }
}

/** Taps a setting's row near its start: on a phone the help dot can sit exactly in the row's center. */
fun SemanticsNodeInteraction.performSettingRowClick() = performTouchInput { click(centerLeft.copy(x = width * 0.08f)) }
