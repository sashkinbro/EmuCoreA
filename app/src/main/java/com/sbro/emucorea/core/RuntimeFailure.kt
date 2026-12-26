// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later


package com.sbro.emucorea.core

/** Host diagnostic, retained until explicit shutdown or the next session. */
data class RuntimeFailure(val detail: String, val kind: Kind = Kind.Generic) {
    enum class Kind {
        Generic,

        /** A PS1 game, and the installed firmware has no PS1 emulator (POPS). Never booted. */
        Ps1FirmwareMissing
    }
}
