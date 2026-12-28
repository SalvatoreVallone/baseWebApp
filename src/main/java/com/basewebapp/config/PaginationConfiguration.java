package com.basewebapp.config;

import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.MethodParameter;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableHandlerMethodArgumentResolver;
import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import tech.jhipster.web.rest.errors.ProblemDetailWithCause.ProblemDetailWithCauseBuilder;

/**
 * Rifiuta con {@code 400} una pagina troppo lontana, su ogni lista con un {@link Pageable} (B9c).
 *
 * <p>JPA conta le righe da saltare con un {@code int}: oltre, Spring Data lancia una
 * {@code InvalidDataAccessApiUsageException}, la stessa degli errori di programmazione, che devono restare {@code 500}.
 * Per questo il controllo è qui, sui parametri della richiesta, e non nella traduzione delle eccezioni.</p>
 */
@Configuration
// Prima della configurazione di Spring Data: vale il primo che accetta il parametro.
@Order(Ordered.HIGHEST_PRECEDENCE)
public class PaginationConfiguration implements WebMvcConfigurer {

    private final ObjectProvider<PageableHandlerMethodArgumentResolver> pageableResolver;

    public PaginationConfiguration(ObjectProvider<PageableHandlerMethodArgumentResolver> pageableResolver) {
        this.pageableResolver = pageableResolver;
    }

    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        pageableResolver.ifAvailable(resolver -> resolvers.add(new LimitedPageableResolver(resolver)));
    }

    /** Legge pagina e ordinamento come Spring Data, poi controlla che la pagina si possa chiedere al database. */
    private record LimitedPageableResolver(PageableHandlerMethodArgumentResolver delegate) implements HandlerMethodArgumentResolver {
        @Override
        public boolean supportsParameter(MethodParameter parameter) {
            return delegate.supportsParameter(parameter);
        }

        @Override
        public Object resolveArgument(
            MethodParameter parameter,
            @Nullable ModelAndViewContainer mavContainer,
            NativeWebRequest webRequest,
            @Nullable WebDataBinderFactory binderFactory
        ) {
            Pageable pageable = delegate.resolveArgument(parameter, mavContainer, webRequest, binderFactory);
            if (pageable.isPaged() && pageable.getOffset() > Integer.MAX_VALUE) {
                throw new ErrorResponseException(
                    HttpStatus.BAD_REQUEST,
                    ProblemDetailWithCauseBuilder.instance()
                        .withStatus(HttpStatus.BAD_REQUEST.value())
                        .withDetail("Page out of range")
                        .build(),
                    null
                );
            }
            return pageable;
        }
    }
}
