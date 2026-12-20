package com.globaltv.signaldesk.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object SignalDeskColors {
    val Bg = Color(0xFF090B0E)
    val BgDeep = Color(0xFF06080A)
    val Surface = Color(0xFF11151A)
    val Surface2 = Color(0xFF171C23)
    val Surface3 = Color(0xFF202731)

    val Line = Color(0x1AF2EEE4)
    val LineStrong = Color(0x30F2EEE4)

    val Ink = Color(0xFFF2EEE4)
    val Muted = Color(0xFF9AA1AA)
    val Muted2 = Color(0xFF7E8792)

    val Plate = Color(0xFFE8E1D2)
    val PlateInk = Color(0xFF15181C)

    val OnAir = Color(0xFFFF4D38)
    val Ok = Color(0xFF83D9A8)
    val Warn = Color(0xFFF2B84B)
}

private val DarkScheme = darkColorScheme(
    primary = SignalDeskColors.OnAir,
    onPrimary = Color.White,
    background = SignalDeskColors.Bg,
    onBackground = SignalDeskColors.Ink,
    surface = SignalDeskColors.Surface,
    onSurface = SignalDeskColors.Ink,
    surfaceVariant = SignalDeskColors.Surface2,
    onSurfaceVariant = SignalDeskColors.Muted,
    outline = SignalDeskColors.LineStrong
)

@Composable
fun SignalDeskTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkScheme,
        content = content
    )
}
