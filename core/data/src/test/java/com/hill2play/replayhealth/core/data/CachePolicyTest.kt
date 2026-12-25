package com.hill2play.replayhealth.core.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CachePolicyTest {
    private val today = LocalDate.parse("2026-12-25")
    private val day = 24L * 60 * 60 * 1000

    @Test fun `today and yesterday are never cached`() {
        assertFalse(CachePolicy.cacheable(today, today))
        assertFalse(CachePolicy.cacheable(today.minusDays(1), today))
        assertTrue(CachePolicy.cacheable(today.minusDays(2), today))
        assertFalse(CachePolicy.cacheable(today.plusDays(1), today))
    }

    @Test fun `cache expires after 30 days`() {
        val now = 1_000_000_000_000L
        assertTrue(CachePolicy.fresh(now - 29 * day, now))
        assertFalse(CachePolicy.fresh(now - 30 * day, now))
        assertFalse(CachePolicy.fresh(now + 1, now)) // 미래 시각(시계 변경)은 믿지 않음
    }

    @Test fun `hours round-trip keeps missing distinct from zero`() {
        val hours = List(24) { if (it == 3) null else it * 10 }
        val raw = CachePolicy.encodeHours(hours)
        assertEquals(hours, CachePolicy.decodeHours(raw))
        assertEquals(null, CachePolicy.decodeHours(raw)!![3])
        assertEquals(0, CachePolicy.decodeHours(raw)!![0])
        assertNull(CachePolicy.decodeHours("1,2,3"))
    }
}
