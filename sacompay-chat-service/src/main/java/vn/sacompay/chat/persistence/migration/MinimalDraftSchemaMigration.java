package vn.sacompay.chat.persistence.migration;

import liquibase.change.custom.CustomTaskChange;
import liquibase.database.Database;
import liquibase.database.jvm.JdbcConnection;
import liquibase.exception.CustomChangeException;
import liquibase.exception.ValidationErrors;
import liquibase.resource.ResourceAccessor;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** One-time JDBC data conversion; runtime persistence remains Spring Data JPA. */
public final class MinimalDraftSchemaMigration implements CustomTaskChange {
    private final ObjectMapper mapper = new ObjectMapper();

    private record Snapshot(String id, String chat, int version, String body, JsonNode json) {}

    private record Session(String id, String current) {}

    private record Base(String turn, String draft, int version) {}

    @Override
    public void execute(Database database) throws CustomChangeException {
        try {
            migrate(
                    ((JdbcConnection) database.getConnection()).getUnderlyingConnection(),
                    "oracle".equals(database.getShortName()));
        } catch (Exception error) {
            throw new CustomChangeException(
                    "Minimal draft schema migration stopped: " + error.getMessage(), error);
        }
    }

    private void migrate(Connection connection, boolean oracle) throws Exception {
        // Complete preflight before any DDL (Oracle commits DDL implicitly).
        Map<String, Snapshot> latest = new LinkedHashMap<>();
        Map<String, Snapshot> byChatVersion = new HashMap<>();
        List<Snapshot> snapshots = new ArrayList<>();
        try (var statement = connection.createStatement();
                var rows =
                        statement.executeQuery(
                                "SELECT draft_id,chat_id,version,body_json FROM transfer_draft_version")) {
            while (rows.next()) {
                String body = rows.getString(4);
                JsonNode json = mapper.readTree(body);
                Snapshot snapshot =
                        new Snapshot(
                                rows.getString(1), rows.getString(2), rows.getInt(3), body, json);
                require(
                        snapshot.version > 0
                                && snapshot.id.equals(json.path("draft_id").asText())
                                && snapshot.version == json.path("version").asInt(),
                        "Invalid legacy draft identity/version");
                Snapshot previous = latest.get(snapshot.id);
                require(
                        previous == null || previous.chat.equals(snapshot.chat),
                        "Draft identity spans multiple sessions");
                if (previous == null || previous.version < snapshot.version)
                    latest.put(snapshot.id, snapshot);
                require(
                        byChatVersion.put(key(snapshot.chat, snapshot.version), snapshot) == null,
                        "Ambiguous legacy session draft version");
                snapshots.add(snapshot);
            }
        }
        Map<String, List<JsonNode>> history = new HashMap<>();
        for (String sql :
                List.of(
                        "SELECT chat_id,body_json FROM chat_message",
                        "SELECT chat_id,replay_json FROM chat_turn WHERE replay_json IS NOT NULL")) {
            try (var statement = connection.createStatement();
                    var rows = statement.executeQuery(sql)) {
                while (rows.next()) {
                    collectDrafts(
                            mapper.readTree(rows.getString(2)),
                            history.computeIfAbsent(
                                    rows.getString(1), ignored -> new ArrayList<>()));
                }
            }
        }
        for (Snapshot snapshot : snapshots) {
            if (latest.get(snapshot.id) == snapshot) continue;
            JsonNode business = publicDraft(snapshot.json);
            require(
                    history.getOrDefault(snapshot.chat, List.of()).stream()
                            .anyMatch(business::equals),
                    "Historical snapshot is not preserved in message/replay: "
                            + snapshot.id
                            + " v"
                            + snapshot.version
                            + ". Keep the legacy database and archive/reconcile this snapshot before retrying; no V3 schema changes were made.");
        }
        List<Session> sessions = new ArrayList<>();
        try (var statement = connection.createStatement();
                var rows =
                        statement.executeQuery(
                                "SELECT chat_id,state,next_seq,image_failures,draft_version,draft_json FROM chat_session")) {
            while (rows.next()) {
                require(
                        List.of("ACTIVE", "CLOSED").contains(rows.getString(2))
                                && rows.getLong(3) >= 1
                                && rows.getInt(4) >= 0,
                        "Invalid legacy session state/counter");
                String current = null;
                String body = rows.getString(6);
                if (body != null) {
                    JsonNode json = mapper.readTree(body);
                    current = json.path("draft_id").asText();
                    Snapshot snapshot = latest.get(current);
                    require(
                            snapshot != null
                                    && snapshot.chat.equals(rows.getString(1))
                                    && snapshot.version == rows.getInt(5)
                                    && snapshot.json.equals(json),
                            "Active session draft does not match latest legacy snapshot");
                }
                sessions.add(new Session(rows.getString(1), current));
            }
        }
        List<Base> bases = new ArrayList<>();
        try (var statement = connection.createStatement();
                var rows =
                        statement.executeQuery(
                                "SELECT turn_id,chat_id,base_version,state,replay_json FROM chat_turn")) {
            while (rows.next()) {
                String state = rows.getString(4);
                require(
                        List.of("PROCESSING", "COMPLETE").contains(state),
                        "Invalid legacy turn state");
                require(
                        !state.equals("COMPLETE") || rows.getString(5) != null,
                        "Completed legacy turn has no replay");
                int version = rows.getInt(3);
                String draft = null;
                require(version >= 0, "Invalid legacy turn base version");
                if (version > 0) {
                    Snapshot snapshot = byChatVersion.get(key(rows.getString(2), version));
                    require(snapshot != null, "Cannot derive legacy turn base draft identity");
                    String status = snapshot.json.path("status").asText();
                    if (List.of("CANCELLED", "CLOSED").contains(status)) version = 0;
                    else draft = snapshot.id;
                }
                bases.add(new Base(rows.getString(1), draft, version));
            }
        }
        String idType = oracle ? "VARCHAR2(64 CHAR)" : "VARCHAR(64)";
        String versionType = oracle ? "NUMBER(10)" : "INTEGER";
        sql(
                connection,
                "CREATE TABLE transfer_draft (draft_id "
                        + idType
                        + " PRIMARY KEY, chat_id "
                        + idType
                        + " NOT NULL REFERENCES chat_session(chat_id), version "
                        + versionType
                        + " NOT NULL, body_json CLOB NOT NULL, CONSTRAINT ck_draft_version CHECK(version>=1))");
        sql(connection, "ALTER TABLE chat_session ADD current_draft_id " + idType);
        sql(connection, "ALTER TABLE chat_turn ADD base_draft_id " + idType);
        for (Snapshot snapshot : latest.values()) {
            try (var statement =
                    connection.prepareStatement(
                            "INSERT INTO transfer_draft(draft_id,chat_id,version,body_json) VALUES(?,?,?,?)")) {
                statement.setString(1, snapshot.id);
                statement.setString(2, snapshot.chat);
                statement.setInt(3, snapshot.version);
                statement.setCharacterStream(
                        4, new java.io.StringReader(snapshot.body), snapshot.body.length());
                statement.executeUpdate();
            }
        }
        for (Session session : sessions) {
            try (var statement =
                    connection.prepareStatement(
                            "UPDATE chat_session SET current_draft_id=? WHERE chat_id=?")) {
                statement.setString(1, session.current);
                statement.setString(2, session.id);
                statement.executeUpdate();
            }
        }
        for (Base base : bases) {
            try (var statement =
                    connection.prepareStatement(
                            "UPDATE chat_turn SET base_draft_id=?,base_version=? WHERE turn_id=?")) {
                statement.setString(1, base.draft);
                statement.setInt(2, base.version);
                statement.setString(3, base.turn);
                statement.executeUpdate();
            }
        }
        sql(connection, "UPDATE chat_turn SET state='PENDING' WHERE state='PROCESSING'");
        sql(
                connection,
                "ALTER TABLE chat_session ADD CONSTRAINT fk_session_draft FOREIGN KEY(current_draft_id) REFERENCES transfer_draft(draft_id)");
        sql(
                connection,
                "ALTER TABLE chat_session ADD CONSTRAINT ck_session_state CHECK(state IN ('ACTIVE','CLOSED'))");
        sql(
                connection,
                "ALTER TABLE chat_session ADD CONSTRAINT ck_session_seq CHECK(next_seq >= 1)");
        sql(
                connection,
                "ALTER TABLE chat_session ADD CONSTRAINT ck_session_image CHECK(image_failures >= 0)");
        sql(
                connection,
                "ALTER TABLE chat_turn ADD CONSTRAINT ck_turn_state CHECK(state IN ('PENDING','COMPLETE','FAILED'))");
        sql(
                connection,
                "ALTER TABLE chat_turn ADD CONSTRAINT ck_turn_base CHECK((base_draft_id IS NULL AND base_version=0) OR (base_draft_id IS NOT NULL AND base_version>=1))");
        if (oracle) {
            // Oracle disallows CHECK constraints over LOB columns. Submit the entire PL/SQL
            // definition through JDBC (the SQL*Plus slash terminator is not part of SQL).
            sql(
                    connection,
                    """
                    CREATE OR REPLACE TRIGGER tr_turn_replay
                    BEFORE INSERT OR UPDATE ON chat_turn
                    FOR EACH ROW
                    BEGIN
                        IF :NEW.state = 'COMPLETE' AND :NEW.replay_json IS NULL THEN
                            raise_application_error(-20001, 'COMPLETE turn requires replay_json');
                        END IF;
                    END;
                    """);
        } else {
            sql(
                    connection,
                    "ALTER TABLE chat_turn ADD CONSTRAINT ck_turn_replay CHECK(state <> 'COMPLETE' OR replay_json IS NOT NULL)");
        }
        sql(connection, "DROP INDEX ix_chat_message_page");
        sql(connection, "ALTER TABLE chat_session DROP COLUMN draft_json");
        sql(connection, "ALTER TABLE chat_session DROP COLUMN draft_version");
        sql(connection, "DROP TABLE transfer_draft_version");
    }

    private static String key(String chat, int version) {
        return chat + ":" + version;
    }

    private void collectDrafts(JsonNode json, List<JsonNode> drafts) {
        if (json == null) return;
        if (json.isObject()) {
            if (json.hasNonNull("draft_id") && json.hasNonNull("version") && json.size() > 2)
                drafts.add(publicDraft(json));
            json.values().iterator().forEachRemaining(child -> collectDrafts(child, drafts));
        } else if (json.isArray())
            json.values().iterator().forEachRemaining(child -> collectDrafts(child, drafts));
    }

    private JsonNode publicDraft(JsonNode json) {
        JsonNode copy = json.deepCopy();
        stripTransientFields(copy);
        return copy;
    }

    private void stripTransientFields(JsonNode json) {
        if (json.isObject()) {
            ObjectNode object = (ObjectNode) json;
            List<String> removed = new ArrayList<>();
            object.propertyNames()
                    .iterator()
                    .forEachRemaining(
                            name -> {
                                if (name.startsWith("_") || name.equals("bank_options"))
                                    removed.add(name);
                            });
            object.remove(removed);
            object.values().iterator().forEachRemaining(this::stripTransientFields);
        } else if (json.isArray())
            json.values().iterator().forEachRemaining(this::stripTransientFields);
    }

    private static void require(boolean valid, String message) throws SQLException {
        if (!valid) throw new SQLException(message);
    }

    private static void sql(Connection connection, String sql) throws SQLException {
        try (var statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    @Override
    public String getConfirmationMessage() {
        return "Migrated current drafts without rewriting history/replays";
    }

    @Override
    public void setUp() {}

    @Override
    public void setFileOpener(ResourceAccessor resourceAccessor) {}

    @Override
    public ValidationErrors validate(Database database) {
        return new ValidationErrors();
    }
}
