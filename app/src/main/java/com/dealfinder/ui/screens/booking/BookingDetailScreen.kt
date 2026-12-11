package com.dealfinder.ui.screens.booking

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Store
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dealfinder.R
import com.dealfinder.data.models.Booking
import com.dealfinder.data.models.BookingStatus
import com.dealfinder.ui.theme.DealfinderTheme
import com.dealfinder.viewmodel.BookingError
import com.dealfinder.viewmodel.BookingEvent
import com.dealfinder.viewmodel.BookingViewModel
import com.dealfinder.viewmodel.CancelState
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Detailansicht einer (Demo-)Buchung mit Stornierungs- und Wiederbuchungs-Aktion.
 *
 * Die Anzeige wird suspend aus der lokalen DB geladen (kein DB-Zugriff im
 * Composable selbst, sondern über die ViewModel-API). Die Stornierung läuft
 * über einen dedizierten Event-Kanal – Navigation erst nach bestätigtem Erfolg.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookingDetailScreen(
    bookingId: Long,
    onBack: () -> Unit,
    onCancelBooking: () -> Unit,
    onRebook: (Long) -> Unit
) {
    val viewModel: BookingViewModel = viewModel()

    var booking by remember { mutableStateOf<Booking?>(null) }
    var providerName by remember { mutableStateOf<String?>(null) }
    var serviceName by remember { mutableStateOf<String?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var notFound by remember { mutableStateOf(false) }
    var reloadKey by remember { mutableIntStateOf(0) }

    var showCancelDialog by rememberSaveable { mutableStateOf(false) }
    var cancelError by rememberSaveable { mutableStateOf<BookingError?>(null) }

    val cancelState by viewModel.cancelState.collectAsState()
    val isCancelling = cancelState == CancelState.Running

    LaunchedEffect(bookingId, reloadKey) {
        loaded = false
        val found = viewModel.getBookingById(bookingId)
        if (found == null) {
            notFound = true
        } else {
            booking = found
            providerName = viewModel.getProviderName(found.providerId)
            serviceName = viewModel.getServiceName(found.serviceId)
            notFound = false
        }
        loaded = true
    }

    // Stornierung beobachten: erst weiter navigieren, wenn sie gespeichert ist.
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is BookingEvent.BookingCancelled -> {
                    reloadKey++
                    onCancelBooking()
                }

                is BookingEvent.ShowError -> cancelError = event.error

                is BookingEvent.BookingCreated -> Unit
            }
        }
    }

    // Stornierungs-Dialog
    if (showCancelDialog) {
        AlertDialog(
            onDismissRequest = { showCancelDialog = false },
            title = { Text(text = stringResource(R.string.booking_cancel_dialog_title)) },
            text = {
                Text(text = stringResource(R.string.booking_cancel_dialog_text))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showCancelDialog = false
                        cancelError = null
                        viewModel.cancelBooking(bookingId)
                    }
                ) {
                    Text(
                        text = stringResource(R.string.booking_action_cancel),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showCancelDialog = false }) {
                    Text(text = stringResource(R.string.booking_action_dismiss))
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.booking_detail_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.booking_action_back)
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        when {
            !loaded -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator()
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = stringResource(R.string.booking_detail_loading),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            notFound || booking == null -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = stringResource(R.string.booking_detail_not_found),
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    TextButton(onClick = onBack) {
                        Text(text = stringResource(R.string.booking_action_back))
                    }
                }
            }

            else -> {
                val current = booking!!
                val isCancelled = current.status == BookingStatus.CANCELLED
                val isCompleted = current.status == BookingStatus.COMPLETED
                val isInFuture = current.bookingDate.isAfter(Instant.now())
                val canCancel = !isCancelled && !isCompleted && isInFuture
                val cancelErrorText = cancelError?.let { stringResource(bookingErrorMessageRes(it)) }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .verticalScroll(rememberScrollState())
                ) {
                    // --- Statuskopf ---
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            BookingStatusChip(
                                status = current.status,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            BookingDemoBadge()
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = serviceName
                                ?: stringResource(R.string.booking_service_fallback),
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.Bold
                            )
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = providerName
                                ?: stringResource(R.string.booking_unknown_provider),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // --- Termindaten ---
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        ),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            DetailRow(
                                icon = Icons.Default.CalendarMonth,
                                label = stringResource(R.string.booking_detail_label_date),
                                value = current.bookingDate.toGermanDate()
                            )
                            DetailRow(
                                icon = Icons.Default.AccessTime,
                                label = stringResource(R.string.booking_detail_label_time),
                                value = stringResource(
                                    R.string.booking_time_slot_demo, current.timeSlot
                                )
                            )
                            DetailRow(
                                icon = Icons.Default.Person,
                                label = stringResource(R.string.booking_detail_label_people),
                                value = pluralStringResource(
                                    R.plurals.booking_participants,
                                    current.numberOfPeople,
                                    current.numberOfPeople
                                )
                            )
                            DetailRow(
                                icon = Icons.Default.Store,
                                label = stringResource(R.string.booking_detail_label_provider),
                                value = providerName
                                    ?: stringResource(R.string.booking_unknown_provider)
                            )
                            DetailRow(
                                icon = null,
                                label = stringResource(R.string.booking_detail_label_service),
                                value = serviceName
                                    ?: stringResource(R.string.booking_detail_no_service)
                            )

                            if (!current.notes.isNullOrBlank()) {
                                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                                Text(
                                    text = stringResource(R.string.booking_detail_label_notes),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = current.notes,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }

                            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                            Text(
                                text = stringResource(
                                    R.string.booking_detail_created,
                                    current.createdAt.toGermanDateTime()
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = stringResource(R.string.booking_detail_demo_text),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        textAlign = TextAlign.Center
                    )

                    if (cancelErrorText != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = cancelErrorText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 16.dp),
                            textAlign = TextAlign.Center
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // --- Aktionen ---
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (canCancel) {
                            OutlinedButton(
                                onClick = { showCancelDialog = true },
                                modifier = Modifier.weight(1f),
                                enabled = !isCancelling
                            ) {
                                Text(
                                    text = stringResource(R.string.booking_action_cancel),
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }

                        Button(
                            onClick = { onRebook(current.providerId) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Replay,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = stringResource(R.string.booking_action_rebook))
                        }
                    }

                    if (!canCancel) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(
                                when {
                                    isCancelled -> R.string.booking_detail_cancelled_note
                                    isCompleted -> R.string.booking_detail_completed_note
                                    else -> R.string.booking_detail_past_note
                                }
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            textAlign = TextAlign.Center
                        )
                    }

                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }
    }
}

/** Zeile einer Detailtabelle. */
@Composable
private fun DetailRow(
    icon: ImageVector?,
    label: String,
    value: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(130.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = FontWeight.SemiBold
            ),
            modifier = Modifier.weight(1f)
        )
    }
}

/** Datum deutsch: „Mittwoch, 11. November 2026“ */
private fun Instant.toGermanDate(): String =
    atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("EEEE, dd. MMMM yyyy", Locale.GERMAN))

/** Erstellungsdatum deutsch: „11.11.2026, 14:30“ */
private fun Instant.toGermanDateTime(): String =
    atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("dd.MM.yyyy, HH:mm", Locale.GERMAN))

@Preview(showBackground = true)
@Composable
private fun BookingDetailScreenPreview() {
    DealfinderTheme {
        BookingDetailScreen(
            bookingId = 1,
            onBack = {},
            onCancelBooking = {},
            onRebook = {}
        )
    }
}
