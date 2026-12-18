package com.nextqubit.nexiris.reels

import com.nextqubit.nexiris.data.DeviceEvent
import com.nextqubit.nexiris.data.PlaybackEntry
import com.nextqubit.nexiris.data.ReelView
import com.nextqubit.nexiris.data.SessionNote
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Reels minutes per hour of the day, one row per day. */
data class HeatmapRow(val day: LocalDate, val msByHour: LongArray)

data class MorningStart(val day: LocalDate, val firstUnlock: Long, val firstReel: Long?) {
    val minutesToFirstReel: Long? get() = firstReel?.let { (it - firstUnlock) / 60_000 }
}

data class FatiguePoint(val label: String, val reels: Int, val avgDwellMs: Long, val skipRate: Double)

/** A song you met in Reels and then played yourself. */
data class SongCrossover(
    val song: String,
    val artist: String?,
    val reelsSeen: Int,
    val firstSeenInReels: Long,
    val plays: Int,
    val firstPlayedAt: Long,
    val playedIn: String,
)

data class MoodByTime(val label: String, val sessions: Int, val avgMood: Double)

data class HabitReport(
    val heatmap: List<HeatmapRow> = emptyList(),
    val peakHour: Int? = null,
    val peakAvgMsPerDay: Long = 0,
    val mornings: List<MorningStart> = emptyList(),
    val pickupsPerDay: List<Pair<LocalDate, Int>> = emptyList(),
    val fatigue: List<FatiguePoint> = emptyList(),
    val zombieStreaksPerDay: List<Pair<LocalDate, Int>> = emptyList(),
    val songs: List<SongCrossover> = emptyList(),
    val moodByTime: List<MoodByTime> = emptyList(),
) {
    /** Share of mornings on which Reels came within 15 minutes of the first unlock. */
    val quickMorningShare: Double?
        get() = mornings.takeIf { it.isNotEmpty() }?.let { m -> m.count { (it.minutesToFirstReel ?: Long.MAX_VALUE) <= 15 }.toDouble() / m.size }
}

/** Habits from the data Nexiris already has. Pure functions; unit-tested. */
object HabitAnalyzer {
    private const val SKIP_MS = 2_000L
    private const val ZOMBIE_STREAK = 8
    private const val MORNING_FROM_HOUR = 4

    fun analyze(
        reels: List<ReelView>,
        playback: List<PlaybackEntry>,
        device: List<DeviceEvent>,
        notes: List<SessionNote>,
        days: List<LocalDate>,
        zone: ZoneId = ZoneId.systemDefault(),
    ): HabitReport {
        val sorted = reels.sortedBy { it.startedAt }
        val heatmap = heatmap(sorted, days, zone)
        val byHour = LongArray(24).also { total -> heatmap.forEach { row -> row.msByHour.forEachIndexed { h, ms -> total[h] += ms } } }
        val peak = byHour.indices.maxByOrNull { byHour[it] }?.takeIf { byHour[it] > 0 }
        return HabitReport(
            heatmap = heatmap,
            peakHour = peak,
            peakAvgMsPerDay = peak?.let { byHour[it] / days.size.coerceAtLeast(1) } ?: 0,
            mornings = mornings(sorted, device, days, zone),
            pickupsPerDay = days.map { d -> d to device.count { it.type == DeviceEvent.TYPE_UNLOCK && day(it.time, zone) == d } },
            fatigue = fatigue(sorted),
            zombieStreaksPerDay = zombieStreaks(sorted, days, zone),
            songs = songs(sorted, playback),
            moodByTime = moodByTime(notes, zone),
        )
    }

    private fun day(t: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(t).atZone(zone).toLocalDate()
    private fun hour(t: Long, zone: ZoneId): Int = Instant.ofEpochMilli(t).atZone(zone).hour

    private fun heatmap(reels: List<ReelView>, days: List<LocalDate>, zone: ZoneId): List<HeatmapRow> =
        days.map { d ->
            val row = LongArray(24)
            reels.filter { day(it.startedAt, zone) == d }.forEach { row[hour(it.startedAt, zone)] += it.dwellMs }
            HeatmapRow(d, row)
        }

    /** First unlock after 4 am each day, and the first reel after it that same day. */
    private fun mornings(reels: List<ReelView>, device: List<DeviceEvent>, days: List<LocalDate>, zone: ZoneId): List<MorningStart> =
        days.mapNotNull { d ->
            val unlocks = device.filter { it.type == DeviceEvent.TYPE_UNLOCK && day(it.time, zone) == d && hour(it.time, zone) >= MORNING_FROM_HOUR }
            val first = unlocks.minByOrNull { it.time } ?: return@mapNotNull null
            val reel = reels.firstOrNull { it.startedAt >= first.time && day(it.startedAt, zone) == d }
            MorningStart(d, first.time, reel?.startedAt)
        }

    /** Average time per reel and skip rate, by how deep into a session the reel was. */
    private fun fatigue(reels: List<ReelView>): List<FatiguePoint> {
        val buckets = listOf("Reels 1–10" to (0 until 10), "11–25" to (10 until 25), "26–50" to (25 until 50), "51+" to (50 until Int.MAX_VALUE))
        val bySession = FeedAnalyzer.sessionsOf(reels).map { s -> s.filter { !it.isAd } }
        return buckets.mapNotNull { (label, range) ->
            val inBucket = bySession.flatMap { s -> s.filterIndexed { i, _ -> i in range } }
            if (inBucket.size < 5) return@mapNotNull null
            FatiguePoint(
                label = label,
                reels = inBucket.size,
                avgDwellMs = inBucket.sumOf { it.dwellMs } / inBucket.size,
                skipRate = inBucket.count { it.dwellMs < SKIP_MS }.toDouble() / inBucket.size,
            )
        }
    }

    private fun zombieStreaks(reels: List<ReelView>, days: List<LocalDate>, zone: ZoneId): List<Pair<LocalDate, Int>> {
        val counts = HashMap<LocalDate, Int>()
        for (session in FeedAnalyzer.sessionsOf(reels)) {
            var run = 0
            for (v in session.filter { !it.isAd }) {
                if (v.dwellMs < SKIP_MS) {
                    run++
                    if (run == ZOMBIE_STREAK) counts.merge(day(v.startedAt, zone), 1, Int::plus)
                } else {
                    run = 0
                }
            }
        }
        return days.map { it to (counts[it] ?: 0) }
    }

    // ---- Reels → your playlist ------------------------------------------------------------

    internal fun normalize(s: String): String = s.lowercase()
        .replace(Regex("\\(.*?\\)|\\[.*?]"), " ") // "(Slowed Down Version)", "[Official Video]"
        .replace(Regex("[^\\p{L}\\p{M}\\p{N}]+"), " ")
        .trim()
        .replace(Regex("\\s+"), " ")

    /** "Artist · Song" or "Song · Artist": both orders are tried. "Original audio" is not a song. */
    internal fun songCandidates(audio: String): List<Pair<String, String?>> {
        if (audio.contains("original audio", true) || audio.contains("original sound", true)) return emptyList()
        val parts = audio.split(" · ").map { it.trim() }.filter { it.isNotEmpty() }
        return when (parts.size) {
            0 -> emptyList()
            1 -> listOf(parts[0] to null)
            else -> listOf(parts[1] to parts[0], parts[0] to parts[1])
        }
    }

    internal fun songs(reels: List<ReelView>, playback: List<PlaybackEntry>): List<SongCrossover> {
        val music = playback.filter { it.packageName != "com.instagram.android" }
        data class Seen(val song: String, val artist: String?, var count: Int, val first: Long)
        val seen = LinkedHashMap<String, Seen>()
        val candidatesByKey = HashMap<String, List<Pair<String, String?>>>()
        for (r in reels) {
            val audio = r.audio ?: continue
            val cands = songCandidates(audio).takeIf { it.isNotEmpty() } ?: continue
            val key = normalize(audio)
            candidatesByKey[key] = cands
            seen.getOrPut(key) { Seen(cands[0].first, cands[0].second, 0, r.startedAt) }.count++
        }

        val out = mutableListOf<SongCrossover>()
        for ((key, s) in seen) {
            val cands = candidatesByKey.getValue(key)
            val plays = music.filter { p ->
                p.startedAt > s.first && cands.any { (song, artist) -> matches(p, song, artist) }
            }
            if (plays.isEmpty()) continue
            val (song, artist) = cands.firstOrNull { (song, artist) -> plays.any { matches(it, song, artist) } } ?: cands[0]
            out += SongCrossover(song, artist, s.count, s.first, plays.size, plays.minOf { it.startedAt }, plays.first().packageName)
        }
        return out.sortedByDescending { it.plays }
    }

    private fun matches(p: PlaybackEntry, song: String, artist: String?): Boolean {
        val s = normalize(song)
        if (s.length < 3) return false
        val title = normalize(p.title)
        if (!(" $title ").contains(" $s ")) return false
        if (artist == null) return s.length >= 8
        val a = normalize(artist)
        return normalize(p.artist.orEmpty()).contains(a) || title.contains(a) || s.length >= 8
    }

    private fun moodByTime(notes: List<SessionNote>, zone: ZoneId): List<MoodByTime> {
        fun bucket(h: Int) = when (h) {
            in 5 until 12 -> "Morning"
            in 12 until 17 -> "Afternoon"
            in 17 until 22 -> "Evening"
            else -> "Night"
        }
        return notes.filter { it.mood != null }
            .groupBy { bucket(hour(it.startedAt, zone)) }
            .map { (label, l) -> MoodByTime(label, l.size, l.map { it.mood!! }.average()) }
            .sortedBy { listOf("Morning", "Afternoon", "Evening", "Night").indexOf(it.label) }
    }
}
