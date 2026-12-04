package hashtag.cms.core.event.listener;

import hashtag.cms.core.event.UserVisitEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Default listener for {@link UserVisitEvent} — the Java counterpart of the PHP
 * {@code RecordUserVisit} listener: increments {@code read_count} for the visited
 * category/page. A host app can add its own
 * {@code @EventListener}s alongside it for extra analytics.
 */
@Slf4j
@Component
public class RecordUserVisitListener {

    private final JdbcTemplate jdbcTemplate;

    public RecordUserVisitListener(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @EventListener
    public void onUserVisit(UserVisitEvent event) {
        try {
            if ("category".equals(event.type())) {
                jdbcTemplate.update("UPDATE categories SET read_count = read_count + 1 WHERE id = ?", event.id());
            } else if ("page".equals(event.type())) {
                jdbcTemplate.update("UPDATE pages SET read_count = read_count + 1 WHERE id = ?", event.id());
            }
        } catch (Exception e) {
            log.warn("Failed to record user visit ({} {}): {}", event.type(), event.id(), e.getMessage());
        }
    }
}
