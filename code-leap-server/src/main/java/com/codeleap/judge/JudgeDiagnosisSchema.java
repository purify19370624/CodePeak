package com.codeleap.judge;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

import javax.sql.DataSource;

import org.springframework.stereotype.Component;

/** Detects the diagnosis columns without executing SQL that references them before the schema is upgraded. */
@Component
public class JudgeDiagnosisSchema {

    private final DataSource dataSource;
    private volatile boolean available;
    private volatile long expiresAt;

    public JudgeDiagnosisSchema(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public boolean available() {
        long now = System.currentTimeMillis();
        if (now < expiresAt) {
            return available;
        }
        synchronized (this) {
            now = System.currentTimeMillis();
            if (now < expiresAt) {
                return available;
            }
            available = inspect();
            expiresAt = now + (available ? 60_000 : 3_000);
            return available;
        }
    }

    public synchronized void invalidate() {
        expiresAt = 0;
    }

    private boolean inspect() {
        try (Connection connection = dataSource.getConnection()) {
            Set<String> columns = columns(connection, "judge_submission");
            if (!columns.contains("diagnosis_category")) {
                columns = columns(connection, "JUDGE_SUBMISSION");
            }
            return columns.contains("diagnosis_category") && columns.contains("diagnosis_case_no");
        } catch (Exception e) {
            return false;
        }
    }

    private static Set<String> columns(Connection connection, String table) throws Exception {
        DatabaseMetaData metadata = connection.getMetaData();
        Set<String> result = new HashSet<>();
        try (ResultSet rows = metadata.getColumns(connection.getCatalog(), null, table, null)) {
            while (rows.next()) {
                result.add(rows.getString("COLUMN_NAME").toLowerCase(Locale.ROOT));
            }
        }
        return result;
    }
}
