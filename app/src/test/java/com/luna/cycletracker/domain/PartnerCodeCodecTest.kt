package com.luna.cycletracker.domain

import com.luna.cycletracker.model.PartnerSharePayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PartnerCodeCodecTest {

    @Test
    fun encodeDecode_roundTripsCorrectly() {
        val payload = PartnerSharePayload(
            version = 1,
            calendarId = "abc123@group.calendar.google.com",
            ownerName = "Maya",
            keyword = "Period",
            showDetails = false
        )
        val code = PartnerCodeCodec.encode(payload)
        assertTrue(code.startsWith("LUNA-"))

        val decoded = PartnerCodeCodec.decode("  $code \n ").getOrThrow()
        assertEquals(payload, decoded)
        assertFalse(decoded.showDetails)
    }

    @Test
    fun decode_rejectsInvalidPrefix() {
        val res = PartnerCodeCodec.decode("INVALID-1234-ABCD")
        assertTrue(res.isFailure)
    }

    @Test
    fun decode_rejectsCorruptedChecksum() {
        val payload = PartnerSharePayload(
            calendarId = "cal-id@group.calendar.google.com",
            ownerName = "Alex"
        )
        val code = PartnerCodeCodec.encode(payload)
        val corrupted = code.dropLast(1) + if (code.last() == '0') '1' else '0'
        assertTrue(PartnerCodeCodec.decode(corrupted).isFailure)
    }
}
