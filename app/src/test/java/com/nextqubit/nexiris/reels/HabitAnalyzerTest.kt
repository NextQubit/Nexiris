package com.nextqubit.nexiris.reels

import com.nextqubit.nexiris.data.DeviceEvent
import com.nextqubit.nexiris.data.PlaybackEntry
import com.nextqubit.nexiris.data.ReelView
import com.nextqubit.nexiris.data.SessionNote
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

class HabitAnalyzerTest {
    private val zone = ZoneOffset.UTC
    private val day = LocalDate.of(2026, 12, 17)
    private var id = 0

    private fun at(h: Int, m: Int = 0) = LocalDateTime.of(day, java.time.LocalTime.of(h, m)).toInstant(zone).toEpochMilli()

    private fun reel(start: Long, dwell: Long = 5_000, audio: String? = null, ad: Boolean = false) = ReelView(
        id = "r${id++}", packageName = "com.instagram.android", surface = "Instagram Reels", creator = "c", caption = null,
        audio = audio, hashtags = "", topic = "Other", isAd = ad, adLabel = null, adCta = null,
        adFormat = null, adCategory = null, startedAt = start, endedAt = start + dwell, dwellMs = dwell,
    )

    /** A run of reels back to back from [start]. */
    private fun session(start: Long, dwells: List<Long>): List<ReelView> {
        var t = start
        return dwells.map { d -> reel(t, d).also { t += d } }
    }

    private fun play(start: Long, title: String, artist: String?, pkg: String = "com.spotify.music") =
        PlaybackEntry("p${id++}", pkg, title, artist, null, null, start, start + 60_000, 60_000)

    @Test fun heatmapPutsMinutesInTheRightHourAndFindsThePeak() {
        val reels = session(at(22, 10), List(60) { 10_000L }) + session(at(8), List(6) { 10_000L })
        val r = HabitAnalyzer.analyze(reels, emptyList(), emptyList(), emptyList(), listOf(day), zone)
        assertEquals(600_000L, r.heatmap.single().msByHour[22])
        assertEquals(60_000L, r.heatmap.single().msByHour[8])
        assertEquals(22, r.peakHour)
    }

    @Test fun morningStartIsFirstUnlockAfterFourToFirstReel() {
        val device = listOf(
            DeviceEvent("u1", DeviceEvent.TYPE_UNLOCK, at(2)), // a night unlock is not the morning
            DeviceEvent("u2", DeviceEvent.TYPE_UNLOCK, at(7, 0)),
            DeviceEvent("u3", DeviceEvent.TYPE_UNLOCK, at(7, 30)),
        )
        val reels = listOf(reel(at(1)), reel(at(7, 6)))
        val r = HabitAnalyzer.analyze(reels, emptyList(), device, emptyList(), listOf(day), zone)
        assertEquals(6L, r.mornings.single().minutesToFirstReel)
        assertEquals(1.0, r.quickMorningShare!!, 0.001)
        assertEquals(3, r.pickupsPerDay.single().second)
    }

    @Test fun noReelAfterUnlockMeansNoMorningReel() {
        val device = listOf(DeviceEvent("u", DeviceEvent.TYPE_UNLOCK, at(7)))
        val r = HabitAnalyzer.analyze(emptyList(), emptyList(), device, emptyList(), listOf(day), zone)
        assertNull(r.mornings.single().minutesToFirstReel)
        assertEquals(0.0, r.quickMorningShare!!, 0.001)
    }

    @Test fun fatigueShowsShorterDwellDeeperIntoTheSession() {
        val dwells = List(10) { 8_000L } + List(15) { 5_000L } + List(25) { 3_000L } + List(20) { 1_000L }
        val r = HabitAnalyzer.analyze(session(at(21), dwells), emptyList(), emptyList(), emptyList(), listOf(day), zone)
        assertEquals(listOf(8_000L, 5_000L, 3_000L, 1_000L), r.fatigue.map { it.avgDwellMs })
        assertEquals(1.0, r.fatigue.last().skipRate, 0.001)
    }

    @Test fun zombieStreakCountsOncePerRunOfEightQuickSkips() {
        val dwells = List(20) { 1_000L } + listOf(10_000L) + List(8) { 1_500L } + List(5) { 1_000L }
        val r = HabitAnalyzer.analyze(session(at(23), dwells), emptyList(), emptyList(), emptyList(), listOf(day), zone)
        assertEquals(2, r.zombieStreaksPerDay.single().second)
    }

    @Test fun songCandidatesTryBothOrdersAndSkipOriginalAudio() {
        assertEquals(
            listOf("Kesariya" to "Arijit Singh", "Arijit Singh" to "Kesariya"),
            HabitAnalyzer.songCandidates("Arijit Singh · Kesariya"),
        )
        assertTrue(HabitAnalyzer.songCandidates("someone · Original audio").isEmpty())
    }

    @Test fun reelSongPlayedLaterInAMusicAppIsACrossover() {
        val reels = listOf(
            reel(at(9), audio = "Arijit Singh · Kesariya"),
            reel(at(10), audio = "Arijit Singh · Kesariya"),
            reel(at(11), audio = "Some Band · Unheard Song"),
        )
        val playback = listOf(
            play(at(8), "Kesariya", "Arijit Singh"), // before Reels: not a crossover
            play(at(20), "Kesariya (From \"Brahmastra\")", "Pritam, Arijit Singh"),
            play(at(21), "Kesariya", "Arijit Singh"),
        )
        val songs = HabitAnalyzer.songs(reels, playback)
        assertEquals(1, songs.size)
        assertEquals("Kesariya", songs.single().song)
        assertEquals(2, songs.single().reelsSeen)
        assertEquals(2, songs.single().plays)
    }

    @Test fun shortTitleNeedsTheArtistToMatch() {
        val reels = listOf(reel(at(9), audio = "Band X · Home"))
        val playback = listOf(play(at(20), "Home", "Someone Else"))
        assertTrue(HabitAnalyzer.songs(reels, playback).isEmpty())
    }

    @Test fun moodIsAveragedByTimeOfDay() {
        fun note(h: Int, mood: Int?) = SessionNote("n${id++}", "ig", "Instagram Reels", at(h), null, null, mood)
        val r = HabitAnalyzer.analyze(
            emptyList(), emptyList(), emptyList(),
            listOf(note(9, 1), note(10, 0), note(23, -1), note(1, -1), note(20, null)),
            listOf(day), zone,
        )
        assertEquals(listOf("Morning", "Night"), r.moodByTime.map { it.label })
        assertEquals(0.5, r.moodByTime[0].avgMood, 0.001)
        assertEquals(-1.0, r.moodByTime[1].avgMood, 0.001)
    }
}
