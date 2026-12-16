package com.keshav.booking;
import org.springframework.stereotype.Service;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;

@Service
public class BookingService {
    public enum Status { CONFIRMED, CANCELLED }
    public record Resource(long id, String name, String type) {}
    public record Booking(long id, long resourceId, String bookedBy, Instant start, Instant end,
                          Status status, Instant createdAt) {}
    public static class ConflictException extends RuntimeException {
        public ConflictException(String message) { super(message); }
    }

    private final Map<Long, Resource> resources = new LinkedHashMap<>();
    private final Map<Long, Booking> bookings = new LinkedHashMap<>();
    private final AtomicLong resourceSeq = new AtomicLong(0);
    private final AtomicLong bookingSeq = new AtomicLong(0);

    public synchronized Resource addResource(String name, String type) {
        Resource resource = new Resource(resourceSeq.incrementAndGet(), name, type);
        resources.put(resource.id(), resource);
        return resource;
    }

    public synchronized List<Resource> listResources() { return List.copyOf(resources.values()); }

    /** Half-open intervals [start, end): a booking ending at 10:00 and another
        starting at 10:00 on the same resource do not conflict. */
    public synchronized Booking book(long resourceId, String bookedBy, Instant start, Instant end) {
        if (!resources.containsKey(resourceId))
            throw new NoSuchElementException("resource not found: " + resourceId);
        if (!end.isAfter(start))
            throw new IllegalArgumentException("end must be after start");
        boolean conflict = bookings.values().stream()
            .filter(b -> b.resourceId() == resourceId && b.status() == Status.CONFIRMED)
            .anyMatch(b -> start.isBefore(b.end()) && b.start().isBefore(end));
        if (conflict)
            throw new ConflictException("resource " + resourceId + " is already booked in that window");
        Booking booking = new Booking(bookingSeq.incrementAndGet(), resourceId, bookedBy,
            start, end, Status.CONFIRMED, Instant.now());
        bookings.put(booking.id(), booking);
        return booking;
    }

    public synchronized Optional<Booking> getBooking(long id) {
        return Optional.ofNullable(bookings.get(id));
    }

    public synchronized List<Booking> listBookings(Long resourceId, Status status) {
        return bookings.values().stream()
            .filter(b -> resourceId == null || b.resourceId() == resourceId)
            .filter(b -> status == null || b.status() == status)
            .sorted(Comparator.comparing(Booking::start))
            .toList();
    }

    public synchronized Optional<Booking> cancel(long id) {
        Booking booking = bookings.get(id);
        if (booking == null) return Optional.empty();
        if (booking.status() == Status.CANCELLED) return Optional.of(booking);
        Booking cancelled = new Booking(booking.id(), booking.resourceId(), booking.bookedBy(),
            booking.start(), booking.end(), Status.CANCELLED, booking.createdAt());
        bookings.put(id, cancelled);
        return Optional.of(cancelled);
    }

    public synchronized boolean isAvailable(long resourceId, Instant start, Instant end) {
        if (!resources.containsKey(resourceId))
            throw new NoSuchElementException("resource not found: " + resourceId);
        if (!end.isAfter(start))
            throw new IllegalArgumentException("end must be after start");
        return bookings.values().stream()
            .filter(b -> b.resourceId() == resourceId && b.status() == Status.CONFIRMED)
            .noneMatch(b -> start.isBefore(b.end()) && b.start().isBefore(end));
    }
}
