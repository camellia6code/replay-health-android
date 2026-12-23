package com.hill2play.replayhealth

import com.hill2play.replayhealth.data.SampleData
import com.hill2play.replayhealth.data.Vault
import com.hill2play.replayhealth.data.VaultCodec
import com.hill2play.replayhealth.data.VaultFormatException
import com.hill2play.replayhealth.domain.DayStats
import com.hill2play.replayhealth.domain.RecommendationEngine
import com.hill2play.replayhealth.model.FlowMode
import com.hill2play.replayhealth.model.Postcard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/** replay-health-web `tests/health.test.ts`의 7개 테스트를 같은 기대값으로 옮긴 것. */
class WebParityTest {

    @Test fun `reference day totals and peak match Figma`() {
        assertEquals(12482, DayStats.total(SampleData.referenceHours))
        assertEquals(DayStats.Peak(14, 2060), DayStats.peak(SampleData.referenceHours))
    }

    @Test fun `missing readings are distinct from recorded zero`() {
        assertEquals(30, DayStats.total(listOf(null, 0, 30)))
        assertNull(DayStats.peak(listOf(null, null)))
        assertEquals(DayStats.Peak(1, 0), DayStats.peak(listOf(null, 0)))
        assertTrue(DayStats.summary(SampleData.days[1]).contains("확인된 기록"))
    }

    @Test fun `month and year boundaries are safe`() {
        assertEquals(29, DayStats.monthDates(YearMonth.parse("2024-02")).size)
        assertEquals(28, DayStats.monthDates(YearMonth.parse("2025-02")).size)
        assertEquals(YearMonth.parse("2024-12"), DayStats.shiftMonth(YearMonth.parse("2025-01"), -1))
        assertEquals(YearMonth.parse("2026-01"), DayStats.shiftMonth(YearMonth.parse("2025-12"), 1))
    }

    @Test fun `recommendation handles missing anniversary and no records`() {
        assertEquals(LocalDate.parse("2025-09-06"), RecommendationEngine.recommend(LocalDate.parse("2026-09-06"), SampleData.days).day?.date)
        assertEquals(RecommendationEngine.FALLBACK, RecommendationEngine.recommend(LocalDate.parse("2026-02-28"), SampleData.days).reason)
        assertNull(RecommendationEngine.recommend(LocalDate.parse("2026-02-28"), emptyList()).day)
        // 2월 29일의 1년 전은 없으므로 대체
        assertNull(RecommendationEngine.anniversaryOf(LocalDate.parse("2028-02-29")))
    }

    @Test fun `flow mode parses like the web route`() {
        assertEquals(FlowMode.B, FlowMode.of("b"))
        assertEquals(FlowMode.A, FlowMode.of(null))
        assertEquals(FlowMode.A, FlowMode.of("x"))
    }

    @Test fun `saved postcards round-trip and update without duplication`() {
        val c = Postcard("2025-09-06", "2025-09-06", "동네를 걸었던 날", "12,482보", "2026-09-07")
        var v = Vault().upsert(c)
        v = v.upsert(c.copy(memory = "수정한 기억"))
        assertEquals(1, v.cards.size)
        assertEquals(v, VaultCodec.decode(VaultCodec.encode(v)))
        assertEquals("수정한 기억", v.cards[0].memory)
    }

    @Test fun `corrupt or incompatible storage is not silently overwritten`() {
        assertThrows(VaultFormatException::class.java) { VaultCodec.decode("{broken") }
        assertThrows(VaultFormatException::class.java) { VaultCodec.decode("{\"version\":2}") }
        assertThrows(VaultFormatException::class.java) { VaultCodec.decode("{\"version\":1,\"drafts\":{},\"cards\":[{}]}") }
    }

    @Test fun `sample days match web sample values`() {
        // 웹앱은 Math.round 를 쓴다. 0.63배 날의 14시 = round(2060*0.63)=1298
        assertEquals(1298, SampleData.days[1].hours[14])
        assertNull(SampleData.days[1].hours[10])
        assertEquals("2025년 9월 6일 토요일", DayStats.dateLabel(LocalDate.parse("2025-09-06")))
    }
}
