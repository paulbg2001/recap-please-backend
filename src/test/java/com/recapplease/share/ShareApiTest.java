package com.recapplease.share;

import static com.recapplease.auth.TestUsers.fan;
import static com.recapplease.auth.TestUsers.organizer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.recapplease.recap.RecapService;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** On a real port too, because only the real server applies the multipart limits. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "spring.datasource.url=jdbc:h2:mem:share-test;DB_CLOSE_DELAY=-1",
    "app.backend-url=https://api.example/",
    "app.web-url=https://web.example",
    "festival.name=Rock & \"Roll\" <b>",
})
@ActiveProfiles("h2")
@AutoConfigureMockMvc
class ShareApiTest {

    static final String UNKNOWN = "nothere1";

    @Autowired
    MockMvc mvc;
    @Autowired
    JdbcTemplate jdbc;
    @MockitoSpyBean
    RecapService recaps;
    @Autowired
    JwtDecoder tokens;
    @LocalServerPort
    int port;

    @BeforeEach
    void cleanStart() {
        List.of("recap", "recap_concert", "recap_presence", "recap_event", "recap_image")
                .forEach(table -> jdbc.update("delete from " + table));
    }

    @Test
    void servesTheUploadedImage() throws Exception {
        String id = recap();
        byte[] poster = PngCheckTest.image("png", 1080, 1920);
        assertThat(poster.length).isBetween(1024 * 1024, PngCheck.MAX_BYTES);

        upload(id, poster).andExpect(status().isNoContent()).andExpect(content().string(""));

        image(id).andExpect(status().isOk()).andExpect(content().contentType(MediaType.IMAGE_PNG))
                .andExpect(header().string("Cache-Control", "max-age=86400, public"))
                .andExpect(content().bytes(poster));

        byte[] newer = PngCheckTest.image("png", 30, 30);
        upload(id, newer).andExpect(status().isNoContent());
        image(id).andExpect(content().bytes(newer));
        assertThat(count("recap_image")).isEqualTo(1);
    }

    @Test
    void withoutAnImageTheDefaultOneIsServed() throws Exception {
        image(sharedRecap()).andExpect(status().isOk()).andExpect(content().contentType(MediaType.IMAGE_PNG))
                // Not a whole day: the poster may come right after
                .andExpect(header().string("Cache-Control", "max-age=60, public"))
                .andExpect(content().bytes(new ClassPathResource("share/default.png").getContentAsByteArray()));
    }

    @Test
    void invalidUploadsAreRejectedAndKeepTheOldImage() throws Exception {
        String id = recap();
        byte[] png = PngCheckTest.image("png", 30, 30);
        upload(id, png).andExpect(status().isNoContent());

        rejected(upload(id, PngCheckTest.image("jpg", 30, 30)));
        rejected(upload(id, new byte[0]));
        rejected(upload(id, new byte[PngCheck.MAX_BYTES + 1]));
        rejected(uploadAs(id, "image/jpeg", png));
        rejected(uploadAs(id, null, png));
        rejected(mvc.perform(multipart("/api/recaps/" + id + "/image").with(fan())));

        image(id).andExpect(content().bytes(png));
    }

    /** Up to the upload limit (8 MB, for the festival map) the poster's own check refuses it; past it, the server. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        PngCheck.MAX_BYTES + 1 + " | The image is larger than 3 MB",
        8 * 1024 * 1024 + " | The image is larger than 3 MB",
        10 * 1024 * 1024 + " | The file is too large",
    })
    void theServerAnswers400ForLargeFiles(int size, String error) throws Exception {
        String token = guestToken();
        HttpResponse<String> response = uploadForReal(recapOf(subjectOf(token)), token, new byte[size]);

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body()).isEqualTo("{\"error\":\"" + error + "\"}");
        assertThat(count("recap_image")).isZero();
    }

    @Test
    void simultaneousUploadsAllSucceed() throws Exception {
        String token = guestToken();
        String id = recapOf(subjectOf(token));
        byte[] png = PngCheckTest.image("png", 30, 30);
        try (ExecutorService pool = Executors.newFixedThreadPool(6)) {
            Callable<Integer> upload = () -> uploadForReal(id, token, png).statusCode();
            for (Future<Integer> result : pool.invokeAll(IntStream.range(0, 12).mapToObj(i -> upload).toList())) {
                assertThat(result.get()).isEqualTo(204);
            }
        }
        assertThat(count("recap_image")).isEqualTo(1);
    }

    @Test
    void theLinkHasAPreviewAndOpensTheWebApp() throws Exception {
        String id = sharedRecap();

        String html = mvc.perform(get("/r/" + id)).andExpect(status().isOk())
                .andExpect(content().contentType("text/html;charset=UTF-8"))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertThat(html).contains(
                "<meta property=\"og:title\" content=\"My Rock &amp; &quot;Roll&quot; &lt;b&gt; 2026 recap\">",
                "<meta property=\"og:description\" content=\"2 sets · 1h at the stage · last one out at 22:00\">",
                "<meta property=\"og:image\" content=\"https://api.example/r/" + id + "/image.png\">",
                "<meta property=\"og:image:width\" content=\"1080\">",
                "<meta property=\"og:image:height\" content=\"1920\">",
                "<meta name=\"twitter:card\" content=\"summary_large_image\">",
                "<meta http-equiv=\"refresh\" content=\"0; url=https://web.example/r/" + id + "\">")
                .doesNotContain("<b>");
    }

    @Test
    void everyVisitIsCountedOnce() throws Exception {
        String id = sharedRecap();

        mvc.perform(get("/r/" + id)).andExpect(status().isOk());
        assertThat(visits(id)).isEqualTo(1);
        // Looking at the image or only at the headers is not a visit
        image(id);
        mvc.perform(head("/r/" + id)).andExpect(status().isOk());
        assertThat(visits(id)).isEqualTo(1);

        mvc.perform(get("/r/" + id)).andExpect(status().isOk());
        assertThat(visits(id)).isEqualTo(2);
        // And the share
        assertThat(count("recap_event")).isEqualTo(3);
    }

    @Test
    void theLinkWorksOnlyAfterTheOwnerShares() throws Exception {
        String id = recap();
        mvc.perform(get("/r/" + id)).andExpect(status().isNotFound());
        image(id).andExpect(status().isNotFound());
        assertThat(visits(id)).isZero();

        share(id);
        mvc.perform(get("/r/" + id)).andExpect(status().isOk());
        image(id).andExpect(status().isOk());
    }

    @Test
    void onlyTheOwnerChangesThePoster() throws Exception {
        String id = recapOf("guest-someone-else");
        upload(id, PngCheckTest.image("png", 30, 30)).andExpect(status().isNotFound());
        assertThat(count("recap_image")).isZero();
    }

    @Test
    void unknownRecapsAre404() throws Exception {
        upload(UNKNOWN, PngCheckTest.image("png", 30, 30)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Recap not found"));
        image(UNKNOWN).andExpect(status().isNotFound());
        // What an <img> tag or a chat app asks for
        mvc.perform(get("/r/" + UNKNOWN + "/image.png").accept("image/*")).andExpect(status().isNotFound());
        mvc.perform(get("/r/" + UNKNOWN)).andExpect(status().isNotFound())
                .andExpect(content().contentType("text/html;charset=UTF-8"))
                .andExpect(content().string(containsString("This recap left the party.")))
                .andExpect(content().string(containsString("https://web.example/")));

        assertThat(count("recap_image")).isZero();
        assertThat(count("recap_event")).isZero();
    }

    @Test
    void internalErrorsStayInternal() throws Exception {
        String id = recap();
        doThrow(new IllegalStateException("secret detail")).when(recaps).saveImage(any(), any(), any());

        upload(id, PngCheckTest.image("png", 30, 30)).andExpect(status().isInternalServerError())
                .andExpect(content().json("{\"error\":\"Something went wrong\"}"));
    }

    @Test
    void deletingTheSimulationDeletesItsImages() throws Exception {
        String real = recap();
        mvc.perform(post("/api/admin/simulate?fans=1").with(organizer()))
                .andExpect(status().isOk());
        String simulated = jdbc.queryForObject("select id from recap where simulated = true", String.class);
        upload(real, PngCheckTest.image("png", 30, 30)).andExpect(status().isNoContent());
        // Nobody owns a simulated recap, so the API refuses it
        upload(simulated, PngCheckTest.image("png", 30, 30)).andExpect(status().isNotFound());
        jdbc.update("insert into recap_image (recap_id, png) select ?, png from recap_image", simulated);

        mvc.perform(delete("/api/admin/simulate").with(organizer())).andExpect(status().isOk());

        assertThat(jdbc.queryForList("select recap_id from recap_image", String.class)).containsExactly(real);
    }

    /** Two sets of the seeded program: Tyla for an hour, then a minimum of 20 minutes of Don Toliver at 21:00. */
    private String recap() throws Exception {
        return recapOf("guest-test");
    }

    private String sharedRecap() throws Exception {
        String id = recap();
        share(id);
        return id;
    }

    private void share(String id) throws Exception {
        mvc.perform(post("/api/recaps/" + id + "/events").with(fan()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"type\":\"SHARE\"}")).andExpect(status().isNoContent());
    }

    private String recapOf(String owner) throws Exception {
        String photos = IntStream.of(21, 22).mapToObj(hour -> """
                {"id":"%1$d","takenAt":"2026-07-08T%1$d:00:00","lat":43.96343,"lng":28.64338}""".formatted(hour))
                .collect(Collectors.joining(",")) + ",{\"id\":\"3\",\"takenAt\":\"2026-07-10T21:00:00\"}";
        String created = mvc.perform(post("/api/recaps").with(fan(owner)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"photos\":[" + photos + "],\"choices\":{},\"shareStats\":true}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(created, "$.id");
    }

    private ResultActions upload(String id, byte[] file) throws Exception {
        return uploadAs(id, "image/png", file);
    }

    private ResultActions uploadAs(String id, String type, byte[] file) throws Exception {
        // The name always says PNG: it must not matter
        return mvc.perform(multipart("/api/recaps/" + id + "/image").with(fan())
                .file(new MockMultipartFile("file", "poster.png", type, file)));
    }

    private HttpResponse<String> uploadForReal(String id, String token, byte[] file) throws Exception {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.writeBytes("""
                --x\r
                Content-Disposition: form-data; name="file"; filename="poster.png"\r
                Content-Type: image/png\r
                \r
                """.getBytes(StandardCharsets.UTF_8));
        body.writeBytes(file);
        body.writeBytes("\r\n--x--\r\n".getBytes(StandardCharsets.UTF_8));
        try (HttpClient client = HttpClient.newHttpClient()) {
            return client.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/recaps/" + id
                            + "/image")).header("Content-Type", "multipart/form-data; boundary=x")
                    .header("Authorization", "Bearer " + token)
                    .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray())).build(),
                    HttpResponse.BodyHandlers.ofString());
        }
    }

    private String guestToken() throws Exception {
        return JsonPath.read(mvc.perform(post("/api/auth/guest")).andReturn().getResponse().getContentAsString(),
                "$.token");
    }

    private String subjectOf(String token) {
        return tokens.decode(token).getSubject();
    }

    private static void rejected(ResultActions upload) throws Exception {
        upload.andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").isNotEmpty());
    }

    private ResultActions image(String id) throws Exception {
        return mvc.perform(get("/r/" + id + "/image.png"));
    }

    private int visits(String id) {
        return jdbc.queryForObject("select count(*) from recap_event where type = 'LINK_VISIT' and recap_id = ?",
                Integer.class, id);
    }

    private int count(String table) {
        return jdbc.queryForObject("select count(*) from " + table, Integer.class);
    }
}
