package com.twofold.app.data.approvals

import com.twofold.app.domain.model.DeletableKind
import com.twofold.app.domain.model.DeleteOutcome

/** For repository tests: deletes straight away, as if nobody needed to be asked. */
object PassThroughGate : DeleteGate {
    override suspend fun guard(
        kind: DeletableKind,
        itemId: String,
        title: String,
        shared: Boolean,
        delete: suspend () -> Unit,
    ): DeleteOutcome {
        delete()
        return DeleteOutcome.DELETED
    }
}

/** For tests of what a repository asks the gate: records the calls and never deletes. */
class RecordingGate(private val outcome: DeleteOutcome = DeleteOutcome.ASKED) : DeleteGate {
    data class Call(val kind: DeletableKind, val itemId: String, val title: String, val shared: Boolean)

    val calls = mutableListOf<Call>()

    override suspend fun guard(
        kind: DeletableKind,
        itemId: String,
        title: String,
        shared: Boolean,
        delete: suspend () -> Unit,
    ): DeleteOutcome {
        calls += Call(kind, itemId, title, shared)
        if (outcome == DeleteOutcome.DELETED) delete()
        return outcome
    }
}
