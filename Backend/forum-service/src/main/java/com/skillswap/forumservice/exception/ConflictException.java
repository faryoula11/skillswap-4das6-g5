package com.skillswap.forumservice.exception;

/** 409 : l'action est contraire à une règle métier (sujet fermé, déjà signalé...). */
public class ConflictException extends RuntimeException {
    public ConflictException(String message) {
        super(message);
    }
}
