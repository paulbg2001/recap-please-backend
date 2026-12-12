package com.recapplease.checkin;

import static com.recapplease.auth.TestUsers.fan;
import static com.recapplease.auth.TestUsers.organizer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.recapplease.lineup.PlaceRequest;
import com.recapplease.lineup.Places;
import com.recapplease.lineup.Stage;
import com.recapplease.lineup.StageRepository;
import com.recapplease.lineup.StageType;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:checkin-test;DB_CLOSE_DELAY=-1")
@ActiveProfiles("h2")
@AutoConfigureMockMvc
class CheckinApiTest {

    static final double LAT = 43.9512;
    static final double LNG = 28.6371;
    static final double METERS_PER_DEGREE = 111_320;
    static final String WALLET = "abcDEF123456";

    /** A new address for every request, so that only the rate limit test hits the limit. */
    static int address;

    @Autowired
    MockMvc mvc;

    @Autowired
    Places places;

    @Autowired
    StageRepository stages;

    @Autowired
    JdbcTemplate jdbc;

    @MockitoBean
    Clock clock;

    long wheel;

    @BeforeEach
    void oneActivationOpenInTheEvening() {
        jdbc.update("delete from checkin");
        stages.deleteAll(stages.findAll().stream().filter(s -> s.getType() != StageType.STAGE).toList());
        wheel = places.create(new PlaceRequest("Ferris wheel", StageType.ACTIVITY, LAT, LNG, 40, "Acme", null, 30,
                "20:00", "02:00", true)).id();
        now("2026-07-08T21:00:00");
    }

    @Test
    void aCheckInPaysOncePerFestivalDay() throws Exception {
        checkIn(0, 10).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OK"))
                .andExpect(jsonPath("$.tokens").value(30))
                .andExpect(jsonPath("$.wallet.total").value(30))
                .andExpect(jsonPath("$.wallet.items[0].place").value("Ferris wheel"))
                .andExpect(jsonPath("$.wallet.items[0].night").value(1))
                .andExpect(jsonPath("$.wallet.raffle.entered").value(false));

        now("2026-07-09T01:00:00");
        checkIn(0, 10).andExpect(jsonPath("$.status").value("ALREADY_TODAY"))
                .andExpect(jsonPath("$.tokens").value(0))
                .andExpect(jsonPath("$.wallet.total").value(30));

        now("2026-07-09T20:30:00");
        checkIn(0, 10).andExpect(jsonPath("$.status").value("OK"))
                .andExpect(jsonPath("$.wallet.total").value(60));

        mvc.perform(get("/api/wallets/" + WALLET).with(fan())).andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(60))
                .andExpect(jsonPath("$.items.length()").value(2));
    }

    @Test
    void refusalsSayWhy() throws Exception {
        checkIn(200, 10).andExpect(jsonPath("$.status").value("TOO_FAR"))
                .andExpect(jsonPath("$.distanceMeters").value(200));
        checkIn(0, 150).andExpect(jsonPath("$.status").value("INACCURATE"));
        now("2026-07-09T03:00:00");
        checkIn(0, 10).andExpect(jsonPath("$.status").value("CLOSED"));
        now("2026-12-12T21:00:00");
        checkIn(0, 10).andExpect(jsonPath("$.status").value("NOT_FESTIVAL"));
        assertThat(rows()).isZero();
    }

    @Test
    void onlyActiveActivationsWithTokensPay() throws Exception {
        Stage stage = stages.findAll().stream().filter(s -> s.getType() == StageType.STAGE).findFirst().orElseThrow();
        send(body(WALLET, stage.getId(), 0, 10)).andExpect(jsonPath("$.status").value("INACTIVE"));
        send(body(WALLET, 999_999, 0, 10)).andExpect(jsonPath("$.status").value("INACTIVE"));
        places.update(wheel, new PlaceRequest("Ferris wheel", StageType.ACTIVITY, LAT, LNG, 40, null, null, 30,
                null, null, false));
        checkIn(0, 10).andExpect(jsonPath("$.status").value("INACTIVE"));
    }

    @Test
    void badRequestsAreRefused() throws Exception {
        send(body("short", wheel, 0, 10)).andExpect(status().isBadRequest());
        send(body("abcDEF12345!", wheel, 0, 10)).andExpect(status().isBadRequest());
        send("{\"walletId\":\"" + WALLET + "\",\"placeId\":" + wheel + "}").andExpect(status().isBadRequest());
        mvc.perform(get("/api/wallets/nope").with(fan())).andExpect(status().isBadRequest());
        mvc.perform(get("/api/wallets/zzzzzzzzzzzz").with(fan())).andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));
        mvc.perform(get("/api/wallets/" + WALLET)).andExpect(status().isUnauthorized());
    }

    @Test
    void aWalletStopsAtThirtyCheckInsADay() throws Exception {
        for (int i = 0; i < CheckinService.MAX_PER_DAY; i++) {
            jdbc.update("insert into checkin (id, wallet_id, place_id, tokens, at, festival_day, simulated) "
                    + "values (?, ?, ?, 1, timestamp '2026-07-08 20:00:00', date '2026-07-08', false)",
                    100_000 + i, WALLET, 100_000 + i);
        }
        checkIn(0, 10).andExpect(status().isTooManyRequests());
    }

    @Test
    void oneAddressGetsTwentyRequestsAMinute() throws Exception {
        for (int i = 0; i < 20; i++) {
            from("10.9.9.9", body(WALLET, wheel, 0, 10)).andExpect(status().isOk());
        }
        from("10.9.9.9", body(WALLET, wheel, 0, 10)).andExpect(status().isTooManyRequests());
    }

    @Test
    void noCoordinateOfAFanIsStored() {
        List<String> columns = jdbc.queryForList(
                "select lower(column_name) from information_schema.columns where lower(table_name) = 'checkin'",
                String.class);
        assertThat(columns).containsExactlyInAnyOrder(
                "id", "wallet_id", "place_id", "tokens", "at", "festival_day", "simulated");
    }

    @Test
    void statisticsHideGroupsUnderTen() throws Exception {
        for (int i = 0; i < 9; i++) {
            send(body("wallet00000" + i, wheel, 0, 10)).andExpect(jsonPath("$.status").value("OK"));
        }
        stats().andExpect(jsonPath("$[0].name").value("Ferris wheel"))
                .andExpect(jsonPath("$[0].checkins").value((Object) null))
                .andExpect(jsonPath("$[0].byHour[21]").value((Object) null));

        send(body("wallet000009", wheel, 0, 10)).andExpect(jsonPath("$.status").value("OK"));
        stats().andExpect(jsonPath("$[0].checkins").value(10))
                .andExpect(jsonPath("$[0].wallets").value(10))
                .andExpect(jsonPath("$[0].tokens").value(300))
                .andExpect(jsonPath("$[0].byHour.length()").value(24))
                .andExpect(jsonPath("$[0].byHour[21]").value(10))
                .andExpect(jsonPath("$[0].byHour[22]").value((Object) null));
    }

    @Test
    void totalsCountEachWalletOnceAndTodayFromNoon() throws Exception {
        long booth = places.create(new PlaceRequest("Photo booth", StageType.ACTIVITY, LAT, LNG, 40, null, null, 10,
                null, null, true)).id();
        for (int i = 0; i < 10; i++) {
            send(body("wallet00000" + i, wheel, 0, 10)).andExpect(jsonPath("$.status").value("OK"));
            send(body("wallet00000" + i, booth, 0, 10)).andExpect(jsonPath("$.status").value("OK"));
        }
        totals().andExpect(jsonPath("$.checkinsToday").value(20))
                .andExpect(jsonPath("$.wallets").value(10))
                .andExpect(jsonPath("$.tokens").value(400));

        // Still the same festival day until noon
        now("2026-07-09T11:00:00");
        totals().andExpect(jsonPath("$.checkinsToday").value(20));
        now("2026-07-09T13:00:00");
        totals().andExpect(jsonPath("$.checkinsToday").value((Object) null))
                .andExpect(jsonPath("$.wallets").value(10));
    }

    @Test
    void theSimulatorChecksInDuringOpeningHoursAndCleansUp() throws Exception {
        send(body(WALLET, wheel, 0, 10)).andExpect(jsonPath("$.status").value("OK"));
        mvc.perform(post("/api/admin/simulate?fans=100").with(organizer())).andExpect(status().isOk());

        assertThat(rows()).isGreaterThan(30);
        assertThat(jdbc.queryForObject("select count(*) from checkin where hour(at) between 2 and 19", Long.class))
                .isZero();

        mvc.perform(delete("/api/admin/simulate").with(organizer())).andExpect(status().isOk());
        assertThat(rows()).isEqualTo(1);
    }

    private long rows() {
        return jdbc.queryForObject("select count(*) from checkin", Long.class);
    }

    private void now(String festivalTime) {
        when(clock.instant()).thenReturn(
                LocalDateTime.parse(festivalTime).atZone(ZoneId.of("Europe/Bucharest")).toInstant());
    }

    private ResultActions stats() throws Exception {
        return mvc.perform(get("/api/admin/stats/activations").with(organizer())).andExpect(status().isOk());
    }

    private ResultActions totals() throws Exception {
        return mvc.perform(get("/api/admin/stats/activations/totals").with(organizer())).andExpect(status().isOk());
    }

    private ResultActions checkIn(int metersNorth, int accuracy) throws Exception {
        return send(body(WALLET, wheel, metersNorth, accuracy));
    }

    private static String body(String wallet, long place, int metersNorth, int accuracy) {
        return "{\"walletId\":\"%s\",\"placeId\":%d,\"lat\":%s,\"lng\":%s,\"accuracyMeters\":%d}"
                .formatted(wallet, place, LAT + metersNorth / METERS_PER_DEGREE, LNG, accuracy);
    }

    private ResultActions send(String body) throws Exception {
        address++;
        return from("10.0." + address / 250 + "." + address % 250, body);
    }

    private ResultActions from(String ip, String body) throws Exception {
        return mvc.perform(post("/api/checkins").with(fan()).with(request -> {
            request.setRemoteAddr(ip);
            return request;
        }).contentType(MediaType.APPLICATION_JSON).content(body));
    }
}
