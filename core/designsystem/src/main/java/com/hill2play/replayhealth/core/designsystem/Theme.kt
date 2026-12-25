package com.hill2play.replayhealth.core.designsystem

import android.provider.Settings
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.googlefonts.Font
import androidx.compose.ui.text.googlefonts.GoogleFont
import androidx.compose.ui.unit.sp
import com.hill2play.replayhealth.core.model.FlowMode

/**
 * 색. 밝은 색은 웹앱 `app/globals.css`의 `.app`(A) / `.theme-b`(B) 변수 그대로다.
 * 어두운 색은 웹앱에 없어 같은 색 계열로 만들었다(본문 대비 14:1 이상, 보조 글자 6.9:1 이상).
 * 엽서(paper)는 "종이 한 장"이라 어두운 모드에서도 밝은 종이색을 유지한다(저장되는 PNG와 같게).
 */
@Immutable
data class ReplayColors(
    val bg: Color,
    val ink: Color,
    val primary: Color,
    val soft: Color,
    val muted: Color,
    val bar: Color,
    val onPrimary: Color,
    val danger: Color,
    val isDark: Boolean,
    /** 연한 바탕(soft) 위에서 "선택됨"으로 떠 보이는 면. 밝은 모드는 화면 배경색, 어두운 모드는 soft보다 한 단계 밝은 색. */
    val raised: Color = bg,
    val paper: Color = Color(0xFFF0EBD9),
    val paperInk: Color = Color(0xFF193B37),
    val paperMuted: Color = Color(0xFF62746C),
) {
    companion object {
        val A = ReplayColors(
            bg = Color(0xFFFBFAF5), ink = Color(0xFF193B37), primary = Color(0xFF204E49),
            soft = Color(0xFFE9EEE5), muted = Color(0xFF62746C), bar = Color(0xFFADBFAF),
            onPrimary = Color(0xFFFFF9E8), danger = Color(0xFFA33A2E), isDark = false,
        )
        val B = ReplayColors(
            bg = Color(0xFFFAFCFC), ink = Color(0xFF233F52), primary = Color(0xFF2D5065),
            soft = Color(0xFFE8EFF2), muted = Color(0xFF536D7D), bar = Color(0xFFB5C9D3),
            onPrimary = Color(0xFFFFF9E8), danger = Color(0xFFA33A2E), isDark = false,
        )
        val ADark = ReplayColors(
            bg = Color(0xFF121A18), ink = Color(0xFFE3ECE7), primary = Color(0xFF9FCBBF),
            soft = Color(0xFF1F2B28), muted = Color(0xFFA3B6AE), bar = Color(0xFF476459),
            onPrimary = Color(0xFF0E2421), danger = Color(0xFFF2B8B5), isDark = true, raised = Color(0xFF2C3B37),
        )
        val BDark = ReplayColors(
            bg = Color(0xFF10171C), ink = Color(0xFFE1EAF0), primary = Color(0xFFA3C4D8),
            soft = Color(0xFF1D272E), muted = Color(0xFFA0B4C1), bar = Color(0xFF46606F),
            onPrimary = Color(0xFF0D2130), danger = Color(0xFFF2B8B5), isDark = true, raised = Color(0xFF2A3842),
        )

        fun of(mode: FlowMode, dark: Boolean = false) = when {
            mode == FlowMode.B && dark -> BDark
            mode == FlowMode.B -> B
            dark -> ADark
            else -> A
        }
    }
}

val LocalReplayColors = staticCompositionLocalOf { ReplayColors.A }

/**
 * 경고(정상으로 쓸 수 없는 상태) 색. 앱의 초록·파랑 테마와 확실히 구분되는 호박색.
 * 대비: 글자 10:1 이상, 버튼 글자 9:1 이상, 테두리는 화면 배경 대비 3.5:1(밝게)·8.4:1(어둡게).
 */
@Immutable
data class WarningColors(val bg: Color, val ink: Color, val border: Color, val button: Color, val onButton: Color) {
    companion object {
        val Light = WarningColors(
            bg = Color(0xFFFFF0CC), ink = Color(0xFF4A3200), border = Color(0xFFB87700),
            button = Color(0xFF5C3D00), onButton = Color(0xFFFFF4D6),
        )
        val Dark = WarningColors(
            bg = Color(0xFF3A2C0C), ink = Color(0xFFFFE2A8), border = Color(0xFFE8A72A),
            button = Color(0xFFFFD27A), onButton = Color(0xFF2E2100),
        )
    }
}

val ReplayColors.warning: WarningColors get() = if (isDark) WarningColors.Dark else WarningColors.Light

/** 시스템 "애니메이션 제거"가 켜져 있으면 true. 화면 전환 같은 꾸밈 애니메이션을 끈다. */
val LocalReduceMotion = staticCompositionLocalOf { false }

// ---------------------------------------------------------------- 글꼴

/**
 * 웹앱과 같은 Noto Sans KR(400·500·700)과 Roboto Serif(400), 한글 세리프는 Noto Serif KR.
 * 한글 글꼴은 수 MB라 앱에 넣지 않고 Google Play 서비스의 글꼴 다운로드를 쓴다(기기에 한 번 받아 앱끼리 공유).
 * 받기 전이나 받을 수 없으면 시스템 글꼴로 보인다.
 */
private val fontProvider = GoogleFont.Provider(
    providerAuthority = "com.google.android.gms.fonts",
    providerPackage = "com.google.android.gms",
    certificates = R.array.com_google_android_gms_fonts_certs,
)

private val notoSansKr = GoogleFont("Noto Sans KR")

val NotoSansKr = FontFamily(
    Font(notoSansKr, fontProvider, FontWeight.Normal),
    Font(notoSansKr, fontProvider, FontWeight.Medium),
    Font(notoSansKr, fontProvider, FontWeight.Bold),
)

/** 영문 세리프 (엽서 제목 "A day worth keeping."). 한글 글자가 없다. */
val RobotoSerif = FontFamily(Font(GoogleFont("Roboto Serif"), fontProvider, FontWeight.Normal))

/**
 * 한글 세리프 ("기록은 숫자로, 기억은 나의 언어로."). 웹앱 CSS는 Roboto Serif → serif 순서라
 * 한글은 브라우저의 세리프 글꼴로 그려진다. Roboto Serif에는 한글이 없어 Android에서는 고딕으로 떨어지므로
 * 같은 인상을 주는 Noto Serif KR을 쓴다.
 */
val NotoSerifKr = FontFamily(Font(GoogleFont("Noto Serif KR"), fontProvider, FontWeight.Normal))

/** 웹앱 글자 크기. */
object ReplayType {
    val h1 = TextStyle(fontFamily = NotoSansKr, fontSize = 26.sp, lineHeight = 36.sp, fontWeight = FontWeight.Normal, letterSpacing = (-0.7).sp)
    val h2 = TextStyle(fontFamily = NotoSansKr, fontSize = 26.sp, lineHeight = 36.sp, fontWeight = FontWeight.Normal, letterSpacing = (-0.5).sp)
    val label = TextStyle(fontFamily = NotoSansKr, fontSize = 14.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium)
    val body = TextStyle(fontFamily = NotoSansKr, fontSize = 16.sp, lineHeight = 26.sp)
    val small = TextStyle(fontFamily = NotoSansKr, fontSize = 12.sp, lineHeight = 19.sp)
    val eyebrow = TextStyle(fontFamily = NotoSansKr, fontSize = 10.sp, letterSpacing = 1.4.sp)
    val metric = TextStyle(fontFamily = NotoSansKr, fontSize = 38.sp, lineHeight = 48.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp)
    val editorial = TextStyle(fontFamily = RobotoSerif, fontSize = 27.sp, lineHeight = 36.sp)
    val serifNote = TextStyle(fontFamily = NotoSerifKr, fontSize = 18.sp, lineHeight = 28.sp)
}

/** Material 기본 글자(대화상자·Snackbar 등)도 같은 글꼴로. */
private val replayTypography: Typography = Typography().let { t ->
    fun TextStyle.noto() = copy(fontFamily = NotoSansKr)
    t.copy(
        displayLarge = t.displayLarge.noto(), displayMedium = t.displayMedium.noto(), displaySmall = t.displaySmall.noto(),
        headlineLarge = t.headlineLarge.noto(), headlineMedium = t.headlineMedium.noto(), headlineSmall = t.headlineSmall.noto(),
        titleLarge = t.titleLarge.noto(), titleMedium = t.titleMedium.noto(), titleSmall = t.titleSmall.noto(),
        bodyLarge = t.bodyLarge.noto(), bodyMedium = t.bodyMedium.noto(), bodySmall = t.bodySmall.noto(),
        labelLarge = t.labelLarge.noto(), labelMedium = t.labelMedium.noto(), labelSmall = t.labelSmall.noto(),
    )
}

private fun ReplayColors.toScheme(): ColorScheme =
    if (isDark) {
        darkColorScheme(
            primary = primary, onPrimary = onPrimary, background = bg, onBackground = ink,
            surface = soft, onSurface = ink, surfaceVariant = soft, onSurfaceVariant = muted,
            surfaceContainerHigh = soft, secondaryContainer = soft, onSecondaryContainer = ink,
            inverseSurface = ink, inverseOnSurface = bg, error = danger,
        )
    } else {
        lightColorScheme(
            primary = primary, onPrimary = onPrimary, background = bg, onBackground = ink,
            surface = bg, onSurface = ink, surfaceVariant = soft, onSurfaceVariant = muted,
            secondaryContainer = soft, onSecondaryContainer = ink, error = danger,
        )
    }

@Composable
fun ReplayTheme(mode: FlowMode, dark: Boolean = false, content: @Composable () -> Unit) {
    val c = ReplayColors.of(mode, dark)
    val context = LocalContext.current
    val reduceMotion = remember(context) {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    MaterialTheme(colorScheme = c.toScheme(), typography = replayTypography) {
        CompositionLocalProvider(
            LocalReplayColors provides c,
            LocalReduceMotion provides reduceMotion,
            content = content,
        )
    }
}
