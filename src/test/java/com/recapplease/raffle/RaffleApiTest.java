package com.recapplease.raffle;

import static com.recapplease.auth.TestUsers.fan;
import static com.recapplease.auth.TestUsers.organizer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.recapplease.lineup.PlaceRequest;
import com.recapplease.lineup.Places;
import com.recapplease.lineup.StageType;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:raffle-test;DB_CLOSE_DELAY=-1")
@ActiveProfiles("h2")
@AutoConfigureMockMvc
class RaffleApiTest {

    static final String WALLET = "abcDEF123456";

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    Places places;

    @MockitoBean
    Clock clock;

    @BeforeEach
    void anOpenRaffleWithOnePrize() throws Exception {
        for (String table : new String[] { "checkin", "raffle_entry", "raffle_draw", "raffle_settings", "prize" }) {
            jdbc.update("delete from " + table);
        }
        when(clock.instant()).thenReturn(LocalDateTime.parse("2026-07-09T21:00:00")
                .atZone(ZoneId.of("Europe/Bucharest")).toInstant());
        configure("{\"open\":true}").andExpect(status().isOk());
        mvc.perform(multipart("/api/admin/prizes").file(new MockMultipartFile("prize", "", "application/json",
                "{\"name\":\"VIP pass\",\"quantity\":2}".getBytes())).with(organizer())).andExpect(status().isOk());
    }

    ResultActions configure(String body) throws Exception {
        return mvc.perform(put("/api/admin/raffle").contentType(MediaType.APPLICATION_JSON).content(body)
                .with(organizer()));
    }

    ResultActions enter(String wallet, String body, String user) throws Exception {
        return mvc.perform(post("/api/wallets/" + wallet + "/raffle").contentType(MediaType.APPLICATION_JSON)
                .content(body).with(fan(user)));
    }

    ResultActions enter(String wallet) throws Exception {
        return enter(wallet, "{\"email\":\"andrei@gmail.com\",\"consent\":true}", "guest-test");
    }

    void tokens(String wallet, int tokens) {
        // Another place every time: a wallet checks in once a day at each
        int next = jdbc.queryForObject("select count(*) from checkin", Integer.class) + 1000;
        jdbc.update("insert into checkin (id, wallet_id, place_id, tokens, at, festival_day, simulated) "
                + "values (?, ?, ?, ?, '2026-07-09 20:00:00', '2026-07-09', false)", next, wallet, next, tokens);
    }

    int entries() {
        return jdbc.queryForObject("select count(*) from raffle_entry", Integer.class);
    }

    @Test
    void savesNothingWithoutConsentEmailOrTokens() throws Exception {
        tokens(WALLET, 30);
        enter(WALLET, "{\"email\":\"andrei@gmail.com\"}", "guest-test").andExpect(status().isBadRequest());
        enter(WALLET, "{\"email\":\"andrei@gmail.com\",\"consent\":false}", "guest-test")
                .andExpect(status().isBadRequest());
        enter(WALLET, "{\"email\":\"andrei\",\"consent\":true}", "guest-test").andExpect(status().isBadRequest());
        enter("zzzzzzzzzzzz").andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("NO_TOKENS"));

        assertThat(entries()).isZero();
    }

    @Test
    void refusesEntriesWhenClosed() throws Exception {
        tokens(WALLET, 30);
        configure("{\"open\":true,\"closesAt\":\"2026-07-09T20:00:00\"}");
        enter(WALLET).andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("RAFFLE_CLOSED"));
        configure("{\"open\":false}");
        enter(WALLET).andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("RAFFLE_CLOSED"));

        assertThat(entries()).isZero();
    }

    @Test
    void entersOnceAndCountsTheTokensOfNow() throws Exception {
        tokens(WALLET, 30);
        enter(WALLET).andExpect(status().isOk()).andExpect(jsonPath("$.raffle.entered").value(true));
        enter(WALLET).andExpect(status().isOk());
        tokens(WALLET, 60);

        assertThat(entries()).isEqualTo(1);
        mvc.perform(get("/api/raffle").with(fan())).andExpect(status().isOk())
                .andExpect(jsonPath("$.open").value(true))
                .andExpect(jsonPath("$.totalTickets").value(90))
                .andExpect(jsonPath("$.entrants").value(1))
                .andExpect(jsonPath("$.prizes[0].name").value("VIP pass"));
    }

    @Test
    void anAccountsWalletCanOnlyBeChangedByThatAccount() throws Exception {
        tokens(WALLET, 30);
        String body = "{\"email\":\"andrei@gmail.com\",\"consent\":true}";
        enter(WALLET, body, "demo-alex").andExpect(status().isOk());

        enter(WALLET, body, "guest-test").andExpect(status().isForbidden());
        enter(WALLET, body, "demo-maria").andExpect(status().isForbidden());
        enter(WALLET, body, "demo-alex").andExpect(status().isOk());
    }

    @Test
    void masksEmailsEverywhereButTheWinnersCsv() throws Exception {
        tokens(WALLET, 30);
        enter(WALLET);

        mvc.perform(post("/api/admin/raffle/draw").contentType(MediaType.APPLICATION_JSON).content("{\"seed\":5}")
                        .with(organizer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.seed").value(5))
                .andExpect(jsonPath("$.ticketsTotal").value(30))
                .andExpect(jsonPath("$.winners.length()").value(1))
                .andExpect(jsonPath("$.winners[0].emailMasked").value("an***@gmail.com"));
        String history = mvc.perform(get("/api/admin/raffle/draws").with(organizer())).andReturn().getResponse()
                .getContentAsString();
        long id = jdbc.queryForObject("select id from raffle_draw", Long.class);
        String csv = mvc.perform(get("/api/admin/raffle/winners/" + id + ".csv").with(organizer())).andReturn()
                .getResponse().getContentAsString();

        assertThat(history).contains("an***@gmail.com").doesNotContain("andrei@");
        assertThat(csv).contains("\"VIP pass\"," + WALLET + ",30,\"andrei@gmail.com\"");
        mvc.perform(get("/api/admin/raffle/winners/" + id + ".csv").with(fan())).andExpect(status().isForbidden());
    }

    @Test
    void servesAPrizePictureAndKeepsTheOrganizersOrder() throws Exception {
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB), "png", png);
        MockMultipartFile prize = new MockMultipartFile("prize", "", "application/json",
                "{\"name\":\"Hoodie\",\"quantity\":1}".getBytes());
        mvc.perform(multipart("/api/admin/prizes").file(prize)
                        .file(new MockMultipartFile("image", "a.png", "image/png", "not a picture".getBytes()))
                        .with(organizer()))
                .andExpect(status().isBadRequest());
        mvc.perform(multipart("/api/admin/prizes").file(prize)
                        .file(new MockMultipartFile("image", "a.png", "image/png", png.toByteArray()))
                        .with(organizer()))
                .andExpect(status().isOk());
        List<Long> ids = jdbc.queryForList("select id from prize order by sort", Long.class);

        mvc.perform(get("/api/prizes/" + ids.get(1) + "/image")).andExpect(status().isOk())
                .andExpect(content().contentType("image/png"));
        mvc.perform(put("/api/admin/prizes/order").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ids\":[" + ids.get(1) + "," + ids.get(0) + "]}").with(organizer()))
                .andExpect(status().isOk());
        mvc.perform(get("/api/raffle").with(fan()))
                .andExpect(jsonPath("$.prizes[0].name").value("Hoodie"))
                .andExpect(jsonPath("$.prizes[0].imageUrl").value("/api/prizes/" + ids.get(1) + "/image"));
    }

    @Test
    void theSimulatorEntersHalfOfItsWalletsAndTakesThemBack() throws Exception {
        places.create(new PlaceRequest("Wheel", StageType.ACTIVITY, 43.95, 28.63, 40, null, null, 30, null, null,
                true));
        mvc.perform(post("/api/admin/simulate?fans=40").with(organizer())).andExpect(status().isOk());
        int wallets = jdbc.queryForObject("select count(distinct wallet_id) from checkin", Integer.class);

        assertThat(wallets).isPositive();
        assertThat(entries()).isEqualTo((wallets + 1) / 2);
        mvc.perform(delete("/api/admin/simulate").with(organizer())).andExpect(status().isOk());
        assertThat(entries()).isZero();
    }
}
