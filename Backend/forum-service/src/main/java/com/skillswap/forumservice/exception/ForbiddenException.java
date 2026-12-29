package com.skillswap.forumservice.exception;

/** 403 : le membre est connecté mais n'a pas le droit de faire cette action. */
public class ForbiddenException extends RuntimeException {
    public ForbiddenException(String message) {
        super(message);
    }
}
