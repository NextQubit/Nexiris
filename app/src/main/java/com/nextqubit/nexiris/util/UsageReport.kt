package com.nextqubit.nexiris.util

import com.nextqubit.nexiris.data.LabelCount
import com.nextqubit.nexiris.data.SurfaceSummary

/**
 * The "Share usage report" text: totals only, to help make Nexiris's reports more accurate.
 * It never contains captions, titles, creators, subreddits, hashtags or anything you typed,
 * only counts, times and topic names (which are Nexiris's own fixed list). Pure, so it's
 * unit-tested; you see the whole text before choosing where to send it.
 */
object UsageReport {

    data class Input(
        val appVersion: String,
        val device: String,
        val days: Int,
        val surfaces: List<SurfaceSummary>,
        val topics: List<LabelCount>,
        val aiTopicsOn: Boolean,
        val aiSorted: Int,
        val brokenReaders: List<String>,
        val errorsLogged: Int,
    )

    fun build(i: Input): String = buildString {
        appendLine("Nexiris usage report (totals only)")
        appendLine("App ${i.appVersion} · ${i.device} · last ${i.days} days")
        appendLine()

        val items = i.surfaces.sumOf { it.reels }
        val ads = i.surfaces.sumOf { it.ads }
        appendLine("Items counted: $items · time ${formatDuration(i.surfaces.sumOf { it.totalMs })} · ads $ads (${percent(ads, items)})")
        i.surfaces.forEach { s ->
            val avg = if (s.reels > 0) s.totalMs / s.reels / 1000 else 0
            appendLine("- ${s.surface}: ${s.reels} items, ${formatDuration(s.totalMs)}, avg ${avg}s, ads ${s.ads}, promos ${s.promos}, AI-labelled ${s.aiContent}")
        }
        appendLine()

        val organic = i.topics.sumOf { it.count }
        appendLine("Topics (not ads):")
        i.topics.forEach { t -> appendLine("- ${t.label}: ${t.count} (${percent(t.count, organic)})") }
        appendLine()

        appendLine("Smarter topics (on-device AI): ${if (i.aiTopicsOn) "on" else "off"} · ${i.aiSorted} sorted by AI")
        appendLine("Readers that look broken: ${i.brokenReaders.ifEmpty { listOf("none") }.joinToString()}")
        append("Errors in the log: ${i.errorsLogged}")
    }

    private fun percent(part: Int, whole: Int) = if (whole <= 0) "0%" else "${part * 100 / whole}%"
}
