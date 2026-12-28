package com.basewebapp.config;

import com.basewebapp.aop.logging.LoggingAspect;
import org.springframework.context.annotation.*;
import org.springframework.core.env.Environment;
import tech.jhipster.config.JHipsterConstants;

@Configuration
@EnableAspectJAutoProxy
public class LoggingAspectConfiguration {

    /**
     * Creates the aspect that logs calls and exceptions, only in the "dev" profile: it writes the arguments of the methods.
     *
     * @param env the environment, used to choose how much detail to log.
     * @return the logging aspect.
     */
    @Bean
    @Profile(JHipsterConstants.SPRING_PROFILE_DEVELOPMENT)
    public LoggingAspect loggingAspect(Environment env) {
        return new LoggingAspect(env);
    }
}
