package com.skillswap.forumservice.exception;

/** 503 : un service appelé en synchrone (skill-service) ne répond pas. */
public class ServiceUnavailableException extends RuntimeException {
    public ServiceUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
