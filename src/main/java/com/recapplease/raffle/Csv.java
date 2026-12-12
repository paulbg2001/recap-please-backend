package com.recapplease.raffle;

final class Csv {

    private Csv() {
    }

    /** Quoted; text that a spreadsheet would run as a formula gets a leading apostrophe. */
    static String cell(String text) {
        String safe = !text.isEmpty() && "=+-@\t\r".indexOf(text.charAt(0)) >= 0 ? "'" + text : text;
        return '"' + safe.replace("\"", "\"\"") + '"';
    }
}
