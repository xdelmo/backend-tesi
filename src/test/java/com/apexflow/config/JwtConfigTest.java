package com.apexflow.config;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtConfigTest {

    @Test
    void segretoCortoBloccaAvvio() {
        assertThatThrownBy(() -> new JwtConfig("trentuno-byte-non-bastano-mai!!"))
                .isInstanceOf(IllegalStateException.class);
    }
}
