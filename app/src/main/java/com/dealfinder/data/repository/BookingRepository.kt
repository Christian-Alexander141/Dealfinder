package com.dealfinder.data.repository

import com.dealfinder.data.dao.BookingWithNames
import com.dealfinder.data.models.Booking
import kotlinx.coroutines.flow.Flow
import java.time.Instant

interface BookingRepository {

    /**
     * Get all bookings for a user
     */
    fun getBookingsByUser(userId: Long): Flow<List<Booking>>

    /**
     * Get all bookings for a user inkl. Anbieter-/Leistungsname (JOIN)
     */
    fun getBookingsWithNamesByUser(userId: Long): Flow<List<BookingWithNames>>

    /**
     * Get upcoming bookings for a user
     */
    fun getUpcomingBookings(userId: Long): Flow<List<Booking>>

    /**
     * Get upcoming bookings for a user inkl. Anbieter-/Leistungsname (JOIN)
     */
    fun getUpcomingBookingsWithNames(userId: Long): Flow<List<BookingWithNames>>

    /**
     * Get past bookings for a user
     */
    fun getPastBookings(userId: Long): Flow<List<Booking>>

    /**
     * Get past bookings for a user inkl. Anbieter-/Leistungsname (JOIN)
     */
    fun getPastBookingsWithNames(userId: Long): Flow<List<BookingWithNames>>

    /**
     * Get booking by ID
     */
    suspend fun getBookingById(id: Long): Booking?

    /**
     * Checks whether an active (nicht stornierte) Buchung mit denselben
     * Kriterien (user + provider + date + timeSlot) bereits existiert.
     */
    suspend fun hasActiveBooking(
        userId: Long,
        providerId: Long,
        bookingDate: Instant,
        timeSlot: String
    ): Boolean

    /**
     * Create a new booking
     */
    suspend fun createBooking(booking: Booking): Long

    /**
     * Update booking
     */
    suspend fun updateBooking(booking: Booking)

    /**
     * Cancel booking
     */
    suspend fun cancelBooking(bookingId: Long)

    /**
     * Delete booking
     */
    suspend fun deleteBooking(bookingId: Long)
}
