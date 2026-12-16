package com.keshav.booking;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest @AutoConfigureMockMvc
class WebControllerTest {
    @Autowired MockMvc mvc;
    @Autowired BookingService service;

    @Test void homeRendersDashboard() throws Exception {
        mvc.perform(get("/")).andExpect(status().isOk())
           .andExpect(content().string(containsString("Booking")))
           .andExpect(content().string(containsString("Add a resource")));
    }
    @Test void webFlowResourceBookingAndApiStillWork() throws Exception {
        mvc.perform(post("/resources").param("name", "Web Room xyz").param("type", "meeting-room"))
           .andExpect(status().is3xxRedirection());
        long resourceId = service.listResources().stream().filter(r -> r.name().equals("Web Room xyz"))
                .findFirst().orElseThrow().id();
        mvc.perform(post("/bookings").param("resourceId", "" + resourceId).param("bookedBy", "web-booker")
                .param("start", "2027-06-01T10:00").param("end", "2027-06-01T11:00"))
           .andExpect(status().is3xxRedirection());
        mvc.perform(get("/")).andExpect(status().isOk())
           .andExpect(content().string(containsString("web-booker")))
           .andExpect(content().string(containsString("CONFIRMED")));
        mvc.perform(get("/api/bookings").param("resourceId", "" + resourceId)).andExpect(status().isOk())
           .andExpect(content().string(containsString("web-booker")));
        mvc.perform(get("/healthz")).andExpect(status().isOk());
    }
}
