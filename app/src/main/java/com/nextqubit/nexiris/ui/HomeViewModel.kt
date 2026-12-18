package com.nextqubit.nexiris.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import android.os.Build
import com.nextqubit.nexiris.BuildConfigInfo
import com.nextqubit.nexiris.container
import com.nextqubit.nexiris.crashLog
import com.nextqubit.nexiris.data.LabelCount
import com.nextqubit.nexiris.data.PackageTotal
import com.nextqubit.nexiris.data.PlaybackEntry
import com.nextqubit.nexiris.data.CreatorCount
import com.nextqubit.nexiris.data.CreatorRef
import com.nextqubit.nexiris.data.CreatorTopic
import com.nextqubit.nexiris.data.EngagementTotals
import com.nextqubit.nexiris.data.SensorEvent
import com.nextqubit.nexiris.data.SurfaceSummary
import com.nextqubit.nexiris.privacy.AppData
import com.nextqubit.nexiris.privacy.SensorMonitor
import com.nextqubit.nexiris.data.NudgeEvent
import com.nextqubit.nexiris.reels.AlgorithmAnalyzer
import com.nextqubit.nexiris.reels.AlgorithmReport
import com.nextqubit.nexiris.reels.FeedAnalyzer
import com.nextqubit.nexiris.reels.FeedInsights
import com.nextqubit.nexiris.reels.HabitAnalyzer
import com.nextqubit.nexiris.reels.HabitReport
import com.nextqubit.nexiris.reels.NotificationAnalyzer
import com.nextqubit.nexiris.reels.NotificationReport
import com.nextqubit.nexiris.reels.RetopicWorker
import com.nextqubit.nexiris.reels.TopicClassifier
import com.nextqubit.nexiris.reels.TrackedApps
import com.nextqubit.nexiris.data.TitleTotal
import com.nextqubit.nexiris.util.PermissionState
import com.nextqubit.nexiris.util.DataKeeper
import com.nextqubit.nexiris.util.Permissions
import com.nextqubit.nexiris.util.UsageReport
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

enum class StatsRange(val label: String, private val daysBack: Long) {
    TODAY("Today", 0),
    WEEK("Last 7 days", 6);

    fun startMillis(): Long = LocalDate.now()
        .minusDays(daysBack)
        .atStartOfDay(ZoneId.systemDefault())
        .toInstant()
        .toEpochMilli()
}

data class AppTime(val label: String, val totalMs: Long)
data class TitleRow(val title: String, val subtitle: String, val totalMs: Long, val plays: Int)
data class RecentRow(val title: String, val subtitle: String, val playedMs: Long, val at: Long)

data class ReelRow(
    val creator: String?,
    val title: String,
    val subtitle: String,
    val dwellMs: Long,
    val isAd: Boolean,
    val at: Long,
)

data class ReelsUiState(
    val totalReels: Int = 0,
    val totalAds: Int = 0,
    val totalPromos: Int = 0,
    val totalAiContent: Int = 0,
    val totalMs: Long = 0,
    val bySurface: List<SurfaceSummary> = emptyList(),
    val topCreators: List<CreatorCount> = emptyList(),
    val topics: List<LabelCount> = emptyList(),
    val hashtags: List<Pair<String, Int>> = emptyList(),
    val adFormats: List<LabelCount> = emptyList(),
    val adCategories: List<LabelCount> = emptyList(),
    val topAdvertisers: List<LabelCount> = emptyList(),
    val recent: List<ReelRow> = emptyList(),
) {
    val avgSecondsPerReel: Long get() = if (totalReels == 0) 0 else totalMs / totalReels / 1000
    val adSharePercent: Int get() = if (totalReels == 0) 0 else totalAds * 100 / totalReels
}

data class CaptureState(val enabled: Boolean = false, val screens: Int = 0, val limit: Int = 400, val bytes: Long = 0)

/** Today's progress towards a soft limit. [limitMs] 0 = no limit set. */
data class LimitRing(val label: String, val usedMs: Long, val limitMs: Long) {
    val fraction: Float get() = if (limitMs == 0L) 0f else (usedMs.toFloat() / limitMs).coerceAtMost(1.5f)
}

data class IntentionOutcome(val intention: String, val sessions: Int, val avgMs: Long)
data class TopicMood(val topic: String, val sessions: Int, val avgMood: Double)

data class WellbeingUiState(
    val nudgesShown: Int = 0,
    val nudgesClosed: Int = 0,
    val zombieNudges: Int = 0,
    val intentions: List<IntentionOutcome> = emptyList(),
    val moodCounts: Triple<Int, Int, Int> = Triple(0, 0, 0), // better, same, worse
    val moodByTopic: List<TopicMood> = emptyList(),
)

/**
 * One mic/camera use. [kind] is what we can tell about it:
 * "Microphone" (a real mic input), "Audio capture" (audio that isn't from a mic, e.g. capturing
 * what's playing), "Muted app" (Android silenced the recording app), or "Camera".
 */
data class SensorRow(
    val sensor: String,
    val kind: String,
    val appLabel: String?,
    val startedAt: Long,
    val durationMs: Long?,
    val screenOn: Boolean,
    val hint: String?,
)

data class SensorAppRow(val appLabel: String, val kind: String, val times: Int, val totalMs: Long)

data class PrivacyUiState(
    val events: List<SensorRow> = emptyList(),
    val byApp: List<SensorAppRow> = emptyList(),
) {
    val micCount: Int get() = events.count { it.kind == KIND_MIC }
    val captureCount: Int get() = events.count { it.sensor == SensorEvent.MICROPHONE && it.kind != KIND_MIC }
    val cameraCount: Int get() = events.count { it.sensor == SensorEvent.CAMERA }
    val screenOffCount: Int get() = events.count { !it.screenOn }

    companion object {
        const val KIND_MIC = "Microphone"
        const val KIND_CAPTURE = "Audio capture"
        const val KIND_MUTED = "Muted app"
        const val KIND_CAMERA = "Camera"
        const val IDLE = "Phone locked / idle"
    }
}

data class DataUiState(
    val loading: Boolean = true,
    val apps: List<AppData> = emptyList(),
) {
    val backgroundTotal: Long get() = apps.sumOf { it.backgroundBytes }
    val total: Long get() = apps.sumOf { it.totalBytes }
}

data class StatsUiState(
    val mediaTotalMs: Long = 0,
    val mediaByApp: List<AppTime> = emptyList(),
    val topTitles: List<TitleRow> = emptyList(),
    val recent: List<RecentRow> = emptyList(),
    val screenTotalMs: Long = 0,
    val screenByApp: List<AppTime> = emptyList(),
)

/** The three views of the Insights tab. */
enum class InsightsView(val label: String) {
    ALGORITHM("Algorithm"),
    HABITS("Habits"),
    NOTIFICATIONS("Notifications"),
}

/** What one app's feed cost in data over the last 7 days. */
data class DataCost(val reels: Int, val totalBytes: Long, val mobileBytes: Long, val backgroundBytes: Long) {
    val perReel: Long get() = if (reels == 0) 0 else totalBytes / reels
    val mobilePerReel: Long get() = if (reels == 0) 0 else mobileBytes / reels
}

data class NotificationUiState(
    val report: NotificationReport = NotificationReport(),
    val labels: Map<String, String> = emptyMap(),
) {
    fun label(pkg: String) = labels[pkg] ?: pkg
}

const val INSTAGRAM = "com.instagram.android"
const val YOUTUBE = "com.google.android.youtube"
const val REDDIT = "com.reddit.frontpage"

/** "Instagram", "YouTube", "Reddit" for a tracked app. */
fun feedAppName(pkg: String) = when (pkg) {
    YOUTUBE -> "YouTube"
    REDDIT -> "Reddit"
    else -> "Instagram"
}

/** What one item in that app's feed is called: Reels, Shorts, posts. */
fun feedItems(pkg: String) = when (pkg) {
    YOUTUBE -> "Shorts"
    REDDIT -> "posts"
    else -> "Reels"
}

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(app: Application) : AndroidViewModel(app) {
    private val container = app.container
    private val playbackDao = container.database.playbackDao()
    private val usageDao = container.database.appUsageDao()
    private val reelDao = container.database.reelDao()
    private val captureStore = container.captureStore
    private val sensorDao = container.database.sensorDao()
    private val trackedAppsStore = container.trackedApps
    val settings = container.settings
    private val labels = container.appLabels

    private val _range = MutableStateFlow(StatsRange.TODAY)
    val range: StateFlow<StatsRange> = _range.asStateFlow()

    private val _permissions = MutableStateFlow(Permissions.state(app))
    val permissions: StateFlow<PermissionState> = _permissions.asStateFlow()

    val stats: StateFlow<StatsUiState> = _range
        .flatMapLatest { range ->
            val from = range.startMillis()
            combine(
                playbackDao.totalsByApp(from),
                playbackDao.topTitles(from),
                playbackDao.recent(),
                usageDao.totalsByApp(from),
            ) { media, titles, recent, screen -> buildState(media, titles, recent, screen) }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StatsUiState())

    val reels: StateFlow<ReelsUiState> = _range
        .flatMapLatest { range ->
            val from = range.startMillis()
            val main = combine(
                reelDao.summary(from),
                reelDao.topCreators(from),
                reelDao.topics(from),
                reelDao.hashtagStrings(from),
                reelDao.recent(),
            ) { summary, creators, topics, hashtagStrings, recent ->
                ReelsUiState(
                    totalReels = summary.sumOf { it.reels },
                    totalAds = summary.sumOf { it.ads },
                    totalPromos = summary.sumOf { it.promos },
                    totalAiContent = summary.sumOf { it.aiContent },
                    totalMs = summary.sumOf { it.totalMs },
                    bySurface = summary,
                    topCreators = creators,
                    topics = topics,
                    hashtags = hashtagStrings
                        .flatMap { it.split(' ') }
                        .filter { it.length > 1 && it !in TopicClassifier.genericHashtags }
                        .groupingBy { it }
                        .eachCount()
                        .entries
                        .sortedByDescending { it.value }
                        .take(12)
                        .map { it.key to it.value },
                    recent = recent.map { r ->
                        ReelRow(
                            creator = r.creator,
                            title = r.caption?.lineSequence()?.firstOrNull()?.take(90)
                                ?: r.audio ?: "(no caption)",
                            subtitle = listOfNotNull(
                                r.creator?.let(::creatorLabel),
                                r.surface,
                                if (r.isAd) r.adFormat ?: "Ad" else r.topic,
                            ).joinToString(" · "),
                            dwellMs = r.dwellMs,
                            isAd = r.isAd,
                            at = r.startedAt,
                        )
                    },
                )
            }
            combine(
                main,
                reelDao.adFormats(from),
                reelDao.adCategories(from),
                reelDao.topAdvertisers(from),
            ) { state, formats, categories, advertisers ->
                state.copy(adFormats = formats, adCategories = categories, topAdvertisers = advertisers)
            }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReelsUiState())

    val insights: StateFlow<FeedInsights> = _range
        .flatMapLatest { range -> reelDao.inRange(range.startMillis()) }
        .map { FeedAnalyzer.analyze(it) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FeedInsights())

    val privacy: StateFlow<PrivacyUiState> = _range
        .flatMapLatest { range ->
            val from = range.startMillis()
            combine(sensorDao.recent(from), sensorDao.byApp(from)) { events, byApp ->
                PrivacyUiState(
                    events = events.map { e ->
                        val duration = e.endedAt?.minus(e.startedAt)
                        SensorRow(
                            sensor = e.sensor,
                            kind = kindOf(e),
                            appLabel = e.foregroundPackage?.let(labels::label),
                            startedAt = e.startedAt,
                            durationMs = duration,
                            screenOn = e.screenOn,
                            hint = if (e.sensor == SensorEvent.CAMERA && e.foregroundPackage == labels.launcherPackage &&
                                (duration ?: 0) < 5_000
                            ) "probably Face Unlock" else null,
                        )
                    },
                    byApp = byApp.map {
                        SensorAppRow(
                            appLabel = it.foregroundPackage?.let(labels::label) ?: PrivacyUiState.IDLE,
                            kind = when {
                                it.sensor == SensorEvent.CAMERA -> PrivacyUiState.KIND_CAMERA
                                it.realMic -> PrivacyUiState.KIND_MIC
                                else -> PrivacyUiState.KIND_CAPTURE
                            },
                            times = it.times,
                            totalMs = it.totalMs,
                        )
                    },
                )
            }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PrivacyUiState())

    private fun kindOf(e: SensorEvent): String = when {
        e.sensor == SensorEvent.CAMERA -> PrivacyUiState.KIND_CAMERA
        e.silenced -> PrivacyUiState.KIND_MUTED
        e.deviceType in SensorMonitor.REAL_MIC_DEVICES -> PrivacyUiState.KIND_MIC
        // Recorded before v0.5 (no device info): we can't tell, so don't claim it was the mic.
        e.deviceType == null && e.audioSource == null -> PrivacyUiState.KIND_CAPTURE
        else -> PrivacyUiState.KIND_CAPTURE
    }

    private val _data = MutableStateFlow(DataUiState())
    val data: StateFlow<DataUiState> = _data.asStateFlow()

    private fun refreshData() {
        viewModelScope.launch {
            val apps = container.dataUsage.byApp(_range.value.startMillis())
                .filter { it.packageName != getApplication<Application>().packageName }
            _data.value = DataUiState(loading = false, apps = apps)
        }
        refreshWeekData()
    }

    // ---- Insights (always the last 7 days, one app at a time) ----

    private val _insightsApp = MutableStateFlow(INSTAGRAM)
    val insightsApp: StateFlow<String> = _insightsApp.asStateFlow()
    fun setInsightsApp(pkg: String) {
        _insightsApp.value = pkg
    }

    private val weekReels = _insightsApp.flatMapLatest { pkg ->
        reelDao.inRange(StatsRange.WEEK.startMillis()).map { list -> list.filter { it.packageName == pkg } }
    }

    val algorithm: StateFlow<AlgorithmReport> = weekReels
        .map { AlgorithmAnalyzer.analyze(it) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AlgorithmReport())

    val weekPatterns: StateFlow<FeedInsights> = weekReels
        .map { FeedAnalyzer.analyze(it) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FeedInsights())

    private val wellbeingDao = container.database.wellbeingDao()
    private val notificationDao = container.database.notificationDao()

    private val _insightsView = MutableStateFlow(InsightsView.ALGORITHM)
    val insightsView: StateFlow<InsightsView> = _insightsView.asStateFlow()
    fun setInsightsView(view: InsightsView) {
        _insightsView.value = view
    }

    private fun lastSevenDays(): List<LocalDate> = (6 downTo 0).map { LocalDate.now().minusDays(it.toLong()) }

    val habits: StateFlow<HabitReport> = combine(
        weekReels,
        playbackDao.inRange(StatsRange.WEEK.startMillis()),
        notificationDao.deviceEvents(StatsRange.WEEK.startMillis()),
        wellbeingDao.notes(StatsRange.WEEK.startMillis()),
        _insightsApp,
    ) { reels, playback, device, notes, pkg ->
        HabitAnalyzer.analyze(reels, playback, device, notes.filter { it.packageName == pkg }, lastSevenDays())
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HabitReport())

    val notifications: StateFlow<NotificationUiState> = combine(
        notificationDao.inRange(StatsRange.WEEK.startMillis()),
        reelDao.inRange(StatsRange.WEEK.startMillis()),
    ) { records, reels ->
        val firstDay = records.minOfOrNull { it.postedAt }
        // Only count the days we've actually been logging, so the per-day average isn't diluted.
        val days = firstDay?.let {
            val start = java.time.Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate()
            (java.time.temporal.ChronoUnit.DAYS.between(start, LocalDate.now()) + 1).toInt().coerceIn(1, 7)
        } ?: 1
        val report = NotificationAnalyzer.analyze(records, reels, days)
        NotificationUiState(report, records.map { it.packageName }.distinct().associateWith(labels::label))
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NotificationUiState())

    private val _weekData = MutableStateFlow<List<AppData>?>(null)

    val dataCost: StateFlow<DataCost?> = combine(_weekData, weekReels, _insightsApp) { apps, reels, pkg ->
        val app = apps?.firstOrNull { it.packageName == pkg } ?: return@combine null
        if (reels.isEmpty()) return@combine null
        DataCost(reels.size, app.totalBytes, app.mobileBytes, app.backgroundBytes)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private fun refreshWeekData() {
        viewModelScope.launch { _weekData.value = container.dataUsage.byApp(StatsRange.WEEK.startMillis()) }
    }

    val wellbeing: StateFlow<WellbeingUiState> = combine(
        wellbeingDao.notes(StatsRange.WEEK.startMillis()),
        wellbeingDao.nudges(StatsRange.WEEK.startMillis()),
        reelDao.inRange(StatsRange.WEEK.startMillis()),
    ) { notes, nudges, reels ->
        val finished = notes.filter { it.endedAt != null }
        WellbeingUiState(
            nudgesShown = nudges.size,
            nudgesClosed = nudges.count { it.choice == NudgeEvent.CHOICE_CLOSE },
            zombieNudges = nudges.count { it.kind == NudgeEvent.KIND_ZOMBIE },
            intentions = finished.filter { it.intention != null }.groupBy { it.intention!! }.map { (k, l) ->
                IntentionOutcome(k, l.size, l.sumOf { it.endedAt!! - it.startedAt } / l.size)
            },
            moodCounts = Triple(notes.count { it.mood == 1 }, notes.count { it.mood == 0 }, notes.count { it.mood == -1 }),
            moodByTopic = finished.filter { it.mood != null }.mapNotNull { n ->
                // The topic you spent most time on in that session.
                reels.filter { it.packageName == n.packageName && it.startedAt in n.startedAt..n.endedAt!! && it.topic != TopicClassifier.OTHER }
                    .groupBy { it.topic }.maxByOrNull { (_, l) -> l.sumOf { it.dwellMs } }?.key?.let { it to n.mood!! }
            }.groupBy({ it.first }, { it.second }).map { (topic, moods) -> TopicMood(topic, moods.size, moods.average()) }
                .sortedBy { it.avgMood },
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WellbeingUiState())

    // ---- Limits today (Overview rings) ----

    val limits: StateFlow<List<LimitRing>> = combine(
        reelDao.summary(StatsRange.TODAY.startMillis()),
        settings.reelsLimit.flow,
        settings.shortsLimit.flow,
    ) { summary, reelsMin, shortsMin ->
        val ig = summary.filter { it.surface.startsWith("Instagram") }.sumOf { it.totalMs }
        val yt = summary.filter { it.surface.startsWith("YouTube") }.sumOf { it.totalMs }
        listOf(
            LimitRing("Instagram Reels", ig, reelsMin * 60_000L),
            LimitRing("YouTube Shorts", yt, shortsMin * 60_000L),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val engagement: StateFlow<EngagementTotals?> = _range
        .flatMapLatest { reelDao.engagement(it.startMillis()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val unsortedCreators: StateFlow<List<CreatorRef>> = _range
        .flatMapLatest { reelDao.unsortedCreators(it.startMillis()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** "Teach it": this creator's reels are about [topic], now and in future; history is re-sorted. */
    fun teach(packageName: String, creator: String, topic: String) {
        viewModelScope.launch(Dispatchers.IO) {
            reelDao.setCreatorTopic(CreatorTopic(packageName, creator, topic, System.currentTimeMillis()))
            RetopicWorker.enqueue(getApplication())
        }
    }

    fun setLock(enabled: Boolean) = settings.setLockEnabled(enabled)
    fun setRetention(days: Int) {
        settings.setRetentionDays(days)
        viewModelScope.launch { DataKeeper.applyRetention(getApplication()) }
    }
    fun setWallpaperColors(enabled: Boolean) = settings.setWallpaperColors(enabled)

    fun deleteEverything() {
        viewModelScope.launch {
            DataKeeper.deleteEverything(getApplication())
            refreshCapture()
            refreshData()
        }
    }

    private val _trackedApps = MutableStateFlow(trackedAppsStore.entries())
    val trackedApps: StateFlow<List<TrackedApps.Entry>> = _trackedApps.asStateFlow()

    fun setTracked(packageName: String, enabled: Boolean) {
        trackedAppsStore.setEnabled(packageName, enabled)
        _trackedApps.value = trackedAppsStore.entries()
    }

    private val _capture = MutableStateFlow(CaptureState())
    val capture: StateFlow<CaptureState> = _capture.asStateFlow()

    fun setCapture(enabled: Boolean) {
        captureStore.enabled = enabled
        refreshCapture()
    }

    fun setCaptureLimit(limit: Int) {
        captureStore.limit = limit
        refreshCapture()
    }

    val aiTopicsOn: StateFlow<Boolean> get() = settings.aiTopics.flow
    val aiTopicsState get() = container.aiTopics.state
    fun setAiTopics(on: Boolean) = settings.aiTopics.set(on)

    fun clearCapture() {
        viewModelScope.launch(Dispatchers.IO) {
            captureStore.clear()
            refreshCapture()
        }
    }

    val captureFile get() = captureStore.captureFile

    private fun refreshCapture() {
        viewModelScope.launch(Dispatchers.IO) {
            _capture.value = CaptureState(captureStore.enabled, captureStore.count(), captureStore.limit, captureStore.sizeBytes)
        }
    }

    fun setRange(range: StatsRange) {
        _range.value = range
        refreshData()
    }

    // ---- Safety net: broken-reader warning, crash and usage reports ----

    private val _brokenReaders = MutableStateFlow<List<TrackedApps.Entry>>(emptyList())
    /** Switched-on apps where Nexiris has stopped recognising anything (the app likely changed). */
    val brokenReaders: StateFlow<List<TrackedApps.Entry>> = _brokenReaders.asStateFlow()

    private val _crashEntries = MutableStateFlow(0)
    val crashEntries: StateFlow<Int> = _crashEntries.asStateFlow()

    private fun refreshSafetyNet() {
        viewModelScope.launch(Dispatchers.IO) {
            val on = trackedAppsStore.entries().filter { it.enabled && it.installed }
            val broken = container.readerHealth.broken(on.map { it.packageName }, System.currentTimeMillis()).toSet()
            _brokenReaders.value = on.filter { it.packageName in broken }
            _crashEntries.value = getApplication<Application>().crashLog.entries()
        }
    }

    /** "It's fine, I just didn't watch any": hides the warning until it happens again. */
    fun dismissReaderWarning(packageName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            container.readerHealth.reset(packageName)
            refreshSafetyNet()
        }
    }

    fun crashReport(onReady: (String) -> Unit) {
        viewModelScope.launch {
            val text = withContext(Dispatchers.IO) { getApplication<Application>().crashLog.report() }
            onReady(text)
        }
    }

    fun clearCrashLog() {
        viewModelScope.launch(Dispatchers.IO) {
            getApplication<Application>().crashLog.clear()
            refreshSafetyNet()
        }
    }

    /** Totals for the last 7 days; see [UsageReport] for what is (and never is) included. */
    fun usageReport(onReady: (String) -> Unit) {
        viewModelScope.launch {
            val app = getApplication<Application>()
            val text = withContext(Dispatchers.IO) {
                val from = System.currentTimeMillis() - 7 * 24 * 60 * 60_000L
                val on = trackedAppsStore.entries().filter { it.enabled && it.installed }
                val broken = container.readerHealth.broken(on.map { it.packageName }, System.currentTimeMillis())
                UsageReport.build(
                    UsageReport.Input(
                        appVersion = BuildConfigInfo.versionName(app),
                        device = "Android ${Build.VERSION.RELEASE}",
                        days = 7,
                        surfaces = reelDao.summary(from).first(),
                        topics = reelDao.topics(from).first(),
                        aiTopicsOn = settings.aiTopics.value,
                        aiSorted = reelDao.aiSortedCount(),
                        brokenReaders = on.filter { it.packageName in broken }.map { it.name },
                        errorsLogged = app.crashLog.entries(),
                    ),
                )
            }
            onReady(text)
        }
    }

    /** Called whenever the screen comes back into view (e.g. returning from Settings). */
    fun onResume() {
        refreshSafetyNet()
        _permissions.value = Permissions.state(getApplication())
        refreshCapture()
        refreshData()
        _trackedApps.value = trackedAppsStore.entries()
        viewModelScope.launch { container.usageSync.sync() }
    }

    private fun buildState(
        media: List<PackageTotal>,
        titles: List<TitleTotal>,
        recent: List<PlaybackEntry>,
        screen: List<PackageTotal>,
    ): StatsUiState {
        val ownPackage = getApplication<Application>().packageName
        val hidden = setOfNotNull(ownPackage, labels.launcherPackage)
        val screenApps = screen.filter { it.packageName !in hidden }

        return StatsUiState(
            mediaTotalMs = media.sumOf { it.totalMs },
            mediaByApp = media.map { AppTime(labels.label(it.packageName), it.totalMs) },
            topTitles = titles.map {
                TitleRow(it.title, subtitle(it.artist, it.packageName), it.totalMs, it.plays)
            },
            recent = recent.map {
                RecentRow(it.title, subtitle(it.artist, it.packageName), it.playedMs, it.lastUpdatedAt)
            },
            screenTotalMs = screenApps.sumOf { it.totalMs },
            screenByApp = screenApps.take(15).map { AppTime(labels.label(it.packageName), it.totalMs) },
        )
    }

    private fun subtitle(artist: String?, packageName: String): String {
        val app = labels.label(packageName)
        return if (artist.isNullOrBlank()) app else "$artist · $app"
    }
}
