package com.keshav.booking;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.NoSuchElementException;

/** Server-rendered web UI (Thymeleaf) over the same BookingService as the REST API.
 *  Form times are datetime-local values interpreted as UTC. */
@Controller
public class WebController {
    private final BookingService service;
    public WebController(BookingService service) { this.service = service; }

    private static Instant utc(String datetimeLocal) {
        return LocalDateTime.parse(datetimeLocal).toInstant(ZoneOffset.UTC);
    }

    @GetMapping("/")
    public String home(@RequestParam(required = false) Long resourceId,
                       @RequestParam(required = false) BookingService.Status status,
                       @RequestParam(required = false) Long availResourceId,
                       @RequestParam(required = false) String availStart,
                       @RequestParam(required = false) String availEnd, Model model) {
        model.addAttribute("resources", service.listResources());
        model.addAttribute("bookings", service.listBookings(resourceId, status));
        model.addAttribute("statuses", BookingService.Status.values());
        model.addAttribute("resourceId", resourceId); model.addAttribute("status", status);
        if (availResourceId != null && availStart != null && availEnd != null
                && !availStart.isBlank() && !availEnd.isBlank()) {
            try {
                boolean free = service.isAvailable(availResourceId, utc(availStart), utc(availEnd));
                model.addAttribute("availability", free ? "Available in that window (UTC)."
                                                         : "Not available: overlaps an existing booking.");
            } catch (RuntimeException e) { model.addAttribute("error", e.getMessage()); }
        }
        return "index";
    }

    @PostMapping("/resources")
    public String addResource(@RequestParam String name,
                              @RequestParam(required = false) String type, RedirectAttributes flash) {
        if (name == null || name.isBlank()) { flash.addFlashAttribute("error", "Resource name is required."); return "redirect:/"; }
        service.addResource(name.trim(), type);
        flash.addFlashAttribute("message", "Resource added.");
        return "redirect:/";
    }

    @PostMapping("/bookings")
    public String book(@RequestParam long resourceId, @RequestParam String bookedBy,
                       @RequestParam String start, @RequestParam String end, RedirectAttributes flash) {
        try {
            var booking = service.book(resourceId, bookedBy, utc(start), utc(end));
            flash.addFlashAttribute("message", "Booking #" + booking.id() + " confirmed (times in UTC).");
        } catch (BookingService.ConflictException | IllegalArgumentException | NoSuchElementException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/";
    }

    @PostMapping("/bookings/{id}/cancel")
    public String cancel(@PathVariable long id, RedirectAttributes flash) {
        service.cancel(id).ifPresentOrElse(
            b -> flash.addFlashAttribute("message", "Booking #" + id + " cancelled; slot freed."),
            () -> flash.addFlashAttribute("error", "Booking #" + id + " not found."));
        return "redirect:/";
    }
}
