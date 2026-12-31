package com.twofold.app.feature.health.body

import com.twofold.app.domain.health.BmiAgeNote
import com.twofold.app.domain.health.BmiCategory
import com.twofold.app.domain.model.HeightEntry
import com.twofold.app.domain.model.Owned
import com.twofold.app.domain.model.WeightEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class BuildPersonBodyTest {
    private val today = LocalDate.of(2026, 12, 31)
    private val birthday = LocalDate.of(1998, 5, 1)

    private fun w(owner: String, id: String, date: String, kg: Float) = Owned(owner, WeightEntry(id, date, kg))
    private fun h(owner: String, date: String, cm: Float) = Owned(owner, HeightEntry(date, cm))

    @Test
    fun `only the person's own records are used`() {
        val body = buildPersonBody(
            "me", "Me", true,
            weights = listOf(w("me", "1", "2026-12-01", 60f), w("you", "2", "2026-12-02", 80f)),
            heights = listOf(h("me", "2026-01-01", 160f), h("you", "2026-01-01", 190f)),
            birthday = birthday, today = today,
        )
        assertEquals(listOf("1"), body.weights.map { it.id })
        assertEquals(listOf(160f), body.heights.map { it.cm })
        assertEquals(60f, body.summary.latest?.kg)
    }

    @Test
    fun `weights are newest first and bmi uses the latest weight and height`() {
        val body = buildPersonBody(
            "me", "Me", true,
            weights = listOf(w("me", "1", "2026-10-01", 70f), w("me", "2", "2026-12-01", 64f)),
            heights = listOf(h("me", "2026-01-01", 160f)),
            birthday = birthday, today = today,
        )
        assertEquals(listOf("2", "1"), body.weights.map { it.id })
        // 64 / 1.6^2 = 25.0, which is the lower end of overweight
        val bmi = body.summary.bmi!!
        assertEquals(BmiCategory.OVERWEIGHT, bmi.category)
        assertEquals(BmiAgeNote.ADULT, bmi.ageNote)
        assertTrue(body.birthdayKnown)
    }

    @Test
    fun `an earlier weight keeps the height it was measured with`() {
        val body = buildPersonBody(
            "me", "Me", true,
            weights = listOf(w("me", "1", "2026-03-01", 50f)),
            heights = listOf(h("me", "2020-01-01", 150f), h("me", "2026-06-01", 170f)),
            birthday = birthday, today = today,
        )
        assertEquals(150f, body.summary.heightCm)
    }

    @Test
    fun `without a height there is no bmi`() {
        val body = buildPersonBody("me", "Me", true, listOf(w("me", "1", "2026-12-01", 60f)), emptyList(), birthday, today)
        assertNull(body.summary.bmi)
        assertNull(body.summary.heightCm)
    }

    @Test
    fun `without a birthday the adult words are flagged as a guess`() {
        val body = buildPersonBody(
            "me", "Me", true, listOf(w("me", "1", "2026-12-01", 60f)), listOf(h("me", "2026-01-01", 165f)), null, today,
        )
        assertFalse(body.birthdayKnown)
        assertEquals(BmiAgeNote.AGE_UNKNOWN_ASSUMED_ADULT, body.summary.bmi?.ageNote)
    }

    @Test
    fun `a weigh-in is due when nothing is logged and again a month later`() {
        val none = buildPersonBody("me", "Me", true, emptyList(), emptyList(), birthday, today)
        assertTrue(none.summary.dueForUpdate)
        val recent = buildPersonBody("me", "Me", true, listOf(w("me", "1", "2026-12-20", 60f)), emptyList(), birthday, today)
        assertFalse(recent.summary.dueForUpdate)
        val old = buildPersonBody("me", "Me", true, listOf(w("me", "1", "2026-11-20", 60f)), emptyList(), birthday, today)
        assertTrue(old.summary.dueForUpdate)
    }
}
