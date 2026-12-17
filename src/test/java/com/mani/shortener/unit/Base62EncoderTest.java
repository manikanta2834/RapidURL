package com.mani.shortener.unit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.mani.shortener.id.Base62Encoder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class Base62EncoderTest {

    @Test
    void shouldEncodeKnownBoundaryValues() {
        assertThat(Base62Encoder.encode(0)).isEqualTo("0");
        assertThat(Base62Encoder.encode(61)).isEqualTo("Z");
        assertThat(Base62Encoder.encode(62)).isEqualTo("10");
        assertThat(Base62Encoder.encode(100_000_000L)).isEqualTo("6LAze");
    }

    @ParameterizedTest
    @ValueSource(longs = {0L, 1L, 61L, 62L, 12345L, 100_000_000L, 999_999_999L, Long.MAX_VALUE})
    void shouldRoundTripEncodeAndDecode(long value) {
        String encoded = Base62Encoder.encode(value);
        long decoded = Base62Encoder.decode(encoded);
        assertThat(decoded).isEqualTo(value);
    }

    @Test
    void shouldRejectNegativeAndInvalidInputs() {
        assertThatThrownBy(() -> Base62Encoder.encode(-1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Base62Encoder.decode(""))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Base62Encoder.decode("abc$123"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
