// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorea.data.ps1

import com.sbro.emucorea.core.PspGameFormats
import com.sbro.emucorea.data.GameItem

/** A PS1 game: a disc sheet (.cue/.ccd/.mds) or anything with a PS1 serial (a PS1 EBOOT). */
fun GameItem.isPs1Game(): Boolean =
    PspGameFormats.isPs1DiscSheetName(fileName) || Ps1Serials.isPs1Serial(serial)
