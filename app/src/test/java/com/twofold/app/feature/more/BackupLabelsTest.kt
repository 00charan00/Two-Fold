package com.twofold.app.feature.more

import com.twofold.app.R
import com.twofold.app.data.backup.BackupTables
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class BackupLabelsTest {
    @Test fun everyBackupTableHasItsOwnFriendlyLabel() {
        for (table in BackupTables.all) {
            assertNotEquals("${table.name} would be shown as \"Other records\"", R.string.backup_table_other, table.labelRes())
        }
        // and no two tables share a label
        val labels = BackupTables.all.map { it.labelRes() }
        assertEquals(labels.size, labels.toSet().size)
    }
}
