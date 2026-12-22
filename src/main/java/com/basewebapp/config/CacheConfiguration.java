package com.basewebapp.config;

import com.basewebapp.security.access.UserAccessService;
import java.time.Duration;
import org.ehcache.config.builders.*;
import org.ehcache.jsr107.Eh107Configuration;
import org.hibernate.cache.jcache.ConfigSettings;
import org.springframework.boot.cache.autoconfigure.JCacheManagerCustomizer;
import org.springframework.boot.hibernate.autoconfigure.HibernatePropertiesCustomizer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tech.jhipster.config.JHipsterProperties;

@Configuration
@EnableCaching
public class CacheConfiguration {

    /** Durata massima di stato e ruoli in cache (B9): rete di sicurezza con più istanze. Vedi docs/sicurezza.md §4.2. */
    private static final Duration USER_ACCESS_TIME_TO_LIVE = Duration.ofSeconds(60);

    private final javax.cache.configuration.Configuration<Object, Object> jcacheConfiguration;

    private final javax.cache.configuration.Configuration<Object, Object> userAccessCacheConfiguration;

    public CacheConfiguration(JHipsterProperties jHipsterProperties) {
        var ehcache = jHipsterProperties.getCache().getEhcache();

        jcacheConfiguration = createConfiguration(ehcache.getMaxEntries(), Duration.ofSeconds(ehcache.getTimeToLiveSeconds()));
        userAccessCacheConfiguration = createConfiguration(ehcache.getMaxEntries(), USER_ACCESS_TIME_TO_LIVE);
    }

    private static javax.cache.configuration.Configuration<Object, Object> createConfiguration(long maxEntries, Duration timeToLive) {
        return Eh107Configuration.fromEhcacheCacheConfiguration(
            CacheConfigurationBuilder.newCacheConfigurationBuilder(Object.class, Object.class, ResourcePoolsBuilder.heap(maxEntries))
                .withExpiry(ExpiryPolicyBuilder.timeToLiveExpiration(timeToLive))
                .build()
        );
    }

    @Bean
    public HibernatePropertiesCustomizer hibernatePropertiesCustomizer(javax.cache.CacheManager cacheManager) {
        return hibernateProperties -> hibernateProperties.put(ConfigSettings.CACHE_MANAGER, cacheManager);
    }

    @Bean
    public JCacheManagerCustomizer cacheManagerCustomizer() {
        return cm -> {
            createCache(cm, UserAccessService.USER_ACCESS_CACHE, userAccessCacheConfiguration);
            createCache(cm, com.basewebapp.repository.UserRepository.USERS_BY_LOGIN_CACHE);
            createCache(cm, com.basewebapp.repository.UserRepository.USERS_BY_EMAIL_CACHE);
            createCache(cm, com.basewebapp.domain.User.class.getName());
            createCache(cm, com.basewebapp.domain.Authority.class.getName());
            createCache(cm, com.basewebapp.domain.User.class.getName() + ".authorities");
            // jhipster-needle-ehcache-add-entry
        };
    }

    private void createCache(javax.cache.CacheManager cm, String cacheName) {
        createCache(cm, cacheName, jcacheConfiguration);
    }

    private void createCache(
        javax.cache.CacheManager cm,
        String cacheName,
        javax.cache.configuration.Configuration<Object, Object> configuration
    ) {
        javax.cache.Cache<Object, Object> cache = cm.getCache(cacheName);
        if (cache != null) {
            cache.clear();
        } else {
            cm.createCache(cacheName, configuration);
        }
    }
}
