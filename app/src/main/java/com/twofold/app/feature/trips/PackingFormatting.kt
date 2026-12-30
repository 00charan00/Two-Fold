package com.twofold.app.feature.trips

import androidx.annotation.StringRes
import com.twofold.app.R
import com.twofold.app.domain.model.PackingCategory

@StringRes
internal fun PackingCategory.labelRes(): Int = when (this) {
    PackingCategory.CLOTHING -> R.string.packing_cat_clothing
    PackingCategory.TOILETRIES -> R.string.packing_cat_toiletries
    PackingCategory.ELECTRONICS -> R.string.packing_cat_electronics
    PackingCategory.DOCUMENTS -> R.string.packing_cat_documents
    PackingCategory.MEDICINES -> R.string.packing_cat_medicines
    PackingCategory.ACCESSORIES -> R.string.packing_cat_accessories
    PackingCategory.OTHER -> R.string.packing_cat_other
}
