package com.recapplease.lineup;

import com.recapplease.lineup.ProgramCsv.Row;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** What was played at each set, from setlists.csv: the songs of a set in order, one per line. */
@Service
public class Setlists {

    static final String HEADER = "artist,stage,startsAt,title,minutes";
    private static final String FILE = "setlists.csv";
    private static final int MINUTES = 4;

    public record SongView(String title, LocalDateTime startsAt, LocalDateTime endsAt) {
    }

    public record Setlist(long slotId, List<SongView> songs) {
    }

    public record Imported(int sets, int songs) {
    }

    private final SongRepository songs;
    private final SlotRepository slots;

    Setlists(SongRepository songs, SlotRepository slots) {
        this.songs = songs;
        this.slots = slots;
    }

    /** Only the sets whose songs are known. */
    @Transactional(readOnly = true)
    public List<Setlist> all() {
        Map<Long, List<SongView>> bySlot = new LinkedHashMap<>();
        for (Song song : songs.findAll(Sort.by("startsAt", "id"))) {
            bySlot.computeIfAbsent(song.getSlotId(), id -> new ArrayList<>())
                    .add(new SongView(song.getTitle(), song.getStartsAt(), song.getEndsAt()));
        }
        return bySlot.entrySet().stream().map(e -> new Setlist(e.getKey(), e.getValue())).toList();
    }

    /** Replaces every setlist, or changes nothing when a line is wrong. */
    @Transactional
    public Imported replace(byte[] csv) {
        List<Slot> program = slots.findAll();
        Map<Slot, List<Row>> bySlot = new LinkedHashMap<>();
        for (Row row : ProgramCsv.rows(FILE, csv, HEADER)) {
            bySlot.computeIfAbsent(slot(row, program), s -> new ArrayList<>()).add(row);
        }
        List<Song> all = bySlot.entrySet().stream().flatMap(e -> timed(e.getKey(), e.getValue()).stream()).toList();
        songs.deleteAllInBatch();
        songs.saveAll(all);
        return new Imported(bySlot.size(), all.size());
    }

    private static Slot slot(Row row, List<Slot> program) {
        String artist = row.required(0, "artist");
        String stage = row.required(1, "stage");
        LocalDateTime startsAt = ProgramCsv.dateTime(row, 2, "startsAt");
        return program.stream()
                .filter(s -> s.getArtist().equalsIgnoreCase(artist) && s.getStage().getName().equalsIgnoreCase(stage)
                        && s.getStartsAt().equals(startsAt))
                .findFirst()
                .orElseThrow(() -> row.error("no set of " + artist + " at " + stage + " at " + row.values().get(2) + " in the program"));
    }

    /** From the start of the set: each song as long as its line says or, when no line says, all of them equal. */
    private static List<Song> timed(Slot slot, List<Row> rows) {
        Duration whole = Duration.between(slot.getStartsAt(), slot.getEndsAt());
        boolean isTimed = !rows.getFirst().values().get(MINUTES).isEmpty();
        List<Song> result = new ArrayList<>();
        Duration from = Duration.ZERO;
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            if (row.values().get(MINUTES).isEmpty() == isTimed) {
                throw row.error("give minutes for every song of a set, or for none");
            }
            Duration to = isTimed ? from.plus(length(row)) : whole.multipliedBy(i + 1).dividedBy(rows.size());
            if (to.compareTo(whole) > 0) {
                throw row.error("the songs last longer than the set");
            }
            result.add(new Song(slot.getId(), row.required(3, "title"), at(slot, from), at(slot, to)));
            from = to;
        }
        return result;
    }

    private static LocalDateTime at(Slot slot, Duration after) {
        return slot.getStartsAt().plusSeconds(after.toSeconds());
    }

    private static Duration length(Row row) {
        String text = row.values().get(MINUTES);
        try {
            double minutes = Double.parseDouble(text);
            if (minutes > 0 && minutes <= 60) {
                return Duration.ofSeconds(Math.round(minutes * 60));
            }
        } catch (NumberFormatException e) {
            // Said below
        }
        throw row.error("invalid minutes '" + text + "' (use 3.5)");
    }
}
