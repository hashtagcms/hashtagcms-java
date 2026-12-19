package org.hashtagcms.core.model.type;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Types;
import org.hibernate.dialect.MySQLDialect;
import org.hibernate.dialect.PostgreSQLDialect;
import org.hibernate.type.descriptor.WrapperOptions;
import org.junit.jupiter.api.Test;

/**
 * The festival flags are {@code smallint} in the library's PostgreSQL baseline but real {@code boolean} columns in a
 * database built by HashtagCMS PHP ({@code $table->boolean(...)}). {@link FlagType} reads both and writes both.
 * A real PostgreSQL round trip is in {@code FlagTypePostgresTest}.
 */
class FlagTypeTest {

    private final FlagType type = new FlagType();

    private static WrapperOptions on(org.hibernate.dialect.Dialect dialect) {
        WrapperOptions options = mock(WrapperOptions.class);
        when(options.getDialect()).thenReturn(dialect);
        return options;
    }

    @Test
    void readsABooleanColumnAsZeroOrOne() throws Exception {
        ResultSet rs = mock(ResultSet.class);
        when(rs.getObject(1)).thenReturn(Boolean.TRUE);
        when(rs.getObject(2)).thenReturn(Boolean.FALSE);
        assertEquals(1, type.nullSafeGet(rs, 1, on(new PostgreSQLDialect())));
        assertEquals(0, type.nullSafeGet(rs, 2, on(new PostgreSQLDialect())));
    }

    @Test
    void readsANumberColumnAsItIs() throws Exception {
        ResultSet rs = mock(ResultSet.class);
        when(rs.getObject(1)).thenReturn((short) 1);
        when(rs.getObject(2)).thenReturn(0);
        when(rs.getObject(3)).thenReturn(null);
        assertEquals(1, type.nullSafeGet(rs, 1, on(new MySQLDialect())));
        assertEquals(0, type.nullSafeGet(rs, 2, on(new MySQLDialect())));
        assertNull(type.nullSafeGet(rs, 3, on(new MySQLDialect())));
    }

    @Test
    void onPostgresqlBindsUntypedSoTheColumnDecides() throws Exception {
        PreparedStatement st = mock(PreparedStatement.class);
        type.nullSafeSet(st, 1, 1, on(new PostgreSQLDialect()));
        type.nullSafeSet(st, 0, 2, on(new PostgreSQLDialect()));
        type.nullSafeSet(st, null, 3, on(new PostgreSQLDialect()));
        verify(st).setObject(1, "1", Types.OTHER);
        verify(st).setObject(2, "0", Types.OTHER);
        verify(st).setNull(3, Types.OTHER);
    }

    @Test
    void elsewhereBindsANumber() throws Exception {
        PreparedStatement st = mock(PreparedStatement.class);
        type.nullSafeSet(st, 1, 1, on(new MySQLDialect()));
        type.nullSafeSet(st, null, 2, on(new MySQLDialect()));
        verify(st).setInt(1, 1);
        verify(st).setNull(2, Types.SMALLINT);
    }
}
