package com.hill2play.replayhealth.ui

import androidx.compose.foundation.background
import com.hill2play.replayhealth.core.designsystem.warning
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.border
import android.app.Activity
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarResult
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.activity.compose.BackHandler
import androidx.navigation.NavBackStackEntry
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
import com.hill2play.replayhealth.core.data.CrashReports
import com.hill2play.replayhealth.core.data.HealthSource
import com.hill2play.replayhealth.core.designsystem.LocalNotify
import com.hill2play.replayhealth.core.designsystem.LocalReduceMotion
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
import com.hill2play.replayhealth.feature.settings.CrashLogScreen
import com.hill2play.replayhealth.feature.settings.DeveloperOptionsScreen
import com.hill2play.replayhealth.feature.settings.HealthDataScreen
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
    const val CRASHES = "settings/developer/crashes"
    const val HEALTH_DATA = "settings/health-data"

    fun explore(month: YearMonth? = null, date: LocalDate? = null) =
        "explore?month=${month ?: ""}&date=${date ?: ""}"
    fun day(date: LocalDate) = "days/$date?mode=b"
    fun replay(date: LocalDate, mode: FlowMode) = "days/$date/replay?mode=${mode.key}"
    fun memory(date: LocalDate, mode: FlowMode) = "days/$date/memory?mode=${mode.key}"
    fun postcard(date: LocalDate, mode: FlowMode, skip: Boolean = false) = "days/$date/postcard?mode=${mode.key}&skip=$skip"
}

@Composable
fun ReplayApp(health: HealthSource, settings: AppSettings, crashes: CrashReports, dark: Boolean) {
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
    val everConnected by health.everConnected.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val notify: (String) -> Unit = { msg -> scope.launch { snackbar.currentSnackbarData?.dismiss(); snackbar.showSnackbar(msg) } }

    // 쓰는 중에 연결이 끊겨 샘플로 바뀌면, 숫자가 갑자기 달라진 이유를 한 번 알린다.
    var sawConnected by remember { mutableStateOf(false) }
    LaunchedEffect(connection) {
        if (connection == ConnectionState.Connected) sawConnected = true
        else if (sawConnected && connection != ConnectionState.Checking && pref == SourcePref.AUTO) {
            sawConnected = false
            notify("내 기록을 불러올 수 없어 샘플로 바꿨어요.")
        }
    }

    // 지난번에 앱이 꺼졌으면 알린다. 1주일 사용 확인용이라 개발자 옵션이 켜져 있을 때만.
    val unseenCrashes by crashes.unseen.collectAsStateWithLifecycle()
    val developer by settings.developerMode.collectAsStateWithLifecycle()
    // 키는 "알릴 것이 있는지"만. 알림을 띄우는 중에 건수가 바뀌어도 효과가 다시 시작되어 알림이 취소되지 않게,
    // 읽음 표시는 알림이 끝난 뒤에 한다.
    val crashNotice = unseenCrashes > 0 && developer
    LaunchedEffect(crashNotice) {
        if (!crashNotice) return@LaunchedEffect
        val result = snackbar.showSnackbar(
            "지난번에 앱이 예기치 않게 꺼졌어요 (${unseenCrashes}건)",
            actionLabel = "기록 보기", duration = SnackbarDuration.Long,
        )
        crashes.markSeen()
        if (result == SnackbarResult.ActionPerformed) nav.navigate(Routes.CRASHES) { launchSingleTop = true }
    }

    ReplayTheme(mode, dark) {
        val c = LocalReplayColors.current
        CompositionLocalProvider(LocalNotify provides notify) {
            Box(Modifier.fillMaxSize().background(c.bg)) {
                // 큰 화면(펼친 Fold, 태블릿, 가로)에서는 본문 폭을 제한하고 가운데 둔다. 막대·엽서가 늘어지지 않게.
                val onboarding = route == Routes.ONBOARDING
                // 쓰던 연결이 끊김: 사용자가 샘플을 고른 게 아닌데 내 기록을 읽을 수 없는 상태 → 경고(테두리 + 배너)
                val broken = !onboarding && everConnected && pref == SourcePref.AUTO &&
                    connection != ConnectionState.Connected && connection != ConnectionState.Checking
                Column(
                    Modifier.align(Alignment.TopCenter).widthIn(max = MAX_CONTENT_WIDTH).fillMaxSize()
                        .statusBarsPadding().navigationBarsPadding().imePadding()
                        // 상태바·내비게이션 바는 빼고 앱 화면에만 두른다(시스템의 가장자리 표시와 구분).
                        .then(if (broken) Modifier.border(4.dp, c.warning.border, RoundedCornerShape(12.dp)) else Modifier),
                ) {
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
                    if (broken) {
                        ConnectionWarning(connection, health, onDetails = { nav.navigate(Routes.STATES) { launchSingleTop = true } })
                    } else if (!onboarding && repo.source == Source.SAMPLE && connection != ConnectionState.Checking) {
                        // 차분한 안내: 샘플을 직접 골랐거나, 아직 한 번도 연결하지 않은 경우
                        val byChoice = pref == SourcePref.SAMPLE
                        Text(
                            if (byChoice) "샘플 기록을 보고 있어요 · 바꾸기" else "Samsung Health를 연결하면 내 기록을 볼 수 있어요 · 연결하기",
                            style = ReplayType.small,
                            color = c.ink,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp)
                                .clip(RoundedCornerShape(12.dp)).background(c.soft)
                                .clickable(onClickLabel = if (byChoice) "데이터 출처 설정 열기" else "연결과 기록 안내 열기") {
                                    nav.navigate(if (byChoice) Routes.SETTINGS else Routes.STATES) { launchSingleTop = true }
                                }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                        )
                    }
                    Box(Modifier.weight(1f)) {
                        ReplayNavHost(nav, start)
                        // 알림은 본문 영역 맨 아래에 띄운다. 하단 탭과 겹치지 않게(겹치면 탭을 누를 수 있는 높이가 줄어든다).
                        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
                    }
                    if (!onboarding) BottomNav(route) { nav.goTop(it) }
                }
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
        // 화면 읽기: "기억, 탭, 선택됨"
        Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items.forEach { (label, target, current) ->
                Box(
                    Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(16.dp))
                        .background(if (current) c.soft else c.bg)
                        .selectable(selected = current, role = Role.Tab) { onGo(target) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, style = ReplayType.label.copy(fontWeight = FontWeight.Normal), color = if (current) c.primary else c.muted)
                }
            }
        }
        // 장식 문구. 글자를 크게 쓰면(130% 이상) 본문 공간을 위해 숨긴다.
        if (LocalDensity.current.fontScale < 1.3f) {
            Small("나의 기록에서, 나의 기억으로.", Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp))
        }
    }
}

/**
 * 각 화면의 ViewModel은 Hilt가 만들고, 경로 인자(date·mode·skip 등)는 SavedStateHandle로 받는다.
 * 여기서는 경로 정의와 화면 간 이동만 맡는다.
 */
/**
 * 경고 배너: 쓰던 Samsung Health 연결이 끊겼을 때. 닫을 수 없고, 버튼이 상황에 맞는 조치를 바로 실행한다.
 * 나타나면 화면 읽기가 바로 읽는다(liveRegion).
 */
@Composable
private fun ConnectionWarning(state: ConnectionState, health: HealthSource, onDetails: () -> Unit) {
    val w = LocalReplayColors.current.warning
    val activity = LocalContext.current as? Activity
    val (title, action, run) = when (state) {
        ConnectionState.NeedPermission -> Triple(
            "Samsung Health 읽기 권한이 꺼져 있어요", "권한 다시 허용", { activity?.let(health::connect); Unit },
        )
        is ConnectionState.PlatformIssue -> Triple(
            "Samsung Health를 쓸 수 없어요",
            if (state.resolvable) "해결하기" else "다시 확인",
            { if (state.resolvable) activity?.let { health.resolve(it) } else health.refresh(); Unit },
        )
        else -> Triple("Samsung Health를 확인하지 못했어요", "다시 확인", { health.refresh() })
    }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(14.dp)).background(w.bg).padding(horizontal = 16.dp, vertical = 12.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("⚠  $title", style = ReplayType.label, color = w.ink)
        Text("지금은 내 기록 대신 샘플을 보여 드려요.", style = ReplayType.small, color = w.ink)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).background(w.button)
                    .clickable(role = Role.Button, onClick = run).padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) { Text(action, style = ReplayType.label, color = w.onButton) }
            Text(
                "자세히", style = ReplayType.label.copy(textDecoration = TextDecoration.Underline), color = w.ink,
                modifier = Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onDetails)
                    .padding(horizontal = 8.dp, vertical = 13.dp),
            )
        }
    }
}

/** 큰 화면에서 본문 최대 폭. 휴대폰 세로(약 360~450dp)에서는 영향 없음. */
private val MAX_CONTENT_WIDTH = 640.dp

/**
 * 웹앱 "이전" 버튼의 목적지.
 * @param pattern 목적지 경로 패턴, @param route 실제로 갈 경로, @param args 같은 화면인지 판단할 인자
 */
private class BackTarget(val pattern: String, val route: String, vararg val args: Pair<String, String>)

private fun NavBackStackEntry?.matches(t: BackTarget): Boolean =
    this != null && destination.route == t.pattern && t.args.all { (k, v) -> arguments?.getString(k) == v }

/**
 * 이전 버튼과 시스템 뒤로 가기가 같은 곳으로 가게 한다.
 * - 바로 앞 화면이 목적지면 그냥 뒤로 간다. 이때는 가로채지 않아 예측형 뒤로 가기 애니메이션이 그대로 나온다.
 * - 아니면(보관함에서 엽서를 연 경우 등) 지금 화면을 목적지로 바꾼다. 홈·탐색은 탭이므로 탭 이동과 같게 쌓는다.
 */
private fun NavHostController.backTo(t: BackTarget) {
    when {
        previousBackStackEntry.matches(t) -> popBackStack()
        t.pattern == Routes.HOME || t.pattern == Routes.EXPLORE -> goTop(t.route)
        else -> navigate(t.route) {
            currentDestination?.route?.let { popUpTo(it) { inclusive = true } }
            launchSingleTop = true
        }
    }
}

@Composable
private fun backRule(nav: NavHostController, target: BackTarget): () -> Unit {
    val intercept = !nav.previousBackStackEntry.matches(target)
    BackHandler(enabled = intercept) { nav.backTo(target) }
    return { nav.backTo(target) }
}

@Composable
private fun ReplayNavHost(nav: NavHostController, start: String) {
    val dateArg = navArgument("date") { type = NavType.StringType }
    val modeArg = navArgument("mode") { type = NavType.StringType; defaultValue = "a" }
    fun NavHostController.date() = LocalDate.parse(currentBackStackEntry!!.arguments!!.getString("date"))
    fun NavHostController.mode() = FlowMode.of(currentBackStackEntry!!.arguments?.getString("mode"))
    fun NavBackStackEntry.date() = LocalDate.parse(arguments!!.getString("date"))
    fun NavBackStackEntry.mode() = FlowMode.of(arguments?.getString("mode"))
    fun replayTarget(date: LocalDate, mode: FlowMode) =
        BackTarget(Routes.REPLAY, Routes.replay(date, mode), "date" to date.toString(), "mode" to mode.key)

    // 시스템 "애니메이션 제거"가 켜져 있으면 화면 전환 효과를 끈다(기본은 Navigation의 0.7초 페이드).
    val reduceMotion = LocalReduceMotion.current
    NavHost(
        nav,
        startDestination = start,
        enterTransition = { if (reduceMotion) EnterTransition.None else fadeIn(animationSpec = tween(700)) },
        exitTransition = { if (reduceMotion) ExitTransition.None else fadeOut(animationSpec = tween(700)) },
        popEnterTransition = { if (reduceMotion) EnterTransition.None else fadeIn(animationSpec = tween(700)) },
        popExitTransition = { if (reduceMotion) ExitTransition.None else fadeOut(animationSpec = tween(700)) },
    ) {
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
        composable(Routes.DAY, arguments = listOf(dateArg, modeArg)) { entry ->
            val date = entry.date()
            // 웹앱: 날짜 상세의 이전 → 그 달의 탐색 (선택한 날짜는 유지)
            val back = backRule(nav, BackTarget(Routes.EXPLORE, Routes.explore(YearMonth.from(date), date), "month" to YearMonth.from(date).toString()))
            DayDetailScreen(
                onBack = back,
                onSelect = { nav.navigate(Routes.day(it)) { popUpTo(Routes.DAY) { inclusive = true } } },
                onReplay = { nav.navigate(Routes.replay(nav.date(), FlowMode.B)) },
                onExplore = { nav.goTop(Routes.explore()) })
        }
        composable(Routes.REPLAY, arguments = listOf(dateArg, modeArg)) { entry ->
            val date = entry.date()
            // 웹앱: 리플레이의 이전 → A 흐름은 홈, B 흐름은 그날 상세
            val back = backRule(
                nav,
                if (entry.mode() == FlowMode.A) BackTarget(Routes.HOME, Routes.HOME)
                else BackTarget(Routes.DAY, Routes.day(date), "date" to date.toString()),
            )
            ReplayScreen(
                onBack = back,
                onNext = {
                    val date = nav.date(); val mode = nav.mode()
                    nav.navigate(if (mode == FlowMode.A) Routes.memory(date, mode) else Routes.postcard(date, mode))
                },
                onPostcard = { nav.navigate(Routes.postcard(nav.date(), nav.mode())) },
                onExplore = { nav.goTop(Routes.explore()) })
        }
        composable(Routes.MEMORY, arguments = listOf(dateArg, modeArg)) { entry ->
            val back = backRule(nav, replayTarget(entry.date(), entry.mode()))
            MemoryScreen(
                onBack = back,
                // 엽서의 이전은 리플레이이므로, 기억 남기기는 쌓지 않고 엽서로 바꾼다.
                onPostcard = { skip ->
                    nav.navigate(Routes.postcard(entry.date(), entry.mode(), skip)) { popUpTo(Routes.MEMORY) { inclusive = true } }
                },
                onExplore = { nav.goTop(Routes.explore()) })
        }
        composable(
            Routes.POSTCARD,
            arguments = listOf(dateArg, modeArg, navArgument("skip") { type = NavType.BoolType; defaultValue = false }),
        ) { entry ->
            val back = backRule(nav, replayTarget(entry.date(), entry.mode()))
            PostcardScreen(
                onBack = back,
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
                onHealthData = { nav.navigate(Routes.HEALTH_DATA) },
                onVault = { nav.goTop(Routes.VAULT) },
                onDeveloper = { nav.navigate(Routes.DEVELOPER) })
        }
        composable(Routes.DEVELOPER) {
            DeveloperOptionsScreen(
                onBack = { nav.popBackStack() },
                onDiagnostics = { nav.navigate(Routes.DIAGNOSTICS) },
                onInventory = { nav.navigate(Routes.INVENTORY) },
                onCrashes = { nav.navigate(Routes.CRASHES) })
        }
        composable(Routes.HEALTH_DATA) {
            HealthDataScreen(onBack = { nav.popBackStack() }, onConnection = { nav.navigate(Routes.STATES) })
        }
        composable(Routes.CRASHES) {
            CrashLogScreen(onBack = { nav.popBackStack() })
        }
        composable(Routes.DIAGNOSTICS) {
            DiagnosticsScreen(onBack = { nav.popBackStack() })
        }
        composable(Routes.INVENTORY) {
            InventoryScreen(onBack = { nav.popBackStack() })
        }
    }
}
