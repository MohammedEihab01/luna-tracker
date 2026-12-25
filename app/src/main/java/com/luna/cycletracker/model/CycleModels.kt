package com.luna.cycletracker.model

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import java.time.LocalDate
import java.time.temporal.ChronoUnit

object LocalDateSerializer : KSerializer<LocalDate> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("LocalDate", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: LocalDate) {
        encoder.encodeString(value.toString())
    }

    override fun deserialize(decoder: Decoder): LocalDate {
        return LocalDate.parse(decoder.decodeString())
    }
}

@Serializable
enum class FlowIntensity(val label: String) {
    SPOTTING("Spotting"),
    LIGHT("Light"),
    MEDIUM("Medium"),
    HEAVY("Heavy")
}

@Serializable
enum class Symptom(val label: String) {
    CRAMPS("Cramps"),
    HEADACHE("Headache"),
    FATIGUE("Fatigue"),
    BLOATING("Bloating"),
    MOOD_SWINGS("Mood swings"),
    BACK_PAIN("Back pain"),
    TENDER_BREASTS("Tender breasts"),
    ACNE("Acne"),
    NAUSEA("Nausea")
}

@Serializable
enum class CyclePhase(
    val displayName: String,
    val description: String,
    val guidance: String
) {
    MENSTRUAL(
        displayName = "Menstrual Phase",
        description = "Shedding of the uterine lining as a new cycle begins.",
        guidance = "Rest gently, stay warm, and keep iron-rich foods and water close."
    ),
    FOLLICULAR(
        displayName = "Follicular Phase",
        description = "Estrogen rises steadily as the body prepares to ovulate.",
        guidance = "Energy and focus often build gradually during these days."
    ),
    OVULATORY(
        displayName = "Estimated Ovulatory Window",
        description = "Calendar-based estimate of ovulation; actual timing varies naturally from cycle to cycle.",
        guidance = "Many people feel higher energy during this window. Not intended for contraception."
    ),
    LUTEAL(
        displayName = "Luteal Phase",
        description = "Progesterone rises to prepare the body after ovulation.",
        guidance = "Energy may wind down gently — prioritize calm routines and sleep."
    ),
    UNKNOWN(
        displayName = "Awaiting First Log",
        description = "Log your most recent period to begin personalized predictions.",
        guidance = "Adding past cycles improves accuracy from day one."
    )
}

@Serializable
enum class ThemeMode(val label: String) {
    LIGHT("Cotton Paper"),
    DARK("Night Journal"),
    SYSTEM("System")
}

@Serializable
enum class AppMode {
    OWNER,
    PARTNER_VIEW_ONLY
}

@Serializable
data class PeriodEntry(
    val id: String,
    val calendarEventId: String? = null,
    @Serializable(with = LocalDateSerializer::class)
    val startDate: LocalDate,
    @Serializable(with = LocalDateSerializer::class)
    val endDate: LocalDate? = null,
    val flow: FlowIntensity = FlowIntensity.MEDIUM,
    val symptoms: Set<Symptom> = emptySet(),
    val notes: String = "",
    val isOngoing: Boolean = false
) {
    fun durationDays(today: LocalDate = LocalDate.now()): Int {
        val effectiveEnd = when {
            endDate != null -> endDate
            isOngoing && !today.isBefore(startDate) -> today
            else -> startDate
        }
        return (ChronoUnit.DAYS.between(startDate, effectiveEnd).toInt() + 1).coerceAtLeast(1)
    }
}

data class CyclePrediction(
    val nextPeriodStart: LocalDate?,
    val windowStart: LocalDate?,
    val windowEnd: LocalDate?,
    val predictedCycleLength: Int,
    val predictedPeriodDuration: Int,
    val confidenceDays: Int,
    val currentCycleDay: Int?,
    val currentPhase: CyclePhase,
    val estimatedOvulationDate: LocalDate?,
    val fertileWindowStart: LocalDate?,
    val fertileWindowEnd: LocalDate?,
    val daysUntilNextPeriod: Int?,
    val isLate: Boolean,
    val daysLate: Int,
    val cyclesUsedCount: Int,
    val outliersExcludedCount: Int,
    val phaseRanges: PhaseRanges,
    val isIrregular: Boolean = false,
    val updatedLateWindowStart: LocalDate? = null,
    val updatedLateWindowEnd: LocalDate? = null
)

data class PhaseRanges(
    val menstrualEndDay: Int,
    val follicularEndDay: Int,
    val ovulatoryEndDay: Int,
    val totalDays: Int
)

data class CycleStats(
    val averageCycleLength: Double?,
    val averagePeriodDuration: Double?,
    val cycleStdDev: Double?,
    val totalPeriodsLogged: Int,
    val shortestCycle: Int?,
    val longestCycle: Int?
)

@Serializable
data class CalendarInfo(
    val id: String,
    val summary: String,
    val primary: Boolean = false,
    val accessRole: String = "owner"
)

data class OtaReleaseInfo(
    val versionName: String,
    val releaseNotes: String,
    val apkDownloadUrl: String,
    val htmlUrl: String
)

@Serializable
data class PartnerSharePayload(
    val version: Int = 1,
    val calendarId: String,
    val ownerName: String,
    val keyword: String = "Period",
    val showDetails: Boolean = true
)

data class PartnerAccessRule(
    val ruleId: String,
    val email: String,
    val role: String
)
