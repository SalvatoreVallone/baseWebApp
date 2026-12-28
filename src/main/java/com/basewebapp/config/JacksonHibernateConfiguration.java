package com.basewebapp.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.datatype.hibernate7.Hibernate7Module;
import tools.jackson.datatype.hibernate7.Hibernate7Module.Feature;

@Configuration
public class JacksonHibernateConfiguration {

    /**
     * Support for Hibernate types in Jackson. A lazy relationship that is not loaded is written with only its identifier,
     * without reading it from the database.
     *
     * @return the module, registered by Spring in the JSON mapper.
     */
    @Bean
    public Hibernate7Module hibernate7Module() {
        return new Hibernate7Module().configure(Feature.SERIALIZE_IDENTIFIER_FOR_LAZY_NOT_LOADED_OBJECTS, true);
    }
}
