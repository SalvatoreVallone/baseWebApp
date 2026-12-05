package com.basewebapp.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

/**
 * Il profilo prod legge i forward headers dei proxy fidati (B4, R2): {@code native}, non
 * {@code framework}, e proxy fidati lasciati al default di Tomcat (sovrascrivibili solo da ambiente).
 * Il comportamento a runtime è verificato da {@code ForwardedHeadersIT}.
 */
class ProdForwardHeadersConfigTest {

    @Test
    void prodProfileShouldUseNativeForwardHeadersWithDefaultTrustedProxies() throws IOException {
        List<PropertySource<?>> sources = new YamlPropertySourceLoader().load(
            "application-prod",
            new ClassPathResource("config/application-prod.yml")
        );

        assertThat(sources).hasSize(1);
        PropertySource<?> prod = sources.getFirst();
        assertThat(prod.getProperty("server.forward-headers-strategy")).hasToString("native");
        assertThat(prod.getProperty("server.tomcat.remoteip.internal-proxies")).isNull();
        assertThat(prod.getProperty("server.tomcat.remoteip.trusted-proxies")).isNull();
    }
}
