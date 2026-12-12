package com.recapplease.vote;

import java.text.Normalizer;
import java.util.Locale;

/** A name typed by a fan, and the key that makes "Yeat", " yeat " and "YÉAT" the same vote. */
record ArtistName(String text, String key) {

    static ArtistName of(String typed) {
        String text = typed.strip().replaceAll("\\s+", " ");
        String key = Normalizer.normalize(text, Normalizer.Form.NFKD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
        return new ArtistName(text, key.substring(0, Math.min(key.length(), Vote.MAX_KEY)));
    }
}
