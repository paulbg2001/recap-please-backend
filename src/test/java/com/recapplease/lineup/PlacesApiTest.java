package com.recapplease.lineup;

import static com.recapplease.auth.TestUsers.fan;
import static com.recapplease.auth.TestUsers.organizer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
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
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:places-test;DB_CLOSE_DELAY=-1")
@ActiveProfiles("h2")
@AutoConfigureMockMvc
class PlacesApiTest {

    static final String WHEEL = """
            {"name":"Ferris wheel","type":"ACTIVITY","lat":43.9512,"lng":28.6371,"radiusMeters":40,
             "sponsor":"Acme","description":"Snap the sea from the top","tokens":30,
             "opensAt":"20:00","closesAt":"02:00","active":true}
            """;

    @Autowired
    MockMvc mvc;

    @Autowired
    ProgramImporter importer;

    @BeforeEach
    void restoreSeed() throws IOException {
        importer.replace(seed("stages.csv"), seed("slots.csv"));
    }

    @Test
    void anActivationFromTheMapIsPublicWithItsTokensAndHours() throws Exception {
        create(WHEEL).andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.type").value("ACTIVITY"));

        mvc.perform(get("/api/stages").with(fan())).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$[3].name").value("Ferris wheel"))
                .andExpect(jsonPath("$[3].tokens").value(30))
                .andExpect(jsonPath("$[3].opensAt").value("20:00"))
                .andExpect(jsonPath("$[3].closesAt").value("02:00"))
                .andExpect(jsonPath("$[3].description").value("Snap the sea from the top"))
                .andExpect(jsonPath("$[3].sponsor").value("Acme"));
    }

    @Test
    void anInactivePlaceIsHiddenFromFansButKeptForTheOrganizer() throws Exception {
        create(WHEEL.replace("\"active\":true", "\"active\":false")).andExpect(status().isCreated());

        mvc.perform(get("/api/stages").with(fan())).andExpect(jsonPath("$.length()").value(3));
        mvc.perform(get("/api/admin/places").with(organizer())).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$[3].active").value(false));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "\"radiusMeters\":40 | \"radiusMeters\":5 | radiusMeters",
        "\"tokens\":30 | \"tokens\":-1 | tokens",
        "\"closesAt\":\"02:00\" | \"closesAt\":null | Give both opening and closing hours, or neither",
        "\"opensAt\":\"20:00\" | \"opensAt\":\"25:99\" | Invalid opensAt '25:99' (use 20:00)",
        "\"Ferris wheel\" | \"main stage\" | There is already a place called 'main stage'",
        "\"ACTIVITY\" | \"STAGE\" | Stages don't give tokens: make it an activation",
        "\"closesAt\":\"02:00\" | \"closesAt\":\"20:00\" | Opening and closing hours can't be the same",
    })
    void invalidPlacesAreRefusedWithTheReason(String from, String to, String reason) throws Exception {
        create(WHEEL.replace(from, to)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(org.hamcrest.Matchers.containsString(reason)));

        mvc.perform(get("/api/admin/places").with(organizer())).andExpect(jsonPath("$.length()").value(3));
    }

    @Test
    void aStageWithSetsCantBeDeletedOrStopBeingAStage() throws Exception {
        long main = idOf("Main Stage");

        mvc.perform(delete("/api/admin/places/" + main).with(organizer()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value(org.hamcrest.Matchers.startsWith("Main Stage has ")));
        update(main, """
                {"name":"Main Stage","type":"ACTIVITY","lat":43.9505,"lng":28.6365,"radiusMeters":120}
                """).andExpect(status().isConflict());
    }

    @Test
    void anActivationCanBeDeleted() throws Exception {
        String body = create(WHEEL).andReturn().getResponse().getContentAsString();
        long id = Long.parseLong(body.replaceAll(".*\"id\":(\\d+).*", "$1").strip());

        mvc.perform(delete("/api/admin/places/" + id).with(organizer())).andExpect(status().isNoContent());
        mvc.perform(delete("/api/admin/places/" + id).with(organizer())).andExpect(status().isNotFound());
    }

    @Test
    void renamingAStageKeepsItsSets() throws Exception {
        update(idOf("Main Stage"), """
                {"name":"Main","type":"STAGE","lat":43.9506,"lng":28.6366,"radiusMeters":150}
                """).andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Main"));

        mvc.perform(get("/api/lineup").with(fan()))
                .andExpect(jsonPath("$[1].artist").value("Playboi Carti"))
                .andExpect(jsonPath("$[1].stage").value("Main"));
    }

    @Test
    void theFrontOfAStageIsKeptMovedAndRemoved() throws Exception {
        String stage = """
                {"name":"Main Stage","type":"STAGE","lat":%s,"lng":28.6413,"radiusMeters":100%s}""";
        String front = ",\"front\":[[43.9640,28.6410],[43.9640,28.6416],[43.9638,28.6413]]";
        long id = idOf("Main Stage");
        update(id, stage.formatted("43.9640", front)).andExpect(status().isOk())
                .andExpect(jsonPath("$.front[1][1]").value(28.6416));

        // The map editor doesn't send it: the area moves with its stage
        update(id, stage.formatted("43.9650", "")).andExpect(status().isOk())
                .andExpect(jsonPath("$.front[2][0]").value(org.hamcrest.Matchers.closeTo(43.9648, 1e-9)));
        mvc.perform(get("/api/stages").with(fan())).andExpect(jsonPath("$[0].front.length()").value(3));

        update(id, stage.formatted("43.9650", ",\"front\":[[43.9,28.6],[43.9,28.7],[43.8,28.6]]")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("front is too far from the stage"));
        update(id, stage.formatted("43.9650", ",\"front\":[[43.965,28.6413],[null,28.6],[43.965]]")).andExpect(status().isBadRequest());
        update(id, stage.formatted("43.9650", ",\"front\":[]")).andExpect(status().isOk()).andExpect(jsonPath("$.front").doesNotExist());
    }

    @Test
    void onlyTheOrganizerEditsPlaces() throws Exception {
        mvc.perform(post("/api/admin/places").with(fan()).contentType(MediaType.APPLICATION_JSON).content(WHEEL))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/places")).andExpect(status().isUnauthorized());
    }

    @Test
    void theCsvExportImportsBackToTheSamePlaces() throws Exception {
        // A comma and quotes in a value must survive the CSV
        create(WHEEL.replace("Snap the sea from the top", "Snap the sea, from \\\"the top\\\"")).andExpect(status().isCreated());
        update(idOf("Main Stage"), """
                {"name":"Main Stage","type":"STAGE","lat":43.964,"lng":28.6413,"radiusMeters":100,
                 "front":[[43.9640,28.6410],[43.9640,28.6416],[43.9638,28.6413]]}""").andExpect(status().isOk());
        String before = placesWithoutIds();

        String csv = mvc.perform(get("/api/admin/places/export.csv").with(organizer()))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"stages.csv\""))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(csv).startsWith(ProgramCsv.STAGES_HEADER_FULL + "\n");

        mvc.perform(multipart("/api/admin/program").with(organizer())
                        .file(new MockMultipartFile("stages", "stages.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8)))
                        .file(new MockMultipartFile("slots", "slots.csv", "text/csv", seed("slots.csv"))))
                .andExpect(status().isOk());

        assertThat(placesWithoutIds()).isEqualTo(before);
    }

    private ResultActions create(String json) throws Exception {
        return mvc.perform(post("/api/admin/places").with(organizer())
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private ResultActions update(long id, String json) throws Exception {
        return mvc.perform(put("/api/admin/places/" + id).with(organizer())
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private long idOf(String name) throws Exception {
        String json = mvc.perform(get("/api/admin/places").with(organizer())).andReturn().getResponse().getContentAsString();
        return Long.parseLong(json.replaceAll(".*\"id\":(\\d+),\"name\":\"" + name + "\".*", "$1"));
    }

    private String placesWithoutIds() throws Exception {
        return mvc.perform(get("/api/admin/places").with(organizer())).andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8).replaceAll("\"id\":\\d+,", "");
    }

    private static byte[] seed(String file) throws IOException {
        return new ClassPathResource("data/" + file).getContentAsByteArray();
    }
}
