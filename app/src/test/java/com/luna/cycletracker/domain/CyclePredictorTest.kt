package com.luna.cycletracker.domain

import com.luna.cycletracker.model.CyclePhase
import com.luna.cycletracker.model.PeriodEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class CyclePredictorTest {

    @Test
    fun noPeriods_returnsUnknownPhaseAndPrior() {
        val result = CyclePredictor.predict(emptyList(), today = LocalDate.of(2026, 6, 1))
        assertEquals(CyclePhase.UNKNOWN, result.currentPhase)
        assertNull(result.nextPeriodStart)
        assertEquals(29, result.predictedCycleLength)
        assertEquals(0, result.cyclesUsedCount)
    }

    @Test
    fun singlePeriod_classifiesAllFourPhases() {
        val start = LocalDate.of(2026, 6, 1)
        val period = PeriodEntry(id = "p1", startDate = start, endDate = start.plusDays(4))

        assertEquals(CyclePhase.MENSTRUAL, CyclePredictor.predict(listOf(period), start.plusDays(2)).currentPhase)
        assertEquals(CyclePhase.FOLLICULAR, CyclePredictor.predict(listOf(period), start.plusDays(7)).currentPhase)
        assertEquals(CyclePhase.OVULATORY, CyclePredictor.predict(listOf(period), start.plusDays(16)).currentPhase)
        assertEquals(CyclePhase.LUTEAL, CyclePredictor.predict(listOf(period), start.plusDays(23)).currentPhase)
    }

    @Test
    fun ewma_weightsRecentCyclesMoreStrongly() {
        // Older cycles: 28d; recent cycles shifted to 34d.
        val starts = listOf(
            LocalDate.of(2025, 1, 1),
            LocalDate.of(2025, 1, 29), // 28
            LocalDate.of(2025, 2, 26), // 28
            LocalDate.of(2025, 3, 26), // 28
            LocalDate.of(2025, 4, 29), // 34
            LocalDate.of(2025, 6, 2),  // 34
            LocalDate.of(2025, 7, 6)   // 34
        )
        val periods = starts.mapIndexed { i, d ->
            PeriodEntry(id = "p$i", startDate = d, endDate = d.plusDays(4))
        }
        val prediction = CyclePredictor.predict(periods, today = LocalDate.of(2025, 7, 15))
        assertTrue("Expected prediction > 30 due to EWMA recency weighting, got ${prediction.predictedCycleLength}", prediction.predictedCycleLength >= 31)
        assertEquals(6, prediction.cyclesUsedCount)
        assertEquals(0, prediction.outliersExcludedCount)
    }

    @Test
    fun adaptiveMissedLog_excludesProbableSkippedCycle() {
        // Regular 28-day user with one 56-day gap (missed log).
        val starts = listOf(
            LocalDate.of(2025, 1, 1),
            LocalDate.of(2025, 1, 29), // 28
            LocalDate.of(2025, 2, 26), // 28
            LocalDate.of(2025, 3, 26), // 28
            LocalDate.of(2025, 5, 21), // 56 (probable missed log)
            LocalDate.of(2025, 6, 18)  // 28
        )
        val periods = starts.mapIndexed { i, d ->
            PeriodEntry(id = "p$i", startDate = d, endDate = d.plusDays(4))
        }
        val prediction = CyclePredictor.predict(periods, today = LocalDate.of(2025, 6, 25))
        assertEquals(1, prediction.outliersExcludedCount)
        assertEquals(4, prediction.cyclesUsedCount)
        assertTrue(prediction.predictedCycleLength in 27..29)
    }

    @Test
    fun latePeriod_providesUpdatedConditionalWindow() {
        val starts = listOf(
            LocalDate.of(2026, 1, 1),
            LocalDate.of(2026, 1, 29),
            LocalDate.of(2026, 2, 26),
            LocalDate.of(2026, 3, 26)
        )
        val periods = starts.mapIndexed { i, d ->
            PeriodEntry(id = "p$i", startDate = d, endDate = d.plusDays(4))
        }
        // Expected around Apr 23-24; check on Apr 28 (late).
        val today = LocalDate.of(2026, 4, 28)
        val prediction = CyclePredictor.predict(periods, today = today)
        assertTrue(prediction.isLate)
        assertTrue(prediction.daysLate > 0)
        assertNotNull(prediction.updatedLateWindowStart)
        assertNotNull(prediction.updatedLateWindowEnd)
        assertFalse(prediction.updatedLateWindowStart!!.isBefore(today))
    }

    @Test
    fun monthDayMarkers_projectsFutureCycles() {
        val start = LocalDate.of(2026, 1, 1)
        val periods = listOf(
            PeriodEntry(id = "p1", startDate = start, endDate = start.plusDays(4))
        )
        val prediction = CyclePredictor.predict(periods, today = LocalDate.of(2026, 1, 10))
        // Check 2 months ahead (March 2026) still shows predicted markers.
        val marchMarkers = CyclePredictor.getMonthDayMarkers(
            yearMonth = YearMonth.of(2026, 3),
            periods = periods,
            prediction = prediction,
            today = LocalDate.of(2026, 1, 10)
        )
        assertTrue(marchMarkers.values.contains(CyclePredictor.DayMarker.PREDICTED_PERIOD))
    }

    @Test
    fun computeStats_returnsExpectedAverages() {
        val starts = listOf(
            LocalDate.of(2026, 1, 1),
            LocalDate.of(2026, 1, 29), // 28
            LocalDate.of(2026, 2, 28)  // 30
        )
        val periods = starts.mapIndexed { i, d ->
            PeriodEntry(id = "p$i", startDate = d, endDate = d.plusDays(3)) // 4 days each
        }
        val stats = CyclePredictor.computeStats(periods)
        assertEquals(29.0, stats.averageCycleLength!!, 0.01)
        assertEquals(4.0, stats.averagePeriodDuration!!, 0.01)
        assertEquals(28, stats.shortestCycle)
        assertEquals(30, stats.longestCycle)
    }
}
