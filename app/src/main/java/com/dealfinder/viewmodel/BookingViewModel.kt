package com.dealfinder.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dealfinder.data.dao.BookingWithNames
import com.dealfinder.data.models.Booking
import com.dealfinder.data.models.BookingStatus
import com.dealfinder.data.models.Service
import com.dealfinder.di.AppModule
import com.dealfinder.util.BookingTimeSlots
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicInteger

/**
 * Anzeige-Buchung inkl. aufgelöster Namen (für Listen und Details).
 */
data class BookingDisplayItem(
    val booking: Booking,
    val providerName: String?,
    val serviceName: String?
)

/**
 * Fehlerursachen fehlgeschlagener Aktionen.
 * Die UI mappt diese auf Textressourcen (strings_booking.xml).
 */
enum class BookingError {
    NOT_LOGGED_IN,
    PAST_DATE,
    INVALID_TIME_SLOT,
    DUPLICATE_BOOKING,
    CREATE_FAILED,
    CANCEL_NOT_ALLOWED,
    CANCEL_FAILED
}

/**
 * One-Shot-Events des ViewModels (Navigation, Fehleranzeige).
 */
sealed class BookingEvent {
    data class BookingCreated(val bookingId: Long) : BookingEvent()
    data class BookingCancelled(val bookingId: Long) : BookingEvent()
    data class ShowError(val error: BookingError) : BookingEvent()
}

/**
 * UI-Zustand einer laufenden Aktion (z. B. Buchung erstellen).
 */
sealed class BookingUiState {
    object Idle : BookingUiState()
    object Loading : BookingUiState()
}

/**
 * Zustand der Dienstleistungsliste (Empty erst nach erster Flow-Emission).
 */
sealed class ServicesUiState {
    object Loading : ServicesUiState()
    data class Content(val services: List<Service>) : ServicesUiState()
}

/**
 * Zustand der Zeitfenster-Generierung (Empty erst nach erster Emission).
 */
sealed class TimeSlotsUiState {
    object Loading : TimeSlotsUiState()
    data class Content(val timeSlots: List<String>) : TimeSlotsUiState()
}

/**
 * Zustand einer laufenden Stornierung.
 */
sealed class CancelState {
    object Idle : CancelState()
    object Running : CancelState()
}

/**
 * ViewModel for booking functionality
 */
class BookingViewModel : ViewModel() {

    private val bookingRepository = AppModule.provideBookingRepository()
    private val serviceRepository = AppModule.provideServiceRepository()
    private val providerRepository = AppModule.provideProviderRepository()
    private val appPreferences = AppModule.provideAppPreferences()

    // State
    private val _selectedProviderId = MutableStateFlow<Long?>(null)
    val selectedProviderId: StateFlow<Long?> = _selectedProviderId.asStateFlow()

    private val _selectedServiceId = MutableStateFlow<Long?>(null)
    val selectedServiceId: StateFlow<Long?> = _selectedServiceId.asStateFlow()

    private val _selectedDate = MutableStateFlow<LocalDate?>(null)
    val selectedDate: StateFlow<LocalDate?> = _selectedDate.asStateFlow()

    private val _selectedTimeSlot = MutableStateFlow<String?>(null)
    val selectedTimeSlot: StateFlow<String?> = _selectedTimeSlot.asStateFlow()

    private val _numberOfPeople = MutableStateFlow(1)
    val numberOfPeople: StateFlow<Int> = _numberOfPeople.asStateFlow()

    private val _notes = MutableStateFlow("")
    val notes: StateFlow<String> = _notes.asStateFlow()

    // Provider details
    private val _providerName = MutableStateFlow<String?>(null)
    val providerName: StateFlow<String?> = _providerName.asStateFlow()

    // Service details
    private val _service = MutableStateFlow<Service?>(null)
    val service: StateFlow<Service?> = _service.asStateFlow()

    /** true, sobald ein selectService-Aufruf die Dienstleistung nicht laden konnte. */
    private val _serviceMissing = MutableStateFlow(false)
    val serviceMissing: StateFlow<Boolean> = _serviceMissing.asStateFlow()

    // Available services for provider
    private val _servicesState = MutableStateFlow<ServicesUiState>(ServicesUiState.Loading)
    val servicesState: StateFlow<ServicesUiState> = _servicesState.asStateFlow()

    // Available time slots (reaktiv generiert)
    private val _timeSlotsState = MutableStateFlow<TimeSlotsUiState>(TimeSlotsUiState.Loading)
    val timeSlotsState: StateFlow<TimeSlotsUiState> = _timeSlotsState.asStateFlow()

    // My bookings (inkl. aufgelöster Namen via JOIN)
    private val _myBookings = MutableStateFlow<List<BookingDisplayItem>>(emptyList())
    val myBookings: StateFlow<List<BookingDisplayItem>> = _myBookings.asStateFlow()

    private val _upcomingBookings = MutableStateFlow<List<BookingDisplayItem>>(emptyList())
    val upcomingBookings: StateFlow<List<BookingDisplayItem>> = _upcomingBookings.asStateFlow()

    private val _pastBookings = MutableStateFlow<List<BookingDisplayItem>>(emptyList())
    val pastBookings: StateFlow<List<BookingDisplayItem>> = _pastBookings.asStateFlow()

    /** true, sobald alle Buchungslisten erstmals geliefert wurden. */
    private val _bookingsLoaded = MutableStateFlow(false)
    val bookingsLoaded: StateFlow<Boolean> = _bookingsLoaded.asStateFlow()

    // UI State
    private val _uiState = MutableStateFlow<BookingUiState>(BookingUiState.Idle)
    val uiState: StateFlow<BookingUiState> = _uiState.asStateFlow()

    // Storno-Zustand (dediziert, nicht über das geteilte uiState)
    private val _cancelState = MutableStateFlow<CancelState>(CancelState.Idle)
    val cancelState: StateFlow<CancelState> = _cancelState.asStateFlow()

    // One-Shot-Events
    private val _events = Channel<BookingEvent>(Channel.BUFFERED)
    val events: Flow<BookingEvent> = _events.receiveAsFlow()

    // Lade-Jobs für die Buchungsliste (verhindert doppelte parallele Collects)
    private var bookingsJob: Job? = null
    private var servicesJob: Job? = null

    init {
        // Slot-Generierung reaktiv: kombiniert Dienstleistung + Datum. Wird die
        // Dienstleistung nachgeladen, entstehen die Fenster automatisch neu –
        // ohne Race zwischen selectService() und selectDate().
        viewModelScope.launch {
            combine(_service, _selectedDate, _serviceMissing) { service, date, missing ->
                Triple(service, date, missing)
            }.collect { (service, date, missing) ->
                _timeSlotsState.value = when {
                    date == null || (service == null && !missing) -> TimeSlotsUiState.Loading

                    else -> TimeSlotsUiState.Content(
                        BookingTimeSlots.generate(
                            date = date,
                            durationMinutes = service?.durationMinutes?.takeIf { it > 0 }
                                ?: DEFAULT_DURATION_MINUTES
                        )
                    )
                }
            }
        }
    }

    /**
     * Select provider for booking
     */
    fun selectProvider(providerId: Long) {
        _selectedProviderId.value = providerId
        loadProviderServices(providerId)
        viewModelScope.launch {
            _providerName.value = providerRepository.getProviderById(providerId)?.name
        }
    }

    /**
     * Select service for booking
     */
    fun selectService(serviceId: Long) {
        _selectedServiceId.value = serviceId
        _service.value = null
        _serviceMissing.value = false
        viewModelScope.launch {
            val service = serviceRepository.getServiceById(serviceId)
            _service.value = service
            _serviceMissing.value = service == null
        }
    }

    /**
     * Select date for booking
     */
    fun selectDate(date: LocalDate) {
        _selectedDate.value = date
    }

    /**
     * Select time slot for booking
     */
    fun selectTimeSlot(timeSlot: String) {
        _selectedTimeSlot.value = timeSlot
    }

    /**
     * Update number of people
     */
    fun updateNumberOfPeople(count: Int) {
        _numberOfPeople.value = count.coerceAtLeast(1)
    }

    /**
     * Update notes
     */
    fun updateNotes(notes: String) {
        _notes.value = notes
    }

    /**
     * Load provider services.
     * Vorherige Kollektoren werden abgebrochen, damit keine Doppel-Collects
     * von Room-Flows entstehen (Screens rufen selectProvider mehrfach auf).
     * Der Zustand bleibt Loading, bis der Room-Flow erstmals emittiert.
     */
    private fun loadProviderServices(providerId: Long) {
        servicesJob?.cancel()
        servicesJob = viewModelScope.launch {
            serviceRepository.getServicesByProvider(providerId).collect { services ->
                _servicesState.value = ServicesUiState.Content(services)
            }
        }
    }

    /**
     * Load my bookings.
     *
     * Wird vom MyBookingsScreen gestartet (nicht im ViewModel-init), damit die
     * Liste nur geladen wird, wenn sie tatsächlich angezeigt wird.
     *
     * Room-Flows enden nie – die drei Listen werden daher parallel als
     * Kind-Jobs beobachtet, statt nacheinander zu sammeln (sonst würde der
     * erste Collect die anderen für immer blockieren). Namen kommen über
     * JOIN-Queries direkt aus der DB mit (kein N+1).
     */
    fun loadMyBookings() {
        bookingsJob?.cancel()
        bookingsJob = viewModelScope.launch {
            val userId = appPreferences.currentUserId.first()
            if (userId == null) {
                _myBookings.value = emptyList()
                _upcomingBookings.value = emptyList()
                _pastBookings.value = emptyList()
                _bookingsLoaded.value = true
                return@launch
            }

            val pendingLists = AtomicInteger(3)
            fun markListLoaded() {
                if (pendingLists.decrementAndGet() == 0) {
                    _bookingsLoaded.value = true
                }
            }

            launch {
                bookingRepository.getBookingsWithNamesByUser(userId).collect { bookings ->
                    _myBookings.value = bookings.map { it.toDisplayItem() }
                    markListLoaded()
                }
            }
            launch {
                bookingRepository.getUpcomingBookingsWithNames(userId).collect { bookings ->
                    _upcomingBookings.value = bookings.map { it.toDisplayItem() }
                    markListLoaded()
                }
            }
            launch {
                bookingRepository.getPastBookingsWithNames(userId).collect { bookings ->
                    _pastBookings.value = bookings.map { it.toDisplayItem() }
                    markListLoaded()
                }
            }
        }
    }

    /**
     * Create a new booking.
     *
     * Validiert Datum (Zukunft), Zeitfenster-Format und Duplikate und meldet
     * Erfolg/Fehler ausschließlich über [events]; [uiState] trägt nur den
     * Ladezustand der Aktion.
     */
    fun createBooking(providerId: Long, serviceId: Long, date: LocalDate, timeSlot: String) {
        if (_uiState.value == BookingUiState.Loading) return
        viewModelScope.launch {
            _uiState.value = BookingUiState.Loading

            val userId = appPreferences.currentUserId.first()
            if (userId == null) {
                fail(BookingError.NOT_LOGGED_IN)
                return@launch
            }

            val slotStart = parseSlotStart(timeSlot)
            if (slotStart == null) {
                fail(BookingError.INVALID_TIME_SLOT)
                return@launch
            }

            if (!date.atTime(slotStart).isAfter(LocalDateTime.now())) {
                fail(BookingError.PAST_DATE)
                return@launch
            }

            try {
                val service = serviceRepository.getServiceById(serviceId)
                val maxParticipants = service?.maxParticipants?.takeIf { it > 0 } ?: Int.MAX_VALUE
                val numberOfPeople = _numberOfPeople.value.coerceIn(1, maxParticipants)

                val bookingDate = date.atStartOfDay(ZoneId.systemDefault()).toInstant()
                if (bookingRepository.hasActiveBooking(userId, providerId, bookingDate, timeSlot)) {
                    fail(BookingError.DUPLICATE_BOOKING)
                    return@launch
                }

                val booking = Booking(
                    userId = userId,
                    providerId = providerId,
                    serviceId = serviceId,
                    bookingDate = bookingDate,
                    timeSlot = timeSlot,
                    numberOfPeople = numberOfPeople,
                    status = BookingStatus.CONFIRMED,
                    createdAt = Instant.now(),
                    notes = _notes.value.ifEmpty { null }
                )

                val bookingId = bookingRepository.createBooking(booking)

                resetSelection()
                loadMyBookings()

                _uiState.value = BookingUiState.Idle
                _events.send(BookingEvent.BookingCreated(bookingId))
            } catch (e: Exception) {
                fail(BookingError.CREATE_FAILED)
            }
        }
    }

    /**
     * Cancel booking.
     *
     * Storniert nur zukünftige, nicht abgeschlossene/stornierte Buchungen.
     * Ergebnis läuft über [events] und [cancelState], nicht über uiState.
     */
    fun cancelBooking(bookingId: Long) {
        if (_cancelState.value == CancelState.Running) return
        viewModelScope.launch {
            _cancelState.value = CancelState.Running

            try {
                val booking = bookingRepository.getBookingById(bookingId)
                val cancellable = booking != null &&
                    booking.status != BookingStatus.CANCELLED &&
                    booking.status != BookingStatus.COMPLETED &&
                    booking.bookingDate.isAfter(Instant.now())

                if (!cancellable) {
                    _cancelState.value = CancelState.Idle
                    _events.send(BookingEvent.ShowError(BookingError.CANCEL_NOT_ALLOWED))
                    return@launch
                }

                bookingRepository.cancelBooking(bookingId)
                loadMyBookings()

                _cancelState.value = CancelState.Idle
                _events.send(BookingEvent.BookingCancelled(bookingId))
            } catch (e: Exception) {
                _cancelState.value = CancelState.Idle
                _events.send(BookingEvent.ShowError(BookingError.CANCEL_FAILED))
            }
        }
    }

    /**
     * Get booking by ID
     */
    suspend fun getBookingById(id: Long): Booking? {
        return bookingRepository.getBookingById(id)
    }

    /** Anbieter-Name für eine Buchungsanzeige. */
    suspend fun getProviderName(providerId: Long): String? {
        return providerRepository.getProviderById(providerId)?.name
    }

    /** Dienstleistung-Name für eine Buchungsanzeige. */
    suspend fun getServiceName(serviceId: Long?): String? {
        if (serviceId == null) return null
        return serviceRepository.getServiceById(serviceId)?.name
    }

    /** Reset booking flow
     */
    fun resetBookingFlow() {
        resetSelection()
        _uiState.value = BookingUiState.Idle
        _cancelState.value = CancelState.Idle
    }

    private fun resetSelection() {
        _selectedProviderId.value = null
        _selectedServiceId.value = null
        _selectedDate.value = null
        _selectedTimeSlot.value = null
        _numberOfPeople.value = 1
        _notes.value = ""
        _service.value = null
        _serviceMissing.value = false
    }

    private suspend fun fail(error: BookingError) {
        _uiState.value = BookingUiState.Idle
        _events.send(BookingEvent.ShowError(error))
    }

    /** Startzeit aus einem Slot "HH:mm - HH:mm" parsen; null bei ungültigem Format. */
    private fun parseSlotStart(timeSlot: String): LocalTime? {
        val match = TIME_SLOT_REGEX.find(timeSlot) ?: return null
        val hour = match.groupValues[1].toIntOrNull() ?: return null
        val minute = match.groupValues[2].toIntOrNull() ?: return null
        if (hour !in 0..23 || minute !in 0..59) return null
        return LocalTime.of(hour, minute)
    }

    private companion object {
        val TIME_SLOT_REGEX = Regex("""^(\d{1,2}):(\d{2})\s*-\s*(\d{1,2}):(\d{2})$""")
        const val DEFAULT_DURATION_MINUTES = 60
    }
}

private fun BookingWithNames.toDisplayItem(): BookingDisplayItem =
    BookingDisplayItem(
        booking = booking,
        providerName = providerName,
        serviceName = serviceName
    )
