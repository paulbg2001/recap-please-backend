package com.recapplease.matching;

import static com.recapplease.auth.TestUsers.fan;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.stream.Collectors;
import java.util.stream.IntStream;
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

/** Runs on the seeded program. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:match-test;DB_CLOSE_DELAY=-1")
@ActiveProfiles("h2")
@AutoConfigureMockMvc
class MatchControllerTest {

    @Autowired
    MockMvc mvc;

    @Test
    void answersWithTheContractShape() throws Exception {
        // 22:30 in Bucharest, sent by a phone on London time
        match("""
                {"photos":[
                  {"id":"p1","takenAt":"2026-07-08T20:30:00","offset":"+01:00","lat":43.96343,"lng":28.64338},
                  {"id":"p2","takenAt":null}]}""")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.photos[0].photoId").value("p1"))
                .andExpect(jsonPath("$.photos[0].status").value("MATCHED_GPS"))
                .andExpect(jsonPath("$.photos[0].slot.artist").value("Tyla"))
                .andExpect(jsonPath("$.photos[0].candidates.length()").value(1))
                .andExpect(jsonPath("$.photos[0].distanceMeters").isNumber())
                .andExpect(jsonPath("$.photos[1].status").value("NO_TIME"))
                .andExpect(jsonPath("$.concerts.length()").value(1))
                .andExpect(jsonPath("$.concerts[0].slot.stage").value("Beach Stage"))
                .andExpect(jsonPath("$.concerts[0].photos").value(1))
                .andExpect(jsonPath("$.concerts[0].minutes").value(20))
                .andExpect(jsonPath("$.concerts[0].firstPhotoAt").value("2026-07-08T22:30:00"))
                .andExpect(jsonPath("$.concerts[0].lastPhotoAt").value("2026-07-08T22:30:00"));
    }

    @Test
    void acceptsAtMost200Photos() throws Exception {
        match(photos(200)).andExpect(status().isOk()).andExpect(jsonPath("$.photos.length()").value(200));
        match(photos(201)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").exists());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "[]", "{\"photos\":[null]}", "{\"photos\":[{\"takenAt\":null}]}"})
    void malformedRequestsAreRejected(String body) throws Exception {
        match(body).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").exists());
    }

    private ResultActions match(String body) throws Exception {
        return mvc.perform(post("/api/match").with(fan()).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private static String photos(int count) {
        return IntStream.range(0, count)
                .mapToObj(i -> "{\"id\":\"" + i + "\",\"takenAt\":\"2026-07-08T23:10:00\"}")
                .collect(Collectors.joining(",", "{\"photos\":[", "]}"));
    }
}
