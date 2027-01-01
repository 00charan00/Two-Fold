package com.twofold.app.core.firestore

import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FirebaseFirestore

/**
 * The single place that knows Firestore collection names and paths.
 * Keep in sync with `firestore.rules` and FIRESTORE_SCHEMA.md.
 */
class FirestorePaths(private val db: FirebaseFirestore) {
    fun users(): CollectionReference = db.collection(USERS)
    fun user(uid: String): DocumentReference = users().document(uid)

    fun couples(): CollectionReference = db.collection(COUPLES)
    fun couple(coupleId: String): DocumentReference = couples().document(coupleId)
    fun members(coupleId: String): CollectionReference = couple(coupleId).collection(MEMBERS)
    fun member(coupleId: String, uid: String): DocumentReference = members(coupleId).document(uid)

    fun reminders(coupleId: String): CollectionReference = couple(coupleId).collection(REMINDERS)
    fun reminder(coupleId: String, id: String): DocumentReference = reminders(coupleId).document(id)

    fun bucketItems(coupleId: String): CollectionReference = couple(coupleId).collection(BUCKET_ITEMS)
    fun bucketItem(coupleId: String, id: String): DocumentReference = bucketItems(coupleId).document(id)

    fun trips(coupleId: String): CollectionReference = couple(coupleId).collection(TRIPS)
    fun trip(coupleId: String, id: String): DocumentReference = trips(coupleId).document(id)

    fun itineraryItems(coupleId: String): CollectionReference = couple(coupleId).collection(ITINERARY_ITEMS)
    fun itineraryItem(coupleId: String, id: String): DocumentReference = itineraryItems(coupleId).document(id)

    fun packingItems(coupleId: String): CollectionReference = couple(coupleId).collection(PACKING_ITEMS)
    fun packingItem(coupleId: String, id: String): DocumentReference = packingItems(coupleId).document(id)

    fun packingTemplates(coupleId: String): CollectionReference = couple(coupleId).collection(PACKING_TEMPLATES)
    fun packingTemplate(coupleId: String, id: String): DocumentReference = packingTemplates(coupleId).document(id)

    fun expenses(coupleId: String): CollectionReference = couple(coupleId).collection(EXPENSES)
    fun expense(coupleId: String, id: String): DocumentReference = expenses(coupleId).document(id)

    fun tripBudgets(coupleId: String): CollectionReference = couple(coupleId).collection(TRIP_BUDGETS)

    /** A trip's budget document has the same id as the trip. */
    fun tripBudget(coupleId: String, tripId: String): DocumentReference = tripBudgets(coupleId).document(tripId)

    fun officePatterns(coupleId: String): CollectionReference = couple(coupleId).collection(OFFICE_PATTERNS)

    /** A pattern's document id is its owner's uid. */
    fun officePattern(coupleId: String, uid: String): DocumentReference = officePatterns(coupleId).document(uid)

    /** A quarter schedule (a usual week that starts on a date); the document id is `<uid>_<startDate>`. */
    fun officeSchedules(coupleId: String): CollectionReference = couple(coupleId).collection(OFFICE_SCHEDULES)
    fun officeSchedule(coupleId: String, id: String): DocumentReference = officeSchedules(coupleId).document(id)

    fun officeExceptions(coupleId: String): CollectionReference = couple(coupleId).collection(OFFICE_EXCEPTIONS)

    /** An exception's document id is `<uid>_<date>`. */
    fun officeException(coupleId: String, id: String): DocumentReference = officeExceptions(coupleId).document(id)

    fun holidays(coupleId: String): CollectionReference = couple(coupleId).collection(HOLIDAYS)
    fun holiday(coupleId: String, id: String): DocumentReference = holidays(coupleId).document(id)

    fun leaves(coupleId: String): CollectionReference = couple(coupleId).collection(LEAVES)
    fun leave(coupleId: String, id: String): DocumentReference = leaves(coupleId).document(id)

    /** A person's leave allowance for a year; the document id is `<uid>_<year>`. */
    fun leaveAllowances(coupleId: String): CollectionReference = couple(coupleId).collection(LEAVE_ALLOWANCES)
    fun leaveAllowance(coupleId: String, id: String): DocumentReference = leaveAllowances(coupleId).document(id)

    fun places(coupleId: String): CollectionReference = couple(coupleId).collection(PLACES)
    fun place(coupleId: String, id: String): DocumentReference = places(coupleId).document(id)

    fun watchItems(coupleId: String): CollectionReference = couple(coupleId).collection(WATCH_ITEMS)
    fun watchItem(coupleId: String, id: String): DocumentReference = watchItems(coupleId).document(id)

    fun subscriptions(coupleId: String): CollectionReference = couple(coupleId).collection(SUBSCRIPTIONS)
    fun subscription(coupleId: String, id: String): DocumentReference = subscriptions(coupleId).document(id)

    fun importantDates(coupleId: String): CollectionReference = couple(coupleId).collection(IMPORTANT_DATES)
    fun importantDate(coupleId: String, id: String): DocumentReference = importantDates(coupleId).document(id)

    fun loveNotes(coupleId: String): CollectionReference = couple(coupleId).collection(LOVE_NOTES)

    /** A love note's document id is its writer's uid. */
    fun loveNote(coupleId: String, authorUid: String): DocumentReference = loveNotes(coupleId).document(authorUid)

    // Periods and health records (Floralis integration). Every document carries its owner's uid.
    fun periods(coupleId: String): CollectionReference = couple(coupleId).collection(PERIODS)

    /** A settings document's id is its owner's uid. */
    fun cycleSettings(coupleId: String): CollectionReference = couple(coupleId).collection(CYCLE_SETTINGS)
    fun weights(coupleId: String): CollectionReference = couple(coupleId).collection(WEIGHTS)
    fun heights(coupleId: String): CollectionReference = couple(coupleId).collection(HEIGHTS)
    fun medications(coupleId: String): CollectionReference = couple(coupleId).collection(MEDICATIONS)

    /** A log entry's document id is `<medicationId>_<date>`. */
    fun medicationLogs(coupleId: String): CollectionReference = couple(coupleId).collection(MEDICATION_LOGS)

    // The password vault. Every entry is encrypted on the phone; the meta document holds the locked vault key.
    fun vaultEntries(coupleId: String): CollectionReference = couple(coupleId).collection(VAULT_ENTRIES)
    fun vaultMeta(coupleId: String): CollectionReference = couple(coupleId).collection(VAULT_META)

    // Each time someone opens the app (shown to both partners; never edited, only deleted once expired).
    fun appVisits(coupleId: String): CollectionReference = couple(coupleId).collection(APP_VISITS)
    fun appVisit(coupleId: String, id: String): DocumentReference = appVisits(coupleId).document(id)

    fun deleteRequests(coupleId: String): CollectionReference = couple(coupleId).collection(DELETE_REQUESTS)

    /** A request's document id is `<collection>_<itemId>`. */
    fun deleteRequest(coupleId: String, id: String): DocumentReference = deleteRequests(coupleId).document(id)

    fun invites(): CollectionReference = db.collection(INVITES)
    fun invite(code: String): DocumentReference = invites().document(code)

    companion object {
        const val USERS = "users"
        const val COUPLES = "couples"
        const val MEMBERS = "members"
        const val REMINDERS = "reminders"
        const val BUCKET_ITEMS = "bucketItems"
        const val TRIPS = "trips"
        const val ITINERARY_ITEMS = "itineraryItems"
        const val PACKING_ITEMS = "packingItems"
        const val PACKING_TEMPLATES = "packingTemplates"
        const val EXPENSES = "expenses"
        const val TRIP_BUDGETS = "tripBudgets"
        const val OFFICE_PATTERNS = "officePatterns"
        const val OFFICE_EXCEPTIONS = "officeExceptions"
        const val OFFICE_SCHEDULES = "officeSchedules"
        const val HOLIDAYS = "holidays"
        const val LEAVES = "leaves"
        const val LEAVE_ALLOWANCES = "leaveAllowances"
        const val PLACES = "places"
        const val WATCH_ITEMS = "watchItems"
        const val SUBSCRIPTIONS = "subscriptions"
        const val IMPORTANT_DATES = "importantDates"
        const val LOVE_NOTES = "loveNotes"
        const val DELETE_REQUESTS = "deleteRequests"
        const val PERIODS = "periods"
        const val CYCLE_SETTINGS = "cycleSettings"
        const val WEIGHTS = "weights"
        const val HEIGHTS = "heights"
        const val MEDICATIONS = "medications"
        const val MEDICATION_LOGS = "medicationLogs"
        const val VAULT_ENTRIES = "vaultEntries"
        const val VAULT_META = "vaultMeta"
        const val VAULT_META_ID = "main"
        const val APP_VISITS = "appVisits"
        const val INVITES = "invites"
    }
}
