package com.recapplease.share;

import com.recapplease.recap.RecapSummary;
import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

/** The small HTML pages behind a share link: chat apps read the preview, people are sent to the web app. */
@Component
class SharePage {

    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm");

    private final String backendUrl;
    private final String webUrl;

    SharePage(@Value("${app.backend-url}") String backendUrl, @Value("${app.web-url}") String webUrl) {
        this.backendUrl = withoutTrailingSlash(backendUrl);
        this.webUrl = withoutTrailingSlash(webUrl);
    }

    String preview(RecapSummary recap) {
        String path = "/r/" + recap.id();
        return """
                <!DOCTYPE html>
                <html lang="en">
                <head>
                <meta charset="utf-8">
                <meta name="viewport" content="width=device-width, initial-scale=1">
                <title>%1$s</title>
                <meta property="og:title" content="%1$s">
                <meta property="og:description" content="%2$s">
                <meta property="og:image" content="%3$s">
                <meta property="og:image:width" content="1080">
                <meta property="og:image:height" content="1920">
                <meta name="twitter:card" content="summary_large_image">
                <meta http-equiv="refresh" content="0; url=%4$s">
                </head>
                <body style="background:#050505;color:#f4f4ef;font-family:system-ui,sans-serif">
                <a href="%4$s" style="color:#00ff00">Open the recap</a>
                </body>
                </html>
                """.formatted(escape("My " + recap.festival() + " " + recap.year() + " recap"),
                escape(description(recap)), escape(backendUrl + path + "/image.png"), escape(webUrl + path));
    }

    String notFound() {
        return """
                <!DOCTYPE html>
                <html lang="en">
                <head>
                <meta charset="utf-8">
                <meta name="viewport" content="width=device-width, initial-scale=1">
                <title>Recap not found</title>
                </head>
                <body style="background:#050505;color:#f4f4ef;font-family:system-ui,sans-serif">
                <h1>This recap left the party.</h1>
                <p>The link is wrong or the recap is gone. <a href="%s" style="color:#00ff00">Make your own</a></p>
                </body>
                </html>
                """.formatted(escape(webUrl + "/"));
    }

    /** "14 sets · 31h at the stage · last one out at 05:12". Hours are rounded like in the story. */
    static String description(RecapSummary recap) {
        long hours = Math.round(recap.totalMinutes() / 60.0);
        return recap.sets() + (recap.sets() == 1 ? " set" : " sets")
                + " · " + (hours > 0 ? hours + "h" : recap.totalMinutes() + "m") + " at the stage"
                + " · last one out at " + CLOCK.format(recap.lastPhotoAt());
    }

    private static String escape(String text) {
        return HtmlUtils.htmlEscape(text, StandardCharsets.UTF_8.name());
    }

    private static String withoutTrailingSlash(String url) {
        return url.strip().replaceAll("/+$", "");
    }
}
