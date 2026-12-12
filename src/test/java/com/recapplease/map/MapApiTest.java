package com.recapplease.map;

import static com.recapplease.auth.TestUsers.fan;
import static com.recapplease.auth.TestUsers.organizer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import javax.imageio.ImageIO;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:map-test;DB_CLOSE_DELAY=-1")
@ActiveProfiles("h2")
@AutoConfigureMockMvc
class MapApiTest {

    /** Four corners of the shipped 1080×820 map, roughly on the festival grounds. */
    static final String FOUR_POINTS = """
            [{"x":60,"y":60,"lat":43.9530,"lng":28.6330},{"x":1020,"y":60,"lat":43.9530,"lng":28.6400},
             {"x":60,"y":760,"lat":43.9480,"lng":28.6330},{"x":1020,"y":760,"lat":43.9480,"lng":28.6400}]
            """;

    @Autowired
    MockMvc mvc;
    @Autowired
    Maps maps;

    @BeforeEach
    void restoreShippedMap() throws Exception {
        replace(new ClassPathResource("data/map.jpg").getContentAsByteArray(), "[]").andExpect(status().isOk());
    }

    @Test
    void theShippedMapIsThereUncalibrated() throws Exception {
        mvc.perform(get("/api/map").with(fan())).andExpect(status().isOk())
                .andExpect(jsonPath("$.width").value(1080))
                .andExpect(jsonPath("$.height").value(820))
                .andExpect(jsonPath("$.calibration.length()").value(0))
                .andExpect(jsonPath("$.imageUrl").value(Matchers.startsWith("/api/map/image?v=")));
    }

    @Test
    void theImageIsOpenAndCachedForADay() throws Exception {
        mvc.perform(get("/api/map/image")).andExpect(status().isOk())
                .andExpect(content().contentType("image/jpeg"))
                .andExpect(header().string("Cache-Control", Matchers.containsString("max-age=86400")));
    }

    @Test
    void theMapDataNeedsALogin() throws Exception {
        mvc.perform(get("/api/map")).andExpect(status().isUnauthorized());
        replaceAs(fan(), null, FOUR_POINTS).andExpect(status().isForbidden());
    }

    @Test
    void theCalibrationIsSaved() throws Exception {
        replace(null, FOUR_POINTS).andExpect(status().isOk())
                .andExpect(jsonPath("$.calibration.length()").value(4));

        mvc.perform(get("/api/map").with(fan()))
                .andExpect(jsonPath("$.calibration[1].x").value(1020.0))
                .andExpect(jsonPath("$.calibration[1].lng").value(28.64));
    }

    @Test
    void aNewImageChangesTheSizeAndTheAddress() throws Exception {
        String before = mvc.perform(get("/api/map").with(fan())).andReturn().getResponse().getContentAsString();
        Thread.sleep(5);

        replace(png(400, 300), "[]").andExpect(status().isOk())
                .andExpect(jsonPath("$.width").value(400))
                .andExpect(jsonPath("$.height").value(300));
        mvc.perform(get("/api/map/image")).andExpect(content().contentType("image/png"));
        mvc.perform(get("/api/map").with(fan()))
                .andExpect(jsonPath("$.imageUrl").value(Matchers.not(before.replaceAll(".*\"imageUrl\":\"([^\"]+)\".*", "$1"))));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "[{\"x\":1,\"y\":1,\"lat\":43.95,\"lng\":28.63},{\"x\":900,\"y\":700,\"lat\":43.94,\"lng\":28.64}] | Calibrate with 3 to 8 points, not 2",
        "[{\"x\":10,\"y\":10,\"lat\":43.95,\"lng\":28.63},{\"x\":500,\"y\":400,\"lat\":43.94,\"lng\":28.64},{\"x\":1000,\"y\":800,\"lat\":43.93,\"lng\":28.65}] | Pick points that form a triangle, spread across the map",
        "[{\"x\":10,\"y\":10,\"lat\":43.95,\"lng\":28.63},{\"x\":2000,\"y\":10,\"lat\":43.94,\"lng\":28.64},{\"x\":10,\"y\":800,\"lat\":43.93,\"lng\":28.65}] | Point 2 is outside the map image",
        "[{\"x\":10,\"y\":10,\"lat\":43.95,\"lng\":28.63},{\"x\":1000,\"y\":10,\"lat\":43.95,\"lng\":28.63},{\"x\":10,\"y\":800,\"lat\":43.95,\"lng\":28.63}] | The points have the same GPS position",
    })
    void aBadCalibrationIsRefusedAndNothingChanges(String calibration, String reason) throws Exception {
        replace(null, calibration).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(Matchers.startsWith(reason)));

        mvc.perform(get("/api/map").with(fan())).andExpect(jsonPath("$.calibration.length()").value(0));
    }

    @Test
    void somethingThatIsNotAnImageIsRefused() throws Exception {
        replace("not a map".getBytes(StandardCharsets.UTF_8), "[]").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Use a PNG or JPEG image"));
    }

    @Test
    void theShippedMapIsCalibratedAtStartup() throws Exception {
        maps.afterSingletonsInstantiated();

        mvc.perform(get("/api/map").with(fan())).andExpect(jsonPath("$.calibration.length()").value(8));
        Maps.check(Maps.SHIPPED_CALIBRATION, 1080, 820);
    }

    @Test
    void anotherMapIsLeftUncalibrated() throws Exception {
        replace(png(400, 300), "[]").andExpect(status().isOk());

        maps.afterSingletonsInstantiated();

        mvc.perform(get("/api/map").with(fan())).andExpect(jsonPath("$.calibration.length()").value(0));
    }

    private ResultActions replace(byte[] image, String calibration) throws Exception {
        return replaceAs(organizer(), image, calibration);
    }

    private ResultActions replaceAs(org.springframework.test.web.servlet.request.RequestPostProcessor user, byte[] image,
            String calibration) throws Exception {
        var request = multipart(HttpMethod.PUT, "/api/admin/map").with(user)
                .file(new MockMultipartFile("calibration", "", "application/json", calibration.getBytes(StandardCharsets.UTF_8)));
        if (image != null) {
            request.file(new MockMultipartFile("image", "map", "application/octet-stream", image));
        }
        return mvc.perform(request);
    }

    private static byte[] png(int width, int height) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), "png", out);
        return out.toByteArray();
    }
}
