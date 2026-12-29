package com.twofold.app.feature.bucket

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.twofold.app.R
import com.twofold.app.domain.model.BucketCategory
import com.twofold.app.domain.model.BucketKind
import com.twofold.app.domain.model.BucketPriority
import com.twofold.app.domain.model.BuiltInCategory
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private val dateFormatter: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

/** Date-only values are formatted without any time zone, so they can never display as the wrong day. */
internal fun LocalDate.formatTarget(): String = dateFormatter.format(this)

@Composable
internal fun categoryLabel(category: BucketCategory): String = when (category) {
    is BucketCategory.Custom -> category.name
    is BucketCategory.BuiltIn -> stringResource(
        when (category.type) {
            BuiltInCategory.EXPERIENCES -> R.string.cat_experiences
            BuiltInCategory.TRAVEL -> R.string.cat_travel
            BuiltInCategory.FOOD -> R.string.cat_food
            BuiltInCategory.ACTIVITIES -> R.string.cat_activities
            BuiltInCategory.PURCHASES -> R.string.cat_purchases
            BuiltInCategory.PERSONAL_GOALS -> R.string.cat_personal_goals
            BuiltInCategory.RELATIONSHIP_MILESTONES -> R.string.cat_relationship_milestones
        },
    )
}

@Composable
internal fun priorityLabel(priority: BucketPriority): String = stringResource(
    when (priority) {
        BucketPriority.LOW -> R.string.priority_low
        BucketPriority.MEDIUM -> R.string.priority_medium
        BucketPriority.HIGH -> R.string.priority_high
    },
)

@Composable
internal fun kindLabel(kind: BucketKind): String = stringResource(
    when (kind) {
        BucketKind.BUCKET -> R.string.kind_bucket
        BucketKind.WISH -> R.string.kind_wish
    },
)
