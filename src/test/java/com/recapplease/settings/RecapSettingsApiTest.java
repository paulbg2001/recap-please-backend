package com.recapplease.settings;

import static com.recapplease.auth.TestUsers.fan;
import static com.recapplease.auth.TestUsers.organizer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:settings-test;DB_CLOSE_DELAY=-1")
@ActiveProfiles("h2")
@AutoConfigureMockMvc
class RecapSettingsApiTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    RecapSettingsRepository settings;

    @BeforeEach
    void nothingSaved() {
        settings.deleteAll();
    }

    @Test
    void untilSavedTheRecapSaysWhatItAlwaysSaid() throws Exception {
        mvc.perform(get("/api/recap/settings").with(fan())).andExpect(status().isOk())
                .andExpect(jsonPath("$.nextGatesOpenAt").value("2027-07-07T16:00:00"))
                .andExpect(jsonPath("$.nextDates").value("7–11 July 2027"))
                .andExpect(jsonPath("$.location").value("Costinești"))
                .andExpect(jsonPath("$.ticketsUrl").doesNotExist())
                .andExpect(jsonPath("$.priorityAccess").value(false));
    }

    @Test
    void theOrganizerChangesItAndFansReadIt() throws Exception {
        save("""
                {"nextGatesOpenAt":"2027-07-08T15:00:00","nextDates":" 8–12 July 2027 ","location":"Costinești",
                 "ticketsUrl":"https://tickets.example.com/bp27","ticketsOnSaleAt":"2027-01-15T12:00:00","priorityAccess":true}""")
                .andExpect(status().isOk()).andExpect(jsonPath("$.nextDates").value("8–12 July 2027"));
        mvc.perform(get("/api/recap/settings").with(fan()))
                .andExpect(jsonPath("$.ticketsUrl").value("https://tickets.example.com/bp27"))
                .andExpect(jsonPath("$.ticketsOnSaleAt").value("2027-01-15T12:00:00"))
                .andExpect(jsonPath("$.priorityAccess").value(true));
    }

    @Test
    void priorityAccessNeedsASaleDateAndTheLinkIsALink() throws Exception {
        save("{\"priorityAccess\":true}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Set when the tickets go on sale to turn priority access on"));
        save("{\"ticketsUrl\":\"javascript:alert(1)\",\"priorityAccess\":false}").andExpect(status().isBadRequest());
    }

    @Test
    void onlyTheOrganizerChangesIt() throws Exception {
        mvc.perform(put("/api/admin/recap/settings").with(fan()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/recap/settings")).andExpect(status().isUnauthorized());
    }

    private ResultActions save(String json) throws Exception {
        return mvc.perform(put("/api/admin/recap/settings").with(organizer()).contentType(MediaType.APPLICATION_JSON).content(json));
    }
}
