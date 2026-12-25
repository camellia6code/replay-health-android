package com.hill2play.replayhealth.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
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
import com.hill2play.replayhealth.BuildConfig
import com.hill2play.replayhealth.R
import com.hill2play.replayhealth.core.data.AppSettings
import com.hill2play.replayhealth.core.data.HealthSource
import com.hill2play.replayhealth.core.designsystem.LocalNotify
import com.hill2play.replayhealth.core.designsystem.LocalReplayColors
import com.hill2play.replayhealth.core.designsystem.ReplayTheme
import com.hill2play.replayhealth.core.designsystem.ReplayType
import com.hill2play.replayhealth.core.designsystem.Small
import com.hill2play.replayhealth.core.model.ConnectionState
import com.hill2play.replayhealth.core.model.FlowMode
import com.hill2play.replayhealth.core.model.Source
import com.hill2play.replayhealth.core.model.SourcePref
import com.hill2play.replayhealth.feature.day.DayDetailScreen
import com.hill2play.replayhealth.feature.day.ReplayScreen
import com.hill2play.replayhealth.feature.explore.ExploreScreen
import com.hill2play.replayhealth.feature.home.HomeScreen
import com.hill2play.replayhealth.feature.memory.MemoryScreen
import com.hill2play.replayhealth.feature.onboarding.DiagnosticsScreen
import com.hill2play.replayhealth.feature.onboarding.InventoryScreen
import com.hill2play.replayhealth.feature.onboarding.OnboardingScreen
import com.hill2play.replayhealth.feature.onboarding.StatesScreen
import com.hill2play.replayhealth.feature.postcard.PostcardScreen
import com.hill2play.replayhealth.feature.settings.DeveloperOptionsScreen
import com.hill2play.replayhealth.feature.settings.SettingsScreen
import com.hill2play.replayhealth.feature.vault.VaultScreen
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

/** 화면 경로. 웹앱 `parseRoute` 의 경로를 그대로 따른다. */
object Routes {
    const val ONBOARDING = "onboarding"
    const val HOME = "home"
    const val EXPLORE = "explore?month={month}&date={date}"
    const val DAY = "days/{date}?mode={mode}"
    const val REPLAY = "days/{date}/replay?mode={mode}"
    const val MEMORY = "days/{date}/memory?mode={mode}"
    const val POSTCARD = "days/{date}/postcard?mode={mode}&skip={skip}"
    const val VAULT = "postcards"
    const val STATES = "states"
    const val SETTINGS = "settings"
    const val DEVELOPER = "settings/developer"
    const val DIAGNOSTICS = "settings/developer/diagnostics"
    const val INVENTORY = "settings/developer/inventory"

    fun explore(month: YearMonth? = null, date: LocalDate? = null) =
        "explore?month=${month ?: ""}&date=${date ?: ""}"
    fun day(date: LocalDate) = "days/$date?mode=b"
    fun replay(date: LocalDate, mode: FlowMode) = "days/$date/replay?mode=${mode.key}"
    fun memory(date: LocalDate, mode: FlowMode) = "days/$date/memory?mode=${mode.key}"
    fun postcard(date: LocalDate, mode: FlowMode, skip: Boolean = false) = "days/$date/postcard?mode=${mode.key}&skip=$skip"
}

@Composable
fun ReplayApp(health: HealthSource, settings: AppSettings) {
    val nav = rememberNavController()
    // 첫 실행이면 안내부터. 시작 화면은 처음 한 번만 정한다.
    val start = remember { if (settings.onboardingDone.value) Routes.HOME else Routes.ONBOARDING }
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route ?: start
    val modeArg = entry?.arguments?.getString("mode")
    // 웹앱: explore/detail 은 항상 B, 나머지는 mode 인자, 홈·보관함·안내는 A
    val mode = when {
        route.startsWith("explore") || route == Routes.DAY -> FlowMode.B
        modeArg != null -> FlowMode.of(modeArg)
        else -> FlowMode.A
    }
    val repo by health.repository.collectAsStateWithLifecycle()
    val pref by health.sourcePref.collectAsStateWithLifecycle()
    val connection by health.connection.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val notify: (String) -> Unit = { msg -> scope.launch { snackbar.currentSnackbarData?.dismiss(); snackbar.showSnackbar(msg) } }

    ReplayTheme(mode) {
        val c = LocalReplayColors.current
        CompositionLocalProvider(LocalNotify provides notify) {
            Box(Modifier.fillMaxSize().background(c.bg)) {
                Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
                    val onboarding = route == Routes.ONBOARDING
                    if (!onboarding) Row(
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
                        IconButton(onClick = { nav.navigate(Routes.SETTINGS) { launchSingleTop = true } }) {
                            Icon(painterResource(R.drawable.ic_settings), contentDescription = "설정", tint = c.muted)
                        }
                    }
                    // 실제 기록을 볼 때는 아무것도 표시하지 않고, 샘플일 때만 알린다.
                    if (!onboarding && repo.source == Source.SAMPLE && connection != ConnectionState.Checking) {
                        val byChoice = pref == SourcePref.SAMPLE
                        Text(
                            (if (byChoice) "샘플 기록을 보고 있어요" else "Samsung Health 연결 전이라 샘플 기록을 보여 드려요") + " · 바꾸기",
                            style = ReplayType.small,
                            color = c.ink,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp)
                                .clip(RoundedCornerShape(12.dp)).background(c.soft)
                                .clickable(onClickLabel = "데이터 출처 설정 열기") {
                                    nav.navigate(if (byChoice) Routes.SETTINGS else Routes.STATES) { launchSingleTop = true }
                                }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                        )
                    }
                    Box(Modifier.weight(1f)) {
                        ReplayNavHost(nav, start)
                    }
                    if (!onboarding) BottomNav(route) { nav.goTop(it) }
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

/**
 * 각 화면의 ViewModel은 Hilt가 만들고, 경로 인자(date·mode·skip 등)는 SavedStateHandle로 받는다.
 * 여기서는 경로 정의와 화면 간 이동만 맡는다.
 */
@Composable
private fun ReplayNavHost(nav: NavHostController, start: String) {
    val dateArg = navArgument("date") { type = NavType.StringType }
    val modeArg = navArgument("mode") { type = NavType.StringType; defaultValue = "a" }
    fun NavHostController.date() = LocalDate.parse(currentBackStackEntry!!.arguments!!.getString("date"))
    fun NavHostController.mode() = FlowMode.of(currentBackStackEntry!!.arguments?.getString("mode"))

    NavHost(nav, startDestination = start) {
        composable(Routes.ONBOARDING) {
            OnboardingScreen(onDone = {
                nav.navigate(Routes.HOME) { popUpTo(Routes.ONBOARDING) { inclusive = true } }
            })
        }
        composable(Routes.HOME) {
            HomeScreen(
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
        ) {
            ExploreScreen(
                onChange = { m, d -> nav.navigate(Routes.explore(m, d)) { popUpTo(Routes.EXPLORE) { inclusive = true } } },
                onDetail = { nav.navigate(Routes.day(it)) })
        }
        composable(Routes.DAY, arguments = listOf(dateArg, modeArg)) {
            DayDetailScreen(
                onBack = { nav.popBackStack() },
                onSelect = { nav.navigate(Routes.day(it)) { popUpTo(Routes.DAY) { inclusive = true } } },
                onReplay = { nav.navigate(Routes.replay(nav.date(), FlowMode.B)) },
                onExplore = { nav.goTop(Routes.explore()) })
        }
        composable(Routes.REPLAY, arguments = listOf(dateArg, modeArg)) {
            ReplayScreen(
                onBack = { nav.popBackStack() },
                onNext = {
                    val date = nav.date(); val mode = nav.mode()
                    nav.navigate(if (mode == FlowMode.A) Routes.memory(date, mode) else Routes.postcard(date, mode))
                },
                onPostcard = { nav.navigate(Routes.postcard(nav.date(), nav.mode())) },
                onExplore = { nav.goTop(Routes.explore()) })
        }
        composable(Routes.MEMORY, arguments = listOf(dateArg, modeArg)) {
            MemoryScreen(
                onBack = { nav.popBackStack() },
                onPostcard = { skip -> nav.navigate(Routes.postcard(nav.date(), nav.mode(), skip)) },
                onExplore = { nav.goTop(Routes.explore()) })
        }
        composable(
            Routes.POSTCARD,
            arguments = listOf(dateArg, modeArg, navArgument("skip") { type = NavType.BoolType; defaultValue = false }),
        ) {
            PostcardScreen(
                onBack = { nav.popBackStack() },
                onVault = { nav.goTop(Routes.VAULT) },
                onExplore = { nav.goTop(Routes.explore()) })
        }
        composable(Routes.VAULT) {
            VaultScreen(
                onEdit = { date -> nav.navigate(Routes.postcard(date, FlowMode.A)) },
                onHome = { nav.goTop(Routes.HOME) })
        }
        composable(Routes.STATES) {
            StatesScreen(
                onBack = { nav.popBackStack() },
                onMissingExample = { nav.navigate(Routes.replay(LocalDate.parse("2025-09-12"), FlowMode.B)) },
                onHome = { nav.goTop(Routes.HOME) })
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(
                versionName = BuildConfig.VERSION_NAME,
                onBack = { nav.popBackStack() },
                onConnection = { nav.navigate(Routes.STATES) },
                onVault = { nav.goTop(Routes.VAULT) },
                onDeveloper = { nav.navigate(Routes.DEVELOPER) })
        }
        composable(Routes.DEVELOPER) {
            DeveloperOptionsScreen(
                onBack = { nav.popBackStack() },
                onDiagnostics = { nav.navigate(Routes.DIAGNOSTICS) },
                onInventory = { nav.navigate(Routes.INVENTORY) })
        }
        composable(Routes.DIAGNOSTICS) {
            DiagnosticsScreen(onBack = { nav.popBackStack() })
        }
        composable(Routes.INVENTORY) {
            InventoryScreen(onBack = { nav.popBackStack() })
        }
    }
}
