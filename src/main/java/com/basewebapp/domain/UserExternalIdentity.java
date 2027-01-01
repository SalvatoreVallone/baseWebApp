package com.basewebapp.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * Account di un provider esterno, per esempio Google, collegato a un utente (B13). Il provider lo riconosce dal solo
 * {@code subject}: l'email può cambiare e non si conserva. Senza cache di Hibernate: un'identità scollegata non deve più
 * far entrare.
 *
 * <p>Scritta a mano: non sta nel JDL. Quando l'utente si cancella, la riga la toglie il database.</p>
 */
@Entity
@Table(name = "user_external_identity")
public class UserExternalIdentity {

    public static final int PROVIDER_MAX_LENGTH = 20;

    public static final int SUBJECT_MAX_LENGTH = 255;

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "sequenceGenerator")
    @SequenceGenerator(name = "sequenceGenerator")
    @Column(name = "id")
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "provider", length = PROVIDER_MAX_LENGTH, nullable = false)
    private String provider;

    @Column(name = "subject", length = SUBJECT_MAX_LENGTH, nullable = false)
    private String subject;

    @Column(name = "created_date", nullable = false)
    private Instant createdDate;

    protected UserExternalIdentity() {
        // Per JPA.
    }

    public UserExternalIdentity(Long userId, String provider, String subject, Instant createdDate) {
        this.userId = userId;
        this.provider = provider;
        this.subject = subject;
        this.createdDate = createdDate;
    }

    public Long getId() {
        return id;
    }

    public Long getUserId() {
        return userId;
    }

    public String getProvider() {
        return provider;
    }

    public String getSubject() {
        return subject;
    }

    public Instant getCreatedDate() {
        return createdDate;
    }

    @Override
    public boolean equals(Object o) {
        return this == o || (o instanceof UserExternalIdentity other && id != null && id.equals(other.id));
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    /** Senza {@code subject}, che nei log non deve comparire. */
    @Override
    public String toString() {
        return "UserExternalIdentity{id=" + id + ", userId=" + userId + ", provider=" + provider + "}";
    }
}
