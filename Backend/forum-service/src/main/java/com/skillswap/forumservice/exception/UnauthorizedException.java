package com.skillswap.forumservice.exception;

/** 401 : aucun utilisateur identifié. */
public class UnauthorizedException extends RuntimeException {
    public UnauthorizedException(String message) {
        super(message);
    }
}
