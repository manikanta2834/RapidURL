package com.mani.shortener.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/**
 * Persistent URL mapping entity stored in PostgreSQL.
 */
@Entity
@Table(name = "url_mappings")
public class UrlMapping {

    @Id
    private Long id;

    @Column(nullable = false, unique = true, length = 16)
    private String code;

    @Column(name = "long_url", nullable = false, length = 2048)
    private String longUrl;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "is_custom_alias", nullable = false)
    private boolean customAlias;

    @Column(name = "category", length = 32)
    private String category;

    @Column(name = "user_id")
    private UUID userId;

    protected UrlMapping() {
        // JPA
    }

    public UrlMapping(Long id, String code, String longUrl, Instant createdAt, Instant expiresAt) {
        this(id, code, longUrl, createdAt, expiresAt, false, null, null);
    }

    public UrlMapping(
            Long id,
            String code,
            String longUrl,
            Instant createdAt,
            Instant expiresAt,
            boolean customAlias,
            String category) {
        this(id, code, longUrl, createdAt, expiresAt, customAlias, category, null);
    }

    public UrlMapping(
            Long id,
            String code,
            String longUrl,
            Instant createdAt,
            Instant expiresAt,
            boolean customAlias,
            String category,
            UUID userId) {
        this.id = id;
        this.code = code;
        this.longUrl = longUrl;
        this.createdAt = createdAt;
        this.expiresAt = expiresAt;
        this.customAlias = customAlias;
        this.category = category;
        this.userId = userId;
    }

    public boolean isExpired(Instant now) {
        return expiresAt != null && !expiresAt.isAfter(now);
    }

    public void updateDestinationAndExpiry(String longUrl, Instant expiresAt) {
        this.longUrl = longUrl;
        this.expiresAt = expiresAt;
    }

    public Long getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public String getLongUrl() {
        return longUrl;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public boolean isCustomAlias() {
        return customAlias;
    }

    public String getCategory() {
        return category;
    }

    public UUID getUserId() {
        return userId;
    }
}
