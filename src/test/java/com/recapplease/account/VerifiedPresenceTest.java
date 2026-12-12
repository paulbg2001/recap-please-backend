package com.recapplease.account;

import static com.recapplease.auth.TestUsers.fan;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** The N6 rule, on the seeded program. Alex's ticket was scanned on nights 1 to 3, Maria's every night. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:account-test;DB_CLOSE_DELAY=-1")
@ActiveProfiles("h2")
@AutoConfigureMockMvc
class VerifiedPresenceTest {

    /** Night 3 after midnight, night 4 without and with GPS, night 5, and one without a time. */
    static final String PHOTOS = """
            {"id":"n3","takenAt":"2026-07-11T01:30:00"},
            {"id":"n4","takenAt":"2026-07-11T22:00:00"},
            {"id":"n4-gps","takenAt":"2026-07-12T00:30:00","lat":43.96402,"lng":28.64134},
            {"id":"n5","takenAt":"2026-07-12T21:00:00"},
            {"id":"no-time","takenAt":null}""";

    @Autowired
    MockMvc mvc;

    @Test
    void photosWithoutGpsFromNightsWithoutAScanAreIgnored() throws Exception {
        create("demo-alex", PHOTOS).andExpect(status().isOk())
                .andExpect(jsonPath("$.concerts[*].slot.artist").value(contains("Rich Amiri", "Sheck Wes")))
                .andExpect(jsonPath("$.photoCount").value(3));
    }

    @ParameterizedTest
    @ValueSource(strings = {"guest-1", "demo-maria"})
    void guestsAndFansScannedEveryNightKeepAllPhotos(String user) throws Exception {
        create(user, PHOTOS).andExpect(status().isOk())
                .andExpect(jsonPath("$.concerts[*].slot.artist")
                        .value(contains("Rich Amiri", "Quavo", "Sheck Wes", "Golden Hour")))
                .andExpect(jsonPath("$.photoCount").value(5));
    }

    @Test
    void onlyIgnoredPhotosIs422() throws Exception {
        create("demo-alex", "{\"id\":\"n5\",\"takenAt\":\"2026-07-12T21:00:00\"}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.error").value("NO_CONCERTS"));
    }

    private ResultActions create(String user, String photos) throws Exception {
        // The account in the body is a lie and must not matter
        return mvc.perform(post("/api/recaps").with(fan(user)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"photos\":[" + photos + "],\"choices\":{},\"accountId\":\"demo-nobody\"}"));
    }
}
