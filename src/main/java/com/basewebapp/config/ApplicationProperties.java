package com.basewebapp.config;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Properties specific to Base Web App.
 * <p>
 * Properties are configured in the {@code application.yml} file.
 * See {@link tech.jhipster.config.JHipsterProperties} for a good example.
 */
@ConfigurationProperties(prefix = "application", ignoreUnknownFields = false)
public class ApplicationProperties {

    private final Liquibase liquibase = new Liquibase();

    private final Security security = new Security();

    // jhipster-needle-application-properties-property

    public Liquibase getLiquibase() {
        return liquibase;
    }

    public Security getSecurity() {
        return security;
    }

    // jhipster-needle-application-properties-property-getter

    public static class Liquibase {

        // B9b: prima che l'app sia pronta, anche in dev: i ruoli iniziali si creano all'avvio e servono le tabelle.
        private Boolean asyncStart = false;

        public Boolean getAsyncStart() {
            return asyncStart;
        }

        public void setAsyncStart(Boolean asyncStart) {
            this.asyncStart = asyncStart;
        }
    }

    /**
     * Proprietà di sicurezza proprie della piattaforma base (non coperte da
     * {@code jhipster.security.*}). Vedi {@code docs/sicurezza.md}.
     */
    public static class Security {

        private final LoginRateLimit loginRateLimit = new LoginRateLimit();

        private final AccountRateLimit accountRateLimit = new AccountRateLimit();

        /** Attesa minima fra due email di reset della password allo stesso account (B11); zero per non averne. */
        private Duration passwordResetInterval = Duration.ofMinutes(2);

        /**
         * Password da dare in produzione all'amministratore che ha ancora quella predefinita (B10); vuota se non
         * serve. La legge solo {@code DefaultAccountsGuard}, all'avvio.
         */
        private String initialAdminPassword;

        public LoginRateLimit getLoginRateLimit() {
            return loginRateLimit;
        }

        public AccountRateLimit getAccountRateLimit() {
            return accountRateLimit;
        }

        public Duration getPasswordResetInterval() {
            return passwordResetInterval;
        }

        public void setPasswordResetInterval(Duration passwordResetInterval) {
            this.passwordResetInterval = passwordResetInterval;
        }

        public String getInitialAdminPassword() {
            return initialAdminPassword;
        }

        public void setInitialAdminPassword(String initialAdminPassword) {
            this.initialAdminPassword = initialAdminPassword;
        }

        /**
         * Rate limit sugli endpoint di autenticazione (hardening B2b): mitiga brute-force e
         * credential stuffing contando i tentativi falliti per client in una finestra temporale.
         */
        public static class LoginRateLimit {

            /** Attiva o disattiva il rate limit (utile per test e ambienti di sviluppo). */
            private boolean enabled = true;

            /** Tentativi falliti consentiti per client nella finestra, prima del 429. */
            private int maxAttempts = 5;

            /** Ampiezza della finestra di conteggio. */
            private Duration window = Duration.ofMinutes(5);

            /** Tetto ai client tracciati in memoria, a protezione dell'occupazione di heap. */
            private int maxTrackedClients = 10_000;

            /** Percorsi (metodo POST) protetti dal rate limit. */
            private List<String> paths = new ArrayList<>(List.of("/api/authenticate"));

            public boolean isEnabled() {
                return enabled;
            }

            public void setEnabled(boolean enabled) {
                this.enabled = enabled;
            }

            public int getMaxAttempts() {
                return maxAttempts;
            }

            public void setMaxAttempts(int maxAttempts) {
                this.maxAttempts = maxAttempts;
            }

            public Duration getWindow() {
                return window;
            }

            public void setWindow(Duration window) {
                this.window = window;
            }

            public int getMaxTrackedClients() {
                return maxTrackedClients;
            }

            public void setMaxTrackedClients(int maxTrackedClients) {
                this.maxTrackedClients = maxTrackedClients;
            }

            public List<String> getPaths() {
                return paths;
            }

            public void setPaths(List<String> paths) {
                this.paths = paths;
            }
        }

        /**
         * Rate limit su registrazione, reset, cambio della password (B11) e creazione delegata degli utenti (B9c): conta ogni richiesta, anche
         * riuscita, per client in una finestra temporale, separatamente dal login.
         */
        public static class AccountRateLimit {

            /** Attiva o disattiva il rate limit (utile per test e ambienti di sviluppo). */
            private boolean enabled = true;

            /** Richieste consentite per client nella finestra, prima del 429. */
            private int maxRequests = 10;

            /** Ampiezza della finestra di conteggio. */
            private Duration window = Duration.ofMinutes(10);

            /** Tetto ai client tracciati in memoria, a protezione dell'occupazione di heap. */
            private int maxTrackedClients = 10_000;

            /** Percorsi (metodo POST) protetti dal rate limit; un'app può aggiungere i propri POST pubblici. */
            private List<String> paths = new ArrayList<>(
                List.of(
                    "/api/register",
                    "/api/account/reset-password/init",
                    "/api/account/reset-password/finish",
                    "/api/account/change-password",
                    // B9c: la creazione manda un'email e dice se login ed email sono già usati.
                    "/api/v1/managed-users"
                )
            );

            public boolean isEnabled() {
                return enabled;
            }

            public void setEnabled(boolean enabled) {
                this.enabled = enabled;
            }

            public int getMaxRequests() {
                return maxRequests;
            }

            public void setMaxRequests(int maxRequests) {
                this.maxRequests = maxRequests;
            }

            public Duration getWindow() {
                return window;
            }

            public void setWindow(Duration window) {
                this.window = window;
            }

            public int getMaxTrackedClients() {
                return maxTrackedClients;
            }

            public void setMaxTrackedClients(int maxTrackedClients) {
                this.maxTrackedClients = maxTrackedClients;
            }

            public List<String> getPaths() {
                return paths;
            }

            public void setPaths(List<String> paths) {
                this.paths = paths;
            }
        }
    }

    // jhipster-needle-application-properties-property-class
}
