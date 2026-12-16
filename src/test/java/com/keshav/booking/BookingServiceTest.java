package com.keshav.booking;
import org.junit.jupiter.api.Test;
import java.time.Instant;
import static org.junit.jupiter.api.Assertions.*;

class BookingServiceTest {
    private static final Instant T10 = Instant.parse("2027-01-01T10:00:00Z");
    private static final Instant T11 = Instant.parse("2027-01-01T11:00:00Z");
    private static final Instant T12 = Instant.parse("2027-01-01T12:00:00Z");

    @Test void overlappingBookingConflicts() {
        BookingService service = new BookingService();
        long room = service.addResource("Room A", "meeting-room").id();
        service.book(room, "alice", T10, T11);
        assertThrows(BookingService.ConflictException.class,
            () -> service.book(room, "bob", T10.plusSeconds(1800), T12));
        assertFalse(service.isAvailable(room, T10, T11));
    }
    @Test void backToBackBookingsAreAllowed() {
        BookingService service = new BookingService();
        long room = service.addResource("Room A", "meeting-room").id();
        service.book(room, "alice", T10, T11);
        BookingService.Booking next = service.book(room, "bob", T11, T12);
        assertEquals(BookingService.Status.CONFIRMED, next.status());
        assertEquals(2, service.listBookings(room, null).size());
    }
    @Test void differentResourcesDoNotConflictAndCancelFreesSlot() {
        BookingService service = new BookingService();
        long a = service.addResource("Room A", "meeting-room").id();
        long b = service.addResource("Room B", "meeting-room").id();
        BookingService.Booking booking = service.book(a, "alice", T10, T11);
        assertDoesNotThrow(() -> service.book(b, "bob", T10, T11));
        service.cancel(booking.id());
        assertTrue(service.isAvailable(a, T10, T11));
        assertDoesNotThrow(() -> service.book(a, "carol", T10, T11));
    }
    @Test void invalidWindowAndUnknownResourceRejected() {
        BookingService service = new BookingService();
        long room = service.addResource("Room A", "meeting-room").id();
        assertThrows(IllegalArgumentException.class, () -> service.book(room, "alice", T11, T10));
        assertThrows(IllegalArgumentException.class, () -> service.book(room, "alice", T10, T10));
        assertThrows(java.util.NoSuchElementException.class, () -> service.book(9999, "alice", T10, T11));
    }
}
