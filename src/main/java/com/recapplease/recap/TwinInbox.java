package com.recapplease.recap;

import com.recapplease.fan.FanProfiles;
import com.recapplease.lineup.FestivalProperties;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * The twins who said hi to a fan, waiting for a yes or a no, and the ones they are connected with. A twin is an anonId
 * until both said yes; then each sees the Instagram or TikTok the other one gave.
 */
@Service
class TwinInbox {

    /** A twin said hi. sharedSets: sets in common when they did. */
    record Request(long id, String anonId, Integer sharedSets, LocalDateTime at) {
    }

    /** contact: null when the other fan gave neither Instagram nor TikTok. */
    record Connection(String anonId, Integer sharedSets, FanProfiles.Contact contact, LocalDateTime at) {
    }

    record Inbox(List<Request> requests, List<Connection> connections) {
    }

    private final TwinWaveRepository waves;
    private final FanProfiles fans;
    private final FestivalProperties festival;

    TwinInbox(TwinWaveRepository waves, FanProfiles fans, FestivalProperties festival) {
        this.waves = waves;
        this.fans = fans;
        this.festival = festival;
    }

    @Transactional(readOnly = true)
    Inbox of(String fan) {
        List<Request> requests = waves.findByToFanAndStatusOrderByAtDesc(fan, TwinWave.Status.PENDING).stream()
                .map(w -> new Request(w.getId(), Twins.anonId(w.getFromFan()), w.getSharedSets(), w.getAt())).toList();
        // Both said hi: two accepted waves, one connection
        Set<String> seen = new HashSet<>();
        List<Connection> connections = new ArrayList<>();
        waves.findByStatusAndFromFanOrStatusAndToFan(TwinWave.Status.ACCEPTED, fan, TwinWave.Status.ACCEPTED, fan).stream()
                .sorted(Comparator.comparing(TwinWave::getAt).reversed())
                .forEach(w -> {
                    String other = w.getFromFan().equals(fan) ? w.getToFan() : w.getFromFan();
                    if (seen.add(other)) {
                        connections.add(new Connection(Twins.anonId(other), w.getSharedSets(), fans.contact(other),
                                w.getAnsweredAt() != null ? w.getAnsweredAt() : w.getAt()));
                    }
                });
        return new Inbox(requests, connections);
    }

    /** Only the fan who was waved at answers, once. */
    @Transactional
    Inbox answer(String fan, long id, boolean accept) {
        TwinWave wave = waves.findById(id).filter(w -> w.getToFan().equals(fan))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No such wave"));
        if (wave.getStatus() == TwinWave.Status.PENDING) {
            wave.answer(accept, LocalDateTime.now(festival.zone()));
            waves.save(wave);
        }
        return of(fan);
    }
}
