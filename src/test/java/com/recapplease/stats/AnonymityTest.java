package com.recapplease.stats;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class AnonymityTest {

    @ParameterizedTest
    @ValueSource(longs = {0, 1, 9})
    void hidesValuesFromFewerThanTenFans(long fans) {
        assertThat(Anonymity.hideIfFew(fans, 42)).isNull();
    }

    @Test
    void keepsValuesFromTenFansUp() {
        assertThat(Anonymity.hideIfFew(10, 42)).isEqualTo(42);
        assertThat(Anonymity.hideIfFew(300, 42)).isEqualTo(42);
    }
}
