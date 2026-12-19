package com.basewebapp.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.basewebapp.platform.ai.AiMlIntegrationAutoConfiguration;
import com.basewebapp.platform.ai.InferenceProviderRegistry;
import java.io.IOException;
import java.util.Arrays;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.EnumerablePropertySource;
import org.springframework.core.io.ClassPathResource;

/**
 * Starter AI/ML nella base (B5, D7-B, AC12): la dipendenza basta per avere un
 * {@link InferenceProviderRegistry}; con le proprietà {@code platform.ai.*} di
 * {@code application-prod.yml} il provider mock non è registrato.
 *
 * <p>Contesto minimo con la sola auto-configuration dello starter: gira senza Docker. Il contesto
 * completo dell'applicazione lo verifica {@code AiMlStarterIT}.</p>
 */
class AiMlStarterConfigurationTest {

    private static final String PLATFORM_AI_PREFIX = "platform.ai.";

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner().withConfiguration(
        AutoConfigurations.of(AiMlIntegrationAutoConfiguration.class)
    );

    @Test
    void withoutProdPropertiesTheMockProviderIsRegistered() {
        contextRunner.run(context -> {
            assertThat(context).hasSingleBean(InferenceProviderRegistry.class);
            assertThat(context.getBean(InferenceProviderRegistry.class).names()).containsExactly("mock");
        });
    }

    @Test
    void withProdPropertiesTheMockProviderIsNotRegistered() throws IOException {
        Map<String, Object> prod = prodPlatformAiProperties();
        assertThat(prod).containsEntry("platform.ai.mock.enabled", false);

        contextRunner
            .withPropertyValues(
                prod
                    .entrySet()
                    .stream()
                    .map(e -> e.getKey() + "=" + e.getValue())
                    .toArray(String[]::new)
            )
            .run(context -> {
                assertThat(context).hasSingleBean(InferenceProviderRegistry.class);
                assertThat(context.getBean(InferenceProviderRegistry.class).names()).isEmpty();
            });
    }

    /** Tutte le chiavi {@code platform.ai.*} di {@code application-prod.yml}, senza elencarle. */
    private static Map<String, Object> prodPlatformAiProperties() throws IOException {
        return new YamlPropertySourceLoader()
            .load("application-prod", new ClassPathResource("config/application-prod.yml"))
            .stream()
            .filter(EnumerablePropertySource.class::isInstance)
            .map(EnumerablePropertySource.class::cast)
            .flatMap(source ->
                Arrays.stream(source.getPropertyNames())
                    .filter(name -> name.startsWith(PLATFORM_AI_PREFIX))
                    .map(name -> Map.entry(name, source.getProperty(name)))
            )
            .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }
}
