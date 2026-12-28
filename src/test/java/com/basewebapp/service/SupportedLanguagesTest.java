package com.basewebapp.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Lingua salvata e usata nelle email al posto di quella ricevuta (B11, R1), senza contesto Spring. */
class SupportedLanguagesTest {

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource(
        nullValues = "null",
        value = {
            "it,it",
            "IT,it",
            "it-IT,it",
            "it_IT,it",
            "pt-br,pt-br",
            "pt-BR,pt-br",
            "pt-PT,en",
            "UZ-CYRL-UZ,uz-Cyrl-uz",
            "zz,en",
            "zz-IT,en",
            "-,en",
            "'',en",
            "null,en",
        }
    )
    void shouldUseTheLanguageItsBaseOrTheDefault(String received, String expected) {
        SupportedLanguages languages = new SupportedLanguages(
            List.of("messages_en.properties", "messages_it.properties", "messages_pt_BR.properties", "messages_uz_Cyrl_UZ.properties")
        );

        assertThat(languages.resolve(received)).isEqualTo(expected);
    }

    @Test
    void shouldFindTheLanguagesOfTheApplicationInTheClasspath() {
        SupportedLanguages languages = new SupportedLanguages();

        assertThat(languages.resolve("it-IT")).isEqualTo("it");
        assertThat(languages.resolve("en")).isEqualTo("en");
        assertThat(languages.resolve("zz")).isEqualTo("en");
    }
}
