package com.recapplease.auth;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Secrets come from environment variables. A blank jwtSecret or organizerPassword is replaced by a random one. */
@ConfigurationProperties("app.auth")
record AuthProperties(String jwtSecret, String organizerUsername, String organizerPassword, String demoPassword) {

    /** Secrets must not end up in a log by accident. */
    @Override
    public String toString() {
        return "AuthProperties[organizerUsername=" + organizerUsername + "]";
    }
}
