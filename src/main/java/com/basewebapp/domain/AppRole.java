package com.basewebapp.domain;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.text.Normalizer;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

/**
 * Ruolo dell'albero gestito dagli amministratori (B9b). Il codice è anche il nome della {@link Authority} assegnata
 * agli utenti. Senza cache di Hibernate: ruoli e permessi si leggono sempre dal database.
 *
 * <p>Scritta a mano: non sta nel JDL e JHipster non la rigenera.</p>
 */
@Entity
@Table(name = "app_role")
public class AppRole {

    /** Forma del codice: {@code ROLE_ADMIN}, {@code ROLE_USER} o quello generato, {@code ROLE_C_<n>}. */
    public static final String CODE_REGEX = "^ROLE_[A-Z0-9_]{1,45}$";

    /** Una riga di testo, senza caratteri di controllo, invisibili o non validi, che nei log o nell'elenco ingannerebbero. */
    public static final String TEXT_REGEX = "^[^\\p{C}\\p{Zl}\\p{Zp}\\u115F\\u1160\\u3164\\uFFA0]*$";

    /** In più, per un nome: almeno una lettera o una cifra, e nessun segno invisibile che lo renda uguale a un altro. */
    public static final String NAME_REGEX =
        "^(?=.*[\\p{L}\\p{N}])[^\\u034F\\u17B4\\u17B5\\u180B-\\u180F\\uFE00-\\uFE0F\\x{E0100}-\\x{E01EF}]*$";

    public static final int NAME_MAX_LENGTH = 100;

    public static final int DESCRIPTION_MAX_LENGTH = 500;

    /** Il ruolo di chi si registra, {@code AuthoritiesConstants.USER}, che da questo package non si può usare. */
    private static final String SELF_REGISTERED_ROLE = "ROLE_USER";

    @Id
    @NotNull
    @Pattern(regexp = CODE_REGEX)
    @Column(name = "code", length = 50, nullable = false)
    private String code;

    @NotBlank
    @Size(max = NAME_MAX_LENGTH)
    @Pattern(regexp = TEXT_REGEX)
    @Pattern(regexp = NAME_REGEX)
    @Column(name = "name", length = NAME_MAX_LENGTH, nullable = false)
    private String name;

    @Size(max = DESCRIPTION_MAX_LENGTH)
    @Pattern(regexp = TEXT_REGEX)
    @Column(name = "description", length = DESCRIPTION_MAX_LENGTH)
    private String description;

    @Column(name = "parent_code", length = 50)
    private String parentCode;

    @Column(name = "system", nullable = false)
    private boolean system;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @ElementCollection
    @CollectionTable(name = "app_role_permission", joinColumns = @JoinColumn(name = "role_code", referencedColumnName = "code"))
    @Column(name = "permission", length = 100, nullable = false)
    private Set<String> permissions = new HashSet<>();

    /**
     * Porta un nome o una descrizione alla forma in cui si salva: lo stesso testo scritto in due modi (accenti composti,
     * spazi doppi o unificatori) diventa uguale. A capo e tabulazioni diventano spazi: il testo resta su una riga.
     *
     * @param text il testo ricevuto, anche {@code null}
     * @return il testo senza spazi ai lati, {@code null} se non c'era
     */
    public static String normalizeText(String text) {
        return text == null ? null : Normalizer.normalize(text, Normalizer.Form.NFC).replaceAll("[\\p{Z}\\t\\n\\r]+", " ").strip();
    }

    /**
     * Se chi ha il ruolo è un amministratore, con tutti i permessi: vale per ogni ruolo in radice. {@code ROLE_USER} non
     * ha un padre ma sta fuori dall'albero. La stessa regola è in {@code AppRoleRepository.IS_ADMINISTRATOR}.
     *
     * @return vero per {@code ROLE_ADMIN} e per i ruoli creati senza padre
     */
    public boolean isAdministrator() {
        return parentCode == null && !SELF_REGISTERED_ROLE.equals(code);
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getParentCode() {
        return parentCode;
    }

    public void setParentCode(String parentCode) {
        this.parentCode = parentCode;
    }

    public boolean isSystem() {
        return system;
    }

    public void setSystem(boolean system) {
        this.system = system;
    }

    public Long getVersion() {
        return version;
    }

    public void setVersion(Long version) {
        this.version = version;
    }

    public Set<String> getPermissions() {
        return permissions;
    }

    public void setPermissions(Set<String> permissions) {
        this.permissions = permissions;
    }

    @Override
    public boolean equals(Object o) {
        return this == o || (o instanceof AppRole other && code != null && code.equals(other.code));
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(code);
    }

    @Override
    public String toString() {
        return "AppRole{code=" + code + ", parentCode=" + parentCode + ", system=" + system + "}";
    }
}
