package com.twofold.app.core.sync

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** The couple space and user that data operations currently apply to. Null unless fully paired. */
data class ActiveSpace(val coupleId: String, val uid: String)

/** Written by [SyncCoordinator]; read by repositories so they never guess which space they work on. */
@Singleton
class ActiveSpaceHolder @Inject constructor() {
    private val _space = MutableStateFlow<ActiveSpace?>(null)
    val space: StateFlow<ActiveSpace?> = _space.asStateFlow()

    fun set(space: ActiveSpace?) {
        _space.value = space
    }
}
