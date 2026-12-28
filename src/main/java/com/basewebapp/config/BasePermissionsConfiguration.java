package com.basewebapp.config;

import com.basewebapp.security.access.BasePermissions;
import com.basewebapp.security.access.PermissionContributor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** I permessi della base (B9c), che si aggiungono a quelli dell'app. */
@Configuration
public class BasePermissionsConfiguration {

    /**
     * La gestione delegata degli utenti.
     *
     * @return {@code users.manage}
     */
    @Bean
    public PermissionContributor basePermissions() {
        return registry -> registry.area(BasePermissions.USERS_AREA).permission("manage");
    }
}
