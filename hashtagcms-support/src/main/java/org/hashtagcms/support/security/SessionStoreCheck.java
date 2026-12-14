package org.hashtagcms.support.security;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.util.ClassUtils;

import java.util.Locale;

/**
 * Checks {@code htcms.session.store} (env {@code HTCMS_SESSION_STORE}) at startup: {@code database} (default,
 * sessions in the {@code sessions} table, shared by several servers) or {@code memory} (each server's own memory).
 * An app without the database module (a website in {@code api} mode) keeps sessions in memory when the setting is
 * left out; setting {@code database} there, or a wrong value anywhere, stops startup with the fix.
 */
@Component
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class SessionStoreCheck implements InitializingBean {

    static final String PROPERTY = "htcms.session.store";
    static final String DATABASE_STORE_CLASS = "org.hashtagcms.core.session.DatabaseSessionRepository";

    private final Environment env;

    public SessionStoreCheck(Environment env) {
        this.env = env;
    }

    @Override
    public void afterPropertiesSet() {
        check(env.getProperty(PROPERTY), ClassUtils.isPresent(DATABASE_STORE_CLASS, getClass().getClassLoader()));
    }

    static void check(String value, boolean databaseModulePresent) {
        String store = value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
        switch (store) {
            case "", "memory" -> { }
            case "database" -> {
                if (!databaseModulePresent) {
                    throw new IllegalStateException(PROPERTY + "=database needs the database (hashtagcms-core), and this"
                            + " app has none (a website in api mode). Use " + PROPERTY + "=memory with sticky sessions"
                            + " on the load balancer instead.");
                }
            }
            default -> throw new IllegalStateException(PROPERTY + " must be 'database' (default) or 'memory', not '"
                    + value + "'.");
        }
    }
}
