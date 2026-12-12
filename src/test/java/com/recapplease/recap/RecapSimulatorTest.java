package com.recapplease.recap;

import static com.recapplease.auth.TestUsers.fan;
import static com.recapplease.auth.TestUsers.organizer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.recapplease.lineup.FestivalProperties;
import com.recapplease.lineup.ProgramImporter;
import com.recapplease.matching.PhotoPoint;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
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
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/** Runs on a program the size of a real edition: 5 nights, 3 stages, 18 sets a night, 2 sponsor zones. */
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:simulator-test;DB_CLOSE_DELAY=-1",
})
@ActiveProfiles("h2")
@AutoConfigureMockMvc
class RecapSimulatorTest {

    static final List<String> TABLES = List.of("recap", "recap_concert", "recap_presence", "recap_event");

    @Autowired
    MockMvc mvc;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    JsonMapper json;
    @Autowired
    ProgramImporter importer;
    @Autowired
    RecapService service;
    @Autowired
    RecapRepository recaps;
    @Autowired
    FestivalProperties festival;
    @MockitoSpyBean
    RecapEventRepository events;
    @MockitoSpyBean
    RecapIds ids;

    @BeforeEach
    void cleanStart() {
        TABLES.forEach(table -> jdbc.update("delete from " + table));
        // The lounge is inside the Main Stage's radius, the bar is away from everything
        importer.replace("""
                name,type,lat,lng,radiusMeters,sponsor
                Main Stage,STAGE,43.9505,28.6365,120,
                Beach Stage,STAGE,43.9483,28.6385,100,
                Club Stage,STAGE,43.9520,28.6340,80,
                Lounge,SPONSOR_ZONE,43.9508,28.6368,40,Acme
                Bar,SPONSOR_ZONE,43.9465,28.6400,30,Fizz
                """.getBytes(StandardCharsets.UTF_8), slotsCsv().getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void simulatedRecapsLookLikeAFestival() throws Exception {
        simulate(300, 42).andExpect(status().isOk()).andExpect(jsonPath("$.created").value(300));

        assertThat(count("recap where simulated = true and share_stats = true")).isEqualTo(300);
        assertThat(jdbc.queryForObject("select avg(cast(sets as double precision)) from recap", Double.class))
                .isBetween(8.0, 10.0);
        // The ten longest sets (two a night) are the ten most seen
        assertThat(jdbc.queryForList("select s.artist from recap_concert c join slot s on s.id = c.slot_id "
                + "group by s.artist order by count(*) desc limit 10", String.class))
                .allSatisfy(artist -> assertThat(artist).startsWith("Headliner"));
        // Evening peak, with a tail after midnight
        int evening = photosBetween(21, 23);
        int lateNight = photosBetween(2, 4);
        assertThat(evening).isGreaterThan(photosBetween(18, 20)).isGreaterThan(lateNight);
        assertThat(lateNight).isPositive();
    }

    @Test
    void fansFollowTheRequestedDistributions() {
        int fans = 3000;
        RecapService.Program program = service.program();
        SimulatedFans generator = new SimulatedFans(program.slots(), program.sponsorZones(), festival);
        List<SimulatedFans.Fan> all = IntStream.range(0, fans).mapToObj(i -> generator.fan(7, i)).toList();

        List<Long> nights = all.stream().map(f -> f.request().photos().stream()
                .map(p -> festival.nightOf(p.takenAt())).distinct().count()).toList();
        assertThat(nights).allSatisfy(n -> assertThat(n).isBetween(1L, 5L)).contains(1L, 5L);
        assertThat(nights.stream().filter(n -> n == 2 || n == 3).count()).isGreaterThan(fans / 2);

        List<PhotoPoint> photos = all.stream().filter(f -> f.zoneVisits() == 0)
                .flatMap(f -> f.request().photos().stream()).toList();
        assertThat(share(photos.stream().filter(p -> p.lat() != null).count(), photos.size()))
                .isCloseTo(.80, within(.02));
        assertThat(all).allSatisfy(f -> assertThat(f.request().photos())
                .hasSizeBetween(1, PhotoPoint.MAX_PER_REQUEST));

        assertThat(share(all.stream().filter(f -> f.zoneVisits() > 0).count(), fans)).isCloseTo(.10, within(.02));
        // Every visitor goes through both zones
        assertThat(all).extracting(SimulatedFans.Fan::zoneVisits).containsOnly(0, 2);

        long shares = all.stream().filter(f -> has(f, RecapEventType.SHARE)).count();
        assertThat(share(shares, fans)).isCloseTo(.40, within(.03));
        assertThat(share(all.stream().filter(f -> has(f, RecapEventType.LINK_VISIT)).count(), shares))
                .isCloseTo(.30, within(.05));
        long visits = all.stream().mapToLong(f -> countOf(f, RecapEventType.LINK_VISIT)).sum();
        long clicks = all.stream().mapToLong(f -> countOf(f, RecapEventType.TICKETS_CLICK)).sum();
        assertThat(share(clicks, visits)).isCloseTo(.15, within(.05));
    }

    @Test
    void theSameSeedGivesTheSameDataWhateverElseIsSaved() throws Exception {
        simulate(40, 42).andExpect(status().isOk());
        List<String> first = simulatedData();
        deleteSimulated(40);

        simulate(40, 43).andExpect(status().isOk());
        assertThat(simulatedData()).isNotEqualTo(first);
        deleteSimulated(40);

        for (int i = 0; i < 25; i++) {
            createReal();
        }
        simulate(40, 42).andExpect(status().isOk());
        assertThat(simulatedData()).isEqualTo(first);
    }

    @Test
    void aSimulatedRecapIsWhatTheApiAnswersForTheSamePhotos() throws Exception {
        simulate(5, 42).andExpect(status().isOk());
        RecapService.Program program = service.program();
        SimulatedFans generator = new SimulatedFans(program.slots(), program.sponsorZones(), festival);

        for (int i = 0; i < 5; i++) {
            String real = postRecap(json.writeValueAsString(generator.fan(42, i).request()));
            String simulated = payload(SimulatedFans.id(42, i, 0));
            assertThat(withoutIdTimeAndCrowd(simulated)).isEqualTo(withoutIdTimeAndCrowd(real));
        }
        assertThat(count("recap where simulated = true")).isEqualTo(5);
        assertThat(count("recap where simulated = false")).isEqualTo(5);
    }

    @Test
    void zoneVisitsArePresencesAndNeverConcerts() throws Exception {
        simulate(300, 42).andExpect(status().isOk());

        for (String zone : List.of("Lounge", "Bar")) {
            assertThat(jdbc.queryForObject("select count(distinct p.recap_id) from recap_presence p "
                    + "join stage s on s.id = p.stage_id where s.name = ?", Integer.class, zone)).isPositive();
            assertThat(count("recap where payload like '%" + zone + "%'")).isZero();
        }

        // Without the zone photos, the fans have the same concerts
        RecapService.Program program = service.program();
        SimulatedFans withZones = new SimulatedFans(program.slots(), program.sponsorZones(), festival);
        SimulatedFans withoutZones = new SimulatedFans(program.slots(), List.of(), festival);
        int visitors = 0;
        for (int i = 0; i < 300; i++) {
            SimulatedFans.Fan fan = withZones.fan(42, i);
            if (fan.zoneVisits() > 0) {
                visitors++;
                assertThat(concertsOf(fan)).isEqualTo(concertsOf(withoutZones.fan(42, i)));
            }
        }
        assertThat(visitors).isPositive();
    }

    @Test
    void deleteRemovesOnlySimulatedData() throws Exception {
        createReal();
        String realId = jdbc.queryForObject("select id from recap", String.class);
        mvc.perform(post("/api/recaps/" + realId + "/events").with(fan()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"type\":\"SHARE\"}")).andExpect(status().isNoContent());
        List<Integer> before = TABLES.stream().map(this::count).toList();
        assertThat(before).allSatisfy(rows -> assertThat(rows).isPositive());

        simulate(30, 42).andExpect(status().isOk());
        assertThat(TABLES.stream().map(this::count).toList()).isNotEqualTo(before);
        deleteSimulated(30);

        assertThat(TABLES.stream().map(this::count).toList()).isEqualTo(before);
        assertThat(payload(realId)).contains(realId);
        deleteSimulated(0);
    }

    @Test
    void aRealRecapWithTheSameIdIsKept() throws Exception {
        String wanted = SimulatedFans.id(42, 1, 0);
        doReturn(wanted).when(ids).next();
        createReal();
        String real = payload(wanted);

        simulate(3, 42).andExpect(status().isOk());

        assertThat(payload(wanted)).isEqualTo(real);
        assertThat(payload(SimulatedFans.id(42, 1, 1))).isNotEmpty();
    }

    @Test
    void aFailureHalfwayLeavesNothingBehind() throws Exception {
        doThrow(new IllegalStateException("database down")).when(events).saveAll(any());

        simulate(10, 42).andExpect(status().isInternalServerError());

        TABLES.forEach(table -> assertThat(count(table)).isZero());
    }

    @Test
    void aSeedIsSimulatedOnce() throws Exception {
        simulate(3, 42).andExpect(status().isOk());
        simulate(3, 42).andExpect(status().isConflict()).andExpect(jsonPath("$.error").exists());
        simulate(3, 43).andExpect(status().isOk());

        assertThat(count("recap")).isEqualTo(6);
    }

    @ParameterizedTest
    @ValueSource(strings = {"fans=0", "fans=-1", "fans=1001", "fans=many", "fans=3&seed=x"})
    void invalidParametersAreRejected(String query) throws Exception {
        mvc.perform(admin(post("/api/admin/simulate?" + query))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").exists());
        assertThat(count("recap")).isZero();
    }

    @Test
    void onlyOrganizersMaySimulate() throws Exception {
        mvc.perform(post("/api/admin/simulate?fans=3")).andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/admin/simulate")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/admin/simulate?fans=3").with(fan())).andExpect(status().isForbidden());
        mvc.perform(delete("/api/admin/simulate").with(fan())).andExpect(status().isForbidden());
        assertThat(count("recap")).isZero();
    }

    /** Every night: two 100-minute headliners on Main and shorter sets around them, until 05:00. */
    private static String slotsCsv() {
        StringBuilder csv = new StringBuilder("artist,stage,startsAt,endsAt,spotifyArtistId\n");
        for (int night = 1; night <= 5; night++) {
            LocalDateTime day = LocalDateTime.of(2026, 7, 7 + night, 0, 0);
            set(csv, "Headliner " + night + "a", "Main Stage", day.plusMinutes(21 * 60 + 30), 100);
            set(csv, "Headliner " + night + "b", "Main Stage", day.plusMinutes(23 * 60 + 30), 100);
            set(csv, "Opener " + night + "a", "Main Stage", day.plusHours(19), 45);
            set(csv, "Opener " + night + "b", "Main Stage", day.plusHours(20), 60);
            set(csv, "Closer " + night, "Main Stage", day.plusMinutes(25 * 60 + 30), 60);
            for (int i = 0; i < 7; i++) {
                set(csv, "Beach " + night + i, "Beach Stage", day.plusHours(18 + i), 50);
            }
            for (int i = 0; i < 6; i++) {
                set(csv, "Club " + night + i, "Club Stage", day.plusHours(23 + i), 60);
            }
        }
        return csv.toString();
    }

    private static void set(StringBuilder csv, String artist, String stage, LocalDateTime startsAt, int minutes) {
        csv.append(String.join(",", artist, stage, startsAt.toString(), startsAt.plusMinutes(minutes).toString(), ""))
                .append('\n');
    }

    private ResultActions simulate(int fans, long seed) throws Exception {
        return mvc.perform(admin(post("/api/admin/simulate?fans=" + fans + "&seed=" + seed)));
    }

    private void deleteSimulated(int expected) throws Exception {
        mvc.perform(admin(delete("/api/admin/simulate"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.deleted").value(expected));
    }

    private static MockHttpServletRequestBuilder admin(MockHttpServletRequestBuilder request) {
        return request.with(organizer());
    }

    private String payload(String id) {
        return recaps.findById(id).orElseThrow().getPayload();
    }

    private void createReal() throws Exception {
        postRecap("{\"photos\":[{\"id\":\"1\",\"takenAt\":\"2026-07-08T22:00:00\",\"lat\":43.9505,\"lng\":28.6365}],"
                + "\"choices\":{},\"shareStats\":true}");
    }

    private String postRecap(String body) throws Exception {
        return mvc.perform(post("/api/recaps").with(fan()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    /** Every simulated row, without the generated row ids. */
    private List<String> simulatedData() {
        List<String> rows = new ArrayList<>(jdbc.query("select * from recap where simulated = true order by id",
                (rs, n) -> rs.getString("id") + rs.getString("created_at") + rs.getString("payload")));
        for (String columns : List.of("recap_concert: slot_id, photos, minutes, first_at, last_at",
                "recap_presence: stage_id, at", "recap_event: type, at")) {
            String[] parts = columns.split(": ");
            rows.addAll(jdbc.queryForList("select r.id, " + parts[1] + " from " + parts[0]
                    + " x join recap r on r.id = x.recap_id where r.simulated = true order by r.id, " + parts[1])
                    .stream().map(Map::toString).toList());
        }
        return rows;
    }

    private JsonNode withoutIdTimeAndCrowd(String recap) {
        ObjectNode node = (ObjectNode) json.readTree(recap);
        node.remove(List.of("id", "createdAt", "crowd"));
        // Shuffled by id
        ((ObjectNode) node.get("quiz")).remove("options");
        return node;
    }

    private JsonNode concertsOf(SimulatedFans.Fan fan) throws Exception {
        return json.readTree(postRecap(json.writeValueAsString(fan.request()))).get("concerts");
    }

    private int photosBetween(int fromHour, int toHour) {
        return count("recap_presence where extract(hour from at) between " + fromHour + " and " + toHour);
    }

    private static boolean has(SimulatedFans.Fan fan, RecapEventType type) {
        return countOf(fan, type) > 0;
    }

    private static long countOf(SimulatedFans.Fan fan, RecapEventType type) {
        return fan.events().stream().filter(e -> e.type() == type).count();
    }

    private static double share(long part, long whole) {
        return (double) part / whole;
    }

    private int count(String fromWhere) {
        return jdbc.queryForObject("select count(*) from " + fromWhere, Integer.class);
    }
}
