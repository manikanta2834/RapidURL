package com.mani.shortener.id;

/**
 * Stateless Base62 encoder/decoder using alphabet [0-9a-zA-Z].
 */
public final class Base62Encoder {

    public static final String ALPHABET = "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ";
    private static final int BASE = ALPHABET.length();

    private Base62Encoder() {
    }

    public static String encode(long value) {
        if (value < 0) {
            throw new IllegalArgumentException("Value must be non-negative: " + value);
        }
        if (value == 0) {
            return "0";
        }
        StringBuilder sb = new StringBuilder();
        long current = value;
        while (current > 0) {
            int remainder = (int) (current % BASE);
            sb.append(ALPHABET.charAt(remainder));
            current /= BASE;
        }
        return sb.reverse().toString();
    }

    public static long decode(String code) {
        if (code == null || code.isEmpty()) {
            throw new IllegalArgumentException("Code must not be null or empty");
        }
        long result = 0;
        for (int i = 0; i < code.length(); i++) {
            int index = ALPHABET.indexOf(code.charAt(i));
            if (index < 0) {
                throw new IllegalArgumentException("Invalid Base62 character: " + code.charAt(i));
            }
            result = Math.addExact(Math.multiplyExact(result, (long) BASE), index);
        }
        return result;
    }
}
