package com.basewebapp.platform.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class InferenceProviderRegistryTest {

    private static final InferenceProvider VISION = provider("vision", Set.of("image-classification"));

    private static final InferenceProvider ANY = provider("qualunque", Set.of());

    @Test
    void shouldFindProvidersByName() {
        InferenceProviderRegistry registry = new InferenceProviderRegistry(List.of(VISION, ANY), null);

        assertThat(registry.names()).containsExactly("vision", "qualunque");
        assertThat(registry.find("vision")).hasValue(VISION);
        assertThat(registry.find("inesistente")).isEmpty();
        assertThat(registry.require("vision")).isSameAs(VISION);
    }

    @Test
    void shouldFailWithAClearMessageWhenTheNameIsUnknown() {
        InferenceProviderRegistry registry = new InferenceProviderRegistry(List.of(VISION), null);

        assertThatThrownBy(() -> registry.require("inesistente"))
            .isInstanceOf(ProviderNotFoundException.class)
            .hasMessageContaining("inesistente")
            .hasMessageContaining("[vision]");
    }

    @Test
    void shouldSelectTheFirstProviderSupportingTheTask() {
        InferenceProviderRegistry registry = new InferenceProviderRegistry(List.of(VISION, ANY), null);

        assertThat(registry.forTask("image-classification")).isSameAs(VISION);
        assertThat(registry.forTask("altro")).isSameAs(ANY);
    }

    @Test
    void shouldPreferTheDefaultProviderForATask() {
        InferenceProviderRegistry registry = new InferenceProviderRegistry(List.of(VISION, ANY), "qualunque");

        assertThat(registry.defaultProvider()).hasValue(ANY);
        assertThat(registry.forTask("image-classification")).as("il default supporta ogni task e viene valutato per primo").isSameAs(ANY);
    }

    @Test
    void shouldRejectADefaultProviderThatDoesNotExist() {
        assertThatThrownBy(() -> new InferenceProviderRegistry(List.of(VISION), "assente"))
            .isInstanceOf(ProviderNotFoundException.class)
            .hasMessageContaining("default-provider");
    }

    @Test
    void shouldFailWhenNoProviderSupportsTheTask() {
        InferenceProviderRegistry registry = new InferenceProviderRegistry(List.of(VISION), null);

        assertThatThrownBy(() -> registry.forTask("traduzione"))
            .isInstanceOf(ProviderNotFoundException.class)
            .hasMessageContaining("traduzione");
    }

    @Test
    void shouldKeepTheFirstProviderWhenNamesCollide() {
        InferenceProvider duplicate = provider("vision", Set.of("image-classification"));
        InferenceProviderRegistry registry = new InferenceProviderRegistry(List.of(VISION, duplicate), null);

        assertThat(registry.names()).containsExactly("vision");
        assertThat(registry.require("vision")).isSameAs(VISION);
    }

    @Test
    void shouldInferOnTheProviderMatchingTheRequestTask() {
        InferenceProviderRegistry registry = new InferenceProviderRegistry(List.of(VISION, ANY), null);

        assertThat(registry.infer(InferenceRequest.of("image-classification", Map.of())).provider()).isEqualTo("vision");
    }

    private static InferenceProvider provider(String name, Set<String> tasks) {
        return new InferenceProvider() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public boolean supports(String task) {
                return tasks.isEmpty() || tasks.contains(task);
            }

            @Override
            public InferenceResponse infer(InferenceRequest request) {
                return new InferenceResponse(name, request.task(), List.of(new Prediction("ok", 1.0)), Map.of());
            }
        };
    }
}
