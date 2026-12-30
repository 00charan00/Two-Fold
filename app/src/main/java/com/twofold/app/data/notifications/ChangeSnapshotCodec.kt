package com.twofold.app.data.notifications

import com.twofold.app.domain.ChangeAction
import com.twofold.app.domain.ChangeEntry
import com.twofold.app.domain.ChangeTopic
import com.twofold.app.domain.ScheduleChange
import com.twofold.app.domain.model.LeaveKind
import com.twofold.app.domain.model.WorkMode
import java.time.LocalDate
import java.time.format.DateTimeParseException

/**
 * Turns the remembered picture of the partner's schedule (see `OfficeChangeDetector`) into text for the phone's private
 * preferences and back. Records are separated by the ASCII "record separator" and fields by the "unit separator", control
 * characters that never appear in what people type (any that do are replaced by a space on the way in). A text that cannot
 * be read back gives null, which the detector treats as "never looked": the worst case is one missed notification, never
 * a wrong one.
 */
internal object ChangeSnapshotCodec {
    private const val RECORD = '\u001E'
    private const val FIELD = '\u001F'
    private const val FIELD_COUNT = 9

    fun encode(snapshot: Map<String, ChangeEntry>): String = snapshot.values.joinToString(RECORD.toString()) { entry ->
        listOf(
            entry.key,
            entry.value,
            entry.until?.toString().orEmpty(),
            entry.change.topic.name,
            entry.change.date?.toString().orEmpty(),
            entry.change.detail,
            entry.change.mode?.name.orEmpty(),
            entry.change.endDate?.toString().orEmpty(),
            entry.change.leaveKind?.name.orEmpty(),
        ).joinToString(FIELD.toString()) { it.clean() }
    }

    fun decode(text: String): Map<String, ChangeEntry>? {
        if (text.isEmpty()) return emptyMap()
        val result = LinkedHashMap<String, ChangeEntry>()
        for (record in text.split(RECORD)) {
            val fields = record.split(FIELD)
            if (fields.size != FIELD_COUNT) return null
            val entry = try {
                ChangeEntry(
                    key = fields[0],
                    value = fields[1],
                    until = fields[2].toDateOrNull(),
                    change = ScheduleChange(
                        topic = ChangeTopic.valueOf(fields[3]),
                        action = ChangeAction.CHANGED,
                        date = fields[4].toDateOrNull(),
                        detail = fields[5],
                        mode = fields[6].takeIf { it.isNotEmpty() }?.let { WorkMode.valueOf(it) },
                        endDate = fields[7].toDateOrNull(),
                        leaveKind = fields[8].takeIf { it.isNotEmpty() }?.let { LeaveKind.valueOf(it) },
                    ),
                )
            } catch (_: IllegalArgumentException) {
                return null
            }
            if (entry.key.isEmpty()) return null
            result[entry.key] = entry
        }
        return result
    }

    private fun String.clean(): String = replace(RECORD, ' ').replace(FIELD, ' ')

    private fun String.toDateOrNull(): LocalDate? = if (isEmpty()) {
        null
    } else {
        try {
            LocalDate.parse(this)
        } catch (_: DateTimeParseException) {
            throw IllegalArgumentException("bad date")
        }
    }
}
