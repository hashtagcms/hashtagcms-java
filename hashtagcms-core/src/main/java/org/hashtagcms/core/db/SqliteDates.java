package org.hashtagcms.core.db;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.temporal.ChronoField;

/**
 * Wraps a SQLite connection so {@code ResultSet.getObject(column)} turns the text stored in a
 * timestamp, datetime or date column into a {@link Timestamp} or {@link Date}, as the MySQL and
 * PostgreSQL drivers do. Everything else goes straight to the SQLite driver; {@code unwrap}
 * still reaches the SQLite classes.
 */
final class SqliteDates {

    /** {@code yyyy-MM-dd}, optionally followed by a space or {@code T} and {@code HH:mm[:ss[.fraction]]}. */
    private static final DateTimeFormatter DATE_TIME = new DateTimeFormatterBuilder()
            .appendPattern("yyyy-MM-dd")
            .optionalStart()
            .optionalStart().appendLiteral(' ').optionalEnd()
            .optionalStart().appendLiteral('T').optionalEnd()
            .appendPattern("HH:mm")
            .optionalStart().appendPattern(":ss").optionalEnd()
            .optionalStart().appendFraction(ChronoField.NANO_OF_SECOND, 0, 9, true).optionalEnd()
            .optionalEnd()
            .parseDefaulting(ChronoField.HOUR_OF_DAY, 0)
            .parseDefaulting(ChronoField.MINUTE_OF_HOUR, 0)
            .parseDefaulting(ChronoField.SECOND_OF_MINUTE, 0)
            .toFormatter();

    private SqliteDates() {
    }

    static Connection wrap(Connection connection) {
        return proxy(Connection.class, connection);
    }

    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> type, T target) {
        return (T) Proxy.newProxyInstance(SqliteDates.class.getClassLoader(), new Class<?>[]{type},
                new Handler(target));
    }

    /** The value {@code getObject(column)} gives for text stored in a date or time column. */
    static Object convert(Object value, int sqlType) {
        if (!(value instanceof String text) || text.isBlank()) {
            return value;
        }
        try {
            LocalDateTime parsed = LocalDateTime.parse(text.strip(), DATE_TIME);
            return sqlType == Types.DATE ? Date.valueOf(parsed.toLocalDate()) : Timestamp.valueOf(parsed);
        } catch (RuntimeException notADate) {
            return value;
        }
    }

    private static final class Handler implements InvocationHandler {
        private final Object target;
        private ResultSetMetaData metaData;

        Handler(Object target) {
            this.target = target;
        }

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            String name = method.getName();
            if (name.equals("unwrap") && args.length == 1 && ((Class<?>) args[0]).isInstance(proxy)) {
                return proxy;
            }
            Object result;
            try {
                result = method.invoke(target, args);
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
            if (result == null) {
                return null;
            }
            if (result instanceof CallableStatement cs && method.getReturnType() == CallableStatement.class) {
                return proxy(CallableStatement.class, cs);
            }
            if (result instanceof PreparedStatement ps && method.getReturnType() == PreparedStatement.class) {
                return proxy(PreparedStatement.class, ps);
            }
            if (result instanceof Statement st && method.getReturnType() == Statement.class) {
                return proxy(Statement.class, st);
            }
            if (result instanceof ResultSet rs && method.getReturnType() == ResultSet.class) {
                return proxy(ResultSet.class, rs);
            }
            if (target instanceof ResultSet rs && name.equals("getObject") && args.length == 1) {
                int column = args[0] instanceof Integer i ? i : rs.findColumn((String) args[0]);
                int type = metaData().getColumnType(column);
                if (type == Types.TIMESTAMP || type == Types.DATE) {
                    return convert(result, type);
                }
            }
            return result;
        }

        private ResultSetMetaData metaData() throws SQLException {
            if (metaData == null) {
                metaData = ((ResultSet) target).getMetaData();
            }
            return metaData;
        }
    }
}
