// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorea.core

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import com.sbro.emucorea.data.AchievementSound

/** The short sounds of RetroAchievements, loaded while a game runs. */
class AchievementSounds(context: Context) {
    private val appContext = context.applicationContext
    private var pool: SoundPool? = null
    private var samples: Map<AchievementSound, Int> = emptyMap()

    @Synchronized
    fun load() {
        if (pool != null) return
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val created = SoundPool.Builder().setMaxStreams(2).setAudioAttributes(attributes).build()
        pool = created
        // PPSSPP's own two sounds; it has none for a game that was recognised.
        samples = listOf(
            AchievementSound.UNLOCK to "sfx_achievement_unlocked.wav",
            AchievementSound.LEADERBOARD to "sfx_leaderbord_submitted.wav"
        ).mapNotNull { (sound, asset) ->
            runCatching { appContext.assets.openFd(asset).use { sound to created.load(it, 1) } }.getOrNull()
        }.toMap()
    }

    /** Silent while the game is muted. */
    @Synchronized
    fun play(sound: AchievementSound) {
        if (EmulatorBridge.isGameAudioMuted()) return
        val id = samples[sound] ?: return
        val _ = pool?.play(id, 1f, 1f, 1, 0, 1f)
    }

    @Synchronized
    fun release() {
        pool?.release()
        pool = null
        samples = emptyMap()
    }
}
