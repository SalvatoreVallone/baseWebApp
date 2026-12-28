package com.basewebapp.security;

import com.basewebapp.IntegrationTest;
import java.util.List;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;

/**
 * Matrice degli accessi della base (B7): tutti gli endpoint registrati sotto {@code /api/**} con il
 * contesto completo, compresi i controller di framework e quelli di test ({@code TestEntityResource}
 * admin-only, {@code TestPublicApi} autenticato). Le regole della base sono nella classe astratta: qui nessuna eccezione.
 */
@AutoConfigureMockMvc
@IntegrationTest
class ApiAuthorizationMatrixIT extends AbstractApiAuthorizationMatrixIT {

    /** Controller di test che rispondono 401/403 di proposito (vedi {@code ExceptionTranslatorIT}). */
    @Override
    protected List<String> excludedPatterns() {
        return List.of("/api/exception-translator-test/**");
    }
}
