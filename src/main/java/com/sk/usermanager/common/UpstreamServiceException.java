package com.sk.usermanager.common;

/** An outbound call to a public REST/SOAP service failed (timeout, 5xx, fault...). */
public class UpstreamServiceException extends RuntimeException {

    public UpstreamServiceException(String message, Throwable cause) {
        super(message, cause);
    }

    public UpstreamServiceException(String message) {
        super(message);
    }
}
