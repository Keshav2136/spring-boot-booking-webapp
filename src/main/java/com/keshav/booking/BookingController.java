package com.keshav.booking;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import java.time.Instant;
import java.util.*;

@RestController
public class BookingController {
    private final BookingService service;
    public BookingController(BookingService service) { this.service = service; }

    public record ResourceRequest(@NotBlank @Size(max = 200) String name,
                                  @NotBlank @Size(max = 100) String type) {}
    public record BookingRequest(@NotNull Long resourceId,
                                 @NotBlank @Size(max = 200) String bookedBy,
                                 @NotNull Instant start, @NotNull Instant end) {}

    @GetMapping("/healthz")
    public Map<String, Object> health() {
        return Map.of("status", "ok", "resources", service.listResources().size(),
            "bookings", service.listBookings(null, null).size());
    }

    @PostMapping("/api/resources")
    public ResponseEntity<BookingService.Resource> addResource(@Valid @RequestBody ResourceRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(service.addResource(request.name().trim(), request.type().trim()));
    }

    @GetMapping("/api/resources")
    public List<BookingService.Resource> resources() { return service.listResources(); }

    @GetMapping("/api/resources/{id}/availability")
    public Map<String, Object> availability(@PathVariable long id,
                                            @RequestParam Instant start, @RequestParam Instant end) {
        return Map.of("resourceId", id, "start", start, "end", end,
            "available", service.isAvailable(id, start, end));
    }

    @PostMapping("/api/bookings")
    public ResponseEntity<BookingService.Booking> book(@Valid @RequestBody BookingRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.book(
            request.resourceId(), request.bookedBy().trim(), request.start(), request.end()));
    }

    @GetMapping("/api/bookings")
    public List<BookingService.Booking> bookings(@RequestParam(required = false) Long resourceId,
                                                 @RequestParam(required = false) BookingService.Status status) {
        return service.listBookings(resourceId, status);
    }

    @GetMapping("/api/bookings/{id}")
    public ResponseEntity<BookingService.Booking> booking(@PathVariable long id) {
        return service.getBooking(id).map(ResponseEntity::ok)
            .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping("/api/bookings/{id}/cancel")
    public ResponseEntity<BookingService.Booking> cancel(@PathVariable long id) {
        return service.cancel(id).map(ResponseEntity::ok)
            .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @ExceptionHandler(BookingService.ConflictException.class)
    public ResponseEntity<Map<String, String>> conflict(BookingService.ConflictException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", ex.getMessage()));
    }

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<Map<String, String>> notFound(NoSuchElementException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", ex.getMessage()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> badRequest(IllegalArgumentException ex) {
        return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
    }
}
