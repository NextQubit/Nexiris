package com.nextqubit.nexiris.util

import com.nextqubit.nexiris.data.LabelCount
import com.nextqubit.nexiris.data.SurfaceSummary
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UsageReportTest {
    @Test fun totalsOnly() {
        val text = UsageReport.build(
            UsageReport.Input(
                appVersion = "0.6.6",
                device = "Android 17",
                days = 7,
                surfaces = listOf(
                    SurfaceSummary("Instagram Reels", reels = 100, ads = 10, promos = 2, aiContent = 1, totalMs = 600_000),
                    SurfaceSummary("Reddit · video posts", reels = 50, ads = 5, promos = 0, aiContent = 0, totalMs = 120_000),
                ),
                topics = listOf(LabelCount("Comedy & memes", 60, 300_000), LabelCount("Other", 40, 100_000)),
                aiTopicsOn = true,
                aiSorted = 30,
                brokenReaders = emptyList(),
                errorsLogged = 0,
            ),
        )
        assertTrue(text.contains("Items counted: 150"))
        assertTrue(text.contains("ads 15 (10%)"))
        assertTrue(text.contains("- Comedy & memes: 60 (60%)"))
        assertTrue(text.contains("Readers that look broken: none"))
        assertFalse(text.contains("r/"))
    }
}
