package hashtag.cms.core.repo;

import hashtag.cms.core.exceptions.CustomServiceException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import org.hibernate.Session;
import org.hibernate.transform.AliasToEntityMapResultTransformer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;

// TODO - Throw exception in load-data version.
@Repository
public class GenericQueryRepository {

    @Autowired
    private EntityManager entityManager;

    public long runCountQuery(final String query) {
        return runCountQuery(query, null);
    }

    /** Runs a {@code SELECT COUNT(*)} query with named parameters ({@code :name}) bound from {@code args}. */
    public long runCountQuery(final String query, final Map<String, Object> args) {
        Query countQuery = entityManager.createNativeQuery(query);
        usedParameters(query, args).forEach(countQuery::setParameter);
        Object result = countQuery.getSingleResult();

        return result != null ? ((Number) result).longValue() : 0L;
    }

    public List<Map<String, Object>> runQuery(final String query) {
        return executeQuery(query, null);
    }

    public List<Map<String, Object>> runQuery(final String query, final Map<String, Object> args) {
        return executeQuery(query, args);
    }

    private List<Map<String, Object>> executeQuery(final String query, final Map<String, Object> args) {
        List<Map<String, Object>> result;


        final Session session = entityManager.unwrap(Session.class);
        Query hqlQuery = session.createNativeQuery(query.replaceAll("\\r\\n|\\r|\\n", " "))
                .setResultTransformer(AliasToEntityMapResultTransformer.INSTANCE);

        usedParameters(query, args).forEach(hqlQuery::setParameter);

        result = hqlQuery.getResultList();

        return result;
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
