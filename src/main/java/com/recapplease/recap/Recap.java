package com.recapplease.recap;

import com.recapplease.matching.Concert;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/** {@code Recap} from the data contract. Saved as JSON, so it stays the same when the program changes. */
record Recap(String id, LocalDateTime createdAt, Festival festival, Integer night, int photoCount,
        List<Concert> concerts, int totalMinutes, String favoriteStage, Map<String, Integer> minutesByStage,
        LatestPhoto latestPhoto, Peak peak, Persona persona, Quiz quiz, Crowd crowd, Presale presale) {

    record Festival(String name, int year, int nights) {
    }

    record LatestPhoto(LocalDateTime at, int night, String artist, String stage) {
    }

    record Peak(LocalDateTime at, int photos, String artist, String stage) {
    }

    record Persona(PersonaKey key, String name, String line) {
    }

    record Quiz(String answer, int minutes, int nights, List<String> options) {
    }

    record Crowd(int yourSets, int averageSets, int percentile) {
    }

    /** Filled in by N1; null until then. */
    record Presale(String code, LocalDateTime expiresAt) {
    }
}
