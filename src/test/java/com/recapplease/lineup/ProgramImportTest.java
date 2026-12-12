package com.recapplease.lineup;

import static com.recapplease.auth.TestUsers.fan;
import static com.recapplease.auth.TestUsers.organizer;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:program-test;DB_CLOSE_DELAY=-1",
    "app.web-origin=http://localhost:5173, https://recap.example",
})
@ActiveProfiles("h2")
@AutoConfigureMockMvc
class ProgramImportTest {

    static final String STAGES = """
            name,type,lat,lng,radiusMeters,sponsor
            North,STAGE,43.95,28.63,100,
            Tent,SPONSOR_ZONE,43.96,28.64,50,Acme
            """;
    static final String SLOTS_HEADER = "artist,stage,startsAt,endsAt,spotifyArtistId\n";
    static final String GOOD_ROW = "\"Tyler, The Creator\",North,2026-07-08T23:00:00,2026-07-09T00:30:00,abc\n";

    @Autowired
    MockMvc mvc;

    @Autowired
    ProgramImporter importer;

    @MockitoSpyBean
    SlotRepository slots;

    @BeforeEach
    void restoreSeed() throws IOException {
        importer.replace(new ClassPathResource("data/stages.csv").getContentAsByteArray(),
                new ClassPathResource("data/slots.csv").getContentAsByteArray());
    }

    @Test
    void seededProgramIsPublicAndSortedByStart() throws Exception {
        mvc.perform(get("/api/stages").with(fan())).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].name").value("Main Stage"))
                .andExpect(jsonPath("$[0].type").value("STAGE"))
                .andExpect(jsonPath("$[0].radiusMeters").value(120));
        mvc.perform(get("/api/lineup").with(fan())).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(14))
                .andExpect(jsonPath("$[0].artist").value("Tyla"))
                .andExpect(jsonPath("$[0].stage").value("Beach Stage"))
                .andExpect(jsonPath("$[0].startsAt").value("2026-07-08T20:30:00"));
    }

    @Test
    void validImportReplacesTheProgram() throws Exception {
        upload(organizer(), STAGES, SLOTS_HEADER + GOOD_ROW).andExpect(status().isOk())
                .andExpect(jsonPath("$.stages").value(2))
                .andExpect(jsonPath("$.slots").value(1));

        mvc.perform(get("/api/stages").with(fan()))
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[1].type").value("SPONSOR_ZONE"))
                .andExpect(jsonPath("$[1].sponsor").value("Acme"));
        mvc.perform(get("/api/lineup").with(fan()))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].artist").value("Tyler, The Creator"))
                .andExpect(jsonPath("$[0].spotifyArtistId").value("abc"));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "B,Main,2026-07-08T23:00:00,2026-07-09T00:30:00,     | unknown stage 'Main'",
        "B,North,2026-13-08T23:00:00,2026-07-09T00:30:00,    | invalid startsAt '2026-13-08T23:00:00' (use 2026-07-08T23:00:00)",
        "B,North,2026-07-09T00:30:00,2026-07-08T23:00:00,    | endsAt must be after startsAt",
        "B,North,2026-07-08T23:00:00,2026-07-09T00:30:00     | expected 5 columns, found 4",
    })
    void invalidRowIsReportedAndNothingChanges(String row, String reason) throws Exception {
        upload(organizer(), STAGES, SLOTS_HEADER + GOOD_ROW + row + "\n")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("slots.csv line 3: " + reason));

        assertSeedIntact();
    }

    @Test
    void invalidStageRowNamesTheStagesFile() throws Exception {
        upload(organizer(), STAGES + "Bar,FOOD_COURT,43.9,28.6,10,\n", SLOTS_HEADER + GOOD_ROW)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error")
                        .value("stages.csv line 4: unknown type 'FOOD_COURT' (use STAGE, SPONSOR_ZONE or ACTIVITY)"));

        assertSeedIntact();
    }

    @Test
    void failureWhileSavingRollsBackTheDeletes() throws Exception {
        doThrow(new IllegalStateException("database down")).when(slots).saveAll(any());

        upload(organizer(), STAGES, SLOTS_HEADER + GOOD_ROW)
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.error").value("Something went wrong"));

        assertSeedIntact();
    }

    @Test
    void adminRoutesNeedAnOrganizer() throws Exception {
        upload(null, STAGES, SLOTS_HEADER + GOOD_ROW).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").exists());
        upload(fan(), STAGES, SLOTS_HEADER + GOOD_ROW).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").exists());
        mvc.perform(get(URI.create("/api/%61dmin/program"))).andExpect(status().isUnauthorized());

        assertSeedIntact();
    }

    @Test
    void errorsAreJson() throws Exception {
        // Routes nobody listed in SecurityConfig are closed
        mvc.perform(get("/api/nothing").with(organizer())).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").exists());
        mvc.perform(multipart("/api/admin/program").with(organizer()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").exists());
    }

    @Test
    void corsAllowsEveryConfiguredOriginAndNoOther() throws Exception {
        for (String origin : new String[] {"http://localhost:5173", "https://recap.example"}) {
            mvc.perform(get("/api/lineup").with(fan()).header("Origin", origin))
                    .andExpect(header().string("Access-Control-Allow-Origin", origin));
            // The preflight carries no token and must still pass
            mvc.perform(options("/api/admin/program").header("Origin", origin)
                    .header("Access-Control-Request-Method", "POST")
                    .header("Access-Control-Request-Headers", "Authorization"))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Access-Control-Allow-Origin", origin));
        }
        mvc.perform(options("/r/abc").header("Origin", "https://recap.example")
                .header("Access-Control-Request-Method", "GET"))
                .andExpect(header().string("Access-Control-Allow-Origin", "https://recap.example"));
        mvc.perform(get("/api/lineup").header("Origin", "https://evil.example"))
                .andExpect(status().isForbidden());
    }

    private ResultActions upload(RequestPostProcessor user, String stagesCsv, String slotsCsv) throws Exception {
        var request = multipart("/api/admin/program")
                .file(file("stages", stagesCsv))
                .file(file("slots", slotsCsv));
        if (user != null) {
            request.with(user);
        }
        return mvc.perform(request);
    }

    private static MockMultipartFile file(String name, String content) {
        return new MockMultipartFile(name, name + ".csv", "text/csv", content.getBytes(StandardCharsets.UTF_8));
    }

    private void assertSeedIntact() throws Exception {
        mvc.perform(get("/api/stages").with(fan())).andExpect(jsonPath("$.length()").value(3));
        mvc.perform(get("/api/lineup").with(fan())).andExpect(jsonPath("$.length()").value(14));
    }
}
