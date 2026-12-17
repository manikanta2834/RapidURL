package com.mani.shortener.exception;

public class CodeConflictException extends RuntimeException {
    public CodeConflictException(String message, Throwable cause) {
        super(message, cause);
    }
}
