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

    /**
     * Classifica un testo con il primo provider che supporta {@code text-classification}.
     *
     * @param text il testo da classificare, non {@code null}
     * @return la risposta del provider
     * @throws com.basewebapp.platform.ai.ProviderNotFoundException se nessun provider supporta il task
     * @throws com.basewebapp.platform.ai.InferenceException se il provider non completa l'inferenza
     */
    public InferenceResponse classify(String text) {
        return providers.infer(InferenceRequest.of("text-classification", Map.of("text", text)));
    }

    /**
     * L'etichetta più probabile per un testo.
     *
     * @param text il testo da classificare, non {@code null}
     * @return l'etichetta, {@code inconcludente} se il modello non ne ha restituite
     * @throws com.basewebapp.platform.ai.ProviderNotFoundException se nessun provider supporta il task
     * @throws com.basewebapp.platform.ai.InferenceException se il provider non completa l'inferenza
     */
    public String bestLabel(String text) {
        return classify(text).best().map(Prediction::label).orElse("inconcludente");
    }
}
