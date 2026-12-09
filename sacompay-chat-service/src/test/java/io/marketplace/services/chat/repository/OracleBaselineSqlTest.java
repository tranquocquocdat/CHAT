package io.marketplace.services.chat.repository;

import static org.assertj.core.api.Assertions.*;

import liquibase.Contexts;
import liquibase.LabelExpression;
import liquibase.Liquibase;
import liquibase.database.Database;
import liquibase.database.DatabaseFactory;
import liquibase.database.OfflineConnection;
import liquibase.resource.ClassLoaderResourceAccessor;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;

class OracleBaselineSqlTest {
    @TempDir Path temp;

    @Test
    void oracleDialectGeneratesTheFinalTablesAndWholePlsqlTrigger() throws Exception {
        try (ClassLoaderResourceAccessor resources = new ClassLoaderResourceAccessor()) {
            OfflineConnection connection =
                    new OfflineConnection(
                            "offline:oracle?version=19.0&changeLogFile="
                                    + temp.resolve("changes.csv").toString().replace('\\', '/'),
                            resources);
            Database db =
                    DatabaseFactory.getInstance().findCorrectDatabaseImplementation(connection);
            try (Liquibase lb =
                    new Liquibase(
                            "db/liquibase/changelog/oracle/liquibase-changelog.xml",
                            resources,
                            db)) {
                StringWriter out = new StringWriter();
                lb.updateSql(new Contexts(), new LabelExpression(), out);
                String sql = out.toString();
                assertThat(sql)
                        .containsIgnoringCase("CREATE TABLE chat_session")
                        .containsIgnoringCase("RENAME COLUMN owner_id TO customer_id")
                        .containsIgnoringCase("user_name")
                        .containsIgnoringCase("CREATE TABLE chat_message")
                        .containsIgnoringCase("CREATE TABLE chat_turn")
                        .containsIgnoringCase("CREATE TABLE transfer_draft")
                        .containsIgnoringCase("NUMBER(19")
                        .containsIgnoringCase("CLOB")
                        .containsIgnoringCase("CREATE OR REPLACE TRIGGER tr_turn_replay")
                        .contains("raise_application_error(-20001");
                assertThat(sql)
                        .doesNotContain("transfer_draft_version", "next_seq", "image_failures");
                String output = System.getProperty("oracle.ddl.output");
                if (output != null) {
                    Files.writeString(Path.of(output), sql);
                }
            }
        }
    }
}
