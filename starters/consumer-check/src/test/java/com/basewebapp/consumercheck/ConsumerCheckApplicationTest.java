package com.basewebapp.consumercheck;

import static org.assertj.core.api.Assertions.assertThat;

import com.basewebapp.platform.ai.InferenceProviderRegistry;
import com.basewebapp.platform.ai.InferenceResponse;
import com.basewebapp.platform.ai.MockInferenceProvider;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/** Avvia il contesto con lo starter risolto dal repository e verifica l'auto-configuration (B4b, R5). */
@SpringBootTest
class ConsumerCheckApplicationTest {

    @Autowired
    private InferenceProviderRegistry registry;

    @Autowired
    private ClassificationService service;

    @Test
    void shouldAutoConfigureTheRegistryWithTheMockProvider() {
        assertThat(registry.names()).containsExactly("mock");
        assertThat(registry.require("mock")).isInstanceOf(MockInferenceProvider.class);
    }

    @Test
    void shouldAnswerAnInferenceThroughTheRegistry() {
        InferenceResponse response = service.classify("ciao");

        assertThat(response.provider()).isEqualTo("mock");
        assertThat(response.task()).isEqualTo("text-classification");
        assertThat(response.predictions()).isNotEmpty();
        assertThat(service.bestLabel("ciao")).isEqualTo("mock-label");
    }
}
