package com.mani.shortener.security;

import jakarta.servlet.http.HttpServletRequest;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Resolves the real client IP address while preventing X-Forwarded-For spoofing.
 * Forwarded headers are trusted only when the immediate peer is within configured trusted proxy CIDRs.
 */
@Component
public class ClientIpResolver {

    private final List<CidrBlock> trustedProxies;

    public ClientIpResolver(
            @Value("${app.security.trusted-proxy-cidrs:127.0.0.1/32,::1/128,172.16.0.0/12,10.0.0.0/8}") String cidrs) {
        this.trustedProxies = parseCidrs(cidrs);
    }

    public String resolve(HttpServletRequest request) {
        String remoteAddr = request.getRemoteAddr();
        if (!isTrustedProxy(remoteAddr)) {
            return remoteAddr;
        }

        String cfConnectingIp = request.getHeader("CF-Connecting-IP");
        if (isValidIpLiteral(cfConnectingIp)) {
            return cfConnectingIp.trim();
        }

        String xff = request.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            String[] parts = xff.split(",");
            // Walk right-to-left skipping trusted proxies and rejecting malformed entries.
            for (int i = parts.length - 1; i >= 0; i--) {
                String candidate = parts[i].trim();
                if (isValidIpLiteral(candidate) && !isTrustedProxy(candidate)) {
                    return candidate;
                }
            }
            String first = parts[0].trim();
            if (isValidIpLiteral(first)) {
                return first;
            }
        }

        String realIp = request.getHeader("X-Real-IP");
        if (isValidIpLiteral(realIp)) {
            return realIp.trim();
        }
        return remoteAddr;
    }

    boolean isTrustedProxy(String ip) {
        if (ip == null || ip.isBlank()) {
            return false;
        }
        try {
            InetAddress addr = InetAddress.getByName(ip.trim());
            for (CidrBlock cidr : trustedProxies) {
                if (cidr.matches(addr)) {
                    return true;
                }
            }
        } catch (UnknownHostException ignored) {
            return false;
        }
        return false;
    }

    private static boolean isValidIpLiteral(String ip) {
        if (ip == null || ip.isBlank()) {
            return false;
        }
        String trimmed = ip.trim();
        // Accept only IPv4/IPv6 literal characters (with '.' or ':') so hostnames and integer IPs never trigger DNS/resolution.
        boolean hasSeparator = trimmed.indexOf(':') >= 0 || trimmed.indexOf('.') >= 0;
        if (!hasSeparator || !trimmed.matches("^[0-9a-fA-F:.]+$")) {
            return false;
        }
        try {
            InetAddress.getByName(trimmed);
            return true;
        } catch (UnknownHostException ignored) {
            return false;
        }
    }

    private List<CidrBlock> parseCidrs(String raw) {
        List<CidrBlock> blocks = new ArrayList<>();
        if (raw == null || raw.isBlank()) {
            return blocks;
        }
        for (String entry : raw.split(",")) {
            String trimmed = entry.trim();
            if (!trimmed.isEmpty()) {
                blocks.add(CidrBlock.parse(trimmed));
            }
        }
        return blocks;
    }

    private record CidrBlock(byte[] networkBytes, int prefixLength) {

        static CidrBlock parse(String cidr) {
            try {
                String[] parts = cidr.split("/");
                InetAddress addr = InetAddress.getByName(parts[0].trim());
                byte[] bytes = addr.getAddress();
                int prefix = parts.length == 2
                        ? Integer.parseInt(parts[1].trim())
                        : bytes.length * 8;
                return new CidrBlock(bytes, prefix);
            } catch (UnknownHostException | NumberFormatException ex) {
                throw new IllegalArgumentException("Invalid CIDR: " + cidr, ex);
            }
        }

        boolean matches(InetAddress candidate) {
            byte[] candBytes = candidate.getAddress();
            if (candBytes.length != networkBytes.length) {
                return false;
            }
            int fullBytes = prefixLength / 8;
            int remainingBits = prefixLength % 8;

            for (int i = 0; i < fullBytes; i++) {
                if (candBytes[i] != networkBytes[i]) {
                    return false;
                }
            }
            if (remainingBits > 0) {
                int mask = (0xFF << (8 - remainingBits)) & 0xFF;
                return (candBytes[fullBytes] & mask) == (networkBytes[fullBytes] & mask);
            }
            return true;
        }
    }
}
