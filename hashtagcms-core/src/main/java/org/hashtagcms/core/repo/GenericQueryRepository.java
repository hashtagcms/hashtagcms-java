package org.hashtagcms.core.repo;

import org.hashtagcms.core.exceptions.QueryExecutionException;
import jakarta.persistence.EntityManager;
import lombok.extern.slf4j.Slf4j;
import jakarta.persistence.Query;
import org.hibernate.Session;
import org.hibernate.transform.AliasToEntityMapResultTransformer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;

/**
 * Runs native SQL with named parameters. Any failure is logged with the query and
 * rethrown as a {@link QueryExecutionException} carrying a generic message, so load-data
 * and admin callers that surface {@code getMessage()} never leak SQL or driver details.
 */
@Slf4j
@Repository
public class GenericQueryRepository {

    @Autowired
    private EntityManager entityManager;

    /** The extra databases under {@code htcms.datasources}; a module names one in its Description. */
    @Autowired(required = false)
    private org.hashtagcms.core.db.NamedDataSources namedDataSources;

    public long runCountQuery(final String query) {
        return runCountQuery(query, null);
    }

    /** Runs a {@code SELECT COUNT(*)} query with named parameters ({@code :name}) bound from {@code args}. */
    public long runCountQuery(final String query, final Map<String, Object> args) {
        try {
            Query countQuery = entityManager.createNativeQuery(query);
            usedParameters(query, args).forEach(countQuery::setParameter);
            Object result = countQuery.getSingleResult();

            return result != null ? ((Number) result).longValue() : 0L;
        } catch (RuntimeException e) {
            throw failed("count", query, e);
        }
    }

    public List<Map<String, Object>> runQuery(final String query) {
        return executeQuery(query, null);
    }

    public List<Map<String, Object>> runQuery(final String query, final Map<String, Object> args) {
        return executeQuery(query, args);
    }

    /**
     * Runs the query on the named database from {@code htcms.datasources}, or on the CMS's own
     * database when {@code connection} is null or blank. Parameters are bound the same way.
     */
    public List<Map<String, Object>> runQuery(final String query, final Map<String, Object> args,
                                              final String connection) {
        if (connection == null || connection.isBlank()) {
            return executeQuery(query, args);
        }
        if (query == null || query.isBlank()) {
            throw new IllegalArgumentException("Query can not be empty.");
        }
        if (namedDataSources == null) {
            throw new IllegalStateException("No extra databases are configured (htcms.datasources).");
        }
        try {
            return new org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate(namedDataSources.get(connection))
                    .queryForList(query.replaceAll("\\r\\n|\\r|\\n", " "), usedParameters(query, args));
        } catch (RuntimeException e) {
            throw failed("select on " + connection, query, e);
        }
    }

    private List<Map<String, Object>> executeQuery(final String query, final Map<String, Object> args) {
        if (query == null || query.isBlank()) {
            throw new IllegalArgumentException("Query can not be empty.");
        }
        try {
            final Session session = entityManager.unwrap(Session.class);
            Query hqlQuery = session.createNativeQuery(query.replaceAll("\\r\\n|\\r|\\n", " "))
                    .setResultTransformer(AliasToEntityMapResultTransformer.INSTANCE);

            usedParameters(query, args).forEach(hqlQuery::setParameter);

            @SuppressWarnings("unchecked")
            List<Map<String, Object>> result = hqlQuery.getResultList();
            return result;
        } catch (RuntimeException e) {
            throw failed("select", query, e);
        }
    }

    private static QueryExecutionException failed(String kind, String query, RuntimeException e) {
        log.warn("Native {} query failed: {} | {}", kind, e.getMessage(), query);
        return new QueryExecutionException("Query execution failed.", e);
    }


    private static final java.util.regex.Pattern NAMED_PARAM =
            java.util.regex.Pattern.compile("(?<![:\\w]):([A-Za-z_][A-Za-z0-9_]*)");

    /**
     * The entries of {@code args} whose {@code :name} appears in the query. Hibernate rejects a
     * value for a name the query doesn't use, and module loaders pass every key of the module's
     * data_key_map (some are only used in the service URL), so unused entries are dropped.
     * A {@code ::} cast is not treated as a parameter. (Don't put {@code :name} inside a quoted
     * literal in a module query: it would be offered as a parameter Hibernate doesn't see.)
     */
    static Map<String, Object> usedParameters(String query, Map<String, Object> args) {
        if (args == null || args.isEmpty() || query == null) {
            return Map.of();
        }
        java.util.Set<String> names = new java.util.HashSet<>();
        java.util.regex.Matcher m = NAMED_PARAM.matcher(query);
        while (m.find()) {
            names.add(m.group(1));
        }
        Map<String, Object> used = new java.util.LinkedHashMap<>();
        args.forEach((k, v) -> {
            if (names.contains(k)) {
                used.put(k, v);
            }
        });
        return used;
    }
}
