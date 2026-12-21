package com.mani.shortener.security;

import com.mani.shortener.exception.InvalidUrlException;
import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;
import java.util.Locale;
import org.springframework.stereotype.Service;

/**
 * Validates outbound webhook URLs with strict SSRF protections (HTTPS only + public IP resolution).
 */
@Service
public class WebhookUrlValidator {

    private static final int MAX_LENGTH = 2048;

    public String validate(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            throw new InvalidUrlException("Webhook URL must not be blank");
        }
        String trimmed = rawUrl.trim();
        if (trimmed.length() > MAX_LENGTH) {
            throw new InvalidUrlException("Webhook URL exceeds 2048 characters");
        }

        URI uri;
        try {
            uri = new URI(trimmed);
        } catch (URISyntaxException ex) {
            throw new InvalidUrlException("Malformed webhook URL");
        }

        String scheme = uri.getScheme();
        if (scheme == null || !"https".equals(scheme.toLowerCase(Locale.ROOT))) {
            throw new InvalidUrlException("Webhook URL must use https scheme");
        }

        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new InvalidUrlException("Webhook URL must include a valid host");
        }

        try {
            InetAddress[] resolved = InetAddress.getAllByName(host);
            for (InetAddress addr : resolved) {
                if (isRestrictedAddress(addr)) {
                    throw new InvalidUrlException("Webhook host resolves to a restricted private or loopback IP");
                }
            }
        } catch (UnknownHostException ex) {
            throw new InvalidUrlException("Webhook host could not be resolved");
        }

        return uri.toString();
    }

    private boolean isRestrictedAddress(InetAddress addr) {
        return addr.isLoopbackAddress()
                || addr.isSiteLocalAddress()
                || addr.isLinkLocalAddress()
                || addr.isAnyLocalAddress()
                || addr.isMulticastAddress();
    }
}
