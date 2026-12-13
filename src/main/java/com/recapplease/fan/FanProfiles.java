package com.recapplease.fan;

import com.recapplease.lineup.FestivalProperties;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class FanProfiles {

    static final int MAX_ARTIST = 60;
    static final int MAX_INSTAGRAM = 30;
    static final int MAX_TIKTOK = 24;
    /** Instagram: letters, digits, dot and underscore, up to 30. TikTok: the same, 2 to 24. */
    private static final Pattern INSTAGRAM = Pattern.compile("[a-z0-9._]{1,30}");
    private static final Pattern TIKTOK = Pattern.compile("[a-z0-9._]{2,24}");

    /** completed: the fan has seen the first-login questions (answered or skipped). */
    public record View(String favouriteArtist, String instagram, String tiktok, boolean completed) {

        static final View NEW = new View(null, null, null, false);
    }

    /** Where to find a fan, for a twin they both said hi to. Null when they gave neither. */
    public record Contact(String instagram, String tiktok) {
    }

    private final FanProfileRepository profiles;
    private final FestivalProperties festival;
    private final Clock clock;

    FanProfiles(FanProfileRepository profiles, FestivalProperties festival, Clock clock) {
        this.profiles = profiles;
        this.festival = festival;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public View of(String fan) {
        return profiles.findById(fan).map(FanProfiles::view).orElse(View.NEW);
    }

    @Transactional
    public View save(String fan, String favouriteArtist, String instagram, String tiktok) {
        FanProfile profile = profiles.findById(fan).orElseGet(() -> new FanProfile(fan));
        profile.update(text(favouriteArtist, MAX_ARTIST, "favourite artist"),
                handle(instagram, INSTAGRAM, "Instagram"), handle(tiktok, TIKTOK, "TikTok"),
                LocalDateTime.ofInstant(clock.instant(), festival.zone()));
        return view(profiles.save(profile));
    }

    /** Null when the fan gave no handle. */
    @Transactional(readOnly = true)
    public Contact contact(String fan) {
        return profiles.findById(fan).filter(p -> p.getInstagram() != null || p.getTiktok() != null)
                .map(p -> new Contact(p.getInstagram(), p.getTiktok())).orElse(null);
    }

    private static View view(FanProfile p) {
        return new View(p.getFavouriteArtist(), p.getInstagram(), p.getTiktok(), true);
    }

    private static String text(String value, int max, String what) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String text = value.strip().replaceAll("\\s+", " ");
        if (text.length() > max) {
            throw bad("The " + what + " is longer than " + max + " letters");
        }
        return text;
    }

    /** "@Some.Name " → "some.name": the form people paste, the form the apps use. */
    static String handle(String value, Pattern allowed, String app) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String handle = value.strip().replaceFirst("^@", "").toLowerCase(Locale.ROOT);
        if (!allowed.matcher(handle).matches()) {
            throw bad("That doesn't look like your " + app + " username");
        }
        return handle;
    }

    private static ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
