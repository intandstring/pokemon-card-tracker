package com.pokedex.core.error;

/** Maps to 400. Used for unknown lookup codes and invalid arguments. */
public class BadRequestException extends RuntimeException {

    public BadRequestException(String message) {
        super(message);
    }
}
