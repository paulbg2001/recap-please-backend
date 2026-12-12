package com.recapplease.vote;

import static com.recapplease.auth.TestUsers.fan;
import static com.recapplease.auth.TestUsers.organizer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:vote-test;DB_CLOSE_DELAY=-1")
@ActiveProfiles("h2")
@AutoConfigureMockMvc
class VoteApiTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    VoteRepository votes;

    @Autowired
    VoteCandidateRepository candidates;

    @BeforeEach
    void noVotes() {
        votes.deleteAll();
        candidates.deleteAll();
    }

    @Test
    void untilTheOrganizerSavesAList_ourOwnIsShownTurnedAround() throws Exception {
        mvc.perform(get("/api/admin/vote/candidates").with(organizer())).andExpect(status().isOk())
                .andExpect(jsonPath("$.defaults").value(true))
                .andExpect(jsonPath("$.candidates[?(@.name == 'Ken Carson')].relatedTo[*]")
                        .value(org.hamcrest.Matchers.containsInAnyOrder("Playboi Carti", "Yeat")));
    }

    @Test
    void theOrganizersListDecidesTheOptions() throws Exception {
        saveCandidates("""
                {"candidates":[
                  {"name":"Travis Scott","relatedTo":["Don Toliver","Sheck Wes"]},
                  {"name":" Central   Cee ","relatedTo":["Yeat"]},
                  {"name":"Yeat","relatedTo":[]},
                  {"name":"Rosalía","relatedTo":[]},
                  {"name":"Tems","relatedTo":["Tyla"]}]}""").andExpect(status().isOk())
                .andExpect(jsonPath("$.defaults").value(false))
                .andExpect(jsonPath("$.candidates[1].name").value("Central Cee"));

        // Related to what the fan saw first, then to the rest of the lineup, then the others; never someone in the lineup
        mvc.perform(get("/api/votes/options?artist=Yeat").with(fan()))
                .andExpect(jsonPath("$[*].name").value(org.hamcrest.Matchers.contains("Central Cee", "Travis Scott", "Tems", "Rosalía")));

        // An empty list: our own again
        saveCandidates("{\"candidates\":[]}").andExpect(jsonPath("$.defaults").value(true));
        mvc.perform(get("/api/votes/options?artist=Yeat").with(fan())).andExpect(jsonPath("$[0].name").value("Ken Carson"));
    }

    @Test
    void aListWithoutNamesOrWithTwinsIsRefused() throws Exception {
        saveCandidates("{\"candidates\":[{\"name\":\" \",\"relatedTo\":[]}]}").andExpect(status().isBadRequest());
        saveCandidates("{\"candidates\":[{\"name\":\"Tems\",\"relatedTo\":[]},{\"name\":\"TEMS\",\"relatedTo\":[]}]}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").value("TEMS is on the list twice"));
        mvc.perform(get("/api/admin/vote/candidates").with(fan())).andExpect(status().isForbidden());
    }

    private ResultActions saveCandidates(String json) throws Exception {
        return mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/admin/vote/candidates")
                .with(organizer()).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    @Test
    void aFanVotesOnce() throws Exception {
        mvc.perform(get("/api/votes/mine").with(fan("guest-1"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.artist").doesNotExist());
        vote("guest-1", "  Central   Cee ").andExpect(status().isNoContent());
        vote("guest-1", "Yeat").andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("You have already voted"));

        mvc.perform(get("/api/votes/mine").with(fan("guest-1"))).andExpect(jsonPath("$.artist").value("Central Cee"));
        mvc.perform(get("/api/votes/mine").with(fan("guest-2"))).andExpect(jsonPath("$.artist").doesNotExist());
        assertThat(votes.count()).isEqualTo(1);
    }

    @Test
    void theOptionsAreLikeTheFansArtistsAndNotInTheLineup() throws Exception {
        mvc.perform(get("/api/votes/options?artist=Yeat&artist=Tyla&artist=Nobody").with(fan())).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].name").value(org.hamcrest.Matchers.contains("Ken Carson", "Ayra Starr", "Nettspend", "Tems")))
                .andExpect(jsonPath("$[0].percent").doesNotExist());
        // Nothing to go by: still four names
        mvc.perform(get("/api/votes/options").with(fan())).andExpect(jsonPath("$.length()").value(4));
    }

    @Test
    void thePercentagesComeFromRealVotesOnceThereAreEnough() throws Exception {
        for (int i = 0; i < 10; i++) {
            vote("guest-" + i, i < 3 ? "ken carson" : "Someone Else").andExpect(status().isNoContent());
        }
        mvc.perform(get("/api/votes/options?artist=Yeat").with(fan()))
                .andExpect(jsonPath("$[0].name").value("Ken Carson")).andExpect(jsonPath("$[0].percent").value(30))
                .andExpect(jsonPath("$[1].percent").value(0));
    }

    @Test
    void aNameIsNeitherEmptyNorLong() throws Exception {
        vote("guest-1", "   ").andExpect(status().isBadRequest());
        vote("guest-1", "x".repeat(41)).andExpect(status().isBadRequest());
        vote("guest-1", "x".repeat(40)).andExpect(status().isNoContent());
        // One letter that becomes 18 in the key
        vote("guest-2", "ﷺ".repeat(40)).andExpect(status().isNoContent());
    }

    @Test
    void theOrganizerSeesOneRowPerArtistAndNoSmallNumbers() throws Exception {
        String[] spellings = {"Rosalía", "rosalia", "ROSALIA "};
        for (int i = 0; i < 10; i++) {
            vote("guest-" + i, spellings[i % 3]).andExpect(status().isNoContent());
        }
        vote("guest-10", "Nemzzz").andExpect(status().isNoContent());

        mvc.perform(get("/api/admin/stats/votes").with(organizer())).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].artist").value("Rosalía"))
                .andExpect(jsonPath("$[0].votes").value(10))
                .andExpect(jsonPath("$[1].artist").value("Nemzzz"))
                .andExpect(jsonPath("$[1].votes").doesNotExist());
    }

    @Test
    void theResultsAreForTheOrganizerOnly() throws Exception {
        mvc.perform(get("/api/admin/stats/votes").with(fan("guest-1"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/votes/mine")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/votes").with(organizer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"artist\":\"Yeat\"}")).andExpect(status().isForbidden());
    }

    private ResultActions vote(String user, String artist) throws Exception {
        return mvc.perform(post("/api/votes").with(fan(user)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"artist\":\"" + artist + "\"}"));
    }
}
