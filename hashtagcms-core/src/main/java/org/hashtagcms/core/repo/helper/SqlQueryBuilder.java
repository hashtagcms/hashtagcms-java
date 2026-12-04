package org.hashtagcms.core.repo.helper;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Minimal SQL helper retained for raw pivot-table UPDATE statements.
 * All SELECT query building is handled by the in-house Eloquent stack
 * ({@code org.hashtagcms.core.eloquent.ReadQueryBuilder}).
 */
@Component
public class SqlQueryBuilder {

    /**
     * Builds a parameterised UPDATE statement for a raw table.
     *
     * @param tableName     the table to update
     * @param valueColumns  columns to set (named params)
     * @param keyColumns    columns used in the WHERE clause
     * @return SQL string using :param notation
     */
    public String buildUpdateSql(String tableName, Set<String> valueColumns, List<String> keyColumns) {
        StringBuilder sql = new StringBuilder("UPDATE ").append(tableName).append(" SET ");

        List<String> setClauses = new ArrayList<>();
        for (String col : valueColumns) {
            setClauses.add(col + " = :" + col);
        }
        sql.append(String.join(", ", setClauses));

        if (!keyColumns.isEmpty()) {
            sql.append(" WHERE ");
            List<String> whereClauses = new ArrayList<>();
            for (String col : keyColumns) {
                whereClauses.add(col + " = :" + col);
            }
            sql.append(String.join(" AND ", whereClauses));
        }

        return sql.toString();
    }
}
