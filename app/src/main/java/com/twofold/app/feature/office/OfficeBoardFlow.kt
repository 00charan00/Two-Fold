package com.twofold.app.feature.office

import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.data.session.MemberDirectory
import com.twofold.app.domain.model.DayException
import com.twofold.app.domain.model.Holiday
import com.twofold.app.domain.model.Leave
import com.twofold.app.domain.model.LeaveAllowance
import com.twofold.app.domain.model.OfficeBoard
import com.twofold.app.domain.model.WeeklyPattern
import com.twofold.app.domain.repository.OfficeRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

private data class OfficeData(
    val patterns: Map<String, WeeklyPattern>,
    val exceptions: List<DayException>,
    val holidays: List<Holiday>,
    val leaves: List<Leave>,
    val allowances: List<LeaveAllowance>,
)

/**
 * The live [OfficeBoard]: both partners' schedules plus who is who. The partner is "the other member", taken from the
 * member names, so it stays correct whichever of the two is signed in.
 */
internal fun officeBoardFlow(
    repository: OfficeRepository,
    directory: MemberDirectory,
    holder: ActiveSpaceHolder,
): Flow<OfficeBoard> {
    val data = combine(
        repository.observePatterns(),
        repository.observeExceptions(),
        repository.observeHolidays(),
        repository.observeLeaves(),
        repository.observeAllowances(),
    ) { patterns, exceptions, holidays, leaves, allowances -> OfficeData(patterns, exceptions, holidays, leaves, allowances) }
    return combine(data, repository.observeSchedules(), directory.names, holder.space) { d, periods, names, space ->
        val me = space?.uid
        val partner = names.keys.firstOrNull { it != me }
        OfficeBoard(
            meUid = me,
            partnerUid = partner,
            meName = me?.let { names[it] },
            partnerName = partner?.let { names[it] },
            patterns = d.patterns,
            exceptions = d.exceptions,
            holidays = d.holidays,
            leaves = d.leaves,
            allowances = d.allowances,
            periods = periods,
        )
    }
}
