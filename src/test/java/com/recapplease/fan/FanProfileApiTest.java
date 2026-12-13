package com.recapplease.fan;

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

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:fan-profile-test;DB_CLOSE_DELAY=-1")
@ActiveProfiles("h2")
@AutoConfigureMockMvc
class FanProfileApiTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    FanProfileRepository profiles;

    @BeforeEach
    void nobody() {
        profiles.deleteAll();
    }

    @Test
    void aNewFanHasNotAnsweredYet() throws Exception {
        mvc.perform(get("/api/profile/me").with(fan("demo-alex"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.completed").value(false))
                .andExpect(jsonPath("$.favouriteArtist").doesNotExist());
    }

    @Test
    void aSkipCountsAsAnswered() throws Exception {
        save("demo-alex", "{}").andExpect(status().isOk()).andExpect(jsonPath("$.completed").value(true));
        mvc.perform(get("/api/profile/me").with(fan("demo-alex"))).andExpect(jsonPath("$.completed").value(true));
    }

    @Test
    void handlesAreKeptTheWayTheAppsUseThem() throws Exception {
        save("demo-alex", "{\"favouriteArtist\":\"  Playboi   Carti \",\"instagram\":\"@Alex.Beach_\",\"tiktok\":\" @alexbp \"}")
                .andExpect(jsonPath("$.favouriteArtist").value("Playboi Carti"))
                .andExpect(jsonPath("$.instagram").value("alex.beach_"))
                .andExpect(jsonPath("$.tiktok").value("alexbp"));
        // Each fan has their own
        mvc.perform(get("/api/profile/me").with(fan("demo-maria"))).andExpect(jsonPath("$.completed").value(false));
        // Emptied: gone
        save("demo-alex", "{\"favouriteArtist\":\"Yeat\",\"instagram\":\"\"}")
                .andExpect(jsonPath("$.instagram").doesNotExist()).andExpect(jsonPath("$.tiktok").doesNotExist());
    }

    @Test
    void somethingThatIsNotAUsernameIsRefused() throws Exception {
        save("demo-alex", "{\"instagram\":\"https://instagram.com/x\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("That doesn't look like your Instagram username"));
        save("demo-alex", "{\"tiktok\":\"a\"}").andExpect(status().isBadRequest());
        save("demo-alex", "{\"favouriteArtist\":\"" + "x".repeat(61) + "\"}").andExpect(status().isBadRequest());
    }

    @Test
    void onlyFansHaveOne() throws Exception {
        mvc.perform(get("/api/profile/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/profile/me").with(organizer())).andExpect(status().isForbidden());
    }

    private ResultActions save(String user, String json) throws Exception {
        return mvc.perform(put("/api/profile/me").with(fan(user)).contentType(MediaType.APPLICATION_JSON).content(json));
    }
}
