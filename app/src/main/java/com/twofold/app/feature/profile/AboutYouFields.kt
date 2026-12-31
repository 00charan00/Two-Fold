package com.twofold.app.feature.profile

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.twofold.app.R
import com.twofold.app.domain.Dates
import com.twofold.app.domain.model.AboutYou
import com.twofold.app.domain.model.AboutYouError
import com.twofold.app.domain.model.Gender
import com.twofold.app.feature.trips.TripDatePickerDialog
import com.twofold.app.ui.components.ClickableField
import java.time.LocalDate

/** The plain-language message for each thing that can be wrong with the "About you" answers. */
@StringRes
fun AboutYouError.messageRes(): Int = when (this) {
    AboutYouError.GenderMissing -> R.string.err_about_gender_missing
    AboutYouError.BirthdayMissing -> R.string.err_about_birthday_missing
    AboutYouError.BirthdayInFuture -> R.string.err_about_birthday_future
    AboutYouError.BirthdayTooOld -> R.string.err_about_birthday_old
    AboutYouError.BirthdayTooYoung -> R.string.err_about_birthday_young
    AboutYouError.CommitmentInFuture -> R.string.err_about_commitment_future
    AboutYouError.CommitmentBeforeBirthday -> R.string.err_about_commitment_birthday
    AboutYouError.GenderLocked -> R.string.err_about_gender_locked
}

/**
 * Gender (Girl or Boy, locked once saved), birthday and the day you got together. Used by sign-up and by
 * "Finish your profile". [lockedGender] is the saved gender, if any: it is shown but cannot be changed.
 * [existingTogether] is a "Together since" already on the couple's Home, shown so it is confirmed rather than guessed.
 */
@Composable
fun AboutYouFields(
    value: AboutYou,
    lockedGender: Gender?,
    existingTogether: LocalDate?,
    enabled: Boolean,
    onGender: (Gender) -> Unit,
    onBirthday: (LocalDate) -> Unit,
    onCommitment: (LocalDate?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val locale = LocalConfiguration.current.locales[0]
    val format = Dates.medium(locale)
    var picking by rememberSaveable { mutableStateOf<String?>(null) }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.about_section_title), style = MaterialTheme.typography.titleMedium)

        Text(stringResource(R.string.about_gender_label), style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val shown = lockedGender ?: value.gender
            for (gender in Gender.entries) {
                FilterChip(
                    selected = shown == gender,
                    onClick = { onGender(gender) },
                    enabled = enabled && lockedGender == null,
                    label = {
                        Text(
                            stringResource(if (gender == Gender.GIRL) R.string.about_gender_girl else R.string.about_gender_boy),
                        )
                    },
                )
            }
        }
        Text(
            stringResource(if (lockedGender == null) R.string.about_gender_warning else R.string.about_gender_locked),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        ClickableField(
            label = stringResource(R.string.about_birthday_label),
            value = value.birthday?.format(format) ?: stringResource(R.string.about_birthday_choose),
            onClick = { if (enabled) picking = PICK_BIRTHDAY },
        )

        ClickableField(
            label = stringResource(R.string.about_commitment_label),
            value = value.commitmentDate?.format(format) ?: stringResource(R.string.about_commitment_choose),
            onClick = { if (enabled) picking = PICK_COMMITMENT },
        )
        if (existingTogether != null) {
            Text(
                stringResource(R.string.about_commitment_existing, existingTogether.format(format)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Text(
                stringResource(R.string.about_commitment_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (value.commitmentDate != null && enabled) {
            TextButton(onClick = { onCommitment(null) }) { Text(stringResource(R.string.about_commitment_clear)) }
        }
    }

    when (picking) {
        PICK_BIRTHDAY -> TripDatePickerDialog(
            initial = value.birthday ?: LocalDate.now().minusYears(25),
            onPick = { onBirthday(it); picking = null },
            onDismiss = { picking = null },
        )
        PICK_COMMITMENT -> TripDatePickerDialog(
            initial = value.commitmentDate ?: existingTogether ?: LocalDate.now(),
            onPick = { onCommitment(it); picking = null },
            onDismiss = { picking = null },
        )
    }
}

private const val PICK_BIRTHDAY = "birthday"
private const val PICK_COMMITMENT = "commitment"
