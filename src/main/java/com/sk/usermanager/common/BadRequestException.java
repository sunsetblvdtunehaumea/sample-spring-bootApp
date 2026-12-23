package com.sk.usermanager.common;

/** The caller sent something invalid (reported as HTTP 400). */
public class BadRequestException extends RuntimeException {

    public BadRequestException(String message) {
        super(message);
    }
}
