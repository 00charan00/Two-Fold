package com.twofold.app.feature.watch

import androidx.annotation.StringRes
import com.twofold.app.R
import com.twofold.app.domain.model.WatchAddedBy
import com.twofold.app.domain.model.WatchException
import com.twofold.app.domain.model.WatchSort
import com.twofold.app.domain.model.WatchStatus
import com.twofold.app.domain.model.WatchType
import com.twofold.app.domain.model.WatchValidationError

@StringRes
internal fun WatchType.labelRes(): Int = when (this) {
    WatchType.MOVIE -> R.string.watch_type_movie
    WatchType.SERIES -> R.string.watch_type_series
    WatchType.WEB_SERIES -> R.string.watch_type_web_series
    WatchType.DOCUMENTARY -> R.string.watch_type_documentary
    WatchType.OTHER -> R.string.watch_type_other
}

@StringRes
internal fun WatchStatus.labelRes(): Int = when (this) {
    WatchStatus.WANT -> R.string.watch_status_want
    WatchStatus.WATCHING -> R.string.watch_status_watching
    WatchStatus.WATCHED -> R.string.watch_status_watched
    WatchStatus.ON_HOLD -> R.string.watch_status_on_hold
    WatchStatus.DROPPED -> R.string.watch_status_dropped
}

@StringRes
internal fun WatchSort.labelRes(): Int = when (this) {
    WatchSort.RECENT -> R.string.watch_sort_recent
    WatchSort.ALPHABETICAL -> R.string.watch_sort_alphabetical
    WatchSort.WATCHED -> R.string.watch_sort_watched
}

@StringRes
internal fun WatchAddedBy.labelRes(): Int = when (this) {
    WatchAddedBy.ANYONE -> R.string.places_added_by_anyone
    WatchAddedBy.ME -> R.string.places_added_by_me
    WatchAddedBy.PARTNER -> R.string.places_added_by_partner
}

@StringRes
internal fun WatchValidationError.messageRes(): Int = when (this) {
    WatchValidationError.TitleEmpty -> R.string.watch_err_title_empty
    WatchValidationError.TitleTooLong -> R.string.watch_err_title_long
    WatchValidationError.GenreTooLong -> R.string.watch_err_genre_long
    WatchValidationError.LanguageTooLong -> R.string.watch_err_language_long
    WatchValidationError.PlatformTooLong -> R.string.watch_err_platform_long
    WatchValidationError.YearOutOfRange -> R.string.watch_err_year
    WatchValidationError.DescriptionTooLong -> R.string.watch_err_description_long
    WatchValidationError.NotesTooLong -> R.string.watch_err_notes_long
    WatchValidationError.RatingOutOfRange -> R.string.watch_err_rating
}

@StringRes
internal fun Throwable?.watchErrorRes(): Int = when (this) {
    is WatchException.Invalid -> error.messageRes()
    is WatchException.NotFound -> R.string.watch_err_not_found
    is WatchException.NotYours -> R.string.err_not_yours
    is WatchException.NoActiveSpace -> R.string.reminder_err_no_space
    else -> R.string.err_unknown
}
