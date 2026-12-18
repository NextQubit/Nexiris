package com.nextqubit.nexiris.tracking

import com.nextqubit.nexiris.reels.Box
import com.nextqubit.nexiris.reels.ScreenNode
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IncognitoTest {
    private val yt = Incognito.YOUTUBE
    private fun node(id: String? = null, text: String? = null, desc: String? = null) =
        ScreenNode(id, "View", text, desc, false, Box(0, 0, 10, 10))

    @After fun tearDown() = Incognito.reset()

    @Test fun markerTurnsItOnForYouTubeOnly() {
        Incognito.onYouTubeScreen(listOf(node(desc = "Incognito")), 1_000)
        assertTrue(Incognito.isActive(yt, 2_000))
        assertFalse(Incognito.isActive("com.spotify.music", 2_000))
    }

    @Test fun staysOnWhileWatchingThenTimesOut() {
        Incognito.onYouTubeScreen(listOf(node(text = "You're incognito")), 0)
        Incognito.onYouTubeScreen(listOf(node(id = "player_view")), 60_000) // full-screen video, no label
        assertTrue(Incognito.isActive(yt, 61_000))
        assertFalse(Incognito.isActive(yt, 60_000 + 91 * 60_000L))
    }

    @Test fun turningItOffEndsIt() {
        Incognito.onYouTubeScreen(listOf(node(desc = "Incognito")), 0)
        Incognito.onYouTubeScreen(listOf(node(text = "Incognito turned off")), 5_000)
        assertFalse(Incognito.isActive(yt, 6_000))
    }

    @Test fun theTurnOnOfferIsNotTheState() {
        Incognito.onYouTubeScreen(listOf(node(text = "Turn on Incognito")), 0)
        assertFalse(Incognito.isActive(yt, 1_000))
    }

    @Test fun offByDefault() {
        Incognito.onYouTubeScreen(listOf(node(id = "results"), node(text = "Home")), 0)
        assertFalse(Incognito.isActive(yt, 1_000))
    }
}
