package com.recapplease.lineup;

/** An uploaded program file is invalid; the message names the file, line and reason. */
public class ProgramException extends RuntimeException {

    ProgramException(String message) {
        super(message);
    }
}
