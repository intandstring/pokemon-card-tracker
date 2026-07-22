package com.pokedex.catalog.sync;

/** Raised when the upstream catalog cannot be read; surfaces as a 502 to the client. */
public class CatalogSyncException extends RuntimeException {

    public CatalogSyncException(String message, Throwable cause) {
        super(message, cause);
    }

    public CatalogSyncException(String message) {
        super(message);
    }
}
