package vn.sacompay.chat.persistence.migration;

import liquibase.change.custom.CustomTaskChange;
import liquibase.database.Database;
import liquibase.database.jvm.JdbcConnection;
import liquibase.exception.CustomChangeException;
import liquibase.exception.ValidationErrors;
import liquibase.resource.ResourceAccessor;

import java.sql.Connection;
import java.util.ArrayList;

/** Preserve the previous causal order before retiring the ordering counter. */
public final class MessageTimelineMigration implements CustomTaskChange {
    private record TimeChange(String id, long time) {}

    @Override
    public void execute(Database database) throws CustomChangeException {
        try {
            Connection connection =
                    ((JdbcConnection) database.getConnection()).getUnderlyingConnection();
            var changes = new ArrayList<TimeChange>();
            String chat = null;
            long previous = -1;
            // Preflight all timestamps before DDL (Oracle DDL commits implicitly).
            try (var statement = connection.createStatement();
                    var rows =
                            statement.executeQuery(
                                    "SELECT message_id,chat_id,created_at FROM chat_message ORDER BY chat_id,seq")) {
                while (rows.next()) {
                    if (!rows.getString(2).equals(chat)) {
                        chat = rows.getString(2);
                        previous = -1;
                    }
                    long original = rows.getLong(3);
                    if (original < 0) throw new IllegalStateException("Invalid message timestamp");
                    long time = Math.max(original, Math.addExact(previous, 1));
                    if (time != original) changes.add(new TimeChange(rows.getString(1), time));
                    previous = time;
                }
            }
            try (var update =
                    connection.prepareStatement(
                            "UPDATE chat_message SET created_at=? WHERE message_id=?")) {
                for (var change : changes) {
                    update.setLong(1, change.time());
                    update.setString(2, change.id());
                    update.addBatch();
                }
                update.executeBatch();
            }
        } catch (Exception error) {
            throw new CustomChangeException("Message timeline migration stopped", error);
        }
    }

    @Override
    public String getConfirmationMessage() {
        return "Message timestamps preserve prior ordering";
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
