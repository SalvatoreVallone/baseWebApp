package com.basewebapp.consumercheck;

import com.basewebapp.platform.ai.InferenceProviderRegistry;
import com.basewebapp.platform.ai.InferenceRequest;
import com.basewebapp.platform.ai.InferenceResponse;
import com.basewebapp.platform.ai.Prediction;
import java.util.Map;
import org.springframework.stereotype.Service;

/** Usa il registry dello starter come nell'esempio del README: basta la dipendenza. */
@Service
public class ClassificationService {

    private final InferenceProviderRegistry providers;

    public ClassificationService(InferenceProviderRegistry providers) {
        this.providers = providers;
    }

    public InferenceResponse classify(String text) {
        return providers.infer(InferenceRequest.of("text-classification", Map.of("text", text)));
    }

    public String bestLabel(String text) {
        return classify(text).best().map(Prediction::label).orElse("inconcludente");
    }
}
