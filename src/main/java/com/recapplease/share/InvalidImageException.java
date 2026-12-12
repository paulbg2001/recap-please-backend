package com.recapplease.share;

/** The uploaded poster was refused. The message is shown to the client. */
public class InvalidImageException extends RuntimeException {

    InvalidImageException(String message) {
        super(message);
    }
}
