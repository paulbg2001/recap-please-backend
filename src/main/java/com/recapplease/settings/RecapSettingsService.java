package com.recapplease.settings;

import java.time.LocalDateTime;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class RecapSettingsService {

    /** What the recap said before the organizer could change it. */
    static final LocalDateTime NEXT_GATES_OPEN_AT = LocalDateTime.parse("2027-07-07T16:00:00");
    static final String NEXT_DATES = "7–11 July 2027";
    static final String LOCATION = "Costinești";

    private final RecapSettingsRepository settings;
    /** TICKETS_ON_SALE_AT, until the organizer sets the date in /admin. */
    private final LocalDateTime ticketsOnSaleAt;

    RecapSettingsService(RecapSettingsRepository settings, @Value("${app.tickets-on-sale-at:}") String ticketsOnSaleAt) {
        this.settings = settings;
        this.ticketsOnSaleAt = ticketsOnSaleAt.isBlank() ? null : LocalDateTime.parse(ticketsOnSaleAt.strip());
    }

    public RecapSettingsView current() {
        return settings.findById(RecapSettings.ID).map(RecapSettings::view)
                // A date set on the server turns priority access on, as before this page existed
                .orElseGet(() -> new RecapSettingsView(NEXT_GATES_OPEN_AT, NEXT_DATES, LOCATION, null, ticketsOnSaleAt,
                        ticketsOnSaleAt != null));
    }

    RecapSettingsView save(RecapSettingsView view) {
        RecapSettingsView clean = new RecapSettingsView(view.nextGatesOpenAt(), text(view.nextDates()), text(view.location()),
                url(view.ticketsUrl()), view.ticketsOnSaleAt(), view.priorityAccess());
        if (clean.priorityAccess() && clean.ticketsOnSaleAt() == null) {
            throw bad("Set when the tickets go on sale to turn priority access on");
        }
        return settings.save(new RecapSettings(clean)).view();
    }

    private static String text(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private static String url(String value) {
        String url = text(value);
        if (url != null && !url.matches("(?i)https?://[^\\s]+")) {
            throw bad("The tickets link must start with https://");
        }
        return url;
    }

    private static ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
