package com.twofold.app.data.backup

/** Why a record of a backup is not restored. Nothing is ever overwritten, so an existing record is "already here", not skipped. */
enum class SkipReason {
    /** A private ("just me") record that belongs to the other partner: they restore their own. */
    OTHER_PARTNERS_PRIVATE,

    /** The other partner's work schedule or leave: it can only be restored by that person. */
    OTHER_PARTNERS_SCHEDULE,

    /** A record whose trip is neither in the app nor in the backup. */
    MISSING_PARENT,

    /** A record that names a person who is not one of the two partners. */
    UNKNOWN_PERSON,

    /** A damaged record: a field is missing or has the wrong kind of value. */
    UNREADABLE,

    /** The same id appears twice in the backup; only the first is used. */
    DUPLICATE_IN_FILE,
}

/** What restoring one table of the backup would do. */
data class TablePlan(
    val table: BackupTable,
    /** Records to add, as ready-made entities (already assigned to the person restoring). */
    val toAdd: List<Any>,
    /** Records whose id already exists on this phone. They are kept exactly as they are. */
    val alreadyHere: Int,
    val skipped: Map<SkipReason, Int>,
    /** Up to a few messages about damaged records, so a person can see what was wrong. */
    val problems: List<String>,
) {
    val skippedTotal: Int get() = skipped.values.sum()
    val recordsInFile: Int get() = toAdd.size + alreadyHere + skippedTotal
}

data class RestorePlan(val file: BackupFile, val tables: List<TablePlan>) {
    val toAddTotal: Int get() = tables.sumOf { it.toAdd.size }
    val alreadyHereTotal: Int get() = tables.sumOf { it.alreadyHere }
    val skippedTotal: Int get() = tables.sumOf { it.skippedTotal }
    val isEmpty: Boolean get() = tables.all { it.recordsInFile == 0 }
}

/**
 * Decides, record by record, what a restore would do. It only adds: a record whose id is already on the phone is kept as
 * it is (the restore never overwrites and never deletes), so restoring the same file twice changes nothing the second time.
 * Pure logic with no Android or Firebase, so it is unit tested.
 */
object RestorePlanner {

    /**
     * @param existingIds the ids already on this phone, per table name
     * @param me the person restoring; every restored record is created as theirs because the server only accepts that
     * @param members the uids of the two partners
     */
    fun plan(
        file: BackupFile,
        coupleId: String,
        me: String,
        members: Set<String>,
        existingIds: Map<String, Set<String>>,
    ): RestorePlan {
        // Ids of records that will exist after the restore, per table, so children can find their trip.
        val knownIds = HashMap<String, MutableSet<String>>()
        val plans = ArrayList<TablePlan>()
        for (table in BackupTables.all) {
            val rows = file.tables[table.name].orEmpty()
            val have = existingIds[table.name].orEmpty()
            val seen = HashSet<String>()
            val toAdd = ArrayList<Any>()
            val skipped = LinkedHashMap<SkipReason, Int>()
            val problems = ArrayList<String>()
            var alreadyHere = 0
            val known = knownIds.getOrPut(table.name) { HashSet(have) }

            fun skip(reason: SkipReason) {
                skipped[reason] = (skipped[reason] ?: 0) + 1
            }

            rows.forEachIndexed { index, row ->
                val id = row[table.idColumn] as? String
                if (id.isNullOrBlank()) {
                    skip(SkipReason.UNREADABLE)
                    if (problems.size < MAX_PROBLEMS) problems += "${table.name} record ${index + 1}: no id"
                    return@forEachIndexed
                }
                if (!seen.add(id)) {
                    skip(SkipReason.DUPLICATE_IN_FILE)
                    return@forEachIndexed
                }
                if (id in have) {
                    alreadyHere++
                    return@forEachIndexed
                }
                val ownerColumn = table.ownerColumn
                if (ownerColumn != null && row[ownerColumn] != me) {
                    skip(SkipReason.OTHER_PARTNERS_SCHEDULE)
                    return@forEachIndexed
                }
                if (table.hasScope && row["scope"] == "personal" && row["ownerUid"] != me) {
                    skip(SkipReason.OTHER_PARTNERS_PRIVATE)
                    return@forEachIndexed
                }
                val parent = table.parent
                if (parent != null && (row[parent.second] as? String) !in knownIds[parent.first].orEmpty()) {
                    skip(SkipReason.MISSING_PARENT)
                    return@forEachIndexed
                }
                if (table.memberColumns.any { row[it] !in members }) {
                    skip(SkipReason.UNKNOWN_PERSON)
                    return@forEachIndexed
                }
                val assigned = LinkedHashMap(row)
                assigned["coupleId"] = coupleId
                table.reassign.forEach { assigned[it] = me }
                try {
                    toAdd += table.build(RowReader(table.name, assigned))
                    known += id
                } catch (e: BackupException.Malformed) {
                    skip(SkipReason.UNREADABLE)
                    if (problems.size < MAX_PROBLEMS) problems += "${table.name} record ${index + 1}: ${e.detail}"
                }
            }
            plans += TablePlan(table, toAdd, alreadyHere, skipped, problems)
        }
        return RestorePlan(file, plans)
    }

    private const val MAX_PROBLEMS = 5
}
