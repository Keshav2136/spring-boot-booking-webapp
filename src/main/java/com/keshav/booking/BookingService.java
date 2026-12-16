package com.keshav.booking;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Booking store. In Spring, backed by JPA (in-memory H2 by default, real
 * PostgreSQL/Supabase under the `postgres` profile); the no-arg
 * constructor keeps plain in-memory maps for unit tests. Overlap check
 * and insert happen under one lock, so this instance cannot double-book;
 * multi-instance safety needs the DB exclusion constraint in the README.
 */
@Service
public class BookingService {
    public enum Status { CONFIRMED, CANCELLED }
    public record Resource(long id, String name, String type) {}
    public record Booking(long id, long resourceId, String bookedBy, Instant start, Instant end,
                          Status status, Instant createdAt) {}
    public static class ConflictException extends RuntimeException {
        public ConflictException(String message) { super(message); }
    }

    private final ResourceRepository resourceRepo; // null in unit-test mode
    private final BookingRepository bookingRepo;
    private final Map<Long, Resource> resources = new LinkedHashMap<>();
    private final Map<Long, Booking> bookings = new LinkedHashMap<>();
    private final AtomicLong resourceSeq = new AtomicLong(0);
    private final AtomicLong bookingSeq = new AtomicLong(0);

    public BookingService() { this(null, null); }

    @Autowired
    public BookingService(ResourceRepository resourceRepo, BookingRepository bookingRepo) {
        this.resourceRepo = resourceRepo; this.bookingRepo = bookingRepo;
    }

    private boolean persistent() { return resourceRepo != null; }

    private List<Resource> allResources() {
        return persistent()
                ? resourceRepo.findAll().stream().map(ResourceEntity::toRecord)
                        .sorted(Comparator.comparingLong(Resource::id)).toList()
                : List.copyOf(resources.values());
    }

    private List<Booking> allBookings() {
        return persistent()
                ? bookingRepo.findAll().stream().map(BookingEntity::toRecord).toList()
                : List.copyOf(bookings.values());
    }

    @Transactional
    public synchronized Resource addResource(String name, String type) {
        if (persistent()) return resourceRepo.save(new ResourceEntity(name, type)).toRecord();
        Resource resource = new Resource(resourceSeq.incrementAndGet(), name, type);
        resources.put(resource.id(), resource);
        return resource;
    }

    public synchronized List<Resource> listResources() { return allResources(); }

    /** Half-open intervals [start, end): a booking ending at 10:00 and another
        starting at 10:00 on the same resource do not conflict. */
    @Transactional
    public synchronized Booking book(long resourceId, String bookedBy, Instant start, Instant end) {
        boolean resourceExists = persistent()
                ? resourceRepo.existsById(resourceId) : resources.containsKey(resourceId);
        if (!resourceExists)
            throw new NoSuchElementException("resource not found: " + resourceId);
        if (!end.isAfter(start))
            throw new IllegalArgumentException("end must be after start");
        boolean conflict = allBookings().stream()
            .filter(b -> b.resourceId() == resourceId && b.status() == Status.CONFIRMED)
            .anyMatch(b -> start.isBefore(b.end()) && b.start().isBefore(end));
        if (conflict)
            throw new ConflictException("resource " + resourceId + " is already booked in that window");
        if (persistent()) {
            return bookingRepo.save(new BookingEntity(resourceId, bookedBy, start, end, Instant.now()))
                    .toRecord();
        }
        Booking booking = new Booking(bookingSeq.incrementAndGet(), resourceId, bookedBy,
            start, end, Status.CONFIRMED, Instant.now());
        bookings.put(booking.id(), booking);
        return booking;
    }

    public synchronized Optional<Booking> getBooking(long id) {
        return persistent()
                ? bookingRepo.findById(id).map(BookingEntity::toRecord)
                : Optional.ofNullable(bookings.get(id));
    }

    public synchronized List<Booking> listBookings(Long resourceId, Status status) {
        return allBookings().stream()
            .filter(b -> resourceId == null || b.resourceId() == resourceId)
            .filter(b -> status == null || b.status() == status)
            .sorted(Comparator.comparing(Booking::start))
            .toList();
    }

    @Transactional
    public synchronized Optional<Booking> cancel(long id) {
        if (persistent()) {
            return bookingRepo.findById(id).map(e -> {
                if (e.status != Status.CANCELLED) {
                    e.status = Status.CANCELLED;
                    bookingRepo.save(e);
                }
                return e.toRecord();
            });
        }
        Booking booking = bookings.get(id);
        if (booking == null) return Optional.empty();
        if (booking.status() == Status.CANCELLED) return Optional.of(booking);
        Booking cancelled = new Booking(booking.id(), booking.resourceId(), booking.bookedBy(),
            booking.start(), booking.end(), Status.CANCELLED, booking.createdAt());
        bookings.put(id, cancelled);
        return Optional.of(cancelled);
    }

    public synchronized boolean isAvailable(long resourceId, Instant start, Instant end) {
        boolean resourceExists = persistent()
                ? resourceRepo.existsById(resourceId) : resources.containsKey(resourceId);
        if (!resourceExists)
            throw new NoSuchElementException("resource not found: " + resourceId);
        if (!end.isAfter(start))
            throw new IllegalArgumentException("end must be after start");
        return allBookings().stream()
            .filter(b -> b.resourceId() == resourceId && b.status() == Status.CONFIRMED)
            .noneMatch(b -> start.isBefore(b.end()) && b.start().isBefore(end));
    }
}
