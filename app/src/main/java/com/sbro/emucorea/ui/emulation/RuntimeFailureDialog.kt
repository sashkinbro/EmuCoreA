// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorea.ui.emulation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.sbro.emucorea.ui.theme.style.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sbro.emucorea.R
import com.sbro.emucorea.core.RuntimeFailure
import com.sbro.emucorea.ui.common.AppAlertDialog

@Composable
internal fun RuntimeFailureDialog(
    failure: RuntimeFailure,
    onExit: () -> Unit,
    onOpenFirmwareSettings: () -> Unit = onExit
) {
    if (failure.kind == RuntimeFailure.Kind.Ps1FirmwareMissing) {
        // Not a fault: the game was never started, so this says what to do instead.
        AppAlertDialog(
            onDismissRequest = {},
            icon = { Icon(Icons.Rounded.Memory, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text(stringResource(R.string.emulation_ps1_firmware_title)) },
            text = { Text(stringResource(R.string.emulation_ps1_firmware_message)) },
            confirmButton = {
                TextButton(onClick = onOpenFirmwareSettings, modifier = Modifier.testTag("ps1-firmware-settings")) {
                    Text(stringResource(R.string.emulation_ps1_firmware_open))
                }
            },
            dismissButton = {
                TextButton(onClick = onExit, modifier = Modifier.testTag("runtime-failure-exit")) {
                    Text(stringResource(R.string.emulation_exit))
                }
            }
        )
        return
    }
    AppAlertDialog(
        // A failed native device cannot resume by dismissing a dialog. Exit
        // uses the normal owned-session shutdown; it does not auto-save a fault.
        onDismissRequest = {},
        icon = { Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
        title = { Text(stringResource(R.string.emulation_runtime_failure_title)) },
        text = {
            Column(Modifier.heightIn(max = 280.dp).verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.emulation_runtime_failure_description))
                SelectionContainer {
                    Text(failure.detail, Modifier.testTag("runtime-failure-detail"))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onExit, modifier = Modifier.testTag("runtime-failure-exit")) {
                Text(stringResource(R.string.emulation_exit))
            }
        }
    )
}
