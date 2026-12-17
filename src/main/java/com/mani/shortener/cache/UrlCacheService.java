package com.mani.shortener.cache;

import java.time.Instant;

/**
 * Cache abstraction for shortened URL lookups with negative caching and bounded TTLs.
 */
public interface UrlCacheService {

    sealed interface LookupResult permits LookupResult.Hit, LookupResult.NegativeHit, LookupResult.Miss {
        record Hit(String longUrl, Instant expiresAt) implements LookupResult {}
        record NegativeHit() implements LookupResult {}
        record Miss() implements LookupResult {}
    }

    LookupResult get(String code);

    void put(String code, String longUrl, Instant expiresAt);

    void putNegative(String code);

    void evict(String code);
}
