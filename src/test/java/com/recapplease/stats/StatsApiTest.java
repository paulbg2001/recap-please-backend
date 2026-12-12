package com.recapplease.stats;

import static com.recapplease.auth.TestUsers.organizer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.recapplease.auth.TestUsers;
import com.recapplease.lineup.ProgramImporter;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Recaps are made through the real API, on two stages, two hours and a sponsor zone inside the South stage. */
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:stats-test;DB_CLOSE_DELAY=-1",
    "app.views-per-share=7",
})
@ActiveProfiles("h2")
@AutoConfigureMockMvc
class StatsApiTest {

    static final List<String> TABLES =
            List.of("recap", "recap_concert", "recap_presence", "recap_event", "slot", "stage");
    static final String SOUTH = "\"lat\":43.94,\"lng\":28.62";
    static final String NORTH = "\"lat\":43.95,\"lng\":28.63";
    static final Duration MAX_RESPONSE = Duration.ofMillis(300);

    @Autowired
    MockMvc mvc;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    JsonMapper json;
    @Autowired
    ProgramImporter importer;

    @BeforeEach
    void cleanStart() {
        TABLES.forEach(table -> jdbc.update("delete from " + table));
        // Neither stages nor sets are in alphabetical or chronological order
        importProgram("""
                South,STAGE,43.94,28.62,100,
                Lounge,SPONSOR_ZONE,43.94,28.62,100,Acme
                North,STAGE,43.95,28.63,100,
                """, """
                Late,North,2026-07-08T23:00:00,2026-07-09T00:00:00,
                Middle,South,2026-07-08T22:30:00,2026-07-08T23:30:00,abc
                Early,North,2026-07-08T22:00:00,2026-07-08T22:40:00,
                """);
    }

    @ParameterizedTest
    @ValueSource(strings = {"concerts", "heatmap", "reach"})
    void needsAnOrganizer(String stat) throws Exception {
        mvc.perform(get("/api/admin/stats/" + stat)).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").isNotEmpty());
        mvc.perform(get("/api/admin/stats/" + stat).with(TestUsers.fan()))
                .andExpect(status().isForbidden());
        stats(stat);
    }

    @Test
    void nineFansAreHiddenAndTenAreCounted() throws Exception {
        for (int i = 0; i < 9; i++) {
            fan(true, photo("22:45", SOUTH), photo("23:25", SOUTH));
        }
        // Not fans of the statistics, although they were there
        for (int i = 0; i < 3; i++) {
            fan(false, photo("22:45", SOUTH), photo("23:25", SOUTH));
        }
        assertThat(concert("Middle").get("fans").isNull()).isTrue();
        assertThat(concert("Middle").get("avgMinutes").isNull()).isTrue();
        assertThat(heatmapRow(0)).containsOnlyNulls();

        fan(true, photo("22:50", SOUTH), photo("22:51", SOUTH), photo("22:52", SOUTH));
        JsonNode middle = concert("Middle");
        assertThat(middle.get("fans").asInt()).isEqualTo(10);
        // Nine fans with 40 minutes, one with the minimum of 20
        assertThat(middle.get("avgMinutes").asInt()).isEqualTo(38);
        assertThat(middle.get("rating").isNull()).isTrue();
        assertThat(middle.get("ratings").asInt()).isZero();
        assertThat(heatmapRow(0)).containsExactly(null, 10, null, null);
    }

    @Test
    void concertsAreSortedByFansWithHiddenOnesInProgramOrder() throws Exception {
        for (int i = 0; i < 11; i++) {
            fan(true, photo("23:40", NORTH));
        }
        for (int i = 0; i < 9; i++) {
            fan(true, photo("22:45", SOUTH));
        }
        // Middle has more fans than Early, but that must stay hidden
        stats("concerts").andExpect(jsonPath("$[*].slot.artist").value(contains("Late", "Early", "Middle")))
                .andExpect(jsonPath("$[*].fans").value(contains(11, null, null)));

        fan(true, photo("22:45", SOUTH));
        stats("concerts").andExpect(jsonPath("$[*].slot.artist").value(contains("Late", "Middle", "Early")))
                .andExpect(jsonPath("$[*].fans").value(contains(11, 10, null)));
    }

    @Test
    void heatmapCountsDistinctFansPerStageAndInterval() throws Exception {
        for (int i = 0; i < 10; i++) {
            // Twice in the same interval, then exactly at the start of the next one, then at the other stage
            fan(true, photo("22:31", SOUTH), photo("22:59", SOUTH), photo("23:00", SOUTH), photo("23:40", NORTH));
        }
        fan(true, photo("22:35", SOUTH));
        // Before the program starts: at the concert, but in no interval
        for (int i = 0; i < 10; i++) {
            fan(true, photo("21:50", NORTH));
        }
        for (int i = 0; i < 10; i++) {
            fan(false, photo("22:05", NORTH), photo("22:35", SOUTH));
        }

        stats("heatmap").andExpect(content().json("""
                {
                  "stages": ["South", "North"],
                  "times": ["2026-07-08T22:00:00", "2026-07-08T22:30:00",
                            "2026-07-08T23:00:00", "2026-07-08T23:30:00"],
                  "values": [[null, 11, 10, null], [null, null, null, 10]]
                }""", JsonCompareMode.STRICT));
        assertThat(concert("Early").get("fans").asInt()).isEqualTo(10);
    }

    @Test
    void reachCountsRecapsAndEventsByType() throws Exception {
        String first = fan(true, photo("22:45", SOUTH));
        String second = fan(true, photo("22:45", SOUTH));
        String unshared = fan(false, photo("22:45", SOUTH));
        events(first, "SHARE", "SHARE", "LINK_VISIT", "LINK_VISIT", "LINK_VISIT", "LINK_VISIT", "TICKETS_CLICK");
        events(second, "SHARE", "PRESALE_SHOWN", "PRESALE_SHOWN", "AFTERMOVIE_OPT_IN", "AFTERMOVIE_OPT_IN",
                "AFTERMOVIE_OPT_IN", "AFTERMOVIE_OPT_IN", "AFTERMOVIE_OPT_IN");
        events(unshared, "SHARE", "LINK_VISIT", "TICKETS_CLICK", "PRESALE_SHOWN", "AFTERMOVIE_OPT_IN");

        stats("reach").andExpect(content().json("""
                {"recaps": 2, "shares": 3, "linkVisits": 4, "ticketClicks": 1, "estimatedViews": 21,
                 "presaleShown": 2, "presaleUsed": 0, "aftermovieOptIns": 5}""", JsonCompareMode.STRICT));
    }

    @Test
    void personasAreHiddenBelowTenRecapsInAllOrOfOneKind() throws Exception {
        personas().andExpect(content().json("{\"personas\": null}", JsonCompareMode.STRICT));
        personaRecaps(9, "NIGHT_OWL");
        personas().andExpect(content().json("{\"personas\": null}", JsonCompareMode.STRICT));

        // 18 in all, 9 of each: no percentage yet
        personaRecaps(9, "EXPLORER");
        personas().andExpect(jsonPath("$.personas[*].percent").value(contains(null, null, null, null, null)));

        personaRecaps(21, "NIGHT_OWL");
        personaRecaps(1, "EXPLORER");
        // Strict: no ids, accounts, counts or totals
        personas().andExpect(content().json("""
                {"personas": [{"key": "NIGHT_OWL", "percent": 75}, {"key": "STAGE_HOPPER", "percent": null},
                              {"key": "STAGE_LOYALIST", "percent": null}, {"key": "FRONT_ROW", "percent": null},
                              {"key": "EXPLORER", "percent": 25}]}""", JsonCompareMode.STRICT));
    }

    @Test
    void personasLeaveOutSimulatedAndUnsharedRecaps() throws Exception {
        fullProgram();
        mvc.perform(post("/api/admin/simulate?fans=100&seed=42").with(organizer())).andExpect(status().isOk());
        personas().andExpect(content().json("{\"personas\": null}", JsonCompareMode.STRICT));

        personaRecaps(10, "FRONT_ROW");
        jdbc.update("update recap set share_stats = false where simulated = false");
        personas().andExpect(content().json("{\"personas\": null}", JsonCompareMode.STRICT));

        jdbc.update("update recap set share_stats = true where simulated = false");
        personas().andExpect(jsonPath("$.personas[3].key").value("FRONT_ROW"))
                .andExpect(jsonPath("$.personas[3].percent").value(100));
    }

    @Test
    void emptyProgramAndNoRecaps() throws Exception {
        jdbc.update("delete from slot");
        stats("concerts").andExpect(content().json("[]", JsonCompareMode.STRICT));
        stats("heatmap").andExpect(content().json("""
                {"stages": ["South", "North"], "times": [], "values": [[], []]}""", JsonCompareMode.STRICT));

        jdbc.update("delete from stage");
        stats("heatmap").andExpect(content().json("""
                {"stages": [], "times": [], "values": []}""", JsonCompareMode.STRICT));
        stats("reach").andExpect(content().json("""
                {"recaps": 0, "shares": 0, "linkVisits": 0, "ticketClicks": 0, "estimatedViews": 0,
                 "presaleShown": 0, "presaleUsed": 0, "aftermovieOptIns": 0}""", JsonCompareMode.STRICT));
    }

    @Test
    void hiddenValuesArePresentAsNull() throws Exception {
        long slotId = jdbc.queryForObject("select id from slot where artist = 'Middle'", Long.class);
        jdbc.update("delete from slot where artist <> 'Middle'");
        stats("concerts").andExpect(content().json("""
                [{"slot": {"id": %d, "artist": "Middle", "stage": "South", "startsAt": "2026-07-08T22:30:00",
                           "endsAt": "2026-07-08T23:30:00", "spotifyArtistId": "abc"},
                  "fans": null, "avgMinutes": null, "rating": null, "ratings": 0}]""".formatted(slotId),
                JsonCompareMode.STRICT));
    }

    @Test
    void simulatedFansCountAndAnswersAreFast() throws Exception {
        fullProgram();
        mvc.perform(post("/api/admin/simulate?fans=300&seed=42").with(organizer()))
                .andExpect(status().isOk());

        stats("reach").andExpect(jsonPath("$.recaps").value(300))
                .andExpect(jsonPath("$.shares").value(count("recap_event where type = 'SHARE'")));
        JsonNode concerts = body("concerts");
        assertThat(concerts.size()).isEqualTo(90);
        for (JsonNode stat : concerts) {
            int fans = count("recap_concert where slot_id = " + stat.get("slot").get("id").asLong());
            assertThat(stat.get("fans").isNull() ? null : (Integer) stat.get("fans").asInt())
                    .isEqualTo(fans < 10 ? null : (Integer) fans);
        }
        assertThat(concerts.get(0).get("fans").asInt()).isGreaterThanOrEqualTo(10);
        assertThat(heatmapRow(0)).anySatisfy(fans -> assertThat(fans).isNotNull());

        for (String stat : List.of("concerts", "heatmap", "reach")) {
            assertThat(fastestOf(20, stat)).as(stat).isLessThan(MAX_RESPONSE);
        }

        jdbc.update("update recap set share_stats = false");
        stats("reach").andExpect(jsonPath("$.recaps").value(0)).andExpect(jsonPath("$.shares").value(0));
        assertThat(body("concerts")).allSatisfy(stat -> assertThat(stat.get("fans").isNull()).isTrue());
        assertThat(heatmapRow(0)).containsOnlyNulls();
    }

    /** The best of several tries: a busy machine slows some of them, a slow query slows them all. */
    private Duration fastestOf(int tries, String stat) throws Exception {
        long fastest = Long.MAX_VALUE;
        for (int i = 0; i < tries; i++) {
            long start = System.nanoTime();
            stats(stat);
            fastest = Math.min(fastest, System.nanoTime() - start);
        }
        return Duration.ofNanos(fastest);
    }

    /** The size of a real edition: 5 nights, 3 stages, 6 sets a night on each. */
    private void fullProgram() {
        StringBuilder slots = new StringBuilder();
        for (int night = 0; night < 5; night++) {
            for (String stage : List.of("South", "North", "West")) {
                for (int set = 0; set < 6; set++) {
                    LocalDateTime start = LocalDateTime.of(2026, 7, 8 + night, 19, 0).plusMinutes(80L * set);
                    slots.append("%s %d-%d,%s,%s,%s,%n".formatted(stage, night, set, stage, start,
                            start.plusMinutes(set == 2 ? 80 : 50)));
                }
            }
        }
        importProgram("""
                South,STAGE,43.94,28.62,100,
                North,STAGE,43.95,28.63,100,
                West,STAGE,43.96,28.61,100,
                Lounge,SPONSOR_ZONE,43.94,28.62,100,Acme
                """, slots.toString());
    }

    private void importProgram(String stages, String slots) {
        importer.replace(("name,type,lat,lng,radiusMeters,sponsor\n" + stages).getBytes(StandardCharsets.UTF_8),
                ("artist,stage,startsAt,endsAt,spotifyArtistId\n" + slots).getBytes(StandardCharsets.UTF_8));
    }

    private static String photo(String time, String place) {
        return "{\"id\":\"%s\",\"takenAt\":\"2026-07-08T%s:00\",%s}".formatted(time, time, place);
    }

    /** Returns the id of the fan's recap. */
    private String fan(boolean shareStats, String... photos) throws Exception {
        String recap = mvc.perform(post("/api/recaps").with(TestUsers.fan()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"photos\":[%s],\"choices\":{},\"shareStats\":%s}"
                        .formatted(String.join(",", photos), shareStats)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(recap, "$.id");
    }

    /** Real recaps, with their persona changed afterwards. */
    private void personaRecaps(int count, String persona) throws Exception {
        for (int i = 0; i < count; i++) {
            jdbc.update("update recap set persona = ? where id = ?", persona, fan(true, photo("22:45", SOUTH)));
        }
    }

    private ResultActions personas() throws Exception {
        return mvc.perform(get("/api/stats/personas").with(TestUsers.fan())).andExpect(status().isOk());
    }

    private void events(String recapId, String... types) throws Exception {
        for (String type : types) {
            mvc.perform(post("/api/recaps/" + recapId + "/events").with(TestUsers.fan()).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"type\":\"" + type + "\"}")).andExpect(status().isNoContent());
        }
    }

    private ResultActions stats(String stat) throws Exception {
        return mvc.perform(get("/api/admin/stats/" + stat).with(organizer()))
                .andExpect(status().isOk());
    }

    private JsonNode body(String stat) throws Exception {
        return json.readTree(stats(stat).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private JsonNode concert(String artist) throws Exception {
        for (JsonNode stat : body("concerts")) {
            if (stat.get("slot").get("artist").asString().equals(artist)) {
                return stat;
            }
        }
        throw new AssertionError("No set by " + artist);
    }

    private List<Integer> heatmapRow(int stage) throws Exception {
        List<Integer> row = new ArrayList<>();
        body("heatmap").get("values").get(stage).forEach(v -> row.add(v.isNull() ? null : v.asInt()));
        return row;
    }

    private int count(String what) {
        return jdbc.queryForObject("select count(*) from " + what, Integer.class);
    }
}
