package com.twofold.app.data.notifications

import com.twofold.app.domain.ChangeAction
import com.twofold.app.domain.ChangeEntry
import com.twofold.app.domain.ChangeTopic
import com.twofold.app.domain.ScheduleChange
import com.twofold.app.domain.model.LeaveKind
import com.twofold.app.domain.model.WorkMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ChangeSnapshotCodecTest {
    private val day = LocalDate.of(2027, 3, 3)

    private fun entry(key: String, change: ScheduleChange, until: LocalDate? = day, value: String = "v") =
        ChangeEntry(key, value, until, change)

    @Test
    fun anEmptyPicture_roundTrips() {
        assertEquals("", ChangeSnapshotCodec.encode(emptyMap()))
        assertEquals(emptyMap<String, ChangeEntry>(), ChangeSnapshotCodec.decode(""))
    }

    @Test
    fun everyKindOfEntry_roundTrips_exactly() {
        val week = entry("week", ScheduleChange(ChangeTopic.USUAL_WEEK, ChangeAction.CHANGED, null, ""), until = null, value = "HOME,OFF")
        val exception = entry("exc|$day", ScheduleChange(ChangeTopic.DAY, ChangeAction.CHANGED, day, "dentist", mode = WorkMode.HOME))
        val leave = entry(
            "leave|L1",
            ScheduleChange(ChangeTopic.LEAVE, ChangeAction.CHANGED, day, "Study leave", endDate = day.plusDays(2), leaveKind = LeaveKind.OTHER),
            until = day.plusDays(2),
        )
        val holiday = entry("hol|H1", ScheduleChange(ChangeTopic.HOLIDAY, ChangeAction.CHANGED, day, "Holi"))
        val original = listOf(week, exception, leave, holiday).associateBy { it.key }

        val decoded = ChangeSnapshotCodec.decode(ChangeSnapshotCodec.encode(original))

        assertEquals(original, decoded)
        assertEquals(original.keys.toList(), decoded?.keys?.toList()) // order kept too
    }

    @Test
    fun textWithNewlinesAndSymbols_survives() {
        val tricky = "line one\nline two | pipes, \"quotes\" & éè 😀"
        val original = mapOf("exc|$day" to entry("exc|$day", ScheduleChange(ChangeTopic.DAY, ChangeAction.CHANGED, day, tricky, mode = WorkMode.OFF), value = tricky))
        val decoded = ChangeSnapshotCodec.decode(ChangeSnapshotCodec.encode(original))
        assertEquals(tricky, decoded?.getValue("exc|$day")?.change?.detail)
        assertEquals(tricky, decoded?.getValue("exc|$day")?.value)
    }

    @Test
    fun theSeparatorCharacters_areNeverWrittenFromUserText() {
        val evil = "a\u001Eb\u001Fc"
        val original = mapOf("hol|H" to entry("hol|H", ScheduleChange(ChangeTopic.HOLIDAY, ChangeAction.CHANGED, day, evil), value = evil))
        val decoded = ChangeSnapshotCodec.decode(ChangeSnapshotCodec.encode(original))
        assertEquals("a b c", decoded?.getValue("hol|H")?.change?.detail)
    }

    @Test
    fun unreadableText_givesNull_neverAWrongPicture() {
        assertNull(ChangeSnapshotCodec.decode("just some text"))
        assertNull(ChangeSnapshotCodec.decode("a\u001Fb"))
        val good = ChangeSnapshotCodec.encode(
            mapOf("week" to entry("week", ScheduleChange(ChangeTopic.USUAL_WEEK, ChangeAction.CHANGED, null, ""), until = null)),
        )
        assertTrue(ChangeSnapshotCodec.decode(good) != null)
        assertNull(ChangeSnapshotCodec.decode(good.replace("USUAL_WEEK", "SOMETHING_ELSE")))
        assertNull(ChangeSnapshotCodec.decode(good.replace("week", "week").replaceFirst("\u001F\u001F", "\u001Fnot-a-date\u001F")))
        assertNull(ChangeSnapshotCodec.decode("\u001F\u001F\u001F\u001F\u001F\u001F\u001F\u001F")) // no key
    }
}
