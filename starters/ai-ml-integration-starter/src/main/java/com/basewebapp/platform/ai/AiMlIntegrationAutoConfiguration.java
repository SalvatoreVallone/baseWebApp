package com.basewebapp.platform.ai;

import java.net.http.HttpClient;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * Auto-configuration dello starter: basta la dipendenza sul classpath perché l'applicazione trovi
 * un {@link InferenceProviderRegistry} pronto, popolato dai provider dichiarati in
 * {@code platform.ai.*} e dai bean {@link InferenceProvider} dell'applicazione stessa.
 *
 * <p>Si disattiva tutto con {@code platform.ai.enabled=false}. Il registry è
 * {@link ConditionalOnMissingBean}: un'applicazione può sostituirlo con il proprio.</p>
 */
@AutoConfiguration
@EnableConfigurationProperties(AiMlProperties.class)
@ConditionalOnProperty(prefix = "platform.ai", name = "enabled", matchIfMissing = true)
public class AiMlIntegrationAutoConfiguration {

    /**
     * Crea il registry con, nell'ordine, i bean dell'applicazione, gli adapter REST configurati e il mock, se attivo.
     * A parità di nome vince il primo.
     *
     * @param properties la configurazione {@code platform.ai.*}
     * @param applicationProviders i provider dichiarati come bean dall'applicazione, nell'ordine di {@code @Order}
     * @param restClientBuilder il builder dell'applicazione per le chiamate HTTP; se manca se ne usa uno nuovo. La sua
     *        request factory è sostituita da quella con i timeout di ogni adapter
     * @return il registry
     * @throws ProviderNotFoundException se {@code platform.ai.default-provider} non corrisponde a nessun provider
     * @throws IllegalArgumentException se a un adapter REST manca {@code base-url}
     */
    @Bean
    @ConditionalOnMissingBean
    public InferenceProviderRegistry inferenceProviderRegistry(
        AiMlProperties properties,
        ObjectProvider<InferenceProvider> applicationProviders,
        ObjectProvider<RestClient.Builder> restClientBuilder
    ) {
        List<InferenceProvider> providers = new ArrayList<>(applicationProviders.orderedStream().toList());
        properties
            .getRest()
            .forEach((name, rest) ->
                providers.add(
                    new RestInferenceProvider(
                        name,
                        rest,
                        restClientBuilder.getIfAvailable(RestClient::builder).requestFactory(requestFactory(rest))
                    )
                )
            );
        if (properties.getMock().isEnabled()) {
            providers.add(new MockInferenceProvider(properties.getMock()));
        }
        return new InferenceProviderRegistry(providers, properties.getDefaultProvider());
    }

    /**
     * Client HTTP del JDK con i timeout dell'adapter. Si imposta qui e non in {@link RestInferenceProvider}, che
     * altrimenti sostituirebbe anche il client finto di un test.
     *
     * <p>Usa solo HTTP/1.1: su un indirizzo {@code http} il client del JDK chiederebbe il passaggio a HTTP/2, e alcuni
     * servizi, fra cui FastAPI con {@code uvicorn[standard]}, perdono il corpo di quella richiesta.</p>
     *
     * @param rest la configurazione dell'adapter
     * @return la request factory
     */
    private static ClientHttpRequestFactory requestFactory(AiMlProperties.Rest rest) {
        HttpClient httpClient = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(rest.getConnectTimeout())
            .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(rest.getReadTimeout());
        return requestFactory;
    }
}
