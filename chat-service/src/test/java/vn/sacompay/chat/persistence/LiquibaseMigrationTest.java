package vn.sacompay.chat.persistence;

import static org.assertj.core.api.Assertions.*;

import java.util.Map;
import javax.sql.DataSource;
import liquibase.integration.spring.SpringLiquibase;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import vn.sacompay.chat.support.Json;

class LiquibaseMigrationTest {
    @Test
    void standardUppercaseH2AlsoSupportsRepeatStartup() throws Exception {
        var db =
                new DriverManagerDataSource(
                        "jdbc:h2:mem:lb-upper-" + Json.id() + ";MODE=Oracle;DB_CLOSE_DELAY=-1",
                        "sa",
                        "");
        apply(db, false);
        apply(db, false);
        assertThat(
                        new JdbcTemplate(db)
                                .queryForObject(
                                        "SELECT COUNT(*) FROM DATABASECHANGELOG", Integer.class))
                .isEqualTo(2);
    }

    DataSource database() {
        return new DriverManagerDataSource(
                "jdbc:h2:mem:lb-"
                        + Json.id()
                        + ";MODE=Oracle;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
                "sa",
                "");
    }

    void apply(DataSource dataSource, boolean adopt) throws Exception {
        var migration = new SpringLiquibase();
        migration.setDataSource(dataSource);
        migration.setDefaultSchema("public");
        migration.setLiquibaseSchema("public");
        migration.setDatabaseChangeLogTable("databasechangelog");
        migration.setDatabaseChangeLogLockTable("databasechangeloglock");
        migration.setChangeLog("classpath:db/changelog/db.changelog-master.xml");
        migration.setChangeLogParameters(Map.of("allowLegacySchema", Boolean.toString(adopt)));
        migration.afterPropertiesSet();
    }

    void legacy(DataSource db, boolean v2) {
        new ResourceDatabasePopulator(new ClassPathResource("db/migration/h2/V1__chat.sql"))
                .execute(db);
        if (v2)
            new ResourceDatabasePopulator(
                            new ClassPathResource("db/migration/h2/V2__image_attempts.sql"))
                    .execute(db);
        var jdbc = new JdbcTemplate(db);
        jdbc.execute("CREATE TABLE flyway_schema_history(installed_rank INTEGER PRIMARY KEY)");
        jdbc.update(
                "INSERT INTO chat_session(chat_id,owner_id,state,next_seq,draft_version) VALUES('old','owner','ACTIVE',2,0)");
        jdbc.update(
                "INSERT INTO chat_message(message_id,chat_id,seq,created_at,body_json) VALUES('old-msg','old',1,123,?)",
                "{\"text\":\"Chuyển mẹ 500k\"}");
    }

    @Test
    void freshSchemaAndRepeatStartupPreserveDataAndMigrationCount() throws Exception {
        var db = database();
        apply(db, false);
        var jdbc = new JdbcTemplate(db);
        jdbc.update(
                "INSERT INTO chat_session(chat_id,owner_id,state,next_seq,draft_version) VALUES('new','owner','ACTIVE',2,0)");
        apply(db, false);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM DATABASECHANGELOG", Integer.class))
                .isEqualTo(2);
        assertThat(
                        jdbc.queryForObject(
                                "SELECT image_failures FROM chat_session WHERE chat_id='new'",
                                Integer.class))
                .isZero();
    }

    @Test
    void adoptsRecognizedLegacySchemaOnlyWithOptInAndPreservesMessages() throws Exception {
        var db = database();
        legacy(db, true);
        assertThatThrownBy(() -> apply(db, false))
                .isInstanceOf(liquibase.exception.LiquibaseException.class);
        apply(db, true);
        var jdbc = new JdbcTemplate(db);
        assertThat(
                        jdbc.queryForObject(
                                "SELECT body_json FROM chat_message WHERE message_id='old-msg'",
                                String.class))
                .contains("Chuyển mẹ 500k");
        assertThat(
                        jdbc.queryForObject(
                                "SELECT COUNT(*) FROM DATABASECHANGELOG WHERE EXECTYPE='MARK_RAN'",
                                Integer.class))
                .isEqualTo(2);
        apply(db, false);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM chat_message", Integer.class))
                .isEqualTo(1);
    }

    @Test
    void legacyV1GetsOnlyTheMissingImageCounter() throws Exception {
        var db = database();
        legacy(db, false);
        apply(db, true);
        var jdbc = new JdbcTemplate(db);
        assertThat(
                        jdbc.queryForObject(
                                "SELECT image_failures FROM chat_session WHERE chat_id='old'",
                                Integer.class))
                .isZero();
        assertThat(
                        jdbc.queryForObject(
                                "SELECT COUNT(*) FROM DATABASECHANGELOG WHERE EXECTYPE='EXECUTED'",
                                Integer.class))
                .isEqualTo(1);
    }

    @Test
    void refusesPartialOrUnrecognizedSchemasAndMissingUniqueness() {
        var partial = database();
        new JdbcTemplate(partial).execute("CREATE TABLE chat_session(chat_id VARCHAR(64))");
        assertThatThrownBy(() -> apply(partial, true))
                .isInstanceOf(liquibase.exception.LiquibaseException.class)
                .hasStackTraceContaining("preconditions failed");
        var broken = database();
        legacy(broken, true);
        new JdbcTemplate(broken).execute("ALTER TABLE chat_turn DROP CONSTRAINT uq_turn_client");
        assertThatThrownBy(() -> apply(broken, true))
                .isInstanceOf(liquibase.exception.LiquibaseException.class);
        var unknown = database();
        legacy(unknown, true);
        new JdbcTemplate(unknown).execute("DROP TABLE flyway_schema_history");
        assertThatThrownBy(() -> apply(unknown, true))
                .isInstanceOf(liquibase.exception.LiquibaseException.class);
    }
}
