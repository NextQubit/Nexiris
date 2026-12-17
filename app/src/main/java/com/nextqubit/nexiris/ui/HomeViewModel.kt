package com.nextqubit.nexiris.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nextqubit.nexiris.container
import com.nextqubit.nexiris.data.LabelCount
import com.nextqubit.nexiris.data.PackageTotal
import com.nextqubit.nexiris.data.PlaybackEntry
import com.nextqubit.nexiris.data.SurfaceSummary
import com.nextqubit.nexiris.data.TitleTotal
import com.nextqubit.nexiris.util.PermissionState
import com.nextqubit.nexiris.util.Permissions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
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
    val topCreators: List<LabelCount> = emptyList(),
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

data class CaptureState(val enabled: Boolean = false, val screens: Int = 0)

data class StatsUiState(
    val mediaTotalMs: Long = 0,
    val mediaByApp: List<AppTime> = emptyList(),
    val topTitles: List<TitleRow> = emptyList(),
    val recent: List<RecentRow> = emptyList(),
    val screenTotalMs: Long = 0,
    val screenByApp: List<AppTime> = emptyList(),
)

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(app: Application) : AndroidViewModel(app) {
    private val container = app.container
    private val playbackDao = container.database.playbackDao()
    private val usageDao = container.database.appUsageDao()
    private val reelDao = container.database.reelDao()
    private val captureStore = container.captureStore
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
                        .filter { it.length > 1 }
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
                                r.creator?.let { "@$it" },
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

    private val _capture = MutableStateFlow(CaptureState())
    val capture: StateFlow<CaptureState> = _capture.asStateFlow()

    fun setCapture(enabled: Boolean) {
        captureStore.enabled = enabled
        refreshCapture()
    }

    fun clearCapture() {
        viewModelScope.launch(Dispatchers.IO) {
            captureStore.clear()
            refreshCapture()
        }
    }

    val captureFile get() = captureStore.captureFile

    private fun refreshCapture() {
        viewModelScope.launch(Dispatchers.IO) {
            _capture.value = CaptureState(captureStore.enabled, captureStore.count())
        }
    }

    fun setRange(range: StatsRange) {
        _range.value = range
    }

    /** Called whenever the screen comes back into view (e.g. returning from Settings). */
    fun onResume() {
        _permissions.value = Permissions.state(getApplication())
        refreshCapture()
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
