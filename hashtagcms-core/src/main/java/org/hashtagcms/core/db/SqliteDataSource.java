package org.hashtagcms.core.db;

import org.sqlite.Function;
import org.sqlite.SQLiteConfig;
import org.sqlite.SQLiteConnection;
import org.sqlite.SQLiteDataSource;

import javax.sql.DataSource;
import java.io.PrintWriter;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.logging.Logger;

/**
 * Opens SQLite connections the way HashtagCMS expects them. {@link DatabaseDialectConfiguration}
 * puts it behind the connection pool when the JDBC URL starts with {@code jdbc:sqlite:}, so a
 * URL is all an application sets.
 *
 * <ul>
 *   <li>Dates and times are stored as text, {@code yyyy-MM-dd HH:mm:ss}, the form the seed data
 *       and MySQL use, so they sort and compare as text.</li>
 *   <li>Foreign keys are enforced, write-ahead logging lets readers work while one connection
 *       writes, and a busy connection waits for the lock instead of failing at once.</li>
 *   <li>{@code NOW()} and {@code CURDATE()}, which HashtagCMS's SQL uses as on MySQL and
 *       PostgreSQL, are added as functions that give the server's local date and time.</li>
 *   <li>{@code ResultSet.getObject} gives a {@link java.sql.Timestamp} for a timestamp or datetime
 *       column and a {@link java.sql.Date} for a date column, as the MySQL and PostgreSQL drivers
 *       do. The SQLite driver gives the stored text, so rows read as maps (JdbcTemplate's
 *       {@code queryForList}) would carry strings, and JSON built from them would show dates
 *       differently on SQLite.</li>
 * </ul>
 *
 * <p>Settings given in the URL ({@code jdbc:sqlite:cms.db?busy_timeout=5000}) win.</p>
 */
public class SqliteDataSource implements DataSource {

    static final String DATE_TIME_FORMAT = "yyyy-MM-dd HH:mm:ss";
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern(DATE_TIME_FORMAT);

    private final SQLiteDataSource sqlite;

    public SqliteDataSource(String url) {
        sqlite = new SQLiteDataSource(config());
        sqlite.setUrl(url);
    }

    static SQLiteConfig config() {
        SQLiteConfig config = new SQLiteConfig();
        config.setDateClass(SQLiteConfig.DateClass.TEXT.getValue());
        config.setDateStringFormat(DATE_TIME_FORMAT);
        config.enforceForeignKeys(true);
        config.setJournalMode(SQLiteConfig.JournalMode.WAL);
        config.setSynchronous(SQLiteConfig.SynchronousMode.NORMAL);
        config.setBusyTimeout(30_000);
        return config;
    }

    /** SQLite has no users: the user name and password a pool passes are ignored. */
    @Override
    public Connection getConnection(String username, String password) throws SQLException {
        return getConnection();
    }

    @Override
    public Connection getConnection() throws SQLException {
        SQLiteConnection connection = sqlite.getConnection(null, null);
        addFunctions(connection);
        return SqliteDates.wrap(connection);
    }

    @Override
    public PrintWriter getLogWriter() throws SQLException {
        return sqlite.getLogWriter();
    }

    @Override
    public void setLogWriter(PrintWriter out) throws SQLException {
        sqlite.setLogWriter(out);
    }

    @Override
    public void setLoginTimeout(int seconds) throws SQLException {
        sqlite.setLoginTimeout(seconds);
    }

    @Override
    public int getLoginTimeout() throws SQLException {
        return sqlite.getLoginTimeout();
    }

    @Override
    public Logger getParentLogger() throws SQLFeatureNotSupportedException {
        return sqlite.getParentLogger();
    }

    @Override
    public <T> T unwrap(Class<T> type) throws SQLException {
        return type.isInstance(this) ? type.cast(this) : sqlite.unwrap(type);
    }

    @Override
    public boolean isWrapperFor(Class<?> type) throws SQLException {
        return type.isInstance(this) || sqlite.isWrapperFor(type);
    }

    /** Adds {@code NOW()} and {@code CURDATE()} to a SQLite connection. */
    static void addFunctions(Connection connection) throws SQLException {
        Function.create(connection, "NOW", new Function() {
            @Override
            protected void xFunc() throws SQLException {
                result(LocalDateTime.now().format(DATE_TIME));
            }
        }, 0);
        Function.create(connection, "CURDATE", new Function() {
            @Override
            protected void xFunc() throws SQLException {
                result(LocalDate.now().toString());
            }
        }, 0);
    }
}
