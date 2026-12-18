package com.nextqubit.nexiris

import android.app.KeyguardManager
import android.hardware.biometrics.BiometricManager.Authenticators
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.nextqubit.nexiris.ui.HomeScreen
import com.nextqubit.nexiris.ui.LockScreen
import com.nextqubit.nexiris.ui.NexirisTheme
import com.nextqubit.nexiris.ui.OnboardingScreen
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private var unlocked by mutableStateOf(false)
    private var leftAt = 0L
    private var prompting = false
    private val settings get() = container.settings

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        runAiTopicsWhileOpen()
        setContent {
            val wallpaper by settings.wallpaperColors.collectAsStateWithLifecycle()
            val lockEnabled by settings.lockEnabled.collectAsStateWithLifecycle()
            val onboarded by settings.onboarded.flow.collectAsStateWithLifecycle()
            NexirisTheme(useWallpaperColors = wallpaper) {
                when {
                    !onboarded -> OnboardingScreen(onDone = { settings.onboarded.set(true) })
                    lockEnabled && !unlocked -> LockScreen(onUnlock = ::authenticate)
                    else -> HomeScreen()
                }
            }
        }
    }

    /** On-device AI may only run while the app is on screen: start on open, stop on leave. */
    private fun runAiTopicsWhileOpen() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                settings.aiTopics.flow.collectLatest { on ->
                    if (on) container.aiTopics.runWhileOpen() else container.aiTopics.off()
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        val lock = settings.lockEnabled.value
        // Hide history from the Recents thumbnail while the lock is on.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) setRecentsScreenshotEnabled(!lock)
        if (!lock) {
            unlocked = true
            return
        }
        if (leftAt == 0L || System.currentTimeMillis() - leftAt > RELOCK_AFTER_MS) unlocked = false
        if (!unlocked) authenticate()
    }

    override fun onStop() {
        super.onStop()
        leftAt = System.currentTimeMillis()
    }

    /** Fingerprint/face, or the phone's own PIN/pattern/password as a fallback. */
    private fun authenticate() {
        if (prompting) return
        val keyguard = getSystemService(KeyguardManager::class.java)
        if (!keyguard.isDeviceSecure) {
            unlocked = true // no screen lock on the phone: nothing to check against
            return
        }
        val builder = BiometricPrompt.Builder(this)
            .setTitle("Unlock Nexiris")
            .setSubtitle("Your viewing history stays private")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setAllowedAuthenticators(Authenticators.BIOMETRIC_WEAK or Authenticators.DEVICE_CREDENTIAL)
        } else {
            @Suppress("DEPRECATION")
            builder.setDeviceCredentialAllowed(true)
        }
        prompting = true
        builder.build().authenticate(
            CancellationSignal(),
            mainExecutor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                    prompting = false
                    unlocked = true
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                    prompting = false // stays locked; the lock screen has a button to try again
                }
            },
        )
    }

    private companion object {
        const val RELOCK_AFTER_MS = 30_000L
    }
}
