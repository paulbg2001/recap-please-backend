package com.recapplease.raffle;

final class Emails {

    private Emails() {
    }

    /** "andrei@gmail.com" → "an***@gmail.com"; null when the entry is gone. */
    static String mask(String email) {
        if (email == null) {
            return null;
        }
        int at = email.lastIndexOf('@');
        // A short name shows only its first letter, or nothing would be hidden
        int shown = Math.min(at > 2 ? 2 : 1, Math.max(at, 0));
        return email.substring(0, shown) + "***" + email.substring(Math.max(at, 0));
    }
}
