package com.twofold.app.domain.health

import com.twofold.app.domain.model.BmiProfile
import com.twofold.app.domain.model.HeightEntry
import com.twofold.app.domain.model.WeightEntry
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class BmiTest {
    private val today = LocalDate.of(2026, 6, 15)
    private fun w(date: String, kg: Float) = WeightEntry(date, date, kg)

    @Test fun bmiFormulaIsKgOverMetresSquared() {
        assertEquals(60.0 / (1.65 * 1.65), Bmi.value(60f, 165f)!!, 1e-9)
        assertEquals(60.0 * 10000 / (165.0 * 165.0), Bmi.value(60f, 165f)!!, 1e-9)   // the cm form is identical
        assertEquals(22.0386, Bmi.value(60f, 165f)!!, 1e-4)
    }

    @Test fun fractionalHeightAndWeightKeepPrecision() {
        assertEquals(58.5 * 10000 / (162.5 * 162.5), Bmi.value(58.5f, 162.5f)!!, 1e-9)
        assertEquals(60.0 * 10000 / (165.15 * 165.15), Bmi.value(60f, 165.15f)!!, 1e-9)
        // No integer division anywhere: 70 kg at 175 cm is 22.857..., not 22.
        assertEquals(22.857142857, Bmi.value(70f, 175f)!!, 1e-8)
    }

    @Test fun classificationUsesTheUnroundedValue() {
        // 76.5 kg at 175 cm = 24.98: displays as "25.0" but is below 25, so it stays in the normal range.
        val v = Bmi.value(76.5f, 175f)!!
        assertTrue(v < 25.0); assertEquals("25.0", "%.1f".format(java.util.Locale.ROOT, v))
        assertEquals(BmiCategory.NORMAL, Bmi.category(v))
    }

    @Test fun invalidInputsGiveNoBmi() {
        assertNull(Bmi.value(60f, 0f)); assertNull(Bmi.value(60f, 50f)); assertNull(Bmi.value(60f, 300f))
        assertNull(Bmi.value(5f, 165f)); assertNull(Bmi.value(500f, 165f))
        assertNull(Bmi.value(-60f, 165f)); assertNull(Bmi.value(60f, -165f)); assertNull(Bmi.value(0f, 165f))
        assertNull(Bmi.value(Float.NaN, 165f)); assertNull(Bmi.value(60f, Float.NaN))
        assertNull(Bmi.value(Float.POSITIVE_INFINITY, 165f)); assertNull(Bmi.value(60f, Float.POSITIVE_INFINITY))
        assertNull(Bmi.result(60f, null, 30))
    }

    @Test fun whoInternationalBoundaries() {
        assertEquals(BmiCategory.UNDERWEIGHT, Bmi.category(18.4999))
        assertEquals(BmiCategory.NORMAL, Bmi.category(18.5))
        assertEquals(BmiCategory.NORMAL, Bmi.category(24.9999))
        assertEquals(BmiCategory.OVERWEIGHT, Bmi.category(25.0))
        assertEquals(BmiCategory.OVERWEIGHT, Bmi.category(29.9999))
        assertEquals(BmiCategory.OBESE_I, Bmi.category(30.0))
        assertEquals(BmiCategory.OBESE_I, Bmi.category(34.9999))
        assertEquals(BmiCategory.OBESE_II, Bmi.category(35.0))
        assertEquals(BmiCategory.OBESE_II, Bmi.category(39.9999))
        assertEquals(BmiCategory.OBESE_III, Bmi.category(40.0))
        assertEquals(BmiCategory.OBESE_III, Bmi.category(55.0))
    }

    @Test fun exactBoundaryValuesFromRealInputs() {
        // At 200 cm the BMI is kg / 4, so these land exactly on the cut-offs.
        fun cat(kg: Float) = Bmi.category(Bmi.value(kg, 200f)!!)
        assertEquals(BmiCategory.NORMAL, cat(74f))        // 18.5
        assertEquals(BmiCategory.OVERWEIGHT, cat(100f))   // 25
        assertEquals(BmiCategory.OBESE_I, cat(120f))      // 30
        assertEquals(BmiCategory.OBESE_II, cat(140f))     // 35
        assertEquals(BmiCategory.OBESE_III, cat(160f))    // 40
    }

    @Test fun asianThresholdsAreSeparateFromWho() {
        assertEquals(AsianBmiRange.UNDERWEIGHT, Bmi.asianRange(18.4999))
        assertEquals(AsianBmiRange.BELOW_INCREASED_RISK, Bmi.asianRange(18.5))
        assertEquals(AsianBmiRange.BELOW_INCREASED_RISK, Bmi.asianRange(22.9999))
        assertEquals(AsianBmiRange.INCREASED_RISK, Bmi.asianRange(23.0))
        assertEquals(AsianBmiRange.INCREASED_RISK, Bmi.asianRange(27.4999))
        assertEquals(AsianBmiRange.HIGHER_RISK, Bmi.asianRange(27.5))
        // 24 is "overweight"? No: normal internationally, increased-risk on the Asian scale. Both are reported, neither replaces the other.
        val r = Bmi.result(69.12f, 170f, 30)!!   // BMI 23.9
        assertEquals(BmiCategory.NORMAL, r.category); assertEquals(AsianBmiRange.INCREASED_RISK, r.asian)
    }

    @Test fun adultCategoriesOnlyFromTwenty() {
        val teen = Bmi.result(55f, 165f, 19)!!
        assertNull(teen.category); assertNull(teen.asian); assertEquals(BmiAgeNote.UNDER_20_NOT_CLASSIFIED, teen.ageNote); assertTrue(teen.value > 0)
        val adult = Bmi.result(60f, 165f, 20)!!
        assertNotNull(adult.category); assertNotNull(adult.asian); assertEquals(BmiAgeNote.ADULT, adult.ageNote)
        assertNull(Bmi.result(20f, 100f, 1))                                      // under 2: nothing
        assertNull(Bmi.result(20f, 100f, 2)!!.category)                           // 2 to 19: number only
        val unknown = Bmi.result(60f, 165f, null)!!
        assertNotNull(unknown.category); assertEquals(BmiAgeNote.AGE_UNKNOWN_ASSUMED_ADULT, unknown.ageNote)   // flagged, not silent
    }

    // ---- height over time ----
    @Test fun eachWeightUsesTheHeightInEffectOnItsDate() {
        val p = BmiProfile(heightCm = 170f, heightHistory = listOf(HeightEntry(Bmi.BASELINE, 165f), HeightEntry("2026-03-01", 170f)))
        assertEquals(165f, Bmi.heightOn(p, LocalDate.of(2026, 2, 28)))   // never the later height
        assertEquals(170f, Bmi.heightOn(p, LocalDate.of(2026, 3, 1)))
        assertEquals(170f, Bmi.heightOn(p, LocalDate.of(2026, 6, 1)))
        val first = BmiProfile(heightCm = 160f, heightHistory = listOf(HeightEntry("2026-01-01", 160f)))
        assertEquals(160f, Bmi.heightOn(first, LocalDate.of(2025, 6, 1)))   // first measurement stands for earlier dates
        assertEquals(165f, Bmi.heightOn(BmiProfile(heightCm = 165f), LocalDate.of(2020, 1, 1)))   // a single stored height
        assertNull(Bmi.heightOn(BmiProfile(), today))
    }

    @Test fun changingHeightKeepsEarlierEntriesOnTheirOldHeight() {
        val legacy = BmiProfile(heightCm = 165f)
        val updated = Bmi.withHeight(legacy, 170f, LocalDate.of(2026, 3, 1))
        assertEquals(170f, updated.heightCm)
        assertEquals(listOf(Bmi.BASELINE, "2026-03-01"), updated.heightHistory.map { it.date })
        val weights = listOf(w("2026-02-01", 65f), w("2026-04-01", 65f))
        val before = Bmi.value(65f, Bmi.heightOn(updated, LocalDate.parse(weights[0].date))!!)!!
        val after = Bmi.value(65f, Bmi.heightOn(updated, LocalDate.parse(weights[1].date))!!)!!
        assertEquals(65.0 * 10000 / (165.0 * 165.0), before, 1e-9); assertEquals(65.0 * 10000 / (170.0 * 170.0), after, 1e-9)
        // Same day again replaces rather than duplicates.
        assertEquals(2, Bmi.withHeight(updated, 171f, LocalDate.of(2026, 3, 1)).heightHistory.size)
    }

    @Test fun heightCorrectionRewritesTheWholeHistory() {
        val p = Bmi.withHeight(Bmi.withHeight(BmiProfile(heightCm = 165f), 170f, LocalDate.of(2026, 3, 1)), 175f, LocalDate.of(2026, 6, 1), correction = true)
        assertEquals(175f, p.heightCm); assertEquals(1, p.heightHistory.size)
        assertEquals(175f, Bmi.heightOn(p, LocalDate.of(2026, 1, 1)))
    }

    @Test fun bmiRecalculatesAfterWeightAndHeightEdits() {
        val profile = BmiProfile(heightCm = 165f, dateOfBirth = "1995-01-01")
        val a = Bmi.summary(listOf(w("2026-06-14", 60f)), profile, today).bmi!!.value
        val weightEdited = Bmi.summary(listOf(w("2026-06-14", 66f)), profile, today).bmi!!.value
        assertNotEquals(a, weightEdited, 1e-6)
        val heightFixed = Bmi.summary(listOf(w("2026-06-14", 60f)), Bmi.withHeight(profile, 170f, today, correction = true), today).bmi!!.value
        assertEquals(60.0 * 10000 / (170.0 * 170.0), heightFixed, 1e-9)
    }

    @Test fun ageFromDob() {
        assertEquals(30, Bmi.ageYears("1995-06-16", today)) // birthday is tomorrow
        assertEquals(31, Bmi.ageYears("1995-06-15", today)) // birthday is today
        assertNull(Bmi.ageYears(null, today)); assertNull(Bmi.ageYears("nope", today))
    }

    @Test fun monthlyDueRule() {
        assertTrue(Bmi.isDue(null, today))
        assertFalse(Bmi.isDue(LocalDate.of(2026, 5, 16), today))   // due 2026-06-16
        assertTrue(Bmi.isDue(LocalDate.of(2026, 5, 15), today))    // due today
        assertTrue(Bmi.isDue(LocalDate.of(2026, 1, 1), today))
        assertTrue(Bmi.isDue(LocalDate.of(2026, 1, 31), LocalDate.of(2026, 2, 28))) // month-end clamps to Feb 28
    }

    @Test fun summaryTrendsAndBmi() {
        val weights = listOf(w("2026-04-15", 62f), w("2026-05-15", 61f), w("2026-06-14", 60f))
        val s = Bmi.summary(weights, BmiProfile(heightCm = 165f, dateOfBirth = "1995-01-01"), today)
        assertEquals(60f, s.latest!!.kg); assertEquals(-1f, s.changeSinceLastMonthKg!!, 0.01f); assertEquals(-2f, s.changeSinceFirstKg!!, 0.01f)
        assertEquals(22.0, s.bmi!!.value, 0.1); assertEquals(BmiCategory.NORMAL, s.bmi!!.category)
        assertFalse(s.dueForUpdate); assertEquals(LocalDate.of(2026, 7, 14), s.nextDue)
    }

    @Test fun summaryWithoutHeightOrWeights() {
        val none = Bmi.summary(emptyList(), BmiProfile(), today)
        assertNull(none.latest); assertNull(none.bmi); assertTrue(none.dueForUpdate)
        val noHeight = Bmi.summary(listOf(w("2026-06-01", 60f)), BmiProfile(), today)
        assertNull(noHeight.bmi); assertNull(noHeight.changeSinceLastMonthKg)
    }

    @Test fun summaryIgnoresUnorderedInput() {
        val s = Bmi.summary(listOf(w("2026-06-14", 60f), w("2026-04-15", 62f)), BmiProfile(heightCm = 165f), today)
        assertEquals("2026-06-14", s.latest!!.date)
    }

    // ---- reminder scheduling ----
    @Test fun reminderOneMonthAfterLastWeightAt9() {
        val now = LocalDateTime.of(2026, 6, 15, 12, 0)
        assertEquals(LocalDateTime.of(2026, 7, 5, 9, 0), Bmi.nextReminder(LocalDate.of(2026, 6, 5), now))
    }

    @Test fun overdueReminderRepeatsWeeklyNotDaily() {
        val last = LocalDate.of(2026, 4, 1)                                   // due 2026-05-01
        val a = Bmi.nextReminder(last, LocalDateTime.of(2026, 6, 15, 12, 0))   // 05-01 + 7k -> 06-19
        assertEquals(LocalDateTime.of(2026, 6, 19, 9, 0), a)
        val b = Bmi.nextReminder(last, LocalDateTime.of(2026, 6, 19, 9, 30))
        assertEquals(LocalDateTime.of(2026, 6, 26, 9, 0), b)
    }

    @Test fun noWeightYetRemindsTodayIfBefore9ElseNextWeek() {
        assertEquals(LocalDateTime.of(2026, 6, 15, 9, 0), Bmi.nextReminder(null, LocalDateTime.of(2026, 6, 15, 7, 0)))
        assertEquals(LocalDateTime.of(2026, 6, 22, 9, 0), Bmi.nextReminder(null, LocalDateTime.of(2026, 6, 15, 10, 0)))
    }
}
