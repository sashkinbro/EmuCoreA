// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorea.data

import android.content.Context
import android.util.Log
import com.sbro.emucorea.core.AudioDefaults
import com.sbro.emucorea.core.CrashLogger
import com.sbro.emucorea.core.EmulatorBridge
import com.sbro.emucorea.core.EmulatorStorage
import com.sbro.emucorea.core.RendererDefaults
import com.sbro.emucorea.core.UPSCALE_DEFAULT
import com.sbro.emucorea.core.UiTrace
import com.sbro.emucorea.core.normalizeUpscale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.nio.file.Files

data class PerGameSettings(
    val gameKey: String,
    val gameTitle: String,
    val gameSerial: String? = null,
    val renderer: Int = EmulatorBridge.AUTO_RENDERER,
    val gpuDriverType: Int = 0,
    val customDriverPath: String? = null,
    val mediatekAngleOpenGl: Boolean = false,
    val upscaleMultiplier: Float = UPSCALE_DEFAULT,
    val aspectRatio: Int = 1,
    val localMultiplayerMode: Int = AppPreferences.LOCAL_MULTIPLAYER_OFF,
    val showFps: Boolean = false,
    val fpsOverlayMode: Int = AppPreferences.FPS_OVERLAY_MODE_DETAILED,
    val racingMode: Boolean = false,
    val stickyButtons: Set<String> = emptySet(),
    val touchscreenRightStick: Boolean = AppPreferences.DEFAULT_TOUCHSCREEN_RIGHT_STICK,
    val touchscreenRightStickSensitivity: Int = AppPreferences.DEFAULT_TOUCHSCREEN_RIGHT_STICK_SENSITIVITY,
    val touchscreenLeftStick: Boolean = AppPreferences.DEFAULT_TOUCHSCREEN_LEFT_STICK,
    val touchscreenLeftStickSensitivity: Int = AppPreferences.DEFAULT_TOUCHSCREEN_LEFT_STICK_SENSITIVITY,
    val touchHaptics: Boolean = false,
    val touchHapticsPreset: Int = AppPreferences.DEFAULT_TOUCH_HAPTICS_PRESET,
    val gyroMode: Int = AppPreferences.GYRO_MODE_OFF,
    val gyroSensitivity: Int = AppPreferences.DEFAULT_GYRO_SENSITIVITY,
    val gyroSmoothing: Int = AppPreferences.DEFAULT_GYRO_SMOOTHING,
    val gyroInvertX: Boolean = false,
    val gyroInvertY: Boolean = false,
    val gamepadRightStickUpToR2: Boolean = false,
    val gamepadRightStickDownToL2: Boolean = false,
    val gamepadButtonHaptics: Boolean = false,
    val gamepadStickDeadzone: Int = AppPreferences.DEFAULT_GAMEPAD_STICK_DEADZONE,
    val gamepadLeftStickSensitivity: Int = AppPreferences.DEFAULT_GAMEPAD_STICK_SENSITIVITY,
    val gamepadRightStickSensitivity: Int = AppPreferences.DEFAULT_GAMEPAD_STICK_SENSITIVITY,
    val gamepadLeftStickNegativeDeadzone: Int = AppPreferences.DEFAULT_GAMEPAD_STICK_NEGATIVE_DEADZONE,
    val gamepadRightStickNegativeDeadzone: Int = AppPreferences.DEFAULT_GAMEPAD_STICK_NEGATIVE_DEADZONE,
    val gamepadLeftStickAntiDeadzone: Int = AppPreferences.DEFAULT_GAMEPAD_STICK_ANTI_DEADZONE,
    val gamepadRightStickAntiDeadzone: Int = AppPreferences.DEFAULT_GAMEPAD_STICK_ANTI_DEADZONE,
    val gamepadLeftStickCurve: Int = AppPreferences.DEFAULT_GAMEPAD_STICK_CURVE,
    val gamepadRightStickCurve: Int = AppPreferences.DEFAULT_GAMEPAD_STICK_CURVE,
    val gamepadBindingsByPad: Map<Int, Map<String, Int>> = emptyMap(),
    /** Null means this game inherits the global keyboard/mouse configuration. */
    val keyboardMouse: KeyboardMouseSettings? = null,
    val autoSaveOnExit: Boolean = false,
    val autoLoadOnStart: Boolean = false,
    val enableCheats: Boolean = false,
    val frameLimitEnabled: Boolean = true,
    val targetFps: Int = 0,
    val ntscFramerate: Float = AppPreferences.DEFAULT_NTSC_FRAMERATE,
    val palFramerate: Float = AppPreferences.DEFAULT_PAL_FRAMERATE,
    val shaderChainOverrideEnabled: Boolean? = null,
    val shaderChainPreset: String = "",
    val touchControlVisualStyle: TouchControlVisualStyle? = null,
    val touchControlPressEffect: TouchControlPressEffect? = null,
    val touchControlsLayout: TouchControlsLayoutProfile? = null,
    val customTouchControls: CustomTouchControlLibrary? = null,
    val audioVolume: Int = AudioDefaults.VOLUME_DEFAULT,
    val audioMuted: Boolean = false,
    val audioOutputLatencyMs: Int = AudioDefaults.OUTPUT_LATENCY_MS_DEFAULT,
    val audioMinimalOutputLatency: Boolean = AudioDefaults.MINIMAL_OUTPUT_LATENCY_DEFAULT,
    /** Per-game libretro core option overrides (key -> value). */
    val coreOptions: Map<String, String> = emptyMap(),
    /** Sparse interface overrides (overlay, FPS overlay, auto-save); null = the game follows the app settings. */
    val interfaceSettings: PerGameInterfaceSettings? = null,
    val providedKeys: Set<String>? = null,
    val updatedAt: Long = System.currentTimeMillis()
)

internal data class ResolvedShaderChain(
    val enabled: Boolean,
    val preset: String
)

internal fun PerGameSettings.resolveShaderChain(
    globalEnabled: Boolean,
    globalPreset: String
): ResolvedShaderChain {
    val preset = when (shaderChainOverrideEnabled) {
        null -> globalPreset
        false -> ""
        true -> shaderChainPreset
    }.trim()
    val requestedEnabled = shaderChainOverrideEnabled ?: globalEnabled
    return ResolvedShaderChain(
        enabled = requestedEnabled && preset.isNotEmpty(),
        preset = preset.takeIf { requestedEnabled }.orEmpty()
    )
}

data class TouchControlsLayoutProfile(
    val dpadOffset: Pair<Float, Float> = AppPreferences.DEFAULT_DPAD_OFFSET_X to AppPreferences.DEFAULT_DPAD_OFFSET_Y,
    val lstickOffset: Pair<Float, Float> = AppPreferences.DEFAULT_LSTICK_OFFSET_X to AppPreferences.DEFAULT_LSTICK_OFFSET_Y,
    val rstickOffset: Pair<Float, Float> = AppPreferences.DEFAULT_RSTICK_OFFSET_X to AppPreferences.DEFAULT_RSTICK_OFFSET_Y,
    val actionOffset: Pair<Float, Float> = AppPreferences.DEFAULT_ACTION_OFFSET_X to AppPreferences.DEFAULT_ACTION_OFFSET_Y,
    val lbtnOffset: Pair<Float, Float> = AppPreferences.DEFAULT_LBTN_OFFSET_X to AppPreferences.DEFAULT_LBTN_OFFSET_Y,
    val rbtnOffset: Pair<Float, Float> = AppPreferences.DEFAULT_RBTN_OFFSET_X to AppPreferences.DEFAULT_RBTN_OFFSET_Y,
    val centerOffset: Pair<Float, Float> = AppPreferences.DEFAULT_CENTER_OFFSET_X to AppPreferences.DEFAULT_CENTER_OFFSET_Y,
    val stickScale: Int = 100,
    val controlLayouts: Map<String, OverlayControlLayout> = AppPreferences.defaultOverlayControlLayouts()
)

class PerGameSettingsRepository(context: Context) {
    private val file = File(EmulatorStorage.appStateDir(context), "per-game-settings.json")

    /**
     * Runs [block] on [Dispatchers.IO] with exclusive access to the settings file.
     *
     * Every mutation rewrites the whole profile list, so a read-modify-write pair that
     * overlaps another one drops the other's update. The lock lives in the companion
     * because screens, workers and the emulation view model each create their own
     * repository instance for the same file.
     *
     * [get] and [save] are blocking by design; call them inside this block for anything
     * that runs on the main thread.
     */
    suspend fun <T> transaction(block: suspend () -> T): T =
        withContext(Dispatchers.IO) { fileMutex.withLock { block() } }

    /** Blocking read: call off the main thread, or inside [transaction]. */
    fun get(gameKey: String): PerGameSettings? = loadAll().firstOrNull { it.gameKey == gameKey }

    /** Blocking read: call off the main thread, or inside [transaction]. */
    fun getAll(): List<PerGameSettings> = loadAll()

    /** Blocking rewrite: call off the main thread, or inside [transaction]. */
    fun save(settings: PerGameSettings) {
        commit { items -> items.withSaved(settings) }
        writePending(throwOnError = true)
    }

    /**
     * Write-behind save for the game menu: every instance sees [settings] at once,
     * and the file is written [DEFERRED_WRITE_DELAY_MS] after the last such save, so a burst of
     * clicks costs one disk write. Call [flushPendingWrites] where the last change must not be
     * lost (menu closed, app in the background, game stopped). Any other write in between
     * writes the pending profiles too.
     */
    fun saveDeferred(settings: PerGameSettings) {
        commit { items -> items.withSaved(settings) }
        scheduleDeferredWrite()
    }

    fun delete(gameKey: String) {
        commit { items -> items.filterNot { it.gameKey == gameKey } }
        writePending(throwOnError = true)
    }

    fun deleteAll() {
        replaceAll(emptyList())
    }

    fun exportJson(): JSONObject {
        return JSONObject().put(
            "profiles",
            JSONArray().apply {
                loadAll().forEach { put(it.toJson()) }
            }
        )
    }

    fun importJson(json: JSONObject) {
        val profiles = json.optJSONArray("profiles") ?: JSONArray()
        val items = buildList {
            for (index in 0 until profiles.length()) {
                val item = profiles.optJSONObject(index) ?: continue
                add(item.toPerGameSettings())
            }
        }
        replaceAll(items.sortedBy { it.gameTitle.lowercase() })
    }

    private fun loadAll(): List<PerGameSettings> = synchronized(fileIoLock) {
        runCatching { readProfiles() }.getOrDefault(emptyList())
    }

    /** The profiles as every instance sees them: pending changes first, else the parsed file. */
    private fun readProfiles(): List<PerGameSettings> {
        synchronized(fileIoLock) {
            val current = cached?.takeIf { it.file == file }
            // Profiles committed but not yet written are newer than the file.
            if (current != null && !current.onDisk) return current.items
            // The stamp check only catches a file replaced behind our back (restored backup,
            // another storage root); our own writes refresh the cache.
            val stamp = FileStamp.of(file)
            if (stamp == null) {
                // Keep pending profiles of another storage root (see below).
                if (cached?.onDisk != false) cached = null
                return emptyList()
            }
            current?.takeIf { it.stamp == stamp }?.let { return it.items }
            var hadLegacyClampingKeys = false
            val items = parseOrSetAside { hadLegacyClampingKeys = true }
                .let { parsed -> if (hadLegacyClampingKeys) parsed.sortedBy { it.gameTitle.lowercase() } else parsed }
            // Pending profiles of another storage root must not be dropped: serve this file
            // without caching it until they are written.
            if (cached?.onDisk == false) return items
            cached = CachedProfiles(file, stamp, items, revision = ++revision, onDisk = !hadLegacyClampingKeys)
            // Rewrites the file without the legacy keys, off this thread.
            if (hadLegacyClampingKeys) scheduleDeferredWrite()
            return items
        }
    }

    /**
     * A damaged file is renamed, not read as "no profiles": the next save would otherwise write
     * the current game alone over the profiles of every other one.
     */
    private fun parseOrSetAside(onLegacyKeys: () -> Unit): List<PerGameSettings> = try {
        parseProfiles(onLegacyKeys)
    } catch (error: JSONException) {
        val aside = File(file.parentFile, "per-game-settings.corrupt-${System.currentTimeMillis()}.json")
        Files.move(file.toPath(), aside.toPath())
        CrashLogger.logError(TAG, "Profiles are unreadable, kept as ${aside.name}", error)
        emptyList()
    }

    private fun parseProfiles(onLegacyKeys: () -> Unit): List<PerGameSettings> {
        val profiles = JSONObject(file.readText()).getJSONArray("profiles")
        return buildList {
            for (index in 0 until profiles.length()) {
                val item = profiles.optJSONObject(index) ?: continue
                if (item.hasLegacyClampingKeys()) onLegacyKeys()
                add(item.toPerGameSettings())
            }
        }
    }

    /**
     * Replaces the profiles in memory (all instances see it at once) and marks them for writing.
     * [change] returns null to change nothing. A file that cannot be read throws here, so it is
     * never overwritten with a partial list. Only memory is touched here: the file is written
     * by [writePending], never under [fileIoLock], so readers on the main thread never wait
     * for the disk.
     */
    private fun commit(change: (List<PerGameSettings>) -> List<PerGameSettings>?) {
        // Pending profiles of another storage root go to their own file before this one's.
        if (synchronized(fileIoLock) { cached?.let { !it.onDisk && it.file != file } } == true) {
            writePending(throwOnError = false)
        }
        synchronized(fileIoLock) {
            val next = change(readProfiles()) ?: return
            cached = CachedProfiles(file, null, next, revision = ++revision, onDisk = false)
        }
    }

    /** Replaces every profile without reading the old ones (they may be unreadable). */
    private fun replaceAll(items: List<PerGameSettings>) {
        synchronized(fileIoLock) {
            cached = CachedProfiles(file, null, items, revision = ++revision, onDisk = false)
        }
        writePending(throwOnError = true)
    }

    /** Keeps what the file will hold: writing drops the fields the profile does not own. */
    private fun List<PerGameSettings>.withSaved(settings: PerGameSettings): List<PerGameSettings> {
        val stored = settings.copy(updatedAt = System.currentTimeMillis()).toJson().toPerGameSettings()
        return (filterNot { it.gameKey == settings.gameKey } + stored).sortedBy { it.gameTitle.lowercase() }
    }

    private data class FileStamp(val modifiedMs: Long, val length: Long) {
        companion object {
            fun of(file: File): FileStamp? =
                if (file.exists()) FileStamp(file.lastModified(), file.length()) else null
        }
    }

    /**
     * The profiles of [file] at [revision]. [onDisk] false: committed, not written yet
     * ([stamp] is then meaningless).
     */
    private class CachedProfiles(
        val file: File,
        val stamp: FileStamp?,
        val items: List<PerGameSettings>,
        val revision: Long,
        val onDisk: Boolean
    )

    companion object {
        /** How long the game menu's changes wait before they are written together. */
        internal const val DEFERRED_WRITE_DELAY_MS = 400L

        private const val TAG = "PerGameSettings"

        /** Serialises read-modify-write sequences for the single profiles file. */
        private val fileMutex = Mutex()

        /**
         * Guards [cached] and [revision] only; held for memory work, never for disk I/O.
         * Lock order: [diskLock] may take [fileIoLock], never the other way round.
         */
        private val fileIoLock = Any()

        /** Serialises file writes. */
        private val diskLock = Any()

        /**
         * The profiles, shared by every instance like the locks: reading a profile
         * no longer parses the whole JSON on each call. Guarded by [fileIoLock].
         */
        private var cached: CachedProfiles? = null
        private var revision = 0L

        /** The newest revision on disk. Guarded by [diskLock]. */
        private var writtenRevision = 0L

        /** Process scope: the deferred write must outlive the screen that made the change. */
        private val deferredScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private var deferredWrite: Job? = null

        private fun scheduleDeferredWrite() {
            synchronized(fileIoLock) {
                deferredWrite?.cancel()
                deferredWrite = deferredScope.launch {
                    delay(DEFERRED_WRITE_DELAY_MS)
                    flushPendingWrites()
                }
            }
        }

        /** Writes profiles saved with [saveDeferred] now. Blocking: call off the main thread. */
        fun flushPendingWrites() = writePending(throwOnError = false)

        /** True while committed profiles are not on disk yet. Tests only. */
        internal val hasPendingWrites: Boolean
            get() = synchronized(fileIoLock) { cached?.onDisk == false }

        /**
         * Writes the newest committed profiles, if they are not on disk yet. Two callers racing
         * here write once: the second finds its revision already written. A failed write leaves
         * the profiles pending, so the next write retries them.
         */
        private fun writePending(throwOnError: Boolean) {
            synchronized(diskLock) {
                val pending = synchronized(fileIoLock) { cached?.takeIf { !it.onDisk } } ?: return
                if (pending.revision <= writtenRevision) return
                try {
                    UiTrace.profileWrite()
                    val json = JSONObject().put(
                        "profiles",
                        JSONArray().apply { pending.items.forEach { put(it.toJson()) } }
                    ).toString()
                    pending.file.parentFile?.mkdirs()
                    pending.file.replaceAtomically { it.write(json.toByteArray(Charsets.UTF_8)) }
                } catch (error: Exception) {
                    if (throwOnError) throw error
                    Log.w(TAG, "Profile write failed; it stays pending", error)
                    return
                }
                writtenRevision = pending.revision
                synchronized(fileIoLock) {
                    // A newer commit made while writing stays pending for its own write.
                    if (cached?.revision == pending.revision) {
                        cached = CachedProfiles(
                            pending.file, FileStamp.of(pending.file), pending.items, pending.revision, onDisk = true
                        )
                    }
                }
            }
        }
    }
}

private val legacyClampingProfileKeys = setOf(
    "enableEeClamping",
    "enableVu0Clamping",
    "enableVu1Clamping"
)

private fun JSONObject.hasLegacyClampingKeys(): Boolean {
    return legacyClampingProfileKeys.any(::has)
}

private fun JSONObject.toPerGameSettings(): PerGameSettings {
    val providedKeys = keys().asSequence().toSet() - legacyClampingProfileKeys
    return PerGameSettings(
        gameKey = optString("gameKey"),
        gameTitle = optString("gameTitle"),
        gameSerial = optString("gameSerial").takeIf { it.isNotBlank() },
        renderer = optInt("renderer", RendererDefaults.AUTO).let(::sanitizeRendererValue),
        gpuDriverType = optInt("gpuDriverType", 0).let { if (it == 1) 1 else 0 },
        customDriverPath = optString("customDriverPath").takeIf { it.isNotBlank() },
        mediatekAngleOpenGl = optBoolean("mediatekAngleOpenGl", false),
        upscaleMultiplier = readUpscaleMultiplier(),
        aspectRatio = optInt("aspectRatio", 1).let(::sanitizeAspectRatioValue),
        localMultiplayerMode = optInt(
            "localMultiplayerMode",
            AppPreferences.LOCAL_MULTIPLAYER_OFF
        ).let(::sanitizeLocalMultiplayerMode),
        showFps = optBoolean("showFps", false),
        fpsOverlayMode = optInt("fpsOverlayMode", AppPreferences.FPS_OVERLAY_MODE_DETAILED),
        racingMode = optBoolean("racingMode", false),
        stickyButtons = optJSONArray("stickyButtons")?.let { array ->
            (0 until array.length()).mapNotNull { index ->
                (array.opt(index) as? String)?.takeIf { it.isNotBlank() }
            }.toSet()
        } ?: emptySet(),
        touchscreenRightStick = optBoolean(
            "touchscreenRightStick",
            AppPreferences.DEFAULT_TOUCHSCREEN_RIGHT_STICK
        ),
        touchscreenRightStickSensitivity = optInt(
            "touchscreenRightStickSensitivity",
            AppPreferences.DEFAULT_TOUCHSCREEN_RIGHT_STICK_SENSITIVITY
        ).coerceIn(
            AppPreferences.TOUCHSCREEN_RIGHT_STICK_SENSITIVITY_MIN,
            AppPreferences.TOUCHSCREEN_RIGHT_STICK_SENSITIVITY_MAX
        ),
        touchscreenLeftStick = optBoolean(
            "touchscreenLeftStick",
            AppPreferences.DEFAULT_TOUCHSCREEN_LEFT_STICK
        ),
        touchscreenLeftStickSensitivity = optInt(
            "touchscreenLeftStickSensitivity",
            AppPreferences.DEFAULT_TOUCHSCREEN_LEFT_STICK_SENSITIVITY
        ).coerceIn(
            AppPreferences.TOUCHSCREEN_RIGHT_STICK_SENSITIVITY_MIN,
            AppPreferences.TOUCHSCREEN_RIGHT_STICK_SENSITIVITY_MAX
        ),
        touchHaptics = optBoolean("touchHaptics", false),
        touchHapticsPreset = optInt("touchHapticsPreset", AppPreferences.DEFAULT_TOUCH_HAPTICS_PRESET)
            .coerceIn(AppPreferences.TOUCH_HAPTICS_PRESET_SOFT, AppPreferences.TOUCH_HAPTICS_PRESET_STRONG),
        gyroMode = optInt("gyroMode", AppPreferences.GYRO_MODE_OFF).coerceIn(AppPreferences.GYRO_MODE_OFF, AppPreferences.GYRO_MODE_STEERING),
        gyroSensitivity = optInt("gyroSensitivity", AppPreferences.DEFAULT_GYRO_SENSITIVITY).coerceIn(25, 300),
        gyroSmoothing = optInt("gyroSmoothing", AppPreferences.DEFAULT_GYRO_SMOOTHING).coerceIn(0, 90),
        gyroInvertX = optBoolean("gyroInvertX", false),
        gyroInvertY = optBoolean("gyroInvertY", false),
        gamepadRightStickUpToR2 = optBoolean("gamepadRightStickUpToR2", false),
        gamepadRightStickDownToL2 = optBoolean("gamepadRightStickDownToL2", false),
        gamepadButtonHaptics = optBoolean("gamepadButtonHaptics", false),
        gamepadStickDeadzone = optInt("gamepadStickDeadzone", AppPreferences.DEFAULT_GAMEPAD_STICK_DEADZONE)
            .coerceIn(0, 35),
        gamepadLeftStickSensitivity = optInt("gamepadLeftStickSensitivity", AppPreferences.DEFAULT_GAMEPAD_STICK_SENSITIVITY)
            .coerceIn(50, 200),
        gamepadRightStickSensitivity = optInt("gamepadRightStickSensitivity", AppPreferences.DEFAULT_GAMEPAD_STICK_SENSITIVITY)
            .coerceIn(50, 200),
        gamepadLeftStickNegativeDeadzone = optInt(
            "gamepadLeftStickNegativeDeadzone",
            AppPreferences.DEFAULT_GAMEPAD_STICK_NEGATIVE_DEADZONE
        ).coerceIn(0, AppPreferences.GAMEPAD_STICK_NEGATIVE_DEADZONE_MAX),
        gamepadRightStickNegativeDeadzone = optInt(
            "gamepadRightStickNegativeDeadzone",
            AppPreferences.DEFAULT_GAMEPAD_STICK_NEGATIVE_DEADZONE
        ).coerceIn(0, AppPreferences.GAMEPAD_STICK_NEGATIVE_DEADZONE_MAX),
        gamepadLeftStickAntiDeadzone = optInt(
            "gamepadLeftStickAntiDeadzone",
            AppPreferences.DEFAULT_GAMEPAD_STICK_ANTI_DEADZONE
        ).coerceIn(0, AppPreferences.GAMEPAD_STICK_ANTI_DEADZONE_MAX),
        gamepadRightStickAntiDeadzone = optInt(
            "gamepadRightStickAntiDeadzone",
            AppPreferences.DEFAULT_GAMEPAD_STICK_ANTI_DEADZONE
        ).coerceIn(0, AppPreferences.GAMEPAD_STICK_ANTI_DEADZONE_MAX),
        gamepadLeftStickCurve = optInt(
            "gamepadLeftStickCurve",
            AppPreferences.DEFAULT_GAMEPAD_STICK_CURVE
        ).coerceIn(AppPreferences.GAMEPAD_STICK_CURVE_MIN, AppPreferences.GAMEPAD_STICK_CURVE_MAX),
        gamepadRightStickCurve = optInt(
            "gamepadRightStickCurve",
            AppPreferences.DEFAULT_GAMEPAD_STICK_CURVE
        ).coerceIn(AppPreferences.GAMEPAD_STICK_CURVE_MIN, AppPreferences.GAMEPAD_STICK_CURVE_MAX),
        gamepadBindingsByPad = decodeGamepadBindingsByPerGameJson(optJSONObject("gamepadBindingsByPad")),
        keyboardMouse = KeyboardMouseSettingsCodec.decode(optJSONObject("keyboardMouse")),
        autoSaveOnExit = optBoolean("autoSaveOnExit", false),
        autoLoadOnStart = optBoolean("autoLoadOnStart", false),
        enableCheats = optBoolean("enableCheats", false),
        frameLimitEnabled = optBoolean("frameLimitEnabled", true),
        targetFps = optInt("targetFps", 0).let { if (it <= 0) 0 else it.coerceIn(20, 120) },
        ntscFramerate = sanitizeRegionFramerate(
            optDouble("ntscFramerate", AppPreferences.DEFAULT_NTSC_FRAMERATE.toDouble()).toFloat(),
            AppPreferences.DEFAULT_NTSC_FRAMERATE
        ),
        palFramerate = sanitizeRegionFramerate(
            optDouble("palFramerate", AppPreferences.DEFAULT_PAL_FRAMERATE.toDouble()).toFloat(),
            AppPreferences.DEFAULT_PAL_FRAMERATE
        ),
        shaderChainOverrideEnabled = if (has("shaderChainOverrideEnabled")) {
            optBoolean("shaderChainOverrideEnabled", false)
        } else {
            null
        },
        shaderChainPreset = optString("shaderChainPreset").trim(),
        audioVolume = AudioDefaults.coerceVolume(
            optInt("audioVolume", AudioDefaults.VOLUME_DEFAULT)
        ),
        audioMuted = optBoolean("audioMuted", false),
        audioOutputLatencyMs = AudioDefaults.coerceOutputLatencyMs(
            optInt("audioOutputLatencyMs", AudioDefaults.OUTPUT_LATENCY_MS_DEFAULT)
        ),
        audioMinimalOutputLatency = optBoolean(
            "audioMinimalOutputLatency",
            AudioDefaults.MINIMAL_OUTPUT_LATENCY_DEFAULT
        ),
        touchControlVisualStyle = if (has("touchControlVisualStyle")) {
            TouchControlVisualStyle.fromPreference(optInt("touchControlVisualStyle"))
        } else {
            null
        },
        touchControlPressEffect = if (has("touchControlPressEffect")) {
            TouchControlPressEffect.fromPreference(optInt("touchControlPressEffect"))
        } else {
            null
        },
        touchControlsLayout = optJSONObject("touchControlsLayout")?.toTouchControlsLayoutProfile(),
        customTouchControls = CustomTouchControlLibrary.decodeOrNull(
            optString("customTouchControls")
        ),
        coreOptions = optJSONObject("coreOptions")?.let { obj ->
            buildMap {
                obj.keys().forEach { optionKey ->
                    obj.optString(optionKey).takeIf { it.isNotBlank() }?.let { put(optionKey, it) }
                }
            }
        } ?: emptyMap(),
        interfaceSettings = optJSONObject("interfaceSettings")?.let { json ->
            runCatching { PerGameInterfaceSettings.decode(json.toString()) }.getOrNull()
        }?.takeIf { it.providedKeys.isNotEmpty() },
        providedKeys = providedKeys,
        updatedAt = optLong("updatedAt", System.currentTimeMillis())
    )
}

private fun PerGameSettings.toJson(): JSONObject {
    return JSONObject().apply {
        put("gameKey", gameKey)
        put("gameTitle", gameTitle)
        put("gameSerial", gameSerial)
        val keys = providedKeys
        fun shouldWrite(key: String): Boolean = keys == null || key in keys
        if (shouldWrite("renderer")) put("renderer", sanitizeRendererValue(renderer))
        if (shouldWrite("gpuDriverType")) put("gpuDriverType", if (gpuDriverType == 1) 1 else 0)
        if (shouldWrite("customDriverPath")) put("customDriverPath", customDriverPath)
        if (shouldWrite("mediatekAngleOpenGl")) put("mediatekAngleOpenGl", mediatekAngleOpenGl)
        if (shouldWrite("upscaleMultiplier")) put("upscaleMultiplier", upscaleMultiplier.toDouble())
        if (shouldWrite("aspectRatio")) put("aspectRatio", sanitizeAspectRatioValue(aspectRatio))
        if (shouldWrite("localMultiplayerMode")) {
            put("localMultiplayerMode", sanitizeLocalMultiplayerMode(localMultiplayerMode))
        }
        if (shouldWrite("showFps")) put("showFps", showFps)
        if (shouldWrite("fpsOverlayMode")) put("fpsOverlayMode", fpsOverlayMode)
        if (shouldWrite("racingMode")) put("racingMode", racingMode)
        if (shouldWrite("stickyButtons")) put("stickyButtons", JSONArray(stickyButtons.sorted()))
        if (shouldWrite("touchscreenRightStick")) put("touchscreenRightStick", touchscreenRightStick)
        if (shouldWrite("touchscreenRightStickSensitivity")) {
            put("touchscreenRightStickSensitivity", touchscreenRightStickSensitivity)
        }
        if (shouldWrite("touchscreenLeftStick")) put("touchscreenLeftStick", touchscreenLeftStick)
        if (shouldWrite("touchscreenLeftStickSensitivity")) {
            put("touchscreenLeftStickSensitivity", touchscreenLeftStickSensitivity)
        }
        if (shouldWrite("touchHaptics")) put("touchHaptics", touchHaptics)
        if (shouldWrite("touchHapticsPreset")) put("touchHapticsPreset", touchHapticsPreset)
        if (shouldWrite("gyroMode")) put("gyroMode", gyroMode)
        if (shouldWrite("gyroSensitivity")) put("gyroSensitivity", gyroSensitivity)
        if (shouldWrite("gyroSmoothing")) put("gyroSmoothing", gyroSmoothing)
        if (shouldWrite("gyroInvertX")) put("gyroInvertX", gyroInvertX)
        if (shouldWrite("gyroInvertY")) put("gyroInvertY", gyroInvertY)
        if (shouldWrite("gamepadRightStickUpToR2")) put("gamepadRightStickUpToR2", gamepadRightStickUpToR2)
        if (shouldWrite("gamepadRightStickDownToL2")) put("gamepadRightStickDownToL2", gamepadRightStickDownToL2)
        if (shouldWrite("gamepadButtonHaptics")) put("gamepadButtonHaptics", gamepadButtonHaptics)
        if (shouldWrite("gamepadStickDeadzone")) put("gamepadStickDeadzone", gamepadStickDeadzone.coerceIn(0, 35))
        if (shouldWrite("gamepadLeftStickSensitivity")) put("gamepadLeftStickSensitivity", gamepadLeftStickSensitivity.coerceIn(50, 200))
        if (shouldWrite("gamepadRightStickSensitivity")) put("gamepadRightStickSensitivity", gamepadRightStickSensitivity.coerceIn(50, 200))
        if (shouldWrite("gamepadLeftStickNegativeDeadzone")) put(
            "gamepadLeftStickNegativeDeadzone",
            gamepadLeftStickNegativeDeadzone.coerceIn(0, AppPreferences.GAMEPAD_STICK_NEGATIVE_DEADZONE_MAX)
        )
        if (shouldWrite("gamepadRightStickNegativeDeadzone")) put(
            "gamepadRightStickNegativeDeadzone",
            gamepadRightStickNegativeDeadzone.coerceIn(0, AppPreferences.GAMEPAD_STICK_NEGATIVE_DEADZONE_MAX)
        )
        if (shouldWrite("gamepadLeftStickAntiDeadzone")) put(
            "gamepadLeftStickAntiDeadzone",
            gamepadLeftStickAntiDeadzone.coerceIn(0, AppPreferences.GAMEPAD_STICK_ANTI_DEADZONE_MAX)
        )
        if (shouldWrite("gamepadRightStickAntiDeadzone")) put(
            "gamepadRightStickAntiDeadzone",
            gamepadRightStickAntiDeadzone.coerceIn(0, AppPreferences.GAMEPAD_STICK_ANTI_DEADZONE_MAX)
        )
        if (shouldWrite("gamepadLeftStickCurve")) put(
            "gamepadLeftStickCurve",
            gamepadLeftStickCurve.coerceIn(AppPreferences.GAMEPAD_STICK_CURVE_MIN, AppPreferences.GAMEPAD_STICK_CURVE_MAX)
        )
        if (shouldWrite("gamepadRightStickCurve")) put(
            "gamepadRightStickCurve",
            gamepadRightStickCurve.coerceIn(AppPreferences.GAMEPAD_STICK_CURVE_MIN, AppPreferences.GAMEPAD_STICK_CURVE_MAX)
        )
        if (shouldWrite("gamepadBindingsByPad") && gamepadBindingsByPad.isNotEmpty()) {
            put("gamepadBindingsByPad", encodeGamepadBindingsPerGameJson(gamepadBindingsByPad))
        }
        if (shouldWrite("keyboardMouse") && keyboardMouse != null) {
            put("keyboardMouse", KeyboardMouseSettingsCodec.encode(keyboardMouse))
        }
        if (shouldWrite("autoSaveOnExit")) put("autoSaveOnExit", autoSaveOnExit)
        if (shouldWrite("autoLoadOnStart")) put("autoLoadOnStart", autoLoadOnStart)
        if (shouldWrite("enableCheats")) put("enableCheats", enableCheats)
        if (shouldWrite("frameLimitEnabled")) put("frameLimitEnabled", frameLimitEnabled)
        if (shouldWrite("targetFps")) put("targetFps", targetFps)
        if (shouldWrite("ntscFramerate")) put("ntscFramerate", ntscFramerate.toDouble())
        if (shouldWrite("palFramerate")) put("palFramerate", palFramerate.toDouble())
        shaderChainOverrideEnabled?.let { overrideEnabled ->
            put("shaderChainOverrideEnabled", overrideEnabled)
            put("shaderChainPreset", shaderChainPreset.trim())
        }
        if (shouldWrite("audioVolume")) put("audioVolume", audioVolume)
        if (shouldWrite("audioMuted")) put("audioMuted", audioMuted)
        if (shouldWrite("audioOutputLatencyMs")) put("audioOutputLatencyMs", audioOutputLatencyMs)
        if (shouldWrite("audioMinimalOutputLatency")) put("audioMinimalOutputLatency", audioMinimalOutputLatency)
        if (coreOptions.isNotEmpty()) {
            put("coreOptions", JSONObject().apply {
                coreOptions.forEach { (optionKey, optionValue) -> put(optionKey, optionValue) }
            })
        }
        if (shouldWrite("touchControlVisualStyle")) {
            touchControlVisualStyle?.let { put("touchControlVisualStyle", it.preferenceValue) }
        }
        if (shouldWrite("touchControlPressEffect")) {
            touchControlPressEffect?.let { put("touchControlPressEffect", it.preferenceValue) }
        }
        if (shouldWrite("touchControlsLayout")) touchControlsLayout?.let { put("touchControlsLayout", it.toJson()) }
        if (shouldWrite("customTouchControls")) {
            customTouchControls?.sanitized()?.let { put("customTouchControls", it.encode()) }
        }
        // Nested inside the profile object so cloud sync never gains a new top-level field.
        if (shouldWrite("interfaceSettings")) {
            interfaceSettings?.sanitized()?.takeIf { it.providedKeys.isNotEmpty() }?.let {
                put("interfaceSettings", JSONObject(it.encode()))
            }
        }
        put("updatedAt", updatedAt)
    }
}

private fun TouchControlsLayoutProfile.toJson(): JSONObject {
    return JSONObject().apply {
        put("dpadOffset", dpadOffset.toJson())
        put("lstickOffset", lstickOffset.toJson())
        put("rstickOffset", rstickOffset.toJson())
        put("actionOffset", actionOffset.toJson())
        put("lbtnOffset", lbtnOffset.toJson())
        put("rbtnOffset", rbtnOffset.toJson())
        put("centerOffset", centerOffset.toJson())
        put(
            "stickScale",
            stickScale.coerceIn(AppPreferences.OVERLAY_CONTROL_SCALE_MIN, AppPreferences.OVERLAY_CONTROL_SCALE_MAX)
        )
        put("controlLayouts", controlLayouts.toJson())
    }
}

private fun JSONObject.toTouchControlsLayoutProfile(): TouchControlsLayoutProfile {
    val stickScale = optInt("stickScale", AppPreferences.OVERLAY_CONTROL_SCALE_DEFAULT)
        .coerceIn(AppPreferences.OVERLAY_CONTROL_SCALE_MIN, AppPreferences.OVERLAY_CONTROL_SCALE_MAX)
    val layouts = optJSONObject("controlLayouts")
        ?.toOverlayControlLayouts()
        ?.takeIf { it.isNotEmpty() }
        ?: AppPreferences.defaultOverlayControlLayouts(stickScale)
    return TouchControlsLayoutProfile(
        dpadOffset = readOffset("dpadOffset", AppPreferences.DEFAULT_DPAD_OFFSET_X to AppPreferences.DEFAULT_DPAD_OFFSET_Y),
        lstickOffset = readOffset("lstickOffset", AppPreferences.DEFAULT_LSTICK_OFFSET_X to AppPreferences.DEFAULT_LSTICK_OFFSET_Y),
        rstickOffset = readOffset("rstickOffset", AppPreferences.DEFAULT_RSTICK_OFFSET_X to AppPreferences.DEFAULT_RSTICK_OFFSET_Y),
        actionOffset = readOffset("actionOffset", AppPreferences.DEFAULT_ACTION_OFFSET_X to AppPreferences.DEFAULT_ACTION_OFFSET_Y),
        lbtnOffset = readOffset("lbtnOffset", AppPreferences.DEFAULT_LBTN_OFFSET_X to AppPreferences.DEFAULT_LBTN_OFFSET_Y),
        rbtnOffset = readOffset("rbtnOffset", AppPreferences.DEFAULT_RBTN_OFFSET_X to AppPreferences.DEFAULT_RBTN_OFFSET_Y),
        centerOffset = readOffset("centerOffset", AppPreferences.DEFAULT_CENTER_OFFSET_X to AppPreferences.DEFAULT_CENTER_OFFSET_Y),
        stickScale = stickScale,
        controlLayouts = layouts
    )
}

private fun Pair<Float, Float>.toJson(): JSONObject {
    return JSONObject()
        .put("x", first.toDouble())
        .put("y", second.toDouble())
}

private fun JSONObject.readOffset(key: String, fallback: Pair<Float, Float>): Pair<Float, Float> {
    val json = optJSONObject(key) ?: return fallback
    return json.optDouble("x", fallback.first.toDouble()).toFloat() to
        json.optDouble("y", fallback.second.toDouble()).toFloat()
}

private fun Map<String, OverlayControlLayout>.toJson(): JSONObject {
    return JSONObject().apply {
        forEach { (id, layout) ->
            put(id, layout.toJson())
        }
    }
}

private fun JSONObject.toOverlayControlLayouts(): Map<String, OverlayControlLayout> {
    return keys().asSequence().associateWith { id ->
        optJSONObject(id)?.toOverlayControlLayout() ?: OverlayControlLayout()
    }
}

private fun OverlayControlLayout.toJson(): JSONObject {
    return JSONObject()
        .put("offset", offset.toJson())
        .put(
            "scale",
            scale.coerceIn(AppPreferences.OVERLAY_CONTROL_SCALE_MIN, AppPreferences.OVERLAY_CONTROL_SCALE_MAX)
        )
        .put("widthScale", widthScale.coerceIn(100, 240))
        .put(
            "opacity",
            opacity.coerceIn(
                AppPreferences.OVERLAY_CONTROL_OPACITY_MIN,
                AppPreferences.OVERLAY_CONTROL_OPACITY_MAX
            )
        )
        .put("visible", visible)
        .put("surfaceOnly", surfaceOnly)
}

private fun JSONObject.toOverlayControlLayout(): OverlayControlLayout {
    return OverlayControlLayout(
        offset = readOffset("offset", 0f to 0f),
        scale = optInt("scale", AppPreferences.OVERLAY_CONTROL_SCALE_DEFAULT)
            .coerceIn(AppPreferences.OVERLAY_CONTROL_SCALE_MIN, AppPreferences.OVERLAY_CONTROL_SCALE_MAX),
        widthScale = optInt("widthScale", 100).coerceIn(100, 240),
        opacity = optInt("opacity", AppPreferences.OVERLAY_CONTROL_OPACITY_DEFAULT)
            .coerceIn(
                AppPreferences.OVERLAY_CONTROL_OPACITY_MIN,
                AppPreferences.OVERLAY_CONTROL_OPACITY_MAX
            ),
        visible = optBoolean("visible", true),
        surfaceOnly = optBoolean("surfaceOnly", false)
    )
}

private fun sanitizeRendererValue(value: Int): Int {
    return RendererDefaults.normalizeAndroidRenderer(value)
}

private fun sanitizeAspectRatioValue(value: Int): Int {
    return if (value in 0..4) value else 1
}

private fun sanitizeLocalMultiplayerMode(value: Int): Int {
    return value.coerceIn(
        AppPreferences.LOCAL_MULTIPLAYER_OFF,
        AppPreferences.LOCAL_MULTIPLAYER_HORIZONTAL_CROP_SWAPPED
    )
}

private fun sanitizeRegionFramerate(value: Float, fallback: Float): Float {
    return if (value.isFinite()) value.coerceIn(20f, 120f) else fallback
}

private fun JSONObject.readUpscaleMultiplier(): Float {
    val doubleValue = optDouble("upscaleMultiplier", Double.NaN)
    return when {
        !doubleValue.isNaN() -> doubleValue.toFloat()
        has("upscaleMultiplier") -> optInt("upscaleMultiplier", UPSCALE_DEFAULT.toInt()).toFloat()
        else -> UPSCALE_DEFAULT
    }.let(::normalizeUpscale)
}

private fun decodeGamepadBindingsByPerGameJson(json: JSONObject?): Map<Int, Map<String, Int>> {
    if (json == null) return emptyMap()
    return runCatching {
        val result = mutableMapOf<Int, Map<String, Int>>()
        json.keys().forEach { key ->
            val padIndex = key.toIntOrNull() ?: return@forEach
            val bindingsObj = json.optJSONObject(key) ?: return@forEach
            val bindings = mutableMapOf<String, Int>()
            bindingsObj.keys().forEach { actionId ->
                val keyCode = bindingsObj.optInt(actionId, Int.MIN_VALUE)
                if (keyCode != Int.MIN_VALUE) bindings[actionId] = keyCode
            }
            if (bindings.isNotEmpty()) result[padIndex.coerceIn(0, 1)] = bindings
        }
        result
    }.getOrDefault(emptyMap())
}

private fun encodeGamepadBindingsPerGameJson(bindingsByPad: Map<Int, Map<String, Int>>): JSONObject {
    return JSONObject().apply {
        bindingsByPad.toSortedMap().forEach { (padIndex, bindings) ->
            if (bindings.isEmpty()) return@forEach
            put(
                padIndex.toString(),
                JSONObject().apply {
                    bindings.toSortedMap().forEach { (actionId, keyCode) ->
                        put(actionId, keyCode)
                    }
                }
            )
        }
    }
}
