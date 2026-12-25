package com.luna.cycletracker.domain

import com.luna.cycletracker.model.CyclePhase
import com.luna.cycletracker.model.CyclePrediction
import com.luna.cycletracker.model.CycleStats
import com.luna.cycletracker.model.PeriodEntry
import com.luna.cycletracker.model.PhaseRanges
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Research-grounded cycle and phase prediction engine.
 *
 * Statistical model:
 * - Population priors from Bull et al. (2019), npj Digital Medicine ("Real-world menstrual cycle
 *   characteristics of more than 600,000 menstrual cycles"): mean cycle length 29.3 days,
 *   luteal phase ~12.4 days (rounded to 12), follicular phase absorbs most variation,
 *   bleeding duration ~5 days.
 * - Empirical Bayes shrinkage combined with Exponentially Weighted Moving Average (EWMA, lambda=0.85)
 *   so all historical logs contribute while recent shifts carry higher weight.
 * - Adaptive missed-log detection: excludes gaps < 15 or > 65 days, and when the user has >= 3
 *   normal cycles, also excludes gaps within ±20% of 2x their personal median cycle length.
 * - Conditional late-period forecasting (Li & Urteaga et al., JAMIA 2022): when a period is late,
 *   computes truncated-normal expectation E[L | L >= currentDay] for an updated forward window.
 */
object CyclePredictor {
    const val PRIOR_CYCLE_MEAN = 29.3
    const val PRIOR_CYCLE_STRENGTH = 2.0
    const val PRIOR_CYCLE_SD = 3.0

    const val PRIOR_DURATION_MEAN = 5.0
    const val PRIOR_DURATION_STRENGTH = 1.5

    const val EWMA_LAMBDA = 0.85
    const val LUTEAL_PHASE_DAYS = 12

    private const val MIN_VALID_CYCLE = 15
    private const val MAX_VALID_CYCLE = 65
    private const val NORMAL_CYCLE_MIN = 21
    private const val NORMAL_CYCLE_MAX = 45
    private const val BORDERLINE_WEIGHT_FACTOR = 0.35

    private const val MIN_VALID_DURATION = 1
    private const val MAX_VALID_DURATION = 12
    private const val MAX_ONGOING_MENSTRUAL_DAYS = 14
    private const val IRREGULAR_SD_THRESHOLD = 7.0
    private const val FUTURE_PROJECTION_CYCLES = 6

    fun predict(
        periods: List<PeriodEntry>,
        today: LocalDate = LocalDate.now()
    ): CyclePrediction {
        val sorted = normalizePeriods(periods)
        if (sorted.isEmpty()) {
            val defaultLen = PRIOR_CYCLE_MEAN.roundToInt()
            val defaultDur = PRIOR_DURATION_MEAN.roundToInt()
            val defaultRanges = computePhaseRanges(defaultLen, defaultDur)
            return CyclePrediction(
                nextPeriodStart = null,
                windowStart = null,
                windowEnd = null,
                predictedCycleLength = defaultLen,
                predictedPeriodDuration = defaultDur,
                confidenceDays = PRIOR_CYCLE_SD.roundToInt(),
                currentCycleDay = null,
                currentPhase = CyclePhase.UNKNOWN,
                estimatedOvulationDate = null,
                fertileWindowStart = null,
                fertileWindowEnd = null,
                daysUntilNextPeriod = null,
                isLate = false,
                daysLate = 0,
                cyclesUsedCount = 0,
                outliersExcludedCount = 0,
                phaseRanges = defaultRanges,
                isIrregular = false
            )
        }

        // 1. Extract start-to-start gaps with hard bounds + adaptive skipped-log detection.
        val candidateGaps = mutableListOf<Int>()
        var outliersExcluded = 0
        for (i in 1 until sorted.size) {
            val gap = ChronoUnit.DAYS.between(sorted[i - 1].startDate, sorted[i].startDate).toInt()
            if (gap < MIN_VALID_CYCLE || gap > MAX_VALID_CYCLE) {
                outliersExcluded++
            } else {
                candidateGaps.add(gap)
            }
        }

        val normalForMedian = candidateGaps.filter { it in NORMAL_CYCLE_MIN..NORMAL_CYCLE_MAX }
        val personalMedian = if (normalForMedian.size >= 3) median(normalForMedian) else null

        val rawCycles = mutableListOf<Int>()
        for (gap in candidateGaps) {
            val isProbableSkippedLog = personalMedian != null &&
                gap > personalMedian * 1.6 &&
                abs(gap - (2.0 * personalMedian)) <= (2.0 * personalMedian * 0.20)
            if (isProbableSkippedLog) {
                outliersExcluded++
            } else {
                rawCycles.add(gap)
            }
        }

        data class WeightedObs(val value: Double, val weight: Double)

        val cycleObs = rawCycles.mapIndexed { index, length ->
            val age = rawCycles.size - 1 - index
            val recencyWeight = EWMA_LAMBDA.pow(age)
            val qualityWeight = if (length in NORMAL_CYCLE_MIN..NORMAL_CYCLE_MAX) 1.0 else BORDERLINE_WEIGHT_FACTOR
            WeightedObs(length.toDouble(), recencyWeight * qualityWeight)
        }

        val totalCycleWeight = cycleObs.sumOf { it.weight }
        val posteriorCycleMean = (PRIOR_CYCLE_STRENGTH * PRIOR_CYCLE_MEAN +
            cycleObs.sumOf { it.weight * it.value }) / (PRIOR_CYCLE_STRENGTH + totalCycleWeight)
        val predictedCycleLength = posteriorCycleMean.roundToInt().coerceIn(21, 55)

        val posteriorSd = if (cycleObs.size >= 2 && totalCycleWeight > 0.0) {
            val weightedVar = cycleObs.sumOf { obs ->
                val diff = obs.value - posteriorCycleMean
                obs.weight * diff * diff
            } / totalCycleWeight
            val shrunkVar = (PRIOR_CYCLE_STRENGTH * PRIOR_CYCLE_SD * PRIOR_CYCLE_SD +
                totalCycleWeight * weightedVar) / (PRIOR_CYCLE_STRENGTH + totalCycleWeight)
            sqrt(shrunkVar)
        } else {
            PRIOR_CYCLE_SD
        }
        val confidenceDays = posteriorSd.roundToInt().coerceIn(1, 10)
        val isIrregular = rawCycles.size >= 3 && posteriorSd >= IRREGULAR_SD_THRESHOLD

        // 2. Empirical Bayes + EWMA for bleeding duration.
        val validDurations = sorted.mapNotNull { entry ->
            val end = entry.endDate ?: return@mapNotNull null
            val dur = ChronoUnit.DAYS.between(entry.startDate, end).toInt() + 1
            if (dur in MIN_VALID_DURATION..MAX_VALID_DURATION) dur else null
        }

        val durationObs = validDurations.mapIndexed { index, dur ->
            val age = validDurations.size - 1 - index
            WeightedObs(dur.toDouble(), EWMA_LAMBDA.pow(age))
        }
        val totalDurWeight = durationObs.sumOf { it.weight }
        val posteriorDurMean = (PRIOR_DURATION_STRENGTH * PRIOR_DURATION_MEAN +
            durationObs.sumOf { it.weight * it.value }) / (PRIOR_DURATION_STRENGTH + totalDurWeight)
        val predictedDuration = posteriorDurMean.roundToInt().coerceIn(2, 10)

        // 3. Dates relative to the most recent logged period (preferring latest start <= today).
        val latest = sorted.lastOrNull { !it.startDate.isAfter(today) } ?: sorted.last()
        val currentCycleDay = (ChronoUnit.DAYS.between(latest.startDate, today).toInt() + 1).coerceAtLeast(1)

        val nextPeriodStart = latest.startDate.plusDays(predictedCycleLength.toLong())
        val windowStart = nextPeriodStart.minusDays(confidenceDays.toLong())
        val windowEnd = nextPeriodStart.plusDays(confidenceDays.toLong())

        val daysDiff = ChronoUnit.DAYS.between(today, nextPeriodStart).toInt()
        val isLate = daysDiff < 0
        val daysLate = if (isLate) -daysDiff else 0

        // Conditional late-period forward expectation E[L | L >= currentDay].
        var updatedLateStart: LocalDate? = null
        var updatedLateEnd: LocalDate? = null
        if (isLate) {
            val remainingDays = conditionalRemainingDays(
                mean = posteriorCycleMean,
                sd = posteriorSd.coerceAtLeast(1.5),
                currentDay = currentCycleDay
            )
            updatedLateStart = today.plusDays((remainingDays - 1).coerceAtLeast(1).toLong())
            updatedLateEnd = today.plusDays((remainingDays + confidenceDays.coerceAtMost(4)).coerceAtLeast(2).toLong())
        }

        val ranges = computePhaseRanges(predictedCycleLength, predictedDuration)
        val ovulationDay = ranges.ovulatoryEndDay - 1
        val estimatedOvulationDate = latest.startDate.plusDays((ovulationDay - 1).toLong())
        val fertileWindowStart = estimatedOvulationDate.minusDays(5)
        val fertileWindowEnd = estimatedOvulationDate.plusDays(1)

        val phase = classifyPhase(
            latest = latest,
            today = today,
            currentCycleDay = currentCycleDay,
            predictedDuration = predictedDuration,
            ranges = ranges
        )

        return CyclePrediction(
            nextPeriodStart = nextPeriodStart,
            windowStart = windowStart,
            windowEnd = windowEnd,
            predictedCycleLength = predictedCycleLength,
            predictedPeriodDuration = predictedDuration,
            confidenceDays = confidenceDays,
            currentCycleDay = currentCycleDay,
            currentPhase = phase,
            estimatedOvulationDate = estimatedOvulationDate,
            fertileWindowStart = fertileWindowStart,
            fertileWindowEnd = fertileWindowEnd,
            daysUntilNextPeriod = daysDiff,
            isLate = isLate,
            daysLate = daysLate,
            cyclesUsedCount = rawCycles.size,
            outliersExcludedCount = outliersExcluded,
            phaseRanges = ranges,
            isIrregular = isIrregular,
            updatedLateWindowStart = updatedLateStart,
            updatedLateWindowEnd = updatedLateEnd
        )
    }

    /**
     * Discrete truncated-normal expectation of remaining days given the cycle has already
     * reached [currentDay]. Ensures a calm, realistic forward estimate when late.
     */
    private fun conditionalRemainingDays(mean: Double, sd: Double, currentDay: Int): Int {
        val maxDay = maxOf(currentDay + 21, (mean + 4 * sd).roundToInt())
        var weightSum = 0.0
        var weightedDaySum = 0.0
        val twoVar = 2.0 * sd * sd
        for (d in currentDay..maxDay) {
            val z = (d - mean)
            val w = exp(-(z * z) / twoVar)
            weightSum += w
            weightedDaySum += w * d
        }
        val expectedDay = if (weightSum > 1e-12) weightedDaySum / weightSum else currentDay + 3.0
        return (expectedDay - currentDay).roundToInt().coerceAtLeast(1)
    }

    fun computePhaseRanges(cycleLength: Int, periodDuration: Int): PhaseRanges {
        val luteal = if (cycleLength < 23) (cycleLength * 0.45).roundToInt() else LUTEAL_PHASE_DAYS
        val ovulationDay = (cycleLength - luteal).coerceAtLeast(periodDuration + 2)
        val menstrualEnd = periodDuration.coerceIn(1, (ovulationDay - 3).coerceAtLeast(1))
        val follicularEnd = (ovulationDay - 3).coerceAtLeast(menstrualEnd)
        val ovulatoryEnd = (ovulationDay + 1).coerceAtMost(cycleLength)
        return PhaseRanges(
            menstrualEndDay = menstrualEnd,
            follicularEndDay = follicularEnd,
            ovulatoryEndDay = ovulatoryEnd,
            totalDays = cycleLength
        )
    }

    private fun classifyPhase(
        latest: PeriodEntry,
        today: LocalDate,
        currentCycleDay: Int,
        predictedDuration: Int,
        ranges: PhaseRanges
    ): CyclePhase {
        if (today.isBefore(latest.startDate)) return CyclePhase.UNKNOWN
        val inLoggedMenstrual = when {
            latest.isOngoing && currentCycleDay <= MAX_ONGOING_MENSTRUAL_DAYS -> true
            latest.endDate != null && !today.isAfter(latest.endDate) -> true
            latest.endDate == null && currentCycleDay in 1..predictedDuration -> true
            else -> false
        }
        if (inLoggedMenstrual) return CyclePhase.MENSTRUAL

        return when {
            currentCycleDay <= ranges.follicularEndDay -> CyclePhase.FOLLICULAR
            currentCycleDay <= ranges.ovulatoryEndDay -> CyclePhase.OVULATORY
            else -> CyclePhase.LUTEAL
        }
    }

    fun computeStats(periods: List<PeriodEntry>): CycleStats {
        val sorted = normalizePeriods(periods)
        val validCycles = mutableListOf<Int>()
        for (i in 1 until sorted.size) {
            val gap = ChronoUnit.DAYS.between(sorted[i - 1].startDate, sorted[i].startDate).toInt()
            if (gap in MIN_VALID_CYCLE..MAX_VALID_CYCLE) {
                validCycles.add(gap)
            }
        }
        val validDurations = sorted.mapNotNull { entry ->
            val end = entry.endDate ?: return@mapNotNull null
            val dur = ChronoUnit.DAYS.between(entry.startDate, end).toInt() + 1
            if (dur in MIN_VALID_DURATION..MAX_VALID_DURATION) dur else null
        }

        val avgCycle = if (validCycles.isNotEmpty()) validCycles.average() else null
        val avgDur = if (validDurations.isNotEmpty()) validDurations.average() else null
        val sd = if (validCycles.size >= 2 && avgCycle != null) {
            val variance = validCycles.sumOf { (it - avgCycle) * (it - avgCycle) } / validCycles.size
            sqrt(variance)
        } else {
            null
        }

        return CycleStats(
            averageCycleLength = avgCycle,
            averagePeriodDuration = avgDur,
            cycleStdDev = sd,
            totalPeriodsLogged = sorted.size,
            shortestCycle = validCycles.minOrNull(),
            longestCycle = validCycles.maxOrNull()
        )
    }

    enum class DayMarker {
        LOGGED_PERIOD,
        PREDICTED_PERIOD,
        OVULATORY_WINDOW,
        NONE
    }

    fun getMonthDayMarkers(
        yearMonth: YearMonth,
        periods: List<PeriodEntry>,
        prediction: CyclePrediction,
        today: LocalDate = LocalDate.now()
    ): Map<LocalDate, DayMarker> {
        val markers = mutableMapOf<LocalDate, DayMarker>()
        val daysInMonth = yearMonth.lengthOfMonth()

        val predictedRanges = mutableListOf<Pair<LocalDate, LocalDate>>()
        val ovulatoryRanges = mutableListOf<Pair<LocalDate, LocalDate>>()

        val firstPredStart = prediction.nextPeriodStart
        if (firstPredStart != null) {
            val cycleLen = prediction.predictedCycleLength.coerceAtLeast(21).toLong()
            val durMinus1 = (prediction.predictedPeriodDuration - 1).coerceAtLeast(0).toLong()
            val luteal = if (cycleLen < 23) (cycleLen * 0.45).roundToInt().toLong() else LUTEAL_PHASE_DAYS.toLong()
            for (k in 0 until FUTURE_PROJECTION_CYCLES) {
                val pStart = firstPredStart.plusDays(cycleLen * k)
                val pEnd = pStart.plusDays(durMinus1)
                predictedRanges.add(pStart to pEnd)

                // Estimated ovulation falls ~luteal days before each predicted period start.
                val estOv = pStart.minusDays(luteal)
                ovulatoryRanges.add(estOv.minusDays(2) to estOv.plusDays(1))
            }
        }

        for (day in 1..daysInMonth) {
            val date = yearMonth.atDay(day)
            val isLogged = periods.any { entry ->
                val end = entry.endDate
                    ?: if (entry.isOngoing && !today.isBefore(entry.startDate)) today else entry.startDate
                !date.isBefore(entry.startDate) && !date.isAfter(end)
            }
            val marker = when {
                isLogged -> DayMarker.LOGGED_PERIOD
                predictedRanges.any { (s, e) -> !date.isBefore(s) && !date.isAfter(e) } -> DayMarker.PREDICTED_PERIOD
                ovulatoryRanges.any { (s, e) -> !date.isBefore(s) && !date.isAfter(e) } -> DayMarker.OVULATORY_WINDOW
                else -> DayMarker.NONE
            }
            if (marker != DayMarker.NONE) {
                markers[date] = marker
            }
        }
        return markers
    }

    private fun median(values: List<Int>): Double {
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 0) (sorted[mid - 1] + sorted[mid]) / 2.0 else sorted[mid].toDouble()
    }

    private fun normalizePeriods(periods: List<PeriodEntry>): List<PeriodEntry> {
        return periods
            .sortedBy { it.startDate }
            .distinctBy { it.startDate }
    }
}
