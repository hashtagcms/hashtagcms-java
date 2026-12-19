package org.hashtagcms.core.model.type;

import java.io.Serializable;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.Objects;
import org.hibernate.dialect.Dialect;
import org.hibernate.dialect.PostgreSQLDialect;
import org.hibernate.type.descriptor.WrapperOptions;
import org.hibernate.usertype.UserType;

/**
 * A 0/1 flag kept in an {@code Integer} field, whatever the column is: {@code smallint} / {@code tinyint(1)} (the
 * library's baselines, MySQL, SQLite) or a real {@code boolean} (PostgreSQL databases built by HashtagCMS PHP, where
 * Laravel's {@code $table->boolean()} makes one).
 *
 * <p>Reading takes the column's own value ({@code Boolean} → 1/0, a number as it is). Writing on PostgreSQL binds the
 * value as untyped text ({@code '1'} / {@code '0'}), which PostgreSQL accepts for both {@code boolean} and
 * {@code smallint}; anything non-zero is written as 1. Other databases get a plain number.</p>
 *
 * <p>Use with {@code @Type(FlagType.class)}. The field keeps its {@code Integer} type, so templates and JSON still see
 * numbers.</p>
 */
public class FlagType implements UserType<Integer> {

    @Override
    public int getSqlType() {
        return Types.SMALLINT;
    }

    @Override
    public Class<Integer> returnedClass() {
        return Integer.class;
    }

    @Override
    public Integer nullSafeGet(ResultSet rs, int position, WrapperOptions options) throws SQLException {
        return toInteger(rs.getObject(position));
    }

    static Integer toInteger(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Boolean b) {
            return b ? 1 : 0;
        }
        if (value instanceof Number n) {
            return n.intValue();
        }
        String s = value.toString().trim();
        if (s.equalsIgnoreCase("t") || s.equalsIgnoreCase("true")) {
            return 1;
        }
        if (s.equalsIgnoreCase("f") || s.equalsIgnoreCase("false") || s.isEmpty()) {
            return 0;
        }
        return Integer.valueOf(s);
    }

    @Override
    public void nullSafeSet(PreparedStatement st, Integer value, int index, WrapperOptions options)
            throws SQLException {
        if (isPostgres(options)) {
            if (value == null) {
                st.setNull(index, Types.OTHER);
            } else {
                st.setObject(index, value != 0 ? "1" : "0", Types.OTHER);
            }
        } else if (value == null) {
            st.setNull(index, Types.SMALLINT);
        } else {
            st.setInt(index, value);
        }
    }

    private static boolean isPostgres(WrapperOptions options) {
        Dialect dialect = options == null ? null : options.getDialect();
        return dialect instanceof PostgreSQLDialect;
    }

    @Override
    public boolean equals(Integer x, Integer y) {
        return Objects.equals(x, y);
    }

    @Override
    public int hashCode(Integer x) {
        return Objects.hashCode(x);
    }

    @Override
    public Integer deepCopy(Integer value) {
        return value;
    }

    @Override
    public boolean isMutable() {
        return false;
    }

    @Override
    public Serializable disassemble(Integer value) {
        return value;
    }

    @Override
    public Integer assemble(Serializable cached, Object owner) {
        return (Integer) cached;
    }
}
