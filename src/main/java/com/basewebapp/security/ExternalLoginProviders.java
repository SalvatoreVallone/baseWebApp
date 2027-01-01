package com.basewebapp.security;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.security.oauth2.client.registration.ClientRegistration;

/**
 * I provider esterni attivi (B13), vuoto se non c'è nessuna credenziale.
 *
 * <p>Non implementa di proposito {@code ClientRegistrationRepository}: un bean di quel tipo accenderebbe
 * l'autoconfigurazione di Spring Boot, che conserva in memoria i token del provider.</p>
 */
public class ExternalLoginProviders {

    private final Map<String, ClientRegistration> registrations = new LinkedHashMap<>();

    public ExternalLoginProviders(Collection<ClientRegistration> registrations) {
        registrations.forEach(registration -> this.registrations.put(registration.getRegistrationId(), registration));
    }

    /**
     * Gli identificatori dei provider attivi.
     *
     * @return gli identificatori, per esempio {@code google}
     */
    public List<String> ids() {
        return List.copyOf(registrations.keySet());
    }

    /**
     * Dice se un provider si può usare.
     *
     * @param provider identificatore ricevuto dal client
     * @return vero se esiste ed è attivo
     */
    public boolean isActive(String provider) {
        return registrations.containsKey(provider);
    }

    /**
     * La definizione di un provider. Contiene il segreto dell'app: non va scritta nei log.
     *
     * @param provider identificatore del provider
     * @return la definizione, {@code null} se non esiste o è spento, come vuole Spring Security
     */
    public ClientRegistration find(String provider) {
        return registrations.get(provider);
    }
}
