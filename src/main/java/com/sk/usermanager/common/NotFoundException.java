package com.sk.usermanager.common;

/** The thing asked for (for example a country) does not exist. */
public class NotFoundException extends RuntimeException {

    public NotFoundException(String message) {
        super(message);
    }
}
