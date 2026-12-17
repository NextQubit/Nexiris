package com.nextqubit.nexiris

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.nextqubit.nexiris.ui.HomeScreen
import com.nextqubit.nexiris.ui.NexirisTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            NexirisTheme {
                HomeScreen()
            }
        }
    }
}
