package com.hill2play.replayhealth.core.data

import com.hill2play.replayhealth.core.model.Postcard
import com.hill2play.replayhealth.core.model.Vault
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** replay-health-web `tests/health.test.ts`와 같은 기대값 — 보관함 저장 형식 부분. */
class VaultCodecTest {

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
}
