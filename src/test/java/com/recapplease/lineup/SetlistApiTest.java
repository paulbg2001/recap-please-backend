package com.recapplease.lineup;

import static com.recapplease.auth.TestUsers.fan;
import static com.recapplease.auth.TestUsers.organizer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:setlist-test;DB_CLOSE_DELAY=-1")
@ActiveProfiles("h2")
@AutoConfigureMockMvc
class SetlistApiTest {

    /** Tyla plays from 20:30 to 23:15: 165 minutes. */
    static final String TYLA = "Tyla,Beach Stage,2026-07-08T20:30:00,";
    static final String HEADER = Setlists.HEADER + "\n";

    @Autowired
    MockMvc mvc;
    @Autowired
    ProgramImporter importer;
    @Autowired
    SongRepository songs;
    @Autowired
    PlaceholderPositions positions;
    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void shippedProgram() throws IOException {
        importer.replace(new ClassPathResource("data/stages.csv").getContentAsByteArray(),
                new ClassPathResource("data/slots.csv").getContentAsByteArray());
    }

    @Test
    void songsWithMinutesFollowEachOther() throws Exception {
        upload(TYLA + "First,4\n" + TYLA + "\"Second, live\",3.5\n").andExpect(status().isOk())
                .andExpect(jsonPath("$.sets").value(1)).andExpect(jsonPath("$.songs").value(2));

        mvc.perform(get("/api/setlists").with(fan())).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].songs[0].title").value("First"))
                .andExpect(jsonPath("$[0].songs[0].startsAt").value("2026-07-08T20:30:00"))
                .andExpect(jsonPath("$[0].songs[1].title").value("Second, live"))
                .andExpect(jsonPath("$[0].songs[1].startsAt").value("2026-07-08T20:34:00"))
                .andExpect(jsonPath("$[0].songs[1].endsAt").value("2026-07-08T20:37:30"));
    }

    @Test
    void songsWithoutMinutesShareTheSet() throws Exception {
        upload(TYLA + "A,\n" + TYLA + "B,\n" + TYLA + "C,\n").andExpect(status().isOk());

        mvc.perform(get("/api/setlists").with(fan()))
                .andExpect(jsonPath("$[0].songs[1].startsAt").value("2026-07-08T21:25:00"))
                .andExpect(jsonPath("$[0].songs[2].endsAt").value("2026-07-08T23:15:00"));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "Tyla,Main Stage,2026-07-08T20:30:00,X,3 | no set of Tyla at Main Stage at 2026-07-08T20:30:00 in the program",
        "Tyla,Beach Stage,2026-07-08T20:30:00,X, | give minutes for every song of a set, or for none",
        "Tyla,Beach Stage,2026-07-08T20:30:00,X,zero | invalid minutes 'zero' (use 3.5)",
        "Tyla,Beach Stage,2026-07-08T20:30:00,,3 | missing title",
    })
    void aWrongLineChangesNothing(String line, String reason) throws Exception {
        upload(TYLA + "Kept,4\n").andExpect(status().isOk());

        upload(TYLA + "New,4\n" + line + "\n").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("setlists.csv line 3: " + reason));
        assertThat(songs.findAll()).extracting(Song::getTitle).containsExactly("Kept");
    }

    @Test
    void songsCannotOutlastTheSet() throws Exception {
        upload(TYLA + "A,60\n" + TYLA + "B,60\n" + TYLA + "C,60\n").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("setlists.csv line 4: the songs last longer than the set"));
    }

    @Test
    void aNewProgramForgetsTheOldSongs() throws Exception {
        upload(TYLA + "A,4\n").andExpect(status().isOk());
        shippedProgram();
        assertThat(songs.count()).isZero();
    }

    @Test
    void onlyThePlaceholderPositionsAreMoved() {
        jdbc.update("update stage set lat = 43.9505, lng = 28.6365, radius_meters = 120 where name = 'Main Stage'");
        jdbc.update("update stage set lat = 43.9483, lng = 28.6385, radius_meters = 90 where name = 'Beach Stage'");

        positions.afterSingletonsInstantiated();

        assertThat(lat("Main Stage")).isEqualTo(43.96402);
        assertThat(lat("Beach Stage")).isEqualTo(43.9483);   // another radius: the organizer has changed it
    }

    private double lat(String stage) {
        return jdbc.queryForObject("select lat from stage where name = ?", Double.class, stage);
    }

    private ResultActions upload(String lines) throws Exception {
        return mvc.perform(multipart("/api/admin/setlists").with(organizer())
                .file(new MockMultipartFile("setlists", "setlists.csv", "text/csv", (HEADER + lines).getBytes(StandardCharsets.UTF_8))));
    }
}
