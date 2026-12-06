package org.hashtagcms.core.db;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Extra databases a Query or QueryService module can read from, by name, the Java side of PHP's
 * {@code config/database.php} connections:
 *
 * <pre>
 * htcms.datasources.reports.url=jdbc:mysql://reports-host:3306/analytics
 * htcms.datasources.reports.username=report_user
 * htcms.datasources.reports.password=${REPORTS_DB_PASSWORD}
 * </pre>
 *
 * A module whose Description is {@code reports} runs its query there. The CMS's own database stays
 * on {@code spring.datasource.*}; these are never migrated or written to by HashtagCMS.
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "htcms")
public class NamedDataSourceProperties {

    /** Connection name to its settings. */
    private Map<String, Connection> datasources = new LinkedHashMap<>();

    @Getter
    @Setter
    public static class Connection {
        /** JDBC URL, e.g. {@code jdbc:postgresql://crm-host:5432/crm}. Required. */
        private String url;
        private String username;
        private String password;
        /** Optional; the driver is found from the URL when left out. */
        private String driverClassName;
        /** Most connections the pool keeps open. */
        private int maximumPoolSize = 5;
        /** Open connections read-only (modules only select). Turn off only for a driver that refuses it. */
        private boolean readOnly = true;
    }
}
