package com.twofold.app.domain.model

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** One moment the app was opened (brought to the foreground) by [ownerUid]. Never edited, only created and later deleted. */
data class AppVisit(
    val id: String,
    val ownerUid: String,
    val visitedAt: Instant,
)

/**
 * When an app visit is no longer shown and may be deleted: it stays through the end of the calendar day *after* the
 * day it happened (so a Monday visit is still there on Tuesday night, then gone starting Wednesday), going by [zone].
 * This is shown to both partners; there is no setting to turn it off.
 */
object AppVisitLogic {
    fun isExpired(visit: AppVisit, today: LocalDate, zone: ZoneId): Boolean {
        val createdOn = visit.visitedAt.atZone(zone).toLocalDate()
        return createdOn.plusDays(1).isBefore(today)
    }

    /** [uid]'s visits that happened on [today] (by [zone]), earliest first. */
    fun onDay(visits: List<AppVisit>, uid: String, today: LocalDate, zone: ZoneId): List<AppVisit> =
        visits.filter { it.ownerUid == uid && it.visitedAt.atZone(zone).toLocalDate() == today }
            .sortedBy { it.visitedAt }
}
