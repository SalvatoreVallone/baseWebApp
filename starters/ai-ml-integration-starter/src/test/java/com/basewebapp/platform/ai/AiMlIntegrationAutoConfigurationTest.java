package com.basewebapp.platform.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestClient;

class AiMlIntegrationAutoConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner().withConfiguration(
        AutoConfigurations.of(AiMlIntegrationAutoConfiguration.class)
    );

    @Test
    void shouldRegisterTheMockProviderOutOfTheBox() {
        runner.run(context -> {
            assertThat(context).hasSingleBean(InferenceProviderRegistry.class);
            InferenceProviderRegistry registry = context.getBean(InferenceProviderRegistry.class);
            assertThat(registry.names()).containsExactly("mock");
            assertThat(registry.infer(InferenceRequest.of("qualunque", Map.of())).provider()).isEqualTo("mock");
        });
    }

    @Test
    void shouldBuildRestProvidersFromTheConfiguration() {
        runner
            .withPropertyValues(
                "platform.ai.mock.enabled=false",
                "platform.ai.rest.ml.base-url=https://inference-service.test",
                "platform.ai.rest.ml.tasks=image-classification",
                "platform.ai.rest.ml.read-timeout=5s"
            )
            .run(context -> {
                InferenceProviderRegistry registry = context.getBean(InferenceProviderRegistry.class);
                assertThat(registry.names()).containsExactly("ml");
                assertThat(registry.require("ml").supports("image-classification")).isTrue();
                assertThat(registry.require("ml").supports("traduzione")).isFalse();
                assertThat(context.getBean(AiMlProperties.class).getRest().get("ml").getReadTimeout().toSeconds()).isEqualTo(5);
            });
    }

    /** Un servizio vero che risponde dopo 3 secondi: con un client finto i timeout non si vedono. */
    @Test
    void shouldApplyTheReadTimeout() throws IOException {
        CountDownLatch testFinished = new CountDownLatch(1);
        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/infer", exchange -> {
            await(testFinished);
            byte[] body = "{\"predictions\":[]}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        try {
            runner
                .withPropertyValues(
                    "platform.ai.rest.ml.base-url=http://127.0.0.1:" + server.getAddress().getPort(),
                    "platform.ai.rest.ml.read-timeout=200ms"
                )
                .run(context -> {
                    InferenceProvider provider = context.getBean(InferenceProviderRegistry.class).require("ml");
                    InferenceRequest request = InferenceRequest.of("qualunque", Map.of());

                    assertThatThrownBy(() -> provider.infer(request))
                        .isInstanceOf(InferenceException.class)
                        .hasRootCauseInstanceOf(HttpTimeoutException.class);
                });
        } finally {
            testFinished.countDown();
            server.stop(0);
        }
    }

    /** Con {@code Upgrade: h2c} alcuni servizi, come uvicorn con httptools, perdono il corpo della richiesta. */
    @Test
    void shouldNotAskForAProtocolUpgrade() throws IOException {
        AtomicReference<Headers> headers = new AtomicReference<>();
        AtomicReference<String> body = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/infer", exchange -> {
            headers.set(exchange.getRequestHeaders());
            body.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] response = "{\"predictions\":[]}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        server.start();
        String text = "è".repeat(50_000);
        try {
            runner.withPropertyValues("platform.ai.rest.ml.base-url=http://127.0.0.1:" + server.getAddress().getPort()).run(context ->
                context
                    .getBean(InferenceProviderRegistry.class)
                    .require("ml")
                    .infer(InferenceRequest.of("qualunque", Map.of("text", text)))
            );
        } finally {
            server.stop(0);
        }

        assertThat(headers.get()).isNotNull().doesNotContainKeys("Upgrade", "Http2-settings");
        assertThat(body.get()).contains(text).endsWith("}");
    }

    /** Il timeout di connessione non si può provare senza rete: si controlla che arrivi al client HTTP. */
    @Test
    void shouldApplyTheConnectTimeout() {
        RestClient.Builder builder = mock(RestClient.Builder.class, RETURNS_SELF);
        ArgumentCaptor<ClientHttpRequestFactory> requestFactory = ArgumentCaptor.forClass(ClientHttpRequestFactory.class);

        runner
            .withBean(RestClient.Builder.class, () -> builder)
            .withPropertyValues("platform.ai.rest.ml.base-url=http://127.0.0.1", "platform.ai.rest.ml.connect-timeout=7s")
            .run(context -> {
                assertThat(context).hasNotFailed();
                verify(builder).requestFactory(requestFactory.capture());
                HttpClient httpClient = (HttpClient) ReflectionTestUtils.getField(requestFactory.getValue(), "httpClient");
                assertThat(httpClient.connectTimeout()).hasValue(Duration.ofSeconds(7));
            });
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await(3, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Test
    void shouldCollectProvidersDeclaredByTheApplication() {
        runner
            .withUserConfiguration(CustomProviderConfiguration.class)
            .withPropertyValues("platform.ai.default-provider=applicativo")
            .run(context -> {
                InferenceProviderRegistry registry = context.getBean(InferenceProviderRegistry.class);
                assertThat(registry.names()).containsExactly("applicativo", "mock");
                assertThat(registry.defaultProvider()).isPresent();
                assertThat(registry.forTask("image-classification").name()).isEqualTo("applicativo");
            });
    }

    @Test
    void shouldBackOffWhenDisabled() {
        runner
            .withPropertyValues("platform.ai.enabled=false")
            .run(context -> assertThat(context).doesNotHaveBean(InferenceProviderRegistry.class));
    }

    @Test
    void shouldLetTheApplicationOverrideTheRegistry() {
        runner.withUserConfiguration(CustomRegistryConfiguration.class).run(context -> {
            assertThat(context).hasSingleBean(InferenceProviderRegistry.class);
            assertThat(context.getBean(InferenceProviderRegistry.class).names()).isEmpty();
        });
    }

    @Configuration(proxyBeanMethods = false)
    static class CustomProviderConfiguration {

        @Bean
        InferenceProvider applicationProvider() {
            return new InferenceProvider() {
                @Override
                public String name() {
                    return "applicativo";
                }

                @Override
                public boolean supports(String task) {
                    return true;
                }

                @Override
                public InferenceResponse infer(InferenceRequest request) {
                    return new InferenceResponse(name(), request.task(), List.of(), Map.of());
                }
            };
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class CustomRegistryConfiguration {

        @Bean
        InferenceProviderRegistry inferenceProviderRegistry() {
            return new InferenceProviderRegistry(List.of(), null);
        }
    }
}
