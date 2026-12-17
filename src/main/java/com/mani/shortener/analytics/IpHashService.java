package com.mani.shortener.analytics;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Produces one-way salted SHA-256 hashes of client IP addresses so raw IPs are never persisted.
 */
@Service
public class IpHashService {

    private final String salt;

    public IpHashService(@Value("${app.analytics.ip-hash-salt:local-dev-salt}") String salt) {
        this.salt = salt;
    }

    public String hash(String clientIp) {
        String input = salt + ":" + (clientIp == null ? "unknown" : clientIp);
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(bytes);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", ex);
        }
    }
}
