package com.recapplease.lineup;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Parses and validates the program files. Builds unsaved entities, touches nothing else. */
final class ProgramCsv {

    record Program(List<Stage> stages, List<Slot> slots) {
    }

    record Row(String file, int line, List<String> values) {

        ProgramException error(String reason) {
            return new ProgramException(file + " line " + line + ": " + reason);
        }

        String optional(int column) {
            String value = values.get(column);
            if (value.length() > MAX_TEXT_LENGTH) {
                throw error("value longer than " + MAX_TEXT_LENGTH + " characters");
            }
            return value.isEmpty() ? null : value;
        }

        String required(int column, String name) {
            String value = optional(column);
            if (value == null) {
                throw error("missing " + name);
            }
            return value;
        }
    }

    /** Size of the database text columns. */
    private static final int MAX_TEXT_LENGTH = 255;

    private static final String STAGES_FILE = "stages.csv";
    private static final String SLOTS_FILE = "slots.csv";

    private ProgramCsv() {
    }

    /** The columns every stages.csv has; the map editor's export (M1) adds the optional ones after them. */
    static final String STAGES_HEADER = "name,type,lat,lng,radiusMeters,sponsor";
    /** Exports from before the front area. */
    private static final String STAGES_HEADER_NO_FRONT = STAGES_HEADER + ",description,tokens,opensAt,closesAt,active";
    static final String STAGES_HEADER_FULL = STAGES_HEADER_NO_FRONT + ",front";

    static Program parse(byte[] stagesCsv, byte[] slotsCsv) {
        Map<String, Stage> stages = new LinkedHashMap<>();
        for (Row row : rows(STAGES_FILE, stagesCsv, STAGES_HEADER, STAGES_HEADER_NO_FRONT, STAGES_HEADER_FULL)) {
            Stage stage = stage(row);
            if (stages.put(stage.getName(), stage) != null) {
                throw row.error("duplicate stage '" + stage.getName() + "'");
            }
        }
        List<Slot> slots = rows(SLOTS_FILE, slotsCsv, "artist,stage,startsAt,endsAt,spotifyArtistId").stream()
                .map(row -> slot(row, stages))
                .toList();
        return new Program(List.copyOf(stages.values()), slots);
    }

    private static Stage stage(Row row) {
        String name = row.required(0, "name");
        String typeName = row.required(1, "type");
        StageType type;
        try {
            type = StageType.valueOf(typeName);
        } catch (IllegalArgumentException e) {
            throw row.error("unknown type '" + typeName + "' (use STAGE, SPONSOR_ZONE or ACTIVITY)");
        }
        double lat = coordinate(row, 2, "lat", 90);
        double lng = coordinate(row, 3, "lng", 180);
        String radiusText = row.required(4, "radiusMeters");
        int radius;
        try {
            radius = Integer.parseInt(radiusText);
        } catch (NumberFormatException e) {
            throw row.error("invalid radiusMeters '" + radiusText + "'");
        }
        if (radius <= 0) {
            throw row.error("radiusMeters must be positive");
        }
        Stage stage = new Stage(name, type, lat, lng, radius, row.optional(5));
        if (row.values().size() > 6) {
            details(row, stage);
        }
        return stage;
    }

    /** description, tokens, opensAt, closesAt, active: each may be empty. */
    private static void details(Row row, Stage stage) {
        Integer tokens = null;
        String tokensText = row.optional(7);
        if (tokensText != null) {
            try {
                tokens = Integer.parseInt(tokensText);
            } catch (NumberFormatException e) {
                throw row.error("invalid tokens '" + tokensText + "'");
            }
            if (tokens < 0) {
                throw row.error("tokens can't be negative");
            }
        }
        LocalTime opensAt = time(row, 8, "opensAt");
        LocalTime closesAt = time(row, 9, "closesAt");
        if ((opensAt == null) != (closesAt == null)) {
            throw row.error("give both opensAt and closesAt, or neither");
        }
        String active = row.optional(10);
        if (active != null && !active.equalsIgnoreCase("true") && !active.equalsIgnoreCase("false")) {
            throw row.error("active must be true or false, not '" + active + "'");
        }
        stage.details(row.optional(6), tokens, opensAt, closesAt, active == null || Boolean.parseBoolean(active));
        if (row.values().size() > 11 && !row.values().get(11).isEmpty()) {
            front(row, stage);
        }
    }

    private static void front(Row row, Stage stage) {
        List<List<Double>> corners;
        try {
            corners = FrontArea.parse(row.values().get(11));
        } catch (NumberFormatException e) {
            throw row.error("invalid front (use lat lng;lat lng;lat lng)");
        }
        String problem = stage.getType() != StageType.STAGE ? "only stages have a front"
                : FrontArea.problem(corners, stage.getLat(), stage.getLng());
        if (problem != null) {
            throw row.error(problem);
        }
        stage.setFront(corners);
    }

    private static LocalTime time(Row row, int column, String name) {
        String text = row.optional(column);
        if (text == null) {
            return null;
        }
        try {
            return LocalTime.parse(text);
        } catch (DateTimeParseException e) {
            throw row.error("invalid " + name + " '" + text + "' (use 20:00)");
        }
    }

    /** All places as stages.csv, with the optional columns. */
    static String stagesCsv(List<Stage> stages) {
        StringBuilder csv = new StringBuilder(STAGES_HEADER_FULL).append('\n');
        for (Stage s : stages) {
            csv.append(String.join(",",
                    cell(s.getName()), s.getType().name(), String.valueOf(s.getLat()), String.valueOf(s.getLng()),
                    String.valueOf(s.getRadiusMeters()), cell(s.getSponsor()), cell(s.getDescription()),
                    s.getTokens() == null ? "" : s.getTokens().toString(),
                    cell(StageView.hours(s.getOpensAt())), cell(StageView.hours(s.getClosesAt())),
                    String.valueOf(s.isActive()),
                    s.getFront() == null ? "" : FrontArea.text(s.getFront()))).append('\n');
        }
        return csv.toString();
    }

    /** A value in quotes when it holds a comma, a quote or a line break, the way split() reads it back. */
    private static String cell(String value) {
        if (value == null) {
            return "";
        }
        String oneLine = value.replace("\r", " ").replace("\n", " ");
        return oneLine.contains(",") || oneLine.contains("\"")
                ? "\"" + oneLine.replace("\"", "\"\"") + "\""
                : oneLine;
    }

    private static double coordinate(Row row, int column, String name, double limit) {
        String text = row.required(column, name);
        double value;
        try {
            value = Double.parseDouble(text);
        } catch (NumberFormatException e) {
            throw row.error("invalid " + name + " '" + text + "'");
        }
        // Written this way so that NaN is rejected too
        if (!(Math.abs(value) <= limit)) {
            throw row.error(name + " out of range '" + text + "'");
        }
        return value;
    }

    private static Slot slot(Row row, Map<String, Stage> stages) {
        String artist = row.required(0, "artist");
        String stageName = row.required(1, "stage");
        Stage stage = stages.get(stageName);
        if (stage == null) {
            throw row.error("unknown stage '" + stageName + "'");
        }
        LocalDateTime startsAt = dateTime(row, 2, "startsAt");
        LocalDateTime endsAt = dateTime(row, 3, "endsAt");
        if (!endsAt.isAfter(startsAt)) {
            throw row.error("endsAt must be after startsAt");
        }
        return new Slot(artist, stage, startsAt, endsAt, row.optional(4));
    }

    static LocalDateTime dateTime(Row row, int column, String name) {
        String text = row.required(column, name);
        try {
            return LocalDateTime.parse(text);
        } catch (DateTimeParseException e) {
            throw row.error("invalid " + name + " '" + text + "' (use 2026-07-08T23:00:00)");
        }
    }

    /**
     * Data rows after the header, which must be one of the given ones. Line numbers are those of the file,
     * the header being line 1.
     */
    static List<Row> rows(String file, byte[] content, String... headers) {
        String text;
        try {
            text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(content)).toString();
        } catch (CharacterCodingException e) {
            throw new ProgramException(file + ": not a UTF-8 file");
        }
        // Excel starts UTF-8 files with a byte order mark
        if (text.startsWith("﻿")) {
            text = text.substring(1);
        }
        List<String> lines = text.lines().toList();
        List<String> found = lines.isEmpty() ? List.of() : split(file, 1, lines.getFirst());
        List<String> expected = Arrays.stream(headers).map(h -> List.of(h.split(","))).filter(found::equals)
                .findFirst()
                .orElseThrow(() -> new ProgramException(file + " line 1: header must be " + String.join(" or ", headers)));
        List<Row> rows = new ArrayList<>();
        for (int i = 1; i < lines.size(); i++) {
            if (lines.get(i).isBlank()) {
                continue;
            }
            Row row = new Row(file, i + 1, split(file, i + 1, lines.get(i)));
            if (row.values().size() != expected.size()) {
                throw row.error("expected " + expected.size() + " columns, found " + row.values().size());
            }
            rows.add(row);
        }
        if (rows.isEmpty()) {
            throw new ProgramException(file + ": no data rows");
        }
        return rows;
    }

    /** Splits one line on commas; a value in double quotes may contain commas and "" for a quote. */
    private static List<String> split(String file, int line, String text) {
        List<String> values = new ArrayList<>();
        StringBuilder value = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '"') {
                if (quoted && i + 1 < text.length() && text.charAt(i + 1) == '"') {
                    value.append('"');
                    i++;
                } else {
                    quoted = !quoted;
                }
            } else if (c == ',' && !quoted) {
                values.add(value.toString().strip());
                value.setLength(0);
            } else {
                value.append(c);
            }
        }
        if (quoted) {
            throw new ProgramException(file + " line " + line + ": unclosed quote");
        }
        values.add(value.toString().strip());
        return values;
    }
}
