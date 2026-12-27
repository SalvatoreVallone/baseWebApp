package com.basewebapp.config;

import com.basewebapp.domain.Authority;
import com.basewebapp.domain.User;
import com.basewebapp.repository.UserRepository;
import com.basewebapp.security.access.UserAccessService;
import java.time.Duration;
import javax.cache.Cache;
import javax.cache.CacheManager;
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

    private final long maxEntries;

    private final Duration timeToLive;

    public CacheConfiguration(JHipsterProperties jHipsterProperties) {
        var ehcache = jHipsterProperties.getCache().getEhcache();

        maxEntries = ehcache.getMaxEntries();
        timeToLive = Duration.ofSeconds(ehcache.getTimeToLiveSeconds());
    }

    /**
     * Makes Hibernate use the cache manager of Spring for its second level cache, so there is only one manager.
     *
     * @param cacheManager the cache manager of the application.
     * @return the customizer that passes the manager to Hibernate.
     */
    @Bean
    public HibernatePropertiesCustomizer hibernatePropertiesCustomizer(CacheManager cacheManager) {
        return hibernateProperties -> hibernateProperties.put(ConfigSettings.CACHE_MANAGER, cacheManager);
    }

    /**
     * Creates the caches of the application, with the duration set in the JHipster properties; only the one with state
     * and authorities of the users has a shorter duration of its own.
     *
     * @return the customizer, run by Spring on the cache manager.
     */
    @Bean
    public JCacheManagerCustomizer cacheManagerCustomizer() {
        return cm -> {
            createCache(cm, UserAccessService.USER_ACCESS_CACHE, USER_ACCESS_TIME_TO_LIVE);
            createCache(cm, UserRepository.USERS_BY_LOGIN_CACHE);
            createCache(cm, UserRepository.USERS_BY_EMAIL_CACHE);
            createCache(cm, User.class.getName());
            createCache(cm, Authority.class.getName());
            createCache(cm, User.class.getName() + ".authorities");
            // jhipster-needle-ehcache-add-entry
        };
    }

    /**
     * Creates a cache with the time to live set in the JHipster properties.
     *
     * @param cm the cache manager.
     * @param cacheName the name of the cache.
     */
    private void createCache(CacheManager cm, String cacheName) {
        createCache(cm, cacheName, timeToLive);
    }

    /**
     * Creates a cache, or empties it if it already exists: with a restarted context the manager may be the same.
     *
     * @param cm the cache manager.
     * @param cacheName the name of the cache.
     * @param timeToLive how long an entry stays in the cache after it is written.
     */
    private void createCache(CacheManager cm, String cacheName, Duration timeToLive) {
        Cache<Object, Object> cache = cm.getCache(cacheName);
        if (cache != null) {
            cache.clear();
        } else {
            cm.createCache(
                cacheName,
                Eh107Configuration.fromEhcacheCacheConfiguration(
                    CacheConfigurationBuilder.newCacheConfigurationBuilder(
                        Object.class,
                        Object.class,
                        ResourcePoolsBuilder.heap(maxEntries)
                    )
                        .withExpiry(ExpiryPolicyBuilder.timeToLiveExpiration(timeToLive))
                        .build()
                )
            );
        }
    }
}
