package com.dealfinder.data.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.dealfinder.data.models.Booking
import com.dealfinder.data.models.BookingStatus
import kotlinx.coroutines.flow.Flow
import java.time.Instant

/**
 * Buchung inkl. aufgelöster Anbieter-/Leistungsnamen (JOIN-Ergebnis).
 * Reines Abfrage-DTO – keine Schema-Änderung an der Tabelle bookings.
 */
data class BookingWithNames(
    @Embedded val booking: Booking,
    val providerName: String,
    val serviceName: String?
)

@Dao
interface BookingDao {

    @Insert
    suspend fun insert(booking: Booking): Long

    @Update
    suspend fun update(booking: Booking)

    @Query("SELECT * FROM bookings WHERE id = :id")
    suspend fun getById(id: Long): Booking?

    @Query("SELECT * FROM bookings WHERE userId = :userId")
    fun getByUser(userId: Long): Flow<List<Booking>>

    @Query("""
        SELECT bookings.*, providers.name AS providerName, services.name AS serviceName
        FROM bookings
        INNER JOIN providers ON bookings.providerId = providers.id
        LEFT JOIN services ON bookings.serviceId = services.id
        WHERE bookings.userId = :userId
        ORDER BY bookingDate ASC
    """)
    fun getWithNamesByUser(userId: Long): Flow<List<BookingWithNames>>

    @Query("""
        SELECT * FROM bookings
        WHERE userId = :userId
        AND bookingDate >= :now
        AND status != 'CANCELLED'
        ORDER BY bookingDate ASC
    """)
    fun getUpcomingByUser(userId: Long, now: Instant): Flow<List<Booking>>

    @Query("""
        SELECT bookings.*, providers.name AS providerName, services.name AS serviceName
        FROM bookings
        INNER JOIN providers ON bookings.providerId = providers.id
        LEFT JOIN services ON bookings.serviceId = services.id
        WHERE bookings.userId = :userId
        AND bookings.bookingDate >= :now
        AND bookings.status != 'CANCELLED'
        ORDER BY bookings.bookingDate ASC
    """)
    fun getUpcomingWithNamesByUser(userId: Long, now: Instant): Flow<List<BookingWithNames>>

    @Query("""
        SELECT * FROM bookings
        WHERE userId = :userId
        AND (bookingDate < :now OR status = 'CANCELLED' OR status = 'COMPLETED')
        ORDER BY bookingDate DESC
    """)
    fun getPastByUser(userId: Long, now: Instant): Flow<List<Booking>>

    @Query("""
        SELECT bookings.*, providers.name AS providerName, services.name AS serviceName
        FROM bookings
        INNER JOIN providers ON bookings.providerId = providers.id
        LEFT JOIN services ON bookings.serviceId = services.id
        WHERE bookings.userId = :userId
        AND (bookings.bookingDate < :now OR bookings.status = 'CANCELLED' OR bookings.status = 'COMPLETED')
        ORDER BY bookings.bookingDate DESC
    """)
    fun getPastWithNamesByUser(userId: Long, now: Instant): Flow<List<BookingWithNames>>

    @Query("SELECT * FROM bookings WHERE providerId = :providerId")
    fun getByProvider(providerId: Long): Flow<List<Booking>>

    @Query("""
        SELECT EXISTS(
            SELECT 1 FROM bookings
            WHERE userId = :userId
            AND providerId = :providerId
            AND bookingDate = :bookingDate
            AND timeSlot = :timeSlot
            AND status != 'CANCELLED'
        )
    """)
    suspend fun existsActiveBooking(
        userId: Long,
        providerId: Long,
        bookingDate: Instant,
        timeSlot: String
    ): Boolean

    @Query("UPDATE bookings SET status = :status WHERE id = :id")
    suspend fun updateStatus(id: Long, status: BookingStatus)

    @Query("DELETE FROM bookings WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM bookings")
    suspend fun deleteAll()
}
