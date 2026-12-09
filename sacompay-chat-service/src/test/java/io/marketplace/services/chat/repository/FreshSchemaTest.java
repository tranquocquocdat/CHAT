package io.marketplace.services.chat.repository;

import static org.assertj.core.api.Assertions.*;

import io.marketplace.services.chat.utils.Json;

import liquibase.integration.spring.SpringLiquibase;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

class FreshSchemaTest {
    SpringLiquibase migration(DriverManagerDataSource db) {
        SpringLiquibase lb = new SpringLiquibase();
        lb.setDataSource(db);
        lb.setChangeLog("classpath:db/liquibase/changelog/oracle/liquibase-changelog.xml");
        return lb;
    }

    @Test
    void customerRenamePreservesExistingRowsAndAllowsLoginUserName() throws Exception {
        DriverManagerDataSource db =
                new DriverManagerDataSource(
                        "jdbc:h2:mem:rename-" + Json.id() + ";MODE=Oracle;DB_CLOSE_DELAY=-1",
                        "sa",
                        "");
        SpringLiquibase initial = new SpringLiquibase();
        initial.setDataSource(db);
        initial.setChangeLog("classpath:db/liquibase/changelog/oracle/0001-initialize-schema.xml");
        initial.afterPropertiesSet();
        JdbcTemplate jdbc = new JdbcTemplate(db);
        jdbc.update(
                "INSERT INTO chat_session(chat_id,owner_id,state) VALUES('existing','customer-123','ACTIVE')");
        migration(db).afterPropertiesSet();
        assertThat(
                        jdbc.queryForObject(
                                "SELECT customer_id FROM chat_session WHERE chat_id='existing'",
                                String.class))
                .isEqualTo("customer-123");
        assertThat(
                        jdbc.queryForObject(
                                "SELECT user_name FROM chat_session WHERE chat_id='existing'",
                                String.class))
                .isNull();
        jdbc.update(
                "INSERT INTO chat_session(chat_id,customer_id,user_name,state) VALUES('new','customer-456','0901234567','ACTIVE')");
        migration(db).afterPropertiesSet();
        assertThat(
                        jdbc.queryForObject(
                                "SELECT user_name FROM chat_session WHERE chat_id='new'",
                                String.class))
                .isEqualTo("0901234567");
        assertThat(
                        jdbc.queryForObject(
                                "SELECT COUNT(*) FROM information_schema.columns WHERE table_name='CHAT_SESSION' AND column_name='OWNER_ID'",
                                Integer.class))
                .isZero();
    }

    @Test
    void freshBaselineCreatesCurrentSchemaAndIsRepeatable() throws Exception {
        DriverManagerDataSource db =
                new DriverManagerDataSource(
                        "jdbc:h2:mem:fresh-" + Json.id() + ";MODE=Oracle;DB_CLOSE_DELAY=-1",
                        "sa",
                        "");
        migration(db).afterPropertiesSet();
        JdbcTemplate jdbc = new JdbcTemplate(db);
        jdbc.update(
                "INSERT INTO chat_session(chat_id,customer_id,state) VALUES('c','owner','ACTIVE')");
        jdbc.update(
                "INSERT INTO chat_message(chat_id,message_id,created_at,body_json) VALUES('c','m',1,'{}')");
        jdbc.update(
                "INSERT INTO transfer_draft(draft_id,chat_id,version,task_type,body_json) VALUES('d','c',1,'mobile.topup','{}')");
        jdbc.update("UPDATE chat_session SET current_draft_id='d' WHERE chat_id='c'");
        jdbc.update(
                "INSERT INTO chat_turn(turn_id,chat_id,client_message_id,payload_hash,state,attempt_token,deadline,base_version,user_message_id) VALUES('t','c','m','hash','PENDING','attempt',10,0,'m')");
        assertThatThrownBy(
                        () ->
                                jdbc.update(
                                        "UPDATE chat_turn SET state='COMPLETE' WHERE turn_id='t'"))
                .isInstanceOf(DataIntegrityViolationException.class);
        jdbc.update("UPDATE chat_turn SET state='COMPLETE',replay_json='{}' WHERE turn_id='t'");
        assertThatThrownBy(
                        () ->
                                jdbc.update(
                                        "UPDATE chat_turn SET user_message_id=NULL WHERE turn_id='t'"))
                .isInstanceOf(DataIntegrityViolationException.class);
        migration(db).afterPropertiesSet();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM chat_message", Integer.class))
                .isEqualTo(1);
        assertThat(
                        jdbc.queryForObject(
                                "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='PUBLIC' AND table_name IN ('CHAT_SESSION','CHAT_MESSAGE','CHAT_TURN','TRANSFER_DRAFT')",
                                Integer.class))
                .isEqualTo(4);
        assertThat(
                        jdbc.queryForObject(
                                "SELECT COUNT(*) FROM information_schema.columns WHERE table_schema='PUBLIC' AND column_name IN ('SEQ','NEXT_SEQ','IMAGE_FAILURES','DRAFT_JSON')",
                                Integer.class))
                .isZero();
    }

    @Test
    void existingTablesAreRejectedWithoutAdoptionOrDataChanges() throws Exception {
        DriverManagerDataSource db =
                new DriverManagerDataSource(
                        "jdbc:h2:mem:existing-" + Json.id() + ";MODE=Oracle;DB_CLOSE_DELAY=-1",
                        "sa",
                        "");
        JdbcTemplate jdbc = new JdbcTemplate(db);
        jdbc.execute("CREATE TABLE chat_session(chat_id VARCHAR(64))");
        jdbc.update("INSERT INTO chat_session VALUES('keep')");
        assertThatThrownBy(() -> migration(db).afterPropertiesSet()).isInstanceOf(Exception.class);
        assertThat(jdbc.queryForObject("SELECT chat_id FROM chat_session", String.class))
                .isEqualTo("keep");
    }
}
