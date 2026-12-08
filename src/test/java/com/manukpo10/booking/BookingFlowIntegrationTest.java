package com.manukpo10.booking;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;

import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;


import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class BookingFlowIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void bookingOverlappingAppointment_returns409() throws Exception {
        // 1. crear un cliente y quedarnos con su id
        MvcResult customerResult = mockMvc.perform(post("/api/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "name": "Ana", "email": "ana@mail.com", "phone": "221 555-0000" }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        Integer customerId = JsonPath.read(customerResult.getResponse().getContentAsString(), "$.id");

        // 2. crear un profesional y quedarnos con su id     →
        MvcResult professionalResult = mockMvc.perform(post("/api/professionals")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "name": "Ana", "specialty": "profesora" }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        Integer professionalId = JsonPath.read(professionalResult.getResponse().getContentAsString(), "$.id");

        // 3. reservar de 10:00 a 11:00                      → 201

        mockMvc.perform(post("/api/appointments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "customerId": %d, "professionalId": %d, "startTime": "2030-01-15T10:00:00", "durationMinutes": 60 }
                                """.formatted(customerId, professionalId)))
                .andExpect(status().isCreated());

        // 4. reservar de 10:30 a 11:30 con el mismo prof.   → 409

        mockMvc.perform(post("/api/appointments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "customerId": %d, "professionalId": %d, "startTime": "2030-01-15T10:30:00", "durationMinutes": 60 }
                                """.formatted(customerId, professionalId)))
                .andExpect(status().isConflict());
    }
}