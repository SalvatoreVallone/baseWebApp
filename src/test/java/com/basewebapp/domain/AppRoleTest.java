package com.basewebapp.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Forma in cui si salvano nome e descrizione di un ruolo (B9b). */
class AppRoleTest {

    @ParameterizedTest
    @ValueSource(
        strings = { "One two", " One  two ", "One\ntwo", "One\r\ntwo\n", "One\t \ttwo", "One\u00A0two", "One\u2028two", "One\u2029two" }
    )
    void spacesLineBreaksAndTabsShouldBecomeOneSpace(String text) {
        assertThat(AppRole.normalizeText(text)).isEqualTo("One two").matches(AppRole.TEXT_REGEX);
    }

    @ParameterizedTest
    @ValueSource(strings = { "One\u0000two", "One\u001Btwo", "One\u200Dtwo", "One\u202Etwo" })
    void otherControlCharactersShouldStayAndBeRefused(String text) {
        assertThat(AppRole.normalizeText(text)).isEqualTo(text).doesNotMatch(AppRole.TEXT_REGEX);
    }

    @ParameterizedTest
    @NullSource
    void missingTextShouldStayMissing(String text) {
        assertThat(AppRole.normalizeText(text)).isNull();
    }
}
