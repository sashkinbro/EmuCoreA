// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorea.xmb

/**
 * Entry point to the native XMB renderer. The library is loaded when this
 * object is first touched; nothing here initializes the emulation core.
 */
object XmbNative {
    init {
        System.loadLibrary("emucorea_xmb")
    }

    external fun nativeVersion(): String

    external fun nativeSetResourceRoot(path: String)

    external fun nativeResourceRoot(): String

    external fun nativeInit(): Boolean

    external fun nativeResize(width: Int, height: Int)

    external fun nativeDraw()

    external fun nativeSetGames(
        titles: Array<String>,
        icons: Array<String>,
        pic1s: Array<String>,
        pic0s: Array<String>,
        wavs: Array<String>,
        serials: Array<String>,
        versions: Array<String>,
        sysVersions: Array<String>,
        regions: Array<String>,
        sizes: Array<String>,
        dates: Array<String>,
    )

    external fun nativeSetSaves(
        titles: Array<String>,
        slots: Array<String>,
        dates: Array<String>,
        sizes: Array<String>,
        previews: Array<String>,
        saves: Array<String>,
        games: Array<String>,
    )

    external fun nativeSetBattery(level: Int, charging: Boolean)

    external fun nativeSetStrings(keys: Array<String>, values: Array<String>)

    external fun nativeSetStorageInfo(freeSpaceText: String, deviceName: String)

    external fun nativeSetGamesLoading(loading: Boolean)

    external fun nativeSetSavesLoading(loading: Boolean)

    external fun nativeSetNetworkStatus(connected: Boolean)

    external fun nativeSetWirelessStatus(
        wifiConnected: Boolean,
        bluetoothEnabled: Boolean,
        bluetoothConnected: Boolean,
        audioMuted: Boolean,
    )

    external fun nativeTriggerTransition(kind: Int)

    external fun nativeSetTouchMode(active: Boolean, showTutorial: Boolean)

    /** On a TV: no touch rows; [remote] shows the keys of a remote. */
    external fun nativeSetTvMode(tv: Boolean, remote: Boolean)

    external fun nativeTouchTap(normX: Float, normY: Float)

    external fun nativeTouchSwipe(direction: Int)

    external fun nativeSetSettings(
        themeStyle: Int,
        colorIndex: Int,
        bgMode: Int,
        waveMode: Int,
        keyTone: Boolean,
        bgmEnabled: Boolean,
        dateFormat: Int,
        time24h: Boolean,
        swapConfirm: Boolean,
        avlsEnabled: Boolean,
        keepScreenMode: Int,
        aspectMode: Int,
        slideshowSpeed: Int,
        slideshowEffect: Int,
        parentalLevel: Int,
        adhocChannel: Int,
        rssAutoUpdate: Boolean,
        touchControlsEnabled: Boolean = true,
        sequentialPlayback: Boolean = true,
        wlanPowerSave: Boolean = true,
    )

    external fun nativeGetState(): IntArray

    external fun nativeSetState(category: Int, item: Int)

    external fun nativeKey(key: Int)

    external fun nativeUpdateIconVideoFrame(gameIndex: Int, rgba: ByteArray, width: Int, height: Int)

    external fun nativeClearIconVideo()

    external fun nativeDecodeAt3(at3Path: String, wavPath: String): Boolean

    external fun nativeDecodeAt3Bytes(at3Bytes: ByteArray, wavPath: String): Boolean

    /**
     * Builds the XMB resource tree into [outDir] from an unpacked flash0 directory.
     * Returns "" on success, otherwise a short English error. Blocking; call off the UI thread.
     */
    external fun nativeExtractResources(flash0Dir: String, outDir: String): String

    external fun nativeShutdown()
}
