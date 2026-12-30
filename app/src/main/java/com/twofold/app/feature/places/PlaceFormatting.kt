package com.twofold.app.feature.places

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.StringRes
import com.twofold.app.R
import com.twofold.app.domain.model.AddedByFilter
import com.twofold.app.domain.model.Place
import com.twofold.app.domain.model.PlaceCategory
import com.twofold.app.domain.model.PlaceException
import com.twofold.app.domain.model.PlaceLogic
import com.twofold.app.domain.model.PlaceSort
import com.twofold.app.domain.model.PlaceStatus
import com.twofold.app.domain.model.PlaceValidationError

@StringRes
internal fun PlaceCategory.labelRes(): Int = when (this) {
    PlaceCategory.RESTAURANT -> R.string.place_cat_restaurant
    PlaceCategory.CAFE -> R.string.place_cat_cafe
    PlaceCategory.ATTRACTION -> R.string.place_cat_attraction
    PlaceCategory.PARK -> R.string.place_cat_park
    PlaceCategory.BEACH -> R.string.place_cat_beach
    PlaceCategory.SHOPPING -> R.string.place_cat_shopping
    PlaceCategory.ADVENTURE -> R.string.place_cat_adventure
    PlaceCategory.ENTERTAINMENT -> R.string.place_cat_entertainment
    PlaceCategory.OTHER -> R.string.place_cat_other
}

@StringRes
internal fun AddedByFilter.labelRes(): Int = when (this) {
    AddedByFilter.ANYONE -> R.string.places_added_by_anyone
    AddedByFilter.ME -> R.string.places_added_by_me
    AddedByFilter.PARTNER -> R.string.places_added_by_partner
}

@StringRes
internal fun PlaceSort.labelRes(): Int = when (this) {
    PlaceSort.DEFAULT -> R.string.places_sort_default
    PlaceSort.RECENT -> R.string.places_sort_recent
}

@StringRes
internal fun PlaceStatus.labelRes(): Int = when (this) {
    PlaceStatus.WANT -> R.string.places_status_want
    PlaceStatus.VISITED -> R.string.places_status_visited
}

internal fun PlaceValidationError.messageRes(): Int = when (this) {
    PlaceValidationError.NameEmpty -> R.string.place_err_name_empty
    PlaceValidationError.NameTooLong -> R.string.place_err_name_long
    PlaceValidationError.AreaTooLong -> R.string.place_err_area_long
    PlaceValidationError.AddressTooLong -> R.string.place_err_address_long
    PlaceValidationError.NotesTooLong -> R.string.place_err_notes_long
    PlaceValidationError.RatingOutOfRange -> R.string.place_err_rating
    PlaceValidationError.MapLinkInvalid -> R.string.place_err_map_link_invalid
    PlaceValidationError.MapLinkTooLong -> R.string.place_err_map_link_long
}

@StringRes
internal fun Throwable?.placeErrorRes(): Int = when (this) {
    is PlaceException.Invalid -> error.messageRes()
    is PlaceException.NotFound -> R.string.place_err_not_found
    is PlaceException.NotYours -> R.string.err_not_yours
    is PlaceException.NoActiveSpace -> R.string.reminder_err_no_space
    else -> R.string.err_unknown
}

/**
 * Opens the place on the phone. With a saved map link that opens the exact place (the Google Maps app if it is installed,
 * otherwise the browser). Without one, a `geo:` search for the name and address goes to the phone's maps app, then to a
 * browser. Nothing is sent until the user taps; the app itself talks to no maps service. Returns false when nothing on the
 * phone can open it.
 */
internal fun openInMaps(context: Context, place: Place): Boolean {
    val text = PlaceLogic.mapsSearchText(place)
    val encoded = Uri.encode(text)
    val attempts = buildList {
        // Only an https link is ever opened, whatever was stored.
        if (place.mapLink.startsWith("https://")) add(Intent(Intent.ACTION_VIEW, Uri.parse(place.mapLink)))
        add(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$encoded")))
        add(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/search/?api=1&query=$encoded")))
    }
    for (intent in attempts) {
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return true
        } catch (_: ActivityNotFoundException) {
            // try the next way
        }
    }
    return false
}
