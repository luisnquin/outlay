package com.luisnquin.outlay

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    private var today by mutableStateOf(LocalDate.now())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val background = colorResource(R.color.background)
            val colors = if (isSystemInDarkTheme()) {
                darkColorScheme(
                    primary = Color(0xFFF2F2F0), onPrimary = Color(0xFF111111),
                    background = background, onBackground = Color(0xFFF2F2F0),
                    surface = Color(0xFF1A1A1C), onSurface = Color(0xFFF2F2F0), onSurfaceVariant = Color(0xFF9A9A96),
                    surfaceContainerLow = Color(0xFF1A1A1C), surfaceContainerHigh = Color(0xFF242427),
                    surfaceContainerHighest = Color(0xFF2A2A2D), outlineVariant = Color(0xFF3D3D41),
                    secondaryContainer = Color(0xFF4A4A4E), onSecondaryContainer = Color(0xFFF2F2F0),
                )
            } else {
                lightColorScheme(
                    primary = Color(0xFF111111), onPrimary = Color.White,
                    background = background, onBackground = Color(0xFF111111),
                    surface = Color.White, onSurface = Color(0xFF111111), onSurfaceVariant = Color(0xFF676763),
                    surfaceContainerLow = Color.White, surfaceContainerHigh = Color.White,
                    surfaceContainerHighest = Color(0xFFF0F0ED), outlineVariant = Color(0xFFDEDEDA),
                    secondaryContainer = Color.White, onSecondaryContainer = Color(0xFF111111),
                )
            }
            MaterialTheme(colors, typography = AppTypography) { Home(today) }
        }
    }

    override fun onResume() {
        super.onResume()
        today = LocalDate.now()
    }
}
