package com.twofold.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.twofold.app.R

/**
 * For a "just me" item: both partners can see it, but only its owner can change it. Returns the sentence that says so when
 * the item belongs to the OTHER partner (the row should then be read-only), or null when the person can change it.
 */
@Composable
fun partnerOnlyNote(isPersonal: Boolean, ownerUid: String, myUid: String?, names: Map<String, String>): String? =
    if (isPersonal && ownerUid != myUid) {
        stringResource(R.string.just_me_partner_note, names[ownerUid] ?: stringResource(R.string.budget_partner_fallback))
    } else {
        null
    }
