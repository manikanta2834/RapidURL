package com.mani.shortener.exception;

public class UrlExpiredException extends RuntimeException {
    public UrlExpiredException(String code) {
        super("Short URL has expired for code: " + code);
    }
}
