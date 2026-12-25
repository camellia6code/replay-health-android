package com.hill2play.replayhealth

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.hill2play.replayhealth.core.data.VaultRepository
import com.hill2play.replayhealth.core.model.Postcard
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import javax.inject.Inject

/**
 * 웹앱의 두 흐름과 "이전" 규칙을 샘플 데이터(기준일 2026-09-06)로 확인한다. 누를 때마다 접근성 검사도 한다.
 * 실행: scripts/uitest.sh (앱을 지우지 않고 덮어 설치한 뒤 실행)
 */
@OptIn(ExperimentalTestApi::class)
@HiltAndroidTest
class FlowTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()

    @Inject lateinit var vault: VaultRepository

    @Before fun setUp() {
        hilt.inject()
        // 누를 때마다 접근성 자동 검사(터치 영역, 글자 대비, 설명 누락 등). Android 14 이상에서만 동작.
        compose.enableAccessibilityChecks()
    }

    private fun waitFor(text: String) = compose.waitUntilAtLeastOneExists(hasText(text), 10_000)

    private fun tap(text: String) {
        waitFor(text)
        compose.onNodeWithText(text).performScrollTo().performClick()
    }

    private fun tapTab(text: String) = compose.onAllNodesWithText(text).onFirst().performClick()

    private fun systemBack() = compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }

    /** A: 홈 → 리플레이 → 기억 남기기 → 엽서 저장 → 보관함에 보인다. */
    @Test fun flowA_homeToSavedPostcard() {
        tap("그날 다시 보기")
        tap("이날의 기억 남기기")
        waitFor("기억을 담아 엽서 만들기")
        compose.onNode(hasSetTextAction()).performTextInput("동네 한 바퀴")
        tap("기억을 담아 엽서 만들기")
        tap("엽서 보관함에 저장")
        tapTab("엽서")
        waitFor("이 기기에 간직한 1장의 기억")
        waitFor("동네 한 바퀴")
    }

    /** B: 탐색 → 상세 → 리플레이 → 엽서. 엽서의 이전은 리플레이, 리플레이의 이전은 상세. */
    @Test fun flowB_exploreToPostcard_andBackRules() {
        tapTab("탐색")
        tap("선택한 하루 자세히 보기")
        tap("시간별로 다시 보기")
        tap("이날을 엽서로 남기기")
        waitFor("엽서 보관함에 저장")
        systemBack()
        waitFor("이날을 엽서로 남기기") // 리플레이
        systemBack()
        waitFor("시간별로 다시 보기") // 날짜 상세
        systemBack()
        waitFor("선택한 하루 자세히 보기") // 탐색
    }

    /** 기억 남기기 → 엽서의 뒤로 가기는 기억 남기기를 건너뛰고 리플레이. A 리플레이의 뒤로는 홈. */
    @Test fun memoryIsSkippedOnBack() {
        tap("그날 다시 보기")
        tap("이날의 기억 남기기")
        tap("건너뛰고 엽서 만들기")
        waitFor("엽서 보관함에 저장")
        systemBack()
        waitFor("이날의 기억 남기기") // 리플레이 (기억 남기기가 아님)
        systemBack()
        waitFor("그날 다시 보기") // 홈
    }

    /** 보관함에서 연 엽서의 뒤로 가기는 보관함이 아니라 그날 리플레이(웹앱 규칙). */
    @Test fun vaultEdit_backGoesToReplay() {
        compose.runOnIdle {
            vault.saveCard(Postcard("2025-09-06", "2025-09-06", "", "12,482보를 걸었던 하루.", "2026-09-06"))
        }
        tapTab("엽서")
        tap("수정")
        waitFor("엽서 보관함에 저장")
        systemBack()
        waitFor("이날의 기억 남기기") // A 리플레이
        systemBack()
        waitFor("그날 다시 보기") // 홈
    }
}
