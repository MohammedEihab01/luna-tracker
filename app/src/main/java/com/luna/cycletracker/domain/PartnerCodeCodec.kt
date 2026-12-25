package com.luna.cycletracker.domain

import com.luna.cycletracker.model.PartnerSharePayload
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.zip.CRC32

/**
 * Encodes and decodes compact, typo-resistant partner view-only share codes.
 * Format: LUNA-<base64url(json)>-<4-char CRC32 hex>
 */
object PartnerCodeCodec {
    private const val PREFIX = "LUNA-"
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(payload: PartnerSharePayload): String {
        val rawJson = json.encodeToString(payload).toByteArray(StandardCharsets.UTF_8)
        val encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(rawJson)
        val checksum = computeChecksum(encoded)
        return "$PREFIX$encoded-$checksum"
    }

    fun decode(rawCode: String): Result<PartnerSharePayload> {
        val cleaned = rawCode.trim().replace("\\s+".toRegex(), "")
        if (!cleaned.startsWith(PREFIX, ignoreCase = false)) {
            return Result.failure(IllegalArgumentException("Share code must start with '$PREFIX'."))
        }
        val withoutPrefix = cleaned.removePrefix(PREFIX)
        val lastDash = withoutPrefix.lastIndexOf('-')
        if (lastDash <= 0 || lastDash == withoutPrefix.length - 1) {
            return Result.failure(IllegalArgumentException("Share code format is incomplete or invalid."))
        }
        val body = withoutPrefix.substring(0, lastDash)
        val checksum = withoutPrefix.substring(lastDash + 1).uppercase()
        val expectedChecksum = computeChecksum(body)
        if (checksum != expectedChecksum) {
            return Result.failure(IllegalArgumentException("Share code check failed. Please verify for typos."))
        }
        return runCatching {
            val decodedBytes = Base64.getUrlDecoder().decode(body)
            val jsonString = String(decodedBytes, StandardCharsets.UTF_8)
            val payload = json.decodeFromString<PartnerSharePayload>(jsonString)
            require(payload.calendarId.isNotBlank()) { "Share code is missing a calendar ID." }
            payload
        }.recoverCatching {
            throw IllegalArgumentException("Could not read share code details: ${it.message}")
        }
    }

    private fun computeChecksum(data: String): String {
        val crc = CRC32()
        crc.update(data.toByteArray(StandardCharsets.UTF_8))
        return String.format("%04X", crc.value and 0xFFFFL)
    }
}
