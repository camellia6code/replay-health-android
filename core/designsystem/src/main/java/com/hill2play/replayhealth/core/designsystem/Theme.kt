package com.hill2play.replayhealth.core.designsystem

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.hill2play.replayhealth.core.model.FlowMode

/** 웹앱 `app/globals.css`의 `.app` / `.theme-b` 변수. */
@Immutable
data class ReplayColors(
    val bg: Color,
    val ink: Color,
    val primary: Color,
    val soft: Color,
    val muted: Color,
    val bar: Color,
    val onPrimary: Color = Color(0xFFFFF9E8),
    val paper: Color = Color(0xFFF0EBD9),
    val paperInk: Color = Color(0xFF193B37),
    val paperMuted: Color = Color(0xFF62746C),
) {
    companion object {
        val A = ReplayColors(
            bg = Color(0xFFFBFAF5), ink = Color(0xFF193B37), primary = Color(0xFF204E49),
            soft = Color(0xFFE9EEE5), muted = Color(0xFF62746C), bar = Color(0xFFADBFAF),
        )
        val B = ReplayColors(
            bg = Color(0xFFFAFCFC), ink = Color(0xFF233F52), primary = Color(0xFF2D5065),
            soft = Color(0xFFE8EFF2), muted = Color(0xFF536D7D), bar = Color(0xFFB5C9D3),
        )
        fun of(mode: FlowMode) = if (mode == FlowMode.B) B else A
    }
}

val LocalReplayColors = staticCompositionLocalOf { ReplayColors.A }

/** 웹앱 글자 크기 (Noto Sans KR → 시스템 산세리프, Roboto Serif → 시스템 세리프). */
object ReplayType {
    val h1 = TextStyle(fontSize = 26.sp, lineHeight = 36.sp, fontWeight = FontWeight.Normal, letterSpacing = (-0.7).sp)
    val h2 = TextStyle(fontSize = 26.sp, lineHeight = 36.sp, fontWeight = FontWeight.Normal, letterSpacing = (-0.5).sp)
    val label = TextStyle(fontSize = 14.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium)
    val body = TextStyle(fontSize = 16.sp, lineHeight = 26.sp)
    val small = TextStyle(fontSize = 12.sp, lineHeight = 19.sp)
    val eyebrow = TextStyle(fontSize = 10.sp, letterSpacing = 1.4.sp)
    val metric = TextStyle(fontSize = 38.sp, lineHeight = 48.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp)
    val editorial = TextStyle(fontFamily = FontFamily.Serif, fontSize = 27.sp, lineHeight = 36.sp)
    val serifNote = TextStyle(fontFamily = FontFamily.Serif, fontSize = 18.sp, lineHeight = 28.sp)
}

@Composable
fun ReplayTheme(mode: FlowMode, content: @Composable () -> Unit) {
    val c = ReplayColors.of(mode)
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = c.primary, onPrimary = c.onPrimary, background = c.bg, onBackground = c.ink,
            surface = c.bg, onSurface = c.ink, surfaceVariant = c.soft, onSurfaceVariant = c.muted,
            secondaryContainer = c.soft, onSecondaryContainer = c.ink,
        ),
    ) {
        CompositionLocalProvider(LocalReplayColors provides c, content = content)
    }
}
