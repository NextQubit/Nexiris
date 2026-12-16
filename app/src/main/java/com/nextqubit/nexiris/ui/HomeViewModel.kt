package com.nextqubit.nexiris.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nextqubit.nexiris.container
import com.nextqubit.nexiris.data.PackageTotal
import com.nextqubit.nexiris.data.PlaybackEntry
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

    fun setRange(range: StatsRange) {
        _range.value = range
    }

    /** Called whenever the screen comes back into view (e.g. returning from Settings). */
    fun onResume() {
        _permissions.value = Permissions.state(getApplication())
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
