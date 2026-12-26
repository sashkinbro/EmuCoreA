// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorea.ui.settings

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import com.sbro.emucorea.ui.common.AppAlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.sbro.emucorea.ui.theme.style.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.sbro.emucorea.R
import com.sbro.emucorea.core.PspFirmware
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The install or removal that is going on. It outlives the settings row that started it: the row
 * leaves the lazy list when it is scrolled away, and its result must still be told.
 */
private object FirmwareTask {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    var installing by mutableStateOf(false)
        private set
    var installProgress by mutableIntStateOf(0)
        private set
    var erasing by mutableStateOf(false)
        private set

    /** Goes up when something was done, so the row reads the firmware's status again. */
    var finished by mutableIntStateOf(0)
        private set

    fun install(context: Context, uri: Uri, done: String, failed: String) {
        if (installing || erasing) return
        installing = true
        installProgress = 0
        scope.launch {
            val error = withContext(Dispatchers.IO) {
                PspFirmware.install(context, uri) { percent -> scope.launch { installProgress = percent } }
            }
            installing = false
            finished++
            tell(context, error, done, failed, Toast.LENGTH_LONG)
        }
    }

    fun erase(context: Context, done: String, failed: String) {
        if (installing || erasing) return
        erasing = true
        scope.launch {
            val error = withContext(Dispatchers.IO) { PspFirmware.erase(context) }
            erasing = false
            finished++
            tell(context, error, done, failed, Toast.LENGTH_SHORT)
        }
    }

    private fun tell(context: Context, error: String?, done: String, failed: String, errorLength: Int) {
        Toast.makeText(
            context,
            if (error == null) done else "$failed: $error",
            if (error == null) Toast.LENGTH_SHORT else errorLength
        ).show()
    }
}

/**
 * The emulator's PSP firmware (PSP/NAND): what is installed, what it enables,
 * install from an official updater and removal. Built from the same rows as the
 * rest of the settings.
 */
@Composable
internal fun FirmwareSettingsSection() {
    val context = LocalContext.current
    val appContext = context.applicationContext
    var status by remember { mutableStateOf<PspFirmware.Status?>(null) }
    var showEraseDialog by rememberSaveable { mutableStateOf(false) }
    val locked = PspFirmware.isLocked()
    val installing = FirmwareTask.installing
    val installProgress = FirmwareTask.installProgress
    val erasing = FirmwareTask.erasing

    LaunchedEffect(FirmwareTask.finished) {
        status = withContext(Dispatchers.IO) { PspFirmware.status(appContext) }
    }

    val installedMessage = stringResource(R.string.settings_firmware_install_done)
    val installFailedMessage = stringResource(R.string.settings_firmware_install_failed)
    val erasedMessage = stringResource(R.string.settings_firmware_erase_done)
    val eraseFailedMessage = stringResource(R.string.settings_firmware_erase_failed)
    val lockedMessage = stringResource(R.string.settings_firmware_locked)

    val updaterPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri ?: return@rememberLauncherForActivityResult
        FirmwareTask.install(appContext, uri, installedMessage, installFailedMessage)
    }

    val current = status
    SettingsSection(title = stringResource(R.string.settings_firmware_title)) {
        SettingsItem(
            icon = Icons.Rounded.Memory,
            label = stringResource(R.string.settings_firmware_installed),
            value = when {
                current == null -> stringResource(R.string.settings_firmware_checking)
                !current.installed -> stringResource(R.string.settings_firmware_not_installed)
                current.version.isNotBlank() -> current.version
                else -> stringResource(R.string.settings_firmware_fonts_only)
            },
            onClick = { },
            helpText = stringResource(R.string.settings_help_firmware)
        )
        SettingsItem(
            icon = Icons.Rounded.SportsEsports,
            label = stringResource(R.string.settings_firmware_ps1),
            value = when (current?.ps1Support) {
                null -> stringResource(R.string.settings_firmware_checking)
                PspFirmware.Ps1Support.Full -> stringResource(R.string.settings_firmware_ps1_full)
                PspFirmware.Ps1Support.DiscImagesOnly -> stringResource(R.string.settings_firmware_ps1_discs)
                PspFirmware.Ps1Support.None -> stringResource(R.string.settings_firmware_ps1_none)
            },
            onClick = { },
            helpText = stringResource(R.string.settings_help_firmware_ps1)
        )
        SettingsItem(
            icon = Icons.Rounded.SystemUpdateAlt,
            label = stringResource(R.string.settings_firmware_install),
            value = if (installing) {
                stringResource(R.string.settings_firmware_installing, installProgress)
            } else {
                stringResource(R.string.settings_firmware_install_desc)
            },
            onClick = {
                if (locked) {
                    Toast.makeText(context, lockedMessage, Toast.LENGTH_SHORT).show()
                } else {
                    updaterPicker.launch(arrayOf("*/*"))
                }
            },
            enabled = !installing && !erasing,
            progressVisible = installing,
            progress = installProgress / 100f
        )
        if (current?.installed == true) {
            SettingsItem(
                icon = Icons.Rounded.DeleteOutline,
                label = stringResource(R.string.settings_firmware_erase),
                value = stringResource(R.string.settings_firmware_erase_desc),
                onClick = {
                    if (locked) {
                        Toast.makeText(context, lockedMessage, Toast.LENGTH_SHORT).show()
                    } else {
                        showEraseDialog = true
                    }
                },
                enabled = !installing && !erasing
            )
        }
    }

    if (showEraseDialog) {
        AppAlertDialog(
            onDismissRequest = { showEraseDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text(stringResource(R.string.settings_firmware_erase_confirm_title)) },
            text = { Text(stringResource(R.string.settings_firmware_erase_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showEraseDialog = false
                        FirmwareTask.erase(appContext, erasedMessage, eraseFailedMessage)
                    }
                ) {
                    Text(stringResource(R.string.settings_firmware_erase))
                }
            },
            dismissButton = {
                TextButton(onClick = { showEraseDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}
