package com.basewebapp.config;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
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

        private final ExternalLogin externalLogin = new ExternalLogin();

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

        public ExternalLogin getExternalLogin() {
            return externalLogin;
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
         * Rate limit su registrazione, reset, cambio della password (B11), creazione delegata degli utenti (B9c) e
         * collegamento di un account esterno (B13): conta ogni richiesta, anche riuscita, per client in una finestra
         * temporale, separatamente dal login.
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
                    "/api/v1/managed-users",
                    // B13: confrontano la password attuale, come il cambio della password.
                    "/api/v1/external-identities/*/link",
                    "/api/v1/external-identities/*/unlink"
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

        /**
         * Accesso con un provider esterno (B13). Un provider è attivo solo con entrambe le credenziali; con una sola l'app
         * non parte. I valori arrivano dall'ambiente, mai da un file del repository.
         */
        public static class ExternalLogin {

            /**
             * {@code true} se un account sconosciuto crea un utente, {@code false} per far entrare solo chi lo ha già
             * collegato. È un testo perché una variabile d'ambiente vuota vale il default: un {@code Boolean} fermerebbe l'app.
             */
            private String signUp = "true";

            private final Credentials google = new Credentials();

            private final RateLimit rateLimit = new RateLimit();

            public String getSignUp() {
                return signUp;
            }

            public void setSignUp(String signUp) {
                this.signUp = signUp;
            }

            /**
             * Dice se un account sconosciuto crea un utente.
             *
             * @return il valore configurato, vero se è vuoto
             * @throws IllegalStateException se non è né {@code true} né {@code false}: un refuso non deve aprire l'app
             */
            public boolean allowsSignUp() {
                String value = signUp == null ? "" : signUp.strip().toLowerCase(Locale.ENGLISH);
                return switch (value) {
                    case "", "true" -> true;
                    case "false" -> false;
                    default -> throw new IllegalStateException(
                        "EXTERNAL_LOGIN_SIGN_UP (application.security.external-login.sign-up) must be true or false"
                    );
                };
            }

            public Credentials getGoogle() {
                return google;
            }

            public RateLimit getRateLimit() {
                return rateLimit;
            }

            /** Credenziali dell'app presso un provider; vuote o di soli spazi valgono come assenti. */
            public static class Credentials {

                /** Identificatore dell'app presso il provider. */
                private String clientId;

                /** Segreto dell'app presso il provider. */
                private String clientSecret;

                public String getClientId() {
                    return clientId;
                }

                public void setClientId(String clientId) {
                    this.clientId = clientId;
                }

                public String getClientSecret() {
                    return clientSecret;
                }

                public void setClientSecret(String clientSecret) {
                    this.clientSecret = clientSecret;
                }
            }

            /** Rate limit degli avvii, che scrivono nel database anche per un anonimo: conta ogni richiesta, per client. */
            public static class RateLimit {

                /** Attiva o disattiva il rate limit (utile per test e ambienti di sviluppo). */
                private boolean enabled = true;

                /** Avvii consentiti per client nella finestra, prima del 429. */
                private int maxRequests = 30;

                /** Ampiezza della finestra di conteggio. */
                private Duration window = Duration.ofMinutes(10);

                /** Tetto ai client tracciati in memoria, a protezione dell'occupazione di heap. */
                private int maxTrackedClients = 10_000;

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
            }
        }
    }

    // jhipster-needle-application-properties-property-class
}
