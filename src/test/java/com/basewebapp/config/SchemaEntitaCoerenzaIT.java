package com.basewebapp.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.basewebapp.IntegrationTest;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.Table;
import java.lang.reflect.Field;
import java.lang.reflect.ParameterizedType;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Coerenza fra lo schema prodotto dai changelog Liquibase e le entità JPA (B8, AC5): rivela il
 * changelog dimenticato dopo un cambio del JDL, che gli IT generati delle entità lasciano passare.
 *
 * <p>Per ogni campo con {@code @Column} delle entità del metamodel (comprese le
 * {@code @MappedSuperclass}) la colonna deve esistere; se è un {@code String} su
 * {@code character varying} la lunghezza deve essere la {@code length} dell'entità; se
 * {@code nullable = false} la colonna deve essere {@code NOT NULL}. I tipi li confronta Hibernate con
 * {@code hbm2ddl.auto: validate} nei profili di test; le relazioni, gli {@code @Embedded} e i campi
 * senza {@code @Column} non sono controllati. Lo schema è quello di Testcontainers, con i changelog
 * applicati all'avvio.</p>
 *
 * <p>Limiti, che valgono solo per entità scritte a mano (JHipster non genera questi casi): la tabella
 * è quella di {@code @Table} della classe, quindi con l'ereditarietà {@code SINGLE_TABLE} o
 * {@code JOINED} le colonne di una sottoclasse si cercano nella tabella sbagliata;
 * {@code @Table(schema)} è ignorato (si cerca in {@code current_schema()}); i nomi quotati non sono
 * gestiti; si leggono le annotazioni sui campi, non sui getter (accesso per proprietà);
 * {@code @AttributeOverride} è ignorato; si controlla solo che {@code nullable = false} sia
 * {@code NOT NULL}, non il contrario (una colonna {@code NOT NULL} nel DB con un campo facoltativo
 * passa). Tabelle e colonne non si ricavano dal metamodel di Hibernate perché lì lunghezze e
 * obbligatorietà includono anche {@code @Size} e {@code @NotNull} (Bean Validation applicata al DDL):
 * cambierebbe la regola, che è sulle sole {@code @Column}.</p>
 *
 * <p>Il test arriva ai consumer con la rinomina del package e copre anche le loro entità. Procedura per
 * le modifiche allo schema: {@code docs/guida-entita-jdl.md} §3.</p>
 */
@IntegrationTest
class SchemaEntitaCoerenzaIT {

    /**
     * Scostamenti accettati: messaggio esatto dello scostamento → motivo. Uno scostamento dichiarato
     * che non si presenta più fa fallire il test, così l'elenco non invecchia.
     */
    private static final Map<String, String> SCOSTAMENTI_NOTI = Map.of();

    private static final String QUERY_COLONNA =
        "select data_type, character_maximum_length, is_nullable from information_schema.columns" +
        " where table_schema = current_schema() and table_name = ? and column_name = ?";

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void schemaCoerenteConLeEntita() {
        List<String> scostamenti = new ArrayList<>();
        int colonne = 0;
        for (var entita : entityManagerFactory.getMetamodel().getEntities()) {
            Class<?> classe = entita.getJavaType();
            String tabella = nomeTabella(classe);
            for (Field campo : campiMappati(classe)) {
                Column colonna = campo.getAnnotation(Column.class);
                if (colonna == null) {
                    continue;
                }
                colonne++;
                // I valori di una @ElementCollection stanno in una tabella propria (B9b).
                CollectionTable collezione = campo.getAnnotation(CollectionTable.class);
                String tabellaCampo = collezione == null ? tabella : nomeFisico(collezione.name());
                String nomeColonna = nomeFisico(colonna.name().isEmpty() ? campo.getName() : colonna.name());
                scostamenti.addAll(confronta(tabellaCampo, nomeColonna, campo, colonna));
            }
        }

        assertThat(colonne).as("colonne controllate").isPositive();
        Set<String> trovati = new HashSet<>(scostamenti);
        assertThat(
            scostamenti
                .stream()
                .filter(s -> !SCOSTAMENTI_NOTI.containsKey(s))
                .sorted()
        )
            .as("scostamenti fra schema ed entità: manca un changelog? (docs/guida-entita-jdl.md §3)")
            .isEmpty();
        assertThat(
            SCOSTAMENTI_NOTI.keySet()
                .stream()
                .filter(s -> !trovati.contains(s))
                .sorted()
        )
            .as("scostamenti dichiarati che non si presentano più: toglierli da SCOSTAMENTI_NOTI")
            .isEmpty();
    }

    private List<String> confronta(String tabella, String nomeColonna, Field campo, Column colonna) {
        String nome = tabella + "." + nomeColonna;
        List<Map<String, Object>> righe = jdbcTemplate.queryForList(QUERY_COLONNA, tabella, nomeColonna);
        if (righe.isEmpty()) {
            return List.of(nome + ": colonna assente nel DB");
        }
        Map<String, Object> riga = righe.get(0);
        List<String> scostamenti = new ArrayList<>();
        if (contieneStringhe(campo) && "character varying".equals(riga.get("data_type"))) {
            Number lunghezza = (Number) riga.get("character_maximum_length");
            if (lunghezza == null || lunghezza.intValue() != colonna.length()) {
                scostamenti.add(nome + ": varchar(" + lunghezza + ") nel DB, length = " + colonna.length() + " nell'entità");
            }
        }
        if (!colonna.nullable() && "YES".equals(riga.get("is_nullable"))) {
            scostamenti.add(nome + ": NULL ammesso nel DB, nullable = false nell'entità");
        }
        return scostamenti;
    }

    /** Vero per una {@code String} e per una collezione di stringhe. */
    private static boolean contieneStringhe(Field campo) {
        return (
            campo.getType() == String.class ||
            (campo.getGenericType() instanceof ParameterizedType tipo && tipo.getActualTypeArguments()[0] == String.class)
        );
    }

    /** Campi della classe e delle superclassi mappate ({@code @Entity} o {@code @MappedSuperclass}). */
    private static List<Field> campiMappati(Class<?> classe) {
        List<Field> campi = new ArrayList<>();
        for (Class<?> c = classe; c != null && c != Object.class; c = c.getSuperclass()) {
            if (c.isAnnotationPresent(Entity.class) || c.isAnnotationPresent(MappedSuperclass.class)) {
                campi.addAll(List.of(c.getDeclaredFields()));
            }
        }
        return campi;
    }

    private static String nomeTabella(Class<?> classe) {
        Table table = classe.getAnnotation(Table.class);
        return nomeFisico(table == null || table.name().isEmpty() ? classe.getSimpleName() : table.name());
    }

    /** Nome fisico come lo produce {@code CamelCaseToUnderscoresNamingStrategy}, la strategia di default. */
    private static String nomeFisico(String nome) {
        return nome.replaceAll("([a-z0-9])([A-Z])", "$1_$2").replace('.', '_').toLowerCase();
    }
}
