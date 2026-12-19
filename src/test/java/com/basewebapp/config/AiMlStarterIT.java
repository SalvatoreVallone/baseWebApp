package com.basewebapp.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.basewebapp.IntegrationTest;
import com.basewebapp.platform.ai.InferenceProviderRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Starter AI/ML nel contesto completo dell'applicazione (B5, D7-B, AC12): l'auto-configuration
 * dello starter è attiva e convive con la configurazione della base.
 */
@IntegrationTest
class AiMlStarterIT {

    @Autowired
    private InferenceProviderRegistry inferenceProviderRegistry;

    @Test
    void contextShouldContainTheInferenceProviderRegistry() {
        assertThat(inferenceProviderRegistry.names()).containsExactly("mock");
    }
}
