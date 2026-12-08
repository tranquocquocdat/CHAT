package io.marketplace.services.chat.config;

import liquibase.database.DatabaseConnection;
import liquibase.database.core.H2Database;
import liquibase.database.jvm.JdbcConnection;
import liquibase.structure.DatabaseObject;

import java.sql.SQLException;
import java.util.Locale;

/** Liquibase 4.31 assumes uppercase H2 identifiers; this demo's existing H2 files use lowercase. */
public final class LowercaseH2Database extends H2Database {
    private boolean lowercaseIdentifiers;

    @Override
    public int getPriority() {
        return super.getPriority() + 1;
    }

    @Override
    public void setConnection(DatabaseConnection connection) {
        try {
            lowercaseIdentifiers =
                    connection instanceof JdbcConnection jdbc
                            && jdbc.getUnderlyingConnection()
                                    .getMetaData()
                                    .storesLowerCaseIdentifiers();
        } catch (SQLException e) {
            throw new IllegalStateException("Cannot determine H2 identifier casing", e);
        }
        super.setConnection(connection);
    }

    @Override
    public String correctObjectName(String name, Class<? extends DatabaseObject> type) {
        if (!lowercaseIdentifiers) {
            return super.correctObjectName(name, type);
        }
        if (name == null) {
            return null;
        }
        if (name.startsWith("\"") && name.endsWith("\"")) {
            return name.substring(1, name.length() - 1);
        }
        return name.toLowerCase(Locale.ROOT);
    }
}
