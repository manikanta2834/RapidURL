package com.mani.shortener.id;

/**
 * Strategy interface for generating globally unique, non-negative numeric IDs.
 */
public interface IdGenerator {
    long nextId();
}
