package io.marketplace.services.chat.repository;

import static org.assertj.core.api.Assertions.*;

import io.marketplace.services.chat.utils.Json;

import liquibase.exception.LiquibaseException;
import liquibase.integration.spring.SpringLiquibase;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;

import javax.sql.DataSource;

class LiquibaseMigrationTest {
    @Test
    void taskTypeDefaultsToTransferAndAllowsTopupWithoutChangingTheDocument() throws Exception {
        DataSource db = database();
        apply(db, false);
        JdbcTemplate jdbc = new JdbcTemplate(db);
        jdbc.update(
                "INSERT INTO chat_session(chat_id,customer_id,state) VALUES('tasks','owner','ACTIVE')");
        String original = "{\"draft_id\":\"legacy-task\",\"version\":1,\"amount\":500000}";
        jdbc.update(
                "INSERT INTO transfer_draft(draft_id,chat_id,version,body_json) VALUES('legacy-task','tasks',1,?)",
                original);
        assertThat(
                        jdbc.queryForObject(
                                "SELECT task_type FROM transfer_draft WHERE draft_id='legacy-task'",
                                String.class))
                .isEqualTo("transfer.domestic");
        jdbc.update(
                "INSERT INTO transfer_draft(draft_id,chat_id,version,body_json,task_type) VALUES('topup-task','tasks',1,'{}','mobile.topup')");
        apply(db, false);
        assertThat(
                        jdbc.queryForObject(
                                "SELECT body_json FROM transfer_draft WHERE draft_id='legacy-task'",
                                String.class))
                .isEqualTo(original);
        assertThatThrownBy(
                        () ->
                                jdbc.update(
                                        "UPDATE transfer_draft SET task_type='unexpected' WHERE draft_id='topup-task'"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void standardUppercaseH2AlsoSupportsRepeatStartup() throws Exception {
        DriverManagerDataSource db =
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
                .isEqualTo(8);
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
        SpringLiquibase migration = new SpringLiquibase();
        migration.setDataSource(dataSource);
        migration.setDefaultSchema("public");
        migration.setLiquibaseSchema("public");
        migration.setDatabaseChangeLogTable("databasechangelog");
        migration.setDatabaseChangeLogLockTable("databasechangeloglock");
        migration.setChangeLog("classpath:db/liquibase/changelog/liquibase-changelog.xml");
        migration.setChangeLogParameters(Map.of("allowLegacySchema", Boolean.toString(adopt)));
        migration.afterPropertiesSet();
    }

    void legacy(DataSource db, boolean v2) {
        new ResourceDatabasePopulator(new ClassPathResource("db/migration/h2/V1__chat.sql"))
                .execute(db);
        if (v2) {
            new ResourceDatabasePopulator(
                            new ClassPathResource("db/migration/h2/V2__image_attempts.sql"))
                    .execute(db);
        }
        JdbcTemplate jdbc = new JdbcTemplate(db);
        jdbc.execute("CREATE TABLE flyway_schema_history(installed_rank INTEGER PRIMARY KEY)");
        jdbc.update(
                "INSERT INTO chat_session(chat_id,owner_id,state,next_seq,draft_version) VALUES('old','owner','ACTIVE',2,0)");
        jdbc.update(
                "INSERT INTO chat_message(message_id,chat_id,seq,created_at,body_json) VALUES('old-msg','old',1,123,?)",
                "{\"text\":\"Chuyển mẹ 500k\"}");
    }

    @Test
    void freshSchemaAndRepeatStartupPreserveDataAndMigrationCount() throws Exception {
        DataSource db = database();
        apply(db, false);
        JdbcTemplate jdbc = new JdbcTemplate(db);
        jdbc.update(
                "INSERT INTO chat_session(chat_id,customer_id,state) VALUES('new','owner','ACTIVE')");
        apply(db, false);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM DATABASECHANGELOG", Integer.class))
                .isEqualTo(8);
        assertThat(
                        jdbc.queryForObject(
                                "SELECT image_failures FROM chat_session WHERE chat_id='new'",
                                Integer.class))
                .isZero();
    }

    @Test
    void adoptsRecognizedLegacySchemaOnlyWithOptInAndPreservesMessages() throws Exception {
        DataSource db = database();
        legacy(db, true);
        assertThatThrownBy(() -> apply(db, false)).isInstanceOf(LiquibaseException.class);
        apply(db, true);
        JdbcTemplate jdbc = new JdbcTemplate(db);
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
    void backfillsCurrentDraftsAndTurnBasesWithoutRewritingHistory() throws Exception {
        DataSource db = database();
        legacy(db, true);
        JdbcTemplate jdbc = new JdbcTemplate(db);
        String first = "{\"draft_id\":\"d1\",\"version\":1,\"amount\":null}";
        String latest = "{\"draft_id\":\"d1\",\"version\":2,\"amount\":500000}";
        String nextDraft = "{\"draft_id\":\"d2\",\"version\":3,\"amount\":700000}";
        String message =
                "{ \"role\":\"SAMI\", \"blocks\":[{\"type\":\"transfer_draft\",\"draft\":"
                        + first
                        + "}] }";
        String replay =
                "{\"legacy_field\":true,\"assistant_message\":{\"blocks\":[{\"type\":\"transfer_draft\",\"draft\":"
                        + latest
                        + "}]}}";
        jdbc.update("UPDATE chat_message SET body_json=? WHERE message_id='old-msg'", message);
        String firstInternal =
                first.substring(0, first.length() - 1)
                        + ",\"_options\":[\"private\"],\"bank_options\":[]}";
        for (String body : new String[] {firstInternal, latest, nextDraft}) {
            JsonNode parsed = new ObjectMapper().readTree(body);
            jdbc.update(
                    "INSERT INTO transfer_draft_version(draft_id,version,chat_id,body_json) VALUES(?,?,'old',?)",
                    parsed.get("draft_id").asString(),
                    parsed.get("version").asInt(),
                    body);
        }
        jdbc.update(
                "UPDATE chat_session SET draft_version=3,draft_json=? WHERE chat_id='old'",
                nextDraft);
        jdbc.update(
                "INSERT INTO chat_turn VALUES('t1','old','c1','hash','COMPLETE','attempt',1,1,'old-msg',?)",
                replay);
        jdbc.update(
                "INSERT INTO chat_turn VALUES('t2','old','c2','hash','PROCESSING','attempt',2,3,'old-msg',NULL)");
        apply(db, true);
        apply(db, false);
        assertThat(
                        jdbc.queryForObject(
                                "SELECT current_draft_id FROM chat_session WHERE chat_id='old'",
                                String.class))
                .isEqualTo("d2");
        assertThat(
                        jdbc.queryForObject(
                                "SELECT version FROM transfer_draft WHERE draft_id='d1'",
                                Integer.class))
                .isEqualTo(2);
        assertThat(
                        jdbc.queryForObject(
                                "SELECT body_json FROM transfer_draft WHERE draft_id='d2'",
                                String.class))
                .isEqualTo(nextDraft);
        assertThat(
                        jdbc.queryForObject(
                                "SELECT base_draft_id FROM chat_turn WHERE turn_id='t1'",
                                String.class))
                .isEqualTo("d1");
        assertThat(
                        jdbc.queryForObject(
                                "SELECT base_draft_id FROM chat_turn WHERE turn_id='t2'",
                                String.class))
                .isEqualTo("d2");
        assertThat(
                        jdbc.queryForObject(
                                "SELECT state FROM chat_turn WHERE turn_id='t2'", String.class))
                .isEqualTo("PENDING");
        assertThat(
                        jdbc.queryForObject(
                                "SELECT body_json FROM chat_message WHERE message_id='old-msg'",
                                String.class))
                .isEqualTo(message);
        assertThat(
                        jdbc.queryForObject(
                                "SELECT replay_json FROM chat_turn WHERE turn_id='t1'",
                                String.class))
                .isEqualTo(replay);
        assertThatThrownBy(
                        () ->
                                jdbc.queryForObject(
                                        "SELECT COUNT(*) FROM transfer_draft_version",
                                        Integer.class))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void closedDraftKeepsItsLatestBodyAndClearsTheFollowingTurnsBase() throws Exception {
        DataSource db = database();
        legacy(db, true);
        JdbcTemplate jdbc = new JdbcTemplate(db);
        String body =
                "{\"draft_id\":\"closed\",\"version\":2,\"status\":\"CANCELLED\",\"_options\":[1]}";
        jdbc.update("INSERT INTO transfer_draft_version VALUES('closed',2,'old',?)", body);
        jdbc.update("UPDATE chat_session SET draft_version=2,draft_json=NULL WHERE chat_id='old'");
        jdbc.update(
                "INSERT INTO chat_turn VALUES('t','old','client','hash','PROCESSING','attempt',1,2,'old-msg',NULL)");
        apply(db, true);
        assertThat(
                        jdbc.queryForObject(
                                "SELECT body_json FROM transfer_draft WHERE draft_id='closed'",
                                String.class))
                .isEqualTo(body);
        assertThat(
                        jdbc.queryForObject(
                                "SELECT current_draft_id FROM chat_session WHERE chat_id='old'",
                                String.class))
                .isNull();
        assertThat(
                        jdbc.queryForObject(
                                "SELECT base_draft_id FROM chat_turn WHERE turn_id='t'",
                                String.class))
                .isNull();
        assertThat(
                        jdbc.queryForObject(
                                "SELECT base_version FROM chat_turn WHERE turn_id='t'",
                                Integer.class))
                .isZero();
    }

    @Test
    void refusesToDiscardAnUnrepresentedHistoricalSnapshotBeforeChangingSchema() {
        DataSource db = database();
        legacy(db, true);
        JdbcTemplate jdbc = new JdbcTemplate(db);
        jdbc.update(
                "INSERT INTO transfer_draft_version VALUES('d1',1,'old','{\"draft_id\":\"d1\",\"version\":1}')");
        jdbc.update(
                "INSERT INTO transfer_draft_version VALUES('d1',2,'old','{\"draft_id\":\"d1\",\"version\":2}')");
        assertThatThrownBy(() -> apply(db, true))
                .hasStackTraceContaining("Historical snapshot is not preserved");
        assertThat(
                        jdbc.queryForObject(
                                "SELECT COUNT(*) FROM transfer_draft_version", Integer.class))
                .isEqualTo(2);
        assertThat(
                        jdbc.queryForObject(
                                "SELECT draft_version FROM chat_session WHERE chat_id='old'",
                                Integer.class))
                .isZero();
        assertThat(
                        jdbc.queryForObject(
                                "SELECT COUNT(*) FROM information_schema.tables WHERE table_name='transfer_draft'",
                                Integer.class))
                .isZero();
    }

    @Test
    void targetConstraintsRejectInvalidStateAndDraftReferences() throws Exception {
        DataSource db = database();
        apply(db, false);
        JdbcTemplate jdbc = new JdbcTemplate(db);
        jdbc.update(
                "INSERT INTO chat_session(chat_id,customer_id,state) VALUES('c','owner','ACTIVE')");
        jdbc.update("INSERT INTO chat_message VALUES('m','c',1,'{}')");
        for (String sql :
                new String[] {
                    "UPDATE chat_session SET state='OTHER' WHERE chat_id='c'",
                    "UPDATE chat_session SET image_failures=-1 WHERE chat_id='c'",
                    "UPDATE chat_session SET current_draft_id='missing' WHERE chat_id='c'",
                    "INSERT INTO transfer_draft(draft_id,chat_id,version,body_json) VALUES('d','c',0,'{}')",
                    "INSERT INTO chat_turn(turn_id,chat_id,client_message_id,payload_hash,state,attempt_token,deadline,base_version,user_message_id) VALUES('t','c','client','hash','COMPLETE','a',1,0,'m')",
                    "INSERT INTO chat_turn(turn_id,chat_id,client_message_id,payload_hash,state,attempt_token,deadline,base_version,user_message_id) VALUES('t','c','client','hash','PENDING','a',1,1,'m')",
                    "INSERT INTO chat_turn(turn_id,chat_id,client_message_id,payload_hash,state,attempt_token,deadline,base_version,user_message_id) VALUES('t','c','client','hash','PROCESSING','a',1,0,'m')"
                }) {
            assertThatThrownBy(() -> jdbc.execute(sql))
                    .isInstanceOf(DataIntegrityViolationException.class);
        }
    }

    @Test
    void legacyV1GetsOnlyTheMissingImageCounter() throws Exception {
        DataSource db = database();
        legacy(db, false);
        apply(db, true);
        JdbcTemplate jdbc = new JdbcTemplate(db);
        assertThat(
                        jdbc.queryForObject(
                                "SELECT image_failures FROM chat_session WHERE chat_id='old'",
                                Integer.class))
                .isZero();
        assertThat(
                        jdbc.queryForObject(
                                "SELECT COUNT(*) FROM DATABASECHANGELOG WHERE EXECTYPE='EXECUTED'",
                                Integer.class))
                .isEqualTo(7);
    }

    @Test
    void refusesPartialOrUnrecognizedSchemasAndMissingUniqueness() {
        DataSource partial = database();
        new JdbcTemplate(partial).execute("CREATE TABLE chat_session(chat_id VARCHAR(64))");
        assertThatThrownBy(() -> apply(partial, true))
                .isInstanceOf(LiquibaseException.class)
                .hasStackTraceContaining("preconditions failed");
        DataSource broken = database();
        legacy(broken, true);
        new JdbcTemplate(broken).execute("ALTER TABLE chat_turn DROP CONSTRAINT uq_turn_client");
        assertThatThrownBy(() -> apply(broken, true)).isInstanceOf(LiquibaseException.class);
        DataSource unknown = database();
        legacy(unknown, true);
        new JdbcTemplate(unknown).execute("DROP TABLE flyway_schema_history");
        assertThatThrownBy(() -> apply(unknown, true)).isInstanceOf(LiquibaseException.class);
    }

    @Test
    void timelineUpgradePreservesOrderAndBodiesThenDropsBothCounters() throws Exception {
        DataSource db = database();
        legacy(db, true);
        JdbcTemplate jdbc = new JdbcTemplate(db);
        jdbc.update("UPDATE chat_session SET next_seq=4 WHERE chat_id='old'");
        String body = "{\"role\":\"USER\",\"sequence\":2}";
        jdbc.update(
                "INSERT INTO chat_message(message_id,chat_id,seq,created_at,body_json) VALUES('z-user','old',2,123,?)",
                body);
        jdbc.update(
                "INSERT INTO chat_message(message_id,chat_id,seq,created_at,body_json) VALUES('a-sami','old',3,100,'{}')");
        apply(db, true);
        assertThat(
                        jdbc.queryForList(
                                "SELECT message_id FROM chat_message ORDER BY created_at,message_id",
                                String.class))
                .containsExactly("old-msg", "z-user", "a-sami");
        assertThat(
                        jdbc.queryForList(
                                "SELECT created_at FROM chat_message ORDER BY created_at,message_id",
                                Long.class))
                .containsExactly(123L, 124L, 125L);
        assertThat(
                        jdbc.queryForObject(
                                "SELECT body_json FROM chat_message WHERE message_id='z-user'",
                                String.class))
                .isEqualTo(body);
        assertThat(
                        jdbc.queryForObject(
                                "SELECT COUNT(*) FROM information_schema.columns WHERE (table_name='chat_message' AND column_name='seq') OR (table_name='chat_session' AND column_name='next_seq')",
                                Integer.class))
                .isZero();
        apply(db, false);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM chat_message", Integer.class))
                .isEqualTo(3);
    }
}
