package com.recapplease.share;

import com.recapplease.recap.RecapService;
import com.recapplease.recap.RecapSummary;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.time.Duration;
import java.util.Optional;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** The public link of a recap and the poster shown in its preview. Recaps that were not shared answer 404. */
@RestController
class ShareController {

    private static final CacheControl POSTER_CACHE = CacheControl.maxAge(Duration.ofDays(1)).cachePublic();
    /** Short: the fan's own poster may arrive a moment after the first visit. */
    private static final CacheControl DEFAULT_POSTER_CACHE = CacheControl.maxAge(Duration.ofMinutes(1)).cachePublic();
    private static final MediaType HTML = new MediaType(MediaType.TEXT_HTML, StandardCharsets.UTF_8);

    private final RecapService recaps;
    private final SharePage page;
    private final byte[] defaultPoster;

    ShareController(RecapService recaps, SharePage page) {
        this.recaps = recaps;
        this.page = page;
        try {
            this.defaultPoster = new ClassPathResource("share/default.png").getContentAsByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @PostMapping(value = "/api/recaps/{id}/image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void upload(@PathVariable String id, @RequestPart("file") MultipartFile file, Principal user)
            throws IOException {
        if (!MediaType.IMAGE_PNG_VALUE.equalsIgnoreCase(file.getContentType())) {
            throw new InvalidImageException("Only PNG images are accepted");
        }
        byte[] png = file.getBytes();
        PngCheck.requirePng(png);
        recaps.saveImage(id, user.getName(), png);
    }

    @GetMapping("/r/{id}/image.png")
    ResponseEntity<byte[]> image(@PathVariable String id) {
        Optional<byte[]> poster = recaps.sharedImage(id);
        return ResponseEntity.ok().contentType(MediaType.IMAGE_PNG)
                .cacheControl(poster.isPresent() ? POSTER_CACHE : DEFAULT_POSTER_CACHE)
                .header("X-Content-Type-Options", "nosniff")
                .body(poster.orElse(defaultPoster));
    }

    /** Never cached, so that every visit is counted. */
    @GetMapping("/r/{id}")
    ResponseEntity<String> open(@PathVariable String id, HttpMethod method) {
        Optional<RecapSummary> recap = recaps.sharedSummary(id);
        if (recap.isEmpty()) {
            return html(HttpStatus.NOT_FOUND, page.notFound());
        }
        String preview = page.preview(recap.get());
        // Spring answers HEAD here too, but nobody opened the link
        if (method == HttpMethod.GET) {
            recaps.countVisit(id);
        }
        return html(HttpStatus.OK, preview);
    }

    private static ResponseEntity<String> html(HttpStatus status, String body) {
        return ResponseEntity.status(status).contentType(HTML).cacheControl(CacheControl.noStore()).body(body);
    }
}
