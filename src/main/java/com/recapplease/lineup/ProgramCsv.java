package com.recapplease.lineup;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Parses and validates the two program files. Builds unsaved entities, touches nothing else. */
final class ProgramCsv {

    record Program(List<Stage> stages, List<Slot> slots) {
    }

    private record Row(String file, int line, List<String> values) {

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

    static Program parse(byte[] stagesCsv, byte[] slotsCsv) {
        Map<String, Stage> stages = new LinkedHashMap<>();
        for (Row row : rows(STAGES_FILE, stagesCsv, "name,type,lat,lng,radiusMeters,sponsor")) {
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
            throw row.error("unknown type '" + typeName + "' (use STAGE or SPONSOR_ZONE)");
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
        return new Stage(name, type, lat, lng, radius, row.optional(5));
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

    private static LocalDateTime dateTime(Row row, int column, String name) {
        String text = row.required(column, name);
        try {
            return LocalDateTime.parse(text);
        } catch (DateTimeParseException e) {
            throw row.error("invalid " + name + " '" + text + "' (use 2026-07-08T23:00:00)");
        }
    }

    /** Data rows after the header. Line numbers are those of the file, the header being line 1. */
    private static List<Row> rows(String file, byte[] content, String header) {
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
        List<String> expected = List.of(header.split(","));
        if (lines.isEmpty() || !split(file, 1, lines.getFirst()).equals(expected)) {
            throw new ProgramException(file + " line 1: header must be " + header);
        }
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
