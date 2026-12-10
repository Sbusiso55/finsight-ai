package com.finsight.exceptions;

/** Thrown when an email has had too many failed sign-in attempts in a short time. */
public class TooManyLoginAttemptsException extends RuntimeException {

    public TooManyLoginAttemptsException() {
        super("Too many failed sign-in attempts");
    }
}
