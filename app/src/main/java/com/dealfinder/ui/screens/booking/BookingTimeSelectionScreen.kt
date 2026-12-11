package com.dealfinder.ui.screens.booking

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dealfinder.R
import com.dealfinder.ui.theme.DealfinderTheme
import com.dealfinder.viewmodel.BookingViewModel
import com.dealfinder.viewmodel.TimeSlotsUiState
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Schritt 3 des Buchungsflusses: Auswahl eines Zeitfensters.
 *
 * WICHTIG: Die Fenster sind lokale Demo-Daten – es gibt noch keinen
 * angebundenen Anbieter-Kalender. Der Screen kennzeichnet das oben
 * deutlich, damit nichts als reale Verfügbarkeit missverstanden wird.
 *
 * Die Slots werden reaktiv im ViewModel erzeugt (combine aus Dienstleistung
 * und Datum) – dieser Screen ruft nur die Selektoren auf.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookingTimeSelectionScreen(
    providerId: Long,
    serviceId: Long,
    date: String,
    onTimeSelected: (String) -> Unit,
    onBack: () -> Unit
) {
    val viewModel: BookingViewModel = viewModel()

    val timeSlotsState by viewModel.timeSlotsState.collectAsState()
    val service by viewModel.service.collectAsState()
    val serviceMissing by viewModel.serviceMissing.collectAsState()
    val providerName by viewModel.providerName.collectAsState()

    val bookingDate = remember(date) {
        runCatching { LocalDate.parse(date) }.getOrNull()
    }
    val invalidDate = bookingDate == null
    val serviceLoadFailed = serviceMissing && service == null

    LaunchedEffect(providerId, serviceId, date) {
        viewModel.selectProvider(providerId)
        viewModel.selectService(serviceId)
        bookingDate?.let { viewModel.selectDate(it) }
    }

    val fullFormatter = remember {
        DateTimeFormatter.ofPattern("EEEE, dd. MMMM yyyy", Locale.GERMAN)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.booking_time_title)) },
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // --- Kopfbereich ---
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(
                    text = stringResource(R.string.booking_step_of, 3, 4),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = bookingDate?.format(fullFormatter)
                        ?: stringResource(R.string.booking_invalid_date_title),
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.Bold
                    )
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = listOfNotNull(providerName, service?.name).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // --- DEUTLICHER DEMO-HINWEIS (oben) ---
            DemoNoticeCard(
                badgeText = stringResource(R.string.booking_demo_slot_badge),
                text = stringResource(R.string.booking_demo_slot_notice),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            )

            Spacer(modifier = Modifier.height(12.dp))

            when {
                invalidDate -> {
                    MessageState(
                        icon = Icons.Default.Info,
                        title = stringResource(R.string.booking_invalid_date_title),
                        text = stringResource(R.string.booking_invalid_date_message),
                        onAction = onBack
                    )
                }

                serviceLoadFailed -> {
                    MessageState(
                        icon = Icons.Default.Info,
                        title = stringResource(R.string.booking_error_service_load),
                        text = stringResource(R.string.booking_error_generic),
                        onAction = onBack
                    )
                }

                else -> when (val state = timeSlotsState) {
                    is TimeSlotsUiState.Loading -> {
                        MessageState(
                            icon = null,
                            title = stringResource(R.string.booking_slots_loading_title),
                            text = stringResource(R.string.booking_slots_loading_text)
                        )
                    }

                    is TimeSlotsUiState.Content ->
                        if (state.timeSlots.isEmpty()) {
                            MessageState(
                                icon = Icons.Default.Event,
                                title = stringResource(R.string.booking_slots_empty_title),
                                text = stringResource(R.string.booking_slots_empty_text)
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.booking_slots_available),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.SemiBold
                                ),
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))

                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(minSize = 104.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(state.timeSlots, key = { it }) { slot ->
                                    FilterChip(
                                        selected = false,
                                        onClick = {
                                            viewModel.selectTimeSlot(slot)
                                            onTimeSelected(slot)
                                        },
                                        label = {
                                            Text(
                                                text = slot,
                                                style = MaterialTheme.typography.labelMedium,
                                                maxLines = 1
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    )
                                }
                                item {
                                    Text(
                                        text = stringResource(R.string.booking_demo_slot_footnote),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 8.dp),
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                }
            }
        }
    }
}

/** Zentrierter Lade-/Leer-/Hinweiszustand mit optionaler Aktion. */
@Composable
private fun MessageState(
    icon: ImageVector?,
    title: String,
    text: String,
    onAction: (() -> Unit)? = null
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(48.dp)
            )
            Spacer(modifier = Modifier.height(16.dp))
        } else {
            CircularProgressIndicator()
            Spacer(modifier = Modifier.height(16.dp))
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (onAction != null) {
            Spacer(modifier = Modifier.height(16.dp))
            TextButton(onClick = onAction) {
                Text(text = stringResource(R.string.booking_action_back))
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun BookingTimeSelectionScreenPreview() {
    DealfinderTheme {
        BookingTimeSelectionScreen(
            providerId = 1,
            serviceId = 1,
            date = java.time.LocalDate.now().toString(),
            onTimeSelected = {},
            onBack = {}
        )
    }
}
