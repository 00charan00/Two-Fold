package com.twofold.app.feature.health.calendar

import com.twofold.app.domain.cycle.FertilityAvailability
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The safe-day and calendar wording lives in strings.xml, so this reads that file. It keeps the Floralis rules true:
 * always the one-line disclaimer, never wording that sounds like a diagnosis or a guarantee, and every estimate called
 * an estimate.
 */
class SafeDayWordingTest {
    private val strings: Map<String, String> by lazy {
        val file = listOf("src/main/res/values/strings.xml", "app/src/main/res/values/strings.xml").map(::File).first { it.exists() }
        Regex("""<string name="([^"]+)">(.*?)</string>""", RegexOption.DOT_MATCHES_ALL)
            .findAll(file.readText()).associate { it.groupValues[1] to it.groupValues[2] }
    }

    private fun s(name: String) = strings[name] ?: error("missing string $name")

    @Test fun theConfirmationStillSaysEstimateAndTheOneLineDisclaimerIsGone() {
        // The user asked for the always-visible one-line disclaimer to be removed (task 45); the confirmation stays.
        assertNull(strings["safe_disclaimer"])
        val confirm = s("safe_confirm_body")
        assertTrue(confirm.contains("estimate", ignoreCase = true))
        assertTrue(confirm.contains("not contraception", ignoreCase = true))
        assertTrue(confirm.contains("STIs"))
        assertTrue(confirm.contains("still possible", ignoreCase = true))
    }

    @Test fun noSafeDayOrCalendarTextDiagnosesOrGuarantees() {
        val forbidden = listOf("you are pregnant", "you're pregnant", "you aren't pregnant", "you are not pregnant", "guarantee", "100%", "no risk", "can't get pregnant", "cannot get pregnant", "diagnos")
        strings.filterKeys { it.startsWith("safe_") || it.startsWith("cal_") }.forEach { (name, text) ->
            forbidden.forEach { assertFalse("$name says \"$it\"", text.contains(it, ignoreCase = true)) }
        }
    }

    @Test fun theLatePeriodNoteOnlySuggestsATest() {
        val late = s("safe_unavailable_late")
        assertTrue(late.contains("pregnancy test"))
        assertTrue(late.contains("later than usual"))
    }

    @Test fun everyReasonThereIsNoEstimateHasItsOwnWords() {
        val texts = FertilityAvailability.entries.map { it.unavailableRes() }
        assertNull(FertilityAvailability.AVAILABLE.unavailableRes())
        assertEquals(FertilityAvailability.entries.size - 1, texts.filterNotNull().toSet().size)
    }

    @Test fun everythingThatIsAnEstimateSaysSo() {
        listOf("cal_legend_predicted", "cal_legend_fertile", "cal_legend_safe", "cal_next_title", "cal_day_predicted", "cal_day_fertile", "cal_day_safe", "safe_title")
            .forEach { assertTrue("$it should say estimate", s(it).contains("estimate", ignoreCase = true)) }
        assertTrue(s("cal_legend_ovulation").contains("Estimated"))
        assertTrue(s("cal_day_ovulation").contains("rough guide", ignoreCase = true))
        assertTrue(s("cal_phase_today").contains("estimate", ignoreCase = true))
        assertNotNull(strings["safe_method_standard"])
    }
}
