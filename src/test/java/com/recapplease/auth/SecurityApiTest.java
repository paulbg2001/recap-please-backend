package com.recapplease.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/** With real tokens, from the login to the routes. */
@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:security-test;DB_CLOSE_DELAY=-1",
    "app.auth.organizer-password=organizer-secret",
})
@ActiveProfiles("h2")
@AutoConfigureMockMvc
class SecurityApiTest {

    static final List<String> PUBLIC = List.of("POST /api/auth/login", "POST /api/auth/guest", "GET /r/{id}",
            "GET /r/{id}/image.png", "GET /api/map/image", "GET /api/prizes/{id}/image");

    @Autowired
    MockMvc mvc;
    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    RequestMappingHandlerMapping routes;

    /** Reads the routes from the application itself, so that a new one cannot be forgotten. */
    @Test
    void everyRouteNeedsATokenExceptThePublicOnes() throws Exception {
        Set<String> open = new TreeSet<>();
        int checked = 0;
        for (var route : routes.getHandlerMethods().entrySet()) {
            if (!route.getValue().getBeanType().getPackageName().startsWith("com.recapplease")) {
                continue;
            }
            for (String path : route.getKey().getPatternValues()) {
                for (var method : route.getKey().getMethodsCondition().getMethods()) {
                    checked++;
                    int status = mvc.perform(request(HttpMethod.valueOf(method.name()), path.replace("{id}", "nothere1")))
                            .andReturn().getResponse().getStatus();
                    if (status != 401) {
                        open.add(method + " " + path);
                    }
                }
            }
        }
        assertThat(checked).isGreaterThan(12);
        assertThat(open).containsExactlyInAnyOrderElementsOf(PUBLIC);
    }

    @Test
    void aFanLogsInAndStaysOutOfTheAdminRoutes() throws Exception {
        String body = login(" Alex ", "demo").andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("FAN"))
                .andExpect(jsonPath("$.account.id").value("demo-alex"))
                .andExpect(jsonPath("$.account.ticket").value("GA"))
                .andExpect(jsonPath("$.account.nights.length()").value(3))
                .andReturn().getResponse().getContentAsString();
        String token = JsonPath.read(body, "$.token");

        call(HttpMethod.GET, "/api/lineup", token).andExpect(status().isOk());
        for (String path : List.of("/api/admin/stats/reach", "/api/admin/stats/concerts", "/api/diagnostics")) {
            call(HttpMethod.GET, path, token).andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.error").value("Not allowed"));
        }
        call(HttpMethod.DELETE, "/api/admin/simulate", token).andExpect(status().isForbidden());
    }

    @Test
    void anOrganizerSeesStatisticsButNoFansRecap() throws Exception {
        String body = login("organizer", "organizer-secret").andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ORGANIZER"))
                .andExpect(jsonPath("$.account").value(nullValue()))
                .andReturn().getResponse().getContentAsString();
        String token = JsonPath.read(body, "$.token");

        call(HttpMethod.GET, "/api/admin/stats/reach", token).andExpect(status().isOk());
        call(HttpMethod.GET, "/api/recaps/nothere1", token).andExpect(status().isForbidden());
        call(HttpMethod.GET, "/api/recaps/mine", token).andExpect(status().isForbidden());
    }

    @Test
    void aGuestIsAFanWithoutAnAccount() throws Exception {
        String body = mvc.perform(post("/api/auth/guest")).andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("FAN")).andExpect(jsonPath("$.account").value(nullValue()))
                .andReturn().getResponse().getContentAsString();
        String token = JsonPath.read(body, "$.token");

        call(HttpMethod.GET, "/api/lineup", token).andExpect(status().isOk());
        call(HttpMethod.GET, "/api/admin/stats/reach", token).andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @CsvSource({"alex,wrong", "nobody,demo", "organizer,demo", "organizer,dev-admin"})
    void wrongCredentialsAllLookTheSame(String username, String password) throws Exception {
        login(username, password).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Wrong username or password"))
                .andExpect(jsonPath("$.token").doesNotExist());
    }

    @Test
    void incompleteLoginsAre400() throws Exception {
        login("alex", "").andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").exists());
        login("alex", "x".repeat(73)).andExpect(status().isBadRequest());
    }

    /** The second one is unsigned (alg: none) and says ORGANIZER. */
    @ParameterizedTest
    @ValueSource(strings = {"nonsense",
            "eyJhbGciOiJub25lIn0.eyJpc3MiOiJyZWNhcC1wbGVhc2UiLCJzdWIiOiJ4Iiwicm9sZSI6Ik9SR0FOSVpFUiJ9."})
    void forgedTokensAreRejected(String token) throws Exception {
        call(HttpMethod.GET, "/api/admin/stats/reach", token).andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "Bearer"))
                .andExpect(jsonPath("$.error").value("Log in first"));
    }

    private ResultActions login(String username, String password) throws Exception {
        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"));
    }

    private ResultActions call(HttpMethod method, String path, String token) throws Exception {
        return mvc.perform(request(method, path).header("Authorization", "Bearer " + token));
    }
}
