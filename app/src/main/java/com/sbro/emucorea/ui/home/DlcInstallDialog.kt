// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorea.ui.home

import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Extension
import com.sbro.emucorea.ui.common.AppAlertDialog
import androidx.compose.material3.Icon
import com.sbro.emucorea.ui.theme.style.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.sbro.emucorea.ui.theme.style.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sbro.emucorea.R
import com.sbro.emucorea.core.PspDlc
import com.sbro.emucorea.data.GameItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Tapping a DLC or a game update opens this instead of booting it: games only see such
 * content on the memory stick (PSP/GAME/<GAME_ID>), so it is installed there. Shows
 * whether it already is, so installing twice just reinstalls the same files.
 */
@Composable
internal fun DlcInstallDialog(game: GameItem, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()
    var check by remember(game.path) { mutableStateOf<PspDlc.Check?>(null) }
    var installed by remember(game.path) { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var progress by remember { mutableIntStateOf(0) }
    var refresh by remember { mutableIntStateOf(0) }

    val doneMessage = stringResource(R.string.dlc_install_done)
    val failedMessage = stringResource(R.string.dlc_install_failed)
    val removedMessage = stringResource(R.string.dlc_remove_done)

    LaunchedEffect(game.path, refresh) {
        val result = withContext(Dispatchers.IO) {
            val checked = PspDlc.check(appContext, game)
            checked to (checked.plan?.let { PspDlc.isInstalled(appContext, it) } ?: false)
        }
        check = result.first
        installed = result.second
    }

    val plan = check?.plan
    AppAlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        icon = { Icon(Icons.Rounded.Extension, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text(game.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column {
                val status = when {
                    check == null -> stringResource(R.string.settings_firmware_checking)
                    plan == null -> stringResource(
                        when (check?.problem) {
                            PspDlc.Problem.ARCHIVE -> R.string.dlc_problem_archive
                            PspDlc.Problem.NOT_AN_UPDATE -> R.string.dlc_problem_pkg
                            PspDlc.Problem.NO_GAME_ID -> R.string.dlc_problem_no_id
                            else -> R.string.dlc_problem_folder
                        }
                    )
                    installed -> stringResource(R.string.dlc_status_installed, plan.location)
                    else -> stringResource(R.string.dlc_status_not_installed)
                }
                Text(status, style = MaterialTheme.typography.bodyMedium)
                if (busy) {
                    Spacer(Modifier.height(16.dp))
                    LinearProgressIndicator(
                        progress = { progress / 100f },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stringResource(R.string.settings_firmware_installing, progress),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            if (plan != null) {
                TextButton(
                    enabled = !busy,
                    onClick = {
                        busy = true
                        progress = 0
                        scope.launch {
                            val error = withContext(Dispatchers.IO) {
                                PspDlc.install(appContext, plan) { value ->
                                    scope.launch(Dispatchers.Main) { progress = value.coerceIn(0, 100) }
                                }
                            }
                            busy = false
                            refresh++
                            val message = if (error == null) doneMessage else "$failedMessage: $error"
                            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                        }
                    }
                ) {
                    Text(stringResource(if (installed) R.string.dlc_reinstall else R.string.dlc_install))
                }
            } else {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
            }
        },
        dismissButton = {
            if (plan != null) {
                if (installed) {
                    TextButton(
                        enabled = !busy,
                        onClick = {
                            busy = true
                            scope.launch {
                                withContext(Dispatchers.IO) { PspDlc.remove(appContext, plan) }
                                busy = false
                                refresh++
                                Toast.makeText(context, removedMessage, Toast.LENGTH_SHORT).show()
                            }
                        }
                    ) { Text(stringResource(R.string.dlc_remove)) }
                } else {
                    TextButton(enabled = !busy, onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
                }
            }
        }
    )
}
