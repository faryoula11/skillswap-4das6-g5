package com.skillswap.forumservice.exception;

/** 404 : la ressource demandée n'existe pas. */
public class NotFoundException extends RuntimeException {
    public NotFoundException(String message) {
        super(message);
    }
}
