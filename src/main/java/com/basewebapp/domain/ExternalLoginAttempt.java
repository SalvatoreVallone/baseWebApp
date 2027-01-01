package com.basewebapp.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * Accesso o collegamento in corso con un provider esterno (B13): dalla partenza al ritorno, e da lì alla consegna
 * dell'esito alla pagina. Sta nel database e non in memoria, così ritorno e consegna possono arrivare a un'altra istanza.
 *
 * <p>Il browser lo ritrova con il valore di un cookie, di cui qui c'è solo l'impronta. Scritta a mano: non sta nel JDL.</p>
 */
@Entity
@Table(name = "external_login_attempt")
public class ExternalLoginAttempt {

    /** Che cosa ha chiesto la persona. */
    public enum Purpose {
        /** Entrare. */
        SIGN_IN,
        /** Collegare l'account al proprio utente, con cui è già entrata. */
        LINK,
    }

    /** A che punto è il tentativo; dopo {@link #STARTED} dice l'esito, da consegnare alla pagina. */
    public enum Status {
        /** In attesa del ritorno, o del provider dopo il ritorno: allora {@code state} è già vuoto. */
        STARTED,
        /** Identità riconosciuta: l'utente è in {@code userId}. */
        SIGNED_IN,
        /** Collegamento: identità verificata, in attesa che lo confermi l'utente che lo ha avviato. */
        LINK_PENDING,
        /** Annullato dalla persona nella pagina del provider. */
        CANCELLED,
        /** Il provider non ha risposto o la risposta non è valida. */
        FAILED,
        /** Identità non utilizzabile per entrare: la causa precisa non si conserva. */
        NOT_ALLOWED,
    }

    public static final int REDIRECT_URI_MAX_LENGTH = 1000;

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "sequenceGenerator")
    @SequenceGenerator(name = "sequenceGenerator")
    @Column(name = "id")
    private Long id;

    @Column(name = "ticket_hash", length = 64, nullable = false)
    private String ticketHash;

    @Column(name = "provider", length = UserExternalIdentity.PROVIDER_MAX_LENGTH, nullable = false)
    private String provider;

    @Enumerated(EnumType.STRING)
    @Column(name = "purpose", length = 20, nullable = false)
    private Purpose purpose;

    @Column(name = "user_id")
    private Long userId;

    @Column(name = "remember_me", nullable = false)
    private boolean rememberMe;

    @Column(name = "lang_key", length = 10)
    private String langKey;

    @Column(name = "state", length = 100)
    private String state;

    @Column(name = "nonce", length = 200)
    private String nonce;

    @Column(name = "code_verifier", length = 200)
    private String codeVerifier;

    /** Identità verificata di un collegamento in attesa; vuota in ogni altro stato. */
    @Column(name = "subject", length = UserExternalIdentity.SUBJECT_MAX_LENGTH)
    private String subject;

    @Column(name = "redirect_uri", length = REDIRECT_URI_MAX_LENGTH, nullable = false)
    private String redirectUri;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 20, nullable = false)
    private Status status = Status.STARTED;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    /**
     * Toglie i valori che valgono una volta sola: lo stesso ritorno, ripetuto, non trova più il tentativo.
     *
     * @param newExpiresAt nuova scadenza, che copre le chiamate al provider
     */
    public void clearSecrets(Instant newExpiresAt) {
        this.state = null;
        this.nonce = null;
        this.codeVerifier = null;
        this.expiresAt = newExpiresAt;
    }

    public Long getId() {
        return id;
    }

    public String getTicketHash() {
        return ticketHash;
    }

    public void setTicketHash(String ticketHash) {
        this.ticketHash = ticketHash;
    }

    public String getProvider() {
        return provider;
    }

    public void setProvider(String provider) {
        this.provider = provider;
    }

    public Purpose getPurpose() {
        return purpose;
    }

    public void setPurpose(Purpose purpose) {
        this.purpose = purpose;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public boolean isRememberMe() {
        return rememberMe;
    }

    public void setRememberMe(boolean rememberMe) {
        this.rememberMe = rememberMe;
    }

    public String getLangKey() {
        return langKey;
    }

    public void setLangKey(String langKey) {
        this.langKey = langKey;
    }

    public String getState() {
        return state;
    }

    public void setState(String state) {
        this.state = state;
    }

    public String getNonce() {
        return nonce;
    }

    public void setNonce(String nonce) {
        this.nonce = nonce;
    }

    public String getCodeVerifier() {
        return codeVerifier;
    }

    public void setCodeVerifier(String codeVerifier) {
        this.codeVerifier = codeVerifier;
    }

    public String getSubject() {
        return subject;
    }

    public void setSubject(String subject) {
        this.subject = subject;
    }

    public String getRedirectUri() {
        return redirectUri;
    }

    public void setRedirectUri(String redirectUri) {
        this.redirectUri = redirectUri;
    }

    public Status getStatus() {
        return status;
    }

    public void setStatus(Status status) {
        this.status = status;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(Instant expiresAt) {
        this.expiresAt = expiresAt;
    }

    @Override
    public boolean equals(Object o) {
        return this == o || (o instanceof ExternalLoginAttempt other && id != null && id.equals(other.id));
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    /** Senza impronta, {@code state}, {@code nonce}, verificatore e {@code subject}, che nei log non devono comparire. */
    @Override
    public String toString() {
        return "ExternalLoginAttempt{id=" + id + ", provider=" + provider + ", purpose=" + purpose + ", status=" + status + "}";
    }
}
