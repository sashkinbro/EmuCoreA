// SPDX-FileCopyrightText: 2026 SBRO
// SPDX-License-Identifier: GPL-3.0-or-later
package com.sbro.emucorea.ui.emulation

import android.content.Intent
import com.sbro.emucorea.hasSettingTitle
import android.graphics.Bitmap
import android.graphics.Color
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.view.Display
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import androidx.activity.compose.setContent
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sbro.emucorea.R
import com.sbro.emucorea.RuntimeTestActivity
import com.sbro.emucorea.core.PspGeDisplayFixture
import com.sbro.emucorea.ui.settings.SettingsScreen
import com.sbro.emucorea.ui.theme.EmuCoreATheme
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SecondaryDisplayInstrumentedTest {
    @get:Rule val compose = createEmptyComposeRule()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    private val displayManager get() = context.getSystemService(DisplayManager::class.java)

    @Test
    fun settingsTabTracksSimulatedDisplay() = withOverlay { activity ->
        instrumentation.runOnMainSync {
            activity.setContent { EmuCoreATheme { SettingsScreen() } }
        }
        val title = context.getString(R.string.settings_dual_screen_tab)
        val tab = hasText(title) and hasClickAction()
        compose.waitUntil(15_000) { compose.onAllNodes(tab).fetchSemanticsNodes().isEmpty() }
        addOverlay()
        compose.waitUntil(15_000) { compose.onAllNodes(tab).fetchSemanticsNodes().isNotEmpty() }
        removeOverlay()
        compose.waitUntil(15_000) { compose.onAllNodes(tab).fetchSemanticsNodes().isEmpty() }
    }

    @Test
    fun livePspSurfaceMovesBothWaysAndReturnsOnDisconnect() = withOverlay { activity ->
        val guest = File.createTempFile("display-switch-", ".elf", context.cacheDir)
        guest.writeBytes(PspGeDisplayFixture.elf())
        val model = ViewModelProvider(activity)[EmulationViewModel::class.java]
        try {
            val secondaryId = addOverlay()
            instrumentation.runOnMainSync {
                activity.setContent {
                    EmuCoreATheme {
                        EmulationScreen(gamePath = guest.path, rendererOverride = 1, viewModel = model, onExit = {})
                    }
                }
            }
            compose.waitUntil(30_000) { model.uiState.value.isRunning }
            val surface = compose.runOnIdle {
                checkNotNull(findSurface(activity.window.decorView))
            }
            awaitGuestFrame(surface, Display.DEFAULT_DISPLAY)
            val running = hasText(context.getString(R.string.companion_status_running))
            compose.waitUntil(15_000) { compose.onAllNodes(running).fetchSemanticsNodes().isNotEmpty() }
            instrumentation.runOnMainSync { model.toggleMenu() }
            val graphics = context.getString(R.string.settings_graphics_tab)
            compose.onNodeWithContentDescription(graphics, ignoreCase = true).performClick()
            val switch = compose.onNode(hasSettingTitle(context.getString(R.string.settings_dual_screen_gameplay)))
            switch.performScrollTo().performClick()
            instrumentation.runOnMainSync { model.toggleMenu() }
            awaitGuestFrame(surface, secondaryId)
            compose.waitUntil(15_000) { compose.onAllNodes(running).fetchSemanticsNodes().isEmpty() }

            instrumentation.runOnMainSync { model.toggleMenu() }
            switch.performScrollTo().performClick()
            instrumentation.runOnMainSync { model.toggleMenu() }
            awaitGuestFrame(surface, Display.DEFAULT_DISPLAY)
            compose.waitUntil(15_000) { compose.onAllNodes(running).fetchSemanticsNodes().isNotEmpty() }

            instrumentation.runOnMainSync { model.toggleMenu() }
            switch.performScrollTo().performClick()
            instrumentation.runOnMainSync { model.toggleMenu() }
            awaitGuestFrame(surface, secondaryId)
            removeOverlay()
            awaitGuestFrame(surface, Display.DEFAULT_DISPLAY)
            assertEquals(false, model.uiState.value.isPaused)
        } finally {
            instrumentation.runOnMainSync { model.stopEmulation() }
            guest.delete()
        }
    }

    private fun awaitGuestFrame(surface: SurfaceView, displayId: Int) {
        var lastCopy = "Surface not ready"
        try {
            compose.waitUntil(15_000) {
                val source = compose.runOnIdle {
                    surface.holder.surface.takeIf { it.isValid && surface.display?.displayId == displayId }
                } ?: return@waitUntil false
                val result = CountDownLatch(1)
                val frame = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
                var rendered = false
                try {
                    PixelCopy.request(source, frame, { status ->
                        if (status == PixelCopy.SUCCESS) {
                            // The guest's Vulkan buffer can have zero alpha even when RGB is valid.
                            frame.setPremultiplied(false)
                            val pixel = frame.getPixel(32, 32)
                            lastCopy = "pixel=" + Integer.toHexString(pixel)
                            rendered = kotlin.math.abs(Color.red(pixel) - 0xCC) <= 8 &&
                                kotlin.math.abs(Color.green(pixel) - 0x66) <= 8 &&
                                kotlin.math.abs(Color.blue(pixel) - 0x33) <= 8
                        } else {
                            lastCopy = "PixelCopy status=$status"
                        }
                        frame.recycle()
                        result.countDown()
                    }, Handler(Looper.getMainLooper()))
                    result.await(2, TimeUnit.SECONDS) && rendered
                } catch (_: IllegalArgumentException) {
                    frame.recycle()
                    false
                }
            }
        } catch (error: AssertionError) {
            val actual = compose.runOnIdle { surface.display?.displayId }
            throw AssertionError("No guest frame on display $displayId, actual=$actual: $lastCopy", error)
        }
    }

    private fun findSurface(view: View): SurfaceView? {
        if (view is SurfaceView) return view
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) findSurface(view.getChildAt(index))?.let { return it }
        }
        return null
    }

    private fun withOverlay(test: (RuntimeTestActivity) -> Unit) {
        assumeTrue(displayManager.displays.size == 1)
        val previous = shell("settings get global overlay_display_devices")
        val activity = instrumentation.startActivitySync(
            Intent(context, RuntimeTestActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ) as RuntimeTestActivity
        try {
            test(activity)
        } finally {
            instrumentation.runOnMainSync { activity.finish() }
            if (previous == "null") shell("settings delete global overlay_display_devices")
            else shell("settings put global overlay_display_devices $previous")
        }
    }

    private fun addOverlay(): Int {
        shell("settings put global overlay_display_devices 1280x720/240")
        compose.waitUntil(15_000) { displayManager.displays.any { it.displayId != Display.DEFAULT_DISPLAY } }
        return displayManager.displays.single { it.displayId != Display.DEFAULT_DISPLAY }.displayId
    }

    private fun removeOverlay() {
        shell("settings delete global overlay_display_devices")
        compose.waitUntil(15_000) { displayManager.displays.size == 1 }
    }

    private fun shell(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command))
            .bufferedReader().use { it.readText().trim() }
}
