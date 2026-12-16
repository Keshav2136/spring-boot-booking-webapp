package com.keshav.booking;
import jakarta.persistence.*;
import java.time.Instant;
import org.springframework.data.jpa.repository.JpaRepository;

/** JPA rows for resources/bookings. Default profile: in-memory H2.
 *  Postgres profile: PostgreSQL/Supabase. Overlap is still checked in
 *  BookingService under a lock (single instance); for multi-instance
 *  safety add the tstzrange exclusion constraint shown in the README. */
@Entity
@Table(name = "bookable_resources")
class ResourceEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @Column(nullable = false, length = 255)
    public String name;
    @Column(length = 128)
    public String type;
    protected ResourceEntity() {}
    ResourceEntity(String name, String type) { this.name = name; this.type = type; }
    BookingService.Resource toRecord() { return new BookingService.Resource(id, name, type); }
}

@Entity
@Table(name = "bookings")
class BookingEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @Column(nullable = false)
    public long resourceId;
    @Column(length = 255)
    public String bookedBy;
    @Column(name = "start_at", nullable = false)
    public Instant start;
    @Column(name = "end_at", nullable = false)
    public Instant end;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 16)
    public BookingService.Status status;
    @Column(nullable = false)
    public Instant createdAt;
    protected BookingEntity() {}
    BookingEntity(long resourceId, String bookedBy, Instant start, Instant end, Instant createdAt) {
        this.resourceId = resourceId; this.bookedBy = bookedBy; this.start = start;
        this.end = end; this.status = BookingService.Status.CONFIRMED; this.createdAt = createdAt;
    }
    BookingService.Booking toRecord() {
        return new BookingService.Booking(id, resourceId, bookedBy, start, end, status, createdAt);
    }
}

interface ResourceRepository extends JpaRepository<ResourceEntity, Long> {}
interface BookingRepository extends JpaRepository<BookingEntity, Long> {}
