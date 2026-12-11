package com.dealfinder.ui.screens.booking

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.EventSeat
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.dealfinder.R
import com.dealfinder.data.models.BookingStatus
import com.dealfinder.data.models.BookingType
import com.dealfinder.viewmodel.BookingError
import java.text.NumberFormat
import java.time.LocalDate
import java.util.Locale

/** Icon je Buchungsart. */
fun bookingTypeIcon(type: BookingType): ImageVector = when (type) {
    BookingType.FIXED_DURATION -> Icons.Default.AccessTime
    BookingType.SEAT_RESERVATION -> Icons.Default.EventSeat
    BookingType.GROUP_BOOKING -> Icons.Default.Group
}

/** Ressource der deutschen Beschriftung der Buchungsart. */
@StringRes
fun bookingTypeLabelRes(type: BookingType): Int = when (type) {
    BookingType.FIXED_DURATION -> R.string.booking_type_fixed_duration
    BookingType.SEAT_RESERVATION -> R.string.booking_type_seat_reservation
    BookingType.GROUP_BOOKING -> R.string.booking_type_group_booking
}

/** Ressource des kurzen Erklärtexts zur Buchungsart. */
@StringRes
fun bookingTypeHintRes(type: BookingType): Int = when (type) {
    BookingType.FIXED_DURATION -> R.string.booking_type_hint_fixed_duration
    BookingType.SEAT_RESERVATION -> R.string.booking_type_hint_seat_reservation
    BookingType.GROUP_BOOKING -> R.string.booking_type_hint_group_booking
}

/** Ressource der Fehlermeldung zu einem [BookingError]. */
@StringRes
fun bookingErrorMessageRes(error: BookingError): Int = when (error) {
    BookingError.NOT_LOGGED_IN -> R.string.booking_error_not_logged_in
    BookingError.PAST_DATE -> R.string.booking_error_past_date
    BookingError.INVALID_TIME_SLOT -> R.string.booking_error_invalid_time_slot
    BookingError.DUPLICATE_BOOKING -> R.string.booking_error_duplicate
    BookingError.CREATE_FAILED -> R.string.booking_error_create_failed
    BookingError.CANCEL_NOT_ALLOWED -> R.string.booking_error_cancel_not_allowed
    BookingError.CANCEL_FAILED -> R.string.booking_error_cancel_failed
}

/** Deutsche Preisformatierung: 12.5 -> "12,50 €" */
fun formatEuro(value: Double): String =
    NumberFormat.getCurrencyInstance(Locale.GERMANY).format(value)

/** Saver für ein optionales [LocalDate] (überlebt Rotation). */
val LocalDateSaver: Saver<LocalDate?, String> = Saver(
    save = { it?.toString() },
    restore = { it?.let { parsed -> LocalDate.parse(parsed) } }
)

/** Dekorativer Status-Badge (Surface + Text, nicht klickbar). */
@Composable
fun BookingStatusChip(status: BookingStatus, modifier: Modifier = Modifier) {
    val labelRes = when (status) {
        BookingStatus.CONFIRMED -> R.string.booking_status_confirmed
        BookingStatus.PENDING -> R.string.booking_status_pending
        BookingStatus.CANCELLED -> R.string.booking_status_cancelled
        BookingStatus.COMPLETED -> R.string.booking_status_completed
    }
    val container = when (status) {
        BookingStatus.CONFIRMED -> MaterialTheme.colorScheme.primaryContainer
        BookingStatus.PENDING -> MaterialTheme.colorScheme.surfaceVariant
        BookingStatus.CANCELLED -> MaterialTheme.colorScheme.errorContainer
        BookingStatus.COMPLETED -> MaterialTheme.colorScheme.tertiaryContainer
    }
    val onContainer = when (status) {
        BookingStatus.CONFIRMED -> MaterialTheme.colorScheme.onPrimaryContainer
        BookingStatus.PENDING -> MaterialTheme.colorScheme.onSurfaceVariant
        BookingStatus.CANCELLED -> MaterialTheme.colorScheme.onErrorContainer
        BookingStatus.COMPLETED -> MaterialTheme.colorScheme.onTertiaryContainer
    }

    Surface(modifier = modifier, shape = RoundedCornerShape(8.dp), color = container) {
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.labelLarge,
            color = onContainer,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

/** Dekorativer „Demo-Buchung“-Badge (Surface + Text, nicht klickbar). */
@Composable
fun BookingDemoBadge(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer
    ) {
        Text(
            text = stringResource(R.string.booking_demo_badge),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onTertiaryContainer,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

/** Demo-Hinweiskarte mit Badge. */
@Composable
fun DemoNoticeCard(
    badgeText: String,
    text: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surface
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer
            )
        }
    }
}
