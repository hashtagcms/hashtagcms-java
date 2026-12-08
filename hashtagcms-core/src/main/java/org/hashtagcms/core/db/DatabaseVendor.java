package org.hashtagcms.core.db;

import java.util.Locale;

/**
 * The database products HashtagCMS supports. MariaDB shares the MySQL schema and SQL;
 * H2 (used by tests) is treated as MySQL-compatible. SQLite has its own schema scripts, for
 * a single-file database with no server.
 */
public enum DatabaseVendor {
    MYSQL("mysql"),
    MARIADB("mysql"),
    POSTGRESQL("postgresql"),
    H2("mysql"),
    SQLITE("sqlite");

    private final String migrationFolder;

    DatabaseVendor(String migrationFolder) {
        this.migrationFolder = migrationFolder;
    }

    /** Folder under {@code db/hashtagcms} holding this vendor's Flyway scripts. */
    public String migrationFolder() {
        return migrationFolder;
    }

    public boolean isMySqlFamily() {
        return this != POSTGRESQL && this != SQLITE;
    }

    /**
     * Maps {@link java.sql.DatabaseMetaData#getDatabaseProductName()} to a vendor.
     * Unknown products fall back to MySQL, the reference database.
     */
    public static DatabaseVendor fromProductName(String productName) {
        String p = productName == null ? "" : productName.toLowerCase(Locale.ROOT);
        if (p.contains("postgres")) {
            return POSTGRESQL;
        }
        if (p.contains("mariadb")) {
            return MARIADB;
        }
        if (p.contains("sqlite")) {
            return SQLITE;
        }
        if (p.contains("h2")) {
            return H2;
        }
        return MYSQL;
    }
}
