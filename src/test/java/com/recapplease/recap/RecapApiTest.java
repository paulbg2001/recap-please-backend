package com.recapplease.recap;

import static com.recapplease.auth.TestUsers.fan;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.recapplease.lineup.ProgramImporter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Runs on the seeded program plus one sponsor zone next to the Beach Stage. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:recap-test;DB_CLOSE_DELAY=-1")
@ActiveProfiles("h2")
@AutoConfigureMockMvc
class RecapApiTest {

    /** Night 1: Tyla by GPS, then Carti and JELEEL! without GPS. Night 3: Don Toliver. */
    static final String PHOTOS = """
            {"id":"IMG_0001.jpg","takenAt":"2026-07-08T21:00:00","offset":"+03:00","lat":43.96347,"lng":28.64341},
            {"id":"IMG_0002.jpg","takenAt":"2026-07-08T22:00:00","lat":43.96347,"lng":28.64341},
            {"id":"IMG_0003.jpg","takenAt":"2026-07-09T00:40:00"},
            {"id":"IMG_0004.jpg","takenAt":"2026-07-10T21:00:00"},
            {"id":"IMG_0005.jpg","takenAt":null},
            {"id":"IMG_0006.jpg","takenAt":"2026-03-01T11:00:00","lat":43.96347,"lng":28.64341}""";
    static final List<String> TABLES = List.of("recap", "recap_concert", "recap_presence", "recap_event", "recap_stats", "twin_wave");

    @Autowired
    MockMvc mvc;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    ProgramImporter importer;
    @Autowired
    RecapRepository recaps;
    @MockitoSpyBean
    RecapPresenceRepository presences;
    @MockitoSpyBean
    RecapIds ids;

    @BeforeEach
    void cleanStart() throws IOException {
        TABLES.forEach(table -> jdbc.update("delete from " + table));
        jdbc.update("delete from fan_profile");
        String stages = new ClassPathResource("data/stages.csv").getContentAsString(StandardCharsets.UTF_8)
                + "Lounge,SPONSOR_ZONE,43.96343,28.64338,100,Acme\n";
        importer.replace(stages.getBytes(StandardCharsets.UTF_8),
                new ClassPathResource("data/slots.csv").getContentAsByteArray());
    }

    @Test
    void createsARecapAndServesTheSameJsonLater() throws Exception {
        String created = create(body(PHOTOS, "\"IMG_0003.jpg\":" + slotId("JELEEL!"), true))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(matchesPattern("[a-z0-9]{8}")))
                .andExpect(jsonPath("$.createdAt").value(matchesPattern("\\d{4}-\\d\\d-\\d\\dT\\d\\d:\\d\\d:\\d\\d")))
                .andExpect(jsonPath("$.festival.name").value("Beach, Please!"))
                .andExpect(jsonPath("$.festival.year").value(2026))
                .andExpect(jsonPath("$.festival.nights").value(5))
                .andExpect(jsonPath("$.night").value(nullValue()))
                .andExpect(jsonPath("$.photoCount").value(6))
                .andExpect(jsonPath("$.concerts[*].slot.artist")
                        .value(contains("Tyla", "JELEEL!", "Don Toliver")))
                .andExpect(jsonPath("$.totalMinutes").value(100))
                .andExpect(jsonPath("$.favoriteStage").value("Beach Stage"))
                .andExpect(jsonPath("$.minutesByStage['Beach Stage']").value(80))
                .andExpect(jsonPath("$.minutesByStage['Club Stage']").value(20))
                // Not the March photo at 11:00, although that is "later" than 00:40
                .andExpect(jsonPath("$.latestPhoto.at").value("2026-07-09T00:40:00"))
                .andExpect(jsonPath("$.latestPhoto.night").value(1))
                .andExpect(jsonPath("$.latestPhoto.artist").value("JELEEL!"))
                .andExpect(jsonPath("$.peak.photos").value(1))
                .andExpect(jsonPath("$.persona.key").value("STAGE_LOYALIST"))
                .andExpect(jsonPath("$.quiz.answer").value("Tyla"))
                .andExpect(jsonPath("$.quiz.options.length()").value(3))
                .andExpect(jsonPath("$.quiz.options").value(hasItem("Tyla")))
                .andExpect(jsonPath("$.crowd.yourSets").value(3))
                .andExpect(jsonPath("$.crowd.averageSets").value(9))
                .andExpect(jsonPath("$.presale").value(nullValue()))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        mvc.perform(get("/api/recaps/" + idOf(created)).with(fan())).andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(content().json(created));
    }

    @Test
    void statisticsKeepStagesAndTimesOnly() throws Exception {
        create(body(PHOTOS, "\"IMG_0003.jpg\":" + slotId("JELEEL!"), true)).andExpect(status().isOk());

        assertThat(count("recap_concert")).isEqualTo(3);
        // 4 matched photos, and the two taken at the Beach Stage were also in the lounge
        assertThat(count("recap_presence")).isEqualTo(6);
        assertThat(jdbc.queryForObject("select count(*) from recap_presence p join stage s on s.id = p.stage_id "
                + "where s.name = 'Lounge'", Integer.class)).isEqualTo(2);
    }

    @Test
    void noCoordinatesFileNamesOrUserAgentReachTheDatabase() throws Exception {
        String id = idOf(create(body(PHOTOS, "\"IMG_0003.jpg\":" + slotId("JELEEL!"), true))
                .andReturn().getResponse().getContentAsString());
        sendEvent(id, "SHARE").andExpect(status().isNoContent());
        rank(id, "{\"lateNight\":0.5}", fan()).andExpect(status().isOk());
        createAs("guest-twin", body(PHOTOS, "", true));
        wave(id, fan(), JsonPath.read(twin(id, fan()).andReturn().getResponse().getContentAsString(), "$.nearest.anonId"))
                .andExpect(status().isNoContent());

        for (String table : TABLES) {
            List<String> rows = jdbc.query("select * from " + table, (rs, n) -> {
                StringBuilder row = new StringBuilder();
                for (int i = 1; i <= rs.getMetaData().getColumnCount(); i++) {
                    row.append(rs.getMetaData().getColumnName(i)).append('=').append(rs.getString(i)).append(' ');
                }
                return row.toString();
            });
            assertThat(rows).isNotEmpty().allSatisfy(row -> assertThat(row)
                    .doesNotContainIgnoringCase("43.963", "28.643", "IMG_", ".jpg", "TestPhone", "\"lat\"", "\"lng\"")
                    .doesNotContainPattern("(?i)\\b(lat|lng|user_agent|photo_id|file\\w*)="));
        }
    }

    @Test
    void withoutShareStatsOnlyTheRecapIsSaved() throws Exception {
        create(body(PHOTOS, "", false)).andExpect(status().isOk());

        assertThat(count("recap")).isEqualTo(1);
        assertThat(count("recap_concert")).isZero();
        assertThat(count("recap_presence")).isZero();
    }

    @Test
    void oneNightKeepsOnlyItsPhotos() throws Exception {
        create("{\"photos\":[" + PHOTOS + "],\"choices\":{},\"shareStats\":true,\"night\":3,\"walletId\":\"w\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.night").value(3))
                .andExpect(jsonPath("$.photoCount").value(1))
                .andExpect(jsonPath("$.concerts[*].slot.artist").value(contains("Don Toliver")))
                .andExpect(jsonPath("$.latestPhoto.night").value(3));
        create("{\"photos\":[" + PHOTOS + "],\"choices\":{},\"shareStats\":true,\"night\":5}")
                .andExpect(status().isUnprocessableContent());
        create("{\"photos\":[" + PHOTOS + "],\"choices\":{},\"shareStats\":true,\"night\":6}")
                .andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "{\"id\":\"1\",\"takenAt\":null}", "{\"id\":\"1\",\"takenAt\":\"2026-03-01T11:00:00\"}"})
    void noConcertsIs422(String photos) throws Exception {
        create(body(photos, "", true)).andExpect(status().isUnprocessableContent())
                .andExpect(content().json("{\"error\":\"NO_CONCERTS\"}"));
        assertThat(count("recap")).isZero();
    }

    @Test
    void aChoiceMustBeOneOfThePhotosCandidates() throws Exception {
        create(body(PHOTOS, "\"IMG_0003.jpg\":" + slotId("Future"), true)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").exists());
        assertThat(count("recap")).isZero();
    }

    @Test
    void badRequestsAndUnknownRecapsAnswerWithAnError() throws Exception {
        create("{\"choices\":{}}").andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").exists());
        create(body(String.join(",", Collections.nCopies(201, "{\"id\":\"1\"}")), "", true))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/recaps/nothere1").with(fan())).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Recap not found"));
    }

    @Test
    void onlyTheOwnerSeesARecapUntilTheyShareIt() throws Exception {
        String id = idOf(create(body(PHOTOS, "", true)).andReturn().getResponse().getContentAsString());
        String url = "/api/recaps/" + id;

        for (String stranger : List.of("guest-other", "demo-alex")) {
            mvc.perform(get(url).with(fan(stranger))).andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.error").value("Recap not found"));
            // Otherwise a stranger could share it themselves and then read it
            mvc.perform(post(url + "/events").with(fan(stranger)).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"type\":\"SHARE\"}")).andExpect(status().isNotFound());
        }
        mvc.perform(get(url + "/mine").with(fan("guest-other"))).andExpect(status().isNotFound());
        mvc.perform(get(url + "/mine").with(fan())).andExpect(jsonPath("$.mine").value(true));
        assertThat(count("recap_event")).isZero();

        sendEvent(id, "LINK_VISIT").andExpect(status().isNoContent());
        mvc.perform(get(url).with(fan("guest-other"))).andExpect(status().isNotFound());
        sendEvent(id, "SHARE").andExpect(status().isNoContent());
        mvc.perform(get(url).with(fan("guest-other"))).andExpect(status().isOk());
        mvc.perform(get(url + "/mine").with(fan("guest-other"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.mine").value(false));
    }

    @Test
    void eventsAreCounted() throws Exception {
        String id = idOf(create(body(PHOTOS, "", true)).andReturn().getResponse().getContentAsString());

        for (RecapEventType type : RecapEventType.values()) {
            sendEvent(id, type.name()).andExpect(status().isNoContent()).andExpect(content().string(""));
        }
        assertThat(jdbc.queryForList("select type from recap_event where recap_id = ? order by id", String.class, id))
                .containsExactly("SHARE", "LINK_VISIT", "TICKETS_CLICK", "PRESALE_SHOWN", "AFTERMOVIE_OPT_IN");

        sendEvent(id, "HACKED").andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").exists());
        mvc.perform(post("/api/recaps/" + id + "/events").with(fan()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        sendEvent("nothere1", "SHARE").andExpect(status().isNotFound());
        assertThat(count("recap_event")).isEqualTo(5);
    }

    @Test
    void crowdUsesSharedRecapsOnceThereAreEnough() throws Exception {
        for (int i = 0; i < 25; i++) {
            create(body(PHOTOS, "", true)).andExpect(status().isOk());   // 2 sets each
        }
        for (int i = 0; i < 25; i++) {
            create(body("{\"id\":\"1\",\"takenAt\":\"2026-07-10T21:00:00\"}", "", false)).andExpect(status().isOk());
        }
        create(body(PHOTOS, "\"IMG_0003.jpg\":" + slotId("JELEEL!"), true))
                .andExpect(jsonPath("$.crowd.yourSets").value(3))
                .andExpect(jsonPath("$.crowd.averageSets").value(2))
                .andExpect(jsonPath("$.crowd.percentile").value(100));
    }

    @Test
    void aTakenIdIsReplacedNotOverwritten() throws Exception {
        doReturn("aaaaaaaa", "aaaaaaaa", "bbbbbbbb").when(ids).next();
        String first = create(body(PHOTOS, "", true)).andReturn().getResponse().getContentAsString();

        create(body(PHOTOS, "", true)).andExpect(status().isOk()).andExpect(jsonPath("$.id").value("bbbbbbbb"));

        assertThat(recaps.findById("aaaaaaaa").orElseThrow().getPayload()).isEqualTo(first);
        assertThat(count("recap")).isEqualTo(2);
    }

    @Test
    void aFailedSaveLeavesNothingBehind() throws Exception {
        doThrow(new IllegalStateException("secret detail")).when(presences).saveAll(any());

        create(body(PHOTOS, "", true)).andExpect(status().isInternalServerError())
                .andExpect(content().json("{\"error\":\"Something went wrong\"}"));

        TABLES.forEach(table -> assertThat(count(table)).isZero());
    }

    @Test
    void anAnswerGivenLaterChangesTheSameRecap() throws Exception {
        String first = create(body(PHOTOS, "", true)).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String id = idOf(first);
        String answered = body(PHOTOS, "\"IMG_0003.jpg\":" + slotId("JELEEL!"), true);

        String updated = update(id, answered, fan()).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.createdAt").value(JsonPath.<String>read(first, "$.createdAt")))
                .andExpect(jsonPath("$.concerts[*].slot.artist").value(contains("Tyla", "JELEEL!", "Don Toliver")))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        mvc.perform(get("/api/recaps/" + id).with(fan())).andExpect(content().json(updated));
        assertThat(count("recap")).isEqualTo(1);
        assertThat(count("recap_concert")).isEqualTo(3);
        assertThat(count("recap_presence")).isEqualTo(6);

        update(id, body(PHOTOS, "", false), fan()).andExpect(status().isOk());
        assertThat(count("recap_concert") + count("recap_presence")).isZero();
    }

    @Test
    void theProfileListsTheFansOwnRecapsOnceEach() throws Exception {
        history(fan("demo-alex")).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));

        String first = createAs("demo-alex", body(PHOTOS, "", true));
        String second = createAs("demo-alex", body(PHOTOS, "", false));
        String shared = createAs("demo-maria", body(PHOTOS, "", true));
        mvc.perform(post("/api/recaps/" + idOf(shared) + "/events").with(fan("demo-maria"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"type\":\"SHARE\"}")).andExpect(status().isNoContent());
        jdbc.update("update recap set created_at = created_at - interval '1' day where id = ?", idOf(second));

        history(fan("demo-alex")).andExpect(jsonPath("$[*].recapId").value(contains(idOf(second), idOf(first))));
        history(fan("demo-maria")).andExpect(jsonPath("$[*].recapId").value(contains(idOf(shared))));
        history(fan()).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void theProfileFollowsAnAnswerAndHoldsNothingReadFromAPhoto() throws Exception {
        String first = create(body(PHOTOS, "", true)).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        history(fan()).andExpect(jsonPath("$[0].concerts[*].artist").value(contains("Tyla", "Don Toliver")));

        String updated = update(idOf(first), body(PHOTOS, "\"IMG_0003.jpg\":" + slotId("JELEEL!"), true), fan())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String history = history(fan()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].recapId").value(idOf(first)))
                .andExpect(jsonPath("$[0].earnedAt").value(JsonPath.<String>read(first, "$.createdAt")))
                .andExpect(jsonPath("$[0].year").value(2026))
                .andExpect(jsonPath("$[0].festival").value("Beach, Please!"))
                .andExpect(jsonPath("$[0].persona").value(JsonPath.<Object>read(updated, "$.persona")))
                .andExpect(jsonPath("$[0].concerts[*].artist").value(contains("Tyla", "JELEEL!", "Don Toliver")))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertThat(JsonPath.<Map<String, Object>>read(history, "$[0]").keySet())
                .containsExactlyInAnyOrder("recapId", "earnedAt", "year", "festival", "persona", "concerts", "card");
        assertThat(JsonPath.<Map<String, Object>>read(history, "$[0].concerts[0]").keySet())
                .containsExactlyInAnyOrder("artist", "stage", "startsAt", "minutes");
        assertThat(history).doesNotContain("IMG_", "photo", "43.96", "28.64", "T00:40");
    }

    static final String CARD = """
            {"name":"Electric Wolf","animal":"Wolf","from":"Late night 60% + Headliners 40%","nickname":0,
            "stats":[{"key":"lateNight","label":"Late night","value":60,"text":"60%"},
                     {"key":"headliners","label":"Headliners","value":40,"text":"40%"}],
            "rank":null,"raw":{"lateNight":0.6,"headliners":0.4}}""";

    @Test
    void theCardOfTheRecapIsKeptForItsOwner() throws Exception {
        String id = idOf(create(body(PHOTOS, "", false)).andReturn().getResponse().getContentAsString());
        history(fan()).andExpect(jsonPath("$[0].card").value(nullValue()));

        card(id, CARD, fan()).andExpect(status().isNoContent());
        String rerolled = CARD.replace("Electric Wolf", "Midnight Lion").replace("\"Wolf\"", "\"Lion\"")
                .replace("\"nickname\":0", "\"nickname\":1")
                .replace("\"rank\":null", "\"rank\":{\"tier\":\"Gold\",\"topPercent\":20}");
        card(id, rerolled, fan()).andExpect(status().isNoContent());
        update(id, body(PHOTOS, "", false), fan()).andExpect(status().isOk());

        history(fan()).andExpect(jsonPath("$.length()").value(1)).andExpect(content().json("[{\"card\":" + rerolled + "}]"))
                // What wasn't measured is missing, not null: the phone would draw a null as a stat
                .andExpect(jsonPath("$[0].card.raw.length()").value(2));
        // A friend with the link gets the recap, not the card
        mvc.perform(get("/api/recaps/" + id).with(fan())).andExpect(jsonPath("$.card").doesNotExist());
    }

    @Test
    void onlyTheOwnerSendsACardAndOnlyAValidOne() throws Exception {
        String id = idOf(create(body(PHOTOS, "", true)).andReturn().getResponse().getContentAsString());
        sendEvent(id, "SHARE").andExpect(status().isNoContent());

        card(id, CARD, fan("guest-other")).andExpect(status().isNotFound());
        for (String wrong : List.of(CARD.replace("\"Wolf\"", "\"Cat\""), CARD.replace("\"value\":60", "\"value\":101"),
                CARD.replace("\"rank\":null", "\"rank\":{\"tier\":\"Best\",\"topPercent\":1}"), CARD.replace("0.6", "1.6"), "{}")) {
            card(id, wrong, fan()).andExpect(status().isBadRequest());
        }
        history(fan()).andExpect(jsonPath("$[0].card").value(nullValue()));
    }

    private ResultActions card(String id, String card, RequestPostProcessor user) throws Exception {
        return mvc.perform(put("/api/recaps/" + id + "/card").with(user).contentType(MediaType.APPLICATION_JSON).content(card));
    }

    private ResultActions history(RequestPostProcessor user) throws Exception {
        return mvc.perform(get("/api/recaps/mine").with(user));
    }

    @Test
    void onlyTheOwnerChangesARecap() throws Exception {
        String id = idOf(create(body(PHOTOS, "", true)).andReturn().getResponse().getContentAsString());
        sendEvent(id, "SHARE").andExpect(status().isNoContent());

        update(id, body(PHOTOS, "", true), fan("guest-other")).andExpect(status().isNotFound());
        rank(id, "{\"lateNight\":0.5}", fan("guest-other")).andExpect(status().isNotFound());
        assertThat(count("recap_stats")).isZero();
    }

    @Test
    void percentilesNeedTenOtherRealFans() throws Exception {
        String mine = idOf(create(body(PHOTOS, "", true)).andReturn().getResponse().getContentAsString());
        for (int i = 0; i < 9; i++) {
            rankedFan("guest-" + i, i / 10.0);
        }
        // Another recap of a fan already counted
        rankedFan("guest-0", 0);
        rank(mine, "{\"lateNight\":0.85}", fan()).andExpect(status().isOk()).andExpect(jsonPath("$.lateNight").value(nullValue()));

        rankedFan("guest-9", 0.9);
        rank(mine, "{\"lateNight\":0.85,\"distance\":3}", fan()).andExpect(jsonPath("$.lateNight").value(90.0))
                .andExpect(jsonPath("$.distance").value(nullValue()))
                .andExpect(jsonPath("$.headliners").value(nullValue()));
        // Level with one of ten: half of it counts
        rank(mine, "{\"lateNight\":0.5}", fan()).andExpect(jsonPath("$.lateNight").value(55.0));
        rank(mine, "{\"lateNight\":1.5}", fan()).andExpect(status().isBadRequest());
    }

    @Test
    void statsThatAreNotSharedAreNeitherKeptNorRanked() throws Exception {
        for (int i = 0; i < 10; i++) {
            rankedFan("guest-" + i, 0);
        }
        String id = idOf(create(body(PHOTOS, "", false)).andReturn().getResponse().getContentAsString());
        rank(id, "{\"lateNight\":0.5}", fan()).andExpect(status().isOk()).andExpect(jsonPath("$.lateNight").value(nullValue()));
        assertThat(count("recap_stats")).isEqualTo(10);
    }

    @Test
    void theTwinIsTheRealFanWithMostSetsInCommon() throws Exception {
        String mine = idOf(create(body(PHOTOS, "", true)).andReturn().getResponse().getContentAsString());
        twin(mine, fan()).andExpect(status().isOk())
                .andExpect(jsonPath("$.compared").value(0)).andExpect(jsonPath("$.nearest").value(nullValue()));

        // Two of my recaps are still me
        create(body(PHOTOS, "", true));
        String tyla = """
                {"id":"a","takenAt":"2026-07-08T21:00:00","lat":43.96347,"lng":28.64341}""";
        createAs("guest-private", body(PHOTOS, "", false));
        createAs("guest-close", body(PHOTOS, "", true));
        jdbc.update("update recap set created_at = '2026-07-13 10:00:00' where account_id = 'guest-close'");
        createAs("guest-close", body(tyla, "", true));
        twin(mine, fan()).andExpect(jsonPath("$.compared").value(1))
                .andExpect(jsonPath("$.nearest.sharedSets").value(1))
                .andExpect(jsonPath("$.nearest.overlap").value(0.5));

        createAs("guest-twin", body(PHOTOS, "", true));
        twin(mine, fan()).andExpect(jsonPath("$.compared").value(2))
                .andExpect(jsonPath("$.nearest.overlap").value(1.0))
                .andExpect(jsonPath("$.nearest.anonId").value(matchesPattern("#\\d{5}")));
        twin(mine, fan("guest-twin")).andExpect(status().isNotFound());
    }

    @Test
    void aWaveReachesTheTwinOnce() throws Exception {
        String mine = idOf(create(body(PHOTOS, "", true)).andReturn().getResponse().getContentAsString());
        String theirs = idOf(createAs("guest-twin", body(PHOTOS, "", true)));
        String found = twin(mine, fan()).andExpect(jsonPath("$.waves").value(0))
                .andExpect(jsonPath("$.nearest.waved").value(false))
                .andReturn().getResponse().getContentAsString();

        wave(mine, fan(), "#00000").andExpect(status().isConflict());
        wave(mine, fan("guest-twin"), "#00000").andExpect(status().isNotFound());
        wave(mine, fan(), JsonPath.read(found, "$.nearest.anonId")).andExpect(status().isNoContent());
        wave(mine, fan(), JsonPath.read(found, "$.nearest.anonId")).andExpect(status().isNoContent());

        assertThat(count("twin_wave")).isEqualTo(1);
        twin(mine, fan()).andExpect(jsonPath("$.nearest.waved").value(true)).andExpect(jsonPath("$.nearest.wavedBack").value(false));
        String seen = twin(theirs, fan("guest-twin")).andExpect(jsonPath("$.waves").value(1))
                .andExpect(jsonPath("$.nearest.wavedBack").value(true))
                .andReturn().getResponse().getContentAsString();
        assertThat(seen).doesNotContain("guest-test", mine);
    }

    @Test
    void whenTheTwinSaysYesBothSeeWhereToFindEachOther() throws Exception {
        profile(fan(), "{\"instagram\":\"@Me.Here\"}");
        profile(fan("guest-twin"), "{\"tiktok\":\"twin_tok\"}");
        String mine = idOf(create(body(PHOTOS, "", true)).andReturn().getResponse().getContentAsString());
        String theirs = idOf(createAs("guest-twin", body(PHOTOS, "", true)));
        wave(mine, fan(), anonIdOf(mine, fan())).andExpect(status().isNoContent());

        // Asked, not told
        twin(mine, fan()).andExpect(jsonPath("$.nearest.connected").value(false)).andExpect(jsonPath("$.nearest.contact").value(nullValue()));
        String inbox = inbox(fan("guest-twin")).andExpect(jsonPath("$.requests.length()").value(1))
                .andExpect(jsonPath("$.connections.length()").value(0)).andReturn().getResponse().getContentAsString();
        assertThat(inbox).doesNotContain("guest-test", "me.here");

        Integer id = JsonPath.read(inbox, "$.requests[0].id");
        answer(fan(), id, true).andExpect(status().isNotFound());   // not theirs to answer
        answer(fan("guest-twin"), id, true).andExpect(status().isOk())
                .andExpect(jsonPath("$.requests.length()").value(0))
                .andExpect(jsonPath("$.connections[0].contact.instagram").value("me.here"));
        twin(mine, fan()).andExpect(jsonPath("$.nearest.connected").value(true))
                .andExpect(jsonPath("$.nearest.contact.tiktok").value("twin_tok"))
                .andExpect(jsonPath("$.nearest.contact.instagram").value(nullValue()));
        twin(theirs, fan("guest-twin")).andExpect(jsonPath("$.nearest.contact.instagram").value("me.here"));
    }

    @Test
    void wavingBackIsAYesAndANoStaysPrivate() throws Exception {
        String mine = idOf(create(body(PHOTOS, "", true)).andReturn().getResponse().getContentAsString());
        String theirs = idOf(createAs("guest-twin", body(PHOTOS, "", true)));
        wave(mine, fan(), anonIdOf(mine, fan())).andExpect(status().isNoContent());
        wave(theirs, fan("guest-twin"), anonIdOf(theirs, fan("guest-twin"))).andExpect(status().isNoContent());
        twin(mine, fan()).andExpect(jsonPath("$.nearest.connected").value(true));
        inbox(fan()).andExpect(jsonPath("$.requests.length()").value(0)).andExpect(jsonPath("$.connections.length()").value(1));

        String third = idOf(createAs("guest-third", body(PHOTOS, "", true)));
        wave(third, fan("guest-third"), anonIdOf(third, fan("guest-third"))).andExpect(status().isNoContent());
        String asked = inbox(fan()).andReturn().getResponse().getContentAsString();
        if (JsonPath.<Integer>read(asked, "$.requests.length()") == 0) {
            asked = inbox(fan("guest-twin")).andReturn().getResponse().getContentAsString();
            answer(fan("guest-twin"), JsonPath.read(asked, "$.requests[0].id"), false).andExpect(jsonPath("$.requests.length()").value(0))
                    .andExpect(jsonPath("$.connections.length()").value(1));
        } else {
            answer(fan(), JsonPath.read(asked, "$.requests[0].id"), false).andExpect(jsonPath("$.requests.length()").value(0))
                    .andExpect(jsonPath("$.connections.length()").value(1));
        }
        twin(third, fan("guest-third")).andExpect(jsonPath("$.nearest.connected").value(false));
    }

    private String anonIdOf(String id, RequestPostProcessor user) throws Exception {
        return JsonPath.read(twin(id, user).andReturn().getResponse().getContentAsString(), "$.nearest.anonId");
    }

    private ResultActions inbox(RequestPostProcessor user) throws Exception {
        return mvc.perform(get("/api/twins/inbox").with(user));
    }

    private ResultActions answer(RequestPostProcessor user, Integer id, boolean accept) throws Exception {
        return mvc.perform(post("/api/twins/inbox/" + id).with(user).contentType(MediaType.APPLICATION_JSON)
                .content("{\"accept\":" + accept + "}"));
    }

    private void profile(RequestPostProcessor user, String json) throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/profile/me").with(user)
                .contentType(MediaType.APPLICATION_JSON).content(json)).andExpect(status().isOk());
    }

    private ResultActions wave(String id, RequestPostProcessor user, String anonId) throws Exception {
        return mvc.perform(post("/api/recaps/" + id + "/twin/wave").with(user).contentType(MediaType.APPLICATION_JSON)
                .content("{\"anonId\":\"" + anonId + "\"}"));
    }

    @Test
    void aFanWhoSharesNothingIsNotCompared() throws Exception {
        createAs("guest-other", body(PHOTOS, "", true));
        String mine = idOf(create(body(PHOTOS, "", false)).andReturn().getResponse().getContentAsString());
        twin(mine, fan()).andExpect(jsonPath("$.compared").value(nullValue())).andExpect(jsonPath("$.nearest").value(nullValue()));
    }

    private ResultActions twin(String id, RequestPostProcessor user) throws Exception {
        return mvc.perform(get("/api/recaps/" + id + "/twin").with(user));
    }

    private String createAs(String user, String body) throws Exception {
        return mvc.perform(post("/api/recaps").with(fan(user)).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private void rankedFan(String user, double lateNight) throws Exception {
        String recap = mvc.perform(post("/api/recaps").with(fan(user)).contentType(MediaType.APPLICATION_JSON)
                .content(body(PHOTOS, "", true))).andReturn().getResponse().getContentAsString();
        rank(idOf(recap), "{\"lateNight\":" + lateNight + "}", fan(user)).andExpect(status().isOk());
    }

    private ResultActions update(String id, String body, RequestPostProcessor user) throws Exception {
        return mvc.perform(put("/api/recaps/" + id).with(user).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions rank(String id, String stats, RequestPostProcessor user) throws Exception {
        return mvc.perform(put("/api/recaps/" + id + "/stats").with(user).contentType(MediaType.APPLICATION_JSON).content(stats));
    }

    @Test
    void importingANewProgramKeepsOldRecaps() throws Exception {
        String created = create(body(PHOTOS, "", true)).andReturn().getResponse().getContentAsString();
        cleanProgram();

        mvc.perform(get("/api/recaps/" + idOf(created)).with(fan())).andExpect(status().isOk())
                .andExpect(content().json(created));
    }

    private void cleanProgram() throws IOException {
        importer.replace(new ClassPathResource("data/stages.csv").getContentAsByteArray(),
                new ClassPathResource("data/slots.csv").getContentAsByteArray());
    }

    private ResultActions create(String body) throws Exception {
        return mvc.perform(post("/api/recaps").with(fan()).header("User-Agent", "TestPhone")
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions sendEvent(String id, String type) throws Exception {
        return mvc.perform(post("/api/recaps/" + id + "/events").with(fan()).header("User-Agent", "TestPhone")
                .contentType(MediaType.APPLICATION_JSON).content("{\"type\":\"" + type + "\"}"));
    }

    private static String body(String photos, String choices, boolean shareStats) {
        return "{\"photos\":[" + photos + "],\"choices\":{" + choices + "},\"shareStats\":" + shareStats + "}";
    }

    private static String idOf(String recap) {
        return JsonPath.read(recap, "$.id");
    }

    private long slotId(String artist) {
        return jdbc.queryForObject("select min(id) from slot where artist = ?", Long.class, artist);
    }

    private int count(String table) {
        return jdbc.queryForObject("select count(*) from " + table, Integer.class);
    }
}
