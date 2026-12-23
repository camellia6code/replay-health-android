package com.hill2play.replayhealth.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.focusable
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.hill2play.replayhealth.AppViewModel
import com.hill2play.replayhealth.model.FlowMode
import com.hill2play.replayhealth.model.Source
import com.hill2play.replayhealth.ui.components.Small
import com.hill2play.replayhealth.ui.components.TextLink
import com.hill2play.replayhealth.ui.screens.DayDetailScreen
import com.hill2play.replayhealth.ui.screens.DiagnosticsScreen
import com.hill2play.replayhealth.ui.screens.ExploreScreen
import com.hill2play.replayhealth.ui.screens.HomeScreen
import com.hill2play.replayhealth.ui.screens.MemoryScreen
import com.hill2play.replayhealth.ui.screens.PostcardScreen
import com.hill2play.replayhealth.ui.screens.ReplayScreen
import com.hill2play.replayhealth.ui.screens.StatesScreen
import com.hill2play.replayhealth.ui.screens.VaultScreen
import com.hill2play.replayhealth.ui.theme.LocalReplayColors
import com.hill2play.replayhealth.ui.theme.ReplayTheme
import com.hill2play.replayhealth.ui.theme.ReplayType
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

/** 화면 경로. 웹앱 `parseRoute` 의 경로를 그대로 따른다. */
object Routes {
    const val HOME = "home"
    const val EXPLORE = "explore?month={month}&date={date}"
    const val DAY = "days/{date}?mode={mode}"
    const val REPLAY = "days/{date}/replay?mode={mode}"
    const val MEMORY = "days/{date}/memory?mode={mode}"
    const val POSTCARD = "days/{date}/postcard?mode={mode}&skip={skip}"
    const val VAULT = "postcards"
    const val STATES = "states"
    const val DIAGNOSTICS = "states/diagnostics"

    fun explore(month: YearMonth? = null, date: LocalDate? = null) =
        "explore?month=${month ?: ""}&date=${date ?: ""}"
    fun day(date: LocalDate) = "days/$date?mode=b"
    fun replay(date: LocalDate, mode: FlowMode) = "days/$date/replay?mode=${mode.key}"
    fun memory(date: LocalDate, mode: FlowMode) = "days/$date/memory?mode=${mode.key}"
    fun postcard(date: LocalDate, mode: FlowMode, skip: Boolean = false) = "days/$date/postcard?mode=${mode.key}&skip=$skip"
}

/** 화면에서 알림(웹앱 `notice`)을 띄우는 통로. */
val LocalNotify = staticCompositionLocalOf<(String) -> Unit> { {} }

@Composable
fun ReplayApp(vm: AppViewModel) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route ?: Routes.HOME
    val modeArg = entry?.arguments?.getString("mode")
    // 웹앱: explore/detail 은 항상 B, 나머지는 mode 인자, 홈·보관함·안내는 A
    val mode = when {
        route.startsWith("explore") || route == Routes.DAY -> FlowMode.B
        modeArg != null -> FlowMode.of(modeArg)
        else -> FlowMode.A
    }
    val repo by vm.repository.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val notify: (String) -> Unit = { msg -> scope.launch { snackbar.currentSnackbarData?.dismiss(); snackbar.showSnackbar(msg) } }

    ReplayTheme(mode) {
        val c = LocalReplayColors.current
        CompositionLocalProvider(LocalNotify provides notify) {
            Box(Modifier.fillMaxSize().background(c.bg)) {
                Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            "Replay Health",
                            style = ReplayType.body.copy(fontSize = 20.sp, fontWeight = FontWeight.Medium),
                            color = c.ink,
                            modifier = Modifier.clickable { nav.goTop(Routes.HOME) },
                        )
                        Text(
                            if (repo.source == Source.SAMPLE) "샘플 기록" else "Samsung Health",
                            style = ReplayType.small.copy(fontSize = 11.sp),
                            color = c.muted,
                            modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(c.soft)
                                .clickable { nav.navigate(Routes.STATES) }.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                    Box(Modifier.weight(1f)) {
                        ReplayNavHost(nav, vm)
                    }
                    BottomNav(route) { nav.goTop(it) }
                }
                SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 72.dp))
            }
        }
    }
}

private fun NavHostController.goTop(route: String) {
    navigate(route) {
        popUpTo(Routes.HOME) { inclusive = route == Routes.HOME }
        launchSingleTop = true
    }
}

@Composable
private fun BottomNav(route: String, onGo: (String) -> Unit) {
    val c = LocalReplayColors.current
    val items = listOf(
        Triple("기억", Routes.HOME, route == Routes.HOME || route == Routes.MEMORY),
        Triple("탐색", Routes.explore(), route.startsWith("explore") || route == Routes.DAY || route == Routes.REPLAY),
        Triple("엽서", Routes.VAULT, route == Routes.VAULT || route == Routes.POSTCARD),
    )
    Column(Modifier.fillMaxWidth().background(c.bg).padding(horizontal = 24.dp, vertical = 8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items.forEach { (label, target, current) ->
                Box(
                    Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(16.dp))
                        .background(if (current) c.soft else c.bg)
                        .clickable { onGo(target) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, style = ReplayType.label.copy(fontWeight = FontWeight.Normal), color = if (current) c.primary else c.muted)
                }
            }
        }
        Small("나의 기록에서, 나의 기억으로.", Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp))
    }
}

@Composable
private fun ReplayNavHost(nav: NavHostController, vm: AppViewModel) {
    val dateArg = navArgument("date") { type = NavType.StringType }
    val modeArg = navArgument("mode") { type = NavType.StringType; defaultValue = "a" }
    NavHost(nav, startDestination = Routes.HOME) {
        composable(Routes.HOME) {
            HomeScreen(vm,
                onReplay = { nav.navigate(Routes.replay(it, FlowMode.A)) },
                onExplore = { m -> nav.goTop(Routes.explore(m)) },
                onStates = { nav.navigate(Routes.STATES) })
        }
        composable(
            Routes.EXPLORE,
            arguments = listOf(
                navArgument("month") { type = NavType.StringType; defaultValue = "" },
                navArgument("date") { type = NavType.StringType; defaultValue = "" },
            ),
        ) { e ->
            ExploreScreen(vm,
                month = e.arguments?.getString("month")?.takeIf { it.isNotEmpty() }?.let(YearMonth::parse),
                date = e.arguments?.getString("date")?.takeIf { it.isNotEmpty() }?.let(LocalDate::parse),
                onChange = { m, d -> nav.navigate(Routes.explore(m, d)) { popUpTo(Routes.EXPLORE) { inclusive = true } } },
                onDetail = { nav.navigate(Routes.day(it)) })
        }
        composable(Routes.DAY, arguments = listOf(dateArg, modeArg)) { e ->
            val date = LocalDate.parse(e.arguments!!.getString("date"))
            DayDetailScreen(vm, date,
                onBack = { nav.popBackStack() },
                onSelect = { nav.navigate(Routes.day(it)) { popUpTo(Routes.DAY) { inclusive = true } } },
                onReplay = { nav.navigate(Routes.replay(date, FlowMode.B)) },
                onExplore = { nav.goTop(Routes.explore()) })
        }
        composable(Routes.REPLAY, arguments = listOf(dateArg, modeArg)) { e ->
            val date = LocalDate.parse(e.arguments!!.getString("date"))
            val mode = FlowMode.of(e.arguments?.getString("mode"))
            ReplayScreen(vm, date, mode,
                onBack = { nav.popBackStack() },
                onNext = { nav.navigate(if (mode == FlowMode.A) Routes.memory(date, mode) else Routes.postcard(date, mode)) },
                onPostcard = { nav.navigate(Routes.postcard(date, mode)) },
                onExplore = { nav.goTop(Routes.explore()) })
        }
        composable(Routes.MEMORY, arguments = listOf(dateArg, modeArg)) { e ->
            val date = LocalDate.parse(e.arguments!!.getString("date"))
            val mode = FlowMode.of(e.arguments?.getString("mode"))
            MemoryScreen(vm, date,
                onBack = { nav.popBackStack() },
                onPostcard = { skip -> nav.navigate(Routes.postcard(date, mode, skip)) },
                onExplore = { nav.goTop(Routes.explore()) })
        }
        composable(
            Routes.POSTCARD,
            arguments = listOf(dateArg, modeArg, navArgument("skip") { type = NavType.BoolType; defaultValue = false }),
        ) { e ->
            val date = LocalDate.parse(e.arguments!!.getString("date"))
            PostcardScreen(vm, date, skipInitially = e.arguments?.getBoolean("skip") ?: false,
                onBack = { nav.popBackStack() },
                onVault = { nav.goTop(Routes.VAULT) },
                onExplore = { nav.goTop(Routes.explore()) })
        }
        composable(Routes.VAULT) {
            VaultScreen(vm,
                onEdit = { date -> nav.navigate(Routes.postcard(date, FlowMode.A)) },
                onHome = { nav.goTop(Routes.HOME) })
        }
        composable(Routes.STATES) {
            StatesScreen(vm,
                onBack = { nav.popBackStack() },
                onMissingExample = { nav.navigate(Routes.replay(LocalDate.parse("2025-09-12"), FlowMode.B)) },
                onDiagnostics = { nav.navigate(Routes.DIAGNOSTICS) },
                onHome = { nav.goTop(Routes.HOME) })
        }
        composable(Routes.DIAGNOSTICS) {
            DiagnosticsScreen(vm, onBack = { nav.popBackStack() })
        }
    }
}

/**
 * 웹앱 화면 틀: eyebrow · 이전 · 제목(h1, 진입 시 접근성 포커스) · 본문.
 */
@Composable
fun ScreenFrame(
    title: String,
    eyebrow: String = "REPLAY / HEALTH",
    onBack: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = LocalReplayColors.current
    val focus = remember { FocusRequester() }
    LaunchedEffect(title) { runCatching { focus.requestFocus() } }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth().heightIn(min = 24.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text(eyebrow, style = ReplayType.eyebrow, color = c.muted)
            if (onBack != null) TextLink("이전", onBack)
        }
        Text(
            title,
            style = ReplayType.h1,
            color = c.ink,
            modifier = Modifier.semantics { heading() }.focusRequester(focus).focusable(),
        )
        content()
    }
}
