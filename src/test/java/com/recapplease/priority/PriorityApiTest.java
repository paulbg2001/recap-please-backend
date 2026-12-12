package com.recapplease.priority;

import static com.recapplease.auth.TestUsers.fan;
import static com.recapplease.auth.TestUsers.organizer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.time.Clock;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** The general sale opens on 15 January at noon in Romania, 10:00 UTC. */
@SpringBootTest(properties = {"spring.datasource.url=jdbc:h2:mem:priority-test;DB_CLOSE_DELAY=-1",
        "app.tickets-on-sale-at=2027-01-15T12:00:00"})
@ActiveProfiles("h2")
@AutoConfigureMockMvc
class PriorityApiTest {

    static final String RECAP = """
            {"photos":[{"id":"1","takenAt":"2026-07-08T21:00:00","lat":43.96343,"lng":28.64338}],"choices":{},"shareStats":true}""";

    @Autowired
    MockMvc mvc;
    @Autowired
    PriorityCodeRepository codes;
    @MockitoBean
    Clock clock;

    @BeforeEach
    void longBefore() {
        codes.deleteAll();
        now("2026-12-01T10:00:00Z");
    }

    @Test
    void anAccountWithARecapAlwaysGetsTheSameCode() throws Exception {
        String code = code("demo-alex");

        assertThat(code).matches("[A-Z2-9]{10}");
        assertThat(code("demo-alex")).isEqualTo(code);
        assertThat(code("demo-maria")).isNotEqualTo(code);
        ask("demo-alex").andExpect(jsonPath("$.opensAt").value("2027-01-14T12:00:00"))
                .andExpect(jsonPath("$.salesOpenAt").value("2027-01-15T12:00:00"))
                .andExpect(jsonPath("$.used").value(false));
    }

    @Test
    void guestsGetNone() throws Exception {
        recap("guest-1");
        ask("guest-1").andExpect(status().isForbidden());
        assertThat(codes.count()).isZero();
    }

    @Test
    void aCodeWorksOnceInTheDayBeforeTheSale() throws Exception {
        String code = code("demo-alex");
        now("2027-01-14T09:59:00Z");
        use(code).andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("Priority access opens at 2027-01-14T12:00"));

        now("2027-01-14T10:00:00Z");
        use("NOTACODE22").andExpect(status().isNotFound());
        use(code.toLowerCase()).andExpect(status().isNoContent());
        use(code).andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("This code was already used"));
        ask("demo-alex").andExpect(jsonPath("$.used").value(true));

        String other = code("demo-maria");
        now("2027-01-15T10:00:00Z");
        use(other).andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("The general sale is open: no code needed"));
    }

    @Test
    void onlyTheOrganizerUsesCodes() throws Exception {
        mvc.perform(post("/api/admin/priority-access/ABC/use").with(fan())).andExpect(status().isForbidden());
    }

    private void now(String instant) {
        when(clock.instant()).thenReturn(Instant.parse(instant));
    }

    private String code(String account) throws Exception {
        recap(account);
        return JsonPath.read(ask(account).andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), "$.code");
    }

    private void recap(String account) throws Exception {
        mvc.perform(post("/api/recaps").with(fan(account)).contentType(MediaType.APPLICATION_JSON).content(RECAP))
                .andExpect(status().isOk());
    }

    private ResultActions ask(String account) throws Exception {
        return mvc.perform(post("/api/priority-access").with(fan(account)));
    }

    private ResultActions use(String code) throws Exception {
        return mvc.perform(post("/api/admin/priority-access/" + code + "/use").with(organizer()));
    }
}
