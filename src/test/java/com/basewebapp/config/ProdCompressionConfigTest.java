package com.basewebapp.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.web.server.MimeMappings;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

/**
 * Il profilo prod comprime i file del frontend: il tipo che il server dà a ogni estensione deve stare nell'elenco di
 * {@code server.compression.mime-types}. I file JavaScript, per esempio, sono {@code text/javascript}.
 */
class ProdCompressionConfigTest {

    @ParameterizedTest
    @ValueSource(strings = { "html", "css", "js", "json", "svg", "txt" })
    void prodProfileShouldCompressFrontendFiles(String extension) throws IOException {
        PropertySource<?> prod = new YamlPropertySourceLoader()
            .load("application-prod", new ClassPathResource("config/application-prod.yml"))
            .getFirst();

        assertThat(prod.getProperty("server.compression.enabled")).isEqualTo(true);
        assertThat(String.valueOf(prod.getProperty("server.compression.mime-types")).split(",")).contains(
            MimeMappings.DEFAULT.get(extension)
        );
    }
}
