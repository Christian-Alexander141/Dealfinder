package com.dealfinder.ui.screens.booking

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dealfinder.R
import com.dealfinder.data.models.BookingType
import com.dealfinder.ui.theme.DealfinderTheme
import com.dealfinder.viewmodel.BookingError
import com.dealfinder.viewmodel.BookingEvent
import com.dealfinder.viewmodel.BookingUiState
import com.dealfinder.viewmodel.BookingViewModel
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Schritt 4 des Buchungsflusses: Zusammenfassung und Demo-Buchung.
 *
 * Der Screen befüllt seine eigene [BookingViewModel]-Instanz aus den Nav-Args
 * und zeigt nach dem Speichern eine große Bestätigungsansicht. Die Buchung ist
 * ausschließlich eine lokale Demo-Buchung. Erfolg und Fehler kommen als
 * One-Shot-Events aus dem ViewModel.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookingConfirmationScreen(
    providerId: Long,
    serviceId: Long,
    date: String,
    timeSlot: String,
    onBookingConfirmed: (Long) -> Unit,
    onBack: () -> Unit
) {
    val viewModel: BookingViewModel = viewModel()

    val providerNameState by viewModel.providerName.collectAsState()
    val service by viewModel.service.collectAsState()
    val serviceMissing by viewModel.serviceMissing.collectAsState()
    val numberOfPeople by viewModel.numberOfPeople.collectAsState()
    val notes by viewModel.notes.collectAsState()
    val uiState by viewModel.uiState.collectAsState()

    var bookingCreatedId by rememberSaveable { mutableStateOf<Long?>(null) }
    var demoHintChecked by rememberSaveable { mutableStateOf(false) }
    var errorState by rememberSaveable { mutableStateOf<BookingError?>(null) }

    val bookingDate = remember(date) {
        runCatching { LocalDate.parse(date) }.getOrNull()
    }
    val serviceLoadFailed = serviceMissing && service == null

    LaunchedEffect(providerId, serviceId, date, timeSlot) {
        viewModel.selectProvider(providerId)
        viewModel.selectService(serviceId)
        bookingDate?.let { viewModel.selectDate(it) }
        viewModel.selectTimeSlot(timeSlot)
    }

    // One-Shot-Events aus dem ViewModel
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is BookingEvent.BookingCreated -> {
                    errorState = null
                    bookingCreatedId = event.bookingId
                }

                is BookingEvent.BookingCancelled -> Unit

                is BookingEvent.ShowError -> errorState = event.error
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.booking_confirm_title)) },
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
        val createdId = bookingCreatedId
        if (createdId != null) {
            // --- Bestätigungsansicht ---
            SuccessView(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                bookingId = createdId,
                onOpenBookings = { onBookingConfirmed(createdId) },
                onBack = onBack
            )
            return@Scaffold
        }

        when {
            service == null && !serviceLoadFailed -> {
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
                        text = stringResource(R.string.booking_confirm_loading),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            serviceLoadFailed || bookingDate == null -> {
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
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = stringResource(
                            if (serviceLoadFailed) {
                                R.string.booking_error_service_load
                            } else {
                                R.string.booking_error_date_invalid
                            }
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.error
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    TextButton(onClick = onBack) {
                        Text(text = stringResource(R.string.booking_action_back))
                    }
                }
            }

            else -> {
                val currentService = service!!
                val isSubmitting = uiState == BookingUiState.Loading
                val error = errorState
                val displayName = providerNameState
                    ?: stringResource(R.string.booking_provider_fallback)
                val fullFormatter = remember {
                    DateTimeFormatter.ofPattern("EEEE, dd. MMMM yyyy", Locale.GERMAN)
                }
                val focusManager = LocalFocusManager.current

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .imePadding()
                        .verticalScroll(rememberScrollState())
                ) {
                    // --- Kopf ---
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Text(
                            text = stringResource(R.string.booking_step_of, 4, 4),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.booking_confirm_summary),
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }

                    // --- Demo-Hinweis ---
                    DemoNoticeCard(
                        badgeText = stringResource(R.string.booking_demo_badge),
                        text = stringResource(R.string.booking_demo_notice_text),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // --- Zusammenfassung ---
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
                            SummaryRow(
                                icon = Icons.Default.Person,
                                label = stringResource(R.string.booking_summary_provider),
                                value = displayName
                            )
                            SummaryRow(
                                icon = bookingTypeIcon(currentService.bookingType),
                                label = stringResource(R.string.booking_summary_service),
                                value = currentService.name + " · " +
                                    stringResource(bookingTypeLabelRes(currentService.bookingType))
                            )
                            SummaryRow(
                                icon = Icons.Default.Event,
                                label = stringResource(R.string.booking_summary_date),
                                value = bookingDate!!.format(fullFormatter)
                            )
                            SummaryRow(
                                icon = Icons.Default.AccessTime,
                                label = stringResource(R.string.booking_summary_time),
                                value = stringResource(R.string.booking_time_slot_demo, timeSlot)
                            )
                            if (currentService.price != null) {
                                SummaryRow(
                                    icon = null,
                                    label = stringResource(R.string.booking_summary_price),
                                    value = formatEuro(currentService.price!!)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // --- Personenanzahl (je nach Buchungsart) ---
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = stringResource(
                                    when (currentService.bookingType) {
                                        BookingType.GROUP_BOOKING -> R.string.booking_people_title_group
                                        BookingType.SEAT_RESERVATION -> R.string.booking_people_title_seat
                                        BookingType.FIXED_DURATION -> R.string.booking_people_title_fixed
                                    }
                                ),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                            Spacer(modifier = Modifier.height(4.dp))

                            when (currentService.bookingType) {
                                BookingType.FIXED_DURATION -> {
                                    Text(
                                        text = pluralStringResource(
                                            R.plurals.booking_participants, 1, 1
                                        ),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = stringResource(R.string.booking_people_fixed_note),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                else -> {
                                    val maxPeople = currentService.maxParticipants ?: 10
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = {
                                                viewModel.updateNumberOfPeople(numberOfPeople - 1)
                                            },
                                            enabled = numberOfPeople > 1
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Remove,
                                                contentDescription = stringResource(
                                                    R.string.booking_cd_remove_person
                                                )
                                            )
                                        }
                                        Text(
                                            text = numberOfPeople.toString(),
                                            style = MaterialTheme.typography.titleLarge.copy(
                                                fontWeight = FontWeight.Bold
                                            ),
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.width(48.dp)
                                        )
                                        IconButton(
                                            onClick = {
                                                viewModel.updateNumberOfPeople(numberOfPeople + 1)
                                            },
                                            enabled = numberOfPeople < maxPeople
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Add,
                                                contentDescription = stringResource(
                                                    R.string.booking_cd_add_person
                                                )
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = pluralStringResource(
                                                R.plurals.booking_participants,
                                                numberOfPeople,
                                                numberOfPeople
                                            ),
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    }
                                    val maxNote = currentService.maxParticipants
                                        ?.let {
                                            pluralStringResource(
                                                R.plurals.booking_max_participants, it, it
                                            )
                                        }
                                        ?: stringResource(
                                            R.string.booking_people_max_plain, maxPeople
                                        )
                                    Text(
                                        text = "$maxNote " +
                                            stringResource(R.string.booking_people_demo_note),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // --- Notiz ---
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { viewModel.updateNotes(it) },
                        label = { Text(stringResource(R.string.booking_notes_label)) },
                        placeholder = { Text(stringResource(R.string.booking_notes_placeholder)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        maxLines = 4,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() })
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    // --- Demo-Bestätigung ---
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(
                                value = demoHintChecked,
                                role = Role.Checkbox,
                                onValueChange = { demoHintChecked = it }
                            )
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = demoHintChecked,
                            onCheckedChange = null
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.booking_confirm_checkbox),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (error != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(bookingErrorMessageRes(error)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Button(
                        onClick = {
                            val selectedDate = bookingDate ?: return@Button
                            errorState = null
                            viewModel.createBooking(
                                providerId,
                                serviceId,
                                selectedDate,
                                timeSlot
                            )
                        },
                        enabled = demoHintChecked && !isSubmitting,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .height(56.dp),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        if (isSubmitting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text(text = stringResource(R.string.booking_action_confirm))
                        }
                    }

                    Text(
                        text = stringResource(R.string.booking_confirm_footnote),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

/** Große Bestätigungsansicht nach dem Speichern der Demo-Buchung. */
@Composable
private fun SuccessView(
    modifier: Modifier = Modifier,
    bookingId: Long,
    onOpenBookings: () -> Unit,
    onBack: () -> Unit
) {
    Column(
        modifier = modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(96.dp)
                .background(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(56.dp)
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = stringResource(R.string.booking_success_title),
            style = MaterialTheme.typography.headlineSmall.copy(
                fontWeight = FontWeight.Bold
            ),
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = stringResource(R.string.booking_success_number, bookingId),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary
        )

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = stringResource(R.string.booking_success_text),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(32.dp))

        Button(
            onClick = onOpenBookings,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            shape = MaterialTheme.shapes.medium
        ) {
            Text(text = stringResource(R.string.booking_action_my_bookings))
        }

        Spacer(modifier = Modifier.height(8.dp))

        TextButton(onClick = onBack) {
            Text(text = stringResource(R.string.booking_action_back))
        }
    }
}

/** Einzelne Zeile der Zusammenfassung. */
@Composable
private fun SummaryRow(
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
            modifier = Modifier.width(120.dp)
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

@Preview(showBackground = true)
@Composable
private fun BookingConfirmationScreenPreview() {
    DealfinderTheme {
        BookingConfirmationScreen(
            providerId = 1,
            serviceId = 1,
            date = java.time.LocalDate.now().toString(),
            timeSlot = "09:00 - 10:00",
            onBookingConfirmed = {},
            onBack = {}
        )
    }
}
