package com.sbro.emucorea.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

class GameStatsPeriodsTest {

    @Test
    fun `iso week keys match the cloud function`() {
        assertEquals("W_2026-W01", GameStatsPeriods.weekKey(utc(2025, 12, 29, 12)))
        assertEquals("W_2026-W01", GameStatsPeriods.weekKey(utc(2026, 1, 1, 0)))
        assertEquals("W_2026-W01", GameStatsPeriods.weekKey(utc(2026, 1, 4, 23)))
        assertEquals("W_2026-W02", GameStatsPeriods.weekKey(utc(2026, 1, 5, 0)))
        assertEquals("W_2026-W40", GameStatsPeriods.weekKey(utc(2026, 10, 3, 0)))
        assertEquals("W_2026-W53", GameStatsPeriods.weekKey(utc(2026, 12, 31, 0)))
        assertEquals("W_2026-W53", GameStatsPeriods.weekKey(utc(2027, 1, 1, 0)))
    }

    @Test
    fun `month keys are zero padded`() {
        assertEquals("M_2026-01", GameStatsPeriods.monthKey(utc(2026, 1, 31, 23)))
        assertEquals("M_2026-10", GameStatsPeriods.monthKey(utc(2026, 10, 3, 0)))
        assertEquals("M_2026-12", GameStatsPeriods.monthKey(utc(2026, 12, 1, 0)))
    }

    @Test
    fun `expire timestamps are after the period end`() {
        val weekExpire = GameStatsPeriods.weekExpireAtMs(utc(2026, 10, 3, 0))
        assertTrue(weekExpire > utc(2026, 10, 5, 0))
        val monthExpire = GameStatsPeriods.monthExpireAtMs(utc(2026, 10, 3, 0))
        assertTrue(monthExpire > utc(2026, 11, 1, 0))
    }

    @Test
    fun `period document id uses the counter key`() {
        assertEquals(
            "ULUS-10041_W_2026-W40",
            GameStatsPeriods.periodStatDocId("ULUS-10041", "W_2026-W40")
        )
    }

    private fun utc(year: Int, month: Int, day: Int, hour: Int): Long {
        return LocalDate.of(year, month, day)
            .atTime(LocalTime.of(hour, 0))
            .toInstant(ZoneOffset.UTC)
            .toEpochMilli()
    }
}

class GameStatsKeyTest {

    @Test
    fun `accepts normalized serial keys`() {
        assertTrue(isValidGameStatKey("ULUS-10041"))
        assertTrue(isValidGameStatKey("UCUS_98632"))
        assertTrue(isValidGameStatKey("ULES-00151"))
    }

    @Test
    fun `rejects malformed keys`() {
        assertFalse(isValidGameStatKey(null))
        assertFalse(isValidGameStatKey(""))
        assertFalse(isValidGameStatKey("ulus-10041"))
        assertFalse(isValidGameStatKey("ULUS 10041"))
        assertFalse(isValidGameStatKey("ULUS.10041"))
        assertFalse(isValidGameStatKey("A".repeat(33)))
    }
}

class GameTopGroupingTest {

    @Test
    fun `merges regional serials of the same game`() {
        val us = TopGameStat(
            key = "ULUS-10041",
            serial = "ULUS-10041",
            title = "Grand Theft Auto: Liberty City Stories",
            totalPlayTimeMs = 1_000L,
            sessions = 2,
            players = 1,
            lastPlayedAtMs = 100L,
            igdbId = 42L
        )
        val eu = us.copy(
            key = "ULES-00151",
            serial = "ULES-00151",
            totalPlayTimeMs = 500L,
            sessions = 1,
            players = 1,
            lastPlayedAtMs = 200L
        )

        val grouped = groupTopGames(listOf(us, eu))

        assertEquals(1, grouped.size)
        assertEquals("ULUS-10041", grouped.first().key)
        assertEquals(1_500L, grouped.first().totalPlayTimeMs)
        assertEquals(3, grouped.first().sessions)
        assertEquals(2, grouped.first().players)
        assertEquals(200L, grouped.first().lastPlayedAtMs)
    }

    @Test
    fun `keeps unresolved games separate and sorts by time`() {
        val unresolved = TopGameStat(
            key = "ULJM-05500",
            serial = "ULJM-05500",
            title = "Unknown",
            totalPlayTimeMs = 900L,
            sessions = 1,
            players = 1,
            lastPlayedAtMs = null,
            igdbId = null
        )
        val resolved = TopGameStat(
            key = "ULUS-10041",
            serial = "ULUS-10041",
            title = "GTA LCS",
            totalPlayTimeMs = 1_000L,
            sessions = 1,
            players = 1,
            lastPlayedAtMs = 1L,
            igdbId = 42L
        )

        val grouped = groupTopGames(listOf(unresolved, resolved))

        assertEquals(2, grouped.size)
        assertEquals("ULUS-10041", grouped[0].key)
        assertEquals("ULJM-05500", grouped[1].key)
    }
}

class PendingGameStatsTest {

    @Test
    fun `pending stats merge per game and period`() {
        val day = 1_800_000_000_000L
        fun delta(ms: Long, at: Long, first: Boolean = false) =
            GameStatsDelta("ULUS-10041", "ULUS-10041", "A", ms, 1L, at, first)
        val merged = mergePendingGameStats(listOf(delta(1_000, day, true)), listOf(delta(2_000, day + 1_000)))
        assertEquals(1, merged.size)
        assertEquals(3_000L, merged[0].durationMs)
        assertEquals(2L, merged[0].sessions)
        assertTrue(merged[0].firstPlay)
        assertEquals(day + 1_000, merged[0].lastPlayedAtMs)
        // Another ISO week/month stays separate so the period documents stay correct.
        assertEquals(2, mergePendingGameStats(merged, listOf(delta(500, day + 40L * 86_400_000L))).size)
        assertEquals(50, mergePendingGameStats(emptyList(), (0 until 80).map {
            GameStatsDelta("K$it", null, "t", 1, 1, day, false)
        }).size)
    }
}
