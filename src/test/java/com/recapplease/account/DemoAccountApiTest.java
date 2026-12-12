package com.recapplease.account;

import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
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
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Runs on the seeded program. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:account-test;DB_CLOSE_DELAY=-1")
@ActiveProfiles("h2")
@AutoConfigureMockMvc
class DemoAccountApiTest {

    /** Night 3 after midnight, night 4 without and with GPS, night 5, and one without a time. */
    static final String PHOTOS = """
            {"id":"n3","takenAt":"2026-07-11T01:30:00"},
            {"id":"n4","takenAt":"2026-07-11T22:00:00"},
            {"id":"n4-gps","takenAt":"2026-07-12T00:30:00","lat":43.9505,"lng":28.6365},
            {"id":"n5","takenAt":"2026-07-12T21:00:00"},
            {"id":"no-time","takenAt":null}""";

    @Autowired
    MockMvc mvc;

    @Test
    void listsTheDemoAccountsWithTheContractShape() throws Exception {
        mvc.perform(get("/api/demo/accounts")).andExpect(status().isOk()).andExpect(content().json("""
                [{"id":"demo-alex","name":"Alex","ticket":"GA","nights":[1,2,3]},
                 {"id":"demo-maria","name":"Maria","ticket":"VIP","nights":[1,2,3,4,5]}]""", JsonCompareMode.STRICT));
    }

    @Test
    void photosWithoutGpsFromNightsWithoutAScanAreIgnored() throws Exception {
        create(PHOTOS, "\"demo-alex\"").andExpect(status().isOk())
                .andExpect(jsonPath("$.concerts[*].slot.artist").value(contains("Rich Amiri", "Sheck Wes")))
                .andExpect(jsonPath("$.photoCount").value(3));
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "\"demo-maria\""})
    void guestsAndFansScannedEveryNightKeepAllPhotos(String accountId) throws Exception {
        create(PHOTOS, accountId).andExpect(status().isOk())
                .andExpect(jsonPath("$.concerts[*].slot.artist")
                        .value(contains("Rich Amiri", "Quavo", "Sheck Wes", "Golden Hour")))
                .andExpect(jsonPath("$.photoCount").value(5));
    }

    @Test
    void onlyIgnoredPhotosIs422() throws Exception {
        create("{\"id\":\"n5\",\"takenAt\":\"2026-07-12T21:00:00\"}", "\"demo-alex\"")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.error").value("NO_CONCERTS"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"nobody\"", "\"\""})
    void unknownAccountsAreRejected(String accountId) throws Exception {
        create(PHOTOS, accountId).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Unknown demo account"));
    }

    private ResultActions create(String photos, String accountId) throws Exception {
        return mvc.perform(post("/api/recaps").contentType(MediaType.APPLICATION_JSON)
                .content("{\"photos\":[" + photos + "],\"choices\":{},\"accountId\":" + accountId + "}"));
    }
}
