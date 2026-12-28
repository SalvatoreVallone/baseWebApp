package com.basewebapp.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import org.springframework.data.domain.Persistable;

/**
 * Ricorda che un ruolo iniziale fornito dal codice è già stato creato (B9b): resta anche se l'amministratore elimina il
 * ruolo, che così non ricompare al riavvio.
 */
@Entity
@Table(name = "app_initial_role")
public class AppInitialRole implements Persistable<String> {

    @Id
    @Column(name = "role_key", length = 50, nullable = false)
    private String key;

    @Column(name = "role_code", length = 50)
    private String roleCode;

    @Column(name = "created_date", nullable = false)
    private Instant createdDate;

    protected AppInitialRole() {
        // Per JPA.
    }

    public AppInitialRole(String key, String roleCode, Instant createdDate) {
        this.key = key;
        this.roleCode = roleCode;
        this.createdDate = createdDate;
    }

    public String getKey() {
        return key;
    }

    /**
     * Il codice del ruolo creato, che può non esistere più.
     *
     * @return il codice, {@code null} se il ruolo non si è potuto creare
     */
    public String getRoleCode() {
        return roleCode;
    }

    public Instant getCreatedDate() {
        return createdDate;
    }

    @Override
    public String getId() {
        return key;
    }

    /** Le righe si aggiungono soltanto: una chiave già presente è un errore, non una modifica. */
    @Override
    public boolean isNew() {
        return true;
    }

    @Override
    public boolean equals(Object o) {
        return this == o || (o instanceof AppInitialRole other && key != null && key.equals(other.key));
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(key);
    }
}
