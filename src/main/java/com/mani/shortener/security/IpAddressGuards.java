package com.mani.shortener.security;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Arrays;

/**
 * Shared IP-range guard blocking private, loopback, link-local, CGNAT, 0.0.0.0/8,
 * IPv6 ULA, and IPv4-mapped IPv6 addresses.
 */
public final class IpAddressGuards {

    private IpAddressGuards() {
    }

    public static boolean isRestrictedAddress(InetAddress addr) {
        if (addr == null) {
            return true;
        }
        if (addr.isLoopbackAddress()
                || addr.isSiteLocalAddress()
                || addr.isLinkLocalAddress()
                || addr.isAnyLocalAddress()
                || addr.isMulticastAddress()) {
            return true;
        }

        byte[] bytes = addr.getAddress();
        if (bytes.length == 4) {
            return isRestrictedIpv4(bytes);
        }
        if (bytes.length == 16) {
            // IPv6 Unique Local Address (fc00::/7)
            if ((bytes[0] & 0xFE) == 0xFC) {
                return true;
            }
            // IPv4-mapped IPv6 (::ffff:0:0/96)
            if (isIpv4MappedIpv6(bytes)) {
                try {
                    InetAddress mapped = InetAddress.getByAddress(Arrays.copyOfRange(bytes, 12, 16));
                    return isRestrictedAddress(mapped);
                } catch (UnknownHostException ignored) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean isRestrictedIpv4(byte[] bytes) {
        int b0 = bytes[0] & 0xFF;
        int b1 = bytes[1] & 0xFF;
        // 0.0.0.0/8 ("this network")
        if (b0 == 0) {
            return true;
        }
        // 100.64.0.0/10 (Carrier-Grade NAT / RFC 6598)
        return b0 == 100 && (b1 & 0xC0) == 64;
    }

    private static boolean isIpv4MappedIpv6(byte[] bytes) {
        for (int i = 0; i < 10; i++) {
            if (bytes[i] != 0) {
                return false;
            }
        }
        return (bytes[10] & 0xFF) == 0xFF && (bytes[11] & 0xFF) == 0xFF;
    }
}
