package com.nextqubit.nexiris.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private data class Access(val name: String, val why: String, val keeps: String)

private val accesses = listOf(
    Access(
        "Usage access",
        "Shows how long you spend in each app, how often you unlock your phone, and how much data apps use.",
        "Keeps: app names and times.",
    ),
    Access(
        "Notification access",
        "Sees what's playing (songs, videos, podcasts) and counts which apps send you notifications.",
        "Keeps: song and video titles, and which app sent a notification and when. " +
            "Never the text of a notification or message.",
    ),
    Access(
        "Accessibility",
        "Reads the Reels and Shorts screens of the apps you pick, to count reels, topics and ads, and to show " +
            "the pause screen when you reach a limit. Other apps are not read.",
        "Keeps: creator, caption, song and whether it was an ad, for each reel. Nothing in incognito.",
    ),
    Access(
        "Unrestricted battery",
        "Stops Android from closing the app in the background, so tracking doesn't stop halfway through the day.",
        "Keeps: nothing extra.",
    ),
)

/** Shown once, on first start: what the app does, and every access it asks for and why. */
@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    BackHandler(enabled = page > 0) { page-- }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp)) {
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (page == 0) Welcome() else AccessList()
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Dots(page)
                Spacer(Modifier.weight(1f))
                if (page > 0) TextButton(onClick = { page-- }) { Text("Back") }
                Button(onClick = { if (page == 0) page = 1 else onDone() }) {
                    Text(if (page == 0) "Next" else "I understand, continue")
                }
            }
        }
    }
}

@Composable
private fun Welcome() {
    Spacer(Modifier.height(24.dp))
    Text("Welcome to Nexiris", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
    Text(
        "Nexiris shows you how you really use your phone: time in apps, what you play, and what Instagram " +
            "Reels, YouTube Shorts and Reddit show you. It can also gently pause you when you reach a limit you set.",
        style = MaterialTheme.typography.bodyLarge,
    )
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Nothing leaves your phone", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                "This app has no internet access at all. Everything it records is stored only on this phone, " +
                    "and you can delete all of it at any time in Settings.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
    Text(
        "On the next screen you'll see each access the app asks for, and why. You choose which ones to give.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun AccessList() {
    Spacer(Modifier.height(8.dp))
    Text("What the app needs, and why", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
    Text(
        "You turn each one on in Android's settings, from the setup card on the home screen. " +
            "Skip any you don't want: the parts that need it just stay empty.",
        style = MaterialTheme.typography.bodyMedium,
    )
    accesses.forEach { a ->
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(a.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(a.why, style = MaterialTheme.typography.bodyMedium)
                Text(a.keeps, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun Dots(page: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(2) { i ->
            val color = if (i == page) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
            Spacer(Modifier.size(8.dp).background(color, CircleShape))
        }
    }
}
