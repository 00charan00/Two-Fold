package com.twofold.app.feature.couple

import androidx.annotation.StringRes
import com.twofold.app.R
import com.twofold.app.domain.model.CoupleException

@StringRes
fun CoupleException.coupleErrorRes(): Int = when (this) {
    is CoupleException.InvalidCode -> R.string.err_invalid_code
    is CoupleException.CodeExpired -> R.string.err_code_expired
    is CoupleException.CodeAlreadyUsed -> R.string.err_code_used
    is CoupleException.OwnInvite -> R.string.err_own_invite
    is CoupleException.AlreadyInCouple -> R.string.err_already_in_couple
    is CoupleException.SpaceFull -> R.string.err_space_full
    is CoupleException.Offline -> R.string.err_offline_pairing
    is CoupleException.Rejected -> R.string.err_join_rejected
    is CoupleException.Unknown -> R.string.err_unknown
}

@StringRes
fun Throwable.coupleErrorRes(): Int = (this as? CoupleException ?: CoupleException.Unknown(this)).coupleErrorRes()
