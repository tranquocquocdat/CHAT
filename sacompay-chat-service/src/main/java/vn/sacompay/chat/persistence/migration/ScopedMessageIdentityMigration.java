package vn.sacompay.chat.persistence.migration;

import liquibase.change.custom.CustomTaskChange;
import liquibase.database.Database;
import liquibase.database.jvm.JdbcConnection;
import liquibase.exception.CustomChangeException;
import liquibase.exception.ValidationErrors;
import liquibase.resource.ResourceAccessor;
import liquibase.structure.core.Table;

import java.util.ArrayList;

/** Retire the legacy unscoped FK before replacing the message primary key. */
public final class ScopedMessageIdentityMigration implements CustomTaskChange {
    @Override
    public void execute(Database database) throws CustomChangeException {
        try {
            var connection = ((JdbcConnection) database.getConnection()).getUnderlyingConnection();
            try (var statement = connection.createStatement();
                    var rows =
                            statement.executeQuery(
                                    "SELECT COUNT(*) FROM chat_turn t LEFT JOIN chat_message m ON t.chat_id=m.chat_id AND t.user_message_id=m.message_id WHERE m.message_id IS NULL")) {
                rows.next();
                if (rows.getLong(1) != 0)
                    throw new IllegalStateException("Existing turn points outside its chat");
            }
            var constraints = new ArrayList<String>();
            String table = database.correctObjectName("chat_turn", Table.class);
            try (var keys =
                    connection.getMetaData().getImportedKeys(null, connection.getSchema(), table)) {
                while (keys.next()) {
                    if ("chat_message".equalsIgnoreCase(keys.getString("PKTABLE_NAME")))
                        constraints.add(keys.getString("FK_NAME"));
                }
            }
            if (constraints.size() != 1)
                throw new IllegalStateException("Expected one legacy message FK");
            try (var statement = connection.createStatement()) {
                for (String name : constraints)
                    statement.executeUpdate(
                            "ALTER TABLE chat_turn DROP CONSTRAINT \""
                                    + name.replace("\"", "\"\"")
                                    + "\"");
            }
        } catch (Exception error) {
            throw new CustomChangeException("Scoped message identity migration stopped", error);
        }
    }

    @Override
    public String getConfirmationMessage() {
        return "Legacy message FK retired; rows unchanged";
    }

    @Override
    public void setUp() {}

    @Override
    public void setFileOpener(ResourceAccessor accessor) {}

    @Override
    public ValidationErrors validate(Database database) {
        return new ValidationErrors();
    }
}
