package com.mani.shortener.exception;

/**
 * Raised when a refresh token is missing, expired, revoked, or reused.
 */
public class InvalidRefreshTokenException extends RuntimeException {
    public InvalidRefreshTokenException(String message) {
        super(message);
    }
}
