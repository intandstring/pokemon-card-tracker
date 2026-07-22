package com.pokedex.core.error;

/** Maps to 404. */
public class NotFoundException extends RuntimeException {

    public NotFoundException(String message) {
        super(message);
    }

    public static NotFoundException card(String id) {
        return new NotFoundException("No card with id " + id);
    }
}
